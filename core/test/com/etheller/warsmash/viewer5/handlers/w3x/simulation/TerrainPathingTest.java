package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;

/** The pathing a map with a damaged pathing file is played with. */
class TerrainPathingTest {
	private static final int LAND = 0x40;
	private static final int SHALLOW = 0x08;
	private static final int DEEP = 0x0A;
	private static final int CLIFF = 0x4A;
	private static final int BOUNDARY = 0x4E;

	private static DataTable groundTypes() throws Exception {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(("[Lgrs]\nwalkable=1\nflyable=1\nbuildable=1\n"
				+ "[Ldrg]\nwalkable=1\nflyable=1\nbuildable=0\n[Oaby]\nwalkable=0\nflyable=1\nbuildable=0\n")
						.getBytes(StandardCharsets.UTF_8)),
				true);
		return table;
	}

	private static War3MapWpm pathing(final War3MapW3e terrain) throws Exception {
		return TerrainPathing.of(terrain, new CTerrainData(terrain, 'L'), groundTypes());
	}

	/** One row of cells through the middle of the lowest tiles. */
	private static int[] row(final War3MapWpm pathing) {
		final int[] cells = new int[pathing.getSize()[0]];
		for (int i = 0; i < cells.length; i++) {
			cells[i] = pathing.getPathing()[cells.length + i];
		}
		return cells;
	}

	@Test
	void cliffsStopUnitsAndRampsDoNot() throws Exception {
		// level 0, 0, 1, 1 and ramps where the last two steps are
		final War3MapWpm pathing = pathing(CTerrainDataTest.map(6, 3, (column, row) -> column < 2 ? 2 : column < 4 ? 3 : 4,
				(column, row) -> 0, (column, row) -> column >= 3 ? 1 : 0));
		assertArrayEquals(new int[] { 20, 8 }, pathing.getSize());
		assertArrayEquals(new int[] { LAND, LAND, LAND, LAND, CLIFF, CLIFF, CLIFF, CLIFF, LAND, LAND, LAND, LAND, LAND,
				LAND, LAND, LAND, LAND, LAND, LAND, LAND }, row(pathing));
	}

	@Test
	void shallowWaterIsWadedAndDeepWaterIsNot() throws Exception {
		final War3MapW3e terrain = CTerrainDataTest.map(4, 2, (column, row) -> 2, (column, row) -> column > 0 ? 1 : 0,
				(column, row) -> 0);
		for (int row = 0; row < 2; row++) {
			terrain.getCorners()[row][1].setWaterHeight(0.25f);
			terrain.getCorners()[row][2].setWaterHeight(0.25f);
			terrain.getCorners()[row][3].setWaterHeight(1.25f);
		}
		assertArrayEquals(new int[] { LAND, LAND, LAND, LAND, SHALLOW, SHALLOW, SHALLOW, SHALLOW, SHALLOW, DEEP, DEEP,
				DEEP }, row(pathing(terrain)));
	}

	@Test
	void groundTypesReachHalfWayToTheNextCorner() throws Exception {
		final War3MapW3e terrain = CTerrainDataTest.map(4, 2, (column, row) -> 2, (column, row) -> 0,
				(column, row) -> 0);
		for (final String type : new String[] { "Lgrs", "Ldrg", "Oaby" }) {
			terrain.getGroundTiles().add(War3ID.fromString(type));
		}
		for (int row = 0; row < 2; row++) {
			terrain.getCorners()[row][1].setGroundTexture(1);
			terrain.getCorners()[row][2].setGroundTexture(2);
			// a type the terrain does not name stops nothing
			terrain.getCorners()[row][3].setGroundTexture(9);
			terrain.getCorners()[row][0].setBlight(true);
		}
		assertArrayEquals(new int[] { LAND | 0x20, LAND | 0x20, LAND | 8, LAND | 8, LAND | 8, LAND | 8, LAND | 10,
				LAND | 10, LAND | 10, LAND | 10, LAND, LAND }, row(pathing(terrain)));
	}

	@Test
	void tilesBetweenBoundaryCornersStopEverything() throws Exception {
		final War3MapW3e terrain = CTerrainDataTest.map(4, 3, (column, row) -> 2, (column, row) -> 0,
				(column, row) -> 0, (column, row) -> column < 2);
		final War3MapWpm pathing = pathing(terrain);
		assertArrayEquals(new int[] { BOUNDARY, BOUNDARY, BOUNDARY, BOUNDARY, LAND, LAND, LAND, LAND, LAND, LAND, LAND,
				LAND }, row(pathing));
		assertEquals(12 * 8, pathing.getPathing().length);
	}
}
