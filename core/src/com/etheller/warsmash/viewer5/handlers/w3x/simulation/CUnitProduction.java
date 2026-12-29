package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbilityDisableWhileUpgradingVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/**
 * Build queues, training, hero revival, research, upgrades and construction of a unit.
 */
public final class CUnitProduction {
	private CUnitProduction() {
	}

	/**
	 * Measured in 1.29: a trained unit goes to the first 32 cell, along the same square spiral as
	 * {@link #findNearestFreeCell} from the trainer's centre, whose lower left corner lies outside the trainer's whole
	 * pathing texture (its walkable border too), whatever the unit's collision size. The spiral's first leg turns with
	 * the rally point: none goes down, up and to the right goes up, up and to the left goes left, and so on. The
	 * centre must also be pathable for this unit, because the engine cannot move a unit off a blocked start.
	 */
	static void placeTrainedUnit(final CUnit self, final CSimulation simulation, final CUnit trainer, final AbilityTarget rallyPoint) {
		final ArgbImage trainerPathing = trainer.getUnitType().getBuildingPathingPixelMap();
		if (self.isBuilding() || !trainer.isBuilding() || (trainerPathing == null)) {
			self.nudgeAround(simulation, trainer);
			return;
		}
		final CWorldCollision collision = simulation.getWorldCollision();
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final float collisionSize = self.unitType.getCollisionSize();
		if (self.placement.collisionRectangle != null) {
			CWidget.tempRect.set(self.placement.collisionRectangle);
		}
		else {
			CWidget.tempRect.setSize(16, 16);
		}
		final float halfWidth = (trainerPathing.getWidth() * 32) / 2f;
		final float halfHeight = (trainerPathing.getHeight() * 32) / 2f;
		final float trainerX = trainer.getX();
		final float trainerY = trainer.getY();
		// For a unit that walks only cells on the cliff level of the structure count.
		final CTerrainData terrain = simulation.getTerrainData();
		final boolean walking = CUnitPlacement.isWalking(self.getMovementType());
		final int level = walking ? terrain.getNearestLayerHeight(trainerX, trainerY) : 0;
		int direction = 0;
		if ((rallyPoint != null) && (rallyPoint != trainer)) {
			final double rallyDx = rallyPoint.getX() - trainerX;
			final double rallyDy = rallyPoint.getY() - trainerY;
			if ((rallyDx != 0) || (rallyDy != 0)) {
				double angle = StrictMath.toDegrees(StrictMath.atan2(rallyDy, rallyDx));
				if (angle < 0) {
					angle += 360;
				}
				final int[] directionByQuadrant = { 2, 3, 0, 1 };
				direction = directionByQuadrant[Math.min(3, (int) (angle / 90))];
			}
		}
		final float baseX = (float) Math.floor(trainerX / 32f) * 32f;
		final float baseY = (float) Math.floor(trainerY / 32f) * 32f;
		final int[] stepX = { 0, 1, 0, -1 };
		final int[] stepY = { -1, 0, 1, 0 };
		int cellX = 0;
		int cellY = 0;
		for (int legLength = 1; legLength <= 128; legLength++) {
			for (int leg = 0; leg < 2; leg++) {
				for (int step = 0; step < legLength; step++) {
					final float cx = baseX + (cellX * 32f);
					final float cy = baseY + (cellY * 32f);
					if ((Math.abs(cx - trainerX) > halfWidth) || (Math.abs(cy - trainerY) > halfHeight)) {
						if (!CUnitPlacement.blockedByUnit(self, cx + 16f, cy + 16f, collision, pathingGrid, collisionSize,
								self.getMovementType())
								&& pathingGrid.isPathable(cx, cy, self.getMovementType(), collisionSize)
								&& pathingGrid.isPathable(cx + 16f, cy + 16f, self.getMovementType(), collisionSize)
								&& (!walking || (terrain.getNearestLayerHeight(cx + 16f, cy + 16f) == level))) {
							self.setPoint(cx + 16f, cy + 16f, collision, simulation.getRegionManager());
							simulation.unitRepositioned(self);
							return;
						}
					}
					cellX += stepX[direction];
					cellY += stepY[direction];
				}
				direction = (direction + 1) % 4;
			}
		}
		self.nudgeAround(simulation, trainer);
	}

	/**
	 * Puts an item at the end of the queue, not paid for yet; null when the queue is full. The events that its food
	 * runs may take it off again, see {@link #indexInQueue}.
	 */
	private static War3ID queue(final CUnit self, final CSimulation game, final War3ID rawcode,
			final QueueItemType queueItemType) {
		if (self.isRemovalPending() || self.isRemovedFromGame() || self.isDead()) {
			// Its queue is paid back at the end of the step, or was already.
			return null;
		}
		for (int i = 0; i < self.production.buildQueue.length; i++) {
			if (self.production.buildQueue[i] == null) {
				// an object of its own: it tells the item from others of the same kind
				final War3ID item = new War3ID(rawcode.getValue());
				if (queueItemType != QueueItemType.HERO_REVIVE) {
					game.getPlayer(self.playerIndex).addTechtreeInProgress(game, rawcode);
				}
				if (i == 0) {
					self.production.unpaidItem = item;
				}
				setBuildQueueItem(self, game, i, item, queueItemType);
				return item;
			}
		}
		return null;
	}

	/** Where the item stands in the queue by now, or -1 once it is off it. */
	private static int indexInQueue(final CUnit self, final War3ID item) {
		for (int i = 0; i < self.production.buildQueue.length; i++) {
			if (self.production.buildQueue[i] == item) {
				return i;
			}
		}
		return -1;
	}

	/** The item at the front if it is in progress, not waiting for food. */
	private static War3ID startedFront(final CUnit self) {
		return self.production.queuedUnitFoodPaid ? self.production.buildQueue[0] : null;
	}

	private static boolean canPay(final CPlayer player, final int gold, final int lumber) {
		return (player.getGold() >= gold) && (player.getLumber() >= lumber);
	}

