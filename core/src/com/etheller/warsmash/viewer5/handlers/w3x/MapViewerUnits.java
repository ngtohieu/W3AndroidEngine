package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.parsers.w3x.unitsdoo.War3MapUnitsDoo;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.BuildingShadow;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain.Splat;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItemTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderShadowType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.WorldPeerData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.PlayerSlotLayout;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * Creates the render side of units and items, also when a saved game is loaded.
 */
final class MapViewerUnits {
	private MapViewerUnits() {
	}

	static void loadUnitsAndItems(final War3MapViewer viewer, final Warcraft3MapRuntimeObjectData modifications, final War3MapW3i mapInformation)
			throws IOException {
		final War3Map mpq = viewer.mapMpq;
		viewer.unitsReady = false;
		if (viewer.renderUnitTypeDataObjects != modifications) {
			viewer.renderUnitTypeData = new RenderUnitTypeData(modifications.getUnits(), mpq, viewer,
					viewer.unitAckSoundsTable, viewer.terrain.uberSplatTable);
			viewer.renderUnitTypeDataObjects = modifications;
			viewer.renderUnitTypeData.warmModelLookups();
		}
		viewer.renderItemTypeData = new RenderItemTypeData(modifications.getItems(), mpq, viewer, viewer.miscData);

		if (viewer.dataSource.has("war3mapUnits.doo") && viewer.getGameData().isLoadUnitsFromWorldEditData()) {
			final War3MapUnitsDoo dooFile = mpq.readUnits(mapInformation);
			final boolean legacyPlayerSlots = PlayerSlotLayout.isLegacy(mapInformation);

			final LoadTally tally = new LoadTally("units and items");
			// Collect the units and items data.
			for (final com.etheller.warsmash.parsers.w3x.unitsdoo.Unit unit : dooFile.getUnits()) {
				final War3ID unitId = unit.getId();
				final float unitX = unit.getLocation()[0];
				final float unitY = unit.getLocation()[1];
				final float unitZ = unit.getLocation()[2];
				final int playerIndex = PlayerSlotLayout.toSlot(legacyPlayerSlots, viewer.getGameData().getMaxPlayers(),
						unit.getPlayer());
				final int customTeamColor = unit.getCustomTeamColor();
				final float unitAngle = unit.getAngle();
				final int editorConfigHitPointPercent = unit.getHitpoints();
				final int editorConfigManaAmount = unit.getMana();

				final CWidget widgetCreated = createNewUnit(viewer, modifications, unitId, unitX, unitY, playerIndex,
						customTeamColor, unitAngle, editorConfigHitPointPercent, editorConfigManaAmount);
				if (widgetCreated != null) {
					tally.made();
				}
				else if (War3MapViewer.sloc.equals(unitId)) {
					tally.expected("start location");
				}
				else {
					// The only other entry nothing is made of, see spawn.
					tally.dropped("unknown id", unitId);
				}
				if (widgetCreated instanceof CUnit) {
					final CUnit unitCreated = (CUnit) widgetCreated;
					if (unit.getGoldAmount() != 0) {
						unitCreated.setGold(unit.getGoldAmount());
					}
				}
			}
			tally.log();
		}
		viewer.simulation.unitsLoaded();

		viewer.terrain.loadSplats();

		viewer.unitsReady = true;
		viewer.setDeferModelTextures(true);
		viewer.anyReady = true;
	}

	static CWidget createNewUnit(final War3MapViewer viewer, final Warcraft3MapRuntimeObjectData modifications, final War3ID unitId, float unitX,
			float unitY, final int playerIndex, int customTeamColor, final float unitAngle) {
		return createNewUnit(viewer, modifications, unitId, unitX, unitY, playerIndex, customTeamColor, unitAngle, -1, -1);
	}

	static CWidget createNewUnit(final War3MapViewer viewer, final Warcraft3MapRuntimeObjectData modifications, final War3ID unitId, float unitX,
			float unitY, final int playerIndex, int customTeamColor, final float unitAngle,
			int editorConfigHitPointPercent, int editorConfigManaAmount) {
		final Object made = spawn(viewer, modifications, unitId, unitX, unitY, playerIndex, customTeamColor, unitAngle,
				editorConfigHitPointPercent, editorConfigManaAmount, false);
		if (made instanceof WorldPeerData.Unit) {
			final WorldPeerData.Unit data = (WorldPeerData.Unit) made;
			buildUnitPeer(viewer, data);
			return data.unit;
		}
		if (made instanceof WorldPeerData.Item) {
			final WorldPeerData.Item data = (WorldPeerData.Item) made;
			buildItemPeer(viewer, data);
			return data.item;
		}
		return null;
	}

