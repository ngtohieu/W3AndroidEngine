package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.touch.MouseDirection;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * Every setting of the Options and Controls pages, found by itself in the shared tables and in the source of both
 * launchers: what the launcher stores the game reads after a restart, what the game stores the launcher shows, and a
 * file with odd or missing values gives both the same.
 */
class SettingsTableTest {
	private static final Path[] PAGES = { Paths.get("../android/src/com/etheller/warsmash/android/OptionsPage.java"),
		Paths.get("../desktop/src/com/etheller/warsmash/desktop/launcher/LauncherScreen.java") };
	/** A [Touch] number of a page: its key, its default and its range. */
	private static final Pattern TOUCH_NUMBER = Pattern
			.compile("\"(\\w+)\",\\s*(\\d+),\\s*(\\d+),\\s*(\\d+),\\s*(?:R\\.string\\.|\")options_(?:dp|ms)\\b");
	private static final Pattern TOUCH_KEY = Pattern.compile("setTouch\\(\"(\\w+)\"");
	private static final int[] ODD = { -1, 7, 500, Integer.MIN_VALUE, Integer.MAX_VALUE };

	@TempDir
	File temp;
	private Runnable restoreGdx;
	private com.badlogic.gdx.Files filesBefore;
	private File rootBefore;

	@BeforeEach
	void standIns() {
		this.restoreGdx = new NoDrawing().install();
		this.filesBefore = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> "absolute".equals(method.getName())
						? new FileHandle((String) args[0]) : new FileHandle(new File(this.temp, (String) args[0])));
		this.rootBefore = StorageRoot.root();
		StorageRoot.set(this.temp);
	}

	@AfterEach
	void restore() throws Exception {
		StorageRoot.set(this.rootBefore);
		final Field current = GameOptions.class.getDeclaredField("current");
		current.setAccessible(true);
		current.set(null, null);
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		Gdx.files = this.filesBefore;
		this.restoreGdx.run();
	}

	private File ini() {
		return new File(this.temp, "warsmash.ini");
	}

	private File options() {
		return CSaveStorage.profileFile("Options.dat").file();
	}

	/** The settings as a new start of the launcher reads them. */
	private EngineSettings launcher() {
		final File folder = options().getParentFile();
		return new EngineSettings(folder.getParentFile(), folder.getName(), ini());
	}

	/** The settings as a new start of the game reads them. */
	private GameOptions game() {
		GameOptions.reload();
		return GameOptions.get();
	}

	private DataTable table() throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		if (ini().isFile()) {
			table.readTXT(new FileInputStream(ini()), true);
		}
		return table;
	}

	private TouchSettings touch() throws IOException {
		return TouchSettings.fromIni(table().get("Touch"), 1, ControlScheme.TOUCH);
	}

	private static int[] values(final LauncherOptions.Row row) {
		switch (row.kind) {
		case CHECK:
			return new int[] { 0, 1 };
		case RADIO:
			final int[] all = new int[row.choices.size()];
			for (int i = 0; i < all.length; i++) {
				all[i] = i;
			}
			return all;
		default:
			return new int[] { 0, 1, 49, 100 };
		}
	}

	/** What the game's options answer, by the name after is, get or shown. */
	private static Map<String, Integer> answers(final GameOptions options) throws ReflectiveOperationException {
		final Map<String, Integer> answers = new TreeMap<>();
		for (final Method method : GameOptions.class.getMethods()) {
			final Matcher name = Pattern.compile("(?:is|get|shown)([A-Z]\\w*)").matcher(method.getName());
			if ((method.getParameterCount() == 0) && name.matches() && (method.getDeclaringClass() == GameOptions.class)) {
				if (method.getReturnType() == boolean.class) {
					answers.put(name.group(1), (Boolean) method.invoke(options) ? 1 : 0);
				}
				else if (method.getReturnType() == int.class) {
					answers.put(name.group(1), (Integer) method.invoke(options));
				}
			}
		}
		return answers;
	}

	private static Method setter(final String name) {
		for (final Method method : GameOptions.class.getMethods()) {
			if (method.getName().equals("set" + name) && (method.getParameterCount() == 1)) {
				return method;
			}
		}
		return null;
	}

	/** The game's name of the row's setting, with a ! before it when the game keeps the opposite; the row is changed. */
	private String nameInGame(final LauncherOptions.Row row) throws ReflectiveOperationException {
		final List<String> same = new ArrayList<>();
		final List<String> opposite = new ArrayList<>();
		boolean first = true;
		for (final int value : values(row)) {
			row.set(launcher(), value);
			assertEquals(value, row.value(launcher()), row.key + " in the launcher after a restart");
			final Map<String, Integer> answers = answers(game());
			if (first) {
				same.addAll(answers.keySet());
				opposite.addAll(answers.keySet());
				first = false;
			}
			same.removeIf(name -> (setter(name) == null) || (answers.get(name) != value));
			opposite.removeIf(name -> (setter(name) == null) || (row.kind != LauncherOptions.Kind.CHECK)
					|| (answers.get(name) != (1 - value)));
		}
		assertEquals(1, same.size() + opposite.size(), row.key + " is not one setting of the game: " + same + opposite);
		return same.isEmpty() ? "!" + opposite.get(0) : same.get(0);
	}

	@Test
	void everySettingIsReadByTheGameAndShownByTheLauncherAfterwards() throws Exception {
		final Map<String, String> names = new LinkedHashMap<>();
		for (final LauncherOptions.Row row : LauncherOptions.ALL) {
			options().delete();
			final String found = nameInGame(row);
			assertEquals(null, names.put(found, row.key), found + " is the setting of two rows");
			final boolean opposite = found.startsWith("!");
			final Method set = setter(opposite ? found.substring(1) : found);
			for (final int value : values(row)) {
				final int stored = opposite ? 1 - value : value;
				final GameOptions options = game();
				set.invoke(options, set.getParameterTypes()[0] == boolean.class ? (Object) (stored != 0) : (Object) stored);
				assertTrue(options.save());
				assertEquals(value, row.value(launcher()), row.key + " set in the game");
			}
		}
		assertEquals(LauncherOptions.ALL.size(), names.size());
	}

	@Test
	void everySettingNeverSetIsTheSameInTheLauncherAndInTheGame() throws Exception {
		final Map<LauncherOptions.Row, String> names = new LinkedHashMap<>();
		for (final LauncherOptions.Row row : LauncherOptions.ALL) {
			options().delete();
			names.put(row, nameInGame(row));
		}
		options().delete();
		final GameOptions options = game();
		// A started game tells its shadows, which the graphics decide while the player chose none.
		options.noteStartedUnitShadows(LauncherOptions.unitShadowsDefault(launcher()));
		options.noteStartedReforged(launcher().graphicsSet() != GraphicsSet.CLASSIC);
		final Map<String, Integer> answers = answers(options);
		for (final Map.Entry<LauncherOptions.Row, String> entry : names.entrySet()) {
			final boolean opposite = entry.getValue().startsWith("!");
			final int answer = answers.get(opposite ? entry.getValue().substring(1) : entry.getValue());
			assertEquals(entry.getKey().value(launcher()), opposite ? 1 - answer : answer, entry.getKey().key);
		}
	}

	@Test
	void anOddNumberIsTheSameSettingInTheLauncherAndInTheGame() throws Exception {
		for (final LauncherOptions.Row row : LauncherOptions.ALL) {
			options().delete();
			final String found = nameInGame(row);
			final boolean opposite = found.startsWith("!");
			for (final int odd : ODD) {
				options().delete();
				launcher().setNumber(row.key, odd);
				final int shown = row.value(launcher());
				final int answer = answers(game()).get(opposite ? found.substring(1) : found);
				assertEquals(shown, opposite ? 1 - answer : answer, row.key + "=" + odd);
				final int[] values = values(row);
				assertTrue((shown >= 0) && (shown <= values[values.length - 1]), row.key + "=" + odd + " shows " + shown);
			}
		}
	}

	@Test
	void aCutOptionsFileKeepsWhatCouldBeRead() throws Exception {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(3);
		out.writeUTF("musicVolume");
		out.writeInt(15);
		out.writeUTF("soundVolume");
		options().getParentFile().mkdirs();
		Files.write(options().toPath(), bytes.toByteArray());
		assertEquals(15, LauncherOptions.MUSIC_VOLUME.value(launcher()));
		assertEquals(100, LauncherOptions.SOUND_VOLUME.value(launcher()));
		assertEquals(15, game().getMusicVolume());
		assertEquals(100, game().getSoundVolume());
	}

	@Test
	void theNextGameOfTheSameProcessPlaysWithWhatTheLauncherChanged() throws Exception {
		LauncherOptions.MUSIC_VOLUME.set(launcher(), 20);
		assertEquals(20, game().getMusicVolume());
		LauncherOptions.MUSIC_VOLUME.set(launcher(), 70);
		final LaunchRequest request = new LaunchRequest();
		request.mapFile = "Maps\\Any.w3x";
		request.prepare(TestObjects.allocate(WarsmashGdxMenuScreen.class));
		assertEquals(70, GameOptions.get().getMusicVolume());
	}

	// ---------------------------------------------------------------- warsmash.ini

	/** The [Touch] numbers of a page: default, least and most by key. */
	private static Map<String, List<Integer>> touchNumbers(final Path page) throws IOException {
		final Map<String, List<Integer>> found = new TreeMap<>();
		final Matcher matcher = TOUCH_NUMBER
				.matcher(new String(Files.readAllBytes(page), StandardCharsets.UTF_8));
		while (matcher.find()) {
			found.put(matcher.group(1), Arrays.asList(Integer.valueOf(matcher.group(2)),
					Integer.valueOf(matcher.group(3)), Integer.valueOf(matcher.group(4))));
		}
		return found;
	}

	private static Map<String, Object> fields(final TouchSettings settings) throws IllegalAccessException {
		final Map<String, Object> values = new TreeMap<>();
		for (final Field field : TouchSettings.class.getFields()) {
			if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
				values.put(field.getName(), field.get(settings));
			}
		}
		// These say nothing by equality.
		values.remove("hudLayout");
		values.remove("arena");
		return values;
	}

	@Test
	void everyTouchNumberOfBothLaunchersReachesTheGameAndHasItsDefault() throws Exception {
		final Map<String, List<Integer>> android = touchNumbers(PAGES[0]);
		final Map<String, List<Integer>> desktop = touchNumbers(PAGES[1]);
		assertTrue(android.keySet().containsAll(desktop.keySet()), android + " " + desktop);
		assertTrue(desktop.size() >= 3, desktop.toString());
		for (final Map.Entry<String, List<Integer>> entry : android.entrySet()) {
			final String key = entry.getKey();
			final List<Integer> numbers = entry.getValue();
			if (desktop.containsKey(key)) {
				assertEquals(desktop.get(key), numbers, key + " differs between the launchers");
			}
			ini().delete();
			final Map<String, Object> unset = fields(touch());
			launcher().setTouch(key, numbers.get(0).toString());
			assertEquals(unset, fields(touch()), key + " is played with another default than the page shows");
			for (final int value : new int[] { numbers.get(1), numbers.get(2) }) {
				launcher().setTouch(key, Integer.toString(value));
				final Map<String, Object> changed = fields(touch());
				changed.entrySet().removeAll(unset.entrySet());
				assertEquals(1, changed.size(), key);
				assertEquals(value, ((Number) changed.values().iterator().next()).intValue(), key);
			}
		}
	}

	@Test
	void everyTouchKeyThePagesWriteIsReadByTheGame() throws Exception {
		final TreeSet<String> keys = new TreeSet<>();
		for (final Path page : PAGES) {
			final Matcher matcher = TOUCH_KEY.matcher(new String(Files.readAllBytes(page), StandardCharsets.UTF_8));
			while (matcher.find()) {
				keys.add(matcher.group(1));
			}
		}
		// The captured mouse is Android's; its launcher activity reads the step.
		assertTrue(keys.remove("MouseSensitivity"));
		for (final String key : keys) {
			boolean read = false;
			for (final String value : new String[] { "Off", "Allow", "400" }) {
				ini().delete();
				final Map<String, Object> unset = fields(touch());
				launcher().setTouch(key, value);
				read |= !unset.equals(fields(touch()));
			}
			assertTrue(read, key);
		}
	}

	@Test
	void everyArenaSettingReachesTheGameAndComesBack() throws Exception {
		for (final ArenaSetting setting : ArenaSetting.values()) {
			for (int value = setting.min; value <= setting.max; value += setting.step) {
				launcher().setArena(setting, value);
				assertEquals(value, launcher().arena(setting), setting.key);
				assertEquals(value, launcher().arenaSettings().value(setting), setting.key);
				assertEquals(value, touch().arena.value(setting), setting.key);
			}
			launcher().setArena(setting, setting.fallback);
		}
		for (final ArenaSetting setting : ArenaSetting.values()) {
			for (final String odd : new String[] { "", "-", "many", "-4", "1e9", "NaN" }) {
				launcher().setTouch(setting.key, odd);
				final ArenaSettings played = touch().arena;
				assertEquals(launcher().arena(setting), played.value(setting), setting.key + "=" + odd);
				assertEquals(setting.clamp(played.value(setting)), played.value(setting), setting.key + "=" + odd);
			}
		}
	}

	@Test
	void theSchemesAndTheSizeAreWhatTheLauncherShows() throws Exception {
		for (final ControlScheme scheme : ControlScheme.values()) {
			launcher().setControlScheme(scheme);
			assertEquals(scheme, touch().controlScheme);
			assertEquals(scheme, launcher().controlScheme(ControlScheme.TOUCH));
		}
		launcher().setExperimentalControls(true);
		for (final TouchLayout layout : TouchLayout.selectable(true)) {
			launcher().setTouchLayout(layout);
			assertEquals(layout, touch().touchLayout);
			assertEquals(layout, launcher().touchLayout());
		}
		for (final TouchLayout layout : TouchLayout.selectable(true)) {
			launcher().setExperimentalControls(true);
			launcher().setTouchLayout(layout);
			launcher().setExperimentalControls(false);
			assertEquals(layout.experimental ? TouchLayout.SMART : layout, launcher().touchLayout());
			assertEquals(launcher().touchLayout(), touch().touchLayout);
		}
		for (int percent = TouchSettings.MIN_HUD_PERCENT; percent <= 150; percent += TouchSettings.HUD_STEP_PERCENT) {
			launcher().setHudScalePercent(percent);
			assertEquals(percent, launcher().hudScalePercent());
			assertEquals(percent / 100f, touch().hudScale);
		}
		assertEquals(100, launcher().groupButtonPercent());
		assertEquals(1f, touch().groupButtonScale);
		for (int percent = 100; percent <= 200; percent += TouchSettings.GROUP_BUTTON_STEP_PERCENT) {
			launcher().setGroupButtonPercent(percent);
			assertEquals(percent, launcher().groupButtonPercent());
			assertEquals(percent / 100f, touch().groupButtonScale);
		}
	}

	@Test
	void aSavedGroupButtonSizeBetweenTheStepsIsTheNearestOne() throws Exception {
		launcher().setTouch("GroupButtonScale", "1.33");
		assertEquals(135, launcher().groupButtonPercent());
		assertEquals(1.35f, touch().groupButtonScale);
		assertEquals(5, TouchSettings.GROUP_BUTTON_STEP_PERCENT);
	}

	@Test
	void theRemovedUpsideDownIsKeptAsBothMouseSwitches() throws Exception {
		assertFalse(launcher().mouseInvertedX());
		launcher().setTouch("MouseDirection", "UPSIDE_DOWN");
		assertTrue(launcher().mouseInvertedX());
		assertTrue(launcher().mouseInvertedY());
		launcher().setMouseDirection(MouseDirection.TURNED_LEFT);
		assertTrue(launcher().mouseInvertedX());
		assertTrue(launcher().mouseInvertedY());
		launcher().setMouseInverted(false, true);
		assertFalse(launcher().mouseInvertedX());
		assertTrue(launcher().mouseInvertedY());
	}

	@Test
	void aPlayerWhoNeverChoseALayoutPlaysTheOneShown() throws Exception {
		assertFalse(ini().exists());
		assertEquals(launcher().touchLayout(), touch().touchLayout);
		assertEquals(launcher().boxHoldMs(), touch().boxHoldMs);
	}

	@Test
	void anUnreadableTouchNumberIsTheDefaultAndNeverKeepsTheGameShut() throws Exception {
		final TreeSet<String> keys = new TreeSet<>(touchNumbers(PAGES[0]).keySet());
		keys.addAll(Arrays.asList("BoxHoldMs", "MagnetTapDp", "HudScale", "GroupButtonScale", "PenSlopDp", "TapMaxMs", "PinchStartRatio",
				"EdgeScrollSpeed"));
		final Map<String, Object> unset = fields(touch());
		for (final String key : keys) {
			for (final String odd : new String[] { "", " ", "soon", "NaN", "Infinity", "1,5x" }) {
				ini().delete();
				launcher().setTouch(key, odd);
				assertEquals(unset, fields(touch()), key + "=" + odd);
			}
		}
	}

	@Test
	void theRangesOfTheLauncherHoldInTheGame() throws Exception {
		for (final String odd : new String[] { "-3", "500", "20.4", "250 // tried", "0" }) {
			launcher().setTouch("MagnetTapDp", odd);
			assertEquals(launcher().magnetTapDp(), touch().magnetTapPx, 0.5f, odd);
			launcher().setTouch("BoxHoldMs", odd);
			assertEquals(launcher().boxHoldMs(), touch().boxHoldMs, odd);
			launcher().setTouch("HudScale", odd);
			assertEquals(launcher().hudScalePercent() / 100f, touch().hudScale, 0.01f, odd);
			launcher().setTouch("GroupButtonScale", odd);
			assertEquals(launcher().groupButtonPercent() / 100f, touch().groupButtonScale, 0.01f, odd);
		}
	}

	@Test
	void theLauncherReadsTheFileAsTheGameDoes() throws Exception {
		Files.write(ini().toPath(), ("[Touch]\r\nmagnettapdp=5\r\n// MagnetTapDp=9\r\nBoxHoldMs=300 // half a beat\r\n"
				+ "[Graphics]\r\nHdr=1\r\n[Touch]\r\nMagnetTapDp=7\r\n").getBytes(StandardCharsets.UTF_8));
		assertEquals(7, touch().magnetTapPx);
		assertEquals(7, launcher().magnetTapDp());
		assertEquals(300, launcher().boxHoldMs());
		launcher().setMagnetTapDp(12);
		assertEquals(12, touch().magnetTapPx);
		assertEquals(12, launcher().magnetTapDp());
		assertEquals("1", launcher().graphics("Hdr", ""));
	}

	@Test
	void aFileOfAnotherCharacterSetKeepsAllItHas() throws Exception {
		final byte[] before = "// für später\n[DataSources]\nCount=1\nPath00=C:\\Müll\n[Touch]\nBoxHoldMs=300\n"
				.getBytes(StandardCharsets.ISO_8859_1);
		Files.write(ini().toPath(), before);
		assertEquals(300, launcher().boxHoldMs());
		launcher().setTouch("BoxHoldMs", "350");
		assertEquals(new String(before, StandardCharsets.ISO_8859_1).replace("300", "350"),
				String.join("\n", Files.readAllLines(ini().toPath(), StandardCharsets.ISO_8859_1)) + "\n");
		assertTrue(EngineSettings.ownSections(ini()).contains("BoxHoldMs=350"));

		final File folder = new File(this.temp, "Карты");
		launcher().setCustomFolder(folder);
		assertEquals(folder.getAbsoluteFile(), launcher().customFolder());
		assertTrue(EngineSettings.ownSections(ini()).contains("Карты"));
	}

	@Test
	void aByteOrderMarkHidesNoSection() throws Exception {
		Files.write(ini().toPath(), "\uFEFF[Touch]\nBoxHoldMs=300\n".getBytes(StandardCharsets.UTF_8));
		assertEquals(300, launcher().boxHoldMs());
		launcher().setTouch("BoxHoldMs", "350");
		assertEquals(350, launcher().boxHoldMs());
		assertEquals(350, touch().boxHoldMs);
		assertEquals("[Touch]\nBoxHoldMs=350\n", EngineSettings.ownSections(ini()));
		assertFalse(Files.readAllLines(ini().toPath(), StandardCharsets.UTF_8).size() > 2);
	}

	@Test
	void theGraphicsOfTheConfigurationAreReadByTheGame() throws Exception {
		for (final GraphicsSet set : GraphicsSet.values()) {
			launcher().setGraphics(GraphicsSettings.KEY_SET, set.getIniName());
			assertEquals(set, GraphicsSettings.graphicsSet(table()));
		}
		for (final int percent : GraphicsSettings.RENDER_SCALES) {
			launcher().setGraphics(GraphicsSettings.KEY_RENDER_SCALE, Integer.toString(percent));
			assertEquals(percent, GraphicsSettings.renderScalePercent(table()));
		}
		for (final int size : GraphicsSettings.TEXTURE_SIZES) {
			launcher().setGraphics(GraphicsSettings.KEY_TEXTURE_SIZE, Integer.toString(size));
			assertEquals(size, GraphicsSettings.configuredTextureSize(table()));
		}
		for (int i = 0; i < GraphicsSettings.SHARPENING_LEVELS.length; i++) {
			launcher().setGraphics(GraphicsSettings.KEY_SHARPENING, GraphicsSettings.SHARPENING_LEVELS[i]);
			assertEquals(i, GraphicsSettings.sharpening(table(), true));
		}
		for (final boolean on : new boolean[] { true, false }) {
			launcher().setGraphics(GraphicsSettings.KEY_HDR, on ? "1" : "0");
			assertEquals(on, GraphicsSettings.hdr(table()));
		}
	}
}
