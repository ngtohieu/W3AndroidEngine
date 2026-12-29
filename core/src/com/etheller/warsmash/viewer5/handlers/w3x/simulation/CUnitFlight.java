package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * How far a unit runs from what hurt it, and when a unit of a computer player whose script lets its units or heroes flee
 * steps back from a fight. Measured on 1.29: such a unit fights on at most lives and takes a short run after some hits.
 */
final class CUnitFlight {
	/** A computer player's unit runs this much farther than its attacker reaches. */
	private static final float BEYOND_REACH = 100f;
	private static final float MIN_SPEED = 100f;
	private static final float LOW_LIFE = 150f;
	private static final float LONG_RANGE = 200f;
	/** The unit steps back at the first few points above every hundred from here on. */
	private static final int FIRST_STEP_LIFE = 100;
	private static final int LAST_CLOSE_STEP_LIFE = 200;
	private static final int LAST_STEP_LIFE = 600;
	private static final float STEP_WIDTH = 10f;
	// A hero this low steps back after every hit, as a unit below LOW_LIFE does, and stays in its group.
	private static final float HERO_LOW_LIFE = 200f;
	private static final float HERO_LOW_LIFE_SHARE = 1f / 3;

	private CUnitFlight() {
	}

	static boolean isComputerControlled(final CSimulation game, final CUnit unit) {
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		return !game.isNeutralAggressive(unit.getPlayerIndex()) && (player.getController() == CMapControl.COMPUTER);
	}

	/** How far a unit runs that is no critter and that nothing else tells how far. */
	static float commonDistance(final CUnit unit) {
		return unit.getHeroData() != null ? CUnitAggro.HERO_FLEE_DISTANCE : CUnitAggro.FLEE_DISTANCE;
	}

	/** How far a computer player's unit runs from the source of its hurt, counted from where it stands. */
	static float computerDistance(final CSimulation game, final CUnit unit, final CUnit source) {
		if (isSamePlace(unit, source)) {
			return commonDistance(unit);
		}
		final CUnitAttack attack = attackAgainst(game, source, unit);
		return attack == null ? commonDistance(unit) : (attack.getRange() + BEYOND_REACH);
	}

	/** The angle to run at, in radians: straight away from the source, or ahead when both stand on one spot. */
	static double angleAwayFrom(final CUnit unit, final CUnit source) {
		return isSamePlace(unit, source) ? StrictMath.toRadians(unit.getFacing()) : source.angleTo(unit);
	}

	private static boolean isSamePlace(final CUnit unit, final CUnit source) {
		return (unit.getX() == source.getX()) && (unit.getY() == source.getY());
	}

	private static CUnitAttack attackAgainst(final CSimulation game, final CUnit attacker, final CUnit target) {
		for (final CUnitAttack attack : attacker.getCurrentAttacks()) {
			if (target.canBeTargetedBy(game, attacker, true, attack.getTargetsAllowed(),
					new BooleanAbilityTargetCheckReceiver<CWidget>(), true)) {
				return attack;
			}
		}
		return attacker.getCurrentAttacks().isEmpty() ? null : attacker.getCurrentAttacks().get(0);
	}

	/** After a hit: whether the unit steps back is decided by the life it has now; it runs at its next update. */
	static void onHit(final CUnit self, final CSimulation game, final CUnit source) {
		if (stepsBack(self, game, source)) {
			self.aggro.pendingFlightSource = source;
		}
	}

	private static boolean stepsBack(final CUnit self, final CSimulation game, final CUnit source) {
		final JassAIEnvironment ai = game.getPlayer(self.getPlayerIndex()).getAiScript();
		if ((ai == null) || (source == null) || !isComputerControlled(game, self)) {
			return false;
		}
		final boolean hero = self.getHeroData() != null;
		if (!(hero ? ai.getController().isHeroesFlee() : ai.getController().isUnitsFlee()) || !canRun(self)
				|| self.isIllusion() || self.getClassifications().contains(CUnitClassification.SUMMONED)
				|| game.getPlayer(self.getPlayerIndex()).hasAlliance(source.getPlayerIndex(), CAllianceType.PASSIVE)
				|| !source.isVisible(game, self.getPlayerIndex())) {
			return false;
		}
		final CUnitAttack own = attackAgainst(game, self, source);
		final CUnitAttack others = attackAgainst(game, source, self);
		if ((own == null) || (others == null) || (self.getSpeed() < MIN_SPEED)) {
			return false;
		}
		final float life = self.getLife();
		if (hero) {
			if ((life < HERO_LOW_LIFE) || (life < (self.getMaxLife() * HERO_LOW_LIFE_SHARE))) {
				return true;
			}
			if ((source.getHeroData() != null) && (own.getRange() > LONG_RANGE) && (others.getRange() < LONG_RANGE)) {
				return true;
			}
		}
		else if (life < LOW_LIFE) {
			return true;
		}
		final boolean moreSteps = (own.getRange() > LONG_RANGE) || (others.getRange() < LONG_RANGE);
		return isStepLife(life, moreSteps ? LAST_STEP_LIFE : LAST_CLOSE_STEP_LIFE);
	}

