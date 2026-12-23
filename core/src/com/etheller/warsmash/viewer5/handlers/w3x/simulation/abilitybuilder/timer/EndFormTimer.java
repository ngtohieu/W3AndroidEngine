package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedInstantTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** Ends a timed form whose buff was taken away before the form's time was over. */
public class EndFormTimer extends CTimer {
	private final ABTimedTransformationBuff form;
	private final CUnit unit;
	private final War3ID formTypeId;
	/** The form of an ability without a button, in place of the other. */
	private ABTimedInstantTransformationBuff instantForm;
	private boolean held;

	public EndFormTimer(final ABTimedTransformationBuff form, final CUnit unit, final War3ID formTypeId,
			final float timeLeft) {
		this.form = form;
		this.unit = unit;
		this.formTypeId = formTypeId;
		this.setRepeats(false);
		this.setTimeoutTime(timeLeft);
	}

	public EndFormTimer(final ABTimedInstantTransformationBuff form, final CUnit unit, final War3ID formTypeId,
			final float timeLeft) {
		this((ABTimedTransformationBuff) null, unit, formTypeId, timeLeft);
		this.instantForm = form;
	}

	/** Whether the form is the one the ability gives. */
	public boolean isFormOf(final AbilityBuilderAbility ability) {
		return this.form != null ? this.form.isFormOf(ability) : this.instantForm.isFormOf(ability);
	}

	/** The form, or null for the one of an ability without a button. */
	public ABTimedTransformationBuff getForm() {
		return this.form;
	}

	/** Keeps the time left while the unit is held, as a form's buff does. */
	public void hold(final CSimulation game, final boolean unitHeld) {
		if (unitHeld == this.held) {
			return;
		}
		this.held = unitHeld;
		if (unitHeld) {
			pause(game);
		}
		else {
			resume(game);
		}
	}

	@Override
	public void onFire(final CSimulation game) {
		this.unit.clearFormEndTimer(this);
		endForm(game);
	}

	/** Ends the form if the unit is still in it. */
	public void endForm(final CSimulation game) {
		if (!this.unit.isRemovedFromGame() && this.formTypeId.equals(this.unit.getTypeId())) {
			if (this.form != null) {
				this.form.endFormWithoutBuff(game, this.unit);
			}
			else {
				this.instantForm.endFormWithoutBuff(game, this.unit);
			}
		}
	}
}
