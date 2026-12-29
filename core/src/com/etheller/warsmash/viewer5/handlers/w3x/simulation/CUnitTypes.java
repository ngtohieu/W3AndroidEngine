package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbilityDisableWhileUnderConstructionVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbilityDisableWhileUpgradingVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAttackBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemDefenseBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemLifeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemStatBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWander;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityDemolish;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityBouncingMissileFilter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilitySpikedBarricades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDiseaseCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CBuffDisease;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CAbilityAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.AbstractCAbilityAbilityBuilderAuraTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.CAbilityAbilityBuilderStatPassiveTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionTransformedUnitAbilityRemove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitAppliedUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffect;

/**
 * Changing a unit's type, the unit types scripts add and remove, applied upgrades and illusions.
 */
final class CUnitTypes {
	/**
	 * Base codes of the abilities whose buffs make a unit UNIT_TYPE_POISONED; measured on 1.29: Poison Sting, Slow
	 * Poison, Envenomed Weapons, Orb of Venom and Shadow Strike.
	 */
	private static boolean isPoisonCode(final War3ID code) {
		switch (code.asStringValue()) {
		case "Apoi":
		case "Aspo":
		case "Aven":
		case "Apo2":
		case "AIpb":
		case "AEsh":
			return true;
		default:
			return false;
		}
	}

	/** Whether the unit's own attack leaves a poison. */
	static boolean hasPoisonAttack(final CUnit self) {
		final List<CAbility> abilities = self.getAbilities();
		for (int i = 0, n = abilities.size(); i < n; i++) {
			final War3ID code = abilities.get(i).getCode();
			// Shadow Strike's buff poisons too, but it is a spell
			if ((code != null) && isPoisonCode(code) && !"AEsh".equals(code.asStringValue())) {
				return true;
			}
		}
		return false;
	}

	static boolean isPoisoned(final CUnit self) {
		for (final CAbility ability : self.getAbilities()) {
			if (ability instanceof CBuff) {
				final CAbility source = ((CBuff) ability).getSourceAbility();
				if ((source != null) && isPoisonCode(source.getCode())) {
					return true;
				}
			}
		}
		return false;
	}

	private CUnitTypes() {
	}

	static void setTypeId(final CUnit self, final CSimulation game, final War3ID typeId, final boolean keepRatios) {
		setTypeId(self, game, typeId, keepRatios, true);
	}

