package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;

import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.SceneUpdateWorkers;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;

/**
 * The keys of one timeline in each sequence of its model (or in its one global sequence). A model of an HD map has
 * a few hundred thousand of these runs, so they are kept as numbers in arrays, not as an object each.
 */
public final class SdSequence<TYPE> {
	private static final boolean INJECT_FRAMES_GHOSTWOLF_STYLE = false;

	// The interval of every sequence, those of the model shared by all its timelines.
	private final int[] starts;
	private final int[] ends;
	// The keys of HD models fill most of a phone's heap. Float keys are kept as flat arrays in the model's key store,
	// outside the heap: those of the whole timeline, shared by its sequences, where the sequence's keys are a run of
	// them (first, count); otherwise the sequence's own. A constant sequence keeps only its first key; one without keys has none and shows the
	// timeline's default value.
	// Per sequence: the index of its first key, then its number of keys shifted up one with a set bit when constant.
	private char[] runs;
	// Those of a timeline with a number too large for the narrow array, which is null then; else null.
	private int[] wideRuns;
	// The keys of each sequence; null when they are the same holder in all that have keys.
	private final SharedKeys[] keys;
	private final SharedKeys sameKeys;
	// For a rotation timeline that is played: the slerp setups of every pair of keys a sequence goes between, made
	// when first needed (the sequences of a model that are never played do not get one). The scene update's worker
	// threads may make them at the same time; they all make the same ones.
	private volatile AtomicReferenceArray<float[]> slerpSetups;
	// The keys of each sequence on the heap, from the first time it is played: only its own run is copied, the runs of
	// the sequences a model never plays (most of a unit's) stay outside the heap.
	private volatile Played[] played;
	// Keys taken out of the flat arrays for the interpolation are put in the calling thread's own heaps.
	private static final float[][] NO_TANS = new float[0][];

	public int size() {
		return this.starts.length;
	}

	public long getEnd(final int sequence) {
		return this.ends[sequence];
	}

	public boolean isConstant(final int sequence) {
		final int run = run((sequence * 2) + 1);
		return ((run & 1) != 0) || (run == 0);
	}

	/** Whether the timeline has a key in the sequence; one without shows the default value all the time. */
	boolean hasKeys(final int sequence) {
		return run((sequence * 2) + 1) != 0;
	}

	private int run(final int index) {
		final char[] runs = this.runs;
		return runs != null ? runs[index] : this.wideRuns[index];
	}

	/**
	 * The runs of a timeline in the sequences with these intervals; the arrays are kept, not copied. A global
	 * sequence is one interval.
	 */
	public SdSequence(final Sd<TYPE> sd, final int[] starts, final int[] ends, final MdlxTimeline<TYPE> timeline,
			final boolean isGlobalSequence, final SdArrayDescriptor<TYPE> arrayDescriptor, final SharedKeys shared) {
		this.starts = starts;
		this.ends = ends;
		final int sequences = starts.length;
		this.wideRuns = new int[sequences * 2];
		final SharedKeys[] runKeys = new SharedKeys[sequences];
		final long[] frames = timeline.getFrames();
		SharedKeys same = null;
		boolean allSame = true;
		for (int i = 0; i < sequences; i++) {
			// A sequence of the model without a key of this timeline shows the default value.
			if (!isGlobalSequence && !hasKeyIn(frames, starts[i], ends[i])) {
				continue;
			}
			if (!shareRun(sd, i, timeline, isGlobalSequence, shared, runKeys)) {
				buildRun(sd, i, timeline, isGlobalSequence, arrayDescriptor, runKeys);
			}
			if (same == null) {
				same = runKeys[i];
			}
			else if (same != runKeys[i]) {
				allSame = false;
			}
		}
		final ArrayPool pool = sd.model.arrayPool;
		final char[] narrow = narrow(this.wideRuns);
		if (narrow != null) {
			// Timelines of a model mostly put their keys alike, and many have none in any sequence.
			this.runs = pool == null ? narrow : pool.intern(narrow);
			this.wideRuns = null;
		}
		this.sameKeys = allSame ? same : null;
		this.keys = allSame ? null : runKeys;
	}

