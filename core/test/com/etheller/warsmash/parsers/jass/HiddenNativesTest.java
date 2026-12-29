package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;

/** The natives the game has but its own script files do not declare. */
class HiddenNativesTest {
	@Test
	void theyAreAllRegistered() throws Exception {
		final NativeTestWorld world = new NativeTestWorld();
		for (final String name : new String[] { "BlzGetUnitArmorType", "DialogSetAsync", "SetStackedSoundRect",
				"ClearStackedSoundRect", "DebugBreak" }) {
			assertNotNull(world.program.getJassNativeManager().getUndeclaredNative(name), name);
		}
	}

	@Test
	void thePlayersStartLocationPointIsRegisteredWithTheMapSettings() {
		final JassProgram program = new JassProgram();
		ConfigNatives.register(program, new War3MapConfig(12), null, null, null, null, null, null, null, null, null,
				null, null, null, null, null);
		for (final String name : new String[] { "GetPlayerStartLocationX", "GetPlayerStartLocationY" }) {
			assertNotNull(program.getJassNativeManager().getUndeclaredNative(name), name);
		}
	}

	@Test
	void theStartLocationPointIsThatOfThePlayersLocation() {
		final War3MapConfig config = new War3MapConfig(12);
		config.getStartLoc(0).setX(10);
		config.getStartLoc(0).setY(20);
		config.getStartLoc(3).setX(100);
		config.getStartLoc(3).setY(-200);
		final CPlayerJass player = config.getPlayer(0);
		assertEquals(10f, ConfigNatives.startLocationCoordinate(config, player, true));
		player.setStartLocationIndex(3);
		assertEquals(100f, ConfigNatives.startLocationCoordinate(config, player, true));
		assertEquals(-200f, ConfigNatives.startLocationCoordinate(config, player, false));
		player.setStartLocationIndex(20);
		assertEquals(0f, ConfigNatives.startLocationCoordinate(config, player, true));
		assertEquals(0f, ConfigNatives.startLocationCoordinate(config, null, true));
	}
}
