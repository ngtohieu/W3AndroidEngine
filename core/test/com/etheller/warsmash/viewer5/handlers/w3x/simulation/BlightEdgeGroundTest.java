package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;

/** The ground that a script's blight at a point and in a circle leaves, up to the last corner lines of the map. */
class BlightEdgeGroundTest {
	private static final int LDRO = War3ID.fromString("Ldro").getValue();

	private final BlightTestGame map = new BlightTestGame();
	private final CTerrainData terrain = this.map.game.getTerrainData();

	BlightEdgeGroundTest() throws IOException {
		// The first ground type of the map, which its corners have.
		this.terrain.setTerrainType(0, 0, War3ID.fromString("Lgrs").getValue(), 0);
		this.terrain.setBlightGroundTile(LDRO);
	}

	/** The corners with blight ground, as "count: least x, least y .. greatest x, greatest y" or "0". */
	private String ground() {
		int corners = 0;
		int lowX = Integer.MAX_VALUE;
		int lowY = Integer.MAX_VALUE;
		int highX = Integer.MIN_VALUE;
		int highY = Integer.MIN_VALUE;
		for (int x = -2048; x <= 2048; x += 128) {
			for (int y = -2048; y <= 2048; y += 128) {
				if (this.terrain.getTerrainType(x, y) == LDRO) {
					corners++;
					lowX = Math.min(lowX, x);
					lowY = Math.min(lowY, y);
					highX = Math.max(highX, x);
					highY = Math.max(highY, y);
				}
			}
		}
		return corners == 0 ? "0" : corners + ": " + lowX + ", " + lowY + " .. " + highX + ", " + highY;
	}

	@Test
	void aPointInsideTheMap() {
		CBlight.setPoint(this.map.game, 100, 100, true);
		assertEquals("9: 0, 0 .. 256, 256", ground());
	}

	@Test
	void aPointAtTheLastCornerOfTheMap() {
		CBlight.setPoint(this.map.game, 2048, 2048, true);
		assertEquals("4: 1920, 1920 .. 2048, 2048", ground());
	}

	@Test
	void aPointBesideTheLastCornerLine() {
		CBlight.setPoint(this.map.game, 1920, 0, true);
		assertEquals("9: 1792, -128 .. 2048, 128", ground());
	}

	@Test
	void aPointAtTheFirstCornerOfTheMap() {
		CBlight.setPoint(this.map.game, -2048, -2048, true);
		// the point's own rounding takes it to the corner at -1920
		assertEquals("9: -2048, -2048 .. -1792, -1792", ground());
	}

	@Test
	void aPointThatIsBlightedAlreadyTakesTheGroundAgain() {
		CBlight.setPoint(this.map.game, 0, 0, true);
		this.terrain.setTerrainType(16, 16, War3ID.fromString("Lgrs").getValue(), 0);
		CBlight.setPoint(this.map.game, 0, 0, true);
		assertEquals("9: -128, -128 .. 128, 128", ground());
	}

	@Test
	void aCircleAtTheLastCornerLine() {
		CBlight.set(this.map.game, 2048, 0, 128, false, true);
		assertEquals("6: 1920, -128 .. 2048, 128", ground());
	}

	@Test
	void takingBlightAwayLeavesTheGround() {
		CBlight.setPoint(this.map.game, 2048, 2048, false);
		assertEquals("0", ground());
	}
}
