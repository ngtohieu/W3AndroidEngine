package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.AbilityTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;

/** What a script set on one ability (the ability field natives), brought into what the ability works with. */
public final class ScriptFieldValues {
	private ScriptFieldValues() {
	}

	/** Gives the ability what a script set on the one of the same kind in the list, if it set anything. */
	public static void takeOver(final CSimulation simulation, final CAbility ability, final List<CAbility> from) {
		if ((from == null) || !(ability instanceof AbstractCAbility)) {
			return;
		}
		for (final CAbility earlier : from) {
			if (isSet(earlier) && earlier.getAlias().equals(ability.getAlias())
					&& (earlier.getClass() == ability.getClass())) {
				((AbstractCAbility) ability).copyScriptValues((AbstractCAbility) earlier);
				refill(simulation, (AbstractCAbility) ability);
				return;
			}
		}
	}

	/** Whether a script set a value on any of the abilities. */
	public static boolean isAnySet(final List<CAbility> abilities) {
		for (final CAbility ability : abilities) {
			if (isSet(ability)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isSet(final CAbility ability) {
		return (ability instanceof AbstractCAbility) && ((AbstractCAbility) ability).hasScriptValues();
	}

	/**
	 * Spell abilities take their numbers from the data when they are filled, so a set fills the ability again; one
	 * built on level data of its type gets its level applied again, which reads the script's values.
	 */
	public static void refill(final CSimulation simulation, final AbstractCAbility ability) {
		if (ability instanceof AbilityBuilderAbility) {
			refillBuilder(simulation, ability);
		}
		else if (ability instanceof CAbilitySpell) {
			// The simulation's row, not the map's: the constants may give the ability another one's requirements.
			final GameObject data = simulation.getAbilityData()
					.getEditorData(ability.getAlias().asStringValue());
			if (data != null) {
				((CAbilitySpell) ability).populate(data, Math.max(1, ((CAbilitySpell) ability).getLevel()));
			}
		}
		else if (ability instanceof CLevelingAbility) {
			final CAbilityType<?> type = simulation.getAbilityData().getAbilityType(ability.getAlias());
			final int level = ((CLevelingAbility) ability).getLevel();
			final CUnit owner = (type != null) && type.appliesScriptFields() && (level >= 1) ? owner(simulation, ability)
					: null;
			// A template takes its numbers in its level, so it needs them also while its item lies on the ground.
			if ((type != null) && ((owner != null) || ((ability instanceof AbilityTemplate) && (level >= 1)))) {
				type.setLevel(simulation, owner, (CLevelingAbility) ability, level);
			}
		}
	}

	/**
	 * An ability built from a behavior configuration reads its numbers (cost, cooldown, range, area, durations, data)
	 * from a list of level data it holds, so a set gives it a copy built from the script's values and fills its
	 * numbers again. It is not set to its level again: that would run what the configuration does on a level change.
	 */
	private static void refillBuilder(final CSimulation simulation, final AbstractCAbility ability) {
		final CAbilityType<?> type = simulation.getAbilityData().getAbilityType(ability.getAlias());
		if (!(type instanceof CAbilityTypeAbilityBuilder)) {
			return;
		}
		final AbilityBuilderAbility builder = (AbilityBuilderAbility) ability;
		builder.setLevelData(((CAbilityTypeAbilityBuilder) type).levelDataFor(ability));
		final CUnit owner = owner(simulation, ability);
		if (owner != null) {
			builder.refreshSpellFields(simulation, owner);
		}
	}

	/** The unit the ability is on, or null for an ability nobody has (an item's ability while it lies on the ground). */
	private static CUnit owner(final CSimulation simulation, final AbstractCAbility ability) {
		final CItem item = ability.getItem();
		if ((item != null) && (item.getContainedUnit() != null)) {
			return item.getContainedUnit();
		}
		for (final CUnit unit : simulation.viewUnitsIncludingNew()) {
			if (unit.getAbilities().contains(ability)) {
				return unit;
			}
		}
		return null;
	}
}
