package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.List;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.SkeletalNode;

/**
 * The drawing order of a model that has see-through geosets beside particle emitters or other see-through geosets.
 * Within a priority plane they are drawn from the farthest to the nearest: a geoset stands at the middle of the
 * extent its file gives, an emitter where its node is. Equals keep the fixed order, by filter mode. So a glow
 * standing before the smoke of its own model is drawn over it, which an order fixed by filter mode cannot do.
 * Measured on 1.29.
 * <p>
 * What is not shown is left out before the sorting, and neighbours in the sorted order that draw alike are drawn as
 * one group, which gets its program, lights, bones and buffers ready once.
 */
final class TranslucentDepthOrder {
	private final MdxModel model;
	private final GenericGroup[] groups;
	private final int[] planes;
	/** Splats and other event objects have no plane and stay in front of the list, as in the fixed order. */
	private final GenericGroup eventGroup;
	/** The geoset of a batch, or -1 for an emitter. */
	private final int[] nodeIndices;
	private final float[] points;
	/** Neighbours of one kind draw as one group: 0 for emitters, one number for each way of drawing batches. */
	private final int[] kinds;
	/** The event objects, or the items of a run, as the array of their length; made when first needed. */
	private final int[][] runs;
	private final int[] eventObjects;
	private final int[] objects;
	private final int[] run;
	// Instances are drawn one after another by one thread, so these are shared by all instances of the model.
	private final float[] nearness;
	private final int[] order;

	TranslucentDepthOrder(final MdxModel model, final List<Object> sorted) {
		this.model = model;
		final int count = sorted.size();
		this.groups = new GenericGroup[count];
		this.planes = new int[count];
		this.nodeIndices = new int[count];
		this.kinds = new int[count];
		this.objects = new int[count];
		this.points = new float[count * 3];
		this.nearness = new float[count];
		this.order = new int[count];
		final EmitterGroup events = new EmitterGroup(model);
		for (final EventObjectEmitterObject eventObject : model.eventObjects) {
			events.objects.add(eventObject.getIndex());
		}
		this.eventGroup = events.objects.isEmpty() ? null : events;
		this.eventObjects = events.getObjectArray();
		this.run = new int[this.eventObjects.length + count];
		this.runs = new int[this.run.length + 1][];
		for (int i = 0; i < count; i++) {
			final Object object = sorted.get(i);
			this.groups[i] = SetupGroups.createMatchingGroup(model, object);
			this.objects[i] = ((GenericIndexed) object).getIndex();
			this.groups[i].objects.add(this.objects[i]);
			this.planes[i] = SetupGroups.getPrio(object);
			if (object instanceof Batch) {
				final Geoset geoset = ((Batch) object).geoset;
				final Batch batch = (Batch) object;
				this.kinds[i] = 1 + (batch.skinningType.ordinal() * 2) + (batch.hd ? 1 : 0);
				this.nodeIndices[i] = -1;
				this.points[i * 3] = geoset.centerX;
				this.points[(i * 3) + 1] = geoset.centerY;
				this.points[(i * 3) + 2] = geoset.centerZ;
			}
			else {
				this.nodeIndices[i] = ((GenericObject) object).index;
			}
		}
	}

	/** Sorts the first {@code count} indices of the order by plane, then farthest first; equals keep their places. */
	static void sort(final int[] order, final int count, final int[] planes, final float[] nearness) {
		for (int i = 1; i < count; i++) {
			final int item = order[i];
			int j = i - 1;
			while ((j >= 0) && ((planes[order[j]] > planes[item])
					|| ((planes[order[j]] == planes[item]) && (nearness[order[j]] > nearness[item])))) {
				order[j + 1] = order[j];
				j--;
			}
			order[j + 1] = item;
		}
	}

	/** Where the run that begins at {@code from} ends: the first place after it with another kind. */
	static int runEnd(final int[] order, final int from, final int count, final int[] kinds) {
		int end = from + 1;
		while ((end < count) && (kinds[order[end]] == kinds[order[from]])) {
			end++;
		}
		return end;
	}

