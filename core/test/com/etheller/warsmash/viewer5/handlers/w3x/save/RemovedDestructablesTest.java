package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** A removed destructable leaves the game's list; a script variable that holds it is saved with it all the same. */
class RemovedDestructablesTest {
	private static final int END = 120;
	private static final int FIRST_REMOVAL = 20;

	/** Five trees of the map; the script holds all of them, removes two and keeps asking what they are. */
	private static final class Trees extends ContinuedGame.Story {
		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < 5; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 1600, 1000 + (i * 128), 0, 1, 0);
			}
		}

		@Override
		String script() {
			return String.join("\n", "type destructable extends widget", "type rect extends agent",
					"native Rect takes real a, real b, real c, real d returns rect",
					"native EnumDestructablesInRect takes rect r, boolexpr filter, code act returns nothing",
					"native GetEnumDestructable takes nothing returns destructable",
					"native RemoveDestructable takes destructable d returns nothing",
					"native GetDestructableX takes destructable d returns real",
					"native GetDestructableLife takes destructable d returns real",
					"native GetDestructableTypeId takes destructable d returns integer",
					"native CreateTimer takes nothing returns timer",
					"native TimerStart takes timer t, real timeout, boolean periodic, code act returns nothing",
					"globals", "destructable array held", "integer count = 0", "integer round = 0", "endglobals",
					"function Hold takes nothing returns nothing", "set held[count] = GetEnumDestructable()",
					"set count = count + 1", "endfunction", "function Ask takes nothing returns nothing",
					"local integer i = 0", "set round = round + 1", "if round == 2 then",
					"call RemoveDestructable(held[1])", "endif", "if round == 5 then", "call RemoveDestructable(held[3])",
					"set held[3] = null", "endif", "loop", "exitwhen i == count",
					"call Say(I2S(i) + \" \" + I2S(GetHandleId(held[i])) + \" \" + R2S(GetDestructableX(held[i])) + \" \" + R2S(GetDestructableLife(held[i])) + \" \" + I2S(GetDestructableTypeId(held[i])))",
					"set i = i + 1", "endloop", "endfunction", "function main takes nothing returns nothing",
					"call EnumDestructablesInRect(Rect(0, 0, 4000, 4000), null, function Hold)",
					"call TimerStart(CreateTimer(), 0.5, true, function Ask)", "endfunction", "");
		}
	}

	private static List<Integer> ids(final ContinuedGame game) {
		final List<Integer> ids = new ArrayList<>();
		for (final CDestructable destructable : game.game.getDestructables()) {
			ids.add(destructable.getHandleId());
		}
		return ids;
	}

	@Test
	void theListHoldsOnlyThoseInTheGameInTheirOrder() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Trees());
		final List<Integer> placed = ids(game);
		game.playTo(FIRST_REMOVAL - 1);
		assertEquals(placed, ids(game));
		game.playTo(END);
		assertEquals(List.of(placed.get(0), placed.get(2), placed.get(4)), ids(game));
		game.close();
	}

	@Test
	void aSaveInEveryStepGoesOnTheSame() throws IOException {
		final ContinuedGame whole = new ContinuedGame(new Trees());
		final int removed = ids(whole).get(1);
		whole.playTo(END);
		assertEquals("1 " + removed + " 0.000 0.000 0", whole.said.get(whole.said.size() - 4).split(": ")[1]);
		final ContinuedGame saving = new ContinuedGame(new Trees());
		for (int step = 1; step < END; step++) {
			saving.playTo(step);
			final ContinuedGame loaded = saving.savedAndLoaded();
			assertEquals(saving.rows(), loaded.rows(), "loaded after step " + step);
			loaded.playTo(END);
			assertEquals(whole.said.subList(saving.said.size(), whole.said.size()), loaded.said, "saved after step " + step);
			assertEquals(whole.rows(), loaded.rows(), "saved after step " + step);
			loaded.close();
		}
		saving.close();
		whole.close();
	}

	@Test
	void theRemovedOnesInTheListOfAnOlderSaveLeaveItWhenTheGameIsLoaded() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Trees());
		final CDestructable gone = game.game.getDestructables().get(1);
		game.playTo(FIRST_REMOVAL + 5);
		assertTrue(gone.isRemovedFromGame());
		final List<Integer> stayed = ids(game);
		game.game.getDestructables().add(1, gone);
		final ContinuedGame loaded = game.savedAndLoaded();
		assertEquals(stayed, ids(loaded));
		game.close();
		loaded.close();
	}

	/** The checksum keeps the lines of the trees before the one that came or went; every one of them must still count. */
	@Test
	void theKeptChecksumIsTheOneOfAGameHashedForTheFirstTime() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Trees());
		final War3ID tree = War3ID.fromString("xt01");
		for (int i = 0; i < 300; i++) {
			game.game.createDestructable(tree, 500 + ((i % 20) * 100), 2500 + ((i / 20) * 100), 0, 1, 0);
		}
		final Random random = new Random(3);
		for (int step = 1; step < 200; step++) {
			game.playTo(step);
			final List<CDestructable> trees = game.game.getDestructables();
			for (int i = random.nextInt(3); i > 0; i--) {
				game.game.removeDestructable(trees.get(random.nextInt(trees.size())));
			}
			if (random.nextInt(2) == 0) {
				game.game.createDestructable(tree, 3000, 1000, 0, 1, 0);
			}
			trees.get(random.nextInt(trees.size())).setLife(game.game, 1 + random.nextInt(40));
			final int kept = game.checksum();
			SimulationChecksum.gameClosed(game.game);
			final int first = game.checksum();
			assertEquals(first, kept, "step " + step);
		}
		game.close();
	}
}
