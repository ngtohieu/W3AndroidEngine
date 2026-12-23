package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl;

import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeInventoryLevelData;

public class CAbilityTypeDefinitionInventory extends AbstractCAbilityTypeDefinition<CAbilityTypeInventoryLevelData>
		implements CAbilityTypeDefinition {
	/** Every slot is made with the unit; far more than the six that are shown. */
	private static final int MOST_SLOTS = 256;

	@Override
	protected CAbilityTypeInventoryLevelData createLevelData(final GameObject abilityEditorData, final int level) {
		final int itemCapacity = Math.max(0,
				Math.min(MOST_SLOTS, abilityEditorData.getFieldAsInteger(DATA_A + level, 0)));
		final boolean dropItemsOnDeath = abilityEditorData.getFieldAsBoolean(DATA_B + level, 0);
		final boolean canUseItems = abilityEditorData.getFieldAsBoolean(DATA_C + level, 0);
		final boolean canGetItems = abilityEditorData.getFieldAsBoolean(DATA_D + level, 0);
		final boolean canDropItems = abilityEditorData.getFieldAsBoolean(DATA_E + level, 0);
		List<CUnitTypeRequirement> requirements = null;
		if (abilityEditorData.readSLKTagInt(CHECK_DEPENDENCIES) > 0) {
			requirements = CUnitData.parseRequirements(abilityEditorData.getFieldAsList(REQUIREMENTS),
					abilityEditorData.getFieldAsList(REQUIREMENT_LEVELS));
		}
		return new CAbilityTypeInventoryLevelData(getTargetsAllowed(abilityEditorData, level), canDropItems,
				canGetItems, canUseItems, dropItemsOnDeath, itemCapacity, requirements);
	}

	@Override
	protected CAbilityType<?> innerCreateAbilityType(final War3ID alias, final GameObject abilityEditorData,
			final List<CAbilityTypeInventoryLevelData> levelData) {
		return new CAbilityTypeInventory(alias, abilityEditorData.getFieldAsWar3ID(CODE, -1), levelData);
	}

}
