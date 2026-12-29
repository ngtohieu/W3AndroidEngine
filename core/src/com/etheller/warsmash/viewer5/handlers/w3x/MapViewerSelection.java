package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.collision.Ray;
import com.etheller.warsmash.viewer5.PickReach;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer.SelectionCircleSize;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain.Splat;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.DestructableFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.WorldObjectFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Selecting, highlighting and picking units, trees and trackables in the world.
 */
final class MapViewerSelection {
	private static final int BUILDING_RISING = UnitFrameState.BUILDING | UnitFrameState.RISING;

	private MapViewerSelection() {
	}

	/**
	 * What the frame being shown says about a unit, 0 for none: how the local player sees it (selection circle colour,
	 * water) and its state. Used only when the game is shown from frames; the live unit is read otherwise.
	 */
	private static int frameFlags(final War3MapViewer viewer, final RenderWidget widget) {
		final PresentationClock clock = viewer.getPresentation();
		final SimFrame frame = clock == null ? null : clock.frameBefore();
		if (frame == null) {
			return 0;
		}
		final int row = frame.units.indexOf(widget.getSimulationWidget().getHandleId(),
				widget.getSimulationWidget().getCreationSerial());
		return row < 0 ? 0 : frame.units.flags[row];
	}

	/** Whether the game is shown from frames and the one being shown does not have the unit yet. */
	private static boolean awaitsFrame(final War3MapViewer viewer, final RenderWidget widget) {
		final PresentationClock clock = viewer.getPresentation();
		if ((clock == null) || !(widget instanceof RenderUnit)) {
			return false;
		}
		final SimFrame frame = clock.frameBefore();
		return (frame == null) || (frame.units.indexOf(widget.getSimulationWidget().getHandleId(),
				widget.getSimulationWidget().getCreationSerial()) < 0);
	}

	/**
	 * A script can select a unit in the step that makes it, before any frame says how the local player sees it: its
	 * circle gets its colour once one does.
	 */
	static void recolorAwaitedCircles(final War3MapViewer viewer) {
		if (!viewer.selectionAwaitsFrame) {
			return;
		}
		for (final RenderWidget widget : viewer.selected) {
			if (awaitsFrame(viewer, widget)) {
				return;
			}
		}
		doSelectUnit(viewer, new ArrayList<>(viewer.selected));
	}

	/** The selection circle's colour key: n neutral, e enemy, f friend (shared control). */
	private static String allyKey(final War3MapViewer viewer, final RenderWidget widget) {
		if (!(widget instanceof RenderUnit)) {
			return "n:";
		}
		if (viewer.getPresentation() != null) {
			final int flags = frameFlags(viewer, widget);
			if ((flags & UnitFrameState.SELECT_ENEMY) != 0) {
				return "e:";
			}
			return (flags & UnitFrameState.SELECT_FRIEND) != 0 ? "f:" : "n:";
		}
		final CUnit simulationUnit = ((RenderUnit) widget).getSimulationUnit();
		final int selectedUnitPlayerIndex = simulationUnit.getFakePlayerIndex();
		final CPlayer localPlayer = viewer.simulation.getPlayer(viewer.localPlayerIndex);
		if (!localPlayer.hasAlliance(selectedUnitPlayerIndex, CAllianceType.PASSIVE)) {
			return "e:";
		}
		if (sharesControl(viewer, simulationUnit.getPlayerIndex()) || sharesControl(viewer, selectedUnitPlayerIndex)) {
			return "f:";
		}
		return "n:";
	}

	private static boolean aboveWater(final War3MapViewer viewer, final RenderWidget widget) {
		if (viewer.getPresentation() != null) {
			return (widget instanceof RenderUnit)
					&& ((frameFlags(viewer, widget) & UnitFrameState.ABOVE_WATER) != 0);
		}
		return widget.isShowSelectionCircleAboveWater();
	}

	/** The unit's owner shares control with the local player (1.29: the green circle, as for the player's own). */
	private static boolean sharesControl(final War3MapViewer viewer, final int ownerIndex) {
		return viewer.simulation.getPlayer(ownerIndex).hasAlliance(viewer.localPlayerIndex, CAllianceType.SHARED_CONTROL);
	}

	static void showTrackable(final War3MapViewer viewer, final CTrackable trackable) {
		viewer.trackables.add(trackable);
	}

	/**
	 * The trackable whose model is under the screen point, nearest to the camera, or null. Trackables are pointed at
	 * by their model's mesh, as the game does; a model without one is pointed at by its bounds.
	 */
	static CTrackable rayPickTrackable(final War3MapViewer viewer, final float x, final float y) {
		if (viewer.trackables.activeCount() == 0) {
			return null;
		}
		final float[] ray = War3MapViewer.rayHeap;
		War3MapViewer.mousePosHeap.set(x, y);
		viewer.worldScene.camera.screenToWorldRay(ray, War3MapViewer.mousePosHeap);
		War3MapViewer.gdxRayHeap.set(ray[0], ray[1], ray[2], ray[3] - ray[0], ray[4] - ray[1], ray[5] - ray[2]);
		War3MapViewer.gdxRayHeap.direction.nor();
		return viewer.trackables.pick(War3MapViewer.gdxRayHeap, War3MapViewer.intersectionHeap,
				viewer.worldScene.camera);
	}

	static void deselect(final War3MapViewer viewer) {
		for (final String key : viewer.selectedSplatModelKeys) {
			viewer.terrain.releaseSplatBatchModel(key);
		}
		for (final RenderWidget unit : viewer.selected) {
			unit.unassignSelectionCircle();
		}
		viewer.selectedSplatModelKeys.clear();
		viewer.selected.clear();
		viewer.selectionAwaitsFrame = false;
	}

