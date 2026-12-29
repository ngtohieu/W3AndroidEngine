package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

/** An ability or buff that gives its unit bonuses; it is asked each time one is needed, so its numbers may change. */
public interface CUnitBonusSource {
	/** What it adds to the bonus of this kind, 0 for one it does not give. */
	float getBonus(CUnitBonus kind);
}
