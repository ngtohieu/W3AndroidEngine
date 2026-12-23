package com.etheller.warsmash.parsers.w3x.w3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.parsers.w3x.MapFileInput;

/**
 * war3campaign.w3f - the information of a custom campaign (.w3n): its name and texts, the campaign screen's look, the
 * mission buttons and the maps the campaign holds.
 */
public final class War3CampaignW3f {
	/** Set in {@link #getFlags()}: the player picks the difficulty; else the campaign has one of its own. */
	public static final int FLAG_VARIABLE_DIFFICULTY = 1;
	/** Set in {@link #getFlags()}: the campaign's maps need The Frozen Throne. */
	public static final int FLAG_EXPANSION = 2;
	/** Set in a button's flags: the button shows from the start, without a script showing it. */
	public static final int BUTTON_VISIBLE = 1;
	/** Later formats put fields of their own after the interface race; never more than this many. */
	private static final int MAX_LATER_FIELDS = 16;

	/** A mission button of the campaign screen. */
	public static final class Button {
		private final int flags;
		private final String chapter;
		private final String title;
		private final String mapPath;

		public Button(final int flags, final String chapter, final String title, final String mapPath) {
			this.flags = flags;
			this.chapter = chapter;
			this.title = title;
			this.mapPath = mapPath;
		}

		public int getFlags() {
			return this.flags;
		}

		public boolean isVisibleFromStart() {
			return (this.flags & BUTTON_VISIBLE) != 0;
		}

		public String getChapter() {
			return this.chapter;
		}

		public String getTitle() {
			return this.title;
		}

		public String getMapPath() {
			return this.mapPath;
		}
	}

	private int version;
	private int campaignVersion;
	private int editorVersion;
	private String name;
	private String difficulty;
	private String author;
	private String description;
	private int flags;
	private int backgroundIndex;
	private String backgroundModel;
	private String previewImage;
	private int ambientSoundIndex;
	private String ambientSound;
	private int fogStyle;
	private float fogStart;
	private float fogEnd;
	private float fogDensity;
	/** red, green, blue, alpha */
	private final int[] fogColor = new int[4];
	private int interfaceRace;
	private List<Button> buttons = Collections.emptyList();
	private List<String> maps = Collections.emptyList();
	private String problem;

	public War3CampaignW3f(final byte[] data) throws IOException {
		final MapFileInput in = new MapFileInput("war3campaign.w3f", data);
		this.version = in.readVersion();
		this.campaignVersion = in.readInt();
		this.editorVersion = in.readInt();
		this.name = in.readEndedString();
		this.difficulty = in.readEndedString();
		this.author = in.readEndedString();
		this.description = in.readEndedString();
		this.flags = in.readInt();
		this.backgroundIndex = in.readInt();
		this.backgroundModel = in.readEndedString();
		this.previewImage = in.readEndedString();
		this.ambientSoundIndex = in.readInt();
		this.ambientSound = in.readEndedString();
		this.fogStyle = in.readInt();
		this.fogStart = in.readFloat();
		this.fogEnd = in.readFloat();
		this.fogDensity = in.readFloat();
		// stored blue first
		this.fogColor[2] = in.readUInt8();
		this.fogColor[1] = in.readUInt8();
		this.fogColor[0] = in.readUInt8();
		this.fogColor[3] = in.readUInt8();
		this.interfaceRace = in.readInt();
		// The first format lists the buttons right after the interface race. Later editors put fields of their own
		// there, which no document describes; the lists are found where they read through to the end of the file.
		// Format 2 has one: the version of the background.
		final int listsAt = in.position();
		final int expectedSkipped = this.version >= 2 ? 1 : 0;
		int mostMissions = 0;
		for (int attempt = -1; attempt <= MAX_LATER_FIELDS; attempt++) {
			final int skipped = attempt < 0 ? expectedSkipped : attempt;
			if ((attempt >= 0) && (skipped == expectedSkipped)) {
				continue;
			}
			final int at = listsAt + (skipped * 4);
			if (at > data.length) {
				continue;
			}
			final List<Button> buttons = new ArrayList<>();
			final List<String> maps = new ArrayList<>();
			String damage = null;
			try {
				in.backTo(at);
				readLists(in, buttons, maps);
			}
			catch (final MapFileInput.DamagedException e) {
				damage = e.getMessage();
			}
			// In a damaged file the place that shows the most missions is that of the lists; another one may end with
			// the file by chance.
			final int missions = missions(buttons);
			if ((missions <= mostMissions) && ((damage != null) || (mostMissions > 0))) {
				continue;
			}
			mostMissions = missions;
			this.buttons = Collections.unmodifiableList(buttons);
			this.maps = Collections.unmodifiableList(maps);
			this.problem = damage;
			if (damage == null) {
				return;
			}
		}
		if (mostMissions == 0) {
			in.backTo(listsAt);
			in.at("the mission list", -1);
			throw in.damaged("no mission can be read");
		}
	}

