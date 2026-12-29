package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;

/**
 * The skin file of 2.0 and later data repeats fields of the unit tables and is read before them; a map's own table
 * and the changes of its object data still win over it.
 */
class StandardObjectDataSkinTest {
	private static final String UNIT_UI_HEADER = "ID;PWXL;N;E\r\nB;X4;Y3;D0\r\nC;Y1;X1;K\"unitUIID\"\r\nC;X2;K\"file\"\r\n"
			+ "C;X3;K\"hideOnMinimap\"\r\nC;X4;K\"teamColor\"\r\n";

	@TempDir
	File temp;

	private File folder(final String name, final String... pathsAndTexts) throws Exception {
		final File folder = new File(this.temp, name);
		for (int i = 0; i < pathsAndTexts.length; i += 2) {
			final File file = new File(folder, pathsAndTexts[i]);
			Files.createDirectories(file.getParentFile().toPath());
			Files.write(file.toPath(), pathsAndTexts[i + 1].getBytes(StandardCharsets.UTF_8));
		}
		Files.createDirectories(folder.toPath());
		return folder;
	}

	private File game() throws Exception {
		return folder("game", "UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\n", //
				"Units/UnitSkin.txt", "[hfoo]\r\nfile=units\\human\\footman\\footman\r\nhideOnMinimap=0\r\n"
						+ "teamColor=-1\r\n[hkni]\r\nfile=units\\human\\knight\\knight\r\nhideOnMinimap=0\r\n", //
				"Units/UnitUI.slk", UNIT_UI_HEADER + "C;Y2;X1;K\"hfoo\"\r\nC;X3;K0\r\nC;X4;K-1\r\n"
						+ "C;Y3;X1;K\"hkni\"\r\nC;X3;K0\r\nE\r\n");
	}

	private WarcraftData units(final File map) throws Exception {
		final DataSource game = new FolderDataSource(game().toPath());
		final DataSource mapFiles = map == null ? null : new FolderDataSource(map.toPath());
		final DataSource data = mapFiles == null ? game : new CompoundDataSource(Arrays.asList(game, mapFiles));
		return new StandardObjectData(data, GraphicsSet.CLASSIC, mapFiles).getStandardUnits();
	}

	@Test
	void theGamesSkinIsReadOverItsOwnTables() throws Exception {
		final WarcraftData units = units(null);
		assertEquals("units\\human\\footman\\footman", units.get("hfoo").getField("file"));
		assertEquals("0", units.get("hfoo").getField("hideOnMinimap"));
	}

	@Test
	void aMapsOwnTableWinsWhereItDiffersFromTheSkin() throws Exception {
		// A map made for earlier data: its unit table still has the model column.
		final File map = folder("map", "Units/UnitUI.slk", "ID;PWXL;N;E\r\nB;X4;Y3;D0\r\nC;Y1;X1;K\"unitUIID\"\r\nC;X2;K\"file\"\r\n"
				+ "C;X3;K\"hideOnMinimap\"\r\nC;X4;K\"teamColor\"\r\n"
				+ "C;Y2;X1;K\"hfoo\"\r\nC;X2;K\"units\\creeps\\ogre\\ogre\"\r\nC;X3;K1\r\nC;X4;K-1\r\n"
				+ "C;Y3;X1;K\"hkni\"\r\nC;X2;K\"units\\human\\knight\\knight\"\r\nC;X3;K0\r\nE\r\n");
		final WarcraftData units = units(map);
		assertEquals("units\\creeps\\ogre\\ogre", units.get("hfoo").getField("file"));
		assertEquals("1", units.get("hfoo").getField("hideOnMinimap"));
		assertEquals("-1", units.get("hfoo").getField("teamColor"));
		assertEquals("units\\human\\knight\\knight", units.get("hkni").getField("file"));
	}

