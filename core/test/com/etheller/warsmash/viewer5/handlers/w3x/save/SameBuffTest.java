package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;

/** A unit has the buff of one ability once, also after a script changed the ability and after the game was loaded. */
class SameBuffTest {
	private static final String COPY = "Q000";
	private static final int CAST = 5;
	private static final int CAST_AGAIN = 60;
	private static final int END = 100;

	/** One caster casts on an enemy, then another or the same one does. */
	private static class Told extends ScriptedAbilities {
		private final boolean other;
		private final float times;
		private int[] handles = new int[3];

		Told(final String id, final boolean other, final float times) {
			super(id);
			this.other = other;
			this.times = times;
			copy(COPY, "Dur1", "8", "HeroDur1", "8", "Cool1", "0");
		}

		CUnit unit(final ContinuedGame game, final int index) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getHandleId() == this.handles[index]) {
					return unit;
				}
			}
			throw new IllegalStateException("no unit " + index);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 1) {
				this.handles[0] = game.place(CARRIER, 0, 1000, 1000).getHandleId();
				this.handles[1] = game.place(PLAIN, 1, 1100, 1000).getHandleId();
				this.handles[2] = game.place(CARRIER, 0, 1000, 1100).getHandleId();
			}
			if (step == 3) {
				call(game, "Learn", unit(game, 0), COPY, null, 0);
			}
			if (step == (CAST_AGAIN - 5)) {
				if (this.other) {
					call(game, "Learn", unit(game, 2), COPY, null, 0);
				}
				if (this.times != 1) {
					change(game, unit(game, this.other ? 2 : 0), COPY, this.times);
				}
			}
			if ((step == CAST) || (step == CAST_AGAIN)) {
				use(game, unit(game, this.other && (step == CAST_AGAIN) ? 2 : 0), COPY, 1000, 1000);
			}
		}

		String buffs(final ContinuedGame game) {
			final List<String> found = new ArrayList<>();
			for (final CAbility ability : unit(game, 1).getAbilities()) {
				if (ability.getAlias().toString().startsWith("B")) {
					found.add(ability.getAlias().toString());
				}
			}
			return found + " " + unit(game, 1).getSpeed();
		}
	}

	private static String after(final Told told, final boolean loaded) throws IOException {
		final ContinuedGame game = ScriptedAbilities.withFields(new ContinuedGame(told));
		game.playTo(CAST_AGAIN - 20);
		final ContinuedGame played = loaded ? ScriptedAbilities.withFields(game.savedAndLoaded()) : game;
		played.playTo(END);
		final String buffs = told.buffs(played);
		game.close();
		played.close();
		return buffs;
	}

	@Test
	void aSecondCastRenewsTheBuff() throws IOException {
		for (final boolean other : new boolean[] { false, true }) {
			for (final boolean loaded : new boolean[] { false, true }) {
				assertEquals("[Bblo] 337.5", after(new Told("Ablo", other, 1), loaded), other + " " + loaded);
			}
		}
	}

	@Test
	void theBuffOfAChangedAbilityTakesThePlaceOfTheOldOne() throws IOException {
		for (final boolean other : new boolean[] { false, true }) {
			for (final boolean loaded : new boolean[] { false, true }) {
				assertEquals("[Bblo] 337.5", after(new Told("Ablo", other, 2), loaded), other + " " + loaded);
			}
		}
	}

	@Test
	void aFormHasItsBuffOnceAfterLoading() throws IOException {
		for (final String id : new String[] { "Abrf", "Aetf" }) {
			final Told told = new Told(id, false, 1);
			final ContinuedGame game = ScriptedAbilities.withFields(new ContinuedGame(told));
			game.playTo(20);
			final ContinuedGame loaded = ScriptedAbilities.withFields(game.savedAndLoaded());
			game.playTo(END);
			loaded.playTo(END);
			assertEquals(names(told.unit(game, 0)), names(told.unit(loaded, 0)), id);
			assertEquals(game.checksum(), loaded.checksum(), id);
			game.close();
			loaded.close();
		}
	}

	private static List<String> names(final CUnit unit) {
		final List<String> names = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			names.add(String.valueOf((War3ID) ability.getAlias()));
		}
		return names;
	}
}
