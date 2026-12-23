package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

/** The colour, the tint and the hiding a script gives a destructable, a dead one too, stay with it through a save. */
class DestructableLooksTest {
	private static final class Looks extends ContinuedGame.Story {
		private final String[] lines;

		Looks(final String... lines) {
			this.lines = lines;
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1000, 1000, 0, 1, 0);
		}

		@Override
		String script() {
			return String.join("\n", "type destructable extends widget", "type playercolor extends handle",
					"type rect extends agent", "native ConvertPlayerColor takes integer i returns playercolor",
					"native Rect takes real a, real b, real c, real d returns rect",
					"native GetEnumDestructable takes nothing returns destructable",
					"native EnumDestructablesInRect takes rect r, boolexpr f, code c returns nothing",
					"native SetDestructableColor takes destructable d, playercolor c returns nothing",
					"native SetDestructableVertexColor takes destructable d, integer r, integer g, integer b, integer a "
							+ "returns nothing",
					"native ShowDestructable takes destructable d, boolean shown returns nothing",
					"native BlzCreateDeadDestructableWithColor takes integer id, real x, real y, real face, real scale, "
							+ "integer variation, playercolor c returns destructable",
					"native BlzCreateDeadDestructableWithSkinPitchRollColor takes integer id, real x, real y, "
							+ "real face, real roll, real pitch, real scale, integer variation, integer skin, "
							+ "playercolor c returns destructable",
					"function Look takes nothing returns nothing",
					"local destructable d = GetEnumDestructable()", String.join("\n", this.lines), "endfunction",
					"function main takes nothing returns nothing",
					"call EnumDestructablesInRect(Rect(0, 0, 4000, 4000), null, function Look)", "endfunction", "");
		}
	}

	private static List<CDestructable> after(final ContinuedGame game) {
		game.playTo(3);
		return new ArrayList<>(game.game.getDestructables());
	}

	@Test
	void aLoadedGameKeepsTheLooks() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Looks("call SetDestructableColor(d, ConvertPlayerColor(5))",
				"call SetDestructableVertexColor(d, 255, 51, 0, 102)", "call ShowDestructable(d, false)"));
		final CDestructable tree = after(game).get(0);
		assertEquals(5, tree.getScriptPlayerColor());
		final ContinuedGame loaded = game.savedAndLoaded();
		final CDestructable kept = new ArrayList<>(loaded.game.getDestructables()).get(0);
		assertEquals(5, kept.getScriptPlayerColor());
		assertArrayEquals(new float[] { 1f, 0.2f, 0f, 0.4f }, kept.getScriptVertexColor());
		assertTrue(kept.isScriptHidden());
		loaded.close();
		game.close();
	}

	@Test
	void anUntouchedOrShownOneHasNone() throws IOException {
		final ContinuedGame game = new ContinuedGame(
				new Looks("call ShowDestructable(d, false)", "call ShowDestructable(d, true)"));
		final CDestructable tree = after(game).get(0);
		assertNull(tree.getScriptPlayerColor());
		assertNull(tree.getScriptVertexColor());
		assertFalse(tree.isScriptHidden());
		game.close();
	}

	@Test
	void aDeadOneIsMadeInItsColour() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Looks(
				"call BlzCreateDeadDestructableWithColor('xt01', 2000, 1000, 0, 1, 0, ConvertPlayerColor(3))",
				"call BlzCreateDeadDestructableWithSkinPitchRollColor('xt01', 3000, 1000, 0, 0, 0, 1, 0, 'xt01', "
						+ "ConvertPlayerColor(7))"));
		final List<CDestructable> all = after(game);
		assertEquals(3, all.size());
		assertTrue(all.get(1).isDead());
		assertEquals(3, all.get(1).getScriptPlayerColor());
		assertEquals(7, all.get(2).getScriptPlayerColor());
		game.close();
	}
}
