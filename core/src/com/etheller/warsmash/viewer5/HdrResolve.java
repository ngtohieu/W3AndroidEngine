package com.etheller.warsmash.viewer5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Turns the half float picture of the world into the screen picture of the Reforged graphics: the exposure, the film
 * curve, and a glow around what is brighter than the threshold. The glow is taken from the light of the picture at a
 * quarter of its size, blurred in two passes, and laid over the light in the last pass, before the tone curve.
 */
final class HdrResolve {
	/**
	 * Scales the light before the curve. The world is drawn in display colours, whose 2.2 power is the light; at this
	 * value the curve leaves the mean brightness of a lit map where it was without HDR.
	 */
	private static final float EXPOSURE = 1f;
	/**
	 * The light above which a colour glows, by its luminance; what is above it, colour by colour, is what glows. This is
	 * the light of a display brightness of 0.8.
	 */
	private static final float BLOOM_THRESHOLD = 0.6f;
	private static final float BLOOM_INTENSITY = 0.8f;
	private static final float BASE_INTENSITY = 1f;
	private static final float BLOOM_SATURATION = 1f;
	private static final float BASE_SATURATION = 1f;
	private static final int BLOOM_DIVISOR = 4;

	private static final String VERTEX = "    attribute vec2 a_position;\r\n" + //
			"    uniform vec4 u_uvRect;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    void main() {\r\n" + //
			"      v_uv = mix(u_uvRect.xy, u_uvRect.zw, a_position * 0.5 + 0.5);\r\n" + //
			"      gl_Position = vec4(a_position, 0.0, 1.0);\r\n" + //
			"    }";

	/**
	 * The light of a display colour of the world: the cube that follows the 2.2 power curve of the display to within
	 * a fraction of a step and costs less than the power itself.
	 */
	private static final String TO_LIGHT = "    vec3 toLight(vec3 c) {\r\n" + //
			"      return ((0.305306 * c + 0.682171) * c + 0.012523) * c;\r\n" + //
			"    }\r\n";

	private static final String EXTRACT_FRAGMENT = "    uniform sampler2D u_scene;\r\n" + //
			"    uniform vec2 u_texel;\r\n" + //
			"    uniform float u_threshold;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			TO_LIGHT + //
			"    vec3 bright(vec2 offset) {\r\n" + //
			"      vec3 c = toLight(min(max(texture2D(u_scene, v_uv + offset).rgb, 0.0), 64.0));\r\n" + //
			"      float luma = dot(c, vec3(0.30, 0.59, 0.11));\r\n" + //
			"      return luma > u_threshold ? clamp(c - u_threshold, 0.0, 1.0) : vec3(0.0);\r\n" + //
			"    }\r\n" + //
			"    void main() {\r\n" + //
			"      vec3 sum = bright(vec2(-u_texel.x, -u_texel.y)) + bright(vec2(u_texel.x, -u_texel.y))\r\n" + //
			"          + bright(vec2(-u_texel.x, u_texel.y)) + bright(u_texel);\r\n" + //
			"      gl_FragColor = vec4(sum * 0.25, 1.0);\r\n" + //
			"    }";

	private static final String BLUR_FRAGMENT = "    uniform sampler2D u_source;\r\n" + //
			"    uniform vec2 u_step;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    void main() {\r\n" + //
			"      vec3 sum = texture2D(u_source, v_uv).rgb * 0.2270270270;\r\n" + //
			"      sum += (texture2D(u_source, v_uv + u_step * 1.3846153846).rgb\r\n" + //
			"          + texture2D(u_source, v_uv - u_step * 1.3846153846).rgb) * 0.3162162162;\r\n" + //
			"      sum += (texture2D(u_source, v_uv + u_step * 3.2307692308).rgb\r\n" + //
			"          + texture2D(u_source, v_uv - u_step * 3.2307692308).rgb) * 0.0702702703;\r\n" + //
			"      gl_FragColor = vec4(sum, 1.0);\r\n" + //
			"    }";

