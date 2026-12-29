package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Ensnare and Web: the unit cannot move; a flying unit is pulled down to the air unit height and is attacked as
 * though it were a land unit.
 */
public class CBuffEnsnare extends CBuffTimed {
	private final StateModBuff snareBuff;
	private boolean flying;
	private final float airUnitHeight;
	private final float airUnitLowerDuration;
	private float lowerStepPerTick;
	private boolean addedGroundType;
	private boolean removedFlyingType;
	private float scriptFlyHeight;
	/** Null for a net that only holds the unit. */
	private final CStatChanges additions;

	public CBuffEnsnare(final int handleId, final War3ID alias, final float duration, final boolean flying,
			final float airUnitHeight) {
		this(handleId, alias, duration, flying, airUnitHeight, 0);
	}

	public CBuffEnsnare(final int handleId, final War3ID alias, final float duration, final boolean flying,
			final float airUnitHeight, final float airUnitLowerDuration) {
		this(handleId, alias, duration, flying, airUnitHeight, airUnitLowerDuration, null);
	}

	public CBuffEnsnare(final int handleId, final War3ID alias, final float duration, final boolean flying,
			final float airUnitHeight, final float airUnitLowerDuration, final CStatChanges additions) {
		super(handleId, alias, alias, duration);
		this.snareBuff = new StateModBuff(StateModBuffType.SNARED, 1);
		this.flying = flying;
		this.airUnitHeight = airUnitHeight;
		this.airUnitLowerDuration = airUnitLowerDuration;
		this.additions = additions;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		if (this.additions != null) {
			this.additions.give(game, unit);
		}
		// the snare drops the height to 0 as it is added: the unit comes down from where it flew
		final float flyHeightBefore = unit.getFlyHeight();
		unit.addStateModBuff(this.snareBuff);
		unit.computeUnitState(game, StateModBuffType.SNARED);
		// A spell can move the buff to a unit of the other kind.
		this.flying = unit.isUnitType(CUnitTypeJass.FLYING);
		if (this.flying) {
			final float startHeight = flyHeightBefore;
			this.scriptFlyHeight = startHeight;
			final float targetHeight = Math.min(this.airUnitHeight, startHeight);
			final int lowerTicks = CTimer.wholeSteps(this.airUnitLowerDuration);
			if (lowerTicks > 0) {
				// snaring drops the unit to 0 height; it comes down from where it flew instead
				unit.setFlyHeight(startHeight);
				this.lowerStepPerTick = (startHeight - targetHeight) / lowerTicks;
			}
			else {
				unit.setFlyHeight(targetHeight);
			}
			this.addedGroundType = !unit.isUnitType(CUnitTypeJass.GROUND)
					&& unit.addUnitType(game, CUnitTypeJass.GROUND);
			this.removedFlyingType = unit.removeUnitType(game, CUnitTypeJass.FLYING);
		}
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		if (this.additions != null) {
			this.additions.take(game, unit);
		}
		unit.removeStateModBuff(this.snareBuff);
		unit.computeUnitState(game, StateModBuffType.SNARED);
		if (this.addedGroundType) {
			unit.removeUnitType(game, CUnitTypeJass.GROUND);
			this.addedGroundType = false;
		}
		if (this.removedFlyingType) {
			unit.addUnitType(game, CUnitTypeJass.FLYING);
			this.removedFlyingType = false;
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.lowerStepPerTick > 0) {
			final float targetHeight = Math.min(this.airUnitHeight, this.scriptFlyHeight);
			final float height = unit.getFlyHeight() - this.lowerStepPerTick;
			if (height <= targetHeight) {
				unit.setFlyHeight(targetHeight);
				this.lowerStepPerTick = 0;
			}
			else {
				unit.setFlyHeight(height);
			}
		}
		super.onTick(game, unit);
	}

	/**
	 * Measured (1.29): scripts still see a snared flyer at its own fly height and as a flying,
	 * not a ground, unit, although it is drawn pulled down and land units may attack it.
	 */
	public static CBuffEnsnare getFlyingSnare(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuffEnsnare) && ((CBuffEnsnare) ability).flying) {
				return (CBuffEnsnare) ability;
			}
		}
		return null;
	}

	public float getScriptFlyHeight() {
		return this.scriptFlyHeight;
	}

	public static boolean isScriptUnitType(final CUnit unit, final CUnitTypeJass type) {
		if (((type == CUnitTypeJass.FLYING) || (type == CUnitTypeJass.GROUND)) && (getFlyingSnare(unit) != null)) {
			return type == CUnitTypeJass.FLYING;
		}
		if ((type == CUnitTypeJass.FLYING) && !unit.getUnitType().getTargetedAs().contains(CTargetType.AIR)
				&& (unit.getUnitType().getMovementType() == MovementType.FLY)) {
			// Measured on 1.29: a Goblin Zeppelin is a flying unit for a script, alive or dead.
			return true;
		}
		return unit.isUnitType(type);
	}

	@Override
	public boolean isDispellable() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return true;
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

	@Override
	public boolean isPositive() {
		return false;
	}
}
