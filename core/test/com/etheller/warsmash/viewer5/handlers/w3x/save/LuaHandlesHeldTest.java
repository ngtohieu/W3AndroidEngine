package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * A script written in Lua keeps destroyed handles as keys of tables, in closures and in coroutines, some of which wait
 * while the game is saved: they stay apart from the handles made since, and when the garbage of the script and of the
 * engine is collected makes no difference to the game.
 */
class LuaHandlesHeldTest {
	private static final int END = 40;

	private static final String USE = String.join("\n", //
			"names, waiting, owners, weathers = {}, {}, {}, nil", //
			"weak, finalized = setmetatable({}, {__mode = 'kv'}), 0", //
			"counter = 0", //
			"function Count() counter = counter + 1 return true end", //
			"function Truth(b) return tostring(b) end", //
			"function Nothing() end", //
			"function Counted(host) counter = 0 TriggerEvaluate(host) TriggerExecute(host) return I2S(counter) end", //
			"function OwnButton()", //
			"  local owner = DialogCreate() local made = DialogAddButton(owner, '7', 0) owners[made] = owner return made", //
			"end", //
			"function OwnQuestItem()", //
			"  local owner = CreateQuest() local made = QuestCreateItem(owner) owners[made] = owner return made", //
			"end", //
			"function OwnEvent()", //
			"  local owner = CreateTrigger() local made = TriggerRegisterTimerEvent(owner, 70, false)", //
			"  owners[made] = owner return made", //
			"end", //
			"function rubbish()", //
			"  for i = 1, 20 do", //
			"    weak[#weak + 1] = {i}", //
			"    setmetatable({}, {__gc = function() finalized = finalized + 1 Say('finalized') end})", //
			"  end", //
			"end", //
			"function use(kind)", //
			"  local mine = {} names[kind.name] = mine", //
			"  local old = kind.make() mine[old] = 'old'", //
			"  local id = GetHandleId(old)", //
			"  kind.destroy(old)", //
			"  local next = kind.make() mine[next] = 'next'", //
			"  local shown = kind.show(next)", //
			"  local function tell(when)", //
			"    local all = '' for handle, name in pairs(mine) do all = all .. ' ' .. name .. ' ' .. GetHandleId(handle) end", //
			"    Say(kind.name .. ' ' .. when .. ': ' .. tostring(mine[old]) .. ' ' .. tostring(mine[next])", //
			"      .. ', same ' .. tostring(old == next) .. ', id kept ' .. tostring(GetHandleId(old) == id)", //
			"      .. ', untouched ' .. tostring(kind.show(next) == shown))", //
			"    Say(kind.name .. ' has' .. all .. ' weak ' .. #weak)", //
			"  end", //
			"  local again = coroutine.wrap(function()", //
			"    local held = old while true do kind.change(held) tell('in a coroutine') rubbish() coroutine.yield() end", //
			"  end)", //
			"  waiting[old] = again again()", //
			"  local clock = CreateTimer()", //
			"  TimerStart(clock, 0.3, false, function() kind.change(old) tell('in a closure') DestroyTimer(clock) end)", //
			"  TriggerSleepAction(0)", //
			"  kind.destroy(old) tell('after a wait')", //
			"  local third = kind.make() mine[third] = 'third' shown = kind.show(next)", //
			"  waiting[old]()", //
			"  TriggerSleepAction(0.4)", //
			"  waiting[old]()", //
			"  kind.change(next)", //
			"  Say(kind.name .. ' shows ' .. kind.show(next) .. ' ' .. kind.show(third) .. ' ' .. kind.show(old))", //
			"  kind.destroy(next) kind.destroy(third) waiting[old] = nil mine[third] = nil mine[next] = nil", //
			"  old, next, third = nil, nil, nil rubbish()", //
			"  TriggerSleepAction(0)", //
			"  local last = kind.make()", //
			"  Say(kind.name .. ' last ' .. GetHandleId(last) .. ' ' .. tostring(mine[last]))", //
			"end", //
			"function main()", //
			"  walker = CreateUnit(Player(0), FourCC('x001'), 900, 900, 0)", //
			"  board = CreateMultiboard() counting = Condition(Count) clock = CreateTimer()", //
			"  place = Rect(1000, 1000, 1200, 1200)", //
			"  triggeractionHost, triggerconditionHost = CreateTrigger(), CreateTrigger()", //
			"  first = TerrainDeformCrater(900, 900, 300, 50, 100000, false)", //
			"  for _, kind in ipairs(kinds) do", //
			"    local t = CreateTrigger()", //
			"    TriggerRegisterTimerEvent(t, 0.1, false)", //
			"    TriggerAddAction(t, function() use(kind) end)", //
			"  end", //
			"end", "");

