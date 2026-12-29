package com.etheller.warsmash.parsers.w3x.w3i;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.util.ParseUtils;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * war3map.w3i - the general map information file.
 */
public class War3MapW3i {
	private int version;
	private int saves;
	private int editorVersion;
	private int gameVersionMajor;
	private int gameVersionMinor;
	private int gameVersionPatch;
	private int gameVersionBuild;
	private String name;
	private String author;
	private String description;
	private String recommendedPlayers;
	private final float[] cameraBounds = new float[8];
	private final int[] cameraBoundsComplements = new int[4];
	private final int[] playableSize = new int[2];
	private long flags;
	private char tileset = 'A';
	private int campaignBackground;
	private String loadingScreenModel;
	private String loadingScreenText;
	private String loadingScreenTitle;
	private String loadingScreenSubtitle;
	private int gameDataSet;
	private String prologueScreenModel;
	private String prologueScreenText;
	private String prologueScreenTitle;
	private String prologueScreenSubtitle;
	private int useTerrainFog;
	private final float[] fogHeight = new float[2];
	private float fogDensity;
	private final short[] fogColor = new short[4];
	private int globalWeather;
	private String soundEnvironment;
	private char lightEnvironmentTileset;
	private final short[] waterVertexColor = new short[4];
	private final short[] unknown2ProbablyLua = new short[4];
	private long supportedModes;
	private long gameDataVersion;
	private int raceHud;
	private final float[] fogHeightRange = new float[2];
	private final float[] fogLinearRange = new float[2];
	private float fogMaxOpacity;
	private int fogDrawOverSky;
	private final int[] cameraZoom = new int[3];
	private final int[] hdWater = new int[7];
	private final short[] hdWaterOverrideColor = new short[4];
	private int hdWaterEnvmapReflectivity;
	private final short[] alphaTileMinimapColor = new short[4];
	private final List<Player> players = new ArrayList<>();
	private final List<Force> forces = new ArrayList<>();
	private final List<UpgradeAvailabilityChange> upgradeAvailabilityChanges = new ArrayList<>();
	private final List<TechAvailabilityChange> techAvailabilityChanges = new ArrayList<>();
	private final List<RandomUnitTable> randomUnitTables = new ArrayList<>();
	private final List<RandomItemTable> randomItemTables = new ArrayList<>();
	private String problem;

	public War3MapW3i(final InputStream stream) throws IOException {
		if (stream != null) {
			load(new MapFileInput("war3map.w3i", stream));
		}
	}

	private void load(final MapFileInput stream) throws IOException {
		this.version = stream.readVersion();
		this.saves = stream.readInt();
		this.editorVersion = stream.readInt();

		if (this.version >= 27) {
			this.gameVersionMajor = stream.readInt();
			this.gameVersionMinor = stream.readInt();
			this.gameVersionPatch = stream.readInt();
			this.gameVersionBuild = stream.readInt();
		}

		this.name = stream.readString();
		this.author = stream.readString();
		this.description = stream.readString();
		this.recommendedPlayers = stream.readString();
		stream.readFloats(this.cameraBounds);
		stream.readInts(this.cameraBoundsComplements);
		stream.readInts(this.playableSize);
		this.flags = stream.readUInt32();
		this.tileset = (char) stream.readUInt8();
		this.campaignBackground = stream.readInt();
		if (this.version >= 39) {
			this.raceHud = stream.readInt();
		}

		if (this.version > 24) {
			this.loadingScreenModel = stream.readString();
		}

		this.loadingScreenText = stream.readString();
		this.loadingScreenTitle = stream.readString();
		this.loadingScreenSubtitle = stream.readString();
		this.gameDataSet = stream.readInt();

		if (this.version > 24) {
			this.prologueScreenModel = stream.readString();
		}

		this.prologueScreenText = stream.readString();
		this.prologueScreenTitle = stream.readString();
		this.prologueScreenSubtitle = stream.readString();

		if (this.version > 24) {
			this.useTerrainFog = stream.readInt();
			stream.readFloats(this.fogHeight);
			this.fogDensity = stream.readFloat();
			stream.readUInt8s(this.fogColor);
			if (this.version >= 39) {
				stream.readFloats(this.fogHeightRange);
				stream.readFloats(this.fogLinearRange);
				this.fogMaxOpacity = stream.readFloat();
				this.fogDrawOverSky = stream.readInt();
			}
			this.globalWeather = stream.readInt(); // TODO probably war3id, right?
			this.soundEnvironment = stream.readString();
			this.lightEnvironmentTileset = (char) stream.readUInt8();
			stream.readUInt8s(this.waterVertexColor);
		}

		if (this.version > 27) {
			stream.readUInt8s(this.unknown2ProbablyLua);
		}
		if (this.version > 30) {
			this.supportedModes = stream.readUInt32();
			this.gameDataVersion = stream.readUInt32();
		}
		else {
			this.gameDataVersion = -1; // indicate to the outside that this was unspecified
		}
		if (this.version >= 32) {
			this.cameraZoom[0] = stream.readInt();
			this.cameraZoom[1] = stream.readInt();
		}
		if (this.version >= 33) {
			this.cameraZoom[2] = stream.readInt();
		}
		if (this.version >= 39) {
			stream.readInts(this.hdWater);
			stream.readUInt8s(this.hdWaterOverrideColor);
			this.hdWaterEnvmapReflectivity = stream.readInt();
			stream.readUInt8s(this.alphaTileMinimapColor);
		}

		// Format 39 player records of the 2.0 campaign maps (editor 6117, 6127) have no race HUD; later editors (6140
		// melee maps, 7003 campaign maps) write it.
		final boolean playerRaceHud = (this.version >= 39) && (this.editorVersion > 6127);
		try {
			readTables(stream, playerRaceHud);
		}
		catch (final MapFileInput.DamagedException e) {
			if (this.players.isEmpty()) {
				throw e;
			}
			this.problem = e.getMessage();
		}
	}

