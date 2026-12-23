package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABCallbackRawBoolean;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderOverrideFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The spells with which creeps answer a hit on themselves or on a friend. */
class CreepHitAnswerTest {
	private static final int GRID_SIZE = 128;
	private static final int PLAYERS = 28;
	private static final int CREEPS = 24;
	private static final int PASSIVE = 27;
	private static final float X = 1000;
	private static final float Y = 1000;
	private static final int CAST_POINT_TICKS = 10;
	private static final int COOLDOWN_TICKS = 20;
	private static final float HEALED = 25;

	private CSimulation game;
	private final List<LoggingUnit> units = new ArrayList<>();
	private final Map<Integer, CUnit> byHandleId = new HashMap<>();
	private int nextHandleId = 1;
	private int queries;

	@BeforeEach
	void setUp() throws IOException {
		this.units.clear();
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = GRID_SIZE;
		wpm.getSize()[1] = GRID_SIZE;
		wpm.setPathing(new short[GRID_SIZE * GRID_SIZE]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "handleIdToUnit", this.byHandleId);
		TestObjects.set(this.game, "spellEffectListeners", new ArrayList<>());
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "abilityData", silent(ObjectData.class));
		TestObjects.set(this.game, "abilityData", abilityData);
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "units", new ArrayList<CUnit>());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<Runnable>());
		TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		this.queries = 0;
		TestObjects.set(this.game, "creepCamps", new CCreepCamps());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f) {
			@Override
			public void enumUnitsInRange(final float x, final float y, final float radius,
					final CUnitEnumFunction callback) {
				CreepHitAnswerTest.this.queries++;
				super.enumUnitsInRange(x, y, radius, callback);
			}
		});
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "regionManager",
				new CRegionManager(new Rectangle(0, 0, 4096, 4096), grid));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
		}
		TestObjects.set(constants, "damageBonusTable", damageTable);
		TestObjects.set(constants, "creepCallForHelp", 600f);
		TestObjects.set(constants, "maxGuardDistance", 1000f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "handicapDamage", 1f);
			TestObjects.set(player, "disabledAbilities", new HashSet<>());
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(grid));
			TestObjects.set(player, "fogModifiers", new ArrayList<>());
			TestObjects.set(player, "fogModifiersAfterUnits", new ArrayList<>());
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = i == j ? EnumSet.of(CAllianceType.PASSIVE) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[players.size()]);
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private LoggingUnit unit(final int owner, final float x, final float life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "castPoint", CAST_POINT_TICKS / 20f);
		TestObjects.set(type, "castBackswingPoint", 0.6f);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "collisionSize", 16f);
		final LoggingUnit unit = new LoggingUnit(this.nextHandleId++, owner, x, Y, life, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		((CUnit) unit).orders.currentBehavior = unit.getStopBehavior();
		add(unit, new CAbilityMove(this.nextHandleId++));
		this.game.getUnits().add(unit);
		this.game.getWorldCollision().addUnit(unit);
		this.units.add(unit);
		this.byHandleId.put(unit.getHandleId(), unit);
		if (owner == CREEPS) {
			unit.setGuardPosition(x, Y);
			this.game.creepCamps().join(this.game, unit);
		}
		return unit;
	}

	private LoggingUnit caster(final String castId, final float x) {
		final LoggingUnit caster = unit(CREEPS, x, 500);
		add(caster, spell(castId));
		return caster;
	}

	private CAbility spell(final String castId) {
		final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
		TestObjects.set(config, "castId", castId);
		final boolean heal = castId.equals("creepheal");
		if (heal) {
			final ABCallbackRawBoolean yes = new ABCallbackRawBoolean();
			TestObjects.set(yes, "value", true);
			final AbilityBuilderOverrideFields fields = TestObjects.allocate(AbilityBuilderOverrideFields.class);
			TestObjects.set(fields, "repeatCast", yes);
			TestObjects.set(config, "overrideFields", fields);
			TestObjects.set(config, "onEndCasting", Collections.<ABAction>singletonList(new ABAction() {
				@Override
				public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					((LoggingUnit) caster).casts.add(game.getGameTurnTick());
					final CUnit target = (CUnit) localStore.get(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId);
					target.setLife(game, target.getLife() + HEALED);
				}

				@Override
				public void generateJassEquivalent(final int indent, final JassTextGenerator generator) {
				}
			}));
		}
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 500, 900, 0, COOLDOWN_TICKS / 20f, 0, 0,
				Collections.<War3ID>emptyList(), Collections.<War3ID>emptyList(), 0, Collections.<String>emptyList(),
				null, Collections.emptyList());
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("Test", new DataTable(null)));
		final War3ID id = War3ID.fromString("Atst");
		final int handleId = this.nextHandleId++;
		return castId.equals("roar")
				? new CAbilityAbilityBuilderActiveNoTarget(handleId, id, id, Collections.singletonList(level), config,
						localStore)
				: new CAbilityAbilityBuilderActiveUnitTarget(handleId, id, id, Collections.singletonList(level), config,
						localStore);
	}

	private void add(final CUnit unit, final CAbility ability) {
		unit.add(this.game, ability);
	}

	private void hit(final CUnit victim, final CUnit attacker) {
		victim.damage(this.game, attacker, new CGenericDamageFlags(true, false), CAttackType.NORMAL,
				CDamageType.NORMAL, null, 5f);
	}

	private void run(final int ticks) {
		for (int i = 0; i < ticks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			for (final LoggingUnit unit : this.units) {
				if (unit.getPlayerIndex() == CREEPS) {
					CUnitUpdate.update(unit, this.game);
				}
			}
			endStep();
		}
	}

	@SuppressWarnings("unchecked")
	private void endStep() {
		final List<Runnable> callbacks = (List<Runnable>) TestObjects.get(this.game, "postUpdateCallbacks");
		final List<Runnable> due = new ArrayList<>(callbacks);
		callbacks.clear();
		for (final Runnable callback : due) {
			callback.run();
		}
	}

	private int answers(final String castId, final int attackerOwner, final float life, final int mana,
			final int maximumMana, final boolean hero) throws IOException {
		setUp();
		final LoggingUnit caster = caster(castId, X);
		final LoggingUnit attacker = unit(attackerOwner, X + 100, life);
		TestObjects.set(TestObjects.get(attacker, "stats"), "maximumMana", maximumMana);
		attacker.setMana(mana);
		attacker.hero = hero ? TestObjects.allocate(CAbilityHero.class) : null;
		hit(caster, attacker);
		endStep();
		return caster.orders.size();
	}

	@Test
	void banishGoesOnAStrongUnit() throws IOException {
		assertEquals(0, answers("banish", 0, 420, 0, 0, false), "Footman");
		assertEquals(0, answers("banish", 0, 450, 0, 0, false));
		assertEquals(1, answers("banish", 0, 451, 0, 0, false));
		assertEquals(1, answers("banish", 0, 835, 0, 0, false), "Knight");
		assertEquals(0, answers("banish", 0, 835, 0, 0, true), "hero");
		assertEquals(0, answers("banish", PASSIVE, 835, 0, 0, false), "of a neutral player");
	}

	@Test
	void hexPolymorphAndRoarAnswerNoHit() throws IOException {
		for (final String spell : new String[] { "hex", "polymorph", "roar" }) {
			setUp();
			final LoggingUnit caster = caster(spell, X);
			final LoggingUnit friend = unit(CREEPS, X - 100, 500);
			unit(CREEPS, X - 150, 500);
			unit(CREEPS, X - 200, 500);
			final LoggingUnit knight = unit(0, X + 100, 835);
			hit(caster, knight);
			hit(friend, knight);
			endStep();
			assertTrue(caster.orders.isEmpty(), spell);
		}
	}

	@Test
	void aFriendsHitIsAnsweredOnceInThreeSeconds() {
		final LoggingUnit caster = caster("banish", X);
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		final LoggingUnit farFriend = unit(CREEPS, X + 1500, 500);
		final LoggingUnit knight = unit(0, X + 100, 835);
		hit(farFriend, knight);
		endStep();
		assertEquals(0, caster.orders.size(), "too far to help");
		hit(friend, unit(0, X + 100, 420));
		endStep();
		assertEquals(0, caster.orders.size());
		run(59);
		hit(friend, knight);
		endStep();
		assertEquals(0, caster.orders.size(), "the friend called not long ago");
		run(1);
		hit(friend, knight);
		endStep();
		assertEquals(Collections.singletonList(OrderIds.banish + "@160"), caster.orders);
	}

	@Test
	void ofFourCastersOneCastsAtOnceAndTheNextAtAHitASecondLater() {
		final List<LoggingUnit> casters = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			casters.add(caster("banish", X + (i * 100)));
		}
		final LoggingUnit knight = unit(0, X + 200, 835);
		final LoggingUnit other = unit(0, X + 250, 835);
		hit(casters.get(2), knight);
		endStep();
		assertEquals(Collections.singletonList(OrderIds.banish + "@100"), casters.get(2).orders, "the one that was hit");
		assertEquals(1, orders(casters));
		run(19);
		hit(casters.get(1), other);
		endStep();
		assertEquals(1, orders(casters), "lost, not kept");
		run(5);
		assertEquals(1, orders(casters), "nobody casts without a hit");
		hit(casters.get(3), other);
		endStep();
		assertEquals(Collections.singletonList(OrderIds.banish + "@124"), casters.get(3).orders);
		assertEquals(2, orders(casters));
	}

	@Test
	void campsHitAtTheSameMomentCastOnce() {
		final LoggingUnit near = caster("banish", X);
		final LoggingUnit far = caster("banish", X + 2500);
		final LoggingUnit first = unit(0, X + 100, 835);
		final LoggingUnit second = unit(0, X + 2400, 835);
		for (int i = 0; i < 20; i++) {
			hit(far, second);
			hit(near, first);
			endStep();
			assertEquals(1, far.orders.size());
			assertEquals(0, near.orders.size());
			run(1);
		}
		hit(near, first);
		endStep();
		assertEquals(Collections.singletonList(OrderIds.banish + "@120"), near.orders);
	}

	@Test
	void helpersAreAskedInTheOrderOfTheCamps() throws IOException {
		// wherever they stand: the one that came first is asked first
		for (final float[] places : new float[][] { { -300, 100 }, { 100, -300 }, { 300, -100 }, { -100, 300 } }) {
			setUp();
			final LoggingUnit first = caster("banish", X + places[0]);
			final LoggingUnit second = caster("banish", X + places[1]);
			final LoggingUnit friend = unit(CREEPS, X, 500);
			hit(friend, unit(0, X + 50, 835));
			endStep();
			assertEquals(1, first.orders.size(), Arrays.toString(places));
			assertEquals(0, second.orders.size(), Arrays.toString(places));
		}
	}

	@Test
	void helpersOfTheEarlierCampAreAskedBeforeThoseOfTheLater() {
		final LoggingUnit lead = unit(CREEPS, X - 300, 500);
		final LoggingUnit friend = unit(CREEPS, X + 600, 500);
		// nearer to the second camp's first creep, and made before the caster of the first
		final LoggingUnit later = caster("banish", X + 500);
		final LoggingUnit earlier = caster("banish", X + 100);
		final CCreepCamps camps = this.game.creepCamps();
		assertEquals(Arrays.asList(lead, earlier), camps.living(this.game, 0));
		assertEquals(Arrays.asList(friend, later), camps.living(this.game, 1));
		hit(friend, unit(0, X + 550, 835));
		endStep();
		assertEquals(1, earlier.orders.size());
		assertEquals(0, later.orders.size());
	}

	@Test
	void aCampHitInOneStepCallsOnce() {
		final LoggingUnit caster = caster("banish", X + 300);
		final List<LoggingUnit> friends = new ArrayList<>();
		for (int i = 0; i < 11; i++) {
			friends.add(unit(CREEPS, X + (i * 20), 500));
		}
		final LoggingUnit footman = unit(0, X + 100, 420);
		for (final LoggingUnit friend : friends) {
			hit(friend, footman);
		}
		endStep();
		assertEquals(1, this.queries);
		run(1);
		// the first one has called, each of the others still may
		hit(friends.get(0), unit(0, X + 100, 835));
		endStep();
		assertEquals(0, caster.orders.size());
		hit(friends.get(1), unit(0, X + 100, 835));
		endStep();
		assertEquals(1, caster.orders.size());
		assertEquals(2, this.queries);
	}

	@Test
	void creepsThatGuardNoCampAskNobodyAndAreNotAsked() throws IOException {
		for (int state = 0; state < 4; state++) {
			for (final boolean itself : new boolean[] { false, true }) {
				setUp();
				final LoggingUnit caster = caster("banish", X);
				final LoggingUnit friend = unit(CREEPS, X + 200, 500);
				for (final LoggingUnit creep : Arrays.asList(caster, friend)) {
					if (state == 1) {
						creep.setDefaultBehavior(new CBehaviorAttackMove(creep));
					}
					else if (state == 2) {
						creep.setGuardPosition(X + 1300, Y);
					}
					else if (state == 3) {
						creep.removeGuardPosition();
					}
				}
				hit(itself ? caster : friend, unit(0, X + 100, 835));
				endStep();
				assertEquals(state == 0 ? 1 : 0, caster.orders.size(), state + " " + itself);
				assertEquals(state == 0 ? 1 : 0, this.queries, state + " " + itself);
			}
		}
	}

	private static int orders(final List<LoggingUnit> units) {
		int orders = 0;
		for (final LoggingUnit unit : units) {
			orders += unit.orders.size();
		}
		return orders;
	}

	@Test
	void theSecondHealIsOrderedBehindTheFirstAndTheLaterOnesAfterTheCooldown() {
		final LoggingUnit healer = caster("creepheal", X);
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		TestObjects.set(friend, "life", 200f);
		final LoggingUnit attacker = unit(0, X + 300, 420);
		((CUnit) attacker).orders.currentBehavior = new FixedAttack(attacker, friend);
		hit(friend, attacker);
		endStep();
		final int start = this.game.getGameTurnTick();
		run(90);
		final int first = healer.casts.get(0);
		assertEquals(start, orderTick(healer, 0), "ordered with the hit");
		assertEquals(CAST_POINT_TICKS, first - start, 1);
		assertEquals(first + 1, orderTick(healer, 1), "ordered right behind the first");
		assertEquals(first + COOLDOWN_TICKS, healer.casts.get(1), 1);
		assertEquals(healer.casts.get(1) + COOLDOWN_TICKS, orderTick(healer, 2), 1);
		assertEquals(orderTick(healer, 2) + CAST_POINT_TICKS, healer.casts.get(2), 1);
		assertEquals(healer.casts.get(2) + COOLDOWN_TICKS, orderTick(healer, 3), 1);
	}

	@Test
	void aFriendThatWasWholeIsNotHealedByTheFirstHit() {
		final LoggingUnit healer = caster("creepheal", X);
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		hit(friend, unit(0, X + 300, 420));
		endStep();
		assertTrue(healer.orders.isEmpty(), healer.orders.toString());
	}

	@Test
	void aHealerThatFoundNobodyLooksAgainAfterThreeSeconds() {
		final LoggingUnit healer = caster("creepheal", X);
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		final LoggingUnit attacker = unit(0, X + 300, 420);
		((CUnit) attacker).orders.currentBehavior = new FixedAttack(attacker, friend);
		run(1);
		final int looked = this.game.getGameTurnTick();
		TestObjects.set(friend, "life", 200f);
		run(59);
		assertTrue(healer.orders.isEmpty(), healer.orders.toString());
		run(1);
		assertEquals(looked + 60, orderTick(healer, 0));
	}

	private static int orderTick(final LoggingUnit unit, final int index) {
		return Integer.parseInt(unit.orders.get(index).split("@")[1]);
	}

	private static final class FixedAttack extends CBehaviorAttack {
		private final CUnit target;

		FixedAttack(final CUnit unit, final CUnit target) {
			super(unit);
			this.target = target;
		}

		@Override
		public AbilityTarget getTarget() {
			return this.target;
		}
	}

	private static final class LoggingUnit extends CUnit {
		private final List<String> orders = new ArrayList<>();
		private final List<Integer> casts = new ArrayList<>();
		private CAbilityHero hero;

		LoggingUnit(final int handleId, final int owner, final float x, final float y, final float life,
				final CUnitType type) {
			super(handleId, owner, x, y, life, War3ID.fromString("nshe"), 0f, 0f, (int) life, 0f, 0, 270, 522, 0,
					type);
		}

		@Override
		public CAbilityHero getHeroData() {
			return this.hero;
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return true;
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetWidget order) {
			this.orders.add(order.getOrderId() + "@" + game.getGameTurnTick());
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
			this.orders.add(order.getOrderId() + "@" + game.getGameTurnTick());
		}
	}
}
