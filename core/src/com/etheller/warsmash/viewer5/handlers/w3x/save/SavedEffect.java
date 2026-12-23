package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.util.Arrays;
import java.util.Collections;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.LiveRenderObject;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffectPlace;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffectState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PendingEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/**
 * Takes the place of a lasting effect in a saved game: what is needed to show it again. The model instance is not
 * saved: a loaded effect goes on with the animation it showed.
 */
public final class SavedEffect extends AllocatedHandle implements SimulationRenderComponentModel, ScriptEffectState {
	private String modelName;
	private CWidget widget;
	private String[] attachPoints;
	private boolean everyAttachPoint;
	private float x;
	private float y;
	private float z;
	private float yaw;
	private float pitch;
	private float roll;
	@SavedDefault("1")
	private float scaleX = 1;
	@SavedDefault("1")
	private float scaleY = 1;
	@SavedDefault("1")
	private float scaleZ = 1;
	/** Where the script moved it, null when it stands where it was made. */
	private ScriptEffectPlace place;
	/** Its model could not be shown: only what the script reads of it is kept. */
	private boolean undrawn;
	private boolean ended;
	@SavedDefault("-1")
	private int animation = -1;
	private int animationTime;
	private int[] queuedAnimations;
	private String[] subAnimations;
	/** The effect's own animation, when no script played one: what BlzSetSpecialEffectTime moves. */
	@SavedDefault("-1")
	private int ownAnimation = -1;
	private int ownAnimationTime;
	@SavedDefault("1")
	private float timeScale = 1;
	/** In milliseconds. */
	private float blendTime;
	@SavedDefault("-1")
	private int teamColor = -1;
	/** Red, green, blue and alpha, null in older saves. */
	private float[] color;
	private LiveRenderObject<RenderSpellEffect> liveObject;

	private RenderSpellEffect live() {
		return this.liveObject == null ? null : this.liveObject.value;
	}

	static SavedEffect of(final RenderSpellEffect effect) {
		SavedEffect saved = (SavedEffect) effect.getSavedForm();
		if (saved == null) {
			saved = new SavedEffect();
			saved.modelName = effect.getModelName();
			saved.widget = effect.getWidget();
			saved.attachPoints = effect.getAttachPoints() == null ? null
					: effect.getAttachPoints().toArray(new String[0]);
			saved.everyAttachPoint = effect.isEveryAttachPoint();
			saved.x = effect.getPointX();
			saved.y = effect.getPointY();
			saved.yaw = effect.getYaw();
			saved.liveObject = new LiveRenderObject<>(effect);
			effect.setSavedForm(saved);
		}
		// one shown again after a load has no id: its saved form is the script's handle itself
		if (effect.getScriptHandle().getHandleId() != 0) {
			saved.takePlaceOf(effect.getScriptHandle());
		}
		saved.z = effect.getLocalZ();
		if (saved.widget == null) {
			// Triggers may have moved or turned it since it was made.
			saved.x = effect.getPlacedX();
			saved.y = effect.getPlacedY();
			saved.yaw = effect.getYaw();
		}
		saved.pitch = effect.getScriptPitch();
		saved.roll = effect.getScriptRoll();
		saved.scaleX = effect.getSavedScaleX();
		saved.scaleY = effect.getSavedScaleY();
		saved.scaleZ = effect.getSavedScaleZ();
		saved.ended = !effect.isLasting();
		saved.animation = effect.getScriptSequence();
		saved.animationTime = effect.getScriptSequenceTime();
		saved.queuedAnimations = effect.getScriptQueuedSequences();
		saved.subAnimations = effect.getScriptSubAnimations();
		saved.ownAnimation = effect.getOwnSequence();
		saved.ownAnimationTime = effect.getOwnSequenceTime();
		if (effect.getModelInstance() != null) {
			saved.timeScale = effect.getModelInstance().getAnimationSpeed();
			saved.blendTime = effect.getModelInstance().getBlendTime();
			saved.teamColor = effect.getModelInstance().getTeamColor();
			saved.color = effect.getModelInstance().vertexColor.clone();
		}
		final ScriptEffectState state = effect.getScriptState();
		if (state == null) {
			saved.place = effect.getPlace();
		}
		else if (state != saved) {
			saved.keep(state);
		}
		return saved;
	}

	/** The effect of a script that the render thread has not made yet: it will be shown as the script asked. */
	static SavedEffect of(final PendingEffect pending) {
		final PendingEffect.Creation creation = pending.creation();
		final SavedEffect saved = new SavedEffect();
		saved.takePlaceOf(pending);
		saved.modelName = creation.modelName;
		saved.widget = creation.widget;
		saved.attachPoints = creation.attachPoints == null ? null : creation.attachPoints.toArray(new String[0]);
		saved.x = creation.x;
		saved.y = creation.y;
		saved.yaw = creation.yaw;
		saved.ended = pending.isEnded();
		saved.keep(pending);
		return saved;
	}

