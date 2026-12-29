package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Units far out of view are not worked out on the ground every frame, but stand right once they are looked at. */
class UnitsOutOfViewTest extends WorldFrameRig {
	private static final class Slope extends Terrain {
		private int asked;
		private float height;

		private Slope() throws Exception {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public float getGroundHeight(final float x, final float y) {
			this.asked++;
			return this.height + (x * 0.1f);
		}

		@Override
		public void update(final float deltaTime) {
		}

		@Override
		public void renderGround(final DynamicShadowManager dynamicShadowManager) {
		}

		@Override
		public void renderCliffs() {
		}

		@Override
		public void renderWater(final DynamicShadowManager dynamicShadowManager) {
		}
	}

	private Slope slope;

	@Override
	Terrain ground() {
		this.slope = TestObjects.allocate(Slope.class);
		return this.slope;
	}

	private void lookAt(final float x) {
		this.map.worldScene.camera.ortho(x - 3000, x + 3000, -3000, 3000, -3000, 3000);
	}

	private int askedIn(final int frames) {
		this.slope.asked = 0;
		for (int i = 0; i < frames; i++) {
			frame();
		}
		return this.slope.asked;
	}

	private void assertOnGround() {
		for (final RenderUnit unit : this.map.units) {
			assertEquals(this.slope.height + (unit.location[0] * 0.1f), unit.location[2], 0.01f);
		}
	}

	@Test
	void theGroundUnderThemIsAskedForNowAndThen() {
		final int inView = askedIn(32);
		lookAt(30000);
		askedIn(2);
		final int outOfView = askedIn(32);
		assertTrue(outOfView <= (inView / 8), outOfView + " of " + inView);
		assertTrue(outOfView >= (UNITS * 2), "each of them is placed anew: " + outOfView);
	}

	@Test
	void theyWalkOnAndStandOnTheGroundWhenTheyAreLookedAt() {
		askedIn(2);
		lookAt(30000);
		askedIn(3);
		this.slope.height = 300;
		askedIn(5);
		for (int i = 0; i < UNITS; i++) {
			final CUnit unit = this.units.get(i);
			assertEquals(unit.getX(), this.map.units.get(i).location[0], 60);
		}
		lookAt(0);
		frame();
		assertOnGround();
	}

	@Test
	void theirHeightIsNeverOldOutOfView() {
		askedIn(2);
		lookAt(30000);
		askedIn(3);
		this.slope.height = 300;
		askedIn(16);
		for (final RenderUnit unit : this.map.units) {
			assertTrue(unit.location[2] > 0, "" + unit.location[2]);
		}
	}
}
