package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** Where a building whose type has no footprint may be placed: a square of its collision size has to be free. */
class PlaceWithoutFootprintTest {
	private static final int CELLS = 32;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private PathingGrid grid;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision",
				new CWorldCollision(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f), 64f));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "buildingAngle", 270f);
		TestObjects.set(this.game, "gameplayConstants", constants);
	}

	/** Asks for the middle of cell 16, 16 with the cell that many to its right unbuildable. */
	private boolean obstructed(final ArgbImage footprint, final float collisionSize, final int blockedCellsAway) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "abilityList", List.of());
		TestObjects.set(type, "buildingPathingPixelMap", footprint);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		this.grid.setCellPathing(16 + blockedCellsAway, 16, PathingFlags.UNBUILDABLE);
		final float middle = (16 * 32f) + 16f;
		return AbstractCAbilityBuild.isBuildLocationObstructed(this.game, type, footprint, false, middle, middle, null,
				null);
	}

	@Test
	void aCollisionSizeOf40NeedsThreeCells() {
		assertFalse(obstructed(null, 40f, 2));
		assertTrue(obstructed(null, 40f, 1));
	}

	@Test
	void aFootprintOfNoCellsNeedsNone() {
		assertFalse(obstructed(new ArgbImage(0, 0, new int[0]), 40f, 0));
	}
}
