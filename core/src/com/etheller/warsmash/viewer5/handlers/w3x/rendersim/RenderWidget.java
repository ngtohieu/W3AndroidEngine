package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.IndexedSequence;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedLook;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedUnitLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;

public interface RenderWidget {
	MdxComplexInstance getInstance();

	CWidget getSimulationWidget();

	void updateAnimations(War3MapViewer war3MapViewer);

	boolean isIntersectedOnMeshAlways();

	float getSelectionScale();

	float getX();

	float getY();

	float getZ();

	void unassignSelectionCircle();

	void assignSelectionCircle(SplatMover t);

	void unassignSelectionPreviewHighlight();

	void assignSelectionPreviewHighlight(SplatMover t);

	SplatMover getSelectionCircle();

	boolean isSelectable(CSimulation simulation, int byPlayer);

	boolean isShowSelectionCircleAboveWater();

	public static final class UnitAnimationListenerImpl implements CUnitAnimationListener {
		private final MdxComplexInstance instance;
		protected final EnumSet<AnimationTokens.SecondaryTag> secondaryAnimationTags = EnumSet
				.noneOf(AnimationTokens.SecondaryTag.class);
		private final EnumSet<AnimationTokens.SecondaryTag> recycleSet = EnumSet
				.noneOf(AnimationTokens.SecondaryTag.class);
		private PrimaryTag currentAnimation;

		/** Whether the model is on a death, decay or dissipate animation, or still holds the last frame of one. */
		public boolean isDeathAnimation() {
			return (this.currentAnimation == PrimaryTag.DEATH) || (this.currentAnimation == PrimaryTag.DECAY)
					|| (this.currentAnimation == PrimaryTag.DISSIPATE);
		}
		private EnumSet<SecondaryTag> currentAnimationSecondaryTags = SequenceUtils.EMPTY;
		private float currentSpeedRatio = 1;
		/** The speed a script gave the unit: it goes on top of the speed of every animation. */
		private float scriptTimeScale = 1;
		/** Whether the current animation is the walk of a moving unit, whose legs keep to the ground it covers. */
		private boolean walking;
		private boolean currentlyAllowingRarityVariations;
		private int currentSequenceIndex = -1;
		/** The duration asked for the current animation while the model was not built yet, 0 for none. */
		private float waitingDuration;
		/** The sequence name a script asked for while the model was not built yet, null for none. */
		private String waitingName;
		/** The look of a loaded game for when the model is built, unless something else is played before. */
		private SavedUnitLook waitingLook;
		private final Queue<QueuedAnimation> animationQueue = new LinkedList<>();
		private int lastWalkFrame = -1;
		private float animationWalkSpeed;
		private float animationRunSpeed;
		private MdxNode turretBone;
		private LockTarget turretFacingLock;
		private MdxNode headBone;
		private LockTarget headFacingLock;
		// The bones are looked up when a lock first turns one: the lookup makes the instance's nodes, and most units on a
		// big map are never seen. Until then no bone is turned, so none has to be put back either.
		private boolean turretBoneToFind;
		private boolean headBoneToFind;
		private Runnable activityObserver;
		private War3MapViewer map;

		public UnitAnimationListenerImpl(final MdxComplexInstance instance, final float animationWalkSpeed,
				final float animationRunSpeed) {
			this.instance = instance;
			this.animationWalkSpeed = animationWalkSpeed;
			this.animationRunSpeed = animationRunSpeed;
			this.turretBoneToFind = this.instance.hasNodes();
			this.headBoneToFind = this.turretBoneToFind;
			if (isWaiting()) {
				instance.modelLoadedObserver = this::modelLoaded;
			}
		}

		/**
		 * While the model's file is still being read, the instance has no sequences: what the game asks for is kept
		 * and played when the model is built.
		 */
		private boolean isWaiting() {
			return this.instance.isWaiting();
		}

