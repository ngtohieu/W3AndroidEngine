package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedLook;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedUnitLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;

/**
 * Save and load requests of a map viewer and the interface state kept across them.
 */
final class MapViewerSaves {
	private MapViewerSaves() {
	}

	/**
	 * Scripts ask in the middle of a thread, and the menu in the middle of a frame; the game state is only whole
	 * between two simulation steps.
	 */
	static void requestSaveGame(final War3MapViewer viewer, final FileHandle file) {
		if (!viewer.pendingSaves.contains(file)) {
			viewer.pendingSaves.add(file);
		}
	}

	static void requestLoadGame(final War3MapViewer viewer, final FileHandle file) {
		requestLoadGame(viewer, file, false, false);
	}

	/**
	 * byScript: a map's LoadGame (zone travel), which the loaded map tells apart from a player's load; it says too
	 * whether the score screen comes before the load.
	 */
	static void requestLoadGame(final War3MapViewer viewer, final FileHandle file, final boolean byScript,
			final boolean showScoreScreen) {
		viewer.pendingLoad = file;
		viewer.pendingLoadByScript = byScript;
		viewer.pendingLoadScoreScreen = showScoreScreen;
	}

	/**
	 * SaveAndChangeLevelBJ is SaveGame then ChangeLevel in one thread; leaving the map at once would drop the save
	 * still waiting for the end of the step, so the level changes after it is written.
	 */
	static void runAfterPendingSave(final War3MapViewer viewer, final Runnable action) {
		if (viewer.pendingSaves.isEmpty()) {
			action.run();
		}
		else {
			viewer.afterPendingSave = action;
		}
	}

	static void runPendingSaveRequests(final War3MapViewer viewer) {
		for (FileHandle file = viewer.pendingSaves.poll(); file != null; file = viewer.pendingSaves.poll()) {
			// The recorded game made this save; a playback goes on as if it had, without writing over the player's.
			final boolean saved = viewer.isReplayPlayback() || SavedGame.save(viewer, file);
			if (viewer.saveGameListener != null) {
				viewer.saveGameListener.saveFinished(file, saved);
			}
		}
		if (viewer.afterPendingSave != null) {
			final Runnable action = viewer.afterPendingSave;
			viewer.afterPendingSave = null;
			action.run();
			return;
		}
		if ((viewer.pendingLoad != null) && (viewer.loadGameListener != null)) {
			final FileHandle file = viewer.pendingLoad;
			viewer.pendingLoad = null;
			// The script may load what it saved in the same step, and the file is not there before it is written.
			CSaveStorage.finishBackgroundWrites();
			viewer.loadGameListener.loadRequested(file, viewer.pendingLoadByScript, viewer.pendingLoadScoreScreen);
		}
	}

	static SavedInterfaceState captureInterfaceState(final War3MapViewer viewer) {
		final SavedInterfaceState state = viewer.interfaceStateKeeper == null ? new SavedInterfaceState()
				: viewer.interfaceStateKeeper.captureInterfaceState();
		state.dayNightTerrainModel = viewer.dayNightTerrainModel;
		state.dayNightUnitModel = viewer.dayNightUnitModel;
		state.skyModel = viewer.skyModel;
		state.blightGround = viewer.terrain.captureBlight(false);
		state.blightSeen = viewer.terrain.captureBlight(true);
		final FogSettings fog = viewer.worldScene.fogSettings;
		state.fogStyle = fog.style.ordinal();
		state.fogColor = new float[] { fog.color.r, fog.color.g, fog.color.b, fog.color.a };
		state.fogDensity = fog.density;
		state.fogDensityPerUnit = true;
		state.fogStart = fog.start;
		state.fogEnd = fog.end;
		state.fogMaxOpacity = fog.maxOpacity;
		state.fogHeightMin = fog.heightMin;
		state.fogHeightMax = fog.heightMax;
		state.fogDrawOverSky = fog.drawOverSky;
		state.waterColor = viewer.waterColor;
		state.hdWater = viewer.hdWater;
		state.allyColorFilterState = viewer.getAllyColorFilter().getState();
		state.occlusion = viewer.viewSettings.occlusion;
		state.worldFogBoundary = viewer.viewSettings.worldFogBoundary;
		state.waterDeforms = viewer.viewSettings.waterDeforms;
		state.restartMissionDisabled = viewer.restartMissionDisabled;
		state.altMinimapIcon = viewer.altMinimapIcon;
		state.portraitLight = viewer.portraitLight;
		state.minimapIcons = new ArrayList<>(viewer.getScriptMinimapIcons());
		viewer.scriptUiState.capture(state);
		captureSound(viewer.soundMixer, state);
		state.looks = captureLooks(viewer.doodads, viewer.widgets.destructables);
		state.unitLooks = captureUnitLooks(viewer.units);
		state.fogGhosts = new ArrayList<>();
		for (final RenderFogGhost ghost : viewer.fogGhosts) {
			state.fogGhosts.add(ghost.capture(viewer));
		}
		return state;
	}

