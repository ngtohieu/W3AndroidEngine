package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import java.util.ArrayList;
import java.util.List;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.CreepCamp;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.CAbilitySiphonMana;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityPossession;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.IgnoringAbilityTargetCheckReceiver;

/**
 * How a unit reacts to being attacked or targeted, guards its post, and how creeps call for help.
 */
final class CUnitAggro {
	/** The seconds before a unit that is hit again calls for help again. */
	private static final float CALL_FOR_HELP_INTERVAL = 3f;
	private static final float COMPUTER_CALL_FOR_HELP_INTERVAL = 0.5f;

	private static final War3ID LIGHTNING_PURGE = War3ID.fromString("AIlp");
	/** Measured on 1.29: the item's Purge raises it once more, this long after it took effect. */
	private static final float ITEM_PURGE_LATE_EVENT = 3f;

	private CUnitAggro() {
	}

	/**
	 * Measured on 1.29: a guard that fought and lost its target (removed, dead) walks back
	 * a moment later and stops 48 short of its spot, still fighting back when hit on the way. A guard that has been
	 * fighting beyond GuardDistance gives up about GuardReturnTime + 1.5 s after crossing it, unless it was hit within
	 * the last GuardReturnTime while not beyond MaxGuardDistance; it then walks to the spot itself, ignoring attacks.
	 * MaxGuardDistance ends the chase of a creep that is beyond it whoever hits it, but not the chase of any other unit.
	 * Within it a creep stays at a town hall it beats, though the hall never hits back; any other structure it gives up.
	 * Guards that never fought (woken, moved) stay where they are. One that gave up goes for the same target again once
	 * it is back and sees it.
	 */
	static void updateGuard(final CUnit self, final CSimulation game) {
		if ((self.moveBehavior == null) || self.isMovementDisabled()) {
			return;
		}
		final CBehavior behavior = self.orders.currentBehavior;
		if (self.aggro.guardReturn != CUnit.GUARD_RETURN_NONE) {
			if ((behavior == self.moveBehavior) && (self.moveBehavior.getRangedBehavior() == null)) {
				if (self.aggro.guardReturn == CUnit.GUARD_RETURN_LOST) {
					final double fromHome = distanceFromGuardSpot(self);
					if (fromHome <= CUnit.GUARD_LOST_STOP) {
						// The last step ends GUARD_LOST_STOP out, as in the original; the quarter keeps float rounding
						// from landing just inside it.
						final float keep = (float) ((CUnit.GUARD_LOST_STOP + 0.25f) / Math.max(fromHome, 1.0));
						final float x = self.aggro.guardX + ((self.getX() - self.aggro.guardX) * keep);
						final float y = self.aggro.guardY + ((self.getY() - self.aggro.guardY) * keep);
						// A unit behind it may have walked onto the cells it left in its last step, and round a corner the
						// line to the post leads over ground it cannot stand on.
						if ((!standsInOther(self, game, x, y) || standsInOther(self, game, self.getX(), self.getY()))
								&& (isGroundOpen(self, game, x, y) || !isGroundOpen(self, game, self.getX(), self.getY()))) {
							self.setPoint(x, y, game.getWorldCollision(), game.getRegionManager());
						}
						self.aggro.guardReturn = CUnit.GUARD_RETURN_NONE;
						self.performDefaultBehavior(game);
					}
					else {
						CUnitAcquisition.lookForTargetOnWayBack(self, game);
					}
				}
				return;
			}
			self.aggro.guardReturn = CUnit.GUARD_RETURN_NONE;
		}
		final int tick = game.getGameTurnTick();
		final CGameplayConstants constants = game.getGameplayConstants();
		final boolean fighting = (behavior instanceof CBehaviorAttack) || ((behavior == self.moveBehavior)
				&& (self.moveBehavior.getRangedBehavior() instanceof CBehaviorAttack));
		if (fighting) {
			self.aggro.guardEngaged = true;
			final double fromHome = distanceFromGuardSpot(self);
			if (self.aggro.guarding && (fromHome <= constants.getMaxGuardDistance())
					&& isBeatingTownHall(self, game, behavior)) {
				self.aggro.guardAwayTick = -1;
			}
			else if (self.aggro.guardAwayTick < 0) {
				if (fromHome > constants.getGuardDistance()) {
					self.aggro.guardAwayTick = tick;
				}
			}
			else if (!self.aggro.postFightFromArea && ((tick - self.aggro.guardAwayTick) >= CUnit.secondsToTicks(
					constants.getGuardReturnTime() + CUnit.GUARD_GIVE_UP_EXTRA_SECONDS))
					&& ((self.aggro.guarding && (fromHome > constants.getMaxGuardDistance()))
							|| ((tick - self.aggro.lastHurtTick) >= CUnit.secondsToTicks(constants.getGuardReturnTime())))) {
				walkToGuardSpot(self, game, CUnit.GUARD_RETURN_GIVE_UP, self.aggro.guardX, self.aggro.guardY);
				return;
			}
			if (behavior == self.moveBehavior) {
				CUnitAcquisition.leaveFarTargetForNearOne(self, game);
			}
			return;
		}
		self.aggro.guardAwayTick = -1;
		if (!self.aggro.guardEngaged || !isIdleForAttack(self)) {
			return;
		}
		if (CUnitAcquisition.waitsForUnreachable(self, game)) {
			CUnitAcquisition.noticeOpenedGround(self, game);
			return;
		}
		self.aggro.guardEngaged = false;
		if ((distanceFromGuardSpot(self) > CUnit.GUARD_LOST_STOP) && !CUnitAcquisition.takeTargetInReach(self, game)) {
			walkToGuardSpot(self, game, CUnit.GUARD_RETURN_LOST, self.aggro.guardX, self.aggro.guardY);
		}
	}

	private static boolean isBeatingTownHall(final CUnit self, final CSimulation game, final CBehavior behavior) {
		if (!(behavior instanceof CBehaviorAttack)) {
			return false;
		}
		final CUnit target = ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
		return (target != null) && target.isUnitType(CUnitTypeJass.TOWNHALL)
				&& ((CBehaviorAttack) behavior).isWithinRange(game);
	}

