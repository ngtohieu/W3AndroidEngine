package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;

class ArenaLockMarkerTest {
	/** Writes down each picture with the way it is laid over what is there. */
	private static final class BlendLog extends SpriteBatch {
		private List<String> drawn;
		private int destination;

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
			this.drawn.add((this.destination == GL20.GL_ONE ? "light " : "picture ") + x + "," + y + " " + width);
		}

		@Override
		public void setBlendFunction(final int source, final int destination) {
			this.destination = destination;
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}
	}

	private static List<String> drawn(final Boolean bright) {
		final BlendLog batch = TestObjects.allocate(BlendLog.class);
		batch.drawn = new ArrayList<>();
		batch.destination = GL20.GL_ONE_MINUS_SRC_ALPHA;
		final SimpleFrame bar = new SimpleFrame("bar", null);
		final ArenaLockMarker marker = new ArenaLockMarker(bar);
		TestObjects.set(marker, "white", TestObjects.allocate(Texture.class));
		marker.markCursor(bar, bar, bar, TestObjects.allocate(Texture.class), 100, 200, 30);
		if (bright != null) {
			marker.setBright(bright);
		}
		marker.internalRender(batch, null, null);
		assertEquals(GL20.GL_ONE_MINUS_SRC_ALPHA, batch.destination, "what is drawn next is laid over as before");
		return batch.drawn;
	}

	@Test
	void theMarkIsDrawnOnceUnlessThePlayerWantsItBright() {
		assertEquals(Collections.singletonList("picture 70.0,170.0 60.0"), drawn(null));
		assertEquals(drawn(null), drawn(false));
		assertEquals(Arrays.asList("picture 70.0,170.0 60.0", "light 70.0,170.0 60.0"), drawn(true));
	}
}
