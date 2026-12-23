package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/** A flat map of 32 by 32 tiles with its middle at 0, 0, on which blight can lie, and the clock of its timers. */
final class BlightTestGame {
	static final float EDGE = 2048f;
	private static final int CELLS = (int) (EDGE / 16f);

	final CSimulation game = TestObjects.allocate(CSimulation.class);
	final List<CUnit> units = new ArrayList<>();

	BlightTestGame() throws IOException {
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = CELLS;
		ground.getSize()[1] = CELLS;
		ground.setPathing(new short[CELLS * CELLS]);
		TestObjects.set(this.game, "destructableChanges", new CDestructableChanges());
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(ground, new float[] { -EDGE, -EDGE }));
		TestObjects.set(this.game, "terrainData", new CTerrainData(terrain(), 'L'));
		TestObjects.set(this.game, "terrainTypeChanges", new CTerrainTypeChanges());
		TestObjects.set(this.game, "worldCollision",
				new CWorldCollision(new Rectangle(-EDGE, -EDGE, 2 * EDGE, 2 * EDGE), 64f));
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "simulationRenderController", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> null));
	}

	private static War3MapW3e terrain() throws IOException {
		final int corners = (CELLS / 4) + 1;
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			ParseUtils.writeWar3ID(out, War3ID.fromString("W3E!"));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(corners);
			out.writeInt(corners);
			out.writeFloat(-EDGE);
			out.writeFloat(-EDGE);
			for (int i = 0; i < (corners * corners); i++) {
				out.writeShort(8192);
				out.writeShort(8192);
				out.write(0);
				out.write(0);
				out.write(2);
			}
		}
		return new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
	}

	void setTick(final int tick) {
		TestObjects.set(this.game, "gameTurnTick", tick);
	}

	/** The tiles with blight, "count: least x, least y .. greatest x, greatest y", or "0". */
	String blight() {
		final PathingGrid grid = this.game.getPathingGrid();
		int tiles = 0;
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		for (int x = (int) -EDGE; x < EDGE; x += 128) {
			for (int y = (int) -EDGE; y < EDGE; y += 128) {
				if (PathingGrid.PathingFlags.isPathingFlag(grid.getPathing(x + 48, y + 80),
						PathingGrid.PathingFlags.BLIGHTED)) {
					tiles++;
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x + 128);
					maxY = Math.max(maxY, y + 128);
				}
			}
		}
		return tiles == 0 ? "0" : tiles + ": " + minX + ", " + minY + " .. " + maxX + ", " + maxY;
	}
}