	private static boolean isGroundOpen(final CUnit self, final CSimulation game, final float x, final float y) {
		final MovementType movementType = self.getMovementType();
		return (movementType == null)
				|| game.getPathingGrid().isPathable(x, y, movementType, self.getUnitType().getCollisionSize());
	}

	private static boolean standsInOther(final CUnit self, final CSimulation game, final float x, final float y) {
		final MovementType movementType = self.getMovementType();
		return ((movementType == MovementType.FOOT) || (movementType == MovementType.HORSE)
				|| (movementType == MovementType.HOVER) || (movementType == MovementType.AMPHIBIOUS))
				&& game.getWorldCollision().intersectsFootprintOtherThan(game.getPathingGrid(), x, y,
						PathingGrid.getFootprintCells(self.getUnitType().getCollisionSize()), self, null, movementType,
						Integer.MIN_VALUE);
	}

	/**
	 * Measured on 1.29: every unit that stands idle remembers the spot, and a fight it started by itself (it saw an
	 * enemy or was hit) ends like a guard's: it goes back when it loses its target and gives up a chase on the same
	 * limits. A fight it was ordered into has no limit.
	 */
	static void updatePost(final CUnit self, final CSimulation game) {
		if ((self.moveBehavior == null) || self.isMovementDisabled()) {
			return;
		}
		if (!self.aggro.postFight && (self.aggro.guardReturn == CUnit.GUARD_RETURN_NONE)) {
			self.aggro.postFightFromArea = false;
			if ((self.orders.currentBehavior == self.orders.defaultBehavior) && (self.orders.defaultBehavior != null)
					&& (self.orders.defaultBehavior != self.holdPositionBehavior)) {
				self.aggro.postSet = true;
				if (!isOffItsPost(self)) {
					self.aggro.postLeft = false;
					self.aggro.guardX = self.getX();
					self.aggro.guardY = self.getY();
				}
				self.aggro.guardEngaged = false;
				self.aggro.guardAwayTick = -1;
			}
			return;
		}
		if (self.aggro.postSet || (self.aggro.guardReturn != CUnit.GUARD_RETURN_NONE)) {
			updateGuard(self, game);
		}
	}

	private static boolean isOffItsPost(final CUnit self) {
		return self.aggro.postLeft && (self.aggro.postLeftX == self.getX()) && (self.aggro.postLeftY == self.getY());
	}

	/** Whether the unit stands idle on its post, or where SetUnitX or SetUnitY took it from there. */
	static boolean standsForItsPost(final CUnit self) {
		return self.aggro.postSet && !self.aggro.guarding && !self.aggro.postFight
				&& (self.aggro.guardReturn == CUnit.GUARD_RETURN_NONE)
				&& (self.orders.currentBehavior == self.orders.defaultBehavior) && (isOffItsPost(self)
						|| ((self.aggro.guardX == self.getX()) && (self.aggro.guardY == self.getY())));
	}

	/**
	 * Measured on 1.29: an idle unit moved by SetUnitX or SetUnitY goes back to its old place after its next fight; one
	 * moved by SetUnitPosition or an order stays at the new one.
	 */
	static void leavePost(final CUnit self) {
		self.aggro.postLeft = true;
		self.aggro.postLeftX = self.getX();
		self.aggro.postLeftY = self.getY();
	}

	/**
	 * Whether a fight begun now is one the unit leaves its post for. An attack-move, too, is the behavior the unit falls
	 * back to, but measured on 1.29 a unit that kills a target it took at that order goes on to the point from there.
	 */
	static boolean fightsFromItsPost(final CUnit self) {
		return isReturningFromLostTarget(self) || (isIdleForAttack(self)
				&& !(self.orders.currentBehavior instanceof CBehaviorAttackMove));
	}

	/** A fight a unit that stood idle took up by itself; it is left when the unit is ordered. */
	static void beginPostFight(final CUnit self, final boolean fromIdle) {
		if (fromIdle && self.aggro.postSet && !self.aggro.guarding
				&& (self.orders.defaultBehavior != self.holdPositionBehavior)) {
			self.aggro.postFight = true;
		}
	}

	/**
	 * Measured on 1.29: a unit that comes back (Revive, Resurrection, Reincarnation, Animate Dead) stays where it
	 * is; what its last fight remembered of its post is dropped, and the post is taken again where it stands idle.
	 * A creep keeps the spot of its camp.
	 */
	static void resetFightAfterRevival(final CUnit self) {
		self.aggro.postFight = false;
		self.aggro.postFightFromArea = false;
		self.aggro.guardEngaged = false;
		self.aggro.guardAwayTick = -1;
		self.aggro.guardReturn = CUnit.GUARD_RETURN_NONE;
		self.aggro.pendingAttackBackSource = null;
		self.aggro.pendingAttackBackFromArea = false;
		self.aggro.pendingSpellAnswerSource = null;
		self.aggro.fightFromHelpCall = false;
		if (!self.aggro.guarding) {
			self.aggro.postSet = false;
		}
	}

	/**
	 * Measured on 1.29: a unit whose attack is taken away while it chases (Polymorph, Hex) stays where it is; it does
	 * not count the end of the chase as a lost target and does not walk back to its post.
	 */
	static void endFightWithoutReturn(final CUnit self) {
		self.aggro.postFight = false;
		self.aggro.postFightFromArea = false;
		self.aggro.guardEngaged = false;
		self.aggro.guardAwayTick = -1;
		self.aggro.fightFromHelpCall = false;
	}

	static boolean isInFightOfItsOwn(final CUnit self) {
		final CBehavior current = self.orders.currentBehavior;
		if (!(current instanceof CBehaviorAttack) && !((current instanceof CBehaviorMove)
				&& (((CBehaviorMove) current).getRangedBehavior() instanceof CBehaviorAttack))) {
			return false;
		}
		final COrder order = self.orders.lastStartedOrder;
		return self.isFightingByItself()
				|| ((order instanceof COrderTargetPoint) && (order.getOrderId() == OrderIds.attack));
	}

	static double distanceFromGuardSpot(final CUnit self) {
		return StrictMath.sqrt(self.distanceSquaredNoCollision(self.aggro.guardX, self.aggro.guardY));
	}

