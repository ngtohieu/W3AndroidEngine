package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.badlogic.gdx.utils.SerializationException;

/** How a game started from the launcher ended, as the launcher takes it back. */
public final class GameResult {
	/**
	 * 2: the score of the local player, the time played, the difficulty and the map's name. 3: the kind of game, the
	 * map's key and hash, the opponents, the player's actions, the cheat, save, observer and replay marks. 4: the
	 * player's own team and colour, the colours of the opponents.
	 */
	public static final int FORMAT = 4;
	public static final String KIND_MELEE = "melee";
	public static final String KIND_CUSTOM = "custom";
	public static final String KIND_CAMPAIGN = "campaign";
	public static final String KIND_LAN = "lan";
	/** The engine did not tell the campaign (a game that did not get as far, a result of an older format). */
	public static final int CAMPAIGN_UNKNOWN = -2;
	private static final int MAX_REASON = 160;

	/**
	 * victory, defeat, tie, quit (left the game to the menu), exit (closed the program), error (not started) or crash
	 * (an exception ended the program).
	 */
	public String result;
	public String source;
	/** The campaign the game played was a mission of, by the number scripts know it by. */
	public int campaign = CAMPAIGN_UNKNOWN;
	/** The custom campaign (.w3n) the game was a mission of, its file; null for none. */
	public String customCampaign;
	/** The map a won game named to go on to, which the launcher starts as the next mission; null for none. */
	public String nextLevel;
	/**
	 * The won game went on to {@link #nextLevel} without a score screen (a cinematic's victory without its dialog):
	 * the launcher starts that mission at once, as the original loads the next level, with no result page between.
	 */
	public boolean straightOn;
	public String map;
	public String profile;
	public String loadFailure;
	/** Why a game that did not start could not be loaded, as {@link #describeFailure} words it; null when not told. */
	public String reason;
	/** Which known cause kept the map from starting; {@link MapIssue#NONE} when none, or when not told. */
	public MapIssue issue = MapIssue.NONE;
	/** The race the player played, a random one as it was drawn; 0 when the engine did not tell. */
	public int race;
	/** The race the player chose in the lobby, 0 for Random; negative when not told (a campaign, a result of an older format). */
	public int chosenRace = -1;
	public long finished;
	/** The name the map gives itself in its settings, empty when the engine did not tell. */
	public String mapName = "";
	/** The game time played, in seconds of the game's clock. */
	public int seconds;
	/** easy, normal, hard or insane; empty when the engine did not tell. */
	public String difficulty = "";
	/** The local player's score, as the score screen counts it; null when the game did not get as far. */
	public Score score;
	/** melee, custom, campaign or lan; empty when the engine did not tell (a result of an older format). */
	public String kind = "";
	/** What names the map across files: the edition and map of a campaign's mission, else the map's file name. */
	public String mapKey = "";
	/** The first eight bytes of the map file's SHA-1 in hex, so that the same name on another map is told apart. */
	public String mapHash = "";
	/** The other players of the game, in slot order; empty for none or when the engine did not tell. */
	public List<Opponent> opponents = new ArrayList<>();
	/** The commands of the local player that count as actions (orders, selections, ability and menu commands). */
	public int actions;
	/** The local player's team, from 0; negative when the engine did not tell. */
	public int team = -1;
	/** The local player's colour as the game numbers them, from 0; negative when not told. */
	public int color = -1;
	/** A cheat code took effect at some time in the game (kept in saves). */
	public boolean cheat;
	/** The game was continued from a save the player loaded. */
	public boolean saveLoaded;
	/** What tells the game apart from every other one, also after it was saved and loaded; empty when not told. */
	public String game = "";
	/** The local player watched the game rather than played it. */
	public boolean observer;
	/** The replay file the game was recorded to, as a path; empty when none was kept. */
	public String replay = "";

	/** One of the other players: a computer (with its difficulty) or a human, with the race drawn and the team. */
	public static final class Opponent {
		public static final String AI = "ai";
		public static final String HUMAN = "human";
		public String controller = AI;
		/** easy, normal or insane for a computer; empty for a human. */
		public String difficulty = "";
		/** The race index, a random one as it was drawn; 0 when unknown. */
		public int race;
		public int team;
		/** The colour as the game numbers them, from 0; negative when not told. */
		public int color = -1;

		public Opponent() {
		}

		public Opponent(final String controller, final String difficulty, final int race, final int team) {
			this.controller = controller;
			this.difficulty = difficulty == null ? "" : difficulty;
			this.race = race;
			this.team = team;
		}

		public Opponent(final String controller, final String difficulty, final int race, final int team,
				final int color) {
			this(controller, difficulty, race, team);
			this.color = color;
		}

