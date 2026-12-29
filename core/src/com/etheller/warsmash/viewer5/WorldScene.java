package com.etheller.warsmash.viewer5;

import java.util.ArrayList;
import java.util.List;

/**
 * A scene.
 *
 * Every scene has its own list of model instances, and its own camera and
 * viewport.
 *
 * In addition, in Ghostwolf's original code every scene may have its own
 * AudioContext if enableAudio() is called. If audo is enabled, the
 * AudioContext's listener's location will be updated automatically. Note that
 * due to browser policies, this may be done only after user interaction with
 * the web page.
 *
 * In "Warsmash", we are starting from an attempt to replicate Ghostwolf, but
 * audio is always on in LibGDX generally. So we will probably simplify or skip
 * over those behaviors other than a boolean on/off toggle for audio.
 */
public class WorldScene extends Scene {

	/**
	 * Cell edge in world units: 16 map tiles. The camera sees a few thousand units, so a few cells are visible at
	 * once, while a building or a spell effect of several hundred units still lies in one to four cells.
	 */
	public static final int GRID_CELL_SIZE = 16 * 128;

	public Grid grid;
	/** Where the viewer has vision; null shows every instance. */
	public FogFilter fogFilter;
	private final InstanceProcessor instanceProcessor = new InstanceProcessor();
	private final List<ModelInstance> cellInstances = new ArrayList<>();
	/** Instances whose sequence stops at its end; they keep their clock while out of view. */
	private final List<ModelInstance> clockInstances = new ArrayList<>();
	/** So many frames an instance was not in view before it may lose its nodes. */
	static final int FRAMES_OUT_OF_VIEW = 60;
	/** So many nodes (about 4 MB) stay made in all, so that looking to and fro makes none anew. */
	static final int KEPT_NODES = 20000;
	/** Of the instances with nodes so many are looked at in a frame, and so many lose them, which takes some time. */
	private static final int LOOKED_AT_IN_A_FRAME = 32;
	private static final int LET_GO_IN_A_FRAME = 8;
	private final List<ModelInstance> nodeInstances = new ArrayList<>();
	private int nodesMade;
	private int nextNodeInstance;
	/** Seconds the scene has been updated for; the clocks of lazy instances are caught up to it when they are seen. */
	private double sceneTime;

	public WorldScene(final ModelViewer viewer, final SceneLightManager lightManager) {
		super(viewer, lightManager);
		this.grid = new Grid(-100000, -100000, 200000, 200000, 200000, 200000);
	}

	/**
	 * Replaces the grid by one covering the given area, keeping every instance already in the scene and the order
	 * it had in its cells.
	 */
	public void setGridBounds(final float x, final float y, final int width, final int depth) {
		final List<ModelInstance> existing = new ArrayList<>();
		for (final GridCell cell : this.grid.cells) {
			if (cell.unmade != null) {
				makeInstances(cell);
			}
		}
		for (final GridCell cell : this.grid.cells) {
			for (int i = 0, n = cell.instances.size(); i < n; i++) {
				final ModelInstance instance = cell.instances.get(i);
				if (instance.left != -1) {
					instance.left = -1;
					existing.add(instance);
				}
			}
		}
		this.grid = new Grid(x, y, width, depth, GRID_CELL_SIZE, GRID_CELL_SIZE);
		for (int i = 0, n = existing.size(); i < n; i++) {
			existing.get(i).updateSceneGridLocationInfo();
		}
	}

	/** To get its instance when one of the cells the instance would be in first comes into view. */
	public void addUnmade(final UnmadeInstance unmade, final Bounds bounds, final float x, final float y,
			final float scaleX, final float scaleY) {
		this.grid.add(unmade, bounds, x, y, scaleX, scaleY);
	}

	private static void makeInstances(final GridCell cell) {
		final List<UnmadeInstance> unmade = cell.unmade;
		cell.unmade = null;
		for (int i = 0, n = unmade.size(); i < n; i++) {
			unmade.get(i).makeInstance();
		}
	}

	@Override
	public void instanceMoved(final ModelInstance instance, final float x, final float y) {
		this.grid.moved(instance, x, y);
	}

	@Override
	protected void instanceAdded(final ModelInstance instance) {
		instance.clockTime = this.sceneTime;
		trackClock(instance);
		trackNodes(instance);
	}

	/** To be called when an instance has made its nodes. */
	public void trackNodes(final ModelInstance instance) {
		if ((instance.nodesPlace == -1) && (instance.nodesHeld() > 0)) {
			instance.nodesPlace = this.nodeInstances.size();
			this.nodeInstances.add(instance);
			this.nodesMade += instance.nodesHeld();
		}
	}