	static void doUnselectUnit(final War3MapViewer viewer, final RenderWidget widget) {
		if (viewer.selected.remove(widget)) {
			widget.getSelectionCircle();
		}
	}

	static void doSelectUnit(final War3MapViewer viewer, final List<RenderWidget> units) {
		deselect(viewer);
		if (units.isEmpty()) {
			return;
		}

		final Map<String, Terrain.Splat> splats = new HashMap<String, Terrain.Splat>();
		for (final RenderWidget unit : units) {
			if ((unit.getSelectionScale() > 0) && viewer.scriptUiState.isSelectionCircleEnabled()) {
				String allyKey = "n:";
				final float selectionSize = unit.getSelectionScale();
				String path = null;
				for (int i = 0; i < viewer.selectionCircleSizes.size(); i++) {
					final SelectionCircleSize selectionCircleSize = viewer.selectionCircleSizes.get(i);
					if ((selectionSize < selectionCircleSize.size) || (i == (viewer.selectionCircleSizes.size() - 1))) {
						path = selectionCircleSize.texture;
						break;
					}
				}
				if (!path.toLowerCase(Locale.ROOT).endsWith(".blp")) {
					path += ".blp";
				}
				allyKey = allyKey(viewer, unit);
				final boolean aboveWater = aboveWater(viewer, unit);
				path = allyKey + path;
				if (aboveWater) {
					path = path + ":abovewater";
				}
				final SplatModel splatModel = viewer.terrain.getSplatModel("selection:" + path);
				if (splatModel != null) {
					final float x = unit.getX();
					final float y = unit.getY();
					final SplatMover splatInstance = splatModel.add(x - (selectionSize / 2), y - (selectionSize / 2),
							x + (selectionSize / 2), y + (selectionSize / 2), 5, viewer.terrain.centerOffset);
					unit.assignSelectionCircle(splatInstance);
					if (unit.getInstance().hidden()) {
						splatInstance.hide();
					}
				} else {
					if (!splats.containsKey(path)) {
						splats.put(path, new Splat());
					}
					final float x = unit.getX();
					final float y = unit.getY();
					Log.info("Selecting a unit at " + x + "," + y);
					if (aboveWater) {
						splats.get(path).aboveWater = true;
					}
					splats.get(path).locations.add(new float[] { x - (selectionSize / 2), y - (selectionSize / 2),
							x + (selectionSize / 2), y + (selectionSize / 2), 5 });
					splats.get(path).unitMapping.add(new Consumer<SplatModel.SplatMover>() {
						@Override
						public void accept(final SplatMover t) {
							unit.assignSelectionCircle(t);
							if (unit.getInstance().hidden()) {
								t.hide();
							}
						}
					});
				}
			}
			viewer.selected.add(unit);
			viewer.selectionAwaitsFrame |= awaitsFrame(viewer, unit);
		}
		for (final Map.Entry<String, Terrain.Splat> entry : splats.entrySet()) {
			final String path = entry.getKey();
			String filePath = path.substring(2);
			if (filePath.endsWith(":abovewater")) {
				filePath = filePath.substring(0, filePath.length() - 11);
			}
			final String allyKey = path.substring(0, 2);
			final Splat locations = entry.getValue();
			final SplatModel model = new SplatModel(Gdx.gl30, (Texture) viewer.load(filePath, PathSolver.DEFAULT, null),
					locations.locations, viewer.terrain.centerOffset, locations.unitMapping, true, false, true,
					locations.aboveWater);
			switch (allyKey) {
			case "e:":
				model.color[0] = viewer.selectionCircleColorEnemy.r;
				model.color[1] = viewer.selectionCircleColorEnemy.g;
				model.color[2] = viewer.selectionCircleColorEnemy.b;
				model.color[3] = viewer.selectionCircleColorEnemy.a;
				break;
			case "f:":
				model.color[0] = viewer.selectionCircleColorFriend.r;
				model.color[1] = viewer.selectionCircleColorFriend.g;
				model.color[2] = viewer.selectionCircleColorFriend.b;
				model.color[3] = viewer.selectionCircleColorFriend.a;
				break;
			default:
				model.color[0] = viewer.selectionCircleColorNeutral.r;
				model.color[1] = viewer.selectionCircleColorNeutral.g;
				model.color[2] = viewer.selectionCircleColorNeutral.b;
				model.color[3] = viewer.selectionCircleColorNeutral.a;
				break;
			}
			viewer.terrain.addSplatBatchModel("selection:" + path, model);
			viewer.selectedSplatModelKeys.add("selection:" + path);
		}
	}

	static void clearUnitMouseOverHighlight(final War3MapViewer viewer, final RenderWidget unit) {
		viewer.mouseHighlightWidgets.remove(unit);
		final SplatMover selectionPreviewHighlight = unit.getSelectionPreviewHighlight();
		if (selectionPreviewHighlight != null) {
			selectionPreviewHighlight.destroy(Gdx.gl30, viewer.terrain.centerOffset);
		}
		unit.unassignSelectionPreviewHighlight();
	}

	static void clearUnitMouseOverHighlight(final War3MapViewer viewer) {
		for (final String modelKey : viewer.mouseHighlightSplatModelKeys) {
			viewer.terrain.releaseSplatBatchModel(modelKey);
		}
		for (final RenderWidget widget : viewer.mouseHighlightWidgets) {
			widget.unassignSelectionPreviewHighlight();
		}
		viewer.mouseHighlightSplatModelKeys.clear();
		viewer.mouseHighlightWidgets.clear();
	}

