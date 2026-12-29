package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.malganis.CBuffDarkConversion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CBuffDisease;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldValues;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Each passive that raises one number of its unit, on a caster of 50 damage spells or on whom he hits. */
class UnitBonusTest extends SpellCastWorld {
	private static final String ANYBODY = "ground,air,structure,enemies,friend,self,neutral,organic";
	private static final float ATTACK = 100;

	/** Counts what is drawn, so that a test sees whether a chance was rolled at all. */
	private static final class CountingRandom extends Random {
		private int drawn;

		CountingRandom() {
			super(1);
		}

		@Override
		protected int next(final int bits) {
			this.drawn++;
			return super.next(bits);
		}
	}

	private final List<String> seen = new ArrayList<>();
	private CountingRandom random;
	/** The kinds of abilities are kept from test to test, so each has an id of its own. */
	private static int nextId = 6000;

	@BeforeEach
	void begin() throws Exception {
		setUp();
		this.random = new CountingRandom();
		TestObjects.set(this.game, "seededRandom", this.random);
		row("Zfng", "code", "ANfd", "DataA1", "0", "DataB1", "1", "DataC1", "50", "Rng1", "900", "Cost1", "75", "Cool1",
				"10", "targs1", ANYBODY);
		row("Zclp", "code", "AHtc", "DataA1", "50", "DataC1", "0.5", "DataD1", "0.5", "Area1", "300", "Dur1", "5",
				"HeroDur1", "5", "Cost1", "75", "Cool1", "10", "targs1", ANYBODY, "BuffID1", "BHtc");
		row("Zblt", "code", "AHtb", "DataA1", "50", "Dur1", "5", "HeroDur1", "5", "Rng1", "900", "Missilespeed", "3000",
				"MissileHoming", "1", "targs1", ANYBODY, "BuffID1", "BPSE");
	}

	@Override
	Object draw(final Object proxy, final Method method, final Object[] args) {
		if (method.getName().equals("spawnTemporarySpellEffectOnUnit") || method.getName().equals("spawnTextTag")) {
			this.seen.add(method.getName() + " " + (args[0] == this.caster ? "caster" : "other") + " " + args[1] + " "
					+ args[2]);
		}
		return super.draw(proxy, method, args);
	}

	private CAbility give(final CUnit unit, final String code, final String... data) {
		final String id = String.format("Y%03d", nextId % 1000);
		final List<String> fields = new ArrayList<>(List.of("code", code, "targs1", ANYBODY, "BuffID1", "B000"));
		for (int i = 0; i < data.length; i++) {
			fields.add("Data" + (char) ('A' + i) + "1");
			fields.add(data[i]);
		}
		row(id, fields.toArray(new String[0]));
		final CAbility ability = abilities().createAbility(War3ID.fromString(id), nextId++);
		unit.add(this.game, ability);
		return ability;
	}

	/** The life the enemy loses by the spell, which has a cast point of two steps. */
	private float cast(final String spell) throws Exception {
		if (this.ability == null) {
			learn(spell, false);
		}
		final float before = this.enemy.getLife();
		this.caster.order(this.game, OrderIds.stop, null);
		order(spell.equals("Zclp") ? null : this.enemy);
		steps(8);
		return before - this.enemy.getLife();
	}

	private float attack(final CUnit attacker, final CUnit target) {
		final float before = target.getLife();
		attacker.getCurrentAttacks().get(0).initialSettings();
		attacker.getCurrentAttacks().get(0).launch(this.game, attacker, target, ATTACK, CUnitAttackListener.DO_NOTHING);
		return before - target.getLife();
	}

	private float plainAttack() {
		return attack(this.friend, this.enemy);
	}

	@Test
	void spellDamageIsRaisedByPointsAndSharesOfAllSources() throws Exception {
		assertEquals(50, cast("Zfng"), 0.01);
		give(this.caster, "AIap", "20", "1");
		final CAbility share = give(this.caster, "AIap", "0.5", "0");
		give(this.caster, "AIap", "0.1", "0");
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		assertEquals((50 * 1.6f) + 20, cast("Zfng"), 0.01);
		this.caster.remove(this.game, share);
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		assertEquals((50 * 1.1f) + 20, cast("Zfng"), 0.01);
		assertEquals(0, this.random.drawn);
	}

	@Test
	void theSpellsOfTheBehaviourFilesAreRaisedToo() throws Exception {
		give(this.caster, "AIap", "1", "0");
		this.caster.setPoint(1900, 2500, this.game.getWorldCollision(), this.game.getRegionManager());
		assertEquals(100, cast("Zclp"), 0.01);
	}

