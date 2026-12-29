package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/** A sequence that uses the keys of its timeline plays as one with keys of its own. */
class SdSequenceRunsTest {
	private static final int LENGTH = 60;

	@Test
	void sharedKeysPlayAsOwnOnes() {
		final Random random = new Random(9);
		int ownKeys = 0;
		int sharedKeys = 0;
		for (int round = 0; round < 3000; round++) {
			final MdxModel model = new MdxModel(null, null, ".mdx", null, "made.mdx");
			final MdlxFloatArrayTimeline timeline = timeline(random);
			final int sequences = 1 + random.nextInt(4);
			final int[] starts = new int[sequences];
			final int[] ends = new int[sequences];
			for (int i = 0; i < sequences; i++) {
				starts[i] = random.nextInt(LENGTH);
				ends[i] = starts[i] + random.nextInt(LENGTH - starts[i]);
			}
			final boolean global = (random.nextInt(4) == 0) && inOrder(timeline.frames);
			if (global) {
				starts[0] = 0;
			}
			final VectorSd sd = new VectorSd(model, timeline);
			final int before = model.keyStore().put(new int[0]);
			final SdSequence<float[]> shared = new SdSequence<>(sd, starts, ends, timeline, global,
					SdArrayDescriptor.FLOAT_ARRAY, SdSequence.sharedKeys(model, timeline));
			final int own = model.keyStore().put(new int[0]) - before - bytes(timeline);
			if (own == 0) {
				sharedKeys++;
			}
			else {
				ownKeys++;
			}
			final SdSequence<float[]> apart = new SdSequence<>(sd, starts, ends, timeline, global,
					SdArrayDescriptor.FLOAT_ARRAY, null);
			for (int i = 0; i < sequences; i++) {
				assertEquals(apart.isConstant(i), shared.isConstant(i));
				for (int frame = -1; frame <= LENGTH; frame++) {
					final float[] expected = new float[3];
					final float[] actual = new float[3];
					assertEquals(apart.getValue(sd, expected, i, frame), shared.getValue(sd, actual, i, frame));
					assertArrayEquals(expected, actual, 0f);
				}
			}
		}
		assertTrue((sharedKeys > 1000) && (ownKeys > 100), sharedKeys + " and " + ownKeys);
	}

	private static MdlxFloatArrayTimeline counting(final int keys) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(3);
		timeline.name = War3ID.fromString("KGTR");
		timeline.interpolationType = InterpolationType.LINEAR;
		timeline.globalSequenceId = -1;
		timeline.frames = new long[keys];
		timeline.values = new float[keys][];
		for (int i = 0; i < keys; i++) {
			timeline.frames[i] = i;
			timeline.values[i] = new float[] { i, 0, 0 };
		}
		return timeline;
	}

	private static SdSequence<float[]> sequences(final MdxModel model, final VectorSd sd,
			final MdlxFloatArrayTimeline timeline, final int... starts) {
		final int[] ends = new int[starts.length];
		for (int i = 0; i < starts.length; i++) {
			ends[i] = (i == (starts.length - 1) ? timeline.frames.length : starts[i + 1]) - 1;
		}
		return new SdSequence<>(sd, starts, ends, timeline, false, SdArrayDescriptor.FLOAT_ARRAY,
				SdSequence.sharedKeys(model, timeline));
	}

	/** Where the keys of a sequence are takes two bytes a number, unless a timeline has more keys than that counts. */
	@Test
	void theRunsAreNarrowAndVeryLongTimelinesStillPlay() {
		final MdxModel model = new MdxModel(null, null, ".mdx", null, "made.mdx");
		final MdlxFloatArrayTimeline usual = counting(300);
		final VectorSd usualSd = new VectorSd(model, usual);
		assertTrue(TestObjects.get(sequences(model, usualSd, usual, 0, 100, 200), "runs") instanceof char[]);

		final float[] value = new float[3];
		// a first key past 65535, and a count that does not fit with its flag
		for (final int[] starts : new int[][] { { 0, 100, 69000 }, { 0, 100, 30000 } }) {
			final MdlxFloatArrayTimeline timeline = counting(70000);
			final VectorSd sd = new VectorSd(model, timeline);
			final SdSequence<float[]> sequences = sequences(model, sd, timeline, starts);
			for (int i = 0; i < starts.length; i++) {
				assertTrue(!sequences.isConstant(i) && sequences.hasKeys(i));
				sequences.getValue(sd, value, i, starts[i] + 7);
				assertEquals(starts[i] + 7, value[0], 0.01f);
			}
			sequences.getValue(sd, value, 2, 69990);
			assertEquals(69990, value[0], 0.01f);
		}
	}

	private static boolean inOrder(final long[] frames) {
		for (int i = 1; i < frames.length; i++) {
			if (frames[i] < frames[i - 1]) {
				return false;
			}
		}
		return true;
	}

	private static int bytes(final MdlxFloatArrayTimeline timeline) {
		return timeline.frames.length * 4 * (1 + (3 * (timeline.interpolationType.tangential() ? 3 : 1)));
	}

	/** Keys mostly in the order of their time, some of them alike. */
	private static MdlxFloatArrayTimeline timeline(final Random random) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(3);
		timeline.name = War3ID.fromString("KGTR");
		timeline.interpolationType = InterpolationType.values()[random.nextInt(4)];
		final int keys = 1 + random.nextInt(8);
		timeline.frames = new long[keys];
		timeline.values = new float[keys][];
		if (timeline.interpolationType.tangential()) {
			timeline.inTans = new float[keys][];
			timeline.outTans = new float[keys][];
		}
		for (int i = 0; i < keys; i++) {
			timeline.frames[i] = random.nextInt(LENGTH);
		}
		if (random.nextInt(5) != 0) {
			Arrays.sort(timeline.frames);
		}
		for (int i = 0; i < keys; i++) {
			timeline.values[i] = key(random);
			if (timeline.interpolationType.tangential()) {
				timeline.inTans[i] = key(random);
				timeline.outTans[i] = key(random);
			}
		}
		return timeline;
	}

	private static float[] key(final Random random) {
		return new float[] { random.nextInt(2), 0, 1 };
	}
}
