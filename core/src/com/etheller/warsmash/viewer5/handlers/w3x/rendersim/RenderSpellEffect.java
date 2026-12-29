package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.math.Quaternion;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;

import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.IndexedSequence;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

public class RenderSpellEffect extends AllocatedHandle implements RenderEffect, ScriptEffect {
	public static final PrimaryTag[] DEFAULT_ANIMATION_QUEUE = { PrimaryTag.BIRTH, PrimaryTag.STAND, PrimaryTag.DEATH };
	public static final PrimaryTag[] STAND_ONLY = { PrimaryTag.STAND };
	public static final PrimaryTag[] DEATH_ONLY = { PrimaryTag.DEATH };
	public static final PrimaryTag[] STAND_THEN_DEATH = { PrimaryTag.STAND, PrimaryTag.DEATH };
	private SequenceLoopMode sequenceLoopMode;
	private MdxComplexInstance modelInstance;
	private PrimaryTag[] animationQueue;
	private final EnumSet<SecondaryTag> requiredAnimationNames;
	private int animationQueueIndex;
	private List<Sequence> sequences;
	private boolean killWhenDone = true;
	/** The unit it is attached to, whose vertex alpha it follows; null for an effect on anything else. */
	private RenderUnit hostUnit;
	/** A script made it: what it shows stays after its stand animation ends, until the script destroys it. */
	private boolean heldUntilDestroyed;
	private boolean removedWithoutDeath;
	/** The script destroyed it, or its owner ended it: what is left of its animations plays out. */
	private boolean ending;
	/** What it shows is a stand animation: when that has played, the effect rests on its last frame. */
	private boolean standing;
	private String modelName;
	private CWidget widget;
	private List<String> attachPoints;
	private boolean everyAttachPoint;
	private float pointX;
	private float pointY;
	private float yaw;
	private Object savedForm;
	/** What the script holds for the effect when the render side made it later; null when that is the effect itself. */
	private AllocatedHandle scriptHandle;
	private final War3MapViewer viewer;
	/** Where a script put it, null until a script asks or moves it. */
	private ScriptEffectPlace place;
	private float baseRenderZ;
	private float scriptPitch;
	private float scriptRoll;
	private final float[] scriptScale = { 1, 1, 1 };
	/** The handle that keeps what the script reads back, null when this effect is the handle itself. */
	private ScriptEffectState scriptState;
	/** The height it was last drawn at, for what asks after the model is gone. */
	private float lastLocalZ;
	private final EnumSet<SecondaryTag> scriptSubAnimations = EnumSet.noneOf(SecondaryTag.class);
	private final List<Integer> scriptQueuedSequences = new java.util.ArrayList<>();
	/** Whether the model is still being read: the effect starts its animations when it is built. */
	private boolean waiting;
	/** The animation of its own that a loaded game goes on with, and how far it was; -1 for none. */
	private int resumedSequence = -1;
	private int resumedTime;

	public RenderSpellEffect(final MdxComplexInstance modelInstance, final War3MapViewer war3MapViewer, final float yaw,
			final PrimaryTag[] animationQueue, final EnumSet<SecondaryTag> requiredAnimationNames) {
		this.viewer = war3MapViewer;
		this.modelInstance = modelInstance;
		modelInstance.hiddenInFog = true;
		this.animationQueue = animationQueue;
		this.requiredAnimationNames = requiredAnimationNames;
		final MdxModel model = (MdxModel) this.modelInstance.model;
		this.sequences = model.getSequences();
		this.sequenceLoopMode = SequenceLoopMode.MODEL_LOOP;
		this.modelInstance.setSequenceLoopMode(sequenceLoopMode);
		this.modelInstance.localRotation.setFromAxisRad(0, 0, 1, yaw);
		this.modelInstance.sequenceEnded = true;
		if (modelInstance.isWaiting()) {
			this.waiting = true;
			modelInstance.modelLoadedObserver = this::modelBuilt;
		}
		else {
			start();
		}
	}