	@Test
	void aMapsCellWinsOverAFieldTheSkinGivesPerQuality() throws Exception {
		// hfoo: the map's own size; hkni: the map repeats the game's, which each graphics set may show at its own size
		final DataSource game = new FolderDataSource(folder("perQuality", "UI/WorldEditGameStrings.txt",
				"[WorldEditStrings]\r\n", "Units/UnitSkin.txt",
				"[hfoo]\r\nmodelScale:de=0.95\r\nmodelScale:hd=1.2\r\nmodelScale:sd=1\r\n"
						+ "[hkni]\r\nmodelScale:de=0.95\r\nmodelScale:hd=1.2\r\nmodelScale:sd=1\r\n").toPath());
		final DataSource map = new FolderDataSource(folder("map", "Units/UnitUI.slk",
				"ID;PWXL;N;E\r\nB;X2;Y3;D0\r\nC;Y1;X1;K\"unitUIID\"\r\nC;X2;K\"modelScale\"\r\n"
						+ "C;Y2;X1;K\"hfoo\"\r\nC;X2;K0.5\r\nC;Y3;X1;K\"hkni\"\r\nC;X2;K1\r\nE\r\n").toPath());
		final DataSource data = new CompoundDataSource(Arrays.asList(game, map));
		final WarcraftData classic = new StandardObjectData(data, GraphicsSet.CLASSIC, map).getStandardUnits();
		assertEquals("0.5", classic.get("hfoo").getField("modelScale"));
		assertEquals("1", classic.get("hkni").getField("modelScale"));
		final WarcraftData hd = new StandardObjectData(data, GraphicsSet.REFORGED, map).getStandardUnits();
		assertEquals("0.5", hd.get("hfoo").getField("modelScale"));
		assertEquals("1.2", hd.get("hkni").getField("modelScale"));
	}

	@Test
	void aMapWithItsOwnSkinKeepsIt() throws Exception {
		final File map = folder("map", "Units/UnitUI.slk",
				UNIT_UI_HEADER + "C;Y2;X1;K\"hfoo\"\r\nC;X2;K\"units\\creeps\\ogre\\ogre\"\r\nE\r\n", //
				"Units/UnitSkin.txt", "[hfoo]\r\nfile=units\\creeps\\kobold\\kobold\r\n");
		assertEquals("units\\creeps\\kobold\\kobold", units(map).get("hfoo").getField("file"));
	}

	@Test
	void anObjectDataChangeOfATableIsNotHiddenByTheSkin() throws Exception {
		final WarcraftData units = units(null);
		units.get("hfoo").setField("UnitUI", "hideOnMinimap", "1");
		assertEquals("1", units.get("hfoo").getField("hideOnMinimap"));
		units.get("hkni").setField("UnitUI", "hideOnMinimap", "1", 0);
		assertEquals("1", units.get("hkni").getField("hideOnMinimap"));
		units.get("hfoo").setField("UnitUI", "teamColor", "3");
		assertEquals("3", units.get("hfoo").getField("teamColor"));
	}

	@Test
	void theVariationCountOfAModelFollowsTheGraphicsButNotForTheSimulation() throws Exception {
		// the high definition plants come in three models with a number at the end, the Classic one has a single file
		final DataSource game = new FolderDataSource(folder("variations", "UI/WorldEditGameStrings.txt",
				"[WorldEditStrings]\r\n", "Doodads/Doodads.slk",
				"ID;PWXL;N;E\r\nB;X1;Y2;D0\r\nC;Y1;X1;K\"doodID\"\r\nC;Y2;X1;K\"D001\"\r\nE\r\n", "Doodads/DoodadSkins.txt",
				"[D001]\r\nfile=one\\bush\r\nfile:hd=three\\bush\r\nnumVar=1\r\nnumVar:hd=3\r\n").toPath());
		final GameObject classic = new StandardObjectData(game, GraphicsSet.CLASSIC, null).getStandardDoodads()
				.get("D001");
		assertEquals("one\\bush", classic.getField("file"));
		assertEquals(1, classic.getFieldValue("numVar"));
		final GameObject hd = new StandardObjectData(game, GraphicsSet.REFORGED, null).getStandardDoodads().get("D001");
		assertEquals("three\\bush", hd.getField("file"));
		assertEquals(3, hd.getFieldValue("numVar"));
		assertEquals(1, hd.getClassic().getFieldValue("numVar"));
	}
}
