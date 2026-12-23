package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameExit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** What the computers of a game started without a lobby are called, and how strong they are. */
class ComputerNamesTest {
	private static final int SLOTS = 28;

	private static War3MapConfig map(final CMapControl second, final String... names) {
		final War3MapConfig config = new War3MapConfig(SLOTS);
		config.getPlayer(0).setController(CMapControl.USER);
		for (int i = 0; i < names.length; i++) {
			config.getPlayer(i).setName(names[i]);
			if (i > 0) {
				config.getPlayer(i).setController(second);
			}
		}
		return config;
	}

	private static int seat(final War3MapConfig config, final String computerSlots) {
		return MenuMapStart.seatPlayers(config, computerSlots, false, key -> "<" + key + ">");
	}

	private static String names(final War3MapConfig config, final int count) {
		final List<String> names = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			names.add(config.getPlayer(i).getName());
		}
		return names.toString();
	}

	@Test
	void aComputerInAUserSlotHasTheLobbysLabelAndOneOfTheMapItsOwnName() {
		final War3MapConfig config = map(CMapControl.COMPUTER, "Player 1", "Player 2", "");
		assertEquals(0, seat(config, null));
		assertEquals("[Player 1, Player 2, , Player 4]", names(config, 4));
		final War3MapConfig users = map(CMapControl.USER, "Player 1", "Player 2", "");
		assertEquals(0, seat(users, "1,2::INSANE"));
		assertEquals("[Player 1, <COMPUTER_NORMAL>, <COMPUTER_INSANE>, Player 4]", names(users, 4));
	}

	@Test
	void theEditorsNameInAnotherLanguageIsNoNameOfTheMap() {
		final War3MapConfig config = map(CMapControl.USER, "Spieler 1", "Spieler 2", "\u0418\u0433\u0440\u043e\u043a 3",
				"\u73a9\u5bb64");
		seat(config, "1,2,3");
		assertEquals("[Spieler 1, <COMPUTER_NORMAL>, <COMPUTER_NORMAL>, <COMPUTER_NORMAL>]", names(config, 4));
	}

	@Test
	void aNameOfTheMapsOwnStays() {
		final War3MapConfig config = map(CMapControl.COMPUTER, "Hero", "The Hollow Clan", "Legion 3", "Player 7");
		seat(config, "1::INSANE");
		assertEquals("[Hero, The Hollow Clan, Legion 3, Player 7]", names(config, 4));
		assertEquals(AIDifficulty.INSANE, config.getPlayer(1).getAIDifficulty());
	}

	/** A level the script changes to is started without a list; one chosen on the command line has slots and races. */
	@Test
	void theNextLevelLeavesTheComputersOfItsOwnMapTheirNames() {
		final CGameExit exit = new CGameExit();
		exit.setNextLevel("next.w3x", null);
		final War3MapConfig config = map(CMapControl.COMPUTER, "Player 1", "Player 2", "Warden");
		seat(config, exit.getNextComputerSlots());
		assertEquals("[Player 1, Player 2, Warden]", names(config, 3));
	}

	@Test
	void restartKeepsWhoIsAComputerAndHowStrong() {
		final CPlayer[] players = new CPlayer[SLOTS];
		final War3MapConfig before = new War3MapConfig(SLOTS);
		for (int i = 0; i < players.length; i++) {
			players[i] = new CPlayer(null, new float[2], before.getPlayer(i), null);
			players[i].setSlotState(CPlayerSlotState.EMPTY);
		}
		final AIDifficulty[] chosen = { null, AIDifficulty.NEWBIE, AIDifficulty.INSANE, AIDifficulty.NORMAL, null };
		for (int i = 0; i < chosen.length; i++) {
			players[i].setController(i == 0 ? CMapControl.USER : CMapControl.COMPUTER);
			players[i].setSlotState(CPlayerSlotState.PLAYING);
			players[i].setAIDifficulty(chosen[i]);
		}
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "players", List.of(players));
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simulation", simulation);
		TestObjects.set(viewer, "gameExit", new CGameExit());
		TestObjects.set(viewer, "gameData",
				new GameDataConstants(1, null, SLOTS, null, false, true, false, 0, false, false));
		viewer.setRestartAsNextLevel();

		// a melee map, whose slots are all for users
		final War3MapConfig again = map(CMapControl.USER, "Player 1", "Player 2", "Player 3", "Player 4", "Player 5",
				"Player 6");
		assertEquals(0, seat(again, viewer.getGameExit().getNextComputerSlots()));
		assertEquals("[Player 1, <COMPUTER_NEWBIE>, <COMPUTER_INSANE>, <COMPUTER_NORMAL>, <COMPUTER_NORMAL>, Player 6]",
				names(again, 6));
		assertEquals(AIDifficulty.NEWBIE, again.getPlayer(1).getAIDifficulty());
		assertEquals(AIDifficulty.INSANE, again.getPlayer(2).getAIDifficulty());
		assertEquals(AIDifficulty.NORMAL, again.getPlayer(3).getAIDifficulty());
		assertNull(again.getPlayer(5).getAIDifficulty());
	}
}
