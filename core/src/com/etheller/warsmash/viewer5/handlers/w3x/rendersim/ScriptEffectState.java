package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/**
 * An effect handle that keeps on the simulation's side what the script reads back of its effect, so that reading it
 * neither waits for the render thread nor depends on what that computer could draw.
 */
public interface ScriptEffectState extends ScriptEffect {
	/** Null for an effect on a widget, or one of an ability without that art. */
	ScriptEffectPlace place(CSimulation simulation);

	/** The place if the script has asked for it or moved the effect, else null. */
	ScriptEffectPlace knownPlace();

	void setScale(float x, float y, float z);

	/** The scale of an axis, 0 for x. */
	float getScale(int axis);
}
