package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler.OnTransformationActions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.DelayInstantTransformationTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.EndFormTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

public class ABTimedInstantTransformationBuff extends ABGenericTimedBuff {

	private OnTransformationActions actions;
	private AbilityBuilderPassiveAbility abil;
	private CUnitType targetType;
	private boolean keepRatios;
	private boolean addAlternateTagAfter;
	private boolean perm;
	private float dur;
	private float transTime;
	private boolean formReleased;
	private float formTimeLeft;

	public ABTimedInstantTransformationBuff(int handleId, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, OnTransformationActions actions, War3ID alias, float duration,
			AbilityBuilderPassiveAbility ability, CUnitType newType, final boolean keepRatios,
			boolean addAlternateTagAfter, boolean permanent, float transformationDuration) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, true, false, true, false);
		this.setIconShowing(false);
		this.actions = actions;
		this.abil = ability;
		this.targetType = newType;
		this.keepRatios = keepRatios;
		this.addAlternateTagAfter = addAlternateTagAfter;
		this.perm = permanent;
		this.dur = transformationDuration;
	}

	@Override
	protected void onBuffAdd(CSimulation game, CUnit unit) {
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

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.formTimeLeft = getDurationRemaining(game, unit);
		super.onRemove(game, unit);
	}

	/** The form has its own time: taken away early, the buff leaves the unit in it until that time is over. */
	@Override
	protected void onBuffRemove(CSimulation game, CUnit unit) {
		if (this.formReleased || unit.isDead() || unit.isRemovedFromGame() || unit.isIllusion()) {
			return;
		}
		this.formReleased = true;
		unit.setFormEndTimer(game, new EndFormTimer(this, unit, unit.getTypeId(), Math.max(this.formTimeLeft, 0)));
	}

	/** The time of a form whose buff was taken away before is over. */
	public void endFormWithoutBuff(final CSimulation game, final CUnit unit) {
		if (!unit.isDead()) {
			onBuffExpire(game, unit);
		}
		else if (unit.isHero()) {
			leaveDeadHeroForm(game, unit);
		}
	}

	private void leaveDeadHeroForm(final CSimulation game, final CUnit unit) {
		TransformationHandler.instantTransformation(game, localStore, unit, targetType, keepRatios, actions, abil,
				addAlternateTagAfter, perm, true);
	}

	@Override
	public void onDeath(CSimulation game, CUnit unit) {
		if (unit.isHero()) {
			leaveDeadHeroForm(game, unit);
			unit.remove(game, this);
		}
	}

	@Override
	protected void onBuffExpire(CSimulation game, CUnit unit) {
		releaseForm();
		unit.setFormChangingBack(new EndFormTimer(this, unit, unit.getTypeId(), 0));
		if (dur > 0) {
			TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
			unit.startFormWayBack(game, new DelayInstantTransformationTimer(game, sourceUnit, localStore, unit, actions,
					addAlternateTagAfter, dur, null, targetType, keepRatios, abil, null, dur, 0, perm));
		} else {
			TransformationHandler.instantTransformation(game, localStore, unit, targetType, keepRatios, actions, abil,
					addAlternateTagAfter, perm, true);
		}
		unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.abil, null);
		unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.abil, null);
	}

}
