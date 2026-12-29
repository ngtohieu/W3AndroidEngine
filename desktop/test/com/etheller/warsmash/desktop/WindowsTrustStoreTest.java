package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Properties;

import org.junit.jupiter.api.Test;

class WindowsTrustStoreTest {
	private static final String TYPE = "javax.net.ssl.trustStoreType";

	private static String typeFor(final String... pairs) {
		final Properties properties = new Properties();
		for (int i = 0; i < pairs.length; i += 2) {
			properties.setProperty(pairs[i], pairs[i + 1]);
		}
		WindowsTrustStore.use(properties);
		return properties.getProperty(TYPE);
	}

	@Test
	void onlyThePackedWindowsProgramWithNoChoiceOfItsOwnUsesTheStoreOfWindows() {
		assertEquals("Windows-ROOT", typeFor("os.name", "Windows 11", "jpackage.app-path", "a.exe"));
		assertNull(typeFor("os.name", "Windows 11"));
		assertNull(typeFor("os.name", "Mac OS X", "jpackage.app-path", "a"));
		assertNull(typeFor("os.name", "Linux", "jpackage.app-path", "a"));
		assertEquals("PKCS12", typeFor("os.name", "Windows 11", "jpackage.app-path", "a.exe", TYPE, "PKCS12"));
		assertNull(typeFor("os.name", "Windows 11", "jpackage.app-path", "a.exe", "javax.net.ssl.trustStore", "t"));
	}
}