	static void setTypeId(final CUnit self, final CSimulation game, final War3ID typeId, final boolean keepRatios,
			final boolean updateArt) {
		game.getWorldCollision().removeUnit(self);
		final CPlayer player = game.getPlayer(self.playerIndex);
		// One still under construction is counted as being built, not as there.
		final boolean site = self.isConstructing();
		final boolean counted = CUnitProduction.isCounted(self);
		if (counted && site) {
			player.removeTechtreeInProgress(game, self.typeId);
		}
		else if (counted) {
			player.removeTechtreeUnlocked(game, self.typeId);
		}
		game.getUnitData().unapplyPlayerUpgradesToUnit(game, self.playerIndex, self.unitType, self);
		self.typeId = typeId;
		if (counted && site) {
			player.addTechtreeInProgress(game, self.typeId);
		}
		else if (counted) {
			player.addTechtreeUnlocked(game, self.typeId);
		}
		final float lifeBefore = self.life;
		final float manaBefore = self.stats.mana;
		final float lifeRatio = self.stats.maximumLife == 0 ? 1 : self.life / self.stats.maximumLife;
		final float manaRatio = self.stats.maximumMana == 0 ? Float.NaN : self.stats.mana / self.stats.maximumMana;
		final CUnitType previousUnitType = self.getUnitType();
		final float sightBefore = CUnitVisibility.getSightTarget(self, game);
		self.unitType = game.getUnitData().getUnitType(typeId);
		self.glideSightFrom(game, sightBefore);
		UnitGroup.unitTypeChanged();
		self.stats.baseMaximumMana += self.unitType.getManaMaximum() - previousUnitType.getManaMaximum();
		self.stats.baseMaximumLife += self.unitType.getMaxLife() - previousUnitType.getMaxLife();
		self.stats.maximumMana += self.unitType.getManaMaximum() - previousUnitType.getManaMaximum();
		self.stats.maximumLife += self.unitType.getMaxLife() - previousUnitType.getMaxLife();
		self.stats.lifeRegen = self.unitType.getLifeRegen();
		self.stats.manaRegen = self.unitType.getManaRegen();
		CUnitStats.computeAllDerivedFields(self);

		if (updateArt) {
			TransformationHandler.dropHeightChanges(game, self);
			game.dropFlyHeightChanges(self);
			self.placement.flyHeight = self.unitType.getStartFlyHeight();
		}
		self.placement.turnRate = self.unitType.getTurnRate();
		self.placement.propWindow = self.unitType.getPropWindow();
		self.stats.maxSpeed = self.unitType.getMaxSpeed();
		if (self.stats.maxSpeed == 0) {
			self.stats.maxSpeed = self.unitType.isBuilding() ? game.getGameplayConstants().getMaxBldgSpeed()
					: game.getGameplayConstants().getMaxUnitSpeed();
		}
		self.stats.minSpeed = self.unitType.getMinSpeed();
		if (self.stats.minSpeed == 0) {
			self.stats.minSpeed = self.unitType.isBuilding() ? game.getGameplayConstants().getMinBldgSpeed()
					: game.getGameplayConstants().getMinUnitSpeed();
		}
		self.stats.baseSpeed = self.unitType.getSpeed();
		self.stats.speedOverForm = 0;
		self.classifications.removeAll(previousUnitType.getClassifications());
		self.classifications.addAll(self.unitType.getClassifications());
		self.targetedAs.removeAll(previousUnitType.getTargetedAs());
		self.targetedAs.addAll(self.unitType.getTargetedAs());
		self.defenseState.defenseType = self.unitType.getDefenseType();
		self.acquisitionRange = self.unitType.getDefaultAcquisitionRange();
		CUnitVisibility.initSightCap(self, game);
		self.structure = self.unitType.isBuilding();
		self.death.raisable = self.unitType.isRaise();
		self.death.decays = self.unitType.isDecay();
		final List<War3ID> sharedAbilities = new ArrayList<War3ID>(previousUnitType.getAbilityList());
		// sharedAbilities.addAll(previousUnitType.getHeroAbilityList());
		final List<War3ID> newIds = new ArrayList<War3ID>(self.unitType.getAbilityList());
		// newIds.addAll(this.unitType.getHeroAbilityList());
		sharedAbilities.retainAll(newIds); // TODO Seems wasteful, but need to avoid messing up heros on transform
		final List<CAbility> persistedAbilities = new ArrayList<>();
		final List<CAbility> removedAbilities = new ArrayList<>();
		final List<CAbility> startingAbilities = new ArrayList<>(self.abilities);
		final CAbilityInventory inventory = self.getInventoryData();
		for (final CAbility ability : startingAbilities) {
			if (!self.abilities.contains(ability)) {
				// It went with one before it, as the abilities of the carried items do with the inventory.
				continue;
			}
			// An item's abilities stay through a change of form: the inventory still holds them, and the bonuses of the
			// carried items go on counting.
			// A Reign of Chaos hero always has an inventory, so a form that does not list one (the demon Illidan) must not
			// drop the carried items.
			final boolean heroInventory = (ability == inventory) && self.unitType.isHero() && game.isMapReignOfChaos();
			// What tells its owner of an attack comes with a building, not with its type.
			final boolean alarm = self.unitType.isBuilding() && CUnitData.ALARM_ABILITY_ID.equals(ability.getAlias());
			if (!heroInventory && !alarm && !ability.isPermanent() && !(ability instanceof CAbilityBuildInProgress)
					&& ((inventory == null) || !inventory.isHeldItemAbility(ability))
					&& (!sharedAbilities.contains(ability.getAlias())
							|| ((ability instanceof CAbilitySellUnits)
									&& sellsUnitsOfItsOwn(previousUnitType, self.unitType)))
					&& (!ability.isHero() || !self.unitType.isHero())
					&& !(ability.getAbilityCategory() == CAbilityCategory.BUFF)) {
				if (ability.isHero()) {
					self.remove(game, ability);
					continue;
				}
				if (!self.forgetDisabledAbility(ability)) {
					ability.onRemove(game, self);
				}
				if (!belongsToForm(ability) || isLostWithForm(ability, typeId)) {
					// What stays while it is switched off: passengers, a mine's workers, the spells of a book, the fire of an
					// Immolation.
					ability.onRemoveDisabled(game, self);
				}
				game.onAbilityRemovedFromUnit(self, ability);
				removedAbilities.add(ability);
			} else {
				persistedAbilities.add(ability);
			}
		}
		for (final CAbility removed : removedAbilities) {
			self.abilities.remove(removed); // TODO remove inefficient O(N) search
		}
		// A buff that went with its ability does not come back.
		persistedAbilities.removeIf(persisted -> !hasAbility(self, persisted));
		if (self.unitType != previousUnitType) {
			// A script's scale belongs to the old type's picture; the new one comes with its own.
			self.setScalingOverride(null);
			self.clearTypeOverrides();
		}
		game.unitUpdatedType(self, typeId, true);
		game.getUnitData().addMissingDefaultAbilitiesToUnit(game, game.getHandleIdAllocator(), self.unitType, false, -1,
				self.stats.baseSpeed, self);
		{
			// Remove and add the persisted abilities, so that some stuff like move and
			// attack are "first" in the end resulting list. This is "dumb" and a better
			// design later might be worth considering; it fixes a bug where otherwise
			// `Chaos` used on a worker into another near identical worker was changing the
			// ability order used by "smart" such that the unit would prefer Attack over
			// Harvest
			for (final CAbility persisted : persistedAbilities) {
				self.abilities.remove(persisted);
			}
			for (final CAbility persisted : persistedAbilities) {
				self.abilities.add(persisted);
			}
		}
		game.getWorldCollision().addUnit(self);
		for (final CAbility ability : persistedAbilities) {
			ability.onSetUnitType(game, self);
			game.onAbilityAddedToUnit(self, ability);
		}
		if (self.production.constructing) {
			// What the new type can do waits for the end of the construction or upgrade, as it does in one that starts.
			final CAbilityVisitor<Void> whileBuilding = site ? AbilityDisableWhileUnderConstructionVisitor.INSTANCE
					: AbilityDisableWhileUpgradingVisitor.INSTANCE;
			for (final CAbility ability : self.abilities) {
				ability.visit(whileBuilding);
			}
			if (!site) {
				self.checkDisabledAbilities(game, true);
			}
		}
		game.getUnitData().applyPlayerUpgradesToUnit(game, self.playerIndex, self.unitType, self);
		self.notifyUpgradesChanged();
		CUnitStats.computeAllDerivedFields(self);
		CUnitStats.computeAllUnitStates(self, game);
		if (keepRatios) {
			self.life = lifeRatio * self.stats.maximumLife;
			if (Float.isNaN(manaRatio)) {
				self.stats.mana = self.unitType.getManaInitial();
			} else {
				self.stats.mana = manaRatio * self.stats.maximumMana;
			}
		} else {
			// The maximum was already re-derived above, which clamped the life to it; the shift is taken from the life
			// the unit had, and a living unit is never left at or under 0 without dying.
			if (lifeBefore > 0) {
				self.life = Math.max(Math.min(lifeBefore + self.unitType.getMaxLife() - previousUnitType.getMaxLife(),
						self.stats.maximumLife), Math.min(1f, self.stats.maximumLife));
			}
			if (Float.isNaN(manaRatio)) {
				self.stats.mana = self.unitType.getManaInitial();
			} else {
				final int manaGrowth = self.unitType.getManaMaximum() - previousUnitType.getManaMaximum();
				if (manaGrowth < 0) {
					// Measured on 1.29: the unit keeps the mana it has. The new maximum already holds the loss.
					self.stats.mana = Math.min(manaBefore, self.stats.maximumMana);
				}
				else {
					self.stats.mana += manaGrowth;
				}
			}
		}
		revivedTypeChanged(self, game, previousUnitType);
		for (final CAbility removed : removedAbilities) {
			if (!belongsToForm(removed)) {
				self.endChannelOf(game, removed);
			}
		}
	}

