package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDropInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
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
import org.junit.jupiter.api.Test;

/** A transport under Polymorph or Hex: its hold is switched off, and whoever is inside stays inside until the end. */
class PolymorphedTransportTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int START = 100;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CPlayer player;
	private final CUnit zeppelin;
	private final CAbilityDrop drop = new CAbilityDrop(11, ID, ID, 100f);
	private final CAbilityDropInstant dropInstant = new CAbilityDropInstant(12, ID, ID);
	private final CAbilityLoad load = new CAbilityLoad(13, ID, ID, 100f, new HashSet<>());
	private final List<CUnit> passengers = new ArrayList<>();
	private CAbilityCargoHold hold = new CAbilityCargoHold(10, ID, ID, 8, 0.5f, 100f, 200f,
			EnumSet.of(CTargetType.GROUND));

	PolymorphedTransportTest() throws IOException {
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
		this.zeppelin = unit(1, 500);
		for (final CAbility ability : List.of(this.hold, this.drop, this.dropInstant, this.load)) {
			this.zeppelin.add(this.game, ability);
		}
		for (int i = 0; i < 3; i++) {
			final CUnit passenger = unit(2 + i, 600);
			this.passengers.add(passenger);
			assertTrue(CAbilityLoad.loadUnit(this.game, this.zeppelin, passenger, false));
		}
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

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			CUnitUpdate.update(this.zeppelin, this.game);
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
		}
	}

	private StateModBuff polymorph() {
		final StateModBuff buff = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
		this.zeppelin.addStateModBuff(buff);
		this.zeppelin.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		return buff;
	}

	private void end(final StateModBuff buff) {
		this.zeppelin.removeStateModBuff(buff);
		this.zeppelin.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
	}

	private boolean canUse(final CAbility ability, final int orderId) {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(this.game, this.zeppelin, 0, orderId, false, receiver);
		return receiver.isOk();
	}

	private void assertUsable(final boolean usable) {
		assertEquals(usable, canUse(this.hold, OrderIds.unload));
		assertEquals(usable, canUse(this.drop, OrderIds.unloadall));
		assertEquals(usable, canUse(this.dropInstant, OrderIds.unloadallinstant));
		assertEquals(usable, canUse(this.load, OrderIds.load));
	}

	private void assertInside(final int count) {
		assertEquals(count, this.hold.getCargoCount());
		for (int i = 0; i < this.passengers.size(); i++) {
			assertEquals(i < count, this.passengers.get(i).isHidden());
			assertEquals(i < count, this.passengers.get(i).isLoaded());
		}
	}

	@Test
	void thePassengersStayInsideUntilTheEnd() {
		assertUsable(true);
		final StateModBuff buff = polymorph();
		for (int second = 0; second < 10; second++) {
			steps(20);
			assertInside(3);
			assertUsable(false);
		}
		end(buff);
		assertInside(3);
		assertUsable(true);
		this.hold.checkBeforeQueue(this.game, this.zeppelin, 0, OrderIds.unload, false, this.passengers.get(2));
		steps(2);
		assertInside(2);
	}

	@Test
	void aUnitToldToComeOffStaysInside() {
		this.hold.checkBeforeQueue(this.game, this.zeppelin, 0, OrderIds.unload, false, this.passengers.get(2));
		polymorph();
		steps(2);
		assertInside(3);
	}

	@Test
	void anUnloadingUnderWayEnds() {
		final CBehavior unloading = this.drop.begin(this.game, this.zeppelin, 0, OrderIds.unloadall, false,
				new AbilityPointTarget(500, 500));
		this.zeppelin.orders.currentBehavior = unloading;
		steps(5);
		polymorph();
		steps(40);
		assertEquals(2, this.hold.getCargoCount());
		assertFalse(this.passengers.get(0).isHidden());
		assertFalse(this.zeppelin.getCurrentBehavior() == unloading);
	}

	@Test
	void nobodyGoesIn() {
		final CUnit late = unit(9, 600);
		final StateModBuff buff = polymorph();
		assertFalse(CAbilityLoad.loadUnit(this.game, this.zeppelin, late, true));
		end(buff);
		assertTrue(CAbilityLoad.loadUnit(this.game, this.zeppelin, late, true));
	}

	@Test
	void theHoldEmptiesWithItsAbility() {
		polymorph();
		this.zeppelin.remove(this.game, (CAbility) this.hold);
		assertInside(0);
	}

	@Test
	void theHoldEmptiesWithItsAbilityWithoutTheSpellToo() {
		this.zeppelin.remove(this.game, (CAbility) this.hold);
		assertInside(0);
	}

	@Test
	void theHoldEmptiesWhenTheTransportDies() {
		polymorph();
		this.hold.onDeath(this.game, this.zeppelin);
		assertInside(0);
	}

	private void allow(final War3ID id, final boolean allowed) {
		TestObjects.set(this.player, "disabledAbilities", allowed ? new HashSet<>() : new HashSet<>(List.of(id)));
	}

	@Test
	void aHoldAScriptSwitchesOffEmpties() {
		allow(ID, false);
		this.zeppelin.checkDisabledAbilities(this.game, true);
		assertTrue(this.hold.isDisabled());
		assertInside(0);
	}

	@Test
	void aHoldAScriptSwitchesOffUnderTheSpellEmptiesAfterIt() {
		final StateModBuff buff = polymorph();
		allow(ID, false);
		this.zeppelin.checkDisabledAbilities(this.game, true);
		steps(20);
		assertInside(3);
		end(buff);
		steps(1);
		assertTrue(this.hold.isDisabled());
		assertInside(0);
	}

	/** The workers of a burrow that a script switches off come out, and its attack speed is its own again. */
	@Test
	void aBurrowSwitchedOffLosesItsWorkers() {
		final CUnit burrow = unit(20, 700);
		final CUnitAttack spear = new CUnitAttackInstant(0.5f, 0.5f, CAttackType.PIERCE, 4f, 10, 2, 6, 1, 600, 250f,
				true, EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.INSTANT, EnumSet.noneOf(SecondaryTag.class),
				"art");
		burrow.setUnitSpecificAttacks(new ArrayList<>(List.of(spear)));
		burrow.setUnitSpecificCurrentAttacks(new ArrayList<>(List.of(spear)));
		final War3ID burrowId = War3ID.fromString("Abun");
		final CAbilityCargoHoldBurrow workers = new CAbilityCargoHoldBurrow(21, burrowId, burrowId, 4, 0f, 100f,
				EnumSet.of(CTargetType.GROUND));
		burrow.add(this.game, workers);
		workers.addUnit(burrow, unit(22, 700));
		workers.addUnit(burrow, unit(23, 700));
		assertEquals(2f, spear.getCooldownTimeBase());

		allow(burrowId, false);
		burrow.checkDisabledAbilities(this.game, true);
		assertTrue(workers.isDisabled());
		assertTrue(workers.isEmpty());
		allow(burrowId, true);
		burrow.checkDisabledAbilities(this.game, false);
		assertFalse(workers.isDisabled());
		assertEquals(4f, spear.getCooldownTimeBase());
		final CUnit first = unit(24, 700);
		final CUnit second = unit(25, 700);
		workers.addUnit(burrow, first);
		workers.addUnit(burrow, second);
		assertEquals(2f, spear.getCooldownTimeBase());

		// RemoveUnit on both, and the hold switched off and on again: its own attack speed is still the one it had.
		workers.removeUnit(first);
		workers.removeUnit(second);
		allow(burrowId, false);
		burrow.checkDisabledAbilities(this.game, true);
		allow(burrowId, true);
		burrow.checkDisabledAbilities(this.game, false);
		workers.addUnit(burrow, unit(26, 700));
		assertEquals(4f, spear.getCooldownTimeBase());
		burrow.remove(this.game, (CAbility) workers);
		assertTrue(workers.isEmpty());
		assertEquals(1, burrow.getCurrentAttacks().size());
	}

	private CAbilityDevourCargo devoured(final CUnit victim) {
		final CAbilityDevourCargo stomach = new CAbilityDevourCargo(30, War3ID.fromString("Advc"));
		TestObjects.set(this.player, "fogModifiers", new ArrayList<>());
		this.zeppelin.add(this.game, stomach);
		stomach.devour(this.game, this.zeppelin, victim, null);
		assertTrue(victim.isHidden());
		return stomach;
	}

	@Test
	void aHexedKodoKeepsWhatItDevoured() {
		final CUnit victim = unit(31, 600);
		final CAbilityDevourCargo stomach = devoured(victim);
		final StateModBuff buff = polymorph();
		assertTrue(stomach.isDisabled());
		steps(10);
		assertFalse(stomach.isEmpty());
		assertTrue(victim.isHidden());
		end(buff);
		steps(1);
		assertFalse(stomach.isEmpty());
		assertTrue(victim.isHidden());
		assertTrue(victim.isPaused());
		this.zeppelin.remove(this.game, (CAbility) stomach);
		assertFalse(victim.isHidden());
		assertFalse(victim.isPaused());
	}

	@Test
	void aHexedKodoLetsItGoWithItsAbilityOrItsLife() {
		for (final boolean dies : new boolean[] { false, true }) {
			final CUnit victim = unit(dies ? 32 : 31, 600);
			final CAbilityDevourCargo stomach = devoured(victim);
			final StateModBuff buff = polymorph();
			if (dies) {
				stomach.onDeath(this.game, this.zeppelin);
			}
			else {
				this.zeppelin.remove(this.game, (CAbility) stomach);
			}
			assertTrue(stomach.isEmpty());
			assertFalse(victim.isHidden());
			end(buff);
		}
	}

	@Test
	void aKodoAScriptPausesDigestsOnWhereItWas() {
		final CUnit victim = unit(31, 600);
		final CAbilityDevourCargo stomach = devoured(victim);
		TestObjects.set(stomach, "damagePerSecond", 10f);
		TestObjects.set(this.player, "handicapDamage", 1f);
		TestObjects.set(this.player, "alliances", new EnumSet[] { EnumSet.allOf(CAllianceType.class) });
		steps(50);
		assertEquals(980f, victim.getLife(), 0.01f);
		this.zeppelin.pauseByScript(true, this.game);
		steps(200);
		assertEquals(980f, victim.getLife(), 0.01f);
		this.zeppelin.pauseByScript(false, this.game);
		steps(10);
		assertEquals(980f, victim.getLife(), 0.01f);
		steps(1);
		assertEquals(970f, victim.getLife(), 0.01f);
		steps(19);
		assertEquals(970f, victim.getLife(), 0.01f);
		steps(1);
		assertEquals(960f, victim.getLife(), 0.01f);
	}

	@Test
	void aKodoWhoseStomachAScriptSwitchesOffLetsItGo() {
		final CUnit victim = unit(31, 600);
		final CAbilityDevourCargo stomach = devoured(victim);
		allow(War3ID.fromString("Advc"), false);
		this.zeppelin.checkDisabledAbilities(this.game, true);
		assertTrue(stomach.isEmpty());
		assertFalse(victim.isHidden());
	}

	/** Nothing of the drawn world is saved here; the one listener without a unit stands for itself. */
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
	@SuppressWarnings("unchecked")
	void aSavedPolymorphedTransportStillHasItsPassengers() throws IOException {
		polymorph();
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
		final CAbilityCargoHold loadedHold = loaded.getCargoData();
		assertTrue(loadedHold.isDisabled());
		assertTrue(CAbilityCargoHold.isSwitchedOff(loaded));
		CUnitUpdate.update(loaded, this.game);
		assertEquals(3, loadedHold.getCargoCount());

		final StateModBuff buff = ((List<StateModBuff>) TestObjects.get(loaded, "stateModBuffs")).stream()
				.filter(mod -> mod.getBuffType() == StateModBuffType.POLYMORPHED).findFirst().get();
		loaded.removeStateModBuff(buff);
		loaded.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		CUnitUpdate.update(loaded, this.game);
		assertFalse(loadedHold.isDisabled());
		assertEquals(3, loadedHold.getCargoCount());
		for (int i = 0; i < 3; i++) {
			assertSame(loaded, loadedHold.getUnit(i).getLoadedIn());
			assertTrue(loadedHold.getUnit(i).isHidden());
		}
		final CUnit last = loadedHold.getUnit(2);
		loadedHold.dropUnitByIndex(this.game, loaded, 2);
		assertFalse(last.isHidden());
	}
}
