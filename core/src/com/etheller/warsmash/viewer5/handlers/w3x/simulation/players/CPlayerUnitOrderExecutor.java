package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorHoldPosition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderDropItemAtPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderDropItemAtTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

public class CPlayerUnitOrderExecutor implements CPlayerUnitOrderListener {
	private final CSimulation game;
	private final int playerIndex;
	private final CGameCacheSync.Receiver syncedValues = new CGameCacheSync.Receiver();

	public CPlayerUnitOrderExecutor(final CSimulation game, final int playerIndex) {
		this.game = game;
		this.playerIndex = playerIndex;
	}

	private boolean sharedControl(final CUnit unit) {
		boolean controlShared = this.game.getPlayer(unit.getPlayerIndex()).hasAlliance(this.playerIndex,
				CAllianceType.SHARED_CONTROL);
		if (!controlShared) {
			final CAbilityNeutralBuilding neutralBuildingData = unit.getNeutralBuildingData();
			if (neutralBuildingData != null) {
				final CUnit selectedPlayerUnit = neutralBuildingData.getSelectedPlayerUnit(this.playerIndex);
				if (selectedPlayerUnit != null) {
					controlShared = true;
				}
			}
		}
		return controlShared;
	}

	/** The command card's buttons: a script may have registered for this ability and order. */
	private void noteCommand(final CUnit unit, final int abilityHandleId, final int orderId) {
		if ((abilityHandleId == 0) || this.game.getCommandEvents().isEmpty()) {
			return;
		}
		final CAbility ability = this.game.getAbility(abilityHandleId);
		if (ability != null) {
			this.game.getCommandEvents().fire(this.game.getGlobalScope(), unit, ability.getAlias(), orderId);
		}
	}