	@Test
	void attacksAndScriptsAndReturnedDamageAreNotSpells() {
		final float plain = plainAttack();
		give(this.caster, "AIap", "20", "1");
		give(this.caster, "AIap", "1", "0");
		give(this.caster, "AIsc", "100", "0");
		give(this.caster, "AIsv", "1");
		this.caster.setLife(this.game, 80000);
		assertEquals(plain, attack(this.caster, this.enemy), 0.01);
		final float before = this.enemy.getLife();
		this.enemy.damage(this.game, this.caster, new CGenericDamageFlags(false, true), CAttackType.SPELLS,
				CDamageType.MAGIC, null, 50);
		assertEquals(50, before - this.enemy.getLife(), 0.01);
		give(this.caster, "AUss", "0.15", "1", "0");
		final float attacker = this.enemy.getLife();
		attack(this.enemy, this.caster);
		assertEquals(ATTACK * 0.15f, attacker - this.enemy.getLife(), 0.01);
	}

	private float cooldownOf(final String spell) {
		return this.caster.getCooldownLengthDisplayTicks(this.game, this.ability, War3ID.fromString(spell))
				* WarsmashConstants.SIMULATION_STEP_TIME;
	}

	@Test
	void cooldownsAreShorterByTheSumOfTheSharesAndNeverGone() throws Exception {
		give(this.caster, "AIcr", "0.2");
		give(this.caster, "AIcr", "0.1");
		cast("Zfng");
		assertEquals(7, cooldownOf("Zfng"), 0.06);
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		give(this.caster, "AIcr", "2");
		cast("Zfng");
		assertEquals(10 * (1 - CUnitBonuses.MAX_COOLDOWN_SHARE), cooldownOf("Zfng"), 0.06);
	}

	@Test
	void theCooldownsOfTheBehaviourFilesAreShorterToo() throws Exception {
		give(this.caster, "AIcr", "0.4");
		cast("Zclp");
		assertEquals(6, cooldownOf("Zclp"), 0.06);
	}

	@Test
	void manaCostsAreLowerByPointsAndSharesAndTheLessIsEnough() throws Exception {
		final CAbility points = give(this.caster, "AIme", "10", "1");
		give(this.caster, "AIme", "0.2", "0");
		this.caster.setMana(51);
		assertEquals(50, cast("Zfng"), 0.01);
		assertEquals(1, this.caster.getMana(), 0.01);
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		this.caster.remove(this.game, points);
		this.caster.setMana(60);
		assertEquals(50, cast("Zfng"), 0.01);
		assertEquals(0, this.caster.getMana(), 0.01);
		give(this.caster, "AIme", "1000", "1");
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		assertEquals(50, cast("Zfng"), 0.01);
		assertEquals(0, this.caster.getMana(), 0.01);
	}

	private boolean isCastByItself(final String code, final String area) throws Exception {
		setUp();
		final String id = String.format("Y%03d", nextId++ % 1000);
		row(id, "code", code, "DataA1", "1", "DataB1", "5", "DataC1", "0", "DataD1", "0", "Rng1", "900", "Area1", area, "Dur1",
				"5", "HeroDur1", "5", "Cost1", "75", "Cool1", "10", "targs1", code.equals("ACad") ? ANYBODY + ",dead" : ANYBODY, "BuffID1", "B000", "EfctID1",
				"X000");
		give(this.caster, "Advc", "0", "5");
		learn(id, true);
		this.units.add(soldier(ENEMY, 1800, 2540));
		give(this.caster, "AIme", "0.2", "0");
		this.caster.setMana(59);
		assertFalse(isCreepCast(), code + " with too little mana");
		this.caster.setMana(61);
		return isCreepCast();
	}

	private boolean isCreepCast() {
		if (this.ability instanceof CCreepCastAbility) {
			return ((CCreepCastAbility) this.ability).tryCreepCast(this.game, this.caster, this.enemy, true);
		}
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<>();
		((CAutocastAbility) this.ability).checkCanAutoTarget(this.game, this.caster, OWN, OrderIds.web, this.enemy, receiver);
		return receiver.isTargetable();
	}

	@Test
	void aCreepCastsByItselfForTheLowerPriceToo() throws Exception {
		assertTrue(isCastByItself("ANrf", "100"), "Rain of Fire");
		assertTrue(isCastByItself("ACdv", "100"), "Devour");
		assertTrue(isCastByItself("ACad", "900"), "Animate Dead");
		assertTrue(isCastByItself("Aweb", "100"), "Web");
	}

