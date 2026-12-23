package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;

/** Which corners' ground a script's blight in a rectangle turns into the blight ground, and which tiles it blights. */
class BlightRectGroundTest {
	private static final int LDRO = War3ID.fromString("Ldro").getValue();

	private final BlightTestGame map = new BlightTestGame();
	private final CTerrainData terrain = this.map.game.getTerrainData();

	BlightRectGroundTest() throws IOException {
		// The first ground type of the map, which its corners have.
		this.terrain.setTerrainType(0, 0, War3ID.fromString("Lgrs").getValue(), 0);
		this.terrain.setBlightGroundTile(LDRO);
	}

	/** "ground / tiles", each as "count: least x, least y .. greatest x, greatest y" or "0". */
	private String rect(final float minX, final float minY, final float maxX, final float maxY, final boolean blighted) {
		this.map.game.setBlightRect(new Rectangle(minX, minY, maxX - minX, maxY - minY), blighted);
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
		return (corners == 0 ? "0" : corners + ": " + lowX + ", " + lowY + " .. " + highX + ", " + highY) + " / "
				+ this.map.blight();
	}

	@Test
	void sidesThatFallTogetherChangeTheGroundOnTheirLine() {
		assertEquals("1: 0, 0 .. 0, 0 / 0", rect(0, 0, 50, 50, true));
	}

	@Test
	void aRectangleFlatInOneDirection() {
		assertEquals("5: 0, 0 .. 512, 0 / 0", rect(0, 0, 500, 50, true));
	}

	@Test
	void flatAtNegativeCoordinates() {
		// -192 goes away from zero to -256, -191 to -128
		assertEquals("3: -256, -384 .. -256, -128 / 0", rect(-300, -330, -192, -191, true));
	}

	@Test
	void oddCornersBesideHalfATile() {
		assertEquals("1: 128, -128 .. 128, -128 / 0", rect(64, -191, 191, -64, true));
	}

	@Test
	void aRectangleWithTilesChangesTheGroundOfTheirCorners() {
		assertEquals("25: -256, -256 .. 256, 256 / 16: -256, -256 .. 256, 256", rect(-300, -300, 300, 300, true));
	}

	@Test
	void atTheEdgeOfTheMap() {
		assertEquals("3: 2048, 0 .. 2048, 256 / 0", rect(2040, 0, 2048, 256, true));
	}

	@Test
	void aFlatRectangleOutsideTheMapChangesNothing() {
		assertEquals("0 / 0", rect(3000, 0, 3010, 256, true));
		assertEquals("0 / 0", rect(-3000, -3000, -2990, 3000, true));
	}

	@Test
	void partlyOutsideTheMap() {
		assertEquals("6: 1920, 1792 .. 2048, 2048 / 2: 1920, 1792 .. 2048, 2048", rect(1920, 1792, 9000, 9000, true));
	}

	@Test
	void takingBlightAwayLeavesTheGround() {
		assertEquals("0 / 0", rect(0, 0, 50, 50, false));
		rect(0, 0, 128, 128, true);
		assertEquals("4: 0, 0 .. 128, 128 / 0", rect(0, 0, 128, 128, false));
	}
}
