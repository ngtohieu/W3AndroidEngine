package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.lang.reflect.Field;
import java.util.HashMap;

import com.etheller.warsmash.testing.TestObjects;

/** The game's options as they come, in the place of the profile's until this is closed. */
final class OwnOptions implements AutoCloseable {
	private final Field current;
	private final Object before;

	OwnOptions() {
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>());
		try {
			this.current = GameOptions.class.getDeclaredField("current");
			this.current.setAccessible(true);
			this.before = this.current.get(null);
			this.current.set(null, options);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public void close() {
		try {
			this.current.set(null, this.before);
		}
		catch (final IllegalAccessException e) {
			throw new AssertionError(e);
		}
	}
}
