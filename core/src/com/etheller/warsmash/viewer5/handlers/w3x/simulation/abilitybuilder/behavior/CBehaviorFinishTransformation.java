package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler.OnTransformationActions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

public class CBehaviorFinishTransformation implements CBehavior {
	private CUnit sourceUnit;
	private Map<String, Object> localStore;
	private OnTransformationActions actions;
	private CUnit unit;
	private AbilityBuilderAbility ability;
	private CUnitType baseTypeForDuration;
	private CUnitType newType;
	private boolean keepRatios;
	private int visibleOrderId;
	private boolean permanent;
	private float duration;
	private int transformationTickDuration;
	private float altitudeAdjustmentDelay;
	private float altitudeAdjustmentDuration;
	private float landingDelay;

	private boolean immediateLanding;
	private boolean immediateTakeoff;

	private boolean addAlternateTagAfter;

	private boolean takingOff;
	private boolean landing;

	private War3ID buffId;
	private float transformationTime;
	private boolean instantTransformAtDurationEnd;

	private int castStartTick = 0;
	/** False in games saved before a morph went on through a pause; one under way there is known by its start tick. */
	private boolean begunUnpaused = false;
	private boolean transformed = false;

	public CBehaviorFinishTransformation(CUnit sourceUnit, Map<String, Object> localStore, final CUnit unit,
			AbilityBuilderAbility ability, CUnitType newType, final boolean keepRatios, OnTransformationActions actions,
			boolean addAlternateTagAfter, final int visibleOrderId, boolean permanent, float duration,
			float transformationTime, float landingDelay, float altitudeAdjustmentDelay,
			float altitudeAdjustmentDuration, boolean immediateLanding, boolean immediateTakeoff, War3ID buffId,
			CUnitType baseTypeForDuration, boolean instantTransformAtDurationEnd) {
		this.sourceUnit = sourceUnit;
		this.localStore = localStore;
		this.actions = actions;
		this.unit = unit;
		this.ability = ability;
		this.newType = newType;
		this.keepRatios = keepRatios;
		this.visibleOrderId = visibleOrderId;
		this.permanent = permanent;
		this.duration = duration;
		this.transformationTime = transformationTime;
		// Minus one tick, as we need to wait one tick to start this behavior
		this.transformationTickDuration = CTimer.wholeSteps(transformationTime) - 1;
		this.altitudeAdjustmentDelay = altitudeAdjustmentDelay;
		this.altitudeAdjustmentDuration = altitudeAdjustmentDuration;
		this.landingDelay = landingDelay;

		this.immediateLanding = immediateLanding;
		this.immediateTakeoff = immediateTakeoff;

		this.addAlternateTagAfter = addAlternateTagAfter;

		this.buffId = buffId;
		this.baseTypeForDuration = baseTypeForDuration;
		this.instantTransformAtDurationEnd = instantTransformAtDurationEnd;

		this.takingOff = unit.getMovementType() != MovementType.FLY && newType.getMovementType() == MovementType.FLY;
		this.landing = unit.getMovementType() == MovementType.FLY && newType.getMovementType() != MovementType.FLY;

		if (this.landing) {
			this.transformationTickDuration += CTimer.wholeSteps(altitudeAdjustmentDuration);
		}
	}

	@Override
	public CBehavior update(CSimulation game) {
		if (this.transformed) {
			return this.unit.pollNextOrderBehavior(game);
		}
		if (!this.unit.getAbilities().contains(this.ability) && !isStillLeavingForm() && !hasTakenOff()) {
			// The form goes with its ability, on the way into it as well.
			if (this.addAlternateTagAfter && (this.castStartTick != 0)) {
				TransformationHandler.dropMorph(game, this.localStore, this.unit, this.actions);
			}
			this.localStore.remove(ABLocalStoreKeys.PREVIOUSBEHAVIOR);
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, null);
			cleanupInputs();
			return this.unit.pollNextOrderBehavior(game);
		}
		if (this.castStartTick == 0) {
			this.castStartTick = game.getGameTurnTick();
			TransformationHandler.startSlowTransformation(game, localStore, unit, newType, keepRatios, actions, ability,
					addAlternateTagAfter, takingOff, landing, immediateTakeoff, immediateLanding,
					altitudeAdjustmentDelay, landingDelay, altitudeAdjustmentDuration);
		}

