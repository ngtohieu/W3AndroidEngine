package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** A game that ends leaves, also when its replay cannot be put where replays are kept. */
class ReplayRecordingTest {
	@AfterEach
	void restoreDisk() {
		CGameCache.setDisk(null);
	}

	private static ReplayRecording recording(final FileHandle written, final FileHandle target) throws IOException {
		return recording(TestObjects.allocate(CSimulation.class), written, target);
	}

	private static ReplayRecording recording(final CSimulation game, final FileHandle written,
			final FileHandle target) throws IOException {
		return new ReplayRecording(game, header(), written, target,
				ChecksumSteps.whole(16, CSimulation::getGameTurnTick), null);
	}

	private static CReplayHeader header() {
		return new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 0x1234abcd, 4096,
				0x5eed, 1L, 1337, 0, 1.0f, CMapDifficulty.NORMAL, 16, Collections.emptyList(), null);
	}

	@Test
	void aFinishedReplayMovesToItsPlace(@TempDir final Path dir) throws IOException {
		final FileHandle written = new FileHandle(dir.resolve("Replay/TempReplay.wsr").toFile());
		final FileHandle target = new FileHandle(dir.resolve("Replay/LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(written, target);
		recording.gameEnded();
		recording.close();
		assertTrue(target.exists());
		assertFalse(written.exists());
		assertTrue(recording.isSaved());
	}

	/** Two programs that share the folder: the second must not write into, or move away, the replay of the first. */
	@Test
	void anotherGameRecordedAtTheSameTimeHasAFileOfItsOwn(@TempDir final Path dir) throws IOException {
		final com.badlogic.gdx.Files filesBefore = Gdx.files;
		final java.io.File rootBefore = StorageRoot.root();
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(dir.toFile());
		try {
			final FileHandle folder = GameReplays.folder();
			final ReplayRecording first = temporaryRecording(folder.child("First.wsr"));
			final ReplayRecording second = temporaryRecording(folder.child("Second.wsr"));
			assertArrayEquals(new String[] { "TempReplay 2.wsr", "TempReplay.wsr" }, replays(folder));
			second.gameEnded();
			second.close();
			assertArrayEquals(new String[] { "Second.wsr", "TempReplay.wsr" }, replays(folder));
			first.gameEnded();
			first.close();
			assertTrue(first.isSaved());
			assertArrayEquals(new String[] { "First.wsr", "Second.wsr" }, replays(folder));
			// what a cut off game left is written over by the next one
			Files.write(folder.child("TempReplay.wsr").file().toPath(), new byte[] { 1 });
			final ReplayRecording next = temporaryRecording(folder.child("First.wsr"));
			assertArrayEquals(new String[] { "First.wsr", "Second.wsr", "TempReplay.wsr" }, replays(folder));
			next.gameEnded();
			next.close();
			assertTrue(folder.child("First.wsr").length() > 1);
		}
		finally {
			StorageRoot.set(rootBefore);
			Gdx.files = filesBefore;
		}
	}

	private static String[] replays(final FileHandle folder) {
		return java.util.Arrays.stream(folder.file().list()).filter(name -> name.endsWith(".wsr")).sorted()
				.toArray(String[]::new);
	}

	private static ReplayRecording temporaryRecording(final FileHandle target) throws IOException {
		return GameReplays.record(TestObjects.allocate(CSimulation.class), header(), null, target,
				SimulationChecksum.sliced(16));
	}

	/** Save Replay under a name that is taken: a full disk must leave the replay that had it. */
	@Test
	void aSavedReplayReplacesTheOldOneWhole(@TempDir final Path dir) throws IOException {
		final com.badlogic.gdx.Files filesBefore = Gdx.files;
		final java.io.File rootBefore = StorageRoot.root();
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(dir.toFile());
		try {
			final FileHandle folder = GameReplays.folder();
			final ReplayRecording recording = recording(folder.child("TempReplay.wsr"), folder.child("LastReplay.wsr"));
			recording.gameEnded();
			final Path old = Files.write(folder.child("Mine" + GameReplays.EXTENSION).file().toPath(), new byte[] { 1 });
			final Path witness = Files.createLink(dir.resolve("witness"), old);
			assertTrue(recording.saveAs("Mine").exists());
			assertTrue(Files.size(old) > 1);
			assertArrayEquals(new byte[] { 1 }, Files.readAllBytes(witness));
		}
		finally {
			StorageRoot.set(rootBefore);
			Gdx.files = filesBefore;
		}
	}

	@Test
	void aReplayThatCannotBeMovedIsLostAndTheGameStillCloses(@TempDir final Path dir) throws IOException {
		final FileHandle written = new FileHandle(dir.resolve("Replay/TempReplay.wsr").toFile());
		// The place of replays is behind a file, so nothing can be written there.
		final Path blocked = Files.write(dir.resolve("blocked"), new byte[] { 1 });
		final FileHandle target = new FileHandle(blocked.resolve("LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(written, target);
		recording.gameEnded();
		assertDoesNotThrow(recording::close);
		assertFalse(recording.isSaved());
		assertNull(recording.keptFile());
		assertNull(recording.saveAs("copy"));
		assertFalse(written.exists());
	}

	/** A disk that takes so many bytes and no more. */
	private static final class FullDisk extends FileHandle {
		private final int room;

		private FullDisk(final Path file, final int room) {
			super(file.toFile());
			this.room = room;
		}

		@Override
		public OutputStream write(final boolean append) {
			return new FilterOutputStream(super.write(append)) {
				private int left = FullDisk.this.room;

				@Override
				public void write(final byte[] bytes, final int from, final int length) throws IOException {
					this.out.write(bytes, from, Math.min(length, this.left));
					this.left -= Math.min(length, this.left);
					if (this.left == 0) {
						throw new IOException("No space left on device");
					}
				}
			};
		}
	}

	private static ReplayRecording play(final CSimulation game, final ReplayRecording recording) {
		for (int step = 1; step <= 4000; step++) {
			game.getPlayerCommandLog().add(step - 1, step % 8, new byte[] { 1, (byte) (step * 31), (byte) (step * 7), 4 });
			TestObjects.set(game, "gameTurnTick", step);
			recording.localInt(step * 17);
			recording.afterStep();
		}
		recording.gameEnded();
		recording.close();
		return recording;
	}

	@Test
	void aRecordingCutByAFullDiskIsNotTheReplayBeforeIt(@TempDir final Path dir) throws IOException {
		final Path written = dir.resolve("TempReplay.wsr");
		final Path target = Files.write(dir.resolve("LastReplay.wsr"), new byte[] { 1 });
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final ReplayRecording whole = play(game,
				recording(game, new FileHandle(written.toFile()), new FileHandle(dir.resolve("Whole.wsr").toFile())));
		assertTrue(whole.isSaved());
		final int size = (int) Files.size(dir.resolve("Whole.wsr"));
		final CReplay all = GameReplays.load(new FileHandle(dir.resolve("Whole.wsr").toFile()));
		assertTrue(all.isComplete());
		assertEquals(4000, all.getCommands().size());

		for (final int room : new int[] { size / 3, (size * 4) / 5, size - 1 }) {
			final CSimulation other = TestObjects.allocate(CSimulation.class);
			final ReplayRecording cut = play(other,
					recording(other, new FullDisk(written, room), new FileHandle(target.toFile())));
			assertFalse(cut.isSaved(), "room for " + room);
			assertNull(cut.keptFile());
			assertNull(cut.saveAs("copy"));
			assertArrayEquals(new byte[] { 1 }, Files.readAllBytes(target));
			final CReplay left = GameReplays.load(new FileHandle(written.toFile()));
			assertTrue(left.getLastTick() > (3600 * (long) room) / size - 400, room + ": " + left.getLastTick());
			assertEquals(left.getLastTick(), left.getCommands().size());
		}
	}

	/** A write that takes as long as it likes. */
	@Test
	void aSlowDiskHoldsUpNoStep(@TempDir final Path dir) throws Exception {
		final CountDownLatch disk = new CountDownLatch(1);
		final AtomicInteger waiting = new AtomicInteger();
		final FileHandle written = new FileHandle(dir.resolve("TempReplay.wsr").toFile()) {
			@Override
			public OutputStream write(final boolean append) {
				return new FilterOutputStream(super.write(append)) {
					private boolean headerWritten;

					@Override
					public void write(final byte[] bytes, final int from, final int length) throws IOException {
						if (this.headerWritten) {
							waiting.incrementAndGet();
							try {
								disk.await();
							}
							catch (final InterruptedException e) {
								throw new IOException(e);
							}
						}
						this.headerWritten = true;
						this.out.write(bytes, from, length);
					}
				};
			}
		};
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final FileHandle target = new FileHandle(dir.resolve("LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(game, written, target);
		final Thread played = new Thread(() -> play(game, recording));
		played.start();
		final long deadline = System.nanoTime() + 5_000_000_000L;
		while ((game.getGameTurnTick() < 4000) && (System.nanoTime() < deadline)) {
			Thread.sleep(5);
		}
		final int reached = game.getGameTurnTick();
		disk.countDown();
		played.join();
		assertEquals(4000, reached, "steps made while the first write waited");
		assertTrue(waiting.get() > 0);
		assertTrue(recording.isSaved());
		assertEquals(4000, GameReplays.load(target).getCommands().size());
	}
}
