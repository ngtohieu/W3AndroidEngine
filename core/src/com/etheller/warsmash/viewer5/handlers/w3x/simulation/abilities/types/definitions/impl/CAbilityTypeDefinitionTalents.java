package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeTalentsLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Talents: the abilities offered stand in the data fields. A field with a list of them is a tier; fields that name one
 * ability each are the entries of one tier, the next level's fields are the next tier.
 */
public class CAbilityTypeDefinitionTalents extends AbstractCAbilityTypeDefinition<CAbilityTypeTalentsLevelData>
		implements CAbilityTypeDefinition {
	@Override
	protected CAbilityTypeTalentsLevelData createLevelData(final GameObject abilityEditorData, final int level) {
		final List<List<War3ID>> tiers = new ArrayList<>();
		final List<War3ID> oneTier = new ArrayList<>();
		boolean lists = false;
		for (char letter = 'A'; letter <= 'T'; letter++) {
			final List<War3ID> ids = abilitiesIn(abilityEditorData, "Data" + letter + level);
			if (!ids.isEmpty()) {
				tiers.add(ids);
				oneTier.addAll(ids);
				lists |= ids.size() > 1;
			}
		}
		if (!lists && !oneTier.isEmpty()) {
			tiers.clear();
			tiers.add(oneTier);
		}
		return new CAbilityTypeTalentsLevelData(getTargetsAllowed(abilityEditorData, level), tiers);
	}

	/** The ids in the field, which begin with a letter as no number does. */
	private static List<War3ID> abilitiesIn(final GameObject abilityEditorData, final String field) {
		final List<War3ID> ids = new ArrayList<>();
		final String text = abilityEditorData.getField(field);
		if (text != null) {
			for (final String part : text.split(",")) {
				final String id = part.trim();
				if ((id.length() == 4) && Character.isLetter(id.charAt(0))
						&& (ids.size() < OrderIds.TALENT_ENTRIES)) {
					ids.add(War3ID.fromString(id));
				}
			}
		}
		return ids;
	}

	@Override
	protected CAbilityType<?> innerCreateAbilityType(final War3ID alias, final GameObject abilityEditorData,
			final List<CAbilityTypeTalentsLevelData> levelData) {
		return new CAbilityTypeTalents(alias, abilityEditorData.getFieldAsWar3ID(CODE, -1), levelData);
	}
}