	/** The table's JASS as Lua; what is done to one kind of a trigger's parts does not change what another shows. */
	private static String lua(final String kind, final String jass) {
		return jass.replace("Counted()", "Counted(host)").replace("host", kind + "Host")
				.replaceAll("Load\\w+Handle\\(table, -1, GetHandleId\\(\\?\\)\\)", "owners[?]")
				.replaceAll("'(\\w{4})'", "FourCC('$1')").replace("null", "nil").replace("function ", "")
				.replace("?", "h");
	}

	private static String script() {
		final StringBuilder text = new StringBuilder("kinds = {\n");
		for (final String[] kind : HandlesUsedAgainTest.KINDS) {
			if (!kind[0].equals("framehandle")) {
				text.append("{name = '").append(kind[0]).append("', make = function() return ").append(lua(kind[0], kind[1]))
						.append(" end, destroy = function(h) ").append(lua(kind[0], kind[2])).append(" end, change = function(h) ")
						.append(lua(kind[0], kind[4])).append(" end, show = function(h) return ").append(lua(kind[0], kind[5]))
						.append(" end},\n");
			}
		}
		return text.append("}\n").append(USE).toString();
	}

	private static final class Story extends ContinuedGame.Story {
		private final int collectedEvery;

		Story(final int collectedEvery) {
			this.collectedEvery = collectedEvery;
		}

		@Override
		boolean inLua() {
			return true;
		}

		@Override
		boolean hasScreen() {
			return true;
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER;
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\nclass=Permanent\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String script() {
			return HandlesUsedAgainTest.declarations();
		}

		@Override
		String lua() {
			return LuaHandlesHeldTest.script();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if ((this.collectedEvery > 0) && ((step % this.collectedEvery) == 0)) {
				game.collectGarbage();
			}
		}
	}

	private static List<String> wrong(final List<String> said) {
		final List<String> wrong = new ArrayList<>();
		final StringBuilder all = new StringBuilder(String.join("\n", said)).append('\n');
		for (final String[] kind : HandlesUsedAgainTest.KINDS) {
			for (final String when : new String[] { "in a coroutine", "in a closure", "after a wait" }) {
				final String expected = " " + kind[0] + " " + when
						+ ": old next, same false, id kept true, untouched true\n";
				if (!kind[0].equals("framehandle") && (all.indexOf(expected) < 0)) {
					wrong.add("not" + expected);
				}
			}
			if (!kind[0].equals("framehandle") && (all.indexOf(" " + kind[0] + " last ") < 0)) {
				wrong.add(kind[0] + " did not come to its end");
			}
		}
		for (final String line : said) {
			if (line.contains("finalized") || (line.contains(" last ") && !line.endsWith(" nil"))
					|| (line.contains(": old ") && !line.contains("same false, id kept true"))) {
				wrong.add(line);
			}
		}
		return wrong;
	}

	@Test
	void destroyedHandlesStayApartFromNewOnes() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story(0));
		game.playTo(END);
		game.close();
		assertEquals("", String.join("\n", wrong(game.said)));
	}

	@Test
	void aSaveBetweenChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differences(new Story(0), 1, 24, 1, END));
		assertEquals("", ContinuedGame.differencesSavedAgain(new Story(0), END, 2, 6, 11));
	}

	@Test
	void whenGarbageIsCollectedChangesNothing() throws IOException {
		final ContinuedGame whole = new ContinuedGame(new Story(0));
		whole.playTo(8);
		final int before = whole.said.size();
		final ContinuedGame loaded = ContinuedGame.load(new Story(1), whole.save());
		whole.playTo(END);
		for (final int every : new int[] { 1, 3 }) {
			final ContinuedGame collected = new ContinuedGame(new Story(every));
			collected.playTo(END);
			assertEquals(String.join("\n", whole.said), String.join("\n", collected.said));
			assertEquals(String.join("\n", whole.rows()), String.join("\n", collected.rows()));
			collected.close();
		}
		loaded.playTo(END);
		assertEquals(String.join("\n", whole.said.subList(before, whole.said.size())), String.join("\n", loaded.said));
		assertEquals(String.join("\n", whole.rows()), String.join("\n", loaded.rows()));
		loaded.close();
		whole.close();
	}
}
