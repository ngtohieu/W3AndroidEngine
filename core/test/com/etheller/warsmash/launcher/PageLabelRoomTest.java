package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.ArenaSetting;

/**
 * The labels of the Android launcher's pages fit the places their pages give them, in every language, on the phone and
 * on the tablet board. The places are read out of the pages' own code, so that a new label is measured as well.
 */
class PageLabelRoomTest {
	private static final File RESOURCES = new File("../android/res");
	private static final File PAGES = new File("../android/src/com/etheller/warsmash/android");
	private static final Pattern TEXT = Pattern.compile("R\\.string\\.(\\w+)|glue(?:Label)?\\(\"(\\w+)\"");
	private static final Pattern CALL = Pattern
			.compile("(?<![A-Za-z])(label|sectionHeader|place|action|button|actionButton)\\(");

	/** A label with its room and size on one board; least is the part of the size it may shrink to. */
	private static final class Place {
		private final String where, call;
		private final List<String> texts;
		private final boolean numbered;
		private final float room, size, least;

		private Place(final String where, final String call, final String text, final float room, final float size,
				final float least) {
			this.where = where;
			this.call = call;
			this.texts = textsOf(text);
			this.numbered = text.contains(" + \"");
			this.room = room;
			this.size = size;
			this.least = least;
		}
	}

	private static List<String> textsOf(final String code) {
		final List<String> texts = new ArrayList<>();
		final Matcher matcher = TEXT.matcher(code);
		while (matcher.find()) {
			if (matcher.group(1) != null) {
				// The second text of a glue label is the one for a game that has none.
				texts.add(matcher.group(1));
			}
			else {
				texts.add("glue_" + matcher.group(2).toLowerCase(Locale.ROOT));
			}
		}
		return texts;
	}

	/** The arguments of a call whose bracket opens at the place, or null for a declaration. */
	private static List<String> arguments(final String code, final int open) {
		final List<String> arguments = new ArrayList<>();
		int depth = 0;
		int from = open + 1;
		boolean quoted = false;
		for (int i = open; i < code.length(); i++) {
			final char c = code.charAt(i);
			if (c == '"') {
				quoted = !quoted;
			}
			else if (quoted) {
				continue;
			}
			else if ((c == '(') || (c == '{') || (c == '[')) {
				depth++;
			}
			else if ((c == ')') || (c == '}') || (c == ']')) {
				if (--depth == 0) {
					arguments.add(code.substring(from, i).trim());
					break;
				}
			}
			else if ((c == ',') && (depth == 1)) {
				arguments.add(code.substring(from, i).trim());
				from = i + 1;
			}
		}
		return arguments.get(0).startsWith("final ") ? null : arguments;
	}

	/** Works out the numbers of a page: constants, the board's, and the local names set before the place. */
	private static final class Numbers {
		private final String code;
		private final LauncherBoard board;
		private String text;
		private int at;
		private int before;
		private int depth;

		private Numbers(final String code, final LauncherBoard board) {
			this.code = code;
			this.board = board;
		}

		/** @return the value, or NaN for one only the running page knows */
		private float of(final String expression, final int place) {
			if (this.depth > 20) {
				return Float.NaN;
			}
			final String outerText = this.text;
			final int outerAt = this.at;
			final int outerBefore = this.before;
			this.depth++;
			this.text = expression.replaceAll("\\s+", " ").replace("this.activity.board.", "b.").replace("this.", "")
					.replaceAll("\\((int|float)\\) ", "").trim();
			this.at = 0;
			this.before = place;
			final float value = choice();
			final boolean all = skip() == this.text.length();
			this.text = outerText;
			this.at = outerAt;
			this.before = outerBefore;
			this.depth--;
			return all ? value : Float.NaN;
		}

		private int skip() {
			while ((this.at < this.text.length()) && (this.text.charAt(this.at) == ' ')) {
				this.at++;
			}
			return this.at;
		}

		private boolean take(final char c) {
			if ((skip() < this.text.length()) && (this.text.charAt(this.at) == c)) {
				this.at++;
				return true;
			}
			return false;
		}

