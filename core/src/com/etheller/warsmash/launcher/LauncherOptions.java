package com.etheller.warsmash.launcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;

/**
 * The engine settings the Options page offers, tab by tab, with the engine's defaults. Labels are the names of the
 * launcher's string resources.
 */
public final class LauncherOptions {
	public enum Kind {
		CHECK,
		SLIDER,
		RADIO
	}

	/** When a changed setting takes effect, for the mark on its row. */
	public enum Applies {
		/** Not a game setting, or one the page itself shows at once. */
		NONE(null),
		/** Also changes in a running game, where the in-game Options show it too. */
		LIVE("options_applies_live"),
		/** Read when a game starts. */
		NEXT_GAME("options_applies_next");

		/** The string resource of the mark's tip, or null for no mark. */
		public final String tip;

		Applies(final String tip) {
			this.tip = tip;
		}
	}

	/** The high end of every slider of the table; the low end is 0. */
	public static final int SLIDER_MAX = 100;

	public static final class Row {
		public final String label;
		public final Kind kind;
		public final String key;
		public final int fallback;
		/** Slider ends or radio choices, as string resource names. */
		public final List<String> choices;
		/** An older on/off setting of the same choice, off meaning the first choice while the row was never set. */
		private final String legacyFlag;
		/** The default the game applies while the row was never set, when it depends on other settings. */
		private ToIntFunction<EngineSettings> fallbackOf;
		private Applies applies = Applies.NONE;
		/** The string resource of what the row's tip says of the setting, or null. */
		private String tip;
		/** Whether the row is offered under the other settings, or null for always. */
		private Predicate<EngineSettings> shownWhen;
		private boolean governs;
		private boolean inverted;
		/** A choice derived from several stored settings, with its own way of reading and writing them. */
		private ToIntFunction<EngineSettings> reader;
		private BiConsumer<EngineSettings, Integer> writer;

		Row(final String label, final Kind kind, final String key, final int fallback, final String... choices) {
			this(label, kind, key, null, fallback, choices);
		}

		Row(final String label, final Kind kind, final String key, final String legacyFlag, final int fallback,
				final String... choices) {
			this.label = label;
			this.kind = kind;
			this.key = key;
			this.legacyFlag = legacyFlag;
			this.fallback = fallback;
			this.choices = Collections.unmodifiableList(Arrays.asList(choices));
		}

		Row applies(final Applies when) {
			this.applies = when;
			return this;
		}

		public Applies applies() {
			return this.applies;
		}

		Row defaultedBy(final ToIntFunction<EngineSettings> defaultOf) {
			this.fallbackOf = defaultOf;
			return this;
		}

		Row tip(final String tipName) {
			this.tip = tipName;
			return this;
		}

		/** The string resource of the row's tip, or null for a row with nothing to explain. */
		public String tip() {
			return this.tip;
		}

		Row shownWhen(final Predicate<EngineSettings> shown) {
			this.shownWhen = shown;
			return this;
		}

		/** Whether the row is offered under the engine's other settings. */
		public boolean shown(final EngineSettings engine) {
			return (this.shownWhen == null) || this.shownWhen.test(engine);
		}

		/** A check stored as its opposite: on in the row is 0 in the file. */
		Row inverted() {
			this.inverted = true;
			return this;
		}

		Row composed(final ToIntFunction<EngineSettings> read, final BiConsumer<EngineSettings, Integer> write) {
			this.reader = read;
			this.writer = write;
			return this;
		}

		Row governsRows() {
			this.governs = true;
			return this;
		}

		/** Whether the row's value decides if another row is shown, so the page lays itself out anew on a change. */
		public boolean governs() {
			return this.governs;
		}

		/** The row's value in the engine's settings; a check is 1 or 0. */
		public int value(final EngineSettings engine) {
			if (this.reader != null) {
				return Math.max(0, Math.min(this.choices.size() - 1, this.reader.applyAsInt(engine)));
			}
			if (this.kind == Kind.CHECK) {
				return engine.flag(this.key,
						this.fallbackOf != null ? this.fallbackOf.applyAsInt(engine) != 0 : this.fallback != 0)
								!= this.inverted ? 1 : 0;
			}
			if ((this.legacyFlag != null) && (engine.number(this.key, -1) < 0) && !engine.flag(this.legacyFlag, true)) {
				return 0;
			}
			final int value = engine.number(this.key,
					this.fallbackOf != null ? this.fallbackOf.applyAsInt(engine) : this.fallback);
			return Math.max(0, Math.min(this.kind == Kind.RADIO ? this.choices.size() - 1 : SLIDER_MAX, value));
		}

