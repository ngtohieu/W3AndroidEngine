package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** The times lightning types show for, from tables that no longer change once the map is loaded. */
final class LightningTimes implements NoRenderController.LightningTimes {
	private final War3MapViewer viewer;

	LightningTimes(final War3MapViewer viewer) {
		this.viewer = viewer;
	}

	@Override
	public float ofType(final String lightningId) {
		final LightningEffectModel type = this.viewer.lightningTypeToModel.get(lightningId);
		return type == null ? 0 : type.getDuration();
	}

	@Override
	public float ofAbility(final War3ID alias, final int index) {
		final String lightning = War3MapViewer.lightningAt(this.viewer.getLightningEffectList(alias), index);
		return lightning == null ? 0 : ofType(lightning);
	}
}
