package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;

/** The boards of arena and defence maps, which their scripts write anew ten times a second. */
class ScriptedBoardsTest {
	private static final String MAP = "globals\nmultiboard board\nleaderboard leaders\ninteger kills = 0\n"
			+ "integer writes = 0\nendglobals\n"
			+ "function Cell takes integer row, integer column, string text returns nothing\n"
			+ "local multiboarditem i = MultiboardGetItem(board, row, column)\ncall MultiboardSetItemStyle(i, true, false)\n"
			+ "call MultiboardSetItemValue(i, text)\ncall MultiboardSetItemValueColor(i, 255, 204, 0, 255)\n"
			+ "call MultiboardReleaseItem(i)\nset i = null\nendfunction\n"
			+ "function Refresh takes nothing returns nothing\nlocal integer row = 0\nset writes = writes + 1\n"
			+ "call MultiboardSetTitleText(board, \"Kills to win: 50\")\ncall MultiboardSetRowCount(board, 12)\n"
			+ "call MultiboardSetColumnCount(board, 4)\nloop\nexitwhen row == 12\ncall Cell(row, 0, \"Player\")\n"
			+ "call Cell(row, 1, I2S(kills))\ncall Cell(row, 2, \"0\")\ncall Cell(row, 3, \"25%\")\n"
			+ "call LeaderboardSetItemValue(leaders, row, kills)\ncall LeaderboardSetItemLabel(leaders, row, \"Player\")\n"
			+ "set row = row + 1\nendloop\ncall LeaderboardSetLabel(leaders, \"Leaks\")\n"
			+ "call LeaderboardSortItemsByValue(leaders, false)\ncall MultiboardDisplay(board, true)\n"
			+ "call LeaderboardDisplay(leaders, true)\nendfunction\n"
			+ "function Kill takes nothing returns nothing\nset kills = kills + 1\nendfunction\n"
			+ "function main takes nothing returns nothing\nlocal integer i = 0\nset board = CreateMultiboard()\n"
			+ "set leaders = CreateLeaderboard()\nloop\nexitwhen i == 12\n"
			+ "call LeaderboardAddItem(leaders, \"Player\", 0, Player(i))\nset i = i + 1\nendloop\n"
			+ "call TimerStart(CreateTimer(), 0.1, true, function Refresh)\n"
			+ "call TimerStart(CreateTimer(), 1, true, function Kill)\nendfunction\n";

	@Test
	void aBoardWrittenAnewWithTheSameTextsIsLaidOutOnlyWhenSomethingChanged() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0, 0, "", "", "", "",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game, MAP);
		ComputerPlayerNativesTest.run(game, 10);
		final CMultiboard board = map.object("board");
		final CLeaderboard leaders = map.object("leaders");
		final int writes = map.integer("writes");
		int boardLayouts = 0;
		int leaderLayouts = 0;
		int boardVersion = board.getVersion();
		int leaderVersion = leaders.getVersion();
		for (int step = 0; step < 200; step++) {
			ComputerPlayerNativesTest.run(game, 1);
			boardLayouts += board.getVersion() != boardVersion ? 1 : 0;
			leaderLayouts += leaders.getVersion() != leaderVersion ? 1 : 0;
			boardVersion = board.getVersion();
			leaderVersion = leaders.getVersion();
		}
		assertTrue((map.integer("writes") - writes) >= 90, "written ten times a second");
		assertEquals("Kills to win: 50", board.getTitle());
		assertTrue(Integer.parseInt(board.getItem(11, 1).value) >= 9, "the board shows the kills");
		assertEquals(board.getItem(11, 1).value, Integer.toString(leaders.getItems().get(11).value));
		assertTrue((boardLayouts >= 9) && (boardLayouts <= 11), "once a kill, not " + boardLayouts);
		assertTrue((leaderLayouts >= 9) && (leaderLayouts <= 11), "once a kill, not " + leaderLayouts);
	}

	@Test
	void damageNumbersMadeTenTimesASecondLeaveNothingBehind() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0, 0, "", "", "", "",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game, "globals\ninteger made = 0\nendglobals\n"
				+ "function Show takes nothing returns nothing\nlocal integer i = 0\nlocal texttag t\nloop\n"
				+ "exitwhen i == 5\nset t = CreateTextTag()\ncall SetTextTagText(t, \"-\" + I2S(made), 0.023)\n"
				+ "call SetTextTagPos(t, 1000, 1000, 50)\ncall SetTextTagVelocity(t, 0, 0.03)\n"
				+ "call SetTextTagPermanent(t, false)\ncall SetTextTagLifespan(t, 1)\nset made = made + 1\n"
				+ "set i = i + 1\nendloop\nendfunction\nfunction main takes nothing returns nothing\n"
				+ "call TimerStart(CreateTimer(), 0.1, true, function Show)\nendfunction\n");
		ComputerPlayerNativesTest.run(game, 1200);
		assertTrue(map.integer("made") >= 2900);
		final int shown = ((List<?>) TestObjects.get(game, "scriptTextTags")).size();
		assertTrue((shown >= 45) && (shown <= 60), "only those of the last second: " + shown);
	}
}
