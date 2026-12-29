package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CEquipmentType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldValues;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericNoIconAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemGlyph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaRegain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSpellBook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveAutoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveFlexTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.inventory.CBehaviorDropItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.inventory.CBehaviorGetItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.inventory.CBehaviorGiveItemToHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgAbilityActivationReceiver;

public class CAbilityInventory extends AbstractGenericNoIconAbility {
	/** The place of an item the unit does not hold. */
	public static final int NOT_HELD = Integer.MIN_VALUE;

	private boolean canDropItems;
	private boolean canGetItems;
	private boolean canUseItems;
	private boolean dropItemsOnDeath;
	private final List<CUnitTypeRequirement> requirements;
	private final CItem[] itemsHeld;
	private final List<CAbility>[] itemsHeldAbilities;
	// Worn items by loadout slot (the 3.0 equipment); null until something is equipped.
	private CItem[] loadout;
	private List<CAbility>[] loadoutAbilities;
	// What lies in the backpack, by place; null until something does.
	private CItem[] backpack;
	private CBehaviorGetItem behaviorGetItem;
	private CBehaviorDropItem behaviorDropItem;
	private CBehaviorGiveItemToHero behaviorGiveItem;
	private CAbility chargeOnEffectAbility;
	private CItem chargeOnEffectItem;
	// Only while the events of its last drops run, so never in a save.
	@SavedTransient
	private transient boolean leavingUnit;
	// Likewise only while all that is held leaves in its order, whatever goes with one of the items.
	@SavedTransient
	private transient boolean emptying;

	public CAbilityInventory(final int handleId, final War3ID code, final War3ID alias, final boolean canDropItems,
			final boolean canGetItems, final boolean canUseItems, final boolean dropItemsOnDeath,
			final int itemCapacity, final List<CUnitTypeRequirement> requirements) {
		super(handleId, code, alias);
		this.requirements = requirements;
		this.canDropItems = canDropItems;
		this.canGetItems = canGetItems;
		this.canUseItems = canUseItems;
		this.dropItemsOnDeath = dropItemsOnDeath;
		this.itemsHeld = new CItem[itemCapacity];
		this.itemsHeldAbilities = new List[itemCapacity];
		for (int i = 0; i < this.itemsHeldAbilities.length; i++) {
			this.itemsHeldAbilities[i] = new ArrayList<>();
		}
	}

	// A unit inventory such as the 3.0 backpack stays disabled until its research is done.
	@Override
	public boolean isRequirementsMet(final CSimulation game, final CUnit unit) {
		if (this.requirements != null) {
			for (final CUnitTypeRequirement requirement : this.requirements) {
				if (!game.getPlayer(unit.getPlayerIndex())
						.isRequirementMet(requirement.getRequirement(), requirement.getRequiredLevel())) {
					return false;
				}
			}
		}
		return true;
	}

