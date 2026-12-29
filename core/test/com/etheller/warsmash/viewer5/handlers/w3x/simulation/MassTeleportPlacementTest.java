package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemTownPortal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityMassTeleport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** Who a Mass Teleport takes along and where each of them stands afterwards. */
class MassTeleportPlacementTest {
	private static final int CORNERS = 41;
	private static final int CELLS = (CORNERS - 1) * 4;
	private static final float LEFT = CTerrainDataTest.ORIGIN_X;
	private static final float BOTTOM = CTerrainDataTest.ORIGIN_Y;
	/** The measured place of the target, -4300 1800, moved by whole map squares onto this small map. */
	private static final float MOVED_X = 5120;
	private static final float TARGET_X = -4300 + MOVED_X;
	private static final float TARGET_Y = 1800;
	private static final float AWAY = 3500;

	static class TestUnit extends CUnit {
		List<Integer> orders;

		TestUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed) {
			return true;
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			this.orders.add(orderId);
			return true;
		}
	}

	private final List<CUnit> units = new ArrayList<>();
	private final short[] pathing = new short[CELLS * CELLS];
	private final List<String> errors = new ArrayList<>();
	private CSimulation game;
	private int made;
	private float area = 800;

	private void block(final float x, final float y) {
		final int column = (int) Math.floor((x - LEFT) / 32f);
		final int row = (int) Math.floor((y - BOTTOM) / 32f);
		this.pathing[(row * CELLS) + column] = PathingFlags.UNWALKABLE;
	}

	private void start(final boolean clusterConstant) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(this.pathing);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { LEFT, BOTTOM });
		final Rectangle bounds = new Rectangle(LEFT, BOTTOM, CELLS * 32f, CELLS * 32f);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "massTeleportCluster", clusterConstant);
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(bounds, 64f));
		this.units.clear();
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "regionManager", new CRegionManager(bounds, grid));
		TestObjects.set(this.game, "terrainData", new CTerrainData(CTerrainDataTest.map(CORNERS, CORNERS,
				(column, row) -> 2, (column, row) -> 0, (column, row) -> 0), 'L'));
		TestObjects.set(this.game, "simulationRenderController", stub(SimulationRenderController.class));
		TestObjects.set(this.game, "commandErrorListener", stub(CommandErrorListener.class));
	}

	private Object stub(final Class<?> type) {
		return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			if (method.getName().equals("showInterfaceError")) {
				this.errors.add(args[0] + " " + args[1]);
			}
			return method.getReturnType() == SimulationRenderComponentModel.class
					? stub(SimulationRenderComponentModel.class)
					: null;
		});
	}

	private TestUnit unit(final float x, final float y, final float collisionSize, final int level,
			final int heroLevel) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "level", level);
		final TestUnit unit = TestObjects.allocate(TestUnit.class);
		final List<CAbility> abilities = new ArrayList<>();
		if (heroLevel > 0) {
			final CAbilityHero hero = TestObjects.allocate(CAbilityHero.class);
			TestObjects.set(hero, "heroLevel", heroLevel);
			abilities.add(hero);
		}
		this.made++;
		unit.orders = new ArrayList<>();
		TestObjects.set(unit, "handleId", 1000 + this.made);
		unit.setCreationOrder(this.made);
		TestObjects.set(unit, "playerIndex", 3);
		TestObjects.set(unit, "abilities", abilities);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", new CUnitPlacementState());
		TestObjects.set(unit, "death", new CUnitDeathState());
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "containingRegions", new HashSet<CRegion>());
		TestObjects.set(unit, "priorContainingRegions", new HashSet<CRegion>());
		TestObjects.set(unit, "moveBehavior", new CBehaviorMove(unit));
		unit.setX(x);
		unit.setY(y);
		this.game.getWorldCollision().addUnit(unit);
		this.units.add(unit);
		return unit;
	}

	/** A target that takes no room itself. */
	private TestUnit spot(final float x, final float y) {
		final TestUnit unit = footman(x, y);
		this.game.getWorldCollision().removeUnit(unit);
		this.units.remove(unit);
		return unit;
	}

	private TestUnit archmage() {
		return unit(AWAY, AWAY, 32, 5, 6);
	}

	private TestUnit footman(final float x, final float y) {
		return unit(x, y, 31, 2, 0);
	}

	private void teleport(final CUnit caster, final AbilityTarget target, final int units, final boolean clustering) {
		final CAbilityMassTeleport ability = new CAbilityMassTeleport(1, War3ID.fromString("AHmt"));
		TestObjects.set(ability, "numberOfUnitsTeleported", units);
		TestObjects.set(ability, "useTeleportClustering", clustering);
		TestObjects.set(ability, "areaOfEffect", this.area);
		assertFalse(ability.doChannelTick(this.game, caster, target));
	}

	private static void assertAt(final float x, final float y, final CUnit unit) {
		assertArrayEquals(new float[] { x, y }, new float[] { unit.getX(), unit.getY() },
				unit.getX() + " " + unit.getY());
	}

	private static boolean stayed(final TestUnit unit, final float x, final float y) {
		return (unit.getX() == x) && (unit.getY() == y) && unit.orders.isEmpty();
	}

	@Test
	void theFollowersStandRoundTheCasterNotRoundTheTarget() throws IOException {
		start(true);
		final CUnit target = footman(TARGET_X, TARGET_Y);
		final TestUnit caster = archmage();
		final TestUnit first = footman(AWAY - 200, AWAY);
		final TestUnit second = footman(AWAY + 200, AWAY);
		teleport(caster, target, 24, true);
		assertEquals(-4240 + MOVED_X, caster.getX());
		assertEquals(-4208 + MOVED_X, first.getX());
		assertEquals(-4272 + MOVED_X, second.getX());
		assertEquals(Arrays.asList(OrderIds.stop), first.orders);
		assertEquals(Arrays.asList(), caster.orders);
		assertEquals(Arrays.asList(), this.errors);
	}

	@Test
	void aTownPortalTakesThoseMadeFirstWhateverTheirHandles() throws IOException {
		start(true);
		final TestUnit caster = archmage();
		final TestUnit first = footman(AWAY - 200, AWAY);
		final TestUnit second = footman(AWAY + 200, AWAY);
		final TestUnit last = footman(AWAY, AWAY + 200);
		// made last, with the handle of a unit that is gone
		TestObjects.set(last, "handleId", 900);
		final CAbilityItemTownPortal portal = new CAbilityItemTownPortal(1, War3ID.fromString("AItp"));
		TestObjects.set(portal, "numberOfUnits", 3);
		TestObjects.set(portal, "useClustering", true);
		TestObjects.set(portal, "areaOfEffect", this.area);
		TestObjects.set(portal, "destination", footman(TARGET_X, TARGET_Y));
		TestObjects.set(portal, "destinationX", TARGET_X);
		TestObjects.set(portal, "destinationY", TARGET_Y);
		assertFalse(portal.doChannelTick(this.game, caster, null));
		assertFalse(first.orders.isEmpty());
		assertFalse(second.orders.isEmpty());
		assertTrue(stayed(last, AWAY, AWAY + 200));
	}

	@Test
	void aHeroAndTheNearestGoWhenThereAreTooMany() throws IOException {
		start(true);
		final TestUnit caster = archmage();
		final List<TestUnit> footmen = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			footmen.add(footman(AWAY + 700 - (i * 20), AWAY));
		}
		final TestUnit hero = unit(AWAY, AWAY - 780, 32, 5, 1);
		teleport(caster, spot(TARGET_X, TARGET_Y), 24, true);
		assertFalse(stayed(hero, AWAY, AWAY - 780));
		for (int i = 0; i < 30; i++) {
			assertEquals(i < 8, stayed(footmen.get(i), AWAY + 700 - (i * 20), AWAY), "footman " + i);
		}
	}

	@Test
	void theHigherLevelGoesBeforeTheNearerAndTheNewerBeforeTheOlder() throws IOException {
		start(true);
		final TestUnit caster = archmage();
		final TestUnit near = footman(AWAY + 100, AWAY);
		final TestUnit knight = unit(AWAY + 600, AWAY, 31, 4, 0);
		final TestUnit older = footman(AWAY - 80, AWAY);
		final TestUnit newer = footman(AWAY, AWAY + 80);
		teleport(caster, spot(TARGET_X, TARGET_Y), 3, true);
		assertFalse(knight.orders.isEmpty());
		assertFalse(newer.orders.isEmpty());
		assertTrue(stayed(older, AWAY - 80, AWAY));
		assertTrue(stayed(near, AWAY + 100, AWAY));
	}

	@Test
	void withoutClusteringTheyKeepTheirPlacesRoundTheCaster() throws IOException {
		for (final boolean byAbility : new boolean[] { true, false }) {
			start(byAbility);
			final CUnit target = footman(TARGET_X, TARGET_Y);
			final TestUnit caster = archmage();
			final TestUnit follower = footman(AWAY - 300, AWAY + 200);
			teleport(caster, target, 24, !byAbility);
			assertAt(caster.getX() - 300, caster.getY() + 200, follower);
		}
	}

	@Test
	void withoutClusteringAFollowerWithoutRoomAtItsPlaceGoesToTheCaster() throws IOException {
		// The left part of the map is solid: no cell of the whole search round the old offset is free.
		for (int column = 0; column < 80; column++) {
			for (int row = 0; row < CELLS; row++) {
				block(LEFT + (column * 32), BOTTOM + (row * 32));
			}
		}
		this.area = 1200;
		final AbilityPointTarget besideTheEdge = new AbilityPointTarget(LEFT + (80 * 32) + 48, 1008);
		final float[][] places = new float[2][];
		for (int i = 0; i < 2; i++) {
			start(true);
			final TestUnit caster = archmage();
			final TestUnit follower = footman(AWAY - 1150, AWAY);
			teleport(caster, spot(besideTheEdge.x, besideTheEdge.y), 24, i == 0);
			assertAt(besideTheEdge.x, besideTheEdge.y, caster);
			places[i] = new float[] { follower.getX(), follower.getY() };
		}
		assertArrayEquals(places[0], places[1]);
		assertTrue(Math.hypot(places[1][0] - besideTheEdge.x, places[1][1] - besideTheEdge.y) < 150);
		assertEquals(Arrays.asList(), this.errors);
	}

	@Test
	void nobodyTravelsWhenTheCasterFindsNoPlace() throws IOException {
		// All cells that the search of 31 rings from the target reaches are solid.
		for (int column = -33; column <= 33; column++) {
			for (int row = -33; row <= 33; row++) {
				final float x = 1200 + (column * 32);
				final float y = 1200 + (row * 32);
				if ((x >= LEFT) && (y >= BOTTOM)) {
					block(x, y);
				}
			}
		}
		start(true);
		final TestUnit caster = archmage();
		final TestUnit follower = footman(AWAY - 200, AWAY);
		teleport(caster, spot(1200, 1200), 24, true);
		assertAt(AWAY, AWAY, caster);
		assertTrue(stayed(follower, AWAY - 200, AWAY));
	}

	/** A walled yard of the given number of cells inside, the caster's target in its middle. */
	private void yard(final int inside) {
		for (int column = -4; column < (inside + 4); column++) {
			for (int row = -4; row < (inside + 4); row++) {
				if ((column < 0) || (row < 0) || (column >= inside) || (row >= inside)) {
					block(1024 + (column * 32), 1024 + (row * 32));
				}
			}
		}
	}

	@Test
	void aFollowerIsNotPutWhereItCouldNotWalkFromTheCaster() throws IOException {
		yard(8);
		start(true);
		final TestUnit caster = archmage();
		final List<TestUnit> followers = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			followers.add(footman(AWAY - 300 + (i * 50), AWAY + 200));
		}
		teleport(caster, spot(1024 + 112, 1024 + 112), 24, true);
		int stayed = 0;
		for (int i = 0; i < 12; i++) {
			final TestUnit follower = followers.get(i);
			if (stayed(follower, AWAY - 300 + (i * 50), AWAY + 200)) {
				stayed++;
				continue;
			}
			assertTrue((follower.getX() > 1024) && (follower.getX() < (1024 + 256)) && (follower.getY() > 1024)
					&& (follower.getY() < (1024 + 256)), follower.getX() + " " + follower.getY());
		}
		assertTrue((stayed > 0) && (stayed < 12), "" + stayed);
		assertEquals(Arrays.asList("3 " + CommandStringErrorKeys.A_UNIT_COULD_NOT_BE_TELEPORTED), this.errors);
	}

	@Test
	void sentToAPointTheyArriveBesideTheOwnUnitNearestToIt() throws IOException {
		start(true);
		final TestUnit nearest = footman(TARGET_X, TARGET_Y);
		footman(TARGET_X + 1000, TARGET_Y);
		TestObjects.set(footman(TARGET_X + 300, TARGET_Y), "playerIndex", 4);
		final TestUnit caster = archmage();
		final TestUnit follower = footman(AWAY - 200, AWAY);
		teleport(caster, new AbilityPointTarget(TARGET_X + 400, TARGET_Y), 24, true);
		assertAt(-4240 + MOVED_X, caster.getY(), caster);
		assertTrue(caster.distance(nearest) < 100, caster.getX() + " " + caster.getY());
		assertTrue(follower.distance(caster) < 150, follower.getX() + " " + follower.getY());
	}

	@Test
	void theCasterItselfMayBeTheTarget() throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(
				"[AHmt]\nDataA1=24\nDataB1=3\nDataC1=1\nArea1=700\n".getBytes(StandardCharsets.UTF_8)), true);
		final CAbilityMassTeleport teleport = new CAbilityMassTeleport(1, War3ID.fromString("AHmt"));
		teleport.setTargetsAllowed(EnumSet.of(CTargetType.PLAYERUNITS, CTargetType.NEUTRAL, CTargetType.ALLIES));
		teleport.populateData(table.get("AHmt"), 1);
		assertTrue(teleport.getTargetsAllowed().contains(CTargetType.SELF));
	}
}