		private void keepWhileWaiting(final PrimaryTag animationName, final EnumSet<SecondaryTag> secondaryAnimationTags,
				final int sequenceIndex, final float speedRatio, final float duration,
				final boolean allowRarityVariations) {
			this.waitingLook = null;
			this.currentAnimation = animationName;
			this.currentAnimationSecondaryTags = secondaryAnimationTags;
			this.currentSequenceIndex = sequenceIndex;
			this.currentSpeedRatio = speedRatio;
			this.walking = false;
			this.waitingDuration = duration;
			this.currentlyAllowingRarityVariations = allowRarityVariations;
		}

		void modelLoaded() {
			this.turretBone = null;
			this.headBone = null;
			this.turretBoneToFind = this.instance.hasNodes();
			this.headBoneToFind = this.turretBoneToFind;
			final List<QueuedAnimation> queued = new ArrayList<>(this.animationQueue);
			final float duration = this.waitingDuration;
			this.waitingDuration = 0;
			final String name = this.waitingName;
			this.waitingName = null;
			if ((name != null) && playAnimationNamed(name, this.currentAnimation, this.currentAnimationSecondaryTags,
					this.currentlyAllowingRarityVariations)) {
				// played by its own name
			}
			else if (this.currentSequenceIndex != -1) {
				playAnimation(true, this.currentSequenceIndex, this.currentSpeedRatio,
						this.currentlyAllowingRarityVariations);
			}
			else if (this.currentAnimation != null) {
				if (duration > 0) {
					playAnimationWithDuration(true, this.currentAnimation, this.currentAnimationSecondaryTags, duration,
							this.currentlyAllowingRarityVariations);
				}
				else {
					play(true, this.currentAnimation, this.currentAnimationSecondaryTags, this.currentSpeedRatio,
							this.currentlyAllowingRarityVariations, this.walking);
				}
			}
			this.animationQueue.addAll(queued);
			final SavedUnitLook look = this.waitingLook;
			this.waitingLook = null;
			if (look != null) {
				showSaved(look);
			}
		}

		@Override
		public void playWalkAnimation(final boolean force, final float currentMovementSpeed,
				final boolean allowRarityVariations) {
			EnumSet<SecondaryTag> secondaryWalkTags;
			float animationMoveSpeed;
			if ((this.animationWalkSpeed != this.animationRunSpeed) && (this.animationRunSpeed > 0)) {
				// the nearer of the two, whichever is the faster
				final float midpoint = (this.animationWalkSpeed + this.animationRunSpeed) / 2;
				if (this.animationWalkSpeed < this.animationRunSpeed ? currentMovementSpeed >= midpoint
						: currentMovementSpeed <= midpoint) {
					secondaryWalkTags = SequenceUtils.FAST;
					animationMoveSpeed = this.animationRunSpeed;
				}
				else {
					secondaryWalkTags = SequenceUtils.EMPTY;
					animationMoveSpeed = this.animationWalkSpeed;
				}
			}
			else {
				secondaryWalkTags = SequenceUtils.EMPTY;
				animationMoveSpeed = this.animationWalkSpeed;
			}
			animationMoveSpeed *= this.instance.localScale.x;
			// A model without a walk speed, or a unit that hardly moves, walks at the animation's own speed.
			final float speedRatio = (animationMoveSpeed == 0) || (currentMovementSpeed < 1) ? 1
					: currentMovementSpeed / animationMoveSpeed;
			play(force, PrimaryTag.WALK, secondaryWalkTags, speedRatio, allowRarityVariations, true);
		}

		@Override
		public boolean addSecondaryTag(final AnimationTokens.SecondaryTag tag) {
			return this.secondaryAnimationTags.add(tag);
		}

		@Override
		public boolean removeSecondaryTag(final AnimationTokens.SecondaryTag tag) {
			return this.secondaryAnimationTags.remove(tag);
		}

