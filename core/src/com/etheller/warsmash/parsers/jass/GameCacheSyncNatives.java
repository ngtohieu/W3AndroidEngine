package com.etheller.warsmash.parsers.jass;

import java.util.List;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CPlatformData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/**
 * The sync natives of a script: SyncStored* carry this machine's game cache value to every machine as a player
 * command, which every machine, a replay and a saved game apply at the same step as any other command. A game with
 * one machine has nothing to carry the value to, so there they change nothing.
 *
 * The game is lockstep: every machine runs the same script on the same commands in the same step, and a selection is a
 * command too, so SyncSelections has nothing to wait for. What the players sent is still under way when
 * TriggerSyncReady runs: the thread sleeps until each player's own word, sent after it, has come back.
 */
final class GameCacheSyncNatives {
	private final JassProgram program;
	private final War3MapViewer viewer;
	private final WarsmashUI ui;
	private final ScriptDataSender sender;

	private GameCacheSyncNatives(final JassProgram program, final War3MapViewer viewer, final WarsmashUI ui) {
		this.program = program;
		this.viewer = viewer;
		this.ui = ui;
		this.sender = new ScriptDataSender(viewer, ui);
	}

	static void register(final JassProgram program, final War3MapViewer viewer, final WarsmashUI ui) {
		final GameCacheSyncNatives natives = new GameCacheSyncNatives(program, viewer, ui);
		natives.add("SyncStoredInteger", CGameCacheSync::integer);
		natives.add("SyncStoredReal", CGameCacheSync::real);
		natives.add("SyncStoredBoolean", CGameCacheSync::bool);
		natives.add("SyncStoredString", CGameCacheSync::string);
		natives.add("SyncStoredUnit", CGameCacheSync::unit);
		for (final String name : new String[] { "SyncSelections", "TriggerSyncStart" }) {
			natives.program.getJassNativeManager().createNative(name, (arguments, globalScope, triggerScope) -> null);
		}
		program.getJassNativeManager().createNative("TriggerSyncReady", (arguments, globalScope, triggerScope) -> {
			natives.waitForPlayers(globalScope, triggerScope);
			return null;
		});
	}

	private void waitForPlayers(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
		final Trigger trigger = triggerScope.getTriggeringTrigger();
		if (!globalScope.canCurrentThreadWait() || ((trigger != null) && !trigger.isWaitOnSleeps())) {
			return;
		}
		final CSimulation simulation = this.viewer.simulation;
		final CPlatformData platformData = simulation.getPlatformData();
		int players = 0;
		if (platformData.isShared()) {
			for (final CPlayer player : simulation.getPlayers()) {
				if ((player.getController() == CMapControl.USER) && (player.getSlotState() == CPlayerSlotState.PLAYING)
						&& !platformData.isAway(player.getId())) {
					players |= 1 << player.getId();
				}
			}
		}
		else if (platformData.isAnythingUnderWay()) {
			players = 1 << this.viewer.getLocalPlayerIndex();
		}
		if (players != 0) {
			final String ready = platformData.waitForPlayers(globalScope.getCurrentThread(),
					simulation.getGameTurnTick(), players);
			if (this.sender.canSend()) {
				this.sender.send(CGameCacheSync.PREFIX, ready);
			}
		}
	}

	private interface Encoder {
		List<String> encode(CGameCache cache, String mission, String key);
	}

	private void add(final String name, final Encoder encoder) {
		final JassFunction function = (arguments, globalScope, triggerScope) -> {
			if (!this.viewer.isNetworkGame() || (this.ui == null)) {
				return null;
			}
			final CPlayerUnitOrderListener sink = this.ui.getUnitOrderListener();
			final JassValue cacheArgument = arguments.get(0);
			final CGameCache cache = cacheArgument == null ? null
					: cacheArgument.visit(ObjectJassValueVisitor.<CGameCache>getInstance());
			if ((sink != null) && (cache != null)) {
				for (final String chunk : encoder.encode(cache, string(arguments, 1), string(arguments, 2))) {
					sink.syncData(CGameCacheSync.PREFIX, chunk);
				}
			}
			return null;
		};
		this.program.getJassNativeManager().createNative(name, function);
	}

	private static String string(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(StringJassValueVisitor.getInstance());
	}
}
