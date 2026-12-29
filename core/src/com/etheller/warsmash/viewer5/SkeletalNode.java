package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;

public abstract class SkeletalNode extends GenericNode {

	// The world transform of a node, kept in two arrays of its model instance with those of the instance's other
	// nodes: the matrices, 16 values a node, so that the bones' matrices lie in one run to be copied at once, and the
	// rotation and scale, 7 values a node. It stays on the heap: every animated node reads and writes it each frame,
	// and on Android each access to a direct buffer costs a call.
	public static final int WORLD_MATRIX = 0;
	public static final int WORLD_ROTATION = 16;
	public static final int WORLD_SCALE = 20;
	/** The values of {@link GenericNode#getWorld}: the matrix, the rotation and the scale in a row. */
	public static final int WORLD_STRIDE = 23;
	public static final int MATRIX_STRIDE = 16;
	public static final int EXTRA_STRIDE = 7;
	private static final int EXTRA_ROTATION = 0;
	private static final int EXTRA_SCALE = 4;

	// The local pose of a node that no timeline moves is the same default for all of them: they read these, and a
	// node that is ever driven from outside takes a pose of its own first.
	private static final Vector3 NO_TRANSLATION = new Vector3();
	private static final Quaternion NO_ROTATION = new Quaternion(0, 0, 0, 1);
	private static final Vector3 NO_SCALING = new Vector3(1, 1, 1);

	public UpdatableObject object;

	public boolean billboarded;
	public boolean billboardedX;
	public boolean billboardedY;
	public boolean billboardedZ;

	// A node holds a blend pose only after a sequence change blended into it; most nodes of a map never do.
	public Quaternion localBlendRotation;
	public Vector3 localBlendScale;

	public Quaternion overrideWorldRotation;
	public Quaternion preOverrideLocalRotation;
	/** Whether the rotation was set by hand until now. */
	public boolean letGo;

	private final float[] matrices;
	private final int matrixBase;
	private final float[] extras;
	private final int extraBase;
	/** The world location is worked out from the world matrix and the pivot once the node has been placed. */
	private boolean placed;

	/**
	 * The node keeps its world matrix in matrices, {@link #MATRIX_STRIDE} floats from matrixBase, and its world
	 * rotation and scale in extras, {@link #EXTRA_STRIDE} floats from extraBase.
	 */
	public SkeletalNode(final float[] matrices, final int matrixBase, final float[] extras, final int extraBase) {
		this.matrices = matrices;
		this.matrixBase = matrixBase;
		this.extras = extras;
		this.extraBase = extraBase;
		this.pivot = NO_TRANSLATION;
		this.localLocation = NO_TRANSLATION;
		this.localRotation = NO_ROTATION;
		this.localScale = NO_SCALING;
		start();
	}

	/**
	 * Puts the node back as it was made, for another instance of the model: the arrays it keeps its world transform in
	 * are zero again, and its parent, object and shared poses are given to it anew.
	 */
	public void renew() {
		this.parent = null;
		this.children = null;
		// A pose shared with every node that has none is not this one's to write to.
		if (this.localLocation != NO_TRANSLATION) {
			this.localLocation.setZero();
		}
		if (this.localRotation != NO_ROTATION) {
			this.localRotation.idt();
		}
		if (this.localScale != NO_SCALING) {
			this.localScale.set(1, 1, 1);
		}
		this.localBlendRotation = null;
		this.localBlendScale = null;
		this.overrideWorldRotation = null;
		this.preOverrideLocalRotation = null;
		this.letGo = false;
		this.placed = false;
		start();
	}

	private void start() {
		initWorld(this.matrices, this.matrixBase, this.extras, this.extraBase);
		this.dontInheritTranslation = false;
		this.dontInheritRotation = false;
		this.dontInheritScaling = false;

		this.visible = true;
		this.wasDirty = false;

		/**
		 * The object associated with this node, if there is any.
		 *
		 * @member {?}
		 */
		this.object = null;

		this.dirty = true;

		this.billboarded = false;
		this.billboardedX = false;
		this.billboardedY = false;
		this.billboardedZ = false;
	}

	/** The world transform a node starts with: identity, at the origin. */
	private static void initWorld(final float[] matrices, final int matrixBase, final float[] extras,
			final int extraBase) {
		matrices[matrixBase + Matrix4.M00] = 1;
		matrices[matrixBase + Matrix4.M11] = 1;
		matrices[matrixBase + Matrix4.M22] = 1;
		matrices[matrixBase + Matrix4.M33] = 1;
		extras[extraBase + EXTRA_ROTATION + 3] = 1;
		extras[extraBase + EXTRA_SCALE] = 1;
		extras[extraBase + EXTRA_SCALE + 1] = 1;
		extras[extraBase + EXTRA_SCALE + 2] = 1;
	}