	/**
	 * Whether the item just queued is to be paid for: not if the events of its food took it off the queue, and if they
	 * took the money for it, it comes off as well.
	 */
	private static boolean isStillToPay(final CUnit self, final CSimulation game, final CPlayer player,
			final War3ID item, final boolean couldPay, final int gold, final int lumber) {
		if (self.production.unpaidItem == item) {
			if (couldPay && !canPay(player, gold, lumber)) {
				fireBuildQueueStartEvents(self, game, cancelBuildQueueItem(self, game, indexInQueue(self, item), false));
			}
			self.production.unpaidItem = null;
		}
		return indexInQueue(self, item) >= 0;
	}

	/**
	 * Measured on 1.29: an item waiting at the front for food takes it as soon as the player's food used drops or food
	 * cap rises, in the middle of whatever changed it; raising the food cap ceiling alone does not wake it.
	 */
	static void retryQueuedFood(final CUnit self, final CSimulation game) {
		final CPlayer player = game.getPlayer(self.playerIndex);
		final War3ID rawcode = self.production.buildQueue[0];
		if ((rawcode == null) || self.production.queuedUnitFoodPaid || self.isDead()
				|| self.isRemovalPending() || self.isRemovedFromGame()) {
			player.removeFoodWaiter(self);
			return;
		}
		final int foodNeeded;
		if (self.production.buildQueueTypes[0] == QueueItemType.UNIT) {
			foodNeeded = game.getUnitData().getUnitType(rawcode).getFoodUsed();
		}
		else if (self.production.buildQueueTypes[0] == QueueItemType.HERO_REVIVE) {
			foodNeeded = game.getUnit(rawcode.getValue()).getUnitType().getFoodUsed();
		}
		else {
			foodNeeded = 0;
		}
		if ((player.getFoodUsed() + foodNeeded) <= player.getFoodCapLimit()) {
			player.removeFoodWaiter(self);
			self.production.queuedUnitFoodPaid = true;
			player.setFoodUsed(player.getFoodUsed() + foodNeeded);
			fireBuildQueueStartEvents(self, game, rawcode);
		}
	}

	/** Named, not a lambda: a saved game keeps who waits for food. */
	private static final class QueuedFoodRetry implements Runnable {
		private final CUnit unit;
		private final CSimulation game;

		private QueuedFoodRetry(final CUnit unit, final CSimulation game) {
			this.unit = unit;
			this.game = game;
		}

		@Override
		public void run() {
			retryQueuedFood(this.unit, this.game);
		}
	}

	/** For a save that did not keep who waits for food. */
	static void waitAgainForFood(final CUnit self, final CSimulation game) {
		if ((self.production.buildQueue[0] != null) && !self.production.queuedUnitFoodPaid && !self.isDead()) {
			game.getPlayer(self.playerIndex).addFoodWaiter(self, new QueuedFoodRetry(self, game));
		}
	}

	/**
	 * Measured on 1.29: the start events of a queue item fire when it begins progress at the front of the queue,
	 * after it was paid for, and not while it waits behind another item or for food. While the start events of an item
	 * that its own order put at the front run, the structure's current order is the unit type or research; it reads
	 * 0 again right after. An item that reaches the front when the one before it is done starts with order 0.
	 *
	 * @param rawcode the item that has begun, or null; events since then may have taken it off the front again
	 */
	static void fireBuildQueueStartEvents(final CUnit self, final CSimulation game, final War3ID rawcode) {
		if ((rawcode == null) || (rawcode != self.production.buildQueue[0])) {
			return;
		}
		switch (self.production.buildQueueTypes[0]) {
		case UNIT:
		case SACRIFICE:
			CUnitEvents.fireTrainEvents(self, game, JassGameEventsWar3.EVENT_UNIT_TRAIN_START,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_START, rawcode);
			break;
		case RESEARCH:
			CUnitEvents.fireResearchEvents(self, game, JassGameEventsWar3.EVENT_UNIT_RESEARCH_START,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_START, rawcode);
			break;
		case HERO_REVIVE:
			game.getUnit(rawcode.getValue()).fireHeroReviveEvents(game, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_START,
					JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_START);
			break;
		default:
			break;
		}
	}

	/** The start events of an item its own order put at the front of the queue. */
	private static void fireOrderedQueueStartEvents(final CUnit self, final CSimulation game, final War3ID rawcode) {
		if (rawcode == null) {
			return;
		}
		final int previousOrderId = self.getEventOrderId();
		self.setEventOrderId(rawcode.getValue());
		try {
			fireBuildQueueStartEvents(self, game, rawcode);
		}
		finally {
			self.setEventOrderId(previousOrderId);
		}
	}

	static float getBuildQueueTimeRemaining(final CUnit self, final CSimulation simulation) {
		if (!self.isBuildQueueActive()) {
			return 0;
		}
		return buildQueueItemTime(self, simulation, 0);
	}

	/** The seconds the item at the queue place takes from start to end; 0 for an empty place. */
	static float buildQueueItemTime(final CUnit self, final CSimulation simulation, final int index) {
		if (self.production.buildQueueTypes[index] == null) {
			return 0;
		}
		switch (self.production.buildQueueTypes[index]) {
		case RESEARCH: {
			final War3ID rawcode = self.production.buildQueue[index];
			final CUpgradeType trainedUnitType = simulation.getUpgradeData().getType(rawcode);
			return trainedUnitType.getBuildTime(simulation.getPlayer(self.playerIndex).getResearchStartLevel(rawcode));
		}
		case SACRIFICE:
		case UNIT: {
			final CUnitType trainedUnitType = simulation.getUnitData().getUnitType(self.production.buildQueue[index]);
			return trainedUnitType.getBuildTime();
		}
		case HERO_REVIVE: {
			return heroReviveTime(simulation, simulation.getUnit(self.production.buildQueue[index].getValue()));
		}
		default:
			return 0;
		}
	}

	static float heroReviveTime(final CSimulation simulation, final CUnit hero) {
		return simulation.getGameplayConstants().getHeroReviveTime(hero.getUnitType().getBuildTime(),
				hero.getHeroData().getHeroLevel())
				* simulation.getPlayer(hero.getPlayerIndex()).getHandicapReviveTime();
	}

	static void cancelBuildQueueItem(final CUnit self, final CSimulation game, final int cancelIndex) {
		cancelBuildQueueItem(self, game, cancelIndex, true);
	}

