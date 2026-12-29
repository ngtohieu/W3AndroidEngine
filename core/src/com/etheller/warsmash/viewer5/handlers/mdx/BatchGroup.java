package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.List;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.ShadowReceiver;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.gl.WebGL.StandIn;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.HdEnvironmentMaps;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xSceneLightManager;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;

public class BatchGroup extends GenericGroup {
	private final float[] modulateColor = new float[4];
	private static final int GROUND_SHADOW_MAP_UNIT = 12;
	private static final int GROUND_FOG_OF_WAR_MAP_UNIT = 13;
	/** Below the limit of 16 texture units a phone guarantees, and not one the model shaders read otherwise. */
	private static final int RECEIVER_MAP_UNIT = 11;
	// Environment-map lighting of HD materials: overall strength, and the share kept at night when the DNC sun
	// colour is black (the Reforged DNC lights carry no ambient). Tunable without a rebuild for screenshot matching.
	private static final float HD_IBL_STRENGTH = Float.parseFloat(System.getProperty("warsmash.hdIblStrength", "1.0"));
	private static final float HD_NIGHT_AMBIENT = Float.parseFloat(System.getProperty("warsmash.hdNightAmbient", "1.0"));

	private static final float[] tempFloat3Array = new float[3];
	private static final float[] glowParamsHeap = new float[3];
	private static final long[] glowTeamHeap = new long[1];

	private final MdxModel model;
	public final SkinningType skinningType;
	public final boolean hd;

	public BatchGroup(final MdxModel model, final SkinningType skinningType, final boolean hd) {
		this.model = model;
		this.skinningType = skinningType;
		this.hd = hd;
	}

	/**
	 * Turns the ground fog of the shader on for an instance that stands in it and off for the others. The placement
	 * uniforms are the same for every instance on one ground, so a program keeps them until the ground's change.
	 */
	private static void bindGroundFog(final ShaderProgram shader, final MdxLocations locations,
			final MdxComplexInstance instance) {
		if (locations.groundFog == -1) {
			return;
		}
		final GroundFog groundFog = instance.groundFog;
		final float[] placement = groundFog != null ? groundFog.bindGroundFog(GROUND_FOG_OF_WAR_MAP_UNIT) : null;
		if ((placement != null) && (placement != locations.groundFogPlacement)) {
			shader.setUniformi(locations.groundFogOfWarMap, GROUND_FOG_OF_WAR_MAP_UNIT);
			shader.setUniformf(locations.groundMapping, placement[0], placement[1], placement[2], placement[3]);
			shader.setUniformf(locations.fogTexel, placement[4], placement[5]);
			shader.setUniform4fv(locations.foggedObject, placement, 6, 4);
			shader.setUniform4fv(locations.maskedObject, placement, 10, 4);
			shader.setUniformf(locations.boundaryObject, placement[14], placement[15], placement[16]);
			shader.setUniformf(locations.foggedBoundaryObject, placement[17], placement[18], placement[19]);
			locations.groundFogPlacement = placement;
		}
		final int mode = placement == null ? 0
				: groundFog.groundFogMode(instance.worldLocation.x, instance.worldLocation.y);
		if (mode != locations.groundFogMode) {
			shader.setUniformf(locations.groundFog, mode);
			locations.groundFogMode = mode;
		}
	}

	/**
	 * Whether any batch of the group is shown by its geoset and layer alphas: a group of an instance that has all
	 * of them faded out (a glow between its flashes, a hidden attachment's geosets) draws nothing, and getting the
	 * program, the lights, the bones and the buffers ready for it is many calls into the driver.
	 */
	private boolean anyBatchShown(final MdxComplexInstance instance) {
		for (final int index : getObjectArray()) {
			if (isShown(instance, index)) {
				return true;
			}
		}
		return false;
	}

