package com.etheller.warsmash.viewer5.gl;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.Texture;

/**
 * This needs a rename. Just a ripoff of ghostwolf's wrapper utility class, it's
 * a utility, not a webgl
 */
public class WebGL {
	private static final Pattern DESKTOP_VERSION = Pattern.compile("^\\s*#version\\s+(\\d+)[^\\n]*\\n");
	private static final Pattern EXTENSIONS = Pattern.compile("^(\\s*#if[^\\n]*\\n(\\s*#extension[^\\n]*\\n)+\\s*#endif[^\\n]*\\n)+");
	// Shared snippets such as the light system use texture2D in both GLSL 1.x and
	// 3.x shaders; ES 3.00 only has texture.
	private static final String ES3_SAMPLER_PRECISION = "precision highp sampler2DArray;\nprecision highp usampler2D;\n"
			+ "precision highp isampler2D;\nprecision highp sampler2DShadow;\n#define texture2D texture\n";
	public GL20 gl;
	public Map<Integer, ShaderProgram> shaderPrograms;
	public ShaderProgram currentShaderProgram;
	/** The program whose vertex attributes are enabled in the vertex array object that all programs share. */
	private ShaderProgram arraysOf;
	public String floatPrecision;
	public final com.badlogic.gdx.graphics.Texture emptyTexture;
	/** Stands for a texture that is not uploaded yet, so what uses it draws nothing. */
	private final com.badlogic.gdx.graphics.Texture transparentTexture;
	/** Stand in for a normal map and an ORM map that could not be read, made when first needed. */
	/** What a layer takes in place of a texture there is no file for or none that can be read. */
	public enum StandIn {
		/** The grey that an unreadable colour map shows; for a layer that doubles what is below, no change of it. */
		GREY(0x808080FF),
		/** For a layer that tints what is below or the colour map: leaves it as it is. */
		WHITE(0xFFFFFFFF),
		/** For what is added as light, or mirrored: nothing. */
		BLACK(0x000000FF),
		/** Leaves the surface flat. */
		NORMAL(0x8080FFFF),
		/** A rough, unoccluded, non-metal surface with no team colour. */
		ORM(0xFFCC0000);

		private final int rgba8888;

		StandIn(final int rgba8888) {
			this.rgba8888 = rgba8888;
		}
	}

	private final com.badlogic.gdx.graphics.Texture[] standIns = new com.badlogic.gdx.graphics.Texture[StandIn
			.values().length];
	public ANGLEInstancedArrays instancedArrays;

	public WebGL(final GL20 gl) {
		gl.glDepthFunc(GL20.GL_LEQUAL);
		gl.glEnable(GL20.GL_DEPTH_TEST);

		// TODO here ghostwolf throws exceptions for unsupported versions of opengl

		this.gl = gl;

		this.shaderPrograms = new HashMap<>();

		this.currentShaderProgram = null;
		this.floatPrecision = "precision mediump float;\n";

		final Pixmap imageData = new Pixmap(2, 2, Pixmap.Format.RGBA8888);
		for (int i = 0; i < 2; i++) {
			for (int j = 0; j < 2; j++) {
				imageData.drawPixel(i, j, 0x000000FF);
			}
		}
		this.emptyTexture = new com.badlogic.gdx.graphics.Texture(imageData);
		imageData.dispose();
		final Pixmap transparentData = new Pixmap(2, 2, Pixmap.Format.RGBA8888);
		transparentData.setColor(0);
		transparentData.fill();
		this.transparentTexture = new com.badlogic.gdx.graphics.Texture(transparentData);
		transparentData.dispose();
		this.instancedArrays = Extensions.angleInstancedArrays;
	}

	public void dispose() {
		for (final ShaderProgram program : this.shaderPrograms.values()) {
			program.dispose();
		}
		this.shaderPrograms.clear();
		this.currentShaderProgram = null;
		this.emptyTexture.dispose();
		this.transparentTexture.dispose();
		for (int i = 0; i < this.standIns.length; i++) {
			if (this.standIns[i] != null) {
				this.standIns[i].dispose();
				this.standIns[i] = null;
			}
		}
	}

