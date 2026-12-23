package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;

/** Destructables in a saved game, by the names a real save gives them, where a removed one's id was given to another. */
class SavedDestructablesTest {
	private static final War3ID GATE = War3ID.fromString("LTg1");

	private final CDestructableType type = new CDestructableType(GATE, "Gate", 500, EnumSet.of(CTargetType.DEBRIS), "Wood", 0,
			0, 0, 0, 0, OldSaveWorld.footprint(4), null);

	@SuppressWarnings("unchecked")
	private OldSaveWorld world() throws Exception {
		final OldSaveWorld world = new OldSaveWorld();
		final CDestructableData data = new CDestructableData(new WarcraftData((WorldEditStrings) null), null);
		((Map<War3ID, CDestructableType>) TestObjects.get(data, "unitIdToUnitType")).put(GATE, this.type);
		TestObjects.set(world.game, "destructableData", data);
		TestObjects.set(world.viewer, "createdDestructables", new LinkedHashMap<>());
		return world;
	}

	private CDestructable gate(final CSimulation game, final float x) {
		final PathingGrid.RemovablePathingMapInstance pathing = game.getPathingGrid()
				.createRemovablePathingOverlayTexture(x, 1000, 270, this.type.getPathingPixelMap());
		pathing.add();
		return game.internalCreateDestructable(GATE, x, 1000, pathing, null);
	}

	private static SavedGameRules rules(final OldSaveWorld world) {
		return new SavedGameRules(world.viewer, List.of(world.game.getGlobalScope()), new ArrayList<>());
	}

	/** The game forgets a made one when it is removed: only the last is known. */
	private static void makeKnown(final OldSaveWorld world, final CDestructable destructable) {
		final Object created = TestObjects.allocate(War3MapViewer.CreatedDestructable.class);
		TestObjects.set(created, "savedHandleId", destructable.getHandleId());
		final Map<CDestructable, Object> made = new LinkedHashMap<>();
		made.put(destructable, created);
		TestObjects.set(world.viewer, "createdDestructables", made);
	}

	@Test
	void theOneInTheGameAndTheRemovedOneWithTheSameIdStayTwo() throws Exception {
		for (int order = 0; order < 2; order++) {
			final OldSaveWorld world = world();
			final CDestructable placed = gate(world.game, 1000);
			final int id = placed.getHandleId();
			world.game.removeDestructable(placed);
			world.step(2);
			final CDestructable removed = gate(world.game, 2000);
			assertEquals(id, removed.getHandleId());
			makeKnown(world, removed);
			world.game.removeDestructable(removed);
			world.step(2);
			final CDestructable made = gate(world.game, 3000);
			assertEquals(id, made.getHandleId());
			makeKnown(world, made);
			made.setLife(world.game, 123);
			final List<CDestructable> held = order == 0 ? List.of(made, placed) : List.of(placed, made);

			final ByteArrayOutputStream bodies = new ByteArrayOutputStream();
			final SavedGameRules saving = rules(world);
			saving.nameDestructables(world.game.getDestructables());
			final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(saving, new DataOutputStream(bodies));
			world.game.getHandleIdAllocator().beginSave();
			writer.writeRoot(new ArrayList<>(List.of(new ArrayList<>(held), world.game)));

			final OldSaveWorld other = world();
			gate(other.game, 1000);
			final CDestructable madeAgain = gate(other.game, 3000);
			final SavedGameRules loading = rules(other);
			loading.nameDestructable(madeAgain, id);
			final List<?> root = (List<?>) new SavedObjectGraph.Reader(loading, writer.finishTable(),
					new DataInputStream(new ByteArrayInputStream(bodies.toByteArray()))).readRoot();
			final List<?> holds = (List<?>) root.get(0);
			assertSame(madeAgain, holds.get(order));
			final CDestructable gone = (CDestructable) holds.get(1 - order);
			assertNotSame(madeAgain, gone);
			assertTrue(gone.isRemovedFromGame());
			assertEquals(1000, gone.getX());
			assertFalse(madeAgain.isRemovedFromGame());
			assertEquals(123, madeAgain.getLife());
			assertEquals(3000, madeAgain.getX());
			assertSame(madeAgain, other.game.getDestructable(id));
			final PathingGrid grid = other.game.getPathingGrid();
			assertTrue(grid.isPathable(1000, 1000, PathingGrid.PathingType.WALKABLE));
			assertFalse(grid.isPathable(3000, 1000, PathingGrid.PathingType.WALKABLE));
			other.game.removeDestructable(madeAgain);
			other.step(1);
			assertTrue(grid.isPathable(3000, 1000, PathingGrid.PathingType.WALKABLE));
		}
	}

	/** Hotfix 2 could save cells of what was removed; a load makes the cells anew from what stands. */
	@Test
	void manyRemovedBeforeAnOlderSaveAreAllGone() throws Exception {
		for (int later = 0; later < 2; later++) {
			final OldSaveWorld world = world();
			final CDestructable[] gates = new CDestructable[18];
			for (int i = 0; i < gates.length; i++) {
				gates[i] = gate(world.game, 300 + (i * 160));
			}
			final PathingGrid grid = world.game.getPathingGrid();
			assertFalse(grid.isPathable(300, 1000, PathingGrid.PathingType.WALKABLE));
			for (int i = 0; i < 17; i++) {
				world.game.removeDestructable(gates[i]);
			}
			world.step(1);
			Arrays.fill((byte[]) TestObjects.get(grid, "dynamicPathingOverlay"), (byte) PathingGrid.PathingFlags.UNWALKABLE);
			// what a load does with a save that has no such field
			grid.initAddedFields(Collections.singleton("clearedAtRemoval"));
			if (later == 1) {
				world.game.removeDestructable(gates[17]);
				world.step(1);
			}
			assertTrue(grid.isPathable(300, 1000, PathingGrid.PathingType.WALKABLE));
			assertEquals(later == 1, grid.isPathable(300 + (17 * 160), 1000, PathingGrid.PathingType.WALKABLE));
		}
	}
}