		public void set(final EngineSettings engine, final int value) {
			if (this.writer != null) {
				this.writer.accept(engine, value);
				return;
			}
			if (this.kind == Kind.CHECK) {
				engine.setFlag(this.key, (value != 0) != this.inverted);
			}
			else {
				engine.setNumber(this.key, value);
			}
			if (this.legacyFlag != null) {
				engine.setFlag(this.legacyFlag, value != 0);
			}
		}
	}

	private static Row check(final String label, final String key, final boolean fallback) {
		return new Row(label, Kind.CHECK, key, fallback ? 1 : 0);
	}

	private static Row slider(final String label, final String key, final int fallback, final String low,
			final String high) {
		return new Row(label, Kind.SLIDER, key, fallback, low, high);
	}

	/** The performance display in game, stored in Options.dat as perfIndicator. The FPS counter is what games showed before the choice. */
	public static final String KEY_PERF_INDICATOR = "perfIndicator";
	public static final int PERF_OFF = 0;
	public static final int PERF_FPS = 1;
	public static final int PERF_FULL = 2;

	/**
	 * Whether the models take the model shadows of each other and of the scenery on themselves, stored in Options.dat;
	 * only with the Full unit shadows.
	 */
	public static final String KEY_RECEIVE_SHADOWS = "modelShadowReceive";

	public static final Row PARTICLES = new Row("options_particles", Kind.RADIO, "particles", 2, "options_low",
			"options_medium", "options_high").applies(Applies.LIVE);
	public static final String KEY_FIRE_QUALITY = "fireQuality";
	/** How much of a burning building's fire is drawn: Off, Low (one fire), Medium (two) or High (all of them). */
	public static final Row FIRE_QUALITY = new Row("options_fire_quality", Kind.RADIO, KEY_FIRE_QUALITY, 3,
			"options_shadows_off", "options_low", "options_medium", "options_high").tip("options_fire_quality_tip")
					.applies(Applies.LIVE);
	/** The stored unit shadows: 0 off, 1 a blob, 2 the models' own shadows. Shown as part of {@link #SHADOW_QUALITY}. */
	private static final Row UNIT_SHADOWS = new Row("options_shadow_quality", Kind.RADIO, "unitShadowMode",
			"unitShadows", 2, "options_shadows_off", "options_low", "options_high")
					.defaultedBy(LauncherOptions::unitShadowsDefault).applies(Applies.NEXT_GAME);
	private static final Row RECEIVE_SHADOWS = new Row("options_shadow_quality", Kind.CHECK, KEY_RECEIVE_SHADOWS, 1)
			.defaultedBy(engine -> GraphicsSettings.receiveShadowsDefault(engine.mobile()) ? 1 : 0)
			.applies(Applies.NEXT_GAME);
	/**
	 * The shadows as one choice: Off, Low (a round blob), Medium (the models' own shadows) and High (the models'
	 * own shadows, which the models also take on themselves). It is read from and written to the unit shadows and the
	 * shadows on models above, so a game and the in-game Options read the same stored values.
	 */
	public static final Row SHADOW_QUALITY = new Row("options_shadow_quality", Kind.RADIO, "unitShadowMode", 1,
			"options_shadows_off", "options_low", "options_medium", "options_high").composed(
					LauncherOptions::shadowQuality, LauncherOptions::setShadowQuality).applies(Applies.NEXT_GAME);
	/** The brightness, a display gamma with 50 as the unchanged picture, stored in Options.dat. */
	public static final String KEY_BRIGHTNESS = "brightness";
	/**
	 * The brightness of earlier releases, a gain that clipped lit surfaces to white; a swipe over its launcher slider
	 * often left it at an end unnoticed, so it is dropped and those profiles start from the unchanged picture.
	 */
	public static final String KEY_OLD_GAMMA = "gamma";
	public static final Row GAMMA = new Row("options_brightness", Kind.SLIDER, KEY_BRIGHTNESS, 50, "options_low",
			"options_high").applies(Applies.LIVE);
	public static final Row PERF_INDICATOR = new Row("options_perf_indicator", Kind.RADIO, KEY_PERF_INDICATOR,
			PERF_FPS, "options_perf_off", "options_perf_fps", "options_perf_full").applies(Applies.LIVE);

	public static final Row SHOW_CLOCK = check("options_show_clock", "showClock", false).tip("options_show_clock_tip")
			.applies(Applies.LIVE);
	public static final Row SHOW_ACTIONS = check("options_show_apm", "showApm", false).tip("options_show_apm_tip")
			.applies(Applies.LIVE);

	/** Offered only where the device tells how hot it is. */
	public static final Row HEAT_RELIEF = check("options_heat", "heatRelief", false).tip("options_heat_tip")
			.applies(Applies.NEXT_GAME);