		/**
		 * The token the match log keeps: controller, difficulty, race, team and, when known, colour, as
		 * {@code ai:insane:2:1:3}.
		 */
		public String token() {
			return this.controller + ":" + this.difficulty + ":" + this.race + ":" + this.team
					+ (this.color >= 0 ? ":" + this.color : "");
		}

		/** The opponent of a token, or null when it is not one. */
		public static Opponent ofToken(final String token) {
			final String[] parts = token.split(":", -1);
			if (((parts.length != 4) && (parts.length != 5)) || (!AI.equals(parts[0]) && !HUMAN.equals(parts[0]))) {
				return null;
			}
			try {
				return new Opponent(parts[0], parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
						parts.length == 5 ? Integer.parseInt(parts[4]) : -1);
			}
			catch (final NumberFormatException e) {
				return null;
			}
		}

		/** The difficulty as the launcher names it: the engine's newbie is easy. */
		public static String difficultyName(final String engineName) {
			final String name = engineName == null ? "" : engineName.toLowerCase(Locale.ROOT);
			return "newbie".equals(name) ? "easy" : name;
		}
	}

	/** The numbers of the score screen the launcher shows again. */
	public static final class Score {
		public int heroScore;
		public int heroesKilled;
		public int unitScore;
		public int unitsTrained;
		public int unitsKilled;
		public int structuresBuilt;
		public int structuresRazed;
		public int resourceScore;
		public int totalScore;
		public int goldMined;
		public int lumberHarvested;
	}

	private static MapIssue issueNamed(final String name) {
		try {
			return name == null ? MapIssue.NONE : MapIssue.valueOf(name);
		}
		catch (final IllegalArgumentException e) {
			return MapIssue.NONE;
		}
	}

	/**
	 * Whether this game counts although the engine goes straight on to another map: it was won, lost or tied, or the player
	 * began the same map again. A map that hands over to the next one without a result (a zone, a scene) is not left.
	 */
	public boolean leftFor(final String nextMap) {
		return decided() || sameMap(this.map, nextMap);
	}

	/**
	 * Whether this game counts although a save is loaded in it. An earlier save of the same game goes on with it, and a
	 * script's load is the way from one zone to another; neither leaves an undecided game.
	 */
	public boolean leftForSave(final boolean ofThisGame, final boolean byScript) {
		return decided() || (!byScript && !ofThisGame);
	}

	private boolean decided() {
		return "victory".equals(this.result) || "defeat".equals(this.result) || "tie".equals(this.result);
	}

	/** Whether two paths of the game's files name the same map. */
	public static boolean sameMap(final String map, final String other) {
		return (map != null) && (other != null)
				&& map.replace('\\', '/').equalsIgnoreCase(other.replace('\\', '/'));
	}

	/** The game did not start, or the map ended it at once because it cannot be played alone: it is not a game played. */
	public boolean failed() {
		return "error".equals(this.result) || (this.loadFailure != null) || (this.issue == MapIssue.NO_SINGLE_PLAYER);
	}

	/** The line a failed start is shown with: the map, and under it the reason when the engine gave one. */
	public String failureText() {
		final String shown = this.map == null ? "" : this.map;
		return (this.reason == null) || this.reason.isEmpty() ? shown : shown + "\n" + this.reason;
	}

	/**
	 * Whether the reason says that a file of the game data could not be found or opened at the place set. The map of a
	 * LAN game is the copy this device has of the host's, and a start without the lobby's game or map is told as a
	 * missing map too: neither is cured by choosing the game folder again.
	 */
	public boolean dataFilesProblem() {
		if (isLan()) {
			return (this.issue != MapIssue.MISSING) && (this.reason != null) && !namesTheMap(this.reason)
					&& dataFilesProblem(this.reason);
		}
		return (this.issue == MapIssue.MISSING) || ((this.reason != null) && dataFilesProblem(this.reason));
	}

	private boolean isLan() {
		return LaunchRequest.SOURCE_LAN.equals(this.source) || KIND_LAN.equals(this.kind);
	}

	private boolean namesTheMap(final String reason) {
		final String path = this.map == null ? "" : this.map.replace('\\', '/');
		final String file = path.substring(path.lastIndexOf('/') + 1);
		return reason.toLowerCase(Locale.ROOT).contains("no such map file")
				|| (!file.isEmpty() && reason.contains(file));
	}

	static boolean dataFilesProblem(final String reason) {
		final String lower = reason.toLowerCase(java.util.Locale.ROOT);
		return lower.startsWith("filenotfoundexception") || lower.startsWith("nosuchfileexception")
				|| lower.startsWith("accessdeniedexception") || lower.contains("no such file") || lower.contains("no such map file")
				|| lower.contains("file not found") || lower.contains("couldn't load file")
				|| lower.contains("permission denied") || lower.contains("enoent") || lower.contains("eacces")
				|| lower.contains("gone from its data source");
	}

