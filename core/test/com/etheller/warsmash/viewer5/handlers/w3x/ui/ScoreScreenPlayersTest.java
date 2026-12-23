package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Whom the score screen lists: who played, and of them no one a script took off it. */
class ScoreScreenPlayersTest {
	private CSimulation game;
	private MeleeScoreScreen screen;

	@BeforeEach
	void startGame() throws ReflectiveOperationException {
		final Constructor<?> world = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld")
				.getDeclaredConstructor();
		world.setAccessible(true);
		this.game = (CSimulation) TestObjects.get(world.newInstance(), "game");
		for (int i = 0; i < 5; i++) {
			this.game.getPlayer(i).setSlotState(i < 3 ? CPlayerSlotState.PLAYING
					: i < 4 ? CPlayerSlotState.LEFT : CPlayerSlotState.EMPTY);
			this.game.getPlayer(i).setTeam(0);
		}
		this.screen = TestObjects.allocate(MeleeScoreScreen.class);
		TestObjects.set(this.screen, "simulation", this.game);
	}

	private List<Integer> shown() {
		final List<Integer> ids = new ArrayList<>();
		for (final CPlayer player : this.screen.shownPlayers()) {
			ids.add(player.getId());
		}
		return ids;
	}

	private void setOnScoreScreen(final int player, final boolean shown) throws ReflectiveOperationException {
		final JassProgram program = new JassProgram();
		for (final Method method : Class.forName("com.etheller.warsmash.parsers.jass.ConfigNatives")
				.getDeclaredMethods()) {
			if (method.getName().equals("register")) {
				method.setAccessible(true);
				final Object[] arguments = new Object[method.getParameterCount()];
				arguments[0] = program;
				method.invoke(null, arguments);
			}
		}
		final HandleJassType handle = program.getGlobalScope().getHandleType("handle");
		program.getJassNativeManager().getUndeclaredNative("SetPlayerOnScoreScreen").call(
				Arrays.asList(new HandleJassValue(handle, this.game.getPlayer(player)), BooleanJassValue.of(shown)),
				program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	@Test
	void whoPlayedIsListedWithoutAScriptSayingSo() {
		assertEquals(Arrays.asList(0, 1, 2, 3), shown());
	}

	@Test
	void aScriptTakesAPlayerOffAndPutsItBack() throws Exception {
		setOnScoreScreen(1, false);
		setOnScoreScreen(3, false);
		assertEquals(Arrays.asList(0, 2), shown());
		setOnScoreScreen(3, true);
		setOnScoreScreen(4, true);
		assertEquals(Arrays.asList(0, 2, 3), shown());
	}
}
