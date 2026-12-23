package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemLifeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityAwakenHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityAnimateDead;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeItemHealLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeItemLifeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeItemLifeBonusLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** Heroes with skills and an inventory, and the buildings that bring them back. */
abstract class HeroTestWorld extends CorpseTestWorld {
	static final War3ID PALADIN = War3ID.fromString("Hpal");
	static final War3ID SEER = War3ID.fromString("Ofar");
	static final War3ID ALTAR = War3ID.fromString("halt");
	static final War3ID GREAT_ALTAR = War3ID.fromString("hal2");
	static final War3ID INVENTORY = War3ID.fromString("AInv");
	/** Levels at which the hero may learn them: 1, 3, 5 and 6. */
	static final War3ID SKILL = War3ID.fromString("AHs1");
	static final War3ID ULTIMATE = War3ID.fromString("AHs2");
	static final int SKILL_LEVELS = 3;
	static final int LEVEL_XP = 100;
	static final int MAX_LEVEL = 10;
	static final int HERO_FOOD = 5;
	static final int SEER_FOOD = 7;
	static final int GOLD = 10000;
	static final int REVIVAL = 2;
	/** An item that adds to the life of its carrier, and a potion with two charges and a cooldown. */
	static final War3ID LIFE = War3ID.fromString("AIlf");
	static final War3ID PENDANT = War3ID.fromString("prvt");
	static final War3ID POTION = War3ID.fromString("phea");
	static final int LIFE_BONUS = 150;
	private final Map<War3ID, CItemType> itemTypes = new TreeMap<>();

	/** The kinds of item there are. */
	private static final class Items extends CItemData {
		private Map<War3ID, CItemType> types;

		private Items() {
			super(null, 0);
		}

		@Override
		public CItemType getItemType(final War3ID typeId) {
			return this.types.get(typeId);
		}

		@Override
		public CItem create(final CSimulation simulation, final War3ID typeId, final float x, final float y,
				final int handleId) {
			return new CItem(handleId, x, y, 75, typeId, this.types.get(typeId));
		}
	}

	/** What the object data would say of the two skills. */
	private static final class Skills extends CAbilityData {
		private Skills() {
			super(null, 0, null);
		}

		@Override
		public CAbilityType<?> getAbilityType(final War3ID alias) {
			if (alias.equals(LIFE)) {
				return new CAbilityTypeItemLifeBonus(LIFE, LIFE,
						List.of(new CAbilityTypeItemLifeBonusLevelData(EnumSet.noneOf(CTargetType.class), LIFE_BONUS)));
			}
			if (alias.equals(CAbilityItemHeal.CODE)) {
				return new CAbilityTypeItemHeal(alias, alias,
						List.of(new CAbilityTypeItemHealLevelData(EnumSet.noneOf(CTargetType.class), 100, 40, 0)));
			}
			return null;
		}

		@Override
		public int getLevelCount(final War3ID alias) {
			return alias.equals(SKILL) ? SKILL_LEVELS : alias.equals(ULTIMATE) ? 1 : -1;
		}

		@Override
		public int getHeroRequiredLevel(final CSimulation game, final War3ID alias, final int currentLevel) {
			return alias.equals(ULTIMATE) ? 6 : 1 + (2 * currentLevel);
		}

		@Override
		public CAbility createAbility(final War3ID ability, final int handleId) {
			return ability.equals(INVENTORY) ? inventory(ability, handleId) : new CAbilityAnimateDead(handleId, ability);
		}

		@Override
		public boolean isCustomOrderId(final int orderId) {
			return false;
		}
	}

