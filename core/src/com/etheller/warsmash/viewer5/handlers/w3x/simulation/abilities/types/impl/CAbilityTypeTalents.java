package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;

public class CAbilityTypeTalents extends CAbilityType<CAbilityTypeTalentsLevelData> {
	private final List<List<War3ID>> tiers = new ArrayList<>();

	public CAbilityTypeTalents(final War3ID alias, final War3ID code,
			final List<CAbilityTypeTalentsLevelData> levelData) {
		super(alias, code, levelData);
		for (final CAbilityTypeTalentsLevelData level : levelData) {
			this.tiers.addAll(level.getTiers());
		}
	}

	/** The abilities each tier offers, the tiers in the order they open. */
	public List<List<War3ID>> getTiers() {
		return this.tiers;
	}

	@Override
	public CAbility createAbility(final int handleId) {
		return new CAbilityTalents(handleId, getCode(), getAlias(), this);
	}

	@Override
	public void setLevel(final CSimulation game, final CUnit unit, final CLevelingAbility existingAbility,
			final int level) {
		existingAbility.setLevel(game, unit, level);
	}
}
