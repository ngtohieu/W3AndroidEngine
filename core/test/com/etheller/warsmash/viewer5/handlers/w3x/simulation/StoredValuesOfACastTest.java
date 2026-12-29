package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTickingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** What the casts and hits of the abilities of the ability files keep stored in the ability, and so in every saved game. */
class StoredValuesOfACastTest {
	private static final float X = 2000;
	private static final float Y = 2500;
	private static final War3ID SUMMONED = War3ID.fromString("hfoo");

	private static Map<String, AbilityBuilderConfiguration> configurations;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CSimulation game;
	private CUnit caster;
	private CUnit enemy;
	private CUnit friend;
	private AbilityBuilderAbility ability;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		addWhatSpellsNeed(this.game);
		this.caster = soldier(CUnitTargetChoiceTest.OWN, X, Y);
		this.enemy = soldier(CUnitTargetChoiceTest.ENEMY, X - 90, Y);
		this.friend = soldier(CUnitTargetChoiceTest.OWN, X + 90, Y);
		prepare();
	}

	/** What a game of {@link CUnitTargetChoiceTest} lacks for casts, deaths and removals. */
	static void addWhatSpellsNeed(final CSimulation game) throws IOException {
		TestObjects.set(game, "timerQueue", new CTimerQueue());
		TestObjects.set(game, "addedTimers", new ArrayList<>());
		TestObjects.set(game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(game, "removedUnits", new ArrayList<>());
		TestObjects.set(game, "projectiles", new ArrayList<>());
		TestObjects.set(game, "newProjectiles", new ArrayList<>());
		TestObjects.set(game, "spellEffectListeners", new ArrayList<>());
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(game, "handleIdToUnit", new HashMap<Integer, CUnit>());
		TestObjects.set(game, "units", new ArrayList<CUnit>());
		TestObjects.set(game, "newUnits", new ArrayList<CUnit>());
		TestObjects.set(game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(game, "simulationRenderController", silent(SimulationRenderController.class));
		final TimedFormTest.Forms types = TestObjects.allocate(TimedFormTest.Forms.class);
		TestObjects.set(types, "types", new HashMap<>(Map.of(SUMMONED, TimedFormTest.type(SUMMONED, 100))));
		TestObjects.set(types, "unitData", silent(ObjectData.class));
		TestObjects.set(types, "unitIdToUnitType", new HashMap<>());
		TestObjects.set(game, "unitData", types);
		final CAbilityData abilities = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilities, "abilityData", silent(ObjectData.class));
		TestObjects.set(abilities, "aliasToAbilityType", new HashMap<>());
		TestObjects.set(game, "abilityData", abilities);
		final CDestructableData destructables = TestObjects.allocate(CDestructableData.class);
		TestObjects.set(destructables, "unitData", silent(ObjectData.class));
		TestObjects.set(game, "destructableData", destructables);
		TestObjects.set(game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(game, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(game, "playableMapArea", new Rectangle(0, 0, 4096, 4096));
		TestObjects.set(game, "terrainData", new CTerrainData(CTerrainDataTest.map(33, 33, (column, row) -> 2,
				(column, row) -> 0, (column, row) -> 0), 'L'));
		for (int i = 0; i < 16; i++) {
			TestObjects.set(game.getPlayer(i), "fogModifiers", new ArrayList<>());
			TestObjects.set(game.getPlayer(i), "fogModifiersAfterUnits", new ArrayList<>());
			TestObjects.set(game.getPlayer(i), "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
			TestObjects.set(game.getPlayer(i), "scores", new int[CPlayerScore.VALUES.length]);
			TestObjects.set(game.getPlayer(i), "heroes", new ArrayList<>());
			for (final String techtree : new String[] { "rawcodeToTechtreeMaxAllowed", "rawcodeToTechtreeUnlocked",
					"rawcodeToTechtreeInProgress" }) {
				TestObjects.set(game.getPlayer(i), techtree, new HashMap<>());
			}
		}
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
		}
		TestObjects.set(game.getGameplayConstants(), "damageBonusTable", damageTable);
		for (final String table : new String[] { "needHeroXp", "needHeroXpSum", "grantHeroXp", "grantNormalXp",
				"heroFactorXp" }) {
			TestObjects.set(game.getGameplayConstants(), table, new int[1]);
		}
	}

	private void prepare() {
		for (final CUnit unit : this.units()) {
			TestObjects.set(unit.getUnitType(), "abilityList", new ArrayList<>());
			unit.setMaximumLife(100000);
			unit.setLife(this.game, 100000);
			unit.setMaximumMana(100000);
			unit.setMana(100000);
			unit.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		}
	}

	private List<CUnit> units() {
		return List.of(this.caster, this.enemy, this.friend);
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			if (result == List.class) {
				return List.of();
			}
			if (result.isInterface()) {
				return silent(result);
			}
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0
					: result == float.class ? (Object) 0f : result == String.class ? "" : null;
		}));
	}

	/** The behaviors of the ability files, the inheriting ones completed from their parents. */
	private static Map<String, AbilityBuilderConfiguration> configurations() throws IOException {
		if (configurations == null) {
			final Map<String, AbilityBuilderConfiguration> read = new TreeMap<>();
			final Map<String, AbilityBuilderParser> parsers = new HashMap<>();
			final Deque<AbilityBuilderParser> open = new ArrayDeque<>();
			try (DirectoryStream<Path> files = Files.newDirectoryStream(Path.of("assets/abilityBehaviors"), "*.json")) {
				for (final Path file : files) {
					try (Reader reader = Files.newBufferedReader(file)) {
						open.addAll(AbilityBuilderGsonBuilder.create().fromJson(reader, AbilityBuilderFile.class)
								.getAbilityList());
					}
				}
			}
			while (!open.isEmpty()) {
				final AbilityBuilderParser parser = open.poll();
				if (parser.getParentId() != null) {
					if (!parsers.containsKey(parser.getParentId())) {
						open.add(parser);
						continue;
					}
					parser.updateFromParent(parsers.get(parser.getParentId()));
				}
				for (final AbilityBuilderDupe dupe : parser.getIds()) {
					parsers.put(dupe.getId(), parser);
					read.put(dupe.getId(), new AbilityBuilderConfiguration(parser, dupe));
				}
			}
			configurations = read;
		}
		return configurations;
	}

	/** Gives the caster the ability; its buffs last the given time, its data fields come in order from A. */
	private void learn(final String id, final float seconds, final String... data) throws IOException {
		final List<String> fields = new ArrayList<>(Arrays.asList(data));
		while (fields.size() < 9) {
			fields.add("0");
		}
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE), 300, 2000, 0, 0, seconds, seconds,
				List.of(War3ID.fromString("Bfst"), War3ID.fromString("Bsnd")),
				List.of(War3ID.fromString("Xfst")), 0, fields, War3ID.fromString("hfoo"), Collections.emptyList());
		final War3ID code = War3ID.fromString(id);
		this.ability = (AbilityBuilderAbility) new CAbilityTypeAbilityBuilder(code, code,
				new Element(id, new DataTable(null)), Collections.singletonList(level), configurations().get(id))
				.createAbility(500);
		this.caster.add(this.game, (CAbility) this.ability);
		this.ability.setLevel(this.game, this.caster, 1);
		steps(1);
	}

	private CUnit soldier(final int owner, final float x, final float y) {
		final CUnit unit = this.world.unitAt(owner, x, y, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, EnumSet.of(CTargetType.GROUND)), true);
		handles().put(unit.getHandleId(), unit);
		return unit;
	}

	@SuppressWarnings("unchecked")
	private Map<Integer, CUnit> handles() {
		return (Map<Integer, CUnit>) TestObjects.get(this.game, "handleIdToUnit");
	}

	@SuppressWarnings("unchecked")
	private void steps(final int count) {
		final List<CEffect> flying = (List<CEffect>) TestObjects.get(this.game, "projectiles");
		final List<CEffect> launched = (List<CEffect>) TestObjects.get(this.game, "newProjectiles");
		for (int i = 0; i < count; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			for (final CUnit unit : units()) {
				CUnitUpdate.update(unit, this.game);
			}
			flying.removeIf(projectile -> projectile.update(this.game));
			flying.addAll(launched);
			launched.clear();
		}
	}

	private void cast(final AbilityTarget target) {
		final int orderId = ((AbilityBuilderActiveAbility) this.ability).getBaseOrderId();
		final int handleId = this.ability.getHandleId();
		final COrder order;
		if (target instanceof CUnit) {
			order = new COrderTargetWidget(0, handleId, orderId, ((CUnit) target).getHandleId(), false);
		}
		else if (target != null) {
			order = new COrderTargetPoint(0, handleId, orderId, (AbilityPointTarget) target, false);
		}
		else {
			order = new COrderNoTarget(0, handleId, orderId, false);
		}
		this.caster.order(this.game, order, false);
	}

	private Set<String> stored() {
		return new TreeSet<>(this.ability.getLocalStore().keySet());
	}

	/** The stored values of one cast, target or buff: their numbers taken out, only those that are there twice. */
	private Set<String> piledUp() {
		final Set<String> once = new TreeSet<>();
		final Set<String> twice = new TreeSet<>();
		for (final String key : stored()) {
			final String kind = key.replaceAll("[0-9]+", "N");
			if (!once.add(kind)) {
				twice.add(kind);
			}
		}
		return twice;
	}

	/** Casts three times, with these steps after each cast, and waits until everything is over. */
	private Set<String> leftBy(final String id, final String target, final int stepsBetween, final boolean deadly)
			throws IOException {
		final boolean ofUnits = id.equals("ANdp");
		learn(id, 3, ofUnits ? "hfoo" : "2", "2", "2", "2", "0", "0");
		for (int i = 0; i < 3; i++) {
			if (deadly) {
				this.enemy.setLife(this.game, 1.5f);
			}
			switch (target) {
			case "enemy":
				cast(this.enemy);
				break;
			case "friend":
				cast(this.friend);
				break;
			case "point":
				cast(new AbilityPointTarget(X - 200, Y));
				break;
			case "none":
				cast(null);
				break;
			default:
				this.caster.order(this.game, OrderIds.attack, this.enemy);
				steps(40);
				this.caster.order(this.game, OrderIds.stop, null);
				break;
			}
			steps(stepsBetween);
			if (deadly) {
				assertTrue(this.enemy.isDead(), id);
				this.enemy = soldier(CUnitTargetChoiceTest.ENEMY, X - 90, Y);
				prepare();
			}
		}
		steps(400);
		return piledUp();
	}

	private static final String ON_ENEMY = "AEsh AIlp Aprg ANdo ANpa ANso Auhf AOcl Afae";
	private static final String ON_FRIEND = "AIrg Arej Aivs AOhw";
	private static final String ON_POINT = "ANdp ANin AUin ANse AOeq AOsh AOwd AUcs AUim";
	private static final String ON_NOTHING = "AEst AEsv AHpx AHwe AIsh AItb AIvi ANsg ANsq ANsw ANwm AOsf Arpb Arpl Arpm";
	private static final String ON_HIT = "ANic Aven Aliq AEpa";

	private void assertNothingPilesUp(final String ids, final String target, final int stepsBetween,
			final boolean deadly) throws IOException {
		final Map<String, Set<String>> left = new TreeMap<>();
		for (final String id : ids.split(" ")) {
			setUp();
			final Set<String> piled = leftBy(id, target, stepsBetween, deadly);
			if (!piled.isEmpty()) {
				left.put(id, piled);
			}
		}
		assertEquals(Map.of(), left, target);
	}

	@Test
	void castsLeaveNothingBehind() throws IOException {
		assertNothingPilesUp(ON_ENEMY, "enemy", 200, false);
		assertNothingPilesUp(ON_FRIEND, "friend", 200, false);
		assertNothingPilesUp(ON_POINT, "point", 200, false);
		assertNothingPilesUp(ON_NOTHING, "none", 200, false);
		assertNothingPilesUp(ON_HIT, "attack", 200, false);
	}

	@Test
	void castsOnAUnitStillUnderTheLastOneLeaveNothingBehind() throws IOException {
		assertNothingPilesUp(ON_ENEMY, "enemy", 25, false);
		assertNothingPilesUp(ON_FRIEND, "friend", 25, false);
		assertNothingPilesUp(ON_POINT, "point", 25, false);
		assertNothingPilesUp(ON_NOTHING, "none", 25, false);
		assertNothingPilesUp(ON_HIT, "attack", 1, false);
	}

	@Test
	void castsThatKillLeaveNothingBehind() throws IOException {
		assertNothingPilesUp("AEsh ANdo ANpa ANso Auhf AOcl", "enemy", 200, true);
		assertNothingPilesUp("ANic Aven Aliq", "attack", 200, true);
	}

	private long poisons() {
		return this.enemy.getAbilities().stream().filter(ability -> ability instanceof ABTimedTickingBuff).count();
	}

	private double lifeLostIn(final int steps) {
		final float before = this.enemy.getLife();
		steps(steps);
		return before - this.enemy.getLife();
	}

	/** Venom of 7 a second for 3 seconds on the enemy, without the damage of the hit that brings it. */
	private void poison() {
		this.caster.setPaused(false, this.game);
		final long before = poisons();
		this.caster.order(this.game, OrderIds.attack, this.enemy);
		while (poisons() == before) {
			steps(1);
		}
		// it does not answer the blows of the enemy
		this.caster.setPaused(true, this.game);
	}

	@Test
	void aUnitPoisonedAgainLaterPaysNothingForTheTimeBetween() throws IOException {
		learn("Aven", 3, "7", "0", "0", "8");
		poison();
		assertEquals(14, lifeLostIn(100), 1e-3);
		steps(20 * 60);
		final float before = this.enemy.getLife();
		poison();
		steps(15);
		assertEquals(18, before - this.enemy.getLife(), 1e-3, "the blow and the first period");
		assertEquals(14, lifeLostIn(100), 1e-3);
		assertEquals(Set.of(), periodicTicks());
	}

	private Set<String> periodicTicks() {
		final Set<String> ticks = stored();
		ticks.removeIf(key -> !key.startsWith(ABLocalStoreKeys.PERIODICNEXTTICK));
		return ticks;
	}

	@Test
	void stackedPoisonsKeepTheirCommonBeatUntilTheLastEnds() throws IOException {
		learn("Aven", 3, "7", "0", "0", "9");
		poison();
		final int start = this.game.getGameTurnTick();
		poison();
		final int again = this.game.getGameTurnTick() - start;
		assertTrue((again > 20) && (again < 40), "second hit after " + again);
		assertEquals(2, poisons());
		assertEquals(1, periodicTicks().size());
		final List<Integer> beats = new ArrayList<>();
		while (poisons() > 0) {
			if (lifeLostIn(1) > 0) {
				beats.add(this.game.getGameTurnTick() - start);
			}
		}
		for (int i = 1; i < beats.size(); i++) {
			assertEquals(20, beats.get(i) - beats.get(i - 1), beats.toString());
		}
		assertTrue(beats.get(beats.size() - 1) > 60, beats.toString());
		assertEquals(Set.of(), periodicTicks());
	}

	@Test
	void aUnitTakenOutOfTheGameTakesTheTicksOfItsPoisonAlong() throws IOException {
		learn("Aven", 3, "7", "0", "0", "8");
		poison();
		steps(5);
		assertEquals(1, periodicTicks().size());
		for (final CAbility ability : new ArrayList<>(this.enemy.getAbilities())) {
			ability.onUnitRemovedFromGame(this.game, this.enemy);
		}
		assertEquals(Set.of(), periodicTicks());
	}

	@Test
	void aRepeatedInvisibilityListensToItsUnitOnlyOnceAndOnlyWhileItLasts() throws IOException {
		learn("Aivs", 3, "1");
		cast(this.friend);
		steps(25);
		cast(this.friend);
		steps(5);
		assertEquals(1, behaviorListeners(this.friend).size());
		steps(200);
		assertEquals(0, behaviorListeners(this.friend).size());
	}

	private static List<?> behaviorListeners(final CUnit unit) {
		return (List<?>) TestObjects.get(unit, "behaviorChangeListeners");
	}

	/**
	 * What each ability with periodic actions is cast at, and whether they belong to a channel or to a buff. Two are
	 * missing: Cannibalize (Acan), which needs a corpse, and the poison of an item (AIpb), which needs the data of another
	 * ability.
	 */
	private static final String[][] PERIODIC = { { "ANrc", "point", "channel" }, { "ANto", "point", "channel" },
			{ "AHfs", "point", "channel" }, { "AOeq", "point", "channel" }, { "ANvc", "point", "channel" },
			{ "Amls", "enemy", "channel" }, { "ANdo", "enemy", "buff" },
			{ "ANpa", "enemy", "buff" }, { "Aprg", "enemy", "buff" }, { "Auhf", "enemy", "buff" },
			{ "ANso", "enemy", "buff" }, { "AEsh", "enemy", "buff" }, { "AIrg", "friend", "buff" },
			{ "Aven", "attack", "buff" }, { "Aliq", "attack", "buff" }, { "AEpa", "attack", "buff" } };

	private void castAt(final String target) {
		switch (target) {
		case "enemy":
			cast(this.enemy);
			break;
		case "friend":
			cast(this.friend);
			break;
		case "point":
			cast(new AbilityPointTarget(X - 200, Y));
			break;
		case "none":
			cast(null);
			break;
		default:
			if (this.ability instanceof CAutocastAbility) {
				((CAutocastAbility) this.ability).setAutoCastOn(this.game, this.caster, true, false);
			}
			this.caster.order(this.game, OrderIds.attack, this.enemy);
			break;
		}
	}

	/** Waits for the first periodic action of the cast. */
	private boolean begins() {
		for (int i = 0; (i < 200) && periodicTicks().isEmpty(); i++) {
			steps(1);
		}
		return !periodicTicks().isEmpty();
	}

	@Test
	void periodicActionsEndWithTheirChannelOrBuff() throws IOException {
		final Map<String, String> wrong = new TreeMap<>();
		for (final String[] ability : PERIODIC) {
			for (final String end : new String[] { "stop", "death", "time" }) {
				setUp();
				learn(ability[0], 3, "2", "2", "2", "2", "0", "0");
				castAt(ability[1]);
				if (!begins()) {
					wrong.put(ability[0] + " " + end, "never began");
					continue;
				}
				final CUnit owner = ability[2].equals("channel") ? this.caster
						: ability[1].equals("friend") ? this.friend : this.enemy;
				if (end.equals("death")) {
					owner.kill(this.game);
				}
				else if (ability[2].equals("channel")) {
					if (end.equals("stop")) {
						this.caster.order(this.game, OrderIds.stop, null);
					}
				}
				else {
					this.caster.setPaused(true, this.game);
					if (end.equals("stop")) {
						for (final CAbility buff : new ArrayList<>(owner.getAbilities())) {
							if (buff instanceof CBuff) {
								owner.remove(this.game, (CBuff) buff);
							}
						}
					}
				}
				steps(end.equals("time") ? 1300 : 3);
				if (!periodicTicks().isEmpty()) {
					wrong.put(ability[0] + " " + end, periodicTicks().toString());
				}
			}
		}
		assertEquals(Map.of(), wrong);
	}

	/** The next beat of each periodic action, without the number of its cast. */
	private Map<String, Object> beats() {
		final Map<String, Object> beats = new TreeMap<>();
		for (final String key : periodicTicks()) {
			final int unique = key.indexOf('$');
			assertEquals(null, beats.put(unique < 0 ? "" : key.substring(unique),
					this.ability.getLocalStore().get(key)), this.ability.getCode() + " twice: " + periodicTicks());
		}
		return beats;
	}

	@Test
	void anotherCastDoesNotStartItsPeriodicActionsTwice() throws IOException {
		for (final String[] ability : PERIODIC) {
			if (ability[0].equals("Aprg") || ability[0].equals("AEsh")) {
				// each of their slowings is one of its own, of which only the strongest counts
				continue;
			}
			setUp();
			// the fourth number lets the buffs of a parasite stack
			learn(ability[0], 3, "2", "2", "2", ability[0].equals("ANpa") ? "0" : "2", "0", "0");
			castAt(ability[1]);
			assertTrue(begins(), ability[0]);
			steps(5);
			final Set<String> first = beats().keySet();
			if (!ability[1].equals("attack")) {
				castAt(ability[1]);
			}
			for (int i = 0; i < 50; i++) {
				steps(1);
				assertTrue(first.containsAll(beats().keySet()) || ability[0].equals("ANvc"),
						ability[0] + ": " + first + " and then " + beats());
			}
		}
	}

	private Object nextBeatOn(final CUnit unit) {
		return this.ability.getLocalStore().get(periodicTicks().stream()
				.filter(key -> key.endsWith("$" + unit.getHandleId())).findFirst().orElseThrow());
	}

	private static double later(final Object beat, final int steps) {
		return ((Number) beat).doubleValue() + steps;
	}

	/** What a pause holds up is measured: the next period comes as late as the pause was long. */
	@Test
	void aPauseHoldsUpThePoisonOfItsOwnUnitAlone() throws IOException {
		learn("Aven", 30, "7", "0", "0", "8");
		poison();
		final CUnit first = this.enemy;
		first.setPaused(true, this.game);
		steps(1);
		final Object beat = nextBeatOn(first);
		this.enemy = this.friend;
		this.friend = first;
		this.enemy.setPlayerIndex(this.game, CUnitTargetChoiceTest.ENEMY, false);
		poison();
		final Object other = nextBeatOn(this.enemy);
		first.setPaused(false, this.game);
		steps(1);
		assertEquals(other, nextBeatOn(this.enemy));
		assertTrue(((Number) nextBeatOn(first)).doubleValue() > ((Number) beat).doubleValue());
	}

	@Test
	void aPauseHoldsUpStackedPoisonsOnce() throws IOException {
		learn("Aven", 30, "7", "0", "0", "9");
		poison();
		poison();
		assertEquals(2, poisons());
		final Object beat = nextBeatOn(this.enemy);
		this.enemy.setPaused(true, this.game);
		steps(10);
		this.enemy.setPaused(false, this.game);
		steps(1);
		assertEquals(later(beat, 10), nextBeatOn(this.enemy));
	}

	@Test
	void aPauseHoldsUpTheSlowingOfAShadowStrikeOnce() throws IOException {
		learn("AEsh", 30, "7", "0", "0", "3", "0");
		cast(this.enemy);
		assertTrue(begins());
		steps(2);
		final Object beat = beats().get("$slow");
		this.enemy.setPaused(true, this.game);
		steps(10);
		this.enemy.setPaused(false, this.game);
		steps(1);
		assertEquals(later(beat, 10), beats().get("$slow"));
	}
}