	static void showUnitMouseOverHighlight(final War3MapViewer viewer, final RenderWidget unit) {
		final Map<String, Terrain.Splat> splats = new HashMap<String, Terrain.Splat>();
		if (unit.getSelectionScale() > 0) {
			String allyKey = "n:";
			final float selectionSize = unit.getSelectionScale();
			String path = null;
			for (int i = 0; i < viewer.selectionCircleSizes.size(); i++) {
				final SelectionCircleSize selectionCircleSize = viewer.selectionCircleSizes.get(i);
				if ((selectionSize < selectionCircleSize.size) || (i == (viewer.selectionCircleSizes.size() - 1))) {
					path = selectionCircleSize.texture;
					break;
				}
			}
			if (!path.toLowerCase(Locale.ROOT).endsWith(".blp")) {
				path += ".blp";
			}
			allyKey = allyKey(viewer, unit);
			final boolean aboveWater = aboveWater(viewer, unit);
			path = allyKey + path;
			if (aboveWater) {
				path = path + ":abovewater";
			}
			final SplatModel splatModel = viewer.terrain.getSplatModel("mouseover:" + path);
			if (splatModel != null) {
				final float x = unit.getX();
				final float y = unit.getY();
				final SplatMover splatInstance = splatModel.add(x - (selectionSize / 2), y - (selectionSize / 2),
						x + (selectionSize / 2), y + (selectionSize / 2), 4, viewer.terrain.centerOffset);
				unit.assignSelectionPreviewHighlight(splatInstance);
				if (unit.getInstance().hidden()) {
					splatInstance.hide();
				}
			} else {
				if (!splats.containsKey(path)) {
					splats.put(path, new Splat());
				}
				final float x = unit.getX();
				final float y = unit.getY();
				if (aboveWater) {
					splats.get(path).aboveWater = true;
				}
				splats.get(path).locations.add(new float[] { x - (selectionSize / 2), y - (selectionSize / 2),
						x + (selectionSize / 2), y + (selectionSize / 2), 4 });
				splats.get(path).unitMapping.add(new Consumer<SplatModel.SplatMover>() {
					@Override
					public void accept(final SplatMover t) {
						unit.assignSelectionPreviewHighlight(t);
						if (unit.getInstance().hidden()) {
							t.hide();
						}
					}
				});
			}
		}
		viewer.mouseHighlightWidgets.add(unit);
		for (final Map.Entry<String, Terrain.Splat> entry : splats.entrySet()) {
			final String path = entry.getKey();
			String filePath = path.substring(2);
			if (filePath.endsWith(":abovewater")) {
				filePath = filePath.substring(0, filePath.length() - 11);
			}
			final String allyKey = path.substring(0, 2);
			final Splat locations = entry.getValue();
			final SplatModel model = new SplatModel(Gdx.gl30, (Texture) viewer.load(filePath, PathSolver.DEFAULT, null),
					locations.locations, viewer.terrain.centerOffset, locations.unitMapping, true, false, true,
					locations.aboveWater);
			switch (allyKey) {
			case "e:":
				model.color[0] = viewer.selectionCircleColorEnemy.r;
				model.color[1] = viewer.selectionCircleColorEnemy.g;
				model.color[2] = viewer.selectionCircleColorEnemy.b;
				model.color[3] = viewer.selectionCircleColorEnemy.a * 0.5f;
				break;
			case "f:":
				model.color[0] = viewer.selectionCircleColorFriend.r;
				model.color[1] = viewer.selectionCircleColorFriend.g;
				model.color[2] = viewer.selectionCircleColorFriend.b;
				model.color[3] = viewer.selectionCircleColorFriend.a * 0.5f;
				break;
			default:
				model.color[0] = viewer.selectionCircleColorNeutral.r;
				model.color[1] = viewer.selectionCircleColorNeutral.g;
				model.color[2] = viewer.selectionCircleColorNeutral.b;
				model.color[3] = viewer.selectionCircleColorNeutral.a * 0.5f;
				break;
			}
			viewer.mouseHighlightSplatModelKeys.add("mouseover:" + path);
			viewer.terrain.addSplatBatchModel("mouseover:" + path, model);
		}
	}

	/**
	 * Puts the point of the ground (or of a walkable thing on it) under the screen point into out. Returns false when
	 * the ray meets neither, and out then keeps what it held before.
	 */
	static boolean getClickLocation(final War3MapViewer viewer, final Vector3 out, final int screenX, final int screenY,
			final boolean intersectWithWater, final boolean pushResultZAboveWater) {
		final float[] ray = War3MapViewer.rayHeap;
		War3MapViewer.mousePosHeap.set(screenX, screenY);
		viewer.worldScene.camera.screenToWorldRay(ray, War3MapViewer.mousePosHeap);
		War3MapViewer.gdxRayHeap.set(ray[0], ray[1], ray[2], ray[3] - ray[0], ray[4] - ray[1], ray[5] - ray[2]);
		War3MapViewer.gdxRayHeap.direction.nor();// needed for libgdx
		final boolean hitGround;
		if (intersectWithWater) {
			hitGround = viewer.terrain.softwareWaterAndGroundMesh.intersect(War3MapViewer.gdxRayHeap, out);
		} else {
			hitGround = viewer.terrain.softwareGroundMesh.intersect(War3MapViewer.gdxRayHeap, out);
		}
		War3MapViewer.rectangleHeap.set(Math.min(out.x, War3MapViewer.gdxRayHeap.origin.x), Math.min(out.y, War3MapViewer.gdxRayHeap.origin.y),
				Math.abs(out.x - War3MapViewer.gdxRayHeap.origin.x), Math.abs(out.y - War3MapViewer.gdxRayHeap.origin.y));
		viewer.walkableObjectsTree.intersect(War3MapViewer.rectangleHeap, viewer.walkablesIntersectionFinder.reset(War3MapViewer.gdxRayHeap));
		final boolean hitWalkable = viewer.walkablesIntersectionFinder.found;
		if (hitWalkable) {
			out.set(viewer.walkablesIntersectionFinder.intersection);
		} else {
			final float oldZ = out.z;
			out.z = Math.max(viewer.getWalkableRenderHeight(out.x, out.y), viewer.terrain.getGroundHeight(out.x, out.y));

			if (pushResultZAboveWater) {
				out.z = Math.max(out.z, oldZ);
				final short pathing = viewer.simulation.getPathingGrid().getPathing(out.x, out.y);
				if (PathingGrid.isPathingFlag(pathing, PathingType.SWIMMABLE)
						&& !PathingGrid.isPathingFlag(pathing, PathingType.WALKABLE)) {
					out.z = Math.max(out.z, viewer.terrain.getWaterHeight(out.x, out.y));
				}
			}
		}
		return hitGround || hitWalkable;
	}

