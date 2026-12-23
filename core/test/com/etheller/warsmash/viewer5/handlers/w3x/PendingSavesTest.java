package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;

/** Saves asked for in one step, all made when it is over. */
class PendingSavesTest {
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final List<String> done = new ArrayList<>();

	PendingSavesTest() {
		TestObjects.set(this.viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		// A replay goes through the saves without writing a file.
		TestObjects.set(this.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
		this.viewer.setSaveGameListener((file, saved) -> this.done.add(file.name()));
	}

	@Test
	void aMapsSaveDoesNotReplaceThePlayers() {
		this.viewer.requestSaveGame(new FileHandle("player.w3z"));
		this.viewer.requestSaveGame(new FileHandle("map.w3z"));
		this.viewer.requestSaveGame(new FileHandle("player.w3z"));
		this.viewer.runAfterPendingSave(() -> this.done.add("next level"));
		MapViewerSaves.runPendingSaveRequests(this.viewer);
		assertEquals(Arrays.asList("player.w3z", "map.w3z", "next level"), this.done);
		MapViewerSaves.runPendingSaveRequests(this.viewer);
		assertEquals(3, this.done.size());
	}

	@Test
	void aLoadKeepsWhetherTheMapWantsTheScoreScreenFirst() {
		this.viewer.setLoadGameListener((file, byScript, showScoreScreen) -> this.done
				.add(file.name() + (byScript ? " by script" : "") + (showScoreScreen ? " after the score" : "")));
		this.viewer.requestLoadGame(new FileHandle("zone.w3z"), true, true);
		MapViewerSaves.runPendingSaveRequests(this.viewer);
		this.viewer.requestLoadGame(new FileHandle("zone.w3z"), true, false);
		MapViewerSaves.runPendingSaveRequests(this.viewer);
		this.viewer.requestLoadGame(new FileHandle("player.w3z"));
		MapViewerSaves.runPendingSaveRequests(this.viewer);
		assertEquals(Arrays.asList("zone.w3z by script after the score", "zone.w3z by script", "player.w3z"),
				this.done);
	}
}