	@BeforeEach
	void heroes() {
		TestObjects.set(this.types.get(FOOTMAN), "primaryAttribute", CPrimaryAttribute.STRENGTH);
		itemType(PENDANT, LIFE, 0);
		itemType(POTION, CAbilityItemHeal.CODE, 2);
		hero(PALADIN, HERO_FOOD, 400, 100);
		hero(SEER, SEER_FOOD, 600, 200);
		for (final War3ID id : new War3ID[] { ALTAR, GREAT_ALTAR }) {
			final CUnitType type = type(id, true, 0, 0, 0);
			TestObjects.set(type, "buildTime", 1);
			TestObjects.set(type, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		prepare();
	}

	private void hero(final War3ID id, final int food, final int gold, final int lumber) {
		final CUnitType type = leavesCorpse(type(id, false, 5, 0, 0));
		TestObjects.set(type, "hero", true);
		TestObjects.set(type, "raise", false);
		TestObjects.set(type, "heroProperNames", new ArrayList<>(List.of("Ann", "Bob", "Cid", "Dov")));
		TestObjects.set(type, "properNamesCount", 4);
		TestObjects.set(type, "primaryAttribute", CPrimaryAttribute.STRENGTH);
		TestObjects.set(type, "startingStrength", 10);
		TestObjects.set(type, "strengthPerLevel", 2.5f);
		TestObjects.set(type, "startingIntelligence", 10);
		TestObjects.set(type, "intelligencePerLevel", 1.5f);
		TestObjects.set(type, "heroAbilityList", new ArrayList<>(List.of(SKILL, ULTIMATE)));
		TestObjects.set(type, "abilityList", new ArrayList<>(List.of(INVENTORY)));
		TestObjects.set(type, "foodUsed", food);
		TestObjects.set(type, "goldCost", gold);
		TestObjects.set(type, "lumberCost", lumber);
		TestObjects.set(type, "buildTime", REVIVAL);
	}

	private static CAbility inventory(final War3ID id, final int handleId) {
		return new CAbilityInventory(handleId, id, id, true, true, true, false, 6, List.of());
	}

	@Override
	CAbility newAbility(final War3ID id, final int handleId) {
		return inventory(id, handleId);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(ALTAR) || typeId.equals(GREAT_ALTAR)) {
			unit.add(simulation, new CAbilityReviveHero(simulation.getHandleIdAllocator().createHandleId()));
			unit.add(simulation, new CAbilityAwakenHero(simulation.getHandleIdAllocator().createHandleId(), SKILL, SKILL));
		}
		else if (this.types.get(typeId).isHero()) {
			unit.add(simulation, new CAbilityHero(simulation.getHandleIdAllocator().createHandleId(), List.of(SKILL, ULTIMATE)));
		}
	}

	@Override
	void prepare() {
		super.prepare();
		final CGameplayConstants constants = this.game.getGameplayConstants();
		final int[] sums = new int[MAX_LEVEL + 2];
		final int[] grants = new int[MAX_LEVEL + 2];
		final float[] all = new float[MAX_LEVEL + 2];
		for (int i = 0; i < sums.length; i++) {
			sums[i] = LEVEL_XP * (i + 1);
			grants[i] = 40;
			all[i] = 1;
		}
		TestObjects.set(constants, "needHeroXp", sums.clone());
		TestObjects.set(constants, "needHeroXpSum", sums);
		TestObjects.set(constants, "grantHeroXp", grants);
		TestObjects.set(constants, "grantNormalXp", grants.clone());
		TestObjects.set(constants, "heroExpRange", 1000);
		TestObjects.set(constants, "maxHeroLevel", MAX_LEVEL);
		TestObjects.set(constants, "strHitPointBonus", 25f);
		TestObjects.set(constants, "intManaBonus", 15f);
		TestObjects.set(constants, "reviveBaseFactor", 1f);
		TestObjects.set(constants, "reviveBaseLumberFactor", 1f);
		TestObjects.set(constants, "reviveMaxFactor", 4f);
		TestObjects.set(constants, "reviveTimeFactor", 1f);
		TestObjects.set(constants, "reviveMaxTimeFactor", 1f);
		TestObjects.set(constants, "reviveRefundRate", 1f);
		TestObjects.set(constants, "heroReviveLifeFactor", 1f);
		TestObjects.set(constants, "awakenBaseFactor", 1f);
		TestObjects.set(constants, "awakenBaseLumberFactor", 1f);
		TestObjects.set(constants, "awakenMaxFactor", 4f);
		TestObjects.set(constants, "heroAwakenLifeFactor", 0.5f);
		for (final String cap : new String[] { "heroMaxReviveCostGold", "heroMaxReviveCostLumber", "heroMaxReviveTime",
				"heroMaxAwakenCostGold", "heroMaxAwakenCostLumber" }) {
			TestObjects.set(constants, cap, -1);
		}
		TestObjects.set(constants, "giveItemRange", 150f);
		TestObjects.set(constants, "dropItemRange", 100f);
		TestObjects.set(constants, "pickupItemRange", 150f);
		final Items items = TestObjects.allocate(Items.class);
		items.types = this.itemTypes;
		TestObjects.set(this.game, "itemData", items);
		TestObjects.set(this.game, "items", new ArrayList<CItem>());
		TestObjects.set(this.game, "abilityData", TestObjects.allocate(Skills.class));
		TestObjects.set(this.game.getUnitData(), "abilityData", this.game.getAbilityData());
		for (int i = 0; i < PLAYERS; i++) {
			player(i).initFoodCapCeiling(100);
			player(i).setFoodCap(100);
			player(i).setGold(GOLD);
			player(i).setLumber(GOLD);
		}
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		this.itemTypes.forEach((id, type) -> notSaved.put("item " + id, type));
	}

	CUnit at(final int handleId) {
		return this.game.getUnit(handleId);
	}

	/** As {@link #books}, and every hero is where it belongs: on its player's list, and in one queue or none. */
	String heroBooks() {
		final StringBuilder wrong = new StringBuilder();
		for (int i = 0; i < PLAYERS; i++) {
			int food = 0;
			for (final CUnit unit : allUnits()) {
				if (unit.getPlayerIndex() != i) {
					continue;
				}
				if (unit.isInUnitCount() && (!unit.isDead() || unit.isFalseDeath())) {
					food += unit.getFoodUsed();
				}
				if ((unit.getBuildQueueTypes()[0] == QueueItemType.HERO_REVIVE) && (boolean) TestObjects
						.get(TestObjects.get(unit, "production"), "queuedUnitFoodPaid")) {
					final CUnit revived = at(unit.getBuildQueue()[0].getValue());
					food += revived == null ? 0 : revived.getUnitType().getFoodUsed();
				}
			}
			if (player(i).getFoodUsed() != food) {
				wrong.append(" player ").append(i).append(" feeds ").append(player(i).getFoodUsed()).append(" of ").append(food);
			}
			for (final CUnit hero : player(i).getHeroes()) {
				if ((hero.getPlayerIndex() != i) || hero.isRemovedFromGame() || hero.isIllusion()
						|| (hero.getHeroData() == null)) {
					wrong.append(" player ").append(i).append(" lists ").append(hero.getHandleId());
				}
			}
		}
		for (final CUnit hero : allUnits()) {
			if ((hero.getHeroData() == null) || hero.isIllusion()) {
				continue;
			}
			final String name = " hero " + hero.getHandleId();
			int listed = 0;
			for (final CUnit other : player(hero.getPlayerIndex()).getHeroes()) {
				listed += other == hero ? 1 : 0;
			}
			if (listed != 1) {
				wrong.append(name).append(" listed ").append(listed);
			}
			int queued = 0;
			for (final CUnit altar : allUnits()) {
				for (int i = 0; i < altar.getBuildQueue().length; i++) {
					queued += (altar.getBuildQueueTypes()[i] == QueueItemType.HERO_REVIVE)
							&& (altar.getBuildQueue()[i].getValue() == hero.getHandleId()) ? 1 : 0;
				}
			}
			if (queued != (hero.getHeroData().isReviving() ? 1 : 0)) {
				wrong.append(name).append(" queued ").append(queued).append(" reviving ")
						.append(hero.getHeroData().isReviving());
			}
			if (!hero.isDead() && (hero.getHeroData().isReviving() || hero.getHeroData().isAwaitingRevive())) {
				wrong.append(name).append(" lives and waits");
			}
		}
		return wrong.toString() + books(false);
	}

	static int queueLength(final CUnit altar) {
		int length = 0;
		for (final QueueItemType type : altar.getBuildQueueTypes()) {
			length += type == null ? 0 : 1;
		}
		return length;
	}

	private void itemType(final War3ID id, final War3ID ability, final int charges) {
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "numberOfCharges", charges);
		TestObjects.set(type, "abilityList", new ArrayList<>(List.of(ability)));
		TestObjects.set(type, "canBeDropped", true);
		TestObjects.set(type, "activelyUsed", charges > 0);
		TestObjects.set(type, "perishable", charges > 0);
		TestObjects.set(type, "maxLife", 75);
		this.itemTypes.put(id, type);
	}

