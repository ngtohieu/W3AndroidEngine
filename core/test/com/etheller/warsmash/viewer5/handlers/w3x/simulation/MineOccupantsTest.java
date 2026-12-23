package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** What a mine shows and pays when a unit working in it dies, is removed, is let out, changes hands, or the mine ends. */
class MineOccupantsTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int START = 100;

	private static final class NoUnitTypes extends CUnitData {
		private NoUnitTypes() {
			super(null, null, null, null, null, 1, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return null;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CPlayer player;
	private final CUnit mine;
	private final Set<SecondaryTag> shown = EnumSet.noneOf(SecondaryTag.class);
	private final CAbilityCargoHoldEntangledMine hold = new CAbilityCargoHoldEntangledMine(10, ID, ID, 5, 0.5f, 100f,
			EnumSet.of(CTargetType.GROUND));
	private final List<CUnit> wisps = new ArrayList<>();

	MineOccupantsTest() throws IOException {
		TestObjects.set(this.game, "gameTurnTick", START);
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(new DataTable(StringBundle.EMPTY) {
			{
				put("Misc", new Element("Misc", this));
			}
		}));
		TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f));
		final War3MapWpm openGround = new War3MapWpm(null);
		openGround.getSize()[0] = 64;
		openGround.getSize()[1] = 64;
		openGround.setPathing(new short[64 * 64]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(openGround, new float[] { 0, 0 }));
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		this.player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(this.player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.player, "disabledAbilities", new HashSet<>());
		TestObjects.set(this.player, "foodWaiters", new LinkedHashMap<>());
		TestObjects.set(this.player, "fogModifiersAfterUnits", new ArrayList<>());
		TestObjects.set(this.player, "fogModifiers", new ArrayList<>());
		TestObjects.set(this.player, "rawcodeToTechtreeUnlocked", new HashMap<>());
		TestObjects.set(this.player, "rawcodeToTechtreeInProgress", new HashMap<>());
		TestObjects.set(this.player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(this.player, "scores", new int[CPlayerScore.VALUES.length]);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player)));
		TestObjects.set(this.game, "regionManager",
				new CRegionManager(new Rectangle(0, 0, 2048, 2048), this.game.getPathingGrid()));
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(this.game, "unitData", TestObjects.allocate(NoUnitTypes.class));
		this.mine = unit(1, 500);
		this.mine.setUnitAnimationListener(listener(this.shown));
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					final Class<?> result = method.getReturnType();
					if (result.isInterface()) {
						return silent(result);
					}
					return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
				}));
	}

	private CUnit unit(final int handleId, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "abilityList", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "cargoSize", 1);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = new CUnit(handleId, 0, x, 500f, 1000f, ID, 0f, 0f, 1000, 0f, 1000, 0, 0, 0, type);
		unit.setUnitSpecificAttacks(new ArrayList<>());
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.stopBehavior;
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private static CUnitAnimationListener listener(final Set<SecondaryTag> shown) {
		return (CUnitAnimationListener) Proxy.newProxyInstance(CUnitAnimationListener.class.getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("addSecondaryTag")) {
						return shown.add((SecondaryTag) args[0]);
					}
					if (method.getName().equals("removeSecondaryTag")) {
						return shown.remove(args[0]);
					}
					return method.getReturnType() == boolean.class ? (Object) false : null;
				});
	}

	private void entangleWithWisps(final int count) {
		this.mine.add(this.game, (CAbility) this.hold);
		for (int i = 0; i < count; i++) {
			final CUnit wisp = unit(20 + i, 600);
			this.wisps.add(wisp);
			assertTrue(CAbilityLoad.loadUnit(this.game, this.mine, wisp, false));
		}
	}

	private void assertShows(final SecondaryTag tag) {
		assertEquals(tag == null ? EnumSet.noneOf(SecondaryTag.class) : EnumSet.of(tag), this.shown);
	}

	@Test
	void aWispRemovedInsideNoLongerShows() {
		entangleWithWisps(3);
		assertShows(SecondaryTag.THIRD);
		this.wisps.get(0).onRemove(this.game);
		assertShows(SecondaryTag.SECOND);
		this.wisps.get(2).onRemove(this.game);
		assertShows(SecondaryTag.FIRST);
		this.wisps.get(1).onRemove(this.game);
		assertShows(null);

		final CUnit next = unit(30, 600);
		assertTrue(CAbilityLoad.loadUnit(this.game, this.mine, next, false));
		assertShows(SecondaryTag.FIRST);
	}

	@Test
	void theWispsLetOutOneByOneOrByTheEndOfTheMineNoLongerShow() {
		entangleWithWisps(4);
		this.hold.dropUnitByIndex(this.game, this.mine, 1);
		assertShows(SecondaryTag.THIRD);
		this.wisps.get(1).onRemove(this.game);
		assertShows(SecondaryTag.THIRD);
		this.mine.kill(this.game);
		assertShows(null);
		assertEquals(0, this.hold.getCargoCount());
	}

	@Test
	void theMineShowsTheSameWispsForANewOwner() {
		entangleWithWisps(2);
		this.mine.setPlayerIndex(this.game, 0, true);
		assertShows(SecondaryTag.SECOND);
	}

	@Test
	void anAcolyteRemovedAtTheMineGivesItsPlaceBack() {
		final CAbilityBlightedGoldMine haunted = new CAbilityBlightedGoldMine(40, ID, ID, 10, 1f, 5, 100f);
		haunted.setParentMine(null, new CAbilityGoldMine(41, ID, ID, 1000, 1f, 1));
		this.mine.add(this.game, (CAbility) haunted);
		final List<CUnit> acolytes = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			acolytes.add(acolyteAt(haunted, 50 + i));
		}
		assertEquals(5, miners(haunted));
		acolytes.get(3).onRemove(this.game);
		assertEquals(4, miners(haunted));
		acolytes.get(1).kill(this.game);
		assertEquals(3, miners(haunted));
		acolytes.get(1).onRemove(this.game);
		assertEquals(3, miners(haunted));
		acolyteAt(haunted, 60);
		acolyteAt(haunted, 61);
		assertEquals(5, miners(haunted));
	}

	/** An Acolyte that works at the mine. */
	private CUnit acolyteAt(final CAbilityBlightedGoldMine haunted, final int handleId) {
		final CUnit acolyte = unit(handleId, 600);
		final CAbilityAcolyteHarvest harvest = new CAbilityAcolyteHarvest(100 + handleId, ID, ID, 1000f, 1f);
		acolyte.add(this.game, (CAbility) harvest);
		final CBehaviorAcolyteHarvest work = (CBehaviorAcolyteHarvest) harvest.begin(this.game, acolyte, 0, 0, false,
				this.mine);
		acolyte.orders.currentBehavior = work;
		assertNotEquals(CAbilityBlightedGoldMine.NO_MINER, haunted.tryAddMiner(acolyte, work));
		TestObjects.set(work, "harvesting", true);
		return acolyte;
	}

	private static int miners(final CAbilityBlightedGoldMine haunted) {
		return (Integer) TestObjects.get(haunted, "currentActiveMinerCount");
	}
}