	static void walkToGuardSpot(final CUnit self, final CSimulation game, final int kind, final float x, final float y) {
		self.aggro.guardEngaged = false;
		self.aggro.guardAwayTick = -1;
		self.aggro.postFight = false;
		self.aggro.postFightFromArea = false;
		CCreepStructures.endWalk(self);
		self.beginBehavior(game, self.moveBehavior.reset(OrderIds.move, new AbilityPointTarget(x, y)), true);
		self.aggro.guardReturn = kind;
	}

	static boolean isReturningFromLostTarget(final CUnit self) {
		return (self.aggro.guardReturn == CUnit.GUARD_RETURN_LOST) && (self.orders.currentBehavior == self.moveBehavior)
				&& (self.moveBehavior.getRangedBehavior() == null);
	}

	/**
	 * Measured on 1.29: a unit walking an attack-move that is hit by an enemy turns on it, whatever its acquisition
	 * range, as an idle unit does.
	 */
	static boolean isAttackMoving(final CUnit self) {
		final CBehaviorAttackMove attackMove = self.getAttackMoveBehavior();
		return (attackMove != null) && attackMove.isCurrentOrder();
	}

	static boolean isIdleForAttack(final CUnit self) {
		if ((self.orders.currentBehavior == self.stopBehavior) && !self.orders.orderQueue.isEmpty()) {
			// Its order has just been ended, the next one waits for its update.
			return false;
		}
		return (self.orders.currentBehavior == null)
				|| ((self.orders.currentBehavior == self.orders.defaultBehavior) && self.orders.currentBehavior.interruptable());
	}

	/**
	 * Measured on 1.29: a unit hit by a source that the same script call removes or kills
	 * never answers it; a sleeping creep woken by the hit is asleep again at once and does not move. So the answer
	 * (attack back, alert, flee) waits for the unit's own update and is dropped if the source is gone by then.
	 */
	static final float FLEE_DISTANCE = 300f;

	static final float CRITTER_FLEE_DISTANCE = 500f;

	static final float HERO_FLEE_DISTANCE = 1200f;

	/**
	 * Measured on 1.29: a computer hero without an AI script answers about one hit in ten with Flame Strike or Shadow
	 * Strike on the unit that struck him, in the very tick of the hit; the hits before it change nothing.
	 */
	static final float HIT_CAST_CHANCE = 0.1f;

	static void noteHit(final CUnit self, final CSimulation simulation, final CUnit source) {
		if ((self.getHeroData() != null) && simulation.castsCreepSpells(self.getPlayerIndex())
				&& !simulation.isCampaignAiPlayer(self.getPlayerIndex())
				&& CCreepCastAbility.hasHitCastSpell(self) && (simulation.getSeededRandom().nextFloat() < HIT_CAST_CHANCE)) {
			self.aggro.hitCastSource = source;
			self.aggro.hitCastTick = simulation.getGameTurnTick();
		}
	}

	static void queueAttackBack(final CUnit self, final CSimulation simulation, final CUnit source, final boolean wasHit,
			final boolean help) {
		// 1.29: a unit hit after a neighbour called it for help answers its own hit (runs). A critter also leaves
		// its own hit for a call that comes after it, but keeps the first of two calls.
		if ((source != null) && ((self.aggro.pendingAttackBackSource == null)
				|| (wasHit && !self.aggro.pendingAttackBackWasHit && self.aggro.pendingAttackBackHelp)
				|| (isCritter(self) && (wasHit || !self.aggro.pendingAttackBackHelp)))) {
			self.aggro.pendingAttackBackSource = source;
			self.aggro.pendingAttackBackWasHit = wasHit;
			self.aggro.pendingAttackBackHelp = help;
			self.aggro.pendingAttackBackFromArea = false;
		}
	}

	/**
	 * Measured on 1.29 (creeps and player units): a unit that will strike back acquires its attacker as the hit lands,
	 * before the damage triggers run, while the answer itself still waits for the unit's update.
	 */
	static void acquireAttackerOnHit(final CUnit self, final CSimulation simulation, final CUnit source,
			final boolean answered) {
		if (answered && (source != null) && (source != self)
				&& !((self.aggro.pendingAttackBackSource != null) && self.aggro.pendingAttackBackWasHit)
				&& (isIdleForAttack(self) || isReturningFromLostTarget(self))
				&& (attackBackAttack(self, simulation, source) != null)) {
			self.fireAcquiredTargetEvents(simulation, source);
		}
	}

	/**
	 * Measured on 1.29: a stunned unit (not a sleeping one) that is hit keeps its answer until the stun ends, then
	 * runs or strikes back.
	 */
	static boolean isStunnedAwake(final CUnit self) {
		if ((self.orders.currentBehavior == null)
				|| (self.orders.currentBehavior.getHighlightOrderId() != OrderIds.stunned)) {
			return false;
		}
		boolean stunned = false;
		for (final StateModBuff buff : self.stateModBuffs) {
			if (buff.getValue() != 0) {
				if (buff.getBuffType() == StateModBuffType.SLEEPING) {
					return false;
				}
				if (buff.getBuffType() == StateModBuffType.STUN) {
					stunned = true;
				}
			}
		}
		return stunned;
	}

