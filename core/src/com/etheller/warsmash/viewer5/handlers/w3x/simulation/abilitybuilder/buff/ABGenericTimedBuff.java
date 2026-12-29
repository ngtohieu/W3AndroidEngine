package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;

public abstract class ABGenericTimedBuff extends ABBuff {
	private final float duration;
	/** How long it lasts when the unit has bad buffs for a shorter time, else 0. */
	private float shortenedDuration;
	private final CExactExpiry expiry = new CExactExpiry();
	private int lastTick;

	public ABGenericTimedBuff(int handleId, War3ID alias, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, float duration, boolean showTimedLifeBar, boolean leveled, boolean positive,
			boolean dispellable) {
		super(handleId, alias, alias, localStore, sourceAbility, sourceUnit);
		this.setTimedLifeBar(showTimedLifeBar);
		this.duration = duration;
		this.setLeveled(leveled);
		this.setPositive(positive);
		this.setDispellable(dispellable);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		ABGenericTimedBuff other = (ABGenericTimedBuff) obj;
		return isOfSameKind(other) && this.getLevel() == other.getLevel() && !this.isStacks() && !other.isStacks();
	}

	/**
	 * The id alone does not do, as abilities of their own may give buffs of one id. Nor does the id object: a loaded
	 * game and an ability whose fields a script set have others than the ability data.
	 */
	private boolean isOfSameKind(final ABGenericTimedBuff other) {
		if (this.getAlias() == other.getAlias()) {
			return true;
		}
		return (this.getAlias() != null) && this.getAlias().equals(other.getAlias()) && isFromSameAbility(other);
	}

	/** Whether a script has changed the ability between the two equal buffs, so that the newer one has other values. */
	public boolean isReplacedBy(final ABGenericTimedBuff newer) {
		return false;
	}

	@Override
	public int hashCode() {
		// Subclasses redefine equals, but every one of them requires the same class.
		return getClass().getName().hashCode();
	}

	@Override
	public void onAdd(CSimulation game, CUnit unit) {
		shorten(unit);
		this.onBuffAdd(game, unit);
		startExpiry(game);
	}

	private void shorten(final CUnit unit) {
		final float time = CUnitBonuses.buffTime(unit, isPositive(), this.duration);
		this.shortenedDuration = time == this.duration ? 0 : time;
	}

	private void startExpiry(final CSimulation game) {
		this.lastTick = game.getGameTurnTick();
		if (this.duration == 0) {
			this.expiry.never(game);
		} else {
			this.expiry.start(game, getDurationMax());
		}
	}

	protected abstract void onBuffAdd(CSimulation game, CUnit unit);

	@Override
	public void onRemove(CSimulation game, CUnit unit) {
		// A buff its own tick took off, as by killing its unit, must not run out as well at the end of that tick.
		this.expiry.never(game);
		this.onBuffRemove(game, unit);
		this.cleanUpUniqueValues();
	}

	protected abstract void onBuffRemove(CSimulation game, CUnit unit);

	protected abstract void onBuffExpire(CSimulation game, CUnit unit);

	@Override
	public float getDurationMax() {
		return this.shortenedDuration == 0 ? this.duration : this.shortenedDuration;
	}

	@Override
	public float getDurationRemaining(final CSimulation game, final CUnit unit) {
		return (float) this.expiry.getRemaining(game);
	}

	protected int getSkippedSteps(final CSimulation game) {
		return game.getGameTurnTick() - this.lastTick - 1;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit caster) {
		// Steps its unit spent paused, without ticking its buffs, do not count.
		final int tick = game.getGameTurnTick();
		final int skippedSteps = tick - this.lastTick - 1;
		this.lastTick = tick;
		if (skippedSteps > 0) {
			this.expiry.postpone(game, skippedSteps * (double) WarsmashConstants.SIMULATION_STEP_TIME);
		}
		if (isTimeHeld(caster)) {
			this.expiry.postpone(game, WarsmashConstants.SIMULATION_STEP_TIME);
			return;
		}
		if (this.expiry.isDue(game) && this.expiry.check(game, simulation -> expire(simulation, caster))) {
			expire(game, caster);
		}
	}

	/** Whether the time left stands still in this step. */
	protected boolean isTimeHeld(final CUnit unit) {
		return false;
	}

	private void expire(final CSimulation game, final CUnit caster) {
		this.onBuffExpire(game, caster);
		caster.remove(game, this);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		cUnit.remove(game, this);
	}

	public void updateExpiration(final CSimulation game, final CUnit unit) {
		shorten(unit);
		startExpiry(game);
	}
}
