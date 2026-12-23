package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;

/** The waves of lane maps: units made on one point and sent off with an attack-move in the same step. */
class ScriptedWavesTest {
	private static final int LANES = 5;
	private static final int WAVE = 12;

	/** Five camps on either side, each sending a wave to the camp opposite every 30 s, a tower beside each lane. */
	private static final String LANE_MAP = "globals\ninteger made = 0\ninteger lost = 0\nendglobals\n"
			+ "function Wave takes nothing returns nothing\nlocal integer side = 0\nlocal integer lane\nlocal integer i\n"
			+ "local unit u\nloop\nexitwhen side == 2\nset lane = 0\nloop\nexitwhen lane == " + LANES + "\nset i = 0\n"
			+ "loop\nexitwhen i == " + WAVE + "\n"
			+ "set u = CreateUnit(Player(side), 'sold', 800 + 6600 * side, 1200 + 1400 * lane, 0)\n"
			+ "if IssuePointOrder(u, \"attack\", 7400 - 6600 * side, 1200 + 1400 * lane) then\nendif\n"
			+ "set made = made + 1\nset i = i + 1\nendloop\nset lane = lane + 1\nendloop\nset side = side + 1\nendloop\n"
			+ "endfunction\nfunction Died takes nothing returns nothing\nset lost = lost + 1\nendfunction\n"
			+ "function main takes nothing returns nothing\nlocal integer side = 0\nlocal integer lane\nlocal unit u\n"
			+ "local trigger d = CreateTrigger()\ncall TriggerAddAction(d, function Died)\nloop\nexitwhen side == 2\n"
			+ "call TriggerRegisterPlayerUnitEvent(d, Player(side), ConvertPlayerUnitEvent(20), null)\nset lane = 0\n"
			+ "loop\nexitwhen lane == " + LANES + "\n"
			+ "set u = CreateUnit(Player(side), 'towr', 2400 + 3400 * side, 1400 + 1400 * lane, 0)\n"
			+ "set lane = lane + 1\nendloop\nset side = side + 1\nendloop\ncall Wave()\n"
			+ "call TimerStart(CreateTimer(), 30, true, function Wave)\nendfunction\n";

	private static boolean isAtHome(final CUnit unit) {
		return unit.getPlayerIndex() == 0 ? unit.getX() < 1100 : unit.getX() > 7100;
	}

	@Test
	void nobodyOfAWaveStaysAtHome() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0, 0,
				ComputerPlayersEnduranceTest.unit("sold", 420, 270, 31, 60, 90, 1.35f, false)
						+ ComputerPlayersEnduranceTest.unit("towr", 1500, 0, 31, 40, 700, 1f, false),
				"", "", "", new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game, LANE_MAP);
		ComputerPlayerNativesTest.run(game, 2370);
		int waiting = 0;
		int alive = 0;
		for (final CUnit unit : game.getUnits()) {
			if (unit.getTypeId().toString().equals("sold") && !unit.isDead()) {
				alive++;
				waiting += isAtHome(unit) && (unit.getCurrentBehavior() == unit.getStopBehavior()) ? 1 : 0;
			}
		}
		assertEquals(4 * 2 * LANES * WAVE, map.integer("made"));
		assertEquals(map.integer("made") - map.integer("lost"), alive);
		assertTrue(map.integer("lost") > (map.integer("made") / 2), "the waves meet");
		assertEquals(0, waiting, "the middle of a wave waits until the others are off and follows");
	}
}