		@Override
		public void forceResetCurrentAnimation() {
			if (!this.animationQueue.isEmpty()) {
				playQueued(this.animationQueue.poll());
			}
			else if ((this.currentAnimation == null) && (this.currentSequenceIndex == -1)) {
				// Nothing was asked for yet: the tags alone would take any sequence that has them, a portrait one
				// among them, which shows the model's portrait backdrop in the world.
				playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
			}
			else {
				play(true, this.currentAnimation, this.currentAnimationSecondaryTags, this.currentSpeedRatio,
						this.currentlyAllowingRarityVariations, this.walking);
			}
		}

		@Override
		public void replayEndedAnimation() {
			if (!this.instance.sequenceEnded) {
				return;
			}
			final QueuedAnimation nextAnimation = this.animationQueue.poll();
			if (nextAnimation != null) {
				playQueued(nextAnimation);
			}
			else if (this.currentSequenceIndex != -1) {
				playAnimation(true, this.currentSequenceIndex, this.currentSpeedRatio,
						this.currentlyAllowingRarityVariations);
			}
			else {
				play(true, this.currentAnimation, this.currentAnimationSecondaryTags, this.currentSpeedRatio,
						this.currentlyAllowingRarityVariations, this.walking);
			}
		}

		@Override
		public EnumSet<SecondaryTag> getSecondaryTags() {
			return this.secondaryAnimationTags;
		}

		/**
		 * Sets who is told when the animation state changes from outside the instance (a new animation or a queued
		 * one), so an owner with nothing to do need not be updated every frame.
		 */
		public void setActivityObserver(final Runnable activityObserver) {
			this.activityObserver = activityObserver;
		}

		/** The map whose units the turret and the head can follow. */
		void setMap(final War3MapViewer map) {
			this.map = map;
		}

		private LockTarget lockOn(final AbilityTarget target) {
			return new LockTargetGame(target, (this.map != null) && (target instanceof CUnit)
					? this.map.getRenderPeer((CUnit) target)
					: null);
		}

		public void wake() {
			SimThreadGuard.assertGl();
			if (this.activityObserver != null) {
				this.activityObserver.run();
			}
		}

		@Override
		public void playAnimation(final boolean force, final int sequenceIndex, final float speedRatio,
				final boolean allowRarityVariations) {
			wake();
			this.animationQueue.clear();
			if (isWaiting()) {
				keepWhileWaiting(null, SequenceUtils.EMPTY, sequenceIndex, speedRatio, 0, allowRarityVariations);
				return;
			}
			if (force || this.instance.sequenceEnded) {
				this.currentSpeedRatio = speedRatio;
				this.walking = false;
				showAnimationSpeed();
				final MdxModel model = (MdxModel) this.instance.model;
				if ((sequenceIndex >= 0) && (sequenceIndex < model.sequences.size())) {
					final Sequence sequence = model.sequences.get(sequenceIndex);
					final boolean isWalk = sequence.getPrimaryTags().contains(PrimaryTag.WALK);
					if (!isWalk && (this.currentAnimation == PrimaryTag.WALK)) {
						this.lastWalkFrame = this.instance.frame;
					}
					this.instance.setSequence(sequenceIndex);
					if ((this.lastWalkFrame != -1) && (isWalk) && (this.currentAnimation != PrimaryTag.WALK)) {
						this.instance.setFrame(this.instance.clampFrame(this.lastWalkFrame));
					}
					this.currentAnimation = Sequence.any(sequence.getPrimaryTags());
					this.currentAnimationSecondaryTags = sequence.getSecondaryTags();
					this.currentlyAllowingRarityVariations = allowRarityVariations;
					this.currentSequenceIndex = sequenceIndex;
				}
			}
		}

		@Override
		public void playAnimation(final boolean force, final PrimaryTag animationName,
				final EnumSet<SecondaryTag> secondaryAnimationTags, final float speedRatio,
				final boolean allowRarityVariations) {
			play(force, animationName, secondaryAnimationTags, speedRatio, allowRarityVariations, false);
		}