	@Override
	public void issueTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final boolean queue) {
		final CUnit unit = this.game.getUnit(unitHandleId);
		if (unit == null) {
			return;
		}
		if ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit)) {
			noteCommand(unit, abilityHandleId, orderId);
			unit.order(this.game,
					new COrderTargetWidget(this.playerIndex, abilityHandleId, orderId, targetHandleId, queue), queue);
		}
	}

	@Override
	public void issueDropItemAtPointOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final float x, final float y, final boolean queue) {
		final CUnit unit = this.game.getUnit(unitHandleId);
		if (unit == null) {
			return;
		}
		if ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit)) {
			noteCommand(unit, abilityHandleId, orderId);
			unit.order(this.game, new COrderDropItemAtPoint(this.playerIndex, abilityHandleId, orderId, targetHandleId,
					new AbilityPointTarget(x, y), queue), queue);
		}
	}

	@Override
	public void issueDropItemAtTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetItemHandleId, final int targetHeroHandleId, final boolean queue) {
		final CUnit unit = this.game.getUnit(unitHandleId);
		if (unit == null) {
			return;
		}
		if ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit)) {
			noteCommand(unit, abilityHandleId, orderId);
			unit.order(this.game, new COrderDropItemAtTargetWidget(this.playerIndex, abilityHandleId, orderId,
					targetItemHandleId, targetHeroHandleId, queue), queue);
		}
	}

	@Override
	public void issuePointOrder(final int unitHandleId, final int abilityHandleId, final int orderId, final float x,
			final float y, final boolean queue) {
		final CUnit unit = this.game.getUnit(unitHandleId);
		if (unit == null) {
			return;
		}
		if ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit)) {
			noteCommand(unit, abilityHandleId, orderId);
			unit.order(this.game, new COrderTargetPoint(this.playerIndex, abilityHandleId, orderId,
					new AbilityPointTarget(x, y), queue), queue);
		}
	}

	@Override
	public void issueGroupPointOrder(final int[] unitHandleIds, final int[] abilityHandleIds, final int orderId,
			final float[] xs, final float[] ys, final boolean queue) {
		final List<CUnit> walkers = new ArrayList<>();
		for (int i = 0; i < unitHandleIds.length; i++) {
			issuePointOrder(unitHandleIds[i], abilityHandleIds[i], orderId, xs[i], ys[i], queue);
			final CUnit unit = this.game.getUnit(unitHandleIds[i]);
			if (!queue && (unit != null) && CGroupMove.canTakeSlot(unit)
					&& ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit))) {
				walkers.add(unit);
			}
		}
		CGroupMove.linkMoving(walkers, true);
	}

	@Override
	public void issueImmediateOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final boolean queue) {
		final CUnit unit = this.game.getUnit(unitHandleId);
		if (unit == null) {
			return;
		}
		if ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit)) {
			noteCommand(unit, abilityHandleId, orderId);
			if (abilityHandleId == 0) {
				if (unit.isChannelOrdersLocked() && ((orderId == OrderIds.stop) || (orderId == OrderIds.holdposition))) {
					return;
				}
				if (queue && ((orderId == OrderIds.stop) || (orderId == OrderIds.holdposition))) {
					unit.order(this.game, new COrderNoTarget(this.playerIndex, 0, orderId, true), true);
				}
				else if (orderId == OrderIds.stop) {
					// Measured on 1.29: a stop fires the order events like any other order.
					if (!unit.isDead()) {
						unit.fireOrderEvents(this.game, new COrderNoTarget(this.playerIndex, 0, orderId, false));
					}
					unit.order(this.game, null, false);
				}
				else if (orderId == OrderIds.holdposition) {
					unit.order(this.game, null, false);
					final CBehaviorHoldPosition holdPositionBehavior = unit.getHoldPositionBehavior();
					if (holdPositionBehavior != null) {
						unit.setDefaultBehavior(holdPositionBehavior);
					}
				}
			}
			else {
				unit.order(this.game, new COrderNoTarget(this.playerIndex, abilityHandleId, orderId, queue), queue);
			}
		}
	}

	@Override
	public void unitCancelTrainingItem(final int unitHandleId, final int cancelIndex) {
		final CUnit unit = this.game.getUnit(unitHandleId);
		if (unit == null) {
			return;
		}
		if ((this.playerIndex == unit.getPlayerIndex()) || sharedControl(unit)) {
			unit.cancelBuildQueueItemByOrder(this.game, cancelIndex);
		}
	}

	/** Only the events a player's own keys are come from a player, not its defeat or what its units do. */
	@Override
	public void issueGuiPlayerEvent(final int eventId) {
		final CPlayer player = this.game.getPlayer(this.playerIndex);
		final JassGameEventsWar3 eventType = JassGameEventsWar3.getByEventId(eventId);
		if (CPlayerCommandCheck.isGuiPlayerEvent(eventType)) {
			player.firePlayerEvents(CommonTriggerExecutionScope::guiPlayerEventTriggerScope, eventType);
		}
	}

	@Override
	public void selectUnits(final int[] deselectedUnitHandleIds, final int[] selectedUnitHandleIds) {
		this.game.selectUnits(this.playerIndex, deselectedUnitHandleIds, selectedUnitHandleIds);
	}

	@Override
	public void chatMessage(final int recipient, final int recipientPlayerIndex, final String message) {
		if ((message == null) || message.trim().isEmpty()) {
			return;
		}
		this.game.getPlayerCommandHost().chatMessage(this.playerIndex, recipient, recipientPlayerIndex, message);
		this.game.getPlayer(this.playerIndex).fireChatEvents(message);
	}

	@Override
	public void clickDialogButton(final int dialogHandleId, final int buttonHandleId) {
		this.game.getPlayerCommandHost().clickDialogButton(this.playerIndex, dialogHandleId, buttonHandleId);
	}

	@Override
	public void setAlliance(final int otherPlayerIndex, final int allianceType, final boolean value) {
		if (!isOtherPlayer(otherPlayerIndex) || (allianceType < 0)
				|| (allianceType > CAllianceType.SHARED_ADVANCED_CONTROL.ordinal())) {
			return;
		}
		final CAllianceType type = CAllianceType.VALUES[allianceType];
		final boolean visionOrControl = (type == CAllianceType.SHARED_VISION)
				|| (type == CAllianceType.SHARED_CONTROL) || (type == CAllianceType.SHARED_ADVANCED_CONTROL);
		if (!visionOrControl && this.game.isAllianceChangesLocked()) {
			return;
		}
		this.game.getPlayer(this.playerIndex).setAlliance(otherPlayerIndex, type, value);
	}

	@Override
	public void setAlliedVictory(final boolean value) {
		if (!this.game.isAllianceChangesLocked()) {
			this.game.getPlayer(this.playerIndex).setPlayerState(this.game, CPlayerState.ALLIED_VICTORY, value ? 1 : 0);
		}
	}

	@Override
	public void transferResources(final int otherPlayerIndex, final int gold, final int lumber) {
		if (!isOtherPlayer(otherPlayerIndex) || this.game.isResourceTradingLocked()) {
			return;
		}
		final CPlayer player = this.game.getPlayer(this.playerIndex);
		final CPlayer other = this.game.getPlayer(otherPlayerIndex);
		if (this.game.isResourceTradingAlliesOnly() && !player.hasAlliance(otherPlayerIndex, CAllianceType.PASSIVE)) {
			return;
		}
		final int goldToSend = Math.max(0, Math.min(gold, player.getGold()));
		player.setGold(player.getGold() - goldToSend);
		other.setGold(other.getGold() + goldToSend);
		// after the gold: a script that waits for it may have spent the lumber
		final int lumberToSend = Math.max(0, Math.min(lumber, player.getLumber()));
		player.setLumber(player.getLumber() - lumberToSend);
		other.setLumber(other.getLumber() + lumberToSend);
		player.addScore(CPlayerScore.GOLD_GIVEN, goldToSend);
		player.addScore(CPlayerScore.LUMBER_GIVEN, lumberToSend);
		other.addScore(CPlayerScore.GOLD_RECEIVED, goldToSend);
		other.addScore(CPlayerScore.LUMBER_RECEIVED, lumberToSend);
	}

	private boolean isOtherPlayer(final int otherPlayerIndex) {
		return (otherPlayerIndex >= 0) && (otherPlayerIndex < this.game.getGameData().getMaxPlayers())
				&& (otherPlayerIndex != this.playerIndex);
	}

	/** Only the events the command card's menus fire come from a player. */
	@Override
	public void fireGameEvent(final int eventId) {
		final JassGameEventsWar3 eventType = JassGameEventsWar3.getByEventId(eventId);
		if (CPlayerCommandCheck.isMenuGameEvent(eventType)) {
			this.game.fireGameEvent(eventType);
		}
	}

	@Override
	public void saveGame(final String saveName) {
		this.game.setSaveBasicFilename(saveName);
		this.game.fireGameEvent(JassGameEventsWar3.EVENT_GAME_SAVE);
	}

	/**
	 * 1.29: leaving keeps a result already given, otherwise it is a defeat.
	 */
	@Override
	public void leaveGame() {
		final CPlayer player = this.game.getPlayer(this.playerIndex);
		if (player.getRemovedResult() == null) {
			// Counted before the player is marked, from the game's own data, so a replay of the game agrees.
			int humans = 0;
			for (final CPlayer other : this.game.getPlayers()) {
				if ((other.getController() == CMapControl.USER) && (other.getSlotState() == CPlayerSlotState.PLAYING)) {
					humans++;
				}
			}
			player.setRemovedResult(CPlayerGameResult.DEFEAT);
			player.setSlotState(CPlayerSlotState.LEFT);
			if (humans >= 2) {
				// Another human is in the game: the map's rules learn that the player left, as in any multiplayer game.
				player.firePlayerEvents(CommonTriggerExecutionScope::triggerPlayerScope,
						JassGameEventsWar3.EVENT_PLAYER_LEAVE);
			}
		}
		this.game.getPlatformData().playerAway(this.playerIndex);
	}

	@Override
	public void cheat(final String cheat) {
		CReleaseCheats.apply(this.game, this.playerIndex, cheat);
	}

	@Override
	public void setGamePaused(final boolean paused) {
		this.game.getPlayerCommandHost().setGamePaused(this.playerIndex, paused);
	}

	@Override
	public void minimapSignal(final float x, final float y) {
		this.game.getPlayerCommandHost().minimapSignal(this.playerIndex, x, y);
	}

	@Override
	public void trackableEvent(final int trackableHandleId, final boolean hit) {
		for (final CTrackable trackable : this.game.getTrackables()) {
			if (trackable.getHandleId() == trackableHandleId) {
				if (hit) {
					trackable.hit(this.game.getGlobalScope());
				}
				else {
					trackable.track(this.game.getGlobalScope());
				}
				return;
			}
		}
	}

	@Override
	public void mouseEvent(final int eventId, final float x, final float y, final int button) {
		final JassGameEventsWar3 eventType = JassGameEventsWar3.getByEventId(eventId);
		if (!CPlayerCommandCheck.isMouseEvent(eventType)) {
			return;
		}
		this.game.getPlayer(this.playerIndex).firePlayerEvents(
				(type, trigger, player) -> CommonTriggerExecutionScope.playerMouseScope(type, trigger, player, x, y,
						button),
				eventType);
	}

	@Override
	public void syncData(final String prefix, final String data) {
		this.game.getPlatformData().dataArrived(prefix, data);
		if (CGameCacheSync.isCacheSync(prefix)) {
			if (this.game.getPlatformData().noteArrived(this.playerIndex, data)) {
				return;
			}
			final String[] sent = this.syncedValues.accept(data);
			if (sent != null) {
				firePlatformSync(sent[0], sent[1]);
			}
			return;
		}
		this.game.getPlayer(this.playerIndex).fireSyncEvents(prefix, data);
	}

	/** DzSyncData: the handlers of the prefix, whoever sent it, in the order they were registered in. */
	private void firePlatformSync(final String prefix, final String data) {
		final List<Trigger> triggers = this.game.getPlatformData().getSyncTriggers(prefix);
		if (triggers == null) {
			return;
		}
		for (final Trigger trigger : new ArrayList<>(triggers)) {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.playerSyncScope(trigger,
					this.game.getPlayer(this.playerIndex), prefix, data);
			this.game.getGlobalScope().queueTrigger(null, null, trigger, scope, scope);
		}
	}

	@Override
	public void keyEvent(final int key, final int metaKey, final boolean down) {
		this.game.getPlayer(this.playerIndex).fireKeyEvents(key, metaKey, down);
	}

	@Override
	public void frameEvent(final int frameId, final int eventType, final float value, final String text) {
		final CFrameEventHandler handler = this.game.getFrameEventHandler();
		if (handler != null) {
			handler.frameEvent(this.game.getPlayer(this.playerIndex), frameId, eventType, value, text);
		}
	}
}