	/**
	 * The cancel order takes back the last item of the queue, not the one in progress.
	 */
	static void cancelLastBuildQueueItem(final CUnit self, final CSimulation game) {
		int index = self.production.buildQueueTypes.length - 1;
		while ((index > 0) && (self.production.buildQueueTypes[index] == null)) {
			index--;
		}
		cancelBuildQueueItemByOrder(self, game, index);
	}

	/**
	 * Measured on 1.29: while the cancel events of a queue item run, the cancel order is the structure's current
	 * order; it reads 0 again right after.
	 */
	static void cancelBuildQueueItemByOrder(final CUnit self, final CSimulation game, final int cancelIndex) {
		final int previousOrderId = self.getEventOrderId();
		self.setEventOrderId(OrderIds.cancel);
		try {
			cancelBuildQueueItem(self, game, cancelIndex, true);
		}
		finally {
			self.setEventOrderId(previousOrderId);
		}
	}

	/**
	 * Measured on 1.29: a building that dies refunds its queue and gives back the food before its death events, but
	 * fires no cancel events. So does one given to another player, to the player who had it, and one that is removed.
	 */
	static void refundQueue(final CUnit self, final CSimulation game) {
		for (int i = self.production.buildQueueTypes.length - 1; i >= 0; i--) {
			cancelBuildQueueItem(self, game, i, false);
		}
	}

	/**
	 * Takes an item off the queue and gives back what it cost. It is off before its food and its price are back: both run
	 * events of the player, in which a script may do anything to the queue.
	 *
	 * @return the item that began because the one before it was cancelled, or null
	 */
	static War3ID cancelBuildQueueItem(final CUnit self, final CSimulation game, final int cancelIndex,
			final boolean fireEvents) {
		final CUnitProductionState production = self.production;
		if ((cancelIndex < 0) || (cancelIndex >= production.buildQueueTypes.length)
				|| (production.buildQueueTypes[cancelIndex] == null)
				|| ((cancelIndex == 0) && production.queueFrontFinished)) {
			return null;
		}
		final War3ID item = production.buildQueue[cancelIndex];
		final QueueItemType cancelledType = production.buildQueueTypes[cancelIndex];
		if (fireEvents) {
			// Measured on 1.29: a queued item fires its cancel events too, and they see the player's
			// resources and food from before the refund.
			switch (cancelledType) {
			case UNIT:
			case SACRIFICE:
				CUnitEvents.fireTrainEvents(self, game, JassGameEventsWar3.EVENT_UNIT_TRAIN_CANCEL,
						JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_CANCEL, item);
				break;
			case RESEARCH:
				CUnitEvents.fireResearchEvents(self, game, JassGameEventsWar3.EVENT_UNIT_RESEARCH_CANCEL,
						JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_CANCEL, item);
				break;
			case HERO_REVIVE:
				game.getUnit(item.getValue()).fireHeroReviveEvents(game, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_CANCEL,
						JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_CANCEL);
				break;
			default:
				break;
			}
		}
		final int index = production.buildQueue[cancelIndex] == item ? cancelIndex : indexInQueue(self, item);
		if (index < 0) {
			// a cancel trigger already took it off
			return null;
		}
		final CPlayer player = game.getPlayer(self.playerIndex);
		// an item still waiting for food has none to give back
		final boolean foodPaid = (index == 0) && production.queuedUnitFoodPaid;
		final boolean heroToken = production.buildQueueHeroToken[index];
		final boolean paid = production.unpaidItem != item;
		final int levelPaid = production.buildQueueLevelPaid == null ? 0 : production.buildQueueLevelPaid[index];
		if (index == 0) {
			production.constructionProgress = 0.0f;
			player.removeFoodWaiter(self);
		}
		final CUnit freed = cancelledType == QueueItemType.SACRIFICE ? takeSacrifice(self, index) : null;
		takeOffQueue(self, index);
		final War3ID next = production.buildQueue[0];
		switch (cancelledType) {
		case RESEARCH: {
			if (paid) {
				final CUpgradeType upgradeType = game.getUpgradeData().getType(item);
				// a script may have changed the level since it was paid for
				final int level = levelPaid > 0 ? levelPaid - 1 : player.getTechtreeUnlocked(upgradeType.getTypeId());
				final float refundRate = game.getGameplayConstants().getResearchRefundRate();
				player.refund((int) (upgradeType.getGoldCost(level) * refundRate),
						(int) (upgradeType.getLumberCost(level) * refundRate));
			}
			player.removeTechtreeInProgress(game, item);
			break;
		}
		case UNIT: {
			final CUnitType unitType = game.getUnitData().getUnitType(item);
			if (foodPaid) {
				player.setFoodUsed(player.getFoodUsed() - unitType.getFoodUsed());
			}
			if (paid) {
				refundQueuedUnit(game, player, unitType, heroToken);
			}
			player.removeTechtreeInProgress(game, item);
			break;
		}
		case SACRIFICE: {
			if (freed != null) {
				showSacrifice(freed);
				if (!self.isDead() && (production.worker == freed)) {
					// It is free again: the end of this building must not fetch it back.
					final List<CUnit> left = production.sacrifices;
					production.worker = left.isEmpty() ? null : left.get(left.size() - 1);
				}
			}
			refundQueuedUnit(game, player, game.getUnitData().getUnitType(item), heroToken);
			player.removeTechtreeInProgress(game, item);
			break;
		}
		case HERO_REVIVE: {
			final CUnit hero = game.getUnit(item.getValue());
			final CUnitType unitType = hero.getUnitType();
			final CAbilityHero heroData = hero.getHeroData();
			if (foodPaid) {
				player.setFoodUsed(player.getFoodUsed() - unitType.getFoodUsed());
			}
			heroData.setReviving(false);
			if (paid) {
				final CGameplayConstants gameplayConstants = game.getGameplayConstants();
				final float refundRate = gameplayConstants.getReviveRefundRate();
				player.refund(
						(int) (gameplayConstants.getHeroReviveGoldCost(unitType.getGoldCost(), heroData.getHeroLevel())
								* refundRate),
						(int) (gameplayConstants.getHeroReviveLumberCost(unitType.getLumberCost(),
								heroData.getHeroLevel()) * refundRate));
			}
			break;
		}
		}
		War3ID started = null;
		if ((index == 0) && (production.buildQueue[0] == next)) {
			started = startFront(self, game);
			if (fireEvents) {
				fireBuildQueueStartEvents(self, game, started);
			}
		}
		self.stateNotifier.queueChanged();
		return started;
	}