		private void play(final boolean force, final PrimaryTag animationName,
				final EnumSet<SecondaryTag> secondaryAnimationTags, final float speedRatio,
				final boolean allowRarityVariations, final boolean walking) {
			wake();
			this.animationQueue.clear();
			if (isWaiting()) {
				keepWhileWaiting(animationName, secondaryAnimationTags, -1, speedRatio, 0, allowRarityVariations);
				this.walking = walking;
				return;
			}
			if (force || (animationName != this.currentAnimation)
					|| !secondaryAnimationTags.equals(this.currentAnimationSecondaryTags)
					|| this.instance.sequenceEnded) {
				this.currentSpeedRatio = speedRatio;
				this.walking = walking;
				this.recycleSet.clear();
				this.recycleSet.addAll(this.secondaryAnimationTags);
				this.recycleSet.addAll(secondaryAnimationTags);
				showAnimationSpeed();
				if ((animationName != PrimaryTag.WALK) && (this.currentAnimation == PrimaryTag.WALK)) {
					this.lastWalkFrame = this.instance.frame;
				}
				if (SequenceUtils.randomSequence(this.instance, animationName, this.recycleSet,
						allowRarityVariations) != null) {
					if ((this.lastWalkFrame != -1) && (animationName == PrimaryTag.WALK)
							&& (this.currentAnimation != PrimaryTag.WALK)) {
						this.instance.setFrame(this.instance.clampFrame(this.lastWalkFrame));
					}
					this.currentAnimation = animationName;
					this.currentAnimationSecondaryTags = secondaryAnimationTags;
					this.currentlyAllowingRarityVariations = allowRarityVariations;
					this.currentSequenceIndex = -1;
				}
				else if ((animationName == PrimaryTag.STAND) && (this.instance.sequence == -1)) {
					// A new unit drawn with the model of an effect, which has no way to stand: it shows its birth once.
					playAnimation(true, PrimaryTag.BIRTH, SequenceUtils.EMPTY, speedRatio, allowRarityVariations);
				}
			}
			else if (walking && !this.walking) {
				// a walk shown since a game was loaded, or that a script gave the unit before it moved
				this.walking = true;
				showAnimationSpeed();
			}
		}

		@Override
		public void playAnimationWithDuration(final boolean force, final PrimaryTag animationName,
				final EnumSet<SecondaryTag> secondaryAnimationTags, final float duration,
				final boolean allowRarityVariations) {
			wake();
			this.animationQueue.clear();
			if (isWaiting()) {
				keepWhileWaiting(animationName, secondaryAnimationTags, -1, 1.0f, duration, allowRarityVariations);
				return;
			}
			if (force || (animationName != this.currentAnimation)
					|| !secondaryAnimationTags.equals(this.currentAnimationSecondaryTags)) {
				this.recycleSet.clear();
				this.recycleSet.addAll(this.secondaryAnimationTags);
				this.recycleSet.addAll(secondaryAnimationTags);
				if ((animationName != PrimaryTag.WALK) && (this.currentAnimation == PrimaryTag.WALK)) {
					this.lastWalkFrame = this.instance.frame;
				}
				final Sequence sequence = SequenceUtils.randomSequence(this.instance, animationName, this.recycleSet,
						allowRarityVariations);
				if (sequence != null) {
					if ((this.lastWalkFrame != -1) && (animationName == PrimaryTag.WALK)
							&& (this.currentAnimation != PrimaryTag.WALK)) {
						this.instance.setFrame(this.instance.clampFrame(this.lastWalkFrame));
					}
					this.currentAnimation = animationName;
					this.currentAnimationSecondaryTags = secondaryAnimationTags;
					this.currentlyAllowingRarityVariations = allowRarityVariations;
					this.currentSequenceIndex = -1;
					// A script's zero or negative duration has no speed to fit: the sequence plays at its own pace.
					this.currentSpeedRatio = duration > 0
							? ((sequence.getInterval()[1] - sequence.getInterval()[0]) / 1000.0f) / duration
							: 1.0f;
					this.walking = false;
					showAnimationSpeed();
					if (this.currentSpeedRatio == 0) {
						// An endless duration (a corpse that never decays) holds the first frame; a blend into a
						// pose that never advances would never finish.
						this.instance.endBlending();
					}
				}
			}
		}

