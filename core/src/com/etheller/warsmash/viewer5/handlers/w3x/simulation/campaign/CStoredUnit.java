package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CEquipmentType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.Aliased;

/**
 * What StoreUnit keeps. Measured on 1.29: type, hero experience, skill points, base attributes, learned skills and
 * items with their charges. A restored unit is a new one with full life and mana and the default move speed, and the
 * stored unit keeps its items.
 */
public final class CStoredUnit {
	private final War3ID typeId;
	private boolean hero;
	private int xp;
	private int skillPoints;
	private int strength;
	private int agility;
	private int intelligence;
	private final List<StoredSkill> skills = new ArrayList<>();
	private final List<StoredItem> items = new ArrayList<>();
	private War3ID talents;
	private int talentPoints;
	private final List<Integer> talentChoices = new ArrayList<>();

	public CStoredUnit(final CUnit unit) {
		this.typeId = unit.getTypeId();
		final CAbilityHero heroData = unit.getHeroData();
		if (heroData != null) {
			this.hero = true;
			this.xp = heroData.getXp();
			this.skillPoints = heroData.getSkillPoints();
			this.strength = heroData.getStrength().getBase();
			this.agility = heroData.getAgility().getBase();
			this.intelligence = heroData.getIntelligence().getBase();
			for (final CAbility learned : heroData.getLearnedHeroAbilities()) {
				if ((learned instanceof Aliased) && (learned instanceof CLevelingAbility)) {
					this.skills.add(new StoredSkill(((Aliased) learned).getAlias(),
							((CLevelingAbility) learned).getLevel()));
				}
			}
			final CAbilityTalents talents = CAbilityTalents.of(unit);
			if (talents != null) {
				this.talents = talents.getAlias();
				this.talentPoints = talents.getPoints();
				for (int tier = 0; talents.getChoice(tier) >= 0; tier++) {
					this.talentChoices.add(talents.getChoice(tier));
				}
			}
		}
		final CAbilityInventory inventory = unit.getInventoryData();
		if (inventory != null) {
			for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
				final CItem item = inventory.getItemInSlot(slot);
				if (item != null) {
					this.items.add(new StoredItem(item.getTypeId(), storedCharges(item), slot));
				}
			}
			// A worn item is stored with the loadout slot as -1 - slot, which older files never hold.
			for (int slot = 0; slot < CEquipmentType.LOADOUT_SLOTS; slot++) {
				final CItem worn = inventory.getItemInLoadoutSlot(slot);
				if (worn != null) {
					this.items.add(new StoredItem(worn.getTypeId(), storedCharges(worn), -1 - slot));
				}
			}
			// One in the backpack has its place as further below, after the items that may be the backpack.
			for (int place = 0; place < inventory.getBackpackSize(); place++) {
				final CItem stowed = inventory.getItemInBackpack(place);
				if (stowed != null) {
					this.items.add(new StoredItem(stowed.getTypeId(), storedCharges(stowed), FIRST_STOWED - place));
				}
			}
		}
	}

	private static int storedCharges(final CItem item) {
		return item.isSpent() ? SPENT : item.getCharges();
	}

	private CStoredUnit(final War3ID typeId) {
		this.typeId = typeId;
	}

	void write(final DataOutputStream out) throws IOException {
		out.writeInt(this.typeId.getValue());
		out.writeBoolean(this.hero);
		out.writeInt(this.xp);
		out.writeInt(this.skillPoints);
		out.writeInt(this.strength);
		out.writeInt(this.agility);
		out.writeInt(this.intelligence);
		out.writeInt(this.skills.size() + (this.talents == null ? 0 : 1 + this.talentChoices.size()));
		for (final StoredSkill skill : this.skills) {
			out.writeInt(skill.abilityId.getValue());
			out.writeInt(skill.level);
		}
		if (this.talents != null) {
			// Among the skills, at levels older files never hold: first the points, then the entry of each tier.
			out.writeInt(this.talents.getValue());
			out.writeInt(NO_POINTS + this.talentPoints);
			for (final int entry : this.talentChoices) {
				out.writeInt(this.talents.getValue());
				out.writeInt(-1 - entry);
			}
		}
		out.writeInt(this.items.size());
		for (final StoredItem item : this.items) {
			out.writeInt(item.typeId.getValue());
			out.writeInt(item.charges);
			out.writeInt(item.slot);
		}
	}

	static CStoredUnit read(final DataInputStream in) throws IOException {
		final CStoredUnit unit = new CStoredUnit(new War3ID(in.readInt()));
		unit.hero = in.readBoolean();
		unit.xp = in.readInt();
		unit.skillPoints = in.readInt();
		unit.strength = in.readInt();
		unit.agility = in.readInt();
		unit.intelligence = in.readInt();
		final int skillCount = in.readInt();
		for (int i = 0; i < skillCount; i++) {
			final War3ID abilityId = new War3ID(in.readInt());
			final int level = in.readInt();
			if (level >= 0) {
				unit.skills.add(new StoredSkill(abilityId, level));
			}
			else if (unit.talents == null) {
				unit.talents = abilityId;
				unit.talentPoints = level - NO_POINTS;
			}
			else {
				unit.talentChoices.add(-1 - level);
			}
		}
		final int itemCount = in.readInt();
		for (int i = 0; i < itemCount; i++) {
			final War3ID itemType = new War3ID(in.readInt());
			final int charges = in.readInt();
			unit.items.add(new StoredItem(itemType, charges, in.readInt()));
		}
		return unit;
	}

	public CUnit restore(final CSimulation game, final int playerIndex, final float x, final float y,
			final float facing) {
		final CUnit unit = game.createUnitSimple(this.typeId, playerIndex, x, y, facing);
		if (unit == null) {
			return null;
		}
		final CAbilityHero heroData = unit.getHeroData();
		if (this.hero && (heroData != null)) {
			heroData.setXpQuiet(game, unit, this.xp);
			heroData.setStrengthBase(game, unit, this.strength);
			heroData.setAgilityBase(game, unit, this.agility);
			heroData.setIntelligenceBase(game, unit, this.intelligence);
			heroData.restoreLearnedSkills(game, unit, this.skills);
			heroData.setSkillPoints(this.skillPoints);
			final CAbilityTalents talents = CAbilityTalents.of(unit);
			if ((this.talents != null) && (talents != null) && this.talents.equals(talents.getAlias())) {
				talents.restore(game, unit, this.talentPoints, this.talentChoices);
			}
			unit.setLife(game, unit.getMaximumLife());
			unit.setMana(unit.getMaximumMana());
		}
		final CAbilityInventory inventory = unit.getInventoryData();
		if (inventory != null) {
			for (final StoredItem stored : this.items) {
				final CItem item = game.createItem(stored.typeId, unit.getX(), unit.getY());
				if (item != null) {
					if (stored.charges == SPENT) {
						item.setSpent();
					}
					else {
						item.setCharges(stored.charges);
					}
					if (stored.slot <= FIRST_STOWED) {
						if (!inventory.giveItemToBackpack(game, unit, item, FIRST_STOWED - stored.slot)) {
							game.removeItem(item);
						}
					}
					else if (stored.slot < 0) {
						if (!inventory.equipItem(game, unit, item, -1 - stored.slot)) {
							game.removeItem(item);
						}
					}
					else {
						inventory.giveItem(game, unit, item, stored.slot, false);
					}
				}
			}
		}
		return unit;
	}

	public static final class StoredSkill {
		public final War3ID abilityId;
		public final int level;

		StoredSkill(final War3ID abilityId, final int level) {
			this.abilityId = abilityId;
			this.level = level;
		}
	}

	private static final int NO_POINTS = Integer.MIN_VALUE;

	/** The charges stored for an item whose last charge a script took, which older files never hold. */
	private static final int SPENT = Integer.MIN_VALUE;

	private static final int FIRST_STOWED = -101;

	private static final class StoredItem {
		private final War3ID typeId;
		private final int charges;
		private final int slot;

		StoredItem(final War3ID typeId, final int charges, final int slot) {
			this.typeId = typeId;
			this.charges = charges;
			this.slot = slot;
		}
	}
}
