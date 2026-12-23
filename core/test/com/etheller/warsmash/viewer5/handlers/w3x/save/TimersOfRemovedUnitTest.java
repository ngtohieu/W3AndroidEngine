package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemMonsterLure;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityUnstableConcoction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** What an ability repeats for a unit ends when a script removes the unit alive. */
class TimersOfRemovedUnitTest {
	private static final War3ID ALIAS = War3ID.fromString("Xabc");

	private OldSaveWorld world;

	@BeforeEach
	void aGame() throws Exception {
		this.world = new OldSaveWorld();
		this.world.step(1);
	}

	private long timersOf(final Class<?> ability) {
		final List<CTimer> timers = new ArrayList<>(((CTimerQueue) TestObjects.get(this.world.game, "timerQueue")).inOrder());
		for (final Object added : (List<?>) TestObjects.get(this.world.game, "addedTimers")) {
			timers.add((CTimer) added);
		}
		return timers.stream().filter(timer -> timer.getClass().getName().startsWith(ability.getName())).count();
	}

	@Test
	void aRemovedWardDrawsNoMoreCreeps() {
		final CUnit caster = this.world.game.createUnit(OldSaveWorld.SOLDIER, 0, 1000, 1000, 0);
		final CAbilityItemMonsterLure lure = new CAbilityItemMonsterLure(9000, ALIAS);
		TestObjects.set(lure, "wardTypeId", OldSaveWorld.SOLDIER);
		TestObjects.set(lure, "buffId", ALIAS);
		TestObjects.set(lure, "lureInterval", 0.5f);
		TestObjects.set(lure, "duration", 600f);
		lure.doEffect(this.world.game, caster, new AbilityPointTarget(1500, 1500));
		this.world.step(40);
		assertEquals(1, timersOf(CAbilityItemMonsterLure.class));
		final List<CUnit> units = this.world.game.getUnits();
		this.world.game.removeUnit(units.get(units.size() - 1));
		this.world.step(40);
		assertEquals(0, timersOf(CAbilityItemMonsterLure.class));
	}

	@Test
	void aRemovedDiverHarmsNothing() {
		final CUnit caster = this.world.game.createUnit(OldSaveWorld.SOLDIER, 0, 500, 500, 0);
		final CUnit target = this.world.game.createUnit(OldSaveWorld.SOLDIER, 1, 1500, 500, 0);
		final CAbilityUnstableConcoction dive = new CAbilityUnstableConcoction(9000, ALIAS);
		TestObjects.set(dive, "fullDamageRadius", 50f);
		TestObjects.set(dive, "fullDamageAmount", 30f);
		dive.doEffect(this.world.game, caster, target);
		this.world.step(5);
		assertEquals(1, timersOf(CAbilityUnstableConcoction.class));
		final float life = target.getLife();
		this.world.game.removeUnit(caster);
		this.world.step(300);
		assertTrue(target.getLife() >= life);
		assertEquals(0, timersOf(CAbilityUnstableConcoction.class));
	}
}