		@Override
		public void queueAnimation(final PrimaryTag animationName, final EnumSet<SecondaryTag> secondaryAnimationTags,
				final boolean allowRarityVariations) {
			wake();
			this.animationQueue.add(new QueuedAnimation(animationName, secondaryAnimationTags, allowRarityVariations,
					null));
		}

		/** Queues an animation a script named by a sequence's own name, with the tags it falls back to. */
		public void queueAnimationNamed(final String name, final PrimaryTag animationName,
				final EnumSet<SecondaryTag> secondaryAnimationTags, final boolean allowRarityVariations) {
			wake();
			this.animationQueue.add(new QueuedAnimation(animationName, secondaryAnimationTags, allowRarityVariations,
					name));
		}

		/**
		 * Plays the sequence a script names by its own name (Reforged's "Cinematic Listening One", which no tag
		 * spells out). The tags alone would match every sequence with a "Cinematic" tag and play any of them.
		 *
		 * @return false when the model has no sequence of that name, so the tags are used instead
		 */
		public boolean playAnimationNamed(final String name, final PrimaryTag animationName,
				final EnumSet<SecondaryTag> secondaryAnimationTags, final boolean allowRarityVariations) {
			wake();
			if (isWaiting()) {
				this.animationQueue.clear();
				keepWhileWaiting(animationName, secondaryAnimationTags, -1, 1.0f, 0, allowRarityVariations);
				this.waitingName = name;
				return true;
			}
			final IndexedSequence sequence = SequenceUtils.selectSequenceByName(name,
					((MdxModel) this.instance.model).sequences, allowRarityVariations, Math::random);
			if (sequence == null) {
				return false;
			}
			playAnimation(true, sequence.index, 1.0f, allowRarityVariations);
			return true;
		}

		/** Sets the speed a script gives the unit, for the current animation and every later one; 0 freezes it. */
		public void setScriptTimeScale(final float scriptTimeScale) {
			this.scriptTimeScale = scriptTimeScale;
			showAnimationSpeed();
		}

		float getScriptTimeScale() {
			return this.scriptTimeScale;
		}

		private void showAnimationSpeed() {
			this.instance.setAnimationSpeed(
					this.walking ? this.currentSpeedRatio : this.currentSpeedRatio * this.scriptTimeScale);
		}

		/** Notes by which tags the shown animation was asked for and those of the queued ones. */
		void captureAnimations(final SavedLook look) {
			look.animation = tagsOf(this.currentAnimation, this.currentAnimationSecondaryTags);
			look.queuedAnimations = new String[this.animationQueue.size()];
			int i = 0;
			for (final QueuedAnimation queued : this.animationQueue) {
				look.queuedAnimations[i++] = tagsOf(queued.animationName, queued.secondaryAnimationTags);
			}
		}

		private static String tagsOf(final PrimaryTag animationName, final EnumSet<SecondaryTag> secondaryTags) {
			final StringBuilder tags = new StringBuilder(animationName == null ? "" : animationName.name());
			for (final SecondaryTag tag : secondaryTags) {
				tags.append(' ').append(tag.name());
			}
			return tags.toString();
		}

