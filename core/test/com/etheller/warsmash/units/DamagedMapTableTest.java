package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.TerrainTables;

/** A table of the map that does not parse is left out whole, and the game's own table is read in its place. */
class DamagedMapTableTest {
	private static final String PATH = "Units\\UnitData.slk";

	@TempDir
	Path temp;

	private static String table(final String id, final String value) {
		return "ID;PWXL;N;E\r\nB;X2;Y3;D0\r\nC;Y1;X1;K\"unitID\"\r\nC;X2;K\"race\"\r\nC;Y2;X1;K\"" + id + "\"\r\nC;X2;K\""
				+ value + "\"\r\n";
	}

	private static final String GAME = table("hfoo", "human") + "E\r\n";
	/** Its first row reads, a later one names a column that the table does not have. */
	private static final String DAMAGED = table("hxxx", "damaged") + "C;Y3;X1;K\"hyyy\"\r\nC;X900;K\"cut\"\r\nE\r\n";

	private DataSource folder(final String name, final String... pathsAndTexts) throws IOException {
		final Path folder = Files.createDirectories(this.temp.resolve(name));
		for (int i = 0; i < pathsAndTexts.length; i += 2) {
			final Path file = folder.resolve(pathsAndTexts[i].replace('\\', '/'));
			Files.createDirectories(file.getParent());
			Files.write(file, pathsAndTexts[i + 1].getBytes(StandardCharsets.UTF_8));
		}
		return new FolderDataSource(folder);
	}

	private static DataSource over(final DataSource... sources) {
		return new CompoundDataSource(Arrays.asList(sources));
	}

	@Test
	void theGamesTableIsReadInPlaceOfADamagedOne() throws Exception {
		final DataSource map = folder("map", PATH, DAMAGED);
		// as the running game has it: the map's files over data that hold them too
		final DataSource data = over(over(folder("game", PATH, GAME), map), map);
		final DataTable table = new DataTable(StringBundle.EMPTY);
		assertFalse(table.readSLK(data, PATH));
		assertEquals("human", table.get("hfoo").getField("race"));
		assertNull(table.get("hxxx"), "nothing of the damaged table stays");
	}

	@Test
	void theRowsReadBeforeADamagedTableStayAsTheyWere() throws Exception {
		final DataSource data = over(folder("game", PATH, GAME, "first.slk", table("hxxx", "first") + "E\r\n"),
				folder("map", PATH, DAMAGED));
		final DataTable table = new DataTable(StringBundle.EMPTY);
		assertTrue(table.readSLK(data, "first.slk"));
		assertFalse(table.readSLK(data, PATH));
		assertEquals("first", table.get("hxxx").getField("race"));
		assertEquals("human", table.get("hfoo").getField("race"));
	}

	@Test
	void aMapsTableThatParsesWins() throws Exception {
		final DataSource data = over(folder("game", PATH, GAME),
				folder("map", PATH, table("hfoo", "orc") + "E\r\n"));
		final DataTable table = new DataTable(StringBundle.EMPTY);
		assertTrue(table.readSLK(data, PATH));
		assertEquals("orc", table.get("hfoo").getField("race"));
	}

	@Test
	void theGamesOwnDamagedTableIsStillAnErrorThatNamesTheFile() throws Exception {
		final IOException error = assertThrows(IOException.class,
				() -> new DataTable(StringBundle.EMPTY).readSLK(folder("game", PATH, DAMAGED), PATH));
		assertTrue(error.getMessage().contains(PATH), error.getMessage());
	}

	@Test
	void theTerrainOfAMapWithDamagedTablesIsTheGames() throws Exception {
		final String[] paths = { "TerrainArt\\Terrain.slk", "TerrainArt\\CliffTypes.slk", "TerrainArt\\Water.slk" };
		final DataSource data = over(folder("game", paths[0], GAME, paths[1], GAME, paths[2], GAME),
				folder("map", paths[0], DAMAGED, paths[1], DAMAGED, paths[2], DAMAGED));
		final TerrainTables tables = TerrainTables.read(data, null);
		for (final DataTable table : new DataTable[] { tables.tiles, tables.cliffTypes, tables.water }) {
			assertEquals("human", table.get("hfoo").getField("race"));
			assertNull(table.get("hxxx"));
		}
	}

	@Test
	void theUnitsOfAMapWithADamagedTableAreTheGames() throws Exception {
		final DataSource map = folder("map", PATH, DAMAGED);
		// the skin makes the map's cells be compared with the game's, which must not take the damaged ones
		final DataSource data = over(folder("game", "UI\\WorldEditGameStrings.txt", "[WorldEditStrings]\r\n", PATH, GAME,
				"Units\\UnitSkin.txt", "[hfoo]\r\nfile=footman\r\nrace=human\r\n"), map);
		final StandardObjectData standard = new StandardObjectData(data, GraphicsSet.CLASSIC, map);
		assertNotNull(standard.getStandardUnits().get("hfoo"));
		assertNull(standard.getStandardUnits().get("hxxx"));
		assertTrue(standard.isLeftOut(PATH));
	}
}
