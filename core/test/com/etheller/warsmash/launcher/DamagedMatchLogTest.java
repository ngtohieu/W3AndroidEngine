package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The match history with its file damaged at every place in turn. */
class DamagedMatchLogTest {
	private static final int GAMES = 5;
	private static final String[] OLDER_COLUMNS = Arrays.copyOf(MatchLog.COLUMNS, 29);

	@TempDir
	File temp;
	private final List<String> told = new ArrayList<>();
	private File file;
	private File copy;

	@BeforeEach
	void listen() {
		LauncherLog.setSink((level, message, error) -> this.told.add(message));
		this.file = new File(this.temp, MatchLog.FILE);
		this.copy = new File(this.temp, MatchLog.FILE + ".bak");
	}

	@AfterEach
	void quiet() {
		LauncherLog.setSink((level, message, error) -> {
		});
	}

	private static MatchLog.Match match(final int number) {
		final MatchLog.Match match = new MatchLog.Match();
		match.time = 1700000000000L + (number * 1000);
		match.source = "custom";
		match.result = "victory";
		match.race = 2;
		match.map = "Maps/Test.w3x";
		match.mapName = "Test";
		match.seconds = 912;
		match.totalScore = 4410 + number;
		match.kind = "melee";
		match.opponents = "ai:normal:2:2";
		return match;
	}

	/** The games as they are read, each as it would be written. */
	private List<String> games() {
		final List<String> games = new ArrayList<>();
		for (final MatchLog.Match match : new MatchLog(this.temp).read()) {
			games.add(MatchLog.format(match));
		}
		return games;
	}