	static void resolveAttackBack(final CUnit self, final CSimulation simulation) {
		if (isStunnedAwake(self)) {
			return;
		}
		CUnit source = self.aggro.pendingAttackBackSource;
		final boolean wasHit = self.aggro.pendingAttackBackWasHit;
		final boolean fromArea = self.aggro.pendingAttackBackFromArea;
		self.aggro.pendingAttackBackSource = null;
		self.aggro.pendingAttackBackFromArea = false;
		final boolean critter = isCritter(self);
		if (source.isDead() || source.isHidden() || source.isRemovedFromGame()
				|| !(isIdleForAttack(self) || isReturningFromLostTarget(self) || isAttackMoving(self)
				|| (critter && isFleeing(self)))) {
			return;
		}
		final CUnit attacker = source;
		final boolean help = self.aggro.pendingAttackBackHelp;
		// Measured on 1.29: a unit whose fight is just over goes on with the enemies beside it, whoever else hits it from
		// afar meanwhile.
		if (wasHit && !help && !critter && !self.isPaused()
				&& !CUnitAcquisition.canAttackFromHere(self, simulation, source)
				&& (isReturningFromLostTarget(self) || (isIdleForAttack(self) && CUnitAcquisition.isIdleLookDue(self, simulation)))
				&& CUnitAcquisition.takeTargetInReach(self, simulation)) {
			return;
		}
		// As on 1.29: the hit of an enemy it has just found no way to does not turn the unit.
		if (wasHit && !help && !critter && CUnitAcquisition.isKnownUnreachable(self, simulation, source)
				&& !CUnitAcquisition.canAttackFromHere(self, simulation, source)) {
			return;
		}
		if (help) {
			source = nearestHelpTarget(self, simulation, source);
		}
		// Measured on 1.29: a unit whose automatic attacks are off (Wind Walk) does not answer a hit; it runs. It
		// still answers a call for help.
		final boolean foundMatchingReturnFireAttack = (self.auto.autoAttack || help || !wasHit)
				&& attackBack(self, simulation, source);
		if (help && foundMatchingReturnFireAttack) {
			self.aggro.fightFromHelpCall = true;
		}
		// Measured on 1.29: a unit that goes for the caster of an area that hurt it never gives the fight up.
		if (fromArea && foundMatchingReturnFireAttack && self.aggro.postFight) {
			self.aggro.postFightFromArea = true;
		}
		if (wasHit && foundMatchingReturnFireAttack) {
			alertCreeps(self, simulation, source);
		}
		// Measured on 1.29 (creeps and player units): a unit called for help acquires its target like one that found
		// it itself.
		else if (help && foundMatchingReturnFireAttack) {
			self.fireAcquiredTargetEvents(simulation, source);
		}
		// Measured on 1.29: a critter called for help by another runs too, away from the caller's attacker.
		// Measured on 1.29: one that is hit again while it runs keeps on to the point it runs to.
		// A unit under an attack-move, an order or its own flight, walks on.
		if (!foundMatchingReturnFireAttack && (wasHit || critter) && !fromArea && !isAttackMoving(self)) {
			flee(self, simulation, attacker, critter);
		}
	}

	static void flee(final CUnit self, final CSimulation simulation, final CUnit source, final boolean critter) {
		if (self.unitType.isCanFlee() && !self.isMovementDisabled()
				&& (self.moveBehavior != null) && (self.playerIndex != source.getPlayerIndex())
				&& !holdsBackOnlyForPassive(self, simulation, source)
				// Measured on 1.29: a unit holding position stays when it cannot hit back.
				&& (self.orders.defaultBehavior != self.holdPositionBehavior)) {
			if (!critter && simulation.castsSpellsByItself(self.playerIndex)
					&& !simulation.isNeutralAggressive(self.playerIndex)) {
				simulation.getHarmfulAreas().runFrom(simulation, self, source,
						attackBlockedByImmunity(self, simulation, source));
				return;
			}
			// Measured on 1.29: the run is a real order (order events fire) to a point 300 (a critter's 500) straight
			// away from the source whatever the unit's speed, a hero's too; like any move it ends a little short of the
			// point. A computer player's unit runs as far as takes it out of its attacker's reach.
			final boolean computer = !critter && CUnitFlight.isComputerControlled(simulation, self);
			final AbilityPointTarget fleePoint = CUnitFlight.pointAwayFrom(self, source, critter ? CRITTER_FLEE_DISTANCE
					: computer ? CUnitFlight.computerDistance(simulation, self, source) : FLEE_DISTANCE);
			// Measured on 1.29: one whose automatic attacks are off (Wind Walk) runs under an attack order without
			// fighting on the way, but stands when it cast the spell in a fight it had begun by itself.
			if (!self.auto.autoAttack) {
				if (self.aggro.castInOwnFight) {
					return;
				}
				self.beginBehavior(simulation, self.moveBehavior.reset(OrderIds.attack, fleePoint), true);
				self.orders.lastStartedOrder = new COrderTargetPoint(self.playerIndex, 0, OrderIds.attack, fleePoint, false);
				self.aggro.fleeMoveResetCount = self.moveBehavior.getResetCount();
				return;
			}
			// Measured on 1.29: a worker or a critter runs under move; any other unit of a human player, a polymorphed
			// one too, under attack to that point, and it fights an enemy it can hurt on the way.
			final int fleeOrderId = (computer || self.isUnitType(CUnitTypeJass.PEON) || self.isCritter()) ? OrderIds.move
					: OrderIds.attack;
			if (!self.order(simulation, fleeOrderId, fleePoint)) {
				self.beginBehavior(simulation, self.moveBehavior.reset(fleeOrderId, fleePoint), true);
			} else if (self.orders.currentBehavior == self.moveBehavior) {
				self.moveBehavior.reset(fleeOrderId, fleePoint);
			}
			if (self.orders.currentBehavior == self.moveBehavior) {
				self.aggro.fleeMoveResetCount = self.moveBehavior.getResetCount();
			}
			// the run begins as soon as one under move does
			if ((self.orders.currentBehavior != null)
					&& (self.orders.currentBehavior == self.getAttackMoveBehavior())) {
				self.beginBehavior(simulation, self.orders.currentBehavior.update(simulation));
			}
		}
	}

	/**
	 * Measured on 1.29: a computer player's unit whose attack could reach the attacker but cannot hurt it (a Priest
	 * against a Spell Breaker) runs away like one that cannot reach it, but only for a short time.
	 */
	private static boolean attackBlockedByImmunity(final CUnit self, final CSimulation simulation, final CUnit source) {
		if ((self.getAttackBehavior() == null)) {
			return false;
		}
		for (final CUnitAttack attack : self.getCurrentAttacks()) {
			if (cannotHurt(simulation, attack, source) && source.canBeTargetedBy(simulation, self, true,
					attack.getTargetsAllowed(), IgnoringAbilityTargetCheckReceiver.<CWidget>getInstance(), true)) {
				return true;
			}
		}
		return false;
	}

	static boolean isFleeing(final CUnit self) {
		return (self.orders.currentBehavior == self.moveBehavior) && (self.moveBehavior.getRangedBehavior() == null)
				&& (self.moveBehavior.getResetCount() == self.aggro.fleeMoveResetCount);
	}

