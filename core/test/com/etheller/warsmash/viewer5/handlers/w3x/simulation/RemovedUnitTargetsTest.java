package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityAncestralSpirit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityGetCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitAttackVisionFogModifier;

/** A unit gone from the game keeps no other unit in memory, and no list of the game keeps it. */
class RemovedUnitTargetsTest {
	private static final War3ID SOLDIER = War3ID.fromString("x001");
	/** The death, the decay of the flesh and that of the bones, 65 s of the world's rules. */
	private static final int GONE_STEPS = 65 * 20 + 20;

	private final CSimulation game;

	RemovedUnitTargetsTest() throws IOException {
		this.game = new StepBenchWorld(0).game;
	}

	private CUnit[] fight() {
		final CUnit first = this.game.createUnit(SOLDIER, 0, 6000, 6000, 0);
		final CUnit second = this.game.createUnit(SOLDIER, 1, 6300, 6000, 180);
		steps(1);
		first.order(this.game, OrderIds.attack, second);
		second.order(this.game, OrderIds.attack, first);
		steps(60);
		assertSame(second, first.getAttackBehavior().getTarget());
		assertSame(second, followed(first));
		assertTrue(revealed(1), "the attacked player sees the attacker");
		return new CUnit[] { first, second };
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			this.game.update();
		}
	}

	private static Object followed(final CUnit unit) {
		final CBehaviorMove move = unit.getMoveBehavior();
		return TestObjects.get(move, "followUnit");
	}

	private boolean revealed(final int player) {
		for (final CFogModifier modifier : this.game.getPlayer(player).getFogModifiers(false)) {
			if (modifier instanceof CUnitAttackVisionFogModifier) {
				return true;
			}
		}
		return false;
	}

	@Test
	void aUnitThatDiedKeepsNoneItFought() {
		final CUnit[] units = fight();
		final float x = units[1].getX();
		units[0].kill(this.game);
		steps(GONE_STEPS);

		assertTrue(units[0].isRemovedFromGame());
		assertNull(followed(units[0]));
		assertFalse(units[0].getAttackBehavior().getTarget() instanceof CUnit);
		assertEquals(x, units[0].getAttackBehavior().getTarget().getX(), 1f, "the place stays");
	}

	@Test
	void theDeadLeaveWithAbilitiesThatMadeNoBehavior() {
		// The first two have a behavior of their own; the third was never switched on.
		final CAbilityEnsnare neverOn = new CAbilityEnsnare(9003, War3ID.fromString("Aens"));
		neverOn.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
		for (final CAbility ability : new CAbility[] { new CAbilityGetCorpse(9001, War3ID.fromString("Amtc")),
				new CAbilityAncestralSpirit(9002, War3ID.fromString("Aast")), neverOn }) {
			final CUnit unit = this.game.createUnit(SOLDIER, 0, 6000, 6000, 0);
			if (!ability.isDisabled()) {
				ability.onAdd(this.game, unit);
			}
			unit.kill(this.game);
			ability.onUnitRemovedFromGame(this.game, unit);
		}
	}

	@Test
	void aUnitRemovedInItsAttackIsNoLongerInTheAttackedPlayersList() {
		final CUnit[] units = fight();
		this.game.removeUnit(units[0]);
		steps(2);

		assertTrue(units[0].isRemovedFromGame());
		assertFalse(revealed(1));
	}
}
