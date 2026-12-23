package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.unit.ABConditionIsUnitAlive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.ManaDepletedCheckTimer;

/** A unit a script removes keeps its life and mana: what an ability repeats until these are gone must end without that. */
class TimersOfGoneUnitTest {
	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CUnit unit = TestObjects.allocate(CUnit.class);

	@BeforeEach
	void aLivingUnit() {
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.unit, "life", 100f);
	}

	@Test
	void aTimerThatRunsWhileTheUnitIsAliveEndsWithIt() {
		final ABConditionIsUnitAlive alive = new ABConditionIsUnitAlive();
		assertTrue(alive.callback(this.game, this.unit, new HashMap<>(), 0));
		TestObjects.set(this.unit, "removedFromGame", true);
		assertFalse(alive.callback(this.game, this.unit, new HashMap<>(), 0));
	}

	@Test
	void theManaOfARemovedUnitIsNotWatched() {
		final CAbilityAbilityBuilderActiveNoTarget ability = TestObjects
				.allocate(CAbilityAbilityBuilderActiveNoTarget.class);
		final ManaDepletedCheckTimer timer = new ManaDepletedCheckTimer(this.unit, ability);
		TestObjects.set(ability, "timer", timer);
		timer.start(this.game);
		final List<?> added = (List<?>) TestObjects.get(this.game, "addedTimers");
		assertTrue(added.contains(timer));
		ability.onUnitRemovedFromGame(this.game, this.unit);
		assertFalse(added.contains(timer));
		assertFalse(timer.isRunning());
	}
}