	/** Whether one batch of the group is shown by its geoset and layer alphas. */
	boolean isShown(final MdxComplexInstance instance, final int index) {
		final Batch batch = this.model.batches.get(index);
		if (instance.geosetColors[batch.geoset.index][3] <= 0.01) {
			return false;
		}
		if (this.hd) {
			final Layer diffuseLayer = batch.material.layers.get(0);
			return !diffuseLayer.shadowOnly && (instance.layerAlphas[diffuseLayer.index] > 0);
		}
		final int layerIndex = batch.layer.index;
		return (instance.layerAlphas[layerIndex] > 0.01) && !(instance.teamGlowHidden
				&& (this.model.replaceables.get(instance.layerTextures[layerIndex]) == 2));
	}

	/**
	 * Measured on 1.29: the colour of a geoset animation does not tint a layer that modulates, its alpha still fades it.
	 *
	 * @param white room for the answer of a modulating layer
	 */
	static float[] shownGeosetColor(final int filterMode, final float[] geosetColor, final float[] white) {
		if (filterMode != MdlxLayer.FilterMode.MODULATE.ordinal()) {
			return geosetColor;
		}
		white[0] = 1;
		white[1] = 1;
		white[2] = 1;
		white[3] = geosetColor[3];
		return white;
	}

	@Override
	public void render(final MdxComplexInstance instance, final Matrix4 mvp) {
		if (!anyBatchShown(instance)) {
			PerfStats.count(PerfStats.Count.MODEL_GROUPS_SKIPPED, 1);
			return;
		}
		EmitterGroup.endSession();
		final Scene scene = instance.scene;
		final Camera camera = scene.camera;
		final MdxModel model = this.model;
		final List<Texture> textures = model.getTextures();
		final MdxHandler handler = model.handler;
		final List<Batch> batches = model.batches;
		final List<Integer> replaceables = model.replaceables;
		final ModelViewer viewer = model.viewer;
		final GL20 gl = viewer.gl;
		final WebGL webGL = viewer.webGL;
		final SkinningType skinningType = this.skinningType;
		final boolean hd = this.hd;
		ShaderProgram shader;
		final W3xSceneLightManager lightManager = (W3xSceneLightManager) scene.getLightManager();
		com.badlogic.gdx.graphics.Texture environmentMapOverride = null;

		if (hd) {
			shader = instance.groundShading != null ? handler.shaders.groundHd : handler.shaders.hd;
		}
		else if (skinningType == SkinningType.ExtendedVertexGroups) {
			if (DynamicShadowManager.IS_SHADOW_MAPPING) {
				shader = handler.shaders.extendedShadowMap;
			}
			else {
				shader = handler.shaders.extended;
			}
		}
		else {
			if (DynamicShadowManager.IS_SHADOW_MAPPING) {
				shader = handler.shaders.complexShadowMap;
			}
			else if (instance.groundShading != null) {
				shader = handler.shaders.groundComplex;
			}
			else {
				shader = handler.shaders.complex;
			}
		}

		// An HD model drawn as part of the ground takes the shadows as well; a Classic one is lit like the ground.
		final ShadowReceiver receiver = ((instance.groundShading == null) || hd)
				&& !DynamicShadowManager.IS_SHADOW_MAPPING ? scene.shadowReceiver : null;
		if (receiver != null) {
			shader = handler.receivingShader(webGL, hd, skinningType == SkinningType.ExtendedVertexGroups,
					instance.groundShading != null);
		}

		webGL.useShaderProgram(shader);
		final MdxLocations locations = MdxLocations.of(shader);

		shader.setUniformMatrix(hd ? locations.vp : locations.mvp, mvp);
		if (receiver != null) {
			bindReceiver(gl, shader, locations, receiver);
		}

		final GroundShading groundShading = instance.groundShading;
		final DataTexture lightsTexture = groundShading != null ? lightManager.getTerrainLightsTexture()
				: lightManager.getUnitLightsTexture();

		lightsTexture.bind(14);
		final int pass = DrawState.getPass();
		if ((pass == 0) || (locations.pass != pass)) {
			locations.pass = pass;
			scene.fogSettings.uploadUniforms(shader, locations.fogColor, locations.fogParams, locations.fogHeight,
					locations.fogOrigin);
		}
		shader.setUniformi(locations.lightTexture, 14);
		shader.setUniformf(locations.lightCount,
				groundShading != null ? lightManager.getTerrainLightCount() : lightManager.getUnitLightCount());
		shader.setUniformf(locations.lightTextureHeight, lightsTexture.getHeight());

		// Instances of models with neither bones nor a mesh don't have a bone texture.
		if (instance.bindBones(shader, locations)) {
			shader.setUniformf(locations.hasBones, 1);
		}
		else {
			shader.setUniformf(locations.hasBones, 0);
		}

		DrawState.bindArrayBuffer(gl, model.arrayBuffer);
		DrawState.bindElementBuffer(gl, model.elementBuffer);

		if (hd) {
			shader.setUniformi(locations.diffuseMap, 0);
			shader.setUniformi(locations.normalsMap, 1);
			shader.setUniformi(locations.ormMap, 2);
			shader.setUniformi(locations.emissiveMap, 3);
			shader.setUniformi(locations.teamColorMap, 4);
			shader.setUniformi(locations.environmentMap, HdEnvironmentMaps.UNIT);
			environmentMapOverride = lightManager.getEnvironmentMap();
			if (environmentMapOverride != null) {
				shader.setUniformf(locations.environmentLevels, HdEnvironmentMaps.LAST_LEVEL);
			}
			shader.setUniformf(locations.iblParams, HD_IBL_STRENGTH * lightManager.getHdIblScale(), HD_NIGHT_AMBIENT,
					lightManager.getHdSpecularScale());
			shader.setUniform4fv(locations.vertexColor, instance.vertexColor, 0, instance.vertexColor.length);
			shader.setUniformf(locations.unlit, scene.unlit ? 1f : 0f);
			if (groundShading != null) {
				groundShading.bindGroundShading(shader, GROUND_SHADOW_MAP_UNIT, GROUND_FOG_OF_WAR_MAP_UNIT);
			}
			else {
				bindGroundFog(shader, locations, instance);
			}
			final float[] tone = lightManager.getHdTone();
			if (tone != null) {
				shader.setUniformf(locations.tone, tone[0], tone[1], tone[2], tone[3]);
			}
			else {
				shader.setUniformf(locations.tone, 0f, 0f, 1f, 0f);
			}

			shader.setUniformMatrix(locations.mv, camera.viewMatrix);

			tempFloat3Array[0] = camera.location.x;
			tempFloat3Array[1] = camera.location.y;
			tempFloat3Array[2] = camera.location.z;
			shader.setUniform3fv(locations.eyePos, tempFloat3Array, 0, 3);

			float lastUnshaded = -1f;
			float lastUnfogged = -1f;
			Layer lastGlowLayer = null;
			for (final int index : getObjectArray()) {
				final Batch batch = batches.get(index);
				final Geoset geoset = batch.geoset;
				final Material material = batch.material;
				final Layer diffuseLayer = material.layers.get(0);
				final Layer normalsLayer = material.layers.get(1);
				final Layer ormLayer = material.layers.get(2);
				final Layer emissiveLayer = material.layers.get(3);
				final Layer teamColorLayer = material.layers.get(4);
				final Layer environmentMapLayer = material.layers.get(5);
				final float[] geosetColor = instance.geosetColors[geoset.index];
				final float layerAlpha = instance.layerAlphas[diffuseLayer.index];

				if ((geosetColor[3] > 0.01) && (layerAlpha > 0) && !diffuseLayer.shadowOnly) {
					shader.setUniformf(locations.layerAlpha, layerAlpha * geosetColor[3]);
					shader.setUniformf(locations.filterMode, diffuseLayer.filterMode);
					final float unshaded = diffuseLayer.unshaded != 0 ? 1f : 0f;
					if (unshaded != lastUnshaded) {
						shader.setUniformf(locations.unshaded, unshaded);
						lastUnshaded = unshaded;
					}
					final float unfogged = diffuseLayer.unfogged != 0 ? 1f : 0f;
					if (unfogged != lastUnfogged) {
						shader.setUniformf(locations.unfogged, unfogged);
						lastUnfogged = unfogged;
					}
					// The six layers of a material hold the same values; a model that changes them over time is read per draw.
					if (diffuseLayer.hdAnimated) {
						bindGlow(shader, locations, instance, diffuseLayer);
						lastGlowLayer = null;
					}
					else if (diffuseLayer != lastGlowLayer) {
						shader.setUniformf(locations.emissiveParams, diffuseLayer.emissiveGain,
								diffuseLayer.fresnelOpacity, diffuseLayer.fresnelTeamColor);
						shader.setUniformf(locations.fresnelColor, diffuseLayer.fresnelColor[0],
								diffuseLayer.fresnelColor[1], diffuseLayer.fresnelColor[2]);
						lastGlowLayer = diffuseLayer;
					}

					final int diffuseId = instance.layerTextures[diffuseLayer.index];
					final int normalsId = instance.layerTextures[normalsLayer.index];
					final int ormId = instance.layerTextures[ormLayer.index];
					final int emissiveId = instance.layerTextures[emissiveLayer.index];
					final int teamColorId = instance.layerTextures[teamColorLayer.index];
					final int environmentMapId = instance.layerTextures[environmentMapLayer.index];

					final Texture diffuseTexture = hdDiffuse(instance, diffuseId);
					final Texture normalsTexture = hdMap(instance.replaceableTextures_normal, normalsLayer, normalsId);
					final Texture ormTexture = hdMap(instance.replaceableTextures_orm, ormLayer, ormId);
					final Texture emissiveTexture = emissiveLayer.textureless ? null : textures.get(emissiveId);
					final Texture teamColorTexture = hdMap(instance.replaceableTextures, teamColorLayer, teamColorId);
					final Texture environmentMapTexture = environmentMapLayer.textureless ? null
							: textures.get(environmentMapId);

					// Not short-circuited: each of the four that was let go is asked for at once.
					if (isPending(gl, diffuseTexture) | isPending(gl, normalsTexture) | isPending(gl, ormTexture)
							| isPending(gl, teamColorTexture)) {
						continue;
					}
					webGL.bindTexture(diffuseTexture, 0, colorStandIn(diffuseLayer.filterMode));
					webGL.bindTexture(normalsTexture, 1, StandIn.NORMAL);
					webGL.bindTexture(ormTexture, 2, StandIn.ORM);
					// The grey stand-in suits a diffuse map, but as light it would wash the model out: a missing
					// emissive map emits nothing and a missing environment map reflects nothing.
					webGL.bindTexture(emissiveTexture, 3, StandIn.BLACK);
					webGL.bindTexture(teamColorTexture, 4, StandIn.WHITE);
					if (environmentMapOverride != null) {
						webGL.bindPlain(environmentMapOverride, HdEnvironmentMaps.UNIT);
					}
					else {
						webGL.bindTexture(environmentMapTexture, 5, StandIn.BLACK);
						shader.setUniformf(locations.environmentLevels, lastLevel(environmentMapTexture));
					}

					if (instance.vertexColor[3] < 1.0f) {
						diffuseLayer.bindBlended(shader, locations.filterMode);
					}
					else {
						diffuseLayer.bind(shader, locations.filterMode);
					}

					if (!DrawState.holdsAttributes(geoset.layout(diffuseLayer.coordId), diffuseLayer.coordId, shader)) {
						geoset.bindHd(shader, locations, batch.skinningType, diffuseLayer.coordId);
					}
					geoset.render();
				}
			}
		}
		else {
			shader.setUniformi(locations.texture, 0);

			shader.setUniform4fv(locations.vertexColor, instance.vertexColor, 0, instance.vertexColor.length);
			if (shader == handler.shaders.groundComplex) {
				groundShading.bindGroundShading(shader, GROUND_SHADOW_MAP_UNIT, GROUND_FOG_OF_WAR_MAP_UNIT);
			}
			else {
				bindGroundFog(shader, locations, instance);
			}

			for (final int index : getObjectArray()) {
				final Batch batch = batches.get(index);
				final Geoset geoset = batch.geoset;
				final Layer layer = batch.layer;
				final int geosetIndex = geoset.index;
				final int layerIndex = layer.index;
				final float[] geosetColor = instance.geosetColors[geosetIndex];
				final float layerAlpha = instance.layerAlphas[layerIndex];

				if ((geosetColor[3] > 0.01) && (layerAlpha > 0.01) && !(instance.teamGlowHidden
						&& (replaceables.get(instance.layerTextures[layerIndex]) == 2))) {
					// BELOW: I updated it to "Math.max(0," because MDL and MDX parser for PRSCMOD
					// menu screen behaved differently,
					// the MDL case was getting "no data" for default value when unanimated, and "no
					// data" resolved to -1,
					// whereas MDX binary contained an "unused" 0 value.
					final int layerTexture = instance.layerTextures[layerIndex];
					final float[] uvAnim = instance.uvAnims[layerIndex];

					shader.setUniform4fv(locations.geosetColor,
							shownGeosetColor(layer.filterMode, geosetColor, this.modulateColor), 0, geosetColor.length);

					shader.setUniformf(locations.layerAlpha, layerAlpha);
					shader.setUniformi(locations.unshaded, layer.unshaded != 0 ? 1 : 0);
					shader.setUniformi(locations.unfogged, layer.unfogged != 0 ? 1 : 0);

					shader.setUniform2fv(locations.uvTrans, uvAnim, 0, 2);
					shader.setUniform2fv(locations.uvRot, uvAnim, 2, 2);
					shader.setUniform1fv(locations.uvScale, uvAnim, 4, 1);

					if (instance.additiveOverrideMeshMode) {
						layer.bindBlended(shader, locations.filterMode);
						DrawState.blendFunc(gl, FilterMode.ADDITIVE_ALPHA[0], FilterMode.ADDITIVE_ALPHA[1]);
					}
					else if (instance.vertexColor[3] < 1.0f) {
						layer.bindBlended(shader, locations.filterMode);
					}
					else {
						layer.bind(shader, locations.filterMode);
					}

					final Integer replaceable = replaceables.get(layerTexture); // TODO is this OK?
					Texture texture;

					if ((replaceable > 0) && (replaceable < WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT)
							&& (instance.replaceableTextures[replaceable] != null)) {
						texture = instance.replaceableTextures[replaceable];
					}
					else {
						texture = textures.get(layerTexture);

						Texture textureLookup = instance.textureMapper.get(texture);
						if (textureLookup == null) {
							textureLookup = texture;
						}
						texture = textureLookup;
					}

					if (isPending(gl, texture)) {
						continue;
					}
					PerfStats.count(PerfStats.Count.BATCH_DRAWS, 1);
					webGL.bindTexture(texture, 0,
							instance.additiveOverrideMeshMode ? StandIn.BLACK : colorStandIn(layer.filterMode));

					if (!DrawState.holdsAttributes(geoset.layout(layer.coordId), layer.coordId, shader)) {
						if (skinningType == SkinningType.ExtendedVertexGroups) {
							geoset.bindExtended(shader, locations, layer.coordId);
						}
						else {
							geoset.bind(shader, locations, layer.coordId);
						}
					}

					geoset.render();
				}
			}
		}

	}