	static boolean getClickLocationOnZPlane(final War3MapViewer viewer, final Vector3 out, final int screenX, final int screenY, final float worldZ) {
		final float[] ray = War3MapViewer.rayHeap;
		War3MapViewer.mousePosHeap.set(screenX, screenY);
		viewer.worldScene.camera.screenToWorldRay(ray, War3MapViewer.mousePosHeap);
		War3MapViewer.gdxRayHeap.set(ray[0], ray[1], ray[2], ray[3] - ray[0], ray[4] - ray[1], ray[5] - ray[2]);
		War3MapViewer.gdxRayHeap.direction.nor();// needed for libgdx
		War3MapViewer.planeHeap.set(0, 0, -1, worldZ);
		return Intersector.intersectRayPlane(War3MapViewer.gdxRayHeap, War3MapViewer.planeHeap, out);
	}

	static void showConfirmation(final War3MapViewer viewer, final Vector3 position, final float red, final float green, final float blue) {
		viewer.confirmationInstance.show();
		viewer.confirmationInstance.setSequence(0);
		viewer.confirmationInstance.setLocation(position);
		viewer.worldScene.instanceMoved(viewer.confirmationInstance, position.x, position.y);
		viewer.confirmationInstance.setVertexColor(red, green, blue, viewer.confirmationInstance.vertexColor[3]);
	}

	/** The width of the quad of the target ring model, which the ring's size is scaled from. */
	private static final float TARGET_FEEDBACK_MODEL_SIZE = 76.34f;

	static void showTargetFeedback(final War3MapViewer viewer, final RenderWidget widget) {
		final MdxComplexInstance ring = viewer.targetFeedbackInstance;
		if ((ring == null) || (widget == null) || (widget.getSelectionScale() <= 0)) {
			return;
		}
		Color color = viewer.selectionCircleColorNeutral;
		if (widget instanceof RenderUnit) {
			// how the local player sees the unit, from the frame on screen as the selection circle does
			final String relation = allyKey(viewer, widget);
			if ("e:".equals(relation)) {
				color = viewer.selectionCircleColorEnemy;
			}
			else if ("f:".equals(relation)) {
				color = viewer.selectionCircleColorFriend;
			}
		}
		final float x = widget.getX();
		final float y = widget.getY();
		final float z = Math.max(viewer.getWalkableRenderHeight(x, y), viewer.terrain.getGroundHeight(x, y));
		ring.show();
		ring.setSequence(0);
		ring.setLocation(x, y, z);
		ring.setUniformScale(widget.getSelectionScale() / TARGET_FEEDBACK_MODEL_SIZE);
		viewer.worldScene.instanceMoved(ring, x, y);
		ring.setVertexColor(color.r, color.g, color.b, ring.vertexColor[3]);
	}

	static RenderWidget rayPickUnit(final War3MapViewer viewer, final float x, final float y) {
		return rayPickUnit(viewer, x, y, CWidgetFilterFunction.ACCEPT_ALL);
	}

	/**
	 * A tap picks at the same point several times (hover, kind of target, order target, button up) and every pick walks
	 * all widgets; a pick that nothing changed since the last one answers from {@link PickCache}.
	 */
	static RenderWidget rayPickUnit(final War3MapViewer viewer, final float x, final float y, final CWidgetFilterFunction filter) {
		if (!PickCache.isCacheable(filter)) {
			return rayPickUnit(viewer, x, y, filter, viewer.widgets);
		}
		final float[] key = viewer.pickKey;
		fillPickKey(viewer, x, y, key);
		final int frame = viewer.pickFrame;
		final int listVersion = viewer.widgets.version();
		final int listSize = viewer.widgets.size();
		final int slot = viewer.pickCache.find(filter, key, frame, listVersion, listSize);
		if (slot >= 0) {
			return viewer.pickCache.result(slot);
		}
		final PickCandidates<RenderWidget> candidates = viewer.rayCandidates;
		if (!candidates.isFor(key, frame, listVersion, listSize, 0)) {
			setPickRay(viewer, x, y);
			for (final RenderWidget widget : viewer.widgets) {
				final MdxComplexInstance instance = widget.getInstance();
				if (instance.shown() && !rayMissesPickReach(War3MapViewer.gdxRayHeap, widget, instance)) {
					candidates.found.add(widget);
				}
			}
		}
		final RenderWidget found = rayPickUnit(viewer, x, y, filter, candidates.found);
		viewer.pickCache.put(filter, key, frame, listVersion, listSize, found);
		return found;
	}

	private static void fillPickKey(final War3MapViewer viewer, final float x, final float y, final float[] key) {
		War3MapViewer.mousePosHeap.set(x, y);
		viewer.worldScene.camera.screenToWorldRay(War3MapViewer.rayHeap, War3MapViewer.mousePosHeap);
		key[0] = x;
		key[1] = y;
		System.arraycopy(War3MapViewer.rayHeap, 0, key, 2, 6);
		System.arraycopy(viewer.worldScene.camera.viewProjectionMatrix.val, 0, key, 8, 16);
	}

