package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.WebGL;

/** The programs that bring the world onto the screen are compiled before the first picture, each once. */
class WorldPicturePreparedTest {
	private int compiled;
	private Runnable restore;

	@BeforeEach
	void setUp() {
		this.restore = new NoDrawing() {
			@Override
			public void glCompileShader(final int shader) {
				WorldPicturePreparedTest.this.compiled++;
			}
		}.install();
	}

	@AfterEach
	void tearDown() {
		this.restore.run();
	}

	/** Its textures need the native library; the programs do not need them. */
	private static WebGL webGL() {
		final WebGL webGL = TestObjects.allocate(WebGL.class);
		webGL.gl = Gdx.gl;
		webGL.shaderPrograms = new HashMap<>();
		return webGL;
	}

	private void draw(final RenderScaler scaler, final WebGL webGL, final float scale, final boolean hdr) {
		final Rectangle world = new Rectangle(0, 0, 600, 600);
		assertTrue(scaler.begin(600, 600, scale, hdr));
		scaler.end(webGL, world, scale);
	}

	private void check(final float scale, final boolean hdr) {
		final RenderScaler scaler = new RenderScaler();
		scaler.setSharpen(0.5f);
		final WebGL webGL = webGL();
		scaler.prepare(webGL, scale, hdr);
		final int ahead = this.compiled;
		assertTrue(ahead > 0);
		draw(scaler, webGL, scale, hdr);
		assertEquals(ahead, this.compiled, "nothing is compiled with the first picture");
	}

	@Test
	void sharpenedPicture() {
		check(0.7f, false);
	}

	@Test
	void halfFloatPicture() {
		check(1f, true);
	}

	@Test
	void sharpenedHalfFloatPicture() {
		check(0.7f, true);
	}
}