	private static void bindReceiver(final GL20 gl, final ShaderProgram shader, final MdxLocations locations,
			final ShadowReceiver receiver) {
		if (!DrawState.holdsTexture(RECEIVER_MAP_UNIT, receiver)) {
			DrawState.activateUnit(gl, RECEIVER_MAP_UNIT);
			gl.glBindTexture(GL20.GL_TEXTURE_2D, receiver.texture);
			DrawState.textureBound(RECEIVER_MAP_UNIT, receiver);
		}
		if (locations.receiveStamp != receiver.stamp) {
			locations.receiveStamp = receiver.stamp;
			shader.setUniformi(locations.receiveMap, RECEIVER_MAP_UNIT);
			shader.setUniformMatrix(locations.receiveVP, receiver.worldToMap);
			shader.setUniformf(locations.receiveParams, receiver.strength, receiver.depthBias, receiver.size,
					1f / receiver.size);
			shader.setUniformf(locations.receiveNormalBias, receiver.normalBias);
		}
	}

	/** The number of the smallest level a texture of its size has, a single texel. */
	private static int lastLevel(final Texture texture) {
		final int side = texture == null ? 1 : Math.max(1, Math.max(texture.getWidth(), texture.getHeight()));
		return 31 - Integer.numberOfLeadingZeros(side);
	}

