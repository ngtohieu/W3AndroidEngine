package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** What a script gave one unit in place of a value of its type is used at once, and by a loaded game as well. */
class ScriptUnitTypeFieldsTest {
	private static final class Given extends ContinuedGame.Story {
		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "bountyplus=1", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x001", 0, 1000, 1000);
				game.place("x001", 1, 3000, 3000);
				game.game.getPlayer(1).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
				final CUnit unit = game.unit("x001", 1, 0);
				unit.setGoldBountyAwardedBase(40);
				unit.setGoldBountyAwardedDice(2);
				unit.setGoldBountyAwardedSides(1);
				unit.setLumberBountyAwardedBase(5);
				unit.setLifeRegenType(CRegenType.NONE);
				unit.setArmorType("Stone");
				unit.setDeathTime(0.5f);
				unit.setMinimumAttackRange(77);
				unit.setScriptField(4, 1.5f);
				unit.setScriptField(3, "Shadow");
				unit.setScriptField(9, 12);
				unit.setScriptField(1, true);
				unit.setLife(game.game, 300);
			}
		}
	}

	private static void isAsGiven(final ContinuedGame game) {
		final CUnit unit = game.unit("x001", 1, 0);
		assertEquals("Stone", unit.getArmorType());
		assertEquals(0.5f, unit.getDeathTime());
		assertEquals(77, unit.getMinimumAttackRange());
		assertEquals(300, unit.getLife());
		assertEquals(1.5f, unit.getScriptField(4));
		assertEquals("Shadow", unit.getScriptField(3));
		assertEquals(12, unit.getScriptField(9));
		assertEquals(true, unit.getScriptField(1));
		assertEquals(null, unit.getScriptField(2));
		final int gold = game.game.getPlayer(0).getGold();
		final int lumber = game.game.getPlayer(0).getLumber();
		unit.damage(game.game, game.unit("x001", 0, 0), new CGenericDamageFlags(true, false), CAttackType.CHAOS,
				CDamageType.UNIVERSAL, null, 100000f);
		assertEquals(gold + 42, game.game.getPlayer(0).getGold());
		assertEquals(lumber + 5, game.game.getPlayer(0).getLumber());
	}

	@Test
	void usedAtOnceAndAfterALoad() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Given());
		game.playTo(30);
		final ContinuedGame loaded = ContinuedGame.load(new Given(), game.save());
		isAsGiven(game);
		loaded.playTo(40);
		isAsGiven(loaded);
	}

	@Test
	void aGameSavedAnywhereGoesOnTheSame() throws IOException {
		assertEquals("", ContinuedGame.differences(new Given(), 2, 20, 6, 60));
	}
}
