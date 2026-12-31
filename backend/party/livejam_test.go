package party

import (
	"math"
	"testing"
)

func TestToggleQueueVoteReordersUpcomingStably(t *testing.T) {
	ps := NewPlaybackState()
	cur := &Track{VideoId: "cur", Title: "Current"}
	a := &Track{VideoId: "a", Title: "Track A"}
	b := &Track{VideoId: "b", Title: "Track B"}
	c := &Track{VideoId: "c", Title: "Track C"}
	ps.SetTrack(nil, cur, 0, true, nil, nil)
	ps.SetQueue(nil, []*Track{cur, a, b, c}, 0)

	// Cannot vote on currently playing track.
	if _, _, _, ok := ps.ToggleQueueVote("m1", "cur"); ok {
		t.Fatalf("expected vote on currently playing track to be rejected")
	}

	voted, count, title, ok := ps.ToggleQueueVote("m1", "c")
	if !ok || !voted || count != 1 || title != "Track C" {
		t.Fatalf("unexpected vote result: voted=%v count=%d title=%q ok=%v", voted, count, title, ok)
	}
	if ps.Queue[1].VideoId != "c" {
		t.Fatalf("expected Track C to move to first upcoming slot, got %s", ps.Queue[1].VideoId)
	}

	// Second upvote on Track B ties with C; stable sort preserves original order? C is already before B.
	ps.ToggleQueueVote("m2", "b")
	if ps.Queue[1].VideoId != "c" || ps.Queue[2].VideoId != "b" {
		t.Fatalf("expected tie to preserve order [c, b, a], got [%s, %s, %s]",
			ps.Queue[1].VideoId, ps.Queue[2].VideoId, ps.Queue[3].VideoId)
	}

	// Removing vote drops C back below B.
	voted, count, _, ok = ps.ToggleQueueVote("m1", "c")
	if !ok || voted || count != 0 {
		t.Fatalf("expected unvote, got voted=%v count=%d ok=%v", voted, count, ok)
	}
	if ps.Queue[1].VideoId != "b" {
		t.Fatalf("expected Track B at front after unvoting C, got %s", ps.Queue[1].VideoId)
	}

	// Clearing member votes cleans up removed member's upvote.
	ps.ClearMemberVotes("m2")
	if ps.Queue[1].Votes != 0 || len(ps.Queue[1].VotedBy) != 0 {
		t.Fatalf("expected member vote cleared, got votes=%d votedBy=%v", ps.Queue[1].Votes, ps.Queue[1].VotedBy)
	}
}

func TestSetKaraokeSyncClampsAndSerializes(t *testing.T) {
	ps := NewPlaybackState()
	ps.SetKaraokeSync("Host", &KaraokeSyncState{
		Enabled:      true,
		VocalLevel:   1.8,
		LineIndex:    4,
		PositionMs:   42000,
		TrackVideoId: "abc123",
	})
	wire := ps.ToWire(1000)
	ks, ok := wire["karaoke"].(*KaraokeSyncState)
	if !ok || ks == nil {
		t.Fatalf("expected karaoke state in ToWire()")
	}
	if ks.VocalLevel != 1.0 {
		t.Fatalf("expected vocalLevel clamped to 1.0, got %f", ks.VocalLevel)
	}

	ps.SetKaraokeSync("Host", &KaraokeSyncState{
		Enabled:    true,
		VocalLevel: math.NaN(),
	})
	if ps.Karaoke.VocalLevel != 1.0 {
		t.Fatalf("expected NaN vocalLevel normalized to 1.0, got %f", ps.Karaoke.VocalLevel)
	}
}