	/** What a layer shows of a colour map that is missing: not black, but what its filter mode makes the least of. */
	static StandIn colorStandIn(final int filterMode) {
		switch (filterMode) {
		case 3: // additive
		case 4: // add alpha
			return StandIn.BLACK;
		case 5: // modulate
			return StandIn.WHITE;
		default:
			return StandIn.GREY;
		}
	}

	/** The map of an HD layer: the instance's own for a replaceable one, or null when the file names none. */
	private Texture hdMap(final Texture[] replaced, final Layer layer, final int textureId) {
		final Texture own = replacement(replaced, textureId);
		return (own != null) || layer.textureless ? own : this.model.getTextures().get(textureId);
	}

	/** The diffuse map, which may be the team colour itself; where the file names none it is the model's first texture. */
	private Texture hdDiffuse(final MdxComplexInstance instance, final int textureId) {
		Texture own = replacement(instance.replaceableTextures_diffuse, textureId);
		if (own == null) {
			own = replacement(instance.replaceableTextures, textureId);
		}
		return own != null ? own : this.model.getTextures().get(textureId);
	}

	private Texture replacement(final Texture[] replaced, final int textureId) {
		final int replaceable = this.model.replaceables.get(textureId);
		return (replaced != null) && (replaceable > 0) && (replaceable < WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT)
				? replaced[replaceable]
				: null;
	}