	private float world(final int index) {
		return this.matrices[this.matrixBase + index];
	}

	private float extra(final int index) {
		return this.extras[this.extraBase + index];
	}

	@Override
	public final Matrix4 getWorldMatrix(final Matrix4 out) {
		copyWorldMatrix(out.val, 0);
		return out;
	}

	/** The 16 values of the world matrix into out from offset. */
	public final void copyWorldMatrix(final float[] out, final int offset) {
		RenderMathUtils.copy(this.matrices, this.matrixBase, out, offset, 16);
	}

	@Override
	public final void getWorld(final float[] out) {
		RenderMathUtils.copy(this.matrices, this.matrixBase, out, WORLD_MATRIX, 16);
		RenderMathUtils.copy(this.extras, this.extraBase, out, WORLD_ROTATION, EXTRA_STRIDE);
	}

	@Override
	public final float worldRotationX() {
		return extra(EXTRA_ROTATION);
	}

	@Override
	public final float worldRotationY() {
		return extra(EXTRA_ROTATION + 1);
	}

	@Override
	public final float worldRotationZ() {
		return extra(EXTRA_ROTATION + 2);
	}

	@Override
	public final float worldRotationW() {
		return extra(EXTRA_ROTATION + 3);
	}

	@Override
	public final float worldScaleX() {
		return extra(EXTRA_SCALE);
	}

	@Override
	public final float worldScaleY() {
		return extra(EXTRA_SCALE + 1);
	}

	@Override
	public final float worldScaleZ() {
		return extra(EXTRA_SCALE + 2);
	}

	@Override
	public final float worldLocationX() {
		if (!this.placed) {
			return 0;
		}
		return (world(WORLD_MATRIX + Matrix4.M00) * this.pivot.x) + (world(WORLD_MATRIX + Matrix4.M01) * this.pivot.y)
				+ (world(WORLD_MATRIX + Matrix4.M02) * this.pivot.z) + world(WORLD_MATRIX + Matrix4.M03);
	}

	@Override
	public final float worldLocationY() {
		if (!this.placed) {
			return 0;
		}
		return (world(WORLD_MATRIX + Matrix4.M10) * this.pivot.x) + (world(WORLD_MATRIX + Matrix4.M11) * this.pivot.y)
				+ (world(WORLD_MATRIX + Matrix4.M12) * this.pivot.z) + world(WORLD_MATRIX + Matrix4.M13);
	}

	@Override
	public final float worldLocationZ() {
		if (!this.placed) {
			return 0;
		}
		return (world(WORLD_MATRIX + Matrix4.M20) * this.pivot.x) + (world(WORLD_MATRIX + Matrix4.M21) * this.pivot.y)
				+ (world(WORLD_MATRIX + Matrix4.M22) * this.pivot.z) + world(WORLD_MATRIX + Matrix4.M23);
	}

