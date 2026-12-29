package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffectPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitDeathVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;

/**
 * Killing, decaying, reviving and corpse handling of a unit.
 */
final class CUnitDeath {
	private CUnitDeath() {
	}

	static void kill(final CUnit self, final CSimulation simulation, final CUnit source) {
		self.deadScriptLife = Float.NaN;
		self.death.diedTurnTick = simulation.getGameTurnTick();
		// A stun holds back the order it came upon; dead, the unit does not go on with it.
		CUnitOrders.dropInterruptedOrder(self, simulation);
		self.death.takesNoBuffs = false;
		self.beginBehavior(simulation, null, true);
		if ((self.orders.currentBehavior == null) && !self.isDead()) {
			// A script of the events of what it was doing gave it life again.
			self.orders.currentBehavior = self.stopBehavior;
		}
		if (self.orders.defaultBehavior instanceof CBehaviorStun) {
			// What it falls back to if it is brought back is not the stun or sleep it died in.
			self.orders.interruptedBehavior = null;
			self.orders.interruptedDefaultBehavior = null;
			self.setDefaultBehavior(self.stopBehavior);
		}
		CUnitUpdate.wakeFromNaturalSleep(self, simulation);
		self.releaseChannelOrdersLock(simulation);

		final CListenerWalk walk = simulation.getListenerWalk();
		final CUnitDeathReplacementResult result = new CUnitDeathReplacementResult();
		CUnitDeathReplacementStacking allowContinue = new CUnitDeathReplacementStacking();
		for (final CUnitDeathReplacementEffectPriority priority : CUnitDeathReplacementEffectPriority.values()) {
			if (allowContinue.isAllowStacking()) {
				final int first = walk.start(self.deathReplacementEffects.get(priority));
				try {
					for (int i = first, end = walk.end(); i < end; i++) {
						if (allowContinue.isAllowSamePriorityStacking()) {
							allowContinue = walk.<CUnitDeathReplacementEffect>get(i).onDeath(simulation, self, source,
									result);
						}
					}
				}
				finally {
					walk.finish(first);
				}
			}
		}
		if (result.isReviving()) {
			return;
		}

		CUnitStats.orderAbilitiesOff(self, simulation);
		self.orders.orderQueue.clear();
		// Measured on 1.29: a unit killed while walking under an order reads current order 0.
		self.orders.lastStartedOrder = null;
		self.killPathingInstance();
		self.freeShadowPoolIds(simulation.getHandleIdAllocator());
		CUnitUpdate.popoutWorker(self, simulation);
		self.endFormsWithoutBuffOnDeath(simulation);
		self.death.takesNoBuffs = true;
		final int firstAbility = walk.start(self.abilities);
		try {
			for (int i = walk.end() - 1; i >= firstAbility; i--) {
				final CAbility ability = walk.get(i);
				if (walk.isStillIn(self.abilities, firstAbility, i) && !ability.isSwitchedOff()) {
					ability.onDeath(simulation, self);
				}
			}
		}
		finally {
			walk.finish(firstAbility);
		}
		// A building that neither trains nor researches has no queue ability, but may be sacrificing.
		CUnitProduction.refundQueue(self, simulation);
		simulation.getPlayer(self.playerIndex).addFogModifer(simulation, new CUnitDeathVisionFogModifier(self), false);
		if (source != null) {
			simulation.getPlayer(source.getPlayerIndex()).addFogModifer(simulation,
					new CUnitDeathVisionFogModifier(self), false);
		}
		if (self.attackFogMod.getPlayerIndex() != self.playerIndex) {
			simulation.getPlayer(self.attackFogMod.getPlayerIndex()).removeFogModifer(simulation, self.attackFogMod);
			self.attackFogMod.setPlayerIndex(self.playerIndex);
		}

		if (result.isReincarnating()) {
			// Measured on 1.29: a reincarnating unit fires its widget death event (TriggerRegisterDeathEvent), but not the
			// unit or player unit death events.
			self.fireDeathEvents(simulation);
			return;
		}
		if (self.isLoaded() && (self.getLoadedIn().getCargoData() != null)) {
			// Its place is free again, and a hero revived later is not held as a passenger any more.
			self.getLoadedIn().getCargoData().removeUnit(self);
			self.setPaused(false, simulation);
		}

		if (self.production.constructing) {
			simulation.createDeathExplodeEffect(self, self.death.getExplosionId());
		} else {
			self.death.deathTurnTick = simulation.getGameTurnTick();
			self.death.killedTurnTick = self.death.deathTurnTick;
		}

		final CPlayer player = simulation.getPlayer(self.playerIndex);
		// A script of an event of the death (an item it drops, its player's food) may have brought it back by now: then
		// its food counts again.
		if ((self.food.foodMade != 0) && self.isDead()) {
			player.setUnitFoodMade(self, 0);
		}
		if ((self.food.foodUsed != 0) && self.isDead()) {
			// a script of the event before may have given the body away
			simulation.getPlayer(self.playerIndex).setUnitFoodUsed(self, 0);
		}
		// A dead hero awaiting revive no longer counts as unlocked (requirements, GetPlayerTechCount); the
		// per-type limit still counts it, see CPlayer.isTechtreeAllowedByMax.
		// What was being built or upgraded to is already taken back by CAbilityBuildInProgress.onDeath above.
		if (CUnitProduction.canBeCounted(self)) {
			CUnitProduction.removeFinishedFromTechtree(self, simulation, player);
		}

		// Award hero experience; illusions give neither experience nor bounty
		if ((source != null) && !self.illusionState.illusion) {
			final CPlayer sourcePlayer = simulation.getPlayer(source.getPlayerIndex());
			if (!sourcePlayer.hasAlliance(self.playerIndex, CAllianceType.PASSIVE)) {
				sourcePlayer.scoreKill(self.unitType);
				if (player.getPlayerState(simulation, CPlayerState.GIVES_BOUNTY) > 0) {
					final int goldBountyAwarded = CBountyDice.roll(simulation.getSeededRandom(),
							self.getGoldBountyAwardedBase(), self.getGoldBountyAwardedDice(),
							self.getGoldBountyAwardedSides());
					if (goldBountyAwarded > 0) {
						sourcePlayer.addGold(goldBountyAwarded);
						simulation.spawnTextTag(self, sourcePlayer.getId(), TextTagConfigType.GOLD_BOUNTY,
								goldBountyAwarded);
					}
					final int lumberBountyAwarded = CBountyDice.roll(simulation.getSeededRandom(),
							self.getLumberBountyAwardedBase(), self.getLumberBountyAwardedDice(),
							self.getLumberBountyAwardedSides());
					if (lumberBountyAwarded > 0) {
						sourcePlayer.addLumber(lumberBountyAwarded);
					}
					// Measured on 1.29: the coins fly for either bounty of a kill, and for no other gain.
					if ((goldBountyAwarded > 0) || (lumberBountyAwarded > 0)) {
						simulation.spawnBountyEffect(self, sourcePlayer.getId());
					}
				}
				final CGameplayConstants gameplayConstants = simulation.getGameplayConstants();
				if (gameplayConstants.isBuildingKillsGiveExp() || !source.isBuilding()) {
					final CUnit killedUnit = self;
					final CAbilityHero killedUnitHeroData = self.getHeroData();
					final boolean killedUnitIsAHero = killedUnitHeroData != null;
					int availableAwardXp;
					if (killedUnitIsAHero) {
						availableAwardXp = gameplayConstants.getGrantHeroXP(killedUnitHeroData.getHeroLevel());
					} else {
						availableAwardXp = gameplayConstants.getGrantNormalXP(self.unitType.getLevel());
						if (self.isUnitType(CUnitTypeJass.SUMMONED)) {
							availableAwardXp = (int) (availableAwardXp * gameplayConstants.getSummonedKillFactor());
						}
					}
					final List<CUnit> xpReceivingHeroes = new ArrayList<>();
					final int heroExpRange = gameplayConstants.getHeroExpRange();
					simulation.getWorldCollision().enumUnitsInRect(new Rectangle(self.getX() - heroExpRange,
							self.getY() - heroExpRange, heroExpRange * 2, heroExpRange * 2), new CUnitEnumFunction() {
								@Override
								public boolean call(final CUnit unit) {
									if ((unit.distance(killedUnit) <= heroExpRange)
											&& sourcePlayer.hasAlliance(unit.getPlayerIndex(), CAllianceType.SHARED_XP)
											&& unit.isHero() && !unit.isDead() && !unit.illusionState.illusion) {
										xpReceivingHeroes.add(unit);
									}
									return false;
								}
							});
					if (xpReceivingHeroes.isEmpty()) {
						if (gameplayConstants.isGlobalExperience()) {
							for (int i = 0; i < simulation.getGameData().getMaxPlayers(); i++) {
								if (sourcePlayer.hasAlliance(i, CAllianceType.SHARED_XP)) {
									xpReceivingHeroes.addAll(simulation.getPlayerHeroes(i));
								}
							}
						}
					}
					xpReceivingHeroes.removeIf((hero) -> hero.getHeroData().isXpSuspended());
					if (!gameplayConstants.isMaxLevelHeroesDrainExp()) {
						xpReceivingHeroes.removeIf(
								(hero) -> hero.getHeroData().getHeroLevel() >= gameplayConstants.getMaxHeroLevel());
					}
					// HeroFactorXP is the creep reduction table: it only scales the experience from creeps.
					final boolean creepKill = simulation.isNeutralAggressive(self.playerIndex);
					for (final CUnit receivingHero : xpReceivingHeroes) {
						final CAbilityHero heroData = receivingHero.getHeroData();
						final float share = availableAwardXp * (1f / xpReceivingHeroes.size());
						final int xp = creepKill ? CUnitEvents.creepXp(gameplayConstants, heroData, share) : (int) share;
						heroData.addXp(simulation, receivingHero, xp, true);
					}
				}
			}
		}
		if (self.unitType.isHero()) {
			simulation.heroKilledEvent(self);
		}
		self.fireDeathEvents(simulation);
		// The player's death triggers run before the unit's own.
		simulation.getPlayer(self.playerIndex).fireUnitDeathEvents(self, source);
		final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_DEATH);
		if (eventList != null) {
			// A death trigger may register or destroy events on this unit while it runs.
			for (final CWidgetEvent event : CEventLists.firing(eventList)) {
				event.fire(self, CommonTriggerExecutionScope.unitDeathScope(JassGameEventsWar3.EVENT_UNIT_DEATH,
						event.getTrigger(), self, source, simulation.getPlayer(self.playerIndex)));
			}
		}
		if ((self.death.formUntilRevived != null) && !self.unitType.isHero() && self.isDead()
				&& !self.isRemovedFromGame()) {
			CUnitProduction.leaveFormOfDeath(self, simulation);
		}
		// Measured on 1.29: whatever makes a hero explode (artillery, Incinerate, SetUnitExploded, a timed life), its body
		// stays and it can be revived.
		if (self.isExplodesOnDeath() && (!self.unitType.isHero() || self.illusionState.illusion)) {
			self.setHidden(true);
			simulation.createDeathExplodeEffect(self, self.death.getExplosionId());
			if (self.illusionState.illusion) {
				// Its update removes it a moment later.
				simulation.getWorldCollision().removeUnit(self);
			}
			else {
				simulation.removeUnit(self);
			}
		}
	}

	/** The corpse starts to decay when the death animation ends (measured on 1.29: 3 s after a Footman dies). */
	static void fireDecayEvents(final CUnit self, final CSimulation simulation) {
		final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_DECAY);
		if (eventList != null) {
			for (final CWidgetEvent event : CEventLists.firing(eventList)) {
				event.fire(self, CommonTriggerExecutionScope.unitDecayScope(JassGameEventsWar3.EVENT_UNIT_DECAY,
						event.getTrigger(), self, simulation.getPlayer(self.playerIndex)));
			}
		}
		simulation.getPlayer(self.playerIndex).fireUnitDecayEvents(self);
	}

	static void kill(final CUnit self, final CSimulation simulation) {
		// Who made it may still have it on a list after a script removed it.
		if (!self.isDead() && !self.isRemovedFromGame()) {
			self.setLife(simulation, 0f);
		}
	}

	/**
	 * Brings a dead unit back. Measured on 1.29 (Resurrection): it uses its food again and counts again in its player's
	 * techtree (requirements, GetPlayerTechCount).
	 */
	static void resurrect(final CUnit self, final CSimulation simulation) {
		resurrect(self, simulation, false);
	}

	static void resurrect(final CUnit self, final CSimulation simulation, final boolean animatedCorpse) {
		CUnitProduction.cancelRevival(self, simulation, false);
		final CAbilityHero heroData = self.getHeroData();
		if ((heroData != null) && heroData.isAwaitingRevive()) {
			// It had dissipated.
			heroData.setAwaitingRevive(false);
			self.setHidden(false);
		}
		final boolean wasCounted = endReincarnation(self, simulation) || !self.isDead() || self.death.animatedCorpse;
		self.releaseChannelOrdersLock(simulation);
		self.death.animatedCorpse = animatedCorpse;
		if (animatedCorpse) {
			// Measured on 1.29: killed again it leaves no corpse, it is gone when its death animation ends.
			self.death.raisable = false;
			self.death.decays = false;
		}
		simulation.getWorldCollision().removeUnit(self);
		self.death.corpse = false;
		self.death.boneCorpse = false;
		self.death.freshCorpse = false;
		self.death.lastingCorpse = false;
		self.death.decaySuspended = false;
		self.death.deathTurnTick = 0;
		if (!self.illusionState.illusion) {
			// An illusion never leaves a body, however often it dies.
			self.death.explodesOnDeath = false;
			self.death.explodesOnDeathBuffId = null;
		}
		self.death.explodingBuffs = 0;
		self.death.explodingBuffId = null;
		self.death.takesNoBuffs = false;
		self.setLife(simulation, self.getMaximumLife());
		simulation.takeShadowPoolIds(self);
		if (!wasCounted && !animatedCorpse && !self.illusionState.illusion && !self.isRemovedFromGame()) {
			CUnitProduction.unlockTechtreeOnRevive(self, simulation);
			simulation.countFood(self);
		}
		simulation.getWorldCollision().addUnit(self);
		if (!animatedCorpse) {
			CUnitAggro.updateCreepCamp(self, simulation);
		}
		CUnitProduction.leaveFormOfDeath(self, simulation);
		self.setScriptColor(null);
		simulation.unitUpdatedType(self, self.typeId, true); // clear out some state
		self.unitAnimationListener.playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 0.0f, true);
	}

	/** Ends the wait of a reincarnating unit that is back by other means or gone; true for one that did wait. */
	static boolean endReincarnation(final CUnit self, final CSimulation game) {
		if (!self.death.falseDeath) {
			return false;
		}
		stopReincarnation(self, game);
		self.setFalseDeath(false);
		return true;
	}

	/** Without a say on whether the unit is still counted, which a removed one is until it is gone. */
	static void stopReincarnation(final CUnit self, final CSimulation game) {
		if (!self.death.falseDeath) {
			return;
		}
		if (self.death.reincarnationTimer != null) {
			self.death.reincarnationTimer.kill(game);
		}
		if (self.death.reincarnationEffect != null) {
			self.death.reincarnationEffect.remove();
		}
	}

	/**
	 * Turns a unit just made by a script or an ability into a corpse that can be used at once, without a death:
	 * no death events, bounty or experience (CreateCorpse, Create Corpse, Exhume Corpses).
	 */
	static void becomeCorpse(final CUnit self, final CSimulation game) {
		becomeCorpse(self, game, false, false);
	}

	/**
	 * @param flesh   starts at the flesh decay, as a unit's corpse after its death animation (CreateCorpse, measured
	 *                on 1.29: gone after the flesh and the bone decay), else at the bone decay
	 * @param lasting never decays (the Graveyard's corpses, measured on 1.29)
	 */
	static void becomeCorpse(final CUnit self, final CSimulation game, final boolean flesh, final boolean lasting) {
		self.beginBehavior(game, null, true);
		self.orders.orderQueue.clear();
		self.killPathingInstance();
		game.getWorldCollision().removeUnit(self);
		final CPlayer player = game.getPlayer(self.playerIndex);
		if (self.food.foodMade != 0) {
			player.setUnitFoodMade(self, 0);
		}
		if (self.food.foodUsed != 0) {
			game.getPlayer(self.playerIndex).setUnitFoodUsed(self, 0);
		}
		self.life = 0;
		self.death.corpse = true;
		self.death.boneCorpse = !flesh;
		self.death.freshCorpse = flesh && self.isRaisable() && !self.unitType.isHero();
		self.death.lastingCorpse = lasting;
		self.death.deathTurnTick = game.getGameTurnTick();
		self.death.diedTurnTick = self.death.deathTurnTick;
		game.getWorldCollision().addUnit(self);
		self.stateNotifier.lifeChanged();
	}

	/**
	 * Stops a corpse as it is, or lets it decay again. Measured on 1.29: it does nothing to a unit that is alive or still
	 * falls, and a corpse that is let go lies as bones for their whole time, whatever its state was.
	 */
	static void suspendDecay(final CUnit self, final CSimulation game, final boolean suspended) {
		if (!self.isDead() || !self.death.corpse || self.unitType.isHero() || (self.death.decaySuspended == suspended)) {
			return;
		}
		self.death.decaySuspended = suspended;
		if (!suspended) {
			if (!self.death.boneCorpse) {
				self.death.boneCorpse = true;
				if (self.isRaisable() && !self.death.freshCorpse) {
					game.getWorldCollision().addUnit(self);
				}
			}
			resetCorpseDecay(self, game);
		}
	}

	/** A corpse its Graveyard no longer keeps decays from the start. */
	static void endLastingCorpse(final CUnit self, final CSimulation game) {
		if (self.death.lastingCorpse) {
			self.death.lastingCorpse = false;
			resetCorpseDecay(self, game);
		}
	}

	/**
	 * A corpse picked up by a Meat Wagon: hidden, out of the world and not decaying while it is carried. Measured on
	 * 1.29: whatever its state was, it comes out as bones.
	 */
	static void holdCorpse(final CUnit self, final CSimulation game) {
		game.getWorldCollision().removeUnit(self);
		self.placement.collisionRectangle = null;
		self.setHidden(true);
		self.death.lastingCorpse = false;
		self.death.decaySuspended = false;
		self.death.boneCorpse = true;
		resetCorpseDecay(self, game);
	}

	static void resetCorpseDecay(final CUnit self, final CSimulation game) {
		self.death.deathTurnTick = game.getGameTurnTick();
	}

	/**
	 * Puts a carried corpse back on the ground as a fresh corpse.
	 */
	static void releaseCorpse(final CUnit self, final CSimulation game, final float x, final float y) {
		self.setX(x);
		self.setY(y);
		resetCorpseDecay(self, game);
		game.getWorldCollision().addUnit(self);
		self.setHidden(false);
		game.unitRepositioned(self);
	}
}