	/** Reads the buttons and maps up to the end of the file, or to a place that does not read. */
	private static void readLists(final MapFileInput in, final List<Button> buttons, final List<String> maps)
			throws IOException {
		final int buttonCount = in.readInt();
		if (buttonCount < 0) {
			throw in.damaged("a count of " + buttonCount + " missions");
		}
		for (int i = 0; i < buttonCount; i++) {
			in.at("mission", i);
			final int buttonFlags = in.readInt();
			buttons.add(new Button(buttonFlags, in.readEndedString(), in.readEndedString(), in.readEndedString()));
		}
		in.at("the map list", -1);
		final int mapCount = in.readInt();
		if (mapCount < 0) {
			throw in.damaged("a count of " + mapCount + " maps");
		}
		for (int i = 0; i < mapCount; i++) {
			in.at("map", i);
			// A text before each map's path, empty in every campaign seen.
			in.readEndedString();
			maps.add(in.readEndedString());
		}
		if (in.remaining() > 0) {
			throw in.damaged("more bytes than the lists have");
		}
	}

	/** The buttons that start a map. */
	private static int missions(final List<Button> buttons) {
		int count = 0;
		for (final Button button : buttons) {
			final String path = button.getMapPath().toLowerCase(Locale.ROOT);
			if (path.endsWith(".w3x") || path.endsWith(".w3m")) {
				count++;
			}
		}
		return count;
	}

	/** What is wrong with the file, or null: the missions before a damaged place are there. */
	public String getProblem() {
		return this.problem;
	}

	public int getVersion() {
		return this.version;
	}

	public int getCampaignVersion() {
		return this.campaignVersion;
	}

	public int getEditorVersion() {
		return this.editorVersion;
	}

	public String getName() {
		return this.name;
	}

	/** The difficulty text the campaign screen shows (a campaign of fixed difficulty names its own). */
	public String getDifficulty() {
		return this.difficulty;
	}

	public String getAuthor() {
		return this.author;
	}

	public String getDescription() {
		return this.description;
	}

	public int getFlags() {
		return this.flags;
	}

	public boolean isVariableDifficulty() {
		return (this.flags & FLAG_VARIABLE_DIFFICULTY) != 0;
	}

	public boolean isExpansion() {
		return (this.flags & FLAG_EXPANSION) != 0;
	}

	/** One of the game's campaign backgrounds, or -1 for {@link #getBackgroundModel()}. */
	public int getBackgroundIndex() {
		return this.backgroundIndex;
	}

	public String getBackgroundModel() {
		return this.backgroundModel;
	}

	/** The picture the campaign shows itself with in the custom campaign list, in the campaign's files. */
	public String getPreviewImage() {
		return this.previewImage;
	}

	public int getAmbientSoundIndex() {
		return this.ambientSoundIndex;
	}

	public String getAmbientSound() {
		return this.ambientSound;
	}

	public int getFogStyle() {
		return this.fogStyle;
	}

	public float getFogStart() {
		return this.fogStart;
	}

	public float getFogEnd() {
		return this.fogEnd;
	}

	public float getFogDensity() {
		return this.fogDensity;
	}

	public int[] getFogColor() {
		return this.fogColor.clone();
	}

	/** The race whose interface the campaign screens wear: 0 human, 1 orc, 2 undead, 3 night elf; -1 for none. */
	public int getInterfaceRace() {
		return this.interfaceRace;
	}

	public List<Button> getButtons() {
		return this.buttons;
	}

	/** Every map of the campaign, those without a button too (maps that only other maps change to). */
	public List<String> getMaps() {
		return this.maps;
	}
}
