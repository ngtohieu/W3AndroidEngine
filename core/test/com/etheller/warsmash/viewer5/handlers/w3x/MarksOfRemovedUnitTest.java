package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.EventObjectEmitterObject;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxEventObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** Blood a unit's model lays on the ground outlasts the unit when a script removes it, and ends by its own time. */
class MarksOfRemovedUnitTest extends WorldFrameRig {
	private static final float MARK_SECONDS = 2;

	private final List<RenderUnit> bleeding = new ArrayList<>();
	private War3MapRenderController controller;

	private MdxModel bleedingModel() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		final MdlxEventObject blood = new MdlxEventObject();
		blood.setName("SPLxHBL0");
		blood.setObjectId(0);
		TestObjects.set(blood, "keyFrames", new long[] { 100 });
		file.getEventObjects().add(blood);
		file.getPivotPoints().add(new float[3]);
		final MdxModel model = build(file);
		final EventObjectEmitterObject mark = model.getEventObjects().get(0);
		mark.lifeSpan = MARK_SECONDS;
		mark.scale = 30;
		mark.columns = 1;
		mark.rows = 1;
		mark.intervalTimes = new float[] { 1, 1 };
		mark.intervals = new float[2][3];
		mark.colors = new float[3][4];
		TestObjects.set(mark, "ok", true);
		return model;
	}

	/** Units whose blood has just been laid. */
	private void wound(final int count) throws Exception {
		this.controller = new War3MapRenderController(this.map);
		final MdxModel model = bleedingModel();
		for (int i = 0; i < count; i++) {
			final RenderUnit unit = this.map.units.get(i);
			this.map.worldScene.removeInstance(unit.instance);
			final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
			TestObjects.set(unit, "instance", instance);
			instance.setScene(this.map.worldScene);
			instance.setLocation(unit.getX(), unit.getY(), 0);
			instance.setSequence(0);
			this.map.unitToRenderPeer.put(this.units.get(i), unit);
			this.bleeding.add(unit);
		}
		for (int i = 0; i < 12; i++) {
			frame();
		}
	}

	/** Nothing burns in the picture but the first units. */
	private void alone(final int count) {
		for (final RenderUnit unit : new ArrayList<>(this.map.units.subList(count, this.map.units.size()))) {
			this.map.worldScene.removeInstance(unit.instance);
			this.map.units.remove(unit);
			this.map.widgets.remove(unit);
		}
		for (final RenderEffect effect : this.map.projectiles) {
			this.map.worldScene.removeInstance((MdxComplexInstance) TestObjects.get(effect, "modelInstance"));
		}
		this.map.projectiles.clear();
	}

	private int drawnInAFrame() {
		this.particlesDrawn = 0;
		frame();
		return this.particlesDrawn;
	}

	@Test
	void theMarkStaysForItsOwnTimeAndThenNothingIsLeft() throws Exception {
		alone(1);
		wound(1);
		final MdxComplexInstance instance = this.bleeding.get(0).instance;
		assertTrue(instance.hasGroundMarksAlive());
		this.controller.removeUnit(this.units.get(0));
		assertSame(this.map.worldScene, instance.scene);
		int frames = 0;
		while ((instance.scene != null) && (frames < 1000)) {
			assertTrue(instance.hasGroundMarksAlive());
			frame();
			frames++;
		}
		assertEquals(MARK_SECONDS * 60, frames, 12);
		assertEquals(0, ((List<?>) TestObjects.get(this.map.worldScene, "afterlifeInstances")).size());
	}

	@Test
	void theMarksAreDrawnAsBeforeAndNoMoreOfThemAreMade() throws Exception {
		alone(100);
		wound(100);
		assertEquals(100, drawnInAFrame());
		for (int i = 0; i < 100; i++) {
			this.controller.removeUnit(this.units.get(i));
		}
		for (int i = 0; i < 60; i++) {
			assertEquals(100, drawnInAFrame());
		}
	}

	@Test
	void whatHungOnTheUnitIsNotDrawnWithItsMarks() throws Exception {
		alone(1);
		wound(1);
		final MdxComplexInstance instance = this.bleeding.get(0).instance;
		final MdxComplexInstance effect = (MdxComplexInstance) bleedingModel().addInstance();
		effect.setParent(instance);
		effect.setScene(this.map.worldScene);
		effect.setSequence(0);
		frame();
		final int seen = effect.updateFrame;
		frame();
		assertTrue(effect.updateFrame > seen, "it was drawn while the unit was there");
		this.controller.removeUnit(this.units.get(0));
		assertNull(effect.scene);
		final float time = effect.frame;
		for (int i = 0; i < 20; i++) {
			frame();
		}
		assertSame(this.map.worldScene, instance.scene);
		assertEquals(time, effect.frame);
	}

	@Test
	void aUnitWithoutMarksGoesAtOnce() throws Exception {
		wound(1);
		final MdxComplexInstance instance = this.map.units.get(5).instance;
		this.map.unitToRenderPeer.put(this.units.get(5), this.map.units.get(5));
		this.controller.removeUnit(this.units.get(5));
		assertNull(instance.scene);
	}

	@Test
	void whatHungOnTheUnitIsGoneWithIt() throws Exception {
		wound(1);
		final MdxComplexInstance unit = this.bleeding.get(0).instance;
		final MdxComplexInstance fire = (MdxComplexInstance) ((MdxModel) this.map.units.get(5).instance.model)
				.addInstance();
		fire.setParent(unit);
		fire.setScene(this.map.worldScene);
		fire.setSequence(0);
		for (int i = 0; i < 10; i++) {
			frame();
		}
		this.controller.removeUnit(this.units.get(0));
		for (int i = 0; i < 60; i++) {
			frame();
			assertNull(fire.scene);
			assertSame(this.map.worldScene, unit.scene);
		}
	}

	@Test
	void aLoadedGameHasNoneOfThem() throws Exception {
		wound(3);
		this.controller.removeUnit(this.units.get(0));
		this.map.worldScene.endAfterlives();
		assertNull(this.bleeding.get(0).instance.scene);
		assertFalse(this.map.units.contains(this.bleeding.get(0)));
	}

	@Test
	void aFrameWithThemAsksForNoMemory() throws Exception {
		wound(100);
		for (int i = 0; i < 100; i++) {
			this.controller.removeUnit(this.units.get(i));
		}
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		long least = Long.MAX_VALUE;
		for (int i = 0; i < 60; i++) {
			final long before = threads.getThreadAllocatedBytes(thread);
			frame();
			least = Math.min(least, threads.getThreadAllocatedBytes(thread) - before);
		}
		System.out.println("BENCH least bytes of a frame with 100 left marks: " + least);
		assertTrue(least < 2048, "bytes: " + least);
	}
}
