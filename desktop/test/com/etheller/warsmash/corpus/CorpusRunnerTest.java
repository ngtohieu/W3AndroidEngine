package com.etheller.warsmash.corpus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.lua.LuaState;

class CorpusRunnerTest {
	@TempDir
	Path temp;
	private Path maps;
	private Path out;
	private Env env;

	@BeforeEach
	void setUp() throws Exception {
		this.maps = Files.createDirectories(this.temp.resolve("maps"));
		this.out = Files.createDirectories(this.temp.resolve("out"));
		Files.write(this.maps.resolve("good.w3x"), FixtureMaps.goodJassMap());
		Files.write(this.maps.resolve("lua.w3x"), FixtureMaps.goodLuaMap());
		Files.write(this.maps.resolve("broken.w3x"), FixtureMaps.brokenMap());
		final byte[] cut = FixtureMaps.goodJassMap();
		Files.write(this.maps.resolve("cut.w3m"), java.util.Arrays.copyOf(cut, 20));
		final Path game = FixtureMaps.gameFolder(Files.createDirectories(this.temp.resolve("game")));
		this.env = new Env(new FolderDataSource(game), 20_000, 60_000, 96L << 20, 1000, true);
	}

	private CorpusRunner.Options options() {
		final CorpusRunner.Options options = new CorpusRunner.Options();
		options.maps.add(this.maps.toString());
		return options;
	}

	private List<List<String>> findings() throws IOException {
		return Summary.rows(this.out.resolve("findings.csv"));
	}

	private static boolean has(final List<List<String>> rows, final String map, final String reader,
			final String status) {
		for (final List<String> row : rows) {
			if (row.get(0).endsWith(map) && row.get(1).equals(reader) && row.get(3).equals(status)) {
				return true;
			}
		}
		return false;
	}

	private List<String> mapRow(final String name) throws IOException {
		for (final List<String> row : Summary.rows(this.out.resolve("maps.csv"))) {
			if (row.get(0).endsWith(name)) {
				return row;
			}
		}
		throw new AssertionError("no row for " + name);
	}

	@Test
	void goodMapsReadWithoutAFailure() throws Exception {
		final CorpusRunner.Options options = this.options();
		options.filters.add("good");
		options.filters.add("lua.w3x");
		CorpusRunner.run(options, this.env, this.out);
		for (final String name : new String[] { "good.w3x", "lua.w3x" }) {
			final List<String> row = mapRow(name);
			assertEquals("OK", row.get(2), name + " " + findings());
			assertTrue(Integer.parseInt(row.get(5)) >= 3, "files of " + name);
		}
		final String readers = mapRow("good.w3x").get(10);
		for (final String reader : new String[] { "w3i:1:", "w3e:1:", "wpm:1:", "doo:1:", "units.doo:1:", "w3r:1:",
				"wts:1:", "jass:1:", "mdx:1:", "tga:1:", "slk:1:" }) {
			assertTrue(readers.contains(reader), reader + " in " + readers);
		}
		assertTrue(has(findings(), "good.w3x", "noreader", "INFO"), "the file without a reader is noted");
	}

	@Test
	void everyBrokenFileIsNamedWithItsReader() throws Exception {
		final CorpusRunner.Options options = this.options();
		options.filters.add("broken");
		CorpusRunner.run(options, this.env, this.out);
		assertEquals("FAIL", mapRow("broken.w3x").get(2));
		final List<List<String>> rows = findings();
		assertTrue(has(rows, "broken.w3x", "w3i", "FAIL"), rows.toString());
		assertTrue(has(rows, "broken.w3x", "jass", "FAIL"), rows.toString());
		assertTrue(has(rows, "broken.w3x", "w3e", "FAIL"), rows.toString());
		if (LuaState.isSupported()) {
			assertTrue(has(rows, "broken.w3x", "lua", "FAIL"), rows.toString());
		}
		for (final List<String> row : rows) {
			if (row.get(3).equals("FAIL") && row.get(0).endsWith("broken.w3x")) {
				assertFalse(row.get(2).isEmpty(), "the file of a failure is named");
				assertFalse(row.get(4).isEmpty(), "the exception of a failure is named");
			}
		}
	}

	@Test
	void anArchiveThatIsCutShortFailsAtTheArchive() throws Exception {
		final CorpusRunner.Options options = this.options();
		options.filters.add("cut.w3m");
		CorpusRunner.run(options, this.env, this.out);
		final List<String> row = mapRow("cut.w3m");
		assertEquals("FAIL", row.get(2));
		assertTrue(has(findings(), "cut.w3m", "mpq.open", "FAIL"), findings().toString());
	}

