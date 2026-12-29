package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI;
import com.etheller.warsmash.launcher.lan.LanLaunch;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * A game the launcher starts in the engine without its menu: a campaign mission, a custom game, a saved game or a
 * replay, with the profile and the look of the loading screens. Android carries it in the extras of the engine's
 * activity, the desktop hands it to the engine in the same window.
 */
public final class LaunchRequest {
	public static final String CAMPAIGN_MAPS_REFORGED = "reforged";
	public static final String CAMPAIGN_MAPS_CLASSIC = "classic";
	public static final String SKIN_REFORGED = "reforged";

	public static final String SOURCE_CAMPAIGN = "campaign";
	public static final String SOURCE_CUSTOM = "custom";
	public static final String SOURCE_LOAD = "load";
	public static final String SOURCE_REPLAY = "replay";
	public static final String SOURCE_LAN = "lan";

	/** Campaign number as scripts count campaigns (the named entries of the campaign list); -1 for none. */
	public int campaign = -1;
	public int mission = -1;
	/** easy, normal or hard. */
	public String difficulty;
	/**
	 * The campaign version played, its maps and its graphics: {@link #CAMPAIGN_MAPS_REFORGED} or classic (the
	 * default).
	 */
	public String campaignMaps;
	/**
	 * The custom campaign (.w3n) whose mission is played, its file; its files lie under the maps and its progress is
	 * kept apart. Null for none.
	 */
	public String customCampaign;
	/** A map of the custom game list, played with the slots and options. */
	public String customMap;
	public String slots;
	public String options;
	/** A saved game of the current profile, by its name without the extension. */
	public String saveFile;
	/** A replay of the Replay folder, by its full path. */
	public String replayFile;
	/** The replay is played although this engine would refuse it. */
	public boolean replayForced;
	/** The map the game starts on, whose loading screen the engine shows from its first frame on. */
	public String mapFile;
	/** The launcher's skin: {@link #SKIN_REFORGED} shows the Reforged loading screens of maps. */
	public String skin;
	/** The profile's Reforged portrait, from 1, which the Reforged loading screens show for the local player. */
	public int portrait;
	/**
	 * The launcher's edition, {@link LauncherKeys#EDITION_ROC} or {@link LauncherKeys#EDITION_TFT}, whose campaign list
	 * the campaign number belongs to; null for the engine's own game version.
	 */
	public String edition;
	/** The player profile the game is played with, by its name. */
	public String profile;
	/** A LAN game: the lobby's game of the process's LAN session, whose map is {@link #mapFile}. */
	public boolean lan;
	/** The session a LAN game belongs to; the launcher's, never carried to another process. */
	public Object lanSession;
	/** The map has just been checked for the engine, so the launcher does not check it a second time. */
	public boolean mapChecked;
	/** The file the game was chosen by in a list: the save, the replay, the campaign or the map; null for none. */
	File chosen;
	/** That file as the list knew it (see {@link GameCatalog#stampOf(File)}); null when the list does not say. */
	String chosenStamp;

	/**
	 * The version of the campaign maps that is played: the profile's choice, but without the Reforged maps in the
	 * game data (where the choice is not offered) always the classic one, whatever the profile has kept.
	 */
	public static String playedMaps(final CampaignCatalog catalog, final String chosen) {
		return catalog.hasReforgedMaps() && CAMPAIGN_MAPS_REFORGED.equals(chosen) ? CAMPAIGN_MAPS_REFORGED
				: CAMPAIGN_MAPS_CLASSIC;
	}

	/** A campaign mission, on the profile's version of the campaign maps. */
	public static LaunchRequest mission(final CampaignCatalog catalog, final CampaignCatalog.Entry entry,
			final int mission, final String campaignMaps, final String difficulty) {
		final LaunchRequest request = new LaunchRequest();
		final String played = playedMaps(catalog, campaignMaps);
		request.campaign = entry.getNumber();
		request.mission = mission;
		request.campaignMaps = played;
		request.mapFile = catalog.missionMapFilename(entry, mission, CAMPAIGN_MAPS_REFORGED.equals(played));
		request.difficulty = difficulty;
		return request;
	}

