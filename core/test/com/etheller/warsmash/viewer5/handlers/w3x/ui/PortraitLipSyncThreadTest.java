package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.facefx.FaceFxLibrary;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;

class PortraitLipSyncThreadTest {
	@Test
	void theLookupThreadEndsWithTheInterfaceOfItsGame() throws Exception {
		final PortraitLipSync lipSync = new PortraitLipSync(TestObjects.allocate(FaceFxLibrary.class), null);
		final Class<?> line = Class.forName(PortraitLipSync.class.getName() + "$Line");
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.model = TestObjects.allocate(MdxModel.class);
		final Object spoken = TestObjects.allocate(line);
		TestObjects.set(spoken, "instance", instance);
		TestObjects.call(lipSync, "lookUp", new Class<?>[] { line }, spoken);
		final ExecutorService lookups = (ExecutorService) TestObjects.get(lipSync, "lookups");
		assertFalse(lookups.isShutdown());
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "lipSync", lipSync);
		ui.endLipSync();
		assertTrue(lookups.awaitTermination(5, TimeUnit.SECONDS));
	}
}