	@Test
	void immolationIsTurnedOnForTheLowerPriceAndTheManaItNeedsBeside() throws Exception {
		row("Zimm", "code", "AEim", "DataA1", "10", "DataB1", "7", "DataC1", "10", "Area1", "160", "Dur1", "1", "Cost1",
				"75", "targs1", ANYBODY, "BuffID1", "BEim");
		learn("Zimm", false);
		give(this.caster, "AIme", "0.2", "0");
		this.caster.setMana(69);
		assertFalse(isUsable(OrderIds.immolation));
		this.caster.setMana(70);
		assertTrue(isUsable(OrderIds.immolation));
	}

	private boolean isUsable(final int orderId) {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		this.ability.checkCanUse(this.game, this.caster, OWN, orderId, false, receiver);
		return receiver.isOk();
	}

	private static CBuff buff(final CUnit unit, final String id) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuff) && ability.getAlias().equals(War3ID.fromString(id))) {
				return (CBuff) ability;
			}
		}
		return null;
	}

	@Test
	void badBuffsAreShorter() throws Exception {
		give(this.enemy, "AIlv", "0.3");
		give(this.enemy, "AIlv", "0.1");
		this.enemy.add(this.game, new CBuffStun(9000, War3ID.fromString("BPSE"), 5));
		final CBuff stun = buff(this.enemy, "BPSE");
		assertEquals(3, stun.getDurationMax(), 0.001);
		assertEquals(3, stun.getDurationRemaining(this.game, this.enemy), 0.001);
		this.friend.add(this.game, new CBuffStun(9001, War3ID.fromString("BPSE"), 5));
		steps(65);
		assertNull(buff(this.enemy, "BPSE"));
		assertTrue(buff(this.friend, "BPSE") != null);
	}

	@Test
	void aDiseaseAndADarkConversionEndEarlierToo() throws Exception {
		give(this.enemy, "AIlv", "0.4");
		this.enemy.add(this.game, new CBuffDisease(9000, War3ID.fromString("Bapl"), 5, this.caster, 1));
		final CBuffDarkConversion conversion = new CBuffDarkConversion(9001, War3ID.fromString("BNdc"), 5, this.caster, TYPE);
		this.enemy.add(this.game, conversion);
		assertEquals(3, buff(this.enemy, "Bapl").getDurationRemaining(this.game, this.enemy), 0.001);
		assertEquals(this.game.getGameTurnTick() + 60, TestObjects.get(conversion, "convertTick"));
	}

	@Test
	void theBuffsOfTheBehaviourFilesAreShorterWhenBadAndOnlyThen() throws Exception {
		row("Zcrs", "code", "Acrs", "DataA1", "0.3", "Dur1", "5", "HeroDur1", "5", "Rng1", "900", "targs1", ANYBODY,
				"BuffID1", "Bcrs");
		row("Zblo", "code", "Ablo", "DataA1", "0.3", "DataB1", "0.2", "Dur1", "5", "HeroDur1", "5", "Rng1", "900",
				"targs1", ANYBODY, "BuffID1", "Bblo");
		for (final CUnit unit : new CUnit[] { this.enemy, this.friend }) {
			give(unit, "AIlv", "0.4");
		}
		cast("Zcrs");
		assertEquals(3, buff(this.enemy, "Bcrs").getDurationMax(), 0.001);
		learn("Zblo", false);
		order(this.friend);
		steps(8);
		assertEquals(5, buff(this.friend, "Bblo").getDurationMax(), 0.001);
	}

	@Test
	void aSpellIsCritical() throws Exception {
		give(this.caster, "AIsc", "60", "0");
		give(this.caster, "AIsc", "40", "30");
		assertEquals(50 * 2.3f, cast("Zfng"), 0.01);
		assertTrue(this.seen.toString().contains("spawnTextTag caster CRITICAL_STRIKE 115"), this.seen.toString());
	}

	@Test
	void anAttackIsCriticalOnceAndNeverWithoutTheChance() {
		final float plain = plainAttack();
		give(this.caster, "AIxr", "100", "50");
		assertEquals(plain * 2.5f, attack(this.caster, this.enemy), 0.01);
		give(this.friend, "AIxr", "0", "50");
		final int drawn = this.random.drawn;
		assertEquals(plain, plainAttack(), 0.01);
		assertEquals(drawn, this.random.drawn);
	}

	@Test
	void aChanceOfHalfIsHalf() {
		final float plain = plainAttack();
		give(this.caster, "AIxr", "50", "0");
		int critical = 0;
		for (int i = 0; i < 400; i++) {
			critical += attack(this.caster, this.enemy) > (plain * 1.5f) ? 1 : 0;
		}
		assertEquals(200, critical, 40);
	}

	@Test
	void lessSpellDamageIsTakenAlsoAfterAScriptSetIt() throws Exception {
		final CAbility ability = give(this.enemy, "AIss", "0.2");
		give(this.enemy, "AIss", "0.1");
		assertEquals(35, cast("Zfng"), 0.01);
		assertEquals(plainAttack(), attack(this.caster, this.enemy), 0.01);
		((AbstractCAbility) ability).setScriptField("DataA1#0", "0.5");
		ScriptFieldValues.refill(this.game, (AbstractCAbility) ability);
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		assertEquals(20, cast("Zfng"), 0.01);
		give(this.enemy, "AIss", "3");
		this.caster.beginCooldown(this.game, War3ID.fromString("Zfng"), 0);
		assertEquals(0, cast("Zfng"), 0.01);
	}

	@Test
	void theCasterIsHealedByAShareOfItsSpellDamage() throws Exception {
		give(this.caster, "AIsv", "0.2");
		give(this.caster, "AIsv", "0.1");
		give(this.enemy, "AIss", "0.5");
		cast("Zfng");
		assertEquals(90000 + (25 * 0.3f), this.caster.getLife(), 0.02);
	}

	@Test
	void theLifeStolenByAttacksAddsUpAndIsShown() {
		final CAbility first = give(this.caster, "AIvx", "0.2");
		give(this.caster, "AIvx", "0.1");
		this.seen.clear();
		final float dealt = attack(this.caster, this.enemy);
		assertEquals(90000 + (dealt * 0.3f), this.caster.getLife(), 0.02);
		assertEquals(List.of("spawnTemporarySpellEffectOnUnit caster " + first.getAlias() + " TARGET"), this.seen);
	}

	@Test
	void evasionAddsUp() {
		give(this.enemy, "AHes", "0.6");
		give(this.enemy, "AHes", "0.4");
		assertEquals(0, plainAttack());
		give(this.caster, "AHes", "0.25");
		give(this.caster, "AHes", "0.25");
		int missed = 0;
		for (int i = 0; i < 400; i++) {
			missed += attack(this.enemy, this.caster) == 0 ? 1 : 0;
		}
		assertEquals(200, missed, 40);
	}

	@Test
	void healingIsMultipliedByWhatAScriptSets() {
		final CAbility ability = give(this.caster, "Ahem", "1.3");
		this.caster.heal(this.game, 100);
		assertEquals(90130, this.caster.getLife(), 0.02);
		((AbstractCAbility) ability).setScriptField("DataA1#0", "0.5");
		ScriptFieldValues.refill(this.game, (AbstractCAbility) ability);
		this.caster.heal(this.game, 100);
		assertEquals(90180, this.caster.getLife(), 0.02);
		this.caster.remove(this.game, ability);
		this.caster.heal(this.game, 100);
		assertEquals(90280, this.caster.getLife(), 0.02);
	}

	@Test
	void theOtherHardenedSkinIsAsTheFirst() {
		give(this.enemy, "Assk", "100", "3", "12", "1", "1");
		final float first = plainAttack();
		this.enemy = this.friend;
		give(this.friend, "AHss", "100", "3", "12", "1", "1");
		assertEquals(first, attack(this.caster, this.friend), 0.01);
		assertTrue(first < attack(this.caster, this.caster));
	}

	@Test
	void theOtherCarapaceReturnsDamageOfAttacksInTheHand() {
		give(this.caster, "AUss", "0.15", "1", "0");
		final float before = this.enemy.getLife();
		final float dealt = attack(this.enemy, this.caster);
		assertEquals(ATTACK * 0.15f, before - this.enemy.getLife(), 0.01);
		assertEquals(attack(this.enemy, this.friend), dealt, 0.01);
	}

	@Test
	void aUnitIsAsBeforeWhenTheLastBonusIsGone() {
		final CAbility one = give(this.caster, "AIap", "20", "1");
		final CAbility other = give(this.caster, "AIxr", "100", "0");
		this.caster.remove(this.game, one);
		assertEquals(0, CUnitBonuses.get(this.caster, CUnitBonus.SPELL_DAMAGE));
		assertEquals(100, CUnitBonuses.get(this.caster, CUnitBonus.ATTACK_CRITICAL_CHANCE));
		this.caster.remove(this.game, other);
		assertNull(this.caster.bonusSources);
		assertFalse(CUnitBonuses.evades(this.game, this.caster));
		assertEquals(0, this.random.drawn);
	}
}