	/** A mission of a custom campaign, by its button in the campaign's list. */
	public static LaunchRequest customMission(final CampaignCatalog.Entry entry, final int mission,
			final String difficulty) {
		final LaunchRequest request = new LaunchRequest();
		request.campaign = entry.getNumber();
		request.customCampaign = entry.getCustomFile().getAbsolutePath();
		request.chosen = entry.getCustomFile();
		request.mission = mission;
		request.campaignMaps = CAMPAIGN_MAPS_CLASSIC;
		request.mapFile = entry.getMissions(false).get(mission).getMapFilename();
		request.difficulty = difficulty;
		// The map is inside the campaign file, which the campaign list has already checked.
		request.mapChecked = true;
		return request;
	}

	/**
	 * A saved game of the current profile. A campaign mission's save goes on as that campaign's mission, ending on the
	 * campaign's result as a mission started from its list does; a save that did not keep its campaign is known by its
	 * map when only one campaign lists it.
	 *
	 * @param catalog the campaigns, or null when not known yet (the save is then loaded as any other)
	 */
	public static LaunchRequest load(final GameCatalog.SaveEntry entry, final CampaignCatalog catalog) {
		final LaunchRequest request = new LaunchRequest();
		request.saveFile = entry.name;
		request.chosen = entry.file;
		request.chosenStamp = entry.stamp();
		request.mapFile = entry.mapFile;
		if (entry.customCampaign != null) {
			// The save itself names its campaign's file, which the engine plays before it loads the save.
			request.campaign = CampaignCatalog.CUSTOM_CAMPAIGN;
			request.customCampaign = entry.customCampaign;
			request.campaignMaps = CAMPAIGN_MAPS_CLASSIC;
			request.difficulty = entry.difficulty;
			request.mapChecked = true;
			return request;
		}
		if (catalog == null) {
			return request;
		}
		CampaignCatalog.Entry campaign = catalog.getEntry(entry.campaign);
		if ((campaign == null) && !entry.campaignKept) {
			campaign = CampaignResult.campaignOfMap(catalog, entry.mapFile);
		}
		if (campaign != null) {
			request.campaign = campaign.getNumber();
			request.mission = CampaignResult.playedMission(catalog, campaign, entry.mapFile);
			request.campaignMaps = entry.reforgedCampaignMaps ? CAMPAIGN_MAPS_REFORGED : CAMPAIGN_MAPS_CLASSIC;
			request.difficulty = entry.difficulty;
		}
		return request;
	}

	/** A replay this engine plays. */
	public static LaunchRequest replay(final GameCatalog.ReplayEntry entry) {
		return replay(entry, false);
	}

	/** @param forced play it although this engine would refuse it (the player chose to try anyway) */
	public static LaunchRequest replay(final GameCatalog.ReplayEntry entry, final boolean forced) {
		final LaunchRequest request = new LaunchRequest();
		request.replayFile = entry.file.getAbsolutePath();
		request.chosen = entry.file;
		request.chosenStamp = entry.stamp();
		request.replayForced = forced;
		request.mapFile = entry.mapFile;
		return request;
	}

	/** The LAN game of a session whose host has started it, on the map this machine has. */
	public static LaunchRequest lan(final Object session, final String mapFile, final String slots) {
		final LaunchRequest request = new LaunchRequest();
		request.lan = true;
		request.lanSession = session;
		request.mapFile = mapFile;
		request.slots = slots;
		return request;
	}

	/** Whether {@link GameCatalog#launchCheck} has something to look at before the game starts. */
	public boolean needsCheck() {
		return (this.chosen != null) || ((this.mapFile != null) && !this.mapChecked);
	}

	/** Where the game was started from, as the result tells the launcher. */
	public String source() {
		return this.lan ? SOURCE_LAN : this.campaign >= 0 ? SOURCE_CAMPAIGN
				: this.customMap != null ? SOURCE_CUSTOM : this.replayFile != null ? SOURCE_REPLAY : SOURCE_LOAD;
	}

	/**
	 * Where the game ended up, as the result tells the launcher: the campaign follows the game actually played, so a
	 * save loaded in the game from another campaign (or from none) is that campaign's mission (or a loaded game), not
	 * the one the game was started as.
	 */
	public String source(final GameResult played) {
		if (this.lan || (played == null) || (played.campaign == GameResult.CAMPAIGN_UNKNOWN)
				|| (this.replayFile != null)) {
			return source();
		}
		if (played.campaign >= 0) {
			return SOURCE_CAMPAIGN;
		}
		return (this.campaign >= 0) || (this.saveFile != null) ? SOURCE_LOAD : source();
	}