	/**
	 * A texture still waiting for its upload draws as nothing rather than as black. One that was let go is read again
	 * when it is drawn, and a draw skipped here never reaches the bind that asks for it, so it is asked for here. A
	 * texture read at once binds itself on the active unit, which here may hold the group's lights or bones; unit 0 is
	 * bound again before any draw.
	 */
	static boolean isPending(final GL20 gl, final Texture texture) {
		if ((texture == null) || !texture.isPending()) {
			return false;
		}
		DrawState.activateUnit(gl, 0);
		texture.markDrawn();
		return texture.isPending();
	}

	private static void bindGlow(final ShaderProgram shader, final MdxLocations locations,
			final MdxComplexInstance instance, final Layer layer) {
		final float[] params = glowParamsHeap;
		final float[] color = tempFloat3Array;
		readGlow(layer, instance.sequence, instance.frame, instance.counter, params, color);
		shader.setUniformf(locations.emissiveParams, params[0], params[1], params[2]);
		shader.setUniformf(locations.fresnelColor, color[0], color[1], color[2]);
	}

	/**
	 * The layer's HD values at this time.
	 *
	 * @param params takes the emissive gain, the fresnel opacity and the fresnel team colour
	 * @param color  takes the fresnel colour
	 */
	static void readGlow(final Layer layer, final int sequence, final int frame, final int counter,
			final float[] params, final float[] color) {
		// a scalar is always read into the first place
		layer.getFresnelOpacity(params, sequence, frame, counter);
		params[1] = params[0];
		layer.getEmissiveGain(params, sequence, frame, counter);
		params[2] = layer.getFresnelTeamColor(glowTeamHeap, sequence, frame, counter);
		layer.getFresnelColor(color, sequence, frame, counter);
	}

