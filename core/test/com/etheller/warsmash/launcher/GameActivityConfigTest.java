package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Android makes an activity anew for every change of the device's configuration it does not say it handles, and the
 * running game is lost with the old one. The game and the movies it plays over itself must handle all there are.
 */
class GameActivityConfigTest {
	/** The changes of Android 16; resourcesUnused is no change but a way to refuse them all. */
	private static final String ALL = "mcc|mnc|locale|touchscreen|keyboard|keyboardHidden|navigation|orientation"
			+ "|screenLayout|uiMode|screenSize|smallestScreenSize|density|layoutDirection|colorMode|grammaticalGender"
			+ "|fontScale|fontWeightAdjustment|assetsPaths";

	@Test
	void noChangeOfTheDeviceMakesTheRunningGameAnew() throws Exception {
		File manifest = new File("../android/AndroidManifest.xml");
		if (!manifest.isFile()) {
			manifest = new File("android/AndroidManifest.xml");
		}
		Assumptions.assumeTrue(manifest.isFile());
		final NodeList activities = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
				.getElementsByTagName("activity");
		int checked = 0;
		for (int i = 0; i < activities.getLength(); i++) {
			final Element activity = (Element) activities.item(i);
			final String name = activity.getAttribute("android:name");
			if (".AndroidLauncher".equals(name) || ".MovieActivity".equals(name)) {
				final Set<String> missing = parts(ALL);
				missing.removeAll(parts(activity.getAttribute("android:configChanges")));
				assertEquals(new TreeSet<>(), missing, name);
				checked++;
			}
		}
		assertEquals(2, checked);
	}

	private static Set<String> parts(final String flags) {
		return new TreeSet<>(Arrays.asList(flags.split("\\|")));
	}
}