	/** The players, the forces and the optional tables; with a player there, the game starts with those that read. */
	private void readTables(final MapFileInput stream, final boolean playerRaceHud) throws IOException {
		for (int i = 0, l = stream.readInt(); i < l; i++) {
			final Player player = new Player();

			stream.at("player", i);
			player.load(stream, this.version, playerRaceHud);

			this.players.add(player);
		}

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			final Force force = new Force();

			stream.at("force", i);
			force.load(stream);

			this.forces.add(force);
		}

		// The optional tables may end the file early; what is left of a file is either a table count or a lone byte that
		// protected maps put there (the editor writes 0xFF).
		if (stream.remaining() >= 4) {
			for (int i = 0, l = stream.readInt(); i < l; i++) {
				final UpgradeAvailabilityChange upgradeAvailabilityChange = new UpgradeAvailabilityChange();

				stream.at("upgrade change", i);
				upgradeAvailabilityChange.load(stream);

				this.upgradeAvailabilityChanges.add(upgradeAvailabilityChange);
			}
		}

		if (stream.remaining() >= 4) {
			for (int i = 0, l = stream.readInt(); i < l; i++) {
				final TechAvailabilityChange techAvailabilityChange = new TechAvailabilityChange();

				stream.at("tech change", i);
				techAvailabilityChange.load(stream);

				this.techAvailabilityChanges.add(techAvailabilityChange);
			}
		}

		if (stream.remaining() >= 4) {
			for (int i = 0, l = stream.readInt(); i < l; i++) {
				final RandomUnitTable randomUnitTable = new RandomUnitTable();

				stream.at("random unit table", i);
				randomUnitTable.load(stream);

				this.randomUnitTables.add(randomUnitTable);
			}
		}

