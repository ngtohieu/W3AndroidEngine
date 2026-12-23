package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Fills the player panel (resources, food, upkeep, researched upgrades) from the simulation. Writer: the thread that
 * runs simulation steps. Only reads the simulation.
 * <p>
 * {@link PlayerPanelState#goldIncomeTax} is the share of gold income the upkeep level takes, in whole percent (the
 * upkeep tip shows 100 minus it). The research list is sorted by upgrade id so the frame does not depend on map
 * order.
 */
public final class PlayerPanelWriter {
	private int[] ids = new int[16];
	private int[] levels = new int[16];
	private volatile List<CTimerDialog> timerDialogs;

	/** The timer windows of the interface, whose countdown is written into each frame. */
	public void setTimerDialogs(final List<CTimerDialog> timerDialogs) {
		this.timerDialogs = timerDialogs;
	}

	public void write(final CSimulation game, final CPlayer player, final long gameTimeMillis,
			final PlayerPanelState out) {
		out.clear();
		out.playerIndex = player.getId();
		out.gold = player.getGold();
		out.lumber = player.getLumber();
		out.foodUsed = player.getFoodUsed();
		out.foodCap = player.getFoodCapShown();
		final CGameplayConstants constants = game.getGameplayConstants();
		final int level = constants.getUpkeepLevel(out.foodUsed);
		out.upkeepLevel = level;
		final float[] goldTax = constants.getUpkeepGoldTax();
		out.goldIncomeTax = goldTax.length == 0 ? 0 : Math.round(100 * goldTax[Math.min(level, goldTax.length - 1)]);
		out.gameTimeMillis = gameTimeMillis;
		int count = 0;
		for (final Map.Entry<War3ID, Integer> entry : player.getTechtreeUnlockedLevels().entrySet()) {
			final int researched = entry.getValue();
			if (researched <= 0) {
				continue;
			}
			if (count == this.ids.length) {
				this.ids = java.util.Arrays.copyOf(this.ids, count * 2);
				this.levels = java.util.Arrays.copyOf(this.levels, count * 2);
			}
			final int id = entry.getKey().getValue();
			int at = count;
			while ((at > 0) && (this.ids[at - 1] > id)) {
				this.ids[at] = this.ids[at - 1];
				this.levels[at] = this.levels[at - 1];
				at--;
			}
			this.ids[at] = id;
			this.levels[at] = researched;
			count++;
		}
		for (int i = 0; i < count; i++) {
			out.addResearch(this.ids[i], this.levels[i]);
		}
		writeTeam(game, player.getId(), out);
		writeTimers(game, out);
	}

	/** The countdown of each timer window, so that the interface reads no timer of the simulation. */
	private void writeTimers(final CSimulation game, final PlayerPanelState out) {
		final List<CTimerDialog> dialogs = this.timerDialogs;
		if (dialogs == null) {
			return;
		}
		for (final CTimerDialog dialog : dialogs) {
			if (dialog.isDestroyed()) {
				// its handle may name the next window already
				continue;
			}
			final float remaining = dialog.getRemainingSeconds(game);
			out.addTimer(dialog.getHandleId(), remaining < 0 ? -1 : (int) remaining);
		}
	}

	/** The rows of the team resources board: the other players that give this one full shared control. */
	private void writeTeam(final CSimulation game, final int viewingIndex, final PlayerPanelState out) {
		if (viewingIndex < 0) {
			return;
		}
		final List<CPlayer> players = game.getPlayers();
		final CGameplayConstants constants = game.getGameplayConstants();
		for (int i = 0; i < players.size(); i++) {
			final CPlayer other = players.get(i);
			if ((i == viewingIndex) || !other.hasAlliance(viewingIndex, CAllianceType.SHARED_ADVANCED_CONTROL)) {
				continue;
			}
			out.addTeamPlayer(i, other.getName(), other.getColor(), other.getGold(), other.getLumber(),
					other.getFoodUsed(), other.getFoodCapShown(), constants.getUpkeepLevel(other.getFoodUsed()));
		}
	}
}
