package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.AltitudeAdjustmentTimer;

final class CUnitPlacementState {
	float flyHeight;
	/** The rise or landing of a change of form that is under way or about to begin; null when there is none. */
	AltitudeAdjustmentTimer formHeightChange;
	float turnRate;
	float propWindow;
	Rectangle collisionRectangle;
	/** The collision trees the unit is in (CWorldCollision); 0 in a save from before it was kept. */
	int collisionTrees;
	/** Counts the times units came into other cells of the map (CUnitCells); 0 in a save from before it was kept. */
	long cellEntry;
	RemovablePathingMapInstance pathingInstance;
}
