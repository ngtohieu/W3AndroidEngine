package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellCharges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/** A spell at a point that may have several casts in store. */
public abstract class CAbilityChargedPointSpell extends CAbilityPointTargetSpellBase {
	private final CSpellCharges charges = new CSpellCharges();

	public CAbilityChargedPointSpell(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	protected final void setCharges(final int maximum, final float rechargeTime) {
		this.charges.setValues(maximum, rechargeTime);
	}

	protected final void spendCharge(final CSimulation game, final CUnit caster) {
		if (this.charges.isUsed()) {
			this.charges.spend(game, CUnitBonuses.cooldown(caster, this, this.charges.getRechargeTime()));
		}
	}

	protected final void shortenRecharge(final float seconds) {
		this.charges.shortenRecharge(seconds);
	}

	/** Shown as a number on the button. */
	@Override
	public int getUsesRemaining() {
		return this.charges.isUsed() ? this.charges.getCharges() : super.getUsesRemaining();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (this.charges.isUsed() && (this.charges.getCharges() == 0)) {
			receiver.cooldownNotYetReady(this.charges.getRemainingTicks(game) * WarsmashConstants.SIMULATION_STEP_TIME,
					this.charges.getLengthTicks() * WarsmashConstants.SIMULATION_STEP_TIME);
			return;
		}
		super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.charges.isUsed()) {
			this.charges.update(game, CUnitBonuses.cooldown(unit, this, this.charges.getRechargeTime()));
		}
	}
}
