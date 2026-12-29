package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** A creep that follows an enemy far away turns to a near one only if the one it follows attacked it. */
class CreepFarTargetTest extends SimulationTestWorld {
	private static final War3ID BYSTANDER = War3ID.fromString("hbys");

	@Test
	void theCreepThatWasOnlyCalledKeepsItsEnemy() throws IOException {
		type(BYSTANDER, false, 1, 0, 100);
		makeGame();
		final CUnit hit = create(GNOLL, CREEPS, 4096, 4096);
		final CUnit called = create(GNOLL, CREEPS, 4096, 4176);
		final CUnit runner = create(GNOLL, OWNER, 3616, 4136);
		run(1);
		hit.damage(this.game, runner, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL,
				null, 1);
		runner.order(this.game, OrderIds.move, new AbilityPointTarget(300, 4136));
		run(SECOND);
		assertSame(runner, targetOf(hit));
		assertSame(runner, targetOf(called));

		final CUnit near = create(BYSTANDER, OWNER, hit.getX() - 90, 4136);
		run(SECOND);

		assertSame(near, targetOf(hit));
		assertSame(runner, targetOf(called));
	}
}
