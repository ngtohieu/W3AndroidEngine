package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;

/** Whether the Kaboom of a sapper is on by itself as the sapper is made. */
class SapperAsMadeTest {
	private static final int HOSTILE = 12;

	private static final class Sappers extends ContinuedGame.Story {
		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "acquire=0", "abilList=Asds", "[x002]",
					OldSaveWorld.FIGHTER, "acquire=0", "abilList=Asds", "auto=Asds", "");
		}

		@Override
		String abilities() {
			return "[Asds]\ncode=Asds\nlevels=1\nDur1=0.1\nHeroDur1=0.1\nDataA1=100\nDataB1=100\nDataC1=250\nDataD1=50\n"
					+ "DataE1=1\nDataF1=1\nRng1=60\ntargs1=ground,enemy\n";
		}
	}

	@Test
	void onlyThatOfAHostileOneIsOn() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Sappers());
		game.playTo(2);
		assertTrue(game.game.isNeutralAggressive(HOSTILE));
		for (final String type : new String[] { "x001", "x002" }) {
			for (final int owner : new int[] { 0, 1, HOSTILE }) {
				final CUnit sapper = game.place(type, owner, 1000 + (400 * owner / 4), 1000);
				assertEquals(owner == HOSTILE, sapper.getFirstAbilityOfType(CAbilityKaboom.class).isAutoCastOn(),
						type + " of player " + owner);
			}
		}
		game.close();
	}
}