	/**
	 * The simulation's part of making a unit or item: the object, made in the simulation, and what its peer is built
	 * from. It reads the object data and the simulation only, so the simulation thread can do it.
	 *
	 * @param trackCreeps whether to note a creep of the first tick for the minimap's camps
	 * @return {@link WorldPeerData.Unit}, {@link WorldPeerData.Item}, or null (a start location, or an unknown type)
	 */
	static Object spawn(final War3MapViewer viewer, final Warcraft3MapRuntimeObjectData modifications, final War3ID unitId,
			final float unitX, final float unitY, final int playerIndex, final int customTeamColor,
			final float unitAngle, final int editorConfigHitPointPercent, final int editorConfigManaAmount,
			final boolean trackCreeps) {
		// Hardcoded?
		if (War3MapViewer.sloc.equals(unitId)) {
			// path = "Objects\\StartLocation\\StartLocation.mdx";
			viewer.startLocations[playerIndex] = new Vector2(unitX, unitY);
		} else {
			if (modifications.getUnits().get(unitId) == null) {
				if (modifications.getItems().get(unitId) != null) {
					final CItem simulationItem = viewer.simulation.internalCreateItem(unitId, unitX, unitY);
					return new WorldPeerData.Item(simulationItem, unitId, unitX, unitY, unitAngle);
				} else {
					DataErrors.report(DataErrors.UNKNOWN_ID, "unit " + unitId, "Unknown unit ID: " + unitId);
				}
			} else {
				final ArgbImage buildingPathingPixelMap = viewer.renderUnitTypeData.getBuildingPathingPixelMap(unitId);

				final float angle = (float) Math.toDegrees(unitAngle);
				final CUnit simulationUnit = viewer.simulation.internalCreateUnit(unitId, playerIndex, unitX, unitY,
						angle, buildingPathingPixelMap, editorConfigHitPointPercent, editorConfigManaAmount);
				simulationUnit.startSightGlides();
				if ((customTeamColor != -1) && viewer.renderUnitTypeData.isAllowCustomTeamColor(unitId)
						&& (customTeamColor != viewer.simulation.getPlayer(playerIndex).getColor())) {
					// A color chosen for the placed unit is not derivable from its owner, so a loaded game needs it saved.
					simulationUnit.setTeamColorOverride(customTeamColor);
				}
				if (trackCreeps && (viewer.typeUsage != null)) {
					viewer.typeUsage.created(unitId, viewer.simulation.getGameTurnTick());
				}
				// The minimap's creep camps start from the creeps the map placed in its first tick, also those that the
				// melee setup then removes around the start locations.
				final int creepLevel = trackCreeps && (viewer.simulation.getGameTurnTick() <= 1)
						&& viewer.simulation.isNeutralAggressive(playerIndex) && !simulationUnit.isBuilding()
								? simulationUnit.getUnitType().getLevel() : WorldPeerData.NO_CREEP;
				return new WorldPeerData.Unit(simulationUnit, unitId, simulationUnit.getX(), simulationUnit.getY(),
						unitX, unitY, simulationUnit.getFlyHeight(), simulationUnit.getFacing(),
						simulationUnit.isBuilding(), playerIndex, customTeamColor,
						viewer.simulation.getPlayer(playerIndex).getColor(), creepLevel);
			}
		}
		return null;
	}

