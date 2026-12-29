package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.CommonSupplement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/** The constants declared for older game data are the values the engine knows under the same names. */
class NewerConstantsTest {
	private static final String[] TYPES = { "playercolor", "gameevent", "playerevent", "playerunitevent", "unitevent",
			"camerafield" };
	private static final String[] PREFIXES = { "PLAYER_COLOR_", "", "", "", "", "CAMERA_FIELD_" };
	private static final String CONVERSIONS = "native ConvertPlayerColor takes integer i returns playercolor\n"
			+ "native ConvertGameEvent takes integer i returns gameevent\n"
			+ "native ConvertPlayerEvent takes integer i returns playerevent\n"
			+ "native ConvertCameraField takes integer i returns camerafield\n";
	private static final String UNIT_CONVERSIONS = "native ConvertUnitEvent takes integer i returns unitevent\n"
			+ "native ConvertPlayerUnitEvent takes integer i returns playerunitevent\n";

	@Test
	void theNamesAreTheOnesOfTheirValues() throws Exception {
		final StringBuilder script = new StringBuilder();
		final List<String> names = new ArrayList<>();
		final List<String> expected = new ArrayList<>();
		for (final String line : CommonSupplement.missingFrom(CONVERSIONS + UNIT_CONVERSIONS).split("\n")) {
			final String[] words = line.split(" ");
			for (int i = 0; i < TYPES.length; i++) {
				if (words[0].equals("constant") && words[1].equals(TYPES[i])) {
					script.append(line).append('\n');
					names.add(words[2]);
					expected.add(words[2].substring(PREFIXES[i].length()));
				}
			}
		}
		assertTrue(names.size() > 25, names.toString());
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0, 0, "", "", "", "",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game, CONVERSIONS + "globals\n" + script
				+ "endglobals\nfunction main takes nothing returns nothing\nendfunction\n");
		final List<String> found = new ArrayList<>();
		for (final String name : names) {
			found.add(((Enum<?>) map.<Object>object(name)).name());
		}
		assertEquals(expected, found);
	}
}
