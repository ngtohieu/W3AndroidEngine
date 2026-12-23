package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.testing.TestObjects;

/** When a player's own chat line stands on its screen: in a LAN game as soon as it is in a turn, as for the others. */
class OwnChatLineTest {
	@TempDir
	Path saves;

	private final List<String> shown = new ArrayList<>();
	private final List<String> sent = new ArrayList<>();

	@Test
	void itIsShownOnceInEveryGame() throws IOException {
		for (final boolean lan : new boolean[] { false, true }) {
			this.shown.clear();
			this.sent.clear();
			try (GameWindows windows = new GameWindows(new HudStage(1920, 1080, 100,
					HudStage.Data.values()[0], false, 3, WindowFrames.all(0.4f)), 2, this.saves)) {
				final MeleeUI ui = windows.hud.stage.ui;
				if (lan) {
					TestObjects.set(windows.hud.stage.viewer, "gameTurnManager",
							TestObjects.allocate(LockstepTurnManager.class));
				}
				TestObjects.set(windows.hud.stage.viewer, "fastForwardTarget", -1);
				final MeleeChat chat = windows.chat();
				TestObjects.set(chat, "host", host(lan));
				chat.openEntry(MeleeChat.Recipient.PLAYER);
				((EditBoxFrame) TestObjects.get(chat, "entryBox")).setText("hello", windows.hud.stage.root,
						windows.hud.stage.viewport);
				TestObjects.call(chat, "send", new Class<?>[0]);
				assertEquals(1, this.sent.size());
				assertEquals(lan ? 0 : 1, this.shown.size(), "before a turn has it, lan: " + lan);
				// the turn may be one of those a short cut left to be made up for
				TestObjects.set(windows.hud.stage.viewer, "fastForwardTarget", lan ? 100 : -1);
				TestObjects.call(ui, "receivedChat", new Class<?>[] { int.class, int.class, int.class, String.class }, 0,
						MeleeChat.Recipient.PLAYER.ordinal(), 1, "hello");
				assertEquals(1, this.shown.size(), "after the turn, lan: " + lan);
				TestObjects.call(ui, "receivedChat", new Class<?>[] { int.class, int.class, int.class, String.class }, 0,
						MeleeChat.Recipient.PLAYER.ordinal(), 1, "hello");
				assertEquals(1, this.shown.size(), "when the game is played again, lan: " + lan);
			}
		}
	}

	private MeleeChat.Host host(final boolean lan) {
		return (MeleeChat.Host) Proxy.newProxyInstance(MeleeChat.Host.class.getClassLoader(),
				new Class<?>[] { MeleeChat.Host.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("showChatMessage")) {
						this.shown.add((String) arguments[0]);
					}
					if (method.getName().equals("sendChatMessage")) {
						this.sent.add((String) arguments[2]);
					}
					return method.getReturnType() == boolean.class ? (Object) (lan && method.getName().equals("isChatReturned"))
							: null;
				});
	}
}
