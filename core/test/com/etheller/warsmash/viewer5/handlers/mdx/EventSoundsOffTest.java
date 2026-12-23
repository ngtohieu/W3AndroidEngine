package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** An instance with its event sounds off does not reach for the sound files of its event objects. */
class EventSoundsOffTest {
	private int asked;

	@Test
	void noSoundIsLookedUp() {
		final EventObjectEmitterObject object = TestObjects.allocate(EventObjectEmitterObject.class);
		TestObjects.set(object, "decodedBuffers", new ArrayList<Object>() {
			@Override
			public boolean isEmpty() {
				EventSoundsOffTest.this.asked++;
				return true;
			}
		});
		final MdxViewer viewer = TestObjects.allocate(MdxViewer.class);
		viewer.audioEnabled = true;
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "viewer", viewer);
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(instance, "model", model);
		instance.scene = TestObjects.allocate(com.etheller.warsmash.viewer5.SimpleScene.class);
		instance.scene.audioEnabled = true;
		TestObjects.set(instance, "nodes", new MdxNode[1]);
		final EventObjectSnd sound = new EventObjectSnd(new EventObjectSndEmitter(instance, object));
		sound.bind(0);
		assertEquals(1, this.asked);
		instance.eventSoundsOff = true;
		sound.bind(0);
		assertEquals(1, this.asked);
		instance.eventSoundsOff = false;
		sound.bind(0);
		assertEquals(2, this.asked);
	}
}
