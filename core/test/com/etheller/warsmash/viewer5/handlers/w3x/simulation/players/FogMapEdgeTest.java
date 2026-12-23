package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CTimedCircleFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** What reaches past the map's edge does not come in again at the other side. */
class FogMapEdgeTest {
	private static final int TILES = 32;
	private static final int WIDTH = TILES + 1;

	private PathingGrid grid;
	private CPlayerFogOfWar fog;

	@BeforeEach
	void setUp() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = TILES * 4;
		wpm.getSize()[1] = TILES * 4;
		wpm.setPathing(new short[TILES * TILES * 16]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.fog = new CPlayerFogOfWar(this.grid);
	}

	/** The first and last visible column and row and how many cells are visible. */
	private String shown() {
		final byte[] cells = this.fog.getFogOfWarBuffer().array();
		int minX = WIDTH, minY = WIDTH, maxX = -1, maxY = -1, count = 0;
		for (int i = 0; i < cells.length; i++) {
			if (cells[i] == 0) {
				minX = Math.min(minX, i % WIDTH);
				maxX = Math.max(maxX, i % WIDTH);
				minY = Math.min(minY, i / WIDTH);
				maxY = Math.max(maxY, i / WIDTH);
				count++;
			}
		}
		return minX + ".." + maxX + ", " + minY + ".." + maxY + ": " + count;
	}

	private String rect(final float minX, final float minY, final float maxX, final float maxY) {
		this.fog.beginUpdate();
		this.fog.setFogStateRect(this.grid, new Rectangle(minX, minY, maxX - minX, maxY - minY), CFogState.VISIBLE);
		return shown();
	}

	@Test
	void aRectOverAnEdgeEndsThere() {
		assertEquals("30..32, 10..11: 6", rect(30 * 128, 10 * 128, 40 * 128, 12 * 128));
		assertEquals("0..2, 10..11: 6", rect(-10 * 128, 10 * 128, 3 * 128, 12 * 128));
		assertEquals("10..11, 30..32: 6", rect(10 * 128, 30 * 128, 12 * 128, 40 * 128));
		assertEquals("10..11, 0..2: 6", rect(10 * 128, -10 * 128, 12 * 128, 3 * 128));
		assertEquals("0..32, 0..32: 1089", rect(-1000, -1000, 6000, 6000));
	}

	@Test
	void aRectBesideTheMapShowsNothing() {
		final String nothing = "33..-1, 33..-1: 0";
		assertEquals(nothing, rect(40 * 128, 10 * 128, 50 * 128, 12 * 128));
		assertEquals(nothing, rect(-20 * 128, 10 * 128, -10 * 128, 12 * 128));
		assertEquals(nothing, rect(10 * 128, 40 * 128, 12 * 128, 50 * 128));
		assertEquals(nothing, rect(10 * 128, -20 * 128, 12 * 128, -10 * 128));
		assertEquals(nothing, rect(-1e20f, -1e20f, -1e19f, -1e19f));
	}

	@Test
	void aRectOfAnySizeIsCutToTheMap() {
		assertTimeoutPreemptively(Duration.ofMillis(500),
				() -> assertEquals("0..32, 0..32: 1089", rect(-1e12f, -1e12f, 1e12f, 1e12f)));
	}

	@Test
	void aRevealedAreaOverAnEdgeEndsThere() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		for (final byte detection : new byte[] { 0, 1 }) {
			this.fog.beginUpdate();
			final CTimedCircleFogModifier flare = new CTimedCircleFogModifier(CFogState.VISIBLE, 3 * 128, 31 * 128 + 64,
					16 * 128 + 64, 10, detection);
			flare.onAdd(game, null);
			flare.update(game, null, this.grid, this.fog);
			// 29 cells of the whole circle, without the two columns east of the map.
			assertEquals("28..32, 13..19: 23", shown());
			assertEquals(detection != 0, this.fog.isDetecting(FogOfWarBitsTest.SETTINGS, 32, 16, (byte) 1));
			assertEquals(false, this.fog.isDetecting(FogOfWarBitsTest.SETTINGS, 0, 17, (byte) 1));
		}
	}
}
