package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** A package that names no version has a summary without one, in every language of the launcher. */
class PackageSummaryTest {
	private static final Pattern SUMMARY = Pattern
			.compile("name=\"data_folder_import_package\">([^<]*)</string>");

	@Test
	void theMissingVersionLeavesNoGap() throws IOException {
		int languages = 0;
		for (final File folder : new File("../android/res").listFiles()) {
			final File strings = new File(folder, "strings.xml");
			if (!strings.isFile()) {
				continue;
			}
			final Matcher line = SUMMARY
					.matcher(new String(Files.readAllBytes(strings.toPath()), StandardCharsets.UTF_8));
			assertTrue(line.find(), folder.getName());
			final String summary = DataPackage
					.withoutEmptyParts(String.format(line.group(1), "data.zip", "", 3, "1 MB"));
			assertEquals(3, summary.split(" · ").length, summary);
			assertTrue(summary.startsWith("data.zip · ") && summary.endsWith(" · 1 MB"), summary);
			languages++;
		}
		assertEquals(12, languages);
	}
}