	/**
	 * Ends the research at the front of the queue as finished, when its level was given by other means.
	 */
	public static void finishResearch(final CUnit self, final CSimulation game, final War3ID rawcode) {
		if ((self.production.buildQueueTypes[0] != QueueItemType.RESEARCH)
				|| !rawcode.equals(self.production.buildQueue[0])) {
			// a finish trigger of another building already changed the queue
			return;
		}
		self.production.constructionProgress = 0;
		final CPlayer player = game.getPlayer(self.playerIndex);
		final War3ID started = finishFront(self, game);
		player.removeTechtreeInProgress(game, rawcode);
		fireResearchFinished(self, game, rawcode, started);
	}

	/**
	 * What follows once a finished research is off the queue and its level is there.
	 *
	 * @param started the item that began after it, or null
	 */
	static void fireResearchFinished(final CUnit self, final CSimulation game, final War3ID rawcode,
			final War3ID started) {
		self.fireResearchFinishEvents(game, rawcode);
		game.researchFinishEvent(self, rawcode, game.getPlayer(self.playerIndex).getTechtreeUnlocked(rawcode));
		fireBuildQueueStartEvents(self, game, started);
		self.stateNotifier.queueChanged();
	}

	/**
	 * Takes the finished item off the front and begins the next one.
	 *
	 * @return the item that began, or null
	 */
	static War3ID finishFront(final CUnit self, final CSimulation game) {
		takeOffQueue(self, 0);
		return startFront(self, game);
	}

	/** Closes the gap an item leaves. A new front has to be begun by {@link #startFront}. */
	private static void takeOffQueue(final CUnit self, final int index) {
		final CUnitProductionState production = self.production;
		final int last = production.buildQueue.length - 1;
		for (int i = index; i < last; i++) {
			production.buildQueue[i] = production.buildQueue[i + 1];
			production.buildQueueTypes[i] = production.buildQueueTypes[i + 1];
			production.buildQueueHeroToken[i] = production.buildQueueHeroToken[i + 1];
		}
		if (production.buildQueueLevelPaid != null) {
			System.arraycopy(production.buildQueueLevelPaid, index + 1, production.buildQueueLevelPaid, index, last - index);
			production.buildQueueLevelPaid[last] = 0;
		}
		production.buildQueue[last] = null;
		production.buildQueueTypes[last] = null;
		production.buildQueueHeroToken[last] = false;
		if (index == 0) {
			production.queueFrontFinished = false;
			production.queuedUnitFoodPaid = false;
		}
	}

	private static War3ID startFront(final CUnit self, final CSimulation game) {
		if (self.isRemovalPending()) {
			// Nothing begins any more in a building that is about to go.
			return null;
		}
		final War3ID front = self.production.buildQueue[0];
		setBuildQueueItem(self, game, 0, front, self.production.buildQueueTypes[0]);
		return self.production.buildQueue[0] == front ? startedFront(self) : null;
	}

	/**
	 * A cancelled hero that was trained for a free hero token gives the token back, not its price.
	 */
	private static void refundQueuedUnit(final CSimulation game, final CPlayer player, final CUnitType unitType,
			final boolean heroToken) {
		if (heroToken) {
			player.setHeroTokens(player.getHeroTokens() + 1);
		}
		else {
			final float refundRate = game.getGameplayConstants().getTrainRefundRate();
			player.refund((int) (unitType.getGoldCost() * refundRate), (int) (unitType.getLumberCost() * refundRate));
		}
	}

	private static void payForQueuedUnit(final CUnit self, final CPlayer player, final CUnitType unitType,
			final War3ID item) {
		final boolean heroToken = unitType.isHero() && (player.getHeroTokens() > 0);
		self.production.buildQueueHeroToken[indexInQueue(self, item)] = heroToken;
		if (heroToken) {
			player.setHeroTokens(player.getHeroTokens() - 1);
		}
		else {
			player.chargeFor(unitType);
		}
	}

	static void setBuildQueueItem(final CUnit self, final CSimulation game, final int index, final War3ID rawcode,
			final QueueItemType queueItemType) {
		self.production.buildQueue[index] = rawcode;
		self.production.buildQueueTypes[index] = queueItemType;
		final CPlayer player = game.getPlayer(self.playerIndex);
		if (index == 0) {
			self.production.queueFrontFinished = false;
			self.production.queuedUnitFoodPaid = true;
			player.removeFoodWaiter(self);
			if (rawcode != null) {
				if (queueItemType == QueueItemType.UNIT) {
					final CUnitType unitType = game.getUnitData().getUnitType(self.production.buildQueue[index]);
					if (unitType.getFoodUsed() != 0) {
						final int newFoodUsed = player.getFoodUsed() + unitType.getFoodUsed();
						if (newFoodUsed <= player.getFoodCapLimit()) {
							player.setFoodUsed(newFoodUsed);
						} else {
							self.production.queuedUnitFoodPaid = false;
							player.addFoodWaiter(self, new QueuedFoodRetry(self, game));
							game.getCommandErrorListener().showInterfaceError(self.playerIndex,
									player.getFoodErrorKey(unitType.getFoodUsed()));
						}
					}
				} else if (queueItemType == QueueItemType.HERO_REVIVE) {
					final CUnitType unitType = game.getUnit(self.production.buildQueue[index].getValue()).getUnitType();
					if (unitType.getFoodUsed() != 0) {
						final int newFoodUsed = player.getFoodUsed() + unitType.getFoodUsed();
						if (newFoodUsed <= player.getFoodCapLimit()) {
							player.setFoodUsed(newFoodUsed);
						} else {
							self.production.queuedUnitFoodPaid = false;
							player.addFoodWaiter(self, new QueuedFoodRetry(self, game));
							game.getCommandErrorListener().showInterfaceError(self.playerIndex,
									player.getFoodErrorKey(unitType.getFoodUsed()));
						}
					}
				}
			}
		}
	}

