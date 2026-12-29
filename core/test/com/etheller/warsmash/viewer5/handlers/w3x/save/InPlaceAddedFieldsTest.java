package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWalkableState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/**
 * The simulation and the pathing grid of the loading game are read in place. A save from before a field existed brings
 * none of it, and what the loading game holds there must not stand for the saved game.
 */
class InPlaceAddedFieldsTest {
	private static final int SIZE = 64;

	private static PathingGrid grid() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		wpm.setPathing(new short[SIZE * SIZE]);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	private static ArgbImage block() {
		final int[] pixels = new int[16];
		java.util.Arrays.fill(pixels, 0xFFFF0000);
		return new ArgbImage(4, 4, pixels);
	}

	private static RemovablePathingMapInstance placed(final PathingGrid grid, final float x, final float y) {
		final RemovablePathingMapInstance instance = grid.createRemovablePathingOverlayTexture(x, y, 0, block());
		instance.add();
		return instance;
	}

	private static final String[] ADDED_SINCE_FIRST_SAVES = { "clearedAtRemoval", "instanceBlocks", "blockInstances",
			"refreshStamp", "changeVersions", "changeCells", "changesLogged", "changesDroppedVersion", "scriptFlags" };

	private static int indexedInstances(final PathingGrid grid, final Set<Object> instances) {
		int found = 0;
		for (final Object[] inBlock : (Object[][]) TestObjects.get(grid, "blockInstances")) {
			for (int i = 0; (inBlock != null) && (i < inBlock.length) && (inBlock[i] != null); i++) {
				instances.add(inBlock[i]);
				found++;
			}
		}
		return found;
	}

	@Test
	void anOldSavesPathingInstancesAreIndexedAndNothingOfTheLoadingGameWaits() throws Exception {
		final PathingGrid saved = grid();
		placed(saved, 200, 200);
		final InPlaceOldSave old = InPlaceOldSave.of(saved, "pathing").without(PathingGrid.class,
				ADDED_SINCE_FIRST_SAVES);

		// The loading game placed something of its own and took another away again.
		final PathingGrid target = grid();
		placed(target, 1000, 1000);
		placed(target, 1500, 1500).remove();
		final int versionBefore = target.getOverlayVersion();

		assertSame(target, old.loadInto(target, "pathing"));

		final Set<Object> indexed = new HashSet<>();
		final int entries = indexedInstances(target, indexed);
		assertEquals(1, indexed.size(), "the instances the index reaches");
		assertTrue(entries >= 1);
		assertSame(((Set<?>) TestObjects.get(target, "dynamicPathingInstances")).iterator().next(),
				indexed.iterator().next());
		// A reader that knew the grid before the load learns nothing of what changed: it works everything out again.
		assertEquals(-1, target.collectOverlayChanges(versionBefore, new int[16]));
		assertEquals(-1, target.collectOverlayChanges(target.getOverlayVersion() - 1, new int[16]));
		assertEquals(0, target.collectOverlayChanges(target.getOverlayVersion(), new int[16]));
		assertNull(TestObjects.get(target, "scriptFlags"));
	}

	@Test
	@SuppressWarnings("unchecked")
	void aSaveWithTheInstancesInAMapOfBlocksFillsTheTableAndEmptiesTheMap() throws Exception {
		final PathingGrid saved = grid();
		final RemovablePathingMapInstance instance = placed(saved, 200, 200);
		((Map<Long, List<Object>>) TestObjects.get(saved, "instanceBlocks")).put(0L,
				new ArrayList<>(Arrays.asList(instance)));
		final InPlaceOldSave old = InPlaceOldSave.of(saved, "pathing").without(PathingGrid.class, "blockInstances");
		final PathingGrid target = grid();
		placed(target, 1000, 1000);

		old.loadInto(target, "pathing");

		assertTrue(((Map<?, ?>) TestObjects.get(target, "instanceBlocks")).isEmpty());
		final Set<Object> indexed = new HashSet<>();
		assertTrue(indexedInstances(target, indexed) >= 1);
		assertEquals(new HashSet<>((Set<?>) TestObjects.get(target, "dynamicPathingInstances")), indexed);
	}