	private void start() {
		final MdxModel model = (MdxModel) this.modelInstance.model;
		playNextAnimation();
		if ((this.modelInstance.sequence == -1) && (model.getSequences().size() > 0)) {
			this.modelInstance.setSequence(0);
			this.animationQueueIndex = 0;
		}
	}

	private void modelBuilt() {
		this.waiting = false;
		// an effect taken away while it waited has nothing to play
		if ((this.modelInstance != null) && (this.animationQueue.length > 0)) {
			this.sequences = ((MdxModel) this.modelInstance.model).getSequences();
			if (this.heldUntilDestroyed && this.ending) {
				dieAtOnce();
			}
			start();
			resumeOwnAnimation();
		}
	}

	/** Builds the model now when it is still being read, for what needs its sequences. */
	private void ensureBuilt() {
		if (this.waiting) {
			((MdxModel) this.modelInstance.model).finishPending();
		}
	}

	@Override
	public boolean updateAnimations(final War3MapViewer war3MapViewer, final float deltaTime) {
		if (this.modelInstance == null) {
			return true;
		}
		if (this.waiting) {
			return false;
		}
		followHostAlpha();
		if ((this.modelInstance.scene == null) && this.killWhenDone && (this.ending || !this.heldUntilDestroyed)) {
			// It left the scene with the unit it was on: its clock stands, so its animations would never end.
			this.lastLocalZ = this.modelInstance.localLocation.z;
			this.modelInstance.setParent(null);
			this.modelInstance = null;
			this.sequences = Collections.emptyList();
			return true;
		}
		if (this.modelInstance.sequenceEnded && !this.scriptQueuedSequences.isEmpty()
				&& ((this.animationQueueIndex >= this.animationQueue.length) || isDeathHeldNext())) {
			playScriptSequence(this.scriptQueuedSequences.remove(0));
		}
		if (this.modelInstance.sequenceEnded && this.standing && !this.ending) {
			return false;
		}
		if (this.modelInstance.sequenceEnded && this.heldUntilDestroyed && !this.ending
				&& (this.animationQueueIndex >= this.animationQueue.length)) {
			return false;
		}
		final boolean everythingDone = this.modelInstance.sequenceEnded && this.animationQueueIndex >= this.animationQueue.length
				&& this.scriptQueuedSequences.isEmpty();
		if (everythingDone) {
			if (this.killWhenDone) {
				if (!war3MapViewer.worldScene.leaveParticles(this.modelInstance)) {
					if (this.modelInstance.parent != null) {
						this.modelInstance.setParent(null);
					}
					war3MapViewer.worldScene.removeInstance(this.modelInstance);
					this.modelInstance.retire();
				}
				this.lastLocalZ = this.modelInstance.localLocation.z;
				// A script may keep the handle for good; it must not keep the model with it.
				this.modelInstance = null;
				this.sequences = Collections.emptyList();
				return true;
			} else {
				this.animationQueueIndex = 0;
				return false;
			}
		}
		playNextAnimation();
		return everythingDone;
	}

	public void setHostUnit(final RenderUnit hostUnit) {
		this.hostUnit = hostUnit;
	}

	/** Measured on 1.29: the geosets of an effect on a unit of no vertex alpha are gone with it. */
	void followHostAlpha() {
		if (this.hostUnit != null) {
			this.modelInstance.setGeosetsHidden(this.hostUnit.instance.vertexColor[3] == 0);
		}
	}

	/** All that is left is the death animation, which plays only once the script destroys the effect. */
	private boolean isDeathHeldNext() {
		return this.heldUntilDestroyed && !this.ending && (this.animationQueueIndex < this.animationQueue.length)
				&& (this.animationQueue[this.animationQueueIndex] == PrimaryTag.DEATH);
	}

