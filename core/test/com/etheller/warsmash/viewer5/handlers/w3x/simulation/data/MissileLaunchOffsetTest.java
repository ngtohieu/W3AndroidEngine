package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;

/** Every missile asks where its shooter's type launches it from. */
class MissileLaunchOffsetTest {
	private static final War3ID TOWER = War3ID.fromString("h0t1");

	@Test
	void theOffsetsAreThoseOfTheDataAndAskingAgainMakesNothing() throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream("[h0t1]\nlaunchX=12.5\nlaunchY=-30\n".getBytes(StandardCharsets.UTF_8)), true);
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "UnitWeapons", true);
		final CUnitData units = new CUnitData(null, data, null, null, null, 1, 1);
		assertEquals(12.5f, units.getProjectileLaunchX(TOWER));
		assertEquals(-30f, units.getProjectileLaunchY(TOWER));
		TestObjects.call(units, "getUnitTypeInstance",
				new Class<?>[] { War3ID.class, ArgbImage.class, GameObject.class }, TOWER, null, data.get("h0t1"));
		assertEquals(12.5f, units.getProjectileLaunchX(TOWER));
		assertEquals(-30f, units.getProjectileLaunchY(TOWER));
		final float[] offset = new float[2];
		assertEquals(0, AllocatedBytes.perRun(() -> {
			offset[0] = units.getProjectileLaunchX(TOWER);
			offset[1] = units.getProjectileLaunchY(TOWER);
		}));
	}
}
