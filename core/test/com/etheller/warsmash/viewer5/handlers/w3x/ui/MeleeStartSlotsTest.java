package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapPlacement;

/** A melee map lists its players with their own numbers, which need not start at 0 or follow each other. */
class MeleeStartSlotsTest {
	@Test
	void theStartLocationsAreShuffledAmongTheListedPlayersOnly() {
		final War3MapConfig config = new War3MapConfig(28);
		config.setPlacement(CMapPlacement.RANDOM);
		final int[] slots = { 1, 2, 5, 6 };
		for (int i = 0; i < slots.length; i++) {
			config.getPlayer(slots[i]).setStartLocationIndex(i);
		}
		for (int seed = 0; seed < 20; seed++) {
			MenuMapStart.shuffleStartLocations(config, slots, new Random(seed));
			final TreeSet<Integer> taken = new TreeSet<>();
			for (final int slot : slots) {
				taken.add(config.getPlayer(slot).getStartLocationIndex());
			}
			assertEquals("[0, 1, 2, 3]", taken.toString());
			assertEquals(0, config.getPlayer(0).getStartLocationIndex());
			assertEquals(0, config.getPlayer(3).getStartLocationIndex());
		}
	}

	@Test
	void teamsTogetherKeepsEveryListedPlayerOnALocation() {
		final War3MapConfig config = new War3MapConfig(28);
		config.setPlacement(CMapPlacement.TEAMS_TOGETHER);
		final int[] slots = { 2, 3, 7, 9 };
		for (int i = 0; i < slots.length; i++) {
			config.getPlayer(slots[i]).setStartLocationIndex(i);
			config.getPlayer(slots[i]).setTeam(i % 2);
			config.getStartLoc(i).setX(i * 100);
		}
		MenuMapStart.shuffleStartLocations(config, slots, new Random(3));
		final TreeSet<Integer> taken = new TreeSet<>();
		for (final int slot : slots) {
			taken.add(config.getPlayer(slot).getStartLocationIndex());
		}
		assertEquals("[0, 1, 2, 3]", taken.toString());
	}

	@Test
	void aLocationTheMapDoesNotHaveIsPassedOverWithTeamsTogether() {
		for (final int odd : new int[] { -1, 28, Integer.MAX_VALUE }) {
			for (int seed = 0; seed < 20; seed++) {
				final War3MapConfig config = new War3MapConfig(28);
				config.setPlacement(CMapPlacement.TEAMS_TOGETHER);
				final int[] slots = { 0, 1, 2 };
				for (int i = 0; i < slots.length; i++) {
					config.getPlayer(i).setStartLocationIndex(i == 1 ? odd : i);
					config.getStartLoc(i).setX(i * 100);
				}
				MenuMapStart.shuffleStartLocations(config, slots, new Random(seed));
				final TreeSet<Integer> taken = new TreeSet<>();
				for (final int slot : slots) {
					taken.add(config.getPlayer(slot).getStartLocationIndex());
				}
				assertEquals(new TreeSet<>(java.util.Arrays.asList(0, 2, odd)), taken);
			}
		}
	}
}