	@Override
	public void checkRequirementsMet(final CSimulation game, final CUnit unit,
			final AbilityActivationReceiver receiver) {
		if (this.requirements != null) {
			for (final CUnitTypeRequirement requirement : this.requirements) {
				if (!game.getPlayer(unit.getPlayerIndex())
						.isRequirementMet(requirement.getRequirement(), requirement.getRequiredLevel())) {
					receiver.missingRequirement(requirement.getRequirement(), requirement.getRequiredLevel());
				}
			}
		}
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.behaviorGetItem = new CBehaviorGetItem(unit, this);
		this.behaviorDropItem = new CBehaviorDropItem(unit, this);
		this.behaviorGiveItem = new CBehaviorGiveItemToHero(unit, this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		if (unit.isIllusion()) {
			removeItemsOfIllusion(game, unit);
			return;
		}
		this.leavingUnit = true;
		this.emptying = true;
		try {
			for (int slot = slotToEmpty(); slot >= 0; slot = slotToEmpty()) {
				dropItem(game, unit, slot, unit.getX(), unit.getY(), false);
			}
			dropEquipment(game, unit, false);
			dropBackpack(game, unit);
		}
		finally {
			this.emptying = false;
			this.leavingUnit = false;
		}
	}

	/** The first slot whose item is not on its way out; a script of the last one's event may have moved others there. */
	private int slotToEmpty() {
		for (int i = 0; i < this.itemsHeld.length; i++) {
			if ((this.itemsHeld[i] != null) && !this.itemsHeld[i].isBeingDropped()) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Whether the unit still has this inventory to put an item in. A script of the item's events may have taken it away or
	 * removed the unit.
	 */
	private boolean isOpen(final CSimulation game, final CUnit unit) {
		return !this.leavingUnit && (unit.getInventoryData() == this) && !unit.isRemovalPending()
				&& !unit.isRemovedFromGame() && isRequirementsMet(game, unit);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {

	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if ((orderId >= OrderIds.itemDragFirst(nineSlots(game))) && (orderId <= OrderIds.itemDragLast(nineSlots(game)))) {
			final int slot = orderId - OrderIds.itemDragFirst(nineSlots(game));
			if ((target instanceof CItem) && (getSlot((CItem) target) < 0) && isHeld((CItem) target)) {
				moveItem(game, caster, (CItem) target, slot);
				return false;
			}
			if (moveItemToSlot(target, slot)) {
				return false;
			}
		}
		else if (movePlace(orderId) != NOT_HELD) {
			if (target instanceof CItem) {
				moveItem(game, caster, (CItem) target, movePlace(orderId));
			}
			return false;
		}
		else if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
			final int slot = itemUseSlot(game, orderId);
			if (slot < 0) {
				return false;
			}
			final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
			if (!itemsHeldAbilitiesForSlot.isEmpty()) {
				final CAbility cAbility = itemsHeldAbilitiesForSlot.get(0);
				int forwardedOrderId = orderId;
				if (cAbility instanceof SingleOrderAbility) {
					forwardedOrderId = ((SingleOrderAbility) cAbility).getBaseOrderId();
				}
				// An order that did not come from the command card (a script, a replay) is not checked before it gets
				// here; an item still cooling down or short of mana does nothing and spends nothing, and neither does one
				// of a unit that was hexed after the click.
				final ExternStringMsgAbilityActivationReceiver activation = new ExternStringMsgAbilityActivationReceiver();
				checkCanUse(game, caster, playerIndex, orderId, false, activation.reset());
				if (!activation.isUseOk()) {
					final String errorKey = activation.getExternStringKey();
					if ((errorKey != null) && !errorKey.isEmpty()) {
						game.getCommandErrorListener().showInterfaceError(playerIndex, errorKey);
					}
					return false;
				}
				// The effect may run scripts that move the item to another slot or put a new one in its place.
				final CItem usedItem = this.itemsHeld[slot];
				final CBehavior before = caster.getCurrentBehavior();
				final boolean casting = isCasting(before);
				final boolean checkResult = cAbility.checkBeforeQueue(game, caster, playerIndex, forwardedOrderId,
						false, target);
				if (!checkResult) {
					// we will never call begin, so we need to consume a charge of perishables here
					// assuming this is a no-queue instant use perishable... later if we have some
					// other weird case where "check before queue" false is supposed to mean you
					// can't use the skill, then this would consume charges without using it, and
					// that would be stupid but I don't think we will do that since checkCanUse
					// should be failing at that point. So then we should have never called
					// checkBeforeQueue.
					consumePerishableCharge(game, caster, usedItem);
					if (casting && !caster.isDead() && (caster.getCurrentBehavior() == before) && isCasting(before)) {
						// Measured on 1.29: a potion, a scroll or an item of regeneration used during a channel ends it,
						// whatever the ability, and the hero is left without an order. A potion used during a cast point
						// ends the cast too, with no effect event and no mana spent.
						caster.interruptCast(game);
					}
				}
				return checkResult;
			}
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	private static boolean isCasting(final CBehavior behavior) {
		return (behavior != null) && (behavior.isChanneling() || behavior.isInCastTime());
	}

	/**
	 * Spends a charge of an item, if the caster still holds it, whose ability does it only when its effect happens.
	 */
	public static void spendItemCharge(final CSimulation game, final CUnit caster, final CItem item) {
		final CAbilityInventory inventory = caster.getInventoryData();
		if (inventory != null) {
			inventory.consumePerishableCharge(game, caster, item);
		}
	}

	/**
	 * Measured on 1.29: a cast item spell spends the charge and fires the use event when the spell takes effect, after
	 * the turn and the cast point; an order interrupted before that keeps the charge.
	 */
	public boolean isItemSpellCast(final CAbility ability) {
		return ability == this.chargeOnEffectAbility;
	}

	/**
	 * The item whose charge the effect of the ability costs, null for none; the caller spends it. The next order may use
	 * another item before that.
	 */
	public static CItem takeItemToCharge(final CUnit caster, final CAbility ability) {
		final CAbilityInventory inventory = caster.getInventoryData();
		return inventory == null ? null : inventory.takeItemToCharge(ability);
	}

	private CItem takeItemToCharge(final CAbility ability) {
		if (ability != this.chargeOnEffectAbility) {
			return null;
		}
		final CItem item = this.chargeOnEffectItem;
		this.chargeOnEffectAbility = null;
		this.chargeOnEffectItem = null;
		return item;
	}

	private void useItemCharge(final CSimulation game, final CUnit caster, final CItem cItem, final CAbility ability,
			final CBehavior behavior) {
		if (ability instanceof ItemChargeSpentOnEffect) {
			return;
		}
		// A spell with a point or unit target walks into range first (its behavior then moves, it is not yet the
		// spell's own), so its charge goes with the effect as well.
		if ((behavior instanceof CBehaviorTargetSpellBase) || (behavior instanceof CBehaviorNoTargetSpellBase)
				|| (behavior instanceof CBehaviorAbilityBuilderNoTarget) || isRangedAbilityBuilderSpell(ability)
				|| ((behavior != null) && (ability instanceof CAbilitySpellBase))) {
			this.chargeOnEffectAbility = ability;
			this.chargeOnEffectItem = cItem;
			return;
		}
		consumePerishableCharge(game, caster, cItem);
	}

	/**
	 * An ability builder spell with a target walks into range or turns to it first, so its item charge is spent when it
	 * takes effect.
	 */
	private static boolean isRangedAbilityBuilderSpell(final CAbility ability) {
		return (ability instanceof CAbilityAbilityBuilderActiveUnitTarget)
				|| (ability instanceof CAbilityAbilityBuilderActiveAutoTarget)
				|| (ability instanceof CAbilityAbilityBuilderActivePointTarget)
				|| ((ability instanceof CAbilityAbilityBuilderActiveFlexTarget)
						&& ((CAbilityAbilityBuilderActiveFlexTarget) ability).isTargetedSpell());
	}

	/** Measured: a glyph works without an event of its being picked up. */
	private static boolean isGlyph(final List<CAbility> abilities) {
		for (final CAbility ability : abilities) {
			if (ability instanceof CAbilityItemGlyph) {
				return true;
			}
		}
		return false;
	}

	private void consumePerishableCharge(final CSimulation game, final CUnit caster, final CItem cItem) {
		// It may have been put into the backpack while its spell was on its way.
		if ((cItem == null) || ((getSlot(cItem) < 0) && (getBackpackPlace(cItem) < 0))) {
			return;
		}
		final boolean lastUse = cItem.goesWithItsUse(game);
		final int updatedCharges = cItem.getCharges() - 1;
		if (updatedCharges >= 0) {
			cItem.setCharges(updatedCharges);
		}
		// Measured on 1.29: the use event sees the charge already spent and the item still held; a used-up
		// perishable item then fires a drop event before it goes.
		caster.fireUseItemEvents(game, cItem);
		final boolean usedUp = ((updatedCharges == 0) && cItem.isPerishable()) || (lastUse && cItem.isSpent());
		if (usedUp && ((getSlot(cItem) >= 0) || (getBackpackPlace(cItem) >= 0))) {
			dropItem(game, caster, cItem, caster.getX(), caster.getY(), false);
			game.removeItem(cItem);
		}
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {

	}

	/** What the level data of the ability allows; the slots and what they hold stay as they are. */
	public void setPermissions(final boolean canDropItems, final boolean canGetItems, final boolean canUseItems,
			final boolean dropItemsOnDeath) {
		this.canDropItems = canDropItems;
		this.canGetItems = canGetItems;
		this.canUseItems = canUseItems;
		this.dropItemsOnDeath = dropItemsOnDeath;
	}

	public int getItemCapacity() {
		return this.itemsHeld.length;
	}

	/**
	 * Whether picking this item up would succeed: a free slot or place in the backpack, room in a stack of the same type, or
	 * a powerup that is used on pickup and never takes a slot.
	 */
	public boolean hasRoomFor(final CSimulation game, final CUnit hero, final CItem item) {
		// An inventory that uses no items carries a power up like any other item.
		if (this.canUseItems && item.isUseAutomaticallyWhenAcquired()) {
			return true;
		}
		final int stackMax = game.getGameplayConstants().isItemStackingEnabled() ? item.getStackMax() : 0;
		for (final CItem held : this.itemsHeld) {
			if (held == null) {
				return true;
			}
			if ((stackMax > 0) && (item.getCharges() > 0) && held.getTypeId().equals(item.getTypeId())
					&& (held.getCharges() < stackMax)) {
				return true;
			}
		}
		return getFreeBackpackPlace(hero) >= 0;
	}

	/** Whether the unit already holds a stack of the item's type that the item's charges still fit into. */
	public boolean canStackWith(final CSimulation game, final CItem item) {
		final int stackMax = game.getGameplayConstants().isItemStackingEnabled() ? item.getStackMax() : 0;
		if ((stackMax <= 0) || (item.getCharges() <= 0)) {
			return false;
		}
		for (final CItem held : this.itemsHeld) {
			if ((held != null) && held.getTypeId().equals(item.getTypeId()) && (held.getCharges() < stackMax)) {
				return true;
			}
		}
		return false;
	}

	public CItem getItemInSlot(final int slotIndex) {
		if ((slotIndex < 0) || (slotIndex >= this.itemsHeld.length)) {
			return null;
		}
		return this.itemsHeld[slotIndex];
	}

	/** The ability that an item-use order casts, null when the slot it names has none to use. */
	public CAbility getUsedAbility(final CSimulation game, final int orderId) {
		if ((orderId < OrderIds.itemUseFirst(nineSlots(game))) || (orderId > OrderIds.itemUseLast(nineSlots(game)))) {
			return null;
		}
		final int slot = itemUseSlot(game, orderId);
		return (slot < 0) || this.itemsHeldAbilities[slot].isEmpty() ? null : this.itemsHeldAbilities[slot].get(0);
	}

	/** The spell book carried in the slot an item-use order names, or null if the order is not for one. */
	public CAbilityItemSpellBook getSpellBookForOrder(final CSimulation game, final int orderId) {
		if ((orderId < OrderIds.itemUseFirst(nineSlots(game))) || (orderId > OrderIds.itemUseLast(nineSlots(game)))) {
			return null;
		}
		final int slot = itemUseSlot(game, orderId);
		if (slot < 0) {
			return null;
		}
		for (final CAbility ability : this.itemsHeldAbilities[slot]) {
			if (ability instanceof CAbilityItemSpellBook) {
				return (CAbilityItemSpellBook) ability;
			}
		}
		return null;
	}

	/** Another object stands in for an ability of an item carried or worn in this inventory. */
	public void replaceItemAbility(final CAbility replaced, final CAbility replacement) {
		for (final List<CAbility> slotAbilities : this.itemsHeldAbilities) {
			Collections.replaceAll(slotAbilities, replaced, replacement);
		}
		if (this.loadoutAbilities != null) {
			for (final List<CAbility> slotAbilities : this.loadoutAbilities) {
				if (slotAbilities != null) {
					Collections.replaceAll(slotAbilities, replaced, replacement);
				}
			}
		}
	}

	/** Whether the ability is one of the abilities of an item carried or worn in this inventory. */
	public boolean isHeldItemAbility(final CAbility ability) {
		for (final List<CAbility> slotAbilities : this.itemsHeldAbilities) {
			if (slotAbilities.contains(ability)) {
				return true;
			}
		}
		if (this.loadoutAbilities != null) {
			for (final List<CAbility> slotAbilities : this.loadoutAbilities) {
				if ((slotAbilities != null) && slotAbilities.contains(ability)) {
					return true;
				}
			}
		}
		return false;
	}

	public boolean isCanGetItems() {
		return this.canGetItems;
	}

	public boolean isDropItemsOnDeath() {
		return this.dropItemsOnDeath;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
			final int slot = itemUseSlot(game, orderId);
			if (slot < 0) {
				return caster.pollNextOrderBehavior(game);
			}
			final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
			if (!itemsHeldAbilitiesForSlot.isEmpty()) {
				final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
				int forwardedOrderId = orderId;
				if (ability instanceof SingleOrderAbility) {
					forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
				}
				final CItem usedItem = this.itemsHeld[slot];
				caster.endChannelBeforeRecast(game, ability);
				final CBehavior behavior = ability.begin(game, caster, playerIndex, forwardedOrderId, false, target);
				useItemCharge(game, caster, usedItem, ability, behavior);
				return behavior;
			}
			// An item-use order on an emptied slot ends like the point and no-target variants; it never turns into
			// picking up the item it names.
			return caster.pollNextOrderBehavior(game);
		}
		final CItem targetItem = target.visit(AbilityTargetVisitor.ITEM);
		if (targetItem != null) {
			return this.behaviorGetItem.reset(game, (CItem) target);
		}
		return caster.pollNextOrderBehavior(game);
	}

	public CBehavior beginDropItem(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final CItem itemToDrop, final AbilityPointTarget target) {
		return this.behaviorDropItem.reset(game, itemToDrop, target);
	}

	public CBehavior beginDropItem(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final CItem itemToDrop, final CUnit targetHero) {
		return this.behaviorGiveItem.reset(game, itemToDrop, targetHero);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
			final int slot = itemUseSlot(game, orderId);
			if (slot < 0) {
				return caster.pollNextOrderBehavior(game);
			}
			final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
			if (!itemsHeldAbilitiesForSlot.isEmpty()) {
				final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
				int forwardedOrderId = orderId;
				if (ability instanceof SingleOrderAbility) {
					forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
				}
				final CItem usedItem = this.itemsHeld[slot];
				caster.endChannelBeforeRecast(game, ability);
				final CBehavior behavior = ability.begin(game, caster, playerIndex, forwardedOrderId, false, point);
				useItemCharge(game, caster, usedItem, ability, behavior);
				return behavior;
			}
		}
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
			final int slot = itemUseSlot(game, orderId);
			if (slot < 0) {
				return caster.pollNextOrderBehavior(game);
			}
			final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
			if (!itemsHeldAbilitiesForSlot.isEmpty()) {
				final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
				int forwardedOrderId = orderId;
				if (ability instanceof SingleOrderAbility) {
					forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
				}
				final CItem usedItem = this.itemsHeld[slot];
				caster.endChannelBeforeRecast(game, ability);
				final CBehavior behavior = ability.beginNoTarget(game, caster, playerIndex, forwardedOrderId, false);
				useItemCharge(game, caster, usedItem, ability, behavior);
				return behavior;
			}
		}
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (((orderId == OrderIds.getitem) || (orderId == OrderIds.smart)) && !target.isDead()) {
			if (target instanceof CItem) {
				if (this.canGetItems && !isDisabled()) {
					final CItem targetItem = (CItem) target;
					if (targetItem.isHidden()) {
						receiver.orderIdNotAccepted();
					}
					else if (!hasRoomFor(game, unit, targetItem)) {
						// Measured on 1.29: with no room the order is refused at once, the unit does not walk there.
						receiver.targetCheckFailed(CommandStringErrorKeys.INVENTORY_IS_FULL);
					}
					else {
						receiver.targetOk(target);
					}
				}
				else {
					receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_PICK_UP_THIS_ITEM);
				}
			}
			else {
				receiver.orderIdNotAccepted();
			}
		}
		else {
			if ((orderId >= OrderIds.itemDragFirst(nineSlots(game))) && (orderId <= OrderIds.itemDragLast(nineSlots(game)))) {
				if (target instanceof CItem) {
					final int slot = getSlot((CItem) target);
					if ((slot != -1) || mayMove(game, unit, (CItem) target,
							orderId - OrderIds.itemDragFirst(nineSlots(game)))) {
						receiver.targetOk(target);
					}
					else {
						receiver.orderIdNotAccepted();
					}
				}
				else {
					receiver.orderIdNotAccepted();
				}
			}
			else if (movePlace(orderId) != NOT_HELD) {
				if ((target instanceof CItem) && mayMove(game, unit, (CItem) target, movePlace(orderId))) {
					receiver.targetOk(target);
				}
				else {
					receiver.orderIdNotAccepted();
				}
			}
			else if (orderId == OrderIds.dropitem) {
				if (target instanceof CUnit) {
					final CUnit hero = (CUnit) target;
					if (game.getPlayer(hero.getPlayerIndex()).hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)
							&& (hero != unit)) {
						// Measured on 1.29: a unit with neither inventory nor shop is accepted too, the item lands at its feet.
						receiver.targetOk(target);
					}
					else {
						receiver.orderIdNotAccepted();
					}
				}
				else {
					receiver.orderIdNotAccepted();
				}
			}
			else {
				if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
					final int slot = itemUseSlot(game, orderId);
					if (slot < 0) {
						receiver.orderIdNotAccepted();
						return;
					}
					final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
					if (!itemsHeldAbilitiesForSlot.isEmpty()) {
						final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
						int forwardedOrderId = orderId;
						if (ability instanceof SingleOrderAbility) {
							forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
						}
						ability.checkCanTarget(game, unit, playerIndex, forwardedOrderId, false, target, receiver);
					}
					else {
						receiver.orderIdNotAccepted();
					}
				}
				else {
					receiver.orderIdNotAccepted();
				}
			}
		}
	}