		private float choice() {
			final int start = skip();
			final Matcher tablet = Pattern.compile("(b\\.tablet|t) \\?").matcher(this.text);
			if (tablet.find(start) && (tablet.start() == start)) {
				this.at = tablet.end();
				final float yes = choice();
				if (!take(':')) {
					return Float.NaN;
				}
				final float no = choice();
				return this.board.tablet ? yes : no;
			}
			return sum();
		}

		private float sum() {
			float value = product();
			while (true) {
				if (take('+')) {
					value += product();
				}
				else if (take('-')) {
					value -= product();
				}
				else {
					return value;
				}
			}
		}

		private float product() {
			float value = single();
			while (true) {
				if (take('*')) {
					value *= single();
				}
				else if (take('/')) {
					value /= single();
				}
				else {
					return value;
				}
			}
		}

		private float single() {
			if (take('-')) {
				return -single();
			}
			if (take('(')) {
				final float value = choice();
				return take(')') ? value : Float.NaN;
			}
			final Matcher word = Pattern.compile("[0-9.]+f?|[A-Za-z][\\w.]*").matcher(this.text);
			if (!word.find(skip()) || (word.start() != this.at)) {
				return Float.NaN;
			}
			this.at = word.end();
			final String name = word.group();
			if (Character.isDigit(name.charAt(0))) {
				return Float.parseFloat(name);
			}
			if (take('(')) {
				final List<Float> values = new ArrayList<>();
				do {
					values.add(choice());
				} while (take(','));
				if (!take(')')) {
					return Float.NaN;
				}
				if (name.equals("d")) {
					return values.get(this.board.tablet ? 0 : 1);
				}
				return name.equals("Math.max") ? Math.max(values.get(0), values.get(1))
						: name.equals("Math.min") ? Math.min(values.get(0), values.get(1)) : Float.NaN;
			}
			if (name.startsWith("b.")) {
				try {
					return LauncherBoard.class.getField(name.substring(2)).getFloat(this.board);
				}
				catch (final ReflectiveOperationException | IllegalArgumentException e) {
					return Float.NaN;
				}
			}
			final Matcher set = Pattern.compile("(?:float|int) " + name + " = ([^;]+);").matcher(this.code);
			String found = null;
			int place = 0;
			while (set.find() && (set.start() < this.before)) {
				found = set.group(1);
				place = set.start();
			}
			return found == null ? Float.NaN : of(found, place);
		}
	}

	/** The room, on the phone and on the tablet, of the labels whose page gets it from elsewhere in its code. */
	private static final Map<String, float[]> TOLD = new LinkedHashMap<>();
	static {
		TOLD.put("CampaignPage.java game_no_campaigns", new float[] { 600, 924 });
		// The panel beside the map is there on the tablet alone.
		TOLD.put("CustomGamePage.java glue_advanced_options", new float[] { 404, 404 });
		TOLD.put("CustomGamePage.java glue_colon_observers", new float[] { 404, 404 });
		TOLD.put("HotkeyEditorPage.java controls_common", new float[] { 150, 288 });
		TOLD.put("HotkeyEditorPage.java controls_press", new float[] { 190, 340 });
		TOLD.put("MapsPage.java mapdl_open_custom", new float[] { 310, 410 });
		TOLD.put("ProfileIconsPage.java glue_colon_current_icon", new float[] { 206, 293 });
		TOLD.put("ProfileIconsPage.java profile_icon_automatic", new float[] { 250, 381 });
		TOLD.put("ProfileIconsPage.java profile_icon_mastery", new float[] { 343, 488 });
		TOLD.put("ProfilePage.java glue_level", new float[] { 338, 636 });
		// The title takes as much of the row as it needs, up to this.
		TOLD.put("ProfilePage.java profile_rename_title", new float[] { 520, 520 });
		TOLD.put("ReplayPage.java replay_rename_title", new float[] { 520, 1240 });
	}

	/** Labels whose room is neither read nor told. */
	private final TreeSet<String> unknown = new TreeSet<>();

