package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

import net.warsmash.parsers.jass.SmashJassParser;

/** Scripts get numbered names for the neutral players, the interface those of its language. */
class NeutralPlayerNamesTest {
	private static final List<String> NUMBERED = List.of("Player 25", "Player 26", "Player 27", "Player 28");
	/** The small game has 16 players, its last four the neutral ones. */
	private static final int FIRST = 12;

	@TempDir
	File folder;

	@Test
	void scriptsGetNumberedNamesAndTheInterfaceItsOwn() throws Exception {
		try (LocalPlayerWorld player = new LocalPlayerWorld(this.folder, false, "English")) {
			final List<String> shown = new ArrayList<>();
			final List<String> given = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				final CPlayer neutral = player.world.game.getPlayer(FIRST + i);
				// as in a game of 28
				TestObjects.set(neutral, "id", 24 + i);
				shown.add(neutral.getName());
				given.add(name(player, i));
			}
			assertEquals(List.of("WESTRING_PLAYER_NA", "WESTRING_PLAYER_NV", "WESTRING_PLAYER_NE", "WESTRING_PLAYER_NP"),
					shown);
			assertEquals(NUMBERED, given);
			player.call("SetPlayerName", handle(player, 1), new StringJassValue("Bandits"));
			assertEquals("Bandits", name(player, 1));
			assertEquals("Bandits", player.world.game.getPlayer(FIRST + 1).getName());
			assertEquals(List.of("Player 25", "Bandits", "Player 27", "Player 28"), lua(player));
		}
	}

	private static JassValue handle(final LocalPlayerWorld player, final int neutral) {
		return player.call("Player", IntegerJassValue.of(FIRST + neutral));
	}

	private static String name(final LocalPlayerWorld player, final int neutral) {
		return player.call("GetPlayerName", handle(player, neutral)).visit(StringJassValueVisitor.getInstance());
	}

	private static List<String> lua(final LocalPlayerWorld player) throws Exception {
		// this world makes the players as plain handles
		new SmashJassParser(new StringReader("native Player takes integer number returns handle\n"
				+ "native GetPlayerName takes handle whichPlayer returns string\n")).scanAndParse("names.j",
						player.world.program);
		player.world.program.initialize();
		final List<String> printed = new ArrayList<>();
		try (LuaEnvironment lua = new LuaEnvironment(player.world.program.getGlobalScope(), new LuaEnvironment.Host() {
			@Override
			public LuaRandomSource random() {
				return () -> 4;
			}

			@Override
			public void print(final String text) {
				final String line = text.trim();
				if (!line.isEmpty()) {
					printed.add(line);
				}
			}

			@Override
			public double gameSeconds() {
				return 0;
			}

			@Override
			public long startTimeSeconds() {
				return 0;
			}
		})) {
			lua.runNow(lua.loadChunk(("for i = " + FIRST + ", " + (FIRST + 3) + " do print(GetPlayerName(Player(i))) end")
					.getBytes(StandardCharsets.UTF_8), "names.lua"));
		}
		return printed;
	}
}
