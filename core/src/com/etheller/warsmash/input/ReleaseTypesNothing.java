package com.etheller.warsmash.input;

import com.badlogic.gdx.InputProcessor;

/**
 * libGDX on Android tells what a key types right after the key's release, always. That letter is left out here, since
 * the press has typed it already (see {@link KeyTyping}); as for a key that types nothing, 0 comes in its place.
 */
public final class ReleaseTypesNothing implements InputProcessor {
	private final InputProcessor processor;
	private boolean released;

	public ReleaseTypesNothing(final InputProcessor processor) {
		this.processor = processor;
	}

	@Override
	public boolean keyDown(final int keycode) {
		return this.processor.keyDown(keycode);
	}

	@Override
	public boolean keyUp(final int keycode) {
		this.released = true;
		return this.processor.keyUp(keycode);
	}

	@Override
	public boolean keyTyped(final char character) {
		final boolean ofRelease = this.released;
		this.released = false;
		return this.processor.keyTyped(ofRelease ? 0 : character);
	}

	@Override
	public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
		return this.processor.touchDown(screenX, screenY, pointer, button);
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
		return this.processor.touchUp(screenX, screenY, pointer, button);
	}

	@Override
	public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
		return this.processor.touchCancelled(screenX, screenY, pointer, button);
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
		return this.processor.touchDragged(screenX, screenY, pointer);
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY) {
		return this.processor.mouseMoved(screenX, screenY);
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		return this.processor.scrolled(amountX, amountY);
	}
}