	private static boolean canRun(final CUnit self) {
		final CBehavior behavior = self.getCurrentBehavior();
		return self.getUnitType().isCanFlee() && !self.isMovementDisabled()
				&& (self.orders.defaultBehavior != self.holdPositionBehavior) && !isMoving(self, behavior)
				&& ((behavior == null) || (behavior.getHighlightOrderId() != OrderIds.stunned));
	}

	private static boolean isMoving(final CUnit self, final CBehavior behavior) {
		return (behavior == self.moveBehavior) && (self.moveBehavior.getRangedBehavior() == null)
				&& (self.moveBehavior.getHighlightOrderId() == OrderIds.move);
	}

	private static boolean isStepLife(final float life, final int lastStep) {
		for (int step = FIRST_STEP_LIFE; step <= lastStep; step += 100) {
			if ((life >= step) && (life <= (step + STEP_WIDTH))) {
				return true;
			}
		}
		return false;
	}

	static void resolve(final CUnit self, final CSimulation game) {
		final CUnit source = self.aggro.pendingFlightSource;
		self.aggro.pendingFlightSource = null;
		if (source.isDead() || source.isHidden() || source.isRemovedFromGame() || self.isHidden() || !canRun(self)) {
			return;
		}
		final COrder work = workOf(self);
		self.order(game, OrderIds.move, pointAwayFrom(self, source, computerDistance(game, self, source)));
		self.aggro.workLeftInFlight = work;
	}

	/**
	 * The order a worker repairs or helps to build under, or one for what it gathers now, which may be another tree than
	 * the one it was sent to; null for any other unit.
	 */
	private static COrder workOf(final CUnit self) {
		final CBehavior behavior = self.getCurrentBehavior();
		if ((behavior == null) || !self.getClassifications().contains(CUnitClassification.PEON)) {
			return null;
		}
		final int orderId = behavior.getHighlightOrderId();
		final boolean gathers = (orderId == OrderIds.harvest) || (orderId == OrderIds.returnresources);
		final CAbilityHarvest harvest = self.getFirstAbilityOfType(CAbilityHarvest.class);
		if (gathers && (harvest != null) && (harvest.getLastHarvestTarget() != null)) {
			return new COrderTargetWidget(self.getPlayerIndex(), harvest.getHandleId(), OrderIds.harvest,
					harvest.getLastHarvestTarget().getHandleId(), false);
		}
		final CBehavior work = behavior == self.moveBehavior ? self.moveBehavior.getRangedBehavior() : behavior;
		if (work instanceof final AbstractCBehaviorRepair repair) {
			// Not its current order: a worker that started the building itself still has the one to place it.
			final CAbility ability = self.getFirstAbilityOfType(AbstractCAbilityRepair.class);
			if (ability == null) {
				// a script took it away; the repair under way goes on, but cannot be ordered again
				return null;
			}
			return new COrderTargetWidget(self.getPlayerIndex(), ability.getHandleId(), repair.getHighlightOrderId(),
					((CWidget) repair.getTarget()).getHandleId(), false, repair.isAutoOrder());
		}
		return gathers ? self.getCurrentOrder() : null;
	}

	/** Once a worker is out of its flight it takes up what it left; any other order in between makes it forget that. */
	static void goBackToWork(final CUnit self, final CSimulation game) {
		if (self.isPaused() || !CUnitAggro.isIdleForAttack(self)) {
			return;
		}
		final COrder work = self.aggro.workLeftInFlight;
		self.aggro.workLeftInFlight = null;
		final CAbilityHarvest harvest = self.getFirstAbilityOfType(CAbilityHarvest.class);
		if ((harvest == null) || (work.getOrderId() != OrderIds.harvest)) {
			self.order(game, work, false);
			return;
		}
		if (harvest.getCarriedResourceAmount() > 0) {
			self.order(game, OrderIds.returnresources, null);
			return;
		}
		// none when a script has given the worker its harvest anew since
		CWidget target = harvest.getLastHarvestTarget();
		if ((target != null) && target.isDead() && (target instanceof CDestructable)) {
			target = CBehaviorReturnResources.findNearestTree(self, harvest, game, target);
		}
		if (target != null) {
			self.order(game, OrderIds.harvest, target);
		}
	}

	static AbilityPointTarget pointAwayFrom(final CUnit self, final CUnit source, final float distance) {
		final double angle = angleAwayFrom(self, source);
		return new AbilityPointTarget((float) (self.getX() + (distance * StrictMath.cos(angle))),
				(float) (self.getY() + (distance * StrictMath.sin(angle))));
	}
}