	@Test
	void theSummaryGroupsFailuresByCause() throws Exception {
		CorpusRunner.run(this.options(), this.env, this.out);
		Summary.write(this.out);
		final String summary = new String(Files.readAllBytes(this.out.resolve("summary.txt")), StandardCharsets.UTF_8);
		assertTrue(summary.startsWith("MAPS 4"), summary);
		assertTrue(summary.contains("FAIL groups"), summary);
		assertTrue(summary.contains("jass | "), summary);
	}

	@Test
	void resumeSkipsTheMapsOfAnEarlierRun() throws Exception {
		final CorpusRunner.Options options = this.options();
		CorpusRunner.run(options, this.env, this.out);
		options.resume = true;
		CorpusRunner.run(options, this.env, this.out);
		assertEquals(4, Summary.rows(this.out.resolve("maps.csv")).size());
	}

	@Test
	void damagedFilesAreReadAgainAndEachOutcomeIsNamed() throws Exception {
		final Path csv = this.out.resolve("fuzz.csv");
		try (BufferedWriter writer = Files.newBufferedWriter(csv, StandardCharsets.UTF_8)) {
			Fuzzer.fuzzMap(this.env, this.maps.resolve("good.w3x").toFile(), writer, 10, 1, 10_000);
			Fuzzer.fuzzMap(this.env, this.maps.resolve("lua.w3x").toFile(), writer, 10, 1, 10_000);
		}
		final List<List<String>> rows = Summary.rows(csv);
		assertTrue(rows.size() > 100, "damaged reads: " + rows.size());
		final List<String> readers = new ArrayList<>();
		for (final List<String> row : rows) {
			Fuzzer.Outcome.valueOf(row.get(4));
			readers.add(row.get(2));
			assertFalse(row.get(4).equals("HANG"), "a reader hangs: " + row);
			assertFalse(row.get(4).equals("OOM"), "a reader runs out of memory: " + row);
			assertFalse(row.get(4).equals("STACK"), "a reader overflows its stack: " + row);
		}
		try (BufferedWriter writer = Files.newBufferedWriter(csv, StandardCharsets.UTF_8)) {
			Fuzzer.fuzzSamples(this.env, writer, 8, 1, 10_000);
		}
		final List<String> sampled = new ArrayList<>();
		for (final List<String> row : Summary.rows(csv)) {
			sampled.add(row.get(2));
			assertFalse(row.get(4).equals("HANG"), "a reader hangs: " + row);
		}
		for (final String reader : new String[] { "mdx", "tga", "slk", "wts", "txt" }) {
			assertTrue(sampled.contains(reader), reader + " is damaged too");
		}
		assertTrue(readers.contains("mpq.archive"));
		assertTrue(readers.contains("w3e"));
		assertTrue(readers.contains("jass"));
		assertTrue(Fuzzer.summary(rows).contains("READER"));
	}

	@Test
	void outcomesAreToldApart() {
		assertEquals(Fuzzer.Outcome.PARSED, Fuzzer.classify(null));
		assertEquals(Fuzzer.Outcome.HANG, Fuzzer.classify(new TimeoutException()));
		assertEquals(Fuzzer.Outcome.OOM, Fuzzer.classify(new OutOfMemoryError()));
		assertEquals(Fuzzer.Outcome.STACK, Fuzzer.classify(new RuntimeException(new StackOverflowError())));
		assertEquals(Fuzzer.Outcome.UNCLEAR, Fuzzer.classify(new RuntimeException(new NullPointerException())));
		assertEquals(Fuzzer.Outcome.UNCLEAR, Fuzzer.classify(new ArrayIndexOutOfBoundsException(5)));
		assertEquals(Fuzzer.Outcome.CLEAR, Fuzzer.classify(new java.io.EOFException("short")));
		assertEquals(Fuzzer.Outcome.CLEAR, Fuzzer.classify(new IllegalStateException("bad magic")));
	}

	@Test
	void damageIsRepeatableAndChangesTheFile() {
		final byte[] data = new byte[200];
		for (int i = 0; i < data.length; i++) {
			data[i] = (byte) i;
		}
		for (int variant = 0; variant < Fuzzer.VARIANTS; variant++) {
			final byte[][] first = new byte[1][];
			final byte[][] second = new byte[1][];
			final String one = Fuzzer.mutate(data, variant, new Random(7), first, false);
			final String two = Fuzzer.mutate(data, variant, new Random(7), second, false);
			assertEquals(one, two);
			assertTrue(java.util.Arrays.equals(first[0], second[0]), "variant " + variant);
		}
	}
}