	/** @param heaps the scratch values of the calling thread ({@link SceneUpdateWorkers#heaps()}) */
	public void recalculateTransformation(final Scene scene, final float blendTimeRatio,
			final SceneUpdateWorkers.Heaps heaps) {
		final Vector3 cameraRayHeap = heaps.cameraRay;
		final Vector3 billboardAxisHeap = heaps.billboardAxis;
		final Quaternion rotationHeap = heaps.rotation;
		final Quaternion rotationHeap2 = heaps.rotation2;
		final Vector3 scalingHeap = heaps.scaling;
		final Quaternion inverseRotationHeap = heaps.inverseRotation;
		final Vector3 inverseScaleHeap = heaps.inverseScale;
		final Matrix4 localMatrixHeap = heaps.localMatrix;
		final Vector3 blendHeap = heaps.blend;
		final Vector3 blendScaleHeap = heaps.blendScale;
		final Quaternion worldRotationHeap = heaps.worldRotation;
		final float[] parentMatrices;
		final int parentMatrixBase;
		final float[] parentExtras;
		final int parentExtraBase;
		if (this.parent instanceof SkeletalNode) {
			final SkeletalNode skeletalParent = (SkeletalNode) this.parent;
			parentMatrices = skeletalParent.matrices;
			parentMatrixBase = skeletalParent.matrixBase;
			parentExtras = skeletalParent.extras;
			parentExtraBase = skeletalParent.extraBase;
		}
		else {
			this.parent.getWorld(heaps.parentWorld);
			parentMatrices = heaps.parentWorld;
			parentMatrixBase = WORLD_MATRIX;
			parentExtras = heaps.parentWorld;
			parentExtraBase = WORLD_ROTATION;
		}
		final float[] extras = this.extras;
		final int extraBase = this.extraBase;
		final float inverseBlendRatio = 1 - blendTimeRatio;
		final Quaternion computedRotation;
		Vector3 computedScaling;
		Vector3 computedLocation;

		if (this.dontInheritScaling) {
			computedScaling = scalingHeap;

			final Vector3 parentInverseScale = this.parent.getInverseWorldScale(inverseScaleHeap);
			computedScaling.x = parentInverseScale.x * this.localScale.x;
			computedScaling.y = parentInverseScale.y * this.localScale.y;
			computedScaling.z = parentInverseScale.z * this.localScale.z;

			extras[extraBase + EXTRA_SCALE] = this.localScale.x;
			extras[extraBase + EXTRA_SCALE + 1] = this.localScale.y;
			extras[extraBase + EXTRA_SCALE + 2] = this.localScale.z;
		}
		else {
			if (!Float.isNaN(blendTimeRatio) && (blendTimeRatio > 0)) {
				if (this.localBlendScale == null) {
					this.localBlendScale = new Vector3(1, 1, 1);
				}
				blendScaleHeap.set(this.localScale).scl(inverseBlendRatio)
						.add(blendHeap.set(this.localBlendScale).scl(blendTimeRatio));
				computedScaling = blendScaleHeap;
			}
			else {
				computedScaling = this.localScale;
			}

			extras[extraBase + EXTRA_SCALE] = parentExtras[parentExtraBase + EXTRA_SCALE] * this.localScale.x;
			extras[extraBase + EXTRA_SCALE + 1] = parentExtras[parentExtraBase + EXTRA_SCALE + 1] * this.localScale.y;
			extras[extraBase + EXTRA_SCALE + 2] = parentExtras[parentExtraBase + EXTRA_SCALE + 2] * this.localScale.z;
		}

		if (this.billboarded) {
			computedRotation = rotationHeap;

			this.parent.getInverseWorldRotation(computedRotation);
			if (scene != null) {
				// TODO null scene is stupid, and happens rarely
				computedRotation.mul(scene.camera.inverseRotation);
			}

			convertBasis(computedRotation);
			computedRotation.mul(this.localRotation);
		}
		else {
			computedRotation = rotationHeap.set(this.localRotation);
			if (!Float.isNaN(blendTimeRatio) && (blendTimeRatio > 0)) {
				if (this.localBlendRotation == null) {
					this.localBlendRotation = new Quaternion(0, 0, 0, 1);
				}
				computedRotation.slerp(this.localBlendRotation, blendTimeRatio);
			}

			if (this.billboardedX) {
				if (computedScaling == this.localScale) {
					computedScaling = scalingHeap.set(computedScaling);
				}
				// It took me many hours to deduce from playing around that this negative one
				// multiplier should be here. I suggest a lot of testing before you remove it.
				computedScaling.z *= -1;

				final Camera camera = scene.camera;
				cameraRayHeap.set(camera.billboardedVectors[6]);

				rotationHeap2.set(computedRotation);
				// Inverse that local rotation
				rotationHeap2.x = -rotationHeap2.x;
				rotationHeap2.y = -rotationHeap2.y;
				rotationHeap2.z = -rotationHeap2.z;

				rotationHeap2.mul(this.parent.getInverseWorldRotation(inverseRotationHeap));

				transform(heaps, rotationHeap2, cameraRayHeap);

				billboardAxisHeap.set(1, 0, 0);
				final float angle = (float) Math.atan2(cameraRayHeap.z, cameraRayHeap.y);
				rotationHeap2.setFromAxisRad(billboardAxisHeap, angle);

				computedRotation.mul(rotationHeap2);
			}
			else if (this.billboardedY) {
				final Camera camera = scene.camera;
				cameraRayHeap.set(camera.billboardedVectors[6]);

				rotationHeap2.set(computedRotation);
				// Inverse that local rotation
				rotationHeap2.x = -rotationHeap2.x;
				rotationHeap2.y = -rotationHeap2.y;
				rotationHeap2.z = -rotationHeap2.z;

				rotationHeap2.mul(this.parent.getInverseWorldRotation(inverseRotationHeap));

				transform(heaps, rotationHeap2, cameraRayHeap);

				billboardAxisHeap.set(0, 1, 0);
				final float angle = (float) Math.atan2(-cameraRayHeap.z, cameraRayHeap.x);
				rotationHeap2.setFromAxisRad(billboardAxisHeap, angle);

				computedRotation.mul(rotationHeap2);
			}
			else if (this.billboardedZ) {
				final Camera camera = scene.camera;
				cameraRayHeap.set(camera.billboardedVectors[6]);

				rotationHeap2.set(computedRotation);
				// Inverse that local rotation
				rotationHeap2.x = -rotationHeap2.x;
				rotationHeap2.y = -rotationHeap2.y;
				rotationHeap2.z = -rotationHeap2.z;

				rotationHeap2.mul(this.parent.getInverseWorldRotation(inverseRotationHeap));

				transform(heaps, rotationHeap2, cameraRayHeap);

				billboardAxisHeap.set(0, 0, 1);
				final float angle = (float) Math.atan2(cameraRayHeap.y, cameraRayHeap.x);
				rotationHeap2.setFromAxisRad(billboardAxisHeap, angle);

				computedRotation.mul(rotationHeap2);
			}
			else if (this.dontInheritRotation) {
				computedRotation.mulLeft(this.parent.getInverseWorldRotation(inverseRotationHeap));
			}
		}

		computedLocation = this.localLocation;
		RenderMathUtils.fromRotationTranslationScaleOrigin(computedRotation, computedLocation, computedScaling,
				localMatrixHeap, this.pivot);

		RenderMathUtils.mulMatrices(parentMatrices, parentMatrixBase, localMatrixHeap.val, 0, this.matrices,
				this.matrixBase);

		final Quaternion worldRotation = worldRotationHeap.set(parentExtras[parentExtraBase + EXTRA_ROTATION],
				parentExtras[parentExtraBase + EXTRA_ROTATION + 1], parentExtras[parentExtraBase + EXTRA_ROTATION + 2],
				parentExtras[parentExtraBase + EXTRA_ROTATION + 3]).mul(computedRotation);
		extras[extraBase + EXTRA_ROTATION] = worldRotation.x;
		extras[extraBase + EXTRA_ROTATION + 1] = worldRotation.y;
		extras[extraBase + EXTRA_ROTATION + 2] = worldRotation.z;
		extras[extraBase + EXTRA_ROTATION + 3] = worldRotation.w;

		this.placed = true;
	}

