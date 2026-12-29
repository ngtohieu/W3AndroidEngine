package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * The fog modifiers of all players at a fog update, whoever they belong to.
 * <p>
 * Measured on 1.29: of two a script made over the same ground the one made first decides (stopping and starting it
 * again changes nothing), so they are written newest first. Those the game makes itself only show ground and follow,
 * oldest first.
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
		for (int i = 0; i <= lastWithModifiers; i++) {
			next[i] = players.get(i).getFogModifiers(afterUnits).size() - 1;
		}
		while (true) {
			// Each player's own list is in order already.
			int newest = -1;
			int newestPlace = 0;
			for (int i = 0; i <= lastWithModifiers; i++) {
				final List<CFogModifier> modifiers = players.get(i).getFogModifiers(afterUnits);
				while ((next[i] >= 0) && !modifiers.get(next[i]).isScripted()) {
					next[i]--;
				}
				if (next[i] >= 0) {
					final int place = modifiers.get(next[i]).getPlace();
					if ((newest < 0) || (place > newestPlace)) {
						newest = i;
						newestPlace = place;
					}
				}
			}
			if (newest < 0) {
				break;
			}
			final CPlayer owner = players.get(newest);
			owner.updateFogModifier(game, owner.getFogModifiers(afterUnits).get(next[newest]--), afterUnits);
		}
		Arrays.fill(next, 0);
		while (true) {
			int first = -1;
			int firstPlace = 0;
			for (int i = 0; i <= lastWithModifiers; i++) {
				final List<CFogModifier> modifiers = players.get(i).getFogModifiers(afterUnits);
				while ((next[i] < modifiers.size()) && modifiers.get(next[i]).isScripted()) {
					next[i]++;
				}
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
