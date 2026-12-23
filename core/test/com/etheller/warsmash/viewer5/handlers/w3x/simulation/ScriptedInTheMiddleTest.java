package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitAttackVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/**
 * A script gives the caster or the target of a spell to another player, places, pauses or hides it while the spell
 * runs: nothing of the spell may stay with the old owner, on the units or on the map.
 */
@SuppressWarnings("unchecked")
class ScriptedInTheMiddleTest extends SpellCastWorld {
	private void giveAway(final CUnit unit, final boolean begins) {
		if (begins) {
			unit.changeOwner(this.game, unit.getPlayerIndex() == OWN ? ENEMY : OWN, true);
		}
	}

	/** A soul that is still trapped shows its new owner the holder. */
	private static List<String> withoutSightOnTheHolderOf(final int player, final List<String> faults) {
		faults.removeIf(fault -> fault.startsWith("AIso on enemy, target") && fault.contains("sight of player " + player));
		return faults;
	}

	private static void assertNone(final List<String> faults) {
		assertTrue(faults.isEmpty(), () -> faults.size() + " faults\n" + String.join("\n", faults));
	}

	@Test
	void nothingStaysOfASpellWhoseCasterOrTargetChangesHands() throws Exception {
		final List<String> faults = new ArrayList<>();
		auditAll("given away", this::giveAway, faults, 13, 60);
		assertNone(withoutSightOnTheHolderOf(OWN, faults));
	}

	/** Every unit of the player of this one, in the order of the units, as when he is defeated. */
	private void withAllUnitsOf(final CUnit unit, final Consumer<CUnit> act) {
		final int player = unit.getPlayerIndex();
		for (final CUnit other : new ArrayList<>(this.units)) {
			if ((other.getPlayerIndex() == player) && !other.isRemovedFromGame()) {
				act.accept(other);
			}
		}
	}

	@Test
	void nothingStaysOfASpellWhenAPlayerLosesAllHisUnits() throws Exception {
		final List<String> faults = new ArrayList<>();
		setUp();
		final int neutral = this.game.getNeutralPassivePlayerIndex();
		auditAll("and all of its player given to Neutral", (unit, begins) -> {
			if (begins) {
				withAllUnitsOf(unit, other -> other.changeOwner(this.game, neutral, true));
			}
		}, faults, 13, 60);
		auditAll("and all of its player removed", (unit, begins) -> {
			if (begins) {
				withAllUnitsOf(unit, this.game::removeUnit);
			}
		}, faults, 13, 60);
		auditAll("and all of its player killed", (unit, begins) -> {
			if (begins) {
				withAllUnitsOf(unit, other -> other.kill(this.game));
			}
		}, faults, 13, 60);
		assertNone(withoutSightOnTheHolderOf(neutral, faults));
	}

	/** Far enough to be out of the reach of most spells, near enough for a missile to arrive. */
	private void place(final CUnit unit, final boolean begins) {
		if (begins) {
			CUnitScriptPlacement.endOrder(unit, this.game);
			unit.setPointAndCheckUnstuck(3100, 1900, this.game);
		}
	}

	private void hide(final CUnit unit, final boolean begins) {
		unit.setHidden(begins);
		if (begins) {
			this.game.unitHiddenByScript(unit);
		}
	}

	@Test
	void nothingStaysOfASpellWhoseCasterOrTargetIsPlacedPausedOrHidden() throws Exception {
		final List<String> faults = new ArrayList<>();
		auditAll("placed", this::place, faults, 13, 60);
		auditAll("paused", (unit, begins) -> unit.pauseByScript(begins, this.game), faults, 13, 60);
		auditAll("hidden", this::hide, faults, 13, 60);
		auditAll("a structure", (unit, begins) -> {
			if (begins) {
				unit.addUnitType(this.game, CUnitTypeJass.STRUCTURE);
			}
			else {
				unit.removeUnitType(this.game, CUnitTypeJass.STRUCTURE);
			}
		}, faults, 13, 60);
		assertNone(faults);
	}