	@Test
	void takingAnInstanceOutAfterAnOldLoadLaysDownOnlyTheSavedOnes() throws Exception {
		final PathingGrid saved = grid();
		final RemovablePathingMapInstance keep = placed(saved, 200, 200);
		final RemovablePathingMapInstance drop = placed(saved, 800, 800);
		final InPlaceOldSave old = InPlaceOldSave.of(saved, "pathing").without(PathingGrid.class,
				ADDED_SINCE_FIRST_SAVES);
		final PathingGrid target = grid();
		placed(target, 800, 800);
		old.loadInto(target, "pathing");

		RemovablePathingMapInstance loadedDrop = null;
		RemovablePathingMapInstance loadedKeep = null;
		for (final Object instance : (Set<?>) TestObjects.get(target, "dynamicPathingInstances")) {
			final float x = (Float) TestObjects.get(instance, "positionX");
			if (x > 500) {
				loadedDrop = (RemovablePathingMapInstance) instance;
			}
			else {
				loadedKeep = (RemovablePathingMapInstance) instance;
			}
		}
		assertNotNull(loadedDrop);
		assertNotNull(loadedKeep);
		final byte[] overlay = (byte[]) TestObjects.get(target, "dynamicPathingOverlay");
		final int cellKeep = target.getCellY(200) * target.getWidth() + target.getCellX(200);
		final int cellDrop = target.getCellY(800) * target.getWidth() + target.getCellX(800);
		assertTrue(overlay[cellKeep] != 0);
		assertTrue(overlay[cellDrop] != 0);

		loadedDrop.remove();
		assertTrue(overlay[cellDrop] == 0, "the removed instance's cell is open again");
		assertTrue(overlay[cellKeep] != 0, "the saved instance that stays still blocks");
	}

	/** Such a save was made between the removal of a building and the next question about the ground. */
	@Test
	void theCellsAnOldSaveHadStillToClearAreClearOnceItIsLoaded() throws Exception {
		final PathingGrid saved = grid();
		placed(saved, 200, 200);
		final int cellKeep = saved.getCellY(200) * saved.getWidth() + saved.getCellX(200);
		final int cellGone = saved.getCellY(800) * saved.getWidth() + saved.getCellX(800);
		((byte[]) TestObjects.get(saved, "dynamicPathingOverlay"))[cellGone] = 2;
		final PathingGrid target = grid();
		InPlaceOldSave.of(saved, "pathing").without(PathingGrid.class, "clearedAtRemoval").loadInto(target, "pathing");

		final byte[] overlay = (byte[]) TestObjects.get(target, "dynamicPathingOverlay");
		assertEquals(0, overlay[cellGone]);
		assertTrue(overlay[cellKeep] != 0, "a building that stands");
		assertEquals(saved.getOverlayVersion(), target.getOverlayVersion());
	}

	@Test
	void theTreesOfAnOldSaveKeepCuttingSight() throws Exception {
		final RemovablePathingMapInstance tree = placed(grid(), 200, 200);
		tree.setOccluderHeight(100);
		final RemovablePathingMapInstance target = placed(grid(), 200, 200);
		InPlaceOldSave.of(tree, "tree").without(RemovablePathingMapInstance.class, "occluderLevels").loadInto(target,
				"tree");
		assertEquals(2, TestObjects.get(target, "occluderLevels"));

		// A current save has the height itself.
		InPlaceOldSave.of(tree, "tree").loadInto(target, "tree");
		assertEquals(1, TestObjects.get(target, "occluderLevels"));

		final RemovablePathingMapInstance building = placed(grid(), 200, 200);
		InPlaceOldSave.of(building, "tree").without(RemovablePathingMapInstance.class, "occluderLevels")
				.loadInto(target, "tree");
		assertEquals(0, TestObjects.get(target, "occluderLevels"));
	}

	@Test
	void aSimulationFromBeforeTheCombatStreamTakesItFromItsMainStream() throws Exception {
		final CSimulation saved = TestObjects.allocate(CSimulation.class);
		TestObjects.set(saved, "gameTurnTick", 40);
		TestObjects.set(saved, "seededRandom", new Random(77));
		final InPlaceOldSave old = InPlaceOldSave.of(saved, "simulation").without(CSimulation.class, "combatRandom",
				"started", "startUnitCount");

		final CSimulation target = TestObjects.allocate(CSimulation.class);
		final Random newGamesStream = new Random(5);
		TestObjects.set(target, "combatRandom", newGamesStream);
		TestObjects.set(target, "seededRandom", new Random(1));
		TestObjects.set(target, "gameTurnTick", 0);
		old.loadInto(target, "simulation");

		assertEquals(40, TestObjects.get(target, "gameTurnTick"));
		assertNull(TestObjects.get(target, "combatRandom"));
		
		// Made from the saved main stream the first time it is asked for, as for a save from before it existed.
		assertNotNull(target.getCombatRandom());
		assertTrue(target.getCombatRandom() != newGamesStream);
		// The loaded game is far past the first steps, in which the map's own units are made.
		assertEquals(true, TestObjects.get(target, "started"));
	}

