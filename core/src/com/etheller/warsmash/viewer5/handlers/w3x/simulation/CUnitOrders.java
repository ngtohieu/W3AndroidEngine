package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.AITrace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CAbilityMirrorImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Issuing orders to a unit: the order queue, starting behaviors and ordering by id.
 */
final class CUnitOrders {
	private static final int MAX_PENDING_ORDERS = 500;

	private CUnitOrders() {
	}

	static void beginBehavior(final CUnit self, final CSimulation game, final CBehavior behavior) {
		beginBehavior(self, game, behavior, false);
	}

	static void beginBehavior(final CUnit self, final CSimulation game, final CBehavior behavior, boolean interrupted) {
		if (self.orders.currentBehavior != behavior) {
			final int lastBehaviorHighlightOrderId = self.orders.currentBehavior != null
					? self.orders.currentBehavior.getHighlightOrderId()
					: -1;
			if (self.orders.currentBehavior == null) {
				self.acquisition.firstIdleAcquireScanTick = game.getGameTurnTick()
						+ CUnitAcquisition.firstIdleAcquireScanDelay(game);
				self.acquisition.nextIdleAcquireScanTick = self.acquisition.firstIdleAcquireScanTick;
				CUnitAcquisition.startAutocastLooks(self, game, self.autocastAbility);
			} else {
				if (endsOrderedCastOrFight(self.orders.currentBehavior, behavior)) {
					CUnitAcquisition.restartAutocastLooks(self, game);
				}
				else if (self.orders.currentBehavior.isAutoOrder() && ((behavior == null) || !behavior.isAutoOrder())) {
					CUnitAcquisition.lookAtEndOfAutocast(self, game, self.orders.currentBehavior);
				}
				self.acquisition.nextIdleAcquireScanTick = Math.max(game.getGameTurnTick(),
						self.acquisition.idleLookHeldUntilTick);
			}
			boolean keepsAnimation = false;
			if (self.orders.currentBehavior != null) {
				keepsAnimation = !interrupted && (behavior == self.stopBehavior)
						&& self.orders.currentBehavior.leavesAnimation();
				final CBehavior ended = self.orders.currentBehavior;
				final COrder startedOrder = self.orders.lastStartedOrder;
				final CBehavior defaultBehavior = self.orders.defaultBehavior;
				final boolean walks = (behavior == self.moveBehavior) && (self.moveBehavior != null);
				final int walk = walks ? self.moveBehavior.getResetCount() : 0;
				final CRangedBehavior walkingFor = walks ? self.moveBehavior.getRangedBehavior()
						: behavior instanceof CRangedBehavior ? (CRangedBehavior) behavior : null;
				ended.end(game, interrupted);
				if (self.isDead() && (self.orders.currentBehavior != ended)) {
					return;
				}
				if ((behavior != null) && isOrderedAnew(self, ended, startedOrder)) {
					final boolean walkReplaced = walks && (self.moveBehavior.getResetCount() != walk);
					if (!interrupted || walkReplaced) {
						// What a script orders in the finish or endcast event comes after what the unit was about to go on
						// with. That never began, so it is not ended; a build pays back.
						if ((walkingFor != null) && ((self.orders.currentBehavior != behavior)
								|| (walkReplaced && (self.moveBehavior.getRangedBehavior() != walkingFor)))) {
							walkingFor.endMove(game, true);
						}
						return;
					}
					// The order that broke the action off is not over yet and goes on.
					self.orders.lastStartedOrder = startedOrder;
					self.setDefaultBehavior(defaultBehavior);
				}
				if (isStunned(self.orders.currentBehavior) && !isStunned(ended) && !isStunned(behavior)) {
					// Stunned in one of those events: it goes on after the stun.
					self.orders.interruptedBehavior = behavior;
					if (behavior != null) {
						behavior.begin(game);
					}
					return;
				}
			}

			self.fireBehaviorChangeEvent(game, behavior, false);

			self.orders.currentBehavior = behavior;

			if (self.orders.currentBehavior != null) {
				// All an idle unit does at its start is to stand.
				if (!keepsAnimation) {
					self.orders.currentBehavior.begin(game);
				}

				if (self.orders.currentBehavior.getHighlightOrderId() != lastBehaviorHighlightOrderId) {
					self.stateNotifier.ordersChanged();
				}
			}
		}
	}

