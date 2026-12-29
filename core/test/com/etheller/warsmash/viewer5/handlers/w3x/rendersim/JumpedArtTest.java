package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CBuffCyclone;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** Art that has to follow, or go with, what happened to its unit. */
class JumpedArtTest {
	@Test
	void theSelectionCircleGoesWithAUnitThatChangesFormWhereItWasNotYetDrawn() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "location", new float[] { 100, 200, 0 });
		final SplatModel.SplatMover circle = TestObjects.allocate(SplatModel.SplatMover.class);
		final float[] corners = { 80, 180, 120, 220, 5 };
		TestObjects.set(circle, "splatModel", TestObjects.allocate(SplatModel.class));
		TestObjects.set(circle, "locs", corners);
		TestObjects.set(circle, "hidden", true);
		unit.selectionCircle = circle;

		final War3MapViewer map = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(map, "terrain", TestObjects.allocate(Terrain.class));
		// there is no new type here: the marks are moved before anything is read from it
		assertThrows(NullPointerException.class,
				() -> unit.resetRenderUnit(map, 600, 250, 0, 0, 0, false, 0, null, null, false, null, 1, 1, 1, 1));

		assertArrayEquals(new float[] { 580, 230, 620, 270, 5 }, corners);
	}

	@Test
	void theWhirlwindOfACycloneGoesAtOnce() {
		final List<String> calls = new ArrayList<>();
		final CBuffCyclone buff = TestObjects.allocate(CBuffCyclone.class);
		TestObjects.set(buff, "whirlwind", new SimulationRenderComponentModel() {
			@Override
			public void remove() {
				calls.add("death");
			}

			@Override
			public void removeAtOnce() {
				calls.add("at once");
			}

			@Override
			public void setHeight(final float height) {
			}
		});

		buff.onUnitRemovedFromGame(null, null);

		assertEquals(List.of("at once"), calls);
	}
}
