package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.attacksettings.ABAttackSettingsCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs.ABNearestUnitComparator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs.ABUnitComparator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class ABActionCreateUnitTargetedBouncingProjectile implements ABAction {

	private static final Rectangle recycleRect = new Rectangle();

	private ABUnitCallback source;
	private ABLocationCallback sourceLoc;
	private ABUnitCallback target;

	private ABIDCallback id;
	private ABFloatCallback speed;
	private ABBooleanCallback homing;
	private ABAttackSettingsCallback settings;

	private List<ABAction> onLaunch;
	private List<ABAction> onHit;

	private ABCondition condition;
	private ABIntegerCallback sort;

	private ABFloatCallback range;
	private ABIntegerCallback bounces;
	private ABFloatCallback bounceDelay;

	private ABBooleanCallback allowMultipleBouncesPerUnit;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CUnit theSource = (this.source == null) ? caster
				: this.source.callback(game, caster, localStore, castId);
		AbilityTarget sourceLocation = theSource;

		if (this.sourceLoc != null) {
			sourceLocation = this.sourceLoc.callback(game, caster, localStore, castId);
		}

		final CUnit theTarget = this.target.callback(game, caster, localStore, castId);

		final boolean multiBounce;
		if (allowMultipleBouncesPerUnit != null) {
			multiBounce = allowMultipleBouncesPerUnit.callback(game, caster, localStore, castId);
		} else {
			multiBounce = game.getGameplayConstants().isAllowMultiBounce();
		}
		final Set<CUnit> hitUnits;
		if (!multiBounce) {
			hitUnits = new HashSet<>();
			hitUnits.add(theTarget);
		} else {
			hitUnits = null;
		}

		final CAbilityProjectileListener listener = new FirstMissile(this, caster, theSource, localStore, castId,
				theTarget, multiBounce, hitUnits);

		CProjectile proj = null;
		if (id != null) {
			Float theSpeed = null;
			Boolean isHoming = null;
			if (this.speed != null) {
				theSpeed = this.speed.callback(game, caster, localStore, castId);
			}
			if (this.homing != null) {
				isHoming = this.homing.callback(game, caster, localStore, castId);
			}
			proj = game.createProjectile(theSource, this.id.callback(game, caster, localStore, castId),
					sourceLocation.getX(), sourceLocation.getY(),
					(float) AbilityTarget.angleBetween(sourceLocation, theTarget), theSpeed, isHoming, theTarget,
					listener);
		} else if (settings != null) {
			proj = game.createProjectile(theSource, this.settings.callback(game, caster, localStore, castId),
					sourceLocation.getX(), sourceLocation.getY(),
					(float) AbilityTarget.angleBetween(sourceLocation, theTarget), theTarget, listener);
		}

		localStore.put(ABLocalStoreKeys.LASTCREATEDPROJECTILE, proj);
	}

	private void startPerformJump(final CSimulation game, final CUnit caster, final CUnit theSource,
			final Map<String, Object> localStore, final int castId, final CUnit originUnitTarget, final boolean multiBounce, final Set<CUnit> hitUnits,
			final int remainingJumps) {
		if (remainingJumps <= 0) {
			return;
		}
		float delay = 0;
		if (bounceDelay != null) {
			delay = bounceDelay.callback(game, caster, localStore, castId);
		}
		if (delay > 0) {
			final CTimer runner = new Jump(this, game, caster, theSource, localStore, castId, originUnitTarget,
					multiBounce, hitUnits, remainingJumps);
			runner.setTimeoutTime(delay);
			runner.start(game);
		} else {
			performJump(game, caster, theSource, localStore, castId, originUnitTarget, multiBounce, hitUnits,
					remainingJumps);
		}
	}

	private void performJump(final CSimulation game, final CUnit caster, final CUnit theSource,
			final Map<String, Object> localStore, final int castId, final CUnit originUnitTarget, final boolean multiBounce, final Set<CUnit> hitUnits,
			final int remainingJumps) {
		if (originUnitTarget == null) {
			return;
		}

		final Float rangeVal = this.range.callback(game, caster, localStore, castId);

		List<CUnit> foundUnits = new ArrayList<>();
		recycleRect.set(originUnitTarget.getX() - rangeVal, originUnitTarget.getY() - rangeVal, rangeVal * 2,
				rangeVal * 2);
		game.getWorldCollision().enumUnitsInRect(recycleRect, new CUnitEnumFunction() {
			@Override
			public boolean call(final CUnit enumUnit) {
				if ((originUnitTarget != enumUnit) && originUnitTarget.canReach(enumUnit, rangeVal)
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

		final CUnit jumpUnit;
		if (foundUnits.size() > 0) {
			if (sort != null) {
				ABUnitComparator comp = new ABUnitComparator(game, caster, localStore, castId, sort);
				comp.sort(foundUnits);
			} else {
				foundUnits.sort(new ABNearestUnitComparator(originUnitTarget));
			}

			jumpUnit = foundUnits.get(0);
		} else {
			jumpUnit = null;
		}

		if (jumpUnit != null) {

			if (!multiBounce) {
				hitUnits.add(jumpUnit);
			}

			final CAbilityProjectileListener listener = new NextMissile(this, caster, theSource, localStore, castId,
					jumpUnit, multiBounce, hitUnits, remainingJumps);

			CProjectile proj = null;
			if (id != null) {
				Float theSpeed = null;
				Boolean isHoming = null;
				if (this.speed != null) {
					theSpeed = this.speed.callback(game, caster, localStore, castId);
				}
				if (this.homing != null) {
					isHoming = this.homing.callback(game, caster, localStore, castId);
				}
				proj = game.createProjectile(theSource, this.id.callback(game, caster, localStore, castId),
						originUnitTarget.getX(), originUnitTarget.getY(),
						(float) AbilityTarget.angleBetween(originUnitTarget, jumpUnit), theSpeed, isHoming, jumpUnit,
						listener);
			} else if (settings != null) {
				proj = game.createProjectile(theSource, this.settings.callback(game, caster, localStore, castId),
						originUnitTarget.getX(), originUnitTarget.getY(),
						(float) AbilityTarget.angleBetween(originUnitTarget, jumpUnit), jumpUnit, listener);
			}

			localStore.put(ABLocalStoreKeys.LASTCREATEDPROJECTILE, proj);
		}

	}

	private void launched(final CSimulation game, final CProjectile projectile, final CUnit caster,
			final Map<String, Object> localStore, final int castId) {
		if (this.onLaunch != null) {
			localStore.put(ABLocalStoreKeys.THISPROJECTILE + castId, projectile);
			for (final ABAction action : this.onLaunch) {
				action.runAction(game, caster, localStore, castId);
			}
			localStore.remove(ABLocalStoreKeys.THISPROJECTILE + castId);
		}
	}

	private void hit(final CSimulation game, final CProjectile projectile, final AbilityTarget target,
			final CUnit caster, final Map<String, Object> localStore, final int castId) {
		if (this.onHit != null) {
			final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
			final CDestructable targetDest = target.visit(AbilityTargetVisitor.DESTRUCTABLE);
			localStore.put(ABLocalStoreKeys.THISPROJECTILE + castId, projectile);
			localStore.put(ABLocalStoreKeys.PROJECTILEHITUNIT + castId, targetUnit);
			localStore.put(ABLocalStoreKeys.PROJECTILEHITDEST + castId, targetDest);
			localStore.put(ABLocalStoreKeys.PROJECTILECURRENTLOC + castId,
					new AbilityPointTarget(projectile.getX(), projectile.getY()));
			for (final ABAction action : this.onHit) {
				action.runAction(game, caster, localStore, castId);
			}
			localStore.remove(ABLocalStoreKeys.PROJECTILEHITUNIT + castId);
			localStore.remove(ABLocalStoreKeys.PROJECTILEHITDEST + castId);
			localStore.remove(ABLocalStoreKeys.THISPROJECTILE + castId);
			localStore.remove(ABLocalStoreKeys.PROJECTILECURRENTLOC + castId);
		}
	}

	/** A class of its own, as saves keep it: that of an earlier version still loads. */
	private static final class FirstMissile implements CAbilityProjectileListener, SavedAddedFields {
		@SavedFormerly("this$0")
		private final ABActionCreateUnitTargetedBouncingProjectile action;
		@SavedFormerly("val$caster")
		private final CUnit caster;
		@SavedFormerly("val$theSource")
		private CUnit theSource;
		@SavedFormerly("val$localStore")
		private final Map<String, Object> localStore;
		@SavedFormerly("val$castId")
		private final int castId;
		@SavedFormerly("val$theTarget")
		private final CUnit theTarget;
		@SavedFormerly("val$multiBounce")
		private final boolean multiBounce;
		@SavedFormerly("val$hitUnits")
		private final Set<CUnit> hitUnits;

		private FirstMissile(final ABActionCreateUnitTargetedBouncingProjectile action, final CUnit caster,
				final CUnit theSource, final Map<String, Object> localStore, final int castId, final CUnit theTarget,
				final boolean multiBounce, final Set<CUnit> hitUnits) {
			this.action = action;
			this.caster = caster;
			this.theSource = theSource;
			this.localStore = localStore;
			this.castId = castId;
			this.theTarget = theTarget;
			this.multiBounce = multiBounce;
			this.hitUnits = hitUnits;
		}

		@Override
		public void onLaunch(final CSimulation game, final CProjectile projectile, final AbilityTarget target) {
			this.action.launched(game, projectile, this.caster, this.localStore, this.castId);
		}

		@Override
		public void onHit(final CSimulation game, final CProjectile projectile, final AbilityTarget target) {
			this.action.hit(game, projectile, target, this.caster, this.localStore, this.castId);
			this.action.startPerformJump(game, this.caster, this.theSource, this.localStore, this.castId, this.theTarget,
					this.multiBounce, this.hitUnits, this.action.bounces.callback(game, this.caster, this.localStore, this.castId));
		}

		@Override
		public void initAddedFields(final Set<String> fieldNames) {
			if (fieldNames.contains("theSource")) {
				// the earlier version sent every jump from the caster
				this.theSource = this.caster;
			}
		}
	}

	/** As {@link FirstMissile}: the wait before a missile goes on. */
	private static final class Jump extends CTimer implements SavedAddedFields {
		@SavedFormerly("this$0")
		private final ABActionCreateUnitTargetedBouncingProjectile action;
		@SavedFormerly("val$game")
		private final CSimulation game;
		@SavedFormerly("val$caster")
		private final CUnit caster;
		@SavedFormerly("val$theSource")
		private CUnit theSource;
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

		private Jump(final ABActionCreateUnitTargetedBouncingProjectile action, final CSimulation game,
				final CUnit caster, final CUnit theSource, final Map<String, Object> localStore, final int castId,
				final CUnit originUnitTarget, final boolean multiBounce, final Set<CUnit> hitUnits,
				final int remainingJumps) {
			this.action = action;
			this.game = game;
			this.caster = caster;
			this.theSource = theSource;
			this.localStore = localStore;
			this.castId = castId;
			this.originUnitTarget = originUnitTarget;
			this.multiBounce = multiBounce;
			this.hitUnits = hitUnits;
			this.remainingJumps = remainingJumps;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			this.action.performJump(this.game, this.caster, this.theSource, this.localStore, this.castId,
					this.originUnitTarget, this.multiBounce, this.hitUnits, this.remainingJumps);
		}

		@Override
		public void initAddedFields(final Set<String> fieldNames) {
			if (fieldNames.contains("theSource")) {
				// the earlier version sent every jump from the caster
				this.theSource = this.caster;
			}
		}
	}

	/** As {@link FirstMissile}: a missile on its way from one target to the next. */
	private static final class NextMissile implements CAbilityProjectileListener, SavedAddedFields {
		@SavedFormerly("this$0")
		private final ABActionCreateUnitTargetedBouncingProjectile action;
		@SavedFormerly("val$caster")
		private final CUnit caster;
		@SavedFormerly("val$theSource")
		private CUnit theSource;
		@SavedFormerly("val$localStore")
		private final Map<String, Object> localStore;
		@SavedFormerly("val$castId")
		private final int castId;
		@SavedFormerly("val$jumpUnit")
		private final CUnit jumpUnit;
		@SavedFormerly("val$multiBounce")
		private final boolean multiBounce;
		@SavedFormerly("val$hitUnits")
		private final Set<CUnit> hitUnits;
		@SavedFormerly("val$remainingJumps")
		private int remainingJumps;

		private NextMissile(final ABActionCreateUnitTargetedBouncingProjectile action, final CUnit caster,
				final CUnit theSource, final Map<String, Object> localStore, final int castId, final CUnit jumpUnit,
				final boolean multiBounce, final Set<CUnit> hitUnits, final int remainingJumps) {
			this.action = action;
			this.caster = caster;
			this.theSource = theSource;
			this.localStore = localStore;
			this.castId = castId;
			this.jumpUnit = jumpUnit;
			this.multiBounce = multiBounce;
			this.hitUnits = hitUnits;
			this.remainingJumps = remainingJumps;
		}

		@Override
		public void onLaunch(final CSimulation game, final CProjectile projectile, final AbilityTarget target) {
			this.action.launched(game, projectile, this.caster, this.localStore, this.castId);
		}

		@Override
		public void onHit(final CSimulation game, final CProjectile projectile, final AbilityTarget target) {
			this.action.hit(game, projectile, target, this.caster, this.localStore, this.castId);
			// -1: from an earlier version, which counted from the start at every hit
			final int jumps = this.remainingJumps == -1
					? this.action.bounces.callback(game, this.caster, this.localStore, this.castId)
					: this.remainingJumps - 1;
			this.action.startPerformJump(game, this.caster, this.theSource, this.localStore, this.castId, this.jumpUnit,
					this.multiBounce, this.hitUnits, jumps);
		}

		@Override
		public void initAddedFields(final Set<String> fieldNames) {
			if (fieldNames.contains("theSource")) {
				// the earlier version sent every jump from the caster
				this.theSource = this.caster;
			}
			if (fieldNames.contains("remainingJumps")) {
				this.remainingJumps = -1;
			}
		}
	}

}