	private void playNextAnimation() {
		while (this.modelInstance.sequenceEnded && (this.animationQueueIndex < this.animationQueue.length)) {
			if (isDeathHeldNext()) {
				return;
			}
			applySequence();
			this.animationQueueIndex++;
		}
	}

	public void applySequence() {
		if ((this.modelInstance == null) || this.waiting) {
			return;
		}
		final PrimaryTag tag = this.animationQueue[this.animationQueueIndex];
		final IndexedSequence sequence = SequenceUtils.selectSequence(tag, requiredAnimationNames, this.sequences,
				true);
		if ((sequence != null) && (sequence.index != -1)) {
			this.modelInstance.setSequenceLoopMode(loopModeFor(tag, this.sequenceLoopMode));
			this.modelInstance.setSequence(sequence.index);
			this.standing = tag == PrimaryTag.STAND;
		}
	}

	/** No animation is an exception, a stand neither: whether it repeats is what the model says of it. */
	static SequenceLoopMode loopModeFor(final PrimaryTag tag, final SequenceLoopMode requestedMode) {
		return requestedMode;
	}

	/** Takes the model off the scene now; false while it is still being read and cannot be taken off yet. */
	public boolean release() {
		if (this.modelInstance == null) {
			return true;
		}
		if (this.waiting) {
			return false;
		}
		if (!this.viewer.worldScene.leaveParticles(this.modelInstance)) {
			if (this.modelInstance.parent != null) {
				this.modelInstance.setParent(null);
			}
			this.viewer.worldScene.removeInstance(this.modelInstance);
			this.modelInstance.retire();
		}
		this.lastLocalZ = this.modelInstance.localLocation.z;
		this.modelInstance = null;
		this.sequences = Collections.emptyList();
		return true;
	}

	/** Ends it now: no death animation is played and no particle stays. */
	public void removeAtOnce() {
		if ((this.modelInstance == null) || this.waiting) {
			removeWithoutDeath();
			return;
		}
		if (this.modelInstance.parent != null) {
			this.modelInstance.setParent(null);
		}
		if (this.modelInstance.scene != null) {
			this.viewer.worldScene.removeInstance(this.modelInstance);
		}
		this.modelInstance.retire();
		this.lastLocalZ = this.modelInstance.localLocation.z;
		this.modelInstance = null;
		this.sequences = Collections.emptyList();
		this.ending = true;
	}

	public void setAnimations(final PrimaryTag[] animations, final boolean killWhenDone) {
		this.animationQueue = animations;
		this.animationQueueIndex = 0;
		setKillWhenDone(killWhenDone);
		if (this.waiting) {
			// the first of them is played when the model is built
			return;
		}
		if (this.animationQueueIndex > 0) {
			// ending an effect that was held has started its death already
			return;
		}
		applySequence();
		this.animationQueueIndex++;
	}

	@Override
	public void setKillWhenDone(final boolean killWhenDone) {
		this.killWhenDone = killWhenDone;
		if (killWhenDone) {
			this.ending = true;
		}
		if (this.modelInstance == null) {
			return;
		}
		if (killWhenDone) {
			sequenceLoopMode = SequenceLoopMode.NEVER_LOOP;
			this.modelInstance.setSequenceLoopMode(SequenceLoopMode.NEVER_LOOP);
			if (this.heldUntilDestroyed && !this.waiting && dieAtOnce()) {
				playNextAnimation();
			}
		}
		else {
			this.modelInstance.setSequenceLoopMode(sequenceLoopMode);
		}
	}

	/**
	 * Measured on 1.29: DestroyEffect cuts what the effect is showing and plays its death animation, also in the moment
	 * it was made; an effect whose model has no death animation plays its current one to the end.
	 */
	private boolean dieAtOnce() {
		for (final Sequence sequence : this.sequences) {
			if (sequence.getPrimaryTags().contains(PrimaryTag.DEATH)) {
				this.animationQueue = DEATH_ONLY;
				this.animationQueueIndex = 0;
				this.scriptQueuedSequences.clear();
				this.modelInstance.sequenceEnded = true;
				return true;
			}
		}
		return false;
	}

