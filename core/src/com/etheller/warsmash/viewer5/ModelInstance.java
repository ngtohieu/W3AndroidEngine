package com.etheller.warsmash.viewer5;

import com.etheller.warsmash.viewer5.gl.BoneAtlas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.Vector4;
import com.etheller.warsmash.viewer5.handlers.mdx.EmitterStaging;

public abstract class ModelInstance extends Node {

	public int left;
	public int right;
	public int bottom;
	public int top;
	public int plane;
	public float depth;
	public int updateFrame;
	/** Whether the instance moved after its nodes were last worked out, e.g. with a unit updated later in the frame. */
	private boolean movedSinceUpdate;
	public int cullFrame;
	/** The place among the instances of a scene that hold nodes, or -1, see {@link #nodesHeld()}. */
	int nodesPlace = -1;
	public Model<?> model;
	public TextureMapper textureMapper;
	public boolean paused;
	public boolean rendered;
	/** Whether the scene already advances this instance's sequence clock while it is out of view. */
	public boolean clockTracked;
	/**
	 * Whether the scene leaves this instance's sequence clock alone while it is out of view and catches it up when it
	 * is next seen (see {@link #catchUpClock}), so thousands of standing doodads cost nothing off screen.
	 */
	public boolean lazyClock;
	/** Scene time up to which the clock of a lazy instance has been advanced. */
	public double clockTime;
	/**
	 * An effect (spell art, missile, special effect) that the viewer only sees where it has vision; the scene asks its
	 * fog filter before drawing it.
	 */
	public boolean hiddenInFog;
	/** An effect that is also not drawn on ground the viewer has never explored (the black mask). */
	public boolean hiddenInMask;
	/** Whether the scene did not draw it when it was last updated, although it was in view: the fog or its carrier hid it. */
	boolean unseen;
	/** Whether the colors and texture animations are not those of the current frame, because nobody saw them. */
	private boolean lookOutdated;

	public Scene scene;

	public List<ModelInstance> childrenInstances;

	public ModelInstance(final Model model) {
		this.scene = null;
		this.left = -1;
		this.right = -1;
		this.bottom = -1;
		this.top = -1;
		this.plane = -1;
		this.depth = 0;
		this.updateFrame = 0;
		this.cullFrame = 0;
		this.model = model;
		this.textureMapper = model.viewer.baseTextureMapper(this);
		this.paused = false;
		this.rendered = true;
		// most instances never get a child: the list is made with the first
		this.childrenInstances = Collections.emptyList();
	}

	public void setTexture(final int index, final Texture texture) {
		this.textureMapper = this.model.viewer.changeTextureMapper(this, index, texture);
	}

	public void show() {
		// Time spent hidden does not count: a hidden instance never advanced.
		settleClock(false);
		this.rendered = true;
	}

	public void hide() {
		settleClock(true);
		this.rendered = false;
	}

	/**
	 * Brings the clock of a lazy instance up to the scene's time (or, without advancing, marks it as being there), for
	 * whoever is about to change what the clock runs on.
	 */
	public void settleClock(final boolean advance) {
		if (this.lazyClock && (this.scene instanceof WorldScene)) {
			((WorldScene) this.scene).settleClock(this, advance);
		}
	}

	public boolean shown() {
		return this.rendered;
	}

	public boolean hidden() {
		return !this.rendered;
	}

	public boolean detach() {
		if (this.scene != null) {
			return this.scene.removeInstance(this);
		}

		return false;
	}

	public abstract void updateAnimations(float dt);

	/** Whether what is only drawn, and nothing goes on from, may be left out of the update; it is then made up for. */
	protected final boolean leavesOutLook() {
		this.lookOutdated |= this.unseen;
		return this.unseen;
	}

	/** Whether the colors and texture animations have to be read anew, which they then are. */
	protected final boolean takeLookOutdated() {
		final boolean outdated = this.lookOutdated;
		this.lookOutdated = false;
		return outdated;
	}

	final void seen() {
		this.unseen = false;
		if (this.lookOutdated) {
			updateOutdatedLook();
		}
	}

	/** Reads the colors and texture animations of the current frame. */
	protected void updateOutdatedLook() {
	}

	/**
	 * Advances only the animation clock (frame, sequence end, loops) of an instance that is out of view, without
	 * computing nodes or batches, so what the viewer sees on return is where the animation would be.
	 */
	public void advanceClock(final float dt) {
	}

	/**
	 * Advances the clock by time the instance spent out of view, letting whoever picks the next sequence at an end do so
	 * for each one that would have ended meanwhile.
	 */
	public void catchUpClock(final float seconds) {
	}

	/** Whether the current sequence still has to reach its end, so something may be waiting for that end. */
	public boolean endsSequence() {
		return false;
	}

	public abstract void clearEmittedObjects();

