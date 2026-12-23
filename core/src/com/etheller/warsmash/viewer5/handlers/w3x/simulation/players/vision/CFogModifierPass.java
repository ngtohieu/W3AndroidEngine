package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * The fog modifiers of all players at a fog update, in the order they were made whoever they belong to: a later one
 * writes over an earlier one, also with what it shows to the allies of its owner.
 */
public final class CFogModifierPass {
	private CFogModifierPass() {
	}

	public static void run(final CSimulation game, final List<CPlayer> players, final boolean afterUnits) {
		int lastWithModifiers = -1;
		for (int i = 0, n = players.size(); i < n; i++) {
			if (!players.get(i).getFogModifiers(afterUnits).isEmpty()) {
				lastWithModifiers = i;
			}
		}
		if (lastWithModifiers < 0) {
			return;
		}
		final int[] next = new int[lastWithModifiers + 1];
		while (true) {
			// Each player's own list is in order already.
			int first = -1;
			int firstPlace = 0;
			for (int i = 0; i <= lastWithModifiers; i++) {
				final List<CFogModifier> modifiers = players.get(i).getFogModifiers(afterUnits);
				if (next[i] < modifiers.size()) {
					final int place = modifiers.get(next[i]).getPlace();
					if ((first < 0) || (place < firstPlace)) {
						first = i;
						firstPlace = place;
					}
				}
			}
			if (first < 0) {
				return;
			}
			final CPlayer owner = players.get(first);
			final List<CFogModifier> modifiers = owner.getFogModifiers(afterUnits);
			final int count = modifiers.size();
			owner.updateFogModifier(game, modifiers.get(next[first]), afterUnits);
			// One whose time is over takes itself off the list.
			next[first] += 1 - (count - modifiers.size());
		}
	}
}