	private static void setPickRay(final War3MapViewer viewer, final float x, final float y) {
		final float[] ray = War3MapViewer.rayHeap;
		War3MapViewer.mousePosHeap.set(x, y);
		viewer.worldScene.camera.screenToWorldRay(ray, War3MapViewer.mousePosHeap);
		War3MapViewer.gdxRayHeap.set(ray[0], ray[1], ray[2], ray[3] - ray[0], ray[4] - ray[1], ray[5] - ray[2]);
		War3MapViewer.gdxRayHeap.direction.nor();// needed for libgdx
	}

	/** @param widgets all of them, or those the ray can reach, in the same order */
	private static RenderWidget rayPickUnit(final War3MapViewer viewer, final float x, final float y,
			final CWidgetFilterFunction filter, final List<RenderWidget> widgets) {
		setPickRay(viewer, x, y);

		RenderWidget entity = null;
		RenderWidget tree = null;
		float treeDepth = Float.MAX_VALUE;
		War3MapViewer.intersectionHeap2.set(War3MapViewer.rayHeap[3], War3MapViewer.rayHeap[4],
				War3MapViewer.rayHeap[5]);
		final PresentationClock clock = viewer.getPresentation();
		final SimFrame frame = clock == null ? null : clock.frameBefore();
		for (final RenderWidget unit : widgets) {
			final MdxComplexInstance instance = unit.getInstance();
			if (!instance.shown() || rayMissesPickReach(War3MapViewer.gdxRayHeap, unit, instance)) {
				continue;
			}
			if (isPickedByVolume(unit, clock != null, frame)) {
				if (instance.shown() && instance.isVisible(viewer.worldScene.camera)
						&& filter.call(unit.getSimulationWidget())
						&& intersectRayWithTreePickVolume(War3MapViewer.gdxRayHeap, unit, War3MapViewer.intersectionHeap)
						&& (War3MapViewer.intersectionHeap.z > viewer.terrain.getGroundHeight(
								War3MapViewer.intersectionHeap.x, War3MapViewer.intersectionHeap.y))) {
					viewer.worldScene.camera.worldToCamera(War3MapViewer.intersectionHeap, War3MapViewer.intersectionHeap);
					if (War3MapViewer.intersectionHeap.z < treeDepth) {
						tree = unit;
						treeDepth = War3MapViewer.intersectionHeap.z;
					}
				}
				continue;
			}
			if (viewer.isPackageInterface()) {
				if (!instance.shown() || !instance.isVisible(viewer.worldScene.camera)
						|| !filter.call(unit.getSimulationWidget())) {
					continue;
				}
				if (unit.isIntersectedOnMeshAlways()) {
					// A building is picked on its drawn mesh. Its collision shapes are not a gate: those of the graphics
					// packages' models cover only parts of it, and where one is entered below the terrain (a building
					// partly sunk into the ground) the hit would be discarded though the mesh above it is clicked.
					if (instance.intersectRayBounds(War3MapViewer.gdxRayHeap, War3MapViewer.intersectionHeap)
							&& instance.intersectRayWithMeshSlow(War3MapViewer.gdxRayHeap, War3MapViewer.intersectionHeap)
							&& isAboveGround(viewer, War3MapViewer.intersectionHeap)) {
						viewer.worldScene.camera.worldToCamera(War3MapViewer.intersectionHeap, War3MapViewer.intersectionHeap);
						if ((entity == null) || (War3MapViewer.intersectionHeap.z < War3MapViewer.intersectionHeap2.z)) {
							entity = unit;
							War3MapViewer.intersectionHeap2.set(War3MapViewer.intersectionHeap);
						}
					}
					continue;
				}
				// A hit of the collision shapes that lies under the terrain does not rule out the pick volume.
				if ((instance.intersectRayWithCollisionSimple(War3MapViewer.gdxRayHeap, War3MapViewer.intersectionHeap)
						&& isAboveGround(viewer, War3MapViewer.intersectionHeap))
						|| (intersectRayWithUnitPickVolume(War3MapViewer.gdxRayHeap, unit, War3MapViewer.intersectionHeap)
								&& isAboveGround(viewer, War3MapViewer.intersectionHeap))) {
					viewer.worldScene.camera.worldToCamera(War3MapViewer.intersectionHeap, War3MapViewer.intersectionHeap);
					if ((entity == null) || (War3MapViewer.intersectionHeap.z < War3MapViewer.intersectionHeap2.z)) {
						entity = unit;
						War3MapViewer.intersectionHeap2.set(War3MapViewer.intersectionHeap);
					}
				}
			}
			else {
				if (instance.shown() && instance.isVisible(viewer.worldScene.camera)
						&& instance.intersectRayWithCollisionSimple(War3MapViewer.gdxRayHeap, War3MapViewer.intersectionHeap)) {
					if (filter.call(unit.getSimulationWidget())) {
						final float groundHeight = viewer.terrain.getGroundHeight(War3MapViewer.intersectionHeap.x, War3MapViewer.intersectionHeap.y);
						if (War3MapViewer.intersectionHeap.z > groundHeight) {
							if ((entity == null) && !unit.isIntersectedOnMeshAlways()) {
								entity = unit;
							} else {
								if (instance.intersectRayWithMeshSlow(War3MapViewer.gdxRayHeap, War3MapViewer.intersectionHeap)) {
									if (War3MapViewer.intersectionHeap.z > viewer.terrain.getGroundHeight(War3MapViewer.intersectionHeap.x,
											War3MapViewer.intersectionHeap.y)) {
										viewer.worldScene.camera.worldToCamera(War3MapViewer.intersectionHeap, War3MapViewer.intersectionHeap);
										if ((entity == null) || (War3MapViewer.intersectionHeap.z < War3MapViewer.intersectionHeap2.z)) {
											entity = unit;
											War3MapViewer.intersectionHeap2.set(War3MapViewer.intersectionHeap);
										}
									}
								}
							}
						}
					}
				}
			}
		}
		if (entity == null) {
			entity = tree;
		}
		if (entity == null) {
			entity = pickConstructionByFootprint(viewer, x, y, filter);
		}
		return entity;
	}

