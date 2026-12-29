package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.inventory;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CShopEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityShopPurhaseItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

public class CBehaviorGiveItemToHero extends CAbstractRangedBehavior {
	private final CAbilityInventory inventory;
	private CItem targetItem;
	private CUnit targetHero;

	public CBehaviorGiveItemToHero(final CUnit unit, final CAbilityInventory inventory) {
		super(unit);
		this.inventory = inventory;
	}

	public CBehavior reset(final CSimulation game, final CItem targetItem, final CUnit targetHero) {
		this.targetItem = targetItem;
		this.targetHero = targetHero;
		return innerReset(game, targetHero);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		if (receivesItems(simulation, this.targetHero)) {
			// Measured on 1.29: the hand-over counts from the centers and needs the distance below the range.
			return distanceBetweenCenters() < simulation.getGameplayConstants().getGiveItemRange();
		}
		if (this.targetHero.getFirstAbilityOfType(CAbilityShopPurhaseItem.class) != null) {
			// Measured on 1.29: a Hero sells from 225 off a merchant's centre and walks up from 235, the sizes of both
			// plus the give range, not the pawn range counted from the building.
			return (distanceBetweenCenters() - this.unit.getUnitType().getCollisionSize()
					- this.targetHero.getUnitType().getCollisionSize()) <= simulation.getGameplayConstants()
							.getGiveItemRange()
					// a merchant whose walls reach further than its size is sold to from the wall
					|| this.unit.isFootprintBeside(this.targetHero, simulation.getPathingGrid());
		}
		// Measured on 1.29: a unit without an inventory or a shop gets the item dropped at its feet, from the drop range.
		return distanceBetweenCenters() <= simulation.getGameplayConstants().getDropItemRange();
	}

	private static boolean receivesItems(final CSimulation simulation, final CUnit receiver) {
		final CAbilityInventory targetInventory = receiver.getInventoryData();
		return (targetInventory != null) && targetInventory.isCanGetItems() && !receiver.isIllusion()
				&& targetInventory.isRequirementsMet(simulation, receiver);
	}

	private double distanceBetweenCenters() {
		final double dx = this.target.getX() - this.unit.getX();
		final double dy = this.target.getY() - this.unit.getY();
		return StrictMath.sqrt((dx * dx) + (dy * dy));
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.dropitem;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (!isItemHeldByGiver()) {
			// Measured on 1.29: an item that left the unit on the way (dropped, given on, removed) is not handed over or
			// pawned on arrival; the order only runs out.
			return this.unit.pollNextOrderBehavior(simulation);
		}
		final CItem item = this.targetItem;
		endWalkToTarget(simulation);
		handOver(simulation, item, this.targetHero);
		if ((this.unit.getCurrentBehavior() != this) || (this.targetItem != item)) {
			// A script of the drop or the pawn event gave the unit a new order.
			return this.unit.getCurrentBehavior();
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	private void handOver(final CSimulation simulation, final CItem item, final CUnit receiver) {
		if (receivesItems(simulation, receiver)) {
			// Measured on 1.29: the item keeps the position it had, it does not move to the new holder.
			this.inventory.dropItem(simulation, this.unit, item, item.getX(), item.getY(), true);
			// The drop event's trigger may have removed the receiver or its inventory: the item stays where it is then.
			if (isFree(item) && receivesItems(simulation, receiver) && !receiver.isRemovalPending()
					&& !receiver.isRemovedFromGame()) {
				receiver.getInventoryData().giveItem(simulation, receiver, item, false);
			}
		}
		else {
			final CAbilityShopPurhaseItem shopPurchaseItemAbility = receiver
					.getFirstAbilityOfType(CAbilityShopPurhaseItem.class);
			/*
			 * note: below: pawnable check is not enforced by ability targeting because of
			 * the dual targets "drop item @ unit" concept, which is a bit of a hack
			 */
			if ((shopPurchaseItemAbility != null) && !item.isPawnable()) {
				simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
						CommandStringErrorKeys.ITEM_CANNOT_BE_PAWNED);
			}
			else if (shopPurchaseItemAbility != null) {
				// Measured: the pawn event comes before the drop event, and the item is paid for after both, whatever their
				// triggers do with it.
				CShopEvents.firePawnItemEvents(simulation, this.unit, item, receiver);
				this.inventory.dropItem(simulation, this.unit, item, receiver.getX(), receiver.getY(), true);
				simulation.removeItem(item);
				final CPlayer player = simulation.getPlayer(this.unit.getPlayerIndex());

				final int goldCost = item.getItemType().getGoldCost();
				if (goldCost != 0) {
					final int goldGained = simulation.getGameplayConstants().getPawnItemValue(goldCost);
					player.addGold(goldGained);
					simulation.unitGainResourceEvent(receiver, player.getId(), ResourceType.GOLD, goldGained);
				}
				final int lumberCost = item.getItemType().getLumberCost();
				if (lumberCost != 0) {
					final int lumberGained = simulation.getGameplayConstants().getPawnItemValue(lumberCost);
					player.addLumber(lumberGained);
					simulation.unitGainResourceEvent(receiver, player.getId(), ResourceType.LUMBER,
							lumberGained);
				}
				simulation.unitSoundEffectEvent(receiver, shopPurchaseItemAbility.getAlias());
			}
			else {
				this.inventory.dropItem(simulation, this.unit, item, receiver.getX(),
						receiver.getY(), true);
			}
		}
	}

	private boolean isItemHeldByGiver() {
		return !this.targetItem.isRemoved() && this.inventory.isHeld(this.targetItem);
	}

	private static boolean isFree(final CItem item) {
		return !item.isRemoved() && (item.getContainedInventory() == null);
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE);
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {

	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}

}
