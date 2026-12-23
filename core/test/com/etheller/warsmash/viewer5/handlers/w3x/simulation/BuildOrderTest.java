package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A worker's build order, from the end of its walk to the building it starts. */
class BuildOrderTest {
	private static final int CELLS = 64;
	private static final float SIZE = CELLS * 32f;
	/** The middle of the map, a corner of four cells. */
	private static final float SITE = SIZE / 2;
	private static final War3ID BUILDING = War3ID.fromString("htow");

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
	private final List<String> errors = new ArrayList<>();
	private PathingGrid grid;
	private CWorldCollision collision;
	private CUnitType building;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final Rectangle bounds = new Rectangle(0, 0, SIZE, SIZE);
		this.collision = new CWorldCollision(bounds, 64f);
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision", this.collision);
		TestObjects.set(this.game, "terrainData", new CTerrainData(
				CTerrainDataTest.map(20, 20, (column, row) -> 2, (column, row) -> 0, (column, row) -> 0), 'L'));
		TestObjects.set(this.game, "regionManager", new CRegionManager(bounds, this.grid));
		TestObjects.set(this.game, "seededRandom", new Random(3));
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		TestObjects.set(this.game, "commandErrorListener",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { CommandErrorListener.class },
						(proxy, method, args) -> {
							this.errors.add(String.valueOf(args[1]));
							return null;
						}));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player,
				new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 1), null))));
		TestObjects.set(this.game, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID rawcode) {
				return BuildOrderTest.this.building;
			}
		});
		this.building = TestObjects.allocate(CUnitType.class);
		TestObjects.set(this.building, "goldCost", 80);
		TestObjects.set(this.building, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(this.building, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		TestObjects.set(this.player, "gold", 500);
	}

	/** Solid but for its rim. */
	private void footprint(final int cells, final int rim) {
		final int[] pixels = new int[cells * cells];
		for (int y = rim; y < (cells - rim); y++) {
			Arrays.fill(pixels, (y * cells) + rim, ((y + 1) * cells) - rim, 0xFFFF00FF);
		}
		TestObjects.set(this.building, "buildingPathingPixelMap", new ArgbImage(cells, cells, pixels));
	}

	private CUnit unit(final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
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
		TestObjects.set(unit, "moveBehavior", new CBehaviorMove(unit));
		this.collision.addUnit(unit);
		return unit;
	}

	private <T extends AbstractCBehaviorBuild> T ordered(final T order) {
		TestObjects.set(order, "target", new AbilityPointTarget(SITE, SITE));
		TestObjects.set(order, "orderId", BUILDING);
		TestObjects.set(order, "charged", true);
		return order;
	}

	@Test
	void everyWorkerStartsWithinAHundredOfTheMiddleOfItsSite() {
		for (final int cells : new int[] { 0, 4, 6, 16 }) {
			if (cells > 0) {
				footprint(cells, cells == 16 ? 2 : 0);
			}
			for (final float[] offset : new float[][] { { 99.9f, 0 }, { 0, -99.9f }, { -70, 70 } }) {
				final CUnit worker = unit(SITE + offset[0], SITE + offset[1]);
				assertTrue(ordered(new CBehaviorHumanBuild(worker)).isWithinRange(this.game), "footprint " + cells);
				assertTrue(ordered(new CBehaviorOrcBuild(worker)).isWithinRange(this.game), "footprint " + cells);
				assertTrue(ordered(new CBehaviorUndeadBuild(worker)).isWithinRange(this.game), "footprint " + cells);
			}
			for (final float[] offset : new float[][] { { 100.1f, 0 }, { 0, -100.1f }, { -72, 72 } }) {
				final CUnit worker = unit(SITE + offset[0], SITE + offset[1]);
				assertFalse(ordered(new CBehaviorHumanBuild(worker)).isWithinRange(this.game), "footprint " + cells);
				assertFalse(ordered(new CBehaviorOrcBuild(worker)).isWithinRange(this.game), "footprint " + cells);
				assertFalse(ordered(new CBehaviorUndeadBuild(worker)).isWithinRange(this.game), "footprint " + cells);
			}
		}
	}

	/** Workers went in at the edge of the site in games saved before they walked up to its middle. */
	@Test
	void aWorkerInsideAHallKeepsBuildingItWhereAnOlderSaveHasIt() {
		footprint(16, 2);
		final CUnit hall = unit(SITE, SITE);
		final CUnitProductionState production = new CUnitProductionState();
		TestObjects.set(production, "constructing", true);
		TestObjects.set(hall, "production", production);
		for (final Function<CUnit, CBehaviorOrcBuild> race : List
				.<Function<CUnit, CBehaviorOrcBuild>>of(CBehaviorOrcBuild::new, CBehaviorNightElfBuild::new)) {
			final CUnit worker = unit(SITE + 200, SITE);
			final CBehaviorOrcBuild order = ordered(race.apply(worker));
			TestObjects.set(order, "charged", false);
			TestObjects.set(order, "constructedStructure", hall);
			TestObjects.set(order, "moveBehavior", new CBehaviorMove(worker));
			assertSame(order, order.update(this.game));
		}
	}

	@Test
	void aBuildingOnAMineIsStartedFromTheSideOfTheMine() {
		footprint(8, 0);
		TestObjects.set(this.building, "canBeBuiltOnThem", true);
		assertTrue(ordered(new CBehaviorUndeadBuild(unit(SITE + 150, SITE))).isWithinRange(this.game));
		assertFalse(ordered(new CBehaviorUndeadBuild(unit(SITE + 200, SITE))).isWithinRange(this.game));
	}

	/** Where the worker stands before and after, from the middle of a Town Hall. */
	private static final float[][] PUT_DOWN = { { -95, 14, -208, 144 }, { -11, -94, -112, -208 }, { -9, 99, 112, 240 },
			{ -78, -53, -208, 80 }, { 94, 17, 240, -144 } };

	@Test
	void aWorkerIsPutDownOnTheFirstFreeCellFromItsOwnPlace() {
		footprint(16, 2);
		this.grid.blitRemovablePathingOverlayTexture(SITE, SITE, 270, this.building.getBuildingPathingPixelMap());
		for (final float[] row : PUT_DOWN) {
			final CUnit worker = unit(SITE + row[0], SITE + row[1]);
			TestObjects.call(ordered(new CBehaviorHumanBuild(worker)), "stepAside", new Class<?>[] { CSimulation.class },
					this.game);
			assertArrayEquals(new float[] { row[2], row[3] },
					new float[] { worker.getX() - SITE, worker.getY() - SITE }, "from " + row[0] + ", " + row[1]);
			this.collision.removeUnit(worker);
		}
	}

	@Test
	void aWorkerThatStandsFreeStaysWhereItIs() {
		footprint(4, 0);
		this.grid.blitRemovablePathingOverlayTexture(SITE, SITE, 270, this.building.getBuildingPathingPixelMap());
		final CUnit worker = unit(SITE - 97, SITE + 12);
		TestObjects.call(ordered(new CBehaviorHumanBuild(worker)), "stepAside", new Class<?>[] { CSimulation.class },
				this.game);
		assertEquals(SITE - 97, worker.getX());
		assertEquals(SITE + 12, worker.getY());
	}

	private static final int PAID_BACK = 580;

	private CBehaviorMove walkTo(final CBehaviorHumanBuild order, final CUnit worker) {
		final CBehaviorMove walk = new CBehaviorMove(worker);
		TestObjects.set(walk, "rangedBehavior", order);
		return walk;
	}

	private void giveUp(final CBehaviorMove walk) {
		TestObjects.call(walk, "onMoveGiveUp", new Class<?>[] { CSimulation.class }, this.game);
	}

	@Test
	void anEnemyOnTheSiteEndsTheOrderOfTheWorkerThatArrives() {
		footprint(4, 0);
		TestObjects.set(unit(SITE + 20, SITE), "playerIndex", 1);
		final CUnit worker = unit(SITE - 97, SITE);
		assertNull(TestObjects.call(ordered(new CBehaviorHumanBuild(worker)), "startStructure",
				new Class<?>[] { CSimulation.class }, this.game));
		assertEquals(List.of(CommandStringErrorKeys.UNABLE_TO_BUILD_THERE), this.errors);
		assertEquals(PAID_BACK, this.player.getGold());
	}

	@Test
	void aWorkerThatFindsNoWayToItsSiteSaysSoAndIsPaidBack() {
		footprint(4, 0);
		final CUnit worker = unit(200, 200);
		giveUp(walkTo(ordered(new CBehaviorHumanBuild(worker)), worker));
		assertEquals(List.of(CommandStringErrorKeys.UNABLE_TO_BUILD_THERE), this.errors);
		assertEquals(PAID_BACK, this.player.getGold());
	}

	@Test
	void aWorkerOrderedAwayIsPaidBackQuietly() {
		footprint(4, 0);
		final CUnit worker = unit(200, 200);
		walkTo(ordered(new CBehaviorHumanBuild(worker)), worker).end(this.game, true);
		assertEquals(List.of(), this.errors);
		assertEquals(PAID_BACK, this.player.getGold());
	}

	@Test
	void aWorkerWhoseSiteWasTakenOnItsWayIsPaidBackQuietly() {
		footprint(4, 0);
		final CUnit structure = unit(SITE, SITE);
		TestObjects.set(structure, "structure", true);
		this.grid.blitRemovablePathingOverlayTexture(SITE, SITE, 270, this.building.getBuildingPathingPixelMap());
		final CUnit worker = unit(200, 200);
		giveUp(walkTo(ordered(new CBehaviorHumanBuild(worker)), worker));
		assertEquals(List.of(), this.errors);
		assertEquals(PAID_BACK, this.player.getGold());
	}

	@Test
	void aWorkerWhoseBuildingDiesOrIsRemovedUnfinishedIsFreeAgain() {
		for (final CBehaviorOrcBuild order : new CBehaviorOrcBuild[] { new CBehaviorOrcBuild(unit(200, 200)),
				new CBehaviorNightElfBuild(unit(200, 200)) }) {
			final CUnit structure = unit(SITE, SITE);
			final CUnitProductionState production = new CUnitProductionState();
			production.constructing = true;
			TestObjects.set(structure, "production", production);
			TestObjects.set(order, "constructedStructure", structure);
			final CUnit worker = (CUnit) TestObjects.get(order, "unit");
			TestObjects.set(worker, "orders", new CUnitOrderState());
			final CBehavior idle = new CBehaviorMove(worker);
			worker.setDefaultBehavior(idle);
			assertSame(order, step(order));
			TestObjects.set(structure, "life", 0f);
			assertSame(idle, step(order));
			TestObjects.set(structure, "life", 100f);
			assertSame(order, step(order));
			TestObjects.set(structure, "removedFromGame", true);
			assertSame(idle, step(order), "taken away by a script");
		}
	}

	private CBehavior step(final CBehaviorOrcBuild order) {
		return (CBehavior) TestObjects.call(order, "update", new Class<?>[] { CSimulation.class, boolean.class },
				this.game, true);
	}
}
