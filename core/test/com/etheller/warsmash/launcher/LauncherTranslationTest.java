package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** The launcher's translation, and the rule that takes its words over the ones of a language pack left in English. */
class LauncherTranslationTest {
	private static final Pattern PLACE = Pattern.compile("%(?:\\d\\$)?[sd]|%%");
	private static final String RESOURCES = "../android/res/";

	private static LauncherStrings english() throws IOException {
		try (FileInputStream in = new FileInputStream(new File(RESOURCES + "values/strings.xml"))) {
			return new LauncherStrings(in);
		}
	}

	private static LauncherStrings spanish() throws IOException {
		final LauncherStrings strings = english();
		try (FileInputStream in = new FileInputStream(new File(RESOURCES + "values-es/strings.xml"))) {
			strings.overlay(in);
		}
		return strings;
	}

	private static String places(final String text) {
		final Matcher matcher = PLACE.matcher(text);
		final StringBuilder found = new StringBuilder();
		while (matcher.find()) {
			found.append(matcher.group()).append(' ');
		}
		return found.toString();
	}

	@Test
	void everyKeyTheLauncherFallsBackOnHasItsOwnTextInBothLanguages() throws IOException {
		final LauncherStrings english = english();
		final LauncherStrings spanish = spanish();
		final List<String> keys = new ArrayList<>(GlueText.ownKeys());
		for (final String[] row : CustomGame.SLOT_TYPES) {
			keys.add(row[1]);
		}
		for (final String[] row : CustomGame.RACES) {
			keys.add(row[0]);
		}
		for (final String[] row : CustomGame.COLOR_NAMES) {
			keys.add(row[0]);
		}
		for (final String[] row : LauncherKeys.DIFFICULTIES) {
			keys.add(row[1]);
		}
		for (final String[] row : LauncherKeys.CAMPAIGN_MAPS) {
			keys.add(row[1]);
		}
		for (final String[] row : CampaignResult.ROWS) {
			keys.add(row[1]);
			keys.add(row[2]);
		}
		keys.addAll(Arrays.asList("VICTORY", "DEFEAT", "CONTINUE", "RESTART", "EASY", "NORMAL", "HARD",
				"KEY_CAMPAIGN", "KEY_LOAD_SAVED_GAME", "KEY_VIEW_REPLAY", "KEY_CUSTOM_GAME", "KEY_CUSTOM_CAMPAIGNS",
				"KEY_LOCAL_AREA_NETWORK", "KEY_OPTIONS", "KEY_QUIT"));
		for (final String key : keys) {
			final String name = "glue_" + key.toLowerCase(Locale.ROOT);
			assertNotEquals(name, english.get(name), name + " has no English text");
			assertNotEquals(name, spanish.get(name), name + " has no Spanish text");
			assertEquals(places(english.get(name)), places(spanish.get(name)), name);
		}
	}

	@Test
	void theSpanishTextsKeepThePlacesOfTheEnglishOnes() throws IOException {
		final String xml = new String(Files.readAllBytes(new File(RESOURCES + "values-es/strings.xml").toPath()),
				StandardCharsets.UTF_8);
		final LauncherStrings english = english();
		final LauncherStrings spanish = spanish();
		final Matcher names = Pattern.compile("<string name=\"([^\"]+)\"").matcher(xml);
		int translated = 0;
		while (names.find()) {
			final String name = names.group(1);
			assertNotEquals(name, english.get(name), "the Spanish text of " + name + " has no English one");
			assertEquals(places(english.get(name)), places(spanish.get(name)), name);
			translated++;
		}
		assertTrue(translated > 600, "the Spanish texts: " + translated);
	}

	/** Two versions of one text joined into it. */
	@Test
	void noTextSaysASentenceTwice() throws IOException {
		for (final File folder : new File(RESOURCES).listFiles((parent, name) -> name.startsWith("values"))) {
			final File file = new File(folder, "strings.xml");
			if (!file.isFile()) {
				continue;
			}
			for (final Map.Entry<String, String> text : texts(file).entrySet()) {
				final Set<String> said = new HashSet<>();
				for (final String sentence : text.getValue().split("[.;\u3002\uff1b]")) {
					assertTrue((sentence.trim().length() < 12) || said.add(sentence.trim()),
							folder.getName() + " " + text.getKey() + " says twice: " + sentence);
				}
			}
		}
	}

