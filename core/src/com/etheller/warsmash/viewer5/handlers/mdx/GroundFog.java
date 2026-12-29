package com.etheller.warsmash.viewer5.handlers.mdx;

/**
 * The fog of war of a ground that darkens the models standing on it where they stand, softened as the ground draws
 * it, without the ground's lights and shadows (see {@link GroundShading} for those). The shader reads it from the
 * ground's own fog map, so that a model at the edge of the seen cells fades with the ground beside it.
 */
public interface GroundFog {
	/**
	 * Binds the ground's fog of war map to the given texture unit.
	 *
	 * @return the uniforms that place a world position on the map: the ground mapping (x, y, 1 / width, 1 / height)
	 *         and the reach of the soft edge in texture coordinates (x, y); then the colours of objects in fog and under
	 *         the mask, each with the shade of the ground that stands for it (r, g, b, shade), and those of objects on a
	 *         boundary tile in sight and in fog (r, g, b); a new array whenever they change, or null while the ground
	 *         has no fog of war
	 */
	float[] bindGroundFog(int fogOfWarMapUnit);

	/** The fog darkens a model there as much as the ground. */
	int DARKENED = 1;
	/** The fog gives a model there the colours of objects. */
	int COLOURED = 2;
	/** The same on one of the dark tiles at the edge of the ground. */
	int COLOURED_ON_BOUNDARY = 3;
	/** {@link #DARKENED} on one of the dark tiles at the edge of the ground, which are dark in sight as well. */
	int DARKENED_ON_BOUNDARY = 4;

	/** Which of these it is for a model at a world position. */
	int groundFogMode(float x, float y);
}
