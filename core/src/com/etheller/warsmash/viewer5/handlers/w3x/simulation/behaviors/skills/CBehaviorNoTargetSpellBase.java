package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitScriptPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CBehaviorNoTargetSpellBase implements CBehavior {
	protected final CUnit unit;
	protected final CAbilitySpellBase ability;
	private int castStartTick = 0;
	/** When the casting time ends and the cast event fires; 0 when there is none to wait for. */
	private int castEventTick = 0;
	private boolean doneEffect = false;
	private boolean channeling = true;
	private boolean channeled;
	private boolean castEventsFired = false;
	private final CExactExpiry castPoint = new CExactExpiry();
	private boolean castPointStarted = false;
	/** Null in games saved before the backswing ended at its exact time; those end on whole steps. */
	private CExactExpiry backswing;

	public CBehaviorNoTargetSpellBase(final CUnit unit, final CAbilitySpellBase ability) {
		this.unit = unit;
		this.ability = ability;
	}

	public CBehaviorNoTargetSpellBase reset() {
		this.castStartTick = 0;
		this.castEventTick = 0;
		this.castPointStarted = false;
		this.doneEffect = false;
		this.channeling = true;
		this.channeled = false;
		this.castEventsFired = false;
		return this;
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
	public boolean isAboutToCast() {
		return (this.castStartTick == 0) && !this.doneEffect;
	}

	@Override
	public boolean isInBackswing() {
		return this.doneEffect && !this.channeling;
	}

	@Override
	public boolean leavesAnimation() {
		return this.doneEffect && (!this.channeled || !this.ability.hasCastBackswing());
	}

	@Override
	public CBehavior update(final CSimulation simulation) {
		if (this.doneEffect && this.channeling) {
			// A one-shot cast animation plays once, a channel keeps its animation running until it ends.
			this.unit.getUnitAnimationListener().playAnimation(false, this.ability.getCastingPrimaryTag(),
					this.ability.getCastingSecondaryTags(), 1.0f, true);
		}
		if (this.castStartTick == 0) {
			this.castStartTick = simulation.getGameTurnTick();
			if (!this.castEventsFired && this.ability.firesSpellEvents()) {
				this.castEventsFired = true;
				final CBehavior prevBeh = this.unit.getCurrentBehavior();
				this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this.ability, null);
				if ((this.unit.getCurrentBehavior() != prevBeh) && !this.unit.isDead()) {
					CUnitScriptPlacement.finishCastStoppedInChannelEvent(this.unit, simulation, this.ability);
					return leaveCastEndedInEvent(simulation);
				}
				final int castingTicks = this.ability.isCastingTimeBeforeCast() && !this.ability.isInstantCast()
						? CTimer.wholeSteps(this.ability.getCastingTime()) : 0;
				if (castingTicks > 0) {
					this.castEventTick = this.castStartTick + castingTicks;
					this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND,
							SequenceUtils.EMPTY, 1.0f, true);
				}
				else {
					this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, null);
				}
				if (this.unit.getCurrentBehavior() != prevBeh) {
					return leaveCastEndedInEvent(simulation);
				}
			}
			if (this.castEventTick == 0) {
				startCastAnimation();
			}
		}
		if (this.castEventTick > 0) {
			// Measured on 1.29: the casting time runs between the channel and cast events, and the cast point and the
			// cast animation start at the cast event.
			if (simulation.getGameTurnTick() < this.castEventTick) {
				return this;
			}
			this.castEventTick = 0;
			this.castStartTick = simulation.getGameTurnTick();
			final CBehavior prevBeh = this.unit.getCurrentBehavior();
			this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, null);
			if (this.unit.getCurrentBehavior() != prevBeh) {
				return leaveCastEndedInEvent(simulation);
			}
			startCastAnimation();
		}
		if (!this.castPointStarted) {
			this.castPointStarted = true;
			this.castPoint.start(simulation, castPointTime());
			// The backswing follows the cast point (1.29: effect at castpt, the cast ends castbsw later, at its exact
			// time and not on a step).
			if (this.backswing == null) {
				this.backswing = new CExactExpiry();
			}
			this.backswing.start(simulation, backswingEndTime());
		}
		if (this.doneEffect || (this.castPoint.isDue(simulation)
				&& this.castPoint.check(simulation, this::effectAtCastPoint))) {
			final CBehavior next = effect(simulation);
			if (next != null) {
				return next;
			}
			if (!this.castEventsFired && !(this.channeled && isCastToldOverInChannel())) {
				// The cast was ended in its effect or in a tick of its channel: the unit does what it was then told.
				return this.unit.getCurrentBehavior();
			}
		}
		if (this.channeling && this.doneEffect && this.castEventsFired && this.ability.isCastToldOverAfterBackswing()
				&& backswingOver(simulation)) {
			tellCastOver(simulation);
			if (this.unit.getCurrentBehavior() != this) {
				return this.unit.getCurrentBehavior();
			}
		}
		if (this.doneEffect && !this.channeling && backswingOver(simulation)) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		return this;
	}

	/** A cast whose caster is stunned in one of its events ends there; it does not go on after the stun. */
	private CBehavior leaveCastEndedInEvent(final CSimulation simulation) {
		this.unit.endIfInterrupted(simulation, this);
		return this.unit.getCurrentBehavior();
	}

	/**
	 * Measured on 1.29: the cast animation starts after the channel and cast events, with a Stand queued behind it, and
	 * nothing replaces it or the animation a script sets around the effect. A spell of an item plays none.
	 */
	private void startCastAnimation() {
		if (isItemSpellCast()) {
			return;
		}
		this.unit.getUnitAnimationListener().playAnimation(true, this.ability.getCastingPrimaryTag(),
				this.ability.getCastingSecondaryTags(), 1.0f, true);
		this.unit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND, SequenceUtils.EMPTY, true);
	}

	/**
	 * Measured on 1.29: a Channel spell puts its caster to Stand when it ends, between the finish and the endcast event,
	 * also over an animation of a script; other spells do not.
	 */
	private void finishCastAnimation() {
		if (!this.ability.hasCastBackswing()) {
			this.unit.getUnitAnimationListener().playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
		}
	}

	/** Measured on 1.29: a spell cast from an item has no cast point and no backswing, whatever the unit's. */
	private float castPointTime() {
		return (this.ability.isInstantCast() || isItemSpellCast()) ? 0 : this.ability.getCastPoint(this.unit);
	}

	private float backswingEndTime() {
		if (this.ability.isInstantCast() || isItemSpellCast()) {
			return 0;
		}
		return this.ability.hasCastBackswing() ? castPointTime() + this.unit.getCastBackswingPoint()
				: castPointTime();
	}

	private boolean isItemSpellCast() {
		final CAbilityInventory inventory = this.unit.getInventoryData();
		return (inventory != null) && inventory.isItemSpellCast(this.ability);
	}

	private boolean backswingOver(final CSimulation simulation) {
		if (this.backswing == null) {
			return (simulation.getGameTurnTick() - this.castStartTick) >= CTimer.wholeSteps(backswingEndTime());
		}
		return this.backswing.isDue(simulation) && this.backswing.check(simulation, this::endBackswingInStep);
	}

	private boolean isCastToldOverInChannel() {
		return this.ability.isCastToldOverAtEffect() || this.ability.isCastToldOverAfterBackswing();
	}

	private void tellCastOver(final CSimulation simulation) {
		this.castEventsFired = false;
		this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, null);
		this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, null);
	}

	private void endBackswingInStep(final CSimulation simulation) {
		if (this.channeling && this.castEventsFired && this.ability.isCastToldOverAfterBackswing()
				&& (this.unit.getCurrentBehavior() == this) && !this.unit.isDead()) {
			tellCastOver(simulation);
			return;
		}
		if (this.doneEffect && !this.channeling && (this.unit.getCurrentBehavior() == this) && !this.unit.isDead()) {
			this.unit.beginBehavior(simulation, this.unit.pollNextOrderBehavior(simulation));
		}
	}

	/** The effect at the cast point, then a channel tick; a behavior to switch to, or null. */
	private CBehavior effect(final CSimulation simulation) {
		boolean wasEffectDone = this.doneEffect;
		final CBehavior castingBehavior = this.unit.getCurrentBehavior();
		if (!wasEffectDone) {
			this.doneEffect = true;
			// Nothing is channelled before the effect: a cast that ends sooner has no channel to end.
			this.channeling = false;
			final int manaCost = CReleaseCheats.manaCost(simulation, this.unit, this.ability.getManaCost());
			if (this.unit.getMana() < manaCost) {
				simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(), CommandStringErrorKeys.NOT_ENOUGH_MANA);
				return this.unit.pollNextOrderBehavior(simulation);
			}
			// The effect may take the ability from the unit or use its item up.
			final War3ID cooldownKey = this.ability.getCooldownKey();
			final float cooldown = CUnitBonuses.cooldown(this.unit, this.ability,
					this.ability.getCooldown());
			// 1.29: the effect event still sees the mana from before the cast and no cooldown; the cost is paid after it,
			// and the cooldown starts after the effect and the item charge.
			// Taken before the event: an order given in it may use another item.
			final CItem item = CAbilityInventory.takeItemToCharge(this.unit, this.ability);
			if (this.ability.firesSpellEvents()) {
				this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this.ability, null);
			}
			this.unit.setMana(Math.max(0, this.unit.getMana() - manaCost));
			if (!this.unit.isDead()
					&& ((this.unit.getCurrentBehavior() != castingBehavior) || !this.doneEffect)) {
				// Measured on 1.29: a caster that a script stopped, placed or ordered anew in the effect event pays the
				// mana, and the effect does not happen.
				CAbilityInventory.spendItemCharge(simulation, this.unit, item);
				this.unit.beginCooldown(simulation, cooldownKey, cooldown);
				return leaveCastEndedInEvent(simulation);
			}
			this.channeling = this.ability.doEffect(simulation, this.unit, null);
			// 1.29: a spell without a target takes its Effectart on the caster, the caster being its target.
			if (this.ability.showsEffectArt()) {
				simulation.createTemporarySpellEffectOnUnit(this.unit, this.ability.getAlias(), CEffectType.EFFECT);
			}
			CAbilityInventory.spendItemCharge(simulation, this.unit, item);
			if (!this.unit.isRemovedFromGame()) {
				this.unit.beginCooldown(simulation, cooldownKey, cooldown);
			}
			if (this.channeling) {
				simulation.unitLoopSoundEffectEvent(this.unit, this.ability.getAlias());
			} else {
				simulation.unitSoundEffectEvent(this.unit, this.ability.getAlias());
			}
			if (this.channeling && this.castEventsFired && this.ability.isCastToldOverAtEffect()) {
				this.castEventsFired = false;
				this.ability.tellCastOverAtEffect(simulation, this.unit);
			}
		}
		this.channeled |= this.channeling;
		if (!wasEffectDone && isTakenFromCast(castingBehavior)) {
			checkEndChannel(simulation, true);
			return this.unit.getCurrentBehavior();
		}
		if (this.channeling) {
			final boolean goesOn = this.ability.doChannelTick(simulation, this.unit, null);
			if (isTakenFromCast(castingBehavior)) {
				checkEndChannel(simulation, true);
				return this.unit.getCurrentBehavior();
			}
			if (!goesOn) {
				checkEndChannel(simulation, false);
			}
		}
		return null;
	}

	/**
	 * Whether what the spell did, or a script on it, took the caster out of this cast: dead, on another order or on a
	 * new cast. While a walk into range ends the behavior of the unit is still that walk, so it is told by the change.
	 */
	private boolean isTakenFromCast(final CBehavior castingBehavior) {
		return (this.unit.getCurrentBehavior() != castingBehavior) || !this.doneEffect || this.unit.isDead();
	}

	/** A cast point inside a step takes effect at its exact time (1.29), not on a step. */
	private void effectAtCastPoint(final CSimulation simulation) {
		if (!this.castPointStarted || this.doneEffect || (this.unit.getCurrentBehavior() != this)
				|| this.unit.isDead()) {
			return;
		}
		final CBehavior next = effect(simulation);
		if ((next != null) && (next != this)) {
			this.unit.beginBehavior(simulation, next);
		}
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		this.castPoint.cancel(game);
		if (this.backswing != null) {
			this.backswing.cancel(game);
		}
		if (this.doneEffect) {
			checkEndChannel(game, interrupted);
		}
		if (this.castEventsFired) {
			this.castEventsFired = false;
			if (!interrupted && this.doneEffect) {
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, null);
				finishCastAnimation();
			}
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, null);
		}
	}

	private void checkEndChannel(final CSimulation game, final boolean interrupted) {
		if (this.channeling) {
			this.channeling = false;
			endChannel(game, interrupted);
		}
	}

	private void endChannel(final CSimulation game, final boolean interrupted) {
		game.unitStopSoundEffectEvent(this.unit, this.ability.getAlias());
		this.ability.doChannelEnd(game, this.unit, null, interrupted);
	}

	@Override
	public int getHighlightOrderId() {
		return this.ability.getBaseOrderId();
	}

	public CAbilitySpellBase getAbility() {
		return this.ability;
	}

	@Override
	public CAbility getCastAbility() {
		return this.ability;
	}

	@Override
	public boolean interruptable() {
		return true;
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
