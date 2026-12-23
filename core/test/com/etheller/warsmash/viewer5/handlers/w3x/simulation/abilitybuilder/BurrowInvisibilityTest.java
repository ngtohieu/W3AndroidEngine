package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A unit under the ground is hidden from the end of the way down to the start of the way up, so its rise is seen. */
class BurrowInvisibilityTest {
	/** What runs when the unit is told to come up. */
	private static final String RISE_BEGINS = "onUnTransformExtra";
	/** What runs when it has come up. */
	private static final String RISE_ENDS = "onUnTransform";

	private final Map<String, Object> localStore = new HashMap<>();
	private final CUnit unit = new CUnit(1, 0, 0, 0, 100f, null, 0f, 0f, 100, 0f, 0, 0, 0, 0, type());

	private static CUnitType type() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		return type;
	}

	@BeforeEach
	void aUnitNobodyWatches() {
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
	}

	private static AbilityBuilderParser ability(final String id) throws IOException {
		try (Reader reader = Files.newBufferedReader(
				new File("assets/abilityBehaviors/Transformations.json").toPath(), StandardCharsets.UTF_8)) {
			for (final AbilityBuilderParser ability : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				for (final AbilityBuilderDupe dupe : ability.getIds()) {
					if (dupe.getId().equals(id)) {
						if (ability.getParentId() != null) {
							ability.updateFromParent(ability(ability.getParentId()));
						}
						return ability;
					}
				}
			}
		}
		throw new IOException("no " + id);
	}

	private void run(final AbilityBuilderParser ability, final String name) {
		final List<ABAction> actions = ability.getReuseActions().get(name);
		if (actions != null) {
			for (final ABAction action : actions) {
				action.runAction(null, this.unit, this.localStore, 0);
			}
		}
	}

	private boolean isHidden() {
		for (final Object buff : (List<?>) TestObjects.get(this.unit, "stateModBuffs")) {
			if (((StateModBuff) buff).getBuffType() == StateModBuffType.INVISIBLE) {
				return true;
			}
		}
		return false;
	}

	private void goesDown(final AbilityBuilderParser ability) {
		run(ability, "setup");
		assertFalse(isHidden());
		run(ability, "onTransform");
		assertTrue(isHidden());
	}

	@Test
	void aBurrowedUnitIsSeenAsSoonAsItComesUp() throws IOException {
		final AbilityBuilderParser burrow = ability("Abur");
		goesDown(burrow);
		run(burrow, RISE_BEGINS);
		assertFalse(isHidden());
		run(burrow, RISE_ENDS);
		assertFalse(isHidden());
	}

	@Test
	void aSubmergedUnitIsSeenAsSoonAsItComesUp() throws IOException {
		final AbilityBuilderParser submerge = ability("ANsu");
		goesDown(submerge);
		run(submerge, RISE_BEGINS);
		assertFalse(isHidden());
	}

	@Test
	void aUnitThatComesUpAtOnceIsNotLeftHidden() throws IOException {
		for (final String id : new String[] { "Abur", "ANsu" }) {
			final AbilityBuilderParser ability = ability(id);
			goesDown(ability);
			run(ability, RISE_ENDS);
			assertFalse(isHidden(), id);
		}
	}

	@Test
	void anEtherealUnitStaysSoUntilItIsBack() throws IOException {
		final AbilityBuilderParser ethereal = ability("Aetf");
		assertNotNull(ethereal.getReuseActions().get(RISE_ENDS));
		assertFalse(ethereal.getReuseActions().containsKey(RISE_BEGINS));
	}
}
