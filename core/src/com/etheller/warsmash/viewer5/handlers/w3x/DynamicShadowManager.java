package com.etheller.warsmash.viewer5.handlers.w3x;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.etheller.warsmash.util.IndexSorter;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.ShadowReceiver;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShadowCaster;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

public class DynamicShadowManager {
	public static boolean IS_SHADOW_MAPPING = false;

	private final Vector3 shadowVector = new Vector3();
	private final Matrix4 depthProjectionMatrix = new Matrix4();
	private final Matrix4 depthViewMatrix = new Matrix4();
	private final Matrix4 depthModelMatrix = new Matrix4();
	private final Matrix4 depthMVP = new Matrix4();
	private final Matrix4 biasMatrix = new Matrix4();
	private final Matrix4 depthBiasMVP = new Matrix4();
	/** The GL of the context the shadow map was made in, which leaves deletes alone once that context is lost. */
	private GL30 gl;

	/** The light's direction when the map has no day and night light: a shadow is 1.14 times as long as its caster is high. */
	private static final float DEFAULT_LIGHT_X = -1.05f;
	private static final float DEFAULT_LIGHT_Y = -0.45f;
	/**
	 * A shadow is never longer than this many times the height of what casts it, however low the light is: a guard for
	 * the size of the map the models read their shadows from.
	 */
	private static final float MAX_SHADOW_LENGTH = 3.5f;
	private static final float DAY_STRENGTH = 0.6f;
	private static final float NIGHT_STRENGTH = 0.5f;
	/** The most units and buildings that are drawn in a frame, the nearest to the middle of the view; each a draw. */
	private static final int MAX_CASTERS = 160;
	/**
	 * The most trees and other scenery drawn in a frame, after the units, so that they never take their place; the
	 * nearest to the middle of the view, which in a forest are the edge trees in front of the clearing looked at.
	 */
	private static final int MAX_SCENERY = 96;
	/** Scenery lower than this is too small to throw a shadow that is seen. */
	private static final float SCENERY_MIN_HEIGHT = 96f;
	/** How high a shadow caster is taken to be when seeing whether its shadow is in view. */
	private static final float CULL_HEIGHT = 192f;
	private static final float CULL_EDGE = 1.15f;
	/** The mask is drawn at the size of the view, so that the edges of a shadow stay sharp. */
	private static final float MASK_SCALE = 1f;
	/** How far, in mask pixels, the four taps of the composite lie from a pixel's centre: each is a bilinear mix of four. */
	private static final float EDGE_SOFTNESS = 0.5f;
	/** A unit this far above the ground is in the air: its shadow lies straight below it. */
	private static final float AIRBORNE_HEIGHT = 48f;
	/** How far along the light, as the height of a tall shadow caster, and how far to the sides the ground is tried. */
	private static final float FLAT_REACH = 160f;
	private static final float FLAT_SIDE = 48f;
	private static final float FLAT_TOLERANCE = 1.5f;
	/** Pairs of the part of the reach and of the side distance, in units of FLAT_SIDE, of the places that are tried. */
	private static final float[] FLAT_PROBES = { 0.5f, 0f, 1f, 0f, 0f, 1f, 0f, -1f, 0.5f, 1f, 0.5f, -1f };

	/**
	 * The side of the depth map the models read to be shadowed by each other, in texels; a phone's GPU writes and
	 * reads a quarter of it, which the soft edges of the lookup hide.
	 */
	private static final int RECEIVE_SIZE = 2048;
	private static final int RECEIVE_SIZE_MOBILE = 1024;
	/** The smallest the map and the mask are made when the memory does not do for them: the mask's part of the size. */
	private static final int RECEIVE_SIZE_LEAST = 512;
	private static final int MASK_PART_LEAST = 4;
	/** The ground the depth map covers reaches no further from the camera than this, in world units. */
	private static final float RECEIVE_REACH = 6000f;
	/** How far past the ground in view the map reaches to the sides, for the models that stand at its edge. */
	private static final float RECEIVE_MARGIN = 192f;
	/** The side of the map is a whole number of these, in world units. */
	private static final float RECEIVE_SIDE_STEP = 512f;
	/** How far below and above the ground in view the models that cast and take shadows are looked for. */
	private static final float RECEIVE_BELOW = 768f;
	private static final float RECEIVE_ABOVE = 1536f;
	/** The depth a model is taken to be lit by, and how far it is moved off its surface, in texels of the map. */
	private static final float RECEIVE_DEPTH_BIAS_TEXELS = 2f;
	private static final float RECEIVE_NORMAL_BIAS_TEXELS = 1.25f;

	private static final String COMPOSITE_VERTEX = "    attribute vec2 a_position;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    void main() {\r\n" + //
			"      v_uv = a_position * 0.5 + 0.5;\r\n" + //
			"      gl_Position = vec4(a_position, 1.0, 1.0);\r\n" + //
			"    }";

