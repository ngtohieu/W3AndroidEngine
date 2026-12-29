package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.GenericNode;
import com.etheller.warsmash.viewer5.Emitter;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RenderBatch;
import com.etheller.warsmash.viewer5.SceneUpdateWorkers;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.UpdatableObject;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.viewer5.gl.BoneAtlas;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;

public class MdxComplexInstance extends ModelInstance implements SceneUpdateWorkers.Deferred {
	private static final Vector3 intersectionHeap = new Vector3();

	public List<LightInstance> lights = Collections.emptyList();
	public List<AttachmentInstance> attachments = Collections.emptyList();
	public List<ParticleEmitter> particleEmitters = Collections.emptyList();
	public List<ParticleEmitter2> particleEmitters2 = Collections.emptyList();
	public List<RibbonEmitter> ribbonEmitters = Collections.emptyList();
	public List<EventObjectEmitter<?, ?>> eventObjectEmitters = Collections.emptyList();
	/** Null until the instance is loaded and its nodes are first needed, see {@link #ensureSkeleton()}. */
	public MdxNode[] nodes;
	public SkeletalNode[] sortedNodes;
	/** Loaded, with the nodes not made yet. */
	private boolean skeletonPending;
	/** Its nodes went to other instances while it was not in view; what hung on them stayed, see {@link #letGoOfNodes()}. */
	private boolean nodesLetGo;
	/** Where the emission of each of its particle emitters was then; null for one that has none or was always in view. */
	private float[] keptEmission;
	/** Whether a node was turned by hand since the sequence last set them all. */
	private boolean turnedByHand;
	/** The models whose attachments were being made when this instance loaded (see attachingModels), or null. */
	private MdxModel[] attachingContext;
	public int frame = 0;
	public float floatingFrame = 0;
	// Global sequences
	public int counter = 0;
	public int sequence = -1;
	public SequenceLoopMode sequenceLoopMode = SequenceLoopMode.NEVER_LOOP;
	public boolean sequenceEnded = false;
	/** Called when the sequence reaches its end, so an owner that only reacts to the end need not poll every frame. */
	public Runnable sequenceEndObserver;
	/** Called when the model of an instance made before its file was read is built, see {@link #isWaiting()}. */
	public Runnable modelLoadedObserver;
	private int teamColor = -1;
	/** Plain white for most instances: they read this array, which nothing writes to, until a color is set (see {@link #ownVertexColor()}). */
	public float[] vertexColor = WHITE_VERTEX_COLOR;
	/** Whether this model casts its shape as a shadow onto the ground below it. */
	public boolean groundShadow;
	/** Trees and other scenery whose shadow is drawn after those of the units, when there is room for it. */
	public boolean sceneryShadow;
	// Particles do not spawn when the sequence is -1, or when the sequence finished
	// and it's not repeating
	public boolean allowParticleSpawn = false;
	/** Whether an emitter of models made it, or it is attached to such a one: its own emitters of models emit nothing. */
	public boolean emitted = false;
	// If forced is true, everything will update regardless of variancy.
	// Any later non-forced update can then use variancy to skip updating things.
	// It is set to true every time the sequence is set with setSequence().
	public boolean forced = true;
	/** The spoken line whose face bones replace the sequence's while it plays; null for every instance but a talking HD portrait. */
	private FaceFxPlayback facePlayback;
	public float[][] geosetColors;
	public float[] layerAlphas;
	public int[] layerTextures;
	private static final float[] WHITE_VERTEX_COLOR = { 1, 1, 1, 1 };
	/** What a layer without a texture animation shows, shared by all of them as nothing writes to it. */
	private static final float[] UV_NOT_ANIMATED = { 0, 0, 0, 1, 1 };
	public float[][] uvAnims;
	/** The world matrices of the nodes in the order of nodes, so that the bones' come first in one run. */
	private float[] nodeMatrices;
	private int hiddenBones;
	/** The world rotations and scales of the nodes, {@link SkeletalNode#EXTRA_STRIDE} values each. */
	private float[] nodeExtras;
	/** Whether a node of the bones was posed; until then the bones of the instance are all zero. */
	private boolean bonesPosed;
	private static float[] noBones = new float[0];
	private static float[] shownBones = new float[0];
	private static final Matrix4 hiddenBoneMatrix = new Matrix4();
	private static final Vector3 hiddenBonePivot = new Vector3();
	// Only for frames in which the instance was not packed into its scene's bone atlas.
	private DataTexture boneTexture;
	private boolean boneTextureStale = true;
	/** Whether it is drawn with matrices: those of its bones, or its own place where a mesh has no bones. */
	private boolean hasBones;
	private BoneAtlas packedAtlas;
	private int packedStamp;
	private int packedBase;
	/** Where it is packed in that atlas, and whether the matrices are other ones since. */
	private BoneAtlas.Place packedPlace;
	/** What the nodes were taken from, if they were another instance's before. */
	private MdxSkeleton skeleton;
	private boolean packedStale = true;
	/** Nothing is replaced in most instances: they read this one array. */
	private static final Texture[] NO_REPLACEABLE_TEXTURES = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
	/** Never written to: an instance that gets another texture takes another set, see {@link #replaced}. */
	public Texture[] replaceableTextures = NO_REPLACEABLE_TEXTURES;
	/** Layers of the team glow (replaceable texture 2) are left out of the drawing. */
	public boolean teamGlowHidden;
	/** The ground this instance is drawn as part of, or null for one drawn on its own. */
	public GroundShading groundShading;
	/** The ground whose fog of war darkens this instance where it stands, or null for one the fog leaves alone. */
	public GroundFog groundFog;
	// Only instances of a team colored or skinned HD model have these.
	public Texture[] replaceableTextures_diffuse;
	public Texture[] replaceableTextures_normal;
	public Texture[] replaceableTextures_orm;
	private float animationSpeed = 1.0f;
	private float blendTime;
	private float blendTimeRemaining;
	private boolean blendedLastUpdate;
	public boolean additiveOverrideMeshMode = false;
	/** A still copy of a model (a fog ghost) shows no particles, ribbons or event effects of its own. */
	public boolean emittersSuppressed = false;
	/** The sounds of the model's event objects are not heard. */
	public boolean eventSoundsOff;
	private boolean hasAnyUnselectableMesh = false;
	/** Only the particles and ribbons made before it was taken out of the world are drawn, until they are gone. */
	boolean afterlife;
	/** An afterlife for the marks on the ground alone: they lie still, so the skeleton is not posed for them. */
	private boolean afterlifeOfMarks;
	/** Its geosets are not drawn, its emitters are: an effect on a unit that is drawn with no alpha at all. */
	private boolean geosetsHidden;

	/**
	 * The sequence, and what the camera faced, since when only the nodes of the {@link SequenceMotion} are updated: the
	 * others came out the same as the frame before. What it faced is null while every node is.
	 */
	private Object settledOrientation;
	private int settledSequence;

	/** Per node: 0 nothing to update, 1 the node's object is updated hidden, 2 visible (see updateShared). */
	private byte[] heldObjects;
	private float heldDt;
	private boolean heldForced;
	private Scene heldScene;

	/** Whether the nodes and batches hold what the values below give, so the same ones again change nothing. */
	private boolean poseKept;
	private int poseSequence;
	private int poseFrame;
	private int poseCounter;
	/** The part of the blend into the sequence, 0 without one. */
	private float poseBlendRatio;
	/** The {@link Camera#getOrientation()} the billboarded nodes were turned to; null without one. */
	private Object poseOrientation;

	/** Most instances have none of a kind of these, so they share the empty list until the first one is added. */
	private static <T> List<T> growable(final List<T> list) {
		return list == Collections.EMPTY_LIST ? new ArrayList<>(2) : list;
	}

	// Models whose instances are attaching their attachment models right now (the instances load on one thread).
	private static final List<MdxModel> attachingModels = new ArrayList<>();

	public MdxComplexInstance(final MdxModel model) {
		super(model);
	}

	@Override
	public void load() {
		final MdxModel model = (MdxModel) this.model;

		this.geosetColors = new float[model.geosets.size()][];
		for (int i = 0, l = model.geosets.size(); i < l; i++) {
			this.geosetColors[i] = new float[4];
			if (model.geosets.get(i).unselectable) {
				this.hasAnyUnselectableMesh = true;
			}
		}

		this.layerAlphas = new float[model.layers.size()];
		this.layerTextures = new int[model.layers.size()];
		this.uvAnims = new float[model.layers.size()][];
		for (int i = 0, l = model.layers.size(); i < l; i++) {
			this.layerAlphas[i] = 0;
			this.layerTextures[i] = 0;
			this.uvAnims[i] = model.layers.get(i).textureAnimation == null ? UV_NOT_ANIMATED : new float[5];
		}

		this.bonesPosed = false;
		this.poseKept = false;
		this.attachingContext = attachingModels.isEmpty() ? null : attachingModels.toArray(new MdxModel[0]);
		this.skeletonPending = true;
		this.nodesLetGo = false;

		// If the sequence was changed before the model was loaded, reset it now that
		// the model loaded.
		setSequence(this.sequence);

		this.hasBones = (model.bones.size() != 0) || !model.geosets.isEmpty();
	}

	/**
	 * Makes the nodes of a loaded instance and the lights, attachments and emitters that hang on them, which wait until
	 * the instance is first updated or drawn or its nodes are asked for: most units, buildings and the models attached
	 * to them on a big map are never in view, and nothing of theirs changes before then.
	 *
	 * @return false while the instance is not loaded
	 */
	private boolean ensureSkeleton() {
		if (this.skeletonPending) {
			buildSkeleton();
		}
		return this.sortedNodes != null;
	}

