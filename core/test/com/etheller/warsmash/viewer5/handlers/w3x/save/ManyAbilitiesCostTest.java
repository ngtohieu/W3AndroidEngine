package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a step costs with a dozen heroes of thirty abilities each and two hundred units of eight. */
class ManyAbilitiesCostTest {
	private static final String HERO = "Vb01";
	private static final String UNIT = "v0b2";
	private static final String FOE = "v0b3";
	/** Actives, passives and auras as a map might heap them on a hero; the first eight are those of a unit. */
	private static final String[] ABILITIES = { "Ablo", "Aslo", "Ahea", "Ainf", "AHab", "AHbh", "ACev", "Apiv", "AHhb", "AHtb", "AHtc", "AHad",
			"AOcr", "AOae", "AOsh", "AOww", "AUdc", "AUdd", "AUau", "AUav", "AEmb", "AEar", "AEah", "AEev", "ANfb",
			"ANrf", "Aroa", "Arej", "Apxf", "ACpu", "ACls", "ACce", "ANbr", "AHds" };

	private enum Doing {
		STANDING, WALKING, CASTING, FIGHTING
	}

	private static final class Army extends BehaviorSpells implements AutoCloseable {
		private final ContinuedGame game;
		private final Doing doing;
		private final boolean abilities;
		private final List<CUnit> units = new ArrayList<>();
		private int step = 0;

		private Army(final int heroes, final int count, final Doing doing, final boolean abilities) throws IOException {
			super(ABILITIES);
			this.doing = doing;
			this.abilities = abilities;
			this.game = new ContinuedGame(this);
			for (int i = 0; i < (heroes + count); i++) {
				this.units.add(this.game.place(!abilities ? BehaviorSpells.PLAIN : i < heroes ? HERO : UNIT, 0, 600 + ((i % 20) * 140), 600 + ((i / 20) * 140)));
			}
			if (doing == Doing.FIGHTING) {
				for (int i = 0; i < count; i++) {
					this.units.add(this.game.place(abilities ? FOE : BehaviorSpells.PLAIN, 1, 600 + ((i % 20) * 140), 2300 + ((i / 20) * 140)));
				}
			}
		}

		@Override
		String units() {
			final String all = String.join(",", Arrays.asList(ABILITIES).subList(0, 30));
			final String eight = String.join(",", Arrays.asList(ABILITIES).subList(0, 8));
			return super.units()
					+ type(HERO, "abilList=" + all, "manaN=9000", "mana0=9000", "HP=9000", "STR=22", "AGI=13", "INT=17", "Primary=STR", "Propernames=First",
							"nameCount=1")
					+ type(UNIT, "abilList=" + eight, "auto=Ablo", "manaN=9000", "mana0=9000", "HP=9000")
					+ type(FOE, "abilList=" + eight, "auto=Aslo", "manaN=9000", "mana0=9000", "HP=9000");
		}

		private void step() {
			this.step++;
			this.game.playTo(this.step);
		}

		@Override
		void before(final int turn, final ContinuedGame played) {
			if ((this.doing == Doing.WALKING) && ((this.step % 100) == 5)) {
				final boolean out = (this.step % 200) == 5;
				for (final CUnit unit : this.units) {
					this.game.order(unit, "CAbilityMove", OrderIds.move, unit.getX(), unit.getY() + (out ? 900 : -900), false);
				}
			}
			if ((this.doing == Doing.FIGHTING) && (this.step == 5)) {
				for (final CUnit unit : this.units) {
					this.game.order(unit, "CAbilityAttack", OrderIds.attack, unit.getX(), unit.getPlayerIndex() == 0 ? 3000 : 700, false);
				}
			}
			if ((this.doing == Doing.CASTING) && this.abilities && ((this.step % 20) == 5)) {
				for (int i = (this.step / 20) % 4; i < this.units.size(); i += 4) {
					final CUnit unit = this.units.get(i);
					unit.setMana(9000);
					BehaviorSpells.order(this.game, unit, ABILITIES[(i / 4) % 4], this.units.get(((i / 20) * 20) + ((i + 1) % 20) < this.units.size()
							? ((i / 20) * 20) + ((i + 1) % 20) : 0), false);
				}
			}
		}

