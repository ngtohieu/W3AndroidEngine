package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

/** A destructable a script makes with the skin of another type is of its own type and only looks like the other. */
class DestructableSkinTest {
	private static final War3ID TREE = War3ID.fromString("xt01");
	private static final War3ID GATE = War3ID.fromString("xt02");

	private static final class Story extends ContinuedGame.Story {
		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n[xt02]\nHP=900\ntargType=debris\npathTex=own4\n";
		}

		@Override
		String script() {
			final String place = " takes integer id, real x, real y, real f, ";
			final String look = "real s, integer v, integer skin returns destructable";
			return String.join("\n", "type destructable extends widget",
					"native BlzCreateDestructableWithSkin" + place + look,
					"native BlzCreateDestructableWithSkinPitchRoll" + place + "real roll, real pitch, " + look,
					"native BlzCreateDeadDestructableWithSkin" + place + look, "");
		}
	}

	private static CDestructable make(final ContinuedGame game, final String name, final float x, final War3ID skin) {
		final CDestructable made = (name.endsWith("Roll")
				? game.call(name, TREE.getValue(), x, 1000f, 0f, 0f, 0f, 1f, 0, skin.getValue())
				: game.call(name, TREE.getValue(), x, 1000f, 0f, 1f, 0, skin.getValue()))
				.visit(ObjectJassValueVisitor.<CDestructable>getInstance());
		return made;
	}

	@Test
	void itKeepsItsOwnTypeAndLife() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story());
		for (final String name : new String[] { "BlzCreateDestructableWithSkin",
				"BlzCreateDestructableWithSkinPitchRoll", "BlzCreateDeadDestructableWithSkin" }) {
			final CDestructable made = make(game, name, 1000, GATE);
			assertEquals(TREE, made.getDestType().getTypeId(), name);
			assertEquals(50, made.getMaxLife(), name);
			assertEquals(name.contains("Dead") ? 0 : 50, made.getLife(), name);
			assertEquals(GATE, made.getScriptSkin(), name);
			assertNull(make(game, name, 1300, TREE).getScriptSkin(), "the skin of its own type");
			assertNull(make(game, name, 1600, War3ID.fromString("none")).getScriptSkin(), "no such type");
		}
	}

	@Test
	void aLoadedGameStillKnowsTheSkin() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story());
		make(game, "BlzCreateDestructableWithSkin", 1000, GATE);
		game.playTo(2);
		final ContinuedGame loaded = game.savedAndLoaded();
		assertEquals(1, loaded.game.getDestructables().size());
		final CDestructable again = loaded.game.getDestructables().get(0);
		assertEquals(TREE, again.getDestType().getTypeId());
		assertEquals(GATE, again.getScriptSkin());
	}
}
