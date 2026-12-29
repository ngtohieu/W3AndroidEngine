package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.CharBuffer;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.etheller.warsmash.util.RenderMathUtils;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;

/**
 * Where the animation puts a piece of a geoset that one bone moves as a whole: the platform of an elevator, the plate
 * of a foot switch, a floe of an ice bridge. It is read from the model rather than from an instance's nodes, which are
 * only posed while they are in view.
 * Used on the render thread only.
 */
final class RigidPose {
	private static final float BIND_TOLERANCE = 0.001f;
	private static final float RADIUS_MARGIN = 0.1f;
	private static final byte MOVED = 1;
	private static final byte BIND = 2;

	private static final float[] heap = new float[4];
	private static final Vector3 location = new Vector3();
	private static final Quaternion rotation = new Quaternion();
	private static final Vector3 scale = new Vector3();
	private static final Matrix4 local = new Matrix4();

	private final MdxModel model;
	private final int bone;
	/** The first corners of the triangles of the piece; null when it is all of the geoset. */
	final int[] faces;
	/** The bone and what it hangs on, up to the root. */
	private GenericObject[] chain;
	/** What is known of each sequence: whether the piece stays as it was modelled all the time it plays. */
	private byte[] sequences;
	// The sphere around the corners as modelled.
	private final Vector3 center = new Vector3();
	private float radius;
	/** The sphere around each triangle as modelled: the middle and the square of the radius. */
	private float[] faceSpheres;
	private int[] nearFaces;
	// Where the piece was when last asked, which all that stand on it ask in the same frame; null while it has not moved.
	private Matrix4 pose;
	private Matrix4 inversePose;
	private Vector3 posedCenter;
	private float posedRadius;
	private int posedSequence = -1;
	private int posedFrame;
	private int posedCounter;

	private RigidPose(final MdxModel model, final int bone, final int[] faces, final FloatBuffer vertices,
			final CharBuffer corners) {
		this.model = model;
		this.bone = bone;
		this.faces = faces;
		if (faces != null) {
			measure(vertices, corners);
		}
	}

	private void measure(final FloatBuffer vertices, final CharBuffer corners) {
		final BoundingBox box = new BoundingBox();
		final BoundingBox faceBox = new BoundingBox();
		final Vector3 middle = new Vector3();
		this.faceSpheres = new float[this.faces.length * 4];
		this.nearFaces = new int[this.faces.length];
		box.inf();
		for (int t = 0; t < this.faces.length; t++) {
			faceBox.inf();
			for (int i = 0; i < 3; i++) {
				final int vertex = corners.get(this.faces[t] + i) * 3;
				faceBox.ext(vertices.get(vertex), vertices.get(vertex + 1), vertices.get(vertex + 2));
			}
			box.ext(faceBox);
			faceBox.getCenter(middle);
			final float faceRadius = middle.dst(faceBox.max) + RADIUS_MARGIN;
			this.faceSpheres[t * 4] = middle.x;
			this.faceSpheres[(t * 4) + 1] = middle.y;
			this.faceSpheres[(t * 4) + 2] = middle.z;
			this.faceSpheres[(t * 4) + 3] = faceRadius * faceRadius;
		}
		box.getCenter(this.center);
		this.radius = this.center.dst(box.max) + RADIUS_MARGIN;
	}

	/** The pieces of a geoset whose triangles hang on these bones. */
	static RigidPose[] split(final MdxModel model, final int[] faceBones, final FloatBuffer vertices,
			final CharBuffer corners) {
		if (faceBones.length == 1) {
			return new RigidPose[] { new RigidPose(model, faceBones[0], null, vertices, corners) };
		}
		final LinkedHashMap<Integer, Integer> sizes = new LinkedHashMap<>();
		for (final int bone : faceBones) {
			sizes.merge(bone, 1, Integer::sum);
		}
		final RigidPose[] pieces = new RigidPose[sizes.size()];
		int piece = 0;
		for (final Map.Entry<Integer, Integer> size : sizes.entrySet()) {
			final int[] faces = new int[size.getValue()];
			int count = 0;
			for (int t = 0; t < faceBones.length; t++) {
				if (faceBones[t] == size.getKey()) {
					faces[count++] = t * 3;
				}
			}
			pieces[piece++] = new RigidPose(model, size.getKey(), faces, vertices, corners);
		}
		return pieces;
	}