	private static final String COMPOSITE_FRAGMENT = "    uniform sampler2D u_mask;\r\n" + //
			"    uniform vec2 u_texel;\r\n" + //
			"    uniform float u_strength;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    void main() {\r\n" + //
			"      float m = texture2D(u_mask, v_uv + u_texel).r + texture2D(u_mask, v_uv - u_texel).r\r\n" + //
			"          + texture2D(u_mask, v_uv + vec2(u_texel.x, -u_texel.y)).r\r\n" + //
			"          + texture2D(u_mask, v_uv + vec2(-u_texel.x, u_texel.y)).r;\r\n" + //
			"      gl_FragColor = vec4(0.0, 0.0, 0.0, m * 0.25 * u_strength);\r\n" + //
			"    }";

	private final Vector3 sunDirection = new Vector3(DEFAULT_LIGHT_X, DEFAULT_LIGHT_Y, 1f).nor();
	private final Vector3 shadowLight = new Vector3();
	private final Vector3 straightDown = new Vector3(0f, 0f, 1f);
	private final Vector3 viewHeap = new Vector3();
	private final Vector3 viewHeap2 = new Vector3();
	private float night;
	private float strength = DAY_STRENGTH;
	/** The intensities of the Reforged day and night light, the direct one below 0 for the other graphics. */
	private float lightDirect = -1f;
	private float lightAmbient;
	private final MdxShadowCaster caster = new MdxShadowCaster();
	private final List<MdxComplexInstance> casters = new ArrayList<>();
	private final List<MdxComplexInstance> sceneryCasters = new ArrayList<>();
	/** The places in the list of casters of those whose shadows are in view. */
	private int[] inView = new int[256];
	private final IndexSorter nearest = new IndexSorter();
	private final IndexSorter byModel = new IndexSorter();
	private final ShadowCasterChoice choice = new ShadowCasterChoice();
	private final int[] taken = new int[MAX_SCENERY];
	private final int[] covered = new int[MAX_SCENERY];
	/** How far the foot of the caster last passed to shadowInView is from the middle of the view, squared. */
	private float viewDistance;
	private boolean modelShadows;
	private boolean sceneShadows;
	private boolean receiveShadows;
	private int maskFramebuffer;
	private int maskTexture;
	private int maskWidth;
	private int maskHeight;
	private int quadBuffer;
	private ShaderProgram compositeShader;
	private final ShadowReceiver receiver = new ShadowReceiver();
	private final List<MdxComplexInstance> drawnCasters = new ArrayList<>();
	private final List<MdxComplexInstance> drawnScenery = new ArrayList<>();
	private final Matrix4 receiveClip = new Matrix4();
	private final Matrix4 inverseViewProjection = new Matrix4();
	private final Vector3 nearPoint = new Vector3();
	private final Vector3 farPoint = new Vector3();
	private int receiveFramebuffer;
	private int receiveTexture;
	private int receiveSize;
	/** The mask is one part in so many of the size it should have, for want of memory. */
	private int maskPart = 1;
	private boolean receiveUnsupported;
	private boolean maskOutOfMemory;
	private boolean receiveOutOfMemory;

	private void disposeMask() {
		final GL30 gl = this.gl;
		if (this.maskFramebuffer == 0) {
			return;
		}
		gl.glDeleteFramebuffer(this.maskFramebuffer);
		gl.glDeleteTexture(this.maskTexture);
		this.maskFramebuffer = 0;
		this.maskTexture = 0;
		this.maskWidth = 0;
		this.maskHeight = 0;
	}

	/**
	 * Takes the direction and length of the shadows from the main light of the day and night cycle, which keeps one
	 * direction the whole day and night, and their strength from the time of day, or with the Reforged graphics from
	 * that light.
	 *
	 * @param towardLight the unit vector from the ground towards the cycle's main light, or null for the default
	 * @param dayRatio    how far the day is, 0 to 1, with the middle at noon
	 */
	public void setSunLight(final Vector3 towardLight, final float dayRatio) {
		if (towardLight != null) {
			this.sunDirection.set(towardLight);
		}
		final float hour = (dayRatio - (float) Math.floor(dayRatio)) * 24f;
		this.night = hour < 12f ? 1f - smoothStep(5f, 7f, hour) : smoothStep(17f, 19f, hour);
		this.strength = this.lightDirect < 0f ? DAY_STRENGTH + ((NIGHT_STRENGTH - DAY_STRENGTH) * this.night)
				: ShadowStrength.of(this.lightDirect, this.lightAmbient, this.sunDirection.z);
	}

	/** Takes the intensities of the light the Reforged models are lit by at this time of day. */
	void setReforgedLight(final float direct, final float ambient) {
		this.lightDirect = direct;
		this.lightAmbient = ambient;
		this.strength = ShadowStrength.of(direct, ambient, this.sunDirection.z);
	}

	/** 1 at night, 0 by day, following the time of day last passed to setSunLight. */
	float getNight() {
		return this.night;
	}

	private static float smoothStep(final float from, final float to, final float value) {
		final float t = Math.max(0f, Math.min(1f, (value - from) / (to - from)));
		return t * t * (3f - (2f * t));
	}