	/**
	 * Measured on 1.29: a critter (a Sheep, of any owner) runs 500 instead of 300, runs when it hears a call for
	 * help, and is the only unit that runs from a source its owner is passive toward.
	 */
	static boolean isCritter(final CUnit self) {
		return self.unitType.getRace() == CUnitRace.CRITTERS;
	}

	/**
	 * 1.29: a unit whose owner is passive toward the source (a Neutral Passive Footman, Peasant or Wisp) stands
	 * still; only a critter (a Sheep) runs.
	 */
	static boolean holdsBackOnlyForPassive(final CUnit self, final CSimulation simulation, final CUnit source) {
		return !isCritter(self)
				&& simulation.getPlayer(self.getPlayerIndex()).hasAlliance(source.getPlayerIndex(), CAllianceType.PASSIVE);
	}

	/**
	 * Measured on 1.29: an idle unit that an enemy's unit-target spell takes effect on (Slow,
	 * Curse, Faerie Fire) answers the caster as if hit, and calls its allies for help; the caster itself does not
	 * attack after its cast. Point and no-target spells draw no answer.
	 */
	static void onTargetedBySpell(final CUnit self, final CSimulation simulation, final CUnit caster) {
		if ((caster == null) || (caster == self) || self.isDead() || simulation.getPlayer(self.playerIndex)
				.hasAlliance(caster.getPlayerIndex(), CAllianceType.PASSIVE)) {
			return;
		}
		self.aggro.pendingSpellAnswerSource = caster;
	}

	/**
	 * A spell that flies to its target is answered when it lands (1.29: an Ensnared Footman never turns to the
	 * Raider). Hardcoded spells launch their missile after the effect event and builder spells before it, so the
	 * launch both withdraws an answer already asked for and blocks the effect event that follows it before the
	 * target's next update.
	 */
	static void onSpellMissileLaunched(final CUnit self, final CUnit caster) {
		if (self.aggro.pendingSpellAnswerSource == caster) {
			self.aggro.pendingSpellAnswerSource = null;
		}
		self.aggro.spellMissileSource = caster;
	}

	/**
	 * Measured on 1.29: a spell with a missile (Parasite) raises the damaged event once at its effect as well, besides
	 * the events of the missile landing.
	 */
	static void raiseSpellEffectHitEvents(final CUnit self, final CSimulation simulation, final CUnit caster,
			final int count) {
		if ((caster != null) && !self.isDead() && (caster.getPlayerIndex() != self.playerIndex)) {
			for (int i = 0; i < count; i++) {
				CUnitDamage.fireSpellHitEvent(self, simulation, caster);
			}
		}
	}

	static void onSpellEffect(final CUnit self, final CSimulation simulation, final CUnit caster,
			final CAbility ability) {
		if (self.aggro.spellMissileSource == caster) {
			return;
		}
		if ((caster != null) && !self.isDead() && (caster.getPlayerIndex() != self.playerIndex)
				&& raisesHitEventAtEffect(simulation, ability)) {
			final int hitEvents = hitEventsAtEffect(simulation, ability);
			for (int i = 0; i < hitEvents; i++) {
				CUnitDamage.fireSpellHitEvent(self, simulation, caster);
			}
			if (isItemPurge(ability)) {
				final CTimer lateEvent = new LatePurgeEvent(self, caster);
				lateEvent.setTimeoutTime(ITEM_PURGE_LATE_EVENT);
				lateEvent.start(simulation);
			}
		}
		onTargetedBySpell(self, simulation, caster);
	}

	/**
	 * Measured on 1.29: a spell without a missile raises the damaged event on the unit it takes effect on, one with a
	 * missile when that lands (Possession, whose spirit flies only when the channel ends, raises it at the effect);
	 * Chain Lightning raises none. A drain raises it itself once its spell effect event has run.
	 */
	private static boolean raisesHitEventAtEffect(final CSimulation simulation, final CAbility ability) {
		if ((ability == null) || (ability.getAlias() == null) || (ability instanceof CAbilitySiphonMana)) {
			return false;
		}
		final GameObject data = simulation.getAbilityData().getEditorData(ability.getAlias().asStringValue());
		return (data != null) && (data.getField("Missileart").isEmpty() || (ability instanceof CAbilityPossession))
				&& !"chainlightning".equalsIgnoreCase(data.getField("Order"));
	}

	private static boolean isItemPurge(final CAbility ability) {
		return LIGHTNING_PURGE.equals(ability.getAlias()) || LIGHTNING_PURGE.equals(ability.getCode());
	}

	private static final class LatePurgeEvent extends CTimer {
		private final CUnit target;
		private final CUnit caster;

		private LatePurgeEvent(final CUnit target, final CUnit caster) {
			this.target = target;
			this.caster = caster;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			if (!this.target.isDead()) {
				CUnitDamage.fireSpellHitEvent(this.target, simulation, this.caster);
			}
		}
	}

	/** Measured on 1.29: Purge raises the event twice. */
	private static int hitEventsAtEffect(final CSimulation simulation, final CAbility ability) {
		final GameObject data = simulation.getAbilityData().getEditorData(ability.getAlias().asStringValue());
		return ("purge".equalsIgnoreCase(data.getField("Order")) || LIGHTNING_PURGE.equals(ability.getAlias())
				|| LIGHTNING_PURGE.equals(ability.getCode())) ? 2 : 1;
	}

	static void resolveSpellAnswer(final CUnit self, final CSimulation simulation) {
		final CUnit caster = self.aggro.pendingSpellAnswerSource;
		self.aggro.pendingSpellAnswerSource = null;
		// Measured on 1.29: a unit hidden by the spell (a Soul Gem's victim) answers nobody.
		if (self.isHidden() || caster.isDead() || caster.isHidden() || caster.isRemovedFromGame()) {
			return;
		}
		if (isIdleForAttack(self) || isReturningFromLostTarget(self)) {
			queueAttackBack(self, simulation, caster, false, false);
		}
		callForHelp(self, simulation, caster);
		simulation.getComputerCasting().onHit(self, simulation, caster, false, 0);
	}