	private static boolean isStunned(final CBehavior behavior) {
		return (behavior != null) && (behavior.getHighlightOrderId() == OrderIds.stunned);
	}

	/** Whether the events at the end of the behavior gave the unit an order that it began; placing it only takes its order. */
	private static boolean isOrderedAnew(final CUnit self, final CBehavior ended, final COrder startedOrder) {
		return !isStunned(self.orders.currentBehavior) && ((self.orders.currentBehavior != ended)
				|| ((self.orders.lastStartedOrder != null) && (self.orders.lastStartedOrder != startedOrder)));
	}

	private static boolean endsOrderedCastOrFight(final CBehavior ended, final CBehavior next) {
		if ((next != null) && next.isAutoOrder()) {
			return false;
		}
		if (CUnitUpdate.isFight(ended)) {
			return !CUnitUpdate.isFight(next);
		}
		return ((ended.getBehaviorCategory() == CBehaviorCategory.SPELL) || (ended instanceof AbstractCBehaviorRepair))
				&& !ended.isAutoOrder()
				&& !((next instanceof CBehaviorMove) && (((CBehaviorMove) next).getRangedBehavior() == ended));
	}

	/** What a computer player's unit was ordered, for the AI trace. */
	private static void traceAiOrder(final CUnit self, final CSimulation game, final COrder order, final boolean queue) {
		final CPlayer player = game.getPlayer(self.playerIndex);
		final JassAIEnvironment ai = player == null ? null : player.getAiScript();
		if (ai == null) {
			return;
		}
		int flags = (self.getHeroData() != null ? AITrace.FLAG_HERO : 0) | (queue ? AITrace.FLAG_QUEUED : 0);
		int targetHandle = 0;
		float x = Float.NaN;
		float y = Float.NaN;
		final AbilityTarget target = order.getTarget(game);
		if (target instanceof CUnit) {
			flags |= AITrace.FLAG_UNIT;
			targetHandle = ((CUnit) target).getHandleId();
		}
		else if (target != null) {
			flags |= AITrace.FLAG_POINT;
			x = target.getX();
			y = target.getY();
		}
		ai.getController().trace().order(game.getGameTurnTick(), self.getHandleId(), self.getTypeId().getValue(),
				order.getOrderId(), flags, targetHandle, x, y);
	}

	static void order(final CUnit self, final CSimulation game, final COrder order, final boolean queue) {
		order(self, game, order, queue, false);
	}

