package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Where a unit put on a point ends up: on the point, or on a cell round it that lies on the same cliff level. */
class CUnitPlacementCliffLevelTest {
	private static final int CORNERS = 21;
	private static final int CELLS = (CORNERS - 1) * 4;
	private static final float LEFT = CTerrainDataTest.ORIGIN_X;
	private static final float BOTTOM = CTerrainDataTest.ORIGIN_Y;
	private static final float SMALL = 8f;
	private static final float FOOTMAN = 16f;

	private final short[] pathing = new short[CELLS * CELLS];

	private void block(final float x, final float y) {
		block(x, y, PathingFlags.UNWALKABLE);
	}

	private void block(final float x, final float y, final int flags) {
		final int column = (int) Math.floor((x - LEFT) / 32f);
		final int row = (int) Math.floor((y - BOTTOM) / 32f);
		this.pathing[(row * CELLS) + column] = (short) flags;
	}

	private CSimulation game(final CTerrainDataTest.CornerValue layer) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(this.pathing);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { LEFT, BOTTOM });
		final Rectangle bounds = new Rectangle(LEFT, BOTTOM, CELLS * 32f, CELLS * 32f);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "pathingGrid", grid);
		TestObjects.set(game, "worldCollision", new CWorldCollision(bounds, 64f));
		TestObjects.set(game, "regionManager", new CRegionManager(bounds, grid));
		TestObjects.set(game, "terrainData", new CTerrainData(
				CTerrainDataTest.map(CORNERS, CORNERS, layer, (column, row) -> 0, (column, row) -> 0), 'L'));
		TestObjects.set(game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		return game;
	}

	private static CUnit unit(final CSimulation game, final float collisionSize) {
		return unit(game, collisionSize, MovementType.FOOT);
	}

	private static CUnit unit(final CSimulation game, final float collisionSize, final MovementType movementType) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "movementType", movementType);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", new CUnitPlacementState());
		TestObjects.set(unit, "death", new CUnitDeathState());
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "containingRegions", new HashSet<CRegion>());
		TestObjects.set(unit, "priorContainingRegions", new HashSet<CRegion>());
		TestObjects.set(unit, "moveBehavior", new CBehaviorMove(unit));
		unit.setX(1000);
		unit.setY(1000);
		game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private static float[] put(final CSimulation game, final float x, final float y, final float collisionSize) {
		return put(game, x, y, collisionSize, MovementType.FOOT);
	}

	private static float[] put(final CSimulation game, final float x, final float y, final float collisionSize,
			final MovementType movementType) {
		final CUnit unit = unit(game, collisionSize, movementType);
		CUnitPlacement.setPointAndCheckUnstuck(unit, x, y, game);
		return new float[] { unit.getX(), unit.getY() };
	}

	private static void assertPlace(final float x, final float y, final float[] place) {
		assertArrayEquals(new float[] { x, y }, place, Arrays.toString(place));
	}

	@Test
	void aFreePointIsKeptToTheFraction() throws IOException {
		assertPlace(100.5f, 77.25f, put(game((column, row) -> 2), 100.5f, 77.25f, FOOTMAN));
	}

	@Test
	void aSecondUnitGoesToTheSecondRing() throws IOException {
		final CSimulation game = game((column, row) -> 2);
		assertPlace(100, 100, put(game, 100, 100, FOOTMAN));
		assertPlace(80, 48, put(game, 100, 100, FOOTMAN));
	}

	@Test
	void theFourthCellOfTheRingIsNorthEast() throws IOException {
		block(100, 100);
		block(100, 68);
		block(132, 68);
		block(132, 100);
		assertPlace(144, 144, put(game((column, row) -> 2), 100, 100, SMALL));
	}

	@Test
	void aCellOnALowerLevelIsPassedOver() throws IOException {
		// The corner at (128, 0) takes the points from 64 to 192 across and up to 64 up; the row above it is higher.
		block(144, 80);
		assertPlace(144, 48, put(game((column, row) -> 2), 144, 80, SMALL));
		assertPlace(176, 80, put(game((column, row) -> row <= 1 ? 1 : 2), 144, 80, SMALL));
	}

	/** A gorge two levels deep below y 64, with a bridge over it at the height of its banks from x 64 to 192. */
	private CSimulation gorge(final float bridgeHeight) throws IOException {
		final CSimulation game = game((column, row) -> row <= 1 ? 0 : 2);
		game.getTerrainData().setWalkableHeights(
				(x, y) -> (x >= 64) && (x <= 192) && (y < 200) ? bridgeHeight : Float.NEGATIVE_INFINITY);
		return game;
	}

	@Test
	void aBridgeLiesOnTheLevelOfItsBanks() throws IOException {
		block(144, 80);
		assertPlace(176, 80, put(game((column, row) -> row <= 1 ? 0 : 2), 144, 80, SMALL));
		assertPlace(144, 48, put(gorge(0), 144, 80, SMALL));
		// one level below them it does not
		assertPlace(176, 80, put(gorge(-128), 144, 80, SMALL));
	}

	@Test
	void aUnitOnABridgeIsNotPutUnderIt() throws IOException {
		// The point is on the bridge's edge: the gorge beside it is the next cell round.
		block(80, 16);
		block(80, -16);
		block(112, -16);
		block(112, 16);
		block(112, 48);
		block(80, 48);
		final CSimulation game = gorge(0);
		assertPlace(80, -48, put(game, 80, 16, SMALL));
	}

	@Test
	void aBridgeRaisesTheLevelByWholeLevels() throws IOException {
		final int[] levels = new int[5];
		final float[] heights = { -300, -200, -190, -64, 500 };
		for (int i = 0; i < heights.length; i++) {
			levels[i] = gorge(heights[i]).getTerrainData().getNearestLayerHeight(144, 48);
		}
		assertArrayEquals(new int[] { 0, 0, 1, 2, 6 }, levels);
		assertEquals(CTerrainData.OUTSIDE_LAYER_HEIGHT,
				gorge(0).getTerrainData().getNearestLayerHeight(144, BOTTOM - 200));
	}

	@Test
	void southLowerAndSouthEastLevelGoesSouthEast() throws IOException {
		// The point's cell is the last one of its corner's square on the right and at the bottom.
		block(176, 80);
		assertPlace(208, 48, put(game((column, row) -> (column == 3) && (row == 1) ? 1 : 2), 176, 80, SMALL));
	}

	@Test
	void aPointWithNoRoomRoundItIsKept() throws IOException {
		Arrays.fill(this.pathing, PathingFlags.UNWALKABLE);
		assertPlace(1100.5f, 1077.25f, put(game((column, row) -> 2), 1100.5f, 1077.25f, FOOTMAN));
	}

	@Test
	void aPointWithRoomOnOtherLevelsOnlyIsKept() throws IOException {
		// One corner on a level of its own, all sixteen cells nearest to it blocked.
		for (int x = 0; x < 4; x++) {
			for (int y = 0; y < 4; y++) {
				block(80 + (x * 32), 80 + (y * 32));
			}
		}
		assertPlace(140, 130, put(game((column, row) -> (column == 3) && (row == 2) ? 3 : 2), 140, 130, SMALL));
	}

	@Test
	void aPointOutsideTheMapIsPulledInside() throws IOException {
		final CSimulation game = game((column, row) -> 2);
		assertPlace(LEFT, 500, put(game, LEFT - 400, 500, SMALL));
		assertPlace(500, (BOTTOM + (CELLS * 32f)) - 32f, put(game, 500, 9000, SMALL));
	}

	/** A unit of a structure of 4 x 4 cells round (384, 384), which stands in the middle of a corner's square. */
	private static float[] train(final CSimulation game) {
		return train(game, MovementType.FOOT);
	}

	private static float[] train(final CSimulation game, final MovementType movementType) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFF00FF);
		TestObjects.set(type, "buildingPathingPixelMap", new ArgbImage(4, 4, pixels));
		final CUnit trainer = TestObjects.allocate(CUnit.class);
		TestObjects.set(trainer, "unitType", type);
		TestObjects.set(trainer, "structure", true);
		trainer.setX(384);
		trainer.setY(384);
		final CUnit unit = unit(game, SMALL, movementType);
		CUnitProduction.placeTrainedUnit(unit, game, trainer, null);
		return new float[] { unit.getX(), unit.getY() };
	}

	@Test
	void aTrainedUnitStaysOnTheLevelOfItsStructure() throws IOException {
		assertPlace(336, 304, train(game((column, row) -> 2)));
		// The row of corners south of the structure is lower: the unit comes out on another side.
		assertPlace(496, 336, train(game((column, row) -> row <= 3 ? 1 : 2)));
	}

	@Test
	void aShipAndAFlyerTakeACellOnALowerLevel() throws IOException {
		block(144, 80, PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE | PathingFlags.UNFLYABLE);
		final CTerrainDataTest.CornerValue edge = (column, row) -> row <= 1 ? 1 : 2;
		assertPlace(176, 80, put(game(edge), 144, 80, SMALL, MovementType.FOOT));
		assertPlace(144, 48, put(game(edge), 144, 80, SMALL, MovementType.FLOAT));
		assertPlace(144, 48, put(game(edge), 144, 80, SMALL, MovementType.FLY));
	}

	@Test
	void aTrainedShipAndFlyerComeOutBelowTheirStructure() throws IOException {
		final CTerrainDataTest.CornerValue edge = (column, row) -> row <= 3 ? 1 : 2;
		assertPlace(336, 304, train(game(edge), MovementType.FLOAT));
		assertPlace(336, 304, train(game(edge), MovementType.FLY));
	}

	@Test
	void aShipFindsTheOnlyWaterOnALowerLevel() throws IOException {
		Arrays.fill(this.pathing, (short) PathingFlags.UNSWIMABLE);
		for (int x = 0; x < 4; x++) {
			for (int y = 0; y < 2; y++) {
				block(336 + (x * 32), 272 + (y * 32), PathingFlags.UNWALKABLE);
			}
		}
		assertPlace(336, 304, train(game((column, row) -> row <= 3 ? 1 : 2), MovementType.FLOAT));
	}
}
