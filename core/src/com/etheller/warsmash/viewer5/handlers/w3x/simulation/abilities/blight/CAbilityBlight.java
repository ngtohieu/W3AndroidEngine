package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.blight;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractCAbilityPassiveNoOrders;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CAbilityBlight extends AbstractCAbilityPassiveNoOrders {

	private static final float LONGEST_EXPANSION_INTERVAL = 8f;

	private boolean createsBlight;
	private float expansionAmount;
	private float areaOfEffect;
	private float secondsPerBlightExpansion;
	/** Read by no one any more; saved games have it. */
	private int startTick;
	private float currentRadius;
	private Growth growth;

	public CAbilityBlight(final int handleId, final War3ID code, final War3ID alias, final boolean createsBlight,
			final float expansionAmount, final float areaOfEffect, final float gameSecondsPerBlightExpansion) {
		super(handleId, code, alias);
		this.createsBlight = createsBlight;
		this.expansionAmount = expansionAmount;
		this.areaOfEffect = areaOfEffect;
		setGameSecondsPerBlightExpansion(gameSecondsPerBlightExpansion);
	}

	public void setGameSecondsPerBlightExpansion(final float gameSecondsPerBlightExpansion) {
		this.secondsPerBlightExpansion = Math.min(gameSecondsPerBlightExpansion, LONGEST_EXPANSION_INTERVAL);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.startTick = game.getGameTurnTick();
		this.currentRadius = 0;
		if (!isDisabled()) {
			startGrowth(game, unit, 0);
		}
	}

	/** The growth runs on its timer; this starts it again for a unit that lives again and in a game saved without one. */
	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (!isDisabled() && (this.growth == null) && (this.expansionAmount > 0)
				&& (this.currentRadius < this.areaOfEffect)) {
			startGrowth(game, unit, (int) (this.currentRadius / this.expansionAmount));
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		stopGrowth(game);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		stopGrowth(game);
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		stopGrowth(game);
	}

	private void stopGrowth(final CSimulation game) {
		if (this.growth != null) {
			this.growth.kill(game);
			this.growth = null;
		}
	}

	/**
	 * Measured on the original game (Necropolis): the blight starts at once on the corner nearest to the building, then
	 * grows by the expansion amount every expansion interval, counted in exact game time, up to the ability's area.
	 */
	private void startGrowth(final CSimulation game, final CUnit unit, final int expansions) {
		this.growth = new Growth(this, unit, expansions);
		this.growth.setTimeoutTime(this.secondsPerBlightExpansion);
		if (grow(game, unit, this.growth)) {
			this.growth = null;
		}
		else {
			this.growth.startRepeatingTimerWithDelay(game, this.secondsPerBlightExpansion);
		}
	}

	/** Makes the next expansion; true when it was the last one. */
	private boolean grow(final CSimulation game, final CUnit unit, final Growth growth) {
		growth.expansions++;
		final int expansions = this.secondsPerBlightExpansion > 0 ? growth.expansions : Integer.MAX_VALUE;
		final float radius = Math.min(this.areaOfEffect, expansions * this.expansionAmount);
		if ((radius > this.currentRadius) || (growth.expansions == 1)) {
			this.currentRadius = radius;
			game.setBlight(unit.getX(), unit.getY(), radius, this.createsBlight);
		}
		return (radius >= this.areaOfEffect) || (this.expansionAmount <= 0);
	}

	public boolean isCreatesBlight() {
		return this.createsBlight;
	}

	public float getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCreatesBlight(final boolean createsBlight) {
		this.createsBlight = createsBlight;
	}

	public void setExpansionAmount(final float expansionAmount) {
		this.expansionAmount = expansionAmount;
	}

	public void setAreaOfEffect(final float areaOfEffect) {
		this.areaOfEffect = areaOfEffect;
	}

	private static final class Growth extends CTimer {
		private final CAbilityBlight blight;
		private final CUnit unit;
		private int expansions;

		private Growth(final CAbilityBlight blight, final CUnit unit, final int expansions) {
			this.blight = blight;
			this.unit = unit;
			this.expansions = expansions;
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation game) {
			if (this.blight.grow(game, this.unit, this)) {
				this.blight.stopGrowth(game);
			}
		}
	}
}