		if (this.version > 24) {
			if (stream.remaining() >= 4) {
				for (int i = 0, l = stream.readInt(); i < l; i++) {
					final RandomItemTable randomItemTable = new RandomItemTable();

					stream.at("random item table", i);
					randomItemTable.load(stream);

					this.randomItemTables.add(randomItemTable);
				}
			}
		}
	}

	/** What is wrong with the file, or null: a part of it that does not read is left out from there on. */
	public String getProblem() {
		return this.problem;
	}

	public void save(final LittleEndianDataOutputStream stream) throws IOException {
		stream.writeInt(this.version);
		stream.writeInt(this.saves);
		stream.writeInt(this.editorVersion);

		if (this.version >= 27) {
			stream.writeInt(this.gameVersionMajor);
			stream.writeInt(this.gameVersionMinor);
			stream.writeInt(this.gameVersionPatch);
			stream.writeInt(this.gameVersionBuild);
		}

		ParseUtils.writeWithNullTerminator(stream, this.name);
		ParseUtils.writeWithNullTerminator(stream, this.author);
		ParseUtils.writeWithNullTerminator(stream, this.description);
		ParseUtils.writeWithNullTerminator(stream, this.recommendedPlayers);
		ParseUtils.writeFloatArray(stream, this.cameraBounds);
		ParseUtils.writeInt32Array(stream, this.cameraBoundsComplements);
		ParseUtils.writeInt32Array(stream, this.playableSize);
		ParseUtils.writeUInt32(stream, this.flags);
		stream.write((byte) this.tileset);
		stream.writeInt(this.campaignBackground);
		if (this.version >= 39) {
			stream.writeInt(this.raceHud);
		}

		if (this.version > 24) {
			ParseUtils.writeWithNullTerminator(stream, this.loadingScreenModel);
		}

		ParseUtils.writeWithNullTerminator(stream, this.loadingScreenText);
		ParseUtils.writeWithNullTerminator(stream, this.loadingScreenTitle);
		ParseUtils.writeWithNullTerminator(stream, this.loadingScreenSubtitle);
		stream.writeInt(this.gameDataSet);

		if (this.version > 24) {
			ParseUtils.writeWithNullTerminator(stream, this.prologueScreenModel);
		}

		ParseUtils.writeWithNullTerminator(stream, this.prologueScreenText);
		ParseUtils.writeWithNullTerminator(stream, this.prologueScreenTitle);
		ParseUtils.writeWithNullTerminator(stream, this.prologueScreenSubtitle);

		if (this.version > 24) {
			stream.writeInt(this.useTerrainFog);
			ParseUtils.writeFloatArray(stream, this.fogHeight);
			stream.writeFloat(this.fogDensity);
			ParseUtils.writeUInt8Array(stream, this.fogColor);
			if (this.version >= 39) {
				ParseUtils.writeFloatArray(stream, this.fogHeightRange);
				ParseUtils.writeFloatArray(stream, this.fogLinearRange);
				stream.writeFloat(this.fogMaxOpacity);
				stream.writeInt(this.fogDrawOverSky);
			}
			stream.writeInt(this.globalWeather); // TODO War3ID???
			ParseUtils.writeWithNullTerminator(stream, this.soundEnvironment);
			stream.write((byte) this.lightEnvironmentTileset);
			ParseUtils.writeUInt8Array(stream, this.waterVertexColor);
		}

		if (this.version > 27) {
			ParseUtils.writeUInt8Array(stream, this.unknown2ProbablyLua);
		}

		if (this.version > 30) {
			ParseUtils.writeUInt32(stream, this.supportedModes);
			ParseUtils.writeUInt32(stream, this.gameDataVersion);
		}
		if (this.version >= 32) {
			stream.writeInt(this.cameraZoom[0]);
			stream.writeInt(this.cameraZoom[1]);
		}
		if (this.version >= 33) {
			stream.writeInt(this.cameraZoom[2]);
		}
		if (this.version >= 39) {
			ParseUtils.writeInt32Array(stream, this.hdWater);
			ParseUtils.writeUInt8Array(stream, this.hdWaterOverrideColor);
			stream.writeInt(this.hdWaterEnvmapReflectivity);
			ParseUtils.writeUInt8Array(stream, this.alphaTileMinimapColor);
		}

		final boolean playerRaceHud = (this.version >= 39) && (this.editorVersion > 6127);
		ParseUtils.writeUInt32(stream, this.players.size());

		for (final Player player : this.players) {
			player.save(stream, this.version, playerRaceHud);
		}

		ParseUtils.writeUInt32(stream, this.forces.size());

		for (final Force force : this.forces) {
			force.save(stream);
		}

		ParseUtils.writeUInt32(stream, this.upgradeAvailabilityChanges.size());

		for (final UpgradeAvailabilityChange change : this.upgradeAvailabilityChanges) {
			change.save(stream);
		}

		ParseUtils.writeUInt32(stream, this.techAvailabilityChanges.size());

		for (final TechAvailabilityChange change : this.techAvailabilityChanges) {
			change.save(stream);
		}

		ParseUtils.writeUInt32(stream, this.randomUnitTables.size());

		for (final RandomUnitTable table : this.randomUnitTables) {
			table.save(stream);
		}

		if (this.version > 24) {
			ParseUtils.writeUInt32(stream, this.randomItemTables.size());

			for (final RandomItemTable table : this.randomItemTables) {
				table.save(stream);
			}
		}

	}

	public int getByteLength() {
		int size = 111 + this.name.length() + this.author.length() + this.description.length()
				+ this.recommendedPlayers.length() + this.loadingScreenText.length() + this.loadingScreenTitle.length()
				+ this.loadingScreenSubtitle.length() + this.prologueScreenText.length()
				+ this.prologueScreenTitle.length() + this.prologueScreenSubtitle.length();

		for (final Player player : this.players) {
			size += player.getByteLength();
		}

		for (final Force force : this.forces) {
			size += force.getByteLength();
		}

		size += this.upgradeAvailabilityChanges.size() * 16;

		size += this.techAvailabilityChanges.size() * 8;

		for (final RandomUnitTable table : this.randomUnitTables) {
			size += table.getByteLength();
		}

		if (this.version > 24) {
			size += 36 + this.loadingScreenModel.length() + this.prologueScreenModel.length()
					+ this.soundEnvironment.length();

			for (final RandomItemTable table : this.randomItemTables) {
				size += table.getByteLength();
			}
		}

		return size;
	}

	public int getVersion() {
		return this.version;
	}

	public int getSaves() {
		return this.saves;
	}

	public int getEditorVersion() {
		return this.editorVersion;
	}

	public String getName() {
		return this.name;
	}

	public String getAuthor() {
		return this.author;
	}

	public String getDescription() {
		return this.description;
	}

	public String getRecommendedPlayers() {
		return this.recommendedPlayers;
	}

	public float[] getCameraBounds() {
		return this.cameraBounds;
	}

	public int[] getCameraBoundsComplements() {
		return this.cameraBoundsComplements;
	}

	public int[] getPlayableSize() {
		return this.playableSize;
	}

	public long getFlags() {
		return this.flags;
	}

	public char getTileset() {
		return this.tileset;
	}

	public int getCampaignBackground() {
		return this.campaignBackground;
	}

	/** The race whose interface the map is played with, as a race preference; 0 or "selectable" for that of the player. */
	public int getRaceHud() {
		return this.raceHud;
	}

	public String getLoadingScreenModel() {
		return this.loadingScreenModel;
	}

	public String getLoadingScreenText() {
		return this.loadingScreenText;
	}

	public String getLoadingScreenTitle() {
		return this.loadingScreenTitle;
	}

	public String getLoadingScreenSubtitle() {
		return this.loadingScreenSubtitle;
	}

	public int getGameDataSet() {
		return this.gameDataSet;
	}

	public void setGameDataSet(int gameDataSet) {
		this.gameDataSet = gameDataSet;
	}

	public String getPrologueScreenModel() {
		return this.prologueScreenModel;
	}

	public String getPrologueScreenText() {
		return this.prologueScreenText;
	}

	public String getPrologueScreenTitle() {
		return this.prologueScreenTitle;
	}

	public String getPrologueScreenSubtitle() {
		return this.prologueScreenSubtitle;
	}

	public int getUseTerrainFog() {
		return this.useTerrainFog;
	}

	public float[] getFogHeight() {
		return this.fogHeight;
	}

	public float getFogDensity() {
		return this.fogDensity;
	}

	public float[] getFogHeightRange() {
		return this.fogHeightRange;
	}

	public boolean isFogDrawOverSky() {
		return this.fogDrawOverSky != 0;
	}

	public float[] getFogLinearRange() {
		return this.fogLinearRange;
	}

	public float getFogMaxOpacity() {
		return this.fogMaxOpacity;
	}

	public short[] getFogColor() {
		return this.fogColor;
	}

	public int getGlobalWeather() {
		return this.globalWeather;
	}

	public String getSoundEnvironment() {
		return this.soundEnvironment;
	}

	public char getLightEnvironmentTileset() {
		return this.lightEnvironmentTileset;
	}

	public short[] getWaterVertexColor() {
		return this.waterVertexColor;
	}

	public short[] getUnknown2() {
		return this.unknown2ProbablyLua;
	}

	public long getSupportedModes() {
		return this.supportedModes;
	}

	public long getGameDataVersion() {
		return this.gameDataVersion;
	}

	public void setSupportedModes(long supportedModes) {
		this.supportedModes = supportedModes;
	}

	public void setGameDataVersion(long gameDataVersion) {
		this.gameDataVersion = gameDataVersion;
	}

	public List<Player> getPlayers() {
		return this.players;
	}

	public List<Force> getForces() {
		return this.forces;
	}

	public List<UpgradeAvailabilityChange> getUpgradeAvailabilityChanges() {
		return this.upgradeAvailabilityChanges;
	}

	public List<TechAvailabilityChange> getTechAvailabilityChanges() {
		return this.techAvailabilityChanges;
	}

	public List<RandomUnitTable> getRandomUnitTables() {
		return this.randomUnitTables;
	}

	public List<RandomItemTable> getRandomItemTables() {
		return this.randomItemTables;
	}

	public int getGameVersionMajor() {
		return this.gameVersionMajor;
	}

	public int getGameVersionMinor() {
		return this.gameVersionMinor;
	}

	public boolean hasFlag(final int mapFlag) {
		return (this.flags & mapFlag) != 0;
	}
}
