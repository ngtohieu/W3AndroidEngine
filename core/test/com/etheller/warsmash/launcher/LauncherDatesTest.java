package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The date of a save or a replay is written as the launcher's language does, whatever the system's is. */
class LauncherDatesTest {
	private final Locale system = Locale.getDefault();

	@AfterEach
	void restore() {
		Locale.setDefault(this.system);
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
	}

	@Test
	void everyLanguageWritesItsOwnWay() {
		final String[][] written = { { "enUS", "3/7/26, 3:04 PM", "Mar 7, 2026, 3:04 PM" },
			{ "deDE", "07.03.26, 15:04", "07.03.2026, 15:04" }, { "esES", "7/3/26, 15:04", "7 mar 2026, 15:04" },
			{ "esMX", "07/03/26, 15:04", "7 mar. 2026, 15:04" }, { "frFR", "07/03/2026 15:04", "7 mars 2026, 15:04" },
			{ "itIT", "07/03/26, 15:04", "7 mar 2026, 15:04" },
			{ "koKR", "26. 3. 7. 오후 3:04", "2026. 3. 7. 오후 3:04" },
			{ "plPL", "7.03.2026, 15:04", "7 mar 2026, 15:04" },
			{ "ptBR", "07/03/2026, 15:04", "7 de mar. de 2026, 15:04" },
			{ "ruRU", "07.03.2026, 15:04", "7 мар. 2026 г., 15:04" }, { "zhCN", "2026/3/7 15:04", "2026年3月7日 15:04" },
			{ "zhTW", "2026/3/7 下午3:04", "2026年3月7日 下午3:04" } };
		assertEquals(LauncherLanguage.codes().length, written.length);
		final Date date = new GregorianCalendar(2026, Calendar.MARCH, 7, 15, 4).getTime();
		for (final Locale locale : new Locale[] { Locale.US, Locale.GERMANY, new Locale("ar", "EG") }) {
			Locale.setDefault(locale);
			for (final String[] language : written) {
				LauncherLanguage.use(language[0]);
				assertEquals(language[1], LauncherDates.brief().format(date), language[0]);
				assertEquals(language[2], LauncherDates.full().format(date), language[0]);
			}
		}
	}

	@Test
	void noPageWritesADateAsTheSystemDoes() throws IOException {
		final List<String> found = new ArrayList<>();
		for (final String folder : new String[] { "src/com/etheller/warsmash/launcher",
			"src/com/etheller/warsmash/viewer5/handlers/w3x/ui", "../android/src", "../desktop/src" }) {
			try (Stream<Path> files = Files.walk(new File(folder).toPath())) {
				for (final Path file : files.filter(path -> path.toString().endsWith(".java"))
						.collect(Collectors.toList())) {
					final String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
					if (source.matches("(?s).*DateFormat\\.get\\w*Instance.*")
							|| source.matches("(?s).*new SimpleDateFormat\\(\"[^\"]*\"\\).*")) {
						found.add(file.getFileName().toString());
					}
				}
			}
		}
		assertTrue(found.isEmpty(), "in the system's language: " + found);
	}
}
