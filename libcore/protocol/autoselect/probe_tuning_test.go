package autoselect

import (
	"context"
	"fmt"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

// patch 61 (upstream .95 port): per-group probe concurrency/timeout, with the
// MyBox defaults (8 workers, 5 s) kept when the group leaves them unset.
func TestProbeTuningNormalizationKeepsMyBoxDefaults(t *testing.T) {
	refs := outboundRefs("a", "b")
	cfg := AutoSelectOptions{Outbounds: refs}.normalized()
	if cfg.probeConcurrency != probeConcurrency || probeConcurrency != 8 {
		t.Fatalf("default probeConcurrency = %d, want 8", cfg.probeConcurrency)
	}
	if cfg.probeTimeout != 5*time.Second {
		t.Fatalf("default probeTimeout = %v, want 5s", cfg.probeTimeout)
	}
	if got := (AutoSelectOptions{Outbounds: refs, ProbeConcurrency: 99}).normalized().probeConcurrency; got != maxProbeConcurrency {
		t.Fatalf("clamped probeConcurrency = %d, want %d", got, maxProbeConcurrency)
	}
	if got := (AutoSelectOptions{Outbounds: refs, ProbeConcurrency: 1}).normalized().probeConcurrency; got != 1 {
		t.Fatalf("probeConcurrency 1 = %d, want 1", got)
	}
	cfg = AutoSelectOptions{Outbounds: refs, ProbeConcurrency: 12, ProbeTimeoutMs: 7000}.normalized()
	if cfg.probeConcurrency != 12 || cfg.probeTimeout != 7*time.Second {
		t.Fatalf("unexpected normalized config: concurrency=%d timeout=%v", cfg.probeConcurrency, cfg.probeTimeout)
	}
	p := newProber(cfg, newScorer([]string{"a", "b"}, cfg), nil, nil, nil, nil, nil)
	if p.effectiveConcurrency() != 12 || p.effectiveProbeTimeout() != 7*time.Second {
		t.Fatalf("effective settings not applied: %d %v", p.effectiveConcurrency(), p.effectiveProbeTimeout())
	}
}

func TestProbeBatchHonoursPerGroupConcurrency(t *testing.T) {
	tags := make([]string, 14)
	for i := range tags {
		tags[i] = fmt.Sprintf("n-%d", i)
	}
	cfg := AutoSelectOptions{Outbounds: outboundRefs(tags...), ProbeConcurrency: 10}.normalized()
	s := newScorer(tags, cfg)
	p := newProber(cfg, s, nil, nil, nil, nil, nil)
	var active, peak atomic.Int32
	gate := make(chan struct{})
	var openOnce sync.Once
	p.probeFn = func(ctx context.Context, tag string) (uint16, error) {
		cur := active.Add(1)
		defer active.Add(-1)
		for {
			prev := peak.Load()
			if cur <= prev || peak.CompareAndSwap(prev, cur) {
				break
			}
		}
		if cur >= 10 {
			openOnce.Do(func() { close(gate) })
		}
		select {
		case <-gate:
		case <-time.After(300 * time.Millisecond):
		}
		return 50, nil
	}
	p.runProbeBatch(context.Background(), tags, time.Now())
	if got := peak.Load(); got <= int32(probeConcurrency) || got > 10 {
		t.Fatalf("expected peak concurrency in (8, 10], got %d", got)
	}
}

func TestProbeBatchRetriesOnlyColdOrPreviouslyAvailableMembers(t *testing.T) {
	tags := []string{"active", "dead", "fresh", "flaky"}
	cfg := AutoSelectOptions{Outbounds: outboundRefs(tags...), ProbeConcurrency: 4}.normalized()
	s := newScorer(tags, cfg)
	now := time.Now()
	s.recordSample("active", 100, nil, now)
	s.evaluate(now, nil)
	s.recordSample("dead", 0, errTestFail, now)
	s.recordSample("flaky", 120, nil, now)
	// "fresh" intentionally left unprobed (checkCount == 0).

	p := newProber(cfg, s, nil, nil, nil, nil, nil)
	var mu sync.Mutex
	counts := map[string]int{}
	p.probeFn = func(ctx context.Context, tag string) (uint16, error) {
		mu.Lock()
		counts[tag]++
		c := counts[tag]
		mu.Unlock()
		switch tag {
		case "active":
			return 100, nil
		case "dead":
			return 0, errTestFail
		case "fresh":
			if c == 1 {
				return 0, errTestFail
			}
			return 85, nil
		default: // flaky: previously available, fails both times
			return 0, errTestFail
		}
	}
	p.runProbeBatch(context.Background(), tags, now.Add(time.Minute))
	mu.Lock()
	defer mu.Unlock()
	if counts["active"] != 1 || counts["dead"] != 1 || counts["fresh"] != 2 || counts["flaky"] != 2 {
		t.Fatalf("unexpected probe counts: %+v", counts)
	}
	if total, fails, delay := s.sampleCounts("fresh"); total != 1 || fails != 0 || delay != 85 {
		t.Fatalf("expected fresh retry recovery, got total=%d fails=%d delay=%d", total, fails, delay)
	}
	if total, fails, _ := s.sampleCounts("dead"); total != 2 || fails != 2 {
		t.Fatalf("expected dead sampled once this round, got total=%d fails=%d", total, fails)
	}
	if total, fails, _ := s.sampleCounts("flaky"); total != 2 || fails != 1 {
		t.Fatalf("expected flaky failure recorded once, got total=%d fails=%d", total, fails)
	}
}

func TestProbeBatchRetryUsesBoundedTimeoutAndRecordsFailure(t *testing.T) {
	tags := []string{"active", "slow-fail"}
	cfg := AutoSelectOptions{Outbounds: outboundRefs(tags...), ProbeTimeoutMs: 8000}.normalized()
	s := newScorer(tags, cfg)
	now := time.Now()
	s.recordSample("active", 90, nil, now)
	s.evaluate(now, nil)
	p := newProber(cfg, s, nil, nil, nil, nil, nil)

	var calls atomic.Int32
	var budgetMu sync.Mutex
	var retryBudget time.Duration
	p.probeFn = func(ctx context.Context, tag string) (uint16, error) {
		if tag == "active" {
			return 90, nil
		}
		if calls.Add(1) == 1 {
			return 0, errTestFail
		}
		if dl, ok := ctx.Deadline(); ok {
			budgetMu.Lock()
			retryBudget = time.Until(dl)
			budgetMu.Unlock()
		}
		return 0, context.DeadlineExceeded
	}
	p.runProbeBatch(context.Background(), tags, now)
	if calls.Load() != 2 {
		t.Fatalf("expected 2 calls for slow-fail, got %d", calls.Load())
	}
	budgetMu.Lock()
	defer budgetMu.Unlock()
	if retryBudget <= 0 || retryBudget > retryProbeTimeoutCap {
		t.Fatalf("expected retry timeout in (0, 2.5s], got %v", retryBudget)
	}
	if total, fails, _ := s.sampleCounts("slow-fail"); total != 1 || fails != 1 {
		t.Fatalf("expected failed retry outcome to be recorded, got total=%d fails=%d", total, fails)
	}
}

func TestProbeBatchSkipsRetryWhenAllFailAndDeviceOffline(t *testing.T) {
	tags := []string{"a", "b", "c"}
	cfg := AutoSelectOptions{Outbounds: outboundRefs(tags...)}.normalized()
	s := newScorer(tags, cfg)
	p := newProber(cfg, s, nil, nil, nil, nil, nil)
	var calls atomic.Int32
	p.probeFn = func(ctx context.Context, tag string) (uint16, error) {
		calls.Add(1)
		return 0, errTestFail
	}
	p.connectivityCheckFn = func(ctx context.Context) bool { return false }
	p.runProbeBatch(context.Background(), tags, time.Now())
	if calls.Load() != 3 {
		t.Fatalf("expected no retry pass while offline, got %d probe calls", calls.Load())
	}
	if !p.IsLocalOffline() {
		t.Fatalf("expected local offline to be flagged")
	}
}
