package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import java.util.List;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilitySoulTrap;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffectPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/**
 * Changing the owner of a unit, and rescuing it.
 */
final class CUnitOwnership {
	private CUnitOwnership() {
	}

	/** The owner of a trapped soul sees what its holder sees. */
	private static void moveSightOfSoulTrap(final CUnit self, final CSimulation simulation) {
		for (final CUnit holder : simulation.getUnits()) {
			for (final CUnitDeathReplacementEffect effect : holder.deathReplacementEffects
					.get(CUnitDeathReplacementEffectPriority.GENERALONDEATHACTIONS)) {
				CAbilitySoulTrap.moveSightToOwner(simulation, effect, self);
			}
		}
	}

	/**
	 * Gives the unit to another player as SetUnitOwner, Charm, Possession and Control Magic do. Measured on 1.29
	 * (unit-change-owner): food used and food made move with the unit, the order is dropped, its price and that of the
	 * queue of a building go back to the previous owner, and the change fires
	 * EVENT_UNIT_CHANGE_OWNER and the new owner's EVENT_PLAYER_UNIT_CHANGE_OWNER at once; giving a unit to its own
	 * player fires nothing.
	 */
	static void changeOwner(final CUnit self, final CSimulation simulation, final int newPlayerIndex, final boolean changeColor) {
		if (newPlayerIndex != self.playerIndex) {
			// First of all: a script that waits for the gold or the food may give the unit away itself.
			CUnitProduction.refundQueue(self, simulation);
		}
		final int previousPlayerIndex = self.playerIndex;
		if (newPlayerIndex == previousPlayerIndex) {
			if (changeColor) {
				simulation.changeUnitColor(self, newPlayerIndex);
			}
			return;
		}
		final CPlayer previousPlayer = simulation.getPlayer(previousPlayerIndex);
		final CPlayer newPlayer = simulation.getPlayer(newPlayerIndex);
		final boolean alive = !self.isDead();
		final boolean counted = CUnitProduction.isCounted(self);
		if (alive) {
			for (final War3ID upgradeUsed : self.unitType.getUpgradesUsed()) {
				final CUpgradeType upgradeType = simulation.getUpgradeData().getType(upgradeUsed);
				if ((upgradeType != null) && upgradeType.isTransferWithUnitOwnership()) {
					final int previousLevel = previousPlayer.getTechtreeUnlocked(upgradeUsed);
					if (previousLevel > newPlayer.getTechtreeUnlocked(upgradeUsed)) {
						newPlayer.setTechResearched(simulation, upgradeUsed, previousLevel);
					}
				}
			}
		}
		simulation.getUnitData().unapplyPlayerUpgradesToUnit(simulation, previousPlayerIndex, self.unitType, self);
		// before the food changes: the previous owner's food no longer starts what it has queued
		final Runnable foodRetry = previousPlayer.removeFoodWaiter(self);
		final boolean hero = simulation.getPlayerHeroes(previousPlayerIndex).remove(self);
		if (counted) {
			CUnitProduction.removeFromTechtree(self, simulation, previousPlayer);
		}
		simulation.leaveCreepCamps(self);
		self.setPlayerIndex(simulation, newPlayerIndex, changeColor);
		simulation.joinCreepCamps(self);
		if (self.isHidden()) {
			moveSightOfSoulTrap(self, simulation);
		}
		if (counted) {
			CUnitProduction.addToTechtree(self, simulation, newPlayer);
		}
		final int queueFoodUsed = CUnitProduction.moveQueueToOwner(self, simulation, previousPlayer, newPlayer);
		if (foodRetry != null) {
			newPlayer.addFoodWaiter(self, foodRetry);
		}
		if (hero) {
			simulation.getPlayerHeroes(newPlayerIndex).add(self);
		}
		simulation.getUnitData().applyPlayerUpgradesToUnit(simulation, newPlayerIndex, self.unitType, self);
		self.notifyUpgradesChanged();
		if (self.getHeroData() != null) {
			self.getHeroData().updateAttributeRegen(simulation, self);
		}
		previousPlayer.giveFoodTo(newPlayer, self.food.foodUsed, self.food.foodMade, queueFoodUsed);
		if (foodRetry != null) {
			// the new owner may have had the food all along, then no change of it would start the waiting item
			CUnitProduction.retryQueuedFood(self, simulation);
		}
		if (alive && !self.isChannelOrdersLocked()) {
			// 1.29 (unit-change-owner): the unit is idle at once, GetUnitCurrentOrder reads 0 and not stop. A channel that
			// disables the caster's other orders goes on under the new owner, as it does through a stop.
			self.orderIdleByEngine(simulation);
		}
		CUnitEvents.fireChangeOwnerEvents(self, simulation, previousPlayer, newPlayer);
	}

