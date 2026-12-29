package com.etheller.warsmash.parsers.jass.ai;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityBackpack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityEquipment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemTalentPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a computer player does with the talents, the equipment and the backpack of its heroes, by a player's orders. */
final class AIHeroSystems {
	private AIHeroSystems() {
	}

	/** Takes the first talent of every tier there is a point for. */
	static void chooseTalents(final AIController ai) {
		for (final CUnit hero : ai.simulation.getUnits()) {
			if (!ai.isOurs(hero) || (hero.getHeroData() == null)) {
				continue;
			}
			final CAbilityTalents talents = CAbilityTalents.of(hero);
			for (int tier = 0; (talents != null) && (tier < talents.getTierCount()); tier++) {
				if (talents.mayChoose(tier, 0)) {
					hero.order(ai.simulation, OrderIds.talentChoice(tier, 0), null);
				}
			}
		}
	}

	/** Heroes wear what they carry, take things out of the backpack into empty slots and read the tomes for talents. */
	static void useCarriedItems(final AIController ai) {
		for (final CUnit hero : ai.simulation.getUnits()) {
			if (!ai.isOurs(hero) || hero.isHidden() || (hero.getHeroData() == null) || ai.ignoredHeroes.contains(hero)) {
				continue;
			}
			final CAbilityInventory inventory = hero.getInventoryData();
			final CBehavior behavior = hero.getCurrentBehavior();
			// Using an item ends a channel.
			if ((inventory == null) || ((behavior != null) && behavior.isChanneling())) {
				continue;
			}
			if (CAbilityEquipment.of(hero) != null) {
				for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
					wear(ai, hero, inventory, inventory.getItemInSlot(slot));
				}
				for (int place = 0; place < inventory.getBackpackSize(); place++) {
					wear(ai, hero, inventory, inventory.getItemInBackpack(place));
				}
			}
			if (CAbilityBackpack.biggestOf(hero) != null) {
				unpack(ai, hero, inventory);
			}
			if (CAbilityTalents.of(hero) != null) {
				readTomes(ai, hero, inventory);
			}
		}
	}

	private static void wear(final AIController ai, final CUnit hero, final CAbilityInventory inventory,
			final CItem item) {
		if (item == null) {
			return;
		}
		for (final int place : item.getEquipmentType().getLoadoutSlots()) {
			if ((inventory.getItemInLoadoutSlot(place) == null)
					&& inventory.mayMove(ai.simulation, hero, item, CAbilityInventory.wornPlace(place))) {
				hero.order(ai.simulation, OrderIds.equipItem(place), item);
				return;
			}
		}
	}

	/** Items in the backpack do nothing for the hero. */
	private static void unpack(final AIController ai, final CUnit hero, final CAbilityInventory inventory) {
		final int firstSlot = OrderIds.itemDragFirst(ai.simulation.getGameData().isUseNineItemInventory());
		int place = 0;
		for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
			if (inventory.getItemInSlot(slot) != null) {
				continue;
			}
			while ((place < inventory.getBackpackSize()) && (inventory.getItemInBackpack(place) == null)) {
				place++;
			}
			final CItem item = inventory.getItemInBackpack(place);
			if (item == null) {
				return;
			}
			hero.order(ai.simulation, firstSlot + slot, item);
			place++;
		}
	}

	private static void readTomes(final AIController ai, final CUnit hero, final CAbilityInventory inventory) {
		final int firstSlot = OrderIds.itemUseFirst(ai.simulation.getGameData().isUseNineItemInventory());
		for (int slot = 0; (slot < inventory.getItemCapacity()) && wantsPoints(CAbilityTalents.of(hero)); slot++) {
			final CItem item = inventory.getItemInSlot(slot);
			if ((item != null) && isTome(inventory, item)) {
				hero.order(ai.simulation, firstSlot + slot, null);
			}
		}
	}

	private static boolean isTome(final CAbilityInventory inventory, final CItem item) {
		for (final CAbility ability : inventory.getItemAbilities(item)) {
			if (ability instanceof CAbilityItemTalentPoint) {
				return true;
			}
		}
		return false;
	}

	/** Whether there are tiers left that the points at hand do not reach. */
	private static boolean wantsPoints(final CAbilityTalents talents) {
		int left = talents.getTierCount();
		while ((left > 0) && (talents.getChoice(left - 1) < 0)) {
			left--;
		}
		return (talents.getTierCount() - left) > talents.getPoints();
	}
}
