package com.etheller.warsmash.viewer5.handlers.w3x.save;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A building as the player last saw it, left standing in the fog, whatever has become of it since. */
public final class SavedFogGhost {
	/** Null once the building is gone; the game would otherwise keep it in the save. */
	public CUnit unit;
	/** The type it was seen as. */
	public int typeId;
	public float x;
	public float y;
	public int fakePlayerIndex;
	public int colorIndex;
	/** AllyColorFilter.relation, as last seen. */
	public int teamRelation;
	public int minimapLandmarkKind;
	public boolean minimapIconHidden;
	public boolean usesAltMinimapIcon;
	public boolean hero;
	/** Location, rotation and scale of the model. */
	public float[] placement;
	/** RGBA, without the fog. */
	public float[] color;
	/** The name of the sequence it stopped in, with its number in the model and how far it had come; null for none. */
	public String sequence;
	public int sequenceIndex;
	public int sequenceTime;
	/** Whether its shadow and its ground texture were left with it. */
	public boolean shadowShown;
	public boolean uberSplatShown;
}
