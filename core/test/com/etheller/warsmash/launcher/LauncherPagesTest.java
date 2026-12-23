package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/** Back and the return after the system closed the launcher, for every page there is. */
class LauncherPagesTest {
	private static final Path ACTIVITY = Paths
			.get("../android/src/com/etheller/warsmash/android/LauncherActivity.java");

	private static Map<String, Integer> pages() throws IllegalAccessException {
		final Map<String, Integer> pages = new TreeMap<>();
		for (final Field field : LauncherPages.class.getFields()) {
			if ((field.getType() == int.class) && !field.getName().equals("NONE")) {
				pages.put(field.getName(), field.getInt(null));
			}
		}
		return pages;
	}

	@Test
	void backLeadsHomeFromEveryPage() throws Exception {
		final Map<String, Integer> pages = pages();
		assertEquals(pages.size(), new HashSet<>(pages.values()).size());
		for (final Map.Entry<String, Integer> page : pages.entrySet()) {
			int at = page.getValue();
			if (at == LauncherPages.PREP) {
				assertEquals(LauncherPages.NONE, LauncherPages.back(at));
				continue;
			}
			for (int steps = 0; at != LauncherPages.HOME; steps++) {
				assertTrue(steps < pages.size(), page.getKey() + " never comes home");
				at = LauncherPages.back(at);
				assertNotEquals(LauncherPages.NONE, at, page.getKey() + " closes the launcher");
			}
		}
		assertEquals(LauncherPages.NONE, LauncherPages.back(LauncherPages.HOME));
		assertEquals(LauncherPages.CAMPAIGN, LauncherPages.back(LauncherPages.MISSIONS));
		assertEquals(LauncherPages.CUSTOM, LauncherPages.back(LauncherPages.MAPS));
	}

	@Test
	void everyPageComesBackAfterTheSystemClosedTheLauncher() throws Exception {
		for (final Map.Entry<String, Integer> page : pages().entrySet()) {
			final int kept = LauncherPages.kept(page.getValue(), LauncherPages.OPTIONS);
			assertEquals(page.getValue() == LauncherPages.PREP ? LauncherPages.OPTIONS : page.getValue(),
					LauncherPages.restored(kept), page.getKey());
		}
		for (final int unknown : new int[] { LauncherPages.PREP, LauncherPages.NONE, 99, Integer.MIN_VALUE }) {
			assertEquals(LauncherPages.HOME, LauncherPages.restored(unknown));
		}
	}

	/** A page the activity does not open by its number would come back as Home without a word. */
	@Test
	void theActivityOpensEveryPageByItsNumber() throws Exception {
		final String source = read();
		final String opening = source.substring(source.indexOf("void showPage(final int kind)"));
		final Set<String> missing = new HashSet<>();
		for (final String page : pages().keySet()) {
			assertTrue(source.contains("PAGE_" + page + " = LauncherPages." + page + ";"), page);
			if (!page.equals("PREP") && !page.equals("HOME") && !opening.contains("case PAGE_" + page + ":")) {
				missing.add(page);
			}
		}
		assertEquals(new HashSet<String>(), missing);
	}

	@Test
	void theActivityKeepsItsPage() throws Exception {
		final String source = read();
		final String saving = source.substring(source.indexOf("void onSaveInstanceState("));
		assertTrue(saving.substring(0, saving.indexOf("\n\t}")).contains("LauncherPages.kept(this.shown, this.afterPrep)"));
		assertTrue(source.indexOf("LauncherPages.restored(") < source.indexOf("\t\ttakeReturn();"),
				"a game's result decides the page over the one kept");
	}

	private static String read() throws IOException {
		return new String(Files.readAllBytes(ACTIVITY), StandardCharsets.UTF_8).replace("\r\n", "\n");
	}
}