	private float leastOfLabels;

	private List<Place> places(final LauncherBoard board) throws IOException {
		this.leastOfLabels = code("ProfileViews.java").contains("w, gravity, 0.6f);") ? 0.6f : 1;
		final List<Place> places = new ArrayList<>();
		final File[] files = PAGES.listFiles((dir, name) -> name.endsWith("Page.java") || name.startsWith("Profile"));
		Arrays.sort(files);
		for (final File file : files) {
			final String code = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
			final Numbers numbers = new Numbers(code, board);
			final Matcher matcher = CALL.matcher(code);
			while (matcher.find()) {
				final List<String> arguments = arguments(code, matcher.end() - 1);
				if (arguments != null) {
					read(places, file.getName(), code, matcher, arguments, numbers, board);
				}
			}
		}
		return places;
	}

	private void read(final List<Place> places, final String file, final String code, final Matcher call,
			final List<String> arguments, final Numbers numbers, final LauncherBoard board) {
		final String name = call.group(1);
		final int at = call.start();
		final int count = arguments.size();
		final String before = code.substring(Math.max(0, at - 9), at);
		String text = null;
		float room = Float.NaN;
		float size = Float.NaN;
		float least = 1;
		if (name.equals("label") && ((count == 8) || (count == 9))) {
			text = arguments.get(1);
			room = numbers.of(arguments.get(6), at);
			size = numbers.of(arguments.get(2), at);
			least = count == 9 ? numbers.of(arguments.get(8), at) : before.endsWith("fitWidth(") ? 0.6f : this.leastOfLabels;
		}
		else if (name.equals("sectionHeader") && (count == 7)) {
			text = arguments.get(1);
			room = numbers.of(arguments.get(4), at) - (2.4f * numbers.of(arguments.get(5), at));
			size = numbers.of(arguments.get(6), at);
			least = this.leastOfLabels;
		}
		else if (name.equals("button") && before.endsWith(".") && (count == 4)) {
			final float h = board.tablet ? 88 : 72;
			text = arguments.get(0);
			room = numbers.of(arguments.get(1), at) - (0.36f * h);
			size = board.tablet ? 32 : 24;
			least = 0.6f;
		}
		else if (name.equals("action")) {
			final boolean own = count == 6;
			final int slot = arguments.get(1).equals("0") ? 0 : arguments.get(1).equals("1") ? 1 : 2;
			text = own ? arguments.get(4) : count == 4 ? arguments.get(2) : "";
			room = (own ? numbers.of(arguments.get(3), at) : board.actionSlot(slot)[1]) - (0.6f * board.backH);
			size = board.tablet ? 36 : 30;
			least = 0.6f;
		}
		else if (name.equals("place") && (count == 6)) {
			String view = arguments.get(1);
			// Two lines hold a little less than twice the width: a word that does not end the first one leaves room.
			final boolean two = code.contains(view + ".setMaxLines(2)");
			if (view.matches("[\\w.]+")) {
				final Matcher made = Pattern.compile("\\s" + Pattern.quote(view) + " = ([^;]+;)").matcher(code);
				String found = view;
				while (made.find() && (made.start() < at)) {
					found = made.group(1);
				}
				view = found;
			}
			final Matcher text0 = Pattern.compile("^(fitWidth\\()?(text|button|actionButton)\\(").matcher(view);
			if (text0.find()) {
				final List<String> inner = arguments(view, text0.end() - 1);
				final boolean button = !text0.group(2).equals("text");
				text = inner.get(0);
				room = numbers.of(arguments.get(4), at);
				if (room < 0) {
					return;
				}
				size = numbers.of(inner.get(button ? 2 : 1), at);
				room *= two ? 1.8f : 1;
				room -= button ? 0.36f * numbers.of(inner.get(1), at) : 0;
				least = button || (text0.group(1) != null) ? 0.6f : 1;
			}
		}
		if ((text == null) || textsOf(text).isEmpty()) {
			return;
		}
		if (Float.isNaN(room) || Float.isNaN(size)) {
			final String key = file + " " + textsOf(text).get(0);
			final float[] told = TOLD.get(key);
			if (told == null) {
				this.unknown.add(key);
				return;
			}
			room = Float.isNaN(room) ? told[board.tablet ? 1 : 0] : room;
			size = Float.isNaN(size) ? board.body : size;
		}
		places.add(new Place(file, name, text, room, size, least));
	}

