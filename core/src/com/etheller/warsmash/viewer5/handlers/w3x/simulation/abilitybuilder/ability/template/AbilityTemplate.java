package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;

/** An ability made from a template of a behavior configuration. */
public interface AbilityTemplate {
	/** Reads the level data from the given list from the next time its level is set. */
	void setLevelData(List<CAbilityTypeAbilityBuilderLevelData> levelData);
}
