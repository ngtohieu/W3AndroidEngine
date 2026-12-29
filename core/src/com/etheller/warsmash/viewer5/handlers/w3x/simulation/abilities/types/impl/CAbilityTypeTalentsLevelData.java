package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl;

import java.util.EnumSet;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityTypeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

public class CAbilityTypeTalentsLevelData extends CAbilityTypeLevelData {
	private final List<List<War3ID>> tiers;

	public CAbilityTypeTalentsLevelData(final EnumSet<CTargetType> targetsAllowed, final List<List<War3ID>> tiers) {
		super(targetsAllowed);
		this.tiers = tiers;
	}

	public List<List<War3ID>> getTiers() {
		return this.tiers;
	}
}
