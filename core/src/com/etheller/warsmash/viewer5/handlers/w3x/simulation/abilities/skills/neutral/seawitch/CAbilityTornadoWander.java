package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Tornado Wander: the tornado never stands; it walks straight legs to random points, each up to the cast range away
 * from the place where it came. One that something took out of the area around that place turns back at the next check.
 */
public class CAbilityTornadoWander extends CAbilityPassiveSpellBase {
	private boolean started;
	private float originX;
	private float originY;
	private int nextAreaCheckTick;

	public CAbilityTornadoWander(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.started = false;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		final int tick = game.getGameTurnTick();
		if (!this.started) {
			this.started = true;
			this.originX = unit.getX();
			this.originY = unit.getY();
			this.nextAreaCheckTick = tick + areaCheckSteps();
		}
		if (isDisabled() || unit.isDead() || unit.isMovementDisabled()) {
			return;
		}
		boolean outside = false;
		if (tick >= this.nextAreaCheckTick) {
			this.nextAreaCheckTick = tick + areaCheckSteps();
			// Without an area there is none to leave.
			outside = (getAreaOfEffect() > 0) && (StrictMath.hypot(unit.getX() - this.originX, unit.getY() - this.originY) > getAreaOfEffect());
		}
		if (!outside && (unit.getCurrentBehavior() != null) && !(unit.getCurrentBehavior() instanceof CBehaviorStop)) {
			return;
		}
		final float angle = game.getSeededRandom().nextFloat() * (float) Math.PI * 2.f;
		final float length = game.getSeededRandom().nextFloat() * getCastRange();
		final Rectangle map = game.getPlayableMapArea();
		final float x = Math.max(map.x,
				Math.min(map.x + map.width, this.originX + (float) (StrictMath.cos(angle) * length)));
		final float y = Math.max(map.y,
				Math.min(map.y + map.height, this.originY + (float) (StrictMath.sin(angle) * length)));
		unit.order(game, OrderIds.move, new AbilityPointTarget(x, y));
	}

	private int areaCheckSteps() {
		return Math.max(1, CTimer.wholeSteps(getDuration()));
	}
}