	static void order(final CUnit self, final CSimulation game, final COrder order, final boolean queue, final boolean autoOrder) {
		if (self.isDead() || CAbilityMirrorImage.isHidingCaster(self)) {
			return;
		}
		if (CAbilityMirrorImage.isTellingEnd(self)) {
			if (!queue && (order != null)) {
				self.orders.lastStartedOrder = order;
				order.fireEvents(game, self);
			}
			return;
		}
		if (self.isChannelOrdersLocked() && !autoOrder && ((order == null) || (order.getOrderId() == OrderIds.stop))) {
			return;
		}
		if (self.isScriptPaused() && !autoOrder && ((order instanceof COrderTargetPoint) || (order instanceof COrderTargetWidget))) {
			return;
		}
		if (!queue) {
			self.adoptOrderAlias();
			self.aggro.workLeftInFlight = null;
		}
		if (!autoOrder && (order != null)) {
			traceAiOrder(self, game, order, queue);
			if (!queue) {
				self.orders.orderNumber = game.nextOrderNumber();
			}
		}
		if (!queue && ((order == null) || (order.getOrderId() == OrderIds.stop))) {
			self.haltStep(game);
			// Measured on 1.29: a stop makes a worker forget its harvest cycle; a later return delivers once and idles.
			final CAbilityHarvest harvest = self.getFirstAbilityOfType(CAbilityHarvest.class);
			if (harvest != null) {
				harvest.setCycleForgotten(true);
			}
			if (!autoOrder) {
				game.getHarmfulAreas().onStopped(self);
			}
		}
		if (!queue && !autoOrder && (order != null) && (order.getOrderId() == OrderIds.holdposition)) {
			// Measured: a hold position given to a unit on its way out ends the run like a stop does, with no walk back.
			game.getHarmfulAreas().onStopped(self);
		}
		final boolean wasPostFight = self.aggro.postFight;
		final int wasGuardReturn = self.aggro.guardReturn;
		if (!autoOrder && !self.aggro.guarding) {
			self.aggro.postFight = false;
			self.aggro.postLeft = false;
			self.aggro.guardReturn = CUnit.GUARD_RETURN_NONE;
		}

		if (order != null) {
			final CAbility ability = game.getAbility(order.getAbilityHandleId());

			if (ability != null) {
				if (!self.getAbilities().contains(ability)) {
					// not allowed to use ability of other unit...
					return;
				}
				final boolean eventsFirst = ability.firesOrderEventsBeforeQueueCheck(order.getOrderId());
				if (eventsFirst) {
					order.fireEvents(game, self);
					if (self.hasLost(ability)) {
						return;
					}
				}
				// Allow the ability to response to the order without actually placing itself in
				// the queue, nor modifying (interrupting) the queue.
				if (!ability.checkBeforeQueue(game, self, order.getPlayerIndex(), order.getOrderId(), autoOrder, order.getTarget(game))) {
					// TODO is this a possible bug vector that the network request doesn't
					// checkCanUse like the UI before checkBeforeQueue is called??
					// Measured on 1.29: an instant spell cast in the middle of a fight the unit took up by itself does not
					// end it, but the spot the unit goes back to afterwards is where it cast.
					if (wasPostFight && !autoOrder && !self.aggro.guarding && self.aggro.postSet) {
						self.aggro.postFight = true;
						self.aggro.guardReturn = wasGuardReturn;
						self.aggro.guardX = self.getX();
						self.aggro.guardY = self.getY();
					}
					if (!eventsFirst) {
						order.fireEvents(game, self);
					}
					self.stateNotifier.ordersChanged();
					return;
				}
			}
		}

		if ((self.orders.lastStartedOrder != null) && self.orders.orderQueue.isEmpty()
				&& self.orders.lastStartedOrder.equals(order)
				&& (self.orders.lastStartedOrder.getOrderId() == OrderIds.smart)) {
			// I skip your spammed move orders, TODO this will probably break some repeat
			// attack order or something later
			return;
		}
		if (queue && ((self.orders.orderQueue.size() > MAX_PENDING_ORDERS)
				|| ((self.patrolBehavior != null) && (self.orders.defaultBehavior == self.patrolBehavior)
						&& (self.patrolBehavior.getPointCount() > MAX_PENDING_ORDERS)))
				&& (self.orders.currentBehavior != self.stopBehavior)
				&& (self.orders.currentBehavior != self.holdPositionBehavior)) {
			// A unit holding more than this many pending orders refuses another one.
			return;
		}
		if (!queue && (!self.orders.acceptingOrders
				|| ((self.orders.currentBehavior != null) && !self.orders.currentBehavior.interruptable()))) {
			for (final COrder queuedOrder : self.orders.orderQueue) {
				if (queuedOrder != null) {
					final int abilityHandleId = queuedOrder.getAbilityHandleId();
					final CAbility ability = game.getAbility(abilityHandleId);
					if (ability != null) {
						ability.onCancelFromQueue(game, self, queuedOrder.getPlayerIndex(), queuedOrder.getOrderId());
					}
				}
			}
			self.orders.orderQueue.clear();
			self.orders.orderQueue.add(order);
			// Measured on 1.29: an order given to a stunned unit (a stop, a move, or the idle of an owner change)
			// is what it does when the stun ends; the order the stun interrupted is dropped.
			dropInterruptedOrder(self, game);
			self.stateNotifier.ordersChanged();
			self.stateNotifier.waypointsChanged();
		} else if (queue && (self.orders.currentBehavior != self.stopBehavior)
				&& (self.orders.currentBehavior != self.holdPositionBehavior)) {
			// no order is the end of all orders (a stop or a hold position given with the queue key)
			if ((order != null) && (order.getOrderId() == OrderIds.patrol)) {
				if (self.orders.defaultBehavior == self.patrolBehavior) {
					final AbilityTarget patrolTarget = order.getTarget(game);
					// The target may have left the game since the order was given, which is then no order, as in begin.
					if (patrolTarget != null) {
						self.patrolBehavior.addPatrolPoint(patrolTarget);
					}
				} else {
					self.orders.orderQueue.add(order);
				}
			} else {
				self.orders.orderQueue.add(order);
			}
			self.stateNotifier.waypointsChanged();
		} else {
			// Measured (1.29): an order makes the unit look at once, but not before a new unit's first look.
			self.acquisition.nextIdleAcquireScanTick = Math.max(game.getGameTurnTick(),
					self.acquisition.firstIdleAcquireScanTick);
			self.acquisition.idleLookHeldUntilTick = 0;
			self.acquisition.unreachableUnits = null;
			if ((order != null)
					&& ((order.getOrderId() == OrderIds.attack) || (order.getOrderId() == OrderIds.smart)
							|| (order.getOrderId() == OrderIds.attackonce))) {
				final AbilityTarget orderTarget = order.getTarget(game);
				final CUnit orderTargetUnit = (orderTarget != null) ? orderTarget.visit(AbilityTargetVisitor.UNIT)
						: null;
				if (orderTargetUnit != null) {
					orderTargetUnit.onAttackOrdered(game, self);
					if (!autoOrder) {
						armCreepCastOpening(self, game);
					}
				}
			}
			if (((self.orders.currentBehavior == null) || (self.orders.currentBehavior == self.stopBehavior))
					&& ((order == null) || (order.getOrderId() == OrderIds.stop)
							|| (order.getOrderId() == OrderIds.holdposition) || (order.getOrderId() == OrderIds.move)
							|| (order.getOrderId() == OrderIds.smart))) {
				// Measured (1.29): an idle unit that stands over others is placed free of them when it takes the order.
				CUnitPlacement.separateFromOverlapping(self, game);
			}
			self.setDefaultBehavior(self.stopBehavior);
			final boolean walking = (self.moveBehavior != null) && (self.orders.currentBehavior == self.moveBehavior);
			final CRangedBehavior walkingFor = walking ? self.moveBehavior.getRangedBehavior() : null;
			final int moveResets = walking ? self.moveBehavior.getResetCount() : 0;
			final CBehavior before = self.orders.currentBehavior;
			final CBehavior nextBehavior = beginOrder(self, game, order);
			if (walking && (self.moveBehavior.getResetCount() != moveResets)) {
				// The new order took over the move the unit was on (one move behaviour per unit), so it is never
				// ended; the behaviour it was walking for still has to learn it was interrupted (a build pays back).
				if ((walkingFor != null) && (self.moveBehavior.getRangedBehavior() != walkingFor)) {
					walkingFor.endMove(game, true);
				}
				// Ending that move below must not tell the new order it was interrupted: a build order whose site is
				// already in reach would pay its cost back before it starts.
				if (nextBehavior != self.moveBehavior) {
					self.moveBehavior.takenOver();
				}
			}
			beginBehavior(self, game, underStun(self, game, before, nextBehavior, true), true);
			for (final COrder queuedOrder : self.orders.orderQueue) {
				if (queuedOrder != null) {
					final int abilityHandleId = queuedOrder.getAbilityHandleId();
					final CAbility ability = game.getAbility(abilityHandleId);
					if (ability != null) {
						ability.onCancelFromQueue(game, self, queuedOrder.getPlayerIndex(), queuedOrder.getOrderId());
					}
				}
			}
			self.orders.orderQueue.clear();
			self.stateNotifier.ordersChanged();
			self.stateNotifier.waypointsChanged();
			startCastInOrder(self, game, nextBehavior);
		}
	}