	/** The food a building holds for the hero it is bringing back is that of the hero's type. */
	private static void revivedTypeChanged(final CUnit hero, final CSimulation game, final CUnitType previousType) {
		final CAbilityHero heroData = hero.getHeroData();
		final int change = hero.unitType.getFoodUsed() - previousType.getFoodUsed();
		if ((heroData == null) || !heroData.isReviving() || (change == 0)) {
			return;
		}
		for (final CUnit unit : game.viewUnitsIncludingNew()) {
			final CUnitProductionState production = unit.production;
			if ((production.buildQueueTypes[0] == CUnit.QueueItemType.HERO_REVIVE) && production.queuedUnitFoodPaid
					&& !production.queueFrontFinished
					&& (production.buildQueue[0].getValue() == hero.getHandleId())) {
				final CPlayer player = game.getPlayer(unit.playerIndex);
				player.setFoodUsed(player.getFoodUsed() + change);
				return;
			}
		}
	}

	/** Buffs compare equal across sources, so only the same object counts. */
	private static boolean hasAbility(final CUnit self, final CAbility ability) {
		for (final CAbility present : self.abilities) {
			if (present == ability) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether the ability gives the unit its form or the orders it walks and fights with: the order it is on goes on in
	 * the new form, and a form that is just ending or beginning is not ended once more.
	 */
	private static boolean belongsToForm(final CAbility ability) {
		return (ability instanceof CAbilityMove) || (ability instanceof CAbilityAttack)
				|| ((ability instanceof AbilityBuilderAbility) && endsForm((AbilityBuilderAbility) ability));
	}

	/** The unit has been given a type that is not the form of the ability, so whatever the form gave goes with it. */
	private static boolean isLostWithForm(final CAbility ability, final War3ID newTypeId) {
		if (!(ability instanceof AbilityBuilderAbility) || !endsForm((AbilityBuilderAbility) ability)) {
			return false;
		}
		final AbilityBuilderAbility form = (AbilityBuilderAbility) ability;
		return !newTypeId.equals(form.getLevelData().get(form.getLevel() - 1).getUnitId());
	}

	private static boolean endsForm(final AbilityBuilderAbility ability) {
		final List<ABAction> actions = ability.getConfig().getOnRemoveDisabledAbility();
		if (actions != null) {
			for (final ABAction action : actions) {
				if (action instanceof ABActionTransformedUnitAbilityRemove) {
					return true;
				}
			}
		}
		return false;
	}

	/** Then the new type has a stock of its own, or none; only a stock that scripts alone filled goes on. */
	private static boolean sellsUnitsOfItsOwn(final CUnitType previousUnitType, final CUnitType unitType) {
		return !previousUnitType.getUnitsSold().isEmpty() || !unitType.getUnitsSold().isEmpty();
	}

	/**
	 * Turns this freshly created unit into an illusion: it keeps moving, attacking, its hero attributes and its
	 * items (whose stat bonuses still apply). It keeps its other abilities at their levels too, but all of them except
	 * the ones of {@link #worksOnIllusion} are switched off. It loses the hero skill menu, food use and its place in the
	 * player's hero list, and on death it vanishes with the buff's special effect instead of a corpse.
	 */
	static void makeIllusion(final CUnit self, final CSimulation simulation, final float damageDealtFactor,
			final float damageTakenFactor, final War3ID buffId) {
		self.illusionState.illusion = true;
		self.illusionState.illusionDamageDealtFactor = damageDealtFactor;
		self.illusionState.illusionDamageTakenFactor = damageTakenFactor;
		self.setExplodesOnDeath(true);
		self.setExplodesOnDeathBuffId(buffId);
		final CPlayer player = simulation.getPlayer(self.playerIndex);
		simulation.getPlayerHeroes(self.playerIndex).remove(self);
		// Switching off a form gives the unit the abilities of its other type, which come after the ones there now.
		for (int i = 0; i < self.abilities.size(); i++) {
			final CAbility ability = self.abilities.get(i);
			if (ability instanceof CAbilityHero) {
				ability.setIconShowing(false);
			}
			else if (!ability.isSwitchedOff() && !worksOnIllusion(ability)) {
				if (!(ability instanceof AbilityGenericSingleIconPassiveAbility)) {
					ability.setIconShowing(false);
				}
				self.switchOff(simulation, ability);
				if (ability instanceof AbilityBuilderAbility) {
					// An illusion has no time of its own for the form it was made in: it keeps it.
					TransformationHandler.dropTimedForm(simulation, self, (AbilityBuilderAbility) ability);
				}
				i = -1;
			}
		}
		// Last: a form that ended just now has charged the food of the other type.
		player.setUnitFoodUsed(self, 0);
		simulation.getPlayer(self.playerIndex).setUnitFoodMade(self, 0);
		// Every ability with an autocast is among the ones switched off; one left set would go on looking for targets.
		self.setAutocastAbility(simulation, null);
	}

	/**
	 * The abilities the original game leaves on for an illusion (Bash still stuns). Auras stay on as well: they keep their
	 * art, and whether they give anything is up to IllusionsBestowAuras.
	 */
	static boolean worksOnIllusion(final CAbility ability) {
		if ((ability instanceof CBuff) || (ability instanceof CAbilityMove) || (ability instanceof CAbilityAttack)
				|| (ability instanceof CAbilityInventory) || (ability instanceof CAbilityHero)
				|| (ability.getItem() != null) || (ability instanceof CAbilityItemAttackBonus)
				|| (ability instanceof CAbilityItemDefenseBonus) || (ability instanceof CAbilityItemLifeBonus)
				|| (ability instanceof CAbilityItemManaBonus) || (ability instanceof CAbilityItemStatBonus)
				|| (ability instanceof CAbilityAbilityBuilderStatPassiveTemplate) || (ability instanceof CAbilityAuraBase)
				|| (ability instanceof AbstractCAbilityAbilityBuilderAuraTemplate)
				|| (ability instanceof CAbilityDemolish) || (ability instanceof CAbilityImmolation)
				|| (ability instanceof CAbilityPermanentImmolation) || (ability instanceof CAbilityDiseaseCloud)
				|| (ability instanceof CAbilityShadowmeld) || (ability instanceof CAbilityWander)
				|| (ability instanceof CAbilityBouncingMissileFilter) || (ability instanceof CAbilitySpikedBarricades)
				// Switching it off would give the hero its unimproved skills back.
				|| (ability instanceof CAbilityEngineeringUpgrade)) {
			return true;
		}
		if (ability.getCode() == null) {
			return false;
		}
		switch (ability.getCode().asStringValue()) {
		case "AHbh": // Bash
		case "AOcr": // Critical Strike
		case "ANdb": // Drunken Brawler
		case "AEev": // Evasion
		case "ANic": // Incinerate
		case "Acor": // Corrosive Breath
		case "Afrz": // Freezing Breath
		case "Aliq": // Liquid Fire
		case "Afbk": // Feedback
		case "Aven": // Envenomed Spears
		case "Apoi": // Poison Sting
		case "Aspo": // Slow Poison
		case "Apo2":
		case "Aflk": // Flak Cannons
		case "Afsh": // Fragmentation Shards
		case "Aroc": // Barrage
		case "Abof": // Burning Oil
		case "Alit": // Lightning Attack
		case "Apts": // Disease Cloud of an attack
		case "Afra": // Frost Attack
		case "Afrb":
		case "Aspa": // Spider Attack
		case "Awar": // Pulverize
		case "ANca": // Cleaving Attack
		case "AUts": // Spiked Carapace
		case "AUss":
		case "Amim": // Magic Immunity
		case "Apiv": // Permanent Invisibility
		case "Agho": // Ghost
		case "Aeth":
		case "Aamk": // Attribute Bonus
		case "Amgl": // Moon Glaive
		case "Amgi":
		case "Adef": // Defend
		case "Amdf": // Magic Defense
		case "Ahid": // Hide
			return true;
		default:
			return false;
		}
	}

	static boolean isUnitType(final CUnit self, final CUnitTypeJass whichUnitType) {
		switch (whichUnitType) {
		case HERO:
			return self.isHero() && !self.illusionState.illusion;
		case DEAD:
			return self.isDead();
		case STRUCTURE:
			return self.isBuilding() || self.uprooted;

		case FLYING:
			return self.targetedAs.contains(CTargetType.AIR);
		case GROUND:
			return self.targetedAs.contains(CTargetType.GROUND);

		case ATTACKS_FLYING:
			for (final CUnitAttack attack : self.getCurrentAttacks()) {
				if (attack.getTargetsAllowed().contains(CTargetType.AIR)) {
					return true;
				}
			}
			return false;
		case ATTACKS_GROUND:
			for (final CUnitAttack attack : self.getCurrentAttacks()) {
				if (attack.getTargetsAllowed().contains(CTargetType.GROUND)) {
					return true;
				}
			}
			return false;

		case MELEE_ATTACKER:
			boolean hasAttacks = false;
			for (final CUnitAttack attack : self.getCurrentAttacks()) {
				if (attack.getWeaponType() != CWeaponType.NORMAL) {
					return false;
				}
				hasAttacks = true;
			}
			return hasAttacks;

		case RANGED_ATTACKER:
			for (final CUnitAttack attack : self.getCurrentAttacks()) {
				if (attack.getWeaponType() != CWeaponType.NORMAL) {
					return true;
				}
			}
			return false;

		case GIANT:
			return self.classifications.contains(CUnitClassification.GIANT);
		case SUMMONED:
			return self.classifications.contains(CUnitClassification.SUMMONED);
		case STUNNED:
			// 1.29: false also on a stunned unit, and UnitAddType cannot set it.
			return false;
		case PLAGUED:
			return self.getFirstAbilityOfType(CBuffDisease.class) != null;
		case SNARED:
			return hasState(self, StateModBuffType.SNARED);
		case UNDEAD:
			return self.classifications.contains(CUnitClassification.UNDEAD);
		case MECHANICAL:
			return self.classifications.contains(CUnitClassification.MECHANICAL);
		case PEON:
			return self.classifications.contains(CUnitClassification.PEON);
		case SAPPER:
			return self.classifications.contains(CUnitClassification.SAPPER);
		case TOWNHALL:
			return self.classifications.contains(CUnitClassification.TOWNHALL);
		case ANCIENT:
			return self.classifications.contains(CUnitClassification.ANCIENT);

		case TAUREN:
			return self.classifications.contains(CUnitClassification.TAUREN);
		case POISONED:
			return isPoisoned(self);
		case POLYMORPHED:
			return hasState(self, StateModBuffType.POLYMORPHED);
		case SLEEPING:
			return hasState(self, StateModBuffType.SLEEPING);
		case RESISTANT:
			return self.invulnerability.resistant;
		case ETHEREAL:
			return hasState(self, StateModBuffType.ETHEREAL);
		case MAGIC_IMMUNE:
			// Measured on 1.29: true under Divine Shield and the invulnerability potion, which share their buff.
			return self.isMagicImmune() || self.isLimitedMagicImmune()
					|| hasState(self, StateModBuffType.MAGIC_IMMUNE_TYPE);
		}
		return false;
	}

	private static boolean hasState(final CUnit self, final StateModBuffType type) {
		for (int i = 0; i < self.stateModBuffs.size(); i++) {
			final StateModBuff buff = self.stateModBuffs.get(i);
			if ((buff.getBuffType() == type) && (buff.getValue() != 0)) {
				return true;
			}
		}
		return false;
	}

	static void addCheesyStateModBuff(final CUnit self, final CSimulation game, final StateModBuffType type) {
		// this might be less efficient than the original state mod buff system,
		// and cannot access the Detector Levels, etc, with the value
		self.addStateModBuff(new StateModBuff(type, CUnit.CHEESY_UNIQUE_NUMBER));
		self.computeUnitState(game, type);
	}

	static boolean removeCheesyStateModBuff(final CUnit self, final CSimulation game, final StateModBuffType type) {
		// this might be less efficient than the original state mod buff system,
		// and cannot access the Detector Levels, etc, with the value
		StateModBuff toRemove = null;
		for (final StateModBuff stateModBuff : self.stateModBuffs) {
			if ((stateModBuff.getBuffType() == type) && (stateModBuff.getValue() == CUnit.CHEESY_UNIQUE_NUMBER)) {
				toRemove = stateModBuff;
				break;
			}
		}
		if (toRemove != null) {
			self.removeStateModBuff(toRemove);
			self.computeUnitState(game, type);
			return true;
		}
		return false;
	}

	static boolean addUnitType(final CUnit self, final CSimulation game, final CUnitTypeJass whichUnitType) {
		switch (whichUnitType) {
		case HERO:
		case ATTACKS_FLYING:
		case ATTACKS_GROUND:
		case MELEE_ATTACKER:
		case RANGED_ATTACKER:
		case PLAGUED:
		case POISONED:
		case POLYMORPHED:
			// types which we are not allowing them to add and remove
			// I read online on a Hive thing that maybe users expect the API for these types
			// to be something that doesn't work, i.e. "IsUnitType(UNIT_TYPE_STUNNED)" would
			// return false on a stunned unit, but would return true if they use
			// "UnitAddType(UNIT_TYPE_STUNNED)"
			// then check for it. Seems extremely bogus but it's possible some custom
			// content might
			// depend on the pointless "feature" of adding and remove a setting that doesn't
			// work.
			// If you are here reading this because you're playing something that depends on
			// this
			// "feature" then this would be the place to add it
			return false;
		case SNARED:
			addCheesyStateModBuff(self, game, StateModBuffType.SNARED);
			return true;
		case STUNNED:
			return false;
		case SLEEPING:
			addCheesyStateModBuff(self, game, StateModBuffType.SLEEPING);
			return true;
		case DEAD:
			if (!self.isDead()) {
				self.kill(game);
				return true;
			}
			return false;
		case STRUCTURE:
			if (!self.isBuilding()) {
				// below is maybe not what wc3 actually does. the "Factory" ability
				// for pocket factory sets it to structure kind of like this,
				// but probably doesn't interact with its world collision (?)
				game.getWorldCollision().removeUnit(self);
				self.setStructure(true);
				game.getWorldCollision().addUnit(self);
				return true;
			}
			return false;
		case FLYING:
			return self.targetedAs.add(CTargetType.AIR);
		case GROUND:
			return self.targetedAs.add(CTargetType.GROUND);
		case GIANT:
			return self.classifications.add(CUnitClassification.GIANT);
		case SUMMONED:
			return self.classifications.add(CUnitClassification.SUMMONED);
		case UNDEAD:
			return self.classifications.add(CUnitClassification.UNDEAD);
		case MECHANICAL:
			return self.classifications.add(CUnitClassification.MECHANICAL);
		case PEON:
			return self.classifications.add(CUnitClassification.PEON);
		case SAPPER:
			return self.classifications.add(CUnitClassification.SAPPER);
		case TOWNHALL:
			return self.classifications.add(CUnitClassification.TOWNHALL);
		case ANCIENT:
			return self.classifications.add(CUnitClassification.ANCIENT);
		case TAUREN:
			return self.classifications.add(CUnitClassification.TAUREN);
		case RESISTANT:
			addCheesyStateModBuff(self, game, StateModBuffType.RESISTANT);
			return true;
		case ETHEREAL:
			addCheesyStateModBuff(self, game, StateModBuffType.ETHEREAL);
			return true;
		case MAGIC_IMMUNE:
			addCheesyStateModBuff(self, game, StateModBuffType.MAGIC_IMMUNE);
			return true;
		}
		return false;
	}

	static boolean removeUnitType(final CUnit self, final CSimulation game, final CUnitTypeJass whichUnitType) {
		switch (whichUnitType) {
		case HERO:
		case ATTACKS_FLYING:
		case ATTACKS_GROUND:
		case MELEE_ATTACKER:
		case RANGED_ATTACKER:
		case PLAGUED:
		case POISONED:
		case POLYMORPHED:
			// types which we are not allowing them to add and remove
			// I read online on a Hive thing that maybe users expect the API for these types
			// to be something that doesn't work, i.e. "IsUnitType(UNIT_TYPE_STUNNED)" would
			// return false on a stunned unit, but would return true if they use
			// "UnitAddType(UNIT_TYPE_STUNNED)"
			// then check for it. Seems extremely bogus but it's possible some custom
			// content might
			// depend on the pointless "feature" of adding and remove a setting that doesn't
			// work.
			// If you are here reading this because you're playing something that depends on
			// this
			// "feature" then this would be the place to add it
			return false;
		case SNARED:
			return removeCheesyStateModBuff(self, game, StateModBuffType.SNARED);
		case STUNNED:
			return false;
		case SLEEPING:
			return removeCheesyStateModBuff(self, game, StateModBuffType.SLEEPING);
		case DEAD:
			if (self.isDead()) {
				self.resurrect(game);
				return true;
			}
			return false;
		case STRUCTURE:
			if (self.isBuilding()) {
				// below is maybe not what wc3 actually does. the "Factory" ability
				// for pocket factory sets it to structure kind of like this,
				// but probably doesn't interact with its world collision (?)
				game.getWorldCollision().removeUnit(self);
				self.setStructure(false);
				game.getWorldCollision().addUnit(self);
				return true;
			}
			return false;
		case FLYING:
			return self.targetedAs.remove(CTargetType.AIR);
		case GROUND:
			return self.targetedAs.remove(CTargetType.GROUND);
		case GIANT:
			return self.classifications.remove(CUnitClassification.GIANT);
		case SUMMONED:
			return self.classifications.remove(CUnitClassification.SUMMONED);
		case UNDEAD:
			return self.classifications.remove(CUnitClassification.UNDEAD);
		case MECHANICAL:
			return self.classifications.remove(CUnitClassification.MECHANICAL);
		case PEON:
			return self.classifications.remove(CUnitClassification.PEON);
		case SAPPER:
			return self.classifications.remove(CUnitClassification.SAPPER);
		case TOWNHALL:
			return self.classifications.remove(CUnitClassification.TOWNHALL);
		case ANCIENT:
			return self.classifications.remove(CUnitClassification.ANCIENT);
		case TAUREN:
			return self.classifications.remove(CUnitClassification.TAUREN);
		case RESISTANT:
			return removeCheesyStateModBuff(self, game, StateModBuffType.RESISTANT);
		case ETHEREAL:
			return removeCheesyStateModBuff(self, game, StateModBuffType.ETHEREAL);
		case MAGIC_IMMUNE:
			return removeCheesyStateModBuff(self, game, StateModBuffType.MAGIC_IMMUNE);
		}
		return false;
	}

	static CUnitAppliedUpgrade getAppliedUpgrade(final CUnit self, War3ID id) {
		for (CUnitAppliedUpgrade upgrade : self.appliedUpgrades) {
			if (upgrade.getType().getTypeId().equals(id)) {
				return upgrade;
			}
		}
		return null;
	}

	static void applyUpgrade(final CUnit self, CSimulation simulation, CUpgradeType upgradeType, int level) {
		CUnitAppliedUpgrade upgrade = getAppliedUpgrade(self, upgradeType.getTypeId());
		if (upgrade != null) {
			if (upgrade.getLevel() == level) {
				Log.warn("Unit already has upgrade? " + upgrade.getLevel() + " (target" + level + ")");
				return;
			}
			unapplyUpgrade(self, simulation, upgradeType, upgrade);
		}
		for (CUpgradeEffect upgradeEffect : upgradeType.getUpgradeEffects()) {
			upgradeEffect.apply(simulation, self, level);
		}
		self.appliedUpgrades.add(new CUnitAppliedUpgrade(upgradeType, level));
		self.notifyUpgradesChanged();
	}

	static void unapplyUpgrade(final CUnit self, CSimulation simulation, CUpgradeType upgradeType) {
		CUnitAppliedUpgrade upgrade = getAppliedUpgrade(self, upgradeType.getTypeId());
		unapplyUpgrade(self, simulation, upgradeType, upgrade);
	}

	static void unapplyUpgrade(final CUnit self, CSimulation simulation, CUpgradeType upgradeType, CUnitAppliedUpgrade upgrade) {
		if (upgrade != null) {
			for (CUpgradeEffect upgradeEffect : upgradeType.getUpgradeEffects()) {
				upgradeEffect.unapply(simulation, self, upgrade.getLevel());
			}
		}
		self.appliedUpgrades.remove(upgrade);
	}

}