	/** How far past the model's bounds sphere a pick may still hit what the model is drawn with. */
	private static final float PICK_BOUNDS_GROWTH = 1.5f;
	/** The sphere around the unit and tree pick cylinders, in units of the selection circle. */
	private static final float PICK_VOLUME_SPHERE_HEIGHT = 1.05f;
	private static final float PICK_VOLUME_SPHERE_RADIUS = 1.25f;

	/**
	 * A cheap test that comes before every shape of a widget is tried: the ray's line passes outside the bounds sphere
	 * of its model and outside the sphere around its pick volumes, so no shape can be hit. Every way of picking a
	 * widget needs it to be shown, so a hidden one is passed over as well.
	 */
	static boolean rayMissesPickReach(final Ray ray, final RenderWidget widget, final MdxComplexInstance instance) {
		if (!instance.lineMissesBoundsSphere(ray, PICK_BOUNDS_GROWTH)) {
			return false;
		}
		final float size = widget.getSelectionScale();
		return (size <= 0) || PickReach.lineMissesSphere(ray, widget.getX(), widget.getY(),
				widget.getZ() + (size * PICK_VOLUME_SPHERE_HEIGHT), size * PICK_VOLUME_SPHERE_RADIUS);
	}

	private static boolean isAboveGround(final War3MapViewer viewer, final Vector3 point) {
		return point.z > viewer.terrain.getGroundHeight(point.x, point.y);
	}

	/** The tree pick volume is a cylinder as wide as a unit's, as tall as a tree is high in units of its selection circle. */
	private static final float TREE_PICK_HEIGHT_PER_SELECTION_SIZE = 2.1f;

	/**
	 * Standing trees are picked by a volume on their selection circle, not by their model, so that a click picks the
	 * same tree whichever graphics set draws it: the models of the graphics packages have bones that move the mesh
	 * away from where a picking pass reads it, and the Classic ones pick on their meshes.
	 */
	private static boolean isPickedByVolume(final RenderWidget widget, final boolean framed, final SimFrame frame) {
		if (!(widget instanceof RenderDestructable) || (widget.getSelectionScale() <= 0)) {
			return false;
		}
		final RenderDestructable renderTree = (RenderDestructable) widget;
		final CDestructable tree = renderTree.getSimulationDestructable();
		if (framed) {
			// the frame on screen says whether the tree stands and is one (the simulation may be steps ahead)
			final int row = frame == null ? -1 : treeRow(renderTree, tree, frame.trees);
			return (row >= 0) && ((frame.trees.flags(row) & WorldObjectFrameState.DEAD) == 0)
					&& ((frame.trees.flags(row) & WorldObjectFrameState.TREE) != 0);
		}
		return !tree.isDead() && tree.getDestType().getTargetedAs().contains(CTargetType.TREE);
	}

	/** The row of the tree in the frame: the row it had in the last frame, which holds while the trees stand, or a search. */
	private static int treeRow(final RenderDestructable renderTree, final CDestructable tree,
			final DestructableFrameState trees) {
		final int row = trees.indexOf(tree.getHandleId(), tree.getCreationSerial(), renderTree.treeRowHint);
		renderTree.treeRowHint = row;
		return row;
	}

	static boolean intersectRayWithTreePickVolume(final Ray ray, final RenderWidget widget, final Vector3 out) {
		final float size = widget.getSelectionScale();
		return intersectRayWithCylinder(ray, widget.getX(), widget.getY(), widget.getZ(),
				size * PICK_RADIUS_PER_SELECTION_SIZE, size * TREE_PICK_HEIGHT_PER_SELECTION_SIZE, out);
	}

	/**
	 * The ground a click on a unit covers, in units of its selection circle: the Classic models' collision spheres
	 * reach out to about this much of the circle size, and up to this much of it in height (measured over the Classic
	 * unit models). The graphics packages' models have only small boxes on single bones, which a click misses.
	 */
	private static final float PICK_RADIUS_PER_SELECTION_SIZE = 0.65f;
	private static final float PICK_HEIGHT_PER_SELECTION_SIZE = 1.4f;

	/**
	 * Intersects a ray with the volume a click on a unit picks, a cylinder on the unit sized by its selection circle,
	 * so the models of every graphics set are as easy to click as the Classic ones. Buildings are picked on their
	 * meshes and trees on their own models, so only units have it. The hit is the middle of the ray's way through it.
	 */
	static boolean intersectRayWithUnitPickVolume(final Ray ray, final RenderWidget widget, final Vector3 out) {
		if (!(widget instanceof RenderUnit) || widget.isIntersectedOnMeshAlways() || (widget.getSelectionScale() <= 0)) {
			return false;
		}
		final float radius = widget.getSelectionScale() * PICK_RADIUS_PER_SELECTION_SIZE;
		final float height = widget.getSelectionScale() * PICK_HEIGHT_PER_SELECTION_SIZE;
		return intersectRayWithCylinder(ray, widget.getX(), widget.getY(), widget.getZ(), radius, height, out);
	}

