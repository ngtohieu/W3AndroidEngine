package com.etheller.warsmash.viewer5;

/**
 * Something that stands still in the world and has no model instance until the cell of the scene it stands in first
 * comes into view: an instance costs many times what the place of a doodad does, and most of a large map is never seen.
 */
public interface UnmadeInstance {
	/** Makes the instance and puts it into the scene; nothing if it has been made already. */
	void makeInstance();

	/** The model it is an instance of was built, so that its size is known now. */
	void modelBuilt();
}
