package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/**
 * The scenes over the world, drawn in the order they are made: the cinematic filter covers the world alone, so the
 * portrait and the interface with its models (the clock) come after it.
 */
public final class InterfaceScenes {
	public final Scene filter;
	public final Scene portrait;
	public final Scene ui;

	public InterfaceScenes(final War3MapViewer viewer) {
		this.filter = viewer.addSimpleScene();
		this.filter.alpha = true;
		this.filter.show = false;
		this.portrait = viewer.addPortraitScene();
		this.ui = viewer.addSimpleScene();
		this.ui.alpha = true;
	}
}