	/**
	 * Draws the opaque and cut-out layers of this group into a ground shadow mask with the bound shader: no lighting,
	 * only the shape of the model.
	 */
	void renderShadow(final MdxComplexInstance instance, final ShaderProgram shader) {
		if (!instance.bindBones(shader)) {
			return;
		}
		final MdxModel model = this.model;
		final List<Batch> batches = model.batches;
		final GL20 gl = model.viewer.gl;
		DrawState.bindArrayBuffer(gl, model.arrayBuffer);
		DrawState.bindElementBuffer(gl, model.elementBuffer);
		for (final int index : getObjectArray()) {
			final Batch batch = batches.get(index);
			final Geoset geoset = batch.geoset;
			final Layer layer = this.hd ? batch.material.layers.get(0) : batch.layer;
			// Additive glows, modulated layers and the like are light, not matter, and so is the team glow, which the
			// buildings carry as large planes.
			if ((layer.filterMode > 2) || (model.replaceables.get(instance.layerTextures[layer.index]) == 2)) {
				continue;
			}
			if ((instance.geosetColors[geoset.index][3] <= 0.01f) || (instance.layerAlphas[layer.index] <= 0.01f)) {
				continue;
			}
			final boolean cutout = layer.filterMode != 0;
			shader.setUniformi("u_cutout", cutout ? 1 : 0);
			if (cutout) {
				bindCutoutTexture(instance, layer);
			}
			if (DrawState.holdsAttributes(geoset.layout(layer.coordId), layer.coordId, shader)) {
				geoset.render();
				continue;
			}
			if (this.hd) {
				geoset.bindHd(shader, batch.skinningType, layer.coordId);
			}
			else if (this.skinningType == SkinningType.ExtendedVertexGroups) {
				geoset.bindExtended(shader, layer.coordId);
			}
			else {
				geoset.bind(shader, layer.coordId);
			}
			geoset.render();
		}
	}

