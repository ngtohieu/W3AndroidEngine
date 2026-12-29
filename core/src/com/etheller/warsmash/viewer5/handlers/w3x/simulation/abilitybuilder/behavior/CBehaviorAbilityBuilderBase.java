package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitScriptPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveAutoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.ability.ABActionResetCooldown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CBehaviorAbilityBuilderBase extends CAbstractRangedBehavior implements ABBehavior, SavedAddedFields {
	private Map<String, Object> localStore;
	private AbilityBuilderActiveAbility ability;
	private ABAbilityTargetStillTargetableVisitor preCastTargetableVisitor;


	private int castStartTick = 0;
	private int castTimeEndTick = 0;
	private int castPointTicks = 0;
	private int backswingTicks = 0;
	private final CExactExpiry castPoint = new CExactExpiry();
	/** Null in games saved before the backswing ended at its exact time; those end on whole steps. */
	private CExactExpiry backswing;
	private boolean doneCastTime = false;
	private boolean doneEffect = false;
	private boolean channeling = false;
	private boolean channeled;
	private boolean preventReInterrupt = false;
	/** The unit stands and turns to its target: ended now, the cast is cancelled like one ended on the way there. */
	private boolean waitsToCast = false;

	/** The channel event of this cast was fired, so its end is told too. */
	private boolean castEventsFired = false;
	private int orderedTick;
	/** Paused by the cast event: the cast has begun, its cast point runs from the end of the pause. */
	private boolean pausedInCastEvent = false;

	private int castId = 0;
	private int previousCastId = 0;
	private int issuingPlayerIndex;
	private int orderId;
	private boolean autoOrder;

	private boolean instant = false;
	private boolean waitsForCastTime = false;
	private boolean effectAtCastStart = false;
	/** Of the spell, null where the caster's own counts. */
	private Float castBackswing;
	private CBehaviorCategory behaviorCategory = null;
	private EnumSet<SecondaryTag> channelTags;
	private boolean firstAnimation;
	/** Set from the effect of an item spell to the end of the cast, which is the same moment. */
	@SavedTransient
	private transient CItem itemToCharge;

	public CBehaviorAbilityBuilderBase(final CUnit unit, final Map<String, Object> localStore,
			AbilityBuilderActiveAbility ability) {
		super(unit);
		this.localStore = localStore;
		this.ability = ability;
		this.preCastTargetableVisitor = new ABAbilityTargetStillTargetableVisitor();

	}

	public void setInstant(boolean instant) {
		this.instant = instant;
		this.waitsForCastTime = false;
	}

	/**
	 * Measured on 1.29: the spell of an item has no cast point and no backswing, but the unit stands for its casting time
	 * between the channel event and the others.
	 */
	public void setInstantAfterCastTime() {
		this.instant = true;
		this.waitsForCastTime = true;
	}

	public void setEffectAtCastStart(final boolean effectAtCastStart) {
		this.effectAtCastStart = effectAtCastStart;
	}

	public void setCastBackswing(final Float castBackswing) {
		this.castBackswing = castBackswing;
	}

	private float castBackswingSeconds() {
		return this.castBackswing != null ? this.castBackswing : this.unit.getCastBackswingPoint();
	}

	private float castPointSeconds() {
		return this.effectAtCastStart ? 0 : this.unit.getCastPoint();
	}

	public void setBehaviorCategory(CBehaviorCategory behaviorCategory) {
		this.behaviorCategory = behaviorCategory;
	}

	public CBehavior reset(final CSimulation game, final CWidget target, final boolean autoOrder) {
		if (isSameCastUnderway(target, this.ability.getBaseOrderId())) {
			this.autoOrder = autoOrder;
			return this;
		}
		endReplacedChannel(game);
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.orderedTick = game.getGameTurnTick();
		this.castStartTick = 0;
		cancelBackswing(game);
		this.castTimeEndTick = this.ability.ignoreCastTime() ? 0
				: CTimer.wholeSteps(this.ability.getCastTime());
		this.castPointTicks = this.castTimeEndTick
				+ CTimer.wholeSteps(castPointSeconds());
		this.backswingTicks = this.castPointTicks
				+ CTimer.wholeSteps(castBackswingSeconds());
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.issuingPlayerIndex = this.unit.getPlayerIndex();
		this.orderId = this.ability.getBaseOrderId();
		this.preventReInterrupt = false;
		this.firstAnimation = true;
		this.waitsToCast = true;
		this.autoOrder = autoOrder;

		this.channelTags = this.ability.getCastingSecondaryTags().clone();
		this.channelTags.add(SecondaryTag.CHANNEL);
		return innerReset(game, target, false);
	}

	public CBehavior reset(final CSimulation game, final CWidget target, int issuingPlayerIndex, int orderId, final boolean autoOrder) {
		if (isSameCastUnderway(target, orderId)) {
			this.autoOrder = autoOrder;
			return this;
		}
		endReplacedChannel(game);
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.orderedTick = game.getGameTurnTick();
		this.castStartTick = 0;
		cancelBackswing(game);
		this.castTimeEndTick = this.ability.ignoreCastTime() ? 0
				: CTimer.wholeSteps(this.ability.getCastTime());
		this.castPointTicks = this.castTimeEndTick
				+ CTimer.wholeSteps(castPointSeconds());
		this.backswingTicks = this.castPointTicks
				+ CTimer.wholeSteps(castBackswingSeconds());
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.issuingPlayerIndex = issuingPlayerIndex;
		this.orderId = orderId;
		this.preventReInterrupt = false;
		this.firstAnimation = true;
		this.waitsToCast = true;
		this.autoOrder = autoOrder;

		this.channelTags = this.ability.getCastingSecondaryTags().clone();
		this.channelTags.add(SecondaryTag.CHANNEL);
		return innerReset(game, target, false);
	}

	@Override
	public boolean isChanneling() {
		return this.doneEffect && this.channeling;
	}

	@Override
	public boolean isInCastTime() {
		return (this.castStartTick != 0) && !this.doneEffect;
	}

	@Override
	public boolean isTakenUp(final CSimulation game) {
		return game.getGameTurnTick() > this.orderedTick;
	}

	@Override
	public boolean isAboutToCast() {
		return (this.castStartTick == 0) && !this.doneEffect;
	}

	@Override
	public boolean leavesAnimation() {
		return this.doneEffect && !this.channeled;
	}

	@Override
	public boolean isInBackswing() {
		return this.doneEffect && !this.channeling;
	}

	@Override
	public CBehavior reset(final CSimulation game, final AbilityPointTarget target, final boolean autoOrder) {
		endReplacedChannel(game);
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.orderedTick = game.getGameTurnTick();
		this.castStartTick = 0;
		cancelBackswing(game);
		this.castTimeEndTick = this.ability.ignoreCastTime() ? 0
				: CTimer.wholeSteps(this.ability.getCastTime());
		this.castPointTicks = this.castTimeEndTick
				+ CTimer.wholeSteps(castPointSeconds());
		this.backswingTicks = this.castPointTicks
				+ CTimer.wholeSteps(castBackswingSeconds());
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.issuingPlayerIndex = this.unit.getPlayerIndex();
		this.orderId = this.ability.getBaseOrderId();
		this.preventReInterrupt = false;
		this.firstAnimation = true;
		this.waitsToCast = true;
		this.autoOrder = autoOrder;

		this.channelTags = this.ability.getCastingSecondaryTags().clone();
		this.channelTags.add(SecondaryTag.CHANNEL);
		return innerReset(game, target, false);
	}

	@Override
	public CBehavior reset(final CSimulation game, final AbilityPointTarget target, int issuingPlayerIndex, int orderId,
			final boolean autoOrder) {
		endReplacedChannel(game);
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.orderedTick = game.getGameTurnTick();
		this.castStartTick = 0;
		cancelBackswing(game);
		this.castTimeEndTick = this.ability.ignoreCastTime() ? 0
				: CTimer.wholeSteps(this.ability.getCastTime());
		this.castPointTicks = this.castTimeEndTick
				+ CTimer.wholeSteps(castPointSeconds());
		this.backswingTicks = this.castPointTicks
				+ CTimer.wholeSteps(castBackswingSeconds());
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.issuingPlayerIndex = issuingPlayerIndex;
		this.orderId = orderId;
		this.preventReInterrupt = false;
		this.firstAnimation = true;
		this.waitsToCast = true;
		this.autoOrder = autoOrder;

		this.channelTags = this.ability.getCastingSecondaryTags().clone();
		this.channelTags.add(SecondaryTag.CHANNEL);
		return innerReset(game, target, false);
	}

	// The same spell ordered again on the same target goes on with the cast under way instead of restarting it (1.29
	// Heal ordered again during its repeat keeps its cycle).
	private boolean isSameCastUnderway(final CWidget target, final int orderId) {
		if ((this.unit.getCurrentBehavior() != this) || (this.target != target) || (this.orderId != orderId)
				|| (this.castStartTick == 0) || this.channeling) {
			return false;
		}
		if (this.previousCastId != this.castId) {
			this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDUNIT + this.previousCastId);
			this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDITEM + this.previousCastId);
			this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDDESTRUCTABLE + this.previousCastId);
			this.localStore.remove(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, this.previousCastId));
		}
		return true;
	}

	public ABBehavior reset(final boolean autoOrder) {
		return null;
	}

	public ABBehavior reset(int issuingPlayerIndex, int orderId, final boolean autoOrder) {
		return null;
	}

	@Override
	public CBehavior update(final CSimulation game, final boolean withinFacingWindow) {
		if ((this.castStartTick == 0) && isTurningToCast(withinFacingWindow)) {
			return this;
		}
		final int cast = this.castId;
		if (isWaitingForCooldown(game)) {
			return this;
		}
		if (this.castStartTick == 0) {
			endWalkToTarget(game);
			CBehavior prevBeh = this.unit.getCurrentBehavior();

			this.castStartTick = game.getGameTurnTick();
			this.pausedInCastEvent = false;

			if (!this.target.visit(
					this.preCastTargetableVisitor.reset(game, this.unit, ability, this.autoOrder, false, issuingPlayerIndex, orderId))) {
				cleanupInputs();
				return this.unit.pollNextOrderBehavior(game);
			}

			if (!isUsable(game)) {
				cleanupInputs();
				return this.unit.pollNextOrderBehavior(game);
			}

			this.castEventsFired = true;
			if (this.autoOrder) {
				this.unit.onAutocastBegins(game, this.ability);
			}
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this.ability, this.target);
			if (isEndedInEvent(prevBeh)) {
				CUnitScriptPlacement.finishCastStoppedInChannelEvent(this.unit, game, this.ability);
				return leaveCastEndedInEvent(game, prevBeh, cast);
			}
			else if (this.unit.isPaused()) {
				return this;
			}

			if ((!instant || this.waitsForCastTime) && this.castTimeEndTick > 0) {
				this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND,
						SequenceUtils.EMPTY, 1.0f, true);
			}
		}

		if (instant) {
			if (!this.doneCastTime) {
				if (this.waitsForCastTime && (this.castTimeEndTick > 0)) {
					if ((game.getGameTurnTick() - this.castStartTick) < this.castTimeEndTick) {
						return this;
					}
					final CBehavior dropped = recheckTarget(game);
					if (dropped != null) {
						return dropped;
					}
					if (!isUsable(game)) {
						cleanupInputs();
						return this.unit.pollNextOrderBehavior(game);
					}
				}
				// should have already checked castable/range above, as no time delay
				if (!hasManaForCast(game)) {
					cleanupInputs();
					return this.unit.pollNextOrderBehavior(game);
				}

				beginCasting(game);
				final CBehavior castingBehavior = this.unit.getCurrentBehavior();
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, this.target);
				if (isEndedInEvent(castingBehavior) && !this.unit.isDead()) {
					return leaveCastEndedInEvent(game, castingBehavior, cast);
				}
				this.doneCastTime = true;
			}
			CBehavior beh = tryDoEffect(game);
			if (beh != null) {
				if (beh != this) {
					cleanupInputs(cast);
				}
				return beh;
			}
			final CBehavior newBehavior = (CBehavior) this.localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
			if (newBehavior != null) {
				localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
				return endItemCast(game, newBehavior);
			}

			if (!this.channeling) {
				endWalk(game);
				cleanupInputs();
				return endItemCast(game, this.unit.pollNextOrderBehavior(game));
			}
		}
		else {
			final int ticksSinceCast = game.getGameTurnTick() - this.castStartTick;
			if (!this.doneCastTime && ticksSinceCast >= this.castTimeEndTick) {
				if (!this.pausedInCastEvent) {
					if (this.castTimeEndTick > 0) {
						final CBehavior dropped = recheckTarget(game);
						if (dropped != null) {
							return dropped;
						}
					}

					if (!isUsable(game)) {
						cleanupInputs();
						return this.unit.pollNextOrderBehavior(game);
					}
					CBehavior prevBeh = this.unit.getCurrentBehavior();

					beginCasting(game);
					CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
					if (newBehavior != null) {
						localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
						return newBehavior;
					}

					this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, this.target);
					if (isEndedInEvent(prevBeh)) {
						return leaveCastEndedInEvent(game, prevBeh, cast);
					} else if (this.unit.isPaused()) {
						this.pausedInCastEvent = true;
						return this;
					}
				}
				this.pausedInCastEvent = false;
				if (!this.channeling) {
					this.unit.getUnitAnimationListener().playAnimation(this.firstAnimation,
							this.ability.getCastingPrimaryTag(), this.ability.getCastingSecondaryTags(), 1.0f, true);
					this.firstAnimation = false;
					this.unit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND, SequenceUtils.EMPTY, true);
				}
				this.doneCastTime = true;
				this.castPoint.start(game, castPointSeconds());
				startBackswing(game);
			}
			if (this.channeling) {
				this.unit.getUnitAnimationListener().playAnimation(false, this.ability.getCastingPrimaryTag(),
						this.channelTags, 1.0f, true);
			}

			if (this.doneCastTime
					&& (this.doneEffect || (this.castPoint.isDue(game)
							&& this.castPoint.check(game, this::effectAtCastPoint)))) {
				final CBehavior next = effectAtPoint(game);
				if (next != null) {
					return next;
				}
			}
			// A repeating cast does not wait for the caster's backswing, only for its cooldown (1.29: an Archmage's Heal
			// repeats every cooldown plus cast point although its backswing is longer).
			if (this.doneEffect && !this.channeling && (backswingOver(game, ticksSinceCast) || isRepeatHeld())) {
				if (this.doneEffect && isRepeatHeld()) {
					// The cast holds until the cooldown is over, also on the last repeat (1.29 Heal: E+1.0 s, not
					// the backswing).
					if (this.ability.getCooldownRemainingTicks(game, this.unit) > 0) {
						return this;
					}
					if (canRepeat(game)) {
						final CBehavior castingBehavior = this.unit.getCurrentBehavior();
						fireEndEvents(game, false);
						if ((this.unit.getCurrentBehavior() != castingBehavior) || this.unit.isDead()) {
							// Only a stunned caster repeats the cast later.
							if (this.unit.getBehaviorBesideStun() != this) {
								cleanupInputs(cast);
							}
							return this.unit.getCurrentBehavior();
						}
						restartCast();
						return isWithinRange(game) ? update(game, withinFacingWindow) : this;
					}
				}
				endWalk(game);
				cleanupInputs();
				return this.unit.pollNextOrderBehavior(game);
			}
		}
		return this;
	}

	/**
	 * Whether a script stopped or stunned the caster, or gave it another order, in an event of this cast. The new order may
	 * take over the walk the caster came by, so that the unit's behavior is the same as before; the cast has ended then
	 * ({@link #endMove}).
	 */
	private boolean isEndedInEvent(final CBehavior castingBehavior) {
		return (this.unit.getCurrentBehavior() != castingBehavior) || !this.castEventsFired;
	}

	/**
	 * The backswing follows the cast point (1.29: the cast ends castbsw after the effect, at its exact time and not on
	 * a step).
	 */
	private void startBackswing(final CSimulation game) {
		if (this.backswing == null) {
			this.backswing = new CExactExpiry();
		}
		this.backswing.start(game, castPointSeconds() + castBackswingSeconds());
	}

	private void cancelBackswing(final CSimulation game) {
		if (this.backswing != null) {
			this.backswing.cancel(game);
		}
	}

	private boolean backswingOver(final CSimulation game, final int ticksSinceCast) {
		if (this.backswing == null) {
			return ticksSinceCast >= this.backswingTicks;
		}
		return this.backswing.isDue(game) && this.backswing.check(game, this::endBackswingInStep);
	}

	private void endBackswingInStep(final CSimulation game) {
		if (!isRepeatHeld()) {
			endBackswing(game);
		}
	}

	/** Ends a cast that has taken effect without the rest of its backswing. */
	public void endBackswing(final CSimulation game) {
		if (!this.doneEffect || this.channeling || (this.unit.getCurrentBehavior() != this) || this.unit.isDead()
				|| this.unit.isRemovedFromGame()) {
			return;
		}
		cleanupInputs();
		this.unit.beginBehavior(game, this.unit.pollNextOrderBehavior(game));
	}

	/**
	 * A repeating cast goes on in its step update, which also waits for the cooldown. Only an ordered one repeats: a
	 * caster that casts by itself chooses its target anew (1.29).
	 */
	private boolean isRepeatHeld() {
		return this.ability.isRepeatCast() && !this.autoOrder;
	}

	/**
	 * A creep takes its next Heal up while the spell still cools down: it stands ready and casts so that the effect comes
	 * when the cooldown ends.
	 */
	private boolean isCastAheadOfCooldown(final CSimulation game) {
		return this.autoOrder && this.ability.isRepeatCast() && game.isNeutralAggressive(this.unit.getPlayerIndex())
				&& (this.ability.getCooldownRemainingTicks(game, this.unit) > 0);
	}

	private boolean isWaitingForCooldown(final CSimulation game) {
		return (this.castStartTick == 0) && isCastAheadOfCooldown(game)
				&& (this.ability.getCooldownRemainingTicks(game, this.unit) > this.castPointTicks);
	}

	private boolean isUsable(final CSimulation game) {
		if (isCastAheadOfCooldown(game)) {
			final int price = this.ability.getChargedManaCost();
			final int keptMana = this.ability.getUIManaCost() - price;
			return !this.ability.isDisabled()
					&& (this.unit.getMana() >= (CReleaseCheats.manaCost(game, this.unit, price) + keptMana));
		}
		if ((this.ability instanceof CAbilityAbilityBuilderActiveAutoTarget) && (this.ability.getItem() != null)) {
			// A script that uses the item starts its cooldown with the order, as with the other items without a target.
			return CBehaviorAbilityBuilderNoTarget.canUseCoolingDown(game, this.unit, this.ability, this.localStore,
					this.issuingPlayerIndex, this.orderId, this.autoOrder);
		}
		final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
		this.ability.checkCanUse(game, this.unit, this.issuingPlayerIndex, this.orderId, this.autoOrder, activation);
		return activation.isOk();
	}

	private boolean canRepeat(final CSimulation game) {
		if (!this.target.visit(this.preCastTargetableVisitor.reset(game, this.unit, this.ability, this.autoOrder, false,
				this.issuingPlayerIndex, this.orderId))) {
			return false;
		}
		final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
		this.ability.checkCanUse(game, this.unit, this.issuingPlayerIndex, this.orderId, this.autoOrder,
				activation);
		return activation.isOk();
	}

	private void restartCast() {
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.castStartTick = 0;
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
	}

	/**
	 * Measured on 1.29: a cast whose caster is stunned in one of its events ends there; it does not go on after the stun.
	 */
	private CBehavior leaveCastEndedInEvent(final CSimulation game, final CBehavior castingBehavior, final int cast) {
		this.unit.endIfInterrupted(game, castingBehavior);
		cleanupInputs(cast);
		return this.unit.getCurrentBehavior();
	}

	/** The actions at the end of the casting time; a channel starts in them, so whatever ends the cast now ends it too. */
	private void beginCasting(final CSimulation game) {
		this.ability.runBeginCastingActions(game, this.unit, this.orderId);
		this.channeling = (boolean) this.localStore.get(ABLocalStoreKeys.CHANNELING);
	}

	private void cleanupInputs() {
		cleanupInputs(this.castId);
	}

	/**
	 * @param cast the cast that is over: the unit may be on its way to the next cast of the same spell, ordered in an
	 *             event of this one or queued behind it, which has its own inputs already
	 */
	private void cleanupInputs(final int cast) {
		if (this.channeling) {
			// The end of the channel still needs them, and takes them away itself.
			return;
		}
		this.ability.cleanupInputs(cast);
	}

	/**
	 * Measured on 1.29: the target is looked at again when the casting time ends and when the cast point ends, not in
	 * between, and a unit may then be the range buffer farther away. One that got out of that has the caster walk after
	 * it and cast anew, for no mana. Null when the cast goes on.
	 */
	private CBehavior recheckTarget(final CSimulation game) {
		if (isTargetValid(game)) {
			float range = this.ability.getCastRange();
			if (!(this.target instanceof AbilityPointTarget)) {
				range += game.getGameplayConstants().getSpellCastRangeBuffer();
			}
			if (reaches(game, range)) {
				return null;
			}
			if (!this.channeling && !this.unit.isMovementDisabled()) {
				restartCast();
				this.castPoint.cancel(game);
				return walkAgain(game);
			}
		}
		checkEndChannel(game, true);
		cleanupInputs();
		return this.unit.pollNextOrderBehavior(game);
	}

	/** Past the cast point: the effect, then a channel tick; a behavior to switch to, or null. */
	private CBehavior effectAtPoint(final CSimulation game) {
		if (!this.doneEffect && (castPointSeconds() > 0)) {
			final CBehavior dropped = recheckTarget(game);
			if (dropped != null) {
				return dropped;
			}
		}
		final int cast = this.castId;
		CBehavior beh = tryDoEffect(game);
		if (beh != null) {
			// The same spell ordered again in its effect event keeps the inputs of its new cast.
			if (beh != this) {
				cleanupInputs(cast);
			}
			return beh;
		}
		final CBehavior newBehavior = (CBehavior) this.localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
		if (newBehavior != null) {
			localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
			return newBehavior;
		}
		return null;
	}

	/** A cast point inside a step takes effect at its exact time (1.29), not on a step. */
	private void effectAtCastPoint(final CSimulation game) {
		if (!this.doneCastTime || this.doneEffect || (this.unit.getCurrentBehavior() != this)
				|| this.unit.isDead() || this.unit.isRemovedFromGame() || !checkTargetStillValid(game)) {
			return;
		}
		final CBehavior next = effectAtPoint(game);
		if ((next != null) && (next != this)) {
			this.unit.beginBehavior(game, next);
		}
	}

	/**
	 * Measured on 1.29: the use event of an item, and its charge with it, comes after the finish and endcast events of its
	 * spell. So the cast ends here, before the item is used: a script may give the unit a new order in the use event.
	 */
	private CBehavior endItemCast(final CSimulation game, final CBehavior next) {
		final CItem item = this.itemToCharge;
		if (item == null) {
			return next;
		}
		this.itemToCharge = null;
		final boolean casting = this.unit.getCurrentBehavior() == this;
		if (casting) {
			this.unit.beginBehavior(game, next);
		}
		CAbilityInventory.spendItemCharge(game, this.unit, item);
		return casting ? this.unit.getCurrentBehavior() : next;
	}

	private void chargeItem(final CSimulation game, final CItem item) {
		if (this.instant && !((boolean) this.localStore.get(ABLocalStoreKeys.CHANNELING))) {
			this.itemToCharge = item;
		}
		else {
			CAbilityInventory.spendItemCharge(game, this.unit, item);
		}
	}

	private boolean hasManaForCast(final CSimulation game) {
		if (this.unit.getMana() < CReleaseCheats.manaCost(game, this.unit, this.ability.getChargedManaCost())) {
			game.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
					CommandStringErrorKeys.NOT_ENOUGH_MANA);
			return false;
		}
		return true;
	}

	/** What the cooldown of the ability runs under, null for none: the key its own startCooldown uses. */
	public static War3ID cooldownKey(final AbilityBuilderActiveAbility ability) {
		return (ability.getItem() == null) ? ability.getAlias()
				: CAbilityInventory.cooldownKey(ability.getItem(), ability);
	}

	/**
	 * Whether the effect that just ran is defined to end the ability's cooldown (Stone Form and the ethereal forms, when
	 * they turn the unit into its other form): the cast then leaves none.
	 */
	public static boolean hasEndedOwnCooldown(final AbilityBuilderActiveAbility ability) {
		final AbilityBuilderConfiguration config = ability.getConfig();
		return endsCooldown(config.getOnEndCasting()) || (ability.isActive() && (config.getReuseActions() != null)
				&& endsCooldown(config.getReuseActions().get("onTransformExtra")));
	}

	private static boolean endsCooldown(final List<ABAction> actions) {
		if (actions != null) {
			for (final ABAction action : actions) {
				if (action instanceof ABActionResetCooldown) {
					return true;
				}
			}
		}
		return false;
	}

	private CBehavior tryDoEffect(CSimulation game) {
		boolean wasEffectDone = this.doneEffect;
		final CBehavior castingBehavior = this.unit.getCurrentBehavior();
		if (!wasEffectDone) {
			// The mana is paid and the cooldown starts at the effect, so a cast stopped before it costs nothing (1.29).
			if (!hasManaForCast(game)) {
				this.doneEffect = true;
				checkEndChannel(game, true);
				return this.unit.pollNextOrderBehavior(game);
			}
			final int manaCost = CReleaseCheats.manaCost(game, this.unit, this.ability.getChargedManaCost());
			// The effect may take the ability from the unit, change its numbers or use its item up.
			final War3ID cooldownKey = cooldownKey(this.ability);
			final float cooldown = CUnitBonuses.cooldown(this.unit, this.ability,
					this.ability.getCooldown());
			if (this.channeling) {
				game.unitLoopSoundEffectEvent(this.unit, this.ability.getAlias());
			} else {
				game.unitSoundEffectEvent(this.unit, this.ability.getAlias());
			}
			this.doneEffect = true;

			// As for the other spells (1.29): the effect event still sees the mana from before the cast and no cooldown;
			// the cost is paid after it, and the cooldown starts after the effect and the item charge.
			// Taken before the event: an order given in it may use another item.
			final CItem item = CAbilityInventory.takeItemToCharge(this.unit, this.ability);
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this.ability, this.target);
			this.unit.setMana(Math.max(0, this.unit.getMana() - manaCost));
			if ((this.unit.getCurrentBehavior() != castingBehavior) || !this.doneEffect) {
				// Measured on 1.29: a caster that a script stopped, placed or ordered anew in the effect event pays the
				// mana, and the effect does not happen.
				CAbilityInventory.spendItemCharge(game, this.unit, item);
				this.unit.beginCooldown(game, cooldownKey, cooldown);
				this.unit.endIfInterrupted(game, castingBehavior);
				return this.unit.getCurrentBehavior();
			}

			showCastTimeTargetArt(game, this.ability, this.target);
			this.ability.runEndCastingActions(game, unit, orderId);
			chargeItem(game, item);
			if (!this.unit.isRemovedFromGame() && !hasEndedOwnCooldown(this.ability)) {
				this.unit.beginCooldown(game, cooldownKey, cooldown);
			}
			this.channeling = (boolean) localStore.get(ABLocalStoreKeys.CHANNELING);
			if (isTakenFromCast(castingBehavior)) {
				final CItem charged = this.itemToCharge;
				this.itemToCharge = null;
				CAbilityInventory.spendItemCharge(game, this.unit, charged);
				checkEndChannel(game, true);
				return this.unit.getCurrentBehavior();
			}
		}
		this.channeled |= this.channeling;
		if (this.channeling) {
			final boolean goesOn = this.doChannelTick(game, this.unit, this.target);
			if (isTakenFromCast(castingBehavior)) {
				checkEndChannel(game, true);
				return this.unit.getCurrentBehavior();
			}
			if (!goesOn) {
				checkEndChannel(game, false);
				return this.unit.pollNextOrderBehavior(game);
			}
		}
		return null;
	}

	/**
	 * Whether what the spell did, or a script on it, gave the unit something else to do or a new cast. While a walk
	 * into range ends the behavior of the unit is still that walk, so it is told by the change.
	 */
	private boolean isTakenFromCast(final CBehavior castingBehavior) {
		return (this.unit.getCurrentBehavior() != castingBehavior) || !this.doneEffect;
	}

	/**
	 * Measured on 1.29: the Targetart of an ability plays on the target unit when the spell takes effect, apart from the
	 * art its buff carries. The stock spells of this kind keep their art on the buff or draw it in their own actions; a
	 * map's copy that names a Targetart the base spell has none of gets it here.
	 */
	public static void showCastTimeTargetArt(final CSimulation game, final AbilityBuilderActiveAbility ability,
			final AbilityTarget target) {
		final CUnit targetUnit = (target == null) ? null : target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			return;
		}
		final CAbilityData abilityData = game.getAbilityData();
		final GameObject data = abilityData.getEditorData(ability.getAlias().asStringValue());
		if ((data == null) || data.getField("Targetart").isEmpty()) {
			return;
		}
		final String code = data.readSLKTag("code");
		if ((code == null) || code.equals(ability.getAlias().asStringValue())) {
			return;
		}
		final GameObject base = abilityData.getEditorData(code);
		if ((base != null) && !base.getField("Targetart").isEmpty()) {
			return;
		}
		game.createTemporarySpellEffectOnUnit(targetUnit, ability.getAlias(), CEffectType.TARGET);
	}

	/** An item ability of an item that is in no inventory slot is used the moment it is picked up; a carried item casts. */
	private boolean usedOnPickup() {
		final Object slot = this.localStore.get(ABLocalStoreKeys.ITEMSLOT);
		return (this.ability.getItem() != null) && this.ability.getItem().getItemType().isActivelyUsed()
				&& ((slot == null) || (((Integer) slot) < 0));
	}

	@Override
	public void begin(final CSimulation game) {
		this.waitsToCast = true;
		if (usedOnPickup()) {
			// This is for runes/glyphs that use on pickup. We will never see an update loop
			// for these

			if (!hasManaForCast(game)) {
				cleanupInputs();
				this.unit.beginBehavior(game, this.unit.pollNextOrderBehavior(game));
				return;
			}

			this.castEventsFired = true;
			this.ability.runBeginCastingActions(game, unit, orderId);

			final int cast = this.castId;
			CBehavior beh = tryDoEffect(game);
			if (beh != null) {
				cleanupInputs(cast);
				this.unit.beginBehavior(game, beh);
				return;
			}
			CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
			if (newBehavior != null) {
				localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
				this.unit.beginBehavior(game, newBehavior);
				return;
			}

			cleanupInputs();
			this.unit.beginBehavior(game, this.unit.pollNextOrderBehavior(game));
		}
	}

	public boolean doChannelTick(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target == null ? null : target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit != null) && targetUnit.isRemovedFromGame()) {
			this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
			return false;
		}
		this.ability.runChannelTickActions(game, caster, this.orderId);
		return (boolean) this.localStore.get(ABLocalStoreKeys.CHANNELING);
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		if (interrupted && this.waitsToCast && (this.castStartTick == 0)) {
			cancelPreCast(game);
		}
		cancelBackswing(game);
		checkEndChannel(game, interrupted);
		fireEndEvents(game, interrupted);
	}

	private void fireEndEvents(final CSimulation game, final boolean interrupted) {
		if (!this.castEventsFired) {
			return;
		}
		this.castEventsFired = false;
		Boolean preventEndEvents = (Boolean) this.localStore.get(ABLocalStoreKeys.PREVENTENDEVENTS + this.castId);
		if (preventEndEvents == null || !preventEndEvents) {
			if (!interrupted) {
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, this.target);
			}
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, this.target);
		}
	}

	private void checkEndChannel(final CSimulation game, final boolean interrupted) {
		if (this.channeling) {
			this.channeling = false;
			this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
			endChannel(game, interrupted);
		}
	}

	/**
	 * The caster got the order for the spell it channels once more: the channel ends before the new cast begins, with what
	 * it began and at its own target.
	 */
	private void endReplacedChannel(final CSimulation game) {
		if (!this.channeling) {
			return;
		}
		final int newCastId = this.castId;
		this.castId = this.previousCastId;
		checkEndChannel(game, true);
		this.castId = newCastId;
		if (this.previousCastId != newCastId) {
			ABLocalStoreKeys.cleanUpEndedCast(this.localStore, this.previousCastId);
		}
	}

	private void endChannel(final CSimulation game, final boolean interrupted) {
		this.localStore.put(ABLocalStoreKeys.INTERRUPTED, interrupted);
		game.unitStopSoundEffectEvent(this.unit, this.ability.getAlias());
		this.ability.runEndChannelActions(game, this.unit, this.orderId, this.castId);
		cleanupInputs();
	}

	@Override
	public int getHighlightOrderId() {
		return this.ability.getBaseOrderId();
	}

	/** Whether the unit took this cast up by itself (autocast) rather than by an order. */
	public boolean isAutoOrder() {
		return this.autoOrder;
	}

	public boolean isCastUnderway(final AbilityTarget target) {
		return (this.castStartTick > 0) && (this.target == target);
	}

	@Override
	public boolean isWithinRange(CSimulation simulation) {
		// Measured on 1.29: a cast under way, a channel too, goes on when its target gets out of the cast range.
		return (this.castStartTick > 0) || reaches(simulation, this.ability.getCastRange());
	}

	private boolean reaches(final CSimulation simulation, final float range) {
		return reachesTarget(simulation, range) || reachesByFootprint(simulation);
	}

	private boolean reachesByFootprint(final CSimulation simulation) {
		return (this.ability.getCastRange() <= 0) && (this.target instanceof CUnit)
				&& this.unit.canReachByFootprint((CUnit) this.target, simulation.getPathingGrid(), 0f);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
		if (interrupted && this.castEventsFired && (this.castStartTick != 0)) {
			// A cast interrupted in its events, before the walk gave way to it.
			end(game, true);
			this.doneEffect = false;
		}
		else if (interrupted && cancelPreCast(game)) {
			checkEndChannel(game, interrupted);
		}
	}

	/** The unit still walks or turns to the target of this cast. */
	public boolean isOnItsWayToCast() {
		final CBehavior current = this.unit.getCurrentBehavior();
		if (current == this) {
			return this.waitsToCast && (this.castStartTick == 0);
		}
		final CBehaviorMove move = this.unit.getMoveBehavior();
		return (move != null) && (current == move) && (move.getRangedBehavior() == this);
	}

	private boolean cancelPreCast(final CSimulation game) {
		if (this.preventReInterrupt) {
			return false;
		}
		this.preventReInterrupt = true;
		this.ability.runCancelPreCastActions(game, this.unit, this.orderId);
		return true;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(CSimulation simulation) {
		return (this.castStartTick > 0) || isTargetValid(simulation);
	}

	private boolean isTargetValid(final CSimulation simulation) {
		return this.target.visit(this.preCastTargetableVisitor.reset(simulation, this.unit, this.ability,
				this.autoOrder, this.channeling, this.issuingPlayerIndex, this.orderId));
	}

	@Override
	protected boolean usesCastTurn() {
		return true;
	}

	@Override
	protected boolean isFacingLocked() {
		return this.castStartTick != 0;
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		this.waitsToCast = false;
		// The cast begins anew where the walk ends; its old cast point must not take effect on the way.
		this.castStartTick = 0;
		this.doneCastTime = false;
		this.castPoint.cancel(simulation);
		cancelBackswing(simulation);
	}

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("castEventsFired")) {
			this.castEventsFired = this.castStartTick != 0;
		}
		if (fieldNames.contains("waitsToCast")) {
			this.waitsToCast = this.castStartTick == 0;
		}
	}

	public void setCastId(int castId) {
		if ((castId != this.castId) && !this.channeling) {
			ABLocalStoreKeys.cleanUpEndedCast(this.localStore, this.castId);
		}
		this.previousCastId = this.castId;
		this.castId = castId;
	}

	// A new order cancels a spell at any point, before its effect too (no mana is spent then).
	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		if (this.behaviorCategory != null) {
			return this.behaviorCategory;
		}
		return CBehaviorCategory.SPELL;
	}

	@Override
	public CAbility getAbility() {
		return this.ability;
	}

	@Override
	public CAbility getCastAbility() {
		return this.ability;
	}

}
