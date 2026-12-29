package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;

/** Measured on 1.29: wards, traps and land mines are not set down where the ground itself cannot be walked on. */
class WardPointGroundTest {
	@Test
	void unwalkableGroundIsRefused() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = 8;
		wpm.getSize()[1] = 8;
		final short[] cells = new short[64];
		cells[0] = (short) PathingGrid.PathingFlags.UNWALKABLE;
		wpm.setPathing(cells);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(game, "playableMapArea", new Rectangle(0, 0, 256, 256));

		final List<String> checked = new ArrayList<>();
		try (Reader reader = Files.newBufferedReader(new File("assets/abilityBehaviors/Summons.json").toPath(),
				StandardCharsets.UTF_8)) {
			for (final AbilityBuilderParser ability : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				final String id = ability.getIds().get(0).getId();
				if (List.of("Ahwd", "Aeye", "AOwd", "Asta", "AIpm").contains(id)) {
					assertEquals(false, holds(game, ability, new AbilityPointTarget(16, 16)), id);
					assertEquals(true, holds(game, ability, new AbilityPointTarget(200, 200)), id);
					checked.add(id);
				}
			}
		}
		assertEquals(5, checked.size(), checked.toString());
	}

	private static boolean holds(final CSimulation game, final AbilityBuilderParser ability,
			final AbilityPointTarget target) {
		final Map<String, Object> store = new HashMap<>();
		store.put(ABLocalStoreKeys.ABILITYTARGETEDLOCATION + -1, target);
		boolean all = ability.getExtraTargetConditions() != null;
		if (all) {
			for (final ABCondition condition : ability.getExtraTargetConditions()) {
				all &= condition.callback(game, null, store, -1);
			}
		}
		return all;
	}
}
