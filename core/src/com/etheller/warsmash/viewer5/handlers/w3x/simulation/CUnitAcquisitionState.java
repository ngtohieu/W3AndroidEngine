package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.List;

import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.ArrivalSpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.ArrivalWatch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

final class CUnitAcquisitionState {
	boolean ghostApproachOff;
	int nextIdleAutocastScanTick;
	/** The step an autocast that looks at once was turned on. */
	int autocastLookAtOnceTick;
	/** The step an enemy's blow last hurt an ally the unit may heal. */
	int allyHitTick;
	/** Before this step no blow makes the unit look for an autocast target. */
	int allyHitLooksFromTick;
	int nextIdleAcquireScanTick;
	/** Measured on 1.29: a unit that gave up an attack on a unit it cannot reach looks again only after a while. */
	int idleLookHeldUntilTick;
	/** No longer used, nor are the five after it; games saved before have them. */
	int unreachableUntilTick;
	int unreachableHandleId;
	float unreachableFromX;
	float unreachableFromY;
	float unreachableX;
	float unreachableY;
	/** The units no way was found to, the one longest listed first; null if there are none. */
	List<UnreachableUnit> unreachableUnits;
	/** The unit a walk to cast by itself on it was given up, with where both stood then. */
	int castGivenUpUntilTick;
	int castGivenUpHandleId;
	float castGivenUpFromX;
	float castGivenUpFromY;
	float castGivenUpX;
	float castGivenUpY;
	int nextRetargetScanTick;
	int firstIdleAcquireScanTick;
	int nextCreepCastTick;
	boolean creepCastFighting;
	int creepCastOpeningTick = Integer.MIN_VALUE;
	boolean creepCastOpened;
	int creepCastBeatOrigin = Integer.MIN_VALUE;
	boolean creepCastAfterWhirl;
	int creepCastThinks;
	Set<Integer> creepCastOnce;
	ArrivalWatch creepCastWatch;
	@SavedTransient
	ArrivalSpell creepCastWatchSpell;
	int nextCreepHelpTick;
	/** The creep was called to the Heal it is on; it looks for the next one right behind it. */
	boolean creepHealCalled;
	int nextCreepHealScanTick;
	StateModBuff naturalSleep;
	SimulationRenderComponentModel naturalSleepEffect;
	int lastWakeTick = Integer.MIN_VALUE / 2;
	/** The next beat of a creep that can sleep: asleep, it looks for a structure to wake up for on it. */
	int nextStructureScanTick;
	/** It was day at the last update of the creep. */
	boolean dayBefore;
	/** No longer used; games saved before have it. */
	boolean structureHeld;
	CStructureWalk.Answers structureWalks;
	/** The creep waits in {@link CStructureLooks} for the walks to the structures round it. */
	boolean structureWalksAwaited;
	/** The walks the creep waited for are known; it looks again at its next update, asleep or not. */
	boolean structureWalksCame;
	/** The creep waits in {@link CStructureLooks} for the ways round it that lead to units. */
	boolean unitWaysAwaited;
	/** The unit a creep last left its place for because it cannot fight back. */
	CUnit farUnit;
	/** Such units the creep did not get to, each until it stands somewhere else; null if there are none. */
	List<GivenUpUnit> givenUpUnits;

	/** Where both stood when no way was found; until that time it is not searched for again. */
	static final class UnreachableUnit {
		final int handleId;
		int untilTick;
		/** The version of the ground, buildings and gates included, on which no way was found. */
		@SavedDefault("0")
		int groundVersion;
		final float fromX;
		final float fromY;
		final float x;
		final float y;

		UnreachableUnit(final int untilTick, final int groundVersion, final CUnit self, final CUnit target) {
			this.groundVersion = groundVersion;
			this.handleId = target.getHandleId();
			this.untilTick = untilTick;
			this.fromX = self.getX();
			this.fromY = self.getY();
			this.x = target.getX();
			this.y = target.getY();
		}
	}

	static final class GivenUpUnit {
		final CUnit unit;
		final float x;
		final float y;

		GivenUpUnit(final CUnit unit) {
			this.unit = unit;
			this.x = unit.getX();
			this.y = unit.getY();
		}
	}
}
