package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

/** A script swaps a tree for another, which gets the number of the first: a load brings back the second only. */
class ReusedDestructableIdSavedTest {
	private static final War3ID TREE = War3ID.fromString("xt01");

	private static final class SwappedTree extends ContinuedGame.Story {
		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4", "occH=230");
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(TREE, 1000, 1000, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 2) {
				game.game.removeDestructable(game.game.getDestructables().get(0));
			}
			if (step == 6) {
				game.game.createDestructable(TREE, 1000, 1000, 0, 1, 0).setLife(game.game, 33);
			}
		}
	}

	@Test
	void theSecondTreeHasTheNumberAfterALoad() throws IOException {
		final ContinuedGame game = new ContinuedGame(new SwappedTree());
		final int number = game.game.getDestructables().get(0).getHandleId();
		game.playTo(10);
		final ContinuedGame loaded = game.savedAndLoaded();
		assertEquals(1, loaded.game.getDestructables().size());
		final CDestructable tree = loaded.game.getDestructables().get(0);
		assertEquals(number, tree.getHandleId());
		assertEquals(false, tree.isRemovedFromGame());
		assertEquals(33, tree.getLife());
		assertSame(tree, loaded.game.getDestructable(tree.getHandleId()));
		game.playTo(20);
		loaded.playTo(20);
		assertEquals(game.rows(), loaded.rows());
		assertEquals(game.checksum(), loaded.checksum());
		game.close();
		loaded.close();
	}
}
