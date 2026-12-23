package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * The life of a Lava Spawn: it dies when its time is up and splits in two after enough hits.
 */
public class CBuffLavaSpawn extends CBuffTimedLife implements CUnitAttackPostDamageListener {
	private static final float SPLIT_EXTRA_LIFE = 4.5f;
	private static final float CHILD_EXTRA_LIFE = 1.5f;
	private static final float SPLIT_CHECK_PERIOD = 0.5f;

	private final CUnit summoner;
	private final float splitDelay;
	private final int splitAttackCount;
	private final float maxLifeFactor;
	private final float lifeSplitBonus;
	private final int generationCount;
	private int generation;
	private int hits;
	private int splitTick = -1;
	private int checksStartTick;

	public CBuffLavaSpawn(final int handleId, final War3ID alias, final CUnit summoner, final float duration,
			final float splitDelay, final int splitAttackCount, final float maxLifeFactor, final float lifeSplitBonus,
			final int generationCount, final int generation) {
		super(handleId, alias, duration, false);
		this.summoner = summoner;
		this.splitDelay = splitDelay;
		this.splitAttackCount = splitAttackCount;
		this.maxLifeFactor = maxLifeFactor;
		this.lifeSplitBonus = lifeSplitBonus;
		this.generationCount = generationCount;
		this.generation = generation;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		this.checksStartTick = game.getGameTurnTick();
		unit.addPostDamageListener(this);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removePostDamageListener(this);
		super.onBuffRemove(game, unit);
	}

	@Override
	public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack cUnitAttack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
		if ((damage <= 0) || (this.splitTick >= 0)) {
			return;
		}
		this.hits++;
		if ((this.hits >= this.splitAttackCount) && (this.generation < this.generationCount)) {
			this.splitTick = simulation.getGameTurnTick() + CTimer.wholeSteps(this.splitDelay);
		}
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack cUnitAttack) {
		return 0;
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		if (this.splitTick >= 0) {
			this.splitTick++;
		}
		this.checksStartTick++;
		super.onTickHeldByPause(game, unit);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		super.onTick(game, unit);
		if ((this.splitTick >= 0) && (game.getGameTurnTick() >= this.splitTick) && isSplitCheck(game)
				&& !unit.isDead()) {
			this.splitTick = -1;
			this.hits = 0;
			split(game, unit);
		}
	}

	// Not measured: the spawn is taken to look for its split twice a second, which puts the split up to half a second
	// after its delay is over.
	private boolean isSplitCheck(final CSimulation game) {
		return ((game.getGameTurnTick() - this.checksStartTick) % CTimer.wholeSteps(SPLIT_CHECK_PERIOD)) == 0;
	}

	// Measured on 1.29: a split lengthens the splitting spawn's life by the bonus and a bit more, and the new one lives
	// a little longer than it.
	private void split(final CSimulation game, final CUnit unit) {
		extendDuration(game, this.lifeSplitBonus + SPLIT_EXTRA_LIFE);
		this.generation++;
		final CUnit copy = game.createUnitSimple(unit.getTypeId(), unit.getPlayerIndex(), unit.getX(), unit.getY(),
				unit.getFacing());
		if (copy == null) {
			return;
		}
		copy.addClassification(CUnitClassification.SUMMONED);
		game.unitSummoned(this.summoner, copy);
		copy.add(game, new CBuffLavaSpawn(game.getHandleIdAllocator().createId(), getAlias(), this.summoner,
				getDurationRemaining(game, unit) + CHILD_EXTRA_LIFE, this.splitDelay, this.splitAttackCount, this.maxLifeFactor,
				this.lifeSplitBonus, this.generationCount, this.generation));
	}
}