	/** For the effects scripts make: they last until DestroyEffect, however short their animations are. */
	public RenderSpellEffect holdUntilDestroyed() {
		this.heldUntilDestroyed = true;
		return this;
	}

	/** What a saved game needs to show this effect again. */
	public RenderSpellEffect setOrigin(final String modelName, final CWidget widget, final List<String> attachPoints,
			final float pointX, final float pointY, final float yaw) {
		this.modelName = modelName;
		this.widget = widget;
		this.attachPoints = attachPoints;
		this.pointX = pointX;
		this.pointY = pointY;
		this.yaw = yaw;
		return this;
	}

	/** Whether the effect is only shown on a point that has every one of the names. */
	public RenderSpellEffect setEveryAttachPoint(final boolean everyAttachPoint) {
		this.everyAttachPoint = everyAttachPoint;
		return this;
	}

	public boolean isEveryAttachPoint() {
		return this.everyAttachPoint;
	}

	public String getModelName() {
		return this.modelName;
	}

	public CWidget getWidget() {
		return this.widget;
	}

	public List<String> getAttachPoints() {
		return this.attachPoints;
	}

	public float getPointX() {
		return this.pointX;
	}

	public float getPointY() {
		return this.pointY;
	}

	public float getYaw() {
		return this.yaw;
	}

	public float getLocalZ() {
		if (this.modelInstance == null) {
			return this.lastLocalZ;
		}
		return this.modelInstance.localLocation.z;
	}

	public AllocatedHandle getScriptHandle() {
		return this.scriptHandle == null ? this : this.scriptHandle;
	}

	public void setScriptHandle(final AllocatedHandle scriptHandle) {
		this.scriptHandle = scriptHandle;
	}

	public Object getSavedForm() {
		return this.savedForm;
	}

	public void setSavedForm(final Object savedForm) {
		this.savedForm = savedForm;
	}

	/** Stays until something ends it, unlike an effect that plays once and is gone. */
	public boolean isLasting() {
		return (this.modelInstance != null) && (this.modelName != null) && (this.sequenceLoopMode != SequenceLoopMode.NEVER_LOOP)
				&& !this.ending;
	}

	/** The animation a script plays on it, by its place in the model, or -1 while it shows its own ones. */
	public int getScriptSequence() {
		return (this.modelInstance == null) || this.ending || (this.animationQueue.length > 0) ? -1
				: this.modelInstance.sequence;
	}

	/** How far the animation a script plays is, in the model's frames. */
	public int getScriptSequenceTime() {
		final int sequence = getScriptSequence();
		return sequence < 0 ? 0 : (int) (this.modelInstance.frame - this.sequences.get(sequence).getInterval()[0]);
	}

	/** The animation of its own it shows, by its place in the model, or -1 when a script plays one or none is shown. */
	public int getOwnSequence() {
		if (this.waiting) {
			return this.resumedSequence;
		}
		return (this.modelInstance == null) || this.ending || (this.animationQueue.length == 0) ? -1
				: this.modelInstance.sequence;
	}

	/** How far that animation is, in the model's frames. */
	public int getOwnSequenceTime() {
		if (this.waiting) {
			return this.resumedTime;
		}
		final int sequence = getOwnSequence();
		return sequence < 0 ? 0 : (int) (this.modelInstance.frame - this.sequences.get(sequence).getInterval()[0]);
	}

	/** Goes on with the animation of its own it showed when the game was saved, once the model is there. */
	public void resumeOwnAnimation(final int sequence, final int time) {
		this.resumedSequence = sequence;
		this.resumedTime = time;
		if (!this.waiting) {
			resumeOwnAnimation();
		}
	}