		/** The counterpart of {@link #captureAnimations}; the instance is on the shown sequence already. */
		void restoreAnimations(final SavedLook look) {
			wake();
			this.animationQueue.clear();
			for (final String tags : look.queuedAnimations) {
				this.animationQueue.add(queuedOf(tags, null));
			}
			final QueuedAnimation shown = queuedOf(look.animation, null);
			this.currentAnimation = shown.animationName;
			this.currentAnimationSecondaryTags = shown.secondaryAnimationTags;
			this.currentSequenceIndex = -1;
			this.currentSpeedRatio = 1;
			this.currentlyAllowingRarityVariations = true;
		}

		/** Plays the next queued animation; those behind it stay queued. */
		private void playQueued(final QueuedAnimation next) {
			final List<QueuedAnimation> rest = new ArrayList<>(this.animationQueue);
			if ((next.sequenceName == null) || !playAnimationNamed(next.sequenceName, next.animationName,
					next.secondaryAnimationTags, next.allowRarityVariations)) {
				playAnimation(true, next.animationName, next.secondaryAnimationTags, 1.0f,
						next.allowRarityVariations);
			}
			this.animationQueue.clear();
			this.animationQueue.addAll(rest);
		}

		public void setAnimationWalkSpeed(final float animationWalkSpeed) {
			this.animationWalkSpeed = animationWalkSpeed;
		}

		public void setAnimationRunSpeed(final float animationRunSpeed) {
			this.animationRunSpeed = animationRunSpeed;
		}
		
		@Override
		public void playStopAnimation() {
			if (!isAnimationQueued(PrimaryTag.STAND)) {
				playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
			}
		}

		private boolean isAnimationQueued(final PrimaryTag animationName) {
			for (QueuedAnimation anim : this.animationQueue) {
				// A name without a primary tag, like Reforged's "Cinematic Standard One", queues none.
				if (anim.animationName == animationName) {
					return true;
				}
			}
			return false;
		}

		public void update() {
			if (this.instance.sequenceEnded || (this.instance.sequence == -1)) {
				// animation done
				if ((this.instance.sequence != -1) && (((MdxModel) this.instance.model).getSequences()
						.get(this.instance.sequence).getFlags() == 0)) {
					// animation is a looping animation, which makes way for a queued one when its cycle ends (1.29)
					final QueuedAnimation nextAnimation = this.animationQueue.poll();
					if (nextAnimation != null) {
						playQueued(nextAnimation);
					}
					else if (this.currentSequenceIndex != -1) {
						playAnimation(true, this.currentSequenceIndex, this.currentSpeedRatio,
								this.currentlyAllowingRarityVariations);
					}
					else {
						play(true, this.currentAnimation, this.currentAnimationSecondaryTags, this.currentSpeedRatio,
								this.currentlyAllowingRarityVariations, this.walking);
					}
				}
				else {
					final QueuedAnimation nextAnimation = this.animationQueue.poll();
					if (nextAnimation != null) {
						playQueued(nextAnimation);
					}
					else if ((this.instance.sequence != -1) && (this.currentAnimation == null)) {
						// A one-shot a script asked for by a name with no primary tag (Reforged's "Cinematic Agree
						// One") would otherwise hold its last frame for good; the unit goes back to standing.
						playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
					}
				}
			}
			if (this.turretBoneToFind && (this.turretFacingLock != null)) {
				this.turretBoneToFind = false;
				this.turretBone = this.instance.inefficientlyGetNodeByNameSearch("bone_turret");
			}
			if (this.headBoneToFind && (this.headFacingLock != null)) {
				this.headBoneToFind = false;
				this.headBone = this.instance.inefficientlyGetNodeByNameSearch("bone_head");
			}
			applyLock(this.turretBone, this.turretFacingLock);
			applyLock(this.headBone, this.headFacingLock);
			// The instance may give a node nothing turns to another one while it is out of view.
			if ((this.turretFacingLock == null) && (this.turretBone != null)) {
				this.turretBone = null;
				this.turretBoneToFind = true;
			}
			if ((this.headFacingLock == null) && (this.headBone != null)) {
				this.headBone = null;
				this.headBoneToFind = true;
			}
		}

