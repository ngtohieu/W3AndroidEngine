package com.etheller.warsmash.viewer5;

import com.etheller.warsmash.util.IndexSorter;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.gl.BoneAtlas;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.handlers.mdx.EmitterGroup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.EmitterStaging;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;

/**
 * A scene.
 *
 * Every scene has its own list of model instances, and its own camera and
 * viewport.
 *
 * In addition, in Ghostwolf's original code every scene may have its own
 * AudioContext if enableAudio() is called. If audo is enabled, the
 * AudioContext's listener's location will be updated automatically. Note that
 * due to browser policies, this may be done only after user interaction with
 * the web page.
 *
 * In "Warsmash", we are starting from an attempt to replicate Ghostwolf, but
 * audio is always on in LibGDX generally. So we will probably simplify or skip
 * over those behaviors other than a boolean on/off toggle for audio.
 */
public abstract class Scene {

	public final ModelViewer viewer;
	public int visibleCells;
	public int visibleInstances;
	public final Camera camera;
	public int updatedParticles;
	public boolean audioEnabled;
	public AudioContext audioContext;

	public final List<ModelInstance> instances;
	public int currentInstance;
	public final List<ModelInstance> batchedInstances;
	private BoneAtlas boneAtlas;
	public int currentBatchedInstance;
	public final EmittedObjectUpdater emitterObjectUpdater;
	private final List<ModelInstance> afterlifeInstances = new ArrayList<>();
	private final Map<TextureMapper, RenderBatch> batches;
	/** The batches as they were made, to go over them every frame without an iterator. */
	private final List<RenderBatch> batchList = new ArrayList<>();
	private final IndexSorter depthOrder = new IndexSorter();
	private ModelInstance[] sorted = new ModelInstance[64];
	private final EmitterStaging emitterStaging = new EmitterStaging();
	/**
	 * Similar to WebGL's own `alpha` parameter.
	 *
	 * If false, the scene will be cleared before rendering, meaning that scenes
	 * behind it won't be visible through it.
	 *
	 * If true, alpha works as usual.
	 */
	public boolean alpha = false;
	/** Draws HD models with their texture colour alone, as for a sky that no light of the world reaches. */
	public boolean unlit = false;
	/** The shadows the models of this scene take from each other, or null when they take none. */
	public ShadowReceiver shadowReceiver;
	public Color backgroundColor = Color.BLACK;
	private final SceneLightManager lightManager;
	public FogSettings fogSettings = new FogSettings();
	public boolean show = true;
	/** Where the scene may draw, when that is less than its camera's viewport (a cropped view of the scene). */
	public Rectangle clip;
	/** The part of its camera's viewport the scene is drawn at, into a render target of that part of the screen. */
	private float renderScale = 1f;
	/** Instances whose isolated update is waiting to run together on the workers. */
	private final List<SceneUpdateWorkers.Deferred> deferred = new ArrayList<>();
	private boolean collecting;
	private boolean flushing;

	public Scene(final ModelViewer viewer, final SceneLightManager lightManager) {
		final CanvasProvider canvas = viewer.canvas;
		this.viewer = viewer;
		this.camera = new Camera();
		this.fogSettings.origin = this.camera.location;

		this.updatedParticles = 0;

		this.audioEnabled = false;
		this.audioContext = null;

		// Use the whole canvas, and standard perspective projection values.
		this.camera.viewport(new Rectangle(0, 0, canvas.getWidth(), canvas.getHeight()));
		this.camera.perspective((float) (Math.PI / 4), canvas.getWidth() / canvas.getHeight(), 8, 10000);

		this.instances = new ArrayList<>();
		this.currentInstance = 0;

		this.batchedInstances = new ArrayList<>();
		this.currentBatchedInstance = 0;

		this.emitterObjectUpdater = new EmittedObjectUpdater();

		this.batches = new HashMap<>();
		this.visibleCells = 0;
		this.visibleInstances = 0;

		this.lightManager = lightManager;
	}