	private static Map<String, LauncherStrings> languages() throws IOException {
		final Map<String, LauncherStrings> found = new LinkedHashMap<>();
		final File[] folders = RESOURCES.listFiles();
		Arrays.sort(folders);
		for (final File folder : folders) {
			final File strings = new File(folder, "strings.xml");
			if (!folder.getName().startsWith("values") || !strings.isFile()) {
				continue;
			}
			try (FileInputStream english = new FileInputStream(new File(RESOURCES, "values/strings.xml"));
					FileInputStream in = new FileInputStream(strings)) {
				final LauncherStrings texts = new LauncherStrings(english);
				texts.overlay(in);
				found.put(folder.getName(), texts);
			}
		}
		assertEquals(12, found.size());
		return found;
	}

	private static String shown(final LauncherStrings texts, final String text) {
		return texts.get(text, 24, 24, 24).replaceAll("\\|c[0-9a-fA-F]{8}|\\|r", "");
	}

	private static float width(final LauncherStrings texts, final String text, final float size) {
		return QuestionLayoutTest.MEASURE.width(shown(texts, text), size);
	}

	private static void assertNoneCut(final Map<String, String> cut) {
		assertTrue(cut.isEmpty(), () -> cut.toString().replace("\", ", "\"\n"));
	}

	private static void note(final Map<String, String> cut, final boolean tablet, final String where, final float room,
			final float need, final Map.Entry<String, LauncherStrings> language, final String text) {
		if (need > room) {
			cut.merge((tablet ? "tablet " : "phone ") + where + " " + text + " " + Math.round(room),
					language.getKey().replace("values", "") + " \"" + shown(language.getValue(), text) + "\" "
							+ Math.round(need),
					(a, b) -> a + ", " + b);
		}
	}

	@Test
	void noLabelOfAPageIsCutInAnyLanguage() throws IOException {
		final Map<String, String> cut = new TreeMap<>();
		int measured = 0;
		for (final boolean tablet : new boolean[] { false, true }) {
			final List<Place> places = places(new LauncherBoard(tablet));
			for (final Map.Entry<String, LauncherStrings> language : languages().entrySet()) {
				for (final Place place : places) {
					for (final String text : place.texts) {
						if (language.getValue().get(text).equals(text)) {
							continue;
						}
						measured++;
						final float size = place.size * place.least;
						final float need = width(language.getValue(), text, size)
								+ (place.numbered ? QuestionLayoutTest.MEASURE.width(" 24", size) : 0);
						note(cut, tablet, place.where + " " + place.call, place.room, need, language, text);
					}
				}
			}
		}
		assertEquals(new TreeSet<>(), this.unknown, "labels whose room has to be told here");
		assertTrue(measured > 2000, "only " + measured + " labels found in the pages");
		assertNoneCut(cut);
	}