	/** Intersects a ray with an upright cylinder; out gets the middle of the ray's way through it. */
	static boolean intersectRayWithCylinder(final Ray ray, final float centerX, final float centerY,
			final float bottomZ, final float radius, final float height, final Vector3 out) {
		final float ox = ray.origin.x - centerX;
		final float oy = ray.origin.y - centerY;
		final float dx = ray.direction.x;
		final float dy = ray.direction.y;
		float tIn = 0;
		float tOut = Float.MAX_VALUE;
		final float a = (dx * dx) + (dy * dy);
		final float c = (ox * ox) + (oy * oy) - (radius * radius);
		if (a < 1e-9f) {
			if (c > 0) {
				return false;
			}
		}
		else {
			final float b = (ox * dx) + (oy * dy);
			final float discriminant = (b * b) - (a * c);
			if (discriminant < 0) {
				return false;
			}
			final float root = (float) Math.sqrt(discriminant);
			tIn = Math.max(tIn, (-b - root) / a);
			tOut = Math.min(tOut, (-b + root) / a);
		}
		final float oz = ray.origin.z - bottomZ;
		final float dz = ray.direction.z;
		if (Math.abs(dz) < 1e-9f) {
			if ((oz < 0) || (oz > height)) {
				return false;
			}
		}
		else {
			final float t0 = -oz / dz;
			final float t1 = (height - oz) / dz;
			tIn = Math.max(tIn, Math.min(t0, t1));
			tOut = Math.min(tOut, Math.max(t0, t1));
		}
		if (tIn > tOut) {
			return false;
		}
		out.set(ray.direction).scl((tIn + tOut) / 2).add(ray.origin);
		return true;
	}

