package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;

/**
 * Which autocast a unit starts with: its type names the base code of a spell while its ability list holds a variant of
 * it.
 */
class DefaultAutocastTest {
	private static final String HEALER = "u001";
	private static final String OWN_HEALER = "u002";
	private static final String TWO_HEALS = "u003";
	private static final String UNNAMED = "u004";
	private static final int CREEPS = 12;

	private static final class Variants extends BehaviorSpells {
		Variants() {
			super("Anhe", "Acrs");
		}

		@Override
		String units() {
			return super.units() + type(HEALER, "acquire=600", "abilList=xcrs,xnh1", "auto=Anhe") + type(OWN_HEALER, "abilList=Anhe", "auto=Anhe")
					+ type(TWO_HEALS, "abilList=xnh1,Anhe,xnh2", "auto=Anhe") + type(UNNAMED, "acquire=600", "abilList=xcrs,xnh1", "auto=_");
		}

		@Override
		String abilities() {
			final String text = super.abilities();
			return text + variant(text, "Anhe", "xnh1") + variant(text, "Anhe", "xnh2") + variant(text, "Acrs", "xcrs");
		}

		private static String variant(final String text, final String code, final String alias) {
			final int from = text.indexOf("[" + code + "]");
			final int end = text.indexOf("\n[", from);
			return text.substring(from, end < 0 ? text.length() : end).replace("[" + code + "]", "[" + alias + "]") + "\n";
		}
	}

	private static boolean on(final CUnit unit, final String ability) {
		return ((CAutocastAbility) unit.getAbilityByRawcode(War3ID.fromString(ability))).isAutoCastOn();
	}

	@Test
	void aVariantOfTheNamedSpellStartsSwitchedOn() throws Exception {
		final ContinuedGame game = new ContinuedGame(new Variants());
		final CUnit healer = game.place(HEALER, 0, 1000, 1000);
		assertTrue(on(healer, "xnh1"));
		assertFalse(on(healer, "xcrs"));
		assertTrue(on(game.place(OWN_HEALER, 0, 1000, 1200), "Anhe"));
		assertFalse(on(game.place(UNNAMED, 0, 1000, 1400), "xnh1"));
		game.close();
	}

	@Test
	void onlyTheFirstOfSeveralVariantsIsOn() throws Exception {
		final ContinuedGame game = new ContinuedGame(new Variants());
		final CUnit healer = game.place(TWO_HEALS, 0, 1000, 1000);
		assertTrue(on(healer, "xnh1"));
		assertFalse(on(healer, "Anhe"));
		assertFalse(on(healer, "xnh2"));
		game.close();
	}

	@Test
	void aUnitThatBecomesTheTypeGetsItToo() throws Exception {
		final ContinuedGame game = new ContinuedGame(new Variants());
		final CUnit unit = game.place(BehaviorSpells.PLAIN, 0, 1000, 1000);
		unit.setTypeId(game.game, War3ID.fromString(HEALER), true);
		assertTrue(on(unit, "xnh1"));
		game.close();
	}

	/** The steps in which a healer beside a hurt friend, or hurt itself, begins to heal. */
	private static List<Integer> heals(final String type, final int owner, final boolean itself) throws Exception {
		final ContinuedGame game = new ContinuedGame(new Variants());
		final CUnit healer = game.place(type, owner, 1000, 1000);
		(itself ? healer : game.place(BehaviorSpells.PLAIN, owner, 1000, 1200)).setLife(game.game, 100);
		final List<Integer> steps = new ArrayList<>();
		final int[] step = { 0 };
		game.listener = what -> {
			if (what.startsWith("event " + SpellStage.CHANNEL + " unit " + healer.getHandleId() + " ")) {
				steps.add(step[0]);
			}
		};
		for (int i = 1; i <= 200; i++) {
			step[0] = i;
			game.playTo(i);
		}
		game.close();
		return steps;
	}

	@Test
	void aHiredHealerHealsByItself() throws Exception {
		assertFalse(heals(HEALER, 0, false).isEmpty());
	}

	/** Measured on 1.29: a creep heals itself only in a fight. */
	@Test
	void aCreepHealsAsOftenAsBefore() throws Exception {
		assertFalse(heals(HEALER, CREEPS, false).isEmpty());
		assertEquals(heals(UNNAMED, CREEPS, false), heals(HEALER, CREEPS, false));
		assertEquals(List.of(), heals(HEALER, CREEPS, true));
	}
}