	public boolean enableAudio() {
		if (this.audioContext == null) {
			final boolean world = this instanceof WorldScene;
			this.audioContext = Extensions.audio.createContext(world);
			this.audioContext.world = world;
			// Without 3D sound the backend's listener is shared and keeps nothing, yet world sounds still fade with
			// distance from the camera and come from its side.
			if (world && !this.audioContext.listener.is3DSupported()) {
				this.audioContext.listener = new AudioContext.Listener.Placed();
			}
		}
		if (!this.audioContext.isRunning()) {
			this.audioContext.resume();
		}
		this.audioEnabled = this.audioContext.isRunning();
		return this.audioEnabled;
	}

	public void disableAudio() {
		if (this.audioContext != null) {
			this.audioContext.suspend();
		}
		this.audioEnabled = false;
	}

	public boolean addInstance(final ModelInstance instance) {
		if (instance.scene != this) {
			if (instance.scene != null) {
				instance.scene.removeInstance(instance);
			}

			instance.scene = this;

			// Only allow instances that are actually ok to be added the scene. One made before its model was built
			// may still be waiting for its turn to load after the model is ok; it is placed when it loads.
			if (instance.model.ok && (!instance.isWaiting() || instance.lazyLoad)) {
				place(instance);
				return true;
			}
		}

		return false;
	}

	/** Adds an instance that was given this scene before its model was built, as {@link #addInstance} would have. */
	void instanceLoaded(final ModelInstance instance) {
		if (instance.model.ok) {
			place(instance);
		}
	}

	private void place(final ModelInstance instance) {
		instance.seen();
		// predict x and y of model
		float x, y;
		if (instance.dirty) {
			// TODO this is an incorrect, predicted location for dirty case
			if ((instance.parent != null) && !instance.dontInheritTranslation) {
				x = instance.parent.localLocation.x + instance.localLocation.x;
				y = instance.parent.localLocation.y + instance.localLocation.y;
			}
			else {
				x = instance.localLocation.x;
				y = instance.localLocation.y;
			}
		}
		else {
			x = instance.worldLocation.x;
			y = instance.worldLocation.y;
		}
		instanceMoved(instance, x, y);
		instanceAdded(instance);
	}

	public abstract void instanceMoved(ModelInstance instance, float x, float y);

	protected void instanceAdded(final ModelInstance instance) {
	}

	public boolean removeInstance(final ModelInstance instance) {
		if (instance.scene == this) {
			instance.removeLights(this);
			for (int i = 0, l = instance.childrenInstances.size(); i < l; i++) {
				instance.childrenInstances.get(i).detach();
			}
			innerRemove(instance);

			instance.scene = null;
			this.instances.remove(instance);

			return true;
		}
		return false;
	}

	/**
	 * Takes an instance out of the world as {@link #removeInstance} does, but lets the particles it already made live
	 * out their lifetime; it leaves the scene when the last of them is gone.
	 * 
	 * @return false when there are no such particles and nothing was done, so the caller removes it as usual
	 */
	public boolean leaveParticles(final ModelInstance instance) {
		if ((instance.scene != this) || !instance.hasParticlesAlive()) {
			return false;
		}
		instance.beginAfterlife();
		addAfterlife(instance);
		return true;
	}

	/**
	 * Takes an instance out of the world as {@link #removeInstance} does, its particles too, but lets the marks its
	 * events made on the ground (blood, footprints) stay for their own time.
	 *
	 * @return false when there are no such marks and nothing was done, so the caller removes it as usual
	 */
	public boolean leaveGroundMarks(final ModelInstance instance) {
		if ((instance.scene != this) || !instance.hasGroundMarksAlive()) {
			return false;
		}
		instance.beginAfterlifeOfMarks();
		addAfterlife(instance);
		return true;
	}

	private void addAfterlife(final ModelInstance instance) {
		instance.removeLights(this);
		// What hung on it is out of the scene, and must not be updated with it as long as it stays.
		for (int i = instance.childrenInstances.size() - 1; i >= 0; i--) {
			final ModelInstance child = instance.childrenInstances.get(i);
			child.detach();
			child.setParent(null);
		}
		this.afterlifeInstances.add(instance);
	}