	/** Drops the orders waiting behind the one the unit is on; the ability of each learns it was cancelled. */
	static void clearQueuedOrders(final CUnit self, final CSimulation game) {
		if (self.orders.orderQueue.isEmpty()) {
			return;
		}
		for (final COrder queuedOrder : new java.util.ArrayList<>(self.orders.orderQueue)) {
			if (queuedOrder != null) {
				final CAbility ability = game.getAbility(queuedOrder.getAbilityHandleId());
				if (ability != null) {
					ability.onCancelFromQueue(game, self, queuedOrder.getPlayerIndex(), queuedOrder.getOrderId());
				}
			}
		}
		self.orders.orderQueue.clear();
		self.stateNotifier.ordersChanged();
		self.stateNotifier.waypointsChanged();
	}

	/**
	 * Measured on 1.29: a creep sent to attack after its first moments thinks of its opening spell (Ensnare) at the
	 * next beat of 0.5 s of its age, at once when the order comes on one; the beats run from its creation or wake.
	 */
	private static void armCreepCastOpening(final CUnit self, final CSimulation game) {
		final CUnitAcquisitionState state = self.acquisition;
		final int tick = game.getGameTurnTick();
		if (!game.castsCreepSpells(self.playerIndex) || (state.creepCastOpeningTick == Integer.MIN_VALUE)
				|| (!state.creepCastOpened && (state.creepCastOpeningTick >= tick))) {
			return;
		}
		if (state.creepCastBeatOrigin == Integer.MIN_VALUE) {
			state.creepCastBeatOrigin = state.creepCastOpeningTick + 1;
		}
		final int beat = CCreepCastAbility.OPENING_CAST_BEAT_TICKS;
		state.creepCastOpeningTick = state.creepCastBeatOrigin
				+ (Math.floorDiv((tick - state.creepCastBeatOrigin) + (beat - 1), beat) * beat);
		state.creepCastOpened = false;
	}