	/**
	 * A building still rising out of the ground (Night Elf birth animation) has its collision shapes below the
	 * terrain, so the model ray test misses it; the original still selects it by clicking where it stands.
	 */
	static RenderWidget pickConstructionByFootprint(final War3MapViewer viewer, final float x, final float y,
			final CWidgetFilterFunction filter) {
		final PresentationClock clock = viewer.getPresentation();
		final SimFrame frame = clock == null ? null : clock.frameBefore();
		if ((clock != null) && (frame == null)) {
			return null;
		}
		if (!anyBuildingRising(viewer, frame)) {
			return null;
		}
		if (!getClickLocation(viewer, viewer.constructionPickHeap, (int) x, (int) y, false, false)) {
			// A point off the map has no ground to measure from; the point a pick used last would be taken instead.
			return null;
		}
		final float pickX = viewer.constructionPickHeap.x;
		final float pickY = viewer.constructionPickHeap.y;
		RenderWidget best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final RenderWidget widget : viewer.widgets.animated) {
			if (!(widget instanceof RenderUnit)) {
				continue;
			}
			final CUnit unit = ((RenderUnit) widget).getSimulationUnit();
			final float collisionSize;
			final float unitX;
			final float unitY;
			if (frame != null) {
				final int row = frame.units.indexOf(unit.getHandleId(), unit.getCreationSerial());
				if ((row < 0) || ((frame.units.flags[row] & BUILDING_RISING) != BUILDING_RISING)
						|| !widget.getInstance().shown() || !filter.call(unit)) {
					continue;
				}
				collisionSize = frame.units.collisionSize[row];
				unitX = widget.getX();
				unitY = widget.getY();
			}
			else {
				if (!unit.isBuilding() || !unit.isConstructing() || !widget.getInstance().shown()
						|| !filter.call(unit)) {
					continue;
				}
				collisionSize = unit.getUnitType().getCollisionSize();
				unitX = unit.getX();
				unitY = unit.getY();
			}
			final float radius = Math.max(collisionSize, 48f);
			final float dx = unitX - pickX;
			final float dy = unitY - pickY;
			final float distance = (dx * dx) + (dy * dy);
			if ((distance <= (radius * radius)) && (distance < bestDistance)) {
				best = widget;
				bestDistance = distance;
			}
		}
		return best;
	}

	/** The footprint pick has nothing to find, and need not look up the touched ground, while no building rises. */
	private static boolean anyBuildingRising(final War3MapViewer viewer, final SimFrame frame) {
		for (final RenderWidget widget : viewer.widgets.animated) {
			if (!(widget instanceof RenderUnit) || !widget.getInstance().shown()) {
				continue;
			}
			final CUnit unit = ((RenderUnit) widget).getSimulationUnit();
			if (frame != null) {
				final int row = frame.units.indexOf(unit.getHandleId(), unit.getCreationSerial());
				if ((row >= 0) && ((frame.units.flags[row] & BUILDING_RISING) == BUILDING_RISING)) {
					return true;
				}
			}
			else if (unit.isBuilding() && unit.isConstructing()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether a point is surely farther than the reach from a centre, which is tested before the exact distance of
	 * every widget is worked out; the slack keeps a point the exact test takes from ever being passed over.
	 */
	static boolean farBeyondReach(final float dx, final float dy, final float reach) {
		return ((dx * dx) + (dy * dy)) > ((reach * reach * 1.001f) + 1f);
	}

	/**
	 * A fingertip covers more ground than a trunk, so a tap that misses every tree model takes the tree nearest the
	 * touched ground point, when that point lies within the tree's selection circle widened by the finger tolerance.
	 */
	static RenderWidget pickNearestTree(final War3MapViewer viewer, final float x, final float y, final float tolerancePx,
			final CWidgetFilterFunction filter) {
		final PresentationClock clock = viewer.getPresentation();
		final SimFrame frame = clock == null ? null : clock.frameBefore();
		if ((clock != null) && (frame == null)) {
			return null;
		}
		final PickCandidates<RenderDestructable> candidates = viewer.treeCandidates;
		final float[] key = viewer.treePickKey;
		fillPickKey(viewer, x, y, key);
		key[PickCache.KEY_LENGTH] = tolerancePx;
		if (!candidates.isFor(key, viewer.pickFrame, viewer.widgets.version(), viewer.widgets.size(),
				frame == null ? -1 : frame.sequence)) {
			findTreesInReach(viewer, x, y, tolerancePx, frame, candidates.found);
		}
		if (!viewer.treePickOnMap) {
			return null;
		}
		return nearestTree(viewer, frame, filter, candidates.found, null);
	}

	/** The trees and other destructables the tap may take, before anything that may differ from filter to filter. */
	private static void findTreesInReach(final War3MapViewer viewer, final float x, final float y,
			final float tolerancePx, final SimFrame frame, final List<RenderDestructable> found) {
		viewer.treePickOnMap = getClickLocation(viewer, viewer.constructionPickHeap, (int) x, (int) y, false, false);
		if (!viewer.treePickOnMap) {
			// A point off the map has no ground to measure from; the point a pick used last would be taken instead.
			return;
		}
		viewer.treePickX = viewer.constructionPickHeap.x;
		viewer.treePickY = viewer.constructionPickHeap.y;
		getClickLocation(viewer, viewer.constructionPickHeap, (int) (x + tolerancePx), (int) y, false, false);
		viewer.treePickTolerance = (float) Math.hypot(viewer.constructionPickHeap.x - viewer.treePickX,
				viewer.constructionPickHeap.y - viewer.treePickY);
		nearestTree(viewer, frame, null, viewer.widgets.destructables, found);
	}

	/**
	 * @param reached when given, takes every destructable within reach and none is picked
	 */
	private static RenderWidget nearestTree(final War3MapViewer viewer, final SimFrame frame,
			final CWidgetFilterFunction filter, final List<RenderDestructable> widgets,
			final List<RenderDestructable> reached) {
		final float pickX = viewer.treePickX;
		final float pickY = viewer.treePickY;
		final float tolerance = viewer.treePickTolerance;
		RenderWidget best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final RenderDestructable widget : widgets) {
			final CDestructable tree = widget.getSimulationDestructable();
			final float treeX;
			final float treeY;
			final int row = frame == null ? -1 : treeRow(widget, tree, frame.trees);
			if (frame != null) {
				if (row < 0) {
					continue;
				}
				treeX = frame.trees.x(row);
				treeY = frame.trees.y(row);
			}
			else {
				treeX = tree.getX();
				treeY = tree.getY();
			}
			final float radius = (widget.getSelectionScale() / 2) + tolerance;
			final float dx = treeX - pickX;
			final float dy = treeY - pickY;
			if (farBeyondReach(dx, dy, radius)) {
				continue;
			}
			if (reached != null) {
				reached.add(widget);
				continue;
			}
			if (frame != null) {
				if (((frame.trees.flags(row) & WorldObjectFrameState.DEAD) != 0)
						|| ((frame.trees.flags(row) & WorldObjectFrameState.TREE) == 0)
						|| !widget.getInstance().shown() || !widget.getInstance().isVisible(viewer.worldScene.camera)) {
					continue;
				}
			}
			else if (tree.isDead() || !tree.getDestType().getTargetedAs().contains(CTargetType.TREE)
					|| !widget.getInstance().shown() || !widget.getInstance().isVisible(viewer.worldScene.camera)) {
				continue;
			}
			final float distance = (dx * dx) + (dy * dy);
			if ((distance <= (radius * radius)) && (distance < bestDistance) && filter.call(tree)) {
				best = widget;
				bestDistance = distance;
			}
		}
		return best;
	}

	/**
	 * A fingertip covers more ground than a unit's feet, so a tap that misses every unit takes the one whose selection
	 * circle, widened by the finger tolerance, lies nearest the touched ground point. The circles are those on screen: the
	 * simulation may be steps ahead of it.
	 */
	static RenderWidget pickNearestUnit(final War3MapViewer viewer, final float x, final float y,
			final float tolerancePx, final CWidgetFilterFunction filter) {
		final PresentationClock clock = viewer.getPresentation();
		if ((clock != null) && (clock.frameBefore() == null)) {
			return null;
		}
		if (!getClickLocation(viewer, viewer.constructionPickHeap, (int) x, (int) y, false, false)) {
			// A point off the map has no ground to measure from; the point a pick used last would be taken instead.
			return null;
		}
		final float pickX = viewer.constructionPickHeap.x;
		final float pickY = viewer.constructionPickHeap.y;
		getClickLocation(viewer, viewer.constructionPickHeap, (int) (x + tolerancePx), (int) y, false, false);
		final float tolerance = (float) Math.hypot(viewer.constructionPickHeap.x - pickX,
				viewer.constructionPickHeap.y - pickY);
		RenderWidget best = null;
		float bestGap = Float.MAX_VALUE;
		for (final RenderWidget widget : viewer.widgets.animated) {
			if (!(widget instanceof RenderUnit) && !(widget instanceof RenderItem)) {
				continue;
			}
			final float dx = widget.getX() - pickX;
			final float dy = widget.getY() - pickY;
			final float radius = widget.getSelectionScale() / 2;
			if (farBeyondReach(dx, dy, radius + tolerance)) {
				continue;
			}
			if (!widget.getInstance().shown() || !widget.getInstance().isVisible(viewer.worldScene.camera)) {
				continue;
			}
			final float gap = (float) Math.hypot(dx, dy) - radius;
			if ((gap <= tolerance) && (gap < bestGap) && filter.call(widget.getSimulationWidget())) {
				best = widget;
				bestGap = gap;
			}
		}
		return best;
	}

}
