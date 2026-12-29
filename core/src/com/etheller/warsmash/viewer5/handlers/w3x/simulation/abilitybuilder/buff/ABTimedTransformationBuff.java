package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorFinishTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.COrderStartTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler.OnTransformationActions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialConfigFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.DelayInstantTransformationTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.EndFormTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

public class ABTimedTransformationBuff extends ABGenericTimedBuff {

	private OnTransformationActions actions;
	private AbilityBuilderAbility abil;
	private CUnitType targetType;
	private boolean keepRatios;
	private boolean addAlternateTagAfter;
	private boolean perm;
	private boolean formReleased;
	private float formTimeLeft;
	private float dur;
	private float transTime;
	private float landTime;
	private float atlAdDelay;
	private float altAdTime;
	private boolean imLand;
	private boolean imTakeOff;
	private boolean instantTransformation;
	private War3ID formTypeId;
	/** The timed form this one was taken in, to which the unit goes back as long as that one lasts. */
	private ABTimedTransformationBuff formBefore;
	private boolean over;

	public ABTimedTransformationBuff(int handleId, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, OnTransformationActions actions, War3ID alias, float duration,
			AbilityBuilderAbility ability, CUnitType newType, final boolean keepRatios, boolean addAlternateTagAfter,
			boolean permanent, float transformationDuration, float transformationTime, float landingDelay,
			float altitudeAdjustmentDelay, float altitudeAdjustmentDuration, boolean immediateLanding,
			boolean immediateTakeoff) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, true, false, true, false);
		this.setIconShowing(false);
		this.actions = actions;
		this.abil = ability;
		this.targetType = newType;
		this.keepRatios = keepRatios;
		this.addAlternateTagAfter = addAlternateTagAfter;
		this.perm = permanent;
		this.dur = transformationDuration;
		this.transTime = transformationTime;
		this.landTime = landingDelay;
		this.atlAdDelay = altitudeAdjustmentDelay;
		this.altAdTime = altitudeAdjustmentDuration;
		this.imLand = immediateLanding;
		this.imTakeOff = immediateTakeoff;
		this.instantTransformation = false;
	}

	public ABTimedTransformationBuff(int handleId, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, OnTransformationActions actions, War3ID alias, float duration,
			AbilityBuilderAbility ability, CUnitType newType, final boolean keepRatios, boolean addAlternateTagAfter,
			boolean permanent, float transformationDuration) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, true, false, true, false);
		this.setIconShowing(false);
		this.actions = actions;
		this.abil = ability;
		this.targetType = newType;
		this.keepRatios = keepRatios;
		this.addAlternateTagAfter = addAlternateTagAfter;
		this.perm = permanent;
		this.dur = transformationDuration;
		this.instantTransformation = true;
	}

	@Override
	protected void onBuffAdd(CSimulation game, CUnit unit) {
		this.formTypeId = unit.getTypeId();
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof ABTimedTransformationBuff) && (ability != this)) {
				takenIn((ABTimedTransformationBuff) ability);
			}
		}
		// That form's time may have ended while the unit was on its way into this one.
		if ((this.formBefore == null) && (unit.getFormChangingBack() != null)) {
			takenIn(unit.getFormChangingBack().getForm());
		}
	}

	private void takenIn(final ABTimedTransformationBuff form) {
		if ((form != null) && this.targetType.getTypeId().equals(form.formTypeId)) {
			this.formBefore = form;
		}
	}

	/** The time of a form stands still under Polymorph and Hex; the unit does not leave the form. */
	@Override
	protected boolean isTimeHeld(final CUnit unit) {
		return unit.isUnitType(CUnitTypeJass.POLYMORPHED);
	}

	/** Leaves the form to whoever takes the buff away: the unit is changed back, or changing back, already. */
	public void releaseForm() {
		this.formReleased = true;
	}

	/** Whether the form is the one the ability gives. */
	public boolean isFormOf(final AbilityBuilderAbility ability) {
		return this.abil == ability;
	}

	public War3ID getFormTypeId() {
		return this.formTypeId;
	}

	/** The type the unit has again when it leaves the form. */
	public CUnitType getTypeAfterForm() {
		return (this.formBefore != null) && this.formBefore.over ? this.formBefore.getTypeAfterForm() : this.targetType;
	}

	/** Puts the unit back in its own form at once. */
	public void leaveForm(final CSimulation game, final CUnit unit, final boolean playMorph) {
		this.formReleased = true;
		this.over = true;
		TransformationHandler.instantTransformation(game, localStore, unit, getTypeAfterForm(), keepRatios, actions, abil,
				addAlternateTagAfter, perm, playMorph);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.formTimeLeft = getDurationRemaining(game, unit);
		super.onRemove(game, unit);
	}

	// Measured on 1.29: when something else than its end takes the buff away (a script that strips the unit of its buffs),
	// Metamorphosis ends with it at once, and the form of Chemical Rage lasts for the rest of its time without the buff.
	@Override
	protected void onBuffRemove(CSimulation game, CUnit unit) {
		// An illusion has no time of its own for the form it was made in: it keeps it.
		if (this.formReleased || unit.isDead() || unit.isRemovedFromGame() || unit.isIllusion()) {
			return;
		}
		final AbilityBuilderSpecialConfigFields fields = this.abil.getConfig().getSpecialFields();
		if ((fields != null) && (fields.getFormEndsWithBuff() != null)
				&& fields.getFormEndsWithBuff().callback(game, unit, this.localStore, 0)) {
			leaveForm(game, unit, false);
		}
		else {
			this.formReleased = true;
			unit.setFormEndTimer(game,
					new EndFormTimer(this, unit, unit.getTypeId(), Math.max(this.formTimeLeft, 0)));
		}
	}

	/** The time of a form whose buff was taken away before is over. */
	public void endFormWithoutBuff(final CSimulation game, final CUnit unit) {
		if (unit.isDead()) {
			unit.keepFormUntilRevived(this);
		}
		else {
			onBuffExpire(game, unit);
		}
	}

	@Override
	public void onDeath(CSimulation game, CUnit unit) {
		// Measured on 1.29: the buff ends with the hero, which dies and lies in its form until it is revived. Another unit
		// (Militia) dies in its form and turns into the corpse of its own type.
		unit.keepFormUntilRevived(this);
		releaseForm();
		unit.remove(game, this);
	}

	@Override
	protected void onBuffExpire(CSimulation game, CUnit unit) {
		releaseForm();
		this.over = true;
		final CUnitType typeAfterForm = getTypeAfterForm();
		unit.setFormChangingBack(new EndFormTimer(this, unit, unit.getTypeId(), 0));
		int visibleOrderId = -1;
		int transformId = -1;
		if (abil instanceof AbilityBuilderActiveAbility) {
			AbilityBuilderActiveAbility actabil = (AbilityBuilderActiveAbility) abil;
			if (actabil.isToggleOn()) {
				actabil.deactivate(game, unit);
			}
			visibleOrderId = addAlternateTagAfter ? actabil.getBaseOrderId() : actabil.getOffOrderId();
			transformId = actabil.getBaseOrderId();
		}
		else if (abil.getConfig().getCastId() != null) {
			// The egg of a phoenix has no order to give, but its change is told as one.
			transformId = OrderIdUtils.getOrderId(abil.getConfig().getCastId());
		}
		final boolean quiet = Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.QUIET_TRANSFORM_EVENTS));
		if (!quiet) {
			unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this.abil, null);
			unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.abil, null);
		}
		unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this.abil, null);
		if (instantTransformation) {
			if (dur > 0) {
				if (!actions.isKeepsType()) {
					TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
				}
				unit.startFormWayBack(game, new DelayInstantTransformationTimer(game, sourceUnit, localStore, unit, actions,
						addAlternateTagAfter, dur, null, typeAfterForm, keepRatios, abil, null, dur, 0, perm));
			} else {
				TransformationHandler.instantTransformation(game, localStore, unit, typeAfterForm, keepRatios, actions,
						abil, addAlternateTagAfter, perm, true);
			}
			if (!quiet) {
				unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.abil, null);
				unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.abil, null);
			}
		} else {
			this.localStore.put(ABLocalStoreKeys.PREVIOUSBEHAVIOR, unit.getCurrentBehavior());
			unit.order(game, new COrderStartTransformation(
					new CBehaviorFinishTransformation(sourceUnit, localStore, unit, abil, typeAfterForm, keepRatios,
							actions, addAlternateTagAfter, visibleOrderId, perm, dur, transTime, landTime, atlAdDelay,
							altAdTime, imLand, imTakeOff, this.getAlias(), typeAfterForm, instantTransformation),
					transformId), false);
		}
	}

}