	private void untrackNodes(final ModelInstance instance, final int nodes) {
		if (instance.nodesPlace != -1) {
			this.nodesMade -= nodes;
			final ModelInstance last = this.nodeInstances.remove(this.nodeInstances.size() - 1);
			if (last != instance) {
				this.nodeInstances.set(instance.nodesPlace, last);
				last.nodesPlace = instance.nodesPlace;
			}
			instance.nodesPlace = -1;
		}
	}

	/** Without it every place somebody looked at once would hold the nodes of all that stands there for good. */
	private void letGoOfNodesOutOfView(final int frame) {
		int letGo = 0;
		for (int i = 0; (i < LOOKED_AT_IN_A_FRAME) && (this.nodesMade > KEPT_NODES)
				&& (letGo < LET_GO_IN_A_FRAME); i++) {
			if (this.nextNodeInstance >= this.nodeInstances.size()) {
				this.nextNodeInstance = 0;
			}
			final ModelInstance instance = this.nodeInstances.get(this.nextNodeInstance);
			if ((frame - instance.updateFrame) >= FRAMES_OUT_OF_VIEW) {
				final int nodes = instance.nodesHeld();
				if (instance.letGoOfNodes()) {
					untrackNodes(instance, nodes);
					letGo++;
					continue;
				}
			}
			this.nextNodeInstance++;
		}
	}

	@Override
	protected void innerRemove(final ModelInstance instance) {
		this.grid.remove(instance);
		untrackNodes(instance, instance.nodesHeld());
		if (instance.clockTracked) {
			// Without it the list keeps the instance until the next scene update, which a game that does not draw
			// never runs.
			instance.clockTracked = false;
			final int index = this.clockInstances.lastIndexOf(instance);
			if (index >= 0) {
				final int last = this.clockInstances.size() - 1;
				this.clockInstances.set(index, this.clockInstances.get(last));
				this.clockInstances.remove(last);
			}
		}
	}

	@Override
	public void clear() {
		// First remove references to this scene stored in the instances.
		for (final GridCell cell : this.grid.cells) {
			for (final ModelInstance instance : cell.instances) {
				instance.scene = null;
			}
		}

		for (final ModelInstance instance : this.nodeInstances) {
			instance.nodesPlace = -1;
		}
		this.nodeInstances.clear();
		this.nodesMade = 0;

		// Then remove references to the instances.
		this.grid.clear();
	}

	@Override
	protected void innerUpdate(final float dt, final int frame) {
		this.visibleCells = 0;
		this.visibleInstances = 0;
		this.sceneTime += dt;

		// Update and collect all of the visible instances.
		instanceProcessor.reset(dt, frame);
		for (final GridCell cell : this.grid.cells) {
			if (cell.isVisible(this.camera)) {
				this.visibleCells += 1;
				if (cell.unmade != null) {
					makeInstances(cell);
				}

				// An update can move an instance to another cell, so the cell's list is copied first.
				this.cellInstances.clear();
				for (int i = 0, n = cell.instances.size(); i < n; i++) {
					this.cellInstances.add(cell.instances.get(i));
				}
				for (int i = 0, n = this.cellInstances.size(); i < n; i++) {
					instanceProcessor.call(this.cellInstances.get(i));
				}
			}
		}
		advanceClocksOutOfView(dt, frame);
		letGoOfNodesOutOfView(frame);
	}

	/** Keeps the clock of an instance running while it is out of view, until its sequence ends. */
	public void trackClock(final ModelInstance instance) {
		if (!instance.clockTracked && !instance.lazyClock && instance.endsSequence()) {
			instance.clockTracked = true;
			this.clockInstances.add(instance);
		}
	}

	/** @see ModelInstance#settleClock */
	public void settleClock(final ModelInstance instance, final boolean advance) {
		final double gap = this.sceneTime - instance.clockTime;
		instance.clockTime = this.sceneTime;
		if (advance && (gap > 0) && instance.rendered && !instance.paused) {
			instance.catchUpClock((float) gap);
		}
	}

	private void advanceClocksOutOfView(final float dt, final int frame) {
		for (int i = this.clockInstances.size() - 1; i >= 0; i--) {
			final ModelInstance instance = this.clockInstances.get(i);
			if ((instance.scene != this) || !instance.endsSequence()) {
				instance.clockTracked = false;
				final int last = this.clockInstances.size() - 1;
				this.clockInstances.set(i, this.clockInstances.get(last));
				this.clockInstances.remove(last);
			}
			else if ((instance.updateFrame < frame) && instance.rendered && !instance.paused) {
				instance.advanceClock(dt);
			}
		}
	}