	/**
	 * The bone of each triangle of the geoset, only one when all hang on the same, or null when a triangle hangs on more
	 * than one, as the skin of a unit does: then the geoset has no pieces that move as a whole.
	 */
	static int[] faceBones(final MdlxGeoset geoset) {
		final short[] faces = geoset.getFaces();
		final int count = geoset.getVertices().length / 3;
		final boolean skinned = geoset.skin != null;
		final long[] matrixIndices = geoset.getMatrixIndices();
		if (!skinned && ((matrixIndices == null) || (matrixIndices.length == 0))) {
			return null;
		}
		final int[] groupStarts = skinned ? null : SetupGeosets.matrixGroupStarts(geoset);
		final int[] bones = new int[faces.length / 3];
		boolean single = bones.length > 0;
		for (int t = 0; t < bones.length; t++) {
			int bone = -1;
			for (int corner = 0; corner < 3; corner++) {
				final int vertex = faces[(t * 3) + corner] & 0xFFFF;
				if (vertex >= count) {
					return null;
				}
				final int other = skinned ? skinBone(geoset.skin, vertex)
						: groupBone(geoset.getVertexGroups(), matrixIndices, groupStarts, vertex);
				if ((other == -1) || ((bone != -1) && (bone != other))) {
					return null;
				}
				bone = other;
			}
			bones[t] = bone;
			single &= bone == bones[0];
		}
		return single ? new int[] { bones[0] } : bones;
	}

	private static int skinBone(final short[] skin, final int vertex) {
		int bone = -1;
		for (int j = 0; j < 4; j++) {
			if ((skin[(vertex * 8) + 4 + j] & 0xFF) != 0) {
				final int other = skin[(vertex * 8) + j] & 0xFFFF;
				if ((bone != -1) && (bone != other)) {
					return -1;
				}
				bone = other;
			}
		}
		return bone;
	}

	private static int groupBone(final short[] vertexGroups, final long[] matrixIndices, final int[] groupStarts,
			final int vertex) {
		final int group = (vertex < vertexGroups.length) ? vertexGroups[vertex] : 0;
		if ((group < 0) || (group >= (groupStarts.length - 1))
				|| ((groupStarts[group + 1] - groupStarts[group]) != 1)) {
			return -1;
		}
		return (int) matrixIndices[groupStarts[group]];
	}

	/** Puts the piece where it is at the frame; false when it stays where it was modelled all through the sequence. */
	boolean moveTo(final int sequence, final int frame, final int counter) {
		if ((sequence == this.posedSequence) && (frame == this.posedFrame) && (counter == this.posedCounter)) {
			return true;
		}
		if (this.sequences == null) {
			this.chain = chain();
			this.sequences = new byte[this.model.sequences.size()];
		}
		if (this.sequences[sequence] == BIND) {
			return false;
		}
		if (this.pose == null) {
			this.pose = new Matrix4();
			this.inversePose = new Matrix4();
			this.posedCenter = new Vector3();
		}
		this.posedSequence = -1;
		this.pose.idt();
		for (final GenericObject object : this.chain) {
			object.getTranslation(heap, sequence, frame, counter);
			location.set(heap[0], heap[1], heap[2]);
			object.getRotation(heap, sequence, frame, counter);
			rotation.set(heap[0], heap[1], heap[2], heap[3]);
			object.getScale(heap, sequence, frame, counter);
			scale.set(heap[0], heap[1], heap[2]);
			RenderMathUtils.fromRotationTranslationScaleOrigin(rotation, location, scale, local, object.pivotVector());
			this.pose.mulLeft(local);
		}
		if (this.sequences[sequence] == 0) {
			this.sequences[sequence] = (!varies(sequence) && isIdentity(this.pose.val)) ? BIND : MOVED;
			if (this.sequences[sequence] == BIND) {
				return false;
			}
		}
		this.inversePose.set(this.pose);
		Matrix4.inv(this.inversePose.val);
		this.posedCenter.set(this.center).mul(this.pose);
		this.posedRadius = this.radius * Math.max(this.pose.getScaleX(), Math.max(this.pose.getScaleY(), this.pose.getScaleZ()));
		this.posedSequence = sequence;
		this.posedFrame = frame;
		this.posedCounter = counter;
		return true;
	}