	/** The effect of a script whose model could not be shown. */
	static SavedEffect undrawn(final PendingEffect pending) {
		if (pending.creation() == null) {
			return new SavedEffect();
		}
		final SavedEffect saved = of(pending);
		saved.undrawn = saved.modelName != null;
		saved.modelName = null;
		saved.ended = true;
		return saved;
	}

	private void keep(final ScriptEffectState state) {
		this.place = state.knownPlace();
		this.scaleX = state.getScale(0);
		this.scaleY = state.getScale(1);
		this.scaleZ = state.getScale(2);
	}

	void show(final War3MapViewer viewer) {
		if (this.ended || (live() != null) || (this.modelName == null)) {
			return;
		}
		if (this.widget instanceof CUnit) {
			if (viewer.getRenderPeer((CUnit) this.widget) == null) {
				return;
			}
		}
		final RenderSpellEffect effect;
		if (this.widget != null) {
			effect = viewer.addSpecialEffectTarget(this.modelName, this.widget,
					this.attachPoints == null ? Collections.<String>emptyList() : Arrays.asList(this.attachPoints),
					this.everyAttachPoint);
		}
		else {
			effect = this.place == null ? viewer.addSpecialEffect(this.modelName, this.x, this.y, this.yaw)
					: viewer.addSpecialEffect(this.modelName, this.place.getPointX(), this.place.getPointY(),
							this.yaw);
		}
		if (effect != null) {
			this.liveObject = new LiveRenderObject<>(effect);
			effect.setSavedForm(this);
			effect.setScriptState(this);
			effect.holdUntilDestroyed();
			effect.setAnimations(RenderSpellEffect.STAND_THEN_DEATH, false);
			if (this.widget == null) {
				if (this.place == null) {
					effect.setHeight(this.z);
				}
				else {
					effect.restorePlace(this.place, this.x, this.y, this.z);
				}
				if ((this.pitch != 0) || (this.roll != 0)) {
					effect.setScriptOrientation(this.yaw, this.pitch, this.roll);
				}
			}
			if ((this.scaleX != 1) || (this.scaleY != 1) || (this.scaleZ != 1)) {
				effect.setScriptMatrixScale(this.scaleX, this.scaleY, this.scaleZ);
			}
			if (this.subAnimations != null) {
				for (final String name : this.subAnimations) {
					effect.addScriptSubAnimation(SecondaryTag.valueOf(name));
				}
			}
			effect.getModelInstance().setAnimationSpeed(this.timeScale);
			if (this.teamColor != -1) {
				effect.getModelInstance().setTeamColor(this.teamColor);
			}
			if (this.color != null) {
				effect.getModelInstance().setVertexColor(this.color);
			}
			if ((this.animation >= 0) || ((this.queuedAnimations != null) && (this.queuedAnimations.length > 0))) {
				effect.resumeScriptAnimation(this.animation, this.animationTime, this.queuedAnimations);
			}
			if (this.ownAnimation >= 0) {
				effect.resumeOwnAnimation(this.ownAnimation, this.ownAnimationTime);
			}
			// last, so that what it shows does not blend in from the stand it started with
			effect.getModelInstance().setBlendTime(this.blendTime);
		}
	}

	@Override
	public ScriptEffectPlace place(final CSimulation simulation) {
		if ((this.place == null) && (this.widget == null) && ((this.modelName != null) || this.undrawn)) {
			this.place = new ScriptEffectPlace(this.x, this.y,
					simulation.getTerrainData().getMeshGroundZ(this.x, this.y));
		}
		return this.place;
	}

	@Override
	public ScriptEffectPlace knownPlace() {
		return this.place;
	}

	@Override
	public void setScale(final float x, final float y, final float z) {
		this.scaleX = x;
		this.scaleY = y;
		this.scaleZ = z;
	}

	@Override
	public float getScale(final int axis) {
		return axis == 0 ? this.scaleX : axis == 1 ? this.scaleY : this.scaleZ;
	}

	@Override
	public void remove() {
		this.ended = true;
		if (live() != null) {
			live().setAnimations(RenderSpellEffect.DEATH_ONLY, true);
		}
	}

	@Override
	public void setHeight(final float height) {
		this.z = height;
		if (live() != null) {
			live().setHeight(height);
		}
	}

	@Override
	public void setKillWhenDone(final boolean killWhenDone) {
		this.ended = killWhenDone;
		if (live() != null) {
			live().setKillWhenDone(killWhenDone);
		}
	}

	@Override
	public RenderSpellEffect getLiveEffect() {
		return live();
	}

	@Override
	public void removeWithoutDeath() {
		this.ended = true;
		if (live() != null) {
			live().removeWithoutDeath();
		}
	}
}
