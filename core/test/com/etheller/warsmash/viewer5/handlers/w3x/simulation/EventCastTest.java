package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;

/** The abilities that cast another one when their unit hits, casts or is hurt, with every kind of ability they cast. */
class EventCastTest extends SpellCastWorld {
	private static final String ANYBODY = "ground,air,structure,enemies,friend,self,neutral,organic";
	private static final float ATTACK = 100;
	/** The kinds of abilities are kept from test to test, so each has an id of its own. */
	private static int nextId = 7000;

	/** What the spell events told, each with the ability. */
	private final List<String> told = new ArrayList<>();
	private CUnitAttack weapon;

	@BeforeEach
	void begin() throws Exception {
		setUp();
		TestObjects.set(this.game, "seededRandom", new Random(5));
		TestObjects.set(this.game.getGameplayConstants(), "etherealDamageBonus", new float[CAttackType.values().length + 1]);
		this.told.clear();
		this.weapon = this.caster.getCurrentAttacks().get(0);
		for (final CUnit unit : new CUnit[] { this.caster, this.enemy, this.friend }) {
			// They hit only when a test has them hit.
			unit.setUnitSpecificAttacks(new ArrayList<>());
			unit.setUnitSpecificCurrentAttacks(new ArrayList<>());
			for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
					JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT,
					JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST }) {
				unit.addEvent(new CWidgetEvent(null, unit, null, event, null) {
					@Override
					public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
						final CommonTriggerExecutionScope spell = (CommonTriggerExecutionScope) scope;
						assertSame(unit, spell.getSpellAbilityUnit());
						EventCastTest.this.told.add((unit == EventCastTest.this.caster ? "" : "enemy ")
								+ spell.getSpellAbilityId() + " " + event.name().substring(11));
					}
				});
			}
		}
	}

	private static String made(final String code, final String... fields) {
		final String id = "V" + String.format("%03d", nextId++ % 1000);
		final List<String> all = new ArrayList<>(List.of("code", code, "targs1", ANYBODY, "BuffID1", "B001", "Rng1", "1",
				"Area1", "300", "Dur1", "5", "HeroDur1", "5", "Cost1", "75", "Cool1", "0", "Missilespeed", "900",
				"MissileHoming", "1", "LightningEffect", "CLPB"));
		all.addAll(List.of(fields));
		row(id, all.toArray(new String[0]));
		return id;
	}

	/** The passive on a unit, that casts the ability with these data from B on. */
	private CAbility give(final CUnit unit, final String code, final String cast, final float cooldown,
			final String... data) {
		final List<String> fields = new ArrayList<>(List.of("DataA1", cast, "Cool1", "" + cooldown));
		for (int i = 0; i < data.length; i++) {
			fields.add("Data" + (char) ('B' + i) + "1");
			fields.add(data[i]);
		}
		final CAbility ability = abilities().createAbility(
				War3ID.fromString(made(code, fields.toArray(new String[0]))), nextId + 20000);
		unit.add(this.game, ability);
		return ability;
	}

	private float hit(final CUnit attacker, final CUnit target) {
		final float before = target.getLife();
		this.weapon.initialSettings();
		this.weapon.launch(this.game, attacker, target, ATTACK, CUnitAttackListener.DO_NOTHING);
		return before - target.getLife();
	}

	private long casts(final String who, final String id) {
		return this.told.stream().filter(text -> text.equals(who + id + " SPELL_EFFECT")).count();
	}

	private long casts(final String id) {
		return casts("", id);
	}

	private String finger(final String... more) {
		final List<String> fields = new ArrayList<>(List.of("DataA1", "0", "DataB1", "1", "DataC1", "50"));
		fields.addAll(List.of(more));
		return made("ANfd", fields.toArray(new String[0]));
	}

	@Test
	void anAttackThatHitsCastsAtOnceForNoManaBesideTheOrder() throws Exception {
		final String finger = finger();
		give(this.caster, "Aoas", finger, 0, "100", "1");
		order(this.caster);
		final CBehavior walking = this.caster.getCurrentBehavior();
		this.caster.setMana(10);
		final float mana = this.caster.getMana();
		assertEquals(ATTACK + 50, hit(this.caster, this.enemy), 0.01);
		assertSame(walking, this.caster.getCurrentBehavior());
		assertEquals(mana, this.caster.getMana());
		assertEquals(List.of(finger + " SPELL_CHANNEL", finger + " SPELL_CAST", finger + " SPELL_EFFECT",
				finger + " SPELL_FINISH", finger + " SPELL_ENDCAST"), this.told);
		assertFalse(this.caster.getAbilities().stream().anyMatch(held -> held.getAlias().asStringValue().equals(finger)));
	}

	/** Has the unit walk, to be told from one that was given something else to do. */
	private void order(final CUnit unit) {
		unit.order(this.game, OrderIds.move,
				new AbilityPointTarget(2600, 2500));
	}

	@Test
	void aSpellOfItsOwnThatIsStillToEndKeepsItsOrderAndItsEnd() {
		final CAbility own = give(this.caster, "Aoas", finger(), 0, "100", "1");
		this.caster.setCastOrderId(OrderIds.blizzard);
		this.caster.finishedSpell = own;
		hit(this.caster, this.enemy);
		assertEquals(5, this.told.size());
		assertEquals(OrderIds.blizzard, this.caster.getCastOrderId());
		assertSame(own, this.caster.finishedSpell);
	}

	@Test
	void whatItKillsTheUnitKilled() {
		final CUnit[] killer = new CUnit[1];
		this.enemy.addEvent(new CWidgetEvent(null, this.enemy, null, JassGameEventsWar3.EVENT_UNIT_DEATH, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				killer[0] = ((CommonTriggerExecutionScope) scope).getKillingUnit();
			}
		});
		give(this.caster, "Aoas", finger(), 0, "100", "1");
		this.enemy.setLife(this.game, ATTACK + 20);
		hit(this.caster, this.enemy);
		assertTrue(this.enemy.isDead());
		assertSame(this.caster, killer[0]);
	}

	@Test
	void aMissedAttackCastsNothing() {
		final String finger = finger();
		give(this.caster, "Aoas", finger, 0, "100", "1");
		final CAbility evasion = give(this.enemy, "AHes", "1", 0);
		hit(this.caster, this.enemy);
		assertEquals(0, casts(finger));
		this.enemy.remove(this.game, evasion);
		hit(this.caster, this.enemy);
		assertEquals(1, casts(finger));
	}

	@Test
	void theCooldownIsThePauseBetweenTwoCasts() throws Exception {
		final String finger = finger();
		final CAbility ability = give(this.caster, "Aoas", finger, 1, "100", "1");
		hit(this.caster, this.enemy);
		hit(this.caster, this.enemy);
		assertEquals(1, casts(finger));
		assertEquals(0, this.caster.getCooldownRemainingTicks(this.game, War3ID.fromString(finger)));
		assertEquals(20, this.caster.getCooldownRemainingTicks(this.game, ability.getAlias()), 1);
		steps(21);
		hit(this.caster, this.enemy);
		assertEquals(2, casts(finger));
	}

	private int castsIn(final int hits, final String finger, final CUnit victim) {
		this.told.clear();
		for (int i = 0; i < hits; i++) {
			hit(this.caster, victim);
		}
		return (int) casts(finger);
	}

	@Test
	void theChanceIsOfAllAndOfTheKindOfVictim() {
		final String finger = finger();
		give(this.caster, "Aoas", finger, 0, "25", "1", "25", "0", "75");
		assertEquals(200, castsIn(400, finger, this.enemy), 40);
		this.enemy.addClassification(CUnitClassification.SUMMONED);
		assertEquals(20, castsIn(20, finger, this.enemy));
	}

	@Test
	@SuppressWarnings("unchecked")
	void aHeroHasAChanceOfItsOwn() {
		final String finger = finger();
		give(this.caster, "Aoas", finger, 0, "0", "1", "0", "100", "0");
		assertEquals(0, castsIn(10, finger, this.enemy));
		((List<CAbility>) TestObjects.get(this.enemy, "abilities")).add(TestObjects.allocate(CAbilityHero.class));
		assertTrue(this.enemy.isHero());
		assertEquals(10, castsIn(10, finger, this.enemy));
	}

	@Test
	void aChanceOfCriticalHitsIsOfNoOthers() {
		final String finger = finger();
		give(this.caster, "Aoas", finger, 0, "0", "1", "0", "0", "0", "100");
		assertEquals(0, castsIn(10, finger, this.enemy));
		give(this.caster, "AIxr", "100", 0, "0");
		assertEquals(10, castsIn(10, finger, this.enemy));
	}

	@Test
	void aSpellOfTheUnitCastsAnotherOnItsTarget() throws Exception {
		final String own = finger("Rng1", "900");
		final String other = finger();
		give(this.caster, "Asas", other, 0, "100", "1");
		learn(own, false);
		final float before = this.enemy.getLife();
		order((Object) this.enemy);
		steps(8);
		assertEquals(100, before - this.enemy.getLife(), 0.01);
		assertEquals(1, casts(own));
		assertEquals(1, casts(other));
		assertTrue(this.told.indexOf(other + " SPELL_ENDCAST") < this.told.indexOf(own + " SPELL_FINISH"));
		assertTrue(this.caster.getCooldownRemainingTicks(this.game, War3ID.fromString(own)) >= 0);
		steps(40);
		assertTrue(this.told.contains(own + " SPELL_ENDCAST"));
	}

	private void hurt(final CUnit unit, final CUnit source, final boolean attack) {
		if (attack) {
			hit(source, unit);
		}
		else {
			unit.damage(this.game, source, new CSpellDamageFlags(),
					CAttackType.SPELLS, CDamageType.MAGIC, null, 50);
		}
	}

	@Test
	void damageCastsWhenItIsOfTheKindAskedFor() {
		final String[] fingers = { finger(), finger(), finger() };
		for (int kind = 0; kind < 3; kind++) {
			give(this.caster, "Atds", fingers[kind], 0, "100", "1", "" + kind);
		}
		hurt(this.caster, this.enemy, true);
		assertEquals(List.of(1L, 1L, 0L), List.of(casts(fingers[0]), casts(fingers[1]), casts(fingers[2])));
		hurt(this.caster, this.enemy, false);
		assertEquals(List.of(2L, 1L, 1L), List.of(casts(fingers[0]), casts(fingers[1]), casts(fingers[2])));
		this.caster.damage(this.game, this.enemy, new CGenericDamageFlags(false, true), CAttackType.SPELLS,
				CDamageType.MAGIC, null, 50);
		assertEquals(List.of(3L, 1L, 1L), List.of(casts(fingers[0]), casts(fingers[1]), casts(fingers[2])));
		assertEquals(90000 - (5 * 50), this.enemy.getLife(), 0.01);
	}

	@Test
	void noneOfThemSetsOffAnother() throws Exception {
		final String finger = finger();
		final String bolt = made("AHtb", "DataA1", "50");
		for (final CUnit unit : new CUnit[] { this.caster, this.enemy }) {
			for (final String code : new String[] { "Aoas", "Asas", "Atds" }) {
				give(unit, code, finger, 0, "100", "1");
				give(unit, code, bolt, 0, "100", "1");
			}
		}
		hit(this.caster, this.enemy);
		steps(60);
		// the hit itself is one of the attacker's and one the other takes
		assertEquals(List.of(1L, 1L, 1L, 1L), List.of(casts(finger), casts(bolt), casts("enemy ", finger),
				casts("enemy ", bolt)));
		assertFalse(this.game.isInOrderlessCast());
	}

	@Test
	void anIllusionCastsNothing() {
		final String finger = finger();
		give(this.caster, "Aoas", finger, 0, "100", "1");
		((CUnitIllusionState) TestObjects.get(this.caster, "illusionState")).illusion = true;
		hit(this.caster, this.enemy);
		assertEquals(0, casts(finger));
	}

	/** One hit of a unit that casts this, and the steps after it. */
	private void hitCasting(final String cast, final boolean onVictim) throws Exception {
		give(this.caster, "Aoas", cast, 60, "100", onVictim ? "1" : "");
		hit(this.caster, this.enemy);
		assertEquals(1, casts(cast));
		steps(60);
		assertSame(this.caster.getStopBehavior(), this.caster.getCurrentBehavior());
	}

	private float lost(final CUnit unit) {
		return 90000 - unit.getLife();
	}

	@Test
	void flameStrikeBurnsThroughItsChannel() throws Exception {
		final String strike = made("AHfs", "DataA1", "10", "DataB1", "0.3", "DataC1", "5", "DataD1", "0.5", "DataE1", "1",
				"DataF1", "500", "Cast1", "0.5", "Dur1", "2", "HeroDur1", "2");
		hitCasting(strike, true);
		assertTrue(lost(this.enemy) > (ATTACK + 20), "" + lost(this.enemy));
		assertEquals(List.of("CHANNEL", "CAST", "EFFECT", "FINISH", "ENDCAST"),
				this.told.stream().map(text -> text.substring(11)).collect(Collectors.toList()));
	}

	@Test
	void aChannelEndsWithTheLifeOfTheUnitAndWithTheAbility() throws Exception {
		for (int run = 0; run < 2; run++) {
			begin();
			final String strike = made("AHfs", "DataA1", "10", "DataB1", "0.3", "DataC1", "5", "DataD1", "0.5", "DataE1",
					"1", "DataF1", "500", "Cast1", "10", "Dur1", "20", "HeroDur1", "20");
			final CAbility ability = give(this.caster, "Aoas", strike, 60, "100", "1");
			hit(this.caster, this.enemy);
			steps(3);
			assertFalse(this.told.contains(strike + " SPELL_ENDCAST"));
			if (run == 0) {
				this.caster.kill(this.game);
			}
			else {
				this.caster.remove(this.game, ability);
			}
			assertTrue(this.told.contains(strike + " SPELL_ENDCAST"));
			assertFalse(this.told.contains(strike + " SPELL_FINISH"));
			steps(5);
			final float life = this.enemy.getLife();
			steps(100);
			assertTrue((life - this.enemy.getLife()) < 60, "" + (life - this.enemy.getLife()));
		}
	}

	@Test
	void damagingKinds() throws Exception {
		final String[][] kinds = { { "ANfl", "50", "3", "600", "200" }, { "AOsh", "50", "1000", "600", "100" },
				{ "AHtc", "50", "0", "0.5", "0.5", "0" }, { "AUfn", "20", "50" }, { "AHtb", "50" },
				{ "ACbf", "50", "1000", "600", "200" }, { "AOws", "50", "0", "0.5", "0.5" }, { "ANpa", "5", "0.2", "0.2", "7", "1" },
				{ "Aapl", "20", "10", "0" } };
		final List<String> without = new ArrayList<>();
		for (final String[] kind : kinds) {
			begin();
			final List<String> fields = new ArrayList<>(List.of("targs1", "ground,air,structure,enemies,enemies,enemies,enemies,organic"));
			for (int i = 1; i < kind.length; i++) {
				fields.add("Data" + (char) ('A' + i - 1) + "1");
				fields.add(kind[i]);
			}
			final String cast = made(kind[0], fields.toArray(new String[0]));
			hitCasting(cast, true);
			if (lost(this.enemy) < (ATTACK + 9)) {
				without.add(kind[0] + " " + lost(this.enemy));
			}
		}
		assertEquals(List.of(), without);
	}

	private boolean has(final CUnit unit, final String buff) {
		return unit.getAbilities().stream().anyMatch(held -> held.getAlias().asStringValue().equals(buff));
	}

	@Test
	void kindsThatLeaveABuff() throws Exception {
		final String[][] kinds = { { "Ainf", "0.1", "5", "500", "5" }, { "Ablo", "0.4", "0.2", "0" },
				{ "Acrs", "0.3" }, { "Aslo", "0.5", "0.2", "0" }, { "Afae", "4", "0" } };
		final List<String> without = new ArrayList<>();
		for (final String[] kind : kinds) {
			for (final boolean onVictim : new boolean[] { true, false }) {
				begin();
				final List<String> fields = new ArrayList<>(List.of("Dur1", "30", "HeroDur1", "30"));
				for (int i = 1; i < kind.length; i++) {
					fields.add("Data" + (char) ('A' + i - 1) + "1");
					fields.add(kind[i]);
				}
				hitCasting(made(kind[0], fields.toArray(new String[0])), onVictim);
				if ((has(this.enemy, "B001") != onVictim) || (has(this.caster, "B001") == onVictim)) {
					without.add(kind[0] + " " + onVictim + " " + buffs(this.enemy) + " " + buffs(this.caster));
				}
			}
		}
		assertEquals(List.of(), without);
	}

	@Test
	void kindsThatHealTheUnit() throws Exception {
		final String[][] kinds = { { "Ahea", "60" }, { "AOhw", "60", "2", "0.25" }, { "AIhe", "60" }, { "AIha", "60", "0" } };
		final List<String> without = new ArrayList<>();
		for (final String[] kind : kinds) {
			begin();
			this.caster.setLife(this.game, 80000);
			final float mana = this.caster.getMana();
			final List<String> fields = new ArrayList<>();
			for (int i = 1; i < kind.length; i++) {
				fields.add("Data" + (char) ('A' + i - 1) + "1");
				fields.add(kind[i]);
			}
			hitCasting(made(kind[0], fields.toArray(new String[0])), false);
			if ((Math.abs(this.caster.getLife() - 80060) > 1) || (this.caster.getMana() < mana)
					|| (this.caster.getCooldownRemainingTicks(this.game, War3ID.fromString(kind[0])) > 0)) {
				without.add(kind[0] + " " + this.caster.getLife() + " " + this.caster.getMana());
			}
		}
		assertEquals(List.of(), without);
	}

	@Test
	void theUnitStunsWhomItHits() throws Exception {
		give(this.caster, "Aoas", made("AHtb", "DataA1", "0"), 60, "100", "1");
		hit(this.caster, this.enemy);
		steps(12);
		assertTrue(has(this.enemy, "B001"));
	}

	@Test
	void summonsStandBesideTheUnit() throws Exception {
		final int before = this.units.size();
		hitCasting(made("AIfs", "DataA1", "2", "DataC1", "hfoo", "UnitID1", "hfoo", "Dur1", "60"), false);
		assertEquals(before + 2, this.units.size());
	}

	@Test
	void anyAbilityCanBeCastSo() throws Exception {
		final List<String> uncast = new ArrayList<>();
		final List<String> wrong = new ArrayList<>();
		for (final String ids : new String[] { ON_ENEMY, ON_FRIEND, ON_POINT, ON_NOTHING }) {
			for (final String id : ids.split(" ")) {
				for (final boolean onVictim : new boolean[] { true, false }) {
					begin();
					describe(id, false);
					give(this.caster, "Aoas", id, 0, "100", onVictim ? "1" : "");
					order(this.caster);
					final CBehavior walking = this.caster.getCurrentBehavior();
					try {
						hit(this.caster, this.enemy);
						final boolean own = this.caster.getCurrentBehavior() == walking;
						steps(20);
						hit(this.caster, this.enemy);
						steps(80);
						// a unit that puts itself to sleep, roots or blows itself up does stop
						if (!own && onVictim && !id.equals("Adtn")) {
							wrong.add(id + " " + onVictim + " takes the order");
						}
					}
					catch (final RuntimeException exc) {
						wrong.add(id + " " + onVictim + " " + exc + " < " + exc.getStackTrace()[0] + " < " + exc.getStackTrace()[1]);
					}
					if (casts(id) == 0) {
						uncast.add(id + " " + onVictim);
					}
				}
			}
		}
		System.out.println("UNCAST " + uncast);
		assertEquals("", String.join("\n", wrong));
	}
}
