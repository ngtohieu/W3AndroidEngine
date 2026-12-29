package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.OrientationInterpolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.PendingRegionEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.StateListenerUpdate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitOrders.UseAbilityOnTargetByIdVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorFinishTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.CPausedTickingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * The unit's step: regeneration, behavior ticks, timed life, drawn facing and natural sleep.
 */
final class CUnitUpdate {
	private CUnitUpdate() {
	}

	/** The unit attacks, or walks to the target of its attack (1.29 looks for autocast targets on the walk too). */
	private static boolean isInFight(final CUnit self) {
		return isFight(self.orders.currentBehavior);
	}

	/** Measured on 1.29: a unit in a fight with the target of an attack order casts nothing by itself. */
	private static boolean isOrderedOntoItsTarget(final CUnit self) {
		final COrder order = self.orders.lastStartedOrder;
		return (order instanceof COrderTargetWidget)
				&& ((order.getOrderId() == OrderIds.attack) || (order.getOrderId() == OrderIds.attackonce)
						|| (order.getOrderId() == OrderIds.smart))
				&& !self.aggro.postFight;
	}

	static boolean isFight(final CBehavior current) {
		return (current instanceof CBehaviorAttack)
				|| ((current instanceof CBehaviorMove) && (((CBehaviorMove) current).getRangedBehavior() instanceof CBehaviorAttack));
	}

	static final double DRAWN_FACING_TICK = 0.03;

	/** The game clock is counted in tenths of a millisecond: float timer expiries that drift under it still read as their own time. */
	static final double DRAWN_FACING_TIME_RESOLUTION = 1e-4;

	static final float DRAWN_FACING_SNAP = 0.1f;
	/**
	 * How long a dead illusion, unseen already, is still a dead unit to scripts before it is gone. Measured on 1.29: at
	 * least this long.
	 */
	private static final float DEAD_ILLUSION_TIME = 2.4f;

	static int drawnFacingTick(final double time) {
		return (int) StrictMath.floor((StrictMath.rint(time / DRAWN_FACING_TIME_RESOLUTION)
				* (DRAWN_FACING_TIME_RESOLUTION / DRAWN_FACING_TICK)) + 1e-6);
	}

	/** What the drawn facing is at the tick, without turning it on. */
	static float drawnFacingAt(final CUnit self, final int tick) {
		final float facing = self.stats.drawnFacing;
		final float velocity = self.stats.drawnTurnVelocity;
		final int facingTick = self.stats.drawnFacingTick;
		updateDrawnFacing(self, tick);
		final float now = self.stats.drawnFacing;
		self.stats.drawnFacing = facing;
		self.stats.drawnTurnVelocity = velocity;
		self.stats.drawnFacingTick = facingTick;
		return now;
	}

	static void updateDrawnFacing(final CUnit self, final int tick) {
		if (Float.isNaN(self.stats.drawnFacing) || (self.stats.drawnFacingTick == Integer.MIN_VALUE)) {
			if (Float.isNaN(self.stats.drawnFacing)) {
				self.stats.drawnFacing = self.facing;
			}
			self.stats.drawnFacingTick = tick;
			return;
		}
		if (tick <= self.stats.drawnFacingTick) {
			return;
		}
		int ticks = tick - self.stats.drawnFacingTick;
		self.stats.drawnFacingTick = tick;
		final int row = self.unitType.getOrientationInterpolation();
		final OrientationInterpolation turn = OrientationInterpolation.VALUES[(row < 0)
				|| (row >= OrientationInterpolation.VALUES.length) ? 0 : row];
		while ((ticks-- > 0) && ((self.stats.drawnFacing != self.facing) || (self.stats.drawnTurnVelocity != 0))) {
			float delta = self.facing - self.stats.drawnFacing;
			if (delta < -180) {
				delta += 360;
			}
			if (delta > 180) {
				delta -= 360;
			}
			self.stats.drawnTurnVelocity = turn.nextVelocity(self.stats.drawnTurnVelocity, delta);
			final float step = (float) StrictMath.toDegrees(self.stats.drawnTurnVelocity);
			if ((Math.abs(delta) <= Math.abs(step)) || (Math.abs(delta) < DRAWN_FACING_SNAP)) {
				self.stats.drawnFacing = self.facing;
				self.stats.drawnTurnVelocity = 0;
			}
			else {
				self.stats.drawnFacing = (((self.stats.drawnFacing + step) % 360) + 360) % 360;
			}
		}
	}

	/** Fires the enter and leave events a unit has waiting. */
	static void deliverRegionEvents(final CUnit self, final CSimulation game) {
		if ((self.pendingRegionEvents == null) || self.pendingRegionEvents.isEmpty()) {
			return;
		}
		final List<PendingRegionEvent> events = self.pendingRegionEvents;
		self.pendingRegionEvents = null;
		for (final PendingRegionEvent event : events) {
			if (event.enter) {
				game.getRegionManager().onUnitEnterRegion(self, event.region, event.triggers);
			}
			else {
				game.getRegionManager().onUnitLeaveRegion(self, event.region);
			}
		}
	}