	/** Takes away at once what {@link #leaveParticles} and {@link #leaveGroundMarks} left. */
	public void endAfterlives() {
		for (final ModelInstance instance : this.afterlifeInstances) {
			removeInstance(instance);
		}
		this.afterlifeInstances.clear();
	}

	private void removeFinishedAfterlives() {
		for (int i = this.afterlifeInstances.size() - 1; i >= 0; i--) {
			final ModelInstance instance = this.afterlifeInstances.get(i);
			if (instance.scene != this) {
				this.afterlifeInstances.remove(i);
			}
			else if (!instance.hasParticlesAlive()) {
				this.afterlifeInstances.remove(i);
				removeInstance(instance);
				instance.retire();
			}
		}
	}

	protected abstract void innerRemove(ModelInstance instance);

	public abstract void clear();

	public boolean detach() {
		if (this.viewer != null) {
			return this.viewer.removeScene(this);
		}
		return false;
	}

	public void addToBatch(final ModelInstance instance) {
		// Removed after this frame's update: its batch would be made for no scene and kept for the scene's lifetime.
		if (instance.scene != this) {
			return;
		}

		final TextureMapper textureMapper = instance.textureMapper;
		RenderBatch batch = this.batches.get(textureMapper);

		if (batch == null) {
			batch = instance.getBatch(textureMapper);

			this.batches.put(textureMapper, batch);
			this.batchList.add(batch);
		}

		batch.add(instance);
	}

	public void update(final float dt) {
		this.camera.update();

		if (this.audioEnabled) {
			final float x = this.camera.location.x;
			final float y = this.camera.location.y;
			final float z = this.camera.location.z;
			final float forwardX = this.camera.directionY.x;
			final float forwardY = this.camera.directionY.y;
			final float forwardZ = this.camera.directionY.z;
			final float upX = this.camera.directionZ.x;
			final float upY = this.camera.directionZ.y;
			final float upZ = this.camera.directionZ.z;
			final AudioContext.Listener listener = this.audioContext.listener;

			listener.setPosition(x, y, z);
			listener.setOrientation(forwardX, forwardY, forwardZ, upX, upY, upZ);
			this.audioContext.updateLoops();
		}

		final int frame = this.viewer.frame;

		this.currentInstance = 0;
		this.currentBatchedInstance = 0;

		final long updateStart = PerfStats.microStart();
		this.collecting = true;
		boolean updated = false;
		try {
			innerUpdate(dt, frame);
			updated = true;
		}
		finally {
			this.collecting = false;
			if (!updated) {
				this.deferred.clear();
			}
		}
		flushDeferred();
		PerfStats.micro(PerfStats.Micro.INSTANCE_UPDATE, updateStart);

		for (int i = this.batchedInstances.size() - 1; i >= this.currentBatchedInstance; i--) {
			this.batchedInstances.remove(i);
		}

		for (int i = this.instances.size() - 1; i >= this.currentInstance; i--) {
			this.instances.remove(i);
		}
		final long sortStart = PerfStats.microStart();
		sortByDepth();
		PerfStats.micro(PerfStats.Micro.INSTANCE_SORT, sortStart);

		if (this.boneAtlas == null) {
			this.boneAtlas = new BoneAtlas(this.viewer.gl);
		}
		final long packStart = PerfStats.microStart();
		this.boneAtlas.begin();
		for (int i = 0, n = this.instances.size(); i < n; i++) {
			this.instances.get(i).packBones(this.boneAtlas);
		}
		this.boneAtlas.upload();
		PerfStats.micro(PerfStats.Micro.BONE_PACK, packStart);

		final long emitterStart = PerfStats.microStart();
		this.emitterObjectUpdater.update(dt);
		PerfStats.micro(PerfStats.Micro.EMITTER_UPDATE, emitterStart);
		this.updatedParticles = this.emitterObjectUpdater.objects.size();
		removeFinishedAfterlives();

	}