	/**
	 * Measured on 1.29: a cast that needs no turn starts inside the order call (its channel event fires before the
	 * order returns), and one that turns counts its turn ticks from the order's own time, not from the next step.
	 */
	static void startCastInOrder(final CUnit self, final CSimulation game, final CBehavior behavior) {
		if (self.isDead() || self.paused || self.production.constructing || (self.orders.currentBehavior != behavior)
				|| !((behavior instanceof CBehaviorTargetSpellBase) || (behavior instanceof CBehaviorNoTargetSpellBase)
						|| (behavior instanceof CBehaviorAbilityBuilderNoTarget)
						|| (behavior instanceof CBehaviorAbilityBuilderBase))) {
			return;
		}
		final CBehavior next = behavior.update(game);
		if ((next != behavior) && (self.orders.currentBehavior == behavior)) {
			beginBehavior(self, game, next);
		}
	}

	static boolean order(final CUnit self, final CSimulation simulation, final int orderId, final AbilityTarget target) {
		return order(self, simulation, orderId, target, false);
	}

	static boolean order(final CUnit self, final CSimulation simulation, final int orderId, final AbilityTarget target,
			final boolean autoOrder) {
		if (orderId == OrderIds.stop) {
			order(self, simulation, new COrderNoTarget(self.playerIndex, 0, orderId, false), false, autoOrder);
			return true;
		}
		final CAbility ability = abilityFor(self, simulation, orderId, target, autoOrder);
		if (ability == null) {
			return false;
		}
		order(self, simulation, orderFor(self, ability, orderId, target, false, autoOrder), false, autoOrder);
		return true;
	}

	/**
	 * An order the unit's own ability gives it: carried out like the first id, told and shown as the second.
	 */
	static boolean orderShownAs(final CUnit self, final CSimulation simulation, final int orderId, final int shownId,
			final AbilityTarget target) {
		final CAbility ability = abilityFor(self, simulation, orderId, target, false);
		if (ability == null) {
			return false;
		}
		order(self, simulation, orderFor(self, ability, shownId, target, false, true), false, false);
		return true;
	}

	private static COrder orderFor(final CUnit self, final CAbility ability, final int orderId, final AbilityTarget target,
			final boolean queued, final boolean autoOrder) {
		if (target == null) {
			return new COrderNoTarget(self.playerIndex, ability.getHandleId(), orderId, queued, autoOrder);
		}
		if (target instanceof AbilityPointTarget) {
			return new COrderTargetPoint(self.playerIndex, ability.getHandleId(), orderId, (AbilityPointTarget) target, queued,
					autoOrder);
		}
		return new COrderTargetWidget(self.playerIndex, ability.getHandleId(), orderId, ((CWidget) target).getHandleId(),
				queued, autoOrder);
	}