	/**
	 * Updates one tick of simulation logic and return true if it's time to remove
	 * this unit from the game.
	 */
	static boolean update(final CUnit self, final CSimulation game) {
		if (self.isRemovalPending()) {
			// Removed since the last step: it answers no hit of that step any more.
			return false;
		}
		if (!self.stateListenersUpdates.isEmpty()) {
			for (final StateListenerUpdate update : self.stateListenersUpdates) {
				switch (update.getUpdateType()) {
				case ADD:
					self.stateNotifier.subscribe(update.listener);
					break;
				case REMOVE:
					self.stateNotifier.unsubscribe(update.listener);
					break;
				}
			}
			self.stateListenersUpdates.clear();
		}
		updateDrawnFacing(self, game.getDrawnFacingTick());
		if (self.attackBehavior != null) {
			self.attackBehavior.followAttackSpeed(game);
		}
		if ((self.pendingRegionEvents != null) && !self.pendingRegionEvents.isEmpty()) {
			deliverRegionEvents(self, game);
		}
		// Mana regeneration and stat changes write the fields directly; they reach the state events here. Measured: the
		// original writes a dying unit's life once more a moment after its death.
		CUnitStats.checkStateEvents(self, false);
		CUnitStats.holdFadeWhilePaused(self, game);
		if (self.formEndTimer != null) {
			self.formEndTimer.hold(game, self.paused || self.isUnitType(CUnitTypeJass.POLYMORPHED));
		}
		if (self.isDead() && !self.death.corpse && (game.getGameTurnTick() == (self.death.deathTurnTick + 1))) {
			CUnitStats.checkStateEvents(self, true);
		}
		self.aggro.spellMissileSource = null;
		if ((self.aggro.pendingSpellAnswerSource != null) && !self.isDead()) {
			CUnitAggro.resolveSpellAnswer(self, game);
		}
		if ((self.aggro.pendingFlightSource != null) && !self.isDead()) {
			CUnitFlight.resolve(self, game);
		}
		if ((self.aggro.workLeftInFlight != null) && !self.isDead()) {
			CUnitFlight.goBackToWork(self, game);
		}
		if ((self.aggro.pendingAttackBackSource != null) && !self.isDead()) {
			CUnitAggro.resolveAttackBack(self, game);
		}
		if (self.aggro.guarding && !self.isDead()) {
			CUnitAggro.updateGuard(self, game);
			updateNightSleep(self, game);
		}
		else if (!self.isDead()) {
			CUnitAggro.updatePost(self, game);
			if (self.acquisition.naturalSleep != null) {
				// Its guard place was taken away in its sleep; it wakes when the night is over all the same.
				checkMaySleep(self, game);
			}
		}
		if (self.isDead()) {
			CUnitStats.endNewUnitRegen(self);
			if (self.illusionState.illusion && self.isExplodesOnDeath() && !self.death.falseDeath) {
				return game.getGameTurnTick() > (self.death.deathTurnTick + CTimer.wholeSteps(DEAD_ILLUSION_TIME));
			}
			for (int i = self.abilities.size() - 1; i >= 0; i--) {
				if (i < self.abilities.size()) {
					self.abilities.get(i).onTickWhileDead(game, self);
				}
			}
			if (!self.death.falseDeath) {
				final int gameTurnTick = game.getGameTurnTick();
				if (!self.death.corpse) {
					if ((self.placement.collisionRectangle != null) && !CWorldCollision.isInDeadTrees(self)) {
						// Moved this here because doing it on "kill" was able to happen in some cases
						// while also iterating over the units that are in the collision system, and
						// then it hit the "writing while iterating" problem.
						game.getWorldCollision().removeUnit(self);
						// Measured: the original raises or resurrects a unit one second after it dies, during
						// its death animation, so the corpse can be used from the moment of death.
						if (self.isRaisable() && self.isDecays() && !self.unitType.isHero() && !self.isHidden()) {
							self.death.freshCorpse = true;
							game.getWorldCollision().addUnit(self);
						}
						else if (!self.isHidden()) {
							game.getWorldCollision().addUnit(self);
						}
					}
					if (gameTurnTick > (self.death.deathTurnTick
							+ CTimer.wholeSteps(self.getDeathTime()))) {
						self.death.corpse = true;
						if (!self.isRaisable()) {
							self.death.boneCorpse = true;
							// start final phase immediately for "cant raise" case
						}
						if (!self.unitType.isHero()) {
							// Measured: a mine raised on top of a gold mine (the Haunted Gold Mine) leaves no ruin;
							// it is gone when its death animation ends, where other buildings decay. So is a unit that can blow
							// itself up (a Clockwerk Goblin), whatever killed it, where another machine (a Steam Tank) decays.
							if (!self.isDecays() || (self.getFirstAbilityOfType(CAbilityOverlayedMine.class) != null)
									|| (self.getFirstAbilityOfType(CAbilityKaboom.class) != null)) {
								// if we dont raise AND dont decay, then now that death anim is over
								// we just delete the unit
								return true;
							}
							// Measured on 1.29: machines, buildings and others without flesh never tell of a decay.
							if (self.isRaisable()) {
								CUnitDeath.fireDecayEvents(self, game);
							}
						} else {
							game.heroDeathEvent(self);
						}
						self.death.deathTurnTick = gameTurnTick;
					}
				} else if (!self.death.boneCorpse) {
					if (!self.death.isDecayHeld() && game.getGameTurnTick() > (self.death.deathTurnTick
							+ CTimer.wholeSteps(decayTime(self, game, game.getGameplayConstants().getDecayTime())))) {
						self.death.boneCorpse = true;
						self.death.deathTurnTick = gameTurnTick;

						if (self.isRaisable() && !self.death.freshCorpse) {
							game.getWorldCollision().addUnit(self);
						}
					}
				} else if (!self.death.isDecayHeld() && game.getGameTurnTick() > (self.death.deathTurnTick
						+ CTimer.wholeSteps(decayTime(self, game, self.getEndingDecayTime(game))))) {
					if (self.unitType.isHero()) {
						if (!self.getHeroData().isAwaitingRevive()) {
							self.setHidden(true);
							self.getHeroData().setAwaitingRevive(true);
							game.heroDissipateEvent(self);
						}
						return false;
					}
					return true;
				}
			}
		}
		else {
			CUnitPlacement.innerUpdateNoCollisionMovementType(self, game.getWorldCollision());
			if (!self.paused) {
				if ((self.production.rallyPoint != self) && (self.production.rallyPoint instanceof CUnit)
						&& ((CUnit) self.production.rallyPoint).isDead()) {
					self.setRallyPoint(self);
				}
				if (self.production.constructing) {
					if (!(self.production.constructingPaused || self.blocked.constructionBlocked)) {
						CUnitProduction.advanceConstruction(self, game,
								WarsmashConstants.SIMULATION_STEP_TIME * game.getCheatBuildSpeed(), game.getCheatBuildSpeed());
					}
					final float buildTime;
					final boolean upgrading = self.isUpgrading();
					if (!upgrading) {
						buildTime = self.production.buildTimeOverride > 0 ? self.production.buildTimeOverride
								: self.unitType.getBuildTime();
						if (!(self.production.constructingPaused || self.blocked.constructionBlocked)) {
							final float healthGain = ((WarsmashConstants.SIMULATION_STEP_TIME * game.getCheatBuildSpeed()) / buildTime)
									* (self.stats.maximumLife * (1.0f - WarsmashConstants.BUILDING_CONSTRUCT_START_LIFE));
							self.setLife(game, Math.min(self.life + healthGain, self.stats.maximumLife));
						}
					} else {
						buildTime = game.getUnitData().getUnitType(self.production.upgradeIdType).getBuildTime();
					}
					if ((self.production.constructionProgress >= buildTime) && !self.production.endWaitsForWork) {
						self.production.constructing = false;
						self.production.constructingPaused = false;
						self.production.constructionProgress = 0;
						if (self.production.constructionConsumesWorker) {
							if (self.production.worker != null) {
								game.removeUnit(self.production.worker);
								self.production.worker = null;
							}
						} else {
							popoutWorker(self, game);
						}
						CAbility buildInProgress = null;
						for (final CAbility ability : self.abilities) {
							if (ability instanceof CAbilityBuildInProgress) {
								buildInProgress = ability;
							} else {
								ability.setDisabled(false, CAbilityDisableType.CONSTRUCTION);
								ability.hideIconWhileBuilding(false);
							}
						}
						if (buildInProgress != null) {
							// Through the unit, so its handle is freed and the command card hears of it.
							self.remove(game, buildInProgress);
						}
						self.checkDisabledAbilities(game, false);
						final CPlayer player = game.getPlayer(self.playerIndex);
						if (upgrading) {
							final War3ID previousTypeId = self.typeId;
							self.setTypeId(game, self.production.upgradeIdType, true);
							self.production.upgradeIdType = null;
							// Measured: an upgraded building still meets requirements for the types it was upgraded
							// from, so a Castle unlocks what a Keep unlocks.
							self.production.upgradedFromTypeIds.add(previousTypeId);
							player.addTechtreeUnlocked(game, previousTypeId);
							player.removeTechtreeInProgress(game, self.unitType.getTypeId());
							// In two steps, each runs events of the player: a script may end the building in between.
							if (self.getFoodMade() != 0) {
								player.setUnitFoodMade(self, 0);
							}
							if ((self.unitType.getFoodMade() != 0) && !self.isDead()) {
								game.getPlayer(self.playerIndex).setUnitFoodMade(self, self.unitType.getFoodMade());
							}
						}
						else {
							if (self.unitType.getFoodMade() != 0) {
								// The structure keeps what it made, so removing it takes the food back.
								player.setUnitFoodMade(self, self.unitType.getFoodMade());
							}
							player.removeTechtreeInProgress(game, self.unitType.getTypeId());
						}
						if (!upgrading) {
							player.addTechtreeUnlocked(game, self.unitType.getTypeId());
							player.scoreUnitGained(self.unitType);
							game.unitConstructFinishEvent(self);
							self.fireConstructFinishEvents(game);
						} else {
							game.unitUpgradeFinishEvent(self); 
							CUnitEvents.firePlayerThenUnitEvents(self, game, JassGameEventsWar3.EVENT_UNIT_UPGRADE_FINISH,
									JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_FINISH);
						}
						// Unless the scripts of the finish events were its end or began its next upgrade.
						if (!self.isDead() && !self.production.constructing) {
							// TODO shouldnt need to play stand here, probably
							self.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f,
									true);
						}
						self.stateNotifier.ordersChanged();
					}
					for (int i = self.abilities.size() - 1; i >= 0; i--) {
						// okay if it removes self from this during onTick() because of reverse
						// iteration order; one that kills it takes several and is the last
						if (self.isDead()) {
							break;
						}
						CAbility abil = self.abilities.get(i);
						if (abil.getAbilityCategory() == CAbilityCategory.BUFF) {
							abil.onTick(game, self);
						}
					}
				} else {
					final War3ID queuedRawcode = self.production.buildQueue[0];
					if (queuedRawcode != null) {
						// queue step forward
						if (self.production.queuedUnitFoodPaid) {
							if (!self.blocked.trainingBlocked) {
								self.production.constructionProgress += WarsmashConstants.SIMULATION_STEP_TIME * game.getCheatBuildSpeed();
							}
						} else {
							if ((self.production.buildQueueTypes[0] == QueueItemType.UNIT)
									|| (self.production.buildQueueTypes[0] == QueueItemType.HERO_REVIVE)) {
								// waits for the player's food to change, see retryQueuedFood
							} else if (self.production.buildQueueTypes[0] == QueueItemType.SACRIFICE) {
								self.production.queuedUnitFoodPaid = true;
							} else {
								self.production.queuedUnitFoodPaid = true;
								Log.warn(
										"Unpaid food for non unit queue item ???? Attempting to correct this by setting paid=true");
							}
						}
						if (self.production.buildQueueTypes[0] == QueueItemType.UNIT) {
							final CUnitType trainedUnitType = game.getUnitData().getUnitType(queuedRawcode);
							if (self.production.queuedUnitFoodPaid
									&& (self.production.constructionProgress >= trainedUnitType.getBuildTime())) {
								self.production.constructionProgress = 0;
								self.production.queueFrontFinished = true;
								final CPlayer player = game.getPlayer(self.playerIndex);
								final CUnit trainedUnit = game.createUnit(queuedRawcode, self.playerIndex, self.getX(),
										self.getY(), game.getGameplayConstants().getBuildingAngle());
								// dont add food cost to player 2x
								trainedUnit.setFoodUsed(trainedUnitType.getFoodUsed());
								player.setUnitFoodMade(trainedUnit, trainedUnitType.getFoodMade());
								player.removeTechtreeInProgress(game, queuedRawcode);
								player.addTechtreeUnlocked(game, queuedRawcode);
								player.scoreUnitGained(trainedUnitType);
								trainedUnit.placeTrainedUnit(game, self, self.production.rallyPoint);
								// Measured on 1.29: the rally order is given before the train-finish event runs.
								final AbilityTarget rallyTarget = self.getRallyTarget(game, trainedUnit);
								if (rallyTarget != null) {
									final int rallyOrderId = OrderIds.smart;
									rallyTarget.visit(UseAbilityOnTargetByIdVisitor.INSTANCE.reset(game,
											trainedUnit, trainedUnit.playerIndex, rallyOrderId));
								}
								self.fireTrainFinishEvents(game, trainedUnit);
								game.unitTrainedEvent(self, trainedUnit);
								CUnitProduction.fireBuildQueueStartEvents(self, game, CUnitProduction.finishFront(self, game));
								self.stateNotifier.queueChanged();
							}
						} else if (self.production.buildQueueTypes[0] == QueueItemType.SACRIFICE) {
							final CUnitType trainedUnitType = game.getUnitData().getUnitType(queuedRawcode);
							if (self.production.constructionProgress >= trainedUnitType.getBuildTime()) {
								self.production.constructionProgress = 0;
								self.production.queueFrontFinished = true;
								final CUnit trainedUnit = game.createUnit(queuedRawcode, self.playerIndex, self.getX(),
										self.getY(), game.getGameplayConstants().getBuildingAngle());

								game.removeUnit(CUnitProduction.takeSacrifice(self, 0));

								// the queue takes no food for a sacrifice
								final CPlayer player = game.getPlayer(self.playerIndex);
								player.setUnitFoodUsed(trainedUnit, trainedUnitType.getFoodUsed());
								player.setUnitFoodMade(trainedUnit, trainedUnitType.getFoodMade());
								player.removeTechtreeInProgress(game, queuedRawcode);
								player.addTechtreeUnlocked(game, queuedRawcode);
								player.scoreUnitGained(trainedUnitType);
								trainedUnit.placeTrainedUnit(game, self, self.production.rallyPoint);
								// Measured on 1.29: the rally order is given before the train-finish event runs.
								final AbilityTarget rallyTarget = self.getRallyTarget(game, trainedUnit);
								if (rallyTarget != null) {
									final int rallyOrderId = OrderIds.smart;
									rallyTarget.visit(UseAbilityOnTargetByIdVisitor.INSTANCE.reset(game,
											trainedUnit, trainedUnit.playerIndex, rallyOrderId));
								}
								self.fireTrainFinishEvents(game, trainedUnit);
								game.unitTrainedEvent(self, trainedUnit);
								CUnitProduction.fireBuildQueueStartEvents(self, game, CUnitProduction.finishFront(self, game));
								self.stateNotifier.queueChanged();
							}
						} else if (self.production.buildQueueTypes[0] == QueueItemType.HERO_REVIVE) {
							final CUnit revivingHero = game.getUnit(queuedRawcode.getValue());
							final CUnitType trainedUnitType = revivingHero.getUnitType();
							final CGameplayConstants gameplayConstants = game.getGameplayConstants();
							if (self.production.queuedUnitFoodPaid && (self.production.constructionProgress >= CUnitProduction
									.heroReviveTime(game, revivingHero))) {
								self.production.constructionProgress = 0;
								self.production.queueFrontFinished = true;
								final CPlayer payer = game.getPlayer(self.playerIndex);
								revivingHero.reviveHeroAt(game, self, gameplayConstants.getHeroReviveLifeFactor(),
										gameplayConstants.getHeroReviveManaFactor(),
										gameplayConstants.getHeroReviveManaStart());
								// dont add food cost to player 2x
								revivingHero.setFoodUsed(trainedUnitType.getFoodUsed());
								final CPlayer player = game.getPlayer(revivingHero.playerIndex);
								if (player != payer) {
									// the building changed hands: from now on the hero uses the food of its own player
									player.setFoodUsed(player.getFoodUsed() + trainedUnitType.getFoodUsed());
									payer.setFoodUsed(payer.getFoodUsed() - trainedUnitType.getFoodUsed());
								}
								player.setUnitFoodMade(revivingHero, trainedUnitType.getFoodMade());
								// NOTE: Dont "add techtree unlocked" here, because hero doesn't lose that
								// status upon death
								game.heroReviveEvent(self, revivingHero);
								final AbilityTarget rallyTarget = self.getRallyTarget(game, revivingHero);
								if (rallyTarget != null) {
									final int rallyOrderId = OrderIds.smart;
									rallyTarget.visit(UseAbilityOnTargetByIdVisitor.INSTANCE.reset(game,
											revivingHero, revivingHero.playerIndex, rallyOrderId));
								}
								revivingHero.fireHeroReviveEvents(game, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_FINISH,
										JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH);
								CUnitProduction.fireBuildQueueStartEvents(self, game, CUnitProduction.finishFront(self, game));
								self.stateNotifier.queueChanged();
							}
						} else if (self.production.buildQueueTypes[0] == QueueItemType.RESEARCH) {
							// TODO the "getBuildTime" math below probably would be better served to have
							// been cached, for performance, since we are in the update method. But maybe it
							// doens't matter.
							if (self.production.constructionProgress >= CUnitProduction.buildQueueItemTime(self, game, 0)) {
								self.production.constructionProgress = 0;
								// off the queue first: raising the level ends the research of its kind at the front
								final CPlayer player = game.getPlayer(self.playerIndex);
								final War3ID started = CUnitProduction.finishFront(self, game);
								player.removeTechtreeInProgress(game, queuedRawcode);
								player.addTechResearched(game, queuedRawcode, 1);
								CUnitProduction.fireResearchFinished(self, game, queuedRawcode, started);
							}
						}
					}
					regenerateSinceRevival(self, game);
					regenerate(self, game);
					if (!self.hidden && game.castsSpellsByItself(self.playerIndex)
							&& !game.isNeutralAggressive(self.playerIndex)) {
						game.getHarmfulAreas().stepOut(game, self);
					}
					if (!self.hidden && game.castsCreepSpells(self.playerIndex)) {
						self.tryCreepCast(game);
					}
					else {
						game.getComputerCasting().think(game, self);
					}
					// Autocast spells (Heal, Slow, Frenzy) are also cast in the middle of a fight, not only by idle units;
					// they go by the same 3 s rescan as an idle caster's (1.29: a Priest attacked by an Ogre first heals
					// itself at its 3 s phase, not when it is hit; a Footman with Frenzy that starts fighting frenzies
					// at its next 3 s look). Spell Steal is not when the unit was only called into the fight by a
					// neighbour.
					if (isInFight(self)) {
						if (self.auto.autoCast && (self.autocastAbility != null)
								&& (self.autocastAbility.autocastsWhenCalledIntoFight() || !self.aggro.fightFromHelpCall)
								&& CUnitAcquisition.isAutocastLookDue(self, game)
								&& !isOrderedOntoItsTarget(self)) {
							CUnitAcquisition.lookForAutocastTarget(self, game, self.movement.moveDisabled);
						}
					}
					else {
						self.aggro.fightFromHelpCall = false;
					}
					if (self.orders.currentBehavior != null) {
						final CUnit target = self.orders.currentBehavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
						if ((target != null) && !game.getPlayer(self.playerIndex).hasAlliance(target.getPlayerIndex(),
								CAllianceType.SHARED_VISION)) {
							if (self.attackFogMod.getPlayerIndex() != target.getPlayerIndex()) {
								game.getPlayer(self.attackFogMod.getPlayerIndex()).removeFogModifer(game,
										self.attackFogMod);
								self.attackFogMod.setPlayerIndex(target.getPlayerIndex());
								game.getPlayer(target.getPlayerIndex()).addFogModifer(game, self.attackFogMod, false);
							}
						} else {
							if (self.attackFogMod.getPlayerIndex() != self.playerIndex) {
								game.getPlayer(self.attackFogMod.getPlayerIndex()).removeFogModifer(game,
										self.attackFogMod);
								self.attackFogMod.setPlayerIndex(self.playerIndex);
							}
						}

						self.walkInterrupted = false;
						final CBehavior updating = self.orders.currentBehavior;
						final CBehavior updated = updating.update(game);
						if (!self.walkInterrupted) {
							self.beginBehavior(game, CUnitOrders.underStun(self, game, updating, updated, false));
						}
					} else {
						// check to auto acquire targets
						self.autoAcquireTargets(game, self.movement.moveDisabled);
					}
//					for (CAbility ability : new ArrayList<>(this.abilities)) {
//						ability.onTick(game, this);
//					}
					final boolean illusion = self.illusionState.illusion;
					// A timed life running out kills the unit, which can take several off it; so can a script in the
					// events of what one does. What is left of a dead one no longer ticks: an aura would take the tick
					// for a revival.
					final CListenerWalk walk = game.getListenerWalk();
					final int firstAbility = walk.start(self.abilities);
					try {
						for (int i = walk.end() - 1; i >= firstAbility; i--) {
							final CAbility ability = walk.get(i);
							if (!self.isDead() && walk.isStillIn(self.abilities, firstAbility, i)
									&& !(illusion && ability.isSwitchedOff())) {
								ability.onTick(game, self);
							}
						}
					}
					finally {
						walk.finish(firstAbility);
					}
					final GlobalScope globalScope = game.getGlobalScope();
					final int firstTrigger = walk.start(self.onTickTriggers);
					try {
						for (int i = walk.end() - 1; i >= firstTrigger; i--) {
							final Trigger trigger = walk.get(i);
							if (!trigger.isEnabled() || !walk.isStillIn(self.onTickTriggers, firstTrigger, i)) {
								continue;
							}
							final TriggerExecutionScope triggerExecutionScope = CommonTriggerExecutionScope
									.unitTriggerScope(null, trigger, self);
							trigger.fire(globalScope, triggerExecutionScope, triggerExecutionScope);
						}
					}
					finally {
						walk.finish(firstTrigger);
					}
				}
			} else if (!self.production.constructing) {
				// Paused units only allow passives to function. Buffs don't tick (except a few)
				// Base and bonus life/mana regen function, but regen from Str/Int doesn't
				regenerateSinceRevival(self, game);
				regeneratePaused(self, game);

				// A morph ordered before a script paused the unit still runs to its end during the pause.
				if (self.isScriptPaused() && (self.orders.currentBehavior instanceof CBehaviorFinishTransformation)
						&& ((CBehaviorFinishTransformation) self.orders.currentBehavior).isUnderWayBeforePause()) {
					self.beginBehavior(game, self.orders.currentBehavior.update(game));
				}

				final boolean heldByScript = self.isPausedByScript();
				// try to remove the below line of code, once all the abilities are on tick
				// triggers and none of them just magically assume tick to be called on all
				// abilities regardless of what they are (just add this stuff as global,
				// non-unit tick triggers)
				final CListenerWalk walk = game.getListenerWalk();
				final int firstAbility = walk.start(self.abilities);
				try {
					for (int i = walk.end() - 1; i >= firstAbility; i--) {
						final CAbility ability = walk.get(i);
						if (self.isDead() || !walk.isStillIn(self.abilities, firstAbility, i)
								|| (self.illusionState.illusion && ability.isSwitchedOff())) {
							continue;
						}
						if ((ability instanceof AbilityGenericSingleIconPassiveAbility)
								|| (ability instanceof CPausedTickingBuff)) {
							ability.onTick(game, self);
						}
						else if (heldByScript) {
							ability.onTickHeldByPause(game, self);
						}
					}
				}
				finally {
					walk.finish(firstAbility);
				}
			}
		}
		return false;

	}

	/** One step of life and mana regeneration, noted for scripts that read inside the step. */
	private static void regenerate(final CUnit self, final CSimulation game) {
		final float lifeBeforeRegen = self.life;
		final float manaBeforeRegen = self.stats.mana;
		if ((self.life < self.stats.maximumLife) || (self.stats.currentLifeRegenPerTick < 0)) {
			final CRegenType lifeRegenType = self.getLifeRegenType();
			boolean active = false;
			switch (lifeRegenType) {
			case ALWAYS:
				active = true;
				break;
			case DAY:
				active = game.isDay();
				break;
			case NIGHT:
				active = game.isNight();
				break;
			case BLIGHT:
				active = PathingFlags.isPathingFlag(game.getPathingGrid().getPathing(self.getX(), self.getY()),
						PathingFlags.BLIGHTED);
				break;
			default:
				active = false;
			}
			if (active) {
				float lifePlusRegen = self.life + self.stats.currentLifeRegenPerTick;
				if (lifePlusRegen > self.stats.maximumLife) {
					lifePlusRegen = self.stats.maximumLife;
				}
				self.setLife(game, lifePlusRegen);
			} else {
				float lifePlusRegen = (self.life + self.stats.currentLifeRegenPerTick)
						- self.stats.baseLifeRegenPerTick;
				if (lifePlusRegen > self.stats.maximumLife) {
					lifePlusRegen = self.stats.maximumLife;
				}
				self.setLife(game, lifePlusRegen);
			}
		}
		if ((self.stats.mana < self.stats.maximumMana) || (self.stats.currentManaRegenPerTick < 0)) {
			float manaPlusRegen = self.stats.mana + self.stats.currentManaRegenPerTick;
			if (manaPlusRegen > self.stats.maximumMana) {
				manaPlusRegen = self.stats.maximumMana;
			}
			self.stats.mana = Math.max(manaPlusRegen, 0);
			self.stateNotifier.manaChanged();
		}
		self.stats.regenTick = game.getGameTurnTick();
		self.stats.lifeRegenGiven = self.life - lifeBeforeRegen;
		self.stats.lifeAfterRegen = self.life;
		self.stats.manaRegenGiven = self.stats.mana - manaBeforeRegen;
		self.stats.manaAfterRegen = self.stats.mana;
	}

	private static void regeneratePaused(final CUnit self, final CSimulation game) {
		if ((self.life < self.stats.maximumLife)
				|| ((self.stats.currentLifeRegenPerTick - self.stats.lifeRegenStrengthBonus) < 0)) {
			final CRegenType lifeRegenType = self.getLifeRegenType();
			boolean active = false;
			switch (lifeRegenType) {
			case ALWAYS:
				active = true;
				break;
			case DAY:
				active = game.isDay();
				break;
			case NIGHT:
				active = game.isNight();
				break;
			case BLIGHT:
				active = PathingFlags.isPathingFlag(game.getPathingGrid().getPathing(self.getX(), self.getY()),
						PathingFlags.BLIGHTED);
				break;
			default:
				active = false;
			}
			if (active) {
				float lifePlusRegen = (self.life + self.stats.currentLifeRegenPerTick)
						- (self.stats.lifeRegenStrengthBonus * WarsmashConstants.SIMULATION_STEP_TIME);
				if (lifePlusRegen > self.stats.maximumLife) {
					lifePlusRegen = self.stats.maximumLife;
				}
				self.setLife(game, lifePlusRegen);
			}
		}
		if ((self.stats.mana < self.stats.maximumMana)
				|| ((self.stats.currentManaRegenPerTick - self.stats.manaRegenIntelligenceBonus) < 0)) {
			float manaPlusRegen = (self.stats.mana + self.stats.currentManaRegenPerTick)
					- (self.stats.manaRegenIntelligenceBonus * WarsmashConstants.SIMULATION_STEP_TIME);
			if (manaPlusRegen > self.stats.maximumMana) {
				manaPlusRegen = self.stats.maximumMana;
			}
			self.stats.mana = Math.max(manaPlusRegen, 0);
			self.stateNotifier.manaChanged();
		}
	}

	/**
	 * A unit made since the last unit update gets the life and mana of the time from then to this step's start, and of
	 * the step itself as if it had been updated with the others.
	 */
	static void regenerateNewUnit(final CUnit self, final CSimulation game) {
		if (self.isDead() || self.isRemovalPending() || self.production.constructing) {
			return;
		}
		regenerateToStepStart(self, game);
		if (self.isDead()) {
			return;
		}
		if (self.paused) {
			regeneratePaused(self, game);
		}
		else {
			regenerate(self, game);
		}
	}

	/**
	 * A hero is revived in the middle of a step, after its own update of that step when it is before the altar in the
	 * list: it still gets the life and mana of the time from its revival on.
	 */
	private static void regenerateSinceRevival(final CUnit self, final CSimulation game) {
		if (!Double.isNaN(self.stats.newLifeRegenFrom)) {
			regenerateToStepStart(self, game);
		}
	}

	private static void regenerateToStepStart(final CUnit self, final CSimulation game) {
		final double stepStart = CTimer.currentTime(game);
		final float life = CUnitStats.newUnitLifeAt(self, game, stepStart);
		final float mana = CUnitStats.newUnitManaAt(self, stepStart);
		CUnitStats.endNewUnitRegen(self);
		if (life != self.life) {
			self.setLife(game, life);
		}
		if (mana != self.stats.mana) {
			self.stats.mana = mana;
			self.stateNotifier.manaChanged();
		}
	}

	static void popoutWorker(final CUnit self, final CSimulation game) {
		final CUnit inside = self.production.workerInside ? self.production.worker : null;
		if ((inside != null) && !inside.isRemovedFromGame() && !inside.isRemovalPending()) {
			self.production.worker.endInsideInvulnerable(game);
			self.production.worker.setHidden(false);
			self.production.worker.setAcceptingOrders(true);
			self.production.worker.nudgeAround(game, self);
			if (self.production.constructionConsumesWorker && !inside.isDead()) {
				game.getPlayer(self.production.worker.getPlayerIndex()).setUnitFoodUsed(self.production.worker,
						self.production.worker.getUnitType().getFoodUsed());
			}
		}
		self.production.worker = null;
	}

	// Measured on 1.29: a creep that can sleep has a beat of its own from the moment it can. On it a sleeping one looks for
	// a structure to wake up for (a Town Hall at 1520 woke it, at 1584 not; units never do). A creep with an acquisition range under 300 (a map's camp creeps) is not woken by one 532 away.
	static final int SLEEP_BEAT_TICKS = CTimer.wholeSteps(2.0f);

	/**
	 * Measured on 1.29: a creep that can sleep is asleep the moment it is idle at night (made at night, at nightfall, when a
	 * script lets it sleep). Called for help or UnitWakeUp, it stays awake at least 2 s; a hit gives no such delay and ends
	 * one already running, so one whose attacker is gone by its next update sleeps on. A creep that chased and lost its target sleeps once its walk back ends; otherwise it falls
	 * asleep where it stands. It snores under the creep sleep effect and wakes at daybreak.
	 */
	static void updateNightSleep(final CUnit self, final CSimulation game) {
		if (!self.aggro.guarding || self.isDead() || !checkMaySleep(self, game)) {
			return;
		}
		final int tick = game.getGameTurnTick();
		startSleepBeat(self, tick);
		final int late = tick - self.acquisition.nextStructureScanTick;
		if (late >= 0) {
			self.acquisition.nextStructureScanTick += ((late / SLEEP_BEAT_TICKS) + 1) * SLEEP_BEAT_TICKS;
		}
		final boolean nightFell = self.acquisition.dayBefore && game.isNight();
		self.acquisition.dayBefore = game.isDay();
		final boolean walksCame = self.acquisition.structureWalksCame;
		self.acquisition.structureWalksCame = false;
		if (self.acquisition.naturalSleep == null) {
			// Measured: at nightfall it does not look round first, an enemy that came at the same moment is left alone.
			if (mayFallAsleep(self, game) && !self.acquisition.structureWalksAwaited && (nightFell || !takesTarget(self, game, walksCame))
					&& !self.acquisition.structureWalksAwaited) {
				fallAsleep(self, game);
			}
		}
		else if ((late >= 0) || walksCame) {
			final CUnit structure = self.hidden || self.paused ? null : CCreepStructures.nearest(game, self);
			if (structure != null) {
				wakeFromNaturalSleep(self, game);
				CCreepStructures.goFor(game, self, structure);
			}
		}
	}

	private static void startSleepBeat(final CUnit self, final int tick) {
		if (self.acquisition.nextStructureScanTick == 0) {
			self.acquisition.nextStructureScanTick = tick + SLEEP_BEAT_TICKS;
		}
	}

	/** Whether the creep may sleep at all; one that sleeps is woken when it no longer may or the night is over. */
	private static boolean checkMaySleep(final CUnit self, final CSimulation game) {
		if (!self.canSleep() || ((self.acquisition.naturalSleep == null)
				&& (game.getPlayer(self.playerIndex).getPlayerState(game, CPlayerState.NO_CREEP_SLEEP) != 0))) {
			wakeFromNaturalSleep(self, game);
			return false;
		}
		if ((self.acquisition.naturalSleep != null)
				&& (game.isDay() || !self.stateModBuffs.contains(self.acquisition.naturalSleep))) {
			wakeFromNaturalSleep(self, game);
		}
		return true;
	}

	private static boolean mayFallAsleep(final CUnit self, final CSimulation game) {
		return game.isNight() && self.isIdleForAttack() && !(self.orders.currentBehavior instanceof CBehaviorAttackMove)
				&& (self.aggro.pendingAttackBackSource == null) && ((game.getGameTurnTick()
						- self.acquisition.lastWakeTick) >= CTimer.wholeSteps(CUnit.SLEEP_AFTER_WAKE_SECONDS))
				&& !CUnitAcquisition.waitsForUnreachable(self, game);
	}

	/**
	 * Goes for something it would attack, if it sees any. A far structure is for the next beat (measured on 1.29: back
	 * from one it gave up, a creep first sleeps), unless the creep has just waited to know whether it can walk there.
	 */
	private static boolean takesTarget(final CUnit self, final CSimulation game, final boolean farStructures) {
		return !self.hidden && !self.paused && self.auto.autoAttack && !self.isIdleLookHeld(game.getGameTurnTick())
				&& (farStructures ? self.autoAcquireAttackTargets(game, self.movement.moveDisabled)
						: CUnitAcquisition.takeTargetInOwnRange(self, game));
	}

	private static void fallAsleep(final CUnit self, final CSimulation game) {
		self.acquisition.naturalSleep = new StateModBuff(StateModBuffType.SLEEPING, 1);
		self.addStateModBuff(self.acquisition.naturalSleep);
		self.computeUnitState(game, StateModBuffType.SLEEPING);
		self.acquisition.naturalSleepEffect = game.createPersistentSpellEffectOnUnit(self, CUnit.CREEP_SLEEP, CEffectType.CASTER);
	}

	/** Measured on 1.29: a creep made at night, or that a script lets sleep, is asleep right away, not at its next beat. */
	static void sleepAtOnce(final CUnit self, final CSimulation game) {
		if (!self.aggro.guarding || self.isDead() || !checkMaySleep(self, game)) {
			return;
		}
		startSleepBeat(self, game.getGameTurnTick());
		if ((self.acquisition.naturalSleep == null) && mayFallAsleep(self, game)) {
			fallAsleep(self, game);
		}
	}

	static void wakeFromNaturalSleep(final CUnit self, final CSimulation game) {
		if (self.acquisition.naturalSleep != null) {
			self.removeStateModBuff(self.acquisition.naturalSleep);
			self.computeUnitState(game, StateModBuffType.SLEEPING);
			self.acquisition.naturalSleep = null;
		}
		if (self.acquisition.naturalSleepEffect != null) {
			self.acquisition.naturalSleepEffect.remove();
			self.acquisition.naturalSleepEffect = null;
		}
	}

	static void wakeByHit(final CUnit self, final CSimulation game) {
		self.acquisition.lastWakeTick = Integer.MIN_VALUE / 2;
		wakeFromNaturalSleep(self, game);
	}

	/**
	 * Measured on 1.29: a creep made at night is asleep at once, unless an enemy it would attack is already in its
	 * acquisition range; then it fights instead.
	 */
	static void onCreatedNightSleep(final CUnit self, final CSimulation game) {
		if (!self.aggro.guarding || !self.canSleep()) {
			return;
		}
		startSleepBeat(self, game.getGameTurnTick());
		if (game.isNight() && self.isIdleForAttack()
				&& !self.autoAcquireAttackTargetsInOwnRange(game, self.movement.moveDisabled)) {
			sleepAtOnce(self, game);
		}
	}

	/** iocainepowder makes corpses decay faster. */
	private static float decayTime(final CUnit self, final CSimulation game, final float decayTime) {
		return game.getPlayer(self.getPlayerIndex()).hasCheat(CReleaseCheats.FAST_DEATH)
				? decayTime / CReleaseCheats.FAST_DECAY_FACTOR
				: decayTime;
	}
}
