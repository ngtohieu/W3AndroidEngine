package com.etheller.warsmash.launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * One game of the match log as the profile's progress sees it, made from a row {@link MatchLog} read; a column an older
 * log does not have gives the default noted at each field, so that older games still count.
 */
public final class ProfileGame {
	public static final String SOURCE_CAMPAIGN = "campaign";
	public static final String SOURCE_CUSTOM = "custom";
	public static final String SOURCE_LAN = "lan";
	public static final String KIND_MELEE = "melee";
	public static final String KIND_CUSTOM = "custom";
	public static final String FLAG_CHEAT = "cheat";
	public static final String FLAG_SAVE_LOADED = "saveLoaded";
	public static final String FLAG_REPLAY = "replay";
	public static final String FLAG_OBSERVER = "observer";
	/** The edition a campaign belongs to when the log does not say. */
	public static final String DEFAULT_EDITION = "classic";
	public static final String EDITION_CUSTOM = "custom";
	public static final int NONE = -1;

	public long time;
	/** campaign, custom (a skirmish) or lan; empty when unknown. */
	public String source = "";
	/** melee or custom; a game of a campaign has none. Default for the other games: melee. */
	public String kind = KIND_MELEE;
	public String result = "";
	public int race;
	/** The race the player chose in the lobby, 0 for random; {@link #NONE} when the log does not say. */
	public int chosenRace = NONE;
	/**
	 * The mission as {@link CampaignKeys} names it, {@code edition:section:NN}, for a mission of the game's campaigns;
	 * {@code custom:<campaign file>:<map file>} for a campaign the player added; else the map's file name. Default for a
	 * campaign game: made from the older columns.
	 */
	public String mapKey = "";
	/** What the log names a mission of the game by when it was written before the key was made; else empty. */
	public String olderKey = "";
	/** The game's seconds, or {@link #NONE}. */
	public int seconds = NONE;
	public String difficulty = "";
	/** ai:easy, ai:normal, ai:insane or human, one for each opponent. Default: one human in a LAN game, else one normal AI. */
	public List<String> opponents = Collections.emptyList();
	public int totalScore = NONE;
	/** The commands the player gave, or {@link #NONE}; then the game is never taken for one the player was away from. */
	public int actions = NONE;
	/** All flags default to off. */
	public boolean cheat;
	public boolean saveLoaded;
	/** The game is a replay played back; a game logged from one is not counted. */
	public boolean replay;
	public boolean observer;
	/** The game itself, the same after it was saved and loaded; empty when the log does not say. */
	public String game = "";
	/** Another row of the log is of the same game, left and continued from a save, and stands for it. */
	public boolean continued;
	/** A game taken over from the older statistics. */
	public boolean legacy;
	/** A campaign the player added (a .w3n): it has experience but no mastery. */
	public boolean customCampaign;
	/** The map's name as the game told it; empty for none. */
	public String mapName = "";
	/** The parts of the score the log keeps, or {@link #NONE}. */
	public int heroScore = NONE;
	public int unitScore = NONE;
	public int resourceScore = NONE;
	/** What the score screen counts of the player's doing, or {@link #NONE}. */
	public int heroesKilled = NONE;
	public int unitsKilled = NONE;
	public int unitsTrained = NONE;
	public int structuresBuilt = NONE;
	public int structuresRazed = NONE;
	/** The player's own team and colour, from 0, or {@link #NONE} when the log does not say. */
	public int team = NONE;
	public int color = NONE;
	/** The minutes the player's clock was ahead of UTC as the game ended, or {@link MatchLog#NO_ZONE}. */
	public int zone = MatchLog.NO_ZONE;
	/** The opponents as the log told them (with their race and team); empty when the log does not tell. */
	public List<GameResult.Opponent> others = Collections.emptyList();
	/** The replay file's name the log gives, or empty. */
	public String replayFile = "";
	/** The experience the game gave, set when {@link ProfileProgress} works the games out; {@link #NONE} until then. */
	public long xp = NONE;

	public boolean campaign() {
		return SOURCE_CAMPAIGN.equals(this.source);
	}

	public boolean victory() {
		return "victory".equals(this.result);
	}

	/**
	 * Whether the game counts in the statistics (wins, losses, races, hours and the filters' totals). A game after a
	 * cheat does not, except a campaign mission won: that mission is completed all the same. Of a game that was left and
	 * continued from a save only one row counts.
	 */
	public boolean countsInStatistics() {
		return !this.continued && (!this.cheat || (campaign() && victory()));
	}