		private static void applyLock(final MdxNode turretBone, final LockTarget turretFacingLock) {
			if (turretBone != null) {
				if (turretFacingLock == null) {
					if (turretBone.overrideWorldRotation != null) {
						turretBone.setOverrideWorldRotation(null);
					}
				}
				else {
					if (turretBone.overrideWorldRotation == null) {
						turretBone.setOverrideWorldRotation(new Quaternion());
					}
					turretFacingLock.apply(turretBone, turretBone.overrideWorldRotation);
				}
			}
		}

		/** Whether {@link #update()} does nothing until {@link #wake()} is called or the sequence ends. */
		boolean isAtRest() {
			return !this.walking && (this.turretFacingLock == null) && (this.turretBone == null)
					&& (this.headFacingLock == null) && (this.headBone == null) && !this.instance.sequenceEnded
					&& ((this.instance.sequence != -1) || this.animationQueue.isEmpty());
		}

		@Override
		public void lockTurretFacing(final AbilityTarget target) {
			wake();
			this.turretFacingLock = lockOn(target);
		}

		public void lockTurretFacing(final RenderUnit target, final Vector3 offset) {
			wake();
			this.turretFacingLock = new LockTargetRenderGeometry(target, offset);
		}

		@Override
		public void clearTurretFacing() {
			this.turretFacingLock = null;
		}

		@Override
		public void lockHeadFacing(final AbilityTarget target) {
			wake();
			this.headFacingLock = lockOn(target);
		}

		public void lockHeadFacing(final RenderUnit target, final Vector3 offset) {
			wake();
			this.headFacingLock = new LockTargetRenderGeometry(target, offset);
		}

		@Override
		public void clearHeadFacing() {
			this.headFacingLock = null;
		}

		/** @return the look for a saved game, null for a unit that only stands, as every unit of a loaded game does */
		SavedUnitLook captureUnitLook() {
			final SavedUnitLook look = new SavedUnitLook();
			look.head = gazeOf(this.headFacingLock);
			look.turret = gazeOf(this.turretFacingLock);
			final boolean onlyStands = (this.currentAnimation == PrimaryTag.STAND)
					&& this.currentAnimationSecondaryTags.isEmpty() && (this.currentSequenceIndex == -1)
					&& (this.waitingName == null) && this.animationQueue.isEmpty() && (this.waitingLook == null);
			if (!onlyStands) {
				captureAnimation(look);
			}
			return onlyStands && (look.head == null) && (look.turret == null) ? null : look;
		}

		private void captureAnimation(final SavedUnitLook look) {
			this.instance.settleClock(true);
			final SavedUnitLook shown = this.waitingLook;
			look.animation = shown != null ? shown.animation
					: tagsOf(this.currentAnimation, this.currentAnimationSecondaryTags);
			look.exactSequence = shown != null ? shown.exactSequence : this.currentSequenceIndex != -1;
			look.rarityAllowed = shown != null ? shown.rarityAllowed : this.currentlyAllowingRarityVariations;
			look.speed = shown != null ? shown.speed : this.currentSpeedRatio;
			if (shown != null) {
				look.sequence = shown.sequence;
				look.sequenceIndex = shown.sequenceIndex;
				look.sequenceTime = shown.sequenceTime;
			}
			else if (!isWaiting() && (this.instance.sequence != -1)) {
				final Sequence sequence = ((MdxModel) this.instance.model).getSequences().get(this.instance.sequence);
				look.sequence = sequence.getName();
				look.sequenceIndex = this.instance.sequence;
				look.sequenceTime = this.instance.frame - (int) sequence.getInterval()[0];
			}
			else {
				look.sequence = this.waitingName;
				look.sequenceIndex = this.currentSequenceIndex;
			}
			look.queuedAnimations = new String[this.animationQueue.size()];
			look.queuedNames = new String[this.animationQueue.size()];
			int i = 0;
			for (final QueuedAnimation queued : this.animationQueue) {
				look.queuedNames[i] = queued.sequenceName;
				look.queuedAnimations[i++] = tagsOf(queued.animationName, queued.secondaryAnimationTags);
			}
		}