	/** The deepest cause of an exception in one short line, such as "NoSuchFileException: Data/data/data.003". */
	public static String describeFailure(final Throwable failure) {
		return describeFailure(failure, LauncherText::get);
	}

	/** @param words {@link LauncherText#get} for a launcher or {@link LauncherText#inGame} for the game's own menu */
	public static String describeFailure(final Throwable failure, final LauncherText.Source words) {
		Throwable cause = failure;
		while ((cause.getCause() != null) && (cause.getCause() != cause)) {
			cause = cause.getCause();
		}
		final String message = cause.getMessage();
		// A map start refused for a known cause says it in a sentence of its own.
		final String text = cause instanceof MapScriptException ? ((MapScriptException) cause).shown(words)
				: (cause instanceof MapIssueException) && (message != null) ? message
				: cause.getClass().getSimpleName() + ((message == null) || message.isEmpty() ? "" : ": " + message);
		return text.length() > MAX_REASON ? text.substring(0, MAX_REASON - 3) + "..." : text;
	}

	public boolean crashed() {
		return "crash".equals(this.result);
	}

	/** Whether the player lost: a defeat, or a game left before it was won, as the Reforged result counts it. */
	public boolean lost() {
		return "defeat".equals(this.result) || "quit".equals(this.result);
	}

	/** The time played as the score screen shows it, h:mm:ss. */
	public String playTime() {
		final int total = Math.max(0, this.seconds);
		return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", total / 3600, (total / 60) % 60, total % 60);
	}

	public String toJson() {
		final JsonValue json = new JsonValue(JsonValue.ValueType.object);
		json.addChild("version", new JsonValue(FORMAT));
		json.addChild("result", text(this.result));
		json.addChild("source", text(this.source));
		if (this.campaign != CAMPAIGN_UNKNOWN) {
			json.addChild("campaign", new JsonValue(this.campaign));
		}
		if (this.customCampaign != null) {
			json.addChild("customCampaign", new JsonValue(this.customCampaign));
		}
		if (this.nextLevel != null) {
			json.addChild("nextLevel", new JsonValue(this.nextLevel));
		}
		if (this.straightOn) {
			json.addChild("straightOn", new JsonValue(true));
		}
		json.addChild("map", text(this.map));
		json.addChild("profile", text(this.profile));
		if (this.loadFailure != null) {
			json.addChild("loadFailure", new JsonValue(this.loadFailure));
		}
		if ((this.reason != null) && !this.reason.isEmpty()) {
			json.addChild("reason", new JsonValue(this.reason));
		}
		if (this.issue != MapIssue.NONE) {
			json.addChild("issue", new JsonValue(this.issue.name()));
		}
		if (this.race > 0) {
			json.addChild("race", new JsonValue(this.race));
		}
		if (this.chosenRace >= 0) {
			json.addChild("chosenRace", new JsonValue(this.chosenRace));
		}
		json.addChild("finished", new JsonValue(this.finished));
		json.addChild("mapName", text(this.mapName));
		json.addChild("seconds", new JsonValue(this.seconds));
		json.addChild("difficulty", text(this.difficulty));
		if (!this.kind.isEmpty()) {
			json.addChild("kind", new JsonValue(this.kind));
		}
		if (!this.mapKey.isEmpty()) {
			json.addChild("mapKey", new JsonValue(this.mapKey));
		}
		if (!this.mapHash.isEmpty()) {
			json.addChild("mapHash", new JsonValue(this.mapHash));
		}
		if (!this.opponents.isEmpty()) {
			final JsonValue others = new JsonValue(JsonValue.ValueType.array);
			for (final Opponent opponent : this.opponents) {
				final JsonValue other = new JsonValue(JsonValue.ValueType.object);
				other.addChild("controller", new JsonValue(opponent.controller));
				other.addChild("difficulty", new JsonValue(opponent.difficulty));
				other.addChild("race", new JsonValue(opponent.race));
				other.addChild("team", new JsonValue(opponent.team));
				if (opponent.color >= 0) {
					other.addChild("color", new JsonValue(opponent.color));
				}
				others.addChild(other);
			}
			json.addChild("opponents", others);
		}
		if (this.actions > 0) {
			json.addChild("actions", new JsonValue(this.actions));
		}
		if (this.team >= 0) {
			json.addChild("team", new JsonValue(this.team));
		}
		if (this.color >= 0) {
			json.addChild("color", new JsonValue(this.color));
		}
		if (this.cheat) {
			json.addChild("cheat", new JsonValue(true));
		}
		if (this.saveLoaded) {
			json.addChild("saveLoaded", new JsonValue(true));
		}
		if (!this.game.isEmpty()) {
			json.addChild("game", new JsonValue(this.game));
		}
		if (this.observer) {
			json.addChild("observer", new JsonValue(true));
		}
		if (!this.replay.isEmpty()) {
			json.addChild("replay", new JsonValue(this.replay));
		}
		final Score score = this.score;
		if (score != null) {
			final JsonValue numbers = new JsonValue(JsonValue.ValueType.object);
			numbers.addChild("heroScore", new JsonValue(score.heroScore));
			numbers.addChild("heroesKilled", new JsonValue(score.heroesKilled));
			numbers.addChild("unitScore", new JsonValue(score.unitScore));
			numbers.addChild("unitsTrained", new JsonValue(score.unitsTrained));
			numbers.addChild("unitsKilled", new JsonValue(score.unitsKilled));
			numbers.addChild("structuresBuilt", new JsonValue(score.structuresBuilt));
			numbers.addChild("structuresRazed", new JsonValue(score.structuresRazed));
			numbers.addChild("resourceScore", new JsonValue(score.resourceScore));
			numbers.addChild("totalScore", new JsonValue(score.totalScore));
			numbers.addChild("goldMined", new JsonValue(score.goldMined));
			numbers.addChild("lumberHarvested", new JsonValue(score.lumberHarvested));
			json.addChild("score", numbers);
		}
		return json.prettyPrint(JsonWriter.OutputType.json, 0);
	}