	/** The first ability of the unit that takes the order for the target, null for none. */
	static CAbility abilityFor(final CUnit self, final CSimulation simulation, final int orderId, final AbilityTarget target,
			final boolean autoOrder) {
		if (self.removedFromGame || self.isLoaded() || CAbilityMirrorImage.isHidingCaster(self)
				|| (self.isScriptPaused() && !autoOrder && (target != null))) {
			return null;
		}
		for (final CAbility ability : self.abilities) {
			if (simulation.getAbility(ability.getHandleId()) != ability) {
				continue;
			}
			final BooleanAbilityActivationReceiver activationReceiver = new BooleanAbilityActivationReceiver();
			ability.checkCanUse(simulation, self, self.playerIndex, orderId, false, activationReceiver);
			if (!activationReceiver.isOk()) {
				continue;
			}
			final boolean targetable;
			if (target == null) {
				final BooleanAbilityTargetCheckReceiver<Void> receiver = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTargetNoTarget(simulation, self, self.playerIndex, orderId, autoOrder, receiver);
				targetable = receiver.isTargetable();
			}
			else if (target instanceof AbilityPointTarget) {
				final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> receiver = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTarget(simulation, self, self.playerIndex, orderId, autoOrder, (AbilityPointTarget) target,
						receiver);
				targetable = receiver.isTargetable();
			}
			else {
				final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTarget(simulation, self, self.playerIndex, orderId, autoOrder, (CWidget) target, receiver);
				targetable = receiver.isTargetable();
			}
			if (targetable) {
				return ability;
			}
		}
		return null;
	}

	/**
	 * Begins an order whose ability the unit no longer has, a morph having replaced it, with the ability that takes the
	 * order now. It stands in for the order itself: those waiting behind it stay.
	 */
	static CBehavior beginWithPresentAbility(final CUnit self, final CSimulation game, final COrder order,
			final AbilityTarget target, final boolean autoOrder) {
		final int orderId = order.getOrderId();
		final CAbility ability = orderId == OrderIds.stop ? null : abilityFor(self, game, orderId, target, autoOrder);
		if ((ability == null) && (orderId != OrderIds.stop)) {
			game.getCommandErrorListener().showInterfaceError(self.getPlayerIndex(), "NOTEXTERN: No such ability");
			return self.pollNextOrderBehavior(game);
		}
		final COrder present = ability == null ? new COrderNoTarget(self.playerIndex, 0, orderId, order.isQueued())
				: orderFor(self, ability, orderId, target, order.isQueued(), autoOrder);
		if (ability != null) {
			final boolean eventsFirst = ability.firesOrderEventsBeforeQueueCheck(orderId);
			if (eventsFirst) {
				present.fireEvents(game, self);
			}
			if (!ability.checkBeforeQueue(game, self, present.getPlayerIndex(), orderId, false, target)) {
				if (!eventsFirst) {
					present.fireEvents(game, self);
				}
				self.stateNotifier.ordersChanged();
				return self.pollNextOrderBehavior(game);
			}
		}
		self.orders.lastStartedOrder = present;
		return present.begin(game, self);
	}

	/**
	 * After the events of an order that begins: whether the unit is still there to carry it out with the ability. An
	 * order a script gave in them is over, and nothing of it stays behind for this one.
	 */
	static boolean goesOnWithOrder(final CUnit self, final COrder order, final CAbility ability) {
		if (self.hasLost(ability)) {
			return false;
		}
		if (self.orders.lastStartedOrder != order) {
			self.orders.lastStartedOrder = order;
			self.setDefaultBehavior(self.stopBehavior);
		}
		return true;
	}