	private static char[] narrow(final int[] runs) {
		final char[] narrow = new char[runs.length];
		for (int i = 0; i < runs.length; i++) {
			narrow[i] = (char) runs[i];
			if (narrow[i] != runs[i]) {
				return null;
			}
		}
		return narrow;
	}

	private static boolean hasKeyIn(final long[] frames, final long start, final long end) {
		for (final long frame : frames) {
			if ((frame >= start) && (frame <= end)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The run of a sequence whose keys follow each other in the timeline and are used as they are there, which nearly
	 * all do; false when it has to be built.
	 */
	private boolean shareRun(final Sd<TYPE> sd, final int index, final MdlxTimeline<TYPE> timeline,
			final boolean isGlobalSequence, final SharedKeys shared, final SharedKeys[] runKeys) {
		final long[] frames = timeline.getFrames();
		final long start = this.starts[index];
		final long end = this.ends[index];
		if ((shared == null) || (isGlobalSequence && (frames[0] > end))) {
			return false;
		}
		int first = -1;
		int last = -1;
		int count = 0;
		for (int i = 0; i < frames.length; i++) {
			if ((frames[i] >= start) && (frames[i] <= end)) {
				if (first < 0) {
					first = i;
				}
				last = i;
				count++;
			}
		}
		if ((count == 0) || (count != ((last - first) + 1))) {
			return false;
		}
		boolean constant = true;
		if (count > 1) {
			final TYPE[] values = getValues(timeline);
			for (int i = first + 1; constant && (i <= last); i++) {
				constant = equals(values[first], values[i]);
			}
		}
		final boolean tans = !constant && (sd.interpolationType > 1);
		if (tans && (shared.inTans < 0)) {
			return false;
		}
		// Sequences that use the keys the same way share one holder; the others of the timeline hold the tangents of
		// their own use.
		runKeys[index] = tans ? shared : shared.withoutTans();
		this.wideRuns[index * 2] = first;
		this.wideRuns[(index * 2) + 1] = ((constant ? 1 : count) << 1) | (constant ? 1 : 0);
		return true;
	}

	private void buildRun(final Sd<TYPE> sd, final int index, final MdlxTimeline<TYPE> timeline,
			final boolean isGlobalSequence, final SdArrayDescriptor<TYPE> arrayDescriptor,
			final SharedKeys[] runKeys) {
		final long start = this.starts[index];
		final long end = this.ends[index];
		final ArrayList<Long> framesBuilder = new ArrayList<>();
		final ArrayList<TYPE> valuesBuilder = new ArrayList<>();
		final ArrayList<TYPE> inTansBuilder = new ArrayList<>();
		final ArrayList<TYPE> outTansBuilder = new ArrayList<>();
		boolean constant = false;

		final int interpolationType = sd.interpolationType;
		final long[] frames = timeline.getFrames();
		final TYPE[] values = getValues(timeline);
		final TYPE[] inTans = getInTans(timeline);
		final TYPE[] outTans = getOutTans(timeline);
		final TYPE defval = sd.defval;

		// When using a global sequence, where the first key is outside of the
		// sequence's length, it becomes its constant value.
		// When having one key in the sequence's range, and one key outside of
		// it, results seem to be non-deterministic.
		// Sometimes the second key is used too, sometimes not.
		// It also differs depending where the model is viewed - the WE
		// previewer, the WE itself, or the game.
		// All three show different results, none of them make sense.
		// Therefore, only handle the case where the first key is outside.
		// This fixes problems spread over many models, e.g. HeroMountainKing
		// (compare in WE and in Magos).
		final boolean outsideKeyAdded = isGlobalSequence && (frames.length > 0) && (frames[0] > end);
		if (outsideKeyAdded) {
			if (start == end) {
				framesBuilder.add(start);
			}
			else {
				framesBuilder.add(frames[0]);
			}
			valuesBuilder.add(values[0]);
		}

		// Go over the keyframes, and add all of the ones that are in this
		// sequence (start <= frame <= end).
		for (int i = 0, l = frames.length; i < l; i++) {
			final long frame = frames[i];

			if ((frame >= start) && (frame <= end)) {
				framesBuilder.add(frame);
				valuesBuilder.add(values[i]);

				if (interpolationType > 1) {
					inTansBuilder.add(inTans[i]);
					outTansBuilder.add(outTans[i]);
				}
			}
		}

		final int keyframeCount = framesBuilder.size();

		if (keyframeCount == 0) {
			// if there are no keys, use the default value directly.
			constant = true;
			framesBuilder.add(start);
			valuesBuilder.add(defval);
		}
		else if (keyframeCount == 1) {
			// If there's only one key, use it directly
			constant = true;
		}
		else {
			final TYPE firstValue = valuesBuilder.get(0);

			// If all of the values in this sequence are the same, might as well
			// make it constant.
			boolean allFramesMatch = true;
			for (final TYPE value : valuesBuilder) {
				if (!equals(firstValue, value)) {
					allFramesMatch = false;
				}
			}
			constant = allFramesMatch;

			if (!constant && INJECT_FRAMES_GHOSTWOLF_STYLE) {
				// If there is no opening keyframe for this sequence, inject one
				// with the default value.
				final boolean hasStart = framesBuilder.get(0) == start;
				if (!hasStart) {
					framesBuilder.add(start);
					valuesBuilder.add(defval);

					if (interpolationType > 1) {
						inTansBuilder.add(defval);
						outTansBuilder.add(defval);
					}
				}

				// If there is no closing keyframe for this sequence, inject one
				// with the default value.
				if (framesBuilder.get(framesBuilder.size() - 1) != end) {
					framesBuilder.add(end);
					final int sourceIndex = hasStart ? 0 : (valuesBuilder.size() - 1);
					valuesBuilder.add(valuesBuilder.get(sourceIndex));

					if (interpolationType > 1) {
						inTansBuilder.add(inTansBuilder.get(sourceIndex));
						outTansBuilder.add(outTansBuilder.get(sourceIndex));
					}
				}
			}
		}
		final int keyCount = constant ? 1 : framesBuilder.size();
		final int tans = constant ? 0 : inTansBuilder.size();
		this.wideRuns[index * 2 + 1] = (keyCount << 1) | (constant ? 1 : 0);
		final int[] keyFrames = new int[keyCount];
		for (int i = 0; i < keyCount; i++) {
			keyFrames[i] = framesBuilder.get(i).intValue();
		}
		final KeyStore store = sd.model.keyStore();
		final int stride = packedStride(valuesBuilder, keyCount, inTansBuilder, outTansBuilder, tans);
		if (stride > 0) {
			runKeys[index] = new SharedKeys(store, keyCount, store.put(keyFrames),
					store.put(pack(valuesBuilder, keyCount, stride)),
					tans == 0 ? -1 : store.put(pack(inTansBuilder, tans, stride)),
					tans == 0 ? -1 : store.put(pack(outTansBuilder, tans, stride)), stride);
		}
		else {
			final SharedKeys own = new SharedKeys(store, keyCount, store.put(keyFrames), -1, -1, -1, 0);
			own.objectValues = valuesBuilder.subList(0, keyCount).toArray(arrayDescriptor.create(keyCount));
			own.objectInTans = inTansBuilder.subList(0, tans).toArray(arrayDescriptor.create(tans));
			own.objectOutTans = outTansBuilder.subList(0, tans).toArray(arrayDescriptor.create(tans));
			runKeys[index] = own;
		}
	}

	/** The float keys of one timeline in flat arrays, or null when they are not float keys of one length. */
	static SharedKeys sharedKeys(final MdxModel model, final MdlxTimeline<?> timeline) {
		final long[] frames = timeline.getFrames();
		final Object[] values = fixTimelineArray(timeline, timeline.getValues());
		final Object[] inTans = fixTimelineArray(timeline, timeline.getInTans());
		final Object[] outTans = fixTimelineArray(timeline, timeline.getOutTans());
		final int keys = frames.length;
		if ((keys == 0) || (values == null) || (values.length != keys)) {
			return null;
		}
		final boolean hasTans = (inTans != null) && (outTans != null) && (inTans.length == keys)
				&& (outTans.length == keys);
		final List<Object> valueList = Arrays.asList(values);
		final List<Object> inList = hasTans ? Arrays.asList(inTans) : Collections.emptyList();
		final List<Object> outList = hasTans ? Arrays.asList(outTans) : Collections.emptyList();
		final int stride = packedStride(valueList, keys, inList, outList, hasTans ? keys : 0);
		if (stride == 0) {
			return null;
		}
		final int[] intFrames = new int[keys];
		for (int i = 0; i < keys; i++) {
			intFrames[i] = (int) frames[i];
		}
		final KeyStore store = model.keyStore();
		final ArrayPool pool = model.arrayPool;
		if (pool == null) {
			return new SharedKeys(store, keys, store.put(intFrames), store.put(pack(valueList, keys, stride)),
					hasTans ? store.put(pack(inList, keys, stride)) : -1,
					hasTans ? store.put(pack(outList, keys, stride)) : -1, stride);
		}
		return new SharedKeys(store, keys, pool.store(store, intFrames), pool.store(store, pack(valueList, keys, stride)),
				pool.store(store, hasTans ? pack(inList, keys, stride) : null),
				pool.store(store, hasTans ? pack(outList, keys, stride) : null), stride);
	}

	/**
	 * Key frames and float keys at their offsets in the model's key store; the keys are -1 when they are objects,
	 * the tangents when there are none.
	 */
	static final class SharedKeys {
		private final KeyStore store;
		private final int count;
		private final int frames;
		private final int values;
		private final int inTans;
		private final int outTans;
		private final int stride;
		private Object[] objectValues;
		private Object[] objectInTans;
		private Object[] objectOutTans;
		private SharedKeys noTans;

		private SharedKeys(final KeyStore store, final int count, final int frames, final int values,
				final int inTans, final int outTans, final int stride) {
			this.store = store;
			this.count = count;
			this.frames = frames;
			this.values = values;
			this.inTans = inTans;
			this.outTans = outTans;
			this.stride = stride;
		}

		private SharedKeys withoutTans() {
			if ((this.inTans < 0) || (this.values < 0)) {
				return this;
			}
			if (this.noTans == null) {
				this.noTans = new SharedKeys(this.store, this.count, this.frames, this.values, -1, -1, this.stride);
			}
			return this.noTans;
		}
	}

	private static final class Played {
		private final int[] frames;
		private final float[] values;
		private final float[] inTans;
		private final float[] outTans;

		/** The keys first to first + length - 1 of the timeline, at 0 to length - 1. */
		private Played(final SharedKeys keys, final int first, final int length) {
			final KeyStore store = keys.store;
			final int floats = length * keys.stride;
			final int floatsBefore = (first * keys.stride) << 2;
			this.frames = store.heapInts(keys.frames + (first << 2), length);
			this.values = keys.values < 0 ? null : store.heapFloats(keys.values + floatsBefore, floats);
			this.inTans = keys.inTans < 0 ? null : store.heapFloats(keys.inTans + floatsBefore, floats);
			this.outTans = keys.outTans < 0 ? null : store.heapFloats(keys.outTans + floatsBefore, floats);
		}
	}

	/** The length of every key when all are float arrays of one length the flat form handles, else 0. */
	private static int packedStride(final List<?> values, final int keys, final List<?> inTans,
			final List<?> outTans, final int tans) {
		if (!(values.get(0) instanceof float[]) || ((tans != 0) && (tans != keys))) {
			return 0;
		}
		final int stride = ((float[]) values.get(0)).length;
		if ((stride < 1) || (stride > SceneUpdateWorkers.Heaps.MAX_KEY_LENGTH)) {
			return 0;
		}
		for (int i = 0; i < keys; i++) {
			if (((float[]) values.get(i)).length != stride) {
				return 0;
			}
		}
		for (int i = 0; i < tans; i++) {
			if ((((float[]) inTans.get(i)).length != stride) || (((float[]) outTans.get(i)).length != stride)) {
				return 0;
			}
		}
		return stride;
	}

	private static float[] pack(final List<?> keys, final int count, final int stride) {
		final float[] packed = new float[count * stride];
		for (int i = 0; i < count; i++) {
			System.arraycopy(keys.get(i), 0, packed, i * stride, stride);
		}
		return packed;
	}

	private static float[] unpack(final float[] packed, final int index, final float[] key) {
		RenderMathUtils.copy(packed, index * key.length, key, 0, key.length);
		return key;
	}

	private TYPE[] getValues(final MdlxTimeline<TYPE> timeline) {
		final TYPE[] values = timeline.getValues();
		return fixTimelineArray(timeline, values);
	}

	private TYPE[] getOutTans(final MdlxTimeline<TYPE> timeline) {
		final TYPE[] outTans = timeline.getOutTans();
		return fixTimelineArray(timeline, outTans);
	}

	private TYPE[] getInTans(final MdlxTimeline<TYPE> timeline) {
		final TYPE[] inTans = timeline.getInTans();
		return fixTimelineArray(timeline, inTans);
	}

	@SuppressWarnings("unchecked")
	private static <T> T[] fixTimelineArray(final MdlxTimeline<?> timeline, final T[] values) {
		if (values == null) {
			return null;
		}
		if (timeline.getName().equals(AnimationMap.KLAC.getWar3id())
				|| timeline.getName().equals(AnimationMap.KLBC.getWar3id())) {
			final float[][] flippedColorData = new float[values.length][3];
			for (int i = 0; i < values.length; i++) {
				flippedColorData[i] = ParseUtils.newFlippedRGB((float[]) values[i]);
			}
			return (T[]) flippedColorData;
		}
		return values;
	}

	@SuppressWarnings("unchecked")
	public int getValue(final Sd<TYPE> sd, final TYPE out, final int sequence, final long frame) {
		final int run = run((sequence * 2) + 1);
		if (run == 0) {
			sd.copy(out, sd.defval);

			return -1;
		}
		final SharedKeys keys = this.keys == null ? this.sameKeys : this.keys[sequence];
		final int length = run >>> 1;
		final Played played = played(keys, sequence, length);
		final int[] frames = played.frames;
		final int start = this.starts[sequence];

		if (((run & 1) != 0) || (frame < start)) {
			if (keys.values < 0) {
				sd.copy(out, (TYPE) keys.objectValues[0]);
			}
			else if (!copyPacked(sd, keys.stride, played.values, out, 0)) {
				sd.copy(out, (TYPE) unpack(played.values, 0, SceneUpdateWorkers.heaps().keys[keys.stride][0]));
			}

			return -1;
		}
		else {
			int startFrameIndex = -1;
			int endFrameIndex = -1;
			final int lengthLessOne = length - 1;
			if ((frame < frames[0]) || (frame >= frames[lengthLessOne])) {
				startFrameIndex = lengthLessOne;
				endFrameIndex = 0;
			}
			else {
				for (int i = 1; i < length; i++) {
					if (frames[i] > frame) {
						startFrameIndex = i - 1;
						endFrameIndex = i;
						break;
					}
				}
			}
			long startFrame = frames[startFrameIndex];
			final long endFrame = frames[endFrameIndex];
			long timeBetweenFrames = endFrame - startFrame;
			if (timeBetweenFrames < 0) {
				timeBetweenFrames += (this.ends[sequence] - start);
				if (frame < startFrame) {
					startFrame = endFrame;
				}
			}
			final float t = ((timeBetweenFrames) == 0 ? 0 : ((frame - startFrame) / (float) (timeBetweenFrames)));
			if (keys.values >= 0) {
				if (!interpolateRotation(sd, sequence, keys, played, out, startFrameIndex, startFrameIndex,
						endFrameIndex, t)
						&& !interpolateFlat(sd, keys, played, out, startFrameIndex, endFrameIndex, t)) {
					interpolatePacked(sd, keys, played, out, startFrameIndex, endFrameIndex, t);
				}
			}
			else {
				sd.interpolate(out, (TYPE[]) keys.objectValues, (TYPE[]) keys.objectInTans,
						(TYPE[]) keys.objectOutTans, startFrameIndex, endFrameIndex, t);
			}
			return startFrameIndex;
		}
	}

	/*
	 * What copy and interpolate of the three float timelines do, read straight from the flat arrays: the scratch
	 * arrays of the general path below are the calling thread's, and finding the calling thread costs more than the
	 * whole interpolation on Android. The cases left out (unusual key lengths, tangent interpolation without
	 * tangents) take the general path.
	 */
	private static boolean copyPacked(final Sd<?> sd, final int stride, final float[] values, final Object out,
			final int index) {
		if (sd instanceof ScalarSd) {
			((float[]) out)[0] = values[index * stride];
			return true;
		}
		if ((sd instanceof VectorSd) || (sd instanceof QuaternionSd)) {
			System.arraycopy(values, index * stride, out, 0, stride);
			return true;
		}
		return false;
	}

	private static boolean interpolateFlat(final Sd<?> sd, final SharedKeys keys, final Played played, final Object target,
			final int startIndex, final int endIndex, final float t) {
		final int type = sd.interpolationType;
		final int stride = keys.stride;
		final float[] values = played.values;
		final boolean tangents = keys.inTans >= 0;
		if (sd instanceof ScalarSd) {
			if (stride != 1) {
				return false;
			}
			final float[] out = (float[]) target;
			final float startValue = values[startIndex];
			switch (type) {
			case 0:
				out[0] = startValue;
				break;
			case 1:
				out[0] = RenderMathUtils.lerp(startValue, values[endIndex], t);
				break;
			case 2:
				out[0] = RenderMathUtils.hermite(startValue, tangents ? played.outTans[startIndex] : 0f,
						tangents ? played.inTans[endIndex] : 0f, values[endIndex], t);
				break;
			case 3:
				out[0] = RenderMathUtils.bezier(startValue, tangents ? played.outTans[startIndex] : 0f,
						tangents ? played.inTans[endIndex] : 0f, values[endIndex], t);
				break;
			}
			return true;
		}
		if (type == 0) {
			if ((sd instanceof VectorSd) || (sd instanceof QuaternionSd)) {
				System.arraycopy(values, startIndex * stride, target, 0, stride);
				return true;
			}
			return false;
		}
		if (sd instanceof VectorSd) {
			if ((stride != 3) || ((type != 1) && !tangents) || (type > 3)) {
				return false;
			}
			final float[] out = (float[]) target;
			final int a = startIndex * 3;
			final int d = endIndex * 3;
			if (type == 1) {
				out[0] = RenderMathUtils.lerp(values[a], values[d], t);
				out[1] = RenderMathUtils.lerp(values[a + 1], values[d + 1], t);
				out[2] = RenderMathUtils.lerp(values[a + 2], values[d + 2], t);
			}
			else {
				final float[] outTans = played.outTans;
				final float[] inTans = played.inTans;
				if (type == 2) {
					out[0] = RenderMathUtils.hermite(values[a], outTans[a], inTans[d], values[d], t);
					out[1] = RenderMathUtils.hermite(values[a + 1], outTans[a + 1], inTans[d + 1], values[d + 1], t);
					out[2] = RenderMathUtils.hermite(values[a + 2], outTans[a + 2], inTans[d + 2], values[d + 2], t);
				}
				else {
					out[0] = RenderMathUtils.bezier(values[a], outTans[a], inTans[d], values[d], t);
					out[1] = RenderMathUtils.bezier(values[a + 1], outTans[a + 1], inTans[d + 1], values[d + 1], t);
					out[2] = RenderMathUtils.bezier(values[a + 2], outTans[a + 2], inTans[d + 2], values[d + 2], t);
				}
			}
			return true;
		}
		if ((sd instanceof QuaternionSd) && (stride == 4)) {
			final int a = startIndex * 4;
			final int d = endIndex * 4;
			if (type == 1) {
				RenderMathUtils.slerp((float[]) target, values, a, values, d, t);
				return true;
			}
			if (((type == 2) || (type == 3)) && tangents) {
				RenderMathUtils.sqlerp((float[]) target, values, a, played.outTans, a, played.inTans, d, values, d, t);
				return true;
			}
		}
		return false;
	}

	/** The keys are put at 0 and 1 of arrays shaped as the unpacked ones, so the interpolation is the same. */
	@SuppressWarnings("unchecked")
	private void interpolatePacked(final Sd<TYPE> sd, final SharedKeys keys, final Played played, final TYPE out, final int startIndex,
			final int endIndex, final float t) {
		final SceneUpdateWorkers.Heaps heaps = SceneUpdateWorkers.heaps();
		final float[][] heap = heaps.keys[keys.stride];
		final float[][] valuesHeap = heaps.values;
		valuesHeap[0] = unpack(played.values, startIndex, heap[0]);
		valuesHeap[1] = unpack(played.values, endIndex, heap[1]);
		float[][] inTans = NO_TANS;
		float[][] outTans = NO_TANS;
		if (keys.inTans >= 0) {
			heaps.outTans[0] = unpack(played.outTans, startIndex, heap[2]);
			heaps.inTans[1] = unpack(played.inTans, endIndex, heap[3]);
			inTans = heaps.inTans;
			outTans = heaps.outTans;
		}
		sd.interpolate(out, (TYPE[]) valuesHeap, (TYPE[]) inTans, (TYPE[]) outTans, 0, 1, t);
	}

	/**
	 * What {@link QuaternionSd#interpolate} does with the keys of the segment that starts at key index segment
	 * (the last one goes back to the first), with the slerp setups of the segment's pairs of keys kept; false when
	 * the sequence is not one of those.
	 */
	private boolean interpolateRotation(final Sd<?> sd, final int sequence, final SharedKeys keys, final Played played,
			final Object out,
			final int segment, final int startIndex, final int endIndex, final float t) {
		final int type = sd.interpolationType;
		if ((keys.stride != 4) || !(sd instanceof QuaternionSd) || (type < 1) || (type > 3)
				|| ((type != 1) && (keys.inTans < 0))) {
			return false;
		}
		final float[] setups = slerpSetups(sequence, type, played);
		final int offset = segment * 2 * RenderMathUtils.SLERP_SETUP_SIZE;
		final int a = startIndex * 4;
		final int d = endIndex * 4;
		if (type == 1) {
			RenderMathUtils.slerp((float[]) out, played.values, a, played.values, d, t, setups, offset);
		}
		else {
			RenderMathUtils.sqlerp((float[]) out, played.values, a, played.outTans, a, played.inTans, d, played.values, d, t,
					setups, offset);
		}
		return true;
	}

	private Played played(final SharedKeys keys, final int sequence, final int length) {
		Played[] all = this.played;
		if (all == null) {
			all = new Played[this.starts.length];
			this.played = all;
		}
		Played played = all[sequence];
		if (played == null) {
			played = new Played(keys, run(sequence * 2), length);
			all[sequence] = played;
		}
		return played;
	}

	/** The slerp setups of the pairs of keys of every segment, (key, next key) and (out tangent, next in tangent). */
	private float[] slerpSetups(final int sequence, final int interpolationType, final Played keys) {
		AtomicReferenceArray<float[]> all = this.slerpSetups;
		if (all == null) {
			all = new AtomicReferenceArray<>(this.starts.length);
			this.slerpSetups = all;
		}
		float[] setups = all.get(sequence);
		if (setups == null) {
			final int count = run((sequence * 2) + 1) >>> 1;
			setups = new float[count * 2 * RenderMathUtils.SLERP_SETUP_SIZE];
			for (int segment = 0; segment < count; segment++) {
				final int start = segment;
				final int end = segment == (count - 1) ? 0 : start + 1;
				final int offset = segment * 2 * RenderMathUtils.SLERP_SETUP_SIZE;
				RenderMathUtils.slerpSetup(keys.values, start * 4, keys.values, end * 4, setups, offset);
				if (interpolationType != 1) {
					RenderMathUtils.slerpSetup(keys.outTans, start * 4, keys.inTans, end * 4, setups,
							offset + RenderMathUtils.SLERP_SETUP_SIZE);
				}
			}
			all.set(sequence, setups);
		}
		return setups;
	}

	protected final boolean equals(final TYPE a, final TYPE b) {
		if ((a instanceof Float) && (b instanceof Float)) {
			return a.equals(b);
		}
		else if ((a instanceof Long) && (b instanceof Long)) {
			return a.equals(b);
		}
		else if ((a instanceof float[]) && (b instanceof float[])) {
			return Arrays.equals(((float[]) a), (float[]) b);
		}
		else if ((a instanceof long[]) && (b instanceof long[])) {
			return Arrays.equals(((long[]) a), (long[]) b);
		}
		return false;
	}
}