	static boolean attackBack(final CUnit self, final CSimulation simulation, final CUnit source) {
		final CUnitAttack attack = attackBackAttack(self, simulation, source);
		if (attack == null) {
			return false;
		}
		// 1.29: a unit on hold position answers only an attacker it reaches from where it stands.
		final boolean disableMove = self.movement.moveDisabled || (self.orders.defaultBehavior == self.holdPositionBehavior);
		final CBehaviorAttack attackBehaviorForAtk = self.getAttackBehavior();
		// read before the reset, which takes the walk back for the walk to the target
		final boolean fromIdle = fightsFromItsPost(self);
		final CBehavior chase = attackBehaviorForAtk.reset(simulation, OrderIds.attack, attack, source, disableMove,
				CBehaviorAttackListener.DO_NOTHING);
		attackBehaviorForAtk.setThroughFog(true);
		// an answer takes a new target like any other attack, so it waits for the reaction time as well
		self.beginBehavior(simulation, attackBehaviorForAtk.delayFirstSwing(simulation, chase), true);
		beginPostFight(self, fromIdle);
		return true;
	}

	static CUnitAttack attackBackAttack(final CUnit self, final CSimulation simulation, final CUnit source) {
		if ((source == null)
				|| simulation.getPlayer(self.getPlayerIndex()).hasAlliance(source.getPlayerIndex(), CAllianceType.PASSIVE)
				|| self.classifications.contains(CUnitClassification.PEON)) {
			return null;
		}
		final CAbilityAttack attackAbility = self.getFirstAbilityOfType(CAbilityAttack.class);
		if ((self.getAttackBehavior() == null) || ((attackAbility != null) && attackAbility.isDisabled())) {
			return null;
		}
		for (final CUnitAttack attack : self.getCurrentAttacks()) {
			// 1.29 (creep-wake-sleep r1): an attacker out of sight in the fog is still chased.
			if (source.canBeTargetedBy(simulation, self, true, attack.getTargetsAllowed(),
					IgnoringAbilityTargetCheckReceiver.<CWidget>getInstance(), true) && !cannotHurt(simulation, attack, source)) {
				return attack;
			}
		}
		return null;
	}

	/**
	 * Measured on 1.29: an attacked unit does not answer an attacker its attack cannot hurt (a Priest hit by a Spell
	 * Breaker); like one with no attack, it runs when it can flee.
	 */
	private static boolean cannotHurt(final CSimulation simulation, final CUnitAttack attack, final CUnit target) {
		return (target.isUnitType(CUnitTypeJass.ETHEREAL) && (attack.getAttackType() != CAttackType.MAGIC)
				&& (attack.getAttackType() != CAttackType.SPELLS))
				|| (simulation.getGameplayConstants().isMagicImmuneResistsDamage()
						&& target.isUnitType(CUnitTypeJass.MAGIC_IMMUNE) && (attack.getAttackType() == CAttackType.MAGIC));
	}

	/**
	 * Measured on 1.29: a unit called for help does not go for the attacker that called it but
	 * for the enemy nearest to itself, even one that has not attacked, but never one that ranks below the attacker
	 * (a paused unit before a fighting one); the attacker when nothing qualifies.
	 */
	static CUnit nearestHelpTarget(final CUnit self, final CSimulation simulation, final CUnit attacker) {
		final float reach = (float) self.distance(attacker);
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		final HelpTarget search = new HelpTarget(self, simulation, attacker, reach, owner);
		CUnit.callForHelpRect.set(self.getX() - reach, self.getY() - reach, reach * 2, reach * 2);
		simulation.getWorldCollision().enumUnitsInRectReadOnly(CUnit.callForHelpRect, search,
				passiveOwners(simulation, owner));
		return search.nearest;
	}

	/** One object for the whole search: a wave that hits a crowd starts hundreds of them in a step. */
	private static final class HelpTarget implements CUnitEnumFunction {
		private final CUnit self;
		private final CSimulation simulation;
		private final CUnit attacker;
		private final float reach;
		private final CPlayer owner;
		private CUnit nearest;
		private double nearestDistance;
		private int nearestRank;

		private HelpTarget(final CUnit self, final CSimulation simulation, final CUnit attacker, final float reach,
				final CPlayer owner) {
			this.self = self;
			this.simulation = simulation;
			this.attacker = attacker;
			this.reach = reach;
			this.owner = owner;
			this.nearest = attacker;
			this.nearestDistance = reach;
			this.nearestRank = CUnitAcquisition.acquireRank(simulation, self, attacker);
		}