	private void resumeOwnAnimation() {
		final int index = this.resumedSequence;
		this.resumedSequence = -1;
		// the model may be another one than when the game was saved, and a script or the effect's end comes first
		if ((index < 0) || (index >= this.sequences.size()) || this.ending || (this.animationQueue.length == 0)) {
			return;
		}
		final Sequence sequence = this.sequences.get(index);
		if ((index > 0) && sequence.getPrimaryTags().contains(PrimaryTag.DEATH)) {
			// the models of other graphics number their animations otherwise; what is shown now never is the death
			return;
		}
		final long length = sequence.getInterval()[1] - sequence.getInterval()[0];
		this.standing = sequence.getPrimaryTags().contains(PrimaryTag.STAND);
		this.animationQueueIndex = sequence.getPrimaryTags().contains(PrimaryTag.BIRTH) ? 0 : 1;
		this.modelInstance.setSequenceLoopMode(this.sequenceLoopMode);
		this.modelInstance.setSequence(index);
		this.modelInstance.setFrame((int) (sequence.getInterval()[0] + Math.min(this.resumedTime, length)));
	}

	public int[] getScriptQueuedSequences() {
		final int[] queued = new int[this.scriptQueuedSequences.size()];
		for (int i = 0; i < queued.length; i++) {
			queued[i] = this.scriptQueuedSequences.get(i);
		}
		return queued;
	}

	/** Goes on with the animations a script had played and queued when the game was saved. */
	public void resumeScriptAnimation(final int sequence, final int time, final int[] queued) {
		ensureBuilt();
		if ((sequence >= 0) && (sequence < this.sequences.size())) {
			playScriptSequence(sequence);
			this.modelInstance.setFrame((int) this.sequences.get(sequence).getInterval()[0] + time);
		}
		for (final int next : queued) {
			if (next < this.sequences.size()) {
				this.scriptQueuedSequences.add(next);
			}
		}
	}

	@Override
	public void removeWithoutDeath() {
		if (this.modelInstance == null) {
			return;
		}
		this.animationQueue = new PrimaryTag[0];
		this.animationQueueIndex = 0;
		this.killWhenDone = true;
		this.ending = true;
		this.modelInstance.sequenceEnded = true;
		this.modelInstance.hide();
		this.removedWithoutDeath = true;
	}

	public boolean isRemovedWithoutDeath() {
		return this.removedWithoutDeath;
	}

	public void setHeight(final float height) {
		if (this.modelInstance == null) {
			return;
		}
		this.modelInstance.setLocation(modelInstance.localLocation.x, modelInstance.localLocation.y, height);
	}

	@Override
	public RenderSpellEffect getLiveEffect() {
		return this.modelInstance == null ? null : this;
	}

	public MdxComplexInstance getModelInstance() {
		return this.modelInstance;
	}

	private boolean isScriptPlaced() {
		return (this.widget == null) && (this.modelName != null);
	}

	private ScriptEffectPlace ensurePlace() {
		if (this.place == null) {
			this.baseRenderZ = getLocalZ();
			this.place = new ScriptEffectPlace(this.pointX, this.pointY, this.viewer == null ? this.baseRenderZ
					: this.viewer.terrain.getGroundHeight(this.pointX, this.pointY));
		}
		return this.place;
	}

	/** Where the script moved it, null until a script asks or moves it. */
	public ScriptEffectPlace getPlace() {
		return this.place;
	}

	/** An effect of a loaded game, made on its creation point: later moves count from there as before the save. */
	public void restorePlace(final ScriptEffectPlace saved, final float x, final float y, final float z) {
		this.baseRenderZ = getLocalZ();
		this.place = saved.copy();
		if (this.modelInstance != null) {
			this.modelInstance.setLocation(x, y, z);
		}
		this.lastLocalZ = z;
	}

	public ScriptEffectState getScriptState() {
		return this.scriptState;
	}

	public void setScriptState(final ScriptEffectState scriptState) {
		this.scriptState = scriptState;
	}

	/** The position the local getters report; an effect on a widget reports zeros, as measured on 1.29. */
	public float getScriptX() {
		return isScriptPlaced() ? ensurePlace().getX() : 0;
	}

