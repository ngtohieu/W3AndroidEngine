package com.etheller.interpreter.ast.util;

/**
 * A handle whose object left the game or was destroyed: a native that takes it as a typed argument reads it as a null
 * handle, as in the original game.
 */
public interface GoneFromGame {
	boolean isGoneFromGame();
}