	CItem item(final War3ID id, final float x, final float y) {
		return this.game.createItem(id, x, y);
	}

	CItem itemAt(final int handleId) {
		for (final CItem item : this.game.getItems()) {
			if (item.getHandleId() == handleId) {
				return item;
			}
		}
		return null;
	}

	/** Every item is in one place, and its carrier has the abilities of what it carries and no others. */
	String itemBooks(final List<Integer> all) {
		final StringBuilder wrong = new StringBuilder();
		for (final int id : all) {
			final CItem item = itemAt(id);
			if ((item == null) || item.isDead()) {
				continue;
			}
			int held = 0;
			for (final CUnit unit : allUnits()) {
				final CAbilityInventory inventory = unit.getInventoryData();
				for (int i = 0; (inventory != null) && (i < inventory.getItemCapacity()); i++) {
					if (inventory.getItemInSlot(i) == item) {
						held++;
						if ((item.getContainedUnit() != unit) || (item.getContainedInventory() != inventory)) {
							wrong.append(" item ").append(id).append(" does not know its carrier");
						}
					}
				}
			}
			if ((held != (item.getContainedInventory() == null ? 0 : 1)) || (item.isHidden() != (held == 1))) {
				wrong.append(" item ").append(id).append(" held ").append(held).append(" hidden ").append(item.isHidden());
			}
		}
		for (final CUnit unit : allUnits()) {
			final CAbilityInventory inventory = unit.getInventoryData();
			int expected = 0;
			int pendants = 0;
			for (int i = 0; (inventory != null) && (i < inventory.getItemCapacity()); i++) {
				final CItem item = inventory.getItemInSlot(i);
				expected += item == null ? 0 : 1;
				pendants += (item != null) && item.getTypeId().equals(PENDANT) ? 1 : 0;
			}
			int found = 0;
			for (final CAbility ability : unit.getAbilities()) {
				found += (ability instanceof CAbilityItemHeal) || (ability instanceof CAbilityItemLifeBonus) ? 1 : 0;
			}
			if (found != expected) {
				wrong.append(" unit ").append(unit.getHandleId()).append(" abilities of ").append(found).append(" items of ")
						.append(expected);
			}
			if (unit.isHero() && !unit.isIllusion() && (unit.getMaximumLife() != (1000
					+ (25 * unit.getHeroData().getStrength().getCurrent()) + (LIFE_BONUS * pendants)))) {
				wrong.append(" unit ").append(unit.getHandleId()).append(" life ").append(unit.getMaximumLife()).append(" with ")
						.append(pendants);
			}
		}
		return wrong.toString();
	}
}
