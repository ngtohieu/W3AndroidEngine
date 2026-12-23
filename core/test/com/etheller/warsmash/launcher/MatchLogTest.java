package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MatchLogTest {
	@TempDir
	File temp;

	private static MatchLog.Match match(final long time, final String result) {
		final MatchLog.Match match = new MatchLog.Match();
		match.time = time;
		match.source = "campaign";
		match.result = result;
		match.race = 2;
		match.map = "Maps/Campaign/Human01.w3x";
		match.mapName = "Chapter One";
		match.campaign = 3;
		match.seconds = 912;
		match.difficulty = "normal";
		match.totalScore = 4410;
		match.heroScore = 1000;
		match.unitScore = 2000;
		match.resourceScore = 1410;
		return match;
	}

	private String text() throws IOException {
		return new String(Files.readAllBytes(new File(this.temp, MatchLog.FILE).toPath()), StandardCharsets.UTF_8);
	}

	@Test
	void appendedGamesAreReadBackInOrder() {
		final MatchLog log = new MatchLog(this.temp);
		assertTrue(log.read().isEmpty());
		assertTrue(log.append(match(1000, "victory")));
		final MatchLog.Match second = match(2000, "defeat");
		second.totalScore = -1;
		second.heroScore = -1;
		second.unitScore = -1;
		second.resourceScore = -1;
		second.seconds = -1;
		second.campaign = -1;
		assertTrue(new MatchLog(this.temp).append(second));
		final List<MatchLog.Match> read = new MatchLog(this.temp).read();
		assertEquals(2, read.size());
		assertEquals(1000, read.get(0).time);
		assertEquals("victory", read.get(0).result);
		assertEquals(2, read.get(0).race);
		assertEquals("Chapter One", read.get(0).mapName);
		assertEquals(3, read.get(0).campaign);
		assertEquals(912, read.get(0).seconds);
		assertEquals(4410, read.get(0).totalScore);
		assertEquals(1410, read.get(0).resourceScore);
		assertTrue(read.get(0).hasScore());
		assertEquals("defeat", read.get(1).result);
		assertFalse(read.get(1).hasScore());
		assertEquals(-1, read.get(1).campaign);
	}

	@Test
	void headerNamesTheVersionAndTheColumns() throws IOException {
		new MatchLog(this.temp).append(match(1, "victory"));
		final String[] lines = text().split("\n");
		assertEquals("#v5", lines[0]);
		assertTrue(lines[1].startsWith("#columns\ttime\tsource\tresult\trace\t"));
		assertEquals(MatchLog.COLUMNS.length + 1, lines[1].split("\t").length);
		assertEquals(MatchLog.COLUMNS.length, lines[2].split("\t", -1).length);
	}

	@Test
	void theDoingOfTheScoreScreenAndTheOwnTeamAndColourSurvive() {
		final GameResult result = new GameResult();
		result.result = "victory";
		result.source = "custom";
		result.score = new GameResult.Score();
		result.score.heroesKilled = 4;
		result.score.unitsKilled = 57;
		result.score.unitsTrained = 68;
		result.score.structuresBuilt = 19;
		result.score.structuresRazed = 11;
		result.team = 0;
		result.color = 6;
		result.opponents.add(new GameResult.Opponent(GameResult.Opponent.AI, "insane", 3, 1, 4));
		new MatchLog(this.temp).append(MatchLog.Match.of(result, 1, 5));
		final MatchLog.Match read = new MatchLog(this.temp).read().get(0);
		assertEquals(4, read.heroesKilled);
		assertEquals(57, read.unitsKilled);
		assertEquals(68, read.unitsTrained);
		assertEquals(19, read.structuresBuilt);
		assertEquals(11, read.structuresRazed);
		assertEquals(0, read.team);
		assertEquals(6, read.color);
		assertEquals(4, read.opponentList().get(0).color);
		assertEquals("ai:insane:3:1:4", read.opponents);
	}

	private static final String NL = "\n";

	@Test
	void anOlderLogWithoutTheNewColumnsReadsThemAsNotTold() {
		final MatchLog.Match old = MatchLog.parseText("#v3" + NL + "#columns\ttime\tsource\tresult\trace\topponents" + NL
				+ "10\tcustom\tvictory\t3\tai:normal:1:1" + NL).get(0);
		assertEquals(-1, old.heroesKilled);
		assertEquals(-1, old.team);
		assertEquals(-1, old.opponentList().get(0).color);
	}

	@Test
	void tabsLineBreaksAndBackslashesInTextSurvive() {
		final MatchLog.Match odd = match(5, "victory");
		odd.mapName = "A\tB\nC\r\\D\\n";
		odd.customCampaign = "x\\";
		new MatchLog(this.temp).append(odd);
		final List<MatchLog.Match> read = new MatchLog(this.temp).read();
		assertEquals(1, read.size());
		assertEquals("A\tB\nC\r\\D\\n", read.get(0).mapName);
		assertEquals("x\\", read.get(0).customCampaign);
	}

	@Test
	void olderStatisticsAreTakenOverOnceWithoutScores() throws IOException {
		Files.write(new File(this.temp, "stats").toPath(),
				"1700000000000\tvictory\t1\n1700000100000\tdefeat\t0\n".getBytes(StandardCharsets.UTF_8));
		final MatchLog log = new MatchLog(this.temp);
		List<MatchLog.Match> read = log.read();
		assertEquals(2, read.size());
		assertEquals("custom", read.get(0).source);
		assertEquals("victory", read.get(0).result);
		assertEquals(1, read.get(0).race);
		assertTrue(read.get(0).legacy());
		assertFalse(read.get(0).hasScore());
		assertEquals(1700000100000L, read.get(1).time);
		log.append(match(1700000200000L, "victory"));
		read = new MatchLog(this.temp).read();
		assertEquals(3, read.size());
		assertFalse(read.get(2).legacy());
		assertTrue(new File(this.temp, "stats").isFile());
	}

	@Test
	void migrationKeepsLinesBeforeTheFirstGameAndDoesNotRepeat() throws IOException {
		Files.write(new File(this.temp, "stats").toPath(), "5\tvictory\t2\nbroken\n".getBytes(StandardCharsets.UTF_8));
		new MatchLog(this.temp).append(match(9, "defeat"));
		Files.write(new File(this.temp, "stats").toPath(), "6\tvictory\t2\n".getBytes(StandardCharsets.UTF_8),
				StandardOpenOption.APPEND);
		final List<MatchLog.Match> read = new MatchLog(this.temp).read();
		assertEquals(2, read.size());
		assertEquals(5, read.get(0).time);
		assertEquals(9, read.get(1).time);
	}

	@Test
	void aLineCutOffAtTheEndIsSkippedAndTheNextGameStartsAFreshLine() throws IOException {
		final MatchLog log = new MatchLog(this.temp);
		log.append(match(1, "victory"));
		final String cut = MatchLog.format(match(2, "defeat"));
		Files.write(new File(this.temp, MatchLog.FILE).toPath(),
				cut.substring(0, cut.length() - 12).getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
		List<MatchLog.Match> read = log.read();
		assertEquals(1, read.size());
		log.append(match(3, "tie"));
		read = log.read();
		assertEquals(2, read.size());
		assertEquals(1, read.get(0).time);
		assertEquals(3, read.get(1).time);
	}

	@Test
	void aDamagedLineInTheMiddleCostsOnlyThatGame() throws IOException {
		final MatchLog log = new MatchLog(this.temp);
		log.append(match(1, "victory"));
		Files.write(new File(this.temp, MatchLog.FILE).toPath(), "not a game\n".getBytes(StandardCharsets.UTF_8),
				StandardOpenOption.APPEND);
		Files.write(new File(this.temp, MatchLog.FILE).toPath(),
				"1\tx\tvictory\tnotanumber\t\t\t\t\t\t\t\t\t\t\t\n".getBytes(StandardCharsets.UTF_8),
				StandardOpenOption.APPEND);
		log.append(match(2, "defeat"));
		assertEquals(2, log.read().size());
	}

	@Test
	void anOlderHeaderWithFewerColumnsAndANewerOneWithMoreAreRead() throws IOException {
		final String old = "#v3\n#columns\ttime\tsource\tresult\trace\n10\tcustom\tvictory\t3\n";
		Files.write(new File(this.temp, MatchLog.FILE).toPath(), old.getBytes(StandardCharsets.UTF_8));
		final MatchLog log = new MatchLog(this.temp);
		List<MatchLog.Match> read = log.read();
		assertEquals(1, read.size());
		assertEquals(3, read.get(0).race);
		assertEquals("", read.get(0).mapName);
		assertFalse(read.get(0).hasScore());
		final String newer = "#v3\n#columns\ttime\tsource\tresult\trace\tkind\tfuture\n11\tcustom\tdefeat\t1\tmelee\tz\n";
		Files.write(new File(this.temp, MatchLog.FILE).toPath(), newer.getBytes(StandardCharsets.UTF_8));
		read = log.read();
		assertEquals(1, read.size());
		assertEquals("defeat", read.get(0).result);
	}

	@Test
	void recordedGameResultCarriesTheScoreAndNotesNothingWhenItNeverStarted() {
		final Profiles profiles = new Profiles(null, null, this.temp);
		final GameResult result = new GameResult();
		result.result = "victory";
		result.source = "campaign";
		result.profile = "Anna";
		result.campaign = 4;
		result.map = "m.w3x";
		result.seconds = 600;
		result.score = new GameResult.Score();
		result.score.totalScore = 77;
		result.finished = 123;
		profiles.recordMatch(result, 1);
		final GameResult error = new GameResult();
		error.result = "error";
		error.source = "custom";
		error.profile = "Anna";
		profiles.recordMatch(error, 0);
		final GameResult exit = new GameResult();
		exit.result = "exit";
		exit.source = "custom";
		exit.profile = "Anna";
		profiles.recordMatch(exit, 0);
		final List<MatchLog.Match> read = new MatchLog(Profiles.folder(this.temp, "Anna")).read();
		assertEquals(1, read.size());
		assertEquals(123, read.get(0).time);
		assertEquals(4, read.get(0).campaign);
		assertEquals(77, read.get(0).totalScore);
		assertEquals(1, read.get(0).race);
	}

	private static String oldLog() {
		return "#v3\n#columns\ttime\tsource\tresult\trace\tmap\tmapName\tcampaign\tcustomCampaign\tseconds\tdifficulty\ttotalScore"
				+ "\theroScore\tunitScore\tresourceScore\tflags\n"
				+ "1000\tcustom\tvictory\t2\ta.w3x\tA\t\t\t600\tnormal\t10\t1\t2\t3\t\n";
	}

	@Test
	void theNewColumnsComeBack() {
		final GameResult.Opponent ai = new GameResult.Opponent(GameResult.Opponent.AI, "normal", 2, 2);
		final GameResult result = new GameResult();
		result.result = "victory";
		result.source = LaunchRequest.SOURCE_CUSTOM;
		result.map = "Maps\\(2)Test.w3x";
		result.kind = GameResult.KIND_MELEE;
		result.mapKey = "(2)Test.w3x";
		result.mapHash = "0011223344556677";
		result.opponents.add(ai);
		result.opponents.add(new GameResult.Opponent(GameResult.Opponent.HUMAN, "", 4, 1));
		result.actions = 930;
		result.cheat = true;
		result.saveLoaded = true;
		result.observer = false;
		result.replay = "C:\\Save\\Replay\\LastReplay.wsr";
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 2, 5000)));
		final MatchLog.Match read = new MatchLog(this.temp).read().get(0);
		assertEquals("melee", read.kind);
		assertEquals("(2)Test.w3x", read.mapKey);
		assertEquals("0011223344556677", read.mapHash);
		assertEquals("ai:normal:2:2,human::4:1", read.opponents);
		assertEquals(2, read.opponentList().size());
		assertEquals("human", read.opponentList().get(1).controller);
		assertEquals(930, read.actions);
		assertEquals("cheat,saveLoaded,replay", read.flags);
		assertTrue(read.hasFlag(MatchLog.FLAG_CHEAT));
		assertTrue(read.hasFlag(MatchLog.FLAG_SAVE_LOADED));
		assertTrue(read.hasFlag(MatchLog.FLAG_REPLAY));
		assertFalse(read.hasFlag(MatchLog.FLAG_OBSERVER));
		assertEquals("LastReplay.wsr", read.replay);
	}

	@Test
	void theRaceChosenInTheLobbyIsKeptApartFromTheRaceDrawn() throws IOException {
		final GameResult result = new GameResult();
		result.result = "victory";
		result.chosenRace = 0;
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 3, 10)));
		result.chosenRace = 4;
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 4, 20)));
		// A campaign does not tell: the column is empty and reads as not told.
		result.chosenRace = -1;
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 1, 30)));
		final List<MatchLog.Match> read = new MatchLog(this.temp).read();
		assertEquals(3, read.size());
		assertEquals(3, read.get(0).race);
		assertEquals(0, read.get(0).chosenRace);
		assertEquals(4, read.get(1).chosenRace);
		assertEquals(-1, read.get(2).chosenRace);
		assertTrue(text().contains("\tchosenRace\t"));
	}

	@Test
	void theLogHasOneReaderAndTheProgressTakesItsGames() {
		final GameResult.Opponent ai = new GameResult.Opponent(GameResult.Opponent.AI, "insane", 2, 2);
		final GameResult result = new GameResult();
		result.result = "victory";
		result.source = LaunchRequest.SOURCE_CUSTOM;
		result.kind = GameResult.KIND_MELEE;
		result.opponents.add(ai);
		result.opponents.add(new GameResult.Opponent(GameResult.Opponent.HUMAN, "", 4, 1));
		result.chosenRace = 0;
		result.cheat = true;
		final MatchLog log = new MatchLog(this.temp);
		assertTrue(log.append(MatchLog.Match.of(result, 3, 10)));
		final List<ProfileGame> games = ProfileGame.read(log.file(), null);
		assertEquals(1, games.size());
		assertEquals(3, games.get(0).race);
		assertEquals(0, games.get(0).chosenRace);
		assertEquals(java.util.Arrays.asList("ai:insane", "human"), games.get(0).opponents);
		assertTrue(games.get(0).cheat);
		assertEquals(ProfileGame.KIND_MELEE, games.get(0).kind);
		assertEquals(games.get(0).opponents, ProfileGame.of(log.read(), null).get(0).opponents);
		assertTrue(ProfileGame.read(new File(this.temp, "none.tsv"), null).isEmpty());
	}

	@Test
	void aGameWithoutMarksHasNoFlagsAndNoActions() {
		final GameResult result = new GameResult();
		result.result = "defeat";
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 1, 7)));
		final MatchLog.Match read = new MatchLog(this.temp).read().get(0);
		assertEquals("", read.flags);
		assertEquals("", read.opponents);
		assertEquals(-1, read.actions);
		assertFalse(read.hasFlag(MatchLog.FLAG_CHEAT));
	}

	@Test
	void aLogOfFewerColumnsStaysReadableAndTakesGamesWithAllOfThem() throws IOException {
		Files.write(new File(this.temp, MatchLog.FILE).toPath(), oldLog().getBytes(StandardCharsets.UTF_8));
		final MatchLog.Match old = new MatchLog(this.temp).read().get(0);
		assertEquals(1000, old.time);
		assertEquals(10, old.totalScore);
		assertEquals("", old.kind);
		assertEquals("", old.opponents);
		assertEquals(-1, old.actions);
		final GameResult result = new GameResult();
		result.result = "victory";
		result.kind = GameResult.KIND_CUSTOM;
		result.actions = 55;
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 3, 2000)));
		assertTrue(new MatchLog(this.temp).append(MatchLog.Match.of(result, 3, 3000)));
		final List<MatchLog.Match> read = new MatchLog(this.temp).read();
		assertEquals(3, read.size());
		assertEquals(10, read.get(0).totalScore);
		assertEquals("custom", read.get(1).kind);
		assertEquals(55, read.get(2).actions);
		assertEquals(-1, read.get(0).chosenRace);
		// The older game is written again with the columns of this version, which are named once.
		assertEquals(1, text().split("#columns", -1).length - 1);
	}

	/** The log grows at its end, so damage there costs the last game and never one before or after it. */
	@Test
	void theResults() throws IOException {
		final MatchLog log = new MatchLog(this.temp);
		assertTrue(log.append(match(1, "victory")));
		assertTrue(log.append(match(2, "victory")));
		final byte[] two = Files.readAllBytes(log.file().toPath());
		assertTrue(log.append(match(3, "victory")));
		final byte[] three = Files.readAllBytes(log.file().toPath());
		for (final boolean zeros : new boolean[] { false, true }) {
			for (int at = two.length; at < three.length; at++) {
				final byte[] damaged = Arrays.copyOf(three, at);
				Files.write(log.file().toPath(), zeros ? Arrays.copyOf(damaged, three.length) : damaged);
				assertTrue(log.append(match(4, "victory")));
				final StringBuilder times = new StringBuilder();
				for (final MatchLog.Match match : log.read()) {
					times.append(match.time);
				}
				assertEquals("124", times.toString().replace("3", ""), (zeros ? "zeros from " : "cut at ") + at);
			}
		}
	}

	@Test
	void aDamagedLineOfTheResultsCostsThatGameOnly() throws IOException {
		final MatchLog log = new MatchLog(this.temp);
		log.append(match(1, "victory"));
		log.append(match(2, "victory"));
		final byte[] bytes = Files.readAllBytes(log.file().toPath());
		bytes[bytes.length - 3] = (byte) 0xFF;
		Files.write(log.file().toPath(), bytes);
		assertTrue(log.append(match(3, "victory")));
		assertEquals(3, log.read().get(log.read().size() - 1).time);
	}

	@Test
	void aDamagedLineOfTheStatisticsCostsThatGameOnly() throws IOException {
		final File folder = new File(this.temp, "Player");
		folder.mkdirs();
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		bytes.write("1\tvictory\t1\n2\tvictory\tx\n".getBytes(StandardCharsets.UTF_8));
		bytes.write(new byte[] { (byte) 0xFF, '\n' });
		bytes.write("4\tdefeat\t1\n".getBytes(StandardCharsets.UTF_8));
		Files.write(new File(this.temp, "Player/stats").toPath(), bytes.toByteArray());
		final Profiles profiles = new Profiles(null, null, this.temp);
		assertArrayEquals(new int[] { 2, 1 }, profiles.statistics("Player", 5)[1]);
		// The log takes them over, and a new game follows them.
		final MatchLog log = new MatchLog(folder);
		assertTrue(log.append(match(5, "victory")));
		assertEquals(3, log.read().size());
	}
}