		@Override
		public void close() {
			this.game.close();
		}
	}

	@Test
	void theHeroesHaveThirtyAbilitiesAndTheUnitsEightAndEachGameIsTheSame() throws IOException {
		for (final Doing doing : Doing.values()) {
			try (Army first = new Army(3, 24, doing, true); Army second = new Army(3, 24, doing, true)) {
				for (int i = 0; i < 160; i++) {
					first.step();
					second.step();
					assertEquals(first.game.checksum(), second.game.checksum(), doing + " step " + i);
				}
				assertTrue(count(first.units.get(0)) >= 30, "a hero has " + count(first.units.get(0)));
				assertTrue(count(first.units.get(3)) >= 8, "a unit has " + count(first.units.get(3)));
			}
		}
	}

	@Test
	void anAuraThatHasNoUnitMakesNoGarbage() throws IOException {
		final long[] made = new long[2];
		for (int i = 0; i < 2; i++) {
			// Of the units that stand the heroes turn invisible, and their auras with them.
			try (Army army = new Army(i * 6, 6, Doing.STANDING, true)) {
				while (army.step < 201) {
					army.step();
				}
				if (i == 1) {
					assertFalse(army.units.get(0).bestowsAuras(army.game.game), "the heroes are seen");
				}
				made[i] = AllocatedBytes.perRun(army::step);
			}
		}
		assertTrue((made[1] - made[0]) <= 2000, "six heroes made " + (made[1] - made[0]) + " bytes in a step");
	}

	private static int count(final CUnit unit) {
		int count = 0;
		for (final CAbility ability : unit.getAbilities()) {
			if (Arrays.asList(ABILITIES).contains(ability.getAlias().toString())) {
				count++;
			}
		}
		return count;
	}

	/**
	 * Run in the core folder: "time doing steps rounds" prints the time of a step, the shortest of the rounds for each,
	 * and what it allocates, with the abilities and without; "sum doing steps file" writes the checksum of every step.
	 */
	public static void main(final String[] args) throws IOException {
		final int steps = Integer.parseInt(args[2]);
		for (final Doing doing : Doing.values()) {
			if (!args[1].equals("all") && !doing.name().equals(args[1])) {
				continue;
			}
			if (args[0].equals("sum")) {
				try (Army army = new Army(12, 200, doing, true); PrintWriter out = new PrintWriter(args[3] + doing)) {
					for (int i = 0; i < steps; i++) {
						army.step();
						out.println(i + " " + Integer.toHexString(army.game.checksum()));
					}
				}
				continue;
			}
			for (final boolean abilities : new boolean[] { true, false }) {
				final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
				final long thread = Thread.currentThread().getId();
				final long[] best = new long[steps];
				Arrays.fill(best, Long.MAX_VALUE);
				long allocated = 0;
				for (int round = 0; round < Integer.parseInt(args[3]); round++) {
					allocated = 0;
					try (Army army = new Army(12, 200, doing, abilities)) {
						for (int i = 0; i < steps; i++) {
							final long bytes = threads.getThreadAllocatedBytes(thread);
							final long start = System.nanoTime();
							army.step();
							best[i] = Math.min(best[i], System.nanoTime() - start);
							allocated += threads.getThreadAllocatedBytes(thread) - bytes;
						}
					}
				}
				final long[] sorted = best.clone();
				Arrays.sort(sorted);
				System.out.printf("%s %s: mean %.0f us, median %.0f us, 99%% %.0f us, longest %.0f us, %.1f KB a step%n", doing,
						abilities ? "with abilities" : "without", Arrays.stream(best).average().getAsDouble() / 1000, sorted[steps / 2] / 1000.0,
						sorted[(steps * 99) / 100] / 1000.0, sorted[steps - 1] / 1000.0, allocated / 1024.0 / steps);
			}
		}
	}
}