	/** Binds a texture, or the stand-in where there is none or its file is missing or could not be read. */
	public void bindTexture(final Texture texture, final int unit, final StandIn standIn) {
		if ((texture != null) && !texture.isFallback()) {
			bindTexture(texture, unit);
			return;
		}
		if (texture != null) {
			// one that the memory gave out for is read again once it is drawn
			DrawState.activateUnit(this.gl, unit);
			texture.markDrawn();
		}
		final int index = standIn.ordinal();
		if (this.standIns[index] == null) {
			this.standIns[index] = solidTexture(standIn.rgba8888);
		}
		bindPlain(this.standIns[index], unit);
	}

	/** Binds a texture of libGDX to the unit. */
	public void bindPlain(final com.badlogic.gdx.graphics.Texture texture, final int unit) {
		if (DrawState.holdsTexture(unit, texture)) {
			return;
		}
		DrawState.activateUnit(this.gl, unit);
		texture.bind();
		DrawState.textureBound(unit, texture);
	}

	private static com.badlogic.gdx.graphics.Texture solidTexture(final int rgba8888) {
		DrawState.forgetTextures();
		final Pixmap pixmap = new Pixmap(2, 2, Pixmap.Format.RGBA8888);
		pixmap.setColor(rgba8888);
		pixmap.fill();
		final com.badlogic.gdx.graphics.Texture texture = new com.badlogic.gdx.graphics.Texture(pixmap);
		pixmap.dispose();
		return texture;
	}

	public ShaderProgram createShaderProgram(String vertexSrc, String fragmentSrc) {
		boolean coreVertex = false;
		boolean coreFragment = false;
		if (Gdx.graphics.getGLVersion().getType() == GLVersion.Type.GLES) {
			vertexSrc = adaptToGLES(vertexSrc);
			fragmentSrc = adaptToGLES(fragmentSrc);
		}
		else {
			vertexSrc = vertexSrc.replace("mediump", "");
			fragmentSrc = fragmentSrc.replace("mediump", "");

			// macOS only: DesktopShaderAdapter installs a GLSL 330 core prepend hook on
			// ShaderProgram. Drop the original #version so that the hook supplies the only one,
			// except for sources that are already core profile and are compiled as they are.
			if (DesktopShaderAdapter.isMacDesktop()) {
				coreVertex = DesktopShaderAdapter.declaresCoreVersion(vertexSrc);
				coreFragment = DesktopShaderAdapter.declaresCoreVersion(fragmentSrc);
				if (!coreVertex) {
					vertexSrc = DesktopShaderAdapter.stripVersionDirective(vertexSrc);
				}
				if (!coreFragment) {
					fragmentSrc = DesktopShaderAdapter.stripVersionDirective(fragmentSrc);
				}
			}
		}
		final Map<Integer, ShaderProgram> shaderPrograms = this.shaderPrograms;

		final int hash = stringHash(vertexSrc + fragmentSrc);
		ShaderProgram.pedantic = false;
		if (!shaderPrograms.containsKey(hash)) {
			final String compileVertex = vertexSrc;
			final String compileFragment = fragmentSrc;
			shaderPrograms.put(hash, DesktopShaderAdapter.compileWithout(coreVertex, coreFragment,
					() -> new CachedShaderProgram(compileVertex, compileFragment)));
		}

		final ShaderProgram shaderProgram = shaderPrograms.get(hash);

		if (shaderProgram.isCompiled()) {
			return shaderProgram;
		}
		shaderPrograms.remove(hash);
		final String report = ShaderFailure.describe(this.gl, vertexSrc, fragmentSrc, shaderProgram.getLog());
		shaderProgram.dispose();
		Log.error(report);
		Log.error(ShaderFailure.numbered("Vertex shader source", vertexSrc));
		Log.error(ShaderFailure.numbered("Fragment shader source", fragmentSrc));
		throw new ShaderFailure(report);
	}

