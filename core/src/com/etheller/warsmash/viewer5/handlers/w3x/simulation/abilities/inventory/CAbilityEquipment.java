package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;

/** Opens the equipment places of its owner's inventory to orders: Data A places, for a hero of level Data F. */
public class CAbilityEquipment extends CAbilityPassiveSpellBase {
	private int places;
	private int heroLevel;

	public CAbilityEquipment(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	/** Also one that is switched off just now, as by a hex. */
	public static CAbilityEquipment of(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CAbilityEquipment) {
				return (CAbilityEquipment) ability;
			}
		}
		return null;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.places = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		this.heroLevel = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_F + level, 0);
	}

	public int getPlaces() {
		return this.places;
	}

	/** The hero level that opens the places, or 0 when the unit's are open. */
	public int getLockedUntilLevel(final CUnit unit) {
		final CAbilityHero hero = unit.getHeroData();
		return (hero == null ? 0 : hero.getHeroLevel()) >= this.heroLevel ? 0 : this.heroLevel;
	}

	public boolean isOpen(final CUnit unit, final int place) {
		return (place >= 0) && (place < this.places) && (getLockedUntilLevel(unit) == 0);
	}

	/** Not when it is only switched off. */
	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		final CAbilityInventory inventory = unit.getInventoryData();
		if ((inventory != null) && (of(unit) == null)) {
			inventory.closeEquipment(game, unit);
		}
	}
}
