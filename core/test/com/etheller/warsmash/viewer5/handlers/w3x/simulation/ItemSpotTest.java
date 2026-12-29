package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/** The spot an item goes to when its point is taken. */
class ItemSpotTest {
	@Test
	void theRingIsWalkedFromItsSecondCellAndCellsOnAnotherCliffLevelDoNotCount() throws IOException {
		assertEquals(new Vector2(1008, 944), spot(2));
		// The ground south of the point is a level higher: the first cell of the east side wins.
		assertEquals(new Vector2(1040, 976), spot(3));
	}

	private static Vector2 spot(final int southLayer) throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = 64;
		ground.getSize()[1] = 64;
		ground.setPathing(new short[64 * 64]);
		TestObjects.set(game, "pathingGrid", new PathingGrid(ground, new float[] { 0, 0 }));
		TestObjects.set(game, "terrainData", terrain(southLayer));
		return game.findItemSpot(1008, 976, (x, y) -> true);
	}

	private static CTerrainData terrain(final int southLayer) throws IOException {
		final int corners = 17;
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			ParseUtils.writeWar3ID(out, War3ID.fromString("W3E!"));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(1);
			ParseUtils.writeWar3ID(out, War3ID.fromString("Xgrs"));
			out.writeInt(0);
			out.writeInt(corners);
			out.writeInt(corners);
			out.writeFloat(0);
			out.writeFloat(0);
			for (int i = 0; i < (corners * corners); i++) {
				out.writeShort(8192);
				out.writeShort(8192);
				out.write(0);
				out.write(0);
				out.write((i / corners) < 8 ? southLayer : 2);
			}
		}
		return new CTerrainData(
				new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(bytes.toByteArray()))), 'L');
	}
}