	/**
	 * Draws the shadow of an instance from the model's {@link ShadowMesh}: a run of visible batches without an alpha test
	 * is one draw. The bones are bound by the caller, and what the caller's state says is already set is not set again.
	 */
	void renderShadowMesh(final MdxComplexInstance instance, final ShaderProgram shader, final ShadowMesh mesh,
			final MdxShadowCaster.ProgramState state) {
		final MdxModel model = this.model;
		final List<Batch> batches = model.batches;
		final GL20 gl = model.viewer.gl;
		int runStart = 0;
		int runEnd = 0;
		for (final int index : getObjectArray()) {
			final int first = mesh.first[index];
			final int count = mesh.count[index];
			if ((first < 0) || (count == 0)) {
				continue;
			}
			final Batch batch = batches.get(index);
			final Layer layer = batch.layer;
			if ((instance.geosetColors[batch.geoset.index][3] <= 0.01f)
					|| (instance.layerAlphas[layer.index] <= 0.01f)) {
				continue;
			}
			if (mesh.cutout[index]) {
				state.setCutout(shader, true);
				bindCutoutTexture(instance, layer);
				PerfStats.draw();
				gl.glDrawElements(GL20.GL_TRIANGLES, count, GL20.GL_UNSIGNED_SHORT, first * 2);
				continue;
			}
			if ((runEnd > runStart) && (first == runEnd)) {
				runEnd += count;
				continue;
			}
			if (runEnd > runStart) {
				state.setCutout(shader, false);
				PerfStats.draw();
				gl.glDrawElements(GL20.GL_TRIANGLES, runEnd - runStart, GL20.GL_UNSIGNED_SHORT, runStart * 2);
			}
			runStart = first;
			runEnd = first + count;
		}
		if (runEnd > runStart) {
			state.setCutout(shader, false);
			PerfStats.draw();
			gl.glDrawElements(GL20.GL_TRIANGLES, runEnd - runStart, GL20.GL_UNSIGNED_SHORT, runStart * 2);
		}
	}

	private void bindCutoutTexture(final MdxComplexInstance instance, final Layer layer) {
		final MdxModel model = this.model;
		final List<Texture> textures = model.getTextures();
		final int textureId = instance.layerTextures[layer.index];
		Texture texture;
		if (this.hd) {
			texture = hdDiffuse(instance, textureId);
		}
		else {
			texture = replacement(instance.replaceableTextures, textureId);
			if (texture == null) {
				texture = textures.get(textureId);
				final Texture mapped = instance.textureMapper.get(texture);
				if (mapped != null) {
					texture = mapped;
				}
			}
		}
		model.viewer.webGL.bindTexture(texture, 0, StandIn.GREY);
	}
}
