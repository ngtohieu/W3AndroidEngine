package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CCircleFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifierJassSingle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** The fog modifiers of scripts in saves from before they were told from those of the game: they have their own order. */
class SavedFogModifiersTest {
	private static CFogModifier circle() {
		return new CCircleFogModifier(CFogState.VISIBLE, 500, 0, 0);
	}

	private static CFogModifier rect() {
		return new CRectFogModifier(CFogState.VISIBLE, new Rectangle(0, 0, 500, 500));
	}

	private static CFogModifier loaded(final CFogModifier saved, final CFogModifier target) throws Exception {
		return (CFogModifier) InPlaceOldSave.of(saved, "modifier").without(saved.getClass(), "scripted")
				.loadInto(target, "modifier");
	}

	@Test
	void oneAScriptStillHoldsIsAScripts() throws Exception {
		final Object handle = InPlaceOldSave.of(new CFogModifierJassSingle(0, circle()), "handle")
				.without(CFogModifierJassSingle.class, "madeTick", "shownTo")
				.loadInto(new CFogModifierJassSingle(0, circle()), "handle");
		assertTrue(((CFogModifier) TestObjects.get(handle, "modifier")).isScripted());
	}

	@Test
	void aRectIsAScriptsThoughItsHandleIsGone() throws Exception {
		assertTrue(loaded(rect(), rect()).isScripted());
	}

	@Test
	void theGamesOwnStaysTheGames() throws Exception {
		assertFalse(loaded(circle(), circle()).isScripted());
	}
}
