package com.etheller.warsmash.viewer5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Stretches the world drawn below the screen's size over the world's rectangle and sharpens it in the same pass. Each
 * pixel is pushed away from its four neighbours one source texel apart, by less where they already differ a lot, so
 * edges the stretch softened come back without the halos of a fixed sharpen. {@link HdrResolve} does the same in its
 * last pass.
 */
final class SharpenPass {
	/**
	 * The sharpen of one pixel from its four neighbours, in display colours. The weight of the neighbours follows from
	 * how far the darkest and brightest of the five are from black and white, which keeps it small on strong edges.
	 */
	static final String SHARPEN_FUNCTION = "    vec3 sharpen(vec3 c, vec3 n, vec3 s, vec3 w, vec3 e, float peak) {\r\n" + //
			"      vec3 low = min(c, min(min(n, s), min(w, e)));\r\n" + //
			"      vec3 high = max(c, max(max(n, s), max(w, e)));\r\n" + //
			"      vec3 amount = sqrt(clamp(min(low, 1.0 - high) / max(high, vec3(0.0001)), 0.0, 1.0));\r\n" + //
			"      vec3 weight = amount * peak;\r\n" + //
			"      return clamp((c + (n + s + w + e) * weight) / (1.0 + 4.0 * weight), 0.0, 1.0);\r\n" + //
			"    }\r\n";

	private static final String VERTEX = "    attribute vec2 a_position;\r\n" + //
			"    uniform vec4 u_uvRect;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    void main() {\r\n" + //
			"      v_uv = mix(u_uvRect.xy, u_uvRect.zw, a_position * 0.5 + 0.5);\r\n" + //
			"      gl_Position = vec4(a_position, 0.0, 1.0);\r\n" + //
			"    }";

	private static final String FRAGMENT = "    uniform sampler2D u_scene;\r\n" + //
			"    uniform vec2 u_texel;\r\n" + //
			"    uniform float u_peak;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			SHARPEN_FUNCTION + //
			"    vec3 at(vec2 offset) {\r\n" + //
			"      return texture2D(u_scene, v_uv + offset).rgb;\r\n" + //
			"    }\r\n" + //
			"    void main() {\r\n" + //
			"      gl_FragColor = vec4(sharpen(at(vec2(0.0)), at(vec2(0.0, u_texel.y)), at(vec2(0.0, -u_texel.y)),\r\n" + //
			"          at(vec2(-u_texel.x, 0.0)), at(vec2(u_texel.x, 0.0)), u_peak), 1.0);\r\n" + //
			"    }";

	private ShaderProgram shader;
	private int quadBuffer;
	/** The GL the buffer was made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;

	/**
	 * The weight of the neighbours at a strength from 0 (off) to 1; negative, as the neighbours are taken away. The
	 * strongest still keeps the pixel's own colour above the four neighbours together.
	 */
	static float peak(final float strength) {
		return -1f / (8f - (3f * Math.max(0f, Math.min(1f, strength))));
	}

	void draw(final WebGL webGL, final int sceneTexture, final int width, final int height, final Rectangle world,
			final float scale, final float strength) {
		final GL30 gl = Gdx.gl30;
		prepare(webGL);
		final boolean blend = gl.glIsEnabled(GL20.GL_BLEND);
		final boolean cull = gl.glIsEnabled(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glDisable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(false);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_BLEND);
		gl.glColorMask(true, true, true, true);
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);

		final int sourceX = Scene.scaled(world.x, scale);
		final int sourceY = Scene.scaled(world.y, scale);
		final int sourceWidth = Math.max(1, Scene.scaled(world.width, scale));
		final int sourceHeight = Math.max(1, Scene.scaled(world.height, scale));
		gl.glViewport((int) world.x, (int) world.y, (int) world.width, (int) world.height);
		webGL.useShaderProgram(this.shader);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, sceneTexture);
		this.shader.setUniformi("u_scene", 0);
		this.shader.setUniformf("u_texel", 1f / width, 1f / height);
		this.shader.setUniformf("u_peak", peak(strength));
		this.shader.setUniformf("u_uvRect", (float) sourceX / width, (float) sourceY / height,
				(float) (sourceX + sourceWidth) / width, (float) (sourceY + sourceHeight) / height);
		this.shader.setVertexAttribute("a_position", 2, GL20.GL_FLOAT, false, 0, 0);
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);

		gl.glEnable(GL20.GL_SCISSOR_TEST);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(true);
		if (blend) {
			gl.glEnable(GL20.GL_BLEND);
		}
		if (cull) {
			gl.glEnable(GL20.GL_CULL_FACE);
		}
	}

	/** Compiles the program; before the first picture the loading screen does it. */
	void prepare(final WebGL webGL) {
		if (this.shader != null) {
			return;
		}
		final GL30 gl = Gdx.gl30;
		this.gl = gl;
		this.shader = webGL.createShaderProgram(VERTEX, FRAGMENT);
		this.quadBuffer = gl.glGenBuffer();
		final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
		quad.put(new float[] { -1, -1, 1, -1, -1, 1, 1, 1 }).flip();
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
		gl.glBufferData(GL20.GL_ARRAY_BUFFER, 32, quad, GL20.GL_STATIC_DRAW);
	}

	void dispose() {
		if (this.quadBuffer != 0) {
			this.gl.glDeleteBuffer(this.quadBuffer);
			this.quadBuffer = 0;
		}
	}
}
