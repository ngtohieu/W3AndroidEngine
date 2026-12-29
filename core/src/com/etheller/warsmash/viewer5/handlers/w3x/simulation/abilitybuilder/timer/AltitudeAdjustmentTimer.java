package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class AltitudeAdjustmentTimer extends CTimer {
	private CUnit unit;
	private float heightInc;
	private float targetHeight;
	private int durTicks;
	private int endTick = 0;
	/** Another height was set: it never goes on, also when its start is still to come. */
	private boolean dropped = false;

	public AltitudeAdjustmentTimer(CSimulation game, CUnit unit, float targetHeight, float duration) {
		super();
		this.unit = unit;
		this.targetHeight = targetHeight;
		durTicks = wholeSteps(duration);
		if (durTicks == 0) {
			durTicks = 1;
		}
		this.heightInc = (targetHeight - unit.getFlyHeight()) / durTicks;
		if (durTicks > 1) {
			this.setRepeats(true);
		}
		this.setTimeoutTime(0f);
	}
	
	@Override
	public void start(CSimulation game) {
		if (this.dropped) {
			return;
		}
		if (endTick == 0) {
			this.endTick = game.getGameTurnTick() + durTicks - 1;
		}
		super.start(game);
	}

	public void onFire(CSimulation game) {
		if (this.unit.isDead()) {
			this.unit.setDiedBetweenHeights();
			this.unit.endFormHeightChange();
			this.setRepeats(false);
			return;
		}
		this.unit.setFlyHeight(this.unit.getFlyHeight() + this.heightInc);
		if (!isRepeats()) {
			// a repeating timer fires once more after it is told not to
			this.unit.endFormHeightChange();
		}
		if(game.getGameTurnTick() >= endTick) {
			this.setRepeats(false);
		}
	}

	public void drop(final CSimulation game) {
		this.dropped = true;
		game.unregisterTimer(this);
	}

	public float getTargetHeight() {
		return this.targetHeight;
	}
	
}