	@Override
	protected final void updateObject(final float dt, final Scene scene) {
		if (this.updateFrame < this.model.viewer.frame) {
			// An instance parented to a node of another instance is updated with that node's children, whether
			// or not its own model has been built and the instance loaded; scenes only hold loaded ones.
			if (this.rendered && !this.paused && this.model.ok && !this.waiting && !isTakenOff()) {
				if (this.movedSinceUpdate) {
					this.movedSinceUpdate = false;
					this.wasDirty = true;
				}
				this.updateAnimations(dt);
			}
		}

		this.updateLights(scene);

		this.updateFrame = this.model.viewer.frame;
	}

	/** Whether it still hangs on a carrier that left the world without it, and is in no scene itself. */
	final boolean isTakenOff() {
		return (this.parent != null) && (this.scene == null) && !this.waiting;
	}

	protected abstract void updateLights(Scene scene2);

	public boolean setScene(final Scene scene) {
		return scene.addInstance(this);
	}

	@Override
	public Node move(final float[] offset) {
		final Node result = super.move(offset);
		updateSceneGridLocationInfo();
		return result;
	}

	@Override
	public Node moveTo(final float[] offset) {
		// a unit that stands still is put where it is every frame
		final Vector3 location = this.localLocation;
		if (!this.dirty && (offset[0] == location.x) && (offset[1] == location.y) && (offset[2] == location.z)) {
			return this;
		}
		final Node result = super.moveTo(offset);
		updateSceneGridLocationInfo();
		return result;
	}

	@Override
	public Node setLocalRotation(final Quaternion rotation) {
		final Quaternion set = this.localRotation;
		if (!this.dirty && (rotation.x == set.x) && (rotation.y == set.y) && (rotation.z == set.z)
				&& (rotation.w == set.w)) {
			return this;
		}
		return super.setLocalRotation(rotation);
	}

	@Override
	public Node setLocation(final float x, final float y, final float z) {
		final Node result = super.setLocation(x, y, z);
		updateSceneGridLocationInfo();
		return result;
	}

	@Override
	public Node setLocation(final float[] location) {
		final Node result = super.setLocation(location);
		updateSceneGridLocationInfo();
		return result;
	}

	@Override
	public Node setLocation(final Vector3 location) {
		final Node result = super.setLocation(location);
		updateSceneGridLocationInfo();
		return result;
	}

	void updateSceneGridLocationInfo() {
		if (this.scene != null) {
			// can't just use world location if it moves
			float x, y;
			if (this.dirty) {
				// TODO this is an incorrect, predicted location for dirty case
				if ((this.parent != null) && !this.dontInheritTranslation) {
					x = this.parent.localLocation.x + this.localLocation.x;
					y = this.parent.localLocation.y + this.localLocation.y;
				}
				else {
					x = this.localLocation.x;
					y = this.localLocation.y;
				}
			}
			else {
				x = this.worldLocation.x;
				y = this.worldLocation.y;
			}
			this.scene.instanceMoved(this, x, y);
		}
	}

	private static GenericNode getRoot(final GenericNode node) {
		if (node == null) {
			return null;
		}
		GenericNode root = node;
		while (root.parent != null) {
			root = root.parent;
		}
		return root;
	}

	/** The instance this one hangs on, over any instances between them; null when it stands on its own. */
	ModelInstance getCarrier() {
		final GenericNode root = getRoot(this.parent);
		return root instanceof ModelInstance ? (ModelInstance) root : null;
	}

	@Override
	public Node setParent(final GenericNode parent) {
		final GenericNode previousParentRoot = getRoot(this.parent);
		if (previousParentRoot instanceof ModelInstance) {
			((ModelInstance) previousParentRoot).childrenInstances.remove(this);
		}

		final Node returnValue = super.setParent(parent);

		final GenericNode newParentRoot = getRoot(parent);
		if (newParentRoot instanceof ModelInstance) {
			final ModelInstance root = (ModelInstance) newParentRoot;
			if (root.childrenInstances.isEmpty()) {
				root.childrenInstances = new ArrayList<>(2);
			}
			root.childrenInstances.add(this);
		}
		return returnValue;
	}

	@Override
	public void recalculateTransformation() {
		super.recalculateTransformation();
		if (this.wasDirty) {
			this.movedSinceUpdate = true;
		}

		if (this.scene != null) {
			this.scene.instanceMoved(this, this.worldLocation.x, this.worldLocation.y);
		}
	}

