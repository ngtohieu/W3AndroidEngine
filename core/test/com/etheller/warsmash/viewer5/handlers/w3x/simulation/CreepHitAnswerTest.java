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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannelUnitTarget;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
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
		TestObjects.set(this.game, "newUnits", new ArrayList<CUnit>());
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
		return (castId.equals("roar") || castId.equals("windwalk"))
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
	void hexGoesOnAStrongUnit() throws IOException {
		assertEquals(0, answers("hex", 0, 420, 0, 0, false), "Footman");
		assertEquals(1, answers("hex", 0, 835, 0, 0, false), "Knight");
		assertEquals(0, answers("hex", 0, 835, 0, 0, true), "hero");
		assertEquals(0, answers("hex", PASSIVE, 835, 0, 0, false), "of a neutral player");
	}

	@Test
	void polymorphGoesOnACasterWithManaOrAStrongUnit() throws IOException {
		assertEquals(0, answers("polymorph", 0, 420, 0, 0, false), "Footman");
		assertEquals(1, answers("polymorph", 0, 835, 0, 0, false), "Knight");
		assertEquals(1, answers("polymorph", 0, 290, 100, 200, false), "Priest with mana");
		assertEquals(0, answers("polymorph", 0, 835, 99, 200, false), "a caster short of mana");
		assertEquals(0, answers("polymorph", 0, 835, 0, 0, true), "hero");
	}

	@Test
	void roarNeedsThreeAlliesAndAStrongEnoughAttacker() throws IOException {
		assertEquals(0, roars(1, 420), "two allies with the caster");
		assertEquals(1, roars(2, 420));
		assertEquals(0, roars(2, 150), "an attacker nearly dead");
	}

	private int roars(final int friends, final float attackerLife) throws IOException {
		setUp();
		final LoggingUnit caster = caster("roar", X);
		for (int i = 0; i < friends; i++) {
			unit(CREEPS, X - (100 * (i + 1)), 500);
		}
		hit(caster, unit(0, X + 100, attackerLife));
		endStep();
		return caster.orders.size();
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

	private List<Integer> healsOfAWoundedFriend(final boolean attackedLater) throws IOException {
		setUp();
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		TestObjects.set(friend, "life", 100f);
		final LoggingUnit healer = caster("creepheal", X);
		final int made = this.game.getGameTurnTick();
		run(40);
		if (attackedLater) {
			final LoggingUnit attacker = unit(0, X + 300, 420);
			((CUnit) attacker).orders.currentBehavior = new FixedAttack(attacker, friend);
			hit(friend, attacker);
			endStep();
		}
		run(100);
		final List<Integer> heals = new ArrayList<>();
		for (final int tick : healer.casts) {
			heals.add(tick - made);
		}
		return heals;
	}

	@Test
	void aHealerHealsAWoundedFriendWithoutAnyFight() throws IOException {
		final List<Integer> heals = healsOfAWoundedFriend(false);
		assertTrue(heals.get(0) <= CAST_POINT_TICKS + 3, heals.toString());
		for (int i = 1; i < heals.size(); i++) {
			assertEquals(CAST_POINT_TICKS + COOLDOWN_TICKS, heals.get(i) - heals.get(i - 1), 1, heals.toString());
		}
		assertEquals(5, heals.size(), heals.toString());
		assertEquals(heals, healsOfAWoundedFriend(true));
	}

	/** A map can give a Channel ability the order of the Heal. */
	@Test
	void aChannelSpellWithTheOrderOfTheHealIsOrderedToo() {
		TestObjects.set(this.game, "channelOrderTakesPoint", new HashMap<>());
		final LoggingUnit healer = unit(CREEPS, X, 500);
		final CAbilityChannelUnitTarget heal = new CAbilityChannelUnitTarget(this.nextHandleId++,
				War3ID.fromString("Atst"));
		TestObjects.set(heal.getChannelSpell(), "baseOrderId", OrderIds.creepheal);
		TestObjects.set(heal, "targetsAllowed", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(heal, "castRange", 500f);
		add(healer, heal);
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		TestObjects.set(friend, "life", 200f);
		hit(friend, unit(0, X + 300, 420));
		endStep();
		assertEquals(Collections.singletonList(OrderIds.creepheal + "@100"), healer.orders);
	}

	/** The unit attacks the other one, its first swing already behind it or not. */
	private void fight(final LoggingUnit unit, final CUnit victim, final boolean swung) {
		((CUnit) unit).orders.currentBehavior = new FixedAttack(unit, victim);
		unit.armed = true;
		unit.setCooldownEndTime(swung ? this.game.getGameTurnTick() + 1000 : 0);
	}

	/** Lets the creeps look at their spells, step after step, while their fights stay as they are. */
	private void think(final int ticks) {
		for (int i = 0; i < ticks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			for (final LoggingUnit unit : this.units) {
				if (unit.getPlayerIndex() == CREEPS) {
					CCreepCasting.tryCreepCast(unit, this.game);
				}
			}
			endStep();
		}
	}

	/** Measured on 1.29: neither a fight nor an enemy that arrives brings a cast, only a hit after a swing of its own. */
	@Test
	void chainLightningAndPurgeAreCastAtHitsAfterTheFirstSwing() throws IOException {
		for (final String spell : new String[] { "chainlightning", "purge" }) {
			for (final boolean friend : new boolean[] { false, true }) {
				for (final float life : new float[] { 50, 420, 2000 }) {
					for (final boolean hero : new boolean[] { false, true }) {
						setUp();
						final String message = spell + " friend " + friend + " life " + life + " hero " + hero;
						final LoggingUnit caster = caster(spell, X);
						final LoggingUnit victim = friend ? unit(CREEPS, X + 200, 500) : caster;
						final LoggingUnit enemy = unit(0, X + 100, life);
						enemy.hero = hero ? TestObjects.allocate(CAbilityHero.class) : null;
						fight(enemy, victim, true);
						fight(caster, enemy, true);
						think(100);
						assertEquals(List.of(), caster.orders, message);
						fight(caster, enemy, false);
						hit(victim, enemy);
						endStep();
						assertEquals(List.of(), caster.orders, message + ", no swing yet");
						think(60);
						fight(caster, enemy, true);
						hit(victim, enemy);
						endStep();
						assertEquals(1, caster.orders.size(), message);
						assertEquals(this.game.getGameTurnTick(), orderTick(caster, 0), message);
					}
				}
			}
		}
	}

	/** Measured on 1.29: two casters far apart share the gate; the cast that was refused is not made up for. */
	@Test
	void creepsFarApartShareOneCastASecond() {
		final LoggingUnit first = caster("chainlightning", X);
		final LoggingUnit second = caster("chainlightning", X + 2900);
		final LoggingUnit enemy = unit(0, X + 100, 500);
		final LoggingUnit other = unit(0, X + 2800, 500);
		fight(first, enemy, true);
		fight(second, other, true);
		hit(first, enemy);
		hit(second, other);
		endStep();
		think(40);
		assertEquals(1, first.orders.size());
		assertEquals(List.of(), second.orders);
		hit(second, other);
		endStep();
		assertEquals(List.of(OrderIds.chainlightning + "@140"), second.orders);
	}

	/** Measured on 1.29: Wind Walk comes at the hit that leaves a third of the maximum life or less. */
	@Test
	void windWalkIsCastAtAHitThatLeavesAThirdOfTheLife() throws IOException {
		for (final float[] life : new float[][] { { 3000, 1006, 0 }, { 3000, 1005, 1 }, { 1200, 406, 0 }, { 1200, 405, 1 },
				{ 3000, 300, 1 } }) {
			setUp();
			final LoggingUnit caster = unit(CREEPS, X, life[0]);
			add(caster, spell("windwalk"));
			TestObjects.set(caster, "life", life[1]);
			final LoggingUnit friend = unit(CREEPS, X + 200, 1200);
			TestObjects.set(friend, "life", 100f);
			final LoggingUnit enemy = unit(0, X + 100, 500);
			fight(caster, enemy, true);
			hit(friend, enemy);
			endStep();
			think(60);
			assertEquals(List.of(), caster.orders);
			hit(caster, enemy);
			endStep();
			assertEquals((int) life[2], caster.orders.size(), Arrays.toString(life));
		}
	}

	@Test
	void aCreepThatGuardsNeverCastsCyclone() {
		final LoggingUnit caster = caster("cyclone", X);
		final LoggingUnit enemy = unit(0, X + 100, 500);
		fight(caster, enemy, true);
		think(60);
		hit(caster, enemy);
		endStep();
		think(20);
		assertEquals(List.of(), caster.orders);
	}

	/** Measured on 1.29: Sleep goes on the one that hit, whatever its life, when another awake one fights too. */
	@Test
	void sleepNeedsTwoAwakeArmedAttackers() throws IOException {
		assertEquals(1, sleeps("fights", false));
		assertEquals(1, sleeps("fights", true));
		assertEquals(0, sleeps("none", false));
		assertEquals(0, sleeps("none", true));
		assertEquals(0, sleeps("stands", false));
		assertEquals(0, sleeps("asleep", false));
		assertEquals(0, sleeps("unarmed", false));
	}

	private int sleeps(final String second, final boolean friend) throws IOException {
		setUp();
		final LoggingUnit caster = caster("sleep", X);
		final LoggingUnit victim = friend ? unit(CREEPS, X + 300, 500) : caster;
		final LoggingUnit enemy = unit(0, X + 100, 420);
		fight(enemy, victim, true);
		if (!second.equals("none")) {
			final LoggingUnit other = unit(0, X - 100, 420);
			if (second.equals("stands")) {
				other.armed = true;
			}
			else {
				fight(other, victim, true);
				other.armed = !second.equals("unarmed");
			}
			if (second.equals("asleep")) {
				other.addStateModBuff(new StateModBuff(StateModBuffType.SLEEPING, 1));
				other.computeUnitState(this.game, StateModBuffType.SLEEPING);
				((CUnit) other).orders.currentBehavior = new FixedAttack(other, victim);
			}
		}
		think(30);
		assertEquals(List.of(), caster.orders, "nobody was hit");
		hit(victim, enemy);
		endStep();
		assertEquals(caster.orders.isEmpty() ? List.of() : List.of(enemy.getHandleId()), caster.targets);
		return caster.orders.size();
	}

	private LoggingUnit flyer(final float x) {
		final LoggingUnit flyer = unit(0, x, 500);
		TestObjects.set(flyer.getUnitType(), "movementType", PathingGrid.MovementType.FLY);
		TestObjects.set(flyer, "targetedAs", EnumSet.of(CTargetType.AIR));
		return flyer;
	}

	/** Measured on 1.29: Ensnare goes on a flyer whose attack hits the creep, in the same step, and on no other hit. */
	@Test
	void ensnareIsCastAtTheHitOfAFlyer() {
		final LoggingUnit trapper = caster("ensnare", X);
		final LoggingUnit flyer = flyer(X + 100);
		final LoggingUnit footman = unit(0, X + 100, 500);
		trapper.armed = true;
		hit(trapper, flyer);
		endStep();
		assertEquals(List.of(), trapper.orders, "attacks nobody");
		fight(trapper, footman, true);
		think(60);
		trapper.orders.clear();
		trapper.targets.clear();
		fight(trapper, footman, true);
		think(60);
		assertEquals(List.of(), trapper.orders, "a flyer that is only there");
		hit(trapper, footman);
		endStep();
		assertEquals(List.of(), trapper.orders, "a unit on the ground");
		trapper.damage(this.game, flyer, new CGenericDamageFlags(false, false), CAttackType.SPELLS, CDamageType.MAGIC,
				null, 5f);
		endStep();
		assertEquals(List.of(), trapper.orders, "a spell");
		hit(trapper, flyer);
		endStep();
		assertEquals(List.of(OrderIds.ensnare + "@" + this.game.getGameTurnTick()), trapper.orders);
		assertEquals(List.of(flyer.getHandleId()), trapper.targets);
	}

	@Test
	void theHitOfAFlyerOnAFriendAsksForNoEnsnare() {
		final LoggingUnit trapper = caster("ensnare", X);
		final LoggingUnit friend = unit(CREEPS, X + 200, 500);
		final LoggingUnit footman = unit(0, X + 100, 500);
		fight(trapper, footman, true);
		think(60);
		trapper.orders.clear();
		fight(trapper, footman, true);
		hit(friend, flyer(X + 100));
		endStep();
		assertEquals(List.of(), trapper.orders);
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

		@Override
		public boolean isWithinRange(final CSimulation simulation) {
			return true;
		}
	}

	private static final class LoggingUnit extends CUnit {
		private final List<String> orders = new ArrayList<>();
		private final List<Integer> casts = new ArrayList<>();
		private final List<Integer> targets = new ArrayList<>();
		private CAbilityHero hero;
		private boolean armed;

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
		public List<CUnitAttack> getCurrentAttacks() {
			return this.armed ? Collections.singletonList(null) : Collections.emptyList();
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return true;
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetWidget order) {
			this.targets.add(order.getTarget(game).getHandleId());
			this.orders.add(order.getOrderId() + "@" + game.getGameTurnTick());
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
			this.orders.add(order.getOrderId() + "@" + game.getGameTurnTick());
		}
	}
}
