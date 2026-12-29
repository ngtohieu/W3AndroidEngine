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
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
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
		if ((actions != null) && actions.keepsType) {
			switchBonuses(game, localStore, unit, addAlternateTagAfter, actions);
			return;
		}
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

	private static void switchBonuses(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final boolean on, final OnTransformationActions actions) {
		if (!on) {
			dropBonuses(game, localStore, unit, actions.onUntransformActions, actions.castId);
		}
		else if ((localStore.put(ABLocalStoreKeys.FORMWITHOUTTYPE, true) == null) && (actions.onTransformActions != null)) {
			runActions(game, localStore, unit, actions.onTransformActions, actions.castId);
		}
	}

	/** Takes what the form gave from a unit that kept its type; false if it has nothing of the form. */
	public static boolean dropBonuses(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final List<ABAction> onUntransformActions, final int castId) {
		if (localStore.remove(ABLocalStoreKeys.FORMWITHOUTTYPE) == null) {
			return false;
		}
		if (onUntransformActions != null) {
			runActions(game, localStore, unit, onUntransformActions, castId);
		}
		return true;
	}

	private static void runActions(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final List<ABAction> actions, final int castId) {
		for (final ABAction action : actions) {
			action.runAction(game, unit, localStore, castId);
		}
	}

	/** The type a unit has when none of its timed forms is left. */
	public static War3ID getOwnTypeId(final CUnit unit) {
		War3ID typeId = unit.getTypeId();
		// Forms taken in each other may name each other as the type before.
		for (int i = unit.getAbilities().size(); i >= 0; i--) {
			final ABTimedTransformationBuff form = formOfType(unit, typeId);
			if (form == null) {
				break;
			}
			typeId = form.getTypeAfterForm().getTypeId();
		}
		return typeId;
	}

	private static ABTimedTransformationBuff formOfType(final CUnit unit, final War3ID typeId) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof ABTimedTransformationBuff)
					&& typeId.equals(((ABTimedTransformationBuff) ability).getFormTypeId())) {
				return (ABTimedTransformationBuff) ability;
			}
		}
		final ABTimedTransformationBuff left = unit.getFormWithoutBuff();
		return (left != null) && typeId.equals(left.getFormTypeId()) ? left : null;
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
			runActions(game, localStore, unit, actions.onUntransformActions, actions.castId);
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
		game.dropFlyHeightChanges(unit);
		final AltitudeAdjustmentTimer rise = new AltitudeAdjustmentTimer(game, unit, newType.getDefaultFlyingHeight(),
				altitudeAdjustmentDuration);
		unit.beginFormHeightChange(rise);
		timer = new DelayTimerTimer(rise, localStore, altitudeAdjustmentDelay);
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
		game.dropFlyHeightChanges(unit);
		final AltitudeAdjustmentTimer landing = new AltitudeAdjustmentTimer(game, unit,
				newType.getDefaultFlyingHeight(), altitudeAdjustmentDuration);
		unit.beginFormHeightChange(landing);
		landing.start(game);
		localStore.put(ABLocalStoreKeys.ACTIVE_ALTITUDE_ADJUSTMENT, landing);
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
		if (actions.keepsType) {
			return;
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
			// The height a hero takes comes with the new type, not when the change begins.
			if (!unit.getUnitType().isHero()) {
				setHeight(game, unit, newType.getStartFlyHeight());
			}
			TransformationHandler.playMorphAnimation(unit, addAlternateTagAfter);
		}
	}

	/** A unit in a net stays pulled down. */
	private static void setHeight(final CSimulation game, final CUnit unit, final float height) {
		game.dropFlyHeightChanges(unit);
		if (!unit.isSnared()) {
			unit.setFlyHeight(height);
		}
	}

	public static void finishSlowTransformation(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final AbilityBuilderAbility ability, final boolean addAlternateTagAfter, final boolean permanent,
			final boolean takingOff) {
		final boolean landing = !takingOff && (unit.getMovementType() == MovementType.FLY)
				&& (newType.getMovementType() != MovementType.FLY);
		if (!takingOff) {
			// A landing unit is brought down by its altitude timer, which may outlast the change of form.
			TransformationHandler.setUnitID(game, localStore, unit, newType, keepRatios, addAlternateTagAfter, actions,
					ability, !landing);
		}
		// Measured on 1.29: the height of the form is written at the order and once more at the end, over one that a script
		// set between the two. A unit still on its way there goes on.
		if ((takingOff || landing) && unit.getTypeId().equals(newType.getTypeId()) && !unit.isFormHeightChanging()) {
			setHeight(game, unit, newType.getDefaultFlyingHeight());
		}
		if (permanent) {
			unit.remove(game, ability);
		}
	}

	public static void instantTransformation(final CSimulation game, final Map<String, Object> localStore,
			final CUnit unit, final CUnitType newType, final boolean keepRatios, final OnTransformationActions actions,
			final AbilityBuilderAbility ability, final boolean addAlternateTagAfter, final boolean permanent,
			final boolean playMorph) {
		if ((actions != null) && actions.keepsType) {
			switchBonuses(game, localStore, unit, addAlternateTagAfter, actions);
			if (permanent) {
				unit.remove(game, ability);
			}
			return;
		}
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
			unit.endFormHeightChange();
			unit.setFlyHeight(unit.getUnitType().getDefaultFlyingHeight());
		}
	}

	/** Ends every rise or landing of the unit's abilities: it was made for the heights of a type the unit has no more. */
	public static void dropHeightChanges(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof AbilityBuilderAbility) {
				dropHeightChange(game, ((AbilityBuilderAbility) ability).getLocalStore(), unit);
			}
		}
	}

	/** Ends a morph into a form that the unit does not take after all: it looks and stands as before. */
	public static void dropMorph(final CSimulation game, final Map<String, Object> localStore, final CUnit unit,
			final OnTransformationActions actions) {
		if (actions.keepsType) {
			return;
		}
		final CTimer timer = (CTimer) localStore.remove(ABLocalStoreKeys.WAITING_ANIMATION);
		if (timer != null) {
			game.unregisterTimer(timer);
		}
		setHeight(game, unit, unit.getUnitType().getStartFlyHeight());
		setTags(unit, false);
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
		/** Whether the unit gets only what the actions give and none of the new type. */
		@SavedDefault("false")
		private boolean keepsType;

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
			final OnTransformationActions actions = new OnTransformationActions(-this.goldCost, -this.lumberCost,
					this.foodCost != null ? -this.foodCost : null, null, this.onUntransformActions, this.castId);
			actions.keepsType = this.keepsType;
			return actions;
		}

		public void setKeepsType(final boolean keepsType) {
			this.keepsType = keepsType;
		}

		public boolean isKeepsType() {
			return this.keepsType;
		}

		public int getCastId() {
			return this.castId;
		}
	}

}
