package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Where units go that are put on or next to a structure. */
class CUnitPlacementRoundStructuresTest {
	private static final int CELLS = 64;
	private static final float SIZE = CELLS * 32f;
	/** The middle of the map, a corner of four cells. */
	private static final float MIDDLE = SIZE / 2;
	private static final float FOOTMAN = 16f;

	private CSimulation game;
	private PathingGrid grid;
	private CWorldCollision collision;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final Rectangle bounds = new Rectangle(0, 0, SIZE, SIZE);
		this.collision = new CWorldCollision(bounds, 64f);
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision", this.collision);
		TestObjects.set(this.game, "terrainData", new CTerrainData(
				CTerrainDataTest.map(20, 20, (column, row) -> 2, (column, row) -> 0, (column, row) -> 0), 'L'));
		TestObjects.set(this.game, "regionManager", new CRegionManager(bounds, this.grid));
		TestObjects.set(this.game, "seededRandom", new Random(3));
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
	}

	private static CUnit bare(final CUnitType type, final float x, final float y) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", new CUnitPlacementState());
		TestObjects.set(unit, "death", new CUnitDeathState());
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "containingRegions", new HashSet<CRegion>());
		TestObjects.set(unit, "priorContainingRegions", new HashSet<CRegion>());
		unit.setX(x);
		unit.setY(y);
		return unit;
	}

	private CUnit unit(final float x, final float y, final float collisionSize) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = bare(type, x, y);
		TestObjects.set(unit, "moveBehavior", new CBehaviorMove(unit));
		this.collision.addUnit(unit);
		return unit;
	}

	/** A structure of whole cells round the middle of the map, solid but for its rim. */
	private CUnit structure(final int cells, final int rim) {
		final int[] pixels = new int[cells * cells];
		for (int y = rim; y < (cells - rim); y++) {
			Arrays.fill(pixels, (y * cells) + rim, ((y + 1) * cells) - rim, 0xFFFF00FF);
		}
		final ArgbImage pathing = new ArgbImage(cells, cells, pixels);
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "buildingPathingPixelMap", pathing);
		this.grid.blitRemovablePathingOverlayTexture(MIDDLE, MIDDLE, 270, pathing);
		return bare(type, MIDDLE, MIDDLE);
	}

	private void assertStandsFree(final CUnit unit) {
		assertTrue(this.grid.isPathable(unit.getX(), unit.getY(), MovementType.FOOT, FOOTMAN),
				"on the structure at " + unit.getX() + ", " + unit.getY());
	}

	@Test
	void aFreePointIsKept() {
		structure(4, 0);
		final CUnit unit = unit(200, 200, FOOTMAN);
		CUnitPlacement.setPointAndCheckUnstuck(unit, 523, 777, this.game);
		assertEquals(523f, unit.getX());
		assertEquals(777f, unit.getY());
	}

	@Test
	void aUnitPutOnAStructureGoesToTheFirstFreeCellOfTheSpiral() {
		structure(4, 0);
		final CUnit unit = unit(200, 200, FOOTMAN);
		CUnitPlacement.setPointAndCheckUnstuck(unit, MIDDLE, MIDDLE, this.game);
		// The structure has the cells -2 to 1 of the middle on both axes. The unit covers the cell tried and the ones left
		// of it and below, so -2 to 2 are refused to it. The third round of the spiral is the first beyond them: it goes
		// down the left side to the row -3 and turns there.
		final int[] expected = firstFreeOnTheSpiral();
		assertEquals(MIDDLE + (expected[0] * 32f) + 16f, unit.getX());
		assertEquals(MIDDLE + (expected[1] * 32f) + 16f, unit.getY());
		assertStandsFree(unit);
	}

	/** Down 1, right 1, up 2, left 2, down 3 and so on, to the first cell outside -2 to 2 on either axis. */
	private static int[] firstFreeOnTheSpiral() {
		final int[][] legs = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };
		int x = 0;
		int y = 0;
		for (int leg = 0;; leg++) {
			for (int step = 0; step <= (leg / 2); step++) {
				x += legs[leg % 4][0];
				y += legs[leg % 4][1];
				if ((Math.abs(x) > 2) || (Math.abs(y) > 2)) {
					return new int[] { x, y };
				}
			}
		}
	}

	@Test
	void unitsPutOnOnePointOfAStructureEachTakeAnotherCell() {
		structure(4, 0);
		final Set<String> places = new HashSet<>();
		for (int i = 0; i < 12; i++) {
			final CUnit unit = unit(200 + (i * 100), 200, FOOTMAN);
			CUnitPlacement.setPointAndCheckUnstuck(unit, MIDDLE, MIDDLE, this.game);
			assertStandsFree(unit);
			assertFalse(CUnitPlacement.blockedByUnit(unit, unit.getX(), unit.getY(), this.collision, this.grid, FOOTMAN,
					MovementType.FOOT), "unit " + i + " stands over another");
			assertTrue(places.add(unit.getX() + "," + unit.getY()), "unit " + i);
		}
	}

	@Test
	void aUnitSentToATownHallLandsOnTheFreeCellsOfItsSquare() {
		// Room on the rim only: 16 cells wide, solid from 4 to 11.
		final CUnit hall = structure(16, 4);
		final CUnit unit = unit(200, 200, FOOTMAN);
		final Set<Float> columns = new HashSet<>();
		for (int i = 0; i < 100; i++) {
			CUnitPlacement.placeAroundStructure(unit, this.game, hall);
			assertStandsFree(unit);
			assertTrue((Math.abs(unit.getX() - MIDDLE) < 256f) && (Math.abs(unit.getY() - MIDDLE) < 256f),
					"outside the square at " + unit.getX() + ", " + unit.getY());
			assertEquals(16f, unit.getX() % 32f, "the middle of a cell");
			assertEquals(16f, unit.getY() % 32f, "the middle of a cell");
			columns.add(unit.getX());
		}
		assertTrue(columns.size() > 12, "all round the hall, not in one place: " + columns);
	}

	@Test
	void aUnitWithNoRoomInTheSquareIsPlacedByTheSpiral() {
		final CUnit hall = structure(4, 0);
		final CUnit unit = unit(200, 200, FOOTMAN);
		// The row below and the column left of the square are free, but a unit of two cells in the square always covers
		// a cell of the structure.
		CUnitPlacement.placeAroundStructure(unit, this.game, hall);
		final int[] expected = firstFreeOnTheSpiral();
		assertArrayEquals(new float[] { MIDDLE + (expected[0] * 32f) + 16f, MIDDLE + (expected[1] * 32f) + 16f },
				new float[] { unit.getX(), unit.getY() });
	}

	@Test
	void aUnitUnderANewStructureJumpsAlongTheAxisItLiesNearestTo() {
		final CUnit farm = structure(4, 0);
		final float[][] offsets = { { 40, 10 }, { -40, 10 }, { 10, 40 }, { 10, -40 }, { 0, 0 }, { 30, 30 } };
		// The side it leaves by; the vertical axis when level, upwards from the centre.
		final int[][] sides = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 0, 1 }, { 0, 1 } };
		for (int i = 0; i < offsets.length; i++) {
			for (int round = 0; round < 50; round++) {
				final CUnit unit = unit(MIDDLE + offsets[i][0], MIDDLE + offsets[i][1], FOOTMAN);
				CUnitPlacement.pushOutOfNewStructure(unit, this.game, farm);
				final float dx = unit.getX() - MIDDLE;
				final float dy = unit.getY() - MIDDLE;
				final float along = sides[i][0] != 0 ? dx * sides[i][0] : dy * sides[i][1];
				final float across = sides[i][0] != 0 ? dy - offsets[i][1] : dx - offsets[i][0];
				assertTrue((along >= 209f) && (along <= 242f), "case " + i + ": " + along + " from the centre");
				assertTrue((across >= 0f) && (across <= 31f), "case " + i + ": moved " + across + " across");
				this.collision.removeUnit(unit);
			}
		}
	}
}