	/**
	 * Models attached to a hidden one (a unit out of sight) are hidden with it, and effects of the world only show
	 * where the viewer has vision.
	 */
	private boolean isHiddenFromViewer(final ModelInstance instance) {
		if (instance.parent != null) {
			GenericNode root = instance.parent;
			while (root.parent != null) {
				root = root.parent;
			}
			// A carrier that was never worked out has its nodes in the middle of the map: a unit that was not in view
			// yet, with art on its points, would show that art there. One that moved while out of view has them where
			// it was last seen.
			if (!(root instanceof ModelInstance)) {
				return false;
			}
			final ModelInstance carrier = (ModelInstance) root;
			return !carrier.rendered || (carrier.updateFrame == 0)
					|| ((carrier.updateFrame < carrier.model.viewer.frame) && ((carrier.worldLocation.x != carrier.localLocation.x)
							|| (carrier.worldLocation.y != carrier.localLocation.y)));
		}
		if (this.fogFilter == null) {
			return false;
		}
		return (instance.hiddenInFog && !this.fogFilter.isVisible(instance.worldLocation.x, instance.worldLocation.y))
				|| (instance.hiddenInMask && !this.fogFilter.isExplored(instance.worldLocation.x, instance.worldLocation.y));
	}

	/** Whether the instance hangs on a node its model does not show at the moment. */
	private static boolean isOnHiddenNode(final ModelInstance instance) {
		for (GenericNode node = instance.parent; node != null; node = node.parent) {
			if (!node.visible) {
				return true;
			}
		}
		return false;
	}

	public interface FogFilter {
		boolean isVisible(float x, float y);

		/** Whether the point is out of the black mask: in sight or in fog. */
		default boolean isExplored(final float x, final float y) {
			return true;
		}
	}

	private final class InstanceProcessor implements ModelInstanceCallback {
		private float dt;
		private int frame;

		public InstanceProcessor reset(final float dt, final int frame) {
			this.dt = dt;
			this.frame = frame;
			return this;
		}

		@Override
		public void call(final ModelInstance instance) {
//			final ModelInstance instance = cell.instances.get(i);
			if ((instance.parent != null) && (instance.cullFrame < frame)) {
				// The carrier goes first, or this one would be drawn where the carrier was a frame ago.
				final ModelInstance carrier = instance.getCarrier();
				if ((carrier != null) && (carrier.cullFrame < frame)) {
					call(carrier);
				}
			}
			if (instance.isWaiting()) {
				// a child (an effect on a unit's attachment point) whose model is not built yet, or not loaded for it
				if (!instance.lazyLoad || !instance.rendered || !instance.isVisible(camera)) {
					return;
				}
				// made empty to cost nothing while out of view; it is loaded where the camera first sees it
				instance.loadNow();
			}
			if (instance.rendered && (instance.cullFrame < frame) && instance.isVisible(camera)) {
				instance.cullFrame = frame;

				if (instance.updateFrame < frame) {
					if (instance.lazyClock) {
						// This frame's time is added by the update itself.
						final double gap = (sceneTime - dt) - instance.clockTime;
						instance.clockTime = sceneTime;
						if (gap > 0) {
							instance.catchUpClock((float) gap);
						}
					}
					instance.update(dt, WorldScene.this);
					if (!instance.rendered) {
						// it became hidden while it updated
						return;
					}
				}
				// Still updated, so that an effect hidden in the fog plays out and ends as it would in sight.
				if (isHiddenFromViewer(instance) || isOnHiddenNode(instance)) {
					instance.unseen = true;
					return;
				}
				instance.seen();

				if (instance.isBatched()) {
					if (currentBatchedInstance < batchedInstances.size()) {
						batchedInstances.set(currentBatchedInstance++, instance);
					}
					else {
						batchedInstances.add(instance);
						currentBatchedInstance++;
					}
				}
				else {
					if (currentInstance < instances.size()) {
						instances.set(currentInstance++, instance);
					}
					else {
						instances.add(instance);
						currentInstance++;
					}
				}

				visibleInstances += 1;
				for (int i = 0, l = instance.childrenInstances.size(); i < l; i++) {
					final ModelInstance child = instance.childrenInstances.get(i);
					if (!child.isTakenOff()) {
						call(child);
					}
				}
			}
		}
	}
}
