package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CComputerCasting;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A worker's walk to its site, on the real grid with the real path search, until it starts the building. */
class BuildSiteWalkTest {
	private static final int CELLS = 96;
	private static final float SIZE = CELLS * 32f;
	private static final float SITE = SIZE / 2;
	private static final int MIDDLE = CELLS / 2;
	/** Seconds the walk alone takes, and a little; the walk gives up only after about 15 more. */
	private static final int SOON = 200;

	private CSimulation game;
	private PathingGrid grid;
	private CUnitType building;
	private final List<CUnit> units = new ArrayList<>();
	private int nextHandleId = 1;

	private interface Ground {
		short at(int x, int y);
	}

	private void makeMap(final CMapControl control, final int cells, final int rim, final Ground ground)
			throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		final short[] pathing = new short[CELLS * CELLS];
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < CELLS; x++) {
				pathing[(y * CELLS) + x] = ground.at(x, y);
			}
		}
		wpm.setPathing(pathing);
		this.units.clear();
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "wayGates", new CWayGates());
		final Rectangle bounds = new Rectangle(0, 0, SIZE, SIZE);
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(bounds, 64f));
		TestObjects.set(this.game, "regionManager", new CRegionManager(bounds, this.grid));
		TestObjects.set(this.game, "terrainData", new CTerrainData(
				CTerrainDataTest.map(30, 30, (column, row) -> 2, (column, row) -> 0, (column, row) -> 0), 'L'));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "damageBonusTable",
				new float[CAttackType.values().length][CDefenseType.values().length]);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		player.setController(control);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[1]);
		TestObjects.set(this.game, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID rawcode) {
				return BuildSiteWalkTest.this.building;
			}
		});
		this.building = TestObjects.allocate(CUnitType.class);
		TestObjects.set(this.building, "abilityList", new ArrayList<>());
		TestObjects.set(this.building, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(this.building, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		final int[] pixels = new int[cells * cells];
		for (int y = rim; y < (cells - rim); y++) {
			Arrays.fill(pixels, (y * cells) + rim, ((y + 1) * cells) - rim, 0xFFFF00FF);
		}
		TestObjects.set(this.building, "buildingPathingPixelMap", new ArgbImage(cells, cells, pixels));
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(
				Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
					final Class<?> result = method.getReturnType();
					return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
				}));
	}

	private CUnit unit(final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "collisionSize", 16f);
		final CUnit unit = new CUnit(this.nextHandleId++, 0, x, y, 100f, War3ID.fromString("hpea"), 0f, 0f, 100, 0f, 0,
				190, 522, 0, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		unit.add(this.game, new CAbilityMove(this.nextHandleId++));
		this.game.getWorldCollision().addUnit(unit);
		this.units.add(unit);
		return unit;
	}

	/** Notes where the worker would start the building, and goes no further. */
	private static final class Order extends CBehaviorHumanBuild {
		private boolean started;

		private Order(final CUnit unit) {
			super(unit);
		}

		@Override
		protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
			this.started = true;
			return this.unit.getStopBehavior();
		}
	}

	private Order build(final CUnit worker, final int ticks) {
		final Order order = new Order(worker);
		worker.beginBehavior(this.game,
				order.reset(this.game, new AbilityPointTarget(SITE, SITE), War3ID.fromString("htow").getValue(), 1));
		for (int i = 0; (i < ticks) && !order.started; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			for (final CUnit unit : this.units) {
				CUnitUpdate.update(unit, this.game);
			}
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
		}
		return order;
	}

	private boolean canBePlaced(final CUnit worker) {
		return !AbstractCAbilityBuild.isBuildLocationObstructed(this.game, this.building,
				this.building.getBuildingPathingPixelMap(), false, SITE, SITE, worker,
				new BuildOnBuildingIntersector());
	}

	private static float fromMiddle(final CUnit worker) {
		return (float) Math.hypot(worker.getX() - SITE, worker.getY() - SITE);
	}

	private void army(final int across) {
		for (int y = 0; y < across; y++) {
			for (int x = 0; x < across; x++) {
				unit((SITE + ((x - (across / 2)) * 32)) + 16, (SITE + ((y - (across / 2)) * 32)) + 16);
			}
		}
	}

	@Test
	void aWorkerHeldUpByTheArmyOnItsSiteStartsFromTheEdge() throws IOException {
		for (final CMapControl control : new CMapControl[] { CMapControl.USER, CMapControl.COMPUTER }) {
			makeMap(control, 16, 2, (x, y) -> 0);
			army(12);
			final CUnit worker = unit(SITE - 600, SITE + 20);
			final Order order = build(worker, SOON);
			assertTrue(order.started, control + " at " + fromMiddle(worker));
			assertTrue(fromMiddle(worker) > 180, "at " + fromMiddle(worker));
			assertTrue(canBePlaced(worker));
		}
	}

	@Test
	void aWorkerWalksRoundTheFewUnitsOnItsSite() throws IOException {
		for (final CMapControl control : new CMapControl[] { CMapControl.USER, CMapControl.COMPUTER }) {
			makeMap(control, 16, 2, (x, y) -> 0);
			for (int y = -3; y <= 3; y++) {
				unit(SITE - 176, (SITE + (y * 32)) + 16);
			}
			final CUnit worker = unit(SITE - 600, SITE + 20);
			final Order order = build(worker, SOON);
			assertTrue(order.started, control + " at " + fromMiddle(worker));
			assertTrue(fromMiddle(worker) <= 100, "at " + fromMiddle(worker));
		}
	}

	@Test
	void aWorkerThatDoesNotTouchItsSiteDoesNotStart() throws IOException {
		makeMap(CMapControl.USER, 4, 0, (x, y) -> 0);
		army(12);
		assertFalse(build(unit(SITE - 600, SITE + 20), 2 * SOON).started);
	}

	/** Water from the third column of the site on: the shore runs through the site, too far from its middle. */
	@Test
	void aWorkerStartsABuildingAtTheWaterFromTheShore() throws IOException {
		for (final CMapControl control : new CMapControl[] { CMapControl.USER, CMapControl.COMPUTER }) {
			for (final int land : new int[] { 0, 2 }) {
				makeMap(control, 12, 0, (x, y) -> x >= ((MIDDLE - 6) + land) ? PathingFlags.UNWALKABLE : 0);
				for (final float y : new float[] { 20, 500 }) {
					final CUnit worker = unit(SITE - 600, SITE + y);
					final Order order = build(worker, SOON);
					assertTrue(order.started, control + ", land " + land + ", at " + fromMiddle(worker));
					assertTrue(fromMiddle(worker) > 100);
					assertTrue(canBePlaced(worker));
					this.units.remove(worker);
					this.game.getWorldCollision().removeUnit(worker);
				}
			}
		}
	}
}