	/** The render side of {@link #spawn} for a unit: the peer, the shadows and the splat. */
	static RenderUnit buildUnitPeer(final War3MapViewer viewer, final WorldPeerData.Unit data) {
		Splat buildingUberSplat = null;
		SplatMover buildingUberSplatDynamicIngame = null;
		BuildingShadow buildingShadowInstance = null;

		final RenderUnitType renderUnitType = viewer.renderUnitTypeData.get(data.typeId);
		final CUnit simulationUnit = data.unit;
		final float unitX = data.x;
		final float unitY = data.y;
		int customTeamColor = data.customTeamColor;
		if (!renderUnitType.isAllowCustomTeamColor() || (customTeamColor == -1)) {
			if (renderUnitType.getTeamColor() != -1) {
				customTeamColor = renderUnitType.getTeamColor();
			} else {
				customTeamColor = data.playerColor;
			}
		}
		final float unitZ = Math.max(viewer.getWalkableRenderHeight(unitX, unitY),
				viewer.terrain.getGroundHeight(unitX, unitY)) + data.flyHeight;

		final String texturePath = renderUnitType.getUberSplat();
		final float s = renderUnitType.getUberSplatScaleValue();
		if (texturePath != null) {
			if (viewer.unitsReady) {
				buildingUberSplatDynamicIngame = addUberSplatIngame(viewer, unitX, unitY, texturePath, s);
			} else {
				if (!viewer.terrain.splats.containsKey(texturePath)) {
					viewer.terrain.splats.put(texturePath, new Splat());
				}
				final float x = unitX;
				final float y = unitY;
				buildingUberSplat = viewer.terrain.splats.get(texturePath);
				buildingUberSplat.locations.add(new float[] { x - s, y - s, x + s, y + s, 1 });
			}
		}

		final String buildingShadow = renderUnitType.getBuildingShadow();
		if (buildingShadow != null) {
			buildingShadowInstance = viewer.terrain.addShadow(buildingShadow, unitX, unitY);
		}

		final RenderUnit renderUnit = new RenderUnit(viewer, unitX, unitY, unitZ, data.facing, data.flyHeight,
				data.building, customTeamColor, simulationUnit, renderUnitType, buildingShadowInstance,
				viewer.selectionCircleScaleFactor,
				renderUnitType.getAnimationWalkSpeed(), renderUnitType.getAnimationRunSpeed(),
				renderUnitType.getScalingValue());
		viewer.unitToRenderPeer.put(simulationUnit, renderUnit);
		viewer.widgets.add(renderUnit);
		viewer.units.add(renderUnit);
		renderUnit.shadow = createUnitShadow(viewer, renderUnitType.getRenderShadowType(), unitX, unitY);
		if (buildingUberSplat != null) {
			buildingUberSplat.unitMapping.add(new Consumer<SplatModel.SplatMover>() {

				@Override
				public void accept(final SplatMover t) {
					renderUnit.uberSplat = t;
				}
			});
		}
		if (buildingUberSplatDynamicIngame != null) {
			renderUnit.uberSplat = buildingUberSplatDynamicIngame;
		}
		return renderUnit;
	}

	/** The render side of {@link #spawn} for an item. */
	static RenderItem buildItemPeer(final War3MapViewer viewer, final WorldPeerData.Item data) {
		final RenderItemType renderItemType = viewer.renderItemTypeData.get(data.typeId);
		final float unitZ = Math.max(viewer.getWalkableRenderHeight(data.x, data.y),
				viewer.terrain.getGroundHeight(data.x, data.y));
		final RenderItem renderItem = new RenderItem(viewer, renderItemType, data.x, data.y, unitZ, data.angleRadians,
				data.item);
		viewer.widgets.add(renderItem);
		viewer.itemToRenderPeer.put(data.item, renderItem);

		renderItem.shadow = createBlobShadow(viewer, renderItemType.getRenderShadowType(), data.x, data.y);
		return renderItem;
	}

	static SplatMover createUnitShadow(final War3MapViewer viewer, final RenderShadowType renderShadowType, final float unitX, final float unitY) {
		// A unit that casts the shape of its model has no blob under it.
		if (viewer.dynamicShadowManager.isModelShadows()) {
			return null;
		}
		return createBlobShadow(viewer, renderShadowType, unitX, unitY);
	}

	/**
	 * What the shadow picture is multiplied by. Measured on 1.29: black, with 170 of 255 of the picture's own alpha. The
	 * HD one darkens the ground a little less for the same picture.
	 */
	static float[] blobShadowColor(final boolean packageInterface) {
		return packageInterface ? new float[] { 1, 1, 1, 0.5f } : new float[] { 0, 0, 0, 170 / 255f };
	}

	static SplatMover createBlobShadow(final War3MapViewer viewer, final RenderShadowType renderShadowType, final float unitX, final float unitY) {
		if (renderShadowType != null) {
			final float x = unitX - renderShadowType.getX();
			final float y = unitY - renderShadowType.getY();
			return viewer.terrain.addUnitShadowSplat(renderShadowType.getTexture(), x, y, x + renderShadowType.getWidth(),
					y + renderShadowType.getHeight(), 3, blobShadowColor(viewer.isPackageInterface()),
					renderShadowType.isOnWater() && !viewer.isPackageInterface());
		}
		return null;
	}