	static CBehavior beginOrder(final CUnit self, final CSimulation game, final COrder order) {
		self.orders.lastStartedOrder = order;
		CBehavior nextBehavior;
		if (order != null) {
			self.aggro.castInOwnFight = false;
			nextBehavior = order.begin(game, self);
			if ((nextBehavior == null) && !self.isDead()) {
				// An order done at once (a cancel, a training): the unit idles after it.
				nextBehavior = self.orders.defaultBehavior;
			}
		} else {
			nextBehavior = self.orders.defaultBehavior;
		}
		return nextBehavior;
	}

	/** Ends the order a stun interrupted, if there is one. */
	static boolean dropInterruptedOrder(final CUnit self, final CSimulation game) {
		final CBehavior dropped = self.orders.interruptedBehavior;
		if (dropped == null) {
			return false;
		}
		self.orders.interruptedBehavior = null;
		self.orders.interruptedDefaultBehavior = self.stopBehavior;
		dropped.end(game, true);
		return true;
	}

	/**
	 * What a unit does after its behavior was about to change from before to next. A script of the events on the way
	 * there may have killed it, and then it does nothing, or stunned it: then next begins under the stun, as if the
	 * stun had come a moment later.
	 */
	static CBehavior underStun(final CUnit self, final CSimulation game, final CBehavior before, final CBehavior next,
			final boolean interrupted) {
		final CBehavior stun = self.orders.currentBehavior;
		if (stun == next) {
			return next;
		}
		if (self.isDead()) {
			return stun == before ? next : null;
		}
		if ((stun == null) || (stun.getHighlightOrderId() != OrderIds.stunned) || !self.isStunnedBySpell()) {
			return next;
		}
		if (stun != before) {
			final CBehavior held = self.orders.interruptedBehavior;
			if ((next == before) && (held != before)) {
				// An order given under the stun has ended it already, and is what the unit does after the stun.
				return stun;
			}
			// Not before itself: an order given in the same events may have ended it.
			self.orders.currentBehavior = held;
		}
		self.orders.interruptedBehavior = null;
		if (self.orders.defaultBehavior == stun) {
			self.orders.defaultBehavior = self.orders.interruptedDefaultBehavior;
		}
		beginBehavior(self, game, next, interrupted);
		self.orders.interruptedBehavior = self.orders.currentBehavior;
		self.orders.interruptedDefaultBehavior = self.orders.defaultBehavior;
		self.orders.currentBehavior = stun;
		self.orders.defaultBehavior = stun;
		return stun;
	}

	/**
	 * Ends the order the unit is on, also one a stun interrupted; the orders waiting after it stay. A unit that holds its
	 * position goes on holding it (measured on 1.29 at the end of Hex).
	 */
	static void endCurrentOrder(final CUnit self, final CSimulation game) {
		if (self.isDead()) {
			return;
		}
		final CBehavior hold = self.holdPositionBehavior;
		if (self.orders.interruptedBehavior != null) {
			final boolean holds = (hold != null) && (self.orders.interruptedDefaultBehavior == hold);
			dropInterruptedOrder(self, game);
			if (holds) {
				self.orders.interruptedDefaultBehavior = hold;
			}
			self.stateNotifier.ordersChanged();
		}
		else if ((self.orders.currentBehavior != null) && self.orders.currentBehavior.interruptable()) {
			if ((hold == null) || (self.orders.defaultBehavior != hold)) {
				self.setDefaultBehavior(self.stopBehavior);
			}
			self.performDefaultBehavior(game);
		}
	}

	static CBehavior pollNextOrderBehavior(final CUnit self, final CSimulation game) {
		if (self.orders.defaultBehavior != self.stopBehavior) {
			// kind of a stupid hack, meant to align in feel with some behaviors that were
			// observed on War3
			return self.orders.defaultBehavior;
		}
		if (self.orders.interruptedBehavior != null) {
			return self.orders.interruptedBehavior;
		}
		final COrder order = self.orders.orderQueue.poll();
		final CBehavior before = self.orders.currentBehavior;
		final CBehavior nextOrderBehavior = underStun(self, game, before, beginOrder(self, game, order), false);
		self.stateNotifier.waypointsChanged();
		return nextOrderBehavior;
	}

