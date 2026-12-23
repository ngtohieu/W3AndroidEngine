package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;

/** Which buildings and trees stand in each block of cells, found again as they come and go. */
class PathingBlockIndexTest {
	private static final int COLUMNS = 60;
	private static final int ROWS = 44;

	private static PathingGrid grid() {
		final War3MapWpm wpm = TestObjects.allocate(War3MapWpm.class);
		TestObjects.set(wpm, "size", new int[] { COLUMNS, ROWS });
		wpm.setPathing(new short[COLUMNS * ROWS]);
		return new PathingGrid(wpm, new float[2]);
	}

	private static ArgbImage texture(final int width, final int height) {
		final int[] pixels = new int[width * height];
		Arrays.fill(pixels, 0xFFFF0000);
		return new ArgbImage(width, height, pixels);
	}

	private static byte[] overlay(final PathingGrid grid) {
		// a read lays down what a removal left waiting
		grid.getCellPathing(0, 0);
		return ((byte[]) TestObjects.get(grid, "dynamicPathingOverlay")).clone();
	}

	@Test
	void theCellsAreThoseOfTheInstancesThatStayed() {
		final Random random = new Random(3);
		final PathingGrid grid = grid();
		final List<RemovablePathingMapInstance> standing = new ArrayList<>();
		for (int round = 0; round < 400; round++) {
			if ((standing.size() < 40) || random.nextBoolean()) {
				// some reach over the edges of the map, a few stand outside
				final RemovablePathingMapInstance instance = grid.createRemovablePathingOverlayTexture(
						(random.nextInt(COLUMNS + 20) - 10) * 32f, (random.nextInt(ROWS + 20) - 10) * 32f,
						random.nextInt(4) * 90, texture(2 + (2 * random.nextInt(6)), 2 + (2 * random.nextInt(6))));
				instance.add();
				standing.add(instance);
			}
			else {
				for (int k = random.nextInt(3); k >= 0; k--) {
					standing.remove(random.nextInt(standing.size())).remove();
				}
			}
			final PathingGrid fresh = grid();
			for (final RemovablePathingMapInstance instance : standing) {
				fresh.createRemovablePathingOverlayTexture(((Float) TestObjects.get(instance, "positionX")),
						((Float) TestObjects.get(instance, "positionY")), instance.getRotationInput(),
						(ArgbImage) TestObjects.get(instance, "pathingTextureTga")).add();
			}
			assertArrayEquals(overlay(fresh), overlay(grid), "round " + round);
		}
		for (final RemovablePathingMapInstance instance : standing) {
			instance.remove();
		}
		assertArrayEquals(new byte[COLUMNS * ROWS], overlay(grid));
		for (final Object[] inBlock : ((Object[][]) TestObjects.get(grid, "blockInstances"))) {
			assertNull(inBlock);
		}
	}

	@Test
	void aBlockHoldsNoMoreThanItsInstancesNeed() {
		final PathingGrid grid = grid();
		for (int column = 4; column < COLUMNS; column += 8) {
			grid.createRemovablePathingOverlayTexture(column * 32f, 4 * 32f, 0, texture(2, 2)).add();
		}
		assertTrue(((Map<?, ?>) TestObjects.get(grid, "instanceBlocks")).isEmpty());
		final Object[][] blocks = (Object[][]) TestObjects.get(grid, "blockInstances");
		assertEquals(8 * 6, blocks.length);
		int held = 0;
		for (final Object[] inBlock : blocks) {
			held += (inBlock == null) ? 0 : inBlock.length;
		}
		assertEquals(7, held);
	}
}
