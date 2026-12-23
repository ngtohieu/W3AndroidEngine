package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/**
 * A map that keeps its boards, quests, floating texts and timers busy, in both script languages: what it reads of them
 * is the same in a game that was saved and loaded at any step, and in both languages.
 */
class ScriptBoardsSavedTest {
	private static final int END = 110;

	private static final String NATIVES = String.join("\n", "type leaderboard extends agent",
			"type multiboard extends agent", "type multiboarditem extends agent", "type texttag extends handle",
			"type quest extends agent", "type questitem extends agent",
			"native CreateLeaderboard takes nothing returns leaderboard",
			"native DestroyLeaderboard takes leaderboard b returns nothing",
			"native LeaderboardAddItem takes leaderboard b, string s, integer v, player p returns nothing",
			"native LeaderboardRemoveItem takes leaderboard b, integer i returns nothing",
			"native LeaderboardRemovePlayerItem takes leaderboard b, player p returns nothing",
			"native LeaderboardSetItemValue takes leaderboard b, integer i, integer v returns nothing",
			"native LeaderboardSetItemLabel takes leaderboard b, integer i, string s returns nothing",
			"native LeaderboardSortItemsByValue takes leaderboard b, boolean up returns nothing",
			"native LeaderboardSortItemsByPlayer takes leaderboard b, boolean up returns nothing",
			"native LeaderboardSortItemsByLabel takes leaderboard b, boolean up returns nothing",
			"native LeaderboardGetPlayerIndex takes leaderboard b, player p returns integer",
			"native LeaderboardGetItemCount takes leaderboard b returns integer",
			"native PlayerSetLeaderboard takes player p, leaderboard b returns nothing",
			"native PlayerGetLeaderboard takes player p returns leaderboard",
			"native CreateMultiboard takes nothing returns multiboard",
			"native DestroyMultiboard takes multiboard b returns nothing",
			"native MultiboardSetRowCount takes multiboard b, integer n returns nothing",
			"native MultiboardSetColumnCount takes multiboard b, integer n returns nothing",
			"native MultiboardGetRowCount takes multiboard b returns integer",
			"native MultiboardGetColumnCount takes multiboard b returns integer",
			"native MultiboardSetTitleText takes multiboard b, string s returns nothing",
			"native MultiboardGetTitleText takes multiboard b returns string",
			"native MultiboardGetItem takes multiboard b, integer row, integer column returns multiboarditem",
			"native MultiboardReleaseItem takes multiboarditem i returns nothing",
			"native MultiboardSetItemValue takes multiboarditem i, string s returns nothing",
			"native CreateTextTag takes nothing returns texttag", "native DestroyTextTag takes texttag t returns nothing",
			"native SetTextTagPermanent takes texttag t, boolean flag returns nothing",
			"native SetTextTagLifespan takes texttag t, real lifespan returns nothing",
			"native CreateQuest takes nothing returns quest", "native DestroyQuest takes quest q returns nothing",
			"native QuestSetCompleted takes quest q, boolean b returns nothing",
			"native IsQuestCompleted takes quest q returns boolean",
			"native QuestCreateItem takes quest q returns questitem",
			"native QuestItemSetCompleted takes questitem q, boolean b returns nothing",
			"native IsQuestItemCompleted takes questitem q returns boolean",
			"native CreateTimer takes nothing returns timer", "native DestroyTimer takes timer t returns nothing",
			"native TimerStart takes timer t, real timeout, boolean periodic, code c returns nothing",
			"native TimerGetRemaining takes timer t returns real", "native PauseTimer takes timer t returns nothing",
			"native ResumeTimer takes timer t returns nothing", "native SubString takes string s, integer a, integer b returns string", "");

