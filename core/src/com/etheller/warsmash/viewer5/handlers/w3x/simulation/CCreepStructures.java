package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** What a creep goes for from afar: enemy structures, which also wake it up at night. */
final class CCreepStructures {
	/** Counted between the structure's edge, as its collision size has it, and the creep's place in its camp. */
	static final float RANGE = 1500f;

	private CCreepStructures() {
	}

	/**
	 * The nearest structure the creep would leave its place for, or null; also null as long as that takes a longer search
	 * than the step allows, the creep then looks again once it is known.
	 */
	static CUnit nearest(final CSimulation game, final CUnit creep) {
		if (creep.acquisition.structureWalksAwaited || !CUnitAcquisition.seesStructuresFarAway(game, creep)) {
			return null;
		}
		final Search search = game.getStructureLooks().search();
		if (!search.run(game, creep)) {
			game.getStructureLooks().await(creep);
		}
		final CUnit nearest = search.nearest;
		search.forget();
		return nearest;
	}

	/** A look around one creep's place; the creeps of a game look one after the other, so they share one. */
	static final class Search implements CUnitEnumFunction {
		private final List<CUnit> structures = new ArrayList<>();
		private CSimulation game;
		private CUnit creep;
		private CStructureWalk.Answers known;
		/** What the last look found, or null. */
		private CUnit nearest;

		/** Whether it is known what, if anything, the creep would leave its place for. */
		boolean run(final CSimulation game, final CUnit creep) {
			this.game = game;
			this.creep = creep;
			this.known = creep.getMovementType() == MovementType.FLY ? null
					: game.getStructureLooks().answersFor(game, creep);
			this.nearest = null;
			this.structures.clear();
			// A structure is found by its footprint, which may be smaller than its collision size.
			final float reach = RANGE + game.getWorldCollision().getMaxCollisionRadius();
			CWidget.tempRect.set(creep.aggro.guardX - reach, creep.aggro.guardY - reach, reach * 2, reach * 2);
			game.getWorldCollision().enumBuildingsInRectReadOnly(CWidget.tempRect, this);
			return this.structures.isEmpty() || firstInWalk();
		}

		/** The search is kept, the units it met may leave the game. */
		void forget() {
			this.creep = null;
			this.known = null;
			this.nearest = null;
			this.structures.clear();
		}

		@Override
		public boolean call(final CUnit structure) {
			final float range = RANGE + structure.getUnitType().getCollisionSize();
			if ((structure.distanceSquaredNoCollision(this.creep.aggro.guardX,
					this.creep.aggro.guardY) <= (range * range))
					&& ((this.known == null) || !CStructureWalk.isKnownTooLongToStructure(this.known, structure))
					&& draws(this.game, this.creep, structure)) {
				this.structures.add(structure);
			}
			return false;
		}

		/** Whether it is known which one, if any, is the nearest with a walk short enough. */
		private boolean firstInWalk() {
			final CUnit creep = this.creep;
			this.structures.sort((a, b) -> a == b ? 0 : isNearer(creep, a, b) ? -1 : 1);
			for (final CUnit candidate : this.structures) {
				final Boolean isShort = (creep.getMovementType() == MovementType.FLY)
						|| candidate.isUnitType(CUnitTypeJass.FLYING) ? Boolean.TRUE
								: this.game.getStructureLooks().isWalkShort(this.game, creep, candidate);
				if (isShort == null) {
					return false;
				}
				if (isShort) {
					this.nearest = candidate;
					return true;
				}
			}
			return true;
		}
	}

	private static boolean draws(final CSimulation game, final CUnit creep, final CUnit structure) {
		return isAttackable(game, creep, structure)
				&& !CUnitAcquisition.isKnownUnreachable(creep, game, structure)
				// A finished tower that already hits the creep is no reason to go for it.
				&& (structure.isConstructing() || !structure.canAttackFromHere(game, creep));
	}

	private static boolean isAttackable(final CSimulation game, final CUnit creep, final CUnit structure) {
		if (structure.isDead() || structure.isHidden() || structure.isInvulnerable() || !structure.isAutoTargetable()
				|| game.isNeutralPlayer(structure.getPlayerIndex()) || game.getPlayer(creep.getPlayerIndex())
						.hasAlliance(structure.getPlayerIndex(), CAllianceType.PASSIVE)) {
			return false;
		}
		for (final CUnitAttack attack : creep.getCurrentAttacks()) {
			if (structure.canBeTargetedBy(game, creep, attack.getTargetsAllowed())) {
				return true;
			}
		}
		return false;
	}

	private static boolean isNearer(final CUnit creep, final CUnit candidate, final CUnit current) {
		final double distance = creep.distanceSquaredNoCollision(candidate.getX(), candidate.getY());
		final double currentDistance = creep.distanceSquaredNoCollision(current.getX(), current.getY());
		return (distance < currentDistance)
				|| ((distance == currentDistance) && CUnitAcquisition.takenFirstOnTie(candidate, current));
	}

	/** A creep that woke for a structure brings its camp along and attack-moves to it; afterwards it walks home. */
	static void goFor(final CSimulation game, final CUnit creep, final CUnit structure) {
		creep.alertCreeps(game, structure);
		final CBehaviorAttackMove attackMove = creep.getAttackMoveBehavior();
		if ((attackMove == null) || creep.isMovementDisabled()) {
			return;
		}
		creep.aggro.structureWalkTarget = new AbilityPointTarget(structure.getX(), structure.getY());
		creep.setDefaultBehavior(attackMove);
		creep.beginBehavior(game, attackMove.reset(game, creep.aggro.structureWalkTarget), true);
		creep.aggro.guardEngaged = true;
	}

	/** A creep on its way home does not take up the walk to the structure again once it is there. */
	static void endWalk(final CUnit creep) {
		final CBehaviorAttackMove attackMove = creep.getAttackMoveBehavior();
		if ((creep.aggro.structureWalkTarget != null) && (creep.orders.defaultBehavior == attackMove)
				&& (attackMove.getTarget() == creep.aggro.structureWalkTarget)) {
			creep.setDefaultBehavior(creep.getStopBehavior());
		}
		creep.aggro.structureWalkTarget = null;
	}
}
