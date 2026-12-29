package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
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
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CBuffSanctuary;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityHardenedSkin;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffSpiritLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CSpiritLinkGroup;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.ABActionCreateDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.ABActionCreateFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultEtherealDamageModListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * In which order the effects on a unit, its armor and the attack type change a hit, and what a hit that takes no life
 * still does.
 */
class UnitDamageOrderTest {
	private static final int OWNER = 0;
	private static final int ENEMY = 1;
	private static final int CREEPS = 12;
	private static final int GRID_SIZE = 128;
	private static final float LIFE = 1000f;

	private CSimulation game;
	private CGameplayConstants constants;
	private CUnit attacker;
	private CUnit target;
	private int nextHandleId = 1;

	@BeforeEach
	void setUp() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = GRID_SIZE;
		wpm.getSize()[1] = GRID_SIZE;
		wpm.setPathing(new short[GRID_SIZE * GRID_SIZE]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "units", new ArrayList<CUnit>());
		TestObjects.set(this.game, "newUnits", new ArrayList<CUnit>());
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
							final Class<?> result = method.getReturnType();
							return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
						}));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f));
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		this.constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(this.constants, "defenseArmor", 0.06f);
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
		}
		TestObjects.set(this.constants, "damageBonusTable", damageTable);
		TestObjects.set(this.game, "gameplayConstants", this.constants);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "handicapDamage", 1f);
			TestObjects.set(player, "disabledAbilities", new HashSet<>());
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(grid));
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = i == j ? EnumSet.of(CAllianceType.PASSIVE) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "gameData",
				new GameDataConstants(1, null, players.size(), null, false, false, false, 0, false, false));
		this.attacker = unit(ENEMY);
		this.target = unit(OWNER);
	}

	private CUnit unit(final int owner) {
		return unit(owner, 1000);
	}

	private CUnit unit(final int owner, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		final CUnit unit = new CUnit(this.nextHandleId++, owner, x, 1000, LIFE, War3ID.fromString("hfoo"), 0f,
				500f, (int) LIFE, 0f, 500, 270, 522, 0, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		return unit;
	}

	private void armor(final float armor) {
		this.target.defenseState.currentDefense = armor;
	}

	private void illusion(final float damageTaken) {
		TestObjects.set(this.target.illusionState, "illusion", true);
		TestObjects.set(this.target.illusionState, "illusionDamageTakenFactor", damageTaken);
	}

	/** The life the target loses by the attack. */
	private float hit(final float damage, final CAttackType attackType, final CDamageType damageType) {
		final float before = this.target.getLife();
		this.target.damage(this.game, this.attacker, new CGenericDamageFlags(true, false), attackType, damageType, null,
				damage);
		return before - this.target.getLife();
	}

	private float hit(final float damage) {
		return hit(damage, CAttackType.NORMAL, CDamageType.NORMAL);
	}

	private void hardenedSkin(final float ignored, final float minimum) {
		final CAbilityHardenedSkin ability = new CAbilityHardenedSkin(this.nextHandleId++, War3ID.fromString("Assk"),
				War3ID.fromString("Assk"));
		TestObjects.set(ability, "chanceToReduce", 100f);
		TestObjects.set(ability, "ignoredDamage", ignored);
		TestObjects.set(ability, "minimumDamage", minimum);
		TestObjects.set(ability, "includeMelee", true);
		TestObjects.set(ability, "includeRanged", true);
		this.target.add(this.game, ability);
	}

	/** The listeners the ability of the game's data gives its unit, with these data fields. */
	private void listenersOf(final String file, final String id, final String... data) throws IOException {
		final Map<String, Object> store = new HashMap<>();
		store.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		store.put(ABLocalStoreKeys.LEVELDATA,
				Collections.singletonList(new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class), 0,
						0, 0, 0, 0, 0, Collections.emptyList(), Collections.emptyList(), 0, Arrays.asList(data), null,
						Collections.emptyList())));
		int found = 0;
		for (final ABAction action : actions(file, id)) {
			if (action instanceof ABActionCreateFinalDamageTakenModificationListener) {
				action.runAction(this.game, this.target, store, 0);
				this.target.addFinalDamageTakenModificationListener(
						(CUnitAttackFinalDamageTakenModificationListener) store.get(ABLocalStoreKeys.LASTCREATEDFDTML));
				found++;
			}
			else if (action instanceof ABActionCreateDamageTakenModificationListener) {
				action.runAction(this.game, this.target, store, 0);
				this.target.addDamageTakenModificationListener(
						(CUnitAttackDamageTakenModificationListener) store.get(ABLocalStoreKeys.LASTCREATEDDTML));
				found++;
			}
		}
		assertEquals(id.equals("Adef") ? 2 : 1, found);
	}

	private static List<ABAction> actions(final String file, final String id) throws IOException {
		try (Reader reader = Files.newBufferedReader(Paths.get("assets", "abilityBehaviors", file),
				StandardCharsets.UTF_8)) {
			for (final AbilityBuilderParser ability : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				if (ability.getIds().get(0).getId().equals(id)) {
					final List<ABAction> actions = new ArrayList<>();
					if (ability.getOnAddAbility() != null) {
						actions.addAll(ability.getOnAddAbility());
					}
					if (ability.getOnAddDisabledAbility() != null) {
						actions.addAll(ability.getOnAddDisabledAbility());
					}
					return actions;
				}
			}
		}
		throw new IllegalStateException(id + " not in " + file);
	}

	/** One mana for each point, the whole hit. */
	private void manaShield() throws IOException {
		listenersOf("neutralHeroUnitActives.json", "ANms", "1", "1");
	}

	/** Attacks of the type Pierce are halved, those of the types Magic and Spells reduced to three quarters. */
	private void defend() throws IOException {
		listenersOf("reactions.json", "Adef", "0.5", "0", "0", "0", "0.75");
	}

	@Test
	void armorAndAttackTypeAloneAreAsBefore() {
		armor(5);
		assertEquals(76.923f, hit(100), 1e-3f);
		armor(-2);
		assertEquals(100f * this.constants.getDamageRatioFromDefense(-2), hit(100), 1e-3f);
	}

	@Test
	void manaShieldTakesTheHitBeforeTheArmor() throws IOException {
		armor(5);
		manaShield();
		assertEquals(0f, hit(100), 0f);
		assertEquals(400f, this.target.getMana(), 1e-3f);
	}

	@Test
	void hardenedSkinWorksBeforeTheArmor() {
		armor(5);
		hardenedSkin(12, 3);
		assertEquals(6.154f, hit(20), 1e-3f);
	}

	@Test
	void hardenedSkinWorksBeforeDefend() throws IOException {
		armor(5);
		defend();
		hardenedSkin(12, 3);
		assertEquals(33.846f, hit(100, CAttackType.PIERCE, CDamageType.NORMAL), 1e-3f);
	}

	@Test
	void manaShieldWorksBeforeDefend() throws IOException {
		manaShield();
		defend();
		assertEquals(0f, hit(100, CAttackType.PIERCE, CDamageType.NORMAL), 0f);
		assertEquals(400f, this.target.getMana(), 1e-3f);
	}

	@Test
	void spiritLinkSharesTheHitBeforeAnythingElse() {
		final CSpiritLinkGroup group = new CSpiritLinkGroup(0.5f);
		final CUnit linked = unit(OWNER);
		hardenedSkin(12, 3);
		armor(5);
		for (final CUnit unit : new CUnit[] { this.target, linked }) {
			unit.add(this.game, new CBuffSpiritLink(this.nextHandleId++, War3ID.fromString("Bspl"), 60f, group));
		}
		assertEquals(38f * 0.76923f, hit(100), 1e-3f);
		assertEquals(50f, LIFE - linked.getLife(), 1e-3f);
	}

	@Test
	void anIllusionTakesItsFactorBeforeItsShields() {
		illusion(2f);
		hardenedSkin(12, 3);
		assertEquals(28f, hit(20), 1e-3f);
	}

	@Test
	void effectsOfAPhaseRunInTheOrderTheUnitGotThem() throws IOException {
		manaShield();
		hardenedSkin(12, 3);
		assertEquals(0f, hit(100), 0f);
		assertEquals(400f, this.target.getMana(), 1e-3f);
	}

	@Test
	void hardenedSkinEndsItsPhase() throws IOException {
		hardenedSkin(12, 3);
		manaShield();
		assertEquals(88f, hit(100), 1e-3f);
		assertEquals(500f, this.target.getMana(), 0f);
		// not a normal attack: the skin lets it pass to the shield
		assertEquals(0f, hit(100, CAttackType.NORMAL, CDamageType.ENHANCED), 0f);
		assertEquals(400f, this.target.getMana(), 1e-3f);
	}

	@Test
	void hardenedSkinLeavesTheMinimumOnlyOfHitsUnderTheIgnoredDamage() {
		hardenedSkin(12, 3);
		assertEquals(8f, hit(20), 1e-3f);
		assertEquals(1f, hit(13), 1e-3f);
		assertEquals(3f, hit(12), 1e-3f);
		assertEquals(3f, hit(2), 1e-3f);
		assertEquals(20f, hit(20, CAttackType.NORMAL, CDamageType.ENHANCED), 1e-3f);
		assertEquals(0f, hit(0), 0f);
	}

	@Test
	void theEtherealBonusFollowsTheArmor() {
		final float[] bonus = new float[CAttackType.values().length];
		Arrays.fill(bonus, 1.66f);
		TestObjects.set(this.constants, "etherealDamageBonus", bonus);
		this.target.addDamageTakenModificationListener(CUnitDefaultEtherealDamageModListener.INSTANCE);
		hardenedSkin(12, 3);
		armor(5);
		assertEquals(8 * 1.66f * 0.76923f, hit(20), 1e-3f);
	}

	@Test
	void avatarReducesTheAttackTypeMagicOnly() throws IOException {
		listenersOf("activeBuffs.json", "AHav", "0", "0", "0", "0.25");
		assertEquals(75f, hit(100, CAttackType.MAGIC, CDamageType.NORMAL), 1e-3f);
		assertEquals(100f, hit(100, CAttackType.SPELLS, CDamageType.MAGIC), 1e-3f);
		assertEquals(100f, hit(100), 1e-3f);
		illusion(1f);
		assertEquals(100f, hit(100, CAttackType.MAGIC, CDamageType.NORMAL), 1e-3f);
	}

	private void sanctuary(final float magicDamageReduction) {
		this.target.addFinalDamageTakenModificationListener(new CBuffSanctuary(this.nextHandleId++,
				War3ID.fromString("BIsr"), 0, 0, magicDamageReduction));
	}

	@Test
	void sanctuaryReducesSpellsAlsoOnAnIllusion() {
		sanctuary(0.75f);
		assertEquals(25f, hit(100, CAttackType.SPELLS, CDamageType.LIGHTNING), 1e-3f);
		assertEquals(25f, hit(100, CAttackType.SPELLS, CDamageType.MAGIC), 1e-3f);
		assertEquals(100f, hit(100, CAttackType.MAGIC, CDamageType.NORMAL), 1e-3f);
		assertEquals(100f, hit(100), 1e-3f);
		illusion(2f);
		assertEquals(50f, hit(100, CAttackType.SPELLS, CDamageType.LIGHTNING), 1e-3f);
	}

	@Test
	void sanctuaryWithTheWholeReductionLeavesNothingOfASpell() {
		sanctuary(1f);
		assertEquals(0f, hit(100, CAttackType.SPELLS, CDamageType.LIGHTNING), 0f);
	}

	@Test
	void sanctuaryReducesWhatTheOthersLeave() {
		sanctuary(0.5f);
		this.target.addFinalDamageTakenModificationListener((simulation, source, unit, flags, attackType, damageType,
				damage) -> damage - 20);
		assertEquals(40f, hit(100, CAttackType.SPELLS, CDamageType.LIGHTNING), 1e-3f);
	}

	@Test
	void berserkRaisesWhatTheOthersLeave() throws IOException {
		hardenedSkin(12, 3);
		listenersOf("activeBuffs.json", "Absk", "0", "0", "0.5");
		assertEquals(12f, hit(20), 1e-3f);
	}

	@Test
	void armorAndAttackTypeLeaveAtLeastOne() throws IOException {
		armor(50);
		assertEquals(1f, hit(1), 1e-4f);
		assertEquals(0.5f, hit(0.5f), 1e-4f);
		assertEquals(1f, hit(3), 1e-4f);
		assertEquals(2.5f, hit(10), 1e-3f);
		assertEquals(0f, hit(0), 0f);
		TestObjects.set(this.target, "life", 500f);
		assertEquals(-1f, hit(-4), 1e-4f);
		// what the shields and the skin leave counts, not the first amount
		manaShield();
		assertEquals(0f, hit(20), 0f);
	}

	@Test
	void anArmorTypeThatLetsNothingThroughTakesTheWholeHit() {
		final float[][] table = (float[][]) TestObjects.get(this.constants, "damageBonusTable");
		table[CAttackType.NORMAL.ordinal()][0] = 0f;
		assertEquals(0f, hit(100), 0f);
		assertEquals(0f, hit(0.5f), 0f);
		table[CAttackType.NORMAL.ordinal()][0] = 0.001f;
		assertEquals(1f, hit(100), 1e-4f);
	}

	@Test
	void anEtherealUnitTakesNothingOfAnAttackTypeWithTheFactorZero() {
		final float[] bonus = new float[CAttackType.values().length];
		Arrays.fill(bonus, 1.66f);
		bonus[CAttackType.NORMAL.ordinal()] = 0f;
		TestObjects.set(this.constants, "etherealDamageBonus", bonus);
		this.target.addDamageTakenModificationListener(CUnitDefaultEtherealDamageModListener.INSTANCE);
		assertEquals(0f, hit(100), 0f);
		assertEquals(166f, hit(100, CAttackType.SPELLS, CDamageType.MAGIC), 1e-3f);
	}

	private CUnit sleepingCreep(final float x) {
		final CUnit creep = unit(CREEPS, x);
		this.game.getWorldCollision().addUnit(creep);
		creep.setCanSleep(true);
		creep.aggro.guarding = true;
		creep.updateNightSleep(this.game);
		assertTrue(creep.isNaturallyAsleep());
		return creep;
	}

	private List<CUnit> sleepingCamp() {
		TestObjects.set(this.game, "daytime", false);
		TestObjects.set(this.constants, "creepCallForHelp", 600f);
		return Arrays.asList(sleepingCreep(1000), sleepingCreep(1100), sleepingCreep(1200));
	}

	private void scriptHit(final CUnit unit, final float damage, final CAttackType attackType,
			final CDamageType damageType) {
		unit.damage(this.game, this.attacker, new CGenericDamageFlags(false, false), attackType, damageType, null,
				damage);
	}

	@Test
	void aHitOfZeroWakesACreepAndItsCamp() {
		final List<CUnit> camp = sleepingCamp();
		scriptHit(camp.get(0), 0f, CAttackType.NORMAL, CDamageType.NORMAL);
		for (final CUnit creep : camp) {
			assertFalse(creep.isNaturallyAsleep());
			assertSame(this.attacker, creep.aggro.pendingAttackBackSource);
		}
		assertTrue(camp.get(0).aggro.pendingAttackBackWasHit);
		assertEquals(LIFE, camp.get(0).getLife(), 0f);
	}

	@Test
	void aSpellsHitOfZeroIsNotAnswered() {
		this.target.damage(this.game, this.attacker, new CSpellDamageFlags(), CAttackType.NORMAL, CDamageType.NORMAL,
				null, 0f);
		assertNull(this.target.aggro.pendingAttackBackSource);
		scriptHit(this.target, 0f, CAttackType.SPELLS, CDamageType.MAGIC);
		assertNull(this.target.aggro.pendingAttackBackSource);
		scriptHit(this.target, 0.01f, CAttackType.SPELLS, CDamageType.MAGIC);
		assertSame(this.attacker, this.target.aggro.pendingAttackBackSource);
	}

	@Test
	void magicOnAMagicImmuneSleeperChangesNothing() {
		final List<CUnit> camp = sleepingCamp();
		TestObjects.set(this.constants, "magicImmuneResistsDamage", true);
		TestObjects.set(camp.get(0), "magicImmune", true);
		for (final float damage : new float[] { 0f, 50f }) {
			scriptHit(camp.get(0), damage, CAttackType.NORMAL, CDamageType.MAGIC);
			for (final CUnit creep : camp) {
				assertTrue(creep.isNaturallyAsleep());
				assertNull(creep.aggro.pendingAttackBackSource);
			}
			assertEquals(LIFE, camp.get(0).getLife(), 0f);
		}
	}

	@Test
	void theSleepSpellEndsByAnyDamageButNotByAHitOfZero() throws IOException {
		final StateModBuff sleep = new StateModBuff(StateModBuffType.SLEEPING, 1);
		this.target.addStateModBuff(sleep);
		this.target.computeUnitState(this.game, StateModBuffType.SLEEPING);
		scriptHit(this.target, 0f, CAttackType.NORMAL, CDamageType.NORMAL);
		assertTrue(this.target.isStunnedBySpell());
		scriptHit(this.target, 0.01f, CAttackType.NORMAL, CDamageType.NORMAL);
		assertFalse(this.target.isStunnedBySpell());

		this.target.addStateModBuff(sleep);
		this.target.computeUnitState(this.game, StateModBuffType.SLEEPING);
		manaShield();
		final float life = this.target.getLife();
		scriptHit(this.target, 20f, CAttackType.NORMAL, CDamageType.NORMAL);
		assertFalse(this.target.isStunnedBySpell());
		assertEquals(life, this.target.getLife(), 0f);
	}
}
