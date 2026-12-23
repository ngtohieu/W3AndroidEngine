package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * The interface of one player asks an ability again and again whether it could be cast, and at what: that takes no ids
 * and no random numbers, which the other players' games would not take.
 */
class AbilityCheckQuietTest {
	private int drawn;

	@Test
	void askingAnAbilityTakesNoIdsAndNoRandomNumbers() {
		final BuilderBench bench = new BuilderBench();
		TestObjects.set(bench.game, "seededRandom", new Random(1) {
			@Override
			protected int next(final int bits) {
				AbilityCheckQuietTest.this.drawn++;
				return super.next(bits);
			}
		});
		// some look up the type of an ability they give; this game knows none
		final CAbilityData noTypes = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(noTypes, "aliasToAbilityType", new HashMap<>());
		TestObjects.set(noTypes, "abilityData", new WarcraftData((WorldEditStrings) null));
		final BuilderBench.BenchUnit other = bench.unit(200, 100);
		TestObjects.set(bench.game, "abilityData", noTypes);
		final List<String> changed = new ArrayList<>();
		int asked = 0;
		for (final String id : BuilderBench.ids()) {
			final BuilderBench.BenchUnit caster = bench.unit(100, 100);
			final CAbility ability = bench.realAbility(id, caster, 1, "1", "1", "1", "1", "1", "1", "1", "1", "1");
			if (ability instanceof AbilityBuilderActiveAbility) {
				final List<Object> before = state(bench);
				ask(bench, caster, other, ability, ((AbilityBuilderActiveAbility) ability).getBaseOrderId());
				asked++;
				if (!before.equals(state(bench))) {
					changed.add(id);
				}
			}
		}
		assertEquals("[]", changed.toString());
		assertTrue(asked > 100, "only " + asked + " asked");
	}

	private List<Object> state(final BuilderBench bench) {
		final HandleIdAllocator handles = bench.game.getHandleIdAllocator();
		return Arrays.asList(handles.getNextId(), handles.getNextHandleId(), handles.getFreeHandleIdCount(),
				this.drawn);
	}

	private static void ask(final BuilderBench bench, final BuilderBench.BenchUnit caster,
			final CWidget other, final CAbility ability, final int order) {
		ability.checkCanUse(bench.game, caster, 0, order, false, new BooleanAbilityActivationReceiver());
		ability.checkCanTargetNoTarget(bench.game, caster, 0, order, false,
				new BooleanAbilityTargetCheckReceiver<Void>());
		ability.checkCanTarget(bench.game, caster, 0, order, false, new AbilityPointTarget(300, 300),
				new BooleanAbilityTargetCheckReceiver<AbilityPointTarget>());
		for (final CWidget target : new CWidget[] { caster, other }) {
			ability.checkCanTarget(bench.game, caster, 0, order, false, target,
					new BooleanAbilityTargetCheckReceiver<CWidget>());
		}
	}
}