		@Override
		public boolean call(final CUnit unit) {
			if ((unit == this.self) || (unit == this.attacker)
					|| this.owner.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE) || unit.isDead()
					|| unit.isHidden() || !unit.isAutoTargetable() || unit.isInvulnerable()
					|| unit.isUnitType(CUnitTypeJass.SLEEPING)) {
				return false;
			}
			final double unitDistance = this.self.distance(unit);
			if (unitDistance >= this.reach) {
				return false;
			}
			final int rank = CUnitAcquisition.acquireRank(this.simulation, this.self, unit);
			if ((rank < this.nearestRank)
					|| ((rank == this.nearestRank) && (unitDistance >= this.nearestDistance))) {
				return false;
			}
			final List<CUnitAttack> attacks = this.self.getCurrentAttacks();
			for (int i = 0, n = attacks.size(); i < n; i++) {
				if (unit.canBeTargetedBy(this.simulation, this.self, attacks.get(i).getTargetsAllowed())) {
					this.nearest = unit;
					this.nearestDistance = unitDistance;
					this.nearestRank = rank;
					break;
				}
			}
			return false;
		}
	}

	/** Bit n set for each player n (below the world's owner bits) that the owner is passive toward. */
	static int passiveOwners(final CSimulation simulation, final CPlayer owner) {
		int mask = 0;
		for (int i = 0, n = Math.min(simulation.getGameData().getMaxPlayers(),
				CWorldCollision.MAX_OWNER_MASK_BIT); i < n; i++) {
			if (owner.hasAlliance(i, CAllianceType.PASSIVE)) {
				mask |= 1 << i;
			}
		}
		return mask;
	}

	/**
	 * An attacked unit calls idle helpers within the CallForHelp range (CreepCallForHelp for creeps) to
	 * attack the attacker, a computer player's units more often than others. A computer player hears the call too.
	 */
	static void callForHelp(final CUnit self, final CSimulation simulation, final CUnit attacker) {
		// Measured on 1.29: a critter calls the others even when its owner is passive toward the attacker.
		if ((attacker == null) || (simulation.getGameTurnTick() < self.aggro.nextCallForHelpTick)
				|| (!isCritter(self) && simulation.getPlayer(self.playerIndex).hasAlliance(attacker.getPlayerIndex(),
						CAllianceType.PASSIVE))) {
			return;
		}
		final boolean computer = !simulation.isNeutralAggressive(self.playerIndex)
				&& (simulation.getPlayer(self.playerIndex).getController() == CMapControl.COMPUTER);
		self.aggro.nextCallForHelpTick = simulation.getGameTurnTick()
				+ CTimer.wholeSteps(computer ? COMPUTER_CALL_FOR_HELP_INTERVAL : CALL_FOR_HELP_INTERVAL);
		final CGameplayConstants constants = simulation.getGameplayConstants();
		float radius;
		if (simulation.isNeutralAggressive(self.playerIndex)) {
			radius = constants.getCreepCallForHelp();
		}
		else if (computer) {
			radius = constants.getAICallForHelp();
		}
		else {
			radius = constants.getCallForHelp();
		}
		if (radius <= 0) {
			// 1.29 data has no AICallForHelp entry; its computer players are helped like users.
			radius = constants.getCallForHelp();
		}
		summonHelpers(self, simulation, attacker, radius);
		final JassAIEnvironment ai = simulation.getPlayer(self.playerIndex).getAiScript();
		if ((ai != null) && !ai.isPaused()) {
			ai.getController().onCallForHelp(self, attacker, radius);
		}
		callDefendingAllies(self, simulation, attacker, radius);
	}

	private static void callDefendingAllies(final CUnit self, final CSimulation simulation, final CUnit attacker,
			final float radius) {
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		for (final CPlayer other : simulation.getPlayers()) {
			final JassAIEnvironment ai = other.getAiScript();
			if ((ai != null) && (other != owner) && !ai.isPaused() && ai.getController().isDefendingAllies()
					&& owner.hasAlliance(other.getId(), CAllianceType.HELP_REQUEST)
					&& other.hasAlliance(self.playerIndex, CAllianceType.HELP_RESPONSE)) {
				ai.getController().onCallForHelp(self, attacker, radius);
			}
		}
	}

	/**
	 * Measured on 1.29: a creep that starts attacking (before any damage) brings its camp along at the same instant,
	 * each one acquiring the same target; every creep so brought in alerts in turn the idle creeps within
	 * {@link #CREEP_ALERT_RADIUS} of itself, and those call nobody. The caller alerts no creep outside its camp: of two
	 * idle creeps 600 to either side of it only the camp mate joins.
	 */
	static void alertCreeps(final CUnit self, final CSimulation simulation, final CUnit target) {
		if ((target == null) || !simulation.isNeutralAggressive(self.playerIndex)) {
			return;
		}
		if (self.aggro.creepCamp == null) {
			// Given to Neutral Hostile after it was made.
			joinCreepCamp(self, simulation);
			if (self.aggro.creepCamp == null) {
				return;
			}
		}
		final List<CUnit> joined = new ArrayList<>();
		final List<CUnit> members = self.aggro.creepCamp.members;
		for (int i = 0; i < members.size(); i++) {
			final CUnit mate = members.get(i);
			if (mate.isDead() || mate.isRemovedFromGame() || (mate.aggro.creepCamp != self.aggro.creepCamp)) {
				members.remove(i--);
			}
			else if ((mate != self) && (mate.playerIndex == self.playerIndex)) {
				mate.wakeUp(simulation);
				if (mate.answerAlert(simulation, target)) {
					joined.add(mate);
				}
			}
		}
		for (final CUnit mate : joined) {
			for (final CUnit neighbour : mate.helpersInRange(simulation, CUnit.CREEP_ALERT_RADIUS)) {
				neighbour.wakeUp(simulation);
				neighbour.answerAlert(simulation, target);
			}
		}
	}

	/**
	 * Measured on 1.29: a creep that dies to a hit brings its camp along as one that survives it does, the camp mates
	 * acquiring the killer within the step; a killer that is gone by then wakes nobody.
	 */
	static void alertCampOfKilled(final CUnit self, final CSimulation simulation, final CUnit source,
			final float damage) {
		if ((source == null) || (source == self) || (damage <= 0) || (attackBackAttack(self, simulation, source) == null)) {
			return;
		}
		// The camp answers at the step's end, so a killer a script removes in that step wakes nobody.
		simulation.runAfterStep(() -> {
			if (!source.isDead() && !source.isHidden() && !source.isRemovedFromGame()) {
				alertCreeps(self, simulation, source);
			}
		});
	}

	/**
	 * A purchase at a shop draws the idle Neutral Hostile units within the range, counted from the edge of the shop to theirs,
	 * onto the nearer of the bought unit and the buyer's unit.
	 */
	static void alertCreepsToPurchase(final CSimulation simulation, final float shopX, final float shopY,
			final float range, final CUnit target, final CUnit buyer) {
		if ((range <= 0) || (target == null)) {
			return;
		}
		final List<CUnit> creeps = new ArrayList<>();
		CUnit.callForHelpRect.set(shopX - range, shopY - range, range * 2, range * 2);
		simulation.getWorldCollision().enumUnitsInRect(CUnit.callForHelpRect, (creep) -> {
			if ((creep != target) && (creep != buyer) && simulation.isNeutralAggressive(creep.playerIndex) && !creep.isBuilding()
					&& !creep.isDead() && !creep.isHidden()
					&& (creep.distance(shopX, shopY) <= range)) {
				creeps.add(creep);
			}
			return false;
		});
		for (final CUnit creep : creeps) {
			creep.wakeUp(simulation);
			CUnit mark = target;
			if ((buyer != null) && !buyer.isDead() && !buyer.isHidden() && !buyer.isRemovedFromGame()
					&& (target.isDead() || target.isHidden() || (creep.distance(buyer.getX(),
							buyer.getY()) < creep.distance(target.getX(), target.getY())))) {
				mark = buyer;
			}
			creep.answerAlert(simulation, mark);
		}
	}

	static boolean answerAlert(final CUnit self, final CSimulation simulation, final CUnit target) {
		if (self.isDead() || self.isHidden() || target.isDead() || target.isHidden() || target.isRemovedFromGame()
				|| !(isIdleForAttack(self) || isReturningFromLostTarget(self))) {
			return false;
		}
		if (attackBack(self, simulation, target)) {
			self.fireAcquiredTargetEvents(simulation, target);
			return true;
		}
		return false;
	}

	/**
	 * Measured on 1.29: a new creep joins the camp of the nearest camp founder within {@link #CREEP_ALERT_RADIUS}
	 * (counted to its own edge, as for an alert), not of the nearest member, so of three creeps made in a row 600
	 * apart the third starts a camp of its own. A founder that dies or is removed hands the camp to its oldest
	 * living member, and the camp still answers together.
	 */
	static void joinCreepCamp(final CUnit self, final CSimulation simulation) {
		// Measured on 1.29: a hero made as a creep joins no camp, whatever its distance from the camp's founder.
		if (self.getHeroData() != null) {
			return;
		}
		final float collisionSize = self.unitType.getCollisionSize();
		final float reach = CUnit.CREEP_ALERT_RADIUS + collisionSize;
		final CUnit[] founder = { null };
		final double[] founderDistance = { Double.MAX_VALUE };
		CUnit.callForHelpRect.set(self.getX() - reach, self.getY() - reach, reach * 2, reach * 2);
		simulation.getWorldCollision().enumUnitsInRect(CUnit.callForHelpRect, (unit) -> {
			if ((unit != self) && (unit.playerIndex == self.playerIndex) && (unit.aggro.creepCamp != null)
					&& (unit.aggro.creepCamp.founder() == unit)) {
				final double unitDistance = self.distance(unit.getX(), unit.getY());
				if ((unitDistance <= CUnit.CREEP_ALERT_RADIUS) && ((unitDistance < founderDistance[0])
						|| ((unitDistance == founderDistance[0]) && (unit.getHandleId() < founder[0].getHandleId())))) {
					founder[0] = unit;
					founderDistance[0] = unitDistance;
				}
			}
			return false;
		});
		self.aggro.creepCamp = (founder[0] != null) ? founder[0].aggro.creepCamp : new CreepCamp();
		if (!self.aggro.creepCamp.members.contains(self)) {
			self.aggro.creepCamp.members.add(self);
		}
	}

	/**
	 * A unit joins a camp when it becomes a living creep, so also when it is given to Neutral Hostile or
	 * brought back, unless it was summoned, and leaves its camp when it goes to another player.
	 */
	static void updateCreepCamp(final CUnit self, final CSimulation simulation) {
		self.aggro.creepCamp = null;
		if (simulation.isNeutralAggressive(self.playerIndex) && !self.isDead() && !self.isBuilding()
				&& !self.death.animatedCorpse && !self.isUnitType(CUnitTypeJass.SUMMONED)) {
			joinCreepCamp(self, simulation);
		}
	}

	/**
	 * Idle units of this owner, and of players this owner asks for help who answer it, join against the attacker.
	 */
	static void summonHelpers(final CUnit self, final CSimulation simulation, final CUnit attacker, final float radius) {
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		final List<CUnit> helpers = worldCollision.beginFoundList();
		try {
			findHelpersInRange(self, simulation, radius, helpers);
			for (int i = 0, size = helpers.size(); i < size; i++) {
				final CUnit helper = helpers.get(i);
				helper.wakeUp(simulation);
				// Measured on 1.29: a unit that cannot attack by itself (Wind Walk) does not answer a call for help, once
				// it is invisible; before that it still does.
				if (!helper.auto.autoAttack && (helper.visibility.invisLevels > 0)) {
					continue;
				}
				if (helper.isIdleForAttack() || (helper.isFleeing() && helper.isCritter())) {
					helper.queueAttackBack(simulation, attacker, false, true);
				}
			}
		}
		finally {
			worldCollision.endFoundList(helpers);
		}
	}

	/** Bit n set for each player n (below the world's owner bits) whose units never answer the unit's call for help. */
	private static int ownersWithoutHelp(final CUnit self, final CSimulation simulation, final CPlayer owner) {
		int mask = 0;
		for (int i = 0, n = Math.min(simulation.getGameData().getMaxPlayers(),
				CWorldCollision.MAX_OWNER_MASK_BIT); i < n; i++) {
			if ((i != self.playerIndex) && !(owner.hasAlliance(i, CAllianceType.HELP_REQUEST)
					&& simulation.getPlayer(i).hasAlliance(self.playerIndex, CAllianceType.HELP_RESPONSE))) {
				mask |= 1 << i;
			}
		}
		return mask;
	}

	/**
	 * Living, shown units of this owner, and of players this owner asks for help who answer it, within the radius. The
	 * reach counts to the helper's edge, as the original's thresholds sit one Footman radius past the constant.
	 */
	static List<CUnit> helpersInRange(final CUnit self, final CSimulation simulation, final float radius) {
		final List<CUnit> helpers = new ArrayList<>();
		findHelpersInRange(self, simulation, radius, helpers);
		return helpers;
	}

	/** Fills an empty list. */
	private static void findHelpersInRange(final CUnit self, final CSimulation simulation, final float radius,
			final List<CUnit> helpers) {
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		CUnit.callForHelpRect.set(self.getX() - radius, self.getY() - radius, radius * 2, radius * 2);
		// The enemies of a fight, most of the units around, cannot help and are left out.
		simulation.getWorldCollision().collectUnitsInRect(CUnit.callForHelpRect,
				ownersWithoutHelp(self, simulation, owner), helpers);
		int count = 0;
		for (int i = 0, size = helpers.size(); i < size; i++) {
			final CUnit helper = helpers.get(i);
			if ((helper != self) && !helper.isDead() && !helper.isHidden()
					&& ((helper.playerIndex == self.playerIndex)
							|| (owner.hasAlliance(helper.playerIndex, CAllianceType.HELP_REQUEST)
									&& simulation.getPlayer(helper.playerIndex).hasAlliance(self.playerIndex,
											CAllianceType.HELP_RESPONSE)))
					&& ((helper.distance(self.getX(), self.getY()) - helper.unitType.getCollisionSize()) <= radius)) {
				helpers.set(count++, helper);
			}
		}
		helpers.subList(count, helpers.size()).clear();
	}

}
