package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;

/** What is remembered of a creep's abilities follows them when it gets, loses or swaps one. */
class ArrivalSpellTest {
	@Test
	void aSpellGivenOrTakenLaterIsNoticed() {
		final CUnit creep = TestObjects.allocate(CUnit.class);
		TestObjects.set(creep, "abilities", new ArrayList<CAbility>());
		final CAbility move = new CAbilityMove(2);
		final CAbility spell = new CAbilityEntangleGoldMine(3, War3ID.fromString("Aent"));
		final ArrivalSpell known = new ArrivalSpell();
		assertFalse(CCreepCastAbility.hasActiveAbility(creep, known), "nothing");
		creep.getAbilities().add(move);
		creep.getAbilities().add(new CAbilityAttack(4));
		assertFalse(CCreepCastAbility.hasActiveAbility(creep, known), "walks and attacks");
		creep.getAbilities().set(0, spell);
		assertTrue(CCreepCastAbility.hasActiveAbility(creep, known), "swapped");
		creep.getAbilities().remove(spell);
		assertFalse(CCreepCastAbility.hasActiveAbility(creep, known), "taken");
		creep.getAbilities().add(spell);
		assertTrue(CCreepCastAbility.hasActiveAbility(creep, known), "given");
	}
}
