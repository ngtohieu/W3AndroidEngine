package com.etheller.warsmash.parsers.w3x.objectdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;

/**
 * What becomes of a map whose files do not read: a game of one player goes on without them and says which, one that has
 * to be the same elsewhere does not start without those the simulation is made from.
 */
class LeftOutFilesTest {
	private static final String UNIT_DATA = "Units\\UnitData.slk";
	private static final byte[] DAMAGED = { 2, 0, 0, 0, 9, 9, 9 };

	@TempDir
	Path temp;
	private File folder;

	@BeforeEach
	void mapFolder() throws IOException {
		// what another test logged counts as logged until its game ends
		DataErrors.clear();
		this.folder = Files.createDirectories(this.temp.resolve("Test.w3x")).toFile();
	}

	private void put(final Path folder, final String name, final byte[] content) throws IOException {
		final Path file = folder.resolve(name.replace('\\', '/'));
		Files.createDirectories(file.getParent());
		Files.write(file, content);
	}

	private War3Map map(final boolean sameGame, final String... damaged) throws IOException {
		put(this.temp.resolve("data"), UNIT_DATA, table("human"));
		for (final String name : damaged) {
			// the placed objects end after the word they begin with
			put(this.folder.toPath(), name, name.endsWith(".doo") ? "W3do".getBytes(StandardCharsets.US_ASCII) : DAMAGED);
		}
		final War3Map map = new War3Map(new FolderDataSource(this.temp.resolve("data")), this.folder);
		if (sameGame) {
			map.getLeftOutFiles().requireSameGame();
		}
		return map;
	}

	private static byte[] table(final String race) {
		return ("ID;PWXL;N;E\r\nB;X2;Y3;D0\r\nC;Y1;X1;K\"unitID\"\r\nC;X2;K\"race\"\r\nC;Y2;X1;K\"hfoo\"\r\nC;X2;K\""
				+ race + "\"\r\nE\r\n").getBytes(StandardCharsets.US_ASCII);
	}

	private static MapObjectChangesets changes(final DataSource map) throws IOException {
		return MapObjectChangesets.read(map, false, null, null, new WarcraftData(null), new WarcraftData(null));
	}

	private static void assertRefused(final String file, final Executable start) {
		final IOException refused = assertThrows(IOException.class, start, file);
		assertTrue(refused.getMessage().contains(file), refused.getMessage());
	}

	@Test
	void aGameOfOnePlayerGoesOnAndTheFilesAreListed() throws Exception {
		final War3Map map = map(false, "war3map.w3u", "war3map.w3a", "war3map.w3t", "war3map.w3q", "war3map.w3b",
				"war3map.w3d", "war3map.doo", "war3mapUnits.doo", "war3map.wpm");
		assertFalse(changes(map).units.getCustom().iterator().hasNext());
		map.readPathing();
		assertTrue(map.readDoodads(null).getDoodads().isEmpty());
		assertTrue(map.readUnits(null).getUnits().isEmpty());
		assertEquals(Arrays.asList("war3map.w3u", "war3map.w3t", "war3map.w3d", "war3map.w3b", "war3map.w3a",
				"war3map.w3q", "war3map.wpm", "war3map.doo", "war3mapUnits.doo"), map.getLeftOutFiles().getFiles());
	}

	@Test
	void theSameGameDoesNotStartWithoutATableOfTheSimulation() throws Exception {
		for (final String name : new String[] { "war3map.w3u", "war3map.w3a", "war3map.w3t", "war3map.w3q",
				"war3map.w3b", "war3campaign.w3u" }) {
			final War3Map map = map(true, name);
			assertRefused(name, () -> changes(map));
			Files.delete(this.folder.toPath().resolve(name));
		}
	}

	@Test
	void theSameGameDoesNotStartWithoutWhatIsPlaced() throws Exception {
		final War3Map map = map(true, "war3map.doo", "war3mapUnits.doo", "war3map.wpm");
		assertRefused("war3mapUnits.doo", () -> map.readUnits(null));
		assertRefused("war3map.doo", () -> map.readDoodads(null));
		assertRefused("war3map.wpm", map::readPathing);
	}

	@Test
	void theSameGameStartsWithoutLooks() throws Exception {
		final War3Map map = map(true, "war3map.w3d", "war3map.w3h", "war3mapSkin.w3u", "war3mapSkin.w3b");
		changes(map);
		assertEquals(4, map.getLeftOutFiles().getFiles().size());
	}

	@Test
	void aDamagedTableOfTheMapsOwnRulesIsNotReplacedInTheSameGame() throws Exception {
		put(this.folder.toPath(), UNIT_DATA, "ID;PWXL;N;E\r\nB;X2;Y3;D0\r\nC;Y1;X1;K\"unitID\"\r\nC;X2;K\"race\"\r\nC;Y2;X1;K\"hxxx\"\r\nC;X900;K\"cut\"\r\nE\r\n"
				.getBytes(StandardCharsets.US_ASCII));
		final War3Map alone = map(false);
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readSLK(alone, UNIT_DATA);
		assertEquals("human", table.get("hfoo").getField("race"));
		assertEquals(Collections.singletonList(UNIT_DATA), alone.getLeftOutFiles().getFiles());
		final War3Map same = map(true);
		// the running game reads it through the data it lays over the map's, without the graphics packages
		final CompoundDataSource running = new CompoundDataSource(
				Arrays.asList(same.getCompoundDataSource(), same.getMapContentsDataSource()));
		same.setDataSource(running);
		assertRefused(UNIT_DATA, () -> new DataTable(StringBundle.EMPTY).readSLK(running.graphicsIndependent(), UNIT_DATA));
	}