	static final class UseAbilityOnTargetByIdVisitor implements AbilityTargetVisitor<Void> {
		static final UseAbilityOnTargetByIdVisitor INSTANCE = new UseAbilityOnTargetByIdVisitor();
		CSimulation game;
		CUnit trainedUnit;
		int playerIndex;
		int rallyOrderId;

		UseAbilityOnTargetByIdVisitor reset(final CSimulation game, final CUnit trainedUnit,
				final int playerIndex, final int rallyOrderId) {
			this.game = game;
			this.trainedUnit = trainedUnit;
			this.playerIndex = playerIndex;
			this.rallyOrderId = rallyOrderId;
			return this;
		}

		@Override
		public Void accept(final AbilityPointTarget target) {
			CAbility abilityToUse = null;
			for (final CAbility ability : this.trainedUnit.getAbilities()) {
				final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
				ability.checkCanUse(this.game, this.trainedUnit, this.playerIndex, this.rallyOrderId, false,
						activation);
				if (activation.isOk()) {
					final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> targetCheckReceiver = new BooleanAbilityTargetCheckReceiver<AbilityPointTarget>();
					ability.checkCanTarget(this.game, this.trainedUnit, this.playerIndex, this.rallyOrderId, false, target,
							targetCheckReceiver);
					if (targetCheckReceiver.isTargetable()) {
						abilityToUse = ability;
					}
				}
			}
			if (abilityToUse != null) {
				this.trainedUnit.order(this.game, new COrderTargetPoint(this.playerIndex, abilityToUse.getHandleId(),
						this.rallyOrderId, target, false), false);
			}
			return null;
		}

		@Override
		public Void accept(final CUnit targetUnit) {
			return acceptWidget(this.game, this.trainedUnit, this.rallyOrderId, targetUnit);
		}

		Void acceptWidget(final CSimulation game, final CUnit trainedUnit, final int rallyOrderId,
				final CWidget target) {
			CAbility abilityToUse = null;
			for (final CAbility ability : trainedUnit.getAbilities()) {
				final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
				ability.checkCanUse(game, trainedUnit, this.playerIndex, rallyOrderId, false, activation);
				if (activation.isOk()) {
					final BooleanAbilityTargetCheckReceiver<CWidget> targetCheckReceiver = new BooleanAbilityTargetCheckReceiver<CWidget>();
					ability.checkCanTarget(game, trainedUnit, this.playerIndex, rallyOrderId, false, target, targetCheckReceiver);
					if (targetCheckReceiver.isTargetable()) {
						abilityToUse = ability;
					}
				}
			}
			if (abilityToUse != null) {
				trainedUnit.order(game, new COrderTargetWidget(this.playerIndex, abilityToUse.getHandleId(),
						rallyOrderId, target.getHandleId(), false), false);
			}
			return null;
		}

		@Override
		public Void accept(final CDestructable target) {
			return acceptWidget(this.game, this.trainedUnit, this.rallyOrderId, target);
		}

		@Override
		public Void accept(final CItem target) {
			return acceptWidget(this.game, this.trainedUnit, this.rallyOrderId, target);
		}
	}

	/**
	 * An ability that owned these behaviors left the unit: a unit busy with one of them (or walking for one) stops,
	 * and one that would return to one of them by default returns to stop instead.
	 */
	static void releaseBehaviors(final CUnit self, final CSimulation game, final CBehavior... released) {
		boolean busy = false;
		for (final CBehavior behavior : released) {
			if (behavior == null) {
				continue;
			}
			if (self.orders.defaultBehavior == behavior) {
				self.orders.defaultBehavior = self.stopBehavior;
			}
			if ((self.orders.currentBehavior == behavior) || ((self.orders.currentBehavior == self.moveBehavior)
					&& (self.moveBehavior != null) && (self.moveBehavior.getRangedBehavior() == behavior))) {
				busy = true;
			}
		}
		if (busy) {
			// The order the unit was on ends with the behavior; the next queued order, if any, takes over.
			CBehavior next = pollNextOrderBehavior(self, game);
			for (final CBehavior behavior : released) {
				if ((behavior != null) && (behavior == next)) {
					next = self.orders.defaultBehavior;
				}
			}
			beginBehavior(self, game, next, true);
		}
	}
}
