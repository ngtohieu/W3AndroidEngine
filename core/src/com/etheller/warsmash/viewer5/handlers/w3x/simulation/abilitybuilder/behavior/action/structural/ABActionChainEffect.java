package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs.ABUnitComparator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class ABActionChainEffect implements ABAction {

	private static final float DEFAULT_LIGHTNING_SECONDS = 2f;
	private static final Rectangle recycleRect = new Rectangle();
	private List<ABAction> actions;
	/** Run once, when no further target will be hit. */
	private List<ABAction> onEnd;
	private ABCondition condition;
	private ABIntegerCallback sort;

	private ABUnitCallback target;

	private ABBooleanCallback lightningFromCaster;
	private ABIDCallback lightningId;
	private ABIntegerCallback lightningIndex;
	/** Seconds each lightning stays, counted from its own start; 2 when not given. */
	private ABFloatCallback lightningDuration;

	private ABFloatCallback range;
	private ABIntegerCallback bounces;
	private ABFloatCallback bounceDelay;
	/**
	 * The first target is hit this long after the cast (a step less than the measured time, the timer starts in the
	 * step of the effect itself); a target removed from the game by then ends the chain.
	 */
	private ABFloatCallback firstHitDelay;

	private ABBooleanCallback allowMultipleBouncesPerUnit;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CUnit originUnitTarget = this.target.callback(game, caster, localStore, castId);
		if (originUnitTarget == null) {
			// cast at something that is no unit: there is nothing to start from
			return;
		}
		boolean multiBounce = game.getGameplayConstants().isAllowMultiBounce();
		if (allowMultipleBouncesPerUnit != null) {
			multiBounce = allowMultipleBouncesPerUnit.callback(game, caster, localStore, castId);
		}
		Set<CUnit> hitUnits = null;
		if (!multiBounce) {
			hitUnits = new HashSet<>();
			hitUnits.add(originUnitTarget);
		}

		if (lightningFromCaster == null || lightningFromCaster.callback(game, caster, localStore, castId)) {
			if (lightningId != null) {
				int lidx = 0;
				if (lightningIndex != null) {
					lidx = lightningIndex.callback(game, caster, localStore, castId);
				}
				game.createAbilityLightning(caster, lightningId.callback(game, caster, localStore, castId), lidx,
						originUnitTarget, lightningSeconds(game, caster, localStore, castId));
			}
		}

		float firstDelay = 0;
		if (firstHitDelay != null) {
			final Float delay = firstHitDelay.callback(game, caster, localStore, castId);
			if (delay != null) {
				firstDelay = delay;
			}
		}
		if (firstDelay > 0) {
			final Set<CUnit> chainHitUnits = hitUnits;
			final boolean chainMultiBounce = multiBounce;
			final CTimer runner = new CTimer() {
				@Override
				protected boolean isExactTiming() {
					return true;
				}

				@Override
				public void onFire(final CSimulation simulation) {
					if (!originUnitTarget.isRemovedFromGame()) {
						hitFirstTarget(game, caster, localStore, castId, originUnitTarget, chainMultiBounce,
								chainHitUnits);
					}
					else {
						endChain(game, caster, localStore, castId);
					}
				}
			};
			runner.setTimeoutTime(firstDelay);
			runner.start(game);
		}
		else {
			hitFirstTarget(game, caster, localStore, castId, originUnitTarget, multiBounce, hitUnits);
		}
	}

	private Float lightningSeconds(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		return this.lightningDuration == null ? Float.valueOf(DEFAULT_LIGHTNING_SECONDS)
				: this.lightningDuration.callback(game, caster, localStore, castId);
	}

	private void hitFirstTarget(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, final CUnit originUnitTarget, final boolean multiBounce, final Set<CUnit> hitUnits) {
		localStore.put(ABLocalStoreKeys.CHAINUNIT + castId, originUnitTarget);
		for (ABAction iterationAction : actions) {
			iterationAction.runAction(game, caster, localStore, castId);
		}
		localStore.remove(ABLocalStoreKeys.CHAINUNIT + castId);

		startPerformJump(game, caster, localStore, castId, originUnitTarget, multiBounce, hitUnits,
				bounces.callback(game, caster, localStore, castId));
	}

	private void endChain(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		if (this.onEnd != null) {
			for (final ABAction action : this.onEnd) {
				action.runAction(game, caster, localStore, castId);
			}
		}
	}

	private void startPerformJump(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, final CUnit originUnitTarget, final boolean multiBounce, final Set<CUnit> hitUnits,
			final int remainingJumps) {
		if (remainingJumps <= 0) {
			endChain(game, caster, localStore, castId);
			return;
		}
		// The next target is chosen, and its lightning drawn, at the hit before; its own hit comes after the delay.
		final CUnit jumpUnit = chooseJumpTarget(game, caster, localStore, castId, originUnitTarget, multiBounce,
				hitUnits);
		if (jumpUnit == null) {
			endChain(game, caster, localStore, castId);
			return;
		}
		float delay = 0;
		if (bounceDelay != null) {
			delay = bounceDelay.callback(game, caster, localStore, castId);
		}
		if (delay > 0) {
			final CTimer runner = new Jump(this, game, caster, localStore, castId, originUnitTarget, multiBounce,
					hitUnits, remainingJumps, jumpUnit);
			runner.setTimeoutTime(delay);
			runner.start(game);
		} else {
			performJump(game, caster, localStore, castId, jumpUnit, multiBounce, hitUnits, remainingJumps - 1);
		}
	}

	/** A class of its own, as saves keep it: one of an earlier version has no unit chosen for the jump. */
	private static final class Jump extends CTimer {
		@SavedFormerly("this$0")
		private final ABActionChainEffect action;
		@SavedFormerly("val$game")
		private final CSimulation game;
		@SavedFormerly("val$caster")
		private final CUnit caster;
		@SavedFormerly("val$localStore")
		private final Map<String, Object> localStore;
		@SavedFormerly("val$castId")
		private final int castId;
		@SavedFormerly("val$originUnitTarget")
		private final CUnit originUnitTarget;
		@SavedFormerly("val$multiBounce")
		private final boolean multiBounce;
		@SavedFormerly("val$hitUnits")
		private final Set<CUnit> hitUnits;
		@SavedFormerly("val$remainingJumps")
		private final int remainingJumps;
		@SavedFormerly("val$jumpUnit")
		private final CUnit jumpUnit;

		private Jump(final ABActionChainEffect action, final CSimulation game, final CUnit caster,
				final Map<String, Object> localStore, final int castId, final CUnit originUnitTarget,
				final boolean multiBounce, final Set<CUnit> hitUnits, final int remainingJumps, final CUnit jumpUnit) {
			this.action = action;
			this.game = game;
			this.caster = caster;
			this.localStore = localStore;
			this.castId = castId;
			this.originUnitTarget = originUnitTarget;
			this.multiBounce = multiBounce;
			this.hitUnits = hitUnits;
			this.remainingJumps = remainingJumps;
			this.jumpUnit = jumpUnit;
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			CUnit nextUnit = this.jumpUnit;
			if (nextUnit == null) {
				// A jump on its way in a game saved when its target was chosen at the end of the delay.
				nextUnit = this.action.chooseJumpTarget(this.game, this.caster, this.localStore, this.castId,
						this.originUnitTarget, this.multiBounce, this.hitUnits);
			}
			if ((nextUnit != null) && !nextUnit.isRemovedFromGame()) {
				this.action.performJump(this.game, this.caster, this.localStore, this.castId, nextUnit,
						this.multiBounce, this.hitUnits, this.remainingJumps - 1);
			}
			else {
				this.action.endChain(this.game, this.caster, this.localStore, this.castId);
			}
		}
	}

	/** The next target, its lightning drawn; null when there is none. */
	private CUnit chooseJumpTarget(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, final CUnit originUnitTarget, final boolean multiBounce, final Set<CUnit> hitUnits) {
		final Float rangeVal = this.range.callback(game, caster, localStore, castId);

		List<CUnit> foundUnits = new ArrayList<>();
		recycleRect.set(originUnitTarget.getX() - rangeVal, originUnitTarget.getY() - rangeVal, rangeVal * 2,
				rangeVal * 2);
		game.getWorldCollision().enumUnitsInRect(recycleRect, new CUnitEnumFunction() {
			@Override
			public boolean call(final CUnit enumUnit) {
				if (originUnitTarget != enumUnit && originUnitTarget.canReach(enumUnit, rangeVal)
						&& (multiBounce || !hitUnits.contains(enumUnit))) {
					localStore.put(ABLocalStoreKeys.MATCHINGUNIT + castId, enumUnit);
					if (condition == null || condition.callback(game, caster, localStore, castId)) {
						foundUnits.add(enumUnit);
					}
				}
				return false;
			}
		});
		localStore.remove(ABLocalStoreKeys.MATCHINGUNIT + castId);

		final CUnit jumpUnit = first(game, caster, localStore, castId, originUnitTarget, foundUnits);
		if (jumpUnit != null) {
			if (lightningId != null) {
				int lidx = 0;
				if (lightningIndex != null) {
					lidx = lightningIndex.callback(game, caster, localStore, castId);
				}
				game.createAbilityLightning(originUnitTarget, lightningId.callback(game, caster, localStore, castId),
						lidx, jumpUnit, lightningSeconds(game, caster, localStore, castId));
			}

			if (!multiBounce) {
				hitUnits.add(jumpUnit);
			}
		}
		return jumpUnit;
	}

	/** The unit the sort puts first; of equals, or without a sort, the one nearest to the last target. */
	private CUnit first(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, final CUnit originUnitTarget, final List<CUnit> foundUnits) {
		final ABUnitComparator comparator = sort == null ? null
				: new ABUnitComparator(game, caster, localStore, castId, sort);
		CUnit best = null;
		double bestDistance = 0;
		for (final CUnit unit : foundUnits) {
			final double distance = originUnitTarget.distance(unit);
			final int order = (best == null) || (comparator == null) ? 0 : comparator.compare(unit, best);
			if ((best == null) || (order < 0) || ((order == 0) && (distance < bestDistance))) {
				best = unit;
				bestDistance = distance;
			}
		}
		return best;
	}

	private void performJump(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, final CUnit jumpUnit, final boolean multiBounce, final Set<CUnit> hitUnits,
			final int remainingJumps) {
		localStore.put(ABLocalStoreKeys.CHAINUNIT + castId, jumpUnit);
		for (ABAction iterationAction : actions) {
			iterationAction.runAction(game, caster, localStore, castId);
		}
		localStore.remove(ABLocalStoreKeys.CHAINUNIT + castId);

		startPerformJump(game, caster, localStore, castId, jumpUnit, multiBounce, hitUnits, remainingJumps);
	}

}
