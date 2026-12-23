package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandButtonEffect;

class ScriptUiStateTest {
	@Test
	void everythingIsShownAndActiveUntilAScriptSaysOtherwise() {
		final ScriptUiState state = new ScriptUiState();
		assertTrue(state.isTerrainShown());
		assertTrue(state.isSkyBoxShown());
		assertTrue(state.isClientActive());
		assertTrue(state.isSelectionEnabled());
		assertFalse(state.isPauseThematicMusicOnFocusLost());
		assertNull(state.getMinimapTerrainTexture());
		assertTrue(state.getCommandButtonEffects().isEmpty());
	}

	@Test
	void theSwitchesKeepWhatWasSet() {
		final ScriptUiState state = new ScriptUiState();
		state.setTerrainShown(false);
		state.setSkyBoxShown(false);
		state.setClientActive(false);
		state.setSelectionEnabled(false);
		assertFalse(state.isTerrainShown());
		assertFalse(state.isSkyBoxShown());
		assertFalse(state.isClientActive());
		assertFalse(state.isSelectionEnabled());
	}

	@Test
	void theMusicIsHeldOnlyWhenTheMapAskedForItAndTheFocusIsLost() {
		final ScriptUiState state = new ScriptUiState();
		state.setClientActive(false);
		assertFalse(state.isMusicHeldByFocus());
		state.setPauseThematicMusicOnFocusLost(true);
		assertTrue(state.isMusicHeldByFocus());
		state.setClientActive(true);
		assertFalse(state.isMusicHeldByFocus());
	}

	@Test
	void aLoadedGameHasTheSwitchesOfTheSavedOne() {
		final ScriptUiState state = new ScriptUiState();
		state.getSwitches().selectionEnabled = false;
		state.setCursorEnabled(false);
		state.setSelectionEnabled(false);
		state.setSelectionCircleEnabled(false);
		state.setTargetIndicatorEnabled(false);
		state.setTerrainShown(false);
		state.setSkyBoxShown(false);
		state.setPauseThematicMusicOnFocusLost(true);
		state.setMinimapTerrainTexture("map.blp");
		state.addCommandButtonEffect(CommandButtonEffect.upgrade(7));
		final SavedInterfaceState saved = new SavedInterfaceState();
		state.capture(saved);
		final ScriptUiState loaded = new ScriptUiState();
		loaded.restore(saved);
		assertFalse(loaded.getSwitches().selectionEnabled);
		assertFalse(loaded.isCursorEnabled());
		assertFalse(loaded.isSelectionEnabled());
		assertFalse(loaded.isSelectionCircleEnabled());
		assertFalse(loaded.isTargetIndicatorEnabled());
		assertFalse(loaded.isTerrainShown());
		assertFalse(loaded.isSkyBoxShown());
		assertTrue(loaded.isPauseThematicMusicOnFocusLost());
		assertEquals("map.blp", loaded.getMinimapTerrainTexture());
		assertEquals(state.getCommandButtonEffects(), loaded.getCommandButtonEffects());
	}
}
