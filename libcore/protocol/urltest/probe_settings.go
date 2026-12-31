package urltest

import "time"

// patch 61: per-group probe tuning for urltest (最低延迟 / leastPing) groups.
// MyBox extension of upstream v26.12.12.95-preview, which only tunes autoselect.
// Unset (0) values keep the MyBox defaults below; unlike upstream they never
// follow the global URL-test timeout/concurrency.
const (
	DefaultProbeTimeout     = 5 * time.Second
	DefaultProbeConcurrency = 6
	MinProbeTimeout         = 1 * time.Second
	MaxProbeTimeout         = 15 * time.Second
	MinProbeConcurrency     = 1
	MaxProbeConcurrency     = 16
	// The batch-level guard sits this far above the per-probe timeout, matching
	// the historical 5 s probe / 6 s guard pair.
	probeOverallSlack = 1 * time.Second
)

// Test hook; production always uses ProbeOutbound.
var probeOutboundFn = ProbeOutbound

type ProbeSettings struct {
	Timeout     time.Duration
	Concurrency int
}

// NewProbeSettings clamps configured values: timeout 1–15 s, concurrency 1–16;
// zero or negative means "use the default".
func NewProbeSettings(timeoutMs, concurrency int) ProbeSettings {
	var s ProbeSettings
	if timeoutMs > 0 {
		s.Timeout = min(max(time.Duration(timeoutMs)*time.Millisecond, MinProbeTimeout), MaxProbeTimeout)
	}
	if concurrency > 0 {
		s.Concurrency = min(max(concurrency, MinProbeConcurrency), MaxProbeConcurrency)
	}
	return s
}

func (s ProbeSettings) EffectiveTimeout() time.Duration {
	if s.Timeout > 0 {
		return s.Timeout
	}
	return DefaultProbeTimeout
}

func (s ProbeSettings) OverallTimeout() time.Duration {
	return s.EffectiveTimeout() + probeOverallSlack
}

func (s ProbeSettings) EffectiveConcurrency() int {
	if s.Concurrency > 0 {
		return s.Concurrency
	}
	return DefaultProbeConcurrency
}