	private static final String JASS = String.join("\n", "globals", "integer n = 0", "leaderboard lead", "multiboard multi",
			"multiboarditem array cell", "quest task", "questitem part", "timer wait", "texttag tag", "endglobals",
			"function B takes boolean b returns string", "if b then", "return \"yes\"", "endif", "return \"no\"",
			"endfunction", "function M takes integer a, integer b returns integer", "return a - (a / b) * b", "endfunction",
			"function Places takes nothing returns string", "local integer i = 0", "local string s = \"\"", "loop",
			"exitwhen i == 6", "set s = s + \" \" + I2S(LeaderboardGetPlayerIndex(lead, Player(i)))", "set i = i + 1",
			"endloop", "return s", "endfunction", "function Tick takes nothing returns nothing", "set n = n + 1",
			"call LeaderboardSetItemValue(lead, M(n * 5, 7), M(n * n, 3))",
			"call LeaderboardSetItemLabel(lead, M(n, 5), SubString(\"ccabbca\", M(n, 6), 7))", "if M(n, 3) == 0 then",
			"call LeaderboardSortItemsByValue(lead, M(n, 2) == 0)", "elseif M(n, 3) == 1 then",
			"call LeaderboardSortItemsByLabel(lead, M(n, 4) == 1)", "elseif M(n, 9) == 2 then",
			"call LeaderboardSortItemsByPlayer(lead, true)", "endif", "if M(n, 7) == 3 then",
			"call LeaderboardRemovePlayerItem(lead, Player(M(n, 6)))", "elseif M(n, 7) == 5 then",
			"call LeaderboardAddItem(lead, \"again\", 1, Player(M(n - 2, 6)))", "endif",
			"call Say(\"places\" + Places() + \" of \" + I2S(LeaderboardGetItemCount(lead)))",
			"call MultiboardSetRowCount(multi, M(n * 3, 8))", "call MultiboardSetColumnCount(multi, M(n, 4))",
			"call MultiboardReleaseItem(cell[M(n, 5)])",
			"set cell[M(n, 5)] = MultiboardGetItem(multi, M(n, 9), M(n, 3))",
			"call MultiboardSetItemValue(cell[M(n + 2, 5)], \"v\")", "call MultiboardSetTitleText(multi, \"title \" + I2S(n))",
			"call Say(MultiboardGetTitleText(multi) + \" \" + I2S(MultiboardGetRowCount(multi)) + \"x\" + I2S(MultiboardGetColumnCount(multi)) + \" cell \" + I2S(GetHandleId(cell[M(n, 5)])))",
			"if M(n, 11) == 0 then", "call DestroyMultiboard(multi)", "set multi = CreateMultiboard()",
			"call DestroyLeaderboard(lead)", "call Say(\"none \" + I2S(GetHandleId(PlayerGetLeaderboard(Player(1)))))",
			"call Fill()", "call DestroyQuest(task)", "set task = CreateQuest()", "set part = QuestCreateItem(task)",
			"endif", "call QuestSetCompleted(task, M(n, 3) == 0)", "call QuestItemSetCompleted(part, M(n, 4) == 0)",
			"call Say(\"quest \" + I2S(GetHandleId(task)) + B(IsQuestCompleted(task)) + I2S(GetHandleId(part)) + B(IsQuestItemCompleted(part)))",
			"set tag = CreateTextTag()", "call SetTextTagPermanent(tag, false)", "call SetTextTagLifespan(tag, 0.6)",
			"call Say(\"tag \" + I2S(GetHandleId(tag)))", "if M(n, 5) == 1 then", "call PauseTimer(wait)",
			"elseif M(n, 5) == 3 then", "call ResumeTimer(wait)", "elseif M(n, 15) == 0 then", "call DestroyTimer(wait)",
			"set wait = CreateTimer()", "call TimerStart(wait, 2, true, function Rang)", "endif",
			"call Say(\"left \" + R2S(TimerGetRemaining(wait)))", "endfunction",
			"function main takes nothing returns nothing", "set multi = CreateMultiboard()", "call Fill()",
			"set task = CreateQuest()", "set part = QuestCreateItem(task)", "set wait = CreateTimer()",
			"call TimerStart(wait, 0.7, true, function Rang)",
			"call TimerStart(CreateTimer(), 0.1, true, function Tick)", "endfunction", "");

	private static final String FILL = String.join("\n", "function Fill takes nothing returns nothing",
			"local integer i = 0", "set lead = CreateLeaderboard()", "loop", "exitwhen i == 6",
			"call LeaderboardAddItem(lead, \"same\", i / 2, Player(i))", "set i = i + 1", "endloop",
			"call PlayerSetLeaderboard(Player(1), lead)", "endfunction", "function Rang takes nothing returns nothing",
			"call Say(\"rang\")", "endfunction", "");

