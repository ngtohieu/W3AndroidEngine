package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitDeathVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * How far the units and structures of a computer player see; the edges are the ones measured on 1.29, to the right of
 * a unit at -5000.
 */
class ComputerSightCapTest {
	private static final int CELLS = 512;
	private static final float ORIGIN = -8192f;
	private static final int USER = 0;
	private static final int COMPUTER = 1;
	private static final War3ID TYPE = War3ID.fromString("etol");
	private static final War3ID OTHER_TYPE = War3ID.fromString("etoa");

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final Map<War3ID, CUnitType> types = new HashMap<>();
	private final PathingGrid grid;

	ComputerSightCapTest() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { ORIGIN, ORIGIN });
		final int corners = (CELLS / 4) + 1;
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "terrainData", new CTerrainData(
				CTerrainDataTest.map(corners, corners, (column, row) -> 2, (column, row) -> 0, (column, row) -> 0),
				'L'));
		TestObjects.set(this.game, "worldCollision",
				new CWorldCollision(new Rectangle(ORIGIN, ORIGIN, CELLS * 32f, CELLS * 32f), 64f));
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "dyingRevealRadius", 1000f);
		TestObjects.set(constants, "fogFlashTime", 3f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		final CUnitData unitData = new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID typeId) {
				return ComputerSightCapTest.this.types.get(typeId);
			}

			@Override
			public void addMissingDefaultAbilitiesToUnit(final CSimulation simulation,
					final HandleIdAllocator handleIdAllocator, final CUnitType unitTypeInstance,
					final boolean resetMana, final int manaInitial, final float speed, final CUnit unit) {
			}
		};
		TestObjects.set(unitData, "unitData", new DataTable(null));
		TestObjects.set(unitData, "upgradeData", new CUpgradeData(null, new DataTable(null), null, 1));
		TestObjects.set(this.game, "unitData", unitData);
		TestObjects.set(this.game, "players", new ArrayList<>(
				Arrays.asList(player(USER, CMapControl.USER), player(COMPUTER, CMapControl.COMPUTER))));
	}

	private CPlayer player(final int index, final CMapControl controller) {
		final War3MapConfigPlayer config = new War3MapConfigPlayer(index, 1);
		config.setController(controller);
		return new CPlayer(null, new float[2], config, new CPlayerFogOfWar(this.grid));
	}

	private CUnitType type(final War3ID id, final boolean building, final int sight, final float acquisitionRange) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "abilityList", Collections.emptyList());
		TestObjects.set(type, "attacks", Collections.emptyList());
		TestObjects.set(type, "dependencyOr", Collections.emptyList());
		TestObjects.set(type, "upgradesUsed", Collections.emptyList());
		TestObjects.set(type, "building", building);
		TestObjects.set(type, "sightRadiusDay", sight);
		TestObjects.set(type, "sightRadiusNight", sight);
		TestObjects.set(type, "defaultAcquisitionRange", acquisitionRange);
		this.types.put(id, type);
		return type;
	}

	private CUnit unit(final int player, final float x, final boolean building, final int sight,
			final float acquisitionRange) {
		final CUnit unit = new CUnit(1, player, x, 64f, 100f, TYPE, 0f, 0f, 100, 0f, 0, 0, 0, 0,
				type(TYPE, building, sight, acquisitionRange));
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.setUnitSpecificAttacks(new ArrayList<>());
		unit.initSightCap(this.game);
		return unit;
	}

	private float edge(final int player, final float x) {
		final CPlayerFogOfWar fog = this.game.getPlayer(player).getFogOfWar();
		float edge = x;
		while (fog.isVisible(this.game, this.grid, edge, 64f)) {
			edge += 1f;
		}
		return edge;
	}

	private float edgeOf(final CUnit unit) {
		unit.updateFogOfWar(this.game);
		return edge(unit.getPlayerIndex(), unit.getX());
	}

	@Test
	void unitsSeeAsFarAsTheirTypeAcquires() {
		assertEquals(-4480f, edgeOf(unit(COMPUTER, -5000f, false, 1400, 500f)));
	}

	@Test
	void aRiflemanSeesFiveCells() {
		assertEquals(-4352f, edgeOf(unit(COMPUTER, -5000f, false, 1400, 600f)));
	}

	@Test
	void towersSeeAsFarAsTheirTypeAcquires() {
		assertEquals(-4096f, edgeOf(unit(COMPUTER, -4992f, true, 1400, 700f)));
	}

	@Test
	void cannonTowersSeeSevenCells() {
		assertEquals(-3968f, edgeOf(unit(COMPUTER, -4992f, true, 1400, 800f)));
	}

	@Test
	void aSpiritTowerStandsOneCellBack() {
		assertEquals(-4096f, edgeOf(unit(COMPUTER, -5024f, true, 1400, 900f)));
	}

	@Test
	void aTreeOfLifeSeesFourCells() {
		assertEquals(-4352f, edgeOf(unit(COMPUTER, -4992f, true, 900, 500f)));
	}

	@Test
	void aTypeThatAcquiresNothingKeepsItsSight() {
		assertEquals(-3968f, edgeOf(unit(COMPUTER, -4992f, true, 900, 0f)));
	}

	@Test
	void anAcquisitionRangeBelowOneIsNone() {
		assertEquals(-3968f, edgeOf(unit(COMPUTER, -4992f, true, 900, 0.5f)));
	}

	@Test
	void aUsersStructureKeepsItsSight() {
		assertEquals(-3968f, edgeOf(unit(USER, -4992f, true, 900, 500f)));
	}

	@Test
	void theUnitsOwnAcquisitionRangeChangesNothing() {
		final CUnit tree = unit(COMPUTER, -4992f, true, 900, 500f);
		tree.setAcquisitionRange(100f);
		assertEquals(-4352f, edgeOf(tree));
	}

	@Test
	void aNewOwnerSeesWithTheNextRefreshAndItsOwnCap() {
		final CUnit tree = unit(USER, -4992f, true, 900, 500f);
		tree.setPlayerIndex(this.game, COMPUTER, false);
		assertEquals(-4992f, edge(COMPUTER, -4992f));
		assertEquals(-4352f, edgeOf(tree));
	}

	@Test
	void aNewTypeBringsItsOwnCap() {
		final CUnit tree = unit(COMPUTER, -4992f, true, 900, 0f);
		type(OTHER_TYPE, true, 900, 500f);
		CUnitTypes.setTypeId(tree, this.game, OTHER_TYPE, true);
		assertEquals(-4352f, edgeOf(tree));
	}

	private float edgeAfterDeath(final CUnit unit, final int player) {
		TestObjects.set(unit, "life", 0f);
		new CUnitDeathVisionFogModifier(unit).update(this.game, this.game.getPlayer(player), this.grid,
				this.game.getPlayer(player).getFogOfWar());
		return edge(player, unit.getX());
	}

	@Test
	void aDeadUnitShowsNoMoreThanItSaw() {
		assertEquals(-4352f, edgeAfterDeath(unit(COMPUTER, -4992f, true, 900, 500f), COMPUTER));
		assertEquals(-4480f, edgeAfterDeath(unit(USER, -4992f, true, 400, 500f), USER));
	}

	@Test
	void aDeadUnitShowsNoMoreThanTheGamesRadius() {
		assertEquals(-3968f, edgeAfterDeath(unit(USER, -4992f, true, 1800, 500f), USER));
	}
}