	/**
	 * The shaders are written for desktop GLSL. OpenGL ES accepts the same bodies
	 * once the version names an ES dialect and a default float precision is given.
	 */
	private static String adaptToGLES(final String source) {
		final Matcher versionMatcher = DESKTOP_VERSION.matcher(source);
		// Without this a sampler is lowp, which a driver such as Mali's may honour for the float data textures (bone
		// matrices, lights, heights) by returning reduced precision values.
		String header = "precision highp float;\nprecision highp int;\nprecision highp sampler2D;\n";
		String body = source;
		if (versionMatcher.find()) {
			if (Integer.parseInt(versionMatcher.group(1)) >= 300) {
				header = "#version 300 es\n" + header + ES3_SAMPLER_PRECISION;
			}
			body = source.substring(versionMatcher.end());
			final Matcher extensions = EXTENSIONS.matcher(body);
			if (extensions.find() && (Integer.parseInt(versionMatcher.group(1)) < 300)) {
				// they have to come before the first statement, which is the precision
				header = extensions.group() + header;
				body = body.substring(extensions.end());
			}
		}
		return header + body;
	}

	public void enableVertexAttribs(final int start, final int end) {
		final GL20 gl = this.gl;

		for (int i = start; i < end; i++) {
			gl.glEnableVertexAttribArray(i);
		}
	}

	public void disableVertexAttribs(final int start, final int end) {
		final GL20 gl = this.gl;

		for (int i = start; i < end; i++) {
			gl.glDisableVertexAttribArray(i);
		}
	}

	public void useShaderProgram(final ShaderProgram shaderProgram) {
		final ShaderProgram currentShaderProgram = this.currentShaderProgram;

		if ((shaderProgram != null) && shaderProgram.isCompiled() && (shaderProgram != currentShaderProgram)) {
			shaderProgram.begin();
			enableArraysOf(shaderProgram);
			this.currentShaderProgram = shaderProgram;
		}
		else if (shaderProgram == null) {
			if (currentShaderProgram != null) {
				currentShaderProgram.end();
			}
			enableArraysOf(null);
			this.currentShaderProgram = shaderProgram;
		}
	}

	private void enableArraysOf(final ShaderProgram shaderProgram) {
		final int oldAttribs = this.arraysOf == null ? 0 : this.arraysOf.getAttributes().length;
		final int newAttribs = shaderProgram == null ? 0 : shaderProgram.getAttributes().length;
		if (newAttribs > oldAttribs) {
			this.enableVertexAttribs(oldAttribs, newAttribs);
		}
		else if (newAttribs < oldAttribs) {
			this.disableVertexAttribs(newAttribs, oldAttribs);
		}
		this.arraysOf = shaderProgram;
	}

	/**
	 * Uses a program that is drawn with a vertex array object of its own; the arrays of the one that everything else is
	 * drawn with stay enabled as they are.
	 */
	public void useProgramWithOwnArrays(final ShaderProgram shaderProgram) {
		if (shaderProgram.isCompiled() && (shaderProgram != this.currentShaderProgram)) {
			shaderProgram.begin();
			this.currentShaderProgram = shaderProgram;
		}
	}

	public void bindTexture(final Texture texture, final int unit) {
		if (texture == null) {
			bindPlain(this.emptyTexture, unit);
			return;
		}
		// What is still on the unit was marked as drawn when it was bound, in this same pass over the models.
		if (!texture.isPending() && DrawState.holdsTexture(unit, texture)) {
			return;
		}
		DrawState.activateUnit(this.gl, unit);
		texture.markDrawn();
		if (texture.isPending()) {
			this.transparentTexture.bind();
			DrawState.textureBound(unit, this.transparentTexture);
		}
		else {
			texture.internalBind();
			DrawState.textureBound(unit, texture);
		}
	}

	private int stringHash(final String src) {
		return src.hashCode();
	}
}
