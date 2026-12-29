package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The items the simulation thread gives the pick-up buttons follow what happens to them. */
class ItemPickupFollowsTest {
	private final ItemPickupModel model = new ItemPickupModel();
	private final List<CUnit> takers = new ArrayList<>();

	private PickupWorld world;

	private float look() {
		this.world.steps(20);
		this.model.write(this.world.game(), 0, this.takers);
		return this.model.itemCount == 0 ? -1 : this.model.itemPlace[0];
	}

	@Test
	void droppedMovedHiddenAndShownAgain() throws IOException {
		this.world = new PickupWorld();
		final CUnit hero = this.world.unit("Xh01", 0, 1000, 1000);
		assertEquals(-1, look());
		final CItem item = this.world.item("xi01", 1200, 1000);
		assertEquals(item.getX(), look());
		item.setPointAndCheckUnstuck(1100, 1000, this.world.game());
		assertEquals(item.getX(), look());
		item.setHidden(true);
		assertEquals(-1, look());
		item.setHidden(false);
		assertEquals(item.getX(), look());
		hero.getInventoryData().giveItem(this.world.game(), hero, item, false);
		assertEquals(-1, look());
		hero.getInventoryData().dropItem(this.world.game(), hero, 0, 1300, 1000, false);
		assertEquals(item.getX(), look());
	}
}
