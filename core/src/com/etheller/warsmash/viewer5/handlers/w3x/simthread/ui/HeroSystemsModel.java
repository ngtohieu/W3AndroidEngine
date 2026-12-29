package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityBackpack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityEquipment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CEquipmentType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * What the windows of the selected hero show: its talents and the items it holds, wears and has in its
 * backpack. Written only for a living hero the player commands; a unit
 * without any of it leaves {@link #unit} at 0.
 */
public final class HeroSystemsModel {
	public static final int TALENT_ENTRIES = OrderIds.TALENT_ENTRIES;
	/** The places of items: first the numbered slots, then the loadout slots, then the backpack's. */
	public static final int WORN = 9;
	public static final int STOWED = WORN + CEquipmentType.LOADOUT_SLOTS;

	/** The hero, 0 for none that has anything to show. */
	public int unit;

	/** 0 for a hero without talents. */
	public int talentTiers;
	public int talentAbility;
	public int talentPoints;
	public String talentIcon;
	/** The first tier nothing was chosen in, which is the open one; the number of tiers when all are done. */
	public int talentOpenTier;
	/** Of each tier the number of its entries and the one chosen or -1. */
	public int[] talentEntries = new int[0];
	public int[] talentChoice = new int[0];
	/** Of each entry, {@link #TALENT_ENTRIES} to a tier. */
	public String[] talentIcons = new String[0];
	public String[] talentNames = new String[0];
	public String[] talentTips = new String[0];

	/** 0 for a hero without equipment, else how many of the loadout slots it has. */
	public int equipmentPlaces;
	/** The hero level that opens them, 0 when they are open. */
	public int equipmentLockedUntil;
	public String equipmentIcon;
	/** How many places its backpack has, 0 without one. */
	public int backpackPlaces;
	public String backpackIcon;
	public String heroIcon;
	public String heroName;
	public int inventoryAbility;
	/** The numbered slots the hero has. */
	public int slots;
	/** Of each place its item, 0 for none. */
	public int[] itemHandle = new int[STOWED];
	public int[] itemCharges = new int[STOWED];
	public CEquipmentType[] itemType = new CEquipmentType[STOWED];
	/** Whether the item does something when it is used, which it only can from a numbered slot. */
	public boolean[] itemUsable = new boolean[STOWED];
	/** Whether the item may lie in the backpack. */
	public boolean[] itemStowable = new boolean[STOWED];
	public String[] itemIcon = new String[STOWED];
	public String[] itemName = new String[STOWED];
	public String[] itemTip = new String[STOWED];

	public void clear() {
		this.unit = 0;
		this.talentTiers = 0;
		this.talentPoints = 0;
		this.talentOpenTier = 0;
		this.equipmentPlaces = 0;
		this.backpackPlaces = 0;
		this.slots = 0;
		Arrays.fill(this.itemHandle, 0);
	}

	public void copyFrom(final HeroSystemsModel other) {
		if (other.unit == 0) {
			clear();
			return;
		}
		this.unit = other.unit;
		this.talentTiers = other.talentTiers;
		this.talentAbility = other.talentAbility;
		this.talentPoints = other.talentPoints;
		this.talentIcon = other.talentIcon;
		this.talentOpenTier = other.talentOpenTier;
		reserveTiers(this.talentTiers);
		System.arraycopy(other.talentEntries, 0, this.talentEntries, 0, this.talentTiers);
		System.arraycopy(other.talentChoice, 0, this.talentChoice, 0, this.talentTiers);
		final int entries = this.talentTiers * TALENT_ENTRIES;
		System.arraycopy(other.talentIcons, 0, this.talentIcons, 0, entries);
		System.arraycopy(other.talentNames, 0, this.talentNames, 0, entries);
		System.arraycopy(other.talentTips, 0, this.talentTips, 0, entries);
		this.equipmentPlaces = other.equipmentPlaces;
		this.equipmentLockedUntil = other.equipmentLockedUntil;
		this.equipmentIcon = other.equipmentIcon;
		this.heroIcon = other.heroIcon;
		this.heroName = other.heroName;
		this.inventoryAbility = other.inventoryAbility;
		this.slots = other.slots;
		this.backpackPlaces = other.backpackPlaces;
		this.backpackIcon = other.backpackIcon;
		reserveBackpack(this.backpackPlaces);
		final int places = STOWED + this.backpackPlaces;
		System.arraycopy(other.itemHandle, 0, this.itemHandle, 0, places);
		System.arraycopy(other.itemCharges, 0, this.itemCharges, 0, places);
		System.arraycopy(other.itemType, 0, this.itemType, 0, places);
		System.arraycopy(other.itemUsable, 0, this.itemUsable, 0, places);
		System.arraycopy(other.itemStowable, 0, this.itemStowable, 0, places);
		System.arraycopy(other.itemIcon, 0, this.itemIcon, 0, places);
		System.arraycopy(other.itemName, 0, this.itemName, 0, places);
		System.arraycopy(other.itemTip, 0, this.itemTip, 0, places);
	}

	private void reserveTiers(final int tiers) {
		if (tiers > this.talentEntries.length) {
			this.talentEntries = Arrays.copyOf(this.talentEntries, tiers);
			this.talentChoice = Arrays.copyOf(this.talentChoice, tiers);
			this.talentIcons = Arrays.copyOf(this.talentIcons, tiers * TALENT_ENTRIES);
			this.talentNames = Arrays.copyOf(this.talentNames, tiers * TALENT_ENTRIES);
			this.talentTips = Arrays.copyOf(this.talentTips, tiers * TALENT_ENTRIES);
		}
	}

	private void reserveBackpack(final int places) {
		final int all = STOWED + places;
		if (all > this.itemHandle.length) {
			this.itemHandle = Arrays.copyOf(this.itemHandle, all);
			this.itemCharges = Arrays.copyOf(this.itemCharges, all);
			this.itemType = Arrays.copyOf(this.itemType, all);
			this.itemUsable = Arrays.copyOf(this.itemUsable, all);
			this.itemStowable = Arrays.copyOf(this.itemStowable, all);
			this.itemIcon = Arrays.copyOf(this.itemIcon, all);
			this.itemName = Arrays.copyOf(this.itemName, all);
			this.itemTip = Arrays.copyOf(this.itemTip, all);
		}
	}

	public boolean mayChooseTalent(final int tier, final int entry) {
		return (this.talentPoints > 0) && (tier == this.talentOpenTier) && (tier < this.talentTiers)
				&& (entry < this.talentEntries[tier]);
	}

	/** The place of the item, or -1. */
	public int placeOf(final int item) {
		for (int i = 0; (item != 0) && (i < (STOWED + this.backpackPlaces)); i++) {
			if (this.itemHandle[i] == item) {
				return i;
			}
		}
		return -1;
	}

	/** Whether the item at the one place may change with what is at the other. */
	public boolean mayMove(final int from, final int to) {
		return (from != to) && (this.itemHandle[from] != 0) && takes(to, from)
				&& ((this.itemHandle[to] == 0) || takes(from, to))
				&& ((from < WORN) || (from >= STOWED) || (this.equipmentPlaces > 0));
	}

	private boolean takes(final int place, final int item) {
		if (place < WORN) {
			return place < this.slots;
		}
		if (place >= STOWED) {
			return (place < (STOWED + this.backpackPlaces)) && this.itemStowable[item];
		}
		return isOpen(place - WORN) && this.itemType[item].fitsSlot(place - WORN);
	}

	public boolean isOpen(final int loadoutSlot) {
		return (loadoutSlot < this.equipmentPlaces) && (this.equipmentLockedUntil == 0);
	}

	/** Where a double tap puts the item: on the hero, or off it or out of the backpack; -1 for nowhere. */
	public int otherPlace(final int from) {
		if ((from < WORN) || (from >= STOWED)) {
			for (int empty = 1; empty >= 0; empty--) {
				for (int i = WORN; i < STOWED; i++) {
					if (((empty == 0) || (this.itemHandle[i] == 0)) && mayMove(from, i)) {
						return i;
					}
				}
			}
			if (from < WORN) {
				return -1;
			}
		}
		for (int i = 0; i < this.slots; i++) {
			if (this.itemHandle[i] == 0) {
				return i;
			}
		}
		for (int i = STOWED; (from < STOWED) && (i < (STOWED + this.backpackPlaces)); i++) {
			if (mayMove(from, i) && (this.itemHandle[i] == 0)) {
				return i;
			}
		}
		return -1;
	}

	/** Looks at the hero anew; only reads it. */
	void write(final CUnit hero, final AbilityDataUI dataUI) {
		clear();
		writeTalents(hero, dataUI);
		writeItems(hero, dataUI);
		if ((this.talentTiers > 0) || (this.equipmentPlaces > 0) || (this.backpackPlaces > 0)) {
			this.unit = hero.getHandleId();
		}
	}

	private void writeItems(final CUnit hero, final AbilityDataUI dataUI) {
		final CAbilityInventory inventory = hero.getInventoryData();
		final CAbilityEquipment equipment = CAbilityEquipment.of(hero);
		final int stowed = inventory == null ? 0 : CAbilityBackpack.placesOf(hero);
		if ((inventory == null) || ((equipment == null) && (stowed == 0))) {
			return;
		}
		this.inventoryAbility = inventory.getHandleId();
		this.slots = Math.min(WORN, inventory.getItemCapacity());
		final UnitIconUI heroUI = dataUI.getUnitUI(hero.getTypeId());
		this.heroIcon = heroUI == null ? ImageUtils.DEFAULT_ICON_PATH : heroUI.getIconPath();
		this.heroName = hero.getHeroData().getProperName();
		if (equipment != null) {
			this.equipmentPlaces = Math.min(CEquipmentType.LOADOUT_SLOTS, equipment.getPlaces());
			this.equipmentLockedUntil = equipment.getLockedUntilLevel(hero);
			this.equipmentIcon = iconPath(iconOf(dataUI, equipment.getAlias()));
		}
		for (int i = 0; i < this.slots; i++) {
			writeItem(i, inventory, inventory.getItemInSlot(i), dataUI);
		}
		for (int i = 0; i < CEquipmentType.LOADOUT_SLOTS; i++) {
			writeItem(WORN + i, inventory, inventory.getItemInLoadoutSlot(i), dataUI);
		}
		if (stowed > 0) {
			this.backpackPlaces = stowed;
			this.backpackIcon = iconPath(iconOf(dataUI, CAbilityBackpack.biggestOf(hero).getAlias()));
			reserveBackpack(stowed);
			for (int i = 0; i < stowed; i++) {
				writeItem(STOWED + i, inventory, inventory.getItemInBackpack(i), dataUI);
			}
		}
	}

	private void writeItem(final int place, final CAbilityInventory inventory, final CItem item,
			final AbilityDataUI dataUI) {
		if (item == null) {
			return;
		}
		this.itemHandle[place] = item.getHandleId();
		this.itemCharges[place] = item.getCharges();
		this.itemType[place] = item.getEquipmentType();
		this.itemUsable[place] = item.isActivelyUsed();
		this.itemStowable[place] = inventory.isStowable(item);
		final ItemUI itemUI = dataUI.getItemUI(item.getTypeId());
		this.itemIcon[place] = itemUI == null ? ImageUtils.DEFAULT_ICON_PATH : itemUI.getIconUI().getIconPath();
		this.itemName[place] = itemUI == null ? null : itemUI.getName();
		this.itemTip[place] = itemUI == null ? null : itemUI.getIconUI().getUberTip();
	}

	private void writeTalents(final CUnit hero, final AbilityDataUI dataUI) {
		final CAbilityTalents talents = CAbilityTalents.of(hero);
		if (talents == null) {
			return;
		}
		final int tiers = talents.getTierCount();
		reserveTiers(tiers);
		this.talentTiers = tiers;
		this.talentAbility = talents.getHandleId();
		this.talentPoints = talents.getPoints();
		this.talentIcon = iconPath(iconOf(dataUI, talents.getAlias()));
		this.talentOpenTier = tiers;
		for (int tier = 0; tier < tiers; tier++) {
			if (talents.isTierOpen(tier)) {
				this.talentOpenTier = tier;
			}
			this.talentChoice[tier] = talents.getChoice(tier);
			final List<War3ID> entries = talents.getEntries(tier);
			this.talentEntries[tier] = Math.min(TALENT_ENTRIES, entries.size());
			for (int entry = 0; entry < this.talentEntries[tier]; entry++) {
				final int at = (tier * TALENT_ENTRIES) + entry;
				final IconUI icon = iconOf(dataUI, entries.get(entry));
				this.talentIcons[at] = iconPath(icon);
				this.talentNames[at] = icon == null ? null : icon.getToolTip();
				this.talentTips[at] = icon == null ? null : icon.getUberTip();
			}
		}
	}

	/** The button of the ability on a unit, or the one it is learned by where the data gives it no other. */
	private static IconUI iconOf(final AbilityDataUI dataUI, final War3ID ability) {
		final AbilityUI abilityUI = dataUI.getUI(ability);
		if (abilityUI == null) {
			return null;
		}
		final IconUI icon = abilityUI.getOnIconUI(0);
		return isNamed(icon) || !isNamed(abilityUI.getLearnIconUI()) ? icon : abilityUI.getLearnIconUI();
	}

	private static boolean isNamed(final IconUI icon) {
		return (icon != null) && !ImageUtils.DEFAULT_ICON_PATH.equals(icon.getIconPath());
	}

	private static String iconPath(final IconUI icon) {
		return icon == null ? ImageUtils.DEFAULT_ICON_PATH : icon.getIconPath();
	}
}
