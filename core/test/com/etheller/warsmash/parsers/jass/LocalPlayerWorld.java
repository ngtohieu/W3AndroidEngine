package com.etheller.warsmash.parsers.jass;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.TimeZone;
import java.util.function.Supplier;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameStartTime;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/**
 * The game of {@link NativeTestWorld} as one player of a LAN game has it: with their race, keys, language, graphics,
 * screen, settings and clock. The game itself is the same for every player.
 */
final class LocalPlayerWorld implements AutoCloseable {
	/** The object data the texts and looks are asked of. */
	static final String ABILITY = "AHds";
	static final String[] UNITS = { "x001", "Xh01", "x0b1" };
	/** A name of a file, a label and a lightning that only the second player's graphics have. */
	static final String PACKAGE_ONLY = "hdonly";
	static final String FIELD = "asrt";
	static final String SHARED = "some";
	static final long START = 1_000_000_000L;

	final NativeTestWorld world;
	final AbilityDataUI abilityDataUI;
	private final boolean second;
	private final File preferences;
	private final Application app = Gdx.app;
	private final com.badlogic.gdx.Files files = Gdx.files;
	private final Graphics graphics = Gdx.graphics;
	private final TimeZone zone = TimeZone.getDefault();
	private final String preferencesBefore = System.getProperty("warsmash.prefs");

	/**
	 * @param second   whether this is the player who differs in everything but the language
	 * @param language what the texts of the game data begin with
	 */
	LocalPlayerWorld(final File folder, final boolean second, final String language) throws Exception {
		this.second = second;
		final File data = new File(folder, "data" + second + language);
		this.preferences = new File(folder, "preferences" + second);
		writeShared(new File(data, "all"), language);
		// the data with the graphics package laid over them
		writeShared(new File(data, "package"), language);
		writePackage(new File(data, "package"));
		write(new File(this.preferences, "CustomKeys.txt"), second ? "[" + ABILITY
				+ "]\r\nHotkey=J\r\nResearchhotkey=J\r\nUnhotkey=J\r\n[xi01]\r\nHotkey=J\r\n[Xh01]\r\nHotkey=J\r\n" : "");
		enter();
		this.world = new NativeTestWorld();
		this.world.renderAnswers.addAll(Arrays.asList("CreateSound", "SoundLabelInfo", "SoundLabelParams"));
		final DataSource shared = new FolderDataSource(new File(data, "all").toPath());
		final DataSource source = !second ? shared
				: new FolderDataSource(new File(data, "package").toPath()) {
					@Override
					public DataSource graphicsIndependent() {
						return shared;
					}
				};
		final StandardObjectData objects = new StandardObjectData(source,
				second ? GraphicsSet.REFORGED : GraphicsSet.CLASSIC);
		final Warcraft3MapRuntimeObjectData all = new Warcraft3MapRuntimeObjectData(objects.getStandardUnits(),
				objects.getStandardItems(), new DataTable(StringBundle.EMPTY), new DataTable(StringBundle.EMPTY),
				objects.getStandardAbilities(), objects.getStandardAbilityBuffs(), objects.getStandardUpgrades(), null,
				null);
		final GameUI gameUI = (GameUI) TestObjects.get(this.world.viewer, "gameUI");
		final DataTable skins = new DataTable(StringBundle.EMPTY);
		final Element skin = new Element(second ? "Orc" : "Human", skins);
		skin.setField("CommandButtonDisabledArtPath", second ? "Disabled\\orc" : "Disabled\\");
		skin.setField("RaceIcon", second ? "orc.blp" : "human.blp");
		TestObjects.set(gameUI, "skin", skin);
		TestObjects.set(gameUI, "skinData", skins);
		this.abilityDataUI = new AbilityDataUI(all, gameUI, this.world.viewer);
		final WorldEditStrings strings = new WorldEditStrings(source);
		final DataTable sounds = (DataTable) call("MapViewerLoading", "readInterfaceSounds",
				new Class<?>[] { DataSource.class, WorldEditStrings.class }, source, strings);
		final War3Map map = TestObjects.allocate(War3Map.class);
		TestObjects.set(map, "dataSource", source);
		TestObjects.set(this.world.viewer, "mapMpq", map);
		TestObjects.set(this.world.viewer, "allObjectData", all);
		TestObjects.set(this.world.viewer, "dataSource", source);
		TestObjects.set(this.world.viewer, "abilityDataUI", this.abilityDataUI);
		TestObjects.set(this.world.viewer, "worldEditStrings", strings);
		TestObjects.set(this.world.viewer, "uiSoundsTable", sounds);
		TestObjects.set(this.world.viewer, "uiSounds", new KeyedSounds(sounds, source));
		TestObjects.set(this.world.viewer, "simulationTables", new java.util.HashMap<>());
		TestObjects.set(this.world.viewer, "soundLabelParams", new java.util.HashMap<>());
		TestObjects.set(this.world.viewer, "localPlayerIndex", second ? 1 : 0);
		TestObjects.set(this.world.viewer, "viewedLocalPlayer", second ? 1 : 0);
		final WarcraftData simulated = (WarcraftData) TestObjects.get(this.world.game.getUnitData(), "unitData");
		for (final String unit : UNITS) {
			simulated.get(unit).setField("Profile", "Name", language + " unit");
		}
		registerStatic(ConversionNatives.class);
		registerStatic(ConfigNatives.class);
		this.world.game.setStartTime(new CGameStartTime(START, 3600));
		leave();
	}