		final int ticksSinceCast = game.getGameTurnTick() - this.castStartTick;
		if (ticksSinceCast >= this.transformationTickDuration) {
			TransformationHandler.finishSlowTransformation(game, localStore, unit, newType, keepRatios, actions,
					ability, addAlternateTagAfter, permanent, takingOff);

			startFormTime(game);

			// It is done, whatever the events below do to the unit: a stun in them comes back to this behavior.
			this.transformed = true;
			if (!Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.QUIET_TRANSFORM_EVENTS))) {
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, null);
			}
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, null);
			if (this.unit.getCurrentBehavior() != this) {
				localStore.remove(ABLocalStoreKeys.PREVIOUSBEHAVIOR);
				cleanupInputs();
				return this.unit.getCurrentBehavior();
			}
			CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
			if (this.equals(newBehavior)) {
			}
			localStore.remove(ABLocalStoreKeys.PREVIOUSBEHAVIOR);
			if (newBehavior != null) {
				localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
				cleanupInputs();
				return newBehavior;
			}
			cleanupInputs();
			if (this.unit.isPaused() && !this.unit.getOrderQueue().isEmpty()) {
				// The next order may cast or attack as it begins, so it waits for the end of the pause.
				return this;
			}
			return this.unit.pollNextOrderBehavior(game);
		}
		return this;
	}

	/** On the way back a unit that lost the ability, but not the form, still has to get its own type. */
	private boolean isStillLeavingForm() {
		return !this.addAlternateTagAfter && this.unit.getTypeId()
				.equals(this.ability.getLevelData().get(this.ability.getLevel() - 1).getUnitId());
	}

	/** A unit that rises has its new type from the start, and that type need not have the ability. */
	private boolean hasTakenOff() {
		return this.takingOff && (this.castStartTick != 0) && this.unit.getTypeId().equals(this.newType.getTypeId());
	}

	private void startFormTime(final CSimulation game) {
		if (instantTransformAtDurationEnd) {
			TransformationHandler.createInstantTransformBackBuff(game, sourceUnit, localStore, unit, baseTypeForDuration,
					keepRatios, actions.createUntransformActions(), ability, buffId, addAlternateTagAfter,
					transformationTime, duration, permanent);
		} else {
			TransformationHandler.createSlowTransformBackBuff(game, sourceUnit, localStore, unit, baseTypeForDuration,
					keepRatios, actions.createUntransformActions(), ability, buffId, addAlternateTagAfter,
					transformationTime, duration, permanent, takingOff, landing, immediateTakeoff, immediateLanding,
					altitudeAdjustmentDelay, landingDelay, altitudeAdjustmentDuration);
		}
	}

	private void cleanupInputs() {
		if (this.ability instanceof AbilityBuilderActiveAbility) {
			((AbilityBuilderActiveAbility) this.ability).cleanupInputs(this.actions.getCastId());
		}
	}

	public boolean isTransformingBy(final AbilityBuilderAbility transformAbility) {
		return this.ability == transformAbility;
	}

	/** Whether the morph was under way before its unit was paused and is not done yet. */
	public boolean isUnderWayBeforePause() {
		return !this.transformed && (this.begunUnpaused || (this.castStartTick != 0));
	}

	@Override
	public void begin(CSimulation game) {
		this.begunUnpaused = !this.unit.isPaused();
	}

	@Override
	public void end(CSimulation game, boolean interrupted) {
		if (interrupted && this.unit.isDead() && this.takingOff && (this.castStartTick != 0)) {
			// It has the form already, so it dies in it as after the morph.
			startFormTime(game);
		}
		else if (interrupted && this.unit.isDead() && !this.transformed && (this.castStartTick != 0)
				&& !this.actions.isKeepsType()
				&& (this.newType.getStartFlyHeight() != this.unit.getUnitType().getStartFlyHeight())) {
			// It has the height of the form already, but not its type.
			this.unit.setDiedBetweenHeights();
		}
	}

	@Override
	public int getHighlightOrderId() {
		return visibleOrderId;
	}

	@Override
	public boolean interruptable() {
		return false;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.SPELL;
	}

}