	public float getScriptY() {
		return isScriptPlaced() ? ensurePlace().getY() : 0;
	}

	public float getScriptZ() {
		return isScriptPlaced() ? ensurePlace().getZ() : 0;
	}

	/** Moves an effect placed on the ground as {@link ScriptEffectPlace} says; an effect on a widget stays on it. */
	public void setScriptPosition(final Float x, final Float y, final Float z, final boolean overGround) {
		if (!isScriptPlaced()) {
			return;
		}
		final ScriptEffectPlace moved = ensurePlace();
		moved.move(x, y, z);
		float renderZ = z != null ? moved.getZ() : this.baseRenderZ;
		if (overGround && (this.viewer != null)) {
			renderZ += this.viewer.terrain.getGroundHeight(moved.getX(), moved.getY());
		}
		if (this.modelInstance != null) {
			this.modelInstance.setLocation(moved.getX(), moved.getY(), renderZ);
		}
		this.lastLocalZ = renderZ;
	}

	/** Where the effect stands now, from its own fields so that it is known while the model is still being read. */
	public float getPlacedX() {
		if (this.modelInstance != null) {
			return this.modelInstance.localLocation.x;
		}
		return this.place != null ? this.place.getX() : this.pointX;
	}

	public float getPlacedY() {
		if (this.modelInstance != null) {
			return this.modelInstance.localLocation.y;
		}
		return this.place != null ? this.place.getY() : this.pointY;
	}

	public float getSavedScaleX() {
		return this.scriptScale[0];
	}

	public float getSavedScaleY() {
		return this.scriptScale[1];
	}

	public float getSavedScaleZ() {
		return this.scriptScale[2];
	}

	public float getScriptPitch() {
		return this.scriptPitch;
	}

	public float getScriptRoll() {
		return this.scriptRoll;
	}

	/** Jumps to the given time, in seconds, into the animation playing now. */
	public void setScriptTime(final float seconds) {
		if (this.modelInstance == null) {
			return;
		}
		ensureBuilt();
		final int sequenceIndex = this.modelInstance.sequence;
		if ((sequenceIndex < 0) || (sequenceIndex >= this.sequences.size())) {
			return;
		}
		final Sequence sequence = this.sequences.get(sequenceIndex);
		final long start = sequence.getInterval()[0];
		final long length = sequence.getInterval()[1] - start;
		long offset = (long) (seconds * 1000);
		if (length > 0) {
			offset = Math.max(0, Math.min(length, offset));
		}
		this.modelInstance.setFrame((int) (start + offset));
	}

	/** The sequence an animation name asks for (the script's name and the sub animations it set), or -1. */
	private int selectScriptSequence(final String animationName) {
		final EnumSet<PrimaryTag> primaryTags = EnumSet.noneOf(PrimaryTag.class);
		final EnumSet<SecondaryTag> secondaryTags = EnumSet.noneOf(SecondaryTag.class);
		final boolean tagsOnly = Sequence.populateTags(primaryTags, secondaryTags,
				animationName == null ? "" : animationName);
		secondaryTags.addAll(this.scriptSubAnimations);
		IndexedSequence sequence = tagsOnly ? null
				: SequenceUtils.selectSequenceByName(animationName, this.sequences, true, Math::random);
		if (sequence == null) {
			sequence = SequenceUtils.selectSequence(Sequence.any(primaryTags), secondaryTags, this.sequences, true);
		}
		return (sequence == null) ? -1 : sequence.index;
	}

	private void playScriptSequence(final int sequenceIndex) {
		this.animationQueue = new PrimaryTag[0];
		this.animationQueueIndex = 0;
		final Sequence sequence = this.sequences.get(sequenceIndex);
		// A stand animation repeats if the model says so, any other plays once and holds its last frame until the next one.
		this.standing = sequence.getPrimaryTags().contains(PrimaryTag.STAND);
		this.modelInstance.setSequenceLoopMode(this.standing
				? loopModeFor(PrimaryTag.STAND, SequenceLoopMode.MODEL_LOOP) : SequenceLoopMode.NEVER_LOOP);
		this.modelInstance.setSequence(sequenceIndex);
	}