	/** The farthest first; those equally far as they were found. */
	private void sortByDepth() {
		final List<ModelInstance> instances = this.instances;
		final IndexSorter order = this.depthOrder;
		final int count = instances.size();
		order.clear();
		for (int i = 0; i < count; i++) {
			order.add(IndexSorter.descending(instances.get(i).depth));
		}
		if (!order.sort()) {
			return;
		}
		if (this.sorted.length < count) {
			this.sorted = new ModelInstance[Math.max(count, this.sorted.length * 2)];
		}
		for (int i = 0; i < count; i++) {
			this.sorted[i] = instances.get(order.get(i));
		}
		for (int i = 0; i < count; i++) {
			instances.set(i, this.sorted[i]);
		}
		Arrays.fill(this.sorted, 0, count, null);
	}

	protected abstract void innerUpdate(float dt, int frame);

	/**
	 * Queues an instance whose update is being made now so its isolated part runs with the others' after the scene
	 * has gone over all instances. False when nothing is collected (the caller then updates the instance itself).
	 */
	public boolean defer(final SceneUpdateWorkers.Deferred instance) {
		if (!this.collecting) {
			return false;
		}
		this.deferred.add(instance);
		return true;
	}

	/**
	 * Finishes the queued updates, so an update that follows can rely on everything that was queued before it having
	 * happened first.
	 */
	public void flushDeferred() {
		if (this.flushing || this.deferred.isEmpty()) {
			return;
		}
		this.flushing = true;
		final boolean wasCollecting = this.collecting;
		// What the finishing parts do is not queued again.
		this.collecting = false;
		try {
			SceneUpdateWorkers.run(this.deferred);
		}
		finally {
			this.deferred.clear();
			this.collecting = wasCollecting;
			this.flushing = false;
		}
	}

	public void setRenderScale(final float renderScale) {
		this.renderScale = renderScale;
	}

	/** A screen coordinate or length at a render scale; at 1 it is the plain truncation. */
	public static int scaled(final float value, final float scale) {
		return (int) (value * scale);
	}

	private void applyViewport(final GL20 gl) {
		final Rectangle viewport = this.camera.rect;
		gl.glViewport(scaled(viewport.x, this.renderScale), scaled(viewport.y, this.renderScale),
				scaled(viewport.width, this.renderScale), scaled(viewport.height, this.renderScale));
	}

	/**
	 * A part of the screen, in pixels, that the interface covers: nothing of this scene is drawn there. Empty for none.
	 */
	public final Rectangle covered = new Rectangle();

	public void startFrame() {
		final GL20 gl = this.viewer.gl;
		final Rectangle viewport = this.camera.rect;

		// Set the viewport
		applyViewport(gl);

		// Allow to render only in the viewport
		final Rectangle drawn = this.clip != null ? this.clip : viewport;
		gl.glScissor(scaled(drawn.x, this.renderScale), scaled(drawn.y, this.renderScale),
				scaled(drawn.width, this.renderScale), scaled(drawn.height, this.renderScale));

		// The interface drawing leaves the depth test off.
		gl.glEnable(GL20.GL_DEPTH_TEST);
		// If this scene doesn't want alpha, clear it.
		gl.glDepthMask(true);
		// A hidden scene draws nothing: its background would cover what a map puts in its place.
		if (!this.alpha && this.show) {
			gl.glClearColor(this.backgroundColor.r, this.backgroundColor.g, this.backgroundColor.b,
					this.backgroundColor.a);
			gl.glClear(GL20.GL_DEPTH_BUFFER_BIT | GL20.GL_COLOR_BUFFER_BIT);
		}
		else {
			Gdx.gl30.glClear(GL30.GL_DEPTH_BUFFER_BIT);
		}
		if (this.covered.width > 0) {
			// The nearest depth there makes every fragment fail the test before it is shaded.
			gl.glScissor(scaled(this.covered.x, this.renderScale), scaled(this.covered.y, this.renderScale),
					scaled(this.covered.width, this.renderScale), scaled(this.covered.height, this.renderScale));
			gl.glClearDepthf(0);
			gl.glClearColor(0, 0, 0, 1);
			gl.glClear(GL20.GL_DEPTH_BUFFER_BIT | GL20.GL_COLOR_BUFFER_BIT);
			gl.glClearDepthf(1);
			gl.glScissor(scaled(drawn.x, this.renderScale), scaled(drawn.y, this.renderScale),
					scaled(drawn.width, this.renderScale), scaled(drawn.height, this.renderScale));
		}
		this.lightManager.update();
	}

