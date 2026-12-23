package com.etheller.interpreter.ast.util;

/** Held by a destroyed handle that script references still point at: whoever waits for the last of them to go. */
public interface HandleWait {
	/** The last reference went, or a local variable kept the handle's id for good. */
	void referencesChanged();
}