	public boolean isVisible(final Camera camera) {
		// can't just use world location if it moves
		float x, y, z;
		float sx, sy, sz;
		if (this.dirty) {
			// TODO this is an incorrect, predicted location for dirty case
			if ((this.parent != null) && !this.dontInheritTranslation) {
				x = this.parent.localLocation.x + this.localLocation.x;
				y = this.parent.localLocation.y + this.localLocation.y;
				z = this.parent.localLocation.z + this.localLocation.z;
				sx = this.parent.localScale.x * this.localScale.x;
				sy = this.parent.localScale.y * this.localScale.y;
				sz = this.parent.localScale.z * this.localScale.z;
			}
			else {
				x = this.localLocation.x;
				y = this.localLocation.y;
				z = this.localLocation.z;
				sx = this.localScale.x;
				sy = this.localScale.y;
				sz = this.localScale.z;
			}
		}
		else {
			x = this.worldLocation.x;
			y = this.worldLocation.y;
			z = this.worldLocation.z;
			sx = this.worldScale.x;
			sy = this.worldScale.y;
			sz = this.worldScale.z;
		}
		// Get the biggest scaling dimension.
		if (sy > sx) {
			sx = sy;
		}

		if (sz > sx) {
			sx = sz;
		}

		final Bounds bounds = this.model.bounds;
		final Vector4[] planes = camera.planes;

		this.plane = RenderMathUtils.testSphere(planes, x + bounds.x, y + bounds.y, z + bounds.z, bounds.r * sx,
				this.plane);

		if (this.plane == -1) {
			this.depth = RenderMathUtils.distanceToPlane3(planes[4], x, y, z);

			return true;
		}

		return false;
	}

	/**
	 * Whether the line of a ray passes farther from the instance's bounds sphere (the one the visibility test uses,
	 * grown by growth) than its radius, so that nothing the instance is drawn with can be hit by the ray.
	 */
	public boolean lineMissesBoundsSphere(final Ray ray, final float growth) {
		final Bounds bounds = this.model.bounds;
		if ((bounds == null) || this.dirty) {
			return false;
		}
		float sx = this.worldScale.x;
		sx = Math.max(sx, Math.max(this.worldScale.y, this.worldScale.z));
		return PickReach.lineMissesSphere(ray, this.worldLocation.x + bounds.x, this.worldLocation.y + bounds.y,
				this.worldLocation.z + bounds.z, bounds.r * sx * growth);
	}

	/** Whether particles this instance made are still alive. */
	public boolean hasParticlesAlive() {
		return false;
	}

	/** Stops this instance emitting and drawing anything but the particles it already made. */
	public void beginAfterlife() {
	}

	/** Whether marks this instance's events made on the ground, which are drawn with it, are still there. */
	public boolean hasGroundMarksAlive() {
		return false;
	}

	/** As {@link #beginAfterlife}, for the marks on the ground alone. */
	public void beginAfterlifeOfMarks() {
	}

	/** To be called when the instance left its scene for good: what it is made of may serve the next one of its model. */
	public void retire() {
	}

	/** How many nodes the instance has made for itself. */
	public int nodesHeld() {
		return 0;
	}

	/**
	 * Gives the nodes of an instance that stays in its scene back until it is in view again or one of them is asked for.
	 *
	 * @return false when something still hangs on them
	 */
	public boolean letGoOfNodes() {
		return false;
	}

	public boolean isBatched() {
		return false;
	}

	public abstract void renderOpaque(Matrix4 mvp);

	public abstract void renderTranslucent();

	/** Hands over what the emitters of the instance draw in {@link #renderTranslucent()}, which follows. */
	public void stageEmitters(final EmitterStaging staging) {
	}

	public void packBones(final BoneAtlas atlas) {
	}

	private boolean waiting;

	public abstract void load();

	/**
	 * Whether this instance was made while its model's file was still being read and is not loaded yet: it shows
	 * nothing, and what its owner asks for that depends on the model's contents is kept until
	 * {@link #modelLoaded()}.
	 */
	public boolean isWaiting() {
		return this.waiting;
	}

	void setWaiting(final boolean waiting) {
		this.waiting = waiting;
	}

	/** Whether this instance of a built model is loaded by the scene when it is first in view, see {@link Model#addLazyInstance()}. */
	boolean lazyLoad;

	/** Whether it is made and placed but not loaded yet. */
	public boolean isLazyLoad() {
		return this.lazyLoad;
	}

	void setLazyLoad() {
		this.waiting = true;
		this.lazyLoad = true;
	}

	/**
	 * Loads an instance made with {@link Model#addLazyInstance()} now; the scene does it when the instance is first in
	 * view, and whoever needs the nodes of one that was never seen does it first.
	 */
	public boolean loadNow() {
		if (this.lazyLoad && this.model.ok) {
			this.lazyLoad = false;
			this.waiting = false;
			load();
			modelLoaded();
			return true;
		}
		return false;
	}

	/** Loads this instance, made while its model's file was still being read, now that the model is built. */
	void loadWaiting() {
		if (this.lazyLoad) {
			// it loads when the scene first has it in view
			if (this.scene != null) {
				this.scene.instanceLoaded(this);
			}
			return;
		}
		this.waiting = false;
		load();
		if (this.scene != null) {
			this.scene.instanceLoaded(this);
		}
		modelLoaded();
	}

	/** After {@link #loadWaiting()}: what was set on the empty instance and depends on the model's contents. */
	protected void modelLoaded() {
	}

	protected abstract RenderBatch getBatch(TextureMapper textureMapper2);

	public abstract void setReplaceableTexture(int replaceableTextureId, String replaceableTextureFile);

	public abstract void setReplaceableTextureHD(int replaceableTextureId, String replaceableTextureFile);

	protected abstract void removeLights(Scene scene2);
}
