package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDropInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Passengers leave a transport one per Duration of its hold (0.5 s): who went in first comes off first. */
class UnloadOrderTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int START = 100;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CPlayer player;
	private final CUnit zeppelin;
	private final CAbilityDrop drop = new CAbilityDrop(11, ID, ID, 100f);
	private final CAbilityDropInstant dropInstant = new CAbilityDropInstant(12, ID, ID);
	private final CAbilityLoad load = new CAbilityLoad(13, ID, ID, 100f, new HashSet<>());
	private final List<CUnit> passengers = new ArrayList<>();
	private final Map<Integer, CUnit> units = new HashMap<>();
	private final List<Integer> gone = new ArrayList<>();
	private CAbilityCargoHold hold = new CAbilityCargoHold(10, ID, ID, 8, 0.5f, 100f, 200f,
			EnumSet.of(CTargetType.GROUND));

	UnloadOrderTest() throws IOException {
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
		TestObjects.set(this.player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(this.player, "scores", new int[CPlayerScore.VALUES.length]);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player)));
		TestObjects.set(this.game, "regionManager",
				new CRegionManager(new Rectangle(0, 0, 2048, 2048), this.game.getPathingGrid()));
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(this.game, "handleIdToUnit", this.units);
		this.zeppelin = unit(1, 500);
		for (final CAbility ability : List.of(this.hold, this.drop, this.dropInstant, this.load)) {
			this.zeppelin.add(this.game, ability);
		}
		for (int i = 0; i < 4; i++) {
			board();
		}
	}

	private CUnit board() {
		final CUnit passenger = unit(20 + this.passengers.size(), 600);
		this.passengers.add(passenger);
		assertTrue(CAbilityLoad.loadUnit(this.game, this.zeppelin, passenger, false));
		return passenger;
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
		this.units.put(handleId, unit);
		return unit;
	}

	private void unloadAll() {
		assertTrue(this.zeppelin.order(this.game, OrderIds.unloadall, new AbilityPointTarget(500f, 500f)));
	}

	private void unload(final int passenger) {
		this.zeppelin.order(this.game, OrderIds.unload, this.passengers.get(passenger));
	}

	/** Runs the game and writes down who comes off, and after how many steps. */
	private String leave(final int steps) {
		final StringBuilder left = new StringBuilder();
		for (int i = 0; i <= steps; i++) {
			CUnitUpdate.update(this.zeppelin, this.game);
			for (int p = 0; p < this.passengers.size(); p++) {
				if (!this.passengers.get(p).isLoaded() && !this.gone.contains(p)) {
					this.gone.add(p);
					left.append((char) ('A' + p)).append(i).append(' ');
				}
			}
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
		}
		return left.toString().trim();
	}

	@Test
	void allLeaveInTheOrderTheyWentIn() {
		unloadAll();
		assertEquals("A0 B10 C20 D30", leave(60));
		assertTrue(this.hold.isEmpty());
	}

	@Test
	void whoBoardsAfterOneLeftGoesLast() {
		unload(1);
		assertEquals("B1", leave(20));
		board();
		unloadAll();
		assertEquals("A0 C10 D20 E30", leave(60));
	}

	@Test
	void aSingleUnloadDuringTheUnloadOfAllDoesNotJumpTheLine() {
		unloadAll();
		unload(2);
		assertEquals("A0 B10 C20 D30", leave(60));
	}

	@Test
	void singleUnloadsLeaveOneAfterTheOther() {
		unload(2);
		unload(0);
		unload(2);
		assertEquals("C1 A11", leave(60));
		unload(3);
		assertEquals("D1", leave(20));
		assertEquals(1, this.hold.getCargoCount());
	}

	@Test
	void whoWaitsForASingleUnloadKeepsTheTurnInTheUnloadOfAll() {
		unload(2);
		unloadAll();
		assertEquals("C0 A10 B20 D30", leave(60));
	}

	@Test
	void whoBoardsDuringTheUnloadOfAllStaysAboard() {
		unloadAll();
		assertEquals("A0", leave(5));
		board();
		assertEquals("B4 C14 D24", leave(60));
		assertEquals(1, this.hold.getCargoCount());
		unload(4);
		assertEquals("E1", leave(20));
	}

	@Test
	void aSingleUnloadWorksAfterAnUnloadOfAllThatWasOverAtOnce() {
		unload(0);
		unload(1);
		unload(2);
		assertEquals("A1 B11 C21", leave(40));
		unloadAll();
		assertEquals("D0", leave(20));
		board();
		unload(4);
		assertEquals("E1", leave(20));
	}

	@Test
	void anotherOrderEndsTheUnloadOfAll() {
		unloadAll();
		assertEquals("A0", leave(5));
		this.zeppelin.order(this.game, OrderIds.stop, null);
		assertEquals("", leave(40));
		unload(3);
		unload(1);
		assertEquals("D1 B11", leave(40));
	}

	@Test
	void aPassengerRemovedWhileItWaitsHoldsNobodyUp() {
		unload(0);
		unload(1);
		this.hold.removeUnit(this.passengers.get(0));
		assertEquals("A0 B1", leave(30));
		unload(2);
		assertEquals("C1", leave(30));
	}

	@Test
	void switchedOffHoldForgetsTheLine() {
		unload(0);
		unload(1);
		final StateModBuff buff = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
		this.zeppelin.addStateModBuff(buff);
		this.zeppelin.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		assertEquals("", leave(30));
		this.zeppelin.removeStateModBuff(buff);
		this.zeppelin.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		assertEquals("", leave(30));
		unload(1);
		assertEquals("B1", leave(30));
	}

	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return object == CUnitAnimationListener.NONE ? "none" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return CUnitAnimationListener.NONE;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	@Test
	void theLineIsKeptOverASave() throws IOException {
		unload(3);
		unload(1);
		unload(0);
		assertEquals("D1", leave(1 + 1));
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(this.zeppelin);
		}
		final CUnit loaded;
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			loaded = (CUnit) new SavedObjectGraph.Reader(new Rules(), writer.finishTable(), bodies).readRoot();
		}
		loaded.setUnitAnimationListener(CUnitAnimationListener.NONE);
		final CAbilityCargoHold loadedHold = loaded.getCargoData();
		final CUnit a = loadedHold.getUnit(0);
		final CUnit b = loadedHold.getUnit(1);
		final CUnit c = loadedHold.getUnit(2);
		final Map<Integer, CAbility> abilities = new HashMap<>();
		for (final CAbility ability : loaded.getAbilities()) {
			abilities.put(ability.getHandleId(), ability);
		}
		TestObjects.set(this.game, "handleIdToAbility", abilities);
		assertTrue(loaded.order(this.game, OrderIds.unloadall, new AbilityPointTarget(500f, 500f)));
		final Map<CUnit, String> names = Map.of(a, "A", b, "B", c, "C");
		final List<String> left = new ArrayList<>();
		for (int i = 0; i < 40; i++) {
			for (final CUnit passenger : List.of(a, b, c)) {
				if (!passenger.isLoaded() && !left.contains(names.get(passenger))) {
					left.add(names.get(passenger));
				}
			}
			CUnitUpdate.update(loaded, this.game);
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		}
		assertEquals(List.of("B", "A", "C"), left);
	}
}
