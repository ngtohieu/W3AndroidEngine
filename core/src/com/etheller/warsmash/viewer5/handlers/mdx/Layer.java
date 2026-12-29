package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;

/**
 * An MDX layer.
 */
public class Layer extends AnimatedObject {
	public int index;
	public int priorityPlane;
	public int filterMode;
	public int textureId;
	/** Whether the file gives the layer no texture: {@link #textureId} is then the first one of the model. */
	public final boolean textureless;
	public int coordId;
	public float alpha;
	public int unshaded;
	public int sphereEnvironmentMap;
	public int twoSided;
	public int unfogged;
	public int noDepthTest;
	public int noDepthSet;
	/** A layer that casts a shadow and is not seen itself: the shapes that shade the scenes of a cinematic. */
	public final boolean shadowOnly;
	public boolean depthMaskValue;
	public int blendSrc;
	public int blendDst;
	public boolean blended;
	public TextureAnimation textureAnimation;
	/** What the HD shading takes from the layer; a layer of a file older than 1000 keeps the neutral values. */
	public final long shaderTypeId;
	public final float emissiveGain;
	public final float[] fresnelColor;
	public final float fresnelOpacity;
	public final float fresnelTeamColor;
	/** Whether a timeline changes any of the values above, so that the draw has to ask for the current ones. */
	public final boolean hdAnimated;

	public Layer(final MdxModel model, final MdlxLayer layer, final int layerId, final int priorityPlane,
			final int textureCount) {
		super(model, layer);

		final MdlxLayer.FilterMode filterMode = layer.getFilterMode();
		final int textureAnimationId = layer.getTextureAnimationId();
		final GL20 gl = model.viewer.gl;

		this.index = layerId;
		this.priorityPlane = priorityPlane;
		this.filterMode = filterMode.ordinal();
		this.textureId = TextureIds.valid(layer.getTextureId(), textureCount);
		this.textureless = ((layer.getTextureId() < 0) || (layer.getTextureId() >= textureCount))
				&& !hasTimeline(AnimationMap.KMTF.getWar3id());
		this.coordId = (int) layer.getCoordId();
		this.alpha = layer.getAlpha();
		this.shaderTypeId = layer.shaderTypeId;
		this.emissiveGain = layer.getEmissiveGain();
		this.fresnelColor = layer.getFresnelColor().clone();
		this.fresnelOpacity = layer.getFresnelOpacity();
		this.fresnelTeamColor = layer.getFresnelTeamColor();
		this.hdAnimated = hasTimeline(AnimationMap.KMTE.getWar3id()) || hasTimeline(AnimationMap.KFC3.getWar3id())
				|| hasTimeline(AnimationMap.KFCA.getWar3id()) || hasTimeline(AnimationMap.KFTC.getWar3id());

		final int flags = layer.getFlags();

		this.unshaded = flags & 0x1;
		this.sphereEnvironmentMap = flags & 0x2;
		this.twoSided = flags & 0x10;
		this.unfogged = flags & 0x20;
		this.noDepthTest = flags & 0x40;
		this.noDepthSet = flags & 0x80;
		this.shadowOnly = (flags & 0x200) != 0;

		this.depthMaskValue = ((filterMode == MdlxLayer.FilterMode.NONE)
				|| (filterMode == MdlxLayer.FilterMode.TRANSPARENT));

		this.blendSrc = 0;
		this.blendDst = 0;
		this.blended = (filterMode.ordinal() > 1);

		if (this.blended) {
			final int[] result = FilterMode.layerFilterMode(filterMode);
			this.blendSrc = result[0];
			this.blendDst = result[1];
		}

		// An id past the model's texture animations means none, as a missing one does.
		if ((textureAnimationId >= 0) && (textureAnimationId < model.getTextureAnimations().size())) {
			final TextureAnimation textureAnimation = model.getTextureAnimations().get(textureAnimationId);

			if (textureAnimation != null) {
				this.textureAnimation = textureAnimation;
			}
		}

		this.addVariants(AnimationMap.KMTA.getWar3id(), "alpha");
		this.addVariants(AnimationMap.KMTF.getWar3id(), "textureId");
	}

	public void bind(final ShaderProgram shader) {
		// gl.uniform1f(shader.uniforms.u_unshaded, this.unshaded);
		shader.setUniformf("u_filterMode", this.filterMode);
		bindState();
	}

	/** @param filterModeLocation where the shader has its u_filterMode */
	void bind(final ShaderProgram shader, final int filterModeLocation) {
		shader.setUniformf(filterModeLocation, this.filterMode);
		bindState();
	}

	private void bindState() {
		final GL20 gl = this.model.viewer.gl;

		if (this.blended) {
			DrawState.blend(gl, true);
			DrawState.blendFunc(gl, this.blendSrc, this.blendDst);
		}
		else {
			DrawState.blend(gl, false);
		}

		bindFixedState(gl);
	}

	private void bindFixedState(final GL20 gl) {
		DrawState.cullFace(gl, this.twoSided == 0);
		DrawState.depthTest(gl, this.noDepthTest == 0);
		DrawState.depthMask(gl, (this.noDepthSet == 0) && this.depthMaskValue);
	}

	public void bindBlended(final ShaderProgram shader) {
		// gl.uniform1f(shader.uniforms.u_unshaded, this.unshaded);
		shader.setUniformf("u_filterMode", this.filterMode);
		bindBlendedState();
	}

	/** @param filterModeLocation where the shader has its u_filterMode */
	void bindBlended(final ShaderProgram shader, final int filterModeLocation) {
		shader.setUniformf(filterModeLocation, this.filterMode);
		bindBlendedState();
	}

	private void bindBlendedState() {
		final GL20 gl = this.model.viewer.gl;

		DrawState.blend(gl, true);
		if ((this.blendSrc == 0) && (this.blendDst == 0)) {
			DrawState.blendFunc(gl, GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		}
		else {
			DrawState.blendFunc(gl, this.blendSrc, this.blendDst);
		}

		bindFixedState(gl);
	}

	public int getAlpha(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KMTA.getWar3id(), sequence, frame, counter, this.alpha);
	}

	public int getEmissiveGain(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KMTE.getWar3id(), sequence, frame, counter, this.emissiveGain);
	}

	public int getFresnelColor(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getVectorValue(out, AnimationMap.KFC3.getWar3id(), sequence, frame, counter, this.fresnelColor);
	}

	public int getFresnelOpacity(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KFCA.getWar3id(), sequence, frame, counter, this.fresnelOpacity);
	}

	/** The share of the fresnel colour that is the player's colour; the timeline holds a whole number, 0 or more. */
	public float getFresnelTeamColor(final long[] heap, final int sequence, final int frame, final int counter) {
		if (!hasTimeline(AnimationMap.KFTC.getWar3id())) {
			return this.fresnelTeamColor;
		}
		this.getScalarValue(heap, AnimationMap.KFTC.getWar3id(), sequence, frame, counter, 0L);
		return Math.min(heap[0], 1L);
	}

	public int getTextureId(final long[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KMTF.getWar3id(), sequence, frame, counter, this.textureId);
	}
}
