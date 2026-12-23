package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

class TargetsOfStoppedCastsTest {
	@Test
	void aSpellForgetsTheTargetsOfCastsThatNeverCame() throws Exception {
		final OldSaveWorld world = new OldSaveWorld();
		world.step(1);
		final CUnit caster = world.game.createUnit(OldSaveWorld.SHAMAN, 0, 400, 400, 0);
		final CUnit near = world.game.createUnit(OldSaveWorld.SOLDIER, 1, 700, 400, 0);
		world.step(100);
		for (int i = 0; i < 20; i++) {
			// Too far away to be reached before the next order comes.
			final CUnit far = world.game.createUnit(OldSaveWorld.SOLDIER, 1, 3500, 3500, 0);
			world.order(caster, "Aslo", OrderIds.slow, far);
			world.step(5);
			world.game.removeUnit(far);
			world.step(1);
		}
		final CAbility slow = caster.getAbilities().stream()
				.filter((ability) -> "Aslo".equals(ability.getAlias().asStringValue())).findFirst().get();
		final Collection<?> stored = ((Map<?, ?>) TestObjects.get(slow, "localStore")).values();
		final long targets = stored.stream().filter((value) -> (value instanceof CUnit) && (value != caster)).count();
		assertTrue(targets <= 1, targets + " targets");

		final int buffs = near.getAbilities().size();
		world.order(caster, "Aslo", OrderIds.slow, near);
		world.step(100);
		assertEquals(buffs + 1, near.getAbilities().size());
	}
}
