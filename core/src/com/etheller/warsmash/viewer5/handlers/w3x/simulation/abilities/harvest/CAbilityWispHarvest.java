package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityWispHarvest extends AbstractGenericSingleIconActiveAbility {
	public static final Set<CTargetType> TREE_ALIVE_TYPE_ONLY = Collections
			.unmodifiableSet(EnumSet.of(CTargetType.TREE, CTargetType.ALIVE));

	private int lumberPerInterval;
	private float artAttachmentHeight;
	private float castRange;
	private float periodicIntervalLength;
	private int periodicIntervalLengthTicks;
	private CBehaviorWispHarvest behaviorWispHarvest;
	/** Taken from the unit (another type, a script): the work it was doing with it ends. */
	private boolean lost;

	public CAbilityWispHarvest(final int handleId, final War3ID code, final War3ID alias, final int lumberPerInterval,
			final float artAttachmentHeight, final float castRange, final float periodicIntervalLength) {
		super(handleId, code, alias);
		this.lumberPerInterval = lumberPerInterval;
		this.artAttachmentHeight = artAttachmentHeight;
		this.castRange = castRange;
		this.periodicIntervalLength = periodicIntervalLength;
		this.periodicIntervalLengthTicks = intervalTicks(periodicIntervalLength);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.lost = false;
		this.behaviorWispHarvest = new CBehaviorWispHarvest(unit, this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.lost = true;
	}

	public boolean isLost() {
		return this.lost;
	}

	/** Another Wisp can have its tree. */
	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		// made only once the ability is first switched on
		if (this.behaviorWispHarvest != null) {
			this.behaviorWispHarvest.end(game, true);
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		if (isOwnEntangledMine(caster, target)) {
			return caster.getBoardTransportBehavior().reset(game, OrderIds.move, target);
		}
		return this.behaviorWispHarvest.reset(game, target);
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		// The melee AI sends every worker the generic harvest order.
		if (orderId == OrderIds.harvest) {
			innerCheckCanTarget(game, unit, orderId, target, receiver);
		}
		else {
			super.checkCanTarget(game, unit, playerIndex, orderId, autoOrder, target, receiver);
		}
	}

	/**
	 * A harvest order on the player's Entangled Gold Mine sends the Wisp into it, as the melee AI does.
	 */
	private static boolean isOwnEntangledMine(final CUnit caster, final CWidget target) {
		return (target instanceof CUnit) && (((CUnit) target).getPlayerIndex() == caster.getPlayerIndex())
				&& (((CUnit) target).getFirstAbilityOfType(CAbilityEntangledMine.class) != null);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public int getBaseOrderId() {
		return isToggleOn() ? OrderIds.returnresources : OrderIds.wispharvest;
	}

	@Override
	public boolean isToggleOn() {
		return false;
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.useOk();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (target instanceof CDestructable) {
			if (target.canBeTargetedBy(game, unit, TREE_ALIVE_TYPE_ONLY, receiver)) {
				receiver.targetOk(target);
			}
		}
		else if (isOwnEntangledMine(unit, target)) {
			receiver.targetOk(target);
		}
		else {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_TREE);
		}
	}

	@Override
	protected void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		innerCheckCanTarget(game, unit, orderId, target, receiver);
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if ((orderId == OrderIds.returnresources) && isToggleOn()) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	public float getArtAttachmentHeight() {
		return this.artAttachmentHeight;
	}

	private static int intervalTicks(final float duration) {
		return CTimer.wholeSteps(duration);
	}

	public int getPeriodicIntervalLengthTicks() {
		return this.periodicIntervalLengthTicks;
	}

	public int getLumberPerInterval() {
		return this.lumberPerInterval;
	}

	public float getCastRange() {
		return this.castRange;
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	public void setLumberPerInterval(final int lumberPerInterval) {
		this.lumberPerInterval = lumberPerInterval;
	}

	public void setArtAttachmentHeight(final float artAttachmentHeight) {
		this.artAttachmentHeight = artAttachmentHeight;
	}

	public void setCastRange(final float castRange) {
		this.castRange = castRange;
	}

	public void setPeriodicIntervalLength(final float periodicIntervalLength) {
		this.periodicIntervalLength = periodicIntervalLength;
		this.periodicIntervalLengthTicks = intervalTicks(periodicIntervalLength);
	}

	@Override
	public boolean isPhysical() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return false;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.CORE;
	}

}
