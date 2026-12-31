package urltest

import (
	"context"
	"encoding/json"
	"fmt"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/sagernet/sing-box/adapter"
)

// patch 61: per-group probe tuning for the urltest (最低延迟) path.

func TestProbeSettingsDefaultsAndClamps(t *testing.T) {
	var zero ProbeSettings
	if zero.EffectiveTimeout() != 5*time.Second || zero.OverallTimeout() != 6*time.Second || zero.EffectiveConcurrency() != 6 {
		t.Fatalf("defaults changed: timeout=%v overall=%v concurrency=%d", zero.EffectiveTimeout(), zero.OverallTimeout(), zero.EffectiveConcurrency())
	}
	if s := NewProbeSettings(0, 0); s != (ProbeSettings{}) {
		t.Fatalf("zero values must keep defaults, got %+v", s)
	}
	if s := NewProbeSettings(-1, -3); s != (ProbeSettings{}) {
		t.Fatalf("negative values must keep defaults, got %+v", s)
	}
	if s := NewProbeSettings(99000, 99); s.EffectiveTimeout() != 15*time.Second || s.EffectiveConcurrency() != 16 {
		t.Fatalf("upper clamp failed: %+v", s)
	}
	if s := NewProbeSettings(200, 1); s.EffectiveTimeout() != time.Second || s.EffectiveConcurrency() != 1 {
		t.Fatalf("lower clamp failed: %+v", s)
	}
	if s := NewProbeSettings(3000, 10); s.EffectiveTimeout() != 3*time.Second || s.OverallTimeout() != 4*time.Second || s.EffectiveConcurrency() != 10 {
		t.Fatalf("custom values not applied: %+v", s)
	}
}

func TestURLTestOptionsDecodeProbeTuning(t *testing.T) {
	var opts URLTestOptions
	if err := json.Unmarshal([]byte(`{"probe_timeout_ms":7000,"probe_concurrency":12}`), &opts); err != nil {
		t.Fatal(err)
	}
	if opts.ProbeTimeoutMs != 7000 || opts.ProbeConcurrency != 12 {
		t.Fatalf("unexpected decode: %+v", opts)
	}
	var empty URLTestOptions
	if err := json.Unmarshal([]byte(`{}`), &empty); err != nil {
		t.Fatal(err)
	}
	if empty.ProbeTimeoutMs != 0 || empty.ProbeConcurrency != 0 {
		t.Fatalf("absent fields must stay zero: %+v", empty)
	}
}

func withProbeHook(t *testing.T, fn func(ctx context.Context, detour adapter.Outbound, link string, timeout time.Duration) (uint16, error)) {
	t.Helper()
	prev := probeOutboundFn
	probeOutboundFn = fn
	t.Cleanup(func() { probeOutboundFn = prev })
}

func runPeakProbe(t *testing.T, settings ProbeSettings, nodes int) (peak int32, timeouts []time.Duration) {
	t.Helper()
	tags := make([]string, nodes)
	for i := range tags {
		tags[i] = fmt.Sprintf("n-%d", i)
	}
	grp, history, _ := createTestURLTestGroup(tags, 50)
	var active, maxActive atomic.Int32
	var mu sync.Mutex
	target := int32(settings.EffectiveConcurrency())
	gate := make(chan struct{})
	var once sync.Once
	withProbeHook(t, func(ctx context.Context, detour adapter.Outbound, link string, timeout time.Duration) (uint16, error) {
		cur := active.Add(1)
		defer active.Add(-1)
		for {
			prev := maxActive.Load()
			if cur <= prev || maxActive.CompareAndSwap(prev, cur) {
				break
			}
		}
		mu.Lock()
		timeouts = append(timeouts, timeout)
		mu.Unlock()
		if cur >= target {
			once.Do(func() { close(gate) })
		}
		select {
		case <-gate:
		case <-time.After(300 * time.Millisecond):
		}
		return 80, nil
	})
	result, _ := URLTestOutboundsWithSettings(context.Background(), nil, history, nil, grp.outbounds, "http://127.0.0.1/generate_204", time.Minute, true, settings)
	if len(result) != nodes {
		t.Fatalf("expected %d results, got %d", nodes, len(result))
	}
	return maxActive.Load(), timeouts
}

func TestURLTestBatchDefaultKeepsFiveSecondsAndSixWorkers(t *testing.T) {
	peak, timeouts := runPeakProbe(t, ProbeSettings{}, 14)
	if peak != 6 {
		t.Fatalf("default peak concurrency = %d, want 6", peak)
	}
	for _, d := range timeouts {
		if d != 5*time.Second {
			t.Fatalf("default per-probe timeout = %v, want 5s", d)
		}
	}
}

func TestURLTestBatchHonoursPerGroupSettings(t *testing.T) {
	peak, timeouts := runPeakProbe(t, NewProbeSettings(3000, 10), 14)
	if peak != 10 {
		t.Fatalf("custom peak concurrency = %d, want 10", peak)
	}
	for _, d := range timeouts {
		if d != 3*time.Second {
			t.Fatalf("custom per-probe timeout = %v, want 3s", d)
		}
	}
}

func TestURLTestBatchOverallGuardFollowsTimeout(t *testing.T) {
	grp, history, _ := createTestURLTestGroup([]string{"slow"}, 50)
	var budget time.Duration
	withProbeHook(t, func(ctx context.Context, detour adapter.Outbound, link string, timeout time.Duration) (uint16, error) {
		if dl, ok := ctx.Deadline(); ok {
			budget = time.Until(dl)
		}
		return 50, nil
	})
	URLTestOutboundsWithSettings(context.Background(), nil, history, nil, grp.outbounds, "http://127.0.0.1/generate_204", time.Minute, true, NewProbeSettings(2000, 0))
	if budget <= 2*time.Second || budget > 3*time.Second {
		t.Fatalf("expected batch guard in (2s, 3s], got %v", budget)
	}
}

func TestURLTestGroupUsesItsOwnProbeSettings(t *testing.T) {
	grp, _, _ := createTestURLTestGroup([]string{"a", "b"}, 50)
	grp.probeSettings = NewProbeSettings(4000, 2)
	var mu sync.Mutex
	var seen []time.Duration
	withProbeHook(t, func(ctx context.Context, detour adapter.Outbound, link string, timeout time.Duration) (uint16, error) {
		mu.Lock()
		seen = append(seen, timeout)
		mu.Unlock()
		return 40, nil
	})
	if _, err := grp.urlTest(context.Background(), true); err != nil {
		t.Fatal(err)
	}
	if len(seen) != 2 || seen[0] != 4*time.Second || seen[1] != 4*time.Second {
		t.Fatalf("group probe timeouts = %v, want two 4s probes", seen)
	}
}
