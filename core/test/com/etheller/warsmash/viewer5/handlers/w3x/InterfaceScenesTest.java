package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceScenes;

/** The cinematic filter is drawn over the world and under the portrait and the clock of the console. */
class InterfaceScenesTest extends WorldFrameRig {
	@Test
	void theFilterCoversTheWorldAlone() {
		TestObjects.set(this.map, "lightDirection", new Vector3(0, 0, 1));
		final InterfaceScenes made = new InterfaceScenes(this.map);
		final int filter = this.map.scenes.indexOf(made.filter);
		assertTrue(this.map.scenes.indexOf(this.map.worldScene) < filter);
		assertTrue(filter < this.map.scenes.indexOf(made.portrait));
		assertTrue(this.map.scenes.indexOf(made.portrait) < this.map.scenes.indexOf(made.ui));
		assertTrue(made.filter.alpha, "the world stays under it");
		assertFalse(made.filter.show, "until a script shows one");
	}
}
