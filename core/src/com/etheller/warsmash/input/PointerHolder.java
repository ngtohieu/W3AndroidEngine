package com.etheller.warsmash.input;

import com.badlogic.gdx.Gdx;

/** A platform with its own way of keeping the mouse inside the game; elsewhere libGDX's caught cursor is used. */
public interface PointerHolder {
	void holdPointer(boolean held);

	boolean isPointerHeld();

	static void hold(final boolean held) {
		if (Gdx.app instanceof PointerHolder) {
			((PointerHolder) Gdx.app).holdPointer(held);
		}
		else {
			Gdx.input.setCursorCatched(held);
		}
	}

	static boolean held() {
		return Gdx.app instanceof PointerHolder ? ((PointerHolder) Gdx.app).isPointerHeld()
				: Gdx.input.isCursorCatched();
	}
}
