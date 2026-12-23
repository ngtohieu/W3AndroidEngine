package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;

public class CAbilityTypeAbilityBuilder extends CAbilityType<CAbilityTypeAbilityBuilderLevelData>  {

	private AbilityBuilderConfiguration parser;
	private GameObject abilityEditorData;
	
	public CAbilityTypeAbilityBuilder(War3ID alias, War3ID code, GameObject abilityEditorData, List<CAbilityTypeAbilityBuilderLevelData> levelData, AbilityBuilderConfiguration parser) {
		super(alias, code, levelData);
		this.parser = parser;
		this.abilityEditorData = abilityEditorData;
	}

	@Override
	public CAbility createAbility(int handleId) {
		Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, this.abilityEditorData);
		localStore.put(ABLocalStoreKeys.LEVELDATA, getLevelData());
		localStore.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		localStore.put(ABLocalStoreKeys.ALIAS, getAlias());
		localStore.put(ABLocalStoreKeys.CODE, getCode());
		
		switch (parser.getType()) {
		case PASSIVE:
			return new CAbilityAbilityBuilderPassive(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case HIDDEN:
			return new CAbilityAbilityBuilderNoIcon(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case NORMAL_FLEXTARGET:
			return new CAbilityAbilityBuilderActiveFlexTarget(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case NORMAL_PAIRING:
			return new CAbilityAbilityBuilderActivePairing(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case NORMAL_AUTOTARGET:
			return new CAbilityAbilityBuilderActiveAutoTarget(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case NORMAL_NOTARGET:
			return new CAbilityAbilityBuilderActiveNoTarget(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case NORMAL_POINTTARGET:
			return new CAbilityAbilityBuilderActivePointTarget(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		case NORMAL_UNITTARGET:
		default:
			return new CAbilityAbilityBuilderActiveUnitTarget(handleId, getCode(), getAlias(), getLevelData(), parser, localStore);
		}
	}

	/** The level data an ability reads: its own copy built from the values a script set on it, else the shared one. */
	public List<CAbilityTypeAbilityBuilderLevelData> levelDataFor(final CAbility ability) {
		final List<CAbilityTypeAbilityBuilderLevelData> own = getScriptLevelData(ability);
		return own != null ? own : getLevelData();
	}

	/**
	 * Gives a loaded ability the ids of this type in place of its copies of them, and notes which stood for which. The
	 * ids of an ability with values a script set are its own.
	 */
	public void replaceCopiedIds(final AbilityBuilderAbility ability, final Map<War3ID, War3ID> originals) {
		ability.getLocalStore().computeIfPresent(ABLocalStoreKeys.ALIAS, (key, id) -> original(id, getAlias(), originals));
		ability.getLocalStore().computeIfPresent(ABLocalStoreKeys.CODE, (key, id) -> original(id, getCode(), originals));
		if (getScriptLevelData(ability) != null) {
			return;
		}
		final List<CAbilityTypeAbilityBuilderLevelData> copies = ability.getLevelData();
		for (int i = 0; i < Math.min(copies.size(), getLevelCount()); i++) {
			final List<War3ID> ids = getLevelData(i).getBuffs();
			final List<War3ID> copiedIds = copies.get(i).getBuffs();
			if ((copiedIds != ids) && (ids != null) && ids.equals(copiedIds)) {
				for (int j = 0; j < ids.size(); j++) {
					originals.put(copiedIds.get(j), ids.get(j));
				}
				copies.get(i).setBuffs(ids);
			}
		}
	}

	private static War3ID original(final Object copy, final War3ID id, final Map<War3ID, War3ID> originals) {
		if (!id.equals(copy)) {
			return (War3ID) copy;
		}
		originals.put((War3ID) copy, id);
		return id;
	}

	public void setLevel(CSimulation game, CUnit unit, CAbilitySpell existingAbility, int level) {
		existingAbility.setLevel(game, unit, level);
		existingAbility.populate(abilityEditorData, level);
	}

	@Override
	public void setLevel(CSimulation game, CUnit unit, CLevelingAbility existingAbility, int level) {
		existingAbility.setLevel(game, unit, level);
	}

}
