package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CBehaviorAbilityBuilderNoTarget implements ABBehavior, SavedAddedFields {
	private Map<String, Object> localStore;
	private AbilityBuilderActiveAbility ability;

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

	/** The channel event of this cast was fired, so its end is told too. */
	private boolean castEventsFired = false;

	private CUnit unit;
	private int issuingPlayerIndex;
	private int orderId;
	private boolean autoOrder;

	private boolean instant = false;
	private boolean waitsForCastTime = false;
	private boolean effectAtCastStart = false;
	private CBehaviorCategory behaviorCategory = null;
	private int castId = 0;
	private EnumSet<SecondaryTag> channelTags;
	private boolean firstAnimation;
	/** Set from the effect of an item spell to the end of the cast, which is the same moment. */
	@SavedTransient
	private transient CItem itemToCharge;

	public CBehaviorAbilityBuilderNoTarget(final CUnit unit, final Map<String, Object> localStore,
			AbilityBuilderActiveAbility ability) {
		this.unit = unit;
		this.localStore = localStore;
		this.ability = ability;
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

	/** The effect comes at once, with no cast point; the cast backswing still follows it. */
	public void setEffectAtCastStart(final boolean effectAtCastStart) {
		this.effectAtCastStart = effectAtCastStart;
	}

	public void setBehaviorCategory(CBehaviorCategory behaviorCategory) {
		this.behaviorCategory = behaviorCategory;
	}

	@Override
	public boolean isChanneling() {
		return this.doneEffect && this.channeling;
	}

	@Override
	public boolean leavesAnimation() {
		return this.doneEffect && !this.channeled;
	}

	@Override
	public boolean isInCastTime() {
		return (this.castStartTick != 0) && !this.doneEffect;
	}

	@Override
	public boolean isAboutToCast() {
		return (this.castStartTick == 0) && !this.doneEffect;
	}

	@Override
	public boolean isInBackswing() {
		return this.doneEffect && !this.channeling;
	}

	public boolean isEffectDone() {
		return this.doneEffect;
	}

	@Override
	public ABBehavior reset(final CSimulation game, final CWidget target, final boolean autoOrder) {
		return null;
	}

	@Override
	public ABBehavior reset(final CSimulation game, CWidget target, int issuingPlayerIndex, int orderId, final boolean autoOrder) {
		return null;
	}

	@Override
	public ABBehavior reset(final CSimulation game, final AbilityPointTarget target, final boolean autoOrder) {
		return null;
	}

	@Override
	public ABBehavior reset(final CSimulation game, AbilityPointTarget target, int issuingPlayerIndex, int orderId, final boolean autoOrder) {
		return null;
	}

	@Override
	public ABBehavior reset(final boolean autoOrder) {
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.castStartTick = 0;
		this.castTimeEndTick = this.ability.ignoreCastTime() ? 0
				: CTimer.wholeSteps(this.ability.getCastTime());
		this.castPointTicks = this.castTimeEndTick
				+ CTimer.wholeSteps(getCastPoint());
		this.backswingTicks = this.castPointTicks
				+ CTimer.wholeSteps(this.unit.getCastBackswingPoint());
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.issuingPlayerIndex = this.unit.getPlayerIndex();
		this.orderId = this.ability.getBaseOrderId();
		this.firstAnimation = true;
		this.autoOrder = autoOrder;

		this.channelTags = this.ability.getCastingSecondaryTags().clone();
		this.channelTags.add(SecondaryTag.CHANNEL);
		return this;
	}

	@Override
	public ABBehavior reset(int issuingPlayerIndex, int orderId, final boolean autoOrder) {
		this.doneCastTime = false;
		this.doneEffect = false;
		this.channeled = false;
		this.castStartTick = 0;
		this.castTimeEndTick = this.ability.ignoreCastTime() ? 0
				: CTimer.wholeSteps(this.ability.getCastTime());
		this.castPointTicks = this.castTimeEndTick
				+ CTimer.wholeSteps(getCastPoint());
		this.backswingTicks = this.castPointTicks
				+ CTimer.wholeSteps(this.unit.getCastBackswingPoint());
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.issuingPlayerIndex = issuingPlayerIndex;
		this.orderId = orderId;
		this.firstAnimation = true;
		this.autoOrder = autoOrder;

		this.channelTags = this.ability.getCastingSecondaryTags().clone();
		this.channelTags.add(SecondaryTag.CHANNEL);
		return this;
	}

	@Override
	public CBehavior update(final CSimulation game) {
		if (this.castStartTick == 0) {
			this.castStartTick = game.getGameTurnTick();

			if (this.autoOrder) {
				this.unit.onAutocastBegins(game, this.ability);
			}
			final CBehavior castingBehavior = this.unit.getCurrentBehavior();
			this.castEventsFired = true;
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this.ability, null);
			if ((this.unit.getCurrentBehavior() != castingBehavior) && !this.unit.isDead()) {
				CUnitScriptPlacement.finishCastStoppedInChannelEvent(this.unit, game, this.ability);
				return leaveCastEndedInEvent(game);
			}
			// In war3, non-targeted spells cannot be interrupted by pausing on spell events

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
					if (!canUseAfterCastTime(game)) {
						cleanupInputs();
						return this.unit.pollNextOrderBehavior(game);
					}
				}
				// should have already checked castable above, as no time delay
				if (!hasManaForCast(game)) {
					cleanupInputs();
					return this.unit.pollNextOrderBehavior(game);
				}

				beginCasting(game);
				final CBehavior castingBehavior = this.unit.getCurrentBehavior();
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, null);
				if ((this.unit.getCurrentBehavior() != castingBehavior) && !this.unit.isDead()) {
					return leaveCastEndedInEvent(game);
				}
				this.doneCastTime = true;
			}
			CBehavior beh = tryDoEffect(game);
			if (beh != null) {
				if (beh != this) {
					cleanupInputs();
				}
				return beh;
			}
			CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
			if (newBehavior != null) {
				localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
				return endItemCast(game, newBehavior);
			}
			if (!this.channeling) {
				cleanupInputs();
				return endItemCast(game, this.unit.pollNextOrderBehavior(game));
			}
		} else {
			final int ticksSinceCast = game.getGameTurnTick() - this.castStartTick;
			if (!this.doneCastTime && ticksSinceCast >= this.castTimeEndTick) {
				final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
				this.ability.checkCanUse(game, unit, issuingPlayerIndex, orderId, autoOrder, activation);
				if (!activation.isOk()) {
					cleanupInputs();
					return this.unit.pollNextOrderBehavior(game);
				}

				beginCasting(game);
				CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
				if (newBehavior != null) {
					localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
					return newBehavior;
				}

				final CBehavior castingBehavior = this.unit.getCurrentBehavior();
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, null);
				if ((this.unit.getCurrentBehavior() != castingBehavior) && !this.unit.isDead()) {
					return leaveCastEndedInEvent(game);
				}

				if (!this.channeling) {
					this.unit.getUnitAnimationListener().playAnimation(this.firstAnimation, this.ability.getCastingPrimaryTag(),
							this.ability.getCastingSecondaryTags(), 1.0f, true);
					this.firstAnimation = false;
					this.unit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND, SequenceUtils.EMPTY, true);
				}
				this.doneCastTime = true;
				this.castPoint.start(game, getCastPoint());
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
			if (this.doneEffect && !this.channeling && backswingOver(game, ticksSinceCast)) {
				cleanupInputs();
				return this.unit.pollNextOrderBehavior(game);
			}
		}
		return this;
	}

	/**
	 * The backswing follows the cast point (1.29: the cast ends castbsw after the effect, at its exact time and not on
	 * a step).
	 */
	private void startBackswing(final CSimulation game) {
		if (this.backswing == null) {
			this.backswing = new CExactExpiry();
		}
		this.backswing.start(game, getCastPoint() + this.unit.getCastBackswingPoint());
	}

	private float getCastPoint() {
		return this.effectAtCastStart ? 0 : this.unit.getCastPoint();
	}

	private boolean backswingOver(final CSimulation game, final int ticksSinceCast) {
		if (this.backswing == null) {
			return ticksSinceCast >= this.backswingTicks;
		}
		return this.backswing.isDue(game) && this.backswing.check(game, this::endBackswingInStep);
	}

	private void endBackswingInStep(final CSimulation game) {
		if (!this.doneEffect || this.channeling || (this.unit.getCurrentBehavior() != this) || this.unit.isDead()
				|| this.unit.isRemovedFromGame()) {
			return;
		}
		cleanupInputs();
		this.unit.beginBehavior(game, this.unit.pollNextOrderBehavior(game));
	}

	/** Past the cast point: the effect, then a channel tick; a behavior to switch to, or null. */
	private CBehavior effectAtPoint(final CSimulation game) {
		CBehavior beh = tryDoEffect(game);
		if (beh != null) {
			// The same spell ordered again in its effect event keeps the inputs of its new cast.
			if (beh != this) {
				cleanupInputs();
			}
			return beh;
		}
		CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
		if (newBehavior != null) {
			localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
			return newBehavior;
		}
		return null;
	}

	/** A cast point inside a step takes effect at its exact time (1.29), not on a step. */
	private void effectAtCastPoint(final CSimulation game) {
		if (!this.doneCastTime || this.doneEffect || (this.unit.getCurrentBehavior() != this)
				|| this.unit.isDead() || this.unit.isRemovedFromGame()) {
			return;
		}
		final CBehavior next = effectAtPoint(game);
		if ((next != null) && (next != this)) {
			this.unit.beginBehavior(game, next);
		}
	}

	/**
	 * Measured on 1.29: a script that uses an item starts its cooldown with the order, so at the end of the casting time
	 * a running cooldown does not refuse the cast; all else that does still counts. The mana is checked after this.
	 */
	private boolean canUseAfterCastTime(final CSimulation game) {
		if (!this.unit.getAbilities().contains(this.ability)) {
			// The item went while the unit was stunned, which holds the cast back without ending it.
			return false;
		}
		return canUseCoolingDown(game, this.unit, this.ability, this.localStore, this.issuingPlayerIndex, this.orderId,
				this.autoOrder);
	}

	/** Whether nothing but a running cooldown refuses the cast. */
	static boolean canUseCoolingDown(final CSimulation game, final CUnit unit, final AbilityBuilderActiveAbility ability,
			final Map<String, Object> localStore, final int playerIndex, final int orderId, final boolean autoOrder) {
		final AfterCastTimeReceiver activation = new AfterCastTimeReceiver();
		ability.checkCanUse(game, unit, playerIndex, orderId, autoOrder, activation);
		if (activation.isOk() || activation.disabled || !activation.coolingDown) {
			return activation.isOk();
		}
		// The check stops at the cooldown and does not get to the conditions of the spell itself.
		final List<ABCondition> conditions = ability.getConfig().getExtraCastConditions();
		if (conditions != null) {
			for (final ABCondition condition : conditions) {
				if (!condition.callback(game, unit, localStore, -1)) {
					return false;
				}
			}
		}
		return true;
	}

	private static final class AfterCastTimeReceiver extends BooleanAbilityActivationReceiver {
		private boolean disabled;
		private boolean coolingDown;

		@Override
		public void disabled() {
			super.disabled();
			this.disabled = true;
		}

		@Override
		public void cooldownNotYetReady(final float cooldownRemaining, final float cooldownMax) {
			super.cooldownNotYetReady(cooldownRemaining, cooldownMax);
			this.coolingDown = true;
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
			final War3ID cooldownKey = CBehaviorAbilityBuilderBase.cooldownKey(this.ability);
			final float cooldown = CUnitBonuses.cooldown(this.unit, this.ability,
					this.ability.getCooldown());
			if (this.channeling) {
				game.unitLoopSoundEffectEvent(this.unit, this.ability.getAlias());
			} else {
				game.unitSoundEffectEvent(this.unit, this.ability.getAlias());
			}
			this.doneEffect = true;

			// As for the other spells (1.29): the effect event still sees the mana from before the cast and no cooldown;
			// the cost is paid after it, and the cooldown starts after the effect.
			// Taken before the event: an order given in it may use another item.
			final CItem item = CAbilityInventory.takeItemToCharge(this.unit, this.ability);
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this.ability, null);
			this.unit.setMana(Math.max(0, this.unit.getMana() - manaCost));
			if (!this.unit.isDead()
					&& ((this.unit.getCurrentBehavior() != castingBehavior) || !this.doneEffect)) {
				// Measured on 1.29: a caster that a script stopped, placed or ordered anew in the effect event pays the
				// mana, and the effect does not happen.
				CAbilityInventory.spendItemCharge(game, this.unit, item);
				this.unit.beginCooldown(game, cooldownKey, cooldown);
				this.unit.endIfInterrupted(game, this);
				return this.unit.getCurrentBehavior();
			}
			this.ability.runEndCastingActions(game, unit, orderId);
			this.channeling = (boolean) localStore.get(ABLocalStoreKeys.CHANNELING);
			// 1.29: a spell without a target takes its Effectart on the caster, the caster being its target.
			game.createTemporarySpellEffectOnUnit(this.unit, this.ability.getAlias(), CEffectType.EFFECT);
			chargeItem(game, item);
			if (!this.unit.isRemovedFromGame() && !CBehaviorAbilityBuilderBase.hasEndedOwnCooldown(this.ability)) {
				this.unit.beginCooldown(game, cooldownKey, cooldown);
			}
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
			final boolean goesOn = this.doChannelTick(game, this.unit);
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

	/** An item ability of an item that is in no inventory slot is used the moment it is picked up; a carried item casts. */
	private boolean usedOnPickup() {
		final Object slot = this.localStore.get(ABLocalStoreKeys.ITEMSLOT);
		return (this.ability.getItem() != null) && this.ability.getItem().getItemType().isActivelyUsed()
				&& ((slot == null) || (((Integer) slot) < 0));
	}

	@Override
	public void begin(final CSimulation game) {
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

			CBehavior beh = tryDoEffect(game);
			if (beh != null) {
				cleanupInputs();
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

	public boolean doChannelTick(CSimulation game, CUnit caster) {
		this.ability.runChannelTickActions(game, caster, orderId);
		return (boolean) localStore.get(ABLocalStoreKeys.CHANNELING);
	}

	@Override
	public void end(final CSimulation game, boolean interrupted) {
		if (this.backswing != null) {
			this.backswing.cancel(game);
		}
		checkEndChannel(game, interrupted);
		if (!this.castEventsFired) {
			return;
		}
		this.castEventsFired = false;
		Boolean preventEndEvents = (Boolean) this.localStore.get(ABLocalStoreKeys.PREVENTENDEVENTS + this.castId);
		if (preventEndEvents == null || !preventEndEvents) {
			if (!interrupted) {
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, null);
			}
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, null);
		}
	}

	private void checkEndChannel(final CSimulation game, final boolean interrupted) {
		if (this.channeling) {
			this.channeling = false;
			this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
			endChannel(game, interrupted);
		}
	}

	private void endChannel(CSimulation game, boolean interrupted) {
		this.localStore.put(ABLocalStoreKeys.INTERRUPTED, interrupted);
		game.unitStopSoundEffectEvent(this.unit, this.ability.getAlias());
		this.ability.runEndChannelActions(game, unit, orderId);
	}

	/**
	 * Measured on 1.29: a cast whose caster is stunned in one of its events ends there; it does not go on after the stun.
	 */
	private CBehavior leaveCastEndedInEvent(final CSimulation game) {
		this.unit.endIfInterrupted(game, this);
		cleanupInputs();
		return this.unit.getCurrentBehavior();
	}

	/** The actions at the end of the casting time; a channel starts in them, so whatever ends the cast now ends it too. */
	private void beginCasting(final CSimulation game) {
		this.ability.runBeginCastingActions(game, this.unit, this.orderId);
		this.channeling = (boolean) this.localStore.get(ABLocalStoreKeys.CHANNELING);
	}

	private void cleanupInputs() {
		this.ability.cleanupInputs(this.castId);
	}

	@Override
	public int getHighlightOrderId() {
		return this.ability.getBaseOrderId();
	}

	/** Whether the unit took this cast up by itself (autocast) rather than by an order. */
	public boolean isAutoOrder() {
		return this.autoOrder;
	}

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("castEventsFired")) {
			this.castEventsFired = this.castStartTick != 0;
		}
	}

	public void setCastId(int castId) {
		if (castId != this.castId) {
			ABLocalStoreKeys.cleanUpEndedCast(this.localStore, this.castId);
		}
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
		return ability;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}
}
