package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityManaBurn;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.GetInstantTransformationBuffVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedInstantTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.AltitudeAdjustmentTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.DelayTimerTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.TransformationMorphAnimationTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class TransformationHandler {
	private static final War3ID EVASION = War3ID.fromString("AEev");

	public static void setUnitID(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final CUnitType newType, final boolean keepRatios, final boolean addAlternateTagAfter,
			final OnTransformationActions actions, final CAbility ability) {
		setUnitID(game, localStore, unit, newType, keepRatios, addAlternateTagAfter, actions, ability, false);
	}

	public static void setUnitID(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final CUnitType newType, final boolean keepRatios, final boolean addAlternateTagAfter,
			final OnTransformationActions actions, final CAbility ability, final boolean updateArt) {
		final CPlayer pl = game.getPlayer(unit.getPlayerIndex());
		if (actions != null) {
			pl.setGold(Math.max(pl.getGold() - actions.goldCost, 0));
			pl.setLumber(Math.max(pl.getLumber() - actions.lumberCost, 0));

			if (!addAlternateTagAfter) {
				runUntransformActions(game, localStore, unit, actions);
			}
		}

		final boolean wasFlying = unit.getMovementType() == MovementType.FLY;
		unit.setTypeId(game, newType.getTypeId(), keepRatios, updateArt);
		if (wasFlying && (unit.getMovementType() != MovementType.FLY) && game.getGameplayConstants().isMorphLandClosest()) {
			unit.landOnClosestGround(game, newType.getCollisionSize());
		}
		if ((unit.getHeroData() != null) && game.getGameplayConstants().isMorphAlternateDisable()) {
			switchSkillsOfForm(game, unit, addAlternateTagAfter);
		}
		if (!addAlternateTagAfter && (ability instanceof AbilityBuilderActiveAbility)
				&& ((AbilityBuilderActiveAbility) ability).isToggleOn()) {
			// Switched on again in the form on the way back, by the end of a spell that held it or a new level.
			((AbilityBuilderActiveAbility) ability).deactivate(game, unit);
		}
		if (countsFood(unit)) {
			game.getPlayer(unit.getPlayerIndex()).setUnitFoodUsed(unit, unit.isIllusion() ? 0 : newType.getFoodUsed());
		}
		if (countsFood(unit)) {
			game.getPlayer(unit.getPlayerIndex()).setUnitFoodMade(unit, unit.isIllusion() ? 0 : newType.getFoodMade());
		}
		if (addAlternateTagAfter) {
			if (unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE)) {
				unit.getUnitAnimationListener().forceResetCurrentAnimation();
			}
		} else {
			if (unit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.ALTERNATE)) {
				unit.getUnitAnimationListener().forceResetCurrentAnimation();
			}
		}
		game.unitSoundEffectEvent(unit, ability.getAlias());

		if (addAlternateTagAfter && (actions != null)) {
			if (actions.onTransformActions != null) {
				for (final ABAction action : actions.onTransformActions) {
					action.runAction(game, unit, localStore, actions.castId);
				}
			}
		}
	}

	/**
	 * A trigger may have killed or removed the unit in the middle of the change: it has given its food back. One that
	 * reincarnates still has its food.
	 */
	private static boolean countsFood(final CUnit unit) {
		return !unit.isRemovalPending() && !unit.isRemovedFromGame()
				&& (!unit.isDead() || (unit.getFoodUsed() != 0) || (unit.getFoodMade() != 0));
	}

	private static void switchSkillsOfForm(final CSimulation game, final CUnit hero, final boolean off) {
		for (final CAbility ability : new ArrayList<>(hero.getAbilities())) {
			final boolean immolation = ability instanceof CAbilityImmolation;
			if (immolation || (ability instanceof CAbilityManaBurn) || EVASION.equals(ability.getCode())) {
				if (off && immolation && ((CAbilityImmolation) ability).isToggleOn()) {
					((CAbilityImmolation) ability).deactivate(game, hero);
				}
				ability.setDisabled(off, CAbilityDisableType.TRANSFORMATION);
			}
		}
		hero.checkDisabledAbilities(game, off);
	}

	private static void runUntransformActions(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit, final OnTransformationActions actions) {
		if (actions.onUntransformActions != null) {
			for (final ABAction action : actions.onUntransformActions) {
				action.runAction(game, unit, localStore, actions.castId);
			}
		}
	}

	public static void playMorphAnimation(final CUnit unit, final boolean addAlternateTagAfter) {
		if (addAlternateTagAfter) {
			unit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.ALTERNATE);
			unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.MORPH, SequenceUtils.EMPTY, 1.0f, true);
		} else {
			unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.MORPH, EnumSet.of(SecondaryTag.ALTERNATE),
					1.0f, true);
		}
		unit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND,
				addAlternateTagAfter ? EnumSet.of(SecondaryTag.ALTERNATE) : SequenceUtils.EMPTY, true);
		if (addAlternateTagAfter) {
			unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE);
		} else {
			unit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.ALTERNATE);
		}
	}

	public static void setTags(final CUnit unit, final boolean addAlternateTagAfter) {
		if (addAlternateTagAfter) {
			unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE);
		} else {
			unit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.ALTERNATE);
		}
		unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND,
				addAlternateTagAfter ? EnumSet.of(SecondaryTag.ALTERNATE) : SequenceUtils.EMPTY, 1.0f, true);
	}

	public static void beginTakingOff(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final CAbility ability, final boolean addAlternateTagAfter, final boolean immediateTakeoff,
			final float altitudeAdjustmentDelay, final float altitudeAdjustmentDuration) {
		CTimer timer = (CTimer) localStore.get(ABLocalStoreKeys.ACTIVE_ALTITUDE_ADJUSTMENT);
		if (timer != null) {
			game.unregisterTimer(timer);
		}
		timer = (new DelayTimerTimer(
				new AltitudeAdjustmentTimer(game, unit, newType.getDefaultFlyingHeight(), altitudeAdjustmentDuration),
				localStore, altitudeAdjustmentDelay));
		timer.start(game);
		localStore.put(ABLocalStoreKeys.ACTIVE_ALTITUDE_ADJUSTMENT, timer);
		TransformationHandler.setUnitID(game, localStore, unit, newType, keepRatios, addAlternateTagAfter, actions,
				ability);
		if (immediateTakeoff) {
			TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
		} else {
			final CTimer t2 = new TransformationMorphAnimationTimer(game, unit, addAlternateTagAfter,
					altitudeAdjustmentDelay);
			t2.start(game);
			localStore.put(ABLocalStoreKeys.WAITING_ANIMATION, t2);
		}
	}

	public static void beginLanding(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final CUnitType newType, final boolean addAlternateTagAfter, final boolean immediateLanding,
			final float landingDelay, final float altitudeAdjustmentDuration) {
		unit.setFacing(225);
		if (game.getGameplayConstants().isMorphLandClosest()) {
			unit.landOnClosestGround(game, newType.getCollisionSize());
		}
		if (immediateLanding) {
			TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
		} else {
			final CTimer timer = new TransformationMorphAnimationTimer(game, unit, addAlternateTagAfter, landingDelay);
			timer.start(game);
			localStore.put(ABLocalStoreKeys.WAITING_ANIMATION, timer);
		}
		CTimer timer = (CTimer) localStore.get(ABLocalStoreKeys.ACTIVE_ALTITUDE_ADJUSTMENT);
		if (timer != null) {
			game.unregisterTimer(timer);
		}
		timer = new AltitudeAdjustmentTimer(game, unit, newType.getDefaultFlyingHeight(), altitudeAdjustmentDuration);
		timer.start(game);
		localStore.put(ABLocalStoreKeys.ACTIVE_ALTITUDE_ADJUSTMENT, timer);
	}

	public static void startSlowTransformation(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final CAbility ability, final boolean addAlternateTagAfter, final boolean takingOff, final boolean landing,
			final boolean immediateTakeoff, final boolean immediateLanding, final float altitudeAdjustmentDelay,
			final float landingDelay, final float altitudeAdjustmentDuration) {
		final CTimer timer = (CTimer) localStore.get(ABLocalStoreKeys.WAITING_ANIMATION);
		if (timer != null) {
			game.unregisterTimer(timer);
		}
		unit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND,
				addAlternateTagAfter ? SequenceUtils.EMPTY : EnumSet.of(SecondaryTag.ALTERNATE), true);
		if (takingOff || landing) {

			if (takingOff) {
				TransformationHandler.beginTakingOff(game, localStore, unit, newType, keepRatios, actions, ability,
						addAlternateTagAfter, immediateTakeoff, altitudeAdjustmentDelay, altitudeAdjustmentDuration);
			}

			if (landing) {
				TransformationHandler.beginLanding(game, localStore, unit, newType, addAlternateTagAfter,
						immediateLanding, landingDelay, altitudeAdjustmentDuration);
			}
		} else {
			TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
		}
	}

	public static void finishSlowTransformation(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final AbilityBuilderAbility ability, final boolean addAlternateTagAfter, final boolean permanent,
			final boolean takingOff) {
		if (!takingOff) {
			// A landing unit is brought down by its altitude timer, which may outlast the change of form.
			final boolean landing = (unit.getMovementType() == MovementType.FLY)
					&& (newType.getMovementType() != MovementType.FLY);
			TransformationHandler.setUnitID(game, localStore, unit, newType, keepRatios, addAlternateTagAfter, actions,
					ability, !landing);
		}
		if (permanent) {
			unit.remove(game, ability);
		}
	}

	public static void instantTransformation(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final AbilityBuilderAbility ability, final boolean addAlternateTagAfter, final boolean permanent,
			final boolean playMorph) {
		if (newType.getTypeId().equals(unit.getTypeId())) {
			if (!addAlternateTagAfter && (actions != null)) {
				// The end of another form has given the unit its type back; what this one gave goes now.
				runUntransformActions(game, localStore, unit, actions);
			}
			return;
		}
		// The form's own height replaces the old one: a hover or flying form rises to its height at once, a walking
		// form comes down, and a rise or landing still under way is dropped.
		dropHeightChange(game, localStore, unit);
		setUnitID(game, localStore, unit, newType, keepRatios, addAlternateTagAfter, actions, ability, true);
		if (playMorph) {
			TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
		}
		if (permanent) {
			unit.remove(game, ability);
		}
	}

	/** Ends a rise or landing to a form: the unit has the height of its type. */
	public static void dropHeightChange(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit) {
		final CTimer altitudeAdjustment = (CTimer) localStore.remove(ABLocalStoreKeys.ACTIVE_ALTITUDE_ADJUSTMENT);
		if (altitudeAdjustment != null) {
			game.unregisterTimer(altitudeAdjustment);
			unit.setFlyHeight(unit.getUnitType().getDefaultFlyingHeight());
		}
	}

	/** Takes away the buff of the ability's timed form from a unit that is back in its own form already. */
	public static void dropTimedForm(final CSimulation game, final CUnit unit, final AbilityBuilderAbility form) {
		for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
			if ((ability instanceof ABTimedTransformationBuff) && ((ABTimedTransformationBuff) ability).isFormOf(form)) {
				((ABTimedTransformationBuff) ability).releaseForm();
				unit.remove(game, (ABTimedTransformationBuff) ability);
			}
			else if ((ability instanceof ABTimedInstantTransformationBuff)
					&& ((ABTimedInstantTransformationBuff) ability).isFormOf(form)) {
				((ABTimedInstantTransformationBuff) ability).releaseForm();
				unit.remove(game, ability);
			}
		}
		unit.dropFormEndTimer(game, form);
	}

	public static void createSlowTransformBackBuff(final CSimulation game, CUnit sourceUnit, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final AbilityBuilderAbility ability, final War3ID buffId, final boolean addAlternateTagAfter,
			final float transformationTime, final float duration, final boolean permanent, final boolean takingOff,
			final boolean landing, final boolean immediateTakeoff, final boolean immediateLanding,
			final float altitudeAdjustmentDelay, final float landingDelay, final float altitudeAdjustmentDuration) {
		if (addAlternateTagAfter && (duration > 0)) {
			unit.dropFormEndTimer(game, ability);
			unit.add(game,
					new ABTimedTransformationBuff(game.getHandleIdAllocator().createId(), localStore, ability, sourceUnit, actions,
							buffId == null ? ability.getAlias() : buffId, duration, ability, newType, keepRatios,
							!addAlternateTagAfter, permanent, duration, transformationTime, landingDelay,
							altitudeAdjustmentDelay, altitudeAdjustmentDuration, immediateLanding, immediateTakeoff));
		}
	}

	public static void createInstantTransformBackBuff(final CSimulation game, CUnit sourceUnit, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final AbilityBuilderAbility ability, final War3ID buffId, final boolean addAlternateTagAfter,
			final float transformationTime, final float duration, final boolean permanent) {
		if (addAlternateTagAfter && (duration > 0)) {
			unit.dropFormEndTimer(game, ability);
			final ABBuff thebuff = ability.visit(
					new GetInstantTransformationBuffVisitor().reset(game, sourceUnit, localStore, newType, keepRatios,
							actions, buffId, addAlternateTagAfter, transformationTime, duration, permanent));
			if (thebuff != null) {
				unit.add(game, thebuff);
			}
		}
	}

	public static class OnTransformationActions {
		private int goldCost;
		private int lumberCost;
		private Integer foodCost;
		private List<ABAction> onTransformActions;
		private List<ABAction> onUntransformActions;
		private int castId;

		public OnTransformationActions(final List<ABAction> onUntransformActions, int castId) {
			this.onUntransformActions = onUntransformActions;
			this.castId = castId;
		}

		public OnTransformationActions(final int goldCost, final int lumberCost, final Integer foodCost,
				final List<ABAction> onTransformActions, final List<ABAction> onUntransformActions, int castId) {
			this.goldCost = goldCost;
			this.lumberCost = lumberCost;
			this.foodCost = foodCost;
			this.onTransformActions = onTransformActions;
			this.onUntransformActions = onUntransformActions;
			this.castId = castId;
		}

		public OnTransformationActions createUntransformActions() {
			return new OnTransformationActions(-this.goldCost, -this.lumberCost,
					this.foodCost != null ? -this.foodCost : null, null, this.onUntransformActions, this.castId);
		}

		public int getCastId() {
			return this.castId;
		}
	}

}
