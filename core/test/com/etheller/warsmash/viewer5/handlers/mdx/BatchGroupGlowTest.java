package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;

/** The HD values of a layer that change over time are read for every draw, without leaving garbage. */
class BatchGroupGlowTest {
	private static final int READS = 100_000;
	private static final int LENGTH = 1000;

	private final MdxModel model = new MdxModel(null, TestObjects.allocate(TestViewer.class), null, null, null);
	private final MdlxLayer source = new MdlxLayer();
	private final float[] params = new float[3];
	private final float[] color = new float[3];

	private static final class TestViewer extends ModelViewer {
		TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}
	}

	BatchGroupGlowTest() {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = "Stand";
		sequence.interval = new long[] { 0, LENGTH };
		this.model.sequences.add(new Sequence(sequence));
		this.source.emissiveGain = 2f;
		this.source.fresnelOpacity = 0.25f;
		this.source.fresnelTeamColor = 0.5f;
		this.source.fresnelColor = new float[] { 0.1f, 0.2f, 0.3f };
	}

	/** Goes from the first value to the last one over the sequence. */
	private <T> void animate(final AnimationMap what, final MdlxTimeline<T> timeline, final T[] values) {
		timeline.name = what.getWar3id();
		timeline.interpolationType = InterpolationType.LINEAR;
		timeline.frames = new long[] { 0, LENGTH };
		timeline.values = values;
		this.source.timelines.add(timeline);
	}

	private void animateGainOpacityAndColor() {
		animate(AnimationMap.KMTE, new MdlxFloatTimeline(), new float[][] { { 0f }, { 4f } });
		animate(AnimationMap.KFCA, new MdlxFloatTimeline(), new float[][] { { 1f }, { 0f } });
		animate(AnimationMap.KFC3, new MdlxFloatArrayTimeline(3), new float[][] { { 0f, 0f, 0f }, { 1f, 0.5f, 0.25f } });
	}

	private Layer layer() {
		return new Layer(this.model, this.source, 0, 0, 1);
	}

	/** Reads the values the way the draw did before it kept its arrays. */
	private static float[][] readOneByOne(final Layer layer, final int sequence, final int frame) {
		final float[] gain = new float[1];
		final float[] opacity = new float[1];
		final float[] color = new float[3];
		layer.getEmissiveGain(gain, sequence, frame, 0);
		layer.getFresnelOpacity(opacity, sequence, frame, 0);
		layer.getFresnelColor(color, sequence, frame, 0);
		return new float[][] { { gain[0], opacity[0], layer.getFresnelTeamColor(new long[1], sequence, frame, 0) },
				color };
	}

	private void assertSameAsOneByOne(final Layer layer) {
		for (final int sequence : new int[] { -1, 0 }) {
			for (int frame = 0; frame <= LENGTH; frame += 125) {
				// what the draw before left in the arrays must not show
				Arrays.fill(this.params, 99f);
				Arrays.fill(this.color, 99f);
				BatchGroup.readGlow(layer, sequence, frame, 0, this.params, this.color);
				final float[][] expected = readOneByOne(layer, sequence, frame);
				assertArrayEquals(expected[0], this.params);
				assertArrayEquals(expected[1], this.color);
			}
		}
	}

	@Test
	void layerWithoutTimelinesKeepsItsOwnValues() {
		final Layer layer = layer();
		assertSameAsOneByOne(layer);
		BatchGroup.readGlow(layer, 0, 500, 0, this.params, this.color);
		assertArrayEquals(new float[] { 2f, 0.25f, 0.5f }, this.params);
		assertArrayEquals(new float[] { 0.1f, 0.2f, 0.3f }, this.color);
	}

	@Test
	void timelinesGiveTheValuesOfTheFrame() {
		animateGainOpacityAndColor();
		final Layer layer = layer();
		assertTrue(layer.hdAnimated);
		assertSameAsOneByOne(layer);
		BatchGroup.readGlow(layer, 0, 500, 0, this.params, this.color);
		assertArrayEquals(new float[] { 2f, 0.5f, 0.5f }, this.params);
		assertArrayEquals(new float[] { 0.5f, 0.25f, 0.125f }, this.color);
	}

	@Test
	void oneTimelineLeavesTheOtherValuesAlone() {
		animate(AnimationMap.KFCA, new MdlxFloatTimeline(), new float[][] { { 1f }, { 0f } });
		final Layer layer = layer();
		assertSameAsOneByOne(layer);
		BatchGroup.readGlow(layer, 0, 500, 0, this.params, this.color);
		assertArrayEquals(new float[] { 2f, 0.5f, 0.5f }, this.params);
	}

	@Test
	void readingLeavesNoGarbage() {
		animateGainOpacityAndColor();
		final Layer layer = layer();
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		BatchGroup.readGlow(layer, 0, 0, 0, this.params, this.color);
		final long before = threads.getThreadAllocatedBytes(thread);
		for (int i = 0; i < READS; i++) {
			BatchGroup.readGlow(layer, 0, i % LENGTH, 0, this.params, this.color);
		}
		final long allocated = threads.getThreadAllocatedBytes(thread) - before;
		assertTrue(allocated < 64 * 1024, allocated + " bytes in " + READS + " reads");
	}
}