	/** Puts the items that draw something now into the order, in their fixed places, and says how many they are. */
	private int shown(final MdxComplexInstance instance) {
		int count = 0;
		for (int i = 0; i < this.groups.length; i++) {
			final GenericGroup group = this.groups[i];
			if (!instance.draws(group)) {
				continue;
			}
			final int node = this.nodeIndices[i];
			if (node >= 0) {
				if (((MdxEmitter<?, ?, ?>) instance.nodes[node].object).drawn <= 0) {
					continue;
				}
			}
			else if (!((BatchGroup) group).isShown(instance, this.objects[i])) {
				PerfStats.count(PerfStats.Count.MODEL_GROUPS_SKIPPED, 1);
				continue;
			}
			this.order[count++] = i;
		}
		return count;
	}

	void render(final MdxComplexInstance instance, final Matrix4 mvp) {
		final int count = shown(instance);
		if (count > 1) {
			measure(instance, count);
			sort(this.order, count, this.planes, this.nearness);
		}
		int events = 0;
		if (this.eventGroup != null) {
			for (final int node : this.eventObjects) {
				if (((MdxEmitter<?, ?, ?>) instance.nodes[node].object).drawn > 0) {
					this.run[events++] = node;
				}
			}
			// They are drawn first, together with the emitters that follow them directly.
			if ((events > 0) && ((count == 0) || (this.kinds[this.order[0]] != 0))) {
				draw(instance, mvp, this.eventGroup, events);
				events = 0;
			}
		}
		for (int from = 0; from < count;) {
			final int end = runEnd(this.order, from, count, this.kinds);
			int length = events;
			events = 0;
			for (int i = from; i < end; i++) {
				this.run[length++] = this.objects[this.order[i]];
			}
			draw(instance, mvp, this.groups[this.order[from]], length);
			from = end;
		}
	}

	private void measure(final MdxComplexInstance instance, final int count) {
		final Vector3 toCamera = instance.scene.camera.directionZ;
		final float[] m = instance.worldMatrix.val;
		for (int k = 0; k < count; k++) {
			final int i = this.order[k];
			final int node = this.nodeIndices[i];
			final float x;
			final float y;
			final float z;
			if (node >= 0) {
				final SkeletalNode emitter = instance.nodes[node];
				x = emitter.worldLocationX();
				y = emitter.worldLocationY();
				z = emitter.worldLocationZ();
			}
			else {
				final float px = this.points[i * 3];
				final float py = this.points[(i * 3) + 1];
				final float pz = this.points[(i * 3) + 2];
				x = (m[Matrix4.M00] * px) + (m[Matrix4.M01] * py) + (m[Matrix4.M02] * pz) + m[Matrix4.M03];
				y = (m[Matrix4.M10] * px) + (m[Matrix4.M11] * py) + (m[Matrix4.M12] * pz) + m[Matrix4.M13];
				z = (m[Matrix4.M20] * px) + (m[Matrix4.M21] * py) + (m[Matrix4.M22] * pz) + m[Matrix4.M23];
			}
			this.nearness[i] = (x * toCamera.x) + (y * toCamera.y) + (z * toCamera.z);
		}
	}

	private void draw(final MdxComplexInstance instance, final Matrix4 mvp, final GenericGroup group,
			final int length) {
		int[] items = this.runs[length];
		if (items == null) {
			items = this.runs[length] = new int[length];
		}
		System.arraycopy(this.run, 0, items, 0, length);
		if (PerfStats.ENABLED && (group instanceof EmitterGroup)) {
			final long emitterStart = PerfStats.microStart();
			group.renderRun(instance, mvp, items);
			PerfStats.micro(PerfStats.Micro.TRANSLUCENT_EMITTERS, emitterStart);
			PerfStats.count(PerfStats.Count.EMITTER_GROUPS, 1);
		}
		else {
			group.renderRun(instance, mvp, items);
			PerfStats.count(PerfStats.Count.MODEL_GROUPS, 1);
		}
		if (WarsmashConstants.ENABLE_DEBUG) {
			final int glGetError = com.badlogic.gdx.Gdx.gl.glGetError();
			if (glGetError != com.badlogic.gdx.graphics.GL20.GL_NO_ERROR) {
				throw new IllegalStateException("GL ERROR: " + glGetError + " ON " + this.model.name + " (Translucent)");
			}
		}
	}
}
