package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.Profiles;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;

/** The match log keeps the race chosen in the lobby of a LAN game, which the series of the Random race counts. */
class LanChosenRaceTest {
	@TempDir
	Path temp;

	private static CRaceManager races() {
		final CRaceManager races = new CRaceManager();
		races.addRace("Human", 1, 1);
		races.addRace("Orc", 2, 2);
		races.build();
		return races;
	}

	private GameResult logged(final String kind, final boolean random) {
		final CRaceManager races = races();
		final War3MapConfig config = new War3MapConfig(2);
		config.getPlayer(0).setRacePref(random ? races.getRandomRacePreference()
				: races.getRacePreferenceForRace(races.getRace(2)));
		final GameResult ended = new GameResult();
		ended.profile = "P";
		ended.result = "victory";
		ended.source = GameResult.KIND_LAN.equals(kind) ? LaunchRequest.SOURCE_LAN : LaunchRequest.SOURCE_CUSTOM;
		ended.kind = kind;
		ended.race = 2;
		WarsmashGdxMapScreen.tellChosenRace(ended, config.getPlayer(0), races);
		return ended;
	}

	@Test
	void aLanGameOfTheRandomRaceIsLoggedAsOne() {
		final Profiles profiles = new Profiles(null, null, this.temp.toFile());
		// The launcher's own lobby, in which another race was chosen last, is not that of the LAN game.
		profiles.recordGame(logged(GameResult.KIND_LAN, true), 1, null);
		assertEquals(0, profiles.matches("P").get(0).chosenRace);
		assertEquals(2, profiles.matches("P").get(0).race);
	}

	@Test
	void aLanGameOfAChosenRaceIsLoggedWithIt() {
		final Profiles profiles = new Profiles(null, null, this.temp.toFile());
		profiles.recordGame(logged(GameResult.KIND_LAN, false), 0, null);
		assertEquals(2, profiles.matches("P").get(0).chosenRace);
	}

	@Test
	void theLauncherTellsTheRaceOfItsOwnLobby() {
		assertEquals(-1, logged(GameResult.KIND_MELEE, true).chosenRace);
	}
}
