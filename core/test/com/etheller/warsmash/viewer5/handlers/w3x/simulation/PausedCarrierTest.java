package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWander;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityExhumeCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.PolymorphAuraTest.TestAura;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.PolymorphAuraTest.TestBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.PolymorphAuraTest.TestTemplateAura;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CAbilityPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CBuffPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityFactory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord.CBuffLavaSpawn;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.malganis.CBuffDarkConversion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityCreateCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** What goes on and what stops on a unit that a script pauses, and on one that a script hides. */
class PausedCarrierTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final War3ID BUFF = War3ID.fromString("Btst");
	private static final War3ID CONVERTED = War3ID.fromString("nzom");
	private static final int PER_SECOND = 20;
	private static final int START = 100;
	private static final double STEP = 0.0001;

	static final class Game extends CSimulation {
		List<Double> made;

		Game() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		private void note() {
			this.made.add((getGameTurnTick() - START) / (double) PER_SECOND);
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			note();
			return null;
		}

		@Override
		public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			note();
			return null;
		}

		@Override
		public CUnit createLastingCorpse(final War3ID typeId, final float x, final float y) {
			note();
			return null;
		}

		@Override
		public void unitGainResourceEvent(final CUnit unit, final int playerIndex,
				final ResourceType resourceType,
				final int amount) {
			note();
		}
	}

	private final class Unit extends CUnit {
		private final List<Double> hits = new ArrayList<>();
		private final List<Double> conversions = new ArrayList<>();

		Unit(final int handleId, final float x, final CUnitType type) {
			super(handleId, 0, x, 500f, 1000f, ID, 0f, 0f, 1000, 0f, 1000, 0, 0, 0, type);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			PausedCarrierTest.this.orderPoints.add(new Vector2(target.getX(), target.getY()));
			return true;
		}

		@Override
		public void setTypeId(final CSimulation game, final War3ID typeId, final boolean keepRatios) {
			assertEquals(CONVERTED, typeId);
			this.conversions.add(now());
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed) {
			return this != source;
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed) {
			return true;
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed,
				final AbilityTargetCheckReceiver<CWidget> receiver) {
			return true;
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source,
				final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			this.hits.add(now());
			return damage;
		}
	}

	private final Game game = TestObjects.allocate(Game.class);
	private final Unit carrier;
	private final Unit other;
	private final List<Vector2> orderPoints = new ArrayList<>();
	private final List<AbilityTarget> fireTargets = new ArrayList<>();

	PausedCarrierTest() throws IOException {
		this.game.made = new ArrayList<>();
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
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(player, "disabledAbilities", new HashSet<>());
		TestObjects.set(player, "alliances", new EnumSet<?>[] { EnumSet.allOf(CAllianceType.class) });
		TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(player, "scores", new int[CPlayerScore.VALUES.length]);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		this.carrier = unit(1, 500);
		this.other = unit(2, 650);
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

	private Unit unit(final int handleId, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "abilityList", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final Unit unit = new Unit(handleId, x, type);
		unit.setUnitSpecificAttacks(new ArrayList<>());
		unit.orders.currentBehavior = unit.stopBehavior;
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private double now() {
		return (this.game.getGameTurnTick() - START) / (double) PER_SECOND;
	}

	/** Runs the steps before the given time, so that what a test does next happens at that time. */
	private void until(final double seconds) {
		while (now() < (seconds - STEP)) {
			for (final Unit unit : List.of(this.carrier, this.other)) {
				CUnitUpdate.update(unit, this.game);
			}
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
		}
	}

	private void pause(final Unit unit, final double from, final double to) {
		until(from);
		unit.pauseByScript(true, this.game);
		until(to);
		unit.pauseByScript(false, this.game);
	}

	private static void assertTimes(final List<Double> actual, final double... expected) {
		assertEquals(expected.length, actual.size(), actual.toString());
		for (int i = 0; i < expected.length; i++) {
			assertEquals(expected[i], actual.get(i), STEP, actual.toString());
		}
	}

	private static List<Double> since(final List<Double> times, final double from) {
		final List<Double> later = new ArrayList<>(times);
		later.removeIf(time -> time < (from - STEP));
		return later;
	}

	private void aGraveyard() {
		final CAbilityCreateCorpse ability = new CAbilityCreateCorpse(10, ID);
		TestObjects.set(ability, "maximumCorpses", 5);
		TestObjects.set(ability, "interval", 10f);
		TestObjects.set(ability, "corpseUnitType", ID);
		this.carrier.add(this.game, (CAbility) ability);
	}

	@Test
	void aPausedGraveyardStartsItsIntervalAnew() {
		aGraveyard();
		pause(this.carrier, 5, 30);
		until(51);
		assertTimes(this.game.made, 0, 40, 50);
	}

	@Test
	void aGraveyardPausedByTheOtherNativeStopsToo() {
		aGraveyard();
		until(5);
		this.carrier.pauseCounted(true, this.game);
		until(30);
		this.carrier.pauseCounted(false, this.game);
		until(41);
		assertTimes(this.game.made, 0, 40);
	}

	@Test
	void aHiddenGraveyardGoesOn() {
		aGraveyard();
		this.carrier.setHidden(true);
		until(21);
		assertTimes(this.game.made, 0, 10, 20);
	}

	@Test
	void aPausedFactoryGoesOn() {
		final CAbilityFactory factory = new CAbilityFactory(10, ID, ID);
		factory.setSpawnUnitId(ID);
		factory.setSpawnInterval(4.5f);
		TestObjects.set(factory, "lastSpawnTick", START);
		this.carrier.add(this.game, (CAbility) factory);
		pause(this.carrier, 0, 20);
		assertTimes(this.game.made, 4.5, 9, 13.5, 18);
	}

	private void aPhoenix() {
		TestObjects.set(this.carrier, "unitSpecificCurrentAttacks", new ArrayList<>(List.of(new CUnitAttack(0, 0, CAttackType.MAGIC, 1, 0, 0,
				0, 0, 600, 0, false, EnumSet.noneOf(CTargetType.class), "", CWeaponType.MISSILE,
				EnumSet.noneOf(SecondaryTag.class)) {
			@Override
			public CUnitAttack copy() {
				return this;
			}

			@Override
			public void launch(final CSimulation simulation, final CUnit unit, final AbilityTarget target,
					final float damage, final CUnitAttackListener attackListener) {
				PausedCarrierTest.this.game.note();
				PausedCarrierTest.this.fireTargets.add(target);
			}
		})));
		final CAbilityAttack attack = new CAbilityAttack(9);
		attack.setDisabled(true, CAbilityDisableType.PLAYER);
		this.carrier.getAbilities().add(attack);
		TestObjects.set(this.carrier, "attackBehavior", new CBehaviorAttack(this.carrier));
		this.carrier.add(this.game, (CAbility) new CAbilityPhoenixFire(10, ID, ID, 0, 0, 600, 1, 3, BUFF,
				EnumSet.of(CTargetType.GROUND)));
	}

	@Test
	void aCritterWandersToAPointOfASquareInsideTheMap() {
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "playableMapArea", new Rectangle(400, 0, 2048, 2048));
		this.carrier.add(this.game, (CAbility) new CAbilityWander(12, ID));
		TestObjects.set(this.carrier, "moveBehavior", new CBehaviorMove(this.carrier));
		until(400);
		float farthest = 0;
		for (final Vector2 point : this.orderPoints) {
			assertTrue((point.x >= 400) && (point.x <= 750) && (Math.abs(point.y - 500) <= 250), point.toString());
			farthest = Math.max(farthest, point.dst(500, 500));
		}
		// A corner of the square is farther off than its sides are.
		assertTrue(farthest > 260, this.orderPoints.toString());
	}

	@Test
	void theFireGoesToAnyOfTheUnitsInRange() {
		TestObjects.set(this.game, "seededRandom", new Random(1));
		final List<Unit> enemies = List.of(this.other, unit(3, 750), unit(4, 850));
		aPhoenix();
		until(30);
		assertEquals(Set.copyOf(enemies), Set.copyOf(this.fireTargets));
	}

	@Test
	void aPausedPhoenixFiresAFullIntervalAfterThePause() {
		aPhoenix();
		pause(this.carrier, 10.3, 20.3);
		until(22.5);
		assertTimes(since(this.game.made, 9.5), 10, 21.3, 22.3);
	}

	private void polymorph(final double from, final double to) {
		final StateModBuff polymorphed = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
		final List<CUnitAttack> attacks = this.carrier.getCurrentAttacks();
		until(from);
		this.carrier.addStateModBuff(polymorphed);
		this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		until(to);
		this.carrier.removeStateModBuff(polymorphed);
		this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		// The end of a polymorph gives back the attacks of the unit's type, of which the carrier has none, and lets it
		// look for enemies, which it does not do here.
		TestObjects.set(this.carrier, "unitSpecificCurrentAttacks", attacks);
		for (final CAbility ability : this.carrier.getAbilities()) {
			if (ability instanceof CAbilityAttack) {
				ability.setDisabled(true, CAbilityDisableType.PLAYER);
			}
		}
	}

	@Test
	void aPolymorphedPhoenixFiresAFullIntervalAfterItsReturn() {
		aPhoenix();
		polymorph(10.3, 20.3);
		until(22.5);
		assertTimes(since(this.game.made, 9.5), 10, 21.3, 22.3);
	}

	@Test
	void aPolymorphedMeatWagonStartsItsIntervalAnew() {
		this.carrier.add(this.game, (CAbility) new CAbilityCargoHoldCorpses(9, ID, ID, 8, 0f, 0f,
				EnumSet.noneOf(CTargetType.class)));
		final CAbilityExhumeCorpses exhume = new CAbilityExhumeCorpses(10, ID);
		TestObjects.set(exhume, "corpseUnitType", ID);
		exhume.setDuration(15f);
		this.carrier.add(this.game, (CAbility) exhume);
		polymorph(10, 20);
		until(51);
		// The 300th step after the return.
		assertTimes(this.game.made, 34.95, 49.95);
	}

	@Test
	void aPhoenixWhoseAttackIsTakenAwayFiresOn() {
		aPhoenix();
		until(1.5);
		final int before = this.game.made.size();
		this.carrier.setUnitSpecificAttacks(new ArrayList<>(this.carrier.getCurrentAttacks()));
		this.carrier.setUnitSpecificCurrentAttacks(new ArrayList<>());
		TestObjects.set(this.carrier, "attackBehavior", null);
		until(3.5);
		assertTrue(this.game.made.size() > before, this.game.made.toString());
	}

	@Test
	void aHiddenPhoenixGoesOn() {
		aPhoenix();
		this.carrier.setHidden(true);
		until(3.5);
		assertTimes(this.game.made, 0, 1, 2, 3);
	}

	@Test
	void aPhoenixWhoseFireIsSwitchedOffDoesNotFire() {
		aPhoenix();
		final CAbility fire = this.carrier.getFirstAbilityOfType(CAbilityPhoenixFire.class);
		until(1.5);
		fire.setDisabled(true, CAbilityDisableType.PLAYER);
		until(3.5);
		assertTimes(this.game.made, 0, 1);
	}

	@Test
	void theFireOfAPhoenixKeepsItsTimeOnAPausedTarget() {
		final CBuffPhoenixFire fire = new CBuffPhoenixFire(10, BUFF, 3, this.carrier, 5);
		this.other.add(this.game, fire);
		pause(this.other, 1.5, 11.5);
		assertTimes(this.other.hits, 0, 1);
		until(12.9);
		assertTrue(this.other.getAbilities().contains(fire));
		until(20);
		assertTimes(this.other.hits, 0, 1, 12);
		assertFalse(this.other.getAbilities().contains(fire));
	}

	@Test
	void aTimedBuffKeepsItsTimeWhilePausedAndLosesItWhileHidden() {
		final CBuffPhoenixFire[] fires = { new CBuffPhoenixFire(10, BUFF, 3, this.carrier, 0),
				new CBuffPhoenixFire(11, BUFF, 3, this.carrier, 0) };
		this.other.add(this.game, fires[0]);
		this.carrier.add(this.game, fires[1]);
		this.carrier.setHidden(true);
		pause(this.other, 1, 6);
		assertFalse(this.carrier.getAbilities().contains(fires[1]));
		until(7.9);
		assertTrue(this.other.getAbilities().contains(fires[0]));
		until(8.1);
		assertFalse(this.other.getAbilities().contains(fires[0]));
	}

	private void burnForEver() {
		final CAbilityPermanentImmolation immolation = new CAbilityPermanentImmolation(10, ID);
		TestObjects.set(immolation, "buffId", BUFF);
		TestObjects.set(immolation, "damagePerInterval", 5f);
		immolation.setDuration(1f);
		immolation.setAreaOfEffect(300f);
		immolation.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		this.carrier.add(this.game, (CAbility) immolation);
	}

	private boolean showsItsFire() {
		return this.carrier.getAbilities().stream().anyMatch(ability -> ability instanceof CBuffSpellArt);
	}

	@Test
	void aPausedUnitTakesTheFirstPulseOfAFireOnly() {
		this.other.pauseByScript(true, this.game);
		burnForEver();
		until(2.5);
		assertTimes(this.other.hits, 0);
		this.other.pauseByScript(false, this.game);
		until(3.5);
		assertTimes(this.other.hits, 0, 3);
	}

	@Test
	void aPausedUnitTakesTheFirstPulseOfACastFireOnly() {
		this.other.pauseByScript(true, this.game);
		final CAbilityImmolation immolation = new CAbilityImmolation(10, ID, ID, 0, 5, 0, 300, 0, 1,
				EnumSet.of(CTargetType.GROUND), BUFF);
		this.carrier.add(this.game, (CAbility) immolation);
		immolation.activate(this.game, this.carrier);
		until(2.5);
		assertTimes(this.other.hits, 0);
	}

	@Test
	void aPausedPermanentImmolationTakesItsBuffOff() {
		burnForEver();
		until(1.5);
		assertTrue(showsItsFire());
		this.carrier.pauseByScript(true, this.game);
		until(10);
		assertFalse(showsItsFire());
		assertTimes(this.other.hits, 0, 1);
		this.carrier.pauseByScript(false, this.game);
		until(10.1);
		assertTrue(showsItsFire());
		assertEquals(3, this.other.hits.size());
	}

	@Test
	void aPermanentImmolationTakenAwayInAPauseLeavesNothing() {
		burnForEver();
		final CAbility immolation = this.carrier.getAbilities().get(0);
		pause(this.carrier, 1, 2);
		this.carrier.pauseByScript(true, this.game);
		until(3);
		this.carrier.remove(this.game, immolation);
		this.carrier.pauseByScript(false, this.game);
		until(5);
		assertFalse(showsItsFire());
	}

	@Test
	void aHiddenPermanentImmolationGoesOnButNotInsideATransport() {
		burnForEver();
		this.carrier.setHidden(true);
		until(2.5);
		assertTrue(showsItsFire());
		assertTimes(this.other.hits, 0, 1, 2);
		this.carrier.setLoadedIn(this.other);
		until(5);
		assertEquals(3, this.other.hits.size());
	}

	@Test
	void immolationKeepsTheTimeToItsNextDamage() {
		final CAbilityImmolation immolation = new CAbilityImmolation(10, ID, ID, 0, 5, 0, 300, 0, 1,
				EnumSet.of(CTargetType.GROUND), BUFF);
		this.carrier.add(this.game, (CAbility) immolation);
		immolation.activate(this.game, this.carrier);
		pause(this.carrier, 1.5, 10.2);
		until(12);
		assertTimes(this.other.hits, 0, 1, 10.7, 11.7);
	}

	@Test
	void aPausedHauntedGoldMinePaysAFullIntervalAfterThePause() {
		aHauntedMine();
		pause(this.carrier, 5, 10.4);
		final int before = this.game.made.size();
		assertTrue(before > 2);
		until(12.5);
		assertTimes(this.game.made.subList(before, this.game.made.size()), 11.4, 12.4);
	}

	@Test
	void aPausedEntangledGoldMinePaysAFullIntervalAfterThePause() {
		final CAbilityEntangledMine mine = new CAbilityEntangledMine(10, ID, ID);
		TestObjects.set(mine, "goldPerInterval", 10);
		TestObjects.set(mine, "intervalDuration", 1f);
		mine.setParentMine(null, new CAbilityGoldMine(11, ID, ID, 1000, 1, 1));
		this.carrier.add(this.game, (CAbility) mine);
		pause(this.carrier, 1.5, 10.4);
		until(12);
		assertTimes(this.game.made, 0, 1, 11.4);
	}

	private void aHauntedMine() {
		final CAbilityBlightedGoldMine mine = new CAbilityBlightedGoldMine(10, ID, ID, 10, 1, 5, 100);
		mine.setParentMine(null, new CAbilityGoldMine(11, ID, ID, 1000, 1, 1));
		this.carrier.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.carrier.add(this.game, (CAbility) mine);
		TestObjects.set(mine, "currentActiveMinerCount", 5);
	}

	private TestAura aura() {
		final TestAura aura = new TestAura();
		aura.setBuffId(BUFF);
		aura.setAreaOfEffect(900f);
		aura.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		this.carrier.add(this.game, (CAbility) aura);
		return aura;
	}

	private static boolean hasBuff(final CUnit unit) {
		return unit.getAbilities().stream().anyMatch(ability -> ability instanceof TestBuff);
	}

	// Measured on 1.29: Devotion, Endurance, Unholy and Command Aura keep working from a paused carrier, for itself and
	// for the units around it, Command Aura still after 14 seconds.
	@Test
	void theAurasOfAPausedCarrierGoOn() {
		final TestAura aura = aura();
		final TestTemplateAura template = new TestTemplateAura();
		this.carrier.add(this.game, (CAbility) template);
		until(5);
		this.carrier.pauseByScript(true, this.game);
		for (int second = 6; second <= 20; second++) {
			until(second);
			assertTrue(TestObjects.get(aura, "fx") != null);
			assertTrue(hasBuff(this.carrier));
			assertTrue(hasBuff(this.other));
			assertTrue(template.held.contains(this.carrier));
			assertTrue(template.held.contains(this.other));
		}
	}

	@Test
	void theAurasOfAPausedCarrierTakeUpWhoComesNear() {
		this.other.setX(1900);
		this.game.getWorldCollision().translate(this.other, 1250, 0);
		aura();
		final TestTemplateAura template = new TestTemplateAura();
		this.carrier.add(this.game, (CAbility) template);
		until(5);
		assertFalse(hasBuff(this.other));
		this.carrier.pauseByScript(true, this.game);
		until(10);
		this.other.setX(650);
		this.game.getWorldCollision().translate(this.other, -1250, 0);
		until(15);
		assertTrue(hasBuff(this.other));
		assertTrue(template.held.contains(this.other));
	}

	@Test
	void theAurasOfAHiddenCarrierGoOn() {
		aura();
		final TestTemplateAura template = new TestTemplateAura();
		this.carrier.add(this.game, (CAbility) template);
		this.carrier.setHidden(true);
		until(10);
		assertTrue(hasBuff(this.other));
		assertTrue(template.held.contains(this.other));
	}

	private CBuffDarkConversion darkConversion() {
		TestObjects.set(this.game, "unitData", new CUnitData(null, null, null, null, null, 0, 0) {
			@Override
			public CUnitType getUnitType(final War3ID rawcode) {
				return PausedCarrierTest.this.other.getUnitType();
			}
		});
		final CBuffDarkConversion conversion = new CBuffDarkConversion(10, BUFF, 3, this.carrier, CONVERTED);
		this.other.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.other.add(this.game, conversion);
		return conversion;
	}

	@Test
	void darkConversionTakenAwayAfterAPauseDoesNotConvert() {
		final CBuffDarkConversion conversion = darkConversion();
		pause(this.other, 1, 6);
		until(7);
		this.other.remove(this.game, conversion);
		assertTimes(this.other.conversions);
	}

	@Test
	void darkConversionConvertsAfterItsTimeOutsideThePause() {
		darkConversion();
		pause(this.other, 1, 6);
		until(10);
		assertTimes(this.other.conversions, 8);
	}

	@Test
	void theSplitOfALavaSpawnWaitsThroughAPause() {
		final CBuffLavaSpawn spawn = new CBuffLavaSpawn(10, BUFF, this.carrier, 60f, 5f, 2, 1f, 0f, 3, 1);
		this.carrier.add(this.game, spawn);
		until(1);
		spawn.onHit(this.game, this.carrier, null, null, 10f, null);
		spawn.onHit(this.game, this.carrier, null, null, 10f, null);
		pause(this.carrier, 3.25, 10.35);
		until(20);
		assertTimes(this.game.made, 13.1);
	}

	@Test
	void theLooksOfALavaSpawnWaitThroughAPauseBeforeItsHits() {
		final CBuffLavaSpawn spawn = new CBuffLavaSpawn(10, BUFF, this.carrier, 60f, 5f, 2, 1f, 0f, 3, 1);
		this.carrier.add(this.game, spawn);
		pause(this.carrier, 0.25, 0.45);
		until(1.2);
		spawn.onHit(this.game, this.carrier, null, null, 10f, null);
		spawn.onHit(this.game, this.carrier, null, null, 10f, null);
		until(10);
		assertTimes(this.game.made, 6.2);
	}

	@Test
	void whatElseEndsAPauseEndsTheScriptsToo() {
		aGraveyard();
		until(5);
		this.carrier.pauseByScript(true, this.game);
		this.carrier.pauseCounted(true, this.game);
		this.carrier.setPaused(false, this.game);
		assertFalse(this.carrier.isPausedByScript());
		until(6);
		this.carrier.setPaused(true, this.game);
		assertFalse(this.carrier.isPausedByScript(), "a transport or a spell holds it now");
		assertFalse(this.carrier.isScriptPaused());
		until(8);
		this.carrier.setPaused(false, this.game);
		this.carrier.pauseCounted(true, this.game);
		this.carrier.pauseCounted(false, this.game);
		assertFalse(this.carrier.isPaused(), "the pauses counted before are gone");
	}

	@Test
	void aPauseOfOneStepCostsOneInterval() {
		aGraveyard();
		pause(this.carrier, 5, 5.05);
		until(26);
		assertTimes(this.game.made, 0, 15.05, 25.05);
	}

	/** A script that pauses the unit and lets it go again in the same step takes no time from it. */
	@Test
	void aPauseWithinAStepStarvesNothing() throws IOException {
		aGraveyard();
		aPhoenix();
		aHauntedMine();
		until(30);
		assertTrue(this.game.made.size() > 60, this.game.made.toString());

		final PausedCarrierTest again = new PausedCarrierTest();
		again.aGraveyard();
		again.aPhoenix();
		again.aHauntedMine();
		for (int step = 1; step <= (30 * PER_SECOND); step++) {
			again.carrier.pauseByScript(true, again.game);
			again.carrier.pauseByScript(false, again.game);
			again.until(step / (double) PER_SECOND);
		}
		assertEquals(this.game.made, again.game.made);
	}
}
