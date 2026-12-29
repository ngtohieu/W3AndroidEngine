package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** The data fields that say where a selection circle lies over water and whether a doodad shows out of sight. */
class ShownOnWaterAndInFogTest {
	private static boolean circleAboveWater(final String value) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(("[hshy]\n" + value).getBytes(StandardCharsets.UTF_8)), true);
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "UnitUI", true);
		final CUnitType type = (CUnitType) TestObjects.call(new CUnitData(null, data, null, null, null, 1, 1),
				"parseUnitType", new Class<?>[] { War3ID.class, ArgbImage.class, GameObject.class },
				War3ID.fromString("hshy"), null, data.get("hshy"));
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		return RenderUnit.isSelectionCircleAboveWater(unit);
	}

	@Test
	void theDataPutTheCircleOfAnyUnitOnTheWater() throws IOException {
		assertEquals(true, circleAboveWater("selCircOnWater=1\n"));
		for (final String none : new String[] { "", "0", "_", "-", " " }) {
			assertEquals(false, circleAboveWater("selCircOnWater=" + none + "\n"), "'" + none + "'");
		}
	}

	private static CUnit unitOf(final MovementType type) throws ClassNotFoundException {
		final CUnitType unitType = TestObjects.allocate(CUnitType.class);
		TestObjects.set(unitType, "movementType", type);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", unitType);
		TestObjects.set(unit, "movement",
				TestObjects.allocate(Class.forName(CUnit.class.getPackage().getName() + ".CUnitMovementState")));
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		return unit;
	}

	@Test
	void aSwimmerHeldInPlaceOrWithoutCollisionStaysOnTheWater() throws ClassNotFoundException {
		for (final MovementType type : new MovementType[] { MovementType.AMPHIBIOUS, MovementType.FLOAT }) {
			final CUnit unit = unitOf(type);
			final Object movement = TestObjects.get(unit, "movement");
			assertEquals("true true", onWater(unit), type + " free");
			TestObjects.set(movement, "moveDisabled", true);
			assertEquals("true true", onWater(unit), type + " held in place");
			TestObjects.set(movement, "moveDisabled", false);
			TestObjects.set(movement, "movementOverride", MovementType.FOOT_NO_COLLISION);
			assertEquals("true true", onWater(unit), type + " without collision");
		}
		final CUnit walker = unitOf(MovementType.FOOT);
		assertEquals("false false", onWater(walker));
		TestObjects.set(walker, "scriptMovementOverride", MovementType.AMPHIBIOUS);
		assertEquals("true true", onWater(walker), "made a swimmer by a script");
		final CUnit building = unitOf(MovementType.DISABLED);
		TestObjects.set(building, "moveBehavior", null);
		assertEquals("false false", onWater(building), "a building");
	}

	private static String onWater(final CUnit unit) {
		return RenderUnit.isSelectionCircleAboveWater(unit) + " " + unit.isMovementOnWaterAllowed();
	}

	/** Whether the doodad shows while its place is seen, fogged and never seen, and once it is seen again. */
	private static String shown(final boolean shownInFog) {
		final RenderDoodad doodad = TestObjects.allocate(RenderDoodad.class);
		TestObjects.set(doodad, "instance", TestObjects.allocate(MdxComplexInstance.class));
		TestObjects.set(doodad, "animatesInFog", true);
		TestObjects.set(doodad, "shownInFog", shownInFog);
		TestObjects.set(doodad.instance, "attachments", new ArrayList<>());
		doodad.instance.show();
		final PathingGrid grid = new PathingGrid(new War3MapWpm(4, 4, new short[16]), new float[] { 0, 0 });
		final CFogState[] states = { CFogState.VISIBLE, CFogState.FOGGED, CFogState.MASKED };
		final StringBuilder shown = new StringBuilder();
		for (final byte state : new byte[] { 0, 1, 2, 0 }) {
			doodad.updateFog(new byte[] { state }, 1, grid, states);
			shown.append(doodad.instance.hidden() ? '-' : '+');
		}
		return shown.toString();
	}

	@Test
	void aDoodadNotShownInFogIsGoneOutOfSight() {
		assertEquals("+--+", shown(false));
		assertEquals("++++", shown(true));
	}
}
