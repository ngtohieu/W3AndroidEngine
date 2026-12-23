package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** How long a script's voice is waited for when its file is longer than the script says, as in another language. */
class SoundScriptDurationTest {
	private static final float EPSILON = 0.0001f;

	private static CPlayerJass player(final CMapControl controller, final CPlayerSlotState slot) {
		return (CPlayerJass) Proxy.newProxyInstance(CPlayerJass.class.getClassLoader(),
				new Class<?>[] { CPlayerJass.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getController":
						return controller;
					case "getSlotState":
						return slot;
					default:
						throw new IllegalStateException(method.getName());
					}
				});
	}

	private static SimSound voice(final float fileSeconds) {
		return new SimSound(SimSound.Kind.FILE, "voice.mp3", false, false, false, 0, 0, "", null, null, fileSeconds);
	}

	/** What the script reads back after it gave the voice a length. */
	private static float lengthAfterScript(final int humans, final float fileSeconds, final int givenMillis) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			player.setController(i < humans ? CMapControl.USER : CMapControl.COMPUTER);
			player.setSlotState(CPlayerSlotState.PLAYING);
			players.add(player);
		}
		TestObjects.set(simulation, "players", players);
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", simulation);
		globals.loadTypeDefinition("sound", "handle");
		new SoundNatives(environment).register();
		final SimSound sound = voice(fileSeconds);
		sound.setVoice(voice(fileSeconds));
		final HandleJassType type = globals.getHandleType("sound");
		final JassFunction setDuration = program.getJassNativeManager().getUndeclaredNative("SetSoundDuration");
		setDuration.call(Arrays.asList(new HandleJassValue(type, sound), IntegerJassValue.of(givenMillis)), globals,
				TriggerExecutionScope.EMPTY);
		return sound.getDuration();
	}

	@Test
	void onePersonHearsALongerVoiceToItsEnd() {
		assertEquals(7.628f, lengthAfterScript(1, 7.628f, 6034), EPSILON);
	}

	@Test
	void aShorterOrUnknownFileKeepsTheScriptsLength() {
		assertEquals(4.310f, lengthAfterScript(1, 4.284f, 4310), EPSILON);
		assertEquals(6.034f, lengthAfterScript(1, 0f, 6034), EPSILON);
	}

	@Test
	void severalPeopleWaitForWhatTheScriptSays() {
		assertEquals(6.034f, lengthAfterScript(2, 7.628f, 6034), EPSILON);
	}

	@Test
	void whoCountsAsAPerson() {
		final CPlayerJass human = player(CMapControl.USER, CPlayerSlotState.PLAYING);
		final CPlayerJass gone = player(CMapControl.USER, CPlayerSlotState.LEFT);
		final CPlayerJass openSlot = player(CMapControl.USER, CPlayerSlotState.EMPTY);
		final CPlayerJass computer = player(CMapControl.COMPUTER, CPlayerSlotState.PLAYING);
		assertTrue(SoundNatives.hasOneHuman(Arrays.asList(human, openSlot, computer)));
		assertTrue(SoundNatives.hasOneHuman(Arrays.asList(computer)));
		assertFalse(SoundNatives.hasOneHuman(Arrays.asList(human, human)));
		assertFalse(SoundNatives.hasOneHuman(Arrays.asList(human, gone)));
	}
}
