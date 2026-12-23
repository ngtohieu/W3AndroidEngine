package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffectState;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffectPlace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;

/**
 * What a script's effect handle is while the simulation runs on its own thread: the handle exists at once, the effect
 * itself is made by the render thread when the frame that holds the creating command is played, and is attached then.
 * Every use of the effect runs as a command after the one that made it, on the render thread; where the script put it and
 * the scale it gave are kept here too, so that reading them back neither waits for that thread nor depends on it.
 */
public final class PendingEffect extends AllocatedHandle implements ScriptEffectState {
	/**
	 * How the script asked for the effect, which a save made before the render thread has made it keeps in its place:
	 * the model, and either the widget it is attached to (with the attachment points) or the spot it stands on.
	 */
	public static final class Creation {
		public final String modelName;
		public final CWidget widget;
		public final List<String> attachPoints;
		public final float x;
		public final float y;
		public final float yaw;

		public Creation(final String modelName, final CWidget widget, final List<String> attachPoints, final float x,
				final float y, final float yaw) {
			this.modelName = modelName;
			this.widget = widget;
			this.attachPoints = attachPoints == null ? null : new ArrayList<>(attachPoints);
			this.x = x;
			this.y = y;
			this.yaw = yaw;
		}
	}

	private final Creation creation;
	private volatile boolean attached;
	private volatile boolean ended;
	private volatile RenderSpellEffect effect;
	/** What the script reads back, kept on the simulation thread whatever became of the drawn effect. */
	private ScriptEffectPlace place;
	private final float[] scale = { 1, 1, 1 };

	public PendingEffect() {
		this(null);
	}

	public PendingEffect(final Creation creation) {
		this.creation = creation;
	}

	/** How the script asked for the effect, null when the way is not known. */
	public Creation creation() {
		return this.creation;
	}

	@Override
	public ScriptEffectPlace place(final CSimulation simulation) {
		if ((this.place == null) && (this.creation != null) && (this.creation.widget == null)
				&& (this.creation.modelName != null)) {
			this.place = new ScriptEffectPlace(this.creation.x, this.creation.y,
					simulation.getTerrainData().getMeshGroundZ(this.creation.x, this.creation.y));
		}
		return this.place;
	}

	@Override
	public ScriptEffectPlace knownPlace() {
		return this.place;
	}

	@Override
	public void setScale(final float x, final float y, final float z) {
		this.scale[0] = x;
		this.scale[1] = y;
		this.scale[2] = z;
	}

	@Override
	public float getScale(final int axis) {
		return this.creation == null ? 0 : this.scale[axis];
	}

	/** The script destroyed or removed the effect; a save made before the render thread made it keeps it ended. */
	public void markEnded() {
		this.ended = true;
	}

	public boolean isEnded() {
		return this.ended;
	}

	/** Whether the render thread has played the creating command, whether or not it could show the model. */
	public boolean isAttached() {
		return this.attached;
	}

	/** Render thread: the effect the creating command made, null when the model could not be shown. */
	public void attach(final RenderSpellEffect made) {
		if ((made != null) && (made.getHandleId() == 0)) {
			// the effect stands for the script's handle, as when no thread makes it later: a save names it by this id
			made.setHandleId(getHandleId());
			made.setScriptHandle(this);
		}
		if (made != null) {
			made.setScriptState(this);
		}
		this.effect = made;
		this.attached = true;
	}

	/** The made effect, or null while it is not made yet or could not be. */
	public RenderSpellEffect made() {
		return this.effect;
	}

	@Override
	public void setKillWhenDone(final boolean killWhenDone) {
		final RenderSpellEffect made = this.effect;
		if (made != null) {
			made.setKillWhenDone(killWhenDone);
		}
	}

	@Override
	public void removeWithoutDeath() {
		final RenderSpellEffect made = this.effect;
		if (made != null) {
			made.removeWithoutDeath();
		}
	}

	@Override
	public RenderSpellEffect getLiveEffect() {
		final RenderSpellEffect made = this.effect;
		return made == null ? null : made.getLiveEffect();
	}
}