	private static final String RESOLVE_HEAD = "    uniform sampler2D u_scene;\r\n" + //
			"    uniform sampler2D u_bloom;\r\n" + //
			"    uniform float u_exposure;\r\n" + //
			"    uniform vec4 u_mix;\r\n" + //
			"    uniform vec2 u_texel;\r\n" + //
			"    uniform float u_peak;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			TO_LIGHT + //
			// The glow is laid over the light of the picture before the tone curve, which then takes both; the curve's
			// result is light as well and goes back to display colours last.
			"    vec3 display(vec2 offset, vec3 glow) {\r\n" + //
			"      vec3 base = toLight(min(max(texture2D(u_scene, v_uv + offset).rgb, 0.0), 64.0));\r\n" + //
			"      base = mix(vec3(dot(base, vec3(0.30, 0.59, 0.11))), base, u_mix.w) * u_mix.y;\r\n" + //
			"      vec3 light = (base * (1.0 - clamp(glow, 0.0, 1.0)) + glow) * u_exposure;\r\n" + //
			"      vec3 curve = clamp(light * (2.51 * light + 0.03) / (light * (2.43 * light + 0.59) + 0.14), 0.0, 1.0);\r\n" + //
			"      return pow(curve, vec3(1.0 / 2.2));\r\n" + //
			"    }\r\n" + //
			"    vec3 glowHere() {\r\n" + //
			"      vec3 glow = texture2D(u_bloom, v_uv).rgb;\r\n" + //
			"      return mix(vec3(dot(glow, vec3(0.30, 0.59, 0.11))), glow, u_mix.z) * u_mix.x;\r\n" + //
			"    }\r\n";

	private static final String RESOLVE_PLAIN = "    void main() {\r\n" + //
			"      vec3 base = display(vec2(0.0), glowHere());\r\n";

	/**
	 * The picture drawn below the screen's size is sharpened after the tone curve, where the sharpen's limits hold; the
	 * glow is too soft to change between neighbours, so all five take the one of the middle.
	 */
	private static final String RESOLVE_SHARPENED = SharpenPass.SHARPEN_FUNCTION + //
			"    void main() {\r\n" + //
			"      vec3 glow = glowHere();\r\n" + //
			"      vec3 base = sharpen(display(vec2(0.0), glow), display(vec2(0.0, u_texel.y), glow),\r\n" + //
			"          display(vec2(0.0, -u_texel.y), glow), display(vec2(-u_texel.x, 0.0), glow),\r\n" + //
			"          display(vec2(u_texel.x, 0.0), glow), u_peak);\r\n";

	private static final String RESOLVE_TAIL = "      gl_FragColor = vec4(clamp(base, 0.0, 1.0), 1.0);\r\n" + //
			"    }";