	/** From the piece as modelled to where it was last moved to. */
	Matrix4 pose() {
		return this.pose;
	}

	Matrix4 inversePose() {
		return this.inversePose;
	}

	/** Whether the line can meet the piece, moved or as modelled. The direction is as long as it comes. */
	boolean isNear(final Vector3 origin, final Vector3 direction, final boolean moved) {
		final Vector3 middle = moved ? this.posedCenter : this.center;
		final float reach = moved ? this.posedRadius : this.radius;
		final float x = middle.x - origin.x;
		final float y = middle.y - origin.y;
		final float z = middle.z - origin.z;
		final float crossX = (y * direction.z) - (z * direction.y);
		final float crossY = (z * direction.x) - (x * direction.z);
		final float crossZ = (x * direction.y) - (y * direction.x);
		return ((crossX * crossX) + (crossY * crossY) + (crossZ * crossZ)) <= (reach * reach * direction.len2());
	}

	/** Gathers the triangles the line, given in the space of the piece as modelled, can meet; returns how many. */
	int findNearFaces(final Vector3 origin, final Vector3 direction) {
		final float[] spheres = this.faceSpheres;
		final float directionX = direction.x;
		final float directionY = direction.y;
		final float directionZ = direction.z;
		final float length2 = direction.len2();
		int count = 0;
		for (int t = 0; t < this.faces.length; t++) {
			final float x = spheres[t * 4] - origin.x;
			final float y = spheres[(t * 4) + 1] - origin.y;
			final float z = spheres[(t * 4) + 2] - origin.z;
			final float crossX = (y * directionZ) - (z * directionY);
			final float crossY = (z * directionX) - (x * directionZ);
			final float crossZ = (x * directionY) - (y * directionX);
			if (((crossX * crossX) + (crossY * crossY) + (crossZ * crossZ)) <= (spheres[(t * 4) + 3] * length2)) {
				this.nearFaces[count++] = this.faces[t];
			}
		}
		return count;
	}

	int[] nearFaces() {
		return this.nearFaces;
	}

	private GenericObject[] chain() {
		final int count = this.model.genericObjects.size();
		final GenericObject[] chain = new GenericObject[count];
		int length = 0;
		int index = this.bone;
		while ((index >= 0) && (index < count) && (length < count)) {
			final GenericObject object = this.model.genericObjects.get(index);
			chain[length++] = object;
			index = (object.parentId == -1) ? -1 : this.model.nodeIndexOf(object.parentId);
		}
		return Arrays.copyOf(chain, length);
	}

	private boolean varies(final int sequence) {
		for (final GenericObject object : this.chain) {
			if (object.variants.of(sequence) != 0) {
				return true;
			}
		}
		return false;
	}

	private static boolean isIdentity(final float[] matrix) {
		for (int i = 0; i < 16; i++) {
			if (Math.abs(matrix[i] - (((i % 5) == 0) ? 1 : 0)) > BIND_TOLERANCE) {
				return false;
			}
		}
		return true;
	}
}
