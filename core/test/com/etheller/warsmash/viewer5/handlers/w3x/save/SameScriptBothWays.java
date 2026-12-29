package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.warsmash.util.War3ID;

/**
 * Plays one script twice, as JASS and written out as Lua, and compares after every step what it said and everything the
 * checksum of the game is made of; one of the two may be saved and loaded on the way.
 */
final class SameScriptBothWays {
	private static final int SHOWN = 40;

	private SameScriptBothWays() {
	}

	/** A story told by nothing but its script. */
	static class Told extends ContinuedGame.Story {
		private final String script;
		private boolean lua;

		Told(final String script) {
			this.script = script;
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
		boolean showsAtOnce() {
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
			return this.script;
		}
	}

	interface Teller {
		Told tell();
	}

	/**
	 * What differs between the two, "" for nothing.
	 *
	 * @param saveAt the step after which the game in Lua is saved and goes on as a loaded one; 0 for none
	 */
	static String differences(final Teller teller, final int end, final int saveAt) throws IOException {
		final Told jassStory = teller.tell();
		final Told luaStory = teller.tell();
		luaStory.lua = true;
		final ContinuedGame jass = new ContinuedGame(jassStory);
		ContinuedGame lua = new ContinuedGame(luaStory);
		final List<String> found = new ArrayList<>();
		for (int step = 1; step <= end; step++) {
			jass.playTo(step);
			lua.playTo(step);
			compare("said", jass.said, lua.said, found);
			compare("shown", jass.shown, lua.shown, found);
			for (final ContinuedGame game : new ContinuedGame[] { jass, lua }) {
				game.said.clear();
				game.shown.clear();
			}
			if (found.size() < SHOWN) {
				compare("step " + step, world(jass), world(lua), found);
			}
			if (step == saveAt) {
				final ContinuedGame loaded = ContinuedGame.load(luaStory, lua.save());
				lua.close();
				lua = loaded;
				lua.shown.clear();
			}
		}
		jass.close();
		lua.close();
		return String.join("\n", found);
	}

	static void assertAlike(final Teller teller, final int end, final int... saves) throws IOException {
		assertEquals("", differences(teller, end, 0));
		for (final int save : saves) {
			assertEquals("", differences(teller, end, save), "saved after step " + save);
		}
	}

	/** What a script said, with the four letters of each type it wrote as a number. */
	static String withTypeNames(final List<String> said) {
		final Matcher number = Pattern.compile("\\d{10}").matcher(String.join("\n", said));
		final StringBuffer named = new StringBuffer();
		while (number.find()) {
			number.appendReplacement(named, new War3ID(Integer.parseInt(number.group())).toString());
		}
		return number.appendTail(named).toString();
	}

	/** The checksum has the variables of a JASS script, which one in Lua keeps to itself. */
	private static List<String> world(final ContinuedGame game) {
		final List<String> rows = new ArrayList<>(game.rows());
		rows.removeIf(row -> row.startsWith("jass "));
		return rows;
	}

	private static void compare(final String what, final List<String> jass, final List<String> lua,
			final List<String> found) {
		int j = 0;
		int l = 0;
		while ((j < jass.size()) || (l < lua.size())) {
			final String left = j < jass.size() ? jass.get(j) : null;
			final String right = l < lua.size() ? lua.get(l) : null;
			if ((left != null) && left.equals(right)) {
				j++;
				l++;
				continue;
			}
			// a line only one of them has does not make the ones after it differ
			final int nextLeft = right == null ? -1 : jass.subList(j, jass.size()).indexOf(right);
			final int nextRight = left == null ? -1 : lua.subList(l, lua.size()).indexOf(left);
			if ((left != null) && (nextRight < 0)) {
				found.add(what + " only JASS: " + left);
				j++;
			}
			if ((right != null) && (nextLeft < 0)) {
				found.add(what + " only Lua: " + right);
				l++;
			}
			if ((nextLeft >= 0) && (nextRight >= 0)) {
				found.add(what + " in another order: " + left);
				j++;
			}
		}
	}
}