	/** A script can name a unit type that does not exist: nothing is trained then. */
	static void queueTrainingUnit(final CUnit self, final CSimulation game, final War3ID rawcode) {
		final CPlayer player = game.getPlayer(self.playerIndex);
		final CUnitType unitType = game.getUnitData().getUnitType(rawcode);
		if (unitType == null) {
			return;
		}
		final boolean heroToken = unitType.isHero() && (player.getHeroTokens() > 0);
		final int goldCost = heroToken ? 0 : unitType.getGoldCost();
		final int lumberCost = heroToken ? 0 : unitType.getLumberCost();
		final boolean couldPay = canPay(player, goldCost, lumberCost);
		final War3ID item = queue(self, game, rawcode, QueueItemType.UNIT);
		if (item == null) {
			return;
		}
		final War3ID started = startedFront(self);
		if (isStillToPay(self, game, player, item, couldPay, goldCost, lumberCost)) {
			payForQueuedUnit(self, player, unitType, item);
			if (started == item) {
				fireOrderedQueueStartEvents(self, game, item);
			}
		}
	}

	/** The unit inside for the sacrifice at this place of the queue, which no longer waits for it. */
	static CUnit takeSacrifice(final CUnit self, final int queueIndex) {
		int index = 0;
		for (int i = 0; i < queueIndex; i++) {
			if (self.production.buildQueueTypes[i] == QueueItemType.SACRIFICE) {
				index++;
			}
		}
		final List<CUnit> sacrifices = self.production.sacrifices;
		return index < sacrifices.size() ? sacrifices.remove(index) : self.getWorker();
	}

	private static void showSacrifice(final CUnit sacrifice) {
		if (!sacrifice.isRemovedFromGame() && !sacrifice.isRemovalPending()) {
			sacrifice.setHidden(false);
		}
	}

	static void queueSacrificingUnit(final CUnit self, final CSimulation game, final War3ID rawcode, final CUnit sacrifice) {
		if (self.isDead() || self.isRemovedFromGame()) {
			// Lost in the events of the sacrifice: the unit stays outside.
			return;
		}
		final CUnitType unitType = game.getUnitData().getUnitType(rawcode);
		if ((unitType == null) || (sacrifice == null)) {
			return;
		}
		final War3ID item = queue(self, game, rawcode, QueueItemType.SACRIFICE);
		if (item != null) {
			self.production.unpaidItem = null;
			sacrifice.setHidden(true);
			self.setWorker(sacrifice, true);
			self.production.sacrifices.add(sacrifice);
			final boolean first = self.production.buildQueue[0] == item;
			payForQueuedUnit(self, game.getPlayer(self.playerIndex), unitType, item);
			if (first) {
				fireOrderedQueueStartEvents(self, game, item);
			}
		}
	}

	static void queueRevivingHero(final CUnit self, final CSimulation game, final CUnit hero) {
		final CAbilityHero heroData = hero == null ? null : hero.getHeroData();
		if ((heroData == null) || heroData.isReviving()) {
			return;
		}
		final CPlayer player = game.getPlayer(self.playerIndex);
		final int goldCost = game.getGameplayConstants().getHeroReviveGoldCost(hero.getUnitType().getGoldCost(),
				heroData.getHeroLevel());
		final int lumberCost = game.getGameplayConstants().getHeroReviveLumberCost(hero.getUnitType().getLumberCost(),
				heroData.getHeroLevel());
		final boolean couldPay = canPay(player, goldCost, lumberCost);
		heroData.setReviving(true);
		final War3ID item = queue(self, game, new War3ID(hero.getHandleId()), QueueItemType.HERO_REVIVE);
		if (item == null) {
			heroData.setReviving(false);
			return;
		}
		final War3ID started = startedFront(self);
		if (isStillToPay(self, game, player, item, couldPay, goldCost, lumberCost)) {
			player.charge(goldCost, lumberCost);
			if (started == item) {
				fireBuildQueueStartEvents(self, game, item);
			}
		}
	}

	/** Takes a hero that comes back by other means, or is removed, out of the queue of the building that revives it. */
	static void cancelRevival(final CUnit hero, final CSimulation game, final boolean fireEvents) {
		final CAbilityHero heroData = hero.getHeroData();
		if ((heroData == null) || !heroData.isReviving()) {
			return;
		}
		final int handleId = hero.getHandleId();
		for (final CUnit building : new ArrayList<>(game.getUnitsIncludingNew())) {
			for (int i = building.production.queueFrontFinished ? 1 : 0; i < building.production.buildQueueTypes.length; i++) {
				if ((building.production.buildQueueTypes[i] == QueueItemType.HERO_REVIVE)
						&& (building.production.buildQueue[i].getValue() == handleId)) {
					final War3ID started = cancelBuildQueueItem(building, game, i, fireEvents);
					if (!fireEvents) {
						fireBuildQueueStartEvents(building, game, started);
					}
					return;
				}
			}
		}
	}

	/**
	 * Brings a dead hero back next to the building that revives it (altar or tavern). Food and costs are the
	 * caller's.
	 */
	static void reviveHeroAt(final CUnit self, final CSimulation game, final CUnit reviver, final float lifeFactor,
			final float manaFactor, final float manaStart) {
		final CAbilityHero heroData = self.getHeroData();
		heroData.setReviving(false);
		heroData.setAwaitingRevive(false);
		// A hero revived from its own death trigger is still in the collision where it died, and one with raisable
		// bones is in the corpse tree.
		game.getWorldCollision().removeUnit(self);
		self.death.corpse = false;
		self.death.boneCorpse = false;
		self.death.freshCorpse = false;
		self.death.deathTurnTick = 0;
		self.death.explodingBuffs = 0;
		self.death.explodingBuffId = null;
		self.setX(reviver.getX());
		self.setY(reviver.getY());
		game.getWorldCollision().addUnit(self);
		self.setPoint(reviver.getX(), reviver.getY(), game.getWorldCollision(), game.getRegionManager());
		self.setHidden(false);
		leaveFormOfDeath(self, game);
		unlockTechtreeOnRevive(self, game);
		self.setLife(game, self.getMaximumLife() * lifeFactor);
		game.takeShadowPoolIds(self);
		self.setMana((self.getMaximumMana() * manaFactor) + (manaStart * self.unitType.getManaInitial()));
		CUnitStats.startNewUnitRegen(self, game);
		self.nudgeAround(game, reviver);
		game.unitRepositioned(self); // dont blend animation
	}

