package com.etheller.warsmash.launcher.lan;

import java.io.File;
import java.io.IOException;

import com.etheller.warsmash.lan.LanGameStart;
import com.etheller.warsmash.lan.LanSession;
import com.etheller.warsmash.lan.LanSessions;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI;

import net.warsmash.lan.client.LanClient;

/** The engine's side of a LAN game the launcher's lobby started: the map this device has, and the host's go. */
public final class LanLaunch {
	private LanLaunch() {
	}

	/** Why there is no game to start, which is nothing the map is to blame for; null when there is one. */
	static IOException lostGame(final boolean connected, final boolean started) {
		if (!connected) {
			return new IOException("The connection to the LAN game is gone");
		}
		return started ? null : new IOException("The host has not started the LAN game");
	}

	/** @return false when there is no session, which the menu is told, or the map is not on this device */
	public static boolean start(final MenuUI menu, final LaunchRequest request) {
		final LanSession session = LanSessions.current();
		final LanClient client = session == null ? null : session.client();
		final IOException lost = lostGame(client != null, (client != null) && (client.setup() != null));
		if (lost != null) {
			LauncherLog.w("No LAN game to start");
			menu.noteStartFailure(lost);
			return false;
		}
		final File map = client.mapFile();
		if (map == null) {
			LauncherLog.w("The LAN game's map is not on this device");
			return false;
		}
		final LanGameStart start = new LanGameStart(client, client.setup(), map.getAbsolutePath());
		// Out of step with the others: this machine's game is dropped and played again from the first turn.
		start.setRestarter(() -> {
			if (!menu.restartRunningGame(() -> {
				if (!start(menu, request)) {
					menu.showMapLoadError();
				}
			})) {
				LauncherLog.w("No game to start over");
			}
		});
		session.setGameListener(start.listener());
		return menu.startLan(start);
	}
}