	private static final String LUA = String.join("\n", "local n, cell, lead, multi, task, part, wait = 0, {}",
			"local function B(b) return b and 'yes' or 'no' end",
			"local function rang() Say('rang') end",
			"local function fill()", "lead = CreateLeaderboard()",
			"for i = 0, 5 do LeaderboardAddItem(lead, 'same', i // 2, Player(i)) end",
			"PlayerSetLeaderboard(Player(1), lead)", "end",
			"local function places()", "local s = ''",
			"for i = 0, 5 do s = s .. ' ' .. LeaderboardGetPlayerIndex(lead, Player(i)) end", "return s", "end",
			"local function id(h) return h and GetHandleId(h) or 0 end",
			"local function release(i) if i then MultiboardReleaseItem(i) end end", "local function tick()", "n = n + 1",
			"LeaderboardSetItemValue(lead, n * 5 % 7, n * n % 3)",
			"LeaderboardSetItemLabel(lead, n % 5, SubString('ccabbca', n % 6, 7))",
			"if n % 3 == 0 then LeaderboardSortItemsByValue(lead, n % 2 == 0)",
			"elseif n % 3 == 1 then LeaderboardSortItemsByLabel(lead, n % 4 == 1)",
			"elseif n % 9 == 2 then LeaderboardSortItemsByPlayer(lead, true) end",
			"if n % 7 == 3 then LeaderboardRemovePlayerItem(lead, Player(n % 6))",
			"elseif n % 7 == 5 then LeaderboardAddItem(lead, 'again', 1, Player((n - 2) % 6)) end",
			"Say('places' .. places() .. ' of ' .. LeaderboardGetItemCount(lead))",
			"MultiboardSetRowCount(multi, n * 3 % 8)", "MultiboardSetColumnCount(multi, n % 4)", "release(cell[n % 5])",
			"cell[n % 5] = MultiboardGetItem(multi, n % 9, n % 3)",
			"if cell[(n + 2) % 5] then MultiboardSetItemValue(cell[(n + 2) % 5], 'v') end",
			"MultiboardSetTitleText(multi, 'title ' .. n)",
			"Say(MultiboardGetTitleText(multi) .. ' ' .. MultiboardGetRowCount(multi) .. 'x' .. MultiboardGetColumnCount(multi) .. ' cell ' .. id(cell[n % 5]))",
			"if n % 11 == 0 then", "DestroyMultiboard(multi)", "multi = CreateMultiboard()", "DestroyLeaderboard(lead)",
			"Say('none ' .. id(PlayerGetLeaderboard(Player(1))))", "fill()", "DestroyQuest(task)", "task = CreateQuest()",
			"part = QuestCreateItem(task)", "end", "QuestSetCompleted(task, n % 3 == 0)",
			"QuestItemSetCompleted(part, n % 4 == 0)",
			"Say('quest ' .. id(task) .. B(IsQuestCompleted(task)) .. id(part) .. B(IsQuestItemCompleted(part)))",
			"local tag = CreateTextTag()", "SetTextTagPermanent(tag, false)", "SetTextTagLifespan(tag, 0.6)",
			"Say('tag ' .. id(tag))", "if n % 5 == 1 then PauseTimer(wait)", "elseif n % 5 == 3 then ResumeTimer(wait)",
			"elseif n % 15 == 0 then", "DestroyTimer(wait)", "wait = CreateTimer()", "TimerStart(wait, 2, true, rang)",
			"end", "Say('left ' .. R2S(TimerGetRemaining(wait)))", "end", "function main()", "multi = CreateMultiboard()",
			"fill()", "task = CreateQuest()", "part = QuestCreateItem(task)", "wait = CreateTimer()",
			"TimerStart(wait, 0.7, true, rang)", "TimerStart(CreateTimer(), 0.1, true, tick)", "end", "");

	private static ContinuedGame.Story story(final boolean lua) {
		return new ContinuedGame.Story() {
			@Override
			String script() {
				return lua ? NATIVES
						: NATIVES + JASS.replace("function Tick takes", FILL + "function Tick takes");
			}

			/** For an interface that takes what the natives tell it. */
			@Override
			boolean sendsData() {
				return true;
			}

			@Override
			boolean inLua() {
				return lua;
			}

			@Override
			String lua() {
				return lua ? LUA : null;
			}
		};
	}

	/** A script of Lua is not given an id again that a handle of its had, as JASS is. */
	private static List<String> withoutIds(final List<String> said) {
		return said.stream().map(line -> line.replaceAll("10\\d{5}", "#")).collect(Collectors.toList());
	}

	@Test
	void boardsQuestsTextsAndTimersGoOnInALoadedGame() throws IOException {
		assertEquals("", ContinuedGame.differences(story(false), 2, 95, 3, END));
	}

	@Test
	void theSameHoldsForAMapOfLua() throws IOException {
		assertEquals("", ContinuedGame.differences(story(true), 2, 95, 3, END));
	}

	@Test
	void aScriptReadsTheSameInBothLanguages() throws IOException {
		final ContinuedGame jass = new ContinuedGame(story(false));
		final ContinuedGame lua = new ContinuedGame(story(true));
		try {
			jass.playTo(END);
			lua.playTo(END);
			assertTrue(jass.said.size() > 200, "said " + jass.said.size());
			assertEquals("", ContinuedGame.rowDifference(withoutIds(jass.said), withoutIds(lua.said)));
		}
		finally {
			jass.close();
			lua.close();
		}
	}
}
