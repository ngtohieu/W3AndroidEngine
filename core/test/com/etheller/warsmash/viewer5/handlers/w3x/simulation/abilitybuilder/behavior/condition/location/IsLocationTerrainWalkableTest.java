package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.location;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;

/** What the condition reads: the walkable flag of the map's own ground inside the playable area. */
class IsLocationTerrainWalkableTest {
	private static final int SIZE = 8;
	private static final int CAST_ID = 7;

	private PathingGrid grid;
	private CSimulation simulation;

	@BeforeEach
	void aMapWithOneCellOfBorder() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		wpm.setPathing(new short[SIZE * SIZE]);
		this.grid = new PathingGrid(wpm, new float[] { 0f, 0f });
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "pathingGrid", this.grid);
		TestObjects.set(this.simulation, "playableMapArea", new Rectangle(32f, 32f, 192f, 192f));
	}

	private boolean walkable(final float x, final float y) {
		final Map<String, Object> store = new HashMap<>();
		final ABConditionIsLocationTerrainWalkable condition = new ABConditionIsLocationTerrainWalkable();
		TestObjects.set(condition, "location", new ABLocationCallback() {
			@Override
			public AbilityPointTarget callback(final CSimulation game, final CUnit caster,
					final Map<String, Object> localStore, final int castId) {
				assertEquals(IsLocationTerrainWalkableTest.this.simulation, game);
				assertEquals(store, localStore);
				assertEquals(CAST_ID, castId);
				return new AbilityPointTarget(x, y);
			}
		});
		return condition.callback(this.simulation, null, store, CAST_ID);
	}

	@Test
	void onlyTheWalkableFlagOfTheCellCounts() {
		this.grid.setCellPathing(3, 3, PathingFlags.UNWALKABLE);
		this.grid.setCellPathing(5, 3, (short) (PathingFlags.UNFLYABLE | PathingFlags.UNBUILDABLE
				| PathingFlags.BLIGHTED | PathingFlags.UNSWIMABLE));
		assertEquals(false, walkable(96f, 96f));
		assertEquals(false, walkable(127.5f, 127.5f));
		assertEquals(true, walkable(95.5f, 100f));
		assertEquals(true, walkable(128f, 100f));
		assertEquals(true, walkable(170f, 100f));
	}

	@Test
	void aBuildingOnTheGroundDoesNotCount() {
		final byte[] overlay = (byte[]) TestObjects.get(this.grid, "dynamicPathingOverlay");
		overlay[(3 * SIZE) + 3] = (byte) PathingFlags.UNWALKABLE;
		assertFalse(this.grid.isPathable(100f, 100f, MovementType.FOOT));
		assertEquals(true, walkable(100f, 100f));
	}

	@Test
	void groundOutsideThePlayableAreaIsNotWalkable() {
		assertEquals(true, walkable(32f, 32f));
		assertEquals(false, walkable(31.5f, 100f));
		assertEquals(false, walkable(100f, 31.5f));
		// the far edges belong to the area
		assertEquals(true, walkable(224f, 224f));
		assertEquals(false, walkable(224.5f, 100f));
		assertEquals(false, walkable(100f, 224.5f));
		assertEquals(false, walkable(-500f, 5000f));
	}
}
