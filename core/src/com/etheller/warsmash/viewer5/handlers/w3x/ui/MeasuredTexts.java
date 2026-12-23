package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import com.badlogic.gdx.graphics.g2d.BitmapFont;

/**
 * What was measured of the texts of a board for its last layout: a script changes a cell or two at a time, and the
 * board is laid out as a whole each time.
 */
final class MeasuredTexts<V> {
	private static final class Key {
		private final String text;
		private final BitmapFont font;
		private final float width;

		private Key(final String text, final BitmapFont font, final float width) {
			this.text = text;
			this.font = font;
			this.width = width;
		}

		@Override
		public int hashCode() {
			return (this.text.hashCode() * 31) + Float.floatToIntBits(this.width);
		}

		@Override
		public boolean equals(final Object other) {
			return (other instanceof Key) && (this.font == ((Key) other).font)
					&& (Float.compare(this.width, ((Key) other).width) == 0) && this.text.equals(((Key) other).text);
		}
	}

	private Map<Key, V> last = new HashMap<>();
	private Map<Key, V> now = new HashMap<>();

	/** A new layout begins: what the one before the last had and the last did not is forgotten. */
	void beginLayout() {
		final Map<Key, V> spare = this.last;
		this.last = this.now;
		this.now = spare;
		spare.clear();
	}

	V get(final String text, final BitmapFont font, final float width, final Function<String, V> measure) {
		final Key key = new Key(text, font, width);
		V value = this.now.get(key);
		if (value == null) {
			value = this.last.get(key);
			if (value == null) {
				value = measure.apply(text);
			}
			this.now.put(key, value);
		}
		return value;
	}
}