	static void leaveFormOfDeath(final CUnit self, final CSimulation game) {
		if (self.death.betweenHeights) {
			self.death.betweenHeights = false;
			self.setFlyHeight(self.unitType.getDefaultFlyingHeight());
		}
		final ABTimedTransformationBuff form = self.death.formUntilRevived;
		self.death.formUntilRevived = null;
		if (form != null) {
			form.leaveForm(game, self, false);
		}
	}

	/**
	 * Counts what the building has queued as in progress for its new owner, and no longer for the previous one.
	 *
	 * @return the food of the queue, which is still to be moved
	 */
	static int moveQueueToOwner(final CUnit self, final CSimulation game, final CPlayer previousPlayer,
			final CPlayer newPlayer) {
		for (int i = self.production.queueFrontFinished ? 1 : 0; i < self.production.buildQueue.length; i++) {
			if ((self.production.buildQueueTypes[i] != null)
					&& (self.production.buildQueueTypes[i] != QueueItemType.HERO_REVIVE)) {
				previousPlayer.removeTechtreeInProgress(game, self.production.buildQueue[i]);
				newPlayer.addTechtreeInProgress(game, self.production.buildQueue[i]);
			}
		}
		return queueFoodUsed(self, game);
	}

	/** The food the owner of the building pays for the unit in training or the hero being revived. */
	private static int queueFoodUsed(final CUnit self, final CSimulation game) {
		if (!self.production.queuedUnitFoodPaid || self.production.queueFrontFinished) {
			return 0;
		}
		if (self.production.buildQueueTypes[0] == QueueItemType.UNIT) {
			return game.getUnitData().getUnitType(self.production.buildQueue[0]).getFoodUsed();
		}
		if (self.production.buildQueueTypes[0] == QueueItemType.HERO_REVIVE) {
			return game.getUnit(self.production.buildQueue[0].getValue()).getUnitType().getFoodUsed();
		}
		return 0;
	}

	/** An image in a game saved by an older version has no mark of its own; nor has a corpse that was animated. */
	static boolean isLeftOutOfTechtree(final CUnit self) {
		return self.leftOutOfTechtree || self.illusionState.illusion || self.death.animatedCorpse;
	}

	/**
	 * Whether its player's techtree counts the unit now: a living one or one that is about to reincarnate, but none that
	 * is left out and none that was removed.
	 */
	static boolean isCounted(final CUnit self) {
		return canBeCounted(self) && (!self.isDead() || self.death.falseDeath);
	}

	static boolean canBeCounted(final CUnit self) {
		return !isLeftOutOfTechtree(self) && !self.isRemovedFromGame();
	}

	/** Counts a living unit in its player's techtree: as the type it is, being built or being upgraded to. */
	static void addToTechtree(final CUnit self, final CSimulation game, final CPlayer player) {
		if (isLeftOutOfTechtree(self)) {
			return;
		}
		if (self.production.constructing) {
			player.addTechtreeInProgress(game, typeInProgress(self));
		}
		if (!self.isConstructing()) {
			player.addTechtreeUnlocked(game, self.unitType.getTypeId());
			for (final War3ID upgradedFromTypeId : self.production.upgradedFromTypeIds) {
				player.addTechtreeUnlocked(game, upgradedFromTypeId);
			}
		}
	}

	/** Takes back what {@link #addToTechtree} counted. */
	static void removeFromTechtree(final CUnit self, final CSimulation game, final CPlayer player) {
		if (isLeftOutOfTechtree(self)) {
			return;
		}
		if (self.production.constructing) {
			player.removeTechtreeInProgress(game, typeInProgress(self));
		}
		removeFinishedFromTechtree(self, game, player);
	}

	/** Only the finished types, of a unit whose construction or upgrade has already been taken back. */
	static void removeFinishedFromTechtree(final CUnit self, final CSimulation game, final CPlayer player) {
		if (!self.isConstructing() && !isLeftOutOfTechtree(self)) {
			player.removeTechtreeUnlocked(game, self.unitType.getTypeId());
			for (final War3ID upgradedFromTypeId : self.production.upgradedFromTypeIds) {
				player.removeTechtreeUnlocked(game, upgradedFromTypeId);
			}
		}
	}

	private static War3ID typeInProgress(final CUnit self) {
		return self.isUpgrading() ? self.production.upgradeIdType : self.unitType.getTypeId();
	}

	/** Still dead, but in the type it comes back with. One brought back while it reincarnates is counted already. */
	static void unlockTechtreeOnRevive(final CUnit self, final CSimulation game) {
		if (CUnitDeath.endReincarnation(self, game)) {
			return;
		}
		self.leftOutOfTechtree = false;
		final CPlayer player = game.getPlayer(self.playerIndex);
		player.addTechtreeUnlocked(game, self.unitType.getTypeId());
		for (final War3ID upgradedFromTypeId : self.production.upgradedFromTypeIds) {
			player.addTechtreeUnlocked(game, upgradedFromTypeId);
		}
	}

	/**
	 * ReviveHero from a script: the hero comes back at the point with the same life and mana rules as an altar.
	 */
	static void reviveHeroAtPoint(final CUnit self, final CSimulation game, final float x, final float y, final boolean doEyecandy) {
		// An altar would revive the living hero once more.
		final boolean dead = self.isDead();
		cancelRevival(self, game, true);
		// Measured on 1.29: a script revive runs the start events with the hero still dead and the finish events
		// once it is back, without paying anything.
		self.fireHeroReviveEvents(game, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_START,
				JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_START);
		cancelRevival(self, game, true);
		if ((self.isDead() != dead) || self.isRemovalPending()) {
			// A trigger of these events revived or removed it.
			return;
		}
		final CAbilityHero heroData = self.getHeroData();
		heroData.setReviving(false);
		heroData.setAwaitingRevive(false);
		// A hero revived from its own death trigger is still in the collision where it died, and one with raisable
		// bones is in the corpse tree.
		game.getWorldCollision().removeUnit(self);
		self.death.corpse = false;
		self.death.boneCorpse = false;
		self.death.freshCorpse = false;
		self.death.deathTurnTick = 0;
		self.death.explodingBuffs = 0;
		self.death.explodingBuffId = null;
		self.setX(x);
		self.setY(y);
		game.getWorldCollision().addUnit(self);
		self.setPoint(x, y, game.getWorldCollision(), game.getRegionManager());
		self.setHidden(false);
		leaveFormOfDeath(self, game);
		unlockTechtreeOnRevive(self, game);
		self.setLife(game, self.getMaximumLife());
		// It was entered among the dead above.
		game.getWorldCollision().addUnit(self);
		game.takeShadowPoolIds(self);
		final CGameplayConstants gameplayConstants = game.getGameplayConstants();
		self.setMana(Math.min(self.getMaximumMana(),
				(self.getMaximumMana() * gameplayConstants.getHeroReviveManaFactor())
						+ (gameplayConstants.getHeroReviveManaStart() * self.unitType.getManaInitial())));
		CUnitStats.startNewUnitRegen(self, game);
		// Measured on 1.29: a hero revived by script uses its food again at once.
		game.countFood(self);
		game.unitRepositioned(self);
		game.heroScriptReviveEvent(self, doEyecandy);
		self.fireHeroReviveEvents(game, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_FINISH,
				JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH);
	}

