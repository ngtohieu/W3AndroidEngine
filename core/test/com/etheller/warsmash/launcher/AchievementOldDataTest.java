package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Every achievement of the built-in list has a name, a text and a picture with game data of before Reforged. */
class AchievementOldDataTest {
	private static final File RESOURCES = new File("../android/res");

	@AfterEach
	void leaveTheWords() {
		LauncherText.use((LauncherText.Source) null);
	}

	/** The classic art without what only the newer data has: the web interface and the buttons in {@code missing}. */
	private static Predicate<String> oldArt(final String... missing) {
		final Set<String> files = new HashSet<>();
		for (final SkinArt.Item item : SkinArt.items(false)) {
			if ((item.path != null) && !item.path.toLowerCase(java.util.Locale.ROOT).startsWith("webui")) {
				files.add(item.name);
			}
		}
		for (final String button : missing) {
			files.remove(SkinArt.buttonFile(button));
		}
		return files::contains;
	}

	private static ProfileData data() {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.achievements = AchievementDefs.classic();
		final ProfileData data = new ProfileData("P", 0, new ArrayList<>(), ProfileProgress.rebuild(new ArrayList<>(), inputs, null));
		data.achievements = inputs.achievements;
		return data;
	}

	@Test
	void everyAchievementHasANameAndATextInEveryLanguage() throws IOException {
		final AchievementDefs defs = AchievementDefs.classic();
		final AchievementText texts = new AchievementText(defs, key -> null);
		final Set<String> wrong = new TreeSet<>();
		int languages = 0;
		for (final File folder : RESOURCES.listFiles((dir, name) -> name.startsWith("values"))) {
			final File file = new File(folder, "strings.xml");
			if (!file.isFile()) {
				continue;
			}
			languages++;
			try (InputStream in = Files.newInputStream(file.toPath())) {
				LauncherText.use(new LauncherStrings(in));
			}
			for (final AchievementDefs.Def def : defs.all()) {
				for (final String text : new String[] { texts.name(def), texts.description(def) }) {
					if ((text == null) || text.isEmpty() || text.contains("_") || text.contains("Ex")
							|| text.contains(def.subtype + " (") || text.equals(def.subtype)) {
						wrong.add(folder.getName() + " " + def.id + ": " + text);
					}
				}
			}
		}
		assertEquals(12, languages);
		assertEquals(new TreeSet<>(), wrong);
	}

	@Test
	void theGamesOwnNamesComeFirst() {
		final AchievementDefs defs = AchievementDefs.classic();
		final AchievementText texts = new AchievementText(defs,
				key -> key.equals("COLLECTION_PORTRAIT_05_NAME") ? "|cffffcc00Prologue|r"
						: key.equals("CAMP_HUMAN_HEADER") ? "The game's chapter" : null);
		assertEquals("Prologue", texts.name(defs.get(53)));
		assertEquals("The game's chapter", texts.name(defs.get(9)));
	}

	@Test
	void everyAchievementHasAPicture() {
		final ProfileData data = data();
		final List<String> wrong = new ArrayList<>();
		for (final Predicate<String> has : List.of(oldArt(), oldArt("BTNSpellBookBLS", "BTNScroll", "BTNSorceress"))) {
			for (final AchievementDefs.Def def : data.achievements.all()) {
				final String file = ProfileLogic.achievementFile(data, def, false, has);
				if ((file == null) || !has.test(file)) {
					wrong.add(def.id + ": " + file);
				}
			}
			for (int category = 0; category <= ProfileLogic.CAT_MULTIPLAYER; category++) {
				final String file = ProfileLogic.categoryFile(category, false, has);
				assertNotNull(file, "category " + category);
				assertTrue(has.test(file), file);
			}
		}
		assertEquals(new ArrayList<>(), wrong);
	}

	@Test
	void onlyIconsWithAPictureAreOffered() {
		final Predicate<String> old = oldArt();
		for (final boolean expansion : new boolean[] { false, true }) {
			for (int race = 0; race <= PlayerIcons.TOURNEY; race++) {
				for (final PlayerIcons.Icon icon : ProfileLogic.shownIcons(expansion, race, false, old)) {
					assertNotNull(ProfileLogic.iconFile(icon, false, old), icon.key);
				}
			}
		}
		assertEquals(new ArrayList<>(), ProfileLogic.shownIcons(true, PlayerIcons.TOURNEY, false, old));
		assertEquals("tier3x-human", ProfileLogic.shownIcons(true, 1, false, old).get(0).key);
		assertEquals("tier3x-human", ProfileLogic.firstIcon(true, false, old).key);
		assertEquals(5, ProfileLogic.shownIcons(true, 2, false, old).size());
		assertEquals(5, ProfileLogic.shownIcons(false, 1, false, old).size());
		assertNull(ProfileLogic.firstIcon(false, false, file -> false));
		assertEquals(5, ProfileLogic.shownIcons(true, PlayerIcons.TOURNEY, true, file -> true).size());
	}

	@Test
	void noTextOfAnotherModeIsShownInAnyLanguageOfTheGameData() {
		final AchievementDefs defs = AchievementDefs.classic();
		final AchievementText texts = new AchievementText(defs, key -> key.endsWith("_DESC") ? "Another mode" : null);
		for (final AchievementDefs.Def def : defs.all()) {
			assertNotEquals("Another mode", texts.description(def), String.valueOf(def.id));
		}
	}
}
