package com.etheller.warsmash.viewer5.handlers.w3x.save;

/**
 * For a class that writes some of its saved fields only when they are asked for.
 */
public interface SavedPending {
	/** Called right before the object's fields are saved. */
	void beforeSave();
}
