package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;

/** What the engine's own menu says in the player's language: the game's data first, then the engine's tables. */
class MenuTextTest {
	@AfterEach
	void back() {
		LauncherText.use((LauncherText.Source) null);
		play("");
	}

	private static void play(final String language) {
		final DataTable ini = new DataTable(null);
		GameLanguage.apply(ini, language);
		GameLanguage.useInGame(ini);
	}

	private static String failure(final MapIssue issue, final String reason) throws Exception {
		final MenuMapStart start = TestObjects.allocate(MenuMapStart.class);
		TestObjects.set(start, "mapLoadFailureIssue", issue);
		TestObjects.set(start, "mapLoadFailureReason", reason);
		final Method text = MenuMapStart.class.getDeclaredMethod("failureDialogText");
		text.setAccessible(true);
		return (String) text.invoke(start);
	}

	@Test
	void everyReasonAMapDoesNotStartIsInThePlayersLanguage() throws Exception {
		try (InputStream german = new FileInputStream("../android/res/values-de/strings.xml")) {
			LauncherText.use(new LauncherStrings(german));
		}
		for (final MapIssue issue : MapIssue.values()) {
			if (issue != MapIssue.NONE) {
				assertEquals(LauncherText.get(issue.message), failure(issue, ""));
				assertNotEquals(issue.english, failure(issue, ""), issue.name());
			}
		}
		assertEquals("Die Karte konnte nicht gestartet werden.", failure(MapIssue.NONE, null));
		assertEquals("why", failure(MapIssue.NONE, "why"));
	}

	@Test
	void theLoadingScreenTakesTheGamesWordsAndElseItsOwn() throws Exception {
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		final Matcher rows = Pattern.compile("(?m)^\\s+([A-Z0-9_]+)\\s+\"([^\"]*)\"").matcher(
				new String(Files.readAllBytes(new File("../resources/UI/FrameDef/SmashUI/SmashStrings.fdf").toPath()),
						StandardCharsets.UTF_8));
		while (rows.find()) {
			templates.addDecoratedString(rows.group(1), rows.group(2));
		}
		final GameUI root = TestObjects.allocate(GameUI.class);
		TestObjects.set(root, "templates", templates);
		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		TestObjects.set(menu, "rootFrame", root);
		final MenuLoadingScreen screen = TestObjects.allocate(MenuLoadingScreen.class);
		TestObjects.set(screen, "menu", menu);
		final Method loading = MenuLoadingScreen.class.getDeclaredMethod("reforgedLoadingString");
		loading.setAccessible(true);
		play("deDE");
		assertEquals("Wird geladen...", loading.invoke(screen));
		play("");
		assertEquals("Loading...", loading.invoke(screen));
		play("ruRU");
		templates.addDecoratedString("LOADING_STRING_0", "of the data");
		assertEquals("of the data", loading.invoke(screen));
	}

	@Test
	void theShopWritesDecimalsAsTheGamesLanguageDoes() {
		play("deDE");
		assertEquals("22 + 2,7", ArenaShopWindow.gain(22, 2.7f));
		play("");
		assertEquals("22 + 2.7", ArenaShopWindow.gain(22, 2.7f));
	}
}
