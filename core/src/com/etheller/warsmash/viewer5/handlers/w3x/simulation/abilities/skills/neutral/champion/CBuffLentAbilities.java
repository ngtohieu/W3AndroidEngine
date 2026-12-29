package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;

/** The unit has the abilities as long as the buff. */
public class CBuffLentAbilities extends CBuffStatChanges {
	private final List<War3ID> abilityIds;
	private final List<CAbility> abilities = new ArrayList<>();

	public CBuffLentAbilities(final int handleId, final War3ID alias, final float duration,
			final List<War3ID> abilityIds) {
		super(handleId, alias, duration, true, new CStatChanges());
		this.abilityIds = abilityIds;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		for (final War3ID abilityId : this.abilityIds) {
			final CAbility ability = game.getAbilityData().createAbility(abilityId,
					game.getHandleIdAllocator().createId());
			// The buff stands for them all.
			ability.setIconShowing(false);
			this.abilities.add(ability);
			unit.add(game, ability);
		}
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : this.abilities) {
			unit.remove(game, ability);
		}
		this.abilities.clear();
	}
}
