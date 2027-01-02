package libcore

import (
	"testing"

	box "github.com/sagernet/sing-box"
)

// Upstream 4d81fe0e (v27.1.1.1-preview) regression test, plus the MyBox
// SupportsStrategyMemberRemoval guard (patch 62).
func TestRemoveStrategyMembersAcrossGroups(t *testing.T) {
	ctx, opts, err := parseCandidate(`{"outbounds":[
		{"type":"direct","tag":"one"},{"type":"direct","tag":"two"},
		{"type":"autoselect","tag":"main","outbounds":["one","two"]},
		{"type":"autoselect","tag":"other","outbounds":["two","one"]},
		{"type":"autoselect","tag":"separate","outbounds":["two"]},
		{"type":"urltest","tag":"least","outbounds":["one","two"]}
	]}`)
	if err != nil {
		t.Fatal(err)
	}
	b, err := box.New(box.Options{Context: ctx, Options: *opts})
	if err != nil {
		t.Fatal(err)
	}
	defer b.Close()
	instance := &BoxInstance{Box: b}
	if !instance.SupportsStrategyMemberRemoval("main") || instance.SupportsStrategyMemberRemoval("least") ||
		instance.SupportsStrategyMemberRemoval("one") || instance.SupportsStrategyMemberRemoval("missing") {
		t.Fatal("unexpected live-removal support result")
	}
	if !instance.PinGroupOutbound("main", "one") || instance.RemoveStrategyMembers("malformed") ||
		!instance.RemoveStrategyMembers(`["one"]`) {
		t.Fatal("unexpected membership update result")
	}
	for _, group := range []string{"main", "other", "separate"} {
		snap := instance.resolveStrategyController(group).GroupSnapshot()
		if snap.TotalCount != 1 || snap.ActiveTag != "two" || snap.PinnedTag != "" {
			t.Fatalf("%s: %+v", group, snap)
		}
	}
	if _, ok := b.Outbound().Outbound("one"); !ok {
		t.Fatal("removed unrelated route target")
	}
}