	private static List<String> written(final int count) {
		final List<String> games = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			games.add(MatchLog.format(match(i)));
		}
		return games;
	}

	/** The file as a version before the checksums wrote it, with nothing beside it. */
	private byte[] older() throws IOException {
		final StringBuilder text = new StringBuilder("#v4\n#columns\t" + String.join("\t", OLDER_COLUMNS) + "\n");
		for (final String line : written(GAMES)) {
			text.append(String.join("\t", Arrays.copyOf(line.split("\t", -1), OLDER_COLUMNS.length))).append('\n');
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	private byte[] current() throws IOException {
		for (int i = 0; i < GAMES; i++) {
			assertTrue(new MatchLog(this.temp).append(match(i)));
		}
		return Files.readAllBytes(this.file.toPath());
	}

	private static List<byte[]> damaged(final byte[] whole) {
		final List<byte[]> all = new ArrayList<>();
		for (int at = 0; at < whole.length; at++) {
			all.add(Arrays.copyOf(whole, at));
			all.add(Arrays.copyOf(Arrays.copyOf(whole, at), whole.length));
			for (final int flip : new int[] { 0x01, 0x02, 0x10, 0x80 }) {
				final byte[] changed = whole.clone();
				changed[at] ^= flip;
				all.add(changed);
			}
		}
		return all;
	}

	@Test
	void noDamageOfTheFileCostsAGameItsCopyHas() throws IOException {
		final byte[] whole = current();
		final byte[] kept = Files.readAllBytes(this.copy.toPath());
		for (final byte[] damaged : damaged(whole)) {
			Files.write(this.file.toPath(), damaged);
			assertEquals(written(GAMES), games(), () -> new String(damaged, StandardCharsets.UTF_8));
			assertArrayEquals(kept, Files.readAllBytes(this.copy.toPath()));
		}
		assertTrue(this.told.toString().contains("games are taken from its copy"));
	}

	@Test
	void aDamagedCopyCostsNothing() throws IOException {
		final byte[] whole = current();
		for (final byte[] damaged : damaged(whole)) {
			Files.write(this.copy.toPath(), damaged);
			assertEquals(written(GAMES), games(), () -> new String(damaged, StandardCharsets.UTF_8));
		}
	}

	@Test
	void theNextGameWritesBothFilesWholeAgainAndKeepsTheDamagedOne() throws IOException {
		final byte[] whole = current();
		for (int at = 0; at < whole.length; at += 7) {
			final byte[] cut = Arrays.copyOf(Arrays.copyOf(whole, at), whole.length);
			Files.write(this.file.toPath(), cut);
			assertTrue(new MatchLog(this.temp).append(match(GAMES)));
			assertEquals(written(GAMES + 1), games());
			assertArrayEquals(Files.readAllBytes(this.file.toPath()), Files.readAllBytes(this.copy.toPath()));
			Files.write(this.file.toPath(), whole);
			Files.write(this.copy.toPath(), whole);
		}
		assertTrue(new File(this.temp, MatchLog.FILE + ".unread").isFile());
	}

	@Test
	void aChangedByteInAnOlderLogCostsOneGameAtMost() throws IOException {
		final byte[] whole = older();
		final List<String> all = written(GAMES);
		for (int at = 0; at < whole.length; at++) {
			for (final int flip : new int[] { 0x01, 0x02, 0x10, 0x80 }) {
				final byte[] changed = whole.clone();
				changed[at] ^= flip;
				Files.write(this.file.toPath(), changed);
				final List<String> read = games();
				final List<String> left = new ArrayList<>(all);
				left.retainAll(read);
				final int place = at;
				assertTrue((left.size() >= (GAMES - 1)) && (read.size() <= GAMES), () -> read.size() + " games, " + left.size()
						+ " as they were, with byte " + place + " changed: " + new String(changed, StandardCharsets.UTF_8));
			}
		}
	}

	@Test
	void anOlderLogGetsItsChecksumsAndItsCopyWithTheNextGame() throws IOException {
		Files.write(this.file.toPath(), older());
		assertTrue(new MatchLog(this.temp).append(match(GAMES)));
		assertEquals(written(GAMES + 1), games());
		final byte[] whole = Files.readAllBytes(this.file.toPath());
		assertArrayEquals(whole, Files.readAllBytes(this.copy.toPath()));
		assertFalse(new File(this.temp, MatchLog.FILE + ".unread").exists());
		for (final byte[] damaged : damaged(whole)) {
			Files.write(this.file.toPath(), damaged);
			assertEquals(written(GAMES + 1), games());
		}
	}

	@Test
	void whatAnOlderLauncherAddsIsReadAndGetsItsChecksum() throws IOException {
		current();
		final String line = String.join("\t", Arrays.copyOf(MatchLog.format(match(GAMES)).split("\t", -1), OLDER_COLUMNS.length));
		Files.write(this.file.toPath(),
				("#columns\t" + String.join("\t", OLDER_COLUMNS) + "\n" + line + "\n").getBytes(StandardCharsets.UTF_8),
				java.nio.file.StandardOpenOption.APPEND);
		assertEquals(written(GAMES + 1), games());
		assertTrue(new MatchLog(this.temp).append(match(GAMES + 1)));
		assertEquals(written(GAMES + 2), games());
	}

	/** The copy is written first, then the log; the program or the power may end at each byte of either. */
	@Test
	void aWriteThatStopsAnywhereCostsNoEarlierGameAndTheGameIsLoggedOnceWhenGivenAgain() throws IOException {
		final MatchLog log = new MatchLog(this.temp);
		for (int i = 0; i < 2; i++) {
			assertTrue(log.append(match(i)));
		}
		final byte[] before = Files.readAllBytes(this.file.toPath());
		assertTrue(log.append(match(2)));
		final byte[] after = Files.readAllBytes(this.file.toPath());
		for (final boolean zeros : new boolean[] { false, true }) {
			for (int at = before.length; at <= after.length; at++) {
				final byte[] part = Arrays.copyOf(Arrays.copyOf(after, at), zeros ? after.length : at);
				for (final boolean copyDone : new boolean[] { false, true }) {
					Files.write(this.copy.toPath(), copyDone ? after : part);
					Files.write(this.file.toPath(), copyDone ? part : before);
					final String how = (copyDone ? "log" : "copy") + (zeros ? " zeros from " : " cut at ") + at;
					assertEquals(written(2), games().subList(0, 2), how);
					assertTrue(new MatchLog(this.temp).append(match(2)), how);
					assertEquals(written(3), games(), how);
					assertTrue(new MatchLog(this.temp).append(match(3)), how);
					assertEquals(written(4), games(), how);
				}
			}
		}
	}

	@Test
	void aGameGivenTwiceIsLoggedOnce() throws IOException {
		current();
		assertTrue(new MatchLog(this.temp).append(match(GAMES - 1)));
		assertEquals(written(GAMES), games());
	}

	@Test
	void aLogOfALaterVersionIsOnlyAddedTo() throws IOException {
		final String later = "#v9\n#columns\ttime\tsource\tresult\trace\tfuture\tcheck\n#note\nsomething else\n";
		Files.write(this.file.toPath(), later.getBytes(StandardCharsets.UTF_8));
		assertTrue(new MatchLog(this.temp).append(match(0)));
		assertTrue(new MatchLog(this.temp).append(match(1)));
		assertEquals(written(2), games());
		assertTrue(new String(Files.readAllBytes(this.file.toPath()), StandardCharsets.UTF_8).startsWith(later));
	}

	@Test
	void aLogThatIsGoneComesFromItsCopy() throws IOException {
		current();
		assertTrue(this.file.delete());
		assertEquals(written(GAMES), games());
		assertTrue(new MatchLog(this.temp).append(match(GAMES)));
		assertEquals(written(GAMES + 1), games());
		assertTrue(this.file.isFile());
	}
}
