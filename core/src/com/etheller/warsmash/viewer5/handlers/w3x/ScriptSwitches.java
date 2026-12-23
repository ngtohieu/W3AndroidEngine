package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.parsers.jass.CameraNoiseState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/**
 * What a script set in the interface as the script itself reads it back, at its own step and on its own thread; what
 * the interface goes by is in {@link ScriptUiState}. Part of a saved game.
 */
public final class ScriptSwitches {
	public boolean selectionEnabled = true;
	public boolean selectionCircleEnabled = true;
	public boolean targetIndicatorEnabled = true;
	public boolean cameraAllowsHotkeyTargetLock = true;
	public int minShadowPointLights;
	/** BlzSetHUDScale, in percent; the interface keeps the size the player chose. */
	@SavedDefault("100")
	public int hudScale = 100;
	public final CameraNoiseState cameraNoise = new CameraNoiseState();
}
