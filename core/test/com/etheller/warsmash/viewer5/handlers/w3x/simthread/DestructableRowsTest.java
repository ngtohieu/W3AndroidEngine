package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
	private final SimFrameWriter writer = new SimFrameWriter(null, 0);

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

	private void write(final SimFrameWriter by, final WorldObjectFrameState state) {
		state.clear();
		TestObjects.call(by, "writeDestructables", new Class<?>[] { CSimulation.class, WorldObjectFrameState.class },
				this.game, state);
	}

	private void check(final WorldObjectFrameState state, final String when) {
		write(this.writer, state);
		final WorldObjectFrameState all = new WorldObjectFrameState();
		write(new SimFrameWriter(null, 0), all);
		final int n = this.list.size();
		assertEquals(n, state.count, when);
		assertArrayEquals(Arrays.copyOf(all.handle, n), Arrays.copyOf(state.handle, n), when);
		assertArrayEquals(Arrays.copyOf(all.serial, n), Arrays.copyOf(state.serial, n), when);
		assertArrayEquals(Arrays.copyOf(all.x, n), Arrays.copyOf(state.x, n), when);
		assertArrayEquals(Arrays.copyOf(all.y, n), Arrays.copyOf(state.y, n), when);
		assertArrayEquals(Arrays.copyOf(all.life, n), Arrays.copyOf(state.life, n), when);
		assertArrayEquals(Arrays.copyOf(all.flags, n), Arrays.copyOf(state.flags, n), when);
	}

	@Test
	void everySlotCatchesUpWithWhatChangedSinceItWasWritten() {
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
		final WorldObjectFrameState[] slots = new WorldObjectFrameState[4];
		for (int i = 0; i < slots.length; i++) {
			slots[i] = new WorldObjectFrameState();
		}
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
			if (random.nextInt(50) == 0) {
				slots[random.nextInt(slots.length)].trim();
			}
			check(slots[random.nextInt(slots.length)], "step " + step);
		}
	}

	@Test
	void aRemovedOneLosesItsRowAndWhatHappensToItLaterIsNotShown() {
		for (int i = 0; i < 5; i++) {
			add(1000 + i, this.tree);
		}
		final WorldObjectFrameState slot = new WorldObjectFrameState();
		check(slot, "start");
		final CDestructable gone = this.list.get(2);
		gone.setLife(this.game, 0);
		gone.onRemove(this.game);
		this.game.destructablesRestored();
		// One more in the same step: as many rows as before.
		add(900, this.tree);
		assertEquals(5, this.list.size());
		check(slot, "removed");
		assertEquals(-1, slot.indexOf(1002, gone.getCreationSerial()));
		gone.setMaxLife(this.game, 80);
		gone.setLife(this.game, 30);
		gone.setBlighted(this.game, true);
		check(slot, "changed after its removal");
	}

	@Test
	void aLoadedGameIsWrittenWhole() {
		for (int i = 0; i < 5; i++) {
			add(1000 + i, this.tree);
		}
		final WorldObjectFrameState slot = new WorldObjectFrameState();
		check(slot, "start");
		TestObjects.set(this.list.get(3), "life", 7f);
		this.game.destructablesRestored();
		check(slot, "loaded");
	}

	@Test
	void onlyWhatChangedIsWritten() {
		for (int i = 0; i < 5; i++) {
			add(1000 + i, this.tree);
		}
		final WorldObjectFrameState slot = new WorldObjectFrameState();
		check(slot, "start");
		slot.x[2] = -1;
		slot.x[4] = -1;
		this.list.get(4).setLife(this.game, 9);
		write(this.writer, slot);
		assertEquals(-1, slot.x[2]);
		assertEquals(1004 * 7f, slot.x[4]);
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
