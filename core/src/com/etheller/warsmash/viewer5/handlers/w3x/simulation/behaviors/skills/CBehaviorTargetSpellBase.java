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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveAndTargetableVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.IgnoringAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CBehaviorTargetSpellBase extends CAbstractRangedBehavior {
	/**
	 * Measured on 1.29: a creep's own cast begins on a target up to this much farther than the cast range (an
	 * Ensnare on a Footman walking away at 563 with a range of 500).
	 */
	public static final float AUTO_CAST_REACH_SLACK = 64;

	protected final CAbilitySpellBase ability;
	private float reachSlack;
	private boolean autoOrder;
	private final AbilityTargetStillAliveAndTargetableVisitor stillAliveVisitor;
	private int castStartTick = 0;
	private boolean doneEffect = false;
	private boolean channeling = false;
	private boolean channeled;
	/**
	 * A spell a script orders a hidden caster to cast keeps a target the fog hides (measured on 1.29: Dark Conversion
	 * by a hidden caster); a caster on the map drops it (Mass Teleport onto a unit out of its player's sight).
	 */
	private boolean throughFog = false;
	private boolean castEventsFired = false;
	private int orderedTick;
	private int castEventTick = -1;
	private final CExactExpiry castPoint = new CExactExpiry();
	/** Null in games saved before the backswing ended at its exact time; those end on whole steps. */
	private CExactExpiry backswing;

	public CBehaviorTargetSpellBase(final CUnit unit, final CAbilitySpellBase ability) {
		super(unit);
		this.ability = ability;
		this.stillAliveVisitor = new AbilityTargetStillAliveAndTargetableVisitor();
	}

	public CBehavior reset(CSimulation game, final CWidget target) {
		return reset(game, target, false);
	}

	public CBehavior reset(CSimulation game, final CWidget target, final boolean autoOrder) {
		this.reachSlack = autoOrder ? AUTO_CAST_REACH_SLACK : 0;
		this.autoOrder = autoOrder;
		this.throughFog = game.isScriptTargetOrder() && this.unit.isHidden();
		this.orderedTick = game.getGameTurnTick();
		this.castStartTick = 0;
		this.castPoint.cancel(game);
		cancelBackswing(game);
		this.castEventTick = -1;
		this.doneEffect = false;
		this.channeling = false;
		this.channeled = false;
		this.castEventsFired = false;
		return innerReset(game, target, false);
	}

	public CBehavior reset(CSimulation game, final AbilityPointTarget target) {
		this.autoOrder = false;
		this.orderedTick = game.getGameTurnTick();
		this.castStartTick = 0;
		this.castPoint.cancel(game);
		cancelBackswing(game);
		this.doneEffect = false;
		this.channeling = false;
		this.channeled = false;
		this.castEventsFired = false;
		return innerReset(game, target, false);
	}

	@Override
	public boolean isAutoOrder() {
		return this.autoOrder;
	}

	/** For abilities that start this behavior through the plain reset, which takes no autocast reach slack. */
	public void setAutoOrder(final boolean autoOrder) {
		this.autoOrder = autoOrder;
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
	public boolean isInBackswing() {
		return this.doneEffect && !this.channeling;
	}

	@Override
	public boolean leavesAnimation() {
		return this.doneEffect && (!this.channeled || !this.ability.hasCastBackswing());
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		if (this.channeling || this.doneEffect || (this.castStartTick != 0)) {
			// Measured on 1.29: once the cast has started the caster stays, also when the target leaves the range
			// during the cast point or the effect moved it out of range (a teleport).
			return true;
		}
		// The slack is that of a caster that begins where it stands; one that follows its target judges by its readings.
		return reaches(simulation, this.ability.getCastRange() + (isFollowingTarget() ? 0 : this.reachSlack));
	}

	private boolean reaches(final CSimulation simulation, final float castRange) {
		return reachesTarget(simulation, castRange) || ((this.ability.getCastRange() <= 0)
				&& (this.target instanceof CUnit)
				&& this.unit.canReachByFootprint((CUnit) this.target, simulation.getPathingGrid(), 0f));
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if ((this.castStartTick == 0) && isTurningToCast(withinFacingWindow)) {
			return this;
		}
		if (this.doneEffect && this.channeling) {
			// A one-shot cast animation plays once, a channel keeps its animation running until it ends.
			this.unit.getUnitAnimationListener().playAnimation(false, this.ability.getCastingPrimaryTag(),
					this.ability.getCastingSecondaryTags(), 1.0f, true);
		}
		if (this.castStartTick == 0) {
			if (!hasMana(simulation)) {
				return endForLackOfMana(simulation);
			}
			endWalkToTarget(simulation);
			this.castStartTick = simulation.getGameTurnTick();
			this.castPoint.start(simulation, castPointSeconds());
			startBackswing(simulation);
			if (!this.castEventsFired) {
				this.castEventsFired = true;
				if (this.autoOrder) {
					this.unit.onAutocastBegins(simulation, this.ability);
				}
				final CBehavior prevBeh = this.unit.getCurrentBehavior();
				this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this.ability,
						this.target);
				if (isEndedInEvent(prevBeh) && !this.unit.isDead()) {
					this.unit.endIfInterrupted(simulation, prevBeh);
					CUnitScriptPlacement.finishCastStoppedInChannelEvent(this.unit, simulation, this.ability);
					return this.unit.getCurrentBehavior();
				}
				if ((this.unit.getCurrentBehavior() == prevBeh)
						&& !this.ability.canBeginCast(simulation, this.unit, this.target)) {
					// Measured on 1.29 (Force of Nature without a tree): the channel event fires, then the cast ends
					// with the finish and endcast events, with no cast or effect event, mana or cooldown.
					this.castEventsFired = false;
					this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability,
							this.target);
					this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability,
							this.target);
					this.doneEffect = true;
					this.castPoint.cancel(simulation);
					cancelBackswing(simulation);
					return this.unit.pollNextOrderBehavior(simulation);
				}
				final int castingTicks = this.ability.isCastingTimeBeforeCast()
						? CTimer.wholeSteps(this.ability.getCastingTime())
						: 0;
				if (castingTicks > 0) {
					this.castEventTick = this.castStartTick + castingTicks;
					this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND,
							SequenceUtils.EMPTY, 1.0f, true);
				}
				else {
					this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability,
							this.target);
				}
				if (isEndedInEvent(prevBeh)) {
					this.unit.endIfInterrupted(simulation, prevBeh);
					return this.unit.getCurrentBehavior();
				}
			}
			if (this.castEventTick < 0) {
				startCastAnimation();
			}
		}
		if (this.castEventTick >= 0) {
			// Measured on 1.29: the casting time runs between the channel and cast events, and the cast point and the
			// cast animation start at the cast event.
			if (simulation.getGameTurnTick() < this.castEventTick) {
				return this;
			}
			final CBehavior dropped = recheckTarget(simulation);
			if (dropped != null) {
				return dropped;
			}
			this.castEventTick = -1;
			this.castStartTick = simulation.getGameTurnTick();
			this.castPoint.start(simulation, castPointSeconds());
			startBackswing(simulation);
			final CBehavior prevBeh = this.unit.getCurrentBehavior();
			this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, this.target);
			if (isEndedInEvent(prevBeh)) {
				this.unit.endIfInterrupted(simulation, prevBeh);
				return this.unit.getCurrentBehavior();
			}
			startCastAnimation();
		}
		if (this.doneEffect || (this.castPoint.isDue(simulation)
				&& this.castPoint.check(simulation, this::effectAtCastPoint))) {
			final CBehavior next = effect(simulation);
			if (next != null) {
				return next;
			}
			if (!this.castEventsFired) {
				// The cast was ended in its effect or in a tick of its channel: the unit does what it was then told.
				return this.unit.getCurrentBehavior();
			}
		}
		if (this.doneEffect && !this.channeling && backswingOver(simulation)) {
			endWalk(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		return this;
	}

	/**
	 * Whether a script stopped or stunned the caster, or gave it another order, in an event of this cast. A cast stunned in
	 * its event ends there and does not go on after the stun. A new order may take over the walk the caster came by, so that
	 * the unit's behavior is the same as before; the cast has ended then ({@link #endMove}).
	 */
	private boolean isEndedInEvent(final CBehavior castingBehavior) {
		return (this.unit.getCurrentBehavior() != castingBehavior) || !this.castEventsFired;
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

	/** Measured on 1.29: a spell cast from an item has no cast point, it takes effect once the unit faces the target. */
	private float castPointSeconds() {
		if (isItemSpellCast()) {
			return 0;
		}
		return this.ability.getCastPoint(this.unit);
	}

	private boolean isItemSpellCast() {
		final CAbilityInventory inventory = this.unit.getInventoryData();
		return (inventory != null) && inventory.isItemSpellCast(this.ability);
	}

	/** An item spell has no backswing either (1.29: the hero acts at once after Finger of Pain from a Crown). */
	private float backswingEndSeconds() {
		if (isItemSpellCast()) {
			return 0;
		}
		if (!this.ability.hasCastBackswing()) {
			return this.ability.getCastPoint(this.unit);
		}
		return this.ability.getCastPoint(this.unit) + this.unit.getCastBackswingPoint();
	}

	/**
	 * The backswing follows the cast point (1.29: effect at castpt, the cast ends castbsw later, at its exact time and
	 * not on a step).
	 */
	private void startBackswing(final CSimulation simulation) {
		if (this.backswing == null) {
			this.backswing = new CExactExpiry();
		}
		this.backswing.start(simulation, backswingEndSeconds());
	}

	private void cancelBackswing(final CSimulation simulation) {
		if (this.backswing != null) {
			this.backswing.cancel(simulation);
		}
	}

	private boolean backswingOver(final CSimulation simulation) {
		if (this.backswing == null) {
			return (simulation.getGameTurnTick() - this.castStartTick) >= CTimer.wholeSteps(
					this.ability.getCastPoint(this.unit) + this.unit.getCastBackswingPoint());
		}
		return this.backswing.isDue(simulation) && this.backswing.check(simulation, this::endBackswingInStep);
	}

	private void endBackswingInStep(final CSimulation simulation) {
		if (this.doneEffect && !this.channeling && (this.unit.getCurrentBehavior() == this) && !this.unit.isDead()) {
			this.unit.beginBehavior(simulation, this.unit.pollNextOrderBehavior(simulation));
		}
	}

	private boolean hasMana(final CSimulation simulation) {
		return this.unit.getMana() >= CReleaseCheats.manaCost(simulation, this.unit, this.ability.getManaCost());
	}

	private CBehavior endForLackOfMana(final CSimulation simulation) {
		simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
				CommandStringErrorKeys.NOT_ENOUGH_MANA);
		return this.unit.pollNextOrderBehavior(simulation);
	}

	/**
	 * Measured on 1.29: the target is looked at again when the casting time ends and when the cast point ends, not in
	 * between, and a unit may then be the range buffer farther away. One that got out of that has the caster walk after
	 * it and cast anew, for no mana. Null when the cast goes on.
	 */
	private CBehavior recheckTarget(final CSimulation simulation) {
		if (isTargetValid(simulation)) {
			final float extra = (this.target instanceof AbilityPointTarget) ? this.reachSlack
					: simulation.getGameplayConstants().getSpellCastRangeBuffer();
			if (reaches(simulation, this.ability.getCastRange() + extra)) {
				return null;
			}
			if (!this.unit.isMovementDisabled()) {
				this.castStartTick = 0;
				this.castEventTick = -1;
				this.castPoint.cancel(simulation);
				return walkAgain(simulation);
			}
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	/** The effect at the cast point, then a channel tick; a behavior to switch to, or null. */
	private CBehavior effect(final CSimulation simulation) {
		boolean wasEffectDone = this.doneEffect;
		final CBehavior castingBehavior = this.unit.getCurrentBehavior();
		if (!wasEffectDone) {
			if (castPointSeconds() > 0) {
				final CBehavior dropped = recheckTarget(simulation);
				if (dropped != null) {
					return dropped;
				}
			}
			if (!this.ability.canTakeEffect(simulation, this.unit, this.target)) {
				return this.unit.pollNextOrderBehavior(simulation);
			}
			this.doneEffect = true;
			if (!hasMana(simulation)) {
				return endForLackOfMana(simulation);
			}
			final int manaCost = CReleaseCheats.manaCost(simulation, this.unit, this.ability.getManaCost());
			// The effect may take the ability from the unit or use its item up.
			final War3ID cooldownKey = this.ability.getCooldownKey();
			final float cooldown = CUnitBonuses.cooldown(this.unit, this.ability,
					this.ability.getCooldown());
			// 1.29: the effect event still sees the mana from before the cast and no cooldown; the cost is paid after it,
			// and the cooldown starts after the effect and the item charge.
			// Taken before the event: an order given in it may use another item.
			final CItem item = CAbilityInventory.takeItemToCharge(this.unit, this.ability);
			this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this.ability, this.target);
			this.unit.setMana(Math.max(0, this.unit.getMana() - manaCost));
			if (!this.unit.isDead()
					&& ((this.unit.getCurrentBehavior() != castingBehavior) || !this.doneEffect)) {
				// Measured on 1.29: a caster that a script stopped, placed or ordered anew in the effect event pays the
				// mana, and the effect does not happen.
				CAbilityInventory.spendItemCharge(simulation, this.unit, item);
				this.unit.beginCooldown(simulation, cooldownKey, cooldown);
				this.unit.endIfInterrupted(simulation, castingBehavior);
				return this.unit.getCurrentBehavior();
			}
			this.channeling = this.ability.doEffect(simulation, this.unit, this.target);
			CAbilityInventory.spendItemCharge(simulation, this.unit, item);
			if (!this.unit.isRemovedFromGame()) {
				this.unit.beginCooldown(simulation, cooldownKey, cooldown);
			}
			if (this.channeling) {
				simulation.unitLoopSoundEffectEvent(this.unit, this.ability.getAlias());
			}
			else {
				simulation.unitSoundEffectEvent(this.unit, this.ability.getAlias());
			}
		}
		this.channeled |= this.channeling;
		if (!wasEffectDone && isTakenFromCast(castingBehavior)) {
			checkEndChannel(simulation, true);
			return this.unit.getCurrentBehavior();
		}
		if (this.channeling && this.ability.isChannelBroken(this.unit, this.target)) {
			end(simulation, true);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (this.channeling) {
			final boolean goesOn = this.ability.doChannelTick(simulation, this.unit, this.target);
			if (isTakenFromCast(castingBehavior)) {
				checkEndChannel(simulation, true);
				return this.unit.getCurrentBehavior();
			}
			if (!goesOn) {
				checkEndChannel(simulation, false);
				if (this.ability.isCastOverWithChannel(simulation, this.unit, this.target)) {
					endWalk(simulation);
					return this.unit.pollNextOrderBehavior(simulation);
				}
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

	/** A cast point inside a step takes effect at its exact time (1.29: 0.452 s after the cast, not on a step). */
	private void effectAtCastPoint(final CSimulation simulation) {
		if (this.doneEffect || (this.unit.getCurrentBehavior() != this) || this.unit.isDead()) {
			return;
		}
		final CBehavior next = effect(simulation);
		if ((next != null) && (next != this)) {
			this.unit.beginBehavior(simulation, next);
		}
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return this.doneEffect || (this.castStartTick != 0) || isTargetValid(simulation);
	}

	/** Looked at on the way to the target and again when the casting time and the cast point end. */
	protected boolean isTargetValid(final CSimulation simulation) {
		final CUnit targetUnit = this.throughFog ? this.target.visit(AbilityTargetVisitor.UNIT) : null;
		if (targetUnit != null) {
			return !targetUnit.isDead() && !targetUnit.isHidden() && targetUnit.canBeTargetedBy(simulation, this.unit,
					true, this.ability.getTargetsAllowed(), IgnoringAbilityTargetCheckReceiver.<CWidget>getInstance(), true);
		}
		return this.target.visit(this.stillAliveVisitor.reset(simulation, this.unit,
				this.ability.getTargetsAllowed()));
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
		this.castStartTick = 0;
		this.castPoint.cancel(simulation);
		cancelBackswing(simulation);
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		cancelBackswing(game);
		checkEndChannel(game, interrupted);
		if (this.castEventsFired) {
			this.castEventsFired = false;
			if (!interrupted && this.doneEffect) {
				this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, this.target);
				finishCastAnimation();
			}
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, this.target);
		}
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
		// A walk that brought the caster into range ends after a spell without a cast point has begun its channel.
		if (interrupted) {
			checkEndChannel(game, true);
			if (this.castEventsFired && (this.castStartTick != 0)) {
				// A cast interrupted in its events, before the walk gave way to it.
				end(game, true);
				this.doneEffect = false;
			}
		}
	}

	private void checkEndChannel(final CSimulation game, final boolean interrupted) {
		if (this.channeling) {
			this.channeling = false;
			endChannel(game, interrupted);
		}
	}

	private void endChannel(CSimulation game, boolean interrupted) {
		game.unitStopSoundEffectEvent(this.unit, this.ability.getAlias());
		this.ability.doChannelEnd(game, this.unit, this.target, interrupted);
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
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.SPELL;
	}
}
