package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public interface WarsmashBaseUI {
	void main();

	void update(float deltaTime);

	void render(SpriteBatch batch, GlyphLayout glyphLayout);

	/** Whether {@link #renderCineFilter} has anything to draw. */
	default boolean isCineFilterShown() {
		return false;
	}

	/** Draws the cinematic filter, over the world and under the portrait and all of the interface. */
	default void renderCineFilter(final SpriteBatch batch) {
	}

	/**
	 * Draws the frames over the minimap (the map's own windows, the multiboard), in a layer above the 3D models of the
	 * console under them.
	 */
	default void renderUpper(final SpriteBatch batch, final GlyphLayout glyphLayout) {
	}

	/**
	 * Draws the modal dialogs, in a layer above the interface's 3D models.
	 */
	default void renderModal(final SpriteBatch batch, final GlyphLayout glyphLayout) {
	}

	void dispose();

	void resize(int width, int height);

	boolean keyDown(int keycode);

	boolean keyUp(int keycode);

	/** Presses a key that no keyboard has: no letter follows it. */
	default void tapKey(final int keycode) {
		keyDown(keycode);
		keyUp(keycode);
	}

	boolean touchDown(int screenX, int screenY, float worldScreenY, int button);

	boolean touchUp(int screenX, int screenY, float worldScreenY, int button);

	boolean touchDragged(int screenX, int screenY, float worldScreenY, int pointer);

	boolean mouseMoved(int screenX, int screenY, float worldScreenY);

	boolean scrolled(float amountX, float amountY);

	void gameClosed();

}