	/**
	 * A result as {@link #toJson()} wrote it; a result of an older format reads with the fields it lacks left empty.
	 *
	 * @throws IllegalArgumentException when the text is not a result
	 */
	public static GameResult fromJson(final String text) {
		final JsonValue json;
		try {
			json = new JsonReader().parse(text);
		}
		catch (final SerializationException e) {
			throw new IllegalArgumentException("Not a game result", e);
		}
		if ((json == null) || !json.isObject()) {
			throw new IllegalArgumentException("Not a game result");
		}
		final GameResult result = new GameResult();
		result.result = json.getString("result", "quit");
		result.source = json.getString("source", "");
		result.campaign = json.getInt("campaign", CAMPAIGN_UNKNOWN);
		result.customCampaign = json.has("customCampaign") ? json.getString("customCampaign", null) : null;
		result.nextLevel = json.has("nextLevel") ? json.getString("nextLevel", null) : null;
		result.straightOn = json.getBoolean("straightOn", false);
		result.map = json.getString("map", "");
		result.profile = json.getString("profile", "");
		result.loadFailure = json.has("loadFailure") ? json.getString("loadFailure", null) : null;
		result.reason = json.has("reason") ? json.getString("reason", null) : null;
		result.issue = issueNamed(json.getString("issue", null));
		result.race = json.getInt("race", 0);
		result.chosenRace = json.getInt("chosenRace", -1);
		result.finished = json.getLong("finished", 0);
		result.mapName = json.getString("mapName", "");
		result.seconds = json.getInt("seconds", 0);
		result.difficulty = json.getString("difficulty", "");
		result.kind = json.getString("kind", "");
		result.mapKey = json.getString("mapKey", "");
		result.mapHash = json.getString("mapHash", "");
		final JsonValue others = json.get("opponents");
		if ((others != null) && others.isArray()) {
			for (JsonValue other = others.child; other != null; other = other.next) {
				result.opponents.add(new Opponent(other.getString("controller", Opponent.AI),
						other.getString("difficulty", ""), other.getInt("race", 0), other.getInt("team", 0),
						other.getInt("color", -1)));
			}
		}
		result.actions = json.getInt("actions", 0);
		result.team = json.getInt("team", -1);
		result.color = json.getInt("color", -1);
		result.cheat = json.getBoolean("cheat", false);
		result.saveLoaded = json.getBoolean("saveLoaded", false);
		result.game = json.getString("game", "");
		result.observer = json.getBoolean("observer", false);
		result.replay = json.getString("replay", "");
		final JsonValue numbers = json.get("score");
		if ((numbers != null) && numbers.isObject()) {
			final Score score = new Score();
			score.heroScore = numbers.getInt("heroScore", 0);
			score.heroesKilled = numbers.getInt("heroesKilled", 0);
			score.unitScore = numbers.getInt("unitScore", 0);
			score.unitsTrained = numbers.getInt("unitsTrained", 0);
			score.unitsKilled = numbers.getInt("unitsKilled", 0);
			score.structuresBuilt = numbers.getInt("structuresBuilt", 0);
			score.structuresRazed = numbers.getInt("structuresRazed", 0);
			score.resourceScore = numbers.getInt("resourceScore", 0);
			score.totalScore = numbers.getInt("totalScore", 0);
			score.goldMined = numbers.getInt("goldMined", 0);
			score.lumberHarvested = numbers.getInt("lumberHarvested", 0);
			result.score = score;
		}
		return result;
	}

	private static JsonValue text(final String value) {
		return new JsonValue(value == null ? "" : value);
	}
}
