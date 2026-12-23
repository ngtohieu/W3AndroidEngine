package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.LevelFieldNames;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityTypeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

public abstract class AbstractCAbilityTypeDefinition<TYPE_LEVEL_DATA extends CAbilityTypeLevelData>
		implements CAbilityTypeDefinition, AbilityFields {

	@Override
	public CAbilityType<?> createAbilityType(final War3ID alias, final GameObject abilityEditorData) {
		// one whose data say that it has no levels works with the fields of the first one, as the other spells do
		final int levels = Math.max(1, LevelFieldNames.abilityLevels(abilityEditorData));
		final List<TYPE_LEVEL_DATA> levelData = new ArrayList<>();
		for (int level = 1; level <= levels; level++) {
			levelData.add(createLevelData(abilityEditorData, level));
		}
		final CAbilityType<?> abilityType = innerCreateAbilityType(alias, abilityEditorData, levelData);
		attachLevelDataSource(abilityType, abilityEditorData);
		return abilityType;
	}

	@SuppressWarnings("unchecked")
	protected final void attachLevelDataSource(final CAbilityType<?> abilityType, final GameObject abilityEditorData) {
		((CAbilityType<TYPE_LEVEL_DATA>) abilityType).setLevelDataSource(abilityEditorData, this::createLevelData);
	}

	protected abstract TYPE_LEVEL_DATA createLevelData(GameObject abilityEditorData, int level);

	protected abstract CAbilityType<?> innerCreateAbilityType(War3ID alias, GameObject abilityEditorData,
			List<TYPE_LEVEL_DATA> levelData);

	public static final War3ID getBuffId(final GameObject abilityEditorData, final int level) {
		return getBuffId(BUFF, abilityEditorData, level, 0);
	}

	public static final War3ID getBuffId(final GameObject abilityEditorData, final int level, final int buffIndex) {
		return getBuffId(BUFF, abilityEditorData, level, buffIndex);
	}

	public static final War3ID getEffectId(final GameObject abilityEditorData, final int level) {
		return getBuffId(EFFECT, abilityEditorData, level, 0);
	}

	public static final String getLightningName(final GameObject abilityEditorData, final int level) {
		return getLightningName(abilityEditorData, level, 0);
	}

	public static final String getLightningName(final GameObject abilityEditorData, final int level, final int index) {
		final String lightning = abilityEditorData.getFieldAsString(LIGHTNING, index);
		// Most abilities leave this field blank: no lightning.
		return (lightning == null) ? "" : lightning.trim();
	}

	private static final War3ID getBuffId(final String metaKey, final GameObject abilityEditorData, final int level,
			final int buffIndex) {
		final String buffIdString = abilityEditorData
				.getFieldAsString(metaKey + (level == -1 ? "" : Integer.toString(level)), buffIndex);
		// Most abilities leave this field blank: no buff.
		if ((buffIdString == null) || (buffIdString.length() < 3)) {
			return War3ID.NONE;
		}
		return War3ID.fromFieldValue(buffIdString);
	}

	public static EnumSet<CTargetType> getTargetsAllowed(final GameObject abilityEditorData, final int level) {
		return CTargetType.parseTargetTypeSet(abilityEditorData.getFieldAsList(TARGETS_ALLOWED + level));
	}
}
