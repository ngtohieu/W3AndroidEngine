package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainCorner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;

/**
 * The height a script's destructable is made with, by which the model is drawn and, for a lift, walked on: the ground
 * rises by 128 from x 0 to x 128, and fliers keep 256 above the type.
 */
class ScriptedLiftHeightTest {
	private static final War3ID TYPE = War3ID.fromString("DTrf");

	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final Element row = new Element("DTrf", new DataTable(null));

	/** The game with the drawing on its own thread. */
	private static final class WithThread extends MapViewerSimWorld {
		private float x;
		private float z;

		private WithThread(final War3MapViewer viewer) {
			super(viewer, null, null, null);
		}

		@Override
		public CDestructable createDestructableZ(final War3ID typeId, final float x, final float y, final float z,
				final float facing, final float scale, final int variation) {
			this.x = x;
			this.z = z;
			return null;
		}
	}

	/** The game and the drawing in one. */
	private static final class WithoutThread extends War3MapRenderController {
		private float x;
		private float z;

		private WithoutThread(final War3MapViewer viewer) {
			super(viewer);
		}

		@Override
		public CDestructable createDestructableZ(final War3ID typeId, final float x, final float y, final float z,
				final float facing, final float scale, final int variation) {
			this.x = x;
			this.z = z;
			return null;
		}
	}

	ScriptedLiftHeightTest() {
		final CTerrainCorner[][] corners = new CTerrainCorner[2][2];
		for (final CTerrainCorner[] column : corners) {
			column[0] = TestObjects.allocate(CTerrainCorner.class);
			column[1] = TestObjects.allocate(CTerrainCorner.class);
		}
		final CTerrainData terrain = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(terrain, "columns", 2);
		TestObjects.set(terrain, "rows", 2);
		TestObjects.set(terrain, "corners", corners);
		TestObjects.set(terrain, "groundCornerHeights", new float[] { 0, 1, 0, 1 });
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "terrainData", terrain);
		this.viewer.simulation = simulation;
		final ObjectData types = (ObjectData) Proxy.newProxyInstance(ObjectData.class.getClassLoader(),
				new Class<?>[] { ObjectData.class }, (proxy, method, arguments) -> this.row);
		final Warcraft3MapRuntimeObjectData all = TestObjects.allocate(Warcraft3MapRuntimeObjectData.class);
		TestObjects.set(all, "destructibles", types);
		this.viewer.allObjectData = all;
		TestObjects.set(this.viewer, "pathingTextures", new CPathingTextures(null));
		this.row.setField("flyH", "256");
	}

	@Test
	void aLiftIsDrawnWhereItIsWalkedOn() {
		this.row.setField("walkable", "1");
		final WithThread withThread = new WithThread(this.viewer);
		withThread.createDestructable(TYPE, 100, 50, 0, 1, 0);
		assertEquals(64, withThread.x);
		assertEquals(100, withThread.z, 0.001f);
		final WithoutThread withoutThread = new WithoutThread(this.viewer);
		withoutThread.createDestructable(TYPE, 100, 50, 0, 1, 0);
		assertEquals(64, withoutThread.x);
		assertEquals(100, withoutThread.z, 0.001f);
	}

	@Test
	void anyOtherIsLeftToTheDrawing() {
		final WithThread withThread = new WithThread(this.viewer);
		withThread.createDestructable(TYPE, 100, 50, 0, 1, 0);
		assertTrue(Float.isNaN(withThread.z));
	}
}
