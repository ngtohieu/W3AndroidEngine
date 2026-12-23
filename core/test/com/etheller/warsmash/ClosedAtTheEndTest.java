package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** The program is closed while a game that is decided still shows its score screen or its last dialog. */
class ClosedAtTheEndTest {
	private static final class Menu extends WarsmashGdxMenuScreen {
		private static List<String> won;

		private Menu() {
			super(null, null);
		}

		@Override
		public void recordVictory(final String mapFile, final String difficulty) {
			won.add(mapFile);
		}
	}

	private static List<String> closed(final CPlayerGameResult result, final boolean replay, final int times) {
		final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		player.setRemovedResult(result);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "players", List.of(player));
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simulation", simulation);
		TestObjects.set(viewer, "mapFileName", "mission.w3m");
		if (replay) {
			TestObjects.set(viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
		}
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", viewer);
		TestObjects.set(screen, "menuScreen", TestObjects.allocate(Menu.class));
		TestObjects.set(screen, "meleeUI", Proxy.newProxyInstance(ClosedAtTheEndTest.class.getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
					throw new GraphicsReached();
				}));
		Menu.won = new ArrayList<>();
		for (int i = 0; i < times; i++) {
			try {
				screen.dispose();
			}
			catch (final GraphicsReached e) {
				// what follows takes the pictures of the game apart
			}
		}
		return Menu.won;
	}

	private static final class GraphicsReached extends RuntimeException {
	}

	@Test
	void aMissionWonStaysWon() {
		assertEquals(List.of("mission.w3m"), closed(CPlayerGameResult.VICTORY, false, 2));
	}

	@Test
	void nothingElseIsAVictory() {
		assertEquals(List.of(), closed(null, false, 1));
		assertEquals(List.of(), closed(CPlayerGameResult.DEFEAT, false, 1));
		assertEquals(List.of(), closed(CPlayerGameResult.VICTORY, true, 1));
	}
}
