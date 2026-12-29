package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CBuffHolyFire extends CBuffStatChanges {
	private final CAbilityHolyFire ability;
	private final CUnit caster;
	private int nextBurnTick;

	public CBuffHolyFire(final int handleId, final War3ID alias, final float duration, final CAbilityHolyFire ability,
			final CUnit caster) {
		super(handleId, alias, duration, false, new CStatChanges());
		this.ability = ability;
		this.caster = caster;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		planBurn(game);
	}

	private void planBurn(final CSimulation game) {
		this.nextBurnTick = game.getGameTurnTick() + Math.max(1, CTimer.ceilSteps(this.ability.getBurnInterval()));
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (game.getGameTurnTick() >= this.nextBurnTick) {
			planBurn(game);
			this.ability.burn(game, this.caster, unit);
			if (unit.isDead()) {
				return;
			}
		}
		super.onTick(game, unit);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		super.onDeath(game, unit);
		this.ability.onBurningDeath(game, this.caster, unit);
	}
}
