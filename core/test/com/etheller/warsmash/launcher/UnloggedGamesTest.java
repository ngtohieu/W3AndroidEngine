package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A game is in the match history once, wherever the program ended after the game. */
class UnloggedGamesTest {
	@TempDir
	File temp;

	private static GameResult won(final long finished) {
		final GameResult result = new GameResult();
		result.result = "victory";
		result.source = LaunchRequest.SOURCE_CAMPAIGN;
		result.profile = "Anna";
		result.map = "Maps/One.w3x";
		result.finished = finished;
		return result;
	}

	private File left(final GameResult result) throws IOException {
		final File file = new File(this.temp, "launcher-result.json");
		Files.write(file.toPath(), result.toJson().getBytes(StandardCharsets.UTF_8));
		return file;
	}

	/** A start of the launcher that ends after so many steps of logging the games. */
	private void start(final Profiles profiles, final int steps) {
		final UnloggedGames games = new UnloggedGames(this.temp);
		int step = 0;
		for (final GameResult result : games.games()) {
			if (step++ >= steps) {
				return;
			}
			assertTrue(profiles.recordMatch(result, 1));
			if (step++ >= steps) {
				return;
			}
			games.logged(result);
		}
	}

	@Test
	void aGameIsLoggedOnceWhereverTheProgramEnds() throws IOException {
		for (int steps = 0; steps < 5; steps++) {
			final Profiles profiles = new Profiles(null, null, new File(this.temp, "Save" + steps));
			final File file = left(won(1000));
			assertEquals("victory", new UnloggedGames(this.temp).take(file).result);
			assertFalse(file.exists());
			new UnloggedGames(this.temp).take(left(won(2000)));
			start(profiles, steps);
			start(new Profiles(null, null, new File(this.temp, "Save" + steps)), 9);
			assertEquals(2, profiles.matches("Anna").size(), "ended after " + steps);
			assertEquals(1000, profiles.matches("Anna").get(0).time);
			assertTrue(new UnloggedGames(this.temp).games().isEmpty());
		}
	}

	@Test
	void aProgramClosedOrAReplayLeavesNothingToLog() throws IOException {
		final GameResult exit = won(1);
		exit.result = "exit";
		assertEquals("exit", new UnloggedGames(this.temp).take(left(exit)).result);
		final GameResult replay = won(2);
		replay.source = LaunchRequest.SOURCE_REPLAY;
		new UnloggedGames(this.temp).take(left(replay));
		final File broken = new File(this.temp, "launcher-result.json");
		Files.write(broken.toPath(), "{\"resu".getBytes(StandardCharsets.UTF_8));
		assertNull(new UnloggedGames(this.temp).take(broken));
		assertNull(new UnloggedGames(this.temp).take(broken));
		assertEquals(0, this.temp.list().length);
	}

	/** A disk that gives no file, moves none or neither until it is well again. */
	private static final class IllDisk extends UnloggedGames.Disk {
		boolean reads;
		boolean moves;

		IllDisk(final boolean reads, final boolean moves) {
			this.reads = reads;
			this.moves = moves;
		}

		@Override
		byte[] read(final File file) throws IOException {
			if (!this.reads) {
				throw new IOException("not now");
			}
			return super.read(file);
		}

		@Override
		void move(final File from, final File to) throws IOException {
			if (!this.moves) {
				throw new IOException("not now");
			}
			super.move(from, to);
		}
	}

	@Test
	void aResultTheDiskDoesNotGiveOrMoveNowIsNotLost() throws IOException {
		for (final boolean reads : new boolean[] { true, false }) {
			for (final boolean moves : new boolean[] { true, false }) {
				final IllDisk disk = new IllDisk(reads, moves);
				final UnloggedGames games = new UnloggedGames(this.temp, disk);
				final File file = left(won(1000));
				assertEquals(reads, games.take(file) != null);
				assertEquals(!reads && !moves, file.exists());
				if (!reads) {
					assertTrue(games.games().isEmpty());
				}
				disk.reads = true;
				disk.moves = true;
				if (file.exists()) {
					assertEquals("victory", games.take(file).result);
				}
				assertEquals(1, games.games().size(), "reads " + reads + " moves " + moves);
				assertEquals(1, games.games().size());
				games.logged(games.games().get(0));
				assertEquals(0, this.temp.list().length);
			}
		}
	}

	/** A file where the profile's folder should be stands for a disk that takes nothing. */
	@Test
	void aGameTheDiskDidNotTakeGoesWithTheNextOne() throws IOException {
		final Profiles profiles = new Profiles(null, null, new File(this.temp, "Save"));
		final File folder = new File(this.temp, "Save/Anna");
		folder.getParentFile().mkdirs();
		assertTrue(folder.createNewFile());
		assertFalse(profiles.recordMatch(won(1000), 1));
		assertTrue(folder.delete());
		assertTrue(profiles.recordMatch(won(2000), 1));
		assertEquals(2, profiles.matches("Anna").size());
		assertEquals(1000, profiles.matches("Anna").get(0).time);
	}
}