	/** Sets the shadow light to the light direction with its elevation kept above a limit. */
	private void prepareShadowLight() {
		final float x = this.sunDirection.x;
		final float y = this.sunDirection.y;
		final float horizontal = (float) Math.sqrt((x * x) + (y * y));
		this.shadowLight.set(x, y, Math.max(Math.max(this.sunDirection.z, 0.01f), horizontal / MAX_SHADOW_LENGTH));
	}

	/** Whether the shadow of something at this place, from its foot to the end of its length, could reach the view. */
	private boolean shadowInView(final Matrix4 viewProjection, final float x, final float y, final float z) {
		final float tipX = x - ((this.shadowLight.x / this.shadowLight.z) * CULL_HEIGHT);
		final float tipY = y - ((this.shadowLight.y / this.shadowLight.z) * CULL_HEIGHT);
		final float[] m = viewProjection.val;
		final float footW = (m[Matrix4.M30] * x) + (m[Matrix4.M31] * y) + (m[Matrix4.M32] * z) + m[Matrix4.M33];
		final float tipW = (m[Matrix4.M30] * tipX) + (m[Matrix4.M31] * tipY) + (m[Matrix4.M32] * z) + m[Matrix4.M33];
		if ((footW <= 0f) || (tipW <= 0f)) {
			this.viewDistance = Float.MAX_VALUE;
			return true;
		}
		final Vector3 foot = this.viewHeap.set(x, y, z).prj(viewProjection);
		this.viewDistance = (foot.x * foot.x) + (foot.y * foot.y);
		final Vector3 tip = this.viewHeap2.set(tipX, tipY, z).prj(viewProjection);
		return !(((foot.x < -CULL_EDGE) && (tip.x < -CULL_EDGE)) || ((foot.x > CULL_EDGE) && (tip.x > CULL_EDGE))
				|| ((foot.y < -CULL_EDGE) && (tip.y < -CULL_EDGE)) || ((foot.y > CULL_EDGE) && (tip.y > CULL_EDGE)));
	}

	/** Whether units cast shadows in the shape of their models onto the ground instead of round blobs. */
	public boolean isModelShadows() {
		return this.modelShadows;
	}

	public void setModelShadows(final boolean modelShadows) {
		this.modelShadows = modelShadows;
	}

	/**
	 * Whether buildings, trees and other scenery cast shadows in the shape of their models as well, in place of the
	 * shadow images that are laid under them.
	 */
	public boolean isSceneShadows() {
		return this.modelShadows && this.sceneShadows;
	}

	public void setSceneShadows(final boolean sceneShadows) {
		this.sceneShadows = sceneShadows;
	}

	/**
	 * Whether the models also take the model shadows, of each other and of the scenery, on themselves; only while
	 * the model shadows are on and the GPU has what it takes.
	 */
	public boolean isReceiving() {
		return this.modelShadows && this.receiveShadows && !this.receiveUnsupported;
	}

	public void setReceiveShadows(final boolean receiveShadows) {
		this.receiveShadows = receiveShadows;
	}

	/** The GPU could not make what the models need to take the shadows, which they then go without. */
	public void receiveUnsupported() {
		this.receiveUnsupported = true;
	}

	/** Whether scenery of this model, at this scale, is tall enough to cast a model shadow while scene shadows are on. */
	public boolean castsSceneShadow(final MdxModel model, final float scale) {
		if (!isSceneShadows()) {
			return false;
		}
		final BoundingBox box = model.bounds.getBoundingBox();
		return (box == null) || ((box.max.z * scale) >= SCENERY_MIN_HEIGHT);
	}