	/** Why a save cannot be loaded stands whole under its picture, inside the panel, in every language. */
	@Test
	void theReasonOfASaveIsWhole() throws IOException {
		final TreeSet<String> cut = new TreeSet<>();
		final String page = code("LoadPage.java");
		final int lines = page.indexOf("lines(entry.reasonText(");
		final int place = page.indexOf("place(info, reason,", lines);
		for (final boolean tablet : new boolean[] { false, true }) {
			final LauncherBoard b = new LauncherBoard(tablet);
			final Numbers numbers = new Numbers(page, b);
			final List<String> text = arguments(page, page.indexOf('(', lines));
			final List<String> at = arguments(page, page.indexOf('(', place));
			// The picture of a campaign's mission is lower than the one of a map.
			final float top = numbers.of(at.get(3).replace("factsY", "pictureY").replace("pictureH", "picture"), place);
			final int most = text.get(3).equals("Integer.MAX_VALUE") ? Integer.MAX_VALUE : Integer.parseInt(text.get(3));
			final float size = numbers.of(text.get(1), lines);
			reasons(cut, "android " + (tablet ? "tablet" : "phone"), numbers.of(at.get(4), place), size,
					Math.min(b.contentH - b.pageInset - top, most * QuestionLayoutTest.MEASURE.height("m", size, size)));
		}
		final String screen = new String(Files.readAllBytes(new File(
				"../desktop/src/com/etheller/warsmash/desktop/launcher/LauncherScreen.java").toPath()), StandardCharsets.UTF_8);
		final int method = screen.indexOf("private void loadPage()");
		final int drawn = screen.indexOf("g.lines(chosen.reasonText(", method);
		final List<String> at = arguments(screen, screen.indexOf('(', drawn));
		for (final int[] window : new int[][] { { 1920, 1080 }, { 2560, 1080 }, { 1280, 720 }, { 800, 600 }, { 640, 900 },
				{ 1600, 500 } }) {
			for (int percent = LauncherBoard.UI_MIN; percent <= LauncherBoard.UI_MAX; percent += 5) {
				final LauncherBoard b = LauncherBoard.window(window[0], window[1], percent);
				final Numbers numbers = new Numbers(screen, b);
				final float top = numbers.of(at.get(2), drawn);
				reasons(cut, window[0] + "x" + window[1] + " " + percent + " %", numbers.of(at.get(3), drawn),
						numbers.of(at.get(5), drawn),
						Math.min(numbers.of(at.get(4), drawn), (b.contentY + b.contentH) - b.pageFrame - top));
			}
		}
		assertTrue(cut.isEmpty(), () -> String.join("\n", cut));
	}

	private static void reasons(final TreeSet<String> cut, final String where, final float width, final float size,
			final float room) throws IOException {
		assertTrue((width > 0) && (size > 0) && (room == room), where + " " + width + " " + size + " " + room);
		final List<String> reasons = new ArrayList<>(Arrays.asList("game_save_damaged", "game_save_other_version",
				"game_save_other_scripts", "game_save_map_missing"));
		for (final MapIssue issue : MapIssue.values()) {
			if (issue.message != null) {
				reasons.add(issue.message);
			}
		}
		for (final Map.Entry<String, LauncherStrings> language : languages().entrySet()) {
			for (final String reason : reasons) {
				// As long a name as an imported map keeps.
				final char[] name = new char[120];
				Arrays.fill(name, 'm');
				final float need = QuestionLayoutTest.MEASURE.height(language.getValue().get(reason, new String(name)), width,
						size);
				if (need > room) {
					cut.add(where + " " + reason + " " + language.getKey() + " " + need + " > " + room);
				}
			}
		}
	}

	/** The entries of the main column shrink as every other button does. */
	@Test
	void noEntryOfTheMainColumnIsCut() throws IOException {
		final Map<String, String> cut = new TreeMap<>();
		final String activity = code("LauncherActivity.java");
		final int rail = activity.indexOf("String[] RAIL = ");
		final Matcher keys = Pattern.compile("\"(KEY_\\w+)\"")
				.matcher(activity.substring(rail, activity.indexOf(';', rail)) + "\"KEY_QUIT\"");
		final float least = code("HomePage.java").contains("fitLabel(button") ? 0.6f : 1;
		int entries = 0;
		while (keys.find()) {
			entries++;
			final String text = "glue_" + keys.group(1).toLowerCase(Locale.ROOT);
			for (final boolean tablet : new boolean[] { false, true }) {
				final LauncherBoard b = new LauncherBoard(tablet);
				final float buttonH = b.holderH * 0.594f;
				for (final Map.Entry<String, LauncherStrings> language : languages().entrySet()) {
					note(cut, tablet, "rail", (b.holderW * 0.909f) - (0.36f * buttonH),
							width(language.getValue(), text, buttonH * 0.52f * least), language, text);
				}
			}
		}
		assertEquals(8, entries);
		assertNoneCut(cut);
	}