	static void queueResearch(final CUnit self, final CSimulation game, final War3ID rawcode) {
		final War3ID item = queue(self, game, rawcode, QueueItemType.RESEARCH);
		if (item != null) {
			// a research uses no food: nothing ran since then
			self.production.unpaidItem = null;
			final boolean first = self.production.buildQueue[0] == item;
			final CPlayer player = game.getPlayer(self.playerIndex);
			if (self.production.buildQueueLevelPaid == null) {
				self.production.buildQueueLevelPaid = new int[self.production.buildQueue.length];
			}
			self.production.buildQueueLevelPaid[indexInQueue(self, item)] = player.getTechtreeUnlocked(rawcode) + 1;
			player.chargeFor(game.getUpgradeData().getType(rawcode));
			if (first) {
				fireOrderedQueueStartEvents(self, game, item);
			}
		}
	}

	static interface RallyProvider {
		float getX();

		float getY();
	}

	/**
	 * Measured: a Castle placed by script trains a Spell Breaker that requires a Keep, as an upgraded
	 * Castle would.
	 */
	static void unlockUpgradedFromTypes(final CUnit self, final CSimulation simulation, final CPlayer player) {
		for (final War3ID upgradedFromTypeId : simulation.getUnitData().getUpgradedFromTypeIds(self.typeId)) {
			self.production.upgradedFromTypeIds.add(upgradedFromTypeId);
			player.addTechtreeUnlocked(simulation, upgradedFromTypeId);
		}
	}

	/**
	 * Measured on 1.29: with a damage refund penalty a cancel pays back only the share of the maximum life not lost to
	 * damage since the construction or upgrade began (life set by a script is no damage).
	 */
	static float undamagedShare(final CUnit self) {
		final int maximumLife = self.getMaximumLife();
		if (maximumLife <= 0) {
			return 1.0f;
		}
		return Math.max(0.0f, 1.0f - (self.production.constructionDamage / maximumLife));
	}