	/**
	 * The rows that another row of the same game stands for: a game left and continued from a save was played once. The
	 * best result stands, the first one of equal results, so a won game loaded again neither loses nor doubles its win.
	 */
	static Set<ProfileGame> continuedElsewhere(final List<ProfileGame> games) {
		final Map<String, ProfileGame> standing = new HashMap<>();
		final Set<ProfileGame> others = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final ProfileGame game : games) {
			if (game.game.isEmpty() || game.replay) {
				continue;
			}
			final ProfileGame before = standing.get(game.game + ":" + game.mapKey);
			if ((before == null) || (game.standing() > before.standing())) {
				standing.put(game.game + ":" + game.mapKey, game);
				if (before != null) {
					others.add(before);
				}
			}
			else {
				others.add(game);
			}
		}
		return others;
	}

	/** How a row ranks among those of its game: one that counts first, then the better result, then one without a cheat. */
	private int standing() {
		final int rank = victory() ? 3 : "tie".equals(this.result) ? 2 : "defeat".equals(this.result) ? 1 : 0;
		return (this.cheat && !(campaign() && victory()) ? 0 : 8) + (rank * 2) + (this.cheat ? 0 : 1);
	}

	/** The campaign part of the map key, {@code edition:section}. */
	public static String campaignOf(final String mapKey) {
		final int first = mapKey.indexOf(':');
		final int second = first < 0 ? -1 : mapKey.indexOf(':', first + 1);
		return second > 0 ? mapKey.substring(0, second) : first > 0 ? mapKey.substring(0, first) : mapKey;
	}

	public static String editionOf(final String mapKey) {
		final int first = mapKey.indexOf(':');
		return first > 0 ? mapKey.substring(0, first) : DEFAULT_EDITION;
	}

	/** The section of a mission's key, {@code section} of {@code edition:section:NN}. */
	public static String sectionOf(final String mapKey) {
		final int first = mapKey.indexOf(':');
		if (first < 0) {
			return mapKey;
		}
		final int second = mapKey.indexOf(':', first + 1);
		return second > 0 ? mapKey.substring(first + 1, second) : mapKey.substring(first + 1);
	}

	/** The mission's index in the catalog's list, from 0, of a map key made by {@link CampaignKeys}; -1 for another key. */
	public static int missionIndexOf(final String mapKey) {
		if (!CampaignKeys.isCanonical(mapKey)) {
			return -1;
		}
		return Integer.parseInt(mapKey.substring(mapKey.lastIndexOf(':') + 1)) - 1;
	}

	/**
	 * The games of a profile's match log, in the order written.
	 *
	 * @param catalog the campaigns that name the missions of the older rows, or null to leave those as they were written
	 */
	public static List<ProfileGame> of(final List<MatchLog.Match> matches, final CampaignCatalog catalog) {
		final List<ProfileGame> games = new ArrayList<>(matches.size());
		for (final MatchLog.Match match : matches) {
			games.add(of(match, catalog));
		}
		markContinued(games);
		return games;
	}

	static void markContinued(final List<ProfileGame> games) {
		final Set<ProfileGame> others = continuedElsewhere(games);
		for (final ProfileGame game : games) {
			game.continued = others.contains(game);
		}
	}

	/** Every readable game of a match log file; a missing file gives none. */
	public static List<ProfileGame> read(final File file, final CampaignCatalog catalog) {
		return of(MatchLog.parse(file), catalog);
	}

	static List<ProfileGame> parse(final String text, final CampaignCatalog catalog) {
		return of(MatchLog.parseText(text), catalog);
	}

	/** The game of a log's row, with the defaults the older rows are counted with. */
	public static ProfileGame of(final MatchLog.Match match, final CampaignCatalog catalog) {
		final ProfileGame game = new ProfileGame();
		game.time = match.time;
		game.source = match.source;
		game.result = match.result;
		game.race = match.race;
		game.chosenRace = match.chosenRace;
		game.seconds = match.seconds;
		game.difficulty = match.difficulty;
		game.totalScore = match.totalScore;
		game.actions = match.actions;
		game.cheat = match.hasFlag(MatchLog.FLAG_CHEAT);
		game.saveLoaded = match.hasFlag(MatchLog.FLAG_SAVE_LOADED);
		// The replay flag of the log says a replay file was kept (its name is in the replay column), not that the game
		// was watched from one, so it does not take the game out of the counts.
		game.observer = match.hasFlag(MatchLog.FLAG_OBSERVER);
		game.game = match.game;
		game.legacy = match.legacy();
		game.mapName = match.mapName;
		game.heroScore = match.heroScore;
		game.unitScore = match.unitScore;
		game.resourceScore = match.resourceScore;
		game.heroesKilled = match.heroesKilled;
		game.unitsKilled = match.unitsKilled;
		game.unitsTrained = match.unitsTrained;
		game.structuresBuilt = match.structuresBuilt;
		game.structuresRazed = match.structuresRazed;
		game.team = match.team;
		game.color = match.color;
		game.zone = match.zone;
		game.replayFile = match.replay;
		game.others = match.opponentList();
		game.kind = KIND_CUSTOM.equals(match.kind) ? KIND_CUSTOM : KIND_MELEE;
		final List<String> opponents = new ArrayList<>();
		for (final GameResult.Opponent opponent : match.opponentList()) {
			opponents.add(GameResult.Opponent.HUMAN.equals(opponent.controller) ? "human"
					: "ai:" + (opponent.difficulty.isEmpty() ? "normal" : opponent.difficulty));
		}
		game.opponents = opponents.isEmpty()
				? Collections.singletonList(SOURCE_LAN.equals(game.source) ? "human" : "ai:normal")
				: opponents;
		String mapKey = match.mapKey;
		if (game.campaign()) {
			if (mapKey.isEmpty()) {
				mapKey = (match.customCampaign.isEmpty()
						? DEFAULT_EDITION + ":c" + (match.campaign == NONE ? "?" : match.campaign)
						: EDITION_CUSTOM + ":" + match.customCampaign) + ":" + match.map;
			}
			final String named = CampaignKeys.canonical(catalog, mapKey, match.campaign);
			final String older = CampaignKeys.isCanonical(mapKey) ? "" : match.campaign + " " + mapKey;
			mapKey = CampaignKeys.ofGame(named, match.map);
			game.customCampaign = !match.customCampaign.isEmpty() || EDITION_CUSTOM.equals(editionOf(mapKey));
			game.olderKey = game.customCampaign ? "" : older;
		}
		else if (mapKey.isEmpty()) {
			mapKey = match.map;
		}
		game.mapKey = mapKey;
		return game;
	}
}