	/** Sets up the engine's menu screen to show only this game's loading screen; before the menu is built. */
	public void prepare(final WarsmashGdxMenuScreen menuScreen) {
		// The launcher's Options page may have changed the file since an earlier game in this process read it.
		GameOptions.reload();
		menuScreen.setLauncherMode(true);
		menuScreen.setWaitForTap(!this.lan);
		menuScreen.setReforgedLoadingScreens(SKIN_REFORGED.equals(this.skin));
		// A won mission's result comes before the next mission, as on the Reforged campaign screen; a game loaded in
		// the game from a campaign's mission ends the same way, whatever this game was started as.
		menuScreen.setEndsAtCampaignVictory(true);
		menuScreen.setReforgedPortrait(this.portrait);
		// The loading screen of a custom campaign's mission is read from the campaign's files.
		playCustomCampaign();
		// A model has no loading screen to show while the menu is built.
		menuScreen.setStartupMap(CampaignMission.isModelEntry(this.mapFile) ? null : this.mapFile);
		menuScreen.setStartupSlots(this.slots);
		menuScreen.setStartupProfile(this.profile);
		menuScreen.setStartupSave(savedGame());
		menuScreen.setCampaignEdition(this.edition);
	}

	/**
	 * The save in the folder of the request's own profile, which the menu takes on only when the game starts, after its
	 * loading screen is first shown; null for a game that loads none.
	 */
	FileHandle savedGame() {
		if (this.saveFile == null) {
			return null;
		}
		final FileHandle current = CSaveStorage.savedGame(this.saveFile);
		final String folder = this.profile == null ? "" : CSaveStorage.safeName(this.profile);
		return folder.isEmpty() ? current : StorageRoot.local("Save/" + folder + "/" + current.name());
	}

	/** Starts the game on the built menu; false when the engine cannot start it. */
	public boolean start(final MenuUI menu) {
		menu.clearStartFailure();
		final boolean started = startGame(menu);
		if (!started && !menu.hasStartFailure()) {
			menu.noteStartMissing(this.mapFile);
		}
		return started;
	}

	private boolean startGame(final MenuUI menu) {
		try {
			menu.useProfile(this.profile);
			if (this.lan) {
				return LanLaunch.start(menu, this);
			}
			// A campaign mission's save names its campaign too; the save is what is played.
			if (this.saveFile != null) {
				return menu.startSavedGame(this.saveFile);
			}
			if (this.customCampaign != null) {
				return menu.startCustomCampaignMission(new File(this.customCampaign), this.mission,
						difficulty(this.difficulty));
			}
			if (this.campaign >= 0) {
				return menu.startCampaignMission(this.campaign, this.mission, difficulty(this.difficulty),
						CAMPAIGN_MAPS_REFORGED.equals(this.campaignMaps));
			}
			if (this.customMap != null) {
				return menu.startSkirmish(this.customMap, this.slots, this.options);
			}
			if (this.replayFile != null) {
				return menu.startReplay(Gdx.files.absolute(this.replayFile), 0, this.replayForced);
			}
		}
		catch (final RuntimeException e) {
			LauncherLog.e("Unable to start the game", e);
			menu.noteStartFailure(e);
		}
		return false;
	}

	/**
	 * Plays the custom campaign of a mission, or none for any other game; a campaign that cannot be read is none. A
	 * launcher that runs one game after another in its own process still has the progress of the campaign played before
	 * chosen, which would take this game's wins.
	 */
	void playCustomCampaign() {
		if (this.customCampaign == null) {
			War3Campaign.stopPlaying();
			CCampaignProgress.setCustomCampaign(null);
			return;
		}
		try {
			War3Campaign.play(new File(this.customCampaign));
		}
		catch (final IOException | RuntimeException e) {
			// Starting the mission tells the launcher it cannot be played.
			LauncherLog.e("Unable to read the custom campaign " + this.customCampaign, e);
			War3Campaign.stopPlaying();
		}
	}

	private static CMapDifficulty difficulty(final String name) {
		if ("easy".equalsIgnoreCase(name)) {
			return CMapDifficulty.EASY;
		}
		if ("hard".equalsIgnoreCase(name)) {
			return CMapDifficulty.HARD;
		}
		return CMapDifficulty.NORMAL;
	}

	@Override
	public String toString() {
		return "campaign=" + this.campaign + (this.customCampaign != null ? " (" + new File(this.customCampaign).getName() + ")" : "") + " mission=" + this.mission + " custom=" + this.customMap + " save="
				+ this.saveFile + " lan=" + this.lan + " replay=" + this.replayFile + (this.replayForced ? " (forced)" : "") + " map=" + this.mapFile;
	}
}
