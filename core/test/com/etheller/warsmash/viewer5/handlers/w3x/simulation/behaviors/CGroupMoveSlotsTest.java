package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;

/** The slots of Footmen (rows 140 apart, lanes 184) ordered east, as distances ahead and to the left of the point. */
class CGroupMoveSlotsTest {
	private static final int CELLS = 192;
	private static final float X = 4000f;
	private static final float Y = 3000f;

	private short[] pathing;
	private WalkingWorld world;
	private final List<CUnit> units = new ArrayList<>();

	@BeforeEach
	void openGround() throws IOException {
		world(new short[CELLS * CELLS]);
	}

	private void world(final short[] ground) throws IOException {
		this.pathing = ground;
		this.units.clear();
		this.world = new WalkingWorld(CELLS, ground);
		final DataTable table = new DataTable(null);
		final Element behind = new Element("hrif", table);
		behind.setField("formation", "2");
		table.put("hrif", behind);
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitData", table);
		TestObjects.set(this.world.simulation, "unitData", unitData);
	}

	/** Units in one column, the leftmost first. */
	private void column(final int count, final float x) {
		for (int i = 0; i < count; i++) {
			this.units.add(this.world.unit(x, Y + ((((count - 1) / 2f) - i) * 70f), 0f, 270, 31f, 0.6f, 1.05f));
		}
	}

	private void riflemen(final int count, final float x) {
		final int first = this.units.size();
		column(count, x);
		for (final CUnit unit : this.units.subList(first, first + count)) {
			TestObjects.set(unit, "typeId", War3ID.fromString("hrif"));
		}
	}

	private void assertSlots(final float... aheadAndLeft) {
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(aheadAndLeft.length, slots.length);
		for (int i = 0; i < slots.length; i += 2) {
			assertEquals(aheadAndLeft[i], slots[i] - X, 0.1f, "ahead of unit " + (i / 2));
			assertEquals(aheadAndLeft[i + 1], slots[i + 1] - Y, 0.1f, "left of unit " + (i / 2));
		}
	}

	@Test
	void theMeanOfFiveSlotsLiesOnThePoint() {
		column(3, 3100f);
		column(2, 3000f);
		assertSlots(56f, 184f, 56f, 0f, 56f, -184f, -84f, 184f, -84f, -184f);
	}

	@Test
	void theMeanOfEightSlotsLiesOnThePoint() {
		column(3, 3200f);
		column(3, 3100f);
		column(2, 3000f);
		assertSlots(122.5f, 184f, 122.5f, 0f, 122.5f, -184f, -17.5f, 184f, -17.5f, 0f, -17.5f, -184f, -157.5f, 184f,
				-157.5f, -184f);
	}

	@Test
	void fullRowsStandAsBefore() {
		column(3, 3100f);
		column(3, 3000f);
		assertSlots(70f, 184f, 70f, 0f, 70f, -184f, -70f, 184f, -70f, 0f, -70f, -184f);
	}

	@Test
	void aRowOfThreeSpreadsEvenlyOverFourLanes() {
		column(4, 3200f);
		column(4, 3100f);
		column(3, 3000f);
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(276f, slots[17] - Y, 0.1f);
		assertEquals(0f, slots[19] - Y, 0.1f);
		assertEquals(-276f, slots[21] - Y, 0.1f);
	}

	@Test
	void anotherRankBeginsAnotherRow() {
		riflemen(2, 3100f);
		column(4, 3000f);
		// three lanes: Footmen 3 and 1, then the Riflemen over the same width
		assertSlots(-163.33f, 184f, -163.33f, -184f, 116.67f, 184f, 116.67f, 0f, 116.67f, -184f, -23.33f, 0f);
	}

	@Test
	void unitsFarApartMakeTheirOwnFormations() {
		column(2, 3000f);
		column(2, 1000f);
		assertSlots(0f, 92f, 0f, -92f, 0f, 92f, 0f, -92f);
	}

	@Test
	void oneAfterAnotherWithinReachIsOneFormation() {
		column(1, 2000f);
		column(1, 1000f);
		column(1, 100f);
		assertSlots(0f, 184f, 0f, 0f, 0f, -184f);
	}

	@Test
	void aWallBetweenThemThatIsALongWayRoundPartsThem() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int row = 30; row < 160; row++) {
			ground[(row * CELLS) + 50] = (short) 0x000A;
		}
		world(ground);
		column(1, 1500f);
		column(1, 1700f);
		assertSlots(0f, 0f, 0f, 0f);
	}

	@Test
	void aSlotBehindAWallIsNotTaken() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int column = 0; column < CELLS; column++) {
			ground[(96 * CELLS) + column] = (short) 0x000A;
		}
		world(ground);
		column(3, 3000f - 200f);
		// the wall is at 72 to 104 left of the point; the left slot would be at 184
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(X, slots[0], 16f);
		assertEquals(Y + 56f, slots[1], 0.1f);
		assertEquals(Y, slots[3], 0.1f);
		assertEquals(Y - 184f, slots[5], 0.1f);
	}

	@Test
	void aSlotALongWayRoundAWallIsGivenUpForThePoint() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int column = 115; column < 135; column++) {
			ground[(96 * CELLS) + column] = (short) 0x000A;
		}
		world(ground);
		column(3, 2800f);
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(X, slots[0], 0.1f);
		assertEquals(Y, slots[1], 0.1f);
	}
}
