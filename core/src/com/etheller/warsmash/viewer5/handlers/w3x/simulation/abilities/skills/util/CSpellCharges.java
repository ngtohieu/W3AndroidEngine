package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** The casts a spell has in store; each one spent comes back after the recharge time, one at a time. */
public final class CSpellCharges {
	private int maximum;
	private float rechargeTime;
	private int charges;
	private int rechargeStartTick;
	private int rechargeEndTick;

	/** Takes the values of a level; the charges a higher one adds are there at once. */
	public void setValues(final int maximum, final float rechargeTime) {
		this.charges = Math.max(0, Math.min(maximum, this.charges + (maximum - this.maximum)));
		this.maximum = maximum;
		this.rechargeTime = rechargeTime;
	}

	/** Whether the spell has charges at all and not just its cooldown. */
	public boolean isUsed() {
		return (this.maximum > 0) && (this.rechargeTime > 0);
	}

	public int getCharges() {
		return this.charges;
	}

	public float getRechargeTime() {
		return this.rechargeTime;
	}

	/** Spends one charge; the time is that of a recharge that starts now. */
	public void spend(final CSimulation game, final float time) {
		if (this.charges == this.maximum) {
			startRecharge(game, time);
		}
		this.charges = Math.max(0, this.charges - 1);
	}

	private void startRecharge(final CSimulation game, final float time) {
		this.rechargeStartTick = game.getGameTurnTick();
		this.rechargeEndTick = this.rechargeStartTick + CTimer.ceilSteps(time);
	}

	public void update(final CSimulation game, final float time) {
		if ((this.charges < this.maximum) && (game.getGameTurnTick() >= this.rechargeEndTick)) {
			this.charges++;
			startRecharge(game, time);
		}
	}

	public void shortenRecharge(final float seconds) {
		this.rechargeEndTick -= CTimer.wholeSteps(seconds);
	}

	public int getRemainingTicks(final CSimulation game) {
		return Math.max(0, this.rechargeEndTick - game.getGameTurnTick());
	}

	public int getLengthTicks() {
		return Math.max(1, this.rechargeEndTick - this.rechargeStartTick);
	}
}