	static List<SavedLook> captureLooks(final List<RenderDoodad> doodads,
			final List<RenderDestructable> destructables) {
		final List<SavedLook> looks = new ArrayList<>();
		for (int i = 0; i < doodads.size(); i++) {
			final SavedLook look = doodads.get(i).captureLook();
			if (look != null) {
				look.doodad = i;
				looks.add(look);
			}
		}
		for (final RenderDestructable destructable : destructables) {
			// One the game has removed can still be drawn for a moment.
			final SavedLook look = destructable.getSimulationDestructable().isRemovedFromGame() ? null
					: destructable.captureLook();
			if (look != null) {
				looks.add(look);
			}
		}
		return looks;
	}

	static void restoreLooks(final War3MapViewer viewer, final List<SavedLook> looks) {
		for (final SavedLook look : looks) {
			if (look.destructable != null) {
				viewer.getRenderPeer(look.destructable).restoreLook(look);
			}
			// A map whose doodads are not those of the save keeps its own looks.
			else if ((look.doodad < viewer.doodads.size())
					&& viewer.doodads.get(look.doodad).getTypeName().equals(look.type)) {
				viewer.doodads.get(look.doodad).restoreLook(look);
			}
		}
	}

	static void captureSound(final CSoundMixer mixer, final SavedInterfaceState state) {
		state.volumeGroupScales = new float[CSoundVolumeGroup.VALUES.length];
		for (final CSoundVolumeGroup group : CSoundVolumeGroup.VALUES) {
			state.volumeGroupScales[group.ordinal()] = mixer.getGroupScale(group);
		}
		state.soundEnvironment = mixer.getEnvironment();
		state.cinematicAudio = mixer.isCinematicAudio();
	}

	static void restoreSound(final CSoundMixer mixer, final SavedInterfaceState state) {
		final float[] scales = state.volumeGroupScales;
		for (final CSoundVolumeGroup group : CSoundVolumeGroup.VALUES) {
			mixer.setGroupScale(group,
					(scales != null) && (group.ordinal() < scales.length) ? scales[group.ordinal()] : 1f);
		}
		mixer.setEnvironment(state.soundEnvironment);
		mixer.setCinematicAudio(state.cinematicAudio);
	}

	static List<SavedUnitLook> captureUnitLooks(final List<RenderUnit> units) {
		final List<SavedUnitLook> looks = new ArrayList<>();
		for (final RenderUnit unit : units) {
			final SavedUnitLook look = unit.captureLook();
			if (look != null) {
				looks.add(look);
			}
		}
		return looks;
	}

	static void restoreUnitLooks(final War3MapViewer viewer, final List<SavedUnitLook> looks) {
		for (final SavedUnitLook look : looks) {
			viewer.getRenderPeer(look.unit).restoreLook(viewer, look);
		}
	}

	static void restoreInterfaceState(final War3MapViewer viewer, final SavedInterfaceState state) {
		if (state.dayNightTerrainModel != null) {
			viewer.setDayNightModels(state.dayNightTerrainModel, state.dayNightUnitModel);
		}
		if (state.skyModel != null) {
			viewer.setSkyModel(state.skyModel);
		}
		viewer.terrain.restoreBlight(state.blightGround, state.blightSeen);
		viewer.simulation.getTerrainData().restoreBlight(state.blightGround);
		if (state.fogColor != null) {
			final FogSettings fog = viewer.worldScene.fogSettings;
			fog.setStyleByIndex(state.fogStyle);
			fog.color = new Color(state.fogColor[0], state.fogColor[1], state.fogColor[2], state.fogColor[3]);
			fog.density = state.fogDensityPerUnit ? state.fogDensity : state.fogDensity * 0.001f;
			fog.start = state.fogStart;
			fog.end = state.fogEnd;
			if (state.fogMaxOpacity > 0) {
				fog.maxOpacity = state.fogMaxOpacity;
				fog.heightMin = state.fogHeightMin;
				fog.heightMax = state.fogHeightMax;
				fog.drawOverSky = state.fogDrawOverSky;
			}
		}
		if (state.waterColor != null) {
			viewer.setWaterBaseColor(state.waterColor);
		}
		if (state.hdWater != null) {
			viewer.setHdWater(state.hdWater);
		}
		viewer.getAllyColorFilter().setState(state.allyColorFilterState);
		viewer.viewSettings.occlusion = state.occlusion;
		viewer.viewSettings.waterDeforms = state.waterDeforms;
		viewer.viewSettings.worldFogBoundary = state.worldFogBoundary;
		viewer.terrain.setWorldFogBoundary(state.worldFogBoundary);
		viewer.restartMissionDisabled = state.restartMissionDisabled;
		viewer.altMinimapIcon = state.altMinimapIcon;
		if (state.portraitLight != null) {
			viewer.setPortraitLight(state.portraitLight);
		}
		if (state.minimapIcons != null) {
			viewer.getScriptMinimapIcons().addAll(state.minimapIcons);
		}
		viewer.scriptUiState.restore(state);
		restoreSound(viewer.soundMixer, state);
		if (state.looks != null) {
			restoreLooks(viewer, state.looks);
		}
		if (state.unitLooks != null) {
			restoreUnitLooks(viewer, state.unitLooks);
		}
		if (state.fogGhosts != null) {
			for (final SavedFogGhost saved : state.fogGhosts) {
				final RenderFogGhost ghost = RenderFogGhost.restore(viewer, saved);
				if (ghost != null) {
					viewer.fogGhosts.add(ghost);
				}
			}
		}
		if (viewer.interfaceStateKeeper != null) {
			viewer.interfaceStateKeeper.restoreInterfaceState(state);
		}
	}
}
