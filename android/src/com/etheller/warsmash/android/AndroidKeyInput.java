package com.etheller.warsmash.android;

import android.content.Context;
import android.os.SystemClock;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.View;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.DefaultAndroidInput;
import com.etheller.warsmash.input.KeyTyping;
import com.etheller.warsmash.input.ReleaseTypesNothing;

/**
 * libGDX types the letter of a key when the key is let go: two keys pressed one shortly after the other change places,
 * a capital whose Shift is up first is a small letter, a held key types once and an accent never meets its letter. Here
 * the press types, as on a PC.
 */
final class AndroidKeyInput extends DefaultAndroidInput {
	private final KeyTyping typing = new KeyTyping(KeyCharacterMap::getDeadChar);
	private InputProcessor processor;

	AndroidKeyInput(final Application activity, final Context context, final View view,
			final AndroidApplicationConfiguration config) {
		super(activity, context, view, config);
	}

	@Override
	public void setInputProcessor(final InputProcessor processor) {
		this.processor = processor;
		super.setInputProcessor(processor == null ? null : new ReleaseTypesNothing(processor));
	}

	@Override
	public InputProcessor getInputProcessor() {
		return this.processor;
	}

	@Override
	@SuppressWarnings("deprecation")
	public boolean onKey(final View view, final int keyCode, final KeyEvent event) {
		final boolean caught = super.onKey(view, keyCode, event);
		if (event.getAction() == KeyEvent.ACTION_DOWN) {
			final int character = keyCode == KeyEvent.KEYCODE_DEL ? '\b' : event.getUnicodeChar();
			final String text = this.typing.press(character & KeyCharacterMap.COMBINING_ACCENT_MASK,
					(character & KeyCharacterMap.COMBINING_ACCENT) != 0, event.getRepeatCount() > 0);
			if (!text.isEmpty()) {
				super.onKey(view, KeyEvent.KEYCODE_UNKNOWN,
						new KeyEvent(SystemClock.uptimeMillis(), text, event.getDeviceId(), event.getFlags()));
			}
		}
		return caught;
	}
}