	/** Names, units and bare numbers, which every language writes as English does. */
	private static final Set<String> SAME_IN_ALL = names("app_name lan_tab_ip launcher_reforged options_reforged_locked "
			+ "options_graphics_hd options_graphics_hd_locked options_packer options_license_value options_vsync "
			+ "options_dev glue_campaign_version_reforged update_github mapdl_src_epicwar mapdl_src_hive "
			+ "mapdl_src_wc3maps lan_game_line lan_map_progress lan_load_percent lan_lobby_title options_texture_512 "
			+ "options_texture_1024 options_texture_2048 options_scale_100 options_scale_85 options_scale_70 "
			+ "options_scale_50 options_cap_30 options_cap_40 options_cap_45 options_cap_60 options_cap_90 "
			+ "options_cap_120 options_dp options_percent update_failed_detail import_percent "
			+ "profile_xp_gain profile_xp_into");
	/** The game's names where its own translation keeps them, and the words a language shares with English. */
	private static final Map<String, Set<String>> SAME_IN = new HashMap<>();
	static {
		final String latin = "options_ms lan_delay options_source_mpq import_source setup_name setup_name_reforged "
				+ "setup_name_unknown import_seconds import_minutes options_ui_auto lan_load_ready "
				+ "lan_wait_row lan_wait_count ";
		final String names = "profile_reign profile_frozen launcher_edition_tip map_folder_reign map_folder_frozen "
				+ "setup_edition_tft setup_edition_roc profile_mode_lan ";
		final String definitive = "options_graphics_de options_graphics_de_locked ";
		final String words = "game_ok glue_ok options_report_ok lan_handicap " + definitive;
		final String classic = "launcher_classic glue_campaign_version_classic ";
		final String spanish = latin + names + "options_layout_hero_arena options_arena_open lan_speed_normal "
				+ "glue_normal lan_no game_no glue_color glue_key_neutral profile_xp_result profile_hours profile_match_total "
				+ "glue_rank_rival ";
		SAME_IN.put("de", names(latin + names + words + classic
				+ "lan_tag_host profile_xp_result lan_speed_normal lan_level_normal glue_normal lan_computer "
				+ "replay_computer glue_computer_normal glue_key_neutral glue_team glue_team_format profile_team "
				+ "glue_color_orange lan_host options_scheme_touch options_version options_engine options_layout_smart "
				+ "options_cell_launcher options_cell_magnet profile_name profile_mission profile_xp_mission "
				+ "profile_mode_melee glue_rank_elite glue_rank_gladiator glue_rank_champion"));
		SAME_IN.put("es", names(spanish + "options_cell_launcher options_group_experimental options_general"));
		SAME_IN.put("es-rMX", names(spanish + "options_cell_launcher options_group_experimental options_general "
				+ "lan_level_normal profile_mode_melee"));
		SAME_IN.put("fr", names(latin + names + words + classic + "lan_level_normal glue_normal options_interface data_folder_version "
				+ "options_source options_version options_arena_follow_distance controls_card_construction "
				+ "glue_key_options glue_race glue_score glue_color_orange glue_color_turquoise profile_portrait "
				+ "profile_hours profile_missions profile_mission profile_xp_mission profile_xp_performance "
				+ "profile_match_total glue_rank_challenger glue_rank_rival glue_rank_champion"));
		SAME_IN.put("it", names(latin + names + words + classic
				+ "lan_tag_host data_folder_files_one profile_xp_result options_arena_camera lan_computer replay_computer lan_host lan_no game_no "
				+ "options_interface options_scheme_touch options_cell_launcher profile_hours"));
		SAME_IN.put("ko", names(names + definitive + "lan_wait_count profile_xp_result options_ms"));
		SAME_IN.put("pl", names(latin + names + words + classic
				+ "profile_xp_result options_interface options_folder options_cell_launcher "
				+ "glue_rank_gladiator"));
		SAME_IN.put("pt-rBR", names(latin + names + words + classic
				+ "profile_xp_result mapdl_downloads_short lan_speed_normal lan_level_normal glue_normal "
				+ "options_interface options_cell_launcher options_group_experimental profile_hours profile_mode_melee "
				+ "profile_match_total glue_rank_rival glue_rank_elite"));
		SAME_IN.put("ru", names(names + definitive + classic
				+ "lan_wait_count profile_xp_result options_source_mpq import_source setup_name setup_name_reforged "
				+ "setup_name_unknown lan_load_ready game_ok glue_ok options_report_ok"));
		SAME_IN.put("zh-rCN", names(definitive + "lan_load_ready options_report_ok"));
		SAME_IN.put("zh-rTW", names(definitive));
	}
	/** A run of plain words long enough that no translation shares it with English by chance. */
	private static final Pattern ENGLISH_WORDS = Pattern.compile("(?=\\b([a-z]+(?: [a-z]+){3})\\b)");

	private static Set<String> names(final String list) {
		return new HashSet<>(Arrays.asList(list.trim().split("\\s+")));
	}

	/** The texts of one strings.xml as written there, in its order; a name given twice is an error. */
	private static Map<String, String> texts(final File file) throws IOException {
		final String xml = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		final Map<String, String> texts = new LinkedHashMap<>();
		// A name that is not translated stands in the English table alone.
		final Matcher matcher = Pattern.compile("<string name=\"([^\"]+)\"(?![^>]*translatable=\"false\")[^>]*>(.*?)</string>", Pattern.DOTALL)
				.matcher(xml);
		while (matcher.find()) {
			assertNull(texts.put(matcher.group(1), matcher.group(2)), file + " has two texts of " + matcher.group(1));
		}
		return texts;
	}