	private ShaderProgram extractShader;
	private ShaderProgram blurShader;
	private ShaderProgram resolveShader;
	private ShaderProgram sharpenedShader;
	private int quadBuffer;
	/** The GL these were made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;
	private int bloomWidth;
	private int bloomHeight;
	private final int[] bloomTexture = new int[2];
	private final int[] bloomFramebuffer = new int[2];
	private boolean bloomFailed;

	/** @param sharpen the strength of the sharpen, from 0 (none) to 1, for a picture drawn below the screen's size */
	void draw(final WebGL webGL, final int sceneTexture, final int width, final int height, final Rectangle world,
			final float scale, final float sharpen) {
		final GL30 gl = Gdx.gl30;
		prepare(webGL, sharpen > 0);
		final boolean blend = gl.glIsEnabled(GL20.GL_BLEND);
		final boolean cull = gl.glIsEnabled(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glDisable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(false);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_BLEND);
		gl.glColorMask(true, true, true, true);
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
		final boolean bloom = BLOOM_INTENSITY > 0 && prepareBloom(gl, width, height);
		if (bloom) {
			bloomPasses(webGL, gl, sceneTexture, width, height);
		}

		final int sourceX = Scene.scaled(world.x, scale);
		final int sourceY = Scene.scaled(world.y, scale);
		final int sourceWidth = Math.max(1, Scene.scaled(world.width, scale));
		final int sourceHeight = Math.max(1, Scene.scaled(world.height, scale));
		gl.glViewport((int) world.x, (int) world.y, (int) world.width, (int) world.height);
		final ShaderProgram resolve = sharpen > 0 ? this.sharpenedShader : this.resolveShader;
		webGL.useShaderProgram(resolve);
		gl.glActiveTexture(GL20.GL_TEXTURE1);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, bloom ? this.bloomTexture[0] : sceneTexture);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, sceneTexture);
		resolve.setUniformi("u_scene", 0);
		resolve.setUniformi("u_bloom", 1);
		resolve.setUniformf("u_exposure", EXPOSURE);
		resolve.setUniformf("u_mix", bloom ? BLOOM_INTENSITY : 0f, BASE_INTENSITY, BLOOM_SATURATION,
				BASE_SATURATION);
		if (sharpen > 0) {
			resolve.setUniformf("u_texel", 1f / width, 1f / height);
			resolve.setUniformf("u_peak", SharpenPass.peak(sharpen));
		}
		resolve.setUniformf("u_uvRect", (float) sourceX / width, (float) sourceY / height,
				(float) (sourceX + sourceWidth) / width, (float) (sourceY + sourceHeight) / height);
		quad(resolve);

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

	private void bloomPasses(final WebGL webGL, final GL30 gl, final int sceneTexture, final int width,
			final int height) {
		gl.glViewport(0, 0, this.bloomWidth, this.bloomHeight);
		webGL.useShaderProgram(this.extractShader);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.bloomFramebuffer[0]);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, sceneTexture);
		this.extractShader.setUniformi("u_scene", 0);
		this.extractShader.setUniformf("u_texel", 1f / width, 1f / height);
		this.extractShader.setUniformf("u_threshold", BLOOM_THRESHOLD);
		this.extractShader.setUniformf("u_uvRect", 0f, 0f, 1f, 1f);
		quad(this.extractShader);

		webGL.useShaderProgram(this.blurShader);
		this.blurShader.setUniformi("u_source", 0);
		this.blurShader.setUniformf("u_uvRect", 0f, 0f, 1f, 1f);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.bloomFramebuffer[1]);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.bloomTexture[0]);
		this.blurShader.setUniformf("u_step", 1f / this.bloomWidth, 0f);
		quad(this.blurShader);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.bloomFramebuffer[0]);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.bloomTexture[1]);
		this.blurShader.setUniformf("u_step", 0f, 1f / this.bloomHeight);
		quad(this.blurShader);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
	}

	private void quad(final ShaderProgram program) {
		program.setVertexAttribute("a_position", 2, GL20.GL_FLOAT, false, 0, 0);
		PerfStats.draw();
		Gdx.gl30.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);
	}

	/** Compiles the programs; before the first picture the loading screen does it. */
	void prepare(final WebGL webGL, final boolean sharpened) {
		if (sharpened && (this.sharpenedShader == null)) {
			this.sharpenedShader = webGL.createShaderProgram(VERTEX, RESOLVE_HEAD + RESOLVE_SHARPENED + RESOLVE_TAIL);
		}
		if (!sharpened && (this.resolveShader == null)) {
			this.resolveShader = webGL.createShaderProgram(VERTEX, RESOLVE_HEAD + RESOLVE_PLAIN + RESOLVE_TAIL);
		}
		if (this.extractShader != null) {
			return;
		}
		final GL30 gl = Gdx.gl30;
		this.gl = gl;
		this.extractShader = webGL.createShaderProgram(VERTEX, EXTRACT_FRAGMENT);
		this.blurShader = webGL.createShaderProgram(VERTEX, BLUR_FRAGMENT);
		this.quadBuffer = gl.glGenBuffer();
		final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
		quad.put(new float[] { -1, -1, 1, -1, -1, 1, 1, 1 }).flip();
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
		gl.glBufferData(GL20.GL_ARRAY_BUFFER, 32, quad, GL20.GL_STATIC_DRAW);
	}

	/** Makes the two blur targets for the picture's size; false when the device cannot, which leaves the picture without glow. */
	private boolean prepareBloom(final GL30 gl, final int width, final int height) {
		if (this.bloomFailed) {
			return false;
		}
		final int wanted = Math.max(1, width / BLOOM_DIVISOR);
		final int wantedHeight = Math.max(1, height / BLOOM_DIVISOR);
		if ((this.bloomTexture[0] != 0) && (wanted == this.bloomWidth) && (wantedHeight == this.bloomHeight)) {
			return true;
		}
		disposeBloom();
		for (int i = 0; i < 2; i++) {
			this.bloomTexture[i] = gl.glGenTexture();
			gl.glBindTexture(GL20.GL_TEXTURE_2D, this.bloomTexture[i]);
			gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGBA, wanted, wantedHeight, 0, GL20.GL_RGBA,
					GL20.GL_UNSIGNED_BYTE, null);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
			this.bloomFramebuffer[i] = gl.glGenFramebuffer();
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.bloomFramebuffer[i]);
			gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D,
					this.bloomTexture[i], 0);
			final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
			if (status != GL20.GL_FRAMEBUFFER_COMPLETE) {
				gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
				Log.error("The glow target is incomplete (" + status + "); drawing without glow");
				disposeBloom();
				this.bloomFailed = true;
				return false;
			}
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
		this.bloomWidth = wanted;
		this.bloomHeight = wantedHeight;
		return true;
	}

	private void disposeBloom() {
		final GL30 gl = this.gl;
		for (int i = 0; i < 2; i++) {
			if (this.bloomFramebuffer[i] != 0) {
				gl.glDeleteFramebuffer(this.bloomFramebuffer[i]);
			}
			if (this.bloomTexture[i] != 0) {
				gl.glDeleteTexture(this.bloomTexture[i]);
			}
			this.bloomFramebuffer[i] = 0;
			this.bloomTexture[i] = 0;
		}
		this.bloomWidth = 0;
		this.bloomHeight = 0;
	}

	void dispose() {
		disposeBloom();
		if (this.quadBuffer != 0) {
			this.gl.glDeleteBuffer(this.quadBuffer);
			this.quadBuffer = 0;
		}
	}
}