	static void cancelConstruction(final CUnit self, final CSimulation game) {
		float refundRate = game.getGameplayConstants().getConstructionRefundRate();
		if (game.getGameplayConstants().isConstructionDamageRefundPenalty()) {
			refundRate *= undamagedShare(self);
		}
		game.getPlayer(self.playerIndex).refund((int) (self.unitType.getGoldCost() * refundRate),
				(int) (self.unitType.getLumberCost() * refundRate));
		self.setLife(game, 0);
		final CPlayer player = game.getPlayer(self.playerIndex);
		final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_CONSTRUCT_CANCEL);
		if (eventList != null) {
			for (final CWidgetEvent event : CEventLists.firing(eventList)) {
				event.fire(self, CommonTriggerExecutionScope.unitConstructCancelScope(
						JassGameEventsWar3.EVENT_UNIT_CONSTRUCT_CANCEL, event.getTrigger(), self, player));
			}
		}
		player.firePlayerUnitEvents(self,
				(eventType, trigger, unit) -> CommonTriggerExecutionScope.unitConstructCancelScope(eventType, trigger,
						unit, player),
				JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_CANCEL);
	}

	static void cancelUpgrade(final CUnit self, final CSimulation game) {
		if (self.production.upgradeIdType == null) {
			return;
		}
		// Measured on 1.29: the upgrade cancel event sees the cancel order as the structure's order.
		final int previousOrderId = self.getEventOrderId();
		self.setEventOrderId(OrderIds.cancel);
		try {
			float refundRate = game.getGameplayConstants().getUpgradeRefundRate();
			if (game.getGameplayConstants().isUpgradeDamageRefundPenalty()) {
				refundRate *= undamagedShare(self);
			}
			revertUpgrade(self, game, refundRate);
		}
		finally {
			self.setEventOrderId(previousOrderId);
		}
	}

	static void revertUpgrade(final CUnit self, final CSimulation game, final float refundRate) {
		endUpgrade(self, game, self.production.unpaidItem == self.production.upgradeIdType ? 0 : refundRate);
		CUnitEvents.firePlayerThenUnitEvents(self, game, JassGameEventsWar3.EVENT_UNIT_UPGRADE_CANCEL,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_CANCEL);
	}

	/** The building is what it was before its food and the price are given back: both run events of the player. */
	private static void endUpgrade(final CUnit self, final CSimulation game, final float refundRate) {
		final War3ID upgradeIdType = self.production.upgradeIdType;
		final CPlayer player = game.getPlayer(self.playerIndex);
		self.production.upgradeIdType = null;
		self.production.constructing = false;
		self.production.constructionProgress = 0;
		final Iterator<CAbility> abilityIterator = self.abilities.iterator();
		while (abilityIterator.hasNext()) {
			final CAbility ability = abilityIterator.next();
			if (ability instanceof CAbilityBuildInProgress) {
				abilityIterator.remove();
			} else {
				ability.setDisabled(false, CAbilityDisableType.CONSTRUCTION);
				ability.hideIconWhileBuilding(false);
			}
		}
		self.checkDisabledAbilities(game, false);
		game.unitCancelUpgradingEvent(self, upgradeIdType);
		self.unitAnimationListener.playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 0.0f, true);

		final CUnitType upgradeUnitType = game.getUnitData().getUnitType(upgradeIdType);
		final int goldCost = upgradeGoldCost(self, game, upgradeUnitType);
		final int lumberCost = upgradeLumberCost(self, game, upgradeUnitType);
		player.setUnitFoodUsed(self, self.unitType.getFoodUsed());
		player.refund((int) (goldCost * refundRate), (int) (lumberCost * refundRate));
	}

	private static int upgradeGoldCost(final CUnit self, final CSimulation game, final CUnitType upgradeUnitType) {
		return upgradeUnitType.getGoldCost()
				- (game.getGameplayConstants().isRelativeUpgradeCosts() ? self.unitType.getGoldCost() : 0);
	}

	private static int upgradeLumberCost(final CUnit self, final CSimulation game, final CUnitType upgradeUnitType) {
		return upgradeUnitType.getLumberCost()
				- (game.getGameplayConstants().isRelativeUpgradeCosts() ? self.unitType.getLumberCost() : 0);
	}

	/**
	 * Adds a step's progress to the running construction or upgrade. The speed is given for the time that is left at that
	 * moment and one second more. A script that sets the progress back does not give it anew, so the progress then
	 * stops before the end until a worker comes or goes or the work is paused and resumed. Measured on 1.29 with a
	 * Farm of one builder, set to 10 % after 20 s: full life, but not finished 97 s later. Buildings that build
	 * themselves and upgrades follow the same rule here, without a measurement of their own.
	 *
	 * @param speed the progress all who build it make together in a second
	 */
	static void advanceConstruction(final CUnit self, final CSimulation game, final float progress,
			final float speed) {
		final CUnitProductionState production = self.production;
		production.endWaitsForWork = false;
		if (production.progressLeft == 0) {
			production.progressLeft = Math.max(0, self.getConstructionDuration(game) - production.constructionProgress)
					+ speed;
		}
		if (production.progressLeft > progress) {
			production.progressLeft -= progress;
			production.constructionProgress += progress;
		}
		else if (production.progressLeft > 0) {
			production.constructionProgress += production.progressLeft;
			production.progressLeft = -1;
		}
	}

	/**
	 * A building that was just begun has the starting life once the scripts of its start event have run, whatever life they
	 * gave it, unless they were its end.
	 */
	public static void setStartingLife(final CUnit self, final CSimulation game) {
		if (!self.isDead()) {
			self.setLife(game, self.getMaximumLife() * WarsmashConstants.BUILDING_CONSTRUCT_START_LIFE);
		}
	}

	/** What the scripts' natives do: the life of a new building follows the percentage, that of an upgraded one stays. */
	static void setConstructionPercent(final CUnit self, final CSimulation game, final int percent) {
		if (self.isDead()) {
			// The ruin of a building that was never finished is not built on.
			return;
		}
		final CUnitProductionState production = self.production;
		final float fraction = Math.max(0, Math.min(100, percent)) / 100f;
		production.constructionProgress = self.getConstructionDuration(game) * fraction;
		final boolean worked = production.constructingPaused
				? (production.worker != null) || (self.getPowerWorkers() > 0)
				: !self.blocked.constructionBlocked;
		production.endWaitsForWork = (fraction >= 1) && !worked;
		if (!self.isUpgrading()) {
			// Measured: the life is set to the starting life plus the same fraction of the maximum, so a building set
			// to 99 % finishes at full life.
			self.setLife(game, Math.min(self.getMaximumLife(),
					self.getMaximumLife() * (WarsmashConstants.BUILDING_CONSTRUCT_START_LIFE + fraction)));
		}
	}

	static void beginUpgrade(final CUnit self, final CSimulation game, final War3ID rawcode) {
		// an object of its own: it tells this upgrade from a later one to the same type
		final War3ID upgradeIdType = new War3ID(rawcode.getValue());
		self.production.upgradeIdType = upgradeIdType;
		self.production.unpaidItem = upgradeIdType;
		self.production.constructing = true;
		self.production.progressLeft = 0;
		self.production.endWaitsForWork = false;
		self.production.constructionProgress = 0;
		self.production.constructionDamage = 0;
		self.add(game, new CAbilityBuildInProgress(game.getHandleIdAllocator().createId()));
		for (final CAbility ability : self.getAbilities()) {
			ability.visit(AbilityDisableWhileUpgradingVisitor.INSTANCE);
		}
		self.checkDisabledAbilities(game, true);
		final CPlayer player = game.getPlayer(self.playerIndex);
		player.addTechtreeInProgress(game, rawcode);
		game.unitUpgradingEvent(self, rawcode);
		self.unitAnimationListener.playAnimation(true, PrimaryTag.BIRTH, SequenceUtils.EMPTY, 0.0f, true);

		// Food and price come last: both run events of the player, in which a script may end the upgrade.
		final CUnitType upgradeUnitType = game.getUnitData().getUnitType(rawcode);
		final int goldCost = upgradeGoldCost(self, game, upgradeUnitType);
		final int lumberCost = upgradeLumberCost(self, game, upgradeUnitType);
		final boolean couldPay = canPay(player, goldCost, lumberCost);
		player.setUnitFoodUsed(self, upgradeUnitType.getFoodUsed());
		self.production.unpaidItem = null;
		if (isUpgradingBy(self, upgradeIdType) && !player.charge(goldCost, lumberCost) && couldPay) {
			// the events of the food took the money for it
			player.removeTechtreeInProgress(game, rawcode);
			endUpgrade(self, game, 0);
			return;
		}
		if (!isUpgradingBy(self, upgradeIdType)) {
			return;
		}
		// Measured: the upgrade start event sees the upgrade order (the new type) as the structure's order.
		final int previousOrderId = self.getEventOrderId();
		self.setEventOrderId(rawcode.getValue());
		try {
			CUnitEvents.firePlayerThenUnitEvents(self, game, JassGameEventsWar3.EVENT_UNIT_UPGRADE_START,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_START);
		}
		finally {
			self.setEventOrderId(previousOrderId);
		}
	}

	private static boolean isUpgradingBy(final CUnit self, final War3ID upgradeIdType) {
		return (self.production.upgradeIdType == upgradeIdType) && !self.isDead() && !self.isRemovalPending();
	}

}