	/** The shadow quality the stored unit shadows and shadows on models make. */
	public static int shadowQuality(final EngineSettings engine) {
		final int mode = UNIT_SHADOWS.value(engine);
		return mode < 2 ? mode : RECEIVE_SHADOWS.value(engine) != 0 ? 3 : 2;
	}

	public static void setShadowQuality(final EngineSettings engine, final int quality) {
		UNIT_SHADOWS.set(engine, Math.min(2, quality));
		if (quality >= 2) {
			RECEIVE_SHADOWS.set(engine, quality == 3 ? 1 : 0);
		}
	}

	/**
	 * The unit shadows a game casts while the player never chose a mode: what the configuration names, else a round
	 * blob under Classic graphics and the models' own shadows under HD and DE. The row shows the same.
	 */
	static int unitShadowsDefault(final EngineSettings engine) {
		final String named = engine.graphics(GraphicsSettings.KEY_UNIT_SHADOWS, "").trim();
		if (named.equalsIgnoreCase("Full")) {
			return 2;
		}
		if (named.equalsIgnoreCase("Blob")) {
			return 1;
		}
		return GraphicsSet.fromIniName(engine.graphics(GraphicsSettings.KEY_SET, "")) == GraphicsSet.CLASSIC ? 1 : 2;
	}

	/**
	 * The in-game graphics choices, in the order of {@link GraphicsSet}: the label, and the label when the game data
	 * lacks the set's package.
	 */
	public static final String[][] GRAPHICS_SETS = { { "options_graphics_sd", "options_graphics_sd" },
		{ "options_graphics_hd", "options_graphics_hd_locked" }, { "options_graphics_de", "options_graphics_de_locked" } };
	/** The texture size choices, in the order of {@link GraphicsSettings#TEXTURE_SIZES}. */
	public static final String[] TEXTURE_SIZES = { "options_texture_512", "options_texture_1024",
		"options_texture_2048", "options_texture_full" };

	/** The render scale choices, in the order of {@link GraphicsSettings#RENDER_SCALES}. */
	public static final String[] RENDER_SCALES = { "options_scale_100", "options_scale_85", "options_scale_70",
		"options_scale_50" };
	/** The sharpening choices, in the order of {@link GraphicsSettings#SHARPENING_LEVELS}. */
	public static final String[] SHARPENING_NAMES = { "options_shadows_off", "options_low", "options_medium",
		"options_high" };
	/**
	 * The frame rate caps in the order of the slider, where vertical sync cannot be turned off; 0 is none and comes
	 * last, as the highest step. Stored in Options.dat as frameCap.
	 */
	public static final int[] FRAME_CAPS = { 30, 40, 45, 60, 90, 120, 0 };
	public static final String[] FRAME_CAP_NAMES = { "options_cap_30", "options_cap_40", "options_cap_45",
		"options_cap_60", "options_cap_90", "options_cap_120", "options_cap_none" };
	public static final String KEY_FRAME_CAP = "frameCap";
	public static final String KEY_VSYNC = "vsync";

	/** The choice of a frame rate cap, the nearest lower one for a cap the launcher does not offer. */
	public static int frameCapChoice(final int cap) {
		// A stored cap below the lowest step was never offered and stays unlimited, as it was before.
		final int unlimited = FRAME_CAPS.length - 1;
		if ((cap <= 0) || (cap < FRAME_CAPS[0])) {
			return unlimited;
		}
		int best = 0;
		for (int i = 0; i < unlimited; i++) {
			if (FRAME_CAPS[i] <= cap) {
				best = i;
			}
		}
		return best;
	}

	/** The choice of a texture size limit, the nearest larger one for a limit the launcher does not offer. */
	public static int textureSizeChoice(final int textureSize) {
		final int[] sizes = GraphicsSettings.TEXTURE_SIZES;
		for (int i = 0; i < sizes.length; i++) {
			if ((sizes[i] == 0) || ((textureSize > 0) && (textureSize <= sizes[i]))) {
				return i;
			}
		}
		return sizes.length - 1;
	}

	/** Music at 40, as Warcraft III has it. */
	public static final Row SOUND_EFFECTS = check("options_sound_effects", "sound", true);
	public static final Row SOUND_VOLUME = slider("options_sound_volume", "soundVolume", 100, "options_low",
			"options_high");
	public static final Row MUSIC = check("launcher_music", "music", true);
	public static final Row MUSIC_VOLUME = slider("options_music_volume", "musicVolume", 40, "options_low",
			"options_high");
	public static final Row AMBIENT_SOUNDS = check("options_ambient", "ambientSounds", true);
	public static final Row MOVEMENT_SOUNDS = check("options_movement", "movementSounds", true);
	public static final Row UNIT_SOUNDS = check("options_unit_sounds", "unitSounds", true);
	public static final Row SUBTITLES = check("options_subtitles", "subtitles", true);

