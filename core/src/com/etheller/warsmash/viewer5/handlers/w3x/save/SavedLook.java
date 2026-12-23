package com.etheller.warsmash.viewer5.handlers.w3x.save;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

/** What scripts have changed in the look of a doodad or a destructable. */
public final class SavedLook {
	/** Null for a doodad, which is found by its number among the map's doodads and its type. */
	public CDestructable destructable;
	public int doodad = -1;
	public String type;

	/** The name of the sequence that plays, with its number in the model and how far it has come; null for the usual one. */
	public String sequence;
	public int sequenceIndex;
	public int sequenceTime;
	/** Whether a doodad stays at the end of it. */
	public boolean held;
	/** For a destructable: the tags the sequence was asked by, those of the ones that follow, the speed, and the life shown. */
	public String animation;
	public String[] queuedAnimations;
	public float speed;
	public boolean dead;
	/** The animation asked for of a destructable whose model has not been loaded, null for none. */
	public String askedAnimation;

	/** RGBA, null for the usual color. */
	public float[] color;
	/** -1 for none. */
	public int playerColor = -1;
	public boolean hidden;
	/** SetDoodadAnimation with "soundoff". */
	public boolean soundOff;
}
