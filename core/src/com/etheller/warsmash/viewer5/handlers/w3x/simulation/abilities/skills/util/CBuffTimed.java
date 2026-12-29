package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractCBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public abstract class CBuffTimed extends AbstractCBuff {
	private SimulationRenderComponent fx;
	private final float duration;
	/** How long it lasts when the unit has bad buffs for a shorter time, else 0. */
	private float shortenedDuration;
	private final CExactExpiry expiry = new CExactExpiry();
	private boolean timerPaused;

	public CBuffTimed(final int handleId, final War3ID code, final War3ID alias, final float duration) {
		super(handleId, code, alias);
		this.duration = duration;
	}

	protected boolean showsArt() {
		return true;
	}

	protected abstract void onBuffAdd(final CSimulation game, final CUnit unit);

	protected abstract void onBuffRemove(final CSimulation game, final CUnit unit);

	/** Which art of the list of the buff is shown; less than 0 for the whole of it. */
	protected int getArtIndex() {
		return -1;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		final float time = CUnitBonuses.buffTime(unit, isPositive(), this.duration);
		this.shortenedDuration = time == this.duration ? 0 : time;
		onBuffAdd(game, unit);
		if (showsArt()) {
			this.fx = getArtIndex() < 0 ? game.createPersistentSpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET)
					: game.createPersistentSpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET, getArtIndex());
		}
		this.expiry.start(game, time);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.expiry.cancel(game);
		onBuffRemove(game, unit);
		if (this.fx != null) {
			this.fx.remove();
		}
	}

	/** Lets the buff last this much longer than it was going to. */
	public void extendDuration(final CSimulation game, final float seconds) {
		this.expiry.postpone(game, seconds);
	}

	public void setTimerPaused(final boolean timerPaused) {
		this.timerPaused = timerPaused;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit caster) {
		if (this.timerPaused) {
			this.expiry.postpone(game, WarsmashConstants.SIMULATION_STEP_TIME);
			return;
		}
		if (this.expiry.isDue(game) && this.expiry.check(game, simulation -> caster.remove(simulation, this))) {
			caster.remove(game, this);
		}
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		// The time left is kept.
		this.expiry.postpone(game, WarsmashConstants.SIMULATION_STEP_TIME);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		cUnit.remove(game, this);
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public float getDurationMax() {
		return this.shortenedDuration == 0 ? this.duration : this.shortenedDuration;
	}

	@Override
	public float getDurationRemaining(final CSimulation game, final CUnit unit) {
		return (float) this.expiry.getRemaining(game);
	}
}