	@Test
	void aSimulationSavedWithinTheFirstStepsIsStillAtTheMapStart() throws Exception {
		final CSimulation saved = TestObjects.allocate(CSimulation.class);
		TestObjects.set(saved, "gameTurnTick", 1);
		TestObjects.set(saved, "seededRandom", new Random(77));
		final InPlaceOldSave old = InPlaceOldSave.of(saved, "simulation").without(CSimulation.class, "started");
		final CSimulation target = TestObjects.allocate(CSimulation.class);
		TestObjects.set(target, "seededRandom", new Random(1));
		old.loadInto(target, "simulation");
		assertEquals(false, TestObjects.get(target, "started"));
	}

	@Test
	void aSimulationOfTheCurrentFormatKeepsWhatItSaved() throws Exception {
		final CSimulation saved = TestObjects.allocate(CSimulation.class);
		final Random combat = new Random(9);
		TestObjects.set(saved, "gameTurnTick", 40);
		TestObjects.set(saved, "combatRandom", combat);
		TestObjects.set(saved, "seededRandom", new Random(77));
		TestObjects.set(saved, "started", false);
		final InPlaceOldSave current = InPlaceOldSave.of(saved, "simulation");
		final CSimulation target = TestObjects.allocate(CSimulation.class);
		TestObjects.set(target, "seededRandom", new Random(1));
		TestObjects.set(target, "started", true);
		current.loadInto(target, "simulation");
		assertNotNull(TestObjects.get(target, "combatRandom"));
		assertEquals(false, TestObjects.get(target, "started"));
	}

	/** A bridge or gate that was down when an older version saved must not carry anybody again. */
	@Test
	void aWalkableThatWasDownInAnOldSaveIsDownAfterLoading() throws Exception {
		for (final float life : new float[] { 0, 500 }) {
			final CDestructable saved = TestObjects.allocate(CDestructable.class);
			TestObjects.set(saved, "life", life);
			final InPlaceOldSave old = InPlaceOldSave.of(saved, "bridge").without(CDestructable.class, "walkableState");

			final CDestructable placed = TestObjects.allocate(CDestructable.class);
			TestObjects.set(placed, "life", life == 0 ? 500f : 0f);
			placed.setWalkableState(new CWalkableState("bridge.mdx", 10, 0, 1, 1, 1));
			placed.getWalkableState().play(life == 0 ? "stand" : "death", 0);
			old.loadInto(placed, "bridge");
			assertEquals(life, placed.getLife());
			assertEquals(life == 0 ? "death" : "stand", placed.getWalkableState().getAnimation());
			assertTrue(placed.getWalkableState().ticksPlayed(0) >= (life == 0 ? 100000 : 0));
			assertEquals(10, placed.getWalkableState().getZ());
		}
	}

	/** A walk to a target the owner has not seen yet, begun before the walk kept where that stood at the order. */
	@Test
	void anOldSavesAttackOnATargetNeverSeenDoesNotGoToTheMiddleOfTheMap() throws Exception {
		for (final boolean seen : new boolean[] { false, true }) {
			final CUnit target = TestObjects.allocate(CUnit.class);
			TestObjects.set(target, "x", 700f);
			TestObjects.set(target, "y", 800f);
			final CBehaviorMove saved = TestObjects.allocate(CBehaviorMove.class);
			TestObjects.set(saved, "followUnit", target);
			TestObjects.set(saved, "followSeen", seen);
			TestObjects.set(saved, "followSeenX", seen ? 300f : 0f);
			TestObjects.set(saved, "followSeenY", seen ? 400f : 0f);
			final InPlaceOldSave old = InPlaceOldSave.of(saved, "walk").without(CBehaviorMove.class,
					"unseenTargetNeverSighted");
			final CBehaviorMove walk = TestObjects.allocate(CBehaviorMove.class);
			old.loadInto(walk, "walk");
			assertEquals(seen ? 300f : 700f, TestObjects.get(walk, "followSeenX"));
			assertEquals(seen ? 400f : 800f, TestObjects.get(walk, "followSeenY"));
		}
	}
}
