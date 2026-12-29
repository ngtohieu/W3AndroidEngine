package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.viewer5.HandlerResource;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.handlers.AbstractMdxModelViewer;
import com.etheller.warsmash.viewer5.handlers.ModelHandler;
import com.etheller.warsmash.viewer5.handlers.ResourceHandlerConstructionParams;
import com.etheller.warsmash.viewer5.handlers.blp.BlpHandler;
import com.etheller.warsmash.viewer5.handlers.blp.DdsHandler;
import com.etheller.warsmash.viewer5.handlers.tga.TgaHandler;

public class MdxHandler extends ModelHandler {
	public final Shaders shaders = new Shaders();
	final SpareSkeletons spareSkeletons = new SpareSkeletons();

	public static enum ShaderEnvironmentType {
		MENU,
		GAME
	};

	public MdxHandler() {
		this.extensions = new ArrayList<>();
		this.extensions.add(new String[] { ".mdx", "arrayBuffer" });
		this.extensions.add(new String[] { ".mdl", "text" });
		this.load = true;
	}

	@Override
	public boolean load(final ModelViewer viewer) {
		viewer.addHandler(new BlpHandler());
		viewer.addHandler(new DdsHandler());
		viewer.addHandler(new TgaHandler());

		this.shaders.complex = viewer.webGL.createShaderProgram(MdxShaders.vsComplex(), MdxShaders.fsComplex);
		this.shaders.extended = viewer.webGL.createShaderProgram("#define EXTENDED_BONES\r\n" + MdxShaders.vsComplex(),
				MdxShaders.fsComplex);
		this.shaders.groundComplex = viewer.webGL.createShaderProgram(
				MdxShaders.GROUND_SHADED + MdxShaders.vsComplex(), MdxShaders.GROUND_SHADED + MdxShaders.fsComplex);
		this.shaders.complexShadowMap = viewer.webGL.createShaderProgram(MdxShaders.vsComplex(),
				MdxShaders.fsComplexShadowMap);
		this.shaders.extendedShadowMap = viewer.webGL.createShaderProgram(
				"#define EXTENDED_BONES\r\n" + MdxShaders.vsComplex(), MdxShaders.fsComplexShadowMap);
		this.shaders.particles = viewer.webGL.createShaderProgram(MdxShaders.vsParticles(), MdxShaders.fsParticles);
		// Shaders.simple = viewer.webGL.createShaderProgram(MdxShaders.vsSimple,
		// MdxShaders.fsSimple);
		final boolean hdMenu = (viewer instanceof AbstractMdxModelViewer)
				&& (((AbstractMdxModelViewer) viewer).shaderEnvironmentType == ShaderEnvironmentType.MENU);
		this.hdMenu = hdMenu;
		this.shaders.hd = viewer.webGL.createShaderProgram(MdxShaders.vsHd, MdxShaders.fsHd(hdMenu, false));
		this.shaders.groundHd = viewer.webGL.createShaderProgram(MdxShaders.vsHd, MdxShaders.fsHd(hdMenu, true));
		// TODO HD reforged

		// If a shader failed to compile, don't allow the handler to be registered, and
		// send an error instead.
		return this.shaders.complex.isCompiled() && this.shaders.extended.isCompiled()
				&& this.shaders.particles.isCompiled()
		/* && Shaders.simple.isCompiled() && Shaders.hd.isCompiled() */;
	}

	private boolean hdMenu;

	/**
	 * Compiles the programs of the models that take the dynamic shadow map while the map loads, which a phone's driver
	 * would otherwise do in the first frame that draws one.
	 *
	 * @param hd whether the HD program is wanted too
	 */
	public void prepareReceivingShaders(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean hd) {
		receivingShader(webGL, false, false, false);
		receivingShader(webGL, false, true, false);
		if (hd) {
			receivingShader(webGL, true, false, false);
			receivingShader(webGL, true, false, true);
		}
	}

	/**
	 * The program of a model that takes the shadows of the dynamic shadow map, made when the map loads or else when
	 * the first one is drawn: the scenes that have no such map never compile it.
	 *
	 * @param ground whether the model is drawn as part of the ground (an HD model only)
	 */
	ShaderProgram receivingShader(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean hd,
			final boolean extended, final boolean ground) {
		if (hd && ground) {
			if (this.shaders.receiveGroundHd == null) {
				this.shaders.receiveGroundHd = webGL.createShaderProgram(MdxShaders.vsHd,
						MdxShaders.fsHd(this.hdMenu, true, true));
			}
			return this.shaders.receiveGroundHd;
		}
		if (hd) {
			if (this.shaders.receiveHd == null) {
				this.shaders.receiveHd = webGL.createShaderProgram(MdxShaders.vsHd,
						MdxShaders.fsHd(this.hdMenu, false, true));
			}
			return this.shaders.receiveHd;
		}
		if (extended) {
			if (this.shaders.receiveExtended == null) {
				this.shaders.receiveExtended = webGL.createShaderProgram(
						MdxShaders.RECEIVE_SHADOW + "#define EXTENDED_BONES\r\n" + MdxShaders.vsComplex(),
						MdxShaders.RECEIVE_SHADOW + MdxShaders.fsComplex);
			}
			return this.shaders.receiveExtended;
		}
		if (this.shaders.receiveComplex == null) {
			this.shaders.receiveComplex = webGL.createShaderProgram(MdxShaders.RECEIVE_SHADOW + MdxShaders.vsComplex(),
					MdxShaders.RECEIVE_SHADOW + MdxShaders.fsComplex);
		}
		return this.shaders.receiveComplex;
	}

	@Override
	public HandlerResource<?> construct(final ResourceHandlerConstructionParams params) {
		return new MdxModel((MdxHandler) params.getHandler(), params.getViewer(), params.getExtension(),
				params.getPathSolver(), params.getFetchUrl());
	}

	public static final class Shaders {
		private Shaders() {

		}

		public ShaderProgram complex;
		/** {@link #complex} for a model drawn as part of the ground, see {@link GroundShading}. */
		public ShaderProgram groundComplex;
		public ShaderProgram complexShadowMap;
		public ShaderProgram extended;
		public ShaderProgram extendedShadowMap;
		public ShaderProgram simple;
		public ShaderProgram particles;
		public ShaderProgram hd;
		/** {@link #hd} for a model drawn as part of the ground, see {@link GroundShading}. */
		public ShaderProgram groundHd;
		/** The programs of the models that take the dynamic shadow map, see {@link MdxHandler#receivingShader}. */
		public ShaderProgram receiveComplex;
		public ShaderProgram receiveExtended;
		public ShaderProgram receiveHd;
		public ShaderProgram receiveGroundHd;
	}
}
