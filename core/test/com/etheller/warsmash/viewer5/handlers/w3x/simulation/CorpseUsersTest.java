package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.paladin.CAbilityResurrect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityAncestralSpirit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityAnimateDead;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityCreateCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityGetCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTargetingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Several units that want one corpse: one of them gets it, and it is used once. */
class CorpseUsersTest extends CorpseTestWorld {
	private static final int LIVES = 20;
	private static final int EATS = 5;
	/** Raise Dead takes no body whose death animation still plays. */
	private static final int LIES = (DEATH * SECOND) + 2;

	private enum User {
		RAISER, EATER, WAGON, RESURRECTER, ANIMATOR, SPIRIT_WALKER;

		boolean leavesUnit() {
			return (this == RESURRECTER) || (this == ANIMATOR) || (this == SPIRIT_WALKER);
		}
	}

	private CUnit corpse;

	private CUnit user(final User user, final float x) {
		final CUnit unit = unit(CASTER, OWNER, X + x, Y);
		unit.setLife(this.game, 100);
		switch (user) {
		case RAISER:
			give(unit, shipped("RaiseDead", "Arai", nextId(), CORPSES, 900, 600, 8, LIVES, "1", "1", "uske", "uske"));
			break;
		case EATER:
			give(unit, shipped("undeadUnitActives", "Acan", nextId(), CORPSES, 0, 64, 0, EATS, "1", "800"));
			break;
		case WAGON:
			give(unit, (CAbility) new CAbilityCargoHoldCorpses(nextId(), CASTER, CASTER, 5, 0.5f, 100f, CORPSES));
			give(unit, (CAbility) spell(new CAbilityGetCorpse(nextId(), CASTER), "searchArea"));
			break;
		case RESURRECTER:
			give(unit, (CAbility) spell(new CAbilityResurrect(nextId(), CASTER), "areaOfEffect"));
			break;
		case SPIRIT_WALKER:
			final CAbilityAncestralSpirit spirit = give(unit, new CAbilityAncestralSpirit(nextId(), CASTER));
			TestObjects.set(spirit, "castRange", 100f);
			TestObjects.set(spirit, "lifeRestoredFactor", 0.5f);
			break;
		default:
			give(unit, (CAbility) spell(new CAbilityAnimateDead(nextId(), CASTER), "areaOfEffect"));
			break;
		}
		return unit;
	}

	private static <T> T spell(final T ability, final String area) {
		TestObjects.set(ability, area, 900f);
		if (!(ability instanceof CAbilityGetCorpse)) {
			TestObjects.set(ability, "numberOfCorpsesRaised", 6);
		}
		TestObjects.set(ability, "castRange", 100f);
		TestObjects.set(ability, "duration", (float) LIVES);
		TestObjects.set(ability, "targetsAllowed", CORPSES);
		return ability;
	}

	private void use(final User user, final CUnit unit) {
		switch (user) {
		case RAISER:
			assertTrue(unit.order(this.game, OrderIds.raisedead, this.corpse, false), "raise");
			break;
		case EATER:
			assertTrue(unit.order(this.game, OrderIds.cannibalize, this.corpse, false), "eat");
			break;
		case WAGON:
			assertTrue(unit.order(this.game, OrderIds.loadcorpse, this.corpse, false), "load");
			break;
		case RESURRECTER:
			assertTrue(unit.order(this.game, OrderIds.resurrection, null, false), "resurrect");
			break;
		case SPIRIT_WALKER:
			assertTrue(unit.order(this.game, OrderIds.ancestralspirit, this.corpse, false), "spirit");
			break;
		default:
			assertTrue(unit.order(this.game, OrderIds.animatedead, null, false), "animate");
			break;
		}
	}

