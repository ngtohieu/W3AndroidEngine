package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Shadowmeld: at night (or always, for the permanent item version) the unit fades out of sight while it stands still,
 * and shows again as soon as it moves, attacks, casts or the day breaks. Its Hide order makes it stand still and stop
 * acquiring targets, so that it stays hidden.
 */
public class CAbilityShadowmeld extends CAbilityNoTargetSpellBase {
	/** The fade starts this long after the unit came to rest. */
	private static final float REST_SECONDS = 0.01f;

	private float fadeDuration;
	private float dayNightDuration;
	private float actionDuration;
	private boolean permanent;

	private final StateModBuff invisibility = new StateModBuff(StateModBuffType.INVISIBLE, 1);
	private boolean melded;
	private boolean eligible;
	private boolean lastBlockedByDay;
	private boolean lastBlockedByAction;
	/** An action that began while the unit stood holds the fade back until then. */
	private int actionWaitEndTick;
	private COrder lastSeenOrder;
	private boolean orderSeen;
	private int meldTick;
	private int unseenUntilTick = Integer.MIN_VALUE;

	public CAbilityShadowmeld(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.ambush;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.fadeDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.dayNightDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.actionDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.permanent = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_D + level, 0);
		setCastingPrimaryTag(PrimaryTag.STAND);
		setCastingSecondaryTags(SequenceUtils.EMPTY);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		super.onAdd(game, unit);
		// Measured on 1.29: a unit made at night counts as unseen by its enemies for its first 0.1 s.
		this.unseenUntilTick = game.isNight() ? game.getGameTurnTick() + CTimer.wholeSteps(0.1f)
				: Integer.MIN_VALUE;
	}

	public boolean isUnseenAfterCreation(final CSimulation game) {
		return game.getGameTurnTick() <= this.unseenUntilTick;
	}

	/** Whether the unit can hide now: at night, or at any time with the permanent kind. */
	public boolean isDark(final CSimulation game) {
		return this.permanent || game.isNight();
	}

	// Measured on 1.29: the order is refused by day.
	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if (isDark(game)) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public boolean firesSpellEvents() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return false;
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		// Measured: the fade starts when the order is given, not at the cast point, and takes the fade time alone,
		// also right after moving or at the start.
		if ((orderId == OrderIds.ambush) && isDark(game) && !this.melded) {
			this.eligible = true;
			this.meldTick = game.getGameTurnTick() + CTimer.wholeSteps(this.fadeDuration);
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		return true;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (isDisabled()) {
			return;
		}
		final boolean dark = isDark(game);
		final boolean acting = isActing(unit);
		final boolean nowEligible = dark && !acting && !unit.isDead();
		final int tick = game.getGameTurnTick();
		final boolean ordered = takeNewOrder(unit);
		if (nowEligible && !this.eligible) {
			if (this.lastBlockedByDay) {
				this.meldTick = tick + CTimer.wholeSteps(this.dayNightDuration);
			}
			else if (this.lastBlockedByAction) {
				this.meldTick = Math.max(tick + CTimer.ceilSteps(this.fadeDuration + REST_SECONDS),
						this.actionWaitEndTick + CTimer.wholeSteps(this.fadeDuration));
			}
			else {
				this.meldTick = tick + CTimer.wholeSteps(this.fadeDuration);
			}
		}
		else if (nowEligible && ordered) {
			// An order the unit carries out where it stands (hold position) shows it like any other.
			this.actionWaitEndTick = tick + CTimer.wholeSteps(this.actionDuration);
			this.meldTick = this.actionWaitEndTick + CTimer.wholeSteps(this.fadeDuration);
			if (this.melded) {
				unmeld(game, unit);
			}
		}
		else if (!nowEligible) {
			if (this.eligible && acting) {
				this.actionWaitEndTick = tick + CTimer.wholeSteps(this.actionDuration);
			}
			this.lastBlockedByDay = !dark;
			this.lastBlockedByAction = acting;
			if (this.melded) {
				unmeld(game, unit);
			}
		}
		this.eligible = nowEligible;
		if (this.eligible && !this.melded && (tick >= this.meldTick)) {
			this.melded = true;
			unit.addStateModBuff(this.invisibility);
			unit.computeUnitState(game, StateModBuffType.INVISIBLE);
		}
	}

	/** Whether the unit took an order since the last step, a stop and the hide order aside. */
	private boolean takeNewOrder(final CUnit unit) {
		final COrder order = unit.getCurrentOrder();
		final boolean ordered = this.orderSeen && (order != this.lastSeenOrder) && (order != null)
				&& (order.getOrderId() != OrderIds.stop) && (order.getOrderId() != OrderIds.ambush);
		this.lastSeenOrder = order;
		this.orderSeen = true;
		return ordered;
	}

	private boolean isActing(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		if ((behavior == null) || (behavior.getBehaviorCategory() == CBehaviorCategory.IDLE)) {
			return false;
		}
		return !((behavior instanceof CBehaviorNoTargetSpellBase)
				&& (((CBehaviorNoTargetSpellBase) behavior).getAbility() == this));
	}

	private void unmeld(final CSimulation game, final CUnit unit) {
		this.melded = false;
		unit.removeStateModBuff(this.invisibility);
		unit.computeUnitState(game, StateModBuffType.INVISIBLE);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		if (this.melded) {
			unmeld(game, unit);
		}
		this.eligible = false;
		this.lastBlockedByDay = false;
		this.lastBlockedByAction = false;
		this.lastSeenOrder = null;
		this.orderSeen = false;
	}

}