	static SplatMover addUberSplatIngame(final War3MapViewer viewer, final float unitX, final float unitY, final String texturePath,
			final float s) {
		SplatMover buildingUberSplatDynamicIngame;
		buildingUberSplatDynamicIngame = viewer.terrain.addUberSplat(texturePath, unitX, unitY, 1, s, false, false, false,
				false);
		return buildingUberSplatDynamicIngame;
	}

	static void clearRenderPeersForSavedGame(final War3MapViewer viewer) {
		SimThreadGuard.renderOwnsSimulation(true);
		try {
			clearRenderPeers(viewer);
		}
		finally {
			SimThreadGuard.renderOwnsSimulation(false);
		}
	}

	private static void clearRenderPeers(final War3MapViewer viewer) {
		final CSimulation game = viewer.simulation;
		final SimulationRenderController controller = game.getSimulationRenderController();
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			controller.removeUnit(unit);
		}
		viewer.worldScene.endAfterlives();
		for (final RenderFogGhost ghost : viewer.fogGhosts) {
			ghost.remove(viewer);
		}
		viewer.fogGhosts.clear();
		for (final RenderItem item : new ArrayList<>(viewer.itemToRenderPeer.values())) {
			viewer.widgets.remove(item);
			viewer.worldScene.removeInstance(item.instance);
		}
		viewer.itemToRenderPeer.clear();
	}

	/**
	 * Destructables kept their peers (they were read into the objects the map or {@link #createDestructableForSavedGame}
	 * made); units and items get new ones.
	 */
	static void finishLoadingSavedGame(final War3MapViewer viewer, final Collection<CDestructable> preparedDestructables) {
		SimThreadGuard.renderOwnsSimulation(true);
		try {
			finishLoading(viewer, preparedDestructables);
		}
		finally {
			SimThreadGuard.renderOwnsSimulation(false);
		}
	}

	private static void finishLoading(final War3MapViewer viewer, final Collection<CDestructable> preparedDestructables) {
		final Set<CDestructable> current = new HashSet<>(viewer.simulation.getDestructables());
		for (final CDestructable destructable : preparedDestructables) {
			if ((destructable.getScriptSkin() != null) && current.contains(destructable)
					&& !destructable.isRemovedFromGame()) {
				viewer.setDestructableSkin(destructable, destructable.getScriptSkin());
			}
			final RenderDestructable peer = viewer.destructableToRenderPeer.get(destructable);
			if (!current.contains(destructable) || destructable.isRemovedFromGame()) {
				if (peer != null) {
					viewer.widgets.remove(peer);
					viewer.decals.remove(peer);
					viewer.simulation.getSimulationRenderController().removeDestructable(destructable);
				}
			}
			else if (peer != null) {
				applyScriptLooks(destructable, peer::setAnimationSpeed, peer::setPlayerColor,
						color -> peer.setScriptColor(color[0], color[1], color[2], color[3]), peer::setHidden);
			}
		}
		// A unit made late in the step the game was saved after joins the unit list only in the next one.
		for (final CUnit unit : viewer.simulation.getUnitsIncludingNew()) {
			createRenderUnitForSavedGame(viewer, unit);
		}
		for (final CItem item : viewer.simulation.getItems()) {
			createRenderItemForSavedGame(viewer, item);
		}
		viewer.terrain.setFogOfWarData(viewer.simulation, viewer.simulation.getPlayer(viewer.localPlayerIndex).getFogOfWar());
		viewer.worldScene.fogFilter = viewer.viewerFogFilter;
		viewer.settleFogShading();
		viewer.widgets.wakeAllDestructables();
	}

	static void createRenderItemForSavedGame(final War3MapViewer viewer, final CItem item) {
		final RenderItemType renderItemType = viewer.renderItemTypeData.get(item.getTypeId());
		if (renderItemType != null) {
			final float x = item.getX();
			final float y = item.getY();
			final float z = Math.max(viewer.getWalkableRenderHeight(x, y), viewer.terrain.getGroundHeight(x, y));
			final RenderItem renderItem = new RenderItem(viewer, renderItemType, x, y, z, 0, item);
			viewer.widgets.add(renderItem);
			viewer.itemToRenderPeer.put(item, renderItem);
			renderItem.shadow = createBlobShadow(viewer, renderItemType.getRenderShadowType(), x, y);
		}
	}

	static void createRenderUnitForSavedGame(final War3MapViewer viewer, final CUnit unit) {
		final RenderUnitType renderUnitType = viewer.renderUnitTypeData.get(unit.getTypeId());
		if (renderUnitType == null) {
			return;
		}
		final float x = unit.getX();
		final float y = unit.getY();
		final int teamColor = unit.getTeamColorOverride() != -1 ? unit.getTeamColorOverride()
				: renderUnitType.getTeamColor() != -1 ? renderUnitType.getTeamColor()
						: viewer.simulation.getPlayer(unit.getPlayerIndex()).getColor();
		final float z = Math.max(viewer.getWalkableRenderHeight(x, y), viewer.terrain.getGroundHeight(x, y))
				+ unit.getFlyHeight();
		final String buildingShadow = renderUnitType.getBuildingShadow();
		final BuildingShadow shadow = buildingShadow == null ? null : viewer.terrain.addShadow(buildingShadow, x, y);
		final RenderUnit renderUnit = new RenderUnit(viewer, x, y, z, unit.getFacing(), unit.getFlyHeight(),
				unit.isBuilding(), teamColor, unit, renderUnitType, shadow,
				viewer.selectionCircleScaleFactor,
				War3MapRenderController.animationSpeed(unit.getAnimationWalkSpeedOverride(),
						renderUnitType.getAnimationWalkSpeed()),
				War3MapRenderController.animationSpeed(unit.getAnimationRunSpeedOverride(),
						renderUnitType.getAnimationRunSpeed()),
				(unit.getScalingOverride() != null) ? unit.getScalingOverride() : renderUnitType.getScalingValue());
		renderUnit.showFireAtOnce();
		viewer.unitToRenderPeer.put(unit, renderUnit);
		viewer.widgets.add(renderUnit);
		viewer.units.add(renderUnit);
		renderUnitType.prioritizeModels();
		final float[] vertexColor = unit.getShownVertexColor();
		if (vertexColor != null) {
			renderUnit.setVertexColoring(viewer, vertexColor[0], vertexColor[1], vertexColor[2], vertexColor[3]);
		}
		applyScriptLooks(unit, renderUnit::addAnimationProperties, renderUnit.instance::setBlendTime,
				renderUnit::setScriptTimeScale);
		renderUnit.shadow = createUnitShadow(viewer, renderUnitType.getRenderShadowType(), x, y);
		if (renderUnitType.getUberSplat() != null) {
			renderUnit.uberSplat = addUberSplatIngame(viewer, x, y, renderUnitType.getUberSplat(),
					renderUnitType.getUberSplatScaleValue());
		}
	}

	/** Gives a new peer what scripts gave the unit, with what the natives call on it; the speed of the animation last. */
	static void applyScriptLooks(final CUnit unit, final BiConsumer<String, Boolean> animationProperties,
			final Consumer<Float> blendTime, final Consumer<Float> timeScale) {
		if (unit.getScriptAnimationProperties() != null) {
			unit.getScriptAnimationProperties().forEach(animationProperties);
		}
		if (unit.getScriptBlendTime() != null) {
			blendTime.accept(unit.getScriptBlendTime());
		}
		if (unit.getScriptTimeScale() != null) {
			timeScale.accept(unit.getScriptTimeScale());
		}
	}

	/** Gives the peer a destructable kept what scripts gave the destructable. */
	static void applyScriptLooks(final CDestructable destructable, final Consumer<Float> animationSpeed,
			final Consumer<Integer> playerColor, final Consumer<float[]> vertexColor, final Consumer<Boolean> hidden) {
		if (destructable.getScriptPlayerColor() != null) {
			playerColor.accept(destructable.getScriptPlayerColor());
		}
		if (destructable.getScriptVertexColor() != null) {
			vertexColor.accept(destructable.getScriptVertexColor());
		}
		if (destructable.isScriptHidden()) {
			hidden.accept(true);
		}
		if (destructable.getScriptAnimationSpeed() != null) {
			animationSpeed.accept(destructable.getScriptAnimationSpeed());
		}
	}
}