	/** BlzSetSpecialEffectAnimation and BlzPlaySpecialEffect: the animation plays now, the queued ones are dropped. */
	public void playScriptAnimation(final String animationName) {
		if (this.modelInstance == null) {
			return;
		}
		ensureBuilt();
		final int index = selectScriptSequence(animationName);
		if (index >= 0) {
			this.scriptQueuedSequences.clear();
			playScriptSequence(index);
		}
	}

	/** BlzQueueSpecialEffectAnimation: plays after the animation playing now and the ones queued before. */
	public void queueScriptAnimation(final String animationName) {
		if (this.modelInstance == null) {
			return;
		}
		ensureBuilt();
		final int index = selectScriptSequence(animationName);
		if (index >= 0) {
			if (this.modelInstance.sequenceEnded && this.scriptQueuedSequences.isEmpty()) {
				playScriptSequence(index);
			}
			else {
				this.scriptQueuedSequences.add(index);
			}
		}
	}

	public void addScriptSubAnimation(final SecondaryTag tag) {
		this.scriptSubAnimations.add(tag);
	}

	public void removeScriptSubAnimation(final SecondaryTag tag) {
		this.scriptSubAnimations.remove(tag);
	}

	public String[] getScriptSubAnimations() {
		final String[] names = new String[this.scriptSubAnimations.size()];
		int count = 0;
		for (final SecondaryTag tag : this.scriptSubAnimations) {
			names[count++] = tag.name();
		}
		return names;
	}

	public void clearScriptSubAnimations() {
		this.scriptSubAnimations.clear();
	}

	/** The scale of the three axes after BlzSetSpecialEffectMatrixScale, or the uniform scale. */
	public void setScriptMatrixScale(final float x, final float y, final float z) {
		this.scriptScale[0] = x;
		this.scriptScale[1] = y;
		this.scriptScale[2] = z;
		if (this.modelInstance != null) {
			this.modelInstance.setScale(new float[] { x, y, z });
		}
	}

	/** BlzSetSpecialEffectScale: the same for all three axes. */
	public void setScriptScale(final float scale) {
		this.scriptScale[0] = scale;
		this.scriptScale[1] = scale;
		this.scriptScale[2] = scale;
		if (this.modelInstance != null) {
			this.modelInstance.setUniformScale(scale);
		}
	}

	public float getScriptScale() {
		return this.modelInstance == null ? this.scriptScale[0] : this.modelInstance.localScale.x;
	}

	/** BlzResetSpecialEffectMatrix: the scale and the turn the script gave go back to what the effect had. */
	public void resetScriptMatrix() {
		this.scriptScale[0] = 1;
		this.scriptScale[1] = 1;
		this.scriptScale[2] = 1;
		if (this.modelInstance != null) {
			this.modelInstance.setUniformScale(1f);
		}
		if (isScriptPlaced()) {
			setScriptOrientation(this.yaw, 0, 0);
		}
	}

	public void setScriptOrientation(final float yaw, final float pitch, final float roll) {
		if (!isScriptPlaced()) {
			return;
		}
		this.yaw = yaw;
		this.scriptPitch = pitch;
		this.scriptRoll = roll;
		final Quaternion rotation = new Quaternion().setFromAxisRad(0, 0, 1, yaw);
		rotation.mul(new Quaternion().setFromAxisRad(0, -1, 0, pitch));
		rotation.mul(new Quaternion().setFromAxisRad(1, 0, 0, roll));
		if (this.modelInstance != null) {
			this.modelInstance.setRotation(new float[] { rotation.x, rotation.y, rotation.z, rotation.w });
		}
	}
}