		/** The counterpart of {@link #captureUnitLook}, without the gazes. */
		void restoreUnitLook(final SavedUnitLook look) {
			if (look.animation == null) {
				return;
			}
			wake();
			this.animationQueue.clear();
			for (int i = 0; i < look.queuedAnimations.length; i++) {
				this.animationQueue.add(queuedOf(look.queuedAnimations[i], look.queuedNames[i]));
			}
			if (isWaiting()) {
				this.waitingLook = look;
			}
			else {
				showSaved(look);
			}
		}

		private void showSaved(final SavedUnitLook look) {
			final List<Sequence> sequences = ((MdxModel) this.instance.model).getSequences();
			int index = look.sequenceIndex;
			// The game may be loaded with other graphics than it was saved with.
			if ((look.sequence != null) && ((index < 0) || (index >= sequences.size())
					|| !sequences.get(index).getName().equals(look.sequence))) {
				index = sequences.size() - 1;
				while ((index >= 0) && !sequences.get(index).getName().equals(look.sequence)) {
					index--;
				}
			}
			final QueuedAnimation shown = queuedOf(look.animation, null);
			final boolean known = (index >= 0) && (index < sequences.size());
			if (known) {
				this.instance.setSequence(index);
				this.instance.setFrame(this.instance
						.clampFrame((int) sequences.get(index).getInterval()[0] + look.sequenceTime));
			}
			else if (SequenceUtils.randomSequence(this.instance, shown.animationName, shown.secondaryAnimationTags,
					look.rarityAllowed) == null) {
				return;
			}
			this.instance.endBlending();
			this.currentAnimation = shown.animationName;
			this.currentAnimationSecondaryTags = shown.secondaryAnimationTags;
			this.currentSequenceIndex = known && look.exactSequence ? index : -1;
			this.currentlyAllowingRarityVariations = look.rarityAllowed;
			this.currentSpeedRatio = look.speed;
			showAnimationSpeed();
		}

		private static QueuedAnimation queuedOf(final String tags, final String sequenceName) {
			final EnumSet<PrimaryTag> primaryTags = EnumSet.noneOf(PrimaryTag.class);
			final EnumSet<SecondaryTag> secondaryTags = EnumSet.noneOf(SecondaryTag.class);
			Sequence.populateTags(primaryTags, secondaryTags, tags);
			return new QueuedAnimation(Sequence.any(primaryTags), secondaryTags, true, sequenceName);
		}

		private static SavedUnitLook.Gaze gazeOf(final LockTarget lock) {
			if (!(lock instanceof LockTargetRenderGeometry)) {
				return null;
			}
			final LockTargetRenderGeometry shown = (LockTargetRenderGeometry) lock;
			final SavedUnitLook.Gaze gaze = new SavedUnitLook.Gaze();
			gaze.target = shown.target.getSimulationUnit();
			gaze.offsetX = shown.offset.x;
			gaze.offsetY = shown.offset.y;
			gaze.offsetZ = shown.offset.z;
			return gaze;
		}
	}

	public static final class QueuedAnimation {
		private final PrimaryTag animationName;
		private final EnumSet<SecondaryTag> secondaryAnimationTags;
		private final boolean allowRarityVariations;
		private final String sequenceName;

		public QueuedAnimation(final PrimaryTag animationName, final EnumSet<SecondaryTag> secondaryAnimationTags,
				final boolean allowRarityVariations, final String sequenceName) {
			this.animationName = animationName;
			this.secondaryAnimationTags = secondaryAnimationTags;
			this.allowRarityVariations = allowRarityVariations;
			this.sequenceName = sequenceName;
		}
	}

	SplatMover getSelectionPreviewHighlight();
}