	/** What {@link Quaternion#transform(Vector3)} does, with the thread's own temporaries. */
	private static void transform(final SceneUpdateWorkers.Heaps heaps, final Quaternion rotation, final Vector3 v) {
		final Quaternion conjugate = heaps.transformTmp2.set(rotation);
		conjugate.conjugate();
		conjugate.mulLeft(heaps.transformTmp1.set(v.x, v.y, v.z, 0)).mulLeft(rotation);
		v.x = conjugate.x;
		v.y = conjugate.y;
		v.z = conjugate.z;
	}

	public void beginBlending() {
		// update() creates each of the two on its own when a blend reaches a node first, so either may exist alone.
		if (this.localBlendRotation == null) {
			this.localBlendRotation = new Quaternion(0, 0, 0, 1);
		}
		if (this.localBlendScale == null) {
			this.localBlendScale = new Vector3(1, 1, 1);
		}
		if (this.preOverrideLocalRotation != null) {
			this.localBlendRotation.set(this.preOverrideLocalRotation);
			this.preOverrideLocalRotation = null;
		}
		else {
			this.localBlendRotation.set(this.localRotation);
		}
		this.localBlendScale.set(this.localScale);
	}

	public void updateChildren(final float dt, final Scene scene) {
		if (this.children == null) {
			return;
		}
		for (int i = 0, l = this.children.size(); i < l; i++) {
			this.children.get(i).update(dt, scene);
		}
	}

	/** Lets this node read the default pose all share, or gives it one of its own to be written to. */
	public void shareDefaultPose(final boolean translation, final boolean rotation, final boolean scaling) {
		if (translation) {
			this.localLocation = NO_TRANSLATION;
		}
		else if (this.localLocation == NO_TRANSLATION) {
			this.localLocation = new Vector3(NO_TRANSLATION);
		}
		if (rotation) {
			this.localRotation = NO_ROTATION;
		}
		else if (this.localRotation == NO_ROTATION) {
			this.localRotation = new Quaternion(NO_ROTATION);
		}
		if (scaling) {
			this.localScale = NO_SCALING;
		}
		else if (this.localScale == NO_SCALING) {
			this.localScale = new Vector3(NO_SCALING);
		}
	}

	/** Makes this node hold the default pose of its own where it only shared it (see the constants above). */
	public void ownLocalPose() {
		shareDefaultPose(false, false, false);
	}

	public void setOverrideWorldRotation(final Quaternion overrideLocalRotation) {
		ownLocalPose();
		this.overrideWorldRotation = overrideLocalRotation;
		this.letGo = overrideLocalRotation == null;
		this.preOverrideLocalRotation = new Quaternion();
		this.preOverrideLocalRotation.set(this.localRotation);
	}

	protected abstract void convertBasis(Quaternion computedRotation);
}
