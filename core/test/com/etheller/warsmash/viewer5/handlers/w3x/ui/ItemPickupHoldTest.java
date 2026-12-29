package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.PointerEvent.Action;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** A tap on a pick-up button takes the item; a hold shows its name and takes nothing. */
class ItemPickupHoldTest {
	private static final long HOLD = 450;

	/** Counts the orders to pick up, each of which starts with the simulation held. */
	private static final class Viewer extends War3MapViewer {
		int pickUps;

		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public void whileSimulationHeld(final PerfStats.Micro part, final PerfStats.Count count, final Runnable action) {
			this.pickUps++;
		}
	}

	private final Viewer viewer = TestObjects.allocate(Viewer.class);
	private ItemPickupHud hud;

	@BeforeEach
	void aButtonOverAnItem() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "war3MapViewer", this.viewer);
		this.hud = new ItemPickupHud(ui);
		((int[]) TestObjects.get(this.hud, "itemHandle"))[0] = 77;
		((String[]) TestObjects.get(this.hud, "itemName"))[0] = "|cffffcc00Orb|r of Tests";
		TestObjects.set(this.hud, "itemCount", 1);
		TestObjects.set(this.hud, "diameter", 80f);
		((ItemPickupLayout) TestObjects.get(this.hud, "layout")).place(new float[] { 800 }, new float[] { 400 }, 1, 80, 0,
				0, 1600, 700, 800, 350, null);
	}

	private void down() {
		assertTrue(this.hud.pointer(Action.DOWN, 1, 800, 400 - (ItemPickupLayout.LIFT * 80)));
	}

	private void up() {
		assertTrue(this.hud.pointer(Action.UP, 1, 800, 400 - (ItemPickupLayout.LIFT * 80)));
	}

	@Test
	void aTapTakesTheItem() {
		down();
		this.hud.hold(1000, HOLD);
		this.hud.hold(1000 + HOLD - 1, HOLD);
		up();
		assertEquals(1, this.viewer.pickUps);
	}

	@Test
	void aHoldShowsTheNameAndTakesNothing() {
		down();
		this.hud.hold(1000, HOLD);
		assertNull(TestObjects.get(this.hud, "heldName"));
		this.hud.hold(1000 + HOLD, HOLD);
		assertEquals("Orb of Tests", TestObjects.get(this.hud, "heldName"));
		up();
		assertEquals(0, this.viewer.pickUps);
		assertNull(TestObjects.get(this.hud, "heldName"));
	}

	@Test
	void theTapAfterAHoldTakesTheItemAgain() {
		down();
		this.hud.hold(1000, HOLD);
		this.hud.hold(2000, HOLD);
		up();
		down();
		this.hud.hold(3000, HOLD);
		up();
		assertEquals(1, this.viewer.pickUps);
	}

	@Test
	void theNameStandsOverTheButtonAndStaysOnTheScreen() {
		final float[] at = new float[2];
		ItemPickupHud.placeName(at, 800, 400, 40, 200, 30, 0, 0, 1600);
		assertEquals(700, at[0], 0.01f);
		assertTrue((at[1] + 30) < (400 - 40), "over the button, clear of the finger: " + at[1]);
		ItemPickupHud.placeName(at, 30, 400, 40, 200, 30, 10, 0, 1600);
		assertEquals(10, at[0], 0.01f);
		ItemPickupHud.placeName(at, 1580, 400, 40, 200, 30, 0, 0, 1600);
		assertEquals(1400, at[0], 0.01f);
		ItemPickupHud.placeName(at, 800, 60, 40, 200, 30, 0, 0, 1600);
		assertTrue(at[1] > (60 + 40), "under a button at the top of the screen: " + at[1]);
	}
}
