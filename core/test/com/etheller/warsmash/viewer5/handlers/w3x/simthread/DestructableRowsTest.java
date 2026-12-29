package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The rows of the destructables in a frame are the same whether all were written or only those that changed. */
class DestructableRowsTest {
	private final List<CDestructable> list = new ArrayList<>();
	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CDestructableType tree = type(CTargetType.TREE);
	private final CDestructableType gate = type(CTargetType.DEBRIS);
	private final DestructableRows rows = new DestructableRows();

	DestructableRowsTest() {
		TestObjects.set(this.game, "destructables", this.list);
		TestObjects.set(this.game, "destructableChanges", new CDestructableChanges());
	}

	private static CDestructableType type(final CTargetType target) {
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "maxLife", 50f);
		TestObjects.set(type, "targetedAs", EnumSet.of(target));
		return type;
	}

	private CDestructable add(final int handle, final CDestructableType type) {
		final CDestructable destructable = new CDestructable(handle, handle * 7f, handle * 3f, 50, type, null, null);
		this.list.add(destructable);
		return destructable;
	}

	private void remove(final CDestructable destructable) {
		destructable.onRemove(this.game);
		TestObjects.call(this.game, "dropRemovedDestructables", new Class<?>[0]);
	}

	private DestructableFrameState write(final DestructableRows by) {
		return by.write(this.list, this.game.getDestructableChanges());
	}

	private static List<String> rowsOf(final DestructableFrameState state) {
		final List<String> rows = new ArrayList<>();
		for (int row = state.nextRow(-1); row >= 0; row = state.nextRow(row)) {
			assertEquals(row, state.indexOf(state.handle(row), state.serial(row), row));
			assertEquals(row, state.indexOf(state.handle(row), state.serial(row), rows.size() * 3));
			rows.add(state.handle(row) + " " + state.serial(row) + " " + state.x(row) + " " + state.y(row) + " "
					+ state.life(row) + " " + state.flags(row));
		}
		assertEquals(rows.size(), state.count);
		return rows;
	}

	/** What the list holds, by its handles. */
	private List<String> expected() {
		final List<CDestructable> sorted = new ArrayList<>(this.list);
		sorted.sort((a, b) -> Integer.compare(a.getHandleId(), b.getHandleId()));
		final List<String> rows = new ArrayList<>();
		for (final CDestructable one : sorted) {
			final int flags = WorldObjectFrameState.VISIBLE | (one.isDead() ? WorldObjectFrameState.DEAD : 0)
					| (one.isBlighted() ? WorldObjectFrameState.BLIGHTED : 0)
					| (one.getDestType() == this.tree ? WorldObjectFrameState.TREE : 0);
			rows.add(one.getHandleId() + " " + one.getCreationSerial() + " " + one.getX() + " " + one.getY() + " "
					+ (one.getLife() / one.getMaxLife()) + " " + flags);
		}
		return rows;
	}

	private DestructableFrameState check(final String when) {
		final DestructableFrameState state = write(this.rows);
		assertEquals(expected(), rowsOf(state), when);
		return state;
	}

	@Test
	void everyFrameHasWhatTheStepLeftAndKeepsIt() {
		final Random random = new Random(5);
		// in no order of the handles
		final List<Integer> free = new ArrayList<>();
		for (int i = 0; i < 700; i++) {
			free.add(1000 + i);
		}
		Collections.shuffle(free, random);
		for (int i = 0; i < 300; i++) {
			add(free.remove(0), (i % 9) == 0 ? this.gate : this.tree);
		}
		final ArrayDeque<DestructableFrameState> held = new ArrayDeque<>();
		final ArrayDeque<List<String>> heldRows = new ArrayDeque<>();
		for (int step = 0; step < 3000; step++) {
			final int changes = random.nextInt(200) == 0 ? 400 : random.nextInt(4);
			for (int i = 0; i < changes; i++) {
				final CDestructable destructable = this.list.get(random.nextInt(this.list.size()));
				switch (random.nextInt(5)) {
				case 0:
					destructable.setBlighted(this.game, random.nextBoolean());
					break;
				case 1:
					destructable.setMaxLife(this.game, 20 + random.nextInt(100));
					break;
				default:
					destructable.setLife(this.game, random.nextInt(50));
					break;
				}
			}
			if (random.nextInt(100) == 0) {
				add(free.remove(0), this.tree);
			}
			if (random.nextInt(60) == 0) {
				final CDestructable removed = this.list.get(random.nextInt(this.list.size()));
				remove(removed);
				if (random.nextBoolean()) {
					// one made in the same step, with the same number of them as before
					add(removed.getHandleId(), this.gate);
				}
				else {
					free.add(removed.getHandleId());
				}
				removed.setLife(this.game, 3);
			}
			if (random.nextInt(4) == 0) {
				// a step whose frame found no room
				continue;
			}
			held.add(check("step " + step));
			heldRows.add(expected());
			if (held.size() > 6) {
				assertEquals(heldRows.remove(), rowsOf(held.remove()), "a frame of steps ago, at step " + step);
			}
		}
	}

	@Test
	void aRemovedOneLosesItsRowAndWhatHappensToItLaterIsNotShown() {
		for (int i = 0; i < 5; i++) {
			add(1000 + i, this.tree);
		}
		check("start");
		final CDestructable gone = this.list.get(2);
		gone.setLife(this.game, 0);
		gone.onRemove(this.game);
		this.game.destructablesRestored();
		// One more in the same step: as many rows as before.
		add(900, this.tree);
		assertEquals(5, this.list.size());
		final DestructableFrameState state = check("removed");
		assertEquals(-1, state.indexOf(1002, gone.getCreationSerial()));
		gone.setMaxLife(this.game, 80);
		gone.setLife(this.game, 30);
		gone.setBlighted(this.game, true);
		check("changed after its removal");
	}

	@Test
	void aLoadedGameIsWrittenWhole() {
		for (int i = 0; i < 5; i++) {
			add(1000 + i, this.tree);
		}
		check("start");
		TestObjects.set(this.list.get(3), "life", 7f);
		this.game.destructablesRestored();
		check("loaded");
	}

	@Test
	void whatDidNotChangeCostsAFrameNothing() {
		for (int i = 0; i < 1000; i++) {
			add(1000 + i, this.tree);
		}
		final DestructableFrameState first = check("start");
		assertSame(first, write(this.rows));
		this.list.get(400).setLife(this.game, 9);
		final DestructableFrameState changed = check("one changed");
		int others = 0;
		for (int i = 0; i < first.pageCount; i++) {
			others += first.pages[i] == changed.pages[i] ? 0 : 1;
		}
		assertEquals(1, others);
		assertEquals(1f, first.life(first.indexOf(1400)));
		// all are looked at again after a load
		this.game.destructablesRestored();
		assertSame(changed, write(this.rows));
	}

	@Test
	void manyMadeAndRemovedOneByOne() {
		final Random random = new Random(11);
		for (int step = 0; step < 4000; step++) {
			if ((random.nextInt(4000) > step) || this.list.isEmpty()) {
				final int handle = random.nextInt(8) == 0 ? 500 - step : 1000 + (step * 2);
				add(handle, this.tree).setBlighted(this.game, random.nextBoolean());
			}
			else {
				remove(this.list.get(random.nextInt(this.list.size())));
			}
			if ((step % 7) == 0) {
				check("step " + step);
			}
		}
		while (!this.list.isEmpty()) {
			remove(this.list.get(random.nextInt(this.list.size())));
			check(this.list.size() + " left");
		}
		add(3, this.gate).setBlighted(this.game, true);
		check("one again");
	}

	@Test
	void theListOfAnOlderSaveLosesWhatWasRemoved() {
		final CDestructable first = add(1000, this.tree);
		final CDestructable removed = add(1001, this.tree);
		final CDestructable later = add(1002, this.tree);
		TestObjects.set(removed, "removedFromGame", true);
		// what was removed read into the one that has its id now
		this.list.add(1, later);
		this.game.destructablesRestored();
		assertEquals(Arrays.asList(first, later), this.list);
	}
}