	/** With touch the mouse scroll speed is the speed of a camera drag. */
	public static final Row DRAG_SCROLL = slider("options_scroll", "mouseScroll", 50, "options_slow", "options_fast")
			.applies(Applies.LIVE);
	public static final Row KEY_SCROLL = slider("options_key_scroll", "keyboardScroll", 50, "options_slow",
			"options_fast").applies(Applies.LIVE);
	/** Stored the other way round, as the game's own "disable mouse scrolling" box. */
	public static final Row EDGE_SCROLL = new Row("options_edge_scroll", Kind.CHECK, "mouseScrollDisabled", 0)
			.inverted().applies(Applies.LIVE);
	/** A ring where a finger goes down; the buttons show their presses themselves. */
	public static final Row TOUCH_POINT = check("options_touch_point", "showTouchPoint", false)
			.tip("options_touch_point_tip").applies(Applies.LIVE);
	public static final Row TOOLTIPS = check("options_tooltips", "enhancedTooltips", true);
	public static final Row HEALTH_BARS = check("options_health_bars", "statusBars", false);
	public static final Row TEAM_HEALTH_BARS = check("options_team_health_bars", "teamColorBars", false);
	public static final Row FORMATION = check("options_formation", "formationMovement", true);
	public static final Row CINE_PORTRAITS = check("options_cine_portraits", "cinePortraits", false);
	public static final Row HERO_BARS = check("options_hero_bars", "newHeroBars", true);

	public static final String KEY_GOLDMINE_COUNTER = "goldmineCounter";
	/** The player's workers counted under each gold mine; until chosen, on with the Reforged and DE graphics. */
	public static final Row GOLDMINE_COUNTER = new Row("options_goldmine_counter", Kind.CHECK, KEY_GOLDMINE_COUNTER, 0)
			.defaultedBy(engine -> engine.graphicsSet() != GraphicsSet.CLASSIC ? 1 : 0);

	public static final String KEY_COOLDOWN_NUMBERS = "cooldownNumbers";
	public static final Row COOLDOWN_NUMBERS = check("options_cooldown_numbers", KEY_COOLDOWN_NUMBERS, true)
			.tip("options_cooldown_numbers_tip").applies(Applies.LIVE);

	public static final String KEY_HERO_MINIMAP_COLORS = "heroMinimapColors";
	public static final int HERO_COLORS_OF_PLAYERS = 0;
	public static final int HERO_COLORS_BY_SIDE = 1;
	/** Whether the heroes on the minimap have the colours of their players, or white, green and red by their side. */
	public static final Row HERO_MINIMAP_COLORS = new Row("options_hero_dots", Kind.RADIO, KEY_HERO_MINIMAP_COLORS,
			HERO_COLORS_OF_PLAYERS, "options_hero_dots_players", "options_hero_dots_sides").tip("options_hero_dots_tip")
					.applies(Applies.LIVE);

	/** Every engine setting of the table, each shown in exactly one place of the Options. */
	public static final List<Row> ALL = Collections.unmodifiableList(Arrays.asList(PARTICLES, FIRE_QUALITY, SHADOW_QUALITY,
			GAMMA, PERF_INDICATOR, SHOW_CLOCK, SHOW_ACTIONS, HEAT_RELIEF, SOUND_EFFECTS, SOUND_VOLUME, MUSIC, MUSIC_VOLUME, AMBIENT_SOUNDS,
			MOVEMENT_SOUNDS, UNIT_SOUNDS, SUBTITLES, DRAG_SCROLL, KEY_SCROLL, EDGE_SCROLL, TOUCH_POINT, TOOLTIPS, HEALTH_BARS,
			TEAM_HEALTH_BARS,
			FORMATION, CINE_PORTRAITS, HERO_BARS, GOLDMINE_COUNTER, COOLDOWN_NUMBERS,
			HERO_MINIMAP_COLORS));

	/** The tabs of the Options, in their order, as string resource names. */
	public enum Tab {
		GENERAL("options_general"),
		GAMEPLAY("options_gameplay"),
		GRAPHICS("options_graphics"),
		SOUNDS("options_sounds"),
		CONTROLS("options_controls"),
		ACCESSIBILITY("options_accessibility"),
		DEV("options_dev");

		public final String label;

		Tab(final String label) {
			this.label = label;
		}
	}

	private LauncherOptions() {
	}
}