	public void renderOpaque() {
		if (!this.show) {
			return;
		}
		applyViewport(this.viewer.gl);

		// Clear all of the batches.
		for (int i = 0, n = this.batchList.size(); i < n; i++) {
			this.batchList.get(i).clear();
		}

		// Add all of the batched instances to batches.
		for (int i = 0, n = this.batchedInstances.size(); i < n; i++) {
			final ModelInstance instance = this.batchedInstances.get(i);
			addToBatch(instance);
		}

		beginModelState();
		try {
			// Render all of the batches.
			for (int i = 0, n = this.batchList.size(); i < n; i++) {
				this.batchList.get(i).renderOpaque();
			}

			// Render all of the opaque things of non-batched instances.
			final long opaqueStart = PerfStats.microStart();
			for (int i = 0, n = this.instances.size(); i < n; i++) {
				final ModelInstance instance = this.instances.get(i);
				instance.renderOpaque(this.camera.viewProjectionMatrix);
			}
			PerfStats.micro(PerfStats.Micro.OPAQUE_MODELS, opaqueStart);
			PerfStats.count(PerfStats.Count.VISIBLE_INSTANCES, this.instances.size());
		}
		finally {
			EmitterGroup.endSession();
			DrawState.end();
		}
	}

	public void renderOpaque(final DynamicShadowManager dynamicShadowManager, final WebGL webGL) {
		if (!this.show) {
			return;
		}
		final Matrix4 depthMatrix = dynamicShadowManager.prepareShadowMatrix();
		dynamicShadowManager.beginShadowMap(webGL);
		Gdx.gl30.glDepthMask(true);
		Gdx.gl30.glClear(GL20.GL_DEPTH_BUFFER_BIT | GL20.GL_COLOR_BUFFER_BIT);
		Gdx.gl30.glDisable(GL30.GL_SCISSOR_TEST);

		dynamicShadowManager.endShadowMap();
		applyViewport(this.viewer.gl);
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);
	}

	/**
	 * Renders all translucent things in this scene. Automatically applies the
	 * camera's viewport.
	 */
	public void renderTranslucent() {
		if (!this.show) {
			return;
		}
		applyViewport(this.viewer.gl);

		for (int i = 0, n = this.instances.size(); i < n; i++) {
			this.instances.get(i).stageEmitters(this.emitterStaging);
		}
		this.emitterStaging.upload(this.viewer);

		beginModelState();
		try {
			// Render all of the batches.
			for (int i = 0, n = this.batchList.size(); i < n; i++) {
				this.batchList.get(i).renderTranslucent();
			}

			final long translucentStart = PerfStats.microStart();
			for (int i = 0, n = this.instances.size(); i < n; i++) {
				final ModelInstance instance = this.instances.get(i);
				instance.renderTranslucent();
			}
			PerfStats.micro(PerfStats.Micro.TRANSLUCENT_MODELS, translucentStart);
		}
		finally {
			EmitterGroup.endSession();
			DrawState.end();
		}
	}

	/**
	 * The models of the world are all drawn by the model drawing, which sets blend, culling and depth state only
	 * through {@link DrawState}; the other scenes also hold things that draw in their own ways.
	 */
	private void beginModelState() {
		if (this instanceof WorldScene) {
			DrawState.begin();
		}
	}

	public void dispose() {
		if (this.boneAtlas != null) {
			this.boneAtlas.dispose();
		}
		this.lightManager.dispose();
	}

	public void addLight(final SceneLightInstance lightInstance) {
		this.lightManager.add(lightInstance);
	}

	public void removeLight(final SceneLightInstance lightInstance) {
		this.lightManager.remove(lightInstance);
	}


	public SceneLightManager getLightManager() {
		return this.lightManager;
	}
}
