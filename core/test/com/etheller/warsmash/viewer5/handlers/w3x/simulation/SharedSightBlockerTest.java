package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** Two structures that block sight on the very same cells. */
class SharedSightBlockerTest extends SimulationTestWorld {
	private static final War3ID SHOP = War3ID.fromString("nsho");
	private static final float X = 2048;
	private static final float Y = 2048;

	@BeforeEach
	void aShopThatBlocksSight() {
		final CUnitType shop = type(SHOP, true, 0, 0, 0);
		shop.setOccluderHeight(200);
		TestObjects.set(shop, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		TestObjects.set(shop, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
	}

	private int height(final float x) {
		return this.grid.getOccluderLevels(this.grid.getFogOfWarIndexX(x), this.grid.getFogOfWarIndexY(Y));
	}

	@Test
	void oneBlocksSight() {
		create(SHOP, OWNER, X, Y);
		assertEquals(2, height(X));
	}

	@Test
	void aSecondOnTheSameCellsTakesBothAway() {
		create(SHOP, OWNER, X, Y);
		create(SHOP, OWNER, X, Y);
		assertEquals(0, height(X));
	}

	@Test
	void oneMadeInPlaceOfOneRemovedInTheSameStepDoesNotBlock() {
		final CUnit old = create(SHOP, OWNER, X, Y);
		this.game.update();
		this.game.removeUnit(old);
		create(SHOP, OWNER, X, Y);
		assertEquals(0, height(X));
	}

	@Test
	void oneMadeAfterTheRemovalHasRunBlocks() {
		final CUnit old = create(SHOP, OWNER, X, Y);
		this.game.update();
		this.game.removeUnit(old);
		this.game.update();
		create(SHOP, OWNER, X, Y);
		assertEquals(2, height(X));
	}

	@Test
	void aNeighbourThatSharesOnlySomeCellsKeepsItsHeight() {
		create(SHOP, OWNER, X, Y);
		create(SHOP, OWNER, X - 64, Y);
		assertEquals(2, height(X));
	}

	@Test
	void oneShownAgainNoLongerBlocks() {
		final CUnit shop = create(SHOP, OWNER, X, Y);
		shop.setHidden(true);
		assertEquals(2, height(X));
		shop.setHidden(false);
		assertEquals(0, height(X));
	}

	@Test
	void oneBuiltOverTakesTheHeightOfAHiddenOneWithIt() {
		for (final boolean destroyed : new boolean[] { true, false }) {
			final CUnit hidden = create(SHOP, OWNER, X, Y);
			this.game.update();
			hidden.setHidden(true);
			assertEquals(2, height(X));
			final CUnit over = create(SHOP, OWNER, X, Y);
			this.game.update();
			if (destroyed) {
				over.kill(this.game);
			}
			else {
				this.game.removeUnit(over);
			}
			this.game.update();
			assertEquals(0, height(X));
			hidden.setHidden(false);
			assertEquals(0, height(X));
			this.game.removeUnit(hidden);
			this.game.update();
		}
	}

	@Test
	void aHiddenNeighbourKeepsItsHeight() {
		create(SHOP, OWNER, X, Y).setHidden(true);
		final CUnit neighbour = create(SHOP, OWNER, X - 64, Y);
		this.game.update();
		neighbour.kill(this.game);
		assertEquals(2, height(X));
	}

	@Test
	void oneHiddenAfterAnotherWasPlacedDoesNotBlock() {
		final CUnit first = create(SHOP, OWNER, X, Y);
		final CUnit second = create(SHOP, OWNER, X, Y);
		this.game.update();
		first.setHidden(true);
		assertEquals(0, height(X));
		second.kill(this.game);
		assertEquals(0, height(X));
		first.setHidden(false);
		assertEquals(0, height(X));
	}
}
