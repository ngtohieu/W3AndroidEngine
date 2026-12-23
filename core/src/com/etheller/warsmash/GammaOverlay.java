package com.etheller.warsmash;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.GLOnlyTextureData;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.parsers.fdf.frames.FadingSpriteBatch;
import com.etheller.warsmash.util.GraphicsContext;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * Brightness as a display gamma over the finished frame: black and white stay where they are and only the tones between
 * move, as with a monitor's gamma ramp, which Android does not offer a game. A gain blended over the frame would be
 * free, but it clips every lit surface to white. The frame is copied once into a texture and drawn back through the
 * curve, only while the setting is off its neutral middle.
 */
final class GammaOverlay {
	/**
	 * The gamma at either end of the slider: the middle tone 0.5 goes to about 0.59 at the bright end and 0.41 at the
	 * dark one. A gamma lifts the dark tones more than a gain, so a stronger end washes out the night and the shadows.
	 */
	private static final float MAX_GAMMA = 1.3f;
	private static final Matrix4 PROJECTION = new Matrix4().setToOrtho2D(0, 0, 1, 1);
	private static final String VERTEX = "attribute vec4 " + ShaderProgram.POSITION_ATTRIBUTE + ";\n" //
			+ "attribute vec2 " + ShaderProgram.TEXCOORD_ATTRIBUTE + "0;\n" //
			+ "uniform mat4 u_projTrans;\n" //
			+ "varying vec2 v_texCoords;\n" //
			+ "void main() {\n" //
			+ "  v_texCoords = " + ShaderProgram.TEXCOORD_ATTRIBUTE + "0;\n" //
			+ "  gl_Position = u_projTrans * " + ShaderProgram.POSITION_ATTRIBUTE + ";\n" //
			+ "}\n";
	private static final String FRAGMENT = "#ifdef GL_ES\n" //
			+ "precision mediump float;\n" //
			+ "#endif\n" //
			+ FadingSpriteBatch.COORDS //
			+ "varying COORDS vec2 v_texCoords;\n" //
			+ "uniform sampler2D u_texture;\n" //
			+ "uniform float u_power;\n" //
			+ "void main() {\n" //
			+ "  vec3 c = texture2D(u_texture, v_texCoords).rgb;\n" //
			+ "  gl_FragColor = vec4(pow(max(c, vec3(0.000001)), vec3(u_power)), 1.0);\n" //
			+ "}\n";
	private static Texture frame;
	private static ShaderProgram shader;
	private static boolean shaderFailed;
	// A finished game activity takes its GL context along, and with it the texture; the next one makes its own.
	private static Object context;
	private static int generation;

	private GammaOverlay() {
	}

	/**
	 * Runs inside {@link GraphicsContext#disposeLost}, where the new context leaves the delete of a name it did not
	 * make alone.
	 */
	static void disposeLost() {
		final Texture lostFrame = frame;
		final ShaderProgram lostShader = shader;
		frame = null;
		shader = null;
		context = null;
		if (lostFrame != null) {
			lostFrame.dispose();
		}
		if (lostShader != null) {
			lostShader.dispose();
		}
	}

	/** The power each colour is raised to for a slider value: 1 in the middle, below 1 brighter, above 1 darker. */
	static float power(final int brightness) {
		final float amount = (brightness - GameOptions.NEUTRAL_GAMMA) / (float) GameOptions.NEUTRAL_GAMMA;
		return (float) Math.pow(MAX_GAMMA, -Math.max(-1f, Math.min(1f, amount)));
	}

	static void render(final SpriteBatch batch) {
		final int brightness = GameOptions.get().getGamma();
		if ((brightness == GameOptions.NEUTRAL_GAMMA) || shaderFailed) {
			return;
		}
		final int width = Gdx.graphics.getBackBufferWidth();
		final int height = Gdx.graphics.getBackBufferHeight();
		if ((width <= 0) || (height <= 0)) {
			return;
		}
		if ((context != Gdx.app) || (generation != GraphicsContext.generation())) {
			// The old context's objects went with it; a delete here would hit names the new context gave out.
			frame = null;
			shader = null;
			context = Gdx.app;
			generation = GraphicsContext.generation();
		}
		if (shader == null) {
			final ShaderProgram made = new ShaderProgram(VERTEX, FRAGMENT);
			if (!made.isCompiled()) {
				Log.error("The brightness shader does not compile: " + made.getLog());
				made.dispose();
				shaderFailed = true;
				return;
			}
			shader = made;
		}
		if ((frame == null) || (frame.getWidth() != width) || (frame.getHeight() != height)) {
			if (frame != null) {
				frame.dispose();
			}
			// RGB, as a copy into a format with alpha fails from a screen without it.
			frame = new Texture(new GLOnlyTextureData(width, height, 0, GL20.GL_RGB, GL20.GL_RGB, GL20.GL_UNSIGNED_BYTE));
			frame.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
		}
		final boolean scissor = Gdx.gl.glIsEnabled(GL20.GL_SCISSOR_TEST);
		Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
		Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
		Gdx.gl.glViewport(0, 0, width, height);
		frame.bind();
		Gdx.gl.glCopyTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
		batch.setShader(shader);
		batch.setProjectionMatrix(PROJECTION);
		batch.setColor(1, 1, 1, 1);
		batch.disableBlending();
		batch.begin();
		shader.setUniformf("u_power", power(brightness));
		batch.draw(frame, 0, 0, 1, 1, 0, 0, 1, 1);
		batch.end();
		batch.enableBlending();
		batch.setShader(null);
		batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		if (scissor) {
			Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
		}
	}
}
