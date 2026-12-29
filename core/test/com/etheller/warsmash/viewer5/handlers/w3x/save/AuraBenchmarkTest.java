package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Times the simulation step of an army under six auras and three timed buffs that are cast again and again. The test
 * only sees that all of it is there and the same each time; {@link #main} measures.
 */
class AuraBenchmarkTest {
	private static final String[] AURAS = { "AEah", "AHab", "AUau", "AUav", "Aakb", "Aoar" };
	private static final String[] ROARS = { "Aroa", "ANbr", "ANht" };
	private static final String CARRIER = "v0c1";
	private static final int RECAST_STEPS = 100;

	private static final class Army extends BehaviorSpells implements AutoCloseable {
		private final ContinuedGame game;
		private final List<CUnit> units = new ArrayList<>();
		private final List<CUnit> casters = new ArrayList<>();
		private int step = 0;

		/** @param all whether every unit has the six auras, or one in twenty */
		private Army(final int count, final boolean all) throws IOException {
			super("AEah", "AHab", "AUau", "AUav", "Aakb", "Aoar", "Aroa", "ANbr", "ANht");
			this.game = new ContinuedGame(this);
			for (int i = 0; i < count; i++) {
				this.units.add(this.game.place(all || ((i % 20) == 10) ? CARRIER : BehaviorSpells.PLAIN, 0, 1000 + ((i % 20) * 80),
						1400 + ((i / 20) * 80)));
			}
			for (final String roar : ROARS) {
				this.casters.add(this.game.place(BehaviorSpells.caster(roar), 0, 1760, 2300));
			}
		}

		@Override
		String units() {
			return super.units() + type(CARRIER, "abilList=" + String.join(",", AURAS));
		}

		@Override
		String abilities() {
			return super.abilities().replaceAll("(?m)^Area(\\d)=.*$", "Area$1=2000").replaceAll("(?m)^Rng(\\d)=600$", "Rng$1=1000").replaceAll("(?m)^Cost(\\d)=.*$", "Cost$1=0")
					.replaceAll("(?m)^(Dur|HeroDur)(\\d)=.*$", "$1$2=4");
		}

		private void step() {
			this.step++;
			this.game.playTo(this.step);
		}

		/** Orders of the next step: the buffs again, and a tenth of the units on their way out of the auras and back. */
		@Override
		void before(final int turn, final ContinuedGame played) {
			if ((this.step % RECAST_STEPS) == 10) {
				for (int i = 0; i < ROARS.length; i++) {
					BehaviorSpells.order(this.game, this.casters.get(i), ROARS[i], this.casters.get(i), false);
				}
			}
			if ((this.step % RECAST_STEPS) == 50) {
				final boolean out = (this.step % (2 * RECAST_STEPS)) == 50;
				for (int i = 0; i < this.units.size(); i += 10) {
					final CUnit unit = this.units.get(i);
					this.game.order(unit, "CAbilityMove", OrderIds.move, unit.getX(), unit.getY() + (out ? 1500 : -1500), false);
				}
			}
		}

		private int buffs() {
			int buffs = 0;
			for (final CUnit unit : this.units) {
				for (final CAbility ability : unit.getAbilities()) {
					if (ability instanceof CBuff) {
						buffs++;
					}
				}
			}
			return buffs;
		}

		@Override
		public void close() {
			this.game.close();
		}
	}

	@Test
	void everyUnitIsUnderAllAurasAndBuffsAndEachGameIsTheSame() throws IOException {
		for (final boolean all : new boolean[] { false, true }) {
			try (Army first = new Army(40, all); Army second = new Army(40, all)) {
				int most = 0;
				// The healing aura is only on who lacks life.
				for (final Army army : List.of(first, second)) {
					for (final CUnit unit : army.units) {
						unit.setLife(army.game.game, 1);
					}
				}
				for (int i = 0; i < 160; i++) {
					first.step();
					second.step();
					assertEquals(first.game.checksum(), second.game.checksum(), "step " + i);
					most = Math.max(most, first.buffs());
				}
				assertEquals(40 * (AURAS.length + ROARS.length), most);
				assertTrue(first.buffs() > 0);
			}
		}
	}

	/**
	 * Run in the core folder: "time units steps rounds" prints the time of a step, the shortest of the rounds for each,
	 * and what it allocates; "sum units steps file" writes the checksum of every step, to compare two builds.
	 */
	public static void main(final String[] args) throws IOException {
		final int units = Integer.parseInt(args[1]);
		final int steps = Integer.parseInt(args[2]);
		for (final boolean all : new boolean[] { false, true }) {
			if (args[0].equals("sum")) {
				try (Army army = new Army(units, all); PrintWriter out = new PrintWriter(args[3] + (all ? "all" : "some"))) {
					for (int i = 0; i < steps; i++) {
						army.step();
						out.println(i + " " + Integer.toHexString(army.game.checksum()));
					}
				}
				continue;
			}
			final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
			final long thread = Thread.currentThread().getId();
			final long[] best = new long[steps];
			Arrays.fill(best, Long.MAX_VALUE);
			long allocated = 0;
			for (int round = 0; round < Integer.parseInt(args[3]); round++) {
				allocated = 0;
				try (Army army = new Army(units, all)) {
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
			System.out.printf("%d units, %s with auras: mean %.0f us, median %.0f us, 99%% %.0f us, longest %.0f us, %.1f KB a step%n",
					units, all ? "each" : "one in twenty", Arrays.stream(best).average().getAsDouble() / 1000, sorted[steps / 2] / 1000.0,
					sorted[(steps * 99) / 100] / 1000.0, sorted[steps - 1] / 1000.0, allocated / 1024.0 / steps);
		}
	}
}
