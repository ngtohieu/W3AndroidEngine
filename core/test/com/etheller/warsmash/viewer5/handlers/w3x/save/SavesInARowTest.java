package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;

/** Saves and loads asked for faster than the files are written, by the player, the script and as checkpoints. */
class SavesInARowTest {
	@TempDir
	Path folder;

	private FileHandle file(final String name) {
		return new FileHandle(this.folder.resolve(name).toFile());
	}

	private static SavingViewer viewer(final ContinuedGame game) {
		final SavingViewer viewer = SavedGameLoadTest.viewer(game);
		TestObjects.set(viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		return viewer;
	}

	private static float time(final ContinuedGame game) {
		return game.game.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME;
	}

	/** A write before the ones to come, which takes until the latch opens. */
	private void holdWriting(final CountDownLatch latch) {
		CSaveStorage.writeInBackground(file("slow.tmpsave"), out -> {
			try {
				latch.await(20, TimeUnit.SECONDS);
			}
			catch (final InterruptedException e) {
				throw new IOException(e);
			}
		});
	}

	private static void openSoon(final CountDownLatch latch) {
		final Thread opener = new Thread(() -> {
			try {
				Thread.sleep(300);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			latch.countDown();
		});
		opener.setDaemon(true);
		opener.start();
	}

	@Test
	void whatWasSavedInTheSameStepIsLoaded() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		game.playTo(100);
		final SavingViewer viewer = viewer(game);
		final FileHandle zone = file("zone.w3z");
		viewer.requestSaveGame(zone);
		viewer.makeRequests();
		SavingViewer.finishWriting();
		game.playTo(200);
		final CountDownLatch latch = new CountDownLatch(1);
		holdWriting(latch);
		final List<String> loads = new ArrayList<>();
		viewer.setLoadGameListener((file, byScript, showScoreScreen) -> {
			try {
				loads.add(file.name() + " " + byScript + " " + SavedGame.loadability(file) + " "
						+ SavedGame.readHeader(file).gameTime);
			}
			catch (final IOException e) {
				loads.add(e.toString());
			}
		});
		viewer.requestSaveGame(zone);
		viewer.requestLoadGame(zone, true, false);
		openSoon(latch);
		viewer.makeRequests();
		assertEquals(1, loads.size());
		assertEquals("zone.w3z true LOADABLE " + time(game), loads.get(0));
		game.close();
	}

	@Test
	void theLastOfManySavesOfOneNameStays() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		final SavingViewer viewer = viewer(game);
		float last = 0;
		for (int i = 1; i <= 12; i++) {
			game.playTo(100 + (i * 3));
			viewer.requestSaveGame(file("quick.w3z"));
			viewer.requestSaveGame(file("map" + (i % 3) + ".w3z"));
			viewer.requestSaveGame(file("quick.w3z"));
			viewer.makeRequests();
			last = time(game);
		}
		SavingViewer.finishWriting();
		final String[] names = this.folder.toFile().list();
		Arrays.sort(names);
		assertArrayEquals(new String[] { "map0.w3z", "map1.w3z", "map2.w3z", "quick.w3z" }, names);
		assertEquals(last, SavedGame.readHeader(file("quick.w3z")).gameTime);
		for (final String name : names) {
			assertEquals(SavedGame.Loadability.LOADABLE, SavedGame.wholeLoadability(file(name), null), name);
		}
		game.close();
	}

	@Test
	void twoCheckpointsOfOneStepKeepTheLimit() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		game.playTo(50);
		final SavingViewer viewer = viewer(game);
		final CheckpointSaves checkpoints = viewer.checkpoints();
		checkpoints.setMax(1);
		for (final String name : new String[] { "one.w3z", "two.w3z" }) {
			viewer.requestSaveGame(file(name));
			checkpoints.record(file(name));
		}
		viewer.makeRequests();
		SavingViewer.finishWriting();
		assertTrue(new File(this.folder.toFile(), "two.w3z").exists());
		assertFalse(Files.exists(this.folder.resolve("one.w3z")), "one checkpoint more than the map allows");
		game.close();
	}
}