	private static String code(final String file) throws IOException {
		return new String(Files.readAllBytes(new File(PAGES, file).toPath()), StandardCharsets.UTF_8);
	}

	@Test
	void noTabIsCut() throws IOException {
		final Map<String, String> cut = new TreeMap<>();
		final List<String> options = new ArrayList<>();
		for (final LauncherOptions.Tab tab : LauncherOptions.Tab.values()) {
			options.add(tab.label);
		}
		final List<String> maps = Arrays.asList("mapdl_src_epicwar", "mapdl_src_hive", "mapdl_src_wc3maps");
		final List<String> profile = Arrays.asList("profile_tab_summary", "profile_tab_mastery", "profile_tab_matches",
				"profile_tab_achievements", "profile_tab_icons");
		for (final boolean tablet : new boolean[] { false, true }) {
			final LauncherBoard b = new LauncherBoard(tablet);
			final float rims = 0.36f * b.tabH;
			for (final Map.Entry<String, LauncherStrings> language : languages().entrySet()) {
				for (final List<String> row : Arrays.asList(options, maps)) {
					final int slots = Math.max(6, row.size());
					final float[] needs = new float[row.size()];
					for (int i = 0; i < needs.length; i++) {
						needs[i] = width(language.getValue(), row.get(i), b.tabText) + rims + 2;
					}
					final float[] widths = FittedLine.tabs(needs,
							(needs.length * (b.contentW - ((slots - 1) * b.tabGap))) / slots);
					for (int i = 0; i < needs.length; i++) {
						note(cut, tablet, "tab", widths[i] - rims,
								width(language.getValue(), row.get(i), b.tabText * 0.6f), language, row.get(i));
					}
				}
				final float room = ((b.contentW - b.tabH - (profile.size() * b.tabGap)) / profile.size())
						- (2 * SkinArt.HOLDER_RIM * b.tabH);
				for (final String text : profile) {
					note(cut, tablet, "profile tab", room, width(language.getValue(), text, b.tabText * 0.45f), language, text);
				}
			}
		}
		assertNoneCut(cut);
	}

	/** A slider's line holds its name, the slider at its shortest and the value or the words at its ends. */
	@Test
	void everySliderOfTheOptionsHasRoomBesideItsWords() throws IOException {
		final Map<String, String> cut = new TreeMap<>();
		final Map<String, List<String>> sliders = new LinkedHashMap<>();
		final Matcher named = Pattern.compile("\\.(?:slider|steps|stops)\\(getString\\(R\\.string\\.(\\w+)\\)")
				.matcher(code("OptionsPage.java"));
		while (named.find()) {
			sliders.put(named.group(1), Arrays.asList());
		}
		assertTrue(sliders.size() > 5, sliders.toString());
		for (final LauncherOptions.Row row : Arrays.asList(LauncherOptions.SOUND_VOLUME, LauncherOptions.MUSIC_VOLUME,
				LauncherOptions.DRAG_SCROLL, LauncherOptions.KEY_SCROLL)) {
			sliders.put(row.label, row.choices);
		}
		for (final ArenaSetting setting : ArenaSetting.values()) {
			sliders.put(setting.label(), Arrays.asList());
		}
		for (final boolean tablet : new boolean[] { false, true }) {
			final LauncherBoard b = new LauncherBoard(tablet);
			final float gap = tablet ? 18 : 12;
			final float room = b.contentW - (2 * b.pageFrame) - (tablet ? 48 : 32);
			for (final Map.Entry<String, LauncherStrings> language : languages().entrySet()) {
				for (final Map.Entry<String, List<String>> slider : sliders.entrySet()) {
					float need = width(language.getValue(), slider.getKey(), b.body) + 4 + (2 * gap) + (tablet ? 160 : 120)
							+ (tablet ? 150 : 100);
					for (final String end : slider.getValue()) {
						need += width(language.getValue(), end, b.small) + gap;
					}
					note(cut, tablet, "slider", room, need, language, slider.getKey());
				}
			}
		}
		assertNoneCut(cut);
	}
}