	private static List<String> sortedPlaces(final String text) {
		final List<String> places = new ArrayList<>(Arrays.asList(places(text).split(" ")));
		Collections.sort(places);
		return places;
	}

	@Test
	void everyLanguageHasItsOwnWordsForEveryText() throws IOException {
		final Map<String, String> english = texts(new File(RESOURCES + "values/strings.xml"));
		final Set<String> languages = new TreeSet<>();
		for (final String folder : new File(RESOURCES).list()) {
			if (new File(RESOURCES + folder, "strings.xml").isFile() && !folder.equals("values")) {
				languages.add(folder.substring("values-".length()));
			}
		}
		assertEquals(new TreeSet<>(SAME_IN.keySet()), languages);
		final List<String> wrong = new ArrayList<>();
		for (final String language : languages) {
			final Map<String, String> own = texts(new File(RESOURCES + "values-" + language + "/strings.xml"));
			for (final String name : own.keySet()) {
				if (!english.containsKey(name)) {
					wrong.add(language + " " + name + ": no English text");
				}
			}
			for (final Map.Entry<String, String> entry : english.entrySet()) {
				final String name = entry.getKey();
				final String text = own.get(name);
				if (text == null) {
					wrong.add(language + " " + name + ": missing");
					continue;
				}
				if (!sortedPlaces(entry.getValue()).equals(sortedPlaces(text))) {
					wrong.add(language + " " + name + ": other placeholders: " + text);
				}
				if (Pattern.compile("(?<!\\\\)'").matcher(text).find()) {
					wrong.add(language + " " + name + ": an apostrophe without its backslash");
				}
				final boolean same = SAME_IN_ALL.contains(name) || SAME_IN.get(language).contains(name);
				if (text.equals(entry.getValue()) != same) {
					wrong.add(language + " " + name + (same ? ": listed as the same as English, but is not"
							: ": left in English"));
				}
				// A text left behind by a change of the English one is English too, though not equal to it any more.
				final Matcher words = ENGLISH_WORDS.matcher(text);
				while (!text.equals(entry.getValue()) && words.find()) {
					if (entry.getValue().contains(words.group(1))) {
						wrong.add(language + " " + name + ": an older English text");
						break;
					}
				}
			}
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " texts:\n" + String.join("\n", wrong));
	}

	/** The window that names a folder of the player's names the storage it lies in, in the launcher's language too. */
	@Test
	void theDeviceStorageIsNamedInTheLanguageOfTheLauncher() throws IOException {
		final String window = new String(Files.readAllBytes(
				new File("../android/src/com/etheller/warsmash/android/DataFolderActivity.java").toPath()),
				StandardCharsets.UTF_8);
		final String name = "data_folder_internal_storage";
		assertEquals("Internal storage", english().get(name));
		assertTrue(window.contains("getString(R.string." + name + ")"), "the window does not use the text");
		assertFalse(window.contains("\"Internal storage\""), "the window writes the English words itself");
	}

	private static Map<String, String> map(final String... pairs) {
		final Map<String, String> map = new HashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			map.put(pairs[i], pairs[i + 1]);
		}
		return map;
	}

	@Test
	void aLanguageLeftInEnglishGivesWayToTheLaunchersOwnWords() {
		final Map<String, String> language = map("BACK", "Back", "CONTINUE", "|CffffffffC|Rontinue", "SCORE", "Score",
				"KEY_CAMPAIGN", "|CffffffffC|Rampaña");
		final Map<String, String> english = map("BACK", "Back", "CONTINUE", "|CffffffffC|Rontinue", "SCORE", "Score",
				"KEY_CAMPAIGN", "|CffffffffC|Rampaign");
		GlueText.dropUntranslated(language, english);
		assertFalse(language.containsKey("BACK"));
		assertFalse(language.containsKey("CONTINUE"));
		assertFalse(language.containsKey("SCORE"));
		assertEquals("|CffffffffC|Rampaña", language.get("KEY_CAMPAIGN"));
	}

	@Test
	void campaignMissionAndMapTextsAreNeverTakenOver() {
		final Map<String, String> language = map("CAMP_MAP_PROLOGUE01", "Chasing Visions", "CAMP_TUTORIAL_NAME",
				"Exodus of the Horde", "CAMP_CHAPTER_1", "Chapter One", "MAPNAME_X", "Same", "SOME_OTHER_KEY", "Same");
		final Map<String, String> english = new HashMap<>(language);
		GlueText.dropUntranslated(language, english);
		assertEquals(english, language);
		for (final String key : GlueText.ownKeys()) {
			assertFalse(key.startsWith("CAMP_"), key);
			assertFalse(key.startsWith("MAPNAME"), key);
		}
	}

	@Test
	void aTextTheLanguageHasTranslatedStays() {
		final Map<String, String> language = map("BACK", "Atrás", "CANCEL", "Cancelar");
		final Map<String, String> english = map("BACK", "Back", "CANCEL", "Cancel");
		GlueText.dropUntranslated(language, english);
		assertEquals("Atrás", language.get("BACK"));
		assertEquals("Cancelar", language.get("CANCEL"));
	}
}