	/** The same for whoever reads the nodes of an instance that may not be in view: they are where they would be. */
	private boolean ensurePosedSkeleton() {
		if (!this.nodesLetGo) {
			return ensureSkeleton();
		}
		buildSkeleton();
		updateNodes(0, true, true);
		if (this.heldObjects != null) {
			// what hangs on the nodes is not updated with them
			Arrays.fill(this.heldObjects, (byte) 0);
		}
		return true;
	}

	/** Whether the instance is loaded, so that it has nodes or makes them when they are asked for. */
	private boolean hasSkeleton() {
		return this.skeletonPending || (this.sortedNodes != null);
	}

	/** Whether a search of the instance's nodes may find one (it is loaded); the search makes the nodes. */
	public boolean hasNodes() {
		return this.model.ok && hasSkeleton();
	}

	private void buildSkeleton() {
		this.skeletonPending = false;
		final MdxModel model = (MdxModel) this.model;
		final MdxModel[] attachingContext = this.attachingContext;
		this.attachingContext = null;

		final int nodeCount = model.genericObjects.size();
		final MdxSkeleton spare = model.takeSpareSkeleton();
		this.hiddenBones = 0;
		if (spare != null) {
			this.nodeMatrices = spare.nodeMatrices;
			this.nodeExtras = spare.nodeExtras;
			this.nodes = spare.nodes;
			this.particleEmitters2 = spare.particleEmitters2;
			this.skeleton = spare;
		}
		else {
			this.nodeMatrices = new float[nodeCount * SkeletalNode.MATRIX_STRIDE];
			this.nodeExtras = new float[nodeCount * SkeletalNode.EXTRA_STRIDE];
			this.nodes = new MdxNode[nodeCount];
			for (int i = 0; i < nodeCount; i++) {
				this.nodes[i] = new MdxNode(this.nodeMatrices, i * SkeletalNode.MATRIX_STRIDE, this.nodeExtras,
						i * SkeletalNode.EXTRA_STRIDE);
			}
		}
		// The emitters and events of an instance that comes back go on where they were.
		final boolean again = this.nodesLetGo;
		this.nodesLetGo = false;
		int nodeIndex = 0;

		// And now initialize all of the nodes and objects
		for (final Bone bone : model.bones) {
			this.initNode(this.nodes, this.nodes[nodeIndex++], bone);
		}

		for (final Light light : model.lights) {
			final LightInstance lightInstance = new LightInstance(this, light);
			this.lights = growable(this.lights);
			this.lights.add(lightInstance);
			this.initNode(this.nodes, this.nodes[nodeIndex++], light, lightInstance);
		}

		for (final Helper helper : model.helpers) {
			this.initNode(this.nodes, this.nodes[nodeIndex++], helper);
		}

		for (final Attachment attachment : model.attachments) {
			AttachmentInstance attachmentInstance = null;

			// Attachments may have game models attached to them, such as Undead and
			// Nightelf building animations.
			// A model reached again through its own attachments (A attaches B, B attaches A) is left out there.
			if ((attachment.internalModel != null) && !contains(attachingContext, attachment.internalModel)) {
				attachmentInstance = new AttachmentInstance(this, attachment);

				this.attachments = growable(this.attachments);
				this.attachments.add(attachmentInstance);
			}

			this.initNode(this.nodes, this.nodes[nodeIndex++], attachment, attachmentInstance);
		}

		for (int i = 0, l = model.particleEmitters.size(); i < l; i++) {
			final ParticleEmitterObject emitterObject = model.particleEmitters.get(i);
			final ParticleEmitter emitter;
			if (again) {
				emitter = this.particleEmitters.get(i);
			}
			else {
				emitter = new ParticleEmitter(this, emitterObject);
				this.particleEmitters = growable(this.particleEmitters);
				this.particleEmitters.add(emitter);
			}

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (int i = 0, l = model.particleEmitters2.size(); i < l; i++) {
			final ParticleEmitter2Object emitterObject = model.particleEmitters2.get(i);
			final ParticleEmitter2 emitter;
			if (spare != null) {
				emitter = this.particleEmitters2.get(i);
				emitter.instance = this;
			}
			else {
				emitter = new ParticleEmitter2(this, emitterObject);
				this.particleEmitters2 = growable(this.particleEmitters2);
				this.particleEmitters2.add(emitter);
			}
			if (again) {
				emitter.resumeEmission(this.keptEmission, i * ParticleEmitter2.EMISSION_VALUES);
			}

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (int i = 0, l = model.ribbonEmitters.size(); i < l; i++) {
			final RibbonEmitterObject emitterObject = model.ribbonEmitters.get(i);
			final RibbonEmitter emitter;
			if (again) {
				emitter = this.ribbonEmitters.get(i);
			}
			else {
				emitter = new RibbonEmitter(this, emitterObject);
				this.ribbonEmitters = growable(this.ribbonEmitters);
				this.ribbonEmitters.add(emitter);
			}

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (int i = 0, l = model.eventObjects.size(); i < l; i++) {
			final EventObjectEmitterObject emitterObject = model.eventObjects.get(i);
			final EventObjectEmitter<?, ?> emitter;
			if (again) {
				emitter = this.eventObjectEmitters.get(i);
			}
			else {
				emitter = eventEmitter(emitterObject);
				this.eventObjectEmitters = growable(this.eventObjectEmitters);
				this.eventObjectEmitters.add(emitter);
			}

			this.initNode(this.nodes, this.nodes[nodeIndex++], emitterObject, emitter);
		}

		for (final CollisionShape collisionShape : model.collisionShapes) {
			this.initNode(this.nodes, this.nodes[nodeIndex++], collisionShape);
		}

		// Save a sorted array of all of the nodes, such that every child node comes
		// after its parent.
		// This allows for flat iteration when updating.
		if (spare != null) {
			this.sortedNodes = spare.sortedNodes;
		}
		else {
			final List<Integer> hierarchy = model.hierarchy;

			this.sortedNodes = new SkeletalNode[nodeCount];
			for (int i = 0; i < nodeCount; i++) {
				this.sortedNodes[i] = this.nodes[hierarchy.get(i)];
			}
		}

		// Below, we allow attachments to initialize after the node tree
		// is finished building. This allows "internalInstance.setParent(...)"
		// to link the child model instance to the parent
		if (!this.attachments.isEmpty()) {
			// The attached models load as they would have inside this instance's load: with the models whose
			// attachments were being made then, and this one.
			final List<MdxModel> outer = attachingModels.isEmpty() ? null : new ArrayList<>(attachingModels);
			attachingModels.clear();
			if (attachingContext != null) {
				Collections.addAll(attachingModels, attachingContext);
			}
			attachingModels.add(model);
			try {
				for (final AttachmentInstance attachment : this.attachments) {
					attachment.initialize();
				}
			}
			finally {
				attachingModels.clear();
				if (outer != null) {
					attachingModels.addAll(outer);
				}
			}
			// What was given to the attached models while they did not exist yet.
			if (this.teamColor != -1) {
				for (final AttachmentInstance attachment : this.attachments) {
					attachment.internalInstance.setTeamColor(this.teamColor);
				}
			}
		}
		if (this.scene instanceof WorldScene) {
			((WorldScene) this.scene).trackNodes(this);
		}
	}

	private EventObjectEmitter<?, ?> eventEmitter(final EventObjectEmitterObject emitterObject) {
		final String type = emitterObject.type;
		if ("SPN".equals(type)) {
			return new EventObjectSpnEmitter(this, emitterObject);
		}
		if ("SPL".equals(type) || "FPT".equals(type)) {
			return new EventObjectSplEmitter(this, emitterObject);
		}
		if ("UBR".equals(type)) {
			return new EventObjectUbrEmitter(this, emitterObject);
		}
		return new EventObjectSndEmitter(this, emitterObject);
	}

	/**
	 * Gives the nodes and the particle emitters to the model for its next instance. This one is left as it was when it
	 * was loaded, so if it is used again after all it makes new ones.
	 */
	@Override
	public void retire() {
		final MdxModel model = (MdxModel) this.model;
		if ((this.scene != null) || (this.sortedNodes == null) || !model.ok || !model.keepsSpareSkeletons()
				|| !isLetGo()) {
			return;
		}
		giveNodesBack();
		this.lights = Collections.emptyList();
		this.particleEmitters = Collections.emptyList();
		this.ribbonEmitters = Collections.emptyList();
		this.eventObjectEmitters = Collections.emptyList();
	}

	@Override
	public int nodesHeld() {
		return this.sortedNodes == null ? 0 : this.sortedNodes.length;
	}

	/**
	 * While they are away nothing that is not made from the sequence and its time is lost: an instance that has more on
	 * its nodes keeps them. They are made again in the pose of that time.
	 */
	@Override
	public boolean letGoOfNodes() {
		// a paused one is drawn as it is when it comes into view, without an update
		if ((this.sortedNodes == null) || !this.model.ok || this.paused || this.afterlife || this.turnedByHand
				|| !this.childrenInstances.isEmpty() || !((MdxModel) this.model).lights.isEmpty() || !isLetGo()) {
			return false;
		}
		for (final MdxNode node : this.nodes) {
			// whoever turns it holds it
			if (node.overrideWorldRotation != null) {
				return false;
			}
		}
		final int emitters = this.particleEmitters2.size();
		for (int i = 0; i < emitters; i++) {
			if (this.particleEmitters2.get(i).getBirthSource() != null) {
				return false;
			}
		}
		if (emitters > 0) {
			if (this.keptEmission == null) {
				this.keptEmission = new float[emitters * ParticleEmitter2.EMISSION_VALUES];
			}
			for (int i = 0; i < emitters; i++) {
				this.particleEmitters2.get(i).keepEmission(this.keptEmission, i * ParticleEmitter2.EMISSION_VALUES);
			}
		}
		giveNodesBack();
		this.nodesLetGo = true;
		// The pose it would blend from is gone, and was nothing anyone saw lately.
		this.blendTimeRemaining = 0;
		this.blendedLastUpdate = false;
		return true;
	}

	private void giveNodesBack() {
		final MdxModel model = (MdxModel) this.model;
		Arrays.fill(this.nodeMatrices, 0);
		Arrays.fill(this.nodeExtras, 0);
		for (final MdxNode node : this.nodes) {
			node.renew();
		}
		for (int i = 0, l = this.particleEmitters2.size(); i < l; i++) {
			this.particleEmitters2.get(i).renew();
		}
		final MdxSkeleton spare = this.skeleton != null ? this.skeleton
				: new MdxSkeleton(model, this.nodes, this.sortedNodes, this.nodeMatrices, this.nodeExtras,
						this.particleEmitters2);
		if (this.heldObjects != null) {
			Arrays.fill(this.heldObjects, (byte) 0);
			spare.heldObjects = this.heldObjects;
		}
		if (this.packedPlace != null) {
			spare.packedPlace = this.packedPlace;
		}
		model.keepSpareSkeleton(spare);
		this.skeleton = null;
		this.nodes = null;
		this.sortedNodes = null;
		this.nodeMatrices = null;
		this.nodeExtras = null;
		this.heldObjects = null;
		this.settledOrientation = null;
		this.poseKept = false;
		this.particleEmitters2 = Collections.emptyList();
		this.packedAtlas = null;
		this.packedPlace = null;
		this.packedStale = true;
		this.bonesPosed = false;
		this.boneTextureStale = true;
		this.forced = true;
		this.skeletonPending = true;
	}

	/** Whether nothing else hangs on the nodes any more: another model, or a particle, splat or sound still going. */
	private boolean isLetGo() {
		if (!this.attachments.isEmpty() || (this.facePlayback != null)) {
			return false;
		}
		for (final MdxNode node : this.nodes) {
			if ((node.children != null) && !node.children.isEmpty()) {
				return false;
			}
		}
		return !anyAlive(this.particleEmitters) && !anyAlive(this.particleEmitters2) && !anyAlive(this.ribbonEmitters)
				&& !anyAlive(this.eventObjectEmitters);
	}

	private static boolean anyAlive(final List<? extends Emitter<?, ?>> emitters) {
		for (int i = 0, n = emitters.size(); i < n; i++) {
			if (emitters.get(i).alive > 0) {
				return true;
			}
		}
		return false;
	}

	private static boolean contains(final MdxModel[] models, final MdxModel model) {
		if (models != null) {
			for (final MdxModel each : models) {
				if (each == model) {
					return true;
				}
			}
		}
		return false;
	}

	/*
	 * Clear all of the emitted objects that belong to this instance.
	 */
	@Override
	public void clearEmittedObjects() {
		for (final ParticleEmitter emitter : this.particleEmitters) {
			emitter.clear();
		}

		for (final ParticleEmitter2 emitter : this.particleEmitters2) {
			emitter.clear();
		}

		for (final RibbonEmitter emitter : this.ribbonEmitters) {
			emitter.clear();
		}

		for (final EventObjectEmitter<?, ?> emitter : this.eventObjectEmitters) {
			emitter.clear();
		}
	}

	private void initNode(final MdxNode[] nodes, final MdxNode node, final GenericObject genericObject) {
		this.initNode(nodes, node, genericObject, null);
	}

	/**
	 * Initialize a skeletal node.
	 */
	private void initNode(final MdxNode[] nodes, final MdxNode node, final GenericObject genericObject,
			final UpdatableObject object) {
		node.name = genericObject.name;
		node.pivot = genericObject.pivotVector();

		final int parentIndex = genericObject.parentId == -1 ? -1
				: ((MdxModel) this.model).nodeIndexOf(genericObject.parentId);
		if (parentIndex == -1) {
			node.parent = this;
		}
		else {
			node.parent = nodes[parentIndex];
		}

		node.shareDefaultPose(!genericObject.hasTimeline(AnimationMap.KGTR.getWar3id()),
				!genericObject.hasTimeline(AnimationMap.KGRT.getWar3id()),
				!genericObject.hasTimeline(AnimationMap.KGSC.getWar3id()));
		node.dontInheritTranslation = genericObject.dontInheritTranslation > 0;
		node.dontInheritScaling = genericObject.dontInheritScaling > 0;
		node.dontInheritRotation = genericObject.dontInheritRotation > 0;

		if (genericObject.billboarded != 0) {
			node.billboarded = true;
		}
		else if (genericObject.billboardedX != 0) {
			node.billboardedX = true;
		}
		else if (genericObject.billboardedY != 0) {
			node.billboardedY = true;
		}
		else if (genericObject.billboardedZ != 0) {
			node.billboardedZ = true;
		}

		if (object != null) {
			node.object = object;
		}

	}

	/*
	 * Overriden to hide also attachment models.
	 */
	@Override
	public void hide() {
		super.hide();

		for (int i = 0, n = this.attachments.size(); i < n; i++) {
			this.attachments.get(i).internalInstance.hide();
		}
	}

	/**
	 * Updates the nodes, their objects and the batches. While the game is paused, and once a sequence that does not
	 * loop has ended, the time of an instance stands still: its pose is kept then and only the objects of its nodes
	 * and what hangs on them go on.
	 */
	private void updatePose(final float dt, final boolean forced, final boolean holdObjects) {
		final long nodesStart = PerfStats.microStart();
		if (!forced && isPoseKept()) {
			updateObjectsOfKeptPose(dt, holdObjects);
			PerfStats.micro(PerfStats.Micro.NODE_UPDATE, nodesStart);
			PerfStats.count(PerfStats.Count.INSTANCES_UPDATED, 1);
			if (!leavesOutLook() && takeLookOutdated()) {
				// nobody saw it when it took this pose
				updateBatches(true);
			}
			return;
		}
		if (updateNodes(dt, forced, holdObjects)) {
			updateBoneTexture();
		}
		PerfStats.micro(PerfStats.Micro.NODE_UPDATE, nodesStart);
		PerfStats.count(PerfStats.Count.INSTANCES_UPDATED, 1);
		updateLook(forced);
	}

	private void updateLook(final boolean forced) {
		if (leavesOutLook()) {
			return;
		}
		final long batchesStart = PerfStats.microStart();
		updateBatches(takeLookOutdated() || forced);
		PerfStats.micro(PerfStats.Micro.BATCH_UPDATE, batchesStart);
	}

	/** Whether everything the nodes and batches are worked out from is as it was the last time. */
	private boolean isPoseKept() {
		if (!this.poseKept || (this.poseSequence != this.sequence) || (this.poseFrame != this.frame)
				|| (this.poseCounter != this.counter) || (this.poseBlendRatio != blendRatio()) || this.wasDirty
				|| (this.facePlayback != null)
				|| ((this.poseOrientation != null) && (this.poseOrientation != orientationSeen()))) {
			return false;
		}
		// a turret that began to turn by itself since then
		for (final SkeletalNode node : this.sortedNodes) {
			if (node.overrideWorldRotation != null) {
				return false;
			}
		}
		return true;
	}

	/** How much of the pose is still the one of the sequence before, 0 when none is. */
	private float blendRatio() {
		final float ratio = this.blendTimeRemaining / this.blendTime;
		return ratio > 0 ? ratio : 0;
	}

	private Object orientationSeen() {
		// the nodes of an instance outside of a scene are not turned to a camera
		return this.scene == null ? this : this.scene.camera.getOrientation();
	}

	/** What {@link #updateNodes} does for nodes that all stay as they are. */
	private void updateObjectsOfKeptPose(final float dt, final boolean holdObjects) {
		final SkeletalNode[] sortedNodes = this.sortedNodes;
		for (int i = 0, l = sortedNodes.length; i < l; i++) {
			final SkeletalNode node = sortedNodes[i];
			if (node.visible) {
				node.wasDirty = false;
				updateNodeObject(node, i, true, dt, holdObjects);
				node.updateChildren(dt, this.scene);
			}
		}
		PerfStats.count(PerfStats.Count.NODES, sortedNodes.length);
	}

	/** Updates the object of a node that was updated (an attachment or an emitter), or leaves it to updateShared. */
	private void updateNodeObject(final SkeletalNode node, final int index, final boolean nodeVisible, final float dt,
			final boolean holdObjects) {
		final UpdatableObject object = node.object;
		if ((object != null) && !(this.emittersSuppressed && (object instanceof MdxEmitter))
				&& !(this.afterlife && (object instanceof AttachmentInstance))) {
			if (holdObjects) {
				if (this.heldObjects == null) {
					this.heldObjects = heldObjects(this.sortedNodes.length);
				}
				this.heldObjects[index] = (byte) (nodeVisible ? 2 : 1);
			}
			else {
				object.update(dt, nodeVisible);
			}
		}
	}

	/**
	 * Updates all of this instance internal nodes and objects. Nodes that are
	 * determined to not be visible will not be updated, nor will any of their
	 * children down the hierarchy.
	 *
	 * @param holdObjects whether the objects of the nodes (emitters, attachments) are left to
	 *                    {@link #updateShared()} instead of being updated with their node
	 * @return whether any node transformation was recalculated, so the bone texture needs an upload
	 */
	private boolean updateNodes(final float dt, final boolean forced, final boolean holdObjects) {
		// A model that finishes loading late loads its instances afterwards; until then they have no nodes.
		if (!this.model.ok || !ensureSkeleton()) {
			return false;
		}
		if (forced) {
			this.turnedByHand = false;
		}
		final SceneUpdateWorkers.Heaps heaps = SceneUpdateWorkers.heaps();
		final float[] visibilityHeap = heaps.visibility;
		final float[] translationHeap = heaps.translation;
		final float[] rotationHeap = heaps.rotationValue;
		final float[] scaleHeap = heaps.scale;
		final Quaternion inverseRotationHeap = heaps.inverseRotation;
		boolean updated = false;
		int recalculated = 0;
		final int sequence = this.sequence;
		final int frame = this.frame;
		final int counter = this.counter;
		final SkeletalNode[] sortedNodes = this.sortedNodes;
		final MdxModel model = (MdxModel) this.model;
		final List<GenericObject> sortedGenericObjects = model.sortedGenericObjects;
		final Scene scene = this.scene;
		final float blendTimeRatio = this.blendTimeRemaining / this.blendTime;
		final boolean blending = !Float.isNaN(blendTimeRatio) && (blendTimeRatio > 0);
		// A blend changes every node it covers each frame, and its end puts them back on the sequence's own pose.
		final boolean blendChanged = blending || this.blendedLastUpdate;
		this.blendedLastUpdate = blending;
		final boolean calm = !forced && !this.wasDirty && !blendChanged && (facePlayback == null) && (sequence != -1)
				&& (scene != null) && (this.parent == null) && this.childrenInstances.isEmpty();
		final int[] moving = calm && isSettled(sequence, scene.camera) ? model.sequenceMotion(sequence).nodes : null;
		final int visited = moving != null ? moving.length : sortedNodes.length;
		boolean settles = calm;
		boolean repeatable = facePlayback == null;
		// While only some nodes are updated, those left out may be the ones that face the camera.
		boolean billboarding = (moving != null) && (this.poseOrientation != null);

		GeosetAnimation lastVisibilitySource = null;
		float lastVisibility = 0;

		// Update the nodes
		for (int n = 0; n < visited; n++) {
			final int i = moving != null ? moving[n] : n;
			final GenericObject genericObject = sortedGenericObjects.get(i);
			final SkeletalNode node = sortedNodes[i];
			final GenericNode parent = node.parent;
			settles &= (node.overrideWorldRotation == null) && ((node.children == null) || node.children.isEmpty());

			// The bones of a model mostly follow the alpha of a few geoset animations, one after another in the
			// hierarchy, so a bone with the same one as the last takes its value.
			final GeosetAnimation visibilitySource = genericObject instanceof Bone
					? ((Bone) genericObject).getVisibilitySource()
					: null;
			if ((visibilitySource != null) && (visibilitySource == lastVisibilitySource)) {
				visibilityHeap[0] = lastVisibility;
			}
			else {
				genericObject.getVisibility(visibilityHeap, sequence, frame, counter);
				if (visibilitySource != null) {
					lastVisibilitySource = visibilitySource;
					lastVisibility = visibilityHeap[0];
				}
			}

			final boolean objectVisible = visibilityHeap[0] > 0;
			final boolean nodeVisible = parent.visible && objectVisible;
			// A node was not followed while hidden, so it is worked out again when it shows.
			final boolean shown = nodeVisible && !node.visible;

			if (nodeVisible != node.visible) {
				node.visible = nodeVisible;
				// The mesh on a bone that hides or shows changes with it.
				updated = true;
				if (genericObject instanceof Bone) {
					this.hiddenBones += nodeVisible ? -1 : 1;
				}
				else if (!nodeVisible && (node.object instanceof AttachmentInstance)) {
					if (holdObjects) {
						if (this.heldObjects == null) {
							this.heldObjects = heldObjects(sortedNodes.length);
						}
						this.heldObjects[i] = 1;
					}
					else {
						node.object.update(dt, false);
					}
				}
			}

			// Every node only needs to be updated if this is a forced update, or if both
			// the parent node and the generic object corresponding to this node are
			// visible.
			// Incoming messy code for optimizations!
			if (forced || nodeVisible) {
				boolean wasDirty = false;
				// A bone that was turned by hand goes back when it is let go of in a sequence without keys for it; one
				// with a single key stays.
				final boolean goesBack = node.letGo && !forced && genericObject.isRotationWithoutKeys(sequence);
				node.letGo = false;
				// without a sequence every update is a forced one
				final int variants = sequence == -1 ? 0 : genericObject.variants.of(sequence);
				// A face bone is read from the sequence every frame: its pose is overwritten below and the sequence's is
				// what the line blends in from and out to.
				final boolean faceDriven = (facePlayback != null) && facePlayback.drives(i);
				if (faceDriven) {
					node.ownLocalPose();
				}
				final Vector3 localLocation = node.localLocation;
				final Quaternion localRotation = node.localRotation;
				final Quaternion overrideWorldRotation = node.overrideWorldRotation;
				final Vector3 localScale = node.localScale;

				// Only update the local node data if there is a need to
				if (forced || faceDriven || goesBack || (variants != 0)) {
					wasDirty = true;

					// Translation
					if (forced || faceDriven || ((variants & GenericObject.Variants.TRANSLATION) != 0)) {
						genericObject.getTranslation(translationHeap, sequence, frame, counter);

						localLocation.x = translationHeap[0];
						localLocation.y = translationHeap[1];
						localLocation.z = translationHeap[2];
					}

					// Rotation
					if (forced || faceDriven || goesBack || ((variants & GenericObject.Variants.ROTATION) != 0)) {
						genericObject.getRotation(rotationHeap, sequence, frame, counter);

						localRotation.x = rotationHeap[0];
						localRotation.y = rotationHeap[1];
						localRotation.z = rotationHeap[2];
						localRotation.w = rotationHeap[3];
					}

					// Scale
					if (forced || faceDriven || ((variants & GenericObject.Variants.SCALE) != 0)) {
						genericObject.getScale(scaleHeap, sequence, frame, counter);

						localScale.x = scaleHeap[0];
						localScale.y = scaleHeap[1];
						localScale.z = scaleHeap[2];
					}
				}
				if (faceDriven) {
					facePlayback.apply(i, node);
				}
				if (overrideWorldRotation != null) {
					if (node.preOverrideLocalRotation != null) {
						localRotation.set(node.preOverrideLocalRotation);
					}
					else {
						localRotation.set(overrideWorldRotation);
						localRotation.mulLeft(parent.getInverseWorldRotation(inverseRotationHeap));
					}
				}

				repeatable &= overrideWorldRotation == null;
				billboarding |= genericObject.anyBillboarding;
				final boolean wasReallyDirty = forced || wasDirty || parent.wasDirty || genericObject.anyBillboarding
						|| (overrideWorldRotation != null) || blendChanged || shown;

				node.wasDirty = wasReallyDirty;

				// If this is a forced update, or this node's local data was updated, or the
				// parent node was updated, do a full world update.
				if (wasReallyDirty) {
					node.recalculateTransformation(scene, blendTimeRatio, heaps);
					updated = true;
					recalculated++;
				}

				// If there is an instance object associated with this node, and the node is
				// visible (which might not be the case for a forced update!), update the
				// object.
				// This includes attachments and emitters.
				updateNodeObject(node, i, nodeVisible, dt, holdObjects);

				// Update all of the node's non-skeletal children, which will update their
				// children, and so on.
				node.updateChildren(dt, scene);
			}
		}
		if (moving == null) {
			this.settledOrientation = null;
			if (settles) {
				settle(sequence, scene.camera);
			}
		}
		this.poseKept = repeatable;
		this.poseSequence = sequence;
		this.poseFrame = frame;
		this.poseCounter = counter;
		this.poseBlendRatio = blendRatio();
		this.poseOrientation = billboarding ? orientationSeen() : null;
		if (PerfStats.ENABLED) {
			PerfStats.count(PerfStats.Count.NODES, visited);
			PerfStats.count(PerfStats.Count.NODES_RECALCULATED, recalculated);
		}
		return updated;
	}

	private boolean isSettled(final int sequence, final com.etheller.warsmash.viewer5.Camera camera) {
		return (this.settledOrientation == camera.getOrientation()) && (this.settledSequence == sequence);
	}

	/** After an update in which nothing but the sequence itself, and what faces the camera, moved a node. */
	private void settle(final int sequence, final com.etheller.warsmash.viewer5.Camera camera) {
		this.settledOrientation = camera.getOrientation();
		this.settledSequence = sequence;
		final int[] moving = ((MdxModel) this.model).sequenceMotion(sequence).nodes;
		for (int i = 0, next = 0; i < this.sortedNodes.length; i++) {
			if ((next < moving.length) && (moving[next] == i)) {
				next++;
			}
			else {
				// one that faces the camera was worked out again; what hangs on it need not be, from now on
				this.sortedNodes[i].wasDirty = false;
			}
		}
	}

	/** To be called when a node was changed by hand, so that the next update looks at all of them. */
	void unsettle() {
		this.turnedByHand = true;
		this.settledOrientation = null;
		this.poseKept = false;
	}

	/**
	 * Update the batch data.
	 */
	public void updateBatches(final boolean forced) {
		final SceneUpdateWorkers.Heaps heaps = SceneUpdateWorkers.heaps();
		final float[] colorHeap = heaps.color;
		final float[] alphaHeap = heaps.alpha;
		final long[] textureIdHeap = heaps.textureId;
		final float[] translationHeap = heaps.translation;
		final float[] rotationHeap = heaps.rotationValue;
		final float[] scaleHeap = heaps.scale;
		final int sequence = this.sequence;
		final int frame = this.frame;
		final int counter = this.counter;
		final MdxModel model = (MdxModel) this.model;
		if (!model.ok) {
			return;
		}
		final List<Geoset> geosets = model.geosets;
		final List<Layer> layers = model.layers;
		final float[][] geosetColors = this.geosetColors;
		final float[] layerAlphas = this.layerAlphas;
		final int[] layerTextures = this.layerTextures;
		final int textureCount = model.textures.size();
		final float[][] uvAnims = this.uvAnims;

		final SequenceMotion motion = forced ? null : model.sequenceMotion(sequence);

		// Geoset
		for (int n = 0, l = forced ? geosets.size() : motion.geosets.length; n < l; n++) {
			final int i = forced ? n : motion.geosets[n];
			final Geoset geoset = geosets.get(i);
			final GeosetAnimation geosetAnimation = geoset.geosetAnimation;
			final float[] geosetColor = geosetColors[i];

			if (geosetAnimation != null) {
				// Color
				if (forced || (geosetAnimation.variants.get("color")[sequence] != 0)) {
					geosetAnimation.getColor(colorHeap, sequence, frame, counter);

					geosetColor[0] = colorHeap[0];
					geosetColor[1] = colorHeap[1];
					geosetColor[2] = colorHeap[2];
				}

				// Alpha
				if (forced || (geosetAnimation.variants.get("alpha")[sequence] != 0)) {
					geosetAnimation.getAlpha(alphaHeap, sequence, frame, counter);

					geosetColor[3] = alphaHeap[0];
				}
			}
			else if (forced) {
				geosetColor[0] = 1;
				geosetColor[1] = 1;
				geosetColor[2] = 1;
				geosetColor[3] = 1;
			}
		}

		// Layers
		for (int n = 0, l = forced ? layers.size() : motion.layers.length; n < l; n++) {
			final int i = forced ? n : motion.layers[n];
			final Layer layer = layers.get(i);
			final TextureAnimation textureAnimation = layer.textureAnimation;
			final float[] uvAnim = uvAnims[i];

			// Alpha
			if (forced || (layer.variants.get("alpha")[sequence] != 0)) {
				layer.getAlpha(alphaHeap, sequence, frame, counter);

				layerAlphas[i] = alphaHeap[0];
			}

			// Sprite animation
			if (forced || (layer.variants.get("textureId")[sequence] != 0)) {
				layer.getTextureId(textureIdHeap, sequence, frame, counter);

				layerTextures[i] = TextureIds.valid(textureIdHeap[0], textureCount);
			}

			if (textureAnimation != null) {
				// UV translation animation
				if (forced || (textureAnimation.variants.get("translation")[sequence] != 0)) {
					textureAnimation.getTranslation(translationHeap, sequence, frame, counter);

					uvAnim[0] = translationHeap[0];
					uvAnim[1] = translationHeap[1];
				}

				// UV rotation animation
				if (forced || (textureAnimation.variants.get("rotation")[sequence] != 0)) {
					textureAnimation.getRotation(rotationHeap, sequence, frame, counter);

					uvAnim[2] = rotationHeap[2];
					uvAnim[3] = rotationHeap[3];
				}

				// UV scale animation
				if (forced || (textureAnimation.variants.get("scale")[sequence] != 0)) {
					textureAnimation.getScale(scaleHeap, sequence, frame, counter);

					uvAnim[4] = scaleHeap[0];
				}
			}
			else if (forced && (uvAnim != UV_NOT_ANIMATED)) {
				uvAnim[0] = 0;
				uvAnim[1] = 0;
				uvAnim[2] = 0;
				uvAnim[3] = 1;
				uvAnim[4] = 1;
			}
		}
	}

	// Every instance used to hold its own native buffer for this, freed only when a collection got to it; the upload
	// is done on the render thread before the next instance needs the buffer.
	private static FloatBuffer boneUploadScratch;

	private static FloatBuffer boneUploadBuffer(final int floats) {
		com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard.assertGl();
		if ((boneUploadScratch == null) || (boneUploadScratch.capacity() < floats)) {
			boneUploadScratch = ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
		}
		boneUploadScratch.clear();
		boneUploadScratch.limit(floats);
		return boneUploadScratch;
	}

	private byte[] heldObjects(final int nodeCount) {
		return (this.skeleton != null) && (this.skeleton.heldObjects != null) ? this.skeleton.heldObjects
				: new byte[nodeCount];
	}

	/** How many matrices it is drawn with: a mesh without bones hangs on one. */
	private int drawnBones() {
		return Math.max(1, ((MdxModel) this.model).bones.size());
	}

	private static int boneTextureTexels(final int bones) {
		final int texels = bones * 4;
		if (texels <= BoneAtlas.WIDTH) {
			return texels;
		}
		return ((texels + BoneAtlas.WIDTH - 1) / BoneAtlas.WIDTH) * BoneAtlas.WIDTH;
	}

	/**
	 * The matrices the bones are drawn with: only the bones (they come first among the nodes) are drawn with, and
	 * the textures hold no more of them.
	 */
	private float[] boneMatrices(final int floats) {
		if (((MdxModel) this.model).bones.isEmpty()) {
			return this.worldMatrix.val;
		}
		if (this.bonesPosed) {
			return this.hiddenBones == 0 ? this.nodeMatrices : matricesWithoutHiddenBones(floats);
		}
		if (noBones.length < floats) {
			noBones = new float[floats];
		}
		return noBones;
	}

	/**
	 * The mesh on a hidden bone is not drawn: it is drawn together in the bone's pivot, where the nearest shown node
	 * above carries it, so that a triangle shared with a shown bone stays at the model.
	 */
	private float[] matricesWithoutHiddenBones(final int floats) {
		if (shownBones.length < floats) {
			shownBones = new float[floats];
		}
		final float[] matrices = shownBones;
		System.arraycopy(this.nodeMatrices, 0, matrices, 0, floats);
		for (int i = 0, l = floats / SkeletalNode.MATRIX_STRIDE; i < l; i++) {
			final MdxNode node = this.nodes[i];
			if (!node.visible) {
				GenericNode carrier = node.parent;
				while ((carrier instanceof SkeletalNode) && !carrier.visible) {
					carrier = carrier.parent;
				}
				final Matrix4 carrierMatrix = carrier.getWorldMatrix(hiddenBoneMatrix);
				final Vector3 at = hiddenBonePivot.set(node.pivot).mul(carrierMatrix);
				final int base = i * SkeletalNode.MATRIX_STRIDE;
				Arrays.fill(matrices, base, base + SkeletalNode.MATRIX_STRIDE, 0);
				matrices[base + Matrix4.M03] = at.x;
				matrices[base + Matrix4.M13] = at.y;
				matrices[base + Matrix4.M23] = at.z;
				matrices[base + Matrix4.M33] = 1;
			}
		}
		return matrices;
	}

	public void updateBoneTexture() {
		if (this.hasBones) {
			this.bonesPosed = true;
			this.boneTextureStale = true;
			this.packedStale = true;
		}
	}

	@Override
	public void packBones(final BoneAtlas atlas) {
		if (this.hasBones) {
			final int floats = drawnBones() * 16;
			this.packedAtlas = atlas;
			if ((this.packedPlace == null) && (this.skeleton != null)) {
				this.packedPlace = this.skeleton.packedPlace;
			}
			if ((this.packedPlace == null) || !this.packedPlace.isIn(atlas)) {
				this.packedPlace = new BoneAtlas.Place(atlas);
			}
			this.packedStamp = atlas.getStamp();
			// hidden bones lie where the instance is, also when none that is shown moved with it
			if (!atlas.keeps(this.packedPlace, floats, this.packedStale || this.wasDirty)) {
				atlas.add(this.packedPlace, boneMatrices(floats));
			}
			this.packedStale = false;
			this.packedBase = this.packedPlace.getBase();
		}
	}

	/** The scene's bone atlas this instance's bones are packed in, or null when it has its own bone texture. */
	DataTexture packedBoneTexture() {
		if (this.hasBones && (this.packedAtlas != null) && (this.packedStamp == this.packedAtlas.getStamp())
				&& (this.packedBase != -1)) {
			return this.packedAtlas.getTexture();
		}
		return null;
	}

	int packedBoneBase() {
		return this.packedBase;
	}

	/**
	 * Returns false for a model without a mesh and bones.
	 */
	public boolean bindBones(final ShaderProgram shader) {
		return bindBones(shader, null);
	}

	/** @param at the shader's locations, or null to find the uniforms by name */
	boolean bindBones(final ShaderProgram shader, final MdxLocations at) {
		if (!this.hasBones) {
			return false;
		}
		final DataTexture texture;
		final int base;
		if ((this.packedAtlas != null) && (this.packedStamp == this.packedAtlas.getStamp())
				&& (this.packedBase != -1)) {
			texture = this.packedAtlas.getTexture();
			base = this.packedBase;
		}
		else {
			if (this.boneTexture == null) {
				// A model with many bones takes several rows: a single row of 4 texels per bone is wider than the
				// largest texture of some phones.
				final int texels = boneTextureTexels(drawnBones());
				this.boneTexture = new DataTexture(this.model.viewer.gl, 4, Math.min(texels, BoneAtlas.WIDTH),
						texels / Math.min(texels, BoneAtlas.WIDTH));
				this.model.viewer.trackDataTexture(this.boneTexture);
			}
			// the place of an instance without bones can change without its nodes being worked out again
			if (this.boneTextureStale || ((MdxModel) this.model).bones.isEmpty()) {
				final int bones = drawnBones();
				final FloatBuffer upload = boneUploadBuffer(boneTextureTexels(bones) * 4);
				upload.put(boneMatrices(bones * 16), 0, bones * 16);
				while (upload.hasRemaining()) {
					upload.put(0f);
				}
				upload.flip();
				this.boneTexture.bindAndUpdate(upload);
				this.boneTextureStale = false;
			}
			texture = this.boneTexture;
			base = 0;
		}
		texture.bind(15);
		if (at != null) {
			shader.setUniformi(at.boneMap, 15);
			shader.setUniformf(at.vectorSize, 1f / texture.getWidth());
			shader.setUniformf(at.rowSize, 1f / texture.getHeight());
			shader.setUniformf(at.boneBase, base);
			return true;
		}
		shader.setUniformi("u_boneMap", 15);
		shader.setUniformf("u_vectorSize", 1f / texture.getWidth());
		shader.setUniformf("u_rowSize", 1f / texture.getHeight());
		shader.setUniformf("u_boneBase", base);
		return true;
	}

	public void setGeosetsHidden(final boolean geosetsHidden) {
		this.geosetsHidden = geosetsHidden;
	}

	/** Whether this group is drawn now: after its end, or with hidden geosets, only the emitters are. */
	boolean draws(final GenericGroup group) {
		return (group instanceof EmitterGroup) || !(this.afterlife || this.geosetsHidden);
	}

	@Override
	public void renderOpaque(final Matrix4 mvp) {
		final MdxModel model = (MdxModel) this.model;
		ensureSkeleton();

		if (!this.additiveOverrideMeshMode) {
			for (int i = 0, n = model.opaqueGroups.size(); i < n; i++) {
				final GenericGroup group = model.opaqueGroups.get(i);
				if (!draws(group)) {
					continue;
				}
				group.render(this, mvp);
			}
		}

		// glGetError waits for the GPU on phones, so it is only asked while debugging.
		if (WarsmashConstants.ENABLE_DEBUG) {
			final int glGetError = Gdx.gl.glGetError();
			if (glGetError != GL20.GL_NO_ERROR) {
				throw new IllegalStateException("GL ERROR: " + glGetError + " ON " + model.name + " (Opaque)");
			}
		}
	}

	@Override
	public void stageEmitters(final EmitterStaging staging) {
		if (DynamicShadowManager.IS_SHADOW_MAPPING) {
			return;
		}
		ensureSkeleton();
		final List<GenericGroup> groups = ((MdxModel) this.model).translucentGroups;
		for (int i = 0, n = groups.size(); i < n; i++) {
			final GenericGroup group = groups.get(i);
			if (group instanceof EmitterGroup) {
				staging.add(this.nodes, group.getObjectArray());
			}
		}
	}

	@Override
	public void renderTranslucent() {
		if (DynamicShadowManager.IS_SHADOW_MAPPING) {
			return;
		}
		final MdxModel model = (MdxModel) this.model;
		ensureSkeleton();

		if (this.additiveOverrideMeshMode) {
			for (int i = 0, n = model.opaqueGroups.size(); i < n; i++) {
				final GenericGroup group = model.opaqueGroups.get(i);
				if (!draws(group)) {
					continue;
				}
				group.render(this, this.scene.camera.viewProjectionMatrix);
			}
		}
		if (model.depthOrder != null) {
			model.depthOrder.render(this, this.scene.camera.viewProjectionMatrix);
			return;
		}
		for (int i = 0, n = model.translucentGroups.size(); i < n; i++) {
			final GenericGroup group = model.translucentGroups.get(i);
			if (!draws(group)) {
				continue;
			}
			if (PerfStats.ENABLED && (group instanceof EmitterGroup)) {
				final long emitterStart = PerfStats.microStart();
				group.render(this, this.scene.camera.viewProjectionMatrix);
				PerfStats.micro(PerfStats.Micro.TRANSLUCENT_EMITTERS, emitterStart);
				PerfStats.count(PerfStats.Count.EMITTER_GROUPS, 1);
			}
			else {
				group.render(this, this.scene.camera.viewProjectionMatrix);
				PerfStats.count(PerfStats.Count.MODEL_GROUPS, 1);
			}

			if (WarsmashConstants.ENABLE_DEBUG) {
				final int glGetError = Gdx.gl.glGetError();
				if (glGetError != GL20.GL_NO_ERROR) {
					throw new IllegalStateException("GL ERROR: " + glGetError + " ON " + model.name + " (Translucent)");
				}
			}
		}
	}

	@Override
	public void advanceClock(final float dt) {
		if (this.rendered && !this.paused) {
			advanceSequenceClock(dt);
		}
	}

	/**
	 * More sequences than this in one catch-up are not played through one by one: whoever picks them gets a fresh pick
	 * and the rest of the time is dropped, so a doodad seen again after minutes does not stall the frame.
	 */
	private static final int MAX_CATCH_UP_SEQUENCES = 24;

	@Override
	public void catchUpClock(final float seconds) {
		float remaining = seconds;
		for (int i = 0; (i < MAX_CATCH_UP_SEQUENCES) && (remaining > 0) && this.rendered && !this.paused
				&& endsSequence(); i++) {
			final MdxModel model = (MdxModel) this.model;
			final float frameTime = 1000 * this.animationSpeed;
			if (!(frameTime > 0) || (this.sequence >= model.sequences.size())) {
				return;
			}
			final long[] interval = model.sequences.get(this.sequence).getInterval();
			final float untilEnd = (((interval[1] - 1) - this.floatingFrame) / frameTime) + 0.0001f;
			if (untilEnd > remaining) {
				advanceSequenceClock(remaining);
				return;
			}
			advanceSequenceClock(Math.max(untilEnd, 0.0001f));
			remaining -= untilEnd;
		}
	}

	@Override
	public boolean endsSequence() {
		if ((this.sequence == -1) || this.sequenceEnded) {
			return false;
		}
		switch (this.sequenceLoopMode) {
		case ALWAYS_LOOP:
		case LOOP_TO_NEXT_ANIMATION:
			return false;
		case MODEL_LOOP:
			final MdxModel model = (MdxModel) this.model;
			return (this.sequence < model.sequences.size()) && (model.sequences.get(this.sequence).getFlags() != 0);
		default:
			return true;
		}
	}

	private void advanceSequenceClock(final float dt) {
		final MdxModel model = (MdxModel) this.model;
		final int sequenceId = this.sequence;

		if ((sequenceId != -1) && (model.sequences.size() != 0)) {
			final Sequence sequence = model.sequences.get(sequenceId);
			final long[] interval = sequence.getInterval();
			final float frameTime = dt * 1000 * this.animationSpeed;

			final int lastIntegerFrame = this.frame;
			this.floatingFrame += frameTime;
			this.blendTimeRemaining -= frameTime;
			this.frame = (int) this.floatingFrame;
			final int integerFrameTime = this.frame - lastIntegerFrame;
			this.counter += integerFrameTime;
			this.allowParticleSpawn = true;
			if (this.additiveOverrideMeshMode) {
				ownVertexColor();
				this.vertexColor[3] = Math.max(0,
						this.vertexColor[3] - (integerFrameTime / (float) (interval[1] - interval[0])));
			}

			final boolean wasEnded = this.sequenceEnded;
			final long animEnd = interval[1] - 1;
			if (this.floatingFrame >= animEnd) {
				boolean sequenceRestarted = false;
				if ((this.sequenceLoopMode == SequenceLoopMode.ALWAYS_LOOP)
						|| ((this.sequenceLoopMode == SequenceLoopMode.MODEL_LOOP) && (sequence.getFlags() == 0))) {
					this.floatingFrame = this.frame = (int) interval[0]; // TODO not cast

					resetEventEmitters();
					sequenceRestarted = true;
				}
				else if (this.sequenceLoopMode == SequenceLoopMode.LOOP_TO_NEXT_ANIMATION) { // faux queued animation
					// mode
					final float framesPast = this.floatingFrame - animEnd;

					final List<Sequence> sequences = model.sequences;
					this.sequence = (this.sequence + 1) % sequences.size();
					this.floatingFrame = sequences.get(this.sequence).getInterval()[0] + framesPast; // TODO not cast
					this.frame = (int) this.floatingFrame;
					this.sequenceEnded = false;
					resetEventEmitters();
					this.forced = true;
					sequenceRestarted = true;
				}
				else {
					// Once nothing has taken over, the pose held is the end itself: a part a key there hides must not
					// stay, and one that goes on to another sequence must not show that key for a frame first
					this.floatingFrame = this.frame = (int) (wasEnded ? interval[1] : animEnd);
					this.counter -= integerFrameTime;
					this.allowParticleSpawn = false;
				}
				if (this.sequenceLoopMode == SequenceLoopMode.NEVER_LOOP_AND_HIDE_WHEN_DONE) {
					hide();
				}

				this.sequenceEnded = !sequenceRestarted;
				if (this.sequenceEnded && !wasEnded && (this.sequenceEndObserver != null)) {
					this.sequenceEndObserver.run();
				}
			}
			else {
				this.sequenceEnded = false;
			}
		}
	}

	/**
	 * Plays a spoken line on the face bones from now on, in place of any line still playing; null stops it.
	 */
	public void setFacePlayback(final FaceFxPlayback playback) {
		if ((this.facePlayback != null) && (playback == null)) {
			this.forced = true;
		}
		this.facePlayback = playback;
	}

	@Override
	public void updateAnimations(final float dt) {
		if (this.afterlifeOfMarks) {
			return;
		}
		if (!ensureSkeleton()) {
			// the model is built but this instance is not loaded yet
			return;
		}
		final int sequenceId = this.sequence;
		final Scene scene = this.scene;
		final boolean deferrable = (scene != null) && canDefer();
		if ((scene != null) && !deferrable && hasSharedEffects()) {
			// What this update does to the scene must happen after what the updates before it did.
			scene.flushDeferred();
		}

		advanceSequenceClock(dt);

		if ((this.facePlayback != null) && this.facePlayback.advance(dt)) {
			this.facePlayback = null;
			// The face bones were overwritten, and the sequence does not set a bone it does not change.
			this.forced = true;
		}
		// Without a sequence nothing else reads the nodes again, and they would stay where the instance first was.
		final boolean forced = this.forced || ((sequenceId == -1) && this.wasDirty);

		if ((sequenceId != -1) || forced) {
			if (deferrable && (this.facePlayback == null) && (this.scene == scene) && scene.defer(this)) {
				// Runs with the other instances' on the scene's workers.
				this.heldDt = dt;
				this.heldForced = forced;
				this.heldScene = scene;
			}
			else {
				updatePose(dt, forced, false);
			}
		}

		this.forced = false;
	}

	/** Whether the update touches only this instance and, in the shared part, the objects of its own nodes. */
	private boolean canDefer() {
		return (this.parent == null) && this.childrenInstances.isEmpty() && this.attachments.isEmpty()
				&& this.lights.isEmpty() && (this.facePlayback == null);
	}

	/** Whether the update can change other objects: the scene's, or instances attached to this one. */
	private boolean hasSharedEffects() {
		return !this.attachments.isEmpty() || !this.lights.isEmpty() || !this.eventObjectEmitters.isEmpty()
				|| !this.particleEmitters.isEmpty() || !this.particleEmitters2.isEmpty()
				|| !this.ribbonEmitters.isEmpty();
	}

	@Override
	public void updateIsolated() {
		if (this.heldScene != this.scene) {
			// Removed from the scene after it was queued.
			return;
		}
		if (this.heldObjects != null) {
			Arrays.fill(this.heldObjects, (byte) 0);
		}
		updatePose(this.heldDt, this.heldForced, true);
	}

	@Override
	protected void updateOutdatedLook() {
		// a queued update does it
		if ((this.heldScene == null) && takeLookOutdated()) {
			updateBatches(true);
		}
	}

	@Override
	public void updateShared() {
		final Scene queuedIn = this.heldScene;
		this.heldScene = null;
		final byte[] held = this.heldObjects;
		if ((held == null) || (queuedIn != this.scene)) {
			return;
		}
		final SkeletalNode[] sortedNodes = this.sortedNodes;
		for (int i = 0, l = sortedNodes.length; i < l; i++) {
			final byte state = held[i];
			if (state != 0) {
				final UpdatableObject object = sortedNodes[i].object;
				if (object != null) {
					object.update(this.heldDt, state == 2);
				}
			}
		}
	}

	@Override
	protected void updateLights(final Scene scene) {
		if (this.afterlife) {
			return;
		}
		// A light shows by its own timeline, even on a hidden instance (an attached model not shown yet).
		if (this.skeletonPending && !((MdxModel) this.model).lights.isEmpty()) {
			buildSkeleton();
		}
		for (int i = 0, n = this.lights.size(); i < n; i++) {
			final LightInstance light = this.lights.get(i);
			light.update(scene);
		}
	}

	/** The lights of the model on this instance; they are made with its nodes. */
	public List<LightInstance> getLights() {
		ensureSkeleton();
		return this.lights;
	}

	@Override
	public boolean hasParticlesAlive() {
		if (this.afterlifeOfMarks) {
			return hasGroundMarksAlive();
		}
		for (int i = 0, n = this.particleEmitters2.size(); i < n; i++) {
			if (this.particleEmitters2.get(i).alive > 0) {
				return true;
			}
		}
		for (int i = 0, n = this.ribbonEmitters.size(); i < n; i++) {
			if (this.ribbonEmitters.get(i).alive > 0) {
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean hasGroundMarksAlive() {
		for (int i = 0, n = this.eventObjectEmitters.size(); i < n; i++) {
			final EventObjectEmitter<?, ?> emitter = this.eventObjectEmitters.get(i);
			if ((emitter instanceof EventObjectSplEmitter) && (emitter.alive > 0)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void beginAfterlifeOfMarks() {
		for (final ParticleEmitter2 emitter : this.particleEmitters2) {
			emitter.clear();
		}
		for (final RibbonEmitter emitter : this.ribbonEmitters) {
			emitter.clear();
		}
		beginAfterlife();
		this.afterlifeOfMarks = true;
	}

	@Override
	public void beginAfterlife() {
		this.afterlife = true;
		this.emittersSuppressed = true;
		this.groundShadow = false;
		this.sceneryShadow = false;
		if (this.parent != null) {
			// What it hung on may be gone before its particles are; it stays where it was last drawn.
			this.localLocation.set(this.worldLocation);
			this.localRotation.set(this.worldRotation);
			this.localScale.set(this.worldScale);
			setParent(null);
		}
	}

	@Override
	protected void removeLights(final Scene scene2) {
		for (final LightInstance light : this.lights) {
			light.remove(this.scene);
		}
		for (final ParticleEmitter particleEmitter : this.particleEmitters) {
			particleEmitter.onRemove();
		}
	}

	/** The team color it was given, or -1. */
	public int getTeamColor() {
		return this.teamColor;
	}

	/**
	 * Set the team color of this instance.
	 */
	public MdxComplexInstance setTeamColor(final int id) {
		this.teamColor = id;
		this.replaceableTextures = ((MdxModel) this.model).textureSet(this.replaceableTextures, 1,
				(Texture) this.model.viewer.loadTeamTexture(1, id), 2,
				(Texture) this.model.viewer.loadTeamTexture(2, id));
		for (final AttachmentInstance attachmentInstance : this.attachments) {
			if (attachmentInstance.internalInstance != null) {
				attachmentInstance.internalInstance.setTeamColor(id);
			}
		}
		return this;
	}

	/** Like {@link #setTeamColor}, but an instance that waits for its model takes the textures only once it has it. */
	public void setTeamColorOnceLoaded(final int id) {
		if (isWaiting()) {
			this.teamColor = id;
		}
		else {
			setTeamColor(id);
		}
	}

	@Override
	protected void modelLoaded() {
		if (this.teamColor != -1) {
			setTeamColor(this.teamColor);
		}
		if (this.modelLoadedObserver != null) {
			final Runnable observer = this.modelLoadedObserver;
			this.modelLoadedObserver = null;
			observer.run();
		}
	}

	@Override
	public void setReplaceableTexture(final int replaceableTextureId, final String replaceableTextureFile) {
		this.replaceableTextures = replaced(this.replaceableTextures, replaceableTextureId, replaceableTextureFile);
	}

	private Texture[] replaced(final Texture[] textures, final int id, final String file) {
		final Texture texture = (Texture) this.model.viewer.loadInstanceTexture(file, PathSolver.DEFAULT, null);
		return ((MdxModel) this.model).textureSet(textures == null ? NO_REPLACEABLE_TEXTURES : textures, id, texture, id,
				texture);
	}

	public void copyReplaceableTexturesFrom(final MdxComplexInstance source) {
		if (source.replaceableTextures != NO_REPLACEABLE_TEXTURES) {
			this.replaceableTextures = source.replaceableTextures;
		}
	}

	@Override
	public void setReplaceableTextureHD(final int replaceableTextureId, final String replaceableTextureFile) {
		this.replaceableTextures_diffuse = replaced(this.replaceableTextures_diffuse, replaceableTextureId,
				replaceableTextureFile + "_diffuse.dds");
		this.replaceableTextures_normal = replaced(this.replaceableTextures_normal, replaceableTextureId,
				replaceableTextureFile + "_normal.dds");
		this.replaceableTextures_orm = replaced(this.replaceableTextures_orm, replaceableTextureId,
				replaceableTextureFile + "_orm.dds");
	}

	/**
	 * Whether a texture the instance draws with is not uploaded yet; one that was let go is asked for, as its draw
	 * would. Drawn meanwhile, the model shows only the parts whose textures are there.
	 */
	public boolean hasPendingTexture() {
		final GL20 gl = this.model.viewer.gl;
		boolean pending = false;
		for (final Texture texture : ((MdxModel) this.model).textures) {
			final Texture mapped = texture == null ? null : this.textureMapper.get(texture);
			pending |= BatchGroup.isPending(gl, mapped != null ? mapped : texture);
		}
		return pending | anyPending(gl, this.replaceableTextures) | anyPending(gl, this.replaceableTextures_diffuse)
				| anyPending(gl, this.replaceableTextures_normal) | anyPending(gl, this.replaceableTextures_orm);
	}

	private static boolean anyPending(final GL20 gl, final Texture[] textures) {
		boolean pending = false;
		if (textures != null) {
			for (final Texture texture : textures) {
				pending |= BatchGroup.isPending(gl, texture);
			}
		}
		return pending;
	}

	private void ownVertexColor() {
		if (this.vertexColor == WHITE_VERTEX_COLOR) {
			this.vertexColor = WHITE_VERTEX_COLOR.clone();
		}
	}

	/**
	 * Set the vertex color of this instance.
	 */
	public MdxComplexInstance setVertexColor(final float[] color) {
		ownVertexColor();
		RenderMathUtils.copy(color, 0, this.vertexColor, 0, color.length);

		return this;
	}

	/**
	 * Set the vertex color of this instance.
	 */
	public MdxComplexInstance setVertexColor(final Color color) {
		ownVertexColor();
		this.vertexColor[0] = color.r;
		this.vertexColor[1] = color.g;
		this.vertexColor[2] = color.b;
		this.vertexColor[3] = color.a;
		return this;
	}

	public MdxComplexInstance setVertexColor(final float r, final float g, final float b, final float a) {
		ownVertexColor();
		this.vertexColor[0] = r;
		this.vertexColor[1] = g;
		this.vertexColor[2] = b;
		this.vertexColor[3] = a;
		return this;
	}

	public MdxComplexInstance setVertexAlpha(final float alpha) {
		ownVertexColor();
		this.vertexColor[3] = alpha;

		return this;
	}

	/**
	 * Set the sequence of this instance.
	 */
	public MdxComplexInstance setSequence(final int id) {
		final MdxModel model = (MdxModel) this.model;

		if (model.ok) {

			final int lastSequence = this.sequence;
			this.sequence = id;

			final List<Sequence> sequences = model.sequences;

			if ((id < 0) || (id > (sequences.size() - 1))) {
				this.sequence = -1;
				this.frame = 0;
				this.floatingFrame = 0;
				this.allowParticleSpawn = false;
			}
			else {
				// Without nodes there is no pose to blend from.
				if ((this.blendTime > 0) && (lastSequence != -1) && (this.sortedNodes != null)) {
					if ((this.blendTimeRemaining <= 0) && (this.counter > 0)) {
						this.blendTimeRemaining = this.blendTime;
						for (int i = 0, l = this.sortedNodes.length; i < l; i++) {
							final SkeletalNode node = this.sortedNodes[i];
							node.beginBlending();
						}
					}
				}

				this.frame = (int) sequences.get(id).getInterval()[0]; // TODO not cast
				this.floatingFrame = this.frame;
				this.sequenceEnded = false;
			}

			resetEventEmitters();

			this.forced = true;
			trackClock();
		}

		return this;
	}

	private void trackClock() {
		if (this.scene instanceof WorldScene) {
			((WorldScene) this.scene).trackClock(this);
		}
	}

	/**
	 * Set the seuqnece loop mode. 0 to never loop, 1 to loop based on the model,
	 * and 2 to always loop. 3 was added by Retera as "hide after done" for gameplay
	 * spawned effects
	 */
	public MdxComplexInstance setSequenceLoopMode(final SequenceLoopMode mode) {
		this.sequenceLoopMode = mode;
		trackClock();

		return this;
	}

	/**
	 * Get an attachment node.
	 */
	public MdxNode getAttachment(final int id) {
		loadNow();
		ensurePosedSkeleton();
		final MdxModel model = (MdxModel) this.model;
		final Attachment attachment = model.attachments.get(id);

		if (attachment != null) {
			return this.nodes[attachment.index];
		}

		return null;
	}

	/**
	 * Event emitters depend on keyframe index changes to emit, rather than only
	 * values. To work, they need to check what the last keyframe was, and only if
	 * it's a different one, do something. When changing sequences, these states
	 * need to be reset, so they can immediately emit things if needed.
	 */
	private void resetEventEmitters() {
		/// TODO: Update this. Said Ghostwolf.
		for (final EventObjectEmitter<?, ?> eventObjectEmitter : this.eventObjectEmitters) {
			eventObjectEmitter.reset();
		}
	}

	@Override
	protected RenderBatch getBatch(final TextureMapper textureMapper2) {
		throw new UnsupportedOperationException("NOT API");
	}

	public Bounds getBounds() {
		if (this.sequence == -1) {
			return this.model.bounds;
		}
		else {
			if (((MdxModel) this.model).sequences.isEmpty()) {
				Log.error("Printing diagnostics for corrupted state MdxComplexInstance (about to crash)");
				Log.warn("Model name: " + ((MdxModel) this.model).name);
			}
			final Bounds sequenceBounds = ((MdxModel) this.model).sequences.get(this.sequence).getBounds();
			if (sequenceBounds.r == 0) {
				return this.model.bounds;
			}
			else {
				return sequenceBounds;
			}
		}
	}

	public boolean intersectRayBounds(final Ray ray, final Vector3 intersection) {
		return CollisionShape.intersectRayBounds(getBounds(), this.worldMatrix, ray, intersection);
	}

	/**
	 * An instance that was never in view is loaded and put in its place before a ray is tried on it, as one that has
	 * been seen would be.
	 */
	private void loadForIntersection() {
		if (loadNow() && (this.scene != null)) {
			update(0f, this.scene);
		}
	}

	/**
	 * Intersects a world ray with the model's CollisionShapes. Only ever call this
	 * function on the Gdx thread because it uses static variables to hold state
	 * while processing.
	 *
	 * @param ray
	 */
	public boolean intersectRayWithCollisionSimple(final Ray ray, final Vector3 intersection) {
		loadForIntersection();
		// A model that finishes loading late loads its instances afterwards; until then they have no nodes.
		if (!ensurePosedSkeleton()) {
			return false;
		}
		final MdxModel mdxModel = (MdxModel) this.model;
		final List<CollisionShape> collisionShapes = mdxModel.collisionShapes;
		boolean intersected = false;
		ray.getEndPoint(intersection, 99999);
		for (final CollisionShape collisionShape : collisionShapes) {
			final MdxNode mdxNode = this.nodes[collisionShape.index];
			if (collisionShape.checkIntersect(ray, mdxNode, intersectionHeap)) {
				if (intersectionHeap.dst2(ray.origin) < intersection.dst2(ray.origin)) {
					intersection.set(intersectionHeap);
				}
				intersected = true;
			}
		}
		return intersected || (collisionShapes.isEmpty() && intersectRayBounds(ray, intersection));
	}

	/**
	 * Intersects a world ray with the model's geosets. Only ever call this function
	 * on the Gdx thread because it uses static variables to hold state while
	 * processing.
	 *
	 * @param ray
	 */
	public boolean intersectRayWithMeshSlow(final Ray ray, final Vector3 intersection) {
		final MdxModel mdxModel = (MdxModel) this.model;
		final float[] alphaHeap = SceneUpdateWorkers.heaps().alpha;
		boolean intersected = false;
		ray.getEndPoint(intersection, 99999);
		for (final Geoset geoset : mdxModel.geosets) {
			if (geoset.pickVertices != null) {
				geoset.getAlpha(alphaHeap, this.sequence, this.frame, this.counter);
				if (alphaHeap[0] > 0) {
					if (CollisionShape.intersectRayTriangles(ray, this, geoset, intersectionHeap)) {
						if (intersectionHeap.dst2(ray.origin) < intersection.dst2(ray.origin)) {
							intersection.set(intersectionHeap);
						}
						intersected = true;
					}
				}
			}
		}
		return intersected;
	}

	/**
	 * Intersects a world ray with the model's CollisionShapes. Only ever call this
	 * function on the Gdx thread because it uses static variables to hold state
	 * while processing.
	 *
	 * @param ray
	 */
	public boolean intersectRayWithCollision(final Ray ray, final Vector3 intersection, final boolean alwaysUseMesh,
			final boolean onlyUseMesh) {
		if (onlyUseMesh && isLazyLoad() && this.model.ok && ((MdxModel) this.model).isMeshAlphaStatic()) {
			// The triangles are tried in the instance's own space, and where the bones put them is read from the model:
			// one that was never in view needs its place, not its nodes.
			if (this.dirty) {
				recalculateTransformation();
			}
		}
		else {
			loadForIntersection();
			if (!hasSkeleton()) {
				return false;
			}
		}
		final MdxModel mdxModel = (MdxModel) this.model;
		final List<CollisionShape> collisionShapes = mdxModel.collisionShapes;
		final float[] alphaHeap = SceneUpdateWorkers.heaps().alpha;
		if (!onlyUseMesh) {
			// the triangles alone are tried in the instance's own space, the shapes on their nodes
			ensurePosedSkeleton();
			for (final CollisionShape collisionShape : collisionShapes) {
				final MdxNode mdxNode = this.nodes[collisionShape.index];
				if (collisionShape.checkIntersect(ray, mdxNode, intersection)) {
					return true;
				}
			}
		}
		if (collisionShapes.isEmpty() || alwaysUseMesh) {
			CollisionShape.beginPosedRay(ray, this);
			for (final Geoset geoset : mdxModel.geosets) {
				if (geoset.pickVertices != null) {
					geoset.getAlpha(alphaHeap, this.sequence, this.frame, this.counter);
					if (alphaHeap[0] > 0) {
						if (CollisionShape.intersectPosedTriangles(this, geoset, this.sequence, this.frame, this.counter,
								intersection)) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	public void setAnimationSpeed(final float speedRatio) {
		this.animationSpeed = speedRatio;
		for (final AttachmentInstance attachmentInstance : this.attachments) {
			if (attachmentInstance.internalInstance != null) {
				attachmentInstance.internalInstance.setAnimationSpeed(speedRatio);
			}
		}
	}

	public float getAnimationSpeed() {
		return this.animationSpeed;
	}

	public float getBlendTime() {
		return this.blendTime;
	}

	public void setBlendTime(final float blendTime) {
		this.blendTime = blendTime;
	}

	/** Shows the current sequence's pose at once instead of blending into it from the one before. */
	public void endBlending() {
		this.blendTimeRemaining = 0;
	}

	public void setFrame(final int frame) {
		this.frame = frame;
		this.floatingFrame = frame;
	}

	public void setFrameByRatio(final float ratioOfAnimationCompleted) {
		if (this.sequence != -1) {
			final Sequence currentlyPlayingSequence = ((MdxModel) this.model).sequences.get(this.sequence);
			final long start = currentlyPlayingSequence.getInterval()[0];
			final int lastIntegerFrame = this.frame;
			final float lastFloatingFrame = this.floatingFrame;
			final long sequenceLength = currentlyPlayingSequence.getInterval()[1] - start;
			final float newFloatingFrame = start + (sequenceLength * ratioOfAnimationCompleted);
			float frameTime = newFloatingFrame - lastFloatingFrame;
			if (frameTime < 0) {
				frameTime += sequenceLength;
			}
			this.floatingFrame = newFloatingFrame;
			this.frame = (int) this.floatingFrame;
			this.blendTimeRemaining -= frameTime;
			int integerFrameTime = this.frame - lastIntegerFrame;
			if (integerFrameTime < 0) {
				integerFrameTime += sequenceLength;
			}
			this.counter += integerFrameTime;
			for (final AttachmentInstance attachmentInstance : this.attachments) {
				if (attachmentInstance.internalInstance != null) {
					attachmentInstance.internalInstance.setFrameByRatio(ratioOfAnimationCompleted);
				}
			}
		}
	}

	public int clampFrame(final int frameToClamp) {
		final MdxModel model = (MdxModel) this.model;
		final int sequenceId = this.sequence;
		if ((sequenceId >= 0) && (sequenceId < model.sequences.size())) {
			final Sequence sequence = model.sequences.get(sequenceId);
			final long[] interval = sequence.getInterval();
			return (int) Math.max(interval[0], Math.min(interval[1], frameToClamp));
		}
		return frameToClamp;
	}

	public MdxNode inefficientlyGetNodeByNameSearch(final String name) {
		if (this.model.ok && ensurePosedSkeleton()) {
			for (final MdxNode node : this.nodes) {
				if ((node.name != null) && node.name.equalsIgnoreCase(name)) {
					return node;
				}
			}
		}
		return null;
	}
}
