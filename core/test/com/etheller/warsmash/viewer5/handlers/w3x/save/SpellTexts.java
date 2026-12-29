package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.util.ArrayList;
import java.util.List;

/** The made-up data of {@link BehaviorSpells} for tests of other packages. */
public final class SpellTexts {
	private final BehaviorSpells spells;

	public SpellTexts(final List<String> abilities) {
		this.spells = new BehaviorSpells(abilities.toArray(new String[0])).lasting(8);
	}

	/** Every ability of the behavior files a player orders, except those two units need together. */
	public static List<String> ordered() {
		final List<String> ordered = new ArrayList<>(BehaviorSpells.active());
		ordered.removeAll(BehaviorSpells.PARTNERS.keySet());
		return ordered;
	}

	public String units() {
		return this.spells.units();
	}

	public String abilities() {
		return this.spells.abilities();
	}

	/** The type of the units that have the ability. */
	public static String caster(final String ability) {
		return BehaviorSpells.caster(ability);
	}

	/** Whether it is ordered at a unit, at a point, or at nothing. */
	public static String kind(final String ability) {
		return BehaviorSpells.KINDS.get(ability);
	}
}
