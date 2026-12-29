package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.HashedGameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** When the units of a computer player cast, and on whom. */
class ComputerCastingRulesTest {
	private static final int COMPUTER = 0;
	private static final int ENEMY = 1;
	private static final int PERSON = 2;
	private static final int CREEPS = 12;
	private static final float X = 2000;
	private static final float Y = 2000;
	private static final int CAST_TICKS = 6;

	private CSimulation game;
	private CComputerCasting casting;
	private int nextHandleId = 1;
	private final Map<String, GameObject> spellData = new HashMap<>();
	private final List<Caster> units = new ArrayList<>();
	private final List<String> orders = new ArrayList<>();

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(CSimulation.class);
		this.casting = new CComputerCasting();
		TestObjects.set(this.game, "computerCasting", this.casting);
		TestObjects.set(this.game, "gameTurnTick", 1000);
		TestObjects.set(this.game, "units", new ArrayList<>());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 8192, 8192), 64f));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "callForHelp", 600f);
		TestObjects.set(constants, "aiCallForHelp", 900f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "abilityData", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ObjectData.class }, (proxy, method, args) -> this.spellData.get(args[0].toString())));
		TestObjects.set(this.game, "abilityData", abilityData);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "mapControl", i == COMPUTER ? CMapControl.COMPUTER : CMapControl.USER);
			TestObjects.set(player, "aiDifficulty", AIDifficulty.NORMAL);
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = (i == j) || ((i + j) == (COMPUTER + PERSON)) ? EnumSet.of(CAllianceType.PASSIVE)
						: EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		this.casting.update(this.game);
	}

	private void step(final int ticks) {
		for (int i = 0; i < ticks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			for (final Caster unit : this.units) {
				unit.finishCast();
			}
			this.casting.update(this.game);
		}
	}

	private void hit(final CUnit victim, final CUnit attacker) {
		this.casting.onHit(victim, this.game, attacker, true, 0);
	}

	private Caster unit(final int owner, final float x, final float y, final float life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "collisionSize", 16f);
		final Caster unit = new Caster(this.nextHandleId++, owner, x, y, life, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		TestObjects.set(unit, "unitSpecificCurrentAttacks", new ArrayList<>(Collections.singletonList(attack(90))));
		this.units.add(unit);
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private static CUnitAttack attack(final int range) {
		final CUnitAttackInstant attack = TestObjects.allocate(CUnitAttackInstant.class);
		TestObjects.set(attack, "range", range);
		return attack;
	}

	private Caster hero(final int owner, final float x, final float y, final float life) {
		final Caster unit = unit(owner, x, y, life);
		addTo(unit, TestObjects.allocate(CAbilityHero.class));
		return unit;
	}

	@SuppressWarnings("unchecked")
	private static void addTo(final CUnit unit, final Object ability) {
		((List<Object>) TestObjects.get(unit, "abilities")).add(ability);
	}

	/** @param fields level 1 fields and their values by turns */
	private Spell spell(final Caster caster, final int orderId, final Object... fields) {
		return give(caster, new Spell(this.nextHandleId++, orderId), fields);
	}

	private AutoSpell autocast(final Caster caster, final int orderId, final Object... fields) {
		return give(caster, new AutoSpell(this.nextHandleId++, orderId), fields);
	}

	private <T extends Spell> T give(final Caster caster, final T spell, final Object... fields) {
		final HashedGameObject data = new HashedGameObject(spell.getAlias().asStringValue(), null) {
			@Override
			public String getLegacyName() {
				return null;
			}
		};
		for (int i = 0; i < fields.length; i += 2) {
			data.setField(fields[i] + "1", String.valueOf(fields[i + 1]));
		}
		this.spellData.put(spell.getAlias().asStringValue(), data);
		spell.setCastRange(800);
		spell.setManaCost(data.getFieldAsInteger("Cost1", 0));
		spell.setCooldown(data.getFieldAsFloat("Cool1", 0));
		addTo(caster, spell);
		return spell;
	}

	/** A custom spell of the map: its own id, made from another ability's code. */
	private Spell customSpell(final Caster caster, final int orderId, final String code) {
		final Spell spell = spell(caster, orderId, "Cool", 10f);
		spell.code = War3ID.fromString(code);
		return spell;
	}

	private String order(final CUnit caster, final int orderId, final CUnit target) {
		return this.game.getGameTurnTick() + ": " + caster.getHandleId() + " " + orderId + " "
				+ (target == null ? "" : target.getHandleId());
	}

	private boolean isCastAfterHit(final Caster caster, final CUnit victim, final CUnit attacker) {
		this.orders.clear();
		hit(victim, attacker);
		step(1);
		return this.orders.stream().anyMatch((order) -> order.contains(" " + caster.getHandleId() + " "));
	}

	// Whom the call reaches, and how often.

	@Test
	void aFriendOfAPersonIsHelpedOnceInThreeSeconds() {
		final Caster priest = unit(COMPUTER, X, Y, 500);
		autocast(priest, OrderIds.slow);
		final Caster friend = unit(PERSON, X + 100, Y, 500);
		final Caster foe = unit(ENEMY, X + 200, Y, 500);
		assertTrue(isCastAfterHit(priest, friend, foe));
		step(38);
		assertFalse(isCastAfterHit(priest, friend, foe));
		step(120);
		assertTrue(isCastAfterHit(priest, friend, foe));
	}

	@Test
	void aComputersOwnUnitIsHelpedEveryHalfSecond() {
		final Caster priest = unit(COMPUTER, X, Y, 500);
		autocast(priest, OrderIds.slow);
		final Caster friend = unit(COMPUTER, X + 100, Y, 500);
		final Caster foe = unit(ENEMY, X + 200, Y, 500);
		assertTrue(isCastAfterHit(priest, friend, foe));
		step(19);
		assertTrue(isCastAfterHit(priest, friend, foe));
	}

	@Test
	void theCallOfAPersonsUnitDoesNotReachAsFar() {
		final Caster mage = unit(COMPUTER, X, Y, 500);
		spell(mage, OrderIds.banish);
		final Caster foe = unit(ENEMY, X + 400, Y, 835);
		assertFalse(isCastAfterHit(mage, unit(PERSON, X + 750, Y, 500), foe));
		assertTrue(isCastAfterHit(mage, unit(COMPUTER, X + 750, Y, 500), foe));
	}

	@Test
	void theSpellOnTheAttackerWaitsWhileTheCasterProtectsHimself() {
		final Caster paladin = hero(COMPUTER, X, Y, 650);
		spell(paladin, OrderIds.divineshield);
		paladin.instantOrder = OrderIds.divineshield;
		spell(paladin, OrderIds.holybolt, "DataA", 200);
		final Caster foe = hero(ENEMY, X + 100, Y, 700);
		hit(paladin, foe);
		step(1);
		assertEquals(Arrays.asList(order(paladin, OrderIds.divineshield, null), order(paladin, OrderIds.holybolt, foe)),
				this.orders);
	}

	@Test
	void thePauseAfterACustomSpellCountsFromItsEffect() {
		final Caster first = hero(COMPUTER, X, Y, 500);
		customSpell(first, OrderIds.banish, "AHbn");
		first.backswing = 15;
		final Caster second = hero(COMPUTER, X, Y + 1000, 500);
		customSpell(second, OrderIds.banish, "AHbn");
		hit(first, unit(ENEMY, X + 100, Y, 835));
		hit(second, unit(ENEMY, X + 100, Y + 1000, 835));
		final int start = this.game.getGameTurnTick() + 1;
		step(60);
		assertEquals(2, this.orders.size(), this.orders.toString());
		assertEquals(start + CAST_TICKS + 19, Integer.parseInt(this.orders.get(1).split(":")[0]));
	}

	@Test
	void theCooldownOfTheSpellACustomOneIsMadeFromDoesNotCount() {
		final Caster first = hero(COMPUTER, X, Y, 500);
		customSpell(first, OrderIds.banish, "AHbn");
		first.castTicks = 40;
		first.beginCooldown(this.game, War3ID.fromString("AHbn"), 60);
		final Caster second = hero(COMPUTER, X, Y + 1000, 500);
		customSpell(second, OrderIds.banish, "AHbn");
		hit(first, unit(ENEMY, X + 100, Y, 835));
		hit(second, unit(ENEMY, X + 100, Y + 1000, 835));
		step(40);
		assertEquals(1, this.orders.size(), "the first spell has not taken effect yet");
		step(30);
		assertEquals(2, this.orders.size());
	}

	// What each spell asks for.

	@Test
	void banishIsForUnitsWithMuchLife() {
		final Caster mage = hero(COMPUTER, X, Y, 500);
		spell(mage, OrderIds.banish);
		assertFalse(isCastAfterHit(mage, mage, unit(ENEMY, X + 100, Y, 420)));
		assertTrue(isCastAfterHit(mage, mage, unit(ENEMY, X + 100, Y, 835)));
	}

	@Test
	void stormBoltAnswersOnlyTheHitOnTheHeroHimself() {
		final Caster king = hero(COMPUTER, X, Y, 700);
		spell(king, OrderIds.thunderbolt, "DataA", 100);
		final Caster friend = unit(COMPUTER, X + 100, Y, 420);
		assertFalse(isCastAfterHit(king, king, unit(ENEMY, X + 100, Y, 420)));
		final Caster worn = unit(ENEMY, X + 100, Y, 240);
		assertFalse(isCastAfterHit(king, friend, worn));
		assertTrue(isCastAfterHit(king, king, worn));
	}

	@Test
	void divineShieldComesAtTheFirstHit() {
		final Caster paladin = hero(COMPUTER, X, Y, 650);
		spell(paladin, OrderIds.divineshield);
		assertTrue(isCastAfterHit(paladin, paladin, unit(ENEMY, X + 100, Y, 420)));
	}

	@Test
	void flameStrikesFollowEachOtherASecondApart() {
		final Caster[] mages = new Caster[4];
		final Caster[] foes = new Caster[4];
		for (int i = 0; i < 4; i++) {
			mages[i] = hero(COMPUTER, X, Y + (i * 1000), 500);
			spell(mages[i], OrderIds.flamestrike, "Area", 200);
			foes[i] = unit(ENEMY, X + 100, Y + (i * 1000), 420);
			unit(ENEMY, X + 150, Y + (i * 1000), 420);
		}
		for (int i = 0; i < 4; i++) {
			hit(mages[i], foes[i]);
		}
		final int start = this.game.getGameTurnTick();
		step(80);
		assertEquals(4, this.orders.size(), this.orders.toString());
		for (int i = 0; i < 4; i++) {
			assertEquals(start + 1 + (i * 20), Integer.parseInt(this.orders.get(i).split(":")[0]), 1 + (i * CAST_TICKS));
		}
	}

	@Test
	void bladestormCountsTheEnemiesWithinHisAttackRange() {
		final Caster blademaster = hero(COMPUTER, X, Y, 800);
		spell(blademaster, OrderIds.whirlwind, "Area", 200);
		final Caster foe = unit(ENEMY, X + 150, Y, 420);
		blademaster.attack(this.game, foe);
		assertFalse(isCastAfterHit(blademaster, blademaster, foe));
		unit(ENEMY, X, Y + 95, 420);
		assertTrue(isCastAfterHit(blademaster, blademaster, foe));
	}

	@Test
	void aWornBlademasterWhirlsOnlyAmongFour() {
		final Caster blademaster = hero(COMPUTER, X, Y, 400);
		spell(blademaster, OrderIds.whirlwind, "Area", 200);
		final Caster foe = unit(ENEMY, X + 80, Y, 420);
		blademaster.attack(this.game, foe);
		unit(ENEMY, X, Y + 80, 420);
		unit(ENEMY, X, Y - 80, 420);
		assertFalse(isCastAfterHit(blademaster, blademaster, foe));
		unit(ENEMY, X - 80, Y, 420);
		assertTrue(isCastAfterHit(blademaster, blademaster, foe));
	}

	@Test
	void mirrorImageGoesBeforeBladestorm() {
		final Caster blademaster = hero(COMPUTER, X, Y, 800);
		spell(blademaster, OrderIds.whirlwind, "Area", 200, "Cool", 100f);
		final Spell images = spell(blademaster, OrderIds.mirrorimage, "Cool", 3f);
		final Caster foe = unit(ENEMY, X + 80, Y, 420);
		blademaster.attack(this.game, foe);
		hit(blademaster, foe);
		step(1);
		assertFalse(this.orders.stream().anyMatch((order) -> order.contains(" " + OrderIds.whirlwind + " ")),
				this.orders.toString());
		blademaster.beginCooldown(this.game, images.getCooldownKey(), 3f);
		step(30);
		this.orders.clear();
		blademaster.casting = null;
		blademaster.attack(this.game, foe);
		hit(blademaster, foe);
		step(1);
		assertEquals(Collections.singletonList(order(blademaster, OrderIds.whirlwind, null)), this.orders);
	}

	@Test
	void polymorphIsKeptForUnitsWithMana() {
		final Caster sorceress = unit(COMPUTER, X, Y, 325);
		spell(sorceress, OrderIds.polymorph);
		final Caster caster = unit(ENEMY, X + 100, Y, 200);
		caster.setMana(99);
		assertFalse(isCastAfterHit(sorceress, sorceress, caster));
		caster.setMana(100);
		assertTrue(isCastAfterHit(sorceress, sorceress, caster));
		for (final float life : new float[] { 200, 420, 450, 451, 835, 3000 }) {
			final Caster manaless = unit(ENEMY, X + 100, Y, life);
			TestObjects.set(TestObjects.get(manaless, "stats"), "maximumMana", 0);
			manaless.setMana(0);
			step(30);
			assertEquals(life > 450, isCastAfterHit(sorceress, sorceress, manaless), "life " + life);
		}
	}

	@Test
	void feralSpiritLooksAroundTheVictimAndAnswersCreepsToo() {
		final Caster farSeer = hero(COMPUTER, X, Y, 650);
		spell(farSeer, OrderIds.spiritwolf, "UnitID", "osw1");
		final Caster friend = unit(COMPUTER, X + 700, Y, 420);
		final Caster foe = unit(CREEPS, X + 800, Y, 420);
		assertFalse(isCastAfterHit(farSeer, friend, foe));
		assertFalse(isCastAfterHit(farSeer, farSeer, foe));
		step(30);
		unit(CREEPS, X + 850, Y, 420);
		assertTrue(isCastAfterHit(farSeer, friend, foe));
	}

	@Test
	void ensnareLeavesAWeakUnitThatAttacks() {
		final Caster raider = unit(COMPUTER, X, Y, 610);
		spell(raider, OrderIds.ensnare);
		final Caster foe = unit(ENEMY, X + 100, Y, 200);
		foe.attack(this.game, raider);
		assertFalse(isCastAfterHit(raider, raider, foe));
		foe.idle();
		assertTrue(isCastAfterHit(raider, raider, foe));
		assertFalse(isCastAfterHit(raider, raider, unit(CREEPS, X + 100, Y, 200)));
	}

	@Test
	void ensnareHoldsAStrongUnitThatFightsAtCloseRange() {
		final Caster raider = unit(COMPUTER, X, Y, 610);
		spell(raider, OrderIds.ensnare);
		final Caster foe = unit(ENEMY, X + 100, Y, 701);
		foe.attack(this.game, raider);
		assertFalse(isCastAfterHit(raider, raider, unit(ENEMY, X + 100, Y, 700)));
		TestObjects.set(foe, "unitSpecificCurrentAttacks", new ArrayList<>(Collections.singletonList(attack(201))));
		assertFalse(isCastAfterHit(raider, raider, foe));
		TestObjects.set(foe, "unitSpecificCurrentAttacks", new ArrayList<>(Collections.singletonList(attack(200))));
		assertTrue(isCastAfterHit(raider, raider, foe));
	}

	@Test
	void carrionSwarmLooksOnlyForDisabledUnitsThatCouldFight() {
		final Caster dreadlord = hero(COMPUTER, X, Y, 700);
		spell(dreadlord, OrderIds.carrionswarm, "Area", 300);
		final Caster foe = unit(ENEMY, X + 100, Y, 420);
		unit(ENEMY, X + 150, Y, 420);
		final Caster third = unit(ENEMY, X + 200, Y, 420);
		third.types.add(CUnitTypeJass.STUNNED);
		assertFalse(isCastAfterHit(dreadlord, dreadlord, foe));
		third.types.clear();
		assertTrue(isCastAfterHit(dreadlord, dreadlord, foe));
	}

	@Test
	void aDrainAlsoTakesTheLastManaAndAnswersCreeps() {
		final Caster ranger = hero(COMPUTER, X, Y, 500);
		spell(ranger, OrderIds.drain, "DataB", 10, "Dur", 8, "HeroDur", 8);
		final Caster foe = unit(CREEPS, X + 100, Y, 420);
		foe.setMana(39);
		assertFalse(isCastAfterHit(ranger, ranger, foe));
		foe.setMana(40);
		assertTrue(isCastAfterHit(ranger, ranger, foe));
	}

	@Test
	void acidBombAndSoulBurnAnswerOnlyAHeroWhoHitsTheCaster() {
		for (final int orderId : new int[] { OrderIds.acidbomb, OrderIds.soulburn }) {
			final Caster caster = hero(COMPUTER, X, Y, 500);
			spell(caster, orderId, "Area", 200);
			final Caster friend = unit(COMPUTER, X + 100, Y, 420);
			assertFalse(isCastAfterHit(caster, caster, unit(ENEMY, X + 100, Y, 420)));
			final Caster foe = hero(ENEMY, X + 100, Y, 700);
			assertFalse(isCastAfterHit(caster, friend, foe));
			assertTrue(isCastAfterHit(caster, caster, foe));
			step(60);
		}
	}

	@Test
	void theSpellsAgainstACrowdCountTheEnemiesAroundTheAttacker() {
		crowd(OrderIds.clusterrockets, 3, false);
		crowd(OrderIds.forkedlightning, 4, false);
		crowd(OrderIds.monsoon, 5, true);
		crowd(OrderIds.stampede, 5, true);
	}

	private void crowd(final int orderId, final int wanted, final boolean countsFlyers) {
		final float y = Y + (this.nextHandleId * 100);
		final Caster caster = hero(COMPUTER, X, y, 500);
		spell(caster, orderId, "Area", 200);
		final Caster friend = unit(COMPUTER, X - 100, y, 420);
		final Caster foe = unit(ENEMY, X + 400, y, 420);
		Caster last = null;
		for (int i = 1; i < wanted; i++) {
			assertFalse(isCastAfterHit(caster, caster, foe), orderId + " at " + i);
			last = unit(ENEMY, X + 400, y + (i * 20), 420);
		}
		last.types.add(CUnitTypeJass.FLYING);
		assertEquals(countsFlyers, isCastAfterHit(caster, caster, foe), orderId + " with a flyer");
		step(60);
		last.types.clear();
		TestObjects.set(last, "structure", true);
		assertFalse(isCastAfterHit(caster, caster, foe), orderId + " with a structure");
		TestObjects.set(last, "structure", false);
		assertFalse(isCastAfterHit(caster, friend, foe), orderId + " for a friend");
		assertTrue(isCastAfterHit(caster, caster, foe), orderId + " at " + wanted);
		step(60);
	}

	@Test
	void theDeadAreRaisedAgainstAnAttackerOnTheGround() {
		final Caster necromancer = unit(COMPUTER, X, Y, 305);
		spell(necromancer, OrderIds.raisedead);
		final Caster foe = unit(ENEMY, X + 100, Y, 420);
		foe.types.add(CUnitTypeJass.FLYING);
		assertFalse(isCastAfterHit(necromancer, necromancer, foe));
		foe.types.clear();
		assertTrue(isCastAfterHit(necromancer, necromancer, foe));
	}

	@Test
	void anInvulnerableFriendDoesNotKeepTheStompBack() {
		final Caster chieftain = hero(COMPUTER, X, Y, 900);
		spell(chieftain, OrderIds.stomp, "Area", 250);
		final Caster foe = unit(ENEMY, X + 100, Y, 420);
		unit(ENEMY, X, Y + 100, 420);
		unit(ENEMY, X, Y - 100, 420);
		unit(COMPUTER, X - 50, Y, 420);
		final Caster third = unit(COMPUTER, X - 100, Y, 420);
		assertFalse(isCastAfterHit(chieftain, chieftain, foe));
		third.invulnerable = true;
		assertTrue(isCastAfterHit(chieftain, chieftain, foe));
	}

	// Autocast spells.

	@Test
	void onePriestHealsAUnitWhileTheOthersLeaveItToHim() {
		final Caster[] priests = new Caster[4];
		for (int i = 0; i < priests.length; i++) {
			priests[i] = unit(COMPUTER, X, Y + (i * 50), 290);
			priests[i].castTicks = 30;
			autocast(priests[i], OrderIds.heal, "Cool", 10f);
		}
		final Caster friend = unit(COMPUTER, X + 50, Y, 420);
		friend.setLife(this.game, 200);
		final Caster foe = unit(ENEMY, X + 300, Y, 420);
		hit(friend, foe);
		step(1);
		assertEquals(1, this.orders.size(), this.orders.toString());
		step(12);
		hit(friend, foe);
		step(60);
		assertEquals(1, this.orders.size(), "the hit came while the first heal was on its way");
		hit(friend, foe);
		step(1);
		assertEquals(2, this.orders.size(), "that heal has taken effect");
	}

	@Test
	void theHealOfAnotherUnitDoesNotWaitForThePlayersPause() {
		final Caster first = unit(COMPUTER, X, Y, 290);
		autocast(first, OrderIds.heal, "Cool", 10f);
		final Caster second = unit(COMPUTER, X, Y + 1000, 290);
		autocast(second, OrderIds.heal, "Cool", 10f);
		final Caster friend = unit(COMPUTER, X + 50, Y, 420);
		friend.setLife(this.game, 200);
		final Caster other = unit(COMPUTER, X + 50, Y + 1000, 420);
		other.setLife(this.game, 200);
		hit(friend, unit(ENEMY, X + 300, Y, 420));
		hit(other, unit(ENEMY, X + 300, Y + 1000, 420));
		final int start = this.game.getGameTurnTick() + 1;
		step(60);
		assertEquals(2, this.orders.size(), this.orders.toString());
		assertEquals(start, Integer.parseInt(this.orders.get(1).split(":")[0]));
	}

	private final class Caster extends CUnit {
		private final EnumSet<CUnitTypeJass> types = EnumSet.noneOf(CUnitTypeJass.class);
		private int instantOrder;
		private boolean invulnerable;
		private Spell casting;
		private int castEnd;
		private int castTicks = CAST_TICKS;
		private int backswing;

		Caster(final int handleId, final int owner, final float x, final float y, final float life,
				final CUnitType type) {
			super(handleId, owner, x, y, life, War3ID.fromString("nshe"), 0f, 500f, (int) life, 0f, 500, 270, 522, 0,
					type);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target,
				final boolean autoOrder) {
			for (final Object ability : getAbilities()) {
				if ((ability instanceof Spell) && (((Spell) ability).orderId == orderId)
						&& (((Spell) ability).getCooldownRemaining(simulation, this) <= 0)) {
					ComputerCastingRulesTest.this.orders
							.add(ComputerCastingRulesTest.this.order(this, orderId, (CUnit) target));
					this.casting = (Spell) ability;
					if (orderId != this.instantOrder) {
						this.castEnd = simulation.getGameTurnTick() + this.castTicks;
						this.orders.currentBehavior = (CBehavior) Proxy.newProxyInstance(getClass().getClassLoader(),
								new Class<?>[] { CBehavior.class }, (proxy, method, args) -> method.getName()
										.equals("getBehaviorCategory") ? CBehaviorCategory.SPELL : null);
					}
					return true;
				}
			}
			return false;
		}

		private void finishCast() {
			final CSimulation simulation = ComputerCastingRulesTest.this.game;
			if ((this.casting != null) && (simulation.getGameTurnTick() == this.castEnd)) {
				beginCooldown(simulation, this.casting.getCooldownKey(), this.casting.getCooldown());
			}
			if ((this.casting != null) && (simulation.getGameTurnTick() == (this.castEnd + this.backswing))) {
				this.casting = null;
				idle();
			}
		}

		private void idle() {
			this.orders.currentBehavior = null;
		}

		private void attack(final CSimulation simulation, final CUnit target) {
			final CBehaviorAttack attack = TestObjects.allocate(CBehaviorAttack.class);
			TestObjects.set(attack, "target", target);
			this.orders.currentBehavior = attack;
		}

		@Override
		public int getCurrentOrderId() {
			return this.casting == null ? 0 : this.casting.orderId;
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return true;
		}

		@Override
		public boolean isInvulnerable() {
			return this.invulnerable;
		}

		@Override
		public boolean isUnitType(final CUnitTypeJass type) {
			return this.types.contains(type);
		}
	}

	private static class Spell extends CAbilityTargetSpellBase {
		final int orderId;
		boolean legal = true;
		War3ID code;

		Spell(final int handleId, final int orderId) {
			super(handleId, War3ID.fromString("X" + (100 + handleId)));
			this.orderId = orderId;
		}

		@Override
		public War3ID getCode() {
			return this.code == null ? getAlias() : this.code;
		}

		@Override
		public int getBaseOrderId() {
			return this.orderId;
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			return true;
		}

		@Override
		public float getUIAreaOfEffect() {
			return Float.NaN;
		}

		@Override
		protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
				final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
			if (this.legal) {
				receiver.targetOk(target);
			}
		}
	}

	private static final class AutoSpell extends Spell implements CAutocastAbility {
		private boolean on = true;

		AutoSpell(final int handleId, final int orderId) {
			super(handleId, orderId);
		}

		@Override
		public AutocastType getAutocastType() {
			return AutocastType.NEARESTVALID;
		}

		@Override
		public boolean isAutoCastOn() {
			return this.on;
		}

		@Override
		public void setAutoCastOn(final CSimulation simulation, final CUnit caster, final boolean autoCastOn,
				final boolean notify) {
			this.on = autoCastOn;
		}

		@Override
		public void checkCanAutoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
			// a healer helps his friends, a slowing spell is for the others
			if (this.legal && (((CUnit) target).isUnitAlly(game.getPlayer(playerIndex)) == (orderId == OrderIds.heal))) {
				receiver.targetOk(target);
			}
		}

		@Override
		public void checkCanAutoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final AbilityPointTarget target,
				final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		}

		@Override
		public void checkCanAutoTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final AbilityTargetCheckReceiver<Void> receiver) {
		}
	}
}
