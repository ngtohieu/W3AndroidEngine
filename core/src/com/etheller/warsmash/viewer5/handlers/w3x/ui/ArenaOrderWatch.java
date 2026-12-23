package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.IntConsumer;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.input.touch.TouchInputRouter;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Passes every input of the player on unchanged and tells which units it gave an order or brought into the selection,
 * so that the Hero Arena scheme's camera can go back to the hero whenever the player acts with it, and which orders
 * they were, so that its locked target can follow the player's attacks.
 */
final class ArenaOrderWatch implements CPlayerUnitOrderListener {
	/** Told every order after it went on to the game. */
	interface Orders {
		/** An order on a unit, item or tree. */
		void targetOrder(int unitHandleId, int abilityHandleId, int orderId, int targetHandleId);

		/** An order on a point, an immediate order or an item drop. */
		void otherOrder(int unitHandleId, int abilityHandleId, int orderId);
	}

	private static final Orders NO_ORDERS = new Orders() {
		@Override
		public void targetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
				final int targetHandleId) {
		}

		@Override
		public void otherOrder(final int unitHandleId, final int abilityHandleId, final int orderId) {
		}
	};

	private final CPlayerUnitOrderListener delegate;
	private final IntConsumer acted;
	private final Orders orders;

	/** @param acted told the handle of each unit given an order or selected */
	ArenaOrderWatch(final CPlayerUnitOrderListener delegate, final IntConsumer acted) {
		this(delegate, acted, NO_ORDERS);
	}

	ArenaOrderWatch(final CPlayerUnitOrderListener delegate, final IntConsumer acted, final Orders orders) {
		this.delegate = delegate;
		this.acted = acted;
		this.orders = orders;
	}

	/** With the touch debug log on, each order the player gives is written to the log, for device tests. */
	private static void log(final String kind, final int unitHandleId, final int abilityHandleId, final int orderId,
			final String target, final boolean queue) {
		if (TouchInputRouter.debugLogging() && (Gdx.app != null)) {
			Gdx.app.log("WarsmashTouch", "order " + kind + ": unit=" + unitHandleId + " ability=" + abilityHandleId
					+ " order=" + orderId + target + (queue ? " queued" : ""));
		}
	}

	@Override
	public void issueTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final boolean queue) {
		log("target", unitHandleId, abilityHandleId, orderId, " target=" + targetHandleId, queue);
		this.delegate.issueTargetOrder(unitHandleId, abilityHandleId, orderId, targetHandleId, queue);
		this.acted.accept(unitHandleId);
		this.orders.targetOrder(unitHandleId, abilityHandleId, orderId, targetHandleId);
	}

	@Override
	public void issuePointOrder(final int unitHandleId, final int abilityHandleId, final int orderId, final float x,
			final float y, final boolean queue) {
		log("point", unitHandleId, abilityHandleId, orderId, " at=" + Math.round(x) + "," + Math.round(y), queue);
		this.delegate.issuePointOrder(unitHandleId, abilityHandleId, orderId, x, y, queue);
		this.acted.accept(unitHandleId);
		this.orders.otherOrder(unitHandleId, abilityHandleId, orderId);
	}

	@Override
	public void issueGroupPointOrder(final int[] unitHandleIds, final int[] abilityHandleIds, final int orderId,
			final float[] xs, final float[] ys, final boolean queue) {
		this.delegate.issueGroupPointOrder(unitHandleIds, abilityHandleIds, orderId, xs, ys, queue);
		for (int i = 0; i < unitHandleIds.length; i++) {
			this.acted.accept(unitHandleIds[i]);
			this.orders.otherOrder(unitHandleIds[i], abilityHandleIds[i], orderId);
		}
	}

	@Override
	public void issueDropItemAtPointOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId, final float x, final float y, final boolean queue) {
		this.delegate.issueDropItemAtPointOrder(unitHandleId, abilityHandleId, orderId, targetHandleId, x, y, queue);
		this.acted.accept(unitHandleId);
		this.orders.otherOrder(unitHandleId, abilityHandleId, orderId);
	}

	@Override
	public void issueDropItemAtTargetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetItemHandleId, final int targetHeroHandleId, final boolean queue) {
		this.delegate.issueDropItemAtTargetOrder(unitHandleId, abilityHandleId, orderId, targetItemHandleId,
				targetHeroHandleId, queue);
		this.acted.accept(unitHandleId);
		this.orders.otherOrder(unitHandleId, abilityHandleId, orderId);
	}

	@Override
	public void issueImmediateOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
			final boolean queue) {
		log("immediate", unitHandleId, abilityHandleId, orderId, "", queue);
		this.delegate.issueImmediateOrder(unitHandleId, abilityHandleId, orderId, queue);
		this.acted.accept(unitHandleId);
		this.orders.otherOrder(unitHandleId, abilityHandleId, orderId);
	}

	@Override
	public void unitCancelTrainingItem(final int unitHandleId, final int cancelIndex) {
		this.delegate.unitCancelTrainingItem(unitHandleId, cancelIndex);
	}

	@Override
	public void issueGuiPlayerEvent(final int eventId) {
		this.delegate.issueGuiPlayerEvent(eventId);
	}

	@Override
	public void selectUnits(final int[] deselectedUnitHandleIds, final int[] selectedUnitHandleIds) {
		this.delegate.selectUnits(deselectedUnitHandleIds, selectedUnitHandleIds);
		for (final int unitHandleId : selectedUnitHandleIds) {
			this.acted.accept(unitHandleId);
		}
	}

	@Override
	public void chatMessage(final int recipient, final int recipientPlayerIndex, final String message) {
		this.delegate.chatMessage(recipient, recipientPlayerIndex, message);
	}

	@Override
	public void clickDialogButton(final int dialogHandleId, final int buttonHandleId) {
		this.delegate.clickDialogButton(dialogHandleId, buttonHandleId);
	}

	@Override
	public void setAlliance(final int otherPlayerIndex, final int allianceType, final boolean value) {
		this.delegate.setAlliance(otherPlayerIndex, allianceType, value);
	}

	@Override
	public void setAlliedVictory(final boolean value) {
		this.delegate.setAlliedVictory(value);
	}

	@Override
	public void transferResources(final int otherPlayerIndex, final int gold, final int lumber) {
		this.delegate.transferResources(otherPlayerIndex, gold, lumber);
	}

	@Override
	public void fireGameEvent(final int eventId) {
		this.delegate.fireGameEvent(eventId);
	}

	@Override
	public void saveGame(final String saveName) {
		this.delegate.saveGame(saveName);
	}

	@Override
	public void leaveGame() {
		this.delegate.leaveGame();
	}

	@Override
	public void cheat(final String cheat) {
		this.delegate.cheat(cheat);
	}

	@Override
	public void setGamePaused(final boolean paused) {
		this.delegate.setGamePaused(paused);
	}

	@Override
	public void minimapSignal(final float x, final float y) {
		this.delegate.minimapSignal(x, y);
	}

	@Override
	public void trackableEvent(final int trackableHandleId, final boolean hit) {
		this.delegate.trackableEvent(trackableHandleId, hit);
	}

	@Override
	public void mouseEvent(final int eventId, final float x, final float y, final int button) {
		this.delegate.mouseEvent(eventId, x, y, button);
	}

	@Override
	public void syncData(final String prefix, final String data) {
		this.delegate.syncData(prefix, data);
	}

	@Override
	public void keyEvent(final int key, final int metaKey, final boolean down) {
		this.delegate.keyEvent(key, metaKey, down);
	}

	@Override
	public void frameEvent(final int frameId, final int eventType, final float value, final String text) {
		this.delegate.frameEvent(frameId, eventType, value, text);
	}
}
