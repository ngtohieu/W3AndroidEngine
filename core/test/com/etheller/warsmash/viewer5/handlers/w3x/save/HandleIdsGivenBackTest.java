package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/**
 * A script makes and destroys ten thousand handles of ten kinds, five hundred in a step, and lets go of the last of them
 * only some steps later: every id is given back in the same step in every copy of the game, one that was loaded too.
 */
class HandleIdsGivenBackTest {
	private static final int ROUNDS = 20;
	private static final int END = 60;
	/** The 500 of a step, the 250 the script still holds of the one before, and the few the game starts with. */
	private static final int HELD_AT_MOST = 800;

	private static final String[][] KINDS = {
			{ "group", "CreateGroup()", "DestroyGroup" }, { "force", "CreateForce()", "DestroyForce" },
			{ "timer", "CreateTimer()", "DestroyTimer" }, { "trigger", "CreateTrigger()", "DestroyTrigger" },
			{ "rect", "Rect(0, 0, 9, 9)", "RemoveRect" }, { "region", "CreateRegion()", "RemoveRegion" },
			{ "location", "Location(7, 7)", "RemoveLocation" }, { "quest", "CreateQuest()", "DestroyQuest" },
			{ "effect", "AddSpecialEffect(\"x.mdx\", 1100, 1100)", "DestroyEffect" },
			{ "item", "CreateItem('xi01', 1200, 1200)", "RemoveItem" } };

	/** The handles of a round stay in arrays, destroyed, until the next one takes their places; the ids are summed up. */
	private static String jass() {
		final StringBuilder text = new StringBuilder(HandlesUsedAgainTest.declarations()).append("globals\n");
		for (final String[] kind : KINDS) {
			text.append(kind[0]).append(" array ").append(kind[0]).append("s\n");
		}
		text.append("timer clock\ninteger round = 0\nendglobals\nfunction Round takes nothing returns nothing\n"
				+ "local integer i = 0\nlocal integer sum = 0\n");
		for (final String[] kind : KINDS) {
			text.append("local ").append(kind[0]).append(" a").append(kind[0]).append('\n');
		}
		text.append("set round = round + 1\nloop\nexitwhen i >= 50\n");
		for (final String[] kind : KINDS) {
			final String made = "a" + kind[0];
			text.append("set ").append(made).append(" = ").append(kind[1]).append("\nset sum = sum * 31 + GetHandleId(")
					.append(made).append(")\ncall ").append(kind[2]).append('(').append(made).append(")\nif i < 25 then\nset ")
					.append(kind[0]).append("s[i] = ").append(made).append("\nendif\nset ").append(made)
					.append(" = null\n");
		}
		return text.append("set i = i + 1\nendloop\ncall Say(\"ids \" + I2S(sum))\nif round >= " + ROUNDS
				+ " then\ncall DestroyTimer(clock)\nset clock = null\nset i = 0\nloop\nexitwhen i >= 25\n").append(letGo())
				.append("set i = i + 1\nendloop\nendif\nendfunction\nfunction main takes nothing returns nothing\n"
						+ "set clock = CreateTimer()\ncall TimerStart(clock, 0.05, true, function Round)\nendfunction\n")
				.toString();
	}

	private static String letGo() {
		final StringBuilder text = new StringBuilder();
		for (final String[] kind : KINDS) {
			text.append("set ").append(kind[0]).append("s[i] = null\n");
		}
		return text.toString();
	}

	/** The same written in Lua. */
	private static String lua() {
		final StringBuilder text = new StringBuilder("held, round = {}, 0\nfunction Round()\n  local sum = 0\n"
				+ "  round = round + 1\n  for i = 0, 49 do\n    local h\n");
		for (final String[] kind : KINDS) {
			text.append("    h = ").append(kind[1].replace("'xi01'", "FourCC('xi01')"))
					.append(" sum = (sum * 31 + GetHandleId(h)) & 0x7fffffff ").append(kind[2])
					.append("(h) if i < 25 then held[").append("'").append(kind[0]).append("' .. i] = h end\n");
		}
		return text.append("  end\n  Say('ids ' .. sum)\n  if round >= " + ROUNDS
				+ " then DestroyTimer(clock) held = {} end\nend\n"
				+ "function main()\n  clock = CreateTimer() TimerStart(clock, 0.05, true, Round)\nend\n").toString();
	}

	private static final class Story extends ContinuedGame.Story {
		private final boolean lua;
		private final boolean ownLua;
		private final boolean collected;

		Story(final boolean lua, final boolean ownLua, final boolean collected) {
			this.lua = lua;
			this.ownLua = ownLua;
			this.collected = collected;
		}

		@Override
		boolean inLua() {
			return this.lua;
		}

		@Override
		boolean hasScreen() {
			return true;
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\nclass=Permanent\n";
		}

		@Override
		String script() {
			return this.ownLua ? HandlesUsedAgainTest.declarations() : jass();
		}

		@Override
		String lua() {
			return this.ownLua ? HandleIdsGivenBackTest.lua() : null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (this.collected) {
				game.collectGarbage();
			}
		}
	}

	private static ContinuedGame played(final Story story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(END);
		assertEquals(ROUNDS, game.said.size());
		return game;
	}

	/** The ids the table has ever given that are not free. */
	private static int taken(final ContinuedGame game) {
		final HandleIdAllocator ids = game.game.getHandleIdAllocator();
		return ids.getNextHandleId() - HandleIdAllocator.FIRST_HANDLE_ID - ids.getFreeHandleIdCount();
	}

	private static int given(final ContinuedGame game) {
		return game.game.getHandleIdAllocator().getNextHandleId() - HandleIdAllocator.FIRST_HANDLE_ID;
	}

	@Test
	void everyIdComesBack() throws IOException {
		for (final boolean lua : new boolean[] { false, true }) {
			final ContinuedGame before = new ContinuedGame(new Story(lua, false, false));
			final int takenBefore = taken(before);
			before.close();
			final ContinuedGame game = played(new Story(lua, false, false));
			assertEquals(takenBefore, taken(game), "in Lua " + lua);
			assertTrue(given(game) < HELD_AT_MOST, given(game) + " ids for what is held at once");
			game.close();
		}
	}

	@Test
	void theyComeBackInTheSameStepAfterALoad() throws IOException {
		assertEquals("", ContinuedGame.differences(new Story(false, false, false), 1, 46, 3, END));
		assertEquals("", ContinuedGame.differencesSavedAgain(new Story(false, false, false), END, 2, 9, 41));
	}

	@Test
	void theyComeBackInTheSameStepAfterALoadInLua() throws IOException {
		assertEquals("", ContinuedGame.differences(new Story(true, false, false), 1, 46, 3, END));
		assertEquals("", ContinuedGame.differencesSavedAgain(new Story(true, false, false), END, 2, 9, 41));
	}

	@Test
	void aScriptWrittenInLuaGetsTheSameIdsAfterALoad() throws IOException {
		assertEquals("", ContinuedGame.differences(new Story(true, true, false), 1, 46, 3, END));
		assertEquals("", ContinuedGame.differencesSavedAgain(new Story(true, true, false), END, 2, 9, 41));
	}

	@Test
	void whenGarbageIsCollectedChangesNoId() throws IOException {
		for (final boolean ownLua : new boolean[] { false, true }) {
			final ContinuedGame game = played(new Story(true, ownLua, false));
			final ContinuedGame collected = played(new Story(true, ownLua, true));
			assertEquals(game.said, collected.said);
			assertEquals(String.join("\n", game.rows()), String.join("\n", collected.rows()));
			game.close();
			collected.close();
		}
	}
}
