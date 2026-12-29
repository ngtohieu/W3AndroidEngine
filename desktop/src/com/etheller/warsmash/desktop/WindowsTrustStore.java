package com.etheller.warsmash.desktop;

import java.util.Properties;

/**
 * The packed Windows program trusts the certificates that Windows trusts: an antivirus that reads https traffic puts its
 * own certificate there and not into the Java runtime's list, so the update check failed behind it.
 */
final class WindowsTrustStore {
	private WindowsTrustStore() {
	}

	/** Must run before the first secure connection. A trust store that was chosen on the command line stays. */
	static void use(final Properties properties) {
		if (properties.getProperty("os.name", "").startsWith("Windows")
				// the packed program's launcher sets this one
				&& (properties.getProperty("jpackage.app-path") != null)
				&& (properties.getProperty("javax.net.ssl.trustStore") == null)
				&& (properties.getProperty("javax.net.ssl.trustStoreType") == null)) {
			properties.setProperty("javax.net.ssl.trustStoreType", "Windows-ROOT");
		}
	}
}