	/** The attack stands for the new owner; the old one sees his attacker, though both happen within one step. */
	@Test
	void theOldOwnerSeesTheUnitThatAttacksHimAtOnceAfterItsChange() throws Exception {
		setUp();
		this.game.getPlayer(ENEMY).setAlliance(OWN, CAllianceType.SHARED_VISION, false);
		this.caster.changeOwner(this.game, ENEMY, true);
		this.caster.order(this.game, OrderIds.attack, this.friend);
		steps(1);
		assertEquals(1, attackSights(OWN));
		this.caster.changeOwner(this.game, OWN, true);
		assertEquals(0, attackSights(OWN));
		steps(1);
		assertEquals(0, attackSights(OWN));
		assertEquals(0, attackSights(ENEMY));
	}

	private long attackSights(final int player) {
		return ((List<Object>) TestObjects.get(this.game.getPlayer(player), "fogModifiers")).stream()
				.filter(sight -> sight instanceof CUnitAttackVisionFogModifier).count();
	}

	/** The new owner of a trapped soul sees its holder, the old one no longer does. */
	@Test
	void theSightOfATrappedSoulGoesToItsNewOwner() throws Exception {
		setUp();
		learn("AIso", false);
		final int own = sights(2);
		final int enemies = sights(ENEMY);
		order(this.enemy);
		steps(60);
		assertTrue(this.enemy.isHidden());
		assertEquals(enemies + 1, sights(ENEMY));
		this.enemy.changeOwner(this.game, 2, true);
		assertEquals(enemies, sights(ENEMY));
		assertEquals(own + 1, sights(2));
		this.caster.kill(this.game);
		assertEquals(own, sights(2));
	}

	/** The images were never counted as units of their type, so their end takes none of the living ones off. */
	@Test
	void theEndOfTheImagesOfAHeroLeavesTheCountOfItsType() throws Exception {
		setUp();
		learn("AOmi", false);
		order(null);
		steps(90);
		assertEquals(2, this.units.stream().filter(CUnit::isIllusion).count());
		assertEquals(2, this.game.getPlayer(OWN).getTechtreeUnlocked(TYPE));
		steps(200);
		assertEquals(0, this.units.stream().filter(unit -> unit.isIllusion() && !unit.isDead()).count());
		assertEquals(2, this.game.getPlayer(OWN).getTechtreeUnlocked(TYPE));
	}

	/** A removed Batrider no longer dives on, explodes or takes itself off the count a second time. */
	@Test
	void aBatriderRemovedWhileItDivesDoesNotExplode() throws Exception {
		setUp();
		learn("Auco", false);
		this.game.removeUnit(this.friend);
		order(this.enemy);
		steps(25);
		assertTrue(this.caster.isPaused());
		this.game.removeUnit(this.caster);
		steps(1);
		final float life = this.enemy.getLife();
		steps(100);
		assertEquals(life, this.enemy.getLife());
		assertEquals(0, this.game.getPlayer(OWN).getTechtreeUnlocked(TYPE));
	}

	/** A spell switches its ability off while it runs; a change of the player's units at that moment is no reason to keep it off. */
	@Test
	void anAbilityASpellHeldBackComesBackAfterAChangeOfThePlayersUnits() throws Exception {
		setUp();
		learn("AOwk", false);
		this.caster.order(this.game, new COrderNoTarget(OWN, this.ability.getHandleId(), OrderIds.windwalk, false), false);
		steps(25);
		assertTrue(this.ability.isDisabled());
		this.friend.changeOwner(this.game, ENEMY, true);
		steps(1);
		assertTrue(((List<CAbility>) TestObjects.get(this.caster, "disabledAbilities")).contains(this.ability));
		steps(200);
		assertFalse(this.ability.isDisabled());
		assertTrue(((List<CAbility>) TestObjects.get(this.caster, "disabledAbilities")).isEmpty());
	}
}