	private static Object call(final String owner, final String name, final Class<?>[] types, final Object... values)
			throws Exception {
		final Method method = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x." + owner).getDeclaredMethod(name,
				types);
		method.setAccessible(true);
		return method.invoke(null, values);
	}

	/** The natives the map's lobby has too, which the small game leaves out. */
	private void registerStatic(final Class<?> natives) throws Exception {
		for (final Method method : natives.getDeclaredMethods()) {
			if (!method.getName().startsWith("register") || (method.getParameterCount() == 0)
					|| (method.getParameterTypes()[0] != JassProgram.class)) {
				continue;
			}
			final Object[] values = new Object[method.getParameterCount()];
			for (int i = 0; i < values.length; i++) {
				values[i] = argument(method.getParameterTypes()[i]);
			}
			method.setAccessible(true);
			method.invoke(null, values);
		}
	}

	private Object argument(final Class<?> type) {
		if (type == JassProgram.class) {
			return this.world.program;
		}
		if (type == HandleJassType.class) {
			return this.world.program.getGlobalScope().getHandleType("handle");
		}
		if (type == GameUI.class) {
			return this.world.viewer.getGameUI();
		}
		if (type == War3MapViewer.class) {
			return this.world.viewer;
		}
		if (type == War3MapConfig.class) {
			return new War3MapConfig(16);
		}
		if (type == CRaceManager.class) {
			return this.world.viewer.getGameData().getRaceManager();
		}
		if (type == Supplier.class) {
			return (Supplier<?>) this.world.game::getHandleIdAllocator;
		}
		return this.world.game;
	}

	JassValue call(final String name, final JassValue... arguments) {
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.world.program.getGlobalScope(), null);
	}

	/** Goes over to this player's machine. */
	void enter() {
		System.setProperty("warsmash.prefs", this.preferences.getPath());
		TimeZone.setDefault(TimeZone.getTimeZone(this.second ? "Asia/Tokyo" : "America/Los_Angeles"));
		final Preferences settings = (Preferences) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { Preferences.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getString":
						return this.second ? "grid" : args.length == 2 ? args[1] : "";
					case "getBoolean":
						return this.second;
					case "getInteger":
						return this.second ? 3 : 1;
					case "getFloat":
						return this.second ? 0.3f : 1f;
					case "contains":
						return this.second;
					default:
						return null;
					}
				});
		Gdx.app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Application.class },
				(proxy, method, args) -> method.getName().equals("getPreferences") ? settings : nothing(method));
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> method.getReturnType() == FileHandle.class
						? new FileHandle(new File(this.preferences, String.valueOf(args[0])))
						: null);
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "getWidth":
					case "getBackBufferWidth":
						return this.second ? 2400 : 1024;
					case "getHeight":
					case "getBackBufferHeight":
						return this.second ? 1080 : 768;
					default:
						return nothing(method);
					}
				});
	}

	void leave() {
		TimeZone.setDefault(this.zone);
		if (this.preferencesBefore == null) {
			System.clearProperty("warsmash.prefs");
		}
		else {
			System.setProperty("warsmash.prefs", this.preferencesBefore);
		}
		Gdx.app = this.app;
		Gdx.files = this.files;
		Gdx.graphics = this.graphics;
	}

	@Override
	public void close() {
		// lets go of the lines the checksum keeps for a game
		SimulationChecksum.gameClosed(this.world.game);
		leave();
	}

	private static Object nothing(final Method method) {
		final Class<?> type = method.getReturnType();
		if (type == boolean.class) {
			return false;
		}
		if (type == float.class) {
			return 0f;
		}
		if (type == long.class) {
			return 0L;
		}
		return type.isPrimitive() && (type != void.class) ? (Object) 0 : null;
	}

	private static void writeShared(final File all, final String language) throws IOException {
		write(new File(all, "UI/WorldEditStrings.txt"), "[WorldEditStrings]\r\n");
		write(new File(all, "UI/WorldEditGameStrings.txt"), "[WorldEditStrings]\r\n");
		final StringBuilder units = new StringBuilder();
		final StringBuilder unitRows = new StringBuilder();
		for (final String unit : UNITS) {
			units.append(look(unit, language)).append("file=").append(SHARED).append("\r\nfile:hd=big\r\nwalk=200\r\n")
					.append("walk:hd=250\r\n");
			unitRows.append(unit).append(',');
		}
		write(new File(all, "Units/UnitSkin.txt"), units.toString());
		write(new File(all, "Units/UnitUI.slk"), rows("unitUIID", UNITS));
		write(new File(all, "Units/ItemSkin.txt"), look("xi01", language) + look("xi02", language)
				+ "Description=" + language + " description\r\n");
		write(new File(all, "Units/ItemData.slk"), rows("itemID", "xi01", "xi02"));
		write(new File(all, "Units/AbilitySkin.txt"), look(ABILITY, language) + "Researchart=RaceIcon\r\n"
				+ "Unart=RaceIcon\r\nUnart:hd=unhd.blp\r\nResearchtip=" + language
				+ " learn (|cffffcc00D|r) - [|cffffcc00Level %d|r]\r\nResearchubertip=" + language + " learn it\r\n"
				+ "Researchhotkey=D\r\nUntip=" + language + " stop (|cffffcc00D|r)\r\nUnubertip=" + language
				+ " stop it\r\nUnhotkey=D\r\nCasterart=" + SHARED + ".mdl\r\nCasterart:hd=hd.mdl\r\n");
		write(new File(all, "Units/AbilityData.slk"), rows("alias", ABILITY));
		write(new File(all, "Units/AbilityMetaData.slk"), abilityFields("sort"));
		write(new File(all, "Units/UpgradeData.slk"), rows("upgradeid", "Rx01"));
		write(new File(all, "Units/UpgradeSkin.txt"), look("Rx01", language));
		write(new File(all, "UI/SoundInfo/UISounds.slk"), sounds(SHARED, "one.wav,two.wav,three.wav"));
		write(new File(all, "Splats/LightningData.slk"), rows("Name", SHARED));
		write(new File(all, "Splats/UberSplatData.slk"), rows("Name", SHARED));
		write(new File(all, "TerrainArt/Weather.slk"), rows("effectID", "RAhr"));
		write(new File(all, SHARED + ".blp"), "picture");
		write(new File(all, SHARED), "picture");
		// the file in the middle is only in the package, so that both the count and the lengths differ
		wave(new File(all, "Sound/one.wav"), 1);
		wave(new File(all, "Sound/three.wav"), 3);
		wave(new File(all, SHARED + ".wav"), 1);
		model(new File(all, SHARED + ".mdx"), 1000, 2000);
		model(new File(all, "big.mdx"), 1500, 2500);
	}

	private static void writePackage(final File graphics) throws IOException {
		write(new File(graphics, "UI/SoundInfo/UISounds.slk"), sounds(SHARED, "one.wav,two.wav,three.wav", PACKAGE_ONLY,
				"two.wav"));
		write(new File(graphics, "Splats/LightningData.slk"), rows("Name", SHARED, PACKAGE_ONLY));
		write(new File(graphics, "Splats/UberSplatData.slk"), rows("Name", SHARED, PACKAGE_ONLY));
		write(new File(graphics, "TerrainArt/Weather.slk"), rows("effectID", "RAhr", "HDhr"));
		write(new File(graphics, "Units/AbilityMetaData.slk"), abilityFields("alias"));
		write(new File(graphics, PACKAGE_ONLY), "picture");
		write(new File(graphics, PACKAGE_ONLY + ".blp"), "picture");
		wave(new File(graphics, "Sound/one.wav"), 5);
		wave(new File(graphics, "Sound/two.wav"), 6);
		wave(new File(graphics, SHARED + ".wav"), 7);
		wave(new File(graphics, PACKAGE_ONLY + ".wav"), 7);
		model(new File(graphics, SHARED + ".mdx"), 1700, 2700);
	}

	private static String look(final String id, final String language) {
		return "[" + id + "]\r\nArt=RaceIcon\r\nArt:hd=hd.blp\r\nHotkey=D\r\nButtonpos=1,1\r\nName=" + language + " name\r\n"
				+ "Tip=" + language + " tip (|cffffcc00D|r)\r\nUbertip=\"" + language + " text\"\r\n";
	}

	private static String rows(final String idColumn, final String... ids) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\r\nB;X2;Y").append(ids.length + 1)
				.append(";D0\r\nC;Y1;X1;K\"").append(idColumn).append("\"\r\nC;X2;K\"sort\"\r\n");
		for (int i = 0; i < ids.length; i++) {
			text.append("C;Y").append(i + 2).append(";X1;K\"").append(ids[i]).append("\"\r\nC;X2;K\"a").append(i)
					.append("\"\r\n");
		}
		return text.append("E\r\n").toString();
	}

	/** The one field of abilities there is, and the column of their data it reads. */
	private static String abilityFields(final String column) {
		return "ID;PWXL;N;E\r\nB;X4;Y2;D0\r\nC;Y1;X1;K\"ID\"\r\nC;X2;K\"field\"\r\nC;X3;K\"slk\"\r\nC;X4;K\"type\"\r\n"
				+ "C;Y2;X1;K\"" + FIELD + "\"\r\nC;X2;K\"" + column + "\"\r\nC;X3;K\"AbilityData\"\r\n"
				+ "C;X4;K\"string\"\r\nE\r\n";
	}

	private static String sounds(final String... labelsAndFiles) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\r\nB;X4;Y").append((labelsAndFiles.length / 2) + 1)
				.append(";D0\r\nC;Y1;X1;K\"SoundName\"\r\nC;X2;K\"FileNames\"\r\nC;X3;K\"DirectoryBase\"\r\nC;X4;K\"Volume\"\r\n");
		for (int i = 0; i < labelsAndFiles.length; i += 2) {
			text.append("C;Y").append((i / 2) + 2).append(";X1;K\"").append(labelsAndFiles[i]).append("\"\r\nC;X2;K\"")
					.append(labelsAndFiles[i + 1]).append("\"\r\nC;X3;K\"Sound\\\"\r\nC;X4;K127\r\n");
		}
		return text.append("E\r\n").toString();
	}

	private static void write(final File file, final String text) throws IOException {
		write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	private static void write(final File file, final byte[] bytes) throws IOException {
		Files.createDirectories(file.getParentFile().toPath());
		Files.write(file.toPath(), bytes);
	}

	private static void wave(final File file, final int seconds) throws IOException {
		final int rate = 8000;
		final ByteBuffer wave = ByteBuffer.allocate(44 + (rate * seconds)).order(ByteOrder.LITTLE_ENDIAN);
		wave.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + (rate * seconds));
		wave.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1)
				.putInt(rate).putInt(rate).putShort((short) 1).putShort((short) 8);
		wave.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(rate * seconds);
		write(file, wave.array());
	}

	/** A model of two ways to stand and one to walk. */
	private static void model(final File file, final long first, final long second) throws IOException {
		final MdlxModel model = new MdlxModel();
		model.setVersion(800);
		for (final String name : new String[] { "Stand - 1", "Stand - 2", "Walk" }) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { 0, name.equals("Stand - 1") ? first : second };
			model.sequences.addAll(Collections.singletonList(sequence));
		}
		final ByteBuffer bytes = model.saveMdx();
		final byte[] array = new byte[bytes.remaining()];
		bytes.get(array);
		write(file, array);
	}
}
