package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** The thread that looks up the lines of a game does not outlive it. */
class PortraitLipSyncEndTest {
	@Test
	void theThreadOfTheLookupsEndsWithTheGame() throws Exception {
		final PortraitLipSync lipSync = new PortraitLipSync(null, null);
		final ExecutorService lookups = Executors.newSingleThreadExecutor();
		lookups.execute(() -> {
		});
		TestObjects.set(lipSync, "lookups", lookups);
		lipSync.dispose();
		assertTrue(lookups.awaitTermination(10, TimeUnit.SECONDS));
		assertNull(TestObjects.get(lipSync, "lookups"));
		lipSync.dispose();
	}
}