	private static int held(final CUnit unit) {
		final CAbilityCargoHoldCorpses hold = unit.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class);
		return hold == null ? 0 : hold.getCargoCount();
	}

	/** The ways the corpse was used. */
	private String uses(final CUnit... users) {
		final List<String> uses = new ArrayList<>();
		if (unitsOf(SKELETON).size() > 0) {
			uses.add(unitsOf(SKELETON).size() + " skeletons");
		}
		if (!this.corpse.isRemovedFromGame() && !this.corpse.isDead()) {
			uses.add("lives");
		}
		for (final CUnit user : users) {
			if (held(user) > 0) {
				uses.add("held");
			}
		}
		return uses.toString();
	}

	@ParameterizedTest
	@EnumSource(User.class)
	void twoInTheSameStepUseItOnce(final User first) throws IOException {
		for (final User second : User.values()) {
			if ((first == User.EATER) || (second == User.EATER)) {
				continue;
			}
			newGame();
			this.corpse = corpse(TAUREN, OWNER, X, Y, LIES);
			final CUnit a = user(first, 80);
			final CUnit b = user(second, -80);
			run(2);
			use(first, a);
			use(second, b);
			int seen = 0;
			for (int i = 0; i < (3 * SECOND); i++) {
				run(1);
				final String uses = uses(a, b);
				seen = Math.max(seen, uses.equals("[]") ? 0 : uses.split(",").length);
				assertEquals("", books(), first + " and " + second);
			}
			assertEquals(1, seen, first + " and " + second + uses(a, b));
			assertTrue(uses(a, b).matches("\\[(2 skeletons|lives|held)\\]"), first + " and " + second + uses(a, b));
		}
	}

	@ParameterizedTest
	@EnumSource(User.class)
	void aCorpseThatIsEatenIsTakenAway(final User other) throws IOException {
		for (final int before : new int[] { 1, 12, 30 }) {
			newGame();
			this.corpse = corpse(TAUREN, OWNER, X, Y, LIES);
			final CUnit eater = user(User.EATER, 60);
			final CUnit taker = user(other, -80);
			run(2);
			use(User.EATER, eater);
			run(before);
			final boolean eaten = this.corpse.getFirstAbilityOfType(ABTargetingBuff.class) != null;
			assertEquals(before >= 12, eaten);
			if ((other == User.EATER) && eaten) {
				assertFalse(taker.order(this.game, OrderIds.cannibalize, this.corpse, false));
				continue;
			}
			use(other, taker);
			run(((EATS - 1) * SECOND) - before);
			if (other.leavesUnit()) {
				assertFalse(this.corpse.isDead(), other + " after " + before);
			}
			run(4 * SECOND);
			final String now = uses(eater, taker);
			if (other == User.EATER) {
				assertTrue(this.corpse.isRemovedFromGame());
			}
			else {
				assertTrue(now.matches("\\[(2 skeletons|lives|held)\\]"), other + " after " + before + now);
			}
			assertEquals("", books());
			assertTrue(this.corpse.isRemovedFromGame() || (this.corpse.getFirstAbilityOfType(ABTargetingBuff.class) == null),
					other + " after " + before);
			assertFalse(eater.getCurrentBehavior().isChanneling(), other + " after " + before);
			if (other.leavesUnit()) {
				assertFalse(eater.order(this.game, OrderIds.cannibalize, this.corpse, false));
			}
			run((LIVES + DEATH + 2) * SECOND);
			if ((other == User.RESURRECTER) || (other == User.SPIRIT_WALKER)) {
				assertFalse(this.corpse.isRemovedFromGame());
			}
			assertEquals(0, unitsOf(SKELETON).size());
			assertEquals("", books());
		}
	}

	/** The user of a corpse goes in every step of its cast. */
	@ParameterizedTest
	@EnumSource(User.class)
	void nothingStaysWhenTheUserIsGone(final User user) throws IOException {
		for (int step = 0; step < 18; step++) {
			for (int end = 0; end < 4; end++) {
				final String when = user + " step " + step + " end " + end;
				newGame();
				this.corpse = corpse(TAUREN, OWNER, X, Y, LIES);
				final CUnit unit = user(user, 60);
				run(2);
				use(user, unit);
				run(step);
				final boolean used = !uses(unit).equals("[]");
				if (end == 0) {
					unit.kill(this.game);
				}
				else if (end == 1) {
					unit.beginBehavior(this.game, unit.getStopBehavior(), true);
					this.game.removeUnit(unit);
				}
				else if (end == 2) {
					unit.order(this.game, OrderIds.stop, null, false);
				}
				else {
					unit.changeOwner(this.game, OWNER + 1, true);
					unit.order(this.game, OrderIds.stop, null, false);
				}
				run(2);
				assertEquals("", books(), when);
				assertTrue(this.corpse.isRemovedFromGame()
						|| (this.corpse.getFirstAbilityOfType(ABTargetingBuff.class) == null), when);
				if (!used && (user != User.EATER)) {
					assertEquals("[]", uses(unit), when);
					assertTrue(this.corpse.isDead() && !this.corpse.isHidden(), when);
				}
				run((LIVES + 1) * SECOND);
				run(GONE);
				if ((user != User.RESURRECTER) && (user != User.SPIRIT_WALKER) && (held(unit) == 0)) {
					assertTrue(this.corpse.isRemovedFromGame(), when);
				}
				assertEquals(0, unitsOf(SKELETON).size(), when);
				assertEquals("", books(), when);
			}
		}
	}

	private enum Loss {
		NONE, KILLED, REMOVED, GIVEN, TYPE_CHANGED
	}

	/** The limit counts the beetles there are, whatever became of the others. */
	@ParameterizedTest
	@EnumSource(Loss.class)
	void beetlesStayWithinTheirLimit(final Loss loss) throws IOException {
		for (final String id : new String[] { "AUcb", "Avng" }) {
			for (final float duration : new float[] { 0, 60 }) {
				final String when = id + " for " + duration + " s, " + loss;
				newGame();
				final CUnit lord = unit(CASTER, OWNER, X + 60, Y);
				final int order = id.equals("AUcb") ? OrderIds.carrionscarabs : OrderIds.vengeance;
				give(lord, shipped("RaiseDead", id, nextId(), CORPSES, 900, 900, 0, duration, "1", "0", "uske", "uske", "3", "1"));
				for (int i = 0; i < 8; i++) {
					final CUnit corpse = corpse(FOOTMAN, OWNER, X, Y, 2);
					assertTrue(lord.order(this.game, order, corpse, false), when);
					run(SECOND);
					assertEquals(Math.min(i + 1, 3), unitsOf(SKELETON).size(), when + " " + i);
					assertEquals("", books(), when);
					if ((i == 2) && (loss != Loss.NONE)) {
						for (final CUnit beetle : unitsOf(SKELETON)) {
							switch (loss) {
							case KILLED:
								beetle.kill(this.game);
								break;
							case REMOVED:
								this.game.removeUnit(beetle);
								break;
							case GIVEN:
								beetle.changeOwner(this.game, OWNER + 1, true);
								break;
							default:
								beetle.setTypeId(this.game, SKELETON, true);
								break;
							}
						}
						run(1);
						if ((loss == Loss.KILLED) || (loss == Loss.REMOVED)) {
							assertEquals(0, unitsOf(SKELETON).size());
							for (int k = 0; k < 3; k++) {
								final CUnit next = corpse(FOOTMAN, OWNER, X, Y, 2);
								assertTrue(lord.order(this.game, order, next, false), when);
								run(SECOND);
								assertEquals(k + 1, unitsOf(SKELETON).size(), when + " again " + k);
							}
						}
					}
				}
				lord.kill(this.game);
				run((DEATH + 1) * SECOND);
				assertEquals(0, unitsOf(SKELETON).size(), when);
				assertEquals("", books(), when);
			}
		}
	}

	/** What a Graveyard counts as its own is what still lies there. */
	@Test
	void aGraveyardReplacesWhatWasTaken() throws IOException {
		for (final User user : User.values()) {
			newGame();
			final CUnit graveyard = unit(CASTER, OWNER, X, Y);
			final CAbilityCreateCorpse ring = new CAbilityCreateCorpse(nextId(), CASTER);
			TestObjects.set(ring, "maximumCorpses", 3);
			TestObjects.set(ring, "corpseRadius", 200f);
			TestObjects.set(ring, "gravestoneRadius", 200f);
			TestObjects.set(ring, "interval", 1f);
			TestObjects.set(ring, "corpseUnitType", TAUREN);
			give(graveyard, (CAbility) ring);
			run(5 * SECOND);
			assertEquals(3, lying(), user.name());
			run(2 * GONE);
			assertEquals(3, lying(), user.name());
			for (final CUnit unit : allUnits()) {
				if (unit.isUsableCorpse()) {
					this.corpse = unit;
				}
			}
			if (user != User.SPIRIT_WALKER) {
				final CUnit taker = user(user, 0);
				taker.setX(this.corpse.getX());
				taker.setY(this.corpse.getY() + 40);
				run(1);
				use(user, taker);
			}
			run(6 * SECOND);
			assertEquals(3, lying(), user.name());
			graveyard.kill(this.game);
			run((LIVES + 1) * SECOND);
			run(2 * GONE);
			assertEquals(0, lying(), user.name());
			assertEquals("", books(), user.name());
		}
	}

	private int lying() {
		int lying = 0;
		for (final CUnit unit : allUnits()) {
			lying += unit.isUsableCorpse() && !unit.isHidden() ? 1 : 0;
		}
		return lying;
	}

	@Test
	void noMoreAreRaisedThanTheSpellMay() {
		for (int i = 0; i < 9; i++) {
			corpse(FOOTMAN, OWNER, X + (40 * i), Y, 1);
		}
		final CUnit resurrecter = user(User.RESURRECTER, 0);
		run(2);
		use(User.RESURRECTER, resurrecter);
		run(SECOND);
		assertEquals(6, unitsOf(FOOTMAN).size());
		assertEquals("", books());
	}
}
