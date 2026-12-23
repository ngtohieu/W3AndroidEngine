package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;

/** The missile fields of a unit type: a value for each attack, and heights of their own for a unit that swims. */
class UnitMissileFieldsTest {
	private static final War3ID ID = War3ID.fromString("hgyr");
	private static final String FIRST = "Missileart=one.mdl\nMissilearc=0.1\nMissilespeed=900\nMissileHoming=1\n";

	private static WarcraftData data(final String missile) throws IOException {
		final WarcraftData data = new WarcraftData(null);
		data.add(table("[hgyr]\n" + missile), "Profile", false);
		data.add(table("[hgyr]\nweapsOn=3\nweapTp1=missile\nweapTp2=missile\nlaunchZ=60\nlaunchSwimZ=10\nimpactZ=70\n"
				+ "impactSwimZ=20\n"), "UnitWeapons", true);
		return data;
	}

	private static DataTable table(final String txt) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static CUnitType type(final WarcraftData data) {
		return (CUnitType) TestObjects.call(new CUnitData(null, data, null, null, null, 1, 1), "parseUnitType",
				new Class<?>[] { War3ID.class, ArgbImage.class, GameObject.class }, ID, null,
				data.get("hgyr"));
	}

	private static String missile(final CUnitType type, final int attack) {
		final CUnitAttackMissile missile = (CUnitAttackMissile) type.getAttacks().get(attack);
		return missile.getProjectileArt() + " " + missile.getProjectileArc() + " " + missile.getProjectileSpeed() + " "
				+ missile.isProjectileHomingEnabled();
	}

	private static String second(final String missile) throws IOException {
		final CUnitType type = type(data(missile));
		assertTrue(missile(type, 0).startsWith("one.mdl 0.1 900 true"), missile(type, 0));
		return missile(type, 1);
	}

	@Test
	void eachAttackHasItsOwnMissile() throws IOException {
		assertEquals("two.mdl 0.3 1500 false", second(
				"Missileart=one.mdl,two.mdl\nMissilearc=0.1,0.3\nMissilespeed=900,1500\nMissileHoming=1,0\n"));
	}

	@Test
	void aSecondAttackWithoutAMissileOfItsOwnUsesTheFirstOnes() throws IOException {
		assertEquals("one.mdl 0.1 900 true", second(FIRST));
		for (final String none : new String[] { "", " ", "_", "-" }) {
			assertEquals("one.mdl 0.1 900 true", second("Missileart=one.mdl," + none + "\nMissilearc=0.1," + none
					+ "\nMissilespeed=900," + none + "\nMissileHoming=1," + none + "\n"), "'" + none + "'");
		}
		assertEquals("one.mdl 0.1 900 true", second(FIRST.replace("900", "900,0")));
		assertEquals("two.mdl 0.1 900 true", second(FIRST.replace("one.mdl", "one.mdl,two.mdl")));
	}

	@Test
	void aSwimmingUnitShootsAndIsHitAtItsSwimmingHeights() throws IOException {
		final WarcraftData data = data(FIRST);
		final CUnitData units = new CUnitData(null, data, null, null, null, 1, 1);
		for (final MovementType movement : new MovementType[] { MovementType.AMPHIBIOUS, MovementType.FOOT,
				MovementType.FLOAT }) {
			for (final boolean deep : new boolean[] { true, false }) {
				final CUnitType type = type(data);
				TestObjects.set(type, "movementType", movement);
				final CUnit unit = TestObjects.allocate(CUnit.class);
				TestObjects.set(unit, "typeId", ID);
				TestObjects.set(unit, "unitType", type);
				final CSimulation game = TestObjects.allocate(CSimulation.class);
				TestObjects.set(game, "pathingGrid", grid(deep));
				final boolean swims = deep && (movement == MovementType.AMPHIBIOUS);
				assertEquals(swims ? 10f : 60f, units.getProjectileLaunchZ(game, unit), movement + " " + deep);
				assertEquals(swims ? 20f : 70f, units.getProjectileImpactZ(game, unit), movement + " " + deep);
			}
		}
	}

	private static PathingGrid grid(final boolean deep) {
		return new PathingGrid(new War3MapWpm(1, 1,
				new short[] { deep ? PathingGrid.PathingFlags.UNWALKABLE : PathingGrid.PathingFlags.UNSWIMABLE }),
				new float[] { 0, 0 });
	}
}