	@Test
	void aFileTheArchiveCannotGiveIsNotReplacedInTheSameGame() throws Exception {
		final DataSource broken = new FolderDataSource(this.folder.toPath()) {
			@Override
			public java.io.InputStream getResourceAsStream(final String path) throws IOException {
				throw new IOException("sector outside the file");
			}
		};
		for (final boolean sameGame : new boolean[] { false, true }) {
			final War3Map map = map(sameGame);
			final CompoundDataSource running = new CompoundDataSource(
					Arrays.asList(new FolderDataSource(this.temp.resolve("data")), broken));
			map.setDataSource(running);
			if (sameGame) {
				assertRefused(UNIT_DATA, () -> map.getResourceAsStream(UNIT_DATA).close());
				assertRefused("war3mapMisc.txt", () -> map.getResourceAsStream("war3mapMisc.txt"));
			}
			else {
				map.getResourceAsStream(UNIT_DATA).close();
			}
			assertEquals(null, map.getResourceAsStream("Textures\\Grass.blp"));
		}
	}

	private static ObjectData type(final String field, final String path) {
		final Element row = new Element("hfoo", new DataTable(StringBundle.EMPTY));
		row.setField(field, path);
		return (ObjectData) Proxy.newProxyInstance(LeftOutFilesTest.class.getClassLoader(),
				new Class<?>[] { ObjectData.class }, (proxy, method, arguments) -> method.getName().equals("keySet")
						? Collections.singleton("hfoo")
						: row);
	}

	private static void readPathing(final War3Map map, final String field, final String path) throws IOException {
		final ObjectData none = type("name", "x");
		final ObjectData named = type(field, path);
		new CPathingTextures(map).readImported(map, field.equals("pathTexDeath") ? none : named,
				field.equals("pathTexDeath") ? named : none);
	}

	@Test
	void anImportedPathingTextureIsPartOfTheSimulation() throws Exception {
		final String path = "war3mapImported\\Tower.tga";
		for (final String field : new String[] { "pathTex", "pathTexDeath" }) {
			final War3Map alone = map(false, path);
			readPathing(alone, field, path);
			assertEquals(Collections.singletonList(path), alone.getLeftOutFiles().getFiles());
			final War3Map same = map(true, path);
			assertRefused(path, () -> readPathing(same, field, path));
		}
		put(this.folder.toPath(), path, ClosingStream.tga());
		final War3Map whole = map(true);
		readPathing(whole, "pathTex", path);
		readPathing(whole, "pathTex", "PathTextures\\NoSuchFile.tga");
		assertTrue(whole.getLeftOutFiles().getFiles().isEmpty());
	}

	@Test
	void aPathingTextureTheArchiveCannotGiveIsNotReplacedByTheGames() throws Exception {
		final String path = "PathTextures\\4x4Default.tga";
		put(this.temp.resolve("data"), path, ClosingStream.tga());
		put(this.folder.toPath(), path, ClosingStream.tga());
		final DataSource broken = new FolderDataSource(this.folder.toPath()) {
			@Override
			public java.io.InputStream getResourceAsStream(final String file) throws IOException {
				throw new IOException("sector outside the file");
			}
		};
		for (final boolean sameGame : new boolean[] { false, true }) {
			final War3Map map = map(sameGame);
			map.setDataSource(
					new CompoundDataSource(Arrays.asList(new FolderDataSource(this.temp.resolve("data")), broken)));
			if (sameGame) {
				assertRefused(path, () -> readPathing(map, "pathTex", path));
			}
			else {
				readPathing(map, "pathTex", path);
				assertEquals(Collections.singletonList(path), map.getLeftOutFiles().getFiles());
			}
		}
	}

	@Test
	void aFileOfAnotherKindIsNamedInTheLog() throws Exception {
		final byte[] other = "XXXXXXXXXXXX".getBytes(StandardCharsets.US_ASCII);
		final PrintStream before = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		for (final String name : new String[] { "war3map.w3u", "war3map.doo", "war3mapUnits.doo" }) {
			put(this.folder.toPath(), name, other);
		}
		final War3Map map = map(true);
		System.setErr(new PrintStream(log, true));
		try {
			changes(map);
			map.readDoodads(null);
			map.readUnits(null);
		}
		finally {
			System.setErr(before);
		}
		for (final String name : new String[] { "war3map.w3u", "war3map.doo", "war3mapUnits.doo" }) {
			assertTrue(log.toString().contains(name), name + " in " + log);
		}
		assertTrue(map.getLeftOutFiles().getFiles().isEmpty());
	}
}