	/**
	 * Draws the shapes of the units in view, flattened along the light, into a mask of the world's size. This is done
	 * before the world itself, so that the world's render target is not left and come back to in the middle of the
	 * frame, which a tile based GPU pays for. {@link #compositeUnitShadows} lays the mask over the ground.
	 *
	 * @return whether there is anything in the mask
	 */
	public boolean renderUnitShadowMask(final WebGL webGL, final Scene scene, final Terrain terrain) {
		this.casters.clear();
		this.sceneryCasters.clear();
		if (!this.modelShadows || !GameOptions.get().isUnitShadows()) {
			disposeMask();
			disposeReceiveMap();
			return false;
		}
		if (!scene.show) {
			return false;
		}
		final List<ModelInstance> instances = scene.instances;
		for (int i = 0, n = instances.size(); i < n; i++) {
			final ModelInstance instance = instances.get(i);
			if (instance.rendered && (instance instanceof MdxComplexInstance)) {
				final MdxComplexInstance mdx = (MdxComplexInstance) instance;
				if (mdx.groundShadow) {
					this.casters.add(mdx);
				}
				else if (mdx.sceneryShadow) {
					this.sceneryCasters.add(mdx);
				}
			}
		}
		if (this.casters.isEmpty() && this.sceneryCasters.isEmpty()) {
			return false;
		}
		final GL30 gl = Gdx.gl30;
		final Rectangle rect = scene.camera.rect;
		int width = maskSide(rect.width);
		int height = maskSide(rect.height);
		if ((this.maskFramebuffer == 0) || (width != this.maskWidth) || (height != this.maskHeight)) {
			while (!createMask(gl, width, height)) {
				if (!this.maskOutOfMemory || (this.maskPart >= MASK_PART_LEAST)) {
					Log.error("The mask of the unit shadows cannot be made; drawing without them");
					this.modelShadows = false;
					return false;
				}
				this.maskPart *= 2;
				Log.error("No memory for the mask of the unit shadows; trying a smaller one");
				width = maskSide(rect.width);
				height = maskSide(rect.height);
			}
		}
		// the mask may be on this unit since the last frame, from which the casters' programs can read
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.maskFramebuffer);
		gl.glViewport(0, 0, width, height);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glClearColor(0f, 0f, 0f, 0f);
		gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
		MdxShadowCaster.prepareState(gl);
		final Matrix4 viewProjection = scene.camera.viewProjectionMatrix;
		prepareShadowLight();
		terrain.bindShadowHeights(this.caster, MdxShadowCaster.heightUnit());
		this.caster.beginFrame();
		DrawState.begin();
		try {
			drawCasters(webGL, this.casters, MAX_CASTERS, viewProjection, terrain, false, this.drawnCasters);
			drawCasters(webGL, this.sceneryCasters, MAX_SCENERY, viewProjection, terrain, true, this.drawnScenery);
		}
		finally {
			DrawState.end();
		}
		renderReceiveMap(webGL, gl, scene, terrain);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, RenderScaler.currentTarget());
		gl.glEnable(GL20.GL_SCISSOR_TEST);
		return true;
	}

	private int maskSide(final float side) {
		return Math.max(1, (int) Math.ceil((side * MASK_SCALE) / this.maskPart));
	}

	private void drawCasters(final WebGL webGL, final List<MdxComplexInstance> list, final int limit,
			final Matrix4 viewProjection, final Terrain terrain, final boolean scenery,
			final List<MdxComplexInstance> drawn) {
		this.nearest.clear();
		int count = 0;
		for (int i = 0, n = list.size(); i < n; i++) {
			final MdxComplexInstance instance = list.get(i);
			final float x = instance.worldLocation.x;
			final float y = instance.worldLocation.y;
			if (shadowInView(viewProjection, x, y, terrain.getGroundHeight(x, y))) {
				if (count == this.inView.length) {
					this.inView = Arrays.copyOf(this.inView, count * 2);
				}
				this.inView[count++] = i;
				// A positive float's bits order like the float, so the sort puts the nearest first.
				this.nearest.add(Float.floatToIntBits(this.viewDistance));
			}
		}
		if (count > limit) {
			this.nearest.sort();
			if (scenery && (this.lightDirect >= 0f)) {
				takeCoveredLast(list, count, limit);
			}
			count = limit;
		}
		// The mask is a union, so the order does not matter: casters of one model are drawn together, which keeps
		// its geometry bound.
		this.byModel.clear();
		for (int i = 0; i < count; i++) {
			this.byModel.add(System.identityHashCode(list.get(this.inView[this.nearest.get(i)]).model));
		}
		this.byModel.sort();
		drawn.clear();
		for (int i = 0; i < count; i++) {
			final MdxComplexInstance instance = list.get(this.inView[this.nearest.get(this.byModel.get(i))]);
			drawn.add(instance);
			final float groundZ = terrain.getGroundHeight(instance.worldLocation.x, instance.worldLocation.y);
			// What is in the air has its shadow straight below it, wherever the light is.
			final Vector3 light = (instance.worldLocation.z - groundZ) > AIRBORNE_HEIGHT ? this.straightDown
					: this.shadowLight;
			this.caster.draw(webGL, instance, viewProjection, light, groundZ,
					levelUnder(terrain, instance.worldLocation.x, instance.worldLocation.y, groundZ, light), scenery);
		}
	}

	/**
	 * Puts first the scenery that may cast, from the middle of the view outwards, that whose shadow falls only on other
	 * scenery after all the rest.
	 */
	private void takeCoveredLast(final List<MdxComplexInstance> list, final int count, final int limit) {
		final ShadowCasterChoice choice = this.choice;
		choice.clear();
		for (int i = 0; i < count; i++) {
			final MdxComplexInstance instance = list.get(this.inView[i]);
			final BoundingBox box = instance.model.bounds.getBoundingBox();
			final float scale = instance.worldScale.z;
			if (box == null) {
				choice.add(instance.worldLocation.x, instance.worldLocation.y, CULL_HEIGHT, 0f);
			}
			else {
				choice.add(instance.worldLocation.x, instance.worldLocation.y, box.max.z * scale,
						Math.max(box.max.x - box.min.x, box.max.y - box.min.y) * 0.5f * scale);
			}
		}
		choice.arrange();
		final float shadowX = -(this.shadowLight.x / this.shadowLight.z);
		final float shadowY = -(this.shadowLight.y / this.shadowLight.z);
		int taken = 0;
		int covered = 0;
		for (int i = 0; (i < count) && (taken < limit); i++) {
			final int place = this.nearest.get(i);
			if (!choice.isCovered(place, shadowX, shadowY)) {
				this.taken[taken++] = this.inView[place];
			}
			else if (covered < limit) {
				this.covered[covered++] = this.inView[place];
			}
		}
		System.arraycopy(this.covered, 0, this.taken, taken, limit - taken);
		System.arraycopy(this.taken, 0, this.inView, 0, limit);
		this.nearest.clear();
		for (int i = 0; i < limit; i++) {
			this.nearest.add(i);
		}
	}

	/**
	 * Draws the shapes of the models that were drawn into the ground mask, as they stand, into a depth map seen from
	 * the light that covers the ground in view, and gives the world scene what it reads of it: its models are then
	 * darkened where another model is between them and the light.
	 */
	private void renderReceiveMap(final WebGL webGL, final GL30 gl, final Scene scene, final Terrain terrain) {
		if (!isReceiving() || (this.drawnCasters.isEmpty() && this.drawnScenery.isEmpty())
				|| !ensureReceiveMap(gl)) {
			return;
		}
		if (!fitReceiveMap(scene.camera.viewProjectionMatrix, terrain)) {
			return;
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.receiveFramebuffer);
		gl.glViewport(0, 0, this.receiveSize, this.receiveSize);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		MdxShadowCaster.prepareDepthState(gl);
		gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
		// A slope facing away from the light holds its depth a little behind what the receivers read, and stays lit.
		gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL);
		gl.glPolygonOffset(1.5f, 4f);
		this.caster.beginFrame();
		DrawState.begin();
		try {
			for (int i = 0, n = this.drawnCasters.size(); i < n; i++) {
				this.caster.drawDepth(webGL, this.drawnCasters.get(i), this.receiveClip, false);
			}
			for (int i = 0, n = this.drawnScenery.size(); i < n; i++) {
				this.caster.drawDepth(webGL, this.drawnScenery.get(i), this.receiveClip, true);
			}
		}
		finally {
			DrawState.end();
		}
		gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
		gl.glColorMask(true, true, true, true);
		gl.glDepthFunc(GL20.GL_LEQUAL);
		MdxShadowCaster.prepareState(gl);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.maskFramebuffer);
		this.receiver.texture = this.receiveTexture;
		this.receiver.strength = this.strength;
		this.receiver.stamp++;
		scene.shadowReceiver = this.receiver;
	}

	/**
	 * Places the map: seen along the light, over the ground that the camera sees, with the depth from a little below
	 * the lowest ground to above the tallest thing that casts.
	 *
	 * @return whether the camera sees ground to cover
	 */
	private boolean fitReceiveMap(final Matrix4 viewProjection, final Terrain terrain) {
		final Vector3 toLight = this.viewHeap.set(this.shadowLight).nor();
		final float lx = toLight.x;
		final float ly = toLight.y;
		final float lz = toLight.z;
		float xx = -ly;
		float xy = lx;
		final float xLength = (float) Math.sqrt((xx * xx) + (xy * xy));
		if (xLength > 0.0001f) {
			xx /= xLength;
			xy /= xLength;
		}
		else {
			xx = 1f;
			xy = 0f;
		}
		// The second axis of the map: the light crossed with the first, which has no z.
		final float yx = -lz * xy;
		final float yy = lz * xx;
		final float yz = (lx * xy) - (ly * xx);
		this.inverseViewProjection.set(viewProjection);
		try {
			this.inverseViewProjection.inv();
		}
		catch (final RuntimeException notInvertible) {
			return false;
		}
		this.nearPoint.set(0f, 0f, -1f).prj(this.inverseViewProjection);
		this.farPoint.set(0f, 0f, 1f).prj(this.inverseViewProjection);
		final float centreT = ((this.farPoint.z - this.nearPoint.z) < -0.001f)
				? -this.nearPoint.z / (this.farPoint.z - this.nearPoint.z)
				: 1f;
		final float centreX = this.nearPoint.x + ((this.farPoint.x - this.nearPoint.x) * centreT);
		final float centreY = this.nearPoint.y + ((this.farPoint.y - this.nearPoint.y) * centreT);
		final float groundZ = terrain.getGroundHeight(centreX, centreY);
		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float minY = Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		float minL = Float.MAX_VALUE;
		float maxL = -Float.MAX_VALUE;
		for (int corner = 0; corner < 4; corner++) {
			final float cx = (corner & 1) == 0 ? -1f : 1f;
			final float cy = (corner & 2) == 0 ? -1f : 1f;
			this.nearPoint.set(cx, cy, -1f).prj(this.inverseViewProjection);
			this.farPoint.set(cx, cy, 1f).prj(this.inverseViewProjection);
			final float dz = this.farPoint.z - this.nearPoint.z;
			float t = dz < -0.001f ? (groundZ - this.nearPoint.z) / dz : 1f;
			t = Math.max(0f, Math.min(1f, t));
			float px = this.nearPoint.x + ((this.farPoint.x - this.nearPoint.x) * t);
			float py = this.nearPoint.y + ((this.farPoint.y - this.nearPoint.y) * t);
			float pz = this.nearPoint.z + (dz * t);
			final float reachX = px - this.nearPoint.x;
			final float reachY = py - this.nearPoint.y;
			final float reach = (float) Math.sqrt((reachX * reachX) + (reachY * reachY));
			if (reach > RECEIVE_REACH) {
				final float scale = RECEIVE_REACH / reach;
				px = this.nearPoint.x + (reachX * scale);
				py = this.nearPoint.y + (reachY * scale);
				pz = groundZ;
			}
			final float u = (px * xx) + (py * xy);
			final float v = (px * yx) + (py * yy) + (pz * yz);
			final float l = (px * lx) + (py * ly) + (pz * lz);
			minX = Math.min(minX, u);
			maxX = Math.max(maxX, u);
			minY = Math.min(minY, v);
			maxY = Math.max(maxY, v);
			minL = Math.min(minL, l);
			maxL = Math.max(maxL, l);
		}
		if ((maxX <= minX) || (maxY <= minY)) {
			return false;
		}
		// A square map whose side moves in coarse steps and whose corner stays on the texels of the world: as the
		// camera pans, the texels do not slide over the models, and the edges of the shadows do not crawl.
		final float side = (float) Math.ceil(
				(Math.max(maxX - minX, maxY - minY) + (2f * RECEIVE_MARGIN)) / RECEIVE_SIDE_STEP) * RECEIVE_SIDE_STEP;
		final float texel = side / this.receiveSize;
		minX = (float) Math.floor((((minX + maxX) - side) * 0.5f) / texel) * texel;
		minY = (float) Math.floor((((minY + maxY) - side) * 0.5f) / texel) * texel;
		minL -= RECEIVE_BELOW;
		maxL += RECEIVE_ABOVE / Math.max(lz, 0.25f);
		final float spanX = side;
		final float spanY = side;
		final float spanL = maxL - minL;
		final Matrix4 map = this.receiver.worldToMap;
		setRow(map, 0, xx / spanX, xy / spanX, 0f, -minX / spanX);
		setRow(map, 1, yx / spanY, yy / spanY, yz / spanY, -minY / spanY);
		setRow(map, 2, -lx / spanL, -ly / spanL, -lz / spanL, maxL / spanL);
		setRow(map, 3, 0f, 0f, 0f, 1f);
		final float[] m = map.val;
		final float[] c = this.receiveClip.val;
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 4; col++) {
				final float value = m[(col * 4) + row] * 2f;
				c[(col * 4) + row] = (col == 3) ? value - 1f : value;
			}
		}
		c[3] = 0f;
		c[7] = 0f;
		c[11] = 0f;
		c[15] = 1f;
		this.receiver.size = this.receiveSize;
		this.receiver.depthBias = (RECEIVE_DEPTH_BIAS_TEXELS * texel) / spanL;
		this.receiver.normalBias = RECEIVE_NORMAL_BIAS_TEXELS * texel;
		return true;
	}

	private static void setRow(final Matrix4 matrix, final int row, final float a, final float b, final float c,
			final float d) {
		matrix.val[row] = a;
		matrix.val[4 + row] = b;
		matrix.val[8 + row] = c;
		matrix.val[12 + row] = d;
	}

	private boolean ensureReceiveMap(final GL30 gl) {
		if (this.receiveFramebuffer != 0) {
			return true;
		}
		if (this.receiveSize == 0) {
			this.receiveSize = Gdx.app.getType() == ApplicationType.Android ? RECEIVE_SIZE_MOBILE : RECEIVE_SIZE;
		}
		while ((gl == null) || !createReceiveMap(gl)) {
			if ((gl == null) || !this.receiveOutOfMemory || (this.receiveSize <= RECEIVE_SIZE_LEAST)) {
				Log.error("The map of the shadows on the models cannot be made; drawing without them");
				this.receiveUnsupported = true;
				return false;
			}
			this.receiveSize /= 2;
			Log.error("No memory for the map of the shadows on the models; trying one of " + this.receiveSize);
		}
		return true;
	}

	private boolean createReceiveMap(final GL30 gl) {
		this.gl = gl;
		TargetMemory.begin(gl);
		this.receiveTexture = gl.glGenTexture();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.receiveTexture);
		// 16 bits hold the few thousand units of depth the map spans to well under a unit, at half the bandwidth.
		gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_DEPTH_COMPONENT16, this.receiveSize, this.receiveSize, 0,
				GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_SHORT, null);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		this.receiveFramebuffer = gl.glGenFramebuffer();
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.receiveFramebuffer);
		gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D,
				this.receiveTexture, 0);
		final IntBuffer none = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asIntBuffer();
		none.put(GL20.GL_NONE).flip();
		gl.glDrawBuffers(1, none);
		gl.glReadBuffer(GL20.GL_NONE);
		final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, RenderScaler.currentTarget());
		this.receiveOutOfMemory = TargetMemory.ranOut(gl);
		if (this.receiveOutOfMemory || (status != GL20.GL_FRAMEBUFFER_COMPLETE)) {
			disposeReceiveMap();
			return false;
		}
		return true;
	}

	private void disposeReceiveMap() {
		final GL30 gl = this.gl;
		if (this.receiveFramebuffer == 0) {
			return;
		}
		gl.glDeleteFramebuffer(this.receiveFramebuffer);
		gl.glDeleteTexture(this.receiveTexture);
		this.receiveFramebuffer = 0;
		this.receiveTexture = 0;
	}

	/**
	 * Whether the ground the shadow of something here falls on, from its foot along the light to the tip of a long
	 * shadow and a little to the sides, is level, in which case the shadow needs no search along the light.
	 */
	private boolean levelUnder(final Terrain terrain, final float x, final float y, final float groundZ,
			final Vector3 light) {
		final float dx = -(light.x / light.z) * FLAT_REACH;
		final float dy = -(light.y / light.z) * FLAT_REACH;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		final float sideX = length > 0.001f ? (-dy / length) * FLAT_SIDE : FLAT_SIDE;
		final float sideY = length > 0.001f ? (dx / length) * FLAT_SIDE : 0f;
		for (int i = 0; i < FLAT_PROBES.length; i += 2) {
			final float along = FLAT_PROBES[i];
			final float side = FLAT_PROBES[i + 1];
			final float height = terrain.getGroundHeight(x + (dx * along) + (sideX * side),
					y + (dy * along) + (sideY * side));
			if (Math.abs(height - groundZ) > FLAT_TOLERANCE) {
				return false;
			}
		}
		return true;
	}

	private boolean createMask(final GL30 gl, final int width, final int height) {
		// One channel is all the mask holds; a driver that cannot draw to it gets four.
		return createMask(gl, width, height, GL30.GL_R8, GL30.GL_RED)
				|| (!this.maskOutOfMemory && createMask(gl, width, height, GL20.GL_RGBA, GL20.GL_RGBA));
	}

	private boolean createMask(final GL30 gl, final int width, final int height, final int internalFormat,
			final int format) {
		disposeMask();
		this.gl = gl;
		TargetMemory.begin(gl);
		this.maskTexture = gl.glGenTexture();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.maskTexture);
		gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, format, GL20.GL_UNSIGNED_BYTE, null);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		this.maskFramebuffer = gl.glGenFramebuffer();
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.maskFramebuffer);
		gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D,
				this.maskTexture, 0);
		final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, RenderScaler.currentTarget());
		this.maskOutOfMemory = TargetMemory.ranOut(gl);
		if (this.maskOutOfMemory || (status != GL20.GL_FRAMEBUFFER_COMPLETE)) {
			disposeMask();
			return false;
		}
		this.maskWidth = width;
		this.maskHeight = height;
		return true;
	}

	private void prepareComposite(final WebGL webGL) {
		if (this.compositeShader == null) {
			final GL30 gl = Gdx.gl30;
			this.compositeShader = webGL.createShaderProgram(COMPOSITE_VERTEX, COMPOSITE_FRAGMENT);
			this.gl = gl;
			this.quadBuffer = gl.glGenBuffer();
			final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
			quad.put(new float[] { -1, -1, 1, -1, -1, 1, 1, 1 }).flip();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, 32, quad, GL20.GL_STATIC_DRAW);
		}
	}

	/**
	 * Compiles the programs of the unit shadows while the loading screen is still up, so that the first frame that has
	 * something to shade does not.
	 */
	public void prepare(final WebGL webGL) {
		if (this.modelShadows && GameOptions.get().isUnitShadows()) {
			this.caster.prepare(webGL);
			prepareComposite(webGL);
			if (isReceiving()) {
				ensureReceiveMap(Gdx.gl30);
			}
		}
	}

	/**
	 * The mask of the model shadows on the ground this frame, in the picture's space, for the water to take them as
	 * well; 0 when there is none.
	 */
	public int groundShadowMask() {
		if ((this.maskFramebuffer == 0) || (this.casters.isEmpty() && this.sceneryCasters.isEmpty())) {
			return 0;
		}
		return this.maskTexture;
	}

	/** How much of the light the model shadows on the ground take away. */
	public float groundShadowStrength() {
		return this.strength;
	}

	/**
	 * Lays the mask of {@link #renderUnitShadowMask} over the ground. Seen from low down a shadow reaches past the end of
	 * the ground, so it is drawn at the far plane and only over what is nearer: the sky leaves no depth.
	 */
	public void compositeUnitShadows(final WebGL webGL) {
		if ((this.maskFramebuffer == 0) || (this.casters.isEmpty() && this.sceneryCasters.isEmpty())) {
			return;
		}
		final GL30 gl = Gdx.gl30;
		prepareComposite(webGL);
		webGL.useShaderProgram(this.compositeShader);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.maskTexture);
		this.compositeShader.setUniformi("u_mask", 0);
		this.compositeShader.setUniformf("u_texel", EDGE_SOFTNESS / this.maskWidth, EDGE_SOFTNESS / this.maskHeight);
		this.compositeShader.setUniformf("u_strength", this.strength);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		gl.glDepthFunc(GL20.GL_GREATER);
		gl.glDepthMask(false);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glEnable(GL20.GL_BLEND);
		gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
		this.compositeShader.setVertexAttribute("a_position", 2, GL20.GL_FLOAT, false, 0, 0);
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);
		gl.glDepthFunc(GL20.GL_LEQUAL);
		gl.glDepthMask(true);
	}

	public void dispose() {
		if (this.gl != null) {
			this.gl.glDeleteFramebuffer(this.framebufferName);
			this.gl.glDeleteTexture(this.depthTexture);
			this.gl.glDeleteBuffer(this.quadBuffer);
			this.quadBuffer = 0;
		}
		disposeMask();
		disposeReceiveMap();
	}

	/**
	 * No depth map is drawn: the terrain shaders do not read one, so a framebuffer cleared every frame only cost tile
	 * based GPUs a render pass. Unit, building and doodad shadows are the ground splats and the terrain's shadow map.
	 */
	public boolean setup(final WebGL webGL) {
		prepareShadowMatrix();
		return true;
	}

	/**
	 * @return
	 */
	public Matrix4 prepareShadowMatrix() {
		final Vector3 lightInvDir = this.shadowVector;
		lightInvDir.set(500f, 2000, 2000);

		// Compute the MVP matrix from the light's point of view
		this.depthProjectionMatrix.setToOrtho(-10, 10, -10, 10, -10, 20);
		this.depthViewMatrix.set(this.depthProjectionMatrix);
		this.depthViewMatrix.setToLookAt(lightInvDir, Vector3.Zero, RenderMathUtils.VEC3_UNIT_Y);
		this.depthModelMatrix.idt();
		this.depthMVP.set(this.depthProjectionMatrix).mul(this.depthViewMatrix).mul(this.depthModelMatrix);

//		this.shader.setUniformMatrix("depthMVP", this.depthMVP);

		this.biasMatrix.val[Matrix4.M00] = 0.5f;
		this.biasMatrix.val[Matrix4.M10] = 0.0f;
		this.biasMatrix.val[Matrix4.M20] = 0.0f;
		this.biasMatrix.val[Matrix4.M30] = 0.5f;
		this.biasMatrix.val[Matrix4.M01] = 0.0f;
		this.biasMatrix.val[Matrix4.M11] = 0.5f;
		this.biasMatrix.val[Matrix4.M21] = 0.0f;
		this.biasMatrix.val[Matrix4.M31] = 0.5f;
		this.biasMatrix.val[Matrix4.M02] = 0.0f;
		this.biasMatrix.val[Matrix4.M12] = 0.0f;
		this.biasMatrix.val[Matrix4.M22] = 0.5f;
		this.biasMatrix.val[Matrix4.M32] = 0.5f;
		this.biasMatrix.val[Matrix4.M03] = 0.0f;
		this.biasMatrix.val[Matrix4.M13] = 0.0f;
		this.biasMatrix.val[Matrix4.M23] = 0.0f;
		this.biasMatrix.val[Matrix4.M33] = 1.0f;
		this.depthBiasMVP.set(this.biasMatrix).mul(this.depthMVP);

		return this.depthMVP;
	}

	public void beginShadowMap(final WebGL webGL) {
		IS_SHADOW_MAPPING = true;

		Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.framebufferName);
		Extensions.dynamicShadowExtension.glFramebufferTexture(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
				this.depthTexture, 0);

		Extensions.dynamicShadowExtension.glDrawBuffer(GL30.GL_NONE); // No color buffer is drawn to.
		Gdx.gl30.glViewport(0, 0, 1024, 1024);

	}

	public Matrix4 getDepthBiasMVP() {
		return this.depthBiasMVP;
	}

	// Don't forget to change viewport back
	public void endShadowMap() {
		IS_SHADOW_MAPPING = false;
		Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, RenderScaler.currentTarget());
	}

	public int getDepthTexture() {
		return this.depthTexture;
	}

	public static final String vertexShader = "#version 330 core\r\n" + //
			"\r\n" + //
			"// Input vertex data, different for all executions of this shader.\r\n" + //
			"layout(location = 0) in vec3 vertexPosition_modelspace;\r\n" + //
			"\r\n" + //
			"// Values that stay constant for the whole mesh.\r\n" + //
			"uniform mat4 depthMVP;\r\n" + //
			"\r\n" + //
			"void main(){\r\n" + //
			" gl_Position =  depthMVP * vec4(vertexPosition_modelspace,1);\r\n" + //
			"}";

	public static final String fragmentShader = "#version 330 core\r\n" + //
			"\r\n" + //
			"// Ouput data\r\n" + //
			"layout(location = 0) out float fragmentdepth;\r\n" + //
			"\r\n" + //
			"void main(){\r\n" + //
			"    // Not really needed, OpenGL does it anyway\r\n" + //
			"    fragmentdepth = gl_FragCoord.z;\r\n" + //
			"}";
	private int depthTexture;
	private int framebufferName;

}