	public boolean moveItemToSlot(final Object item, final int destinationSlot) {
		if ((destinationSlot < 0) || (destinationSlot >= this.itemsHeld.length)) {
			return false;
		}
		for (int i = 0; i < this.itemsHeld.length; i++) {
			if ((item != null) && (this.itemsHeld[i] == item)) {
				final CItem temp = this.itemsHeld[i];
				final List<CAbility> swapList = this.itemsHeldAbilities[i];
				this.itemsHeld[i] = this.itemsHeld[destinationSlot];
				this.itemsHeldAbilities[i] = this.itemsHeldAbilities[destinationSlot];
				this.itemsHeld[destinationSlot] = temp;
				this.itemsHeldAbilities[destinationSlot] = swapList;
				return true;
			}
		}
		return false;
	}

	public int getSlot(final CItem target) {
		int slot = -1;
		for (int i = 0; i < this.itemsHeld.length; i++) {
			if (this.itemsHeld[i] == target) {
				slot = i;
			}
		}
		return slot;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		if (orderId != OrderIds.dropitem) {
			if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
				final int slot = itemUseSlot(game, orderId);
				if (slot < 0) {
					receiver.orderIdNotAccepted();
					return;
				}
				final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
				if (!itemsHeldAbilitiesForSlot.isEmpty()) {
					final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
					int forwardedOrderId = orderId;
					if (ability instanceof SingleOrderAbility) {
						forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
					}
					ability.checkCanTarget(game, unit, playerIndex, forwardedOrderId, false, target, receiver);
				}
				else {
					receiver.orderIdNotAccepted();
				}
			}
			else {
				receiver.orderIdNotAccepted();
			}
		}
		else {
			receiver.targetOk(target);
		}
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
			final int slot = itemUseSlot(game, orderId);
			if (slot < 0) {
				receiver.orderIdNotAccepted();
				return;
			}
			final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
			if (!itemsHeldAbilitiesForSlot.isEmpty()) {
				final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
				int forwardedOrderId = orderId;
				if (ability instanceof SingleOrderAbility) {
					forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
				}
				ability.checkCanTargetNoTarget(game, unit, playerIndex, forwardedOrderId, false, receiver);
			}
			else {
				receiver.orderIdNotAccepted();
			}
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (unit.isIllusion()) {
			receiver.activationCheckFailed(CommandStringErrorKeys.ILLUSIONS_CANNOT_PICK_UP_ITEMS);
			return;
		}
		if ((orderId >= OrderIds.itemUseFirst(nineSlots(game))) && (orderId <= OrderIds.itemUseLast(nineSlots(game)))) {
			if (unit.isUnitType(CUnitTypeJass.POLYMORPHED) || unit.isChannelOrdersLocked()) {
				// Measured on 1.29: a polymorphed or hexed unit keeps its items but cannot use them, and neither can a
				// unit whose channel disables its other orders.
				receiver.disabled();
			}
			else if (this.canUseItems) {
				final int slot = itemUseSlot(game, orderId);
				if ((slot < 0) || (this.itemsHeldAbilities[slot].size() < 1)) {
					receiver.notAnActiveAbility();
				}
				else {
					final List<CAbility> itemsHeldAbilitiesForSlot = this.itemsHeldAbilities[slot];
					if (!itemsHeldAbilitiesForSlot.isEmpty()) {
						final CAbility ability = itemsHeldAbilitiesForSlot.get(0);
						int forwardedOrderId = orderId;
						if (ability instanceof SingleOrderAbility) {
							forwardedOrderId = ((SingleOrderAbility) ability).getBaseOrderId();
						}
						ability.checkCanUse(game, unit, playerIndex, forwardedOrderId, false, receiver);
					}
					else {
						receiver.notAnActiveAbility();
					}
				}
			}
			else {
				receiver.activationCheckFailed(CommandStringErrorKeys.UNABLE_TO_USE_THIS_ITEM);
			}
		}
		else if ((orderId == OrderIds.dropitem) && !this.canDropItems) {
			receiver.activationCheckFailed(CommandStringErrorKeys.UNABLE_TO_DROP_THIS_ITEM);
		}
		else {
			receiver.useOk();
		}
	}

	public int giveItem(final CSimulation simulation, final CUnit hero, final CItem item,
			final boolean playUserUISounds) {
		return giveItem(simulation, hero, item, 0, playUserUISounds);
	}

	/**
	 * Attempts to give the hero the specified item, returning the item slot to
	 * which the item is added or -1 if no available slot is found; the places of a backpack count on after the slots
	 *
	 * @param item
	 * @return
	 */
	public int giveItem(final CSimulation simulation, final CUnit hero, final CItem item, final int slotPreference,
			final boolean playUserUISounds) {
		if ((item != null) && !item.isDead() && !item.isHidden() && isOpen(simulation, hero)) {
			final CItemType itemType = item.getItemType();
			if (this.canUseItems && item.isUseAutomaticallyWhenAcquired()) {
				final boolean activelyUsed = item.isActivelyUsed();
				if (activelyUsed || !item.getAbilityIds().isEmpty()) {

					// TODO when we give unit ability here, then use ability
					final List<CAbility> addedAbilities = new ArrayList<>();
					for (final War3ID abilityId : item.getAbilityIds()) {
						final CAbilityType<?> abilityType = simulation.getAbilityData().getAbilityType(abilityId);
						if (abilityType != null) {
							final CAbility abilityFromItem = abilityType
									.createAbility(simulation.getHandleIdAllocator().createId());
							abilityFromItem.setIconShowing(false);
							abilityFromItem.setItemAbility(item, -1);
							hero.add(simulation, abilityFromItem);
							ScriptFieldValues.takeOver(simulation, abilityFromItem, item.getGroundAbilities());
							if (abilityFromItem instanceof SingleOrderAbility) {
								final int baseOrderId = ((SingleOrderAbility) abilityFromItem).getBaseOrderId();

								final ExternStringMsgAbilityActivationReceiver act = new ExternStringMsgAbilityActivationReceiver();
								act.reset();
								final CAbility actingBefore = hero.setPowerUpAbility(abilityFromItem);
								abilityFromItem.checkCanUse(simulation, hero, hero.getPlayerIndex(), baseOrderId, false,
										act);
								if (act.isUseOk()) {
									if (activelyUsed) {
										item.setLife(simulation, 0);
									}
									final BooleanAbilityTargetCheckReceiver<CWidget> booleanUnitTargetReceiver = new BooleanAbilityTargetCheckReceiver<CWidget>();
									abilityFromItem.checkCanTarget(simulation, hero, hero.getPlayerIndex(), baseOrderId,
											false, hero, booleanUnitTargetReceiver);
									if ((abilityFromItem instanceof CAbilityNoTargetSpellBase)
											&& ((CAbilityNoTargetSpellBase) abilityFromItem).isActingAtTouch()) {
										((CAbilityNoTargetSpellBase) abilityFromItem).actAtTouch(simulation, hero);
									}
									else if (booleanUnitTargetReceiver.isTargetable()) {
										hero.order(simulation, new COrderTargetWidget(hero.getPlayerIndex(),
												abilityFromItem.getHandleId(), baseOrderId, hero.getHandleId(), false),
												false);

									}
									else {
										final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> booleanTargetReceiver = new BooleanAbilityTargetCheckReceiver<AbilityPointTarget>();
										final AbilityPointTarget tar = new AbilityPointTarget(hero.getX(), hero.getY());
										abilityFromItem.checkCanTarget(simulation, hero, hero.getPlayerIndex(),
												baseOrderId, false, tar, booleanTargetReceiver);

										if (booleanTargetReceiver.isTargetable()) {
											hero.order(simulation,
													new COrderTargetPoint(hero.getPlayerIndex(),
															abilityFromItem.getHandleId(), baseOrderId, tar, false),
													false);
										}
										else {
											hero.order(simulation, new COrderNoTarget(hero.getPlayerIndex(),
													abilityFromItem.getHandleId(), baseOrderId, false), false);
										}
									}
								}
								else {
									final String externStringKey = act.getExternStringKey();
									if ((externStringKey != null) && !externStringKey.isEmpty()) {
										simulation.getCommandErrorListener().showInterfaceError(hero.getPlayerIndex(),
												externStringKey);
									}
								}
								hero.setPowerUpAbility(actingBefore);
							}
							else if (activelyUsed) {
								// A power up whose ability is not an ordered one (a passive) has nothing to wait for.
								item.setLife(simulation, 0);
							}
							addedAbilities.add(abilityFromItem);
						}
					}
					final boolean spent = item.isDead();
					hero.onPickUpItem(simulation, item, true, null, !isGlyph(addedAbilities));
					final boolean used = spent || !activelyUsed || addedAbilities.isEmpty();
					if (used && !item.isHidden() && (item.isDead() == spent)) {
						// Measured on 1.29: a power up used at the touch is dropped after it was picked up. One that a script
						// removed or gave on in that event is not here any more.
						hero.fireDropItemEvents(simulation, item);
					}
					for (final CAbility ability : addedAbilities) {
						hero.remove(simulation, ability);
					}
					if (!activelyUsed) {
						// Measured on 1.29: its ability acts, the event sees it alive and not held, and then it dies. Maps
						// sell their goods as such items and hand out the real one from the event.
						item.setLife(simulation, 0);
					}
					else if (addedAbilities.isEmpty()) {
						// Measured on 1.29: a power up that is actively used but has no ability is consumed all the same.
						item.setLife(simulation, 0);
					}
				}
				else {
					// Measured on 1.29: a power up with no ability is picked up (the event sees it alive and not
					// held) and then dies; UnitAddItem returns true.
					hero.onPickUpItem(simulation, item, true);
					item.setLife(simulation, 0);
				}
			}
			else {
				final int stackedSlot = stackCharges(simulation, hero, item);
				if (stackedSlot != -1) {
					return stackedSlot;
				}
				for (int i = 0; i < this.itemsHeld.length; i++) {
					final int itemIndex = (i + slotPreference) % this.itemsHeld.length;
					if (this.itemsHeld[itemIndex] == null) {
						this.itemsHeld[itemIndex] = item;
						item.setHidden(true);
						item.setContainedInventory(this, hero);
						if (this.canUseItems) {
							final List<CAbility> onTheGround = item.getGroundAbilities();
							item.setGroundAbilities(null);
							for (final War3ID abilityId : item.getAbilityIds()) {
								final CAbility abilityFromItem = createItemAbility(simulation, hero, item, abilityId,
										itemIndex);
								ScriptFieldValues.takeOver(simulation, abilityFromItem, onTheGround);
								if (abilityFromItem != null) {
									this.itemsHeldAbilities[itemIndex].add(abilityFromItem);
								}
							}
							applyCarriedCooldowns(simulation, hero, item, this.itemsHeldAbilities[itemIndex]);
						}
						hero.onPickUpItem(simulation, item, true);
						return itemIndex;
					}
				}
				final int backpackPlace = getFreeBackpackPlace(hero);
				if (backpackPlace >= 0) {
					stowFromGround(simulation, hero, item, backpackPlace);
					return this.itemsHeld.length + backpackPlace;
				}
				if (playUserUISounds) {
					simulation.getCommandErrorListener().showInterfaceError(hero.getPlayerIndex(),
							CommandStringErrorKeys.INVENTORY_IS_FULL);
				}
			}
		}
		return -1;
	}

	private CAbility createItemAbility(final CSimulation simulation, final CUnit hero, final CItem item,
			final War3ID abilityId, final int slot) {
		final CAbilityType<?> abilityType = simulation.getAbilityData().getAbilityType(abilityId);
		if (abilityType == null) {
			return null;
		}
		final CAbility abilityFromItem = abilityType.createAbility(simulation.getHandleIdAllocator().createId());
		abilityFromItem.setIconShowing(false);
		abilityFromItem.setItemAbility(item, slot);
		hero.add(simulation, abilityFromItem);
		return abilityFromItem;
	}

	/**
	 * Takes the charges of a picked up item into the held items of its type that have room (stackMax), in slot
	 * order. An item whose charges all went is absorbed: it is picked up into the stack that took the last of it, and
	 * then removed. Returns that slot, or -1 when the item still has charges and goes to a free slot as usual. An item a
	 * stack event's trigger removed or gave to someone is not picked up any more; the slot is the one it stacked into.
	 */
	private int stackCharges(final CSimulation simulation, final CUnit hero, final CItem item) {
		final int stackMax = simulation.getGameplayConstants().isItemStackingEnabled() ? item.getStackMax() : 0;
		if ((stackMax <= 0) || (item.getCharges() <= 0)) {
			return -1;
		}
		int lastSlot = -1;
		for (int i = 0; (i < this.itemsHeld.length) && (item.getCharges() > 0); i++) {
			final CItem target = this.itemsHeld[i];
			if ((target == null) || (target == item) || !target.getTypeId().equals(item.getTypeId())) {
				continue;
			}
			final int previousCharges = target.getCharges();
			final int moved = Math.min(stackMax - previousCharges, item.getCharges());
			if (moved <= 0) {
				continue;
			}
			target.setCharges(previousCharges + moved);
			item.setCharges(item.getCharges() - moved);
			lastSlot = i;
			hero.fireStackItemEvents(simulation, item, target, previousCharges);
			if (item.isDead() || item.isHidden()) {
				return i;
			}
			final boolean open = isOpen(simulation, hero);
			if (item.getCharges() <= 0) {
				if (open) {
					hero.onPickUpItem(simulation, item, true, target);
				}
				simulation.removeItem(item);
				return i;
			}
			if (!open) {
				return i;
			}
		}
		return -1;
	}

	/** The abilities a held item gives its carrier, in the order they were added. */
	public List<CAbility> getItemAbilities(final CItem item) {
		final List<CAbility> held = heldAbilities(item);
		return (held == null) ? new ArrayList<>() : new ArrayList<>(held);
	}

	/** The live list of the abilities a carried or worn item gives, or null when this unit does not hold it. */
	private List<CAbility> heldAbilities(final CItem item) {
		final int slot = getSlot(item);
		if (slot >= 0) {
			return this.itemsHeldAbilities[slot];
		}
		final int worn = getLoadoutSlot(item);
		return (worn >= 0) ? this.loadoutAbilities[worn] : null;
	}

	/** Gives the hero an ability through a held item; the item has it from then on. */
	public CAbility addItemAbility(final CSimulation simulation, final CUnit hero, final CItem item,
			final War3ID abilityId) {
		final List<CAbility> held = heldAbilities(item);
		if ((held == null) || !this.canUseItems) {
			return null;
		}
		final CAbility ability = createItemAbility(simulation, hero, item, abilityId, getSlot(item));
		if (ability != null) {
			held.add(ability);
		}
		return ability;
	}

	public void removeItemAbility(final CSimulation simulation, final CUnit hero, final CItem item,
			final War3ID abilityId) {
		final List<CAbility> slotAbilities = heldAbilities(item);
		if (slotAbilities == null) {
			return;
		}
		for (int i = 0; i < slotAbilities.size(); i++) {
			final CAbility ability = slotAbilities.get(i);
			if (abilityId.equals(ability.getAlias())) {
				slotAbilities.remove(i);
				hero.remove(simulation, ability);
				return;
			}
		}
	}

	private static void carryCooldowns(final CSimulation simulation, final CUnit hero, final CItem item,
			final List<CAbility> itemAbilities) {
		item.clearCarriedCooldowns();
		if (item.getCharges() != 0) {
			return;
		}
		for (final CAbility ability : itemAbilities) {
			final War3ID key = cooldownKey(item, ability);
			if (key != null) {
				final int remaining = hero.getCooldownRemainingTicks(simulation, ability, key);
				if (remaining > 0) {
					if (hero.hasOwnCooldown(ability)) {
						item.carryOwnCooldown(ability.getAlias(), simulation.getGameTurnTick() + remaining);
					}
					else {
						item.carryCooldown(key, simulation.getGameTurnTick() + remaining);
					}
				}
			}
		}
	}

	/** The cooldown an item's ability runs on the unit: the item's group when it has one, its code otherwise. */
	public static War3ID cooldownKey(final CItem item, final CAbility ability) {
		if (ability instanceof AbilityBuilderAbility) {
			if (item.getItemType().isIgnoreCooldown()) {
				return null;
			}
			final War3ID group = item.getItemType().getCooldownGroup();
			return (group != null) ? group : ability.getCode();
		}
		if (ability instanceof CAbilitySpellBase) {
			final War3ID group = item.getItemType().isIgnoreCooldown() ? null : item.getItemType().getCooldownGroup();
			return (group != null) ? group : ability.getCode();
		}
		if (ability instanceof CAbilityItemHeal) {
			return ((CAbilityItemHeal) ability).cooldownKey();
		}
		if (ability instanceof CAbilityItemManaRegain) {
			return ((CAbilityItemManaRegain) ability).cooldownKey();
		}
		return null;
	}

	private static void applyCarriedCooldowns(final CSimulation simulation, final CUnit hero, final CItem item,
			final List<CAbility> itemAbilities) {
		for (final java.util.Map.Entry<War3ID, Integer> entry : item.getCarriedCooldownEnds().entrySet()) {
			final int remaining = entry.getValue() - simulation.getGameTurnTick();
			if (remaining > hero.getCooldownRemainingTicks(simulation, entry.getKey())) {
				hero.beginCooldown(simulation, entry.getKey(), remaining * WarsmashConstants.SIMULATION_STEP_TIME);
			}
		}
		for (final CAbility ability : itemAbilities) {
			final Integer ownEnd = item.getCarriedOwnCooldownEnd(ability.getAlias());
			if (ownEnd != null) {
				final int remaining = ownEnd - simulation.getGameTurnTick();
				if (remaining > 0) {
					hero.beginOwnCooldown(simulation, ability, cooldownKey(item, ability),
							remaining * WarsmashConstants.SIMULATION_STEP_TIME);
				}
			}
		}
		item.clearCarriedCooldowns();
	}

	public void dropItem(final CSimulation simulation, final CUnit hero, final int slotIndex, final float x,
			final float y, final boolean playUserUISounds) {
		final CItem droppedItem = this.itemsHeld[slotIndex];
		if (droppedItem != null) {
			dropItem(simulation, hero, droppedItem, x, y, playUserUISounds);
		}
	}

	public void dropItem(final CSimulation simulation, final CUnit hero, final CItem itemToDrop, final float x,
			final float y, final boolean playUserUISounds) {
		if (!isHeld(itemToDrop) || itemToDrop.isBeingDropped()) {
			// Not held, or a drop event's trigger removed the item while it is being dropped: the outer drop
			// finishes it.
			return;
		}
		// Measured on 1.29: the drop event fires while the hero still holds the item.
		itemToDrop.setBeingDropped(true);
		try {
			if (getLoadoutSlot(itemToDrop) >= 0) {
				hero.fireUnequipItemEvents(simulation, itemToDrop);
			}
			hero.fireDropItemEvents(simulation, itemToDrop);
		}
		finally {
			itemToDrop.setBeingDropped(false);
		}
		if (takeFromSlot(simulation, hero, itemToDrop, playUserUISounds) && !itemToDrop.isDead()) {
			itemToDrop.setHidden(false);
			itemToDrop.setPointAndCheckUnstuck(x, y, simulation);
		}
	}

	/** False if the unit does not hold the item any more. */
	private boolean takeFromSlot(final CSimulation simulation, final CUnit hero, final CItem itemToDrop,
			final boolean playUserUISounds) {
		// A script may have moved it to another slot, put it on or taken it off in the event.
		final int index = getSlot(itemToDrop);
		final int worn = (index < 0) ? getLoadoutSlot(itemToDrop) : -1;
		final int stowed = (index < 0) && (worn < 0) ? getBackpackPlace(itemToDrop) : -1;
		// The slot is free from here on: what a script puts into it while the abilities go has its own list.
		final List<CAbility> itemAbilities;
		if (index >= 0) {
			this.itemsHeld[index] = null;
			itemAbilities = this.itemsHeldAbilities[index];
			this.itemsHeldAbilities[index] = new ArrayList<>();
		}
		else if (worn >= 0) {
			this.loadout[worn] = null;
			itemAbilities = this.loadoutAbilities[worn];
			this.loadoutAbilities[worn] = null;
		}
		else if (stowed >= 0) {
			this.backpack[stowed] = null;
			itemAbilities = new ArrayList<>();
		}
		else {
			return false;
		}
		hero.onDropItem(simulation, itemToDrop, playUserUISounds);
		if (stowed < 0) {
			carryCooldowns(simulation, hero, itemToDrop, itemAbilities);
		}
		itemToDrop.setLastHolder(hero);
		itemToDrop.setContainedInventory(null, null);
		keepScriptValues(simulation, itemToDrop, itemAbilities);
		for (final CAbility ability : itemAbilities) {
			// A new form in the event of the drop has ended them already when the inventory was on its way out.
			hero.remove(simulation, ability);
		}
		return true;
	}

	/**
	 * What a script set on the abilities of an item stays with the item: on the ground it has abilities with the same
	 * values, which the next unit's get.
	 */
	private static void keepScriptValues(final CSimulation simulation, final CItem item,
			final List<CAbility> itemAbilities) {
		if (!ScriptFieldValues.isAnySet(itemAbilities)) {
			return;
		}
		final List<CAbility> onTheGround = new ArrayList<>();
		for (final CAbility ability : itemAbilities) {
			final CAbilityType<?> type = simulation.getAbilityData().getAbilityType(ability.getAlias());
			if (type != null) {
				final CAbility made = type.createAbility(simulation.getHandleIdAllocator().createId());
				made.setIconShowing(false);
				made.setItemAbility(item, -1);
				ScriptFieldValues.takeOver(simulation, made, itemAbilities);
				onTheGround.add(made);
			}
		}
		item.setGroundAbilities(onTheGround);
	}

	/**
	 * RemoveUnit fires the drop event of each item inside the call. The unit does not hold the item any
	 * more then, and it is gone afterwards instead of lying on the ground.
	 */
	public void removeItemsWithUnit(final CSimulation simulation, final CUnit hero) {
		if (hero.isIllusion()) {
			removeItemsOfIllusion(simulation, hero);
			return;
		}
		this.emptying = true;
		try {
			for (int slot = slotToEmpty(); slot >= 0; slot = slotToEmpty()) {
				removeWithUnit(simulation, hero, this.itemsHeld[slot]);
			}
			for (int i = 0; (this.loadout != null) && (i < this.loadout.length); i++) {
				removeWithUnit(simulation, hero, this.loadout[i]);
			}
			for (int i = 0; (this.backpack != null) && (i < this.backpack.length); i++) {
				removeWithUnit(simulation, hero, this.backpack[i]);
			}
		}
		finally {
			this.emptying = false;
		}
	}

	private void removeWithUnit(final CSimulation simulation, final CUnit hero, final CItem item) {
		// One in the middle of its own drop has had its event, and that drop goes on.
		if ((item == null) || item.isBeingDropped()) {
			return;
		}
		if (!takeFromSlot(simulation, hero, item, false)) {
			return;
		}
		hero.fireDropItemEvents(simulation, item);
		// A script may have removed it or given it to another unit.
		if (!item.isRemoved() && (item.getContainedInventory() == null)) {
			simulation.removeItem(item);
		}
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit hero) {
		if (hero.isIllusion()) {
			removeItemsOfIllusion(game, hero);
			return;
		}
		if (this.dropItemsOnDeath) {
			this.emptying = true;
			try {
				for (int i = 0; i < this.itemsHeld.length; i++) {
					if (this.itemsHeld[i] != null) {
						dropItem(game, hero, i, hero.getX(), hero.getY(), false);
					}
				}
				dropEquipment(game, hero, false);
				dropBackpack(game, hero);
			}
			finally {
				this.emptying = false;
			}
		}
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		if (unit.isIllusion()) {
			removeItemsOfIllusion(game, unit);
		}
	}

	/** An illusion's items are copies and nobody's: they vanish with it, and no script is told of a drop. */
	private void removeItemsOfIllusion(final CSimulation game, final CUnit illusion) {
		for (int i = 0; i < this.itemsHeld.length; i++) {
			removeCopy(game, illusion, this.itemsHeld[i]);
		}
		for (int i = 0; (this.loadout != null) && (i < this.loadout.length); i++) {
			removeCopy(game, illusion, this.loadout[i]);
		}
	}

	private void removeCopy(final CSimulation game, final CUnit illusion, final CItem copy) {
		if (copy != null) {
			takeFromSlot(game, illusion, copy, false);
			game.removeItem(copy);
		}
	}

	private void dropEquipment(final CSimulation game, final CUnit hero, final boolean playUserUISounds) {
		for (int i = 0; (this.loadout != null) && (i < this.loadout.length); i++) {
			if (this.loadout[i] != null) {
				dropItem(game, hero, this.loadout[i], hero.getX(), hero.getY(), playUserUISounds);
			}
		}
	}

	/** What was worn goes with the ability that gave the places. */
	void closeEquipment(final CSimulation game, final CUnit hero) {
		if (!this.emptying) {
			dropEquipment(game, hero, false);
		}
	}

	/** The unit has no backpack any more: what was in it is put down. */
	void closeBackpack(final CSimulation game, final CUnit hero) {
		if (!this.emptying) {
			dropBackpack(game, hero);
		}
	}

	private void dropBackpack(final CSimulation game, final CUnit hero) {
		for (int i = 0; (this.backpack != null) && (i < this.backpack.length); i++) {
			if (this.backpack[i] != null) {
				dropItem(game, hero, this.backpack[i], hero.getX(), hero.getY(), false);
			}
		}
	}

	/** The place of the backpack the item lies in, or -1. */
	public int getBackpackPlace(final CItem item) {
		for (int i = 0; (item != null) && (this.backpack != null) && (i < this.backpack.length); i++) {
			if (this.backpack[i] == item) {
				return i;
			}
		}
		return -1;
	}

	public CItem getItemInBackpack(final int place) {
		return (this.backpack == null) || (place < 0) || (place >= this.backpack.length) ? null : this.backpack[place];
	}

	/** How far up places of the backpack may be taken; how many there are says {@link CAbilityBackpack#placesOf}. */
	public int getBackpackSize() {
		return this.backpack == null ? 0 : this.backpack.length;
	}

	/** The first empty place of the backpack, or -1 when it is full or the unit has none. */
	public int getFreeBackpackPlace(final CUnit hero) {
		final int places = CAbilityBackpack.placesOf(hero);
		for (int i = 0; i < places; i++) {
			if (getItemInBackpack(i) == null) {
				return i;
			}
		}
		return -1;
	}

	/** Puts an item that lies on the ground into the given place of the backpack, or the first empty one; false if none is. */
	public boolean giveItemToBackpack(final CSimulation game, final CUnit hero, final CItem item, final int place) {
		if (item.isDead() || item.isHidden() || !isOpen(game, hero)) {
			return false;
		}
		final int free = (place >= 0) && (place < CAbilityBackpack.placesOf(hero)) && (getItemInBackpack(place) == null)
				? place : getFreeBackpackPlace(hero);
		if (free < 0) {
			return false;
		}
		stowFromGround(game, hero, item, free);
		return true;
	}

	private void stowFromGround(final CSimulation game, final CUnit hero, final CItem item, final int place) {
		setInBackpack(place, item);
		item.setHidden(true);
		item.setContainedInventory(this, hero);
		hero.onPickUpItem(game, item, true);
	}

	private void setInBackpack(final int place, final CItem item) {
		if (this.backpack == null) {
			this.backpack = new CItem[place + 1];
		}
		else if (place >= this.backpack.length) {
			this.backpack = Arrays.copyOf(this.backpack, place + 1);
		}
		this.backpack[place] = item;
	}

	// A place of the inventory is one number: a slot from 0 up, an equipment place below, those of the backpack below these.

	/** The place number of a backpack place. */
	public static int stowedPlace(final int backpackPlace) {
		return -101 - backpackPlace;
	}

	/** The place an order moves its target to, or {@link #NOT_HELD} for any other order. */
	private static int movePlace(final int orderId) {
		if (OrderIds.equipmentPlace(orderId) >= 0) {
			return wornPlace(OrderIds.equipmentPlace(orderId));
		}
		return OrderIds.backpackPlace(orderId) >= 0 ? stowedPlace(OrderIds.backpackPlace(orderId)) : NOT_HELD;
	}

	/** The place number of an equipment place. */
	public static int wornPlace(final int loadoutSlot) {
		return -1 - loadoutSlot;
	}

	/** The place the item is in, or {@link #NOT_HELD}. */
	public int getPlace(final CItem item) {
		final int slot = item == null ? -1 : getSlot(item);
		if (slot >= 0) {
			return slot;
		}
		final int worn = getLoadoutSlot(item);
		if (worn >= 0) {
			return wornPlace(worn);
		}
		final int stowed = getBackpackPlace(item);
		return stowed >= 0 ? stowedPlace(stowed) : NOT_HELD;
	}

	public boolean isHeld(final CItem item) {
		return getPlace(item) != NOT_HELD;
	}

	public CItem getItemAt(final int place) {
		return isStowed(place) ? getItemInBackpack(stowedPlace(place))
				: place >= 0 ? getItemInSlot(place) : getItemInLoadoutSlot(wornPlace(place));
	}

	/** Whether the owner's order may move the item there, and what is there now to where the item is. */
	public boolean mayMove(final CSimulation game, final CUnit hero, final CItem item, final int place) {
		final int from = getPlace(item);
		if ((from == NOT_HELD) || (from == place) || item.isBeingDropped() || hero.isIllusion()
				|| !isRequirementsMet(game, hero) || !takes(hero, item, place)
				|| (isWorn(from) && (CAbilityEquipment.of(hero) == null))) {
			return false;
		}
		final CItem other = getItemAt(place);
		return (other == null) || (!other.isBeingDropped() && takes(hero, other, from));
	}

	private boolean takes(final CUnit hero, final CItem item, final int place) {
		if (place >= 0) {
			return place < this.itemsHeld.length;
		}
		if (isStowed(place)) {
			return (stowedPlace(place) < CAbilityBackpack.placesOf(hero)) && isStowable(item);
		}
		final CAbilityEquipment equipment = CAbilityEquipment.of(hero);
		return (equipment != null) && equipment.isOpen(hero, wornPlace(place))
				&& item.getEquipmentType().fitsSlot(wornPlace(place));
	}

	/** Whether the held item may lie in a backpack. */
	public boolean isStowable(final CItem item) {
		return !givesPlaces(item);
	}

	/** The backpack itself: its places would go with it. */
	private boolean givesPlaces(final CItem item) {
		final List<CAbility> abilities = heldAbilities(item);
		for (int i = 0; (abilities != null) && (i < abilities.size()); i++) {
			if ((abilities.get(i) instanceof CAbilityBackpack) || (abilities.get(i) instanceof CAbilityEquipment)) {
				return true;
			}
		}
		return false;
	}

	/** Moves a held item to another place, the item there to where it was; false if that is not possible. */
	public boolean moveItem(final CSimulation game, final CUnit hero, final CItem item, final int place) {
		if (!mayMove(game, hero, item, place)) {
			return false;
		}
		final int from = getPlace(item);
		if ((from >= 0) && (place >= 0)) {
			return moveItemToSlot(item, place);
		}
		final CItem other = getItemAt(place);
		final List<CAbility> abilities = takeOut(from);
		final List<CAbility> otherAbilities = takeOut(place);
		putIn(place, item, abilities);
		if (other != null) {
			putIn(from, other, otherAbilities);
		}
		if (isStowed(place)) {
			endAbilities(game, hero, item, abilities);
			startAbilities(game, hero, other, from);
		}
		else if (isStowed(from)) {
			endAbilities(game, hero, other, otherAbilities);
			startAbilities(game, hero, item, place);
		}
		hero.onItemMoved();
		// What is taken off first; a script of the one event may have moved or taken the other item.
		if (isWorn(from)) {
			tellMoved(game, hero, item, from, place);
			tellMoved(game, hero, other, place, from);
		}
		else {
			tellMoved(game, hero, other, place, from);
			tellMoved(game, hero, item, from, place);
		}
		return true;
	}

	private List<CAbility> takeOut(final int place) {
		final List<CAbility> abilities;
		if (isStowed(place)) {
			if (getItemAt(place) != null) {
				this.backpack[stowedPlace(place)] = null;
			}
			return new ArrayList<>();
		}
		if (place >= 0) {
			abilities = this.itemsHeldAbilities[place];
			this.itemsHeld[place] = null;
			this.itemsHeldAbilities[place] = new ArrayList<>();
			return abilities;
		}
		if (this.loadout == null) {
			return null;
		}
		abilities = this.loadoutAbilities[wornPlace(place)];
		this.loadout[wornPlace(place)] = null;
		this.loadoutAbilities[wornPlace(place)] = null;
		return abilities;
	}

	/** An item put into the backpack leaves the unit's abilities as one that is dropped does. */
	private static void endAbilities(final CSimulation game, final CUnit hero, final CItem item,
			final List<CAbility> abilities) {
		if ((item == null) || (abilities == null) || abilities.isEmpty()) {
			return;
		}
		carryCooldowns(game, hero, item, abilities);
		keepScriptValues(game, item, abilities);
		for (final CAbility ability : abilities) {
			hero.remove(game, ability);
		}
	}

	private void startAbilities(final CSimulation game, final CUnit hero, final CItem item, final int place) {
		if ((item == null) || !this.canUseItems || isStowed(place) || (getPlace(item) != place)) {
			return;
		}
		final List<CAbility> abilities = heldAbilities(item);
		final List<CAbility> keptValues = item.getGroundAbilities();
		item.setGroundAbilities(null);
		for (final War3ID abilityId : item.getAbilityIds()) {
			final CAbility ability = createItemAbility(game, hero, item, abilityId, Math.max(place, -1));
			ScriptFieldValues.takeOver(game, ability, keptValues);
			if (ability != null) {
				abilities.add(ability);
			}
		}
		applyCarriedCooldowns(game, hero, item, abilities);
	}

	private void putIn(final int place, final CItem item, final List<CAbility> abilities) {
		if (isStowed(place)) {
			setInBackpack(stowedPlace(place), item);
			return;
		}
		if (place >= 0) {
			this.itemsHeld[place] = item;
			this.itemsHeldAbilities[place] = abilities;
		}
		else {
			makeLoadout();
			this.loadout[wornPlace(place)] = item;
			this.loadoutAbilities[wornPlace(place)] = abilities;
		}
		for (final CAbility ability : abilities) {
			ability.setItemAbility(item, Math.max(place, -1));
		}
	}

	private void tellMoved(final CSimulation game, final CUnit hero, final CItem item, final int from,
			final int to) {
		if ((item == null) || (getPlace(item) != to)) {
			return;
		}
		if (isWorn(from) && !isWorn(to)) {
			hero.onUnequipItem(game, item);
		}
		else if (isWorn(to) && !isWorn(from)) {
			hero.onEquipItem(game, item);
		}
	}

	private static boolean isWorn(final int place) {
		return (place < 0) && (place > stowedPlace(0));
	}

	private static boolean isStowed(final int place) {
		return (place <= stowedPlace(0)) && (place != NOT_HELD);
	}

	private void makeLoadout() {
		if (this.loadout == null) {
			this.loadout = new CItem[CEquipmentType.LOADOUT_SLOTS];
			this.loadoutAbilities = new List[CEquipmentType.LOADOUT_SLOTS];
		}
	}

	public CItem getItemInLoadoutSlot(final int slot) {
		if ((this.loadout == null) || (slot < 0) || (slot >= this.loadout.length)) {
			return null;
		}
		return this.loadout[slot];
	}

	/** The loadout slot a worn item is in, or -1 when it is not worn by this unit. */
	public int getLoadoutSlot(final CItem item) {
		for (int i = 0; (item != null) && (this.loadout != null) && (i < this.loadout.length); i++) {
			if (this.loadout[i] == item) {
				return i;
			}
		}
		return -1;
	}

	public boolean hasEquipment() {
		for (int i = 0; (this.loadout != null) && (i < this.loadout.length); i++) {
			if (this.loadout[i] != null) {
				return true;
			}
		}
		return false;
	}

	/** Whether a worn item is of this equipment type; ANY matches any worn item. */
	public boolean hasEquipmentOfType(final CEquipmentType type) {
		for (int i = 0; (this.loadout != null) && (i < this.loadout.length); i++) {
			if ((this.loadout[i] != null)
					&& ((type == CEquipmentType.ANY) || (this.loadout[i].getEquipmentType() == type))) {
				return true;
			}
		}
		return false;
	}

	/** The first free loadout slot for an item of this type, or -1 when it has none or all of them are taken. */
	public int getFreeLoadoutSlot(final CEquipmentType type) {
		for (final int slot : type.getLoadoutSlots()) {
			if (getItemInLoadoutSlot(slot) == null) {
				return slot;
			}
		}
		return -1;
	}

	/**
	 * Wears an item that lies on the ground or is carried in the slots of this unit, in the first free loadout slot
	 * of its equipment type. A worn item keeps giving the unit its abilities; it is not one of the numbered slots,
	 * so its abilities cannot be used from the slot buttons.
	 */
	public boolean equipItem(final CSimulation simulation, final CUnit hero, final CItem item) {
		return equipItem(simulation, hero, item, -1);
	}

	/**
	 * As {@link #equipItem(CSimulation, CUnit, CItem)}, into the given loadout slot when the item's equipment type
	 * has it and it is free (a unit restored from a campaign wears its items where it wore them); any other value
	 * takes the first free slot.
	 */
	public boolean equipItem(final CSimulation simulation, final CUnit hero, final CItem item,
			final int preferredSlot) {
		if ((item == null) || item.isDead() || !this.canGetItems || !isRequirementsMet(simulation, hero)
				|| (getLoadoutSlot(item) >= 0)) {
			return false;
		}
		int slot = getFreeLoadoutSlot(item.getEquipmentType());
		if (slot < 0) {
			return false;
		}
		if ((preferredSlot >= 0) && (preferredSlot < CEquipmentType.LOADOUT_SLOTS)
				&& (getItemInLoadoutSlot(preferredSlot) == null)) {
			for (final int allowed : item.getEquipmentType().getLoadoutSlots()) {
				if (allowed == preferredSlot) {
					slot = preferredSlot;
				}
			}
		}
		final int carried = getSlot(item);
		final List<CAbility> itemAbilities;
		List<CAbility> onTheGround = null;
		if (carried >= 0) {
			itemAbilities = this.itemsHeldAbilities[carried];
			this.itemsHeldAbilities[carried] = new ArrayList<>();
			this.itemsHeld[carried] = null;
			for (final CAbility ability : itemAbilities) {
				ability.setItemAbility(item, -1);
			}
		}
		else if ((item.getContainedInventory() == null) && !item.isHidden()) {
			itemAbilities = new ArrayList<>();
			item.setHidden(true);
			item.setContainedInventory(this, hero);
			if (this.canUseItems) {
				onTheGround = item.getGroundAbilities();
				item.setGroundAbilities(null);
			}
		}
		else {
			return false;
		}
		makeLoadout();
		this.loadout[slot] = item;
		this.loadoutAbilities[slot] = itemAbilities;
		if ((carried < 0) && this.canUseItems) {
			for (final War3ID abilityId : item.getAbilityIds()) {
				final CAbility abilityFromItem = createItemAbility(simulation, hero, item, abilityId, -1);
				ScriptFieldValues.takeOver(simulation, abilityFromItem, onTheGround);
				if (abilityFromItem != null) {
					itemAbilities.add(abilityFromItem);
				}
			}
		}
		hero.onEquipItem(simulation, item);
		return true;
	}

	/**
	 * Takes a worn item off and carries it in the first free slot; a unit with no free slot puts it down where it
	 * stands. Returns the item, or null when nothing was worn in that slot.
	 */
	public CItem unequipSlot(final CSimulation simulation, final CUnit hero, final int loadoutSlot) {
		final CItem item = getItemInLoadoutSlot(loadoutSlot);
		if (item == null) {
			return null;
		}
		final List<CAbility> itemAbilities = this.loadoutAbilities[loadoutSlot];
		for (int i = 0; i < this.itemsHeld.length; i++) {
			if (this.itemsHeld[i] == null) {
				this.loadout[loadoutSlot] = null;
				this.loadoutAbilities[loadoutSlot] = null;
				this.itemsHeld[i] = item;
				this.itemsHeldAbilities[i] = itemAbilities;
				for (final CAbility ability : itemAbilities) {
					ability.setItemAbility(item, i);
				}
				hero.onUnequipItem(simulation, item);
				return item;
			}
		}
		dropItem(simulation, hero, item, hero.getX(), hero.getY(), false);
		return item;
	}


	/** The slot an item-use order names, or -1 when this inventory has no such slot. */
	private int itemUseSlot(final CSimulation game, final int orderId) {
		final int slot = orderId - OrderIds.itemUseFirst(nineSlots(game));
		return ((slot >= 0) && (slot < this.itemsHeld.length)) ? slot : -1;
	}

	/** Item slot orders are for the unit that holds the item; the rest of a selected group does not take them. */
	@Override
	public boolean isUniqueCast() {
		return true;
	}

	private static boolean nineSlots(final CSimulation game) {
		return game.getGameData().isUseNineItemInventory();
	}
}