	static void creepOwnerChanged(final CUnit self, final CSimulation simulation, final int previousPlayerIndex) {
		final boolean wasCreep = simulation.isNeutralAggressive(previousPlayerIndex);
		if (wasCreep == simulation.isNeutralAggressive(self.playerIndex)) {
			return;
		}
		if (wasCreep) {
			releaseCreep(self, simulation);
		}
		CUnitAggro.updateCreepCamp(self, simulation);
	}

	/**
	 * A creep given to another player stops being one: it no longer sleeps at night or walks back to its camp,
	 * and a player can order it like any unit of its own.
	 */
	private static void releaseCreep(final CUnit self, final CSimulation simulation) {
		SimThreadGuard.assertSim();
		CUnitUpdate.wakeFromNaturalSleep(self, simulation);
		if (!self.aggro.guarding) {
			return;
		}
		self.aggro.guarding = false;
		self.aggro.guardReturn = CUnit.GUARD_RETURN_NONE;
		self.aggro.guardEngaged = false;
		self.aggro.guardAwayTick = -1;
		self.aggro.postFight = false;
		self.aggro.postFightFromArea = false;
	}

	/**
	 * A unit of a rescuable-controlled player is rescuable by the players it has ALLIANCE_RESCUABLE towards;
	 * SetUnitRescuable turns that on or off for one unit and one player, also for units of other players.
	 */
	static boolean isRescuableBy(final CUnit self, final CSimulation simulation, final int byPlayerIndex) {
		final int bit = 1 << byPlayerIndex;
		if ((self.rescue.unrescuableByPlayers & bit) != 0) {
			return false;
		}
		if ((self.rescue.rescuableByPlayers & bit) != 0) {
			return true;
		}
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		return (owner.getController() == CMapControl.RESCUABLE)
				&& owner.hasAlliance(byPlayerIndex, CAllianceType.RESCUABLE);
	}

	/**
	 * Measured on 1.29 (unit-rescue): the first tick a ground unit of a rescuing player stands within the rescue range
	 * (between 414 and 415 apart by default, also for larger units; flying units rescue nothing) the unit fires
	 * EVENT_UNIT_RESCUED and its owner's EVENT_PLAYER_UNIT_RESCUED. The ownership change itself is Blizzard.j's
	 * (RescueUnitBJ), and a rescued unit rescues the ones near it in turn.
	 */
	static void checkRescue(final CUnit self, final CSimulation simulation) {
		if ((self.rescue.rescuableByPlayers == 0)
				&& (simulation.getPlayer(self.playerIndex).getController() != CMapControl.RESCUABLE)) {
			return;
		}
		if (self.isDead() || self.hidden || self.isRemovedFromGame()
				|| ((simulation.getGameTurnTick() - self.rescue.lastRescueTick) < CUnit.RESCUE_REPEAT_TICKS)) {
			return;
		}
		final float range = self.rescue.rescueRange;
		final float x = self.getX();
		final float y = self.getY();
		final CUnit[] rescuer = { null };
		simulation.getWorldCollision().enumUnitsInRect(new Rectangle(x - range, y - range, range * 2, range * 2),
				(enumUnit) -> {
					if ((enumUnit.playerIndex != self.playerIndex) && !enumUnit.isDead() && !enumUnit.hidden
							&& !enumUnit.isRemovedFromGame()
							&& !enumUnit.isBuilding() && !enumUnit.isUnitType(CUnitTypeJass.FLYING)
							&& (StrictMath.hypot(enumUnit.getX() - x, enumUnit.getY() - y) <= range) && isRescuableBy(self, simulation, enumUnit.playerIndex)) {
						rescuer[0] = enumUnit;
						return true;
					}
					return false;
				});
		if (rescuer[0] == null) {
			return;
		}
		self.rescue.lastRescueTick = simulation.getGameTurnTick();
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_RESCUED);
		if (eventList != null) {
			for (final CWidgetEvent event : CEventLists.firing(eventList)) {
				event.fire(self, CommonTriggerExecutionScope.unitRescuedScope(JassGameEventsWar3.EVENT_UNIT_RESCUED,
						event.getTrigger(), self, rescuer[0], owner));
			}
		}
		owner.fireUnitRescuedEvents(self, rescuer[0]);
	}

}
