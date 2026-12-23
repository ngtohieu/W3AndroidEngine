package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;

/** What stands in the grid closes its cells, whatever came and went over them, turned any way and over the map's edge. */
class PathingGridOverlayTest {
	private static final int WIDTH = 60;
	private static final int HEIGHT = 44;
	private static final int[] TURNS = { 0, 90, 180, 270, 45, 200, 360, 450, -90 };
	private static final int[] COLOURS = { 0, 0xFF0000, 0x00FF00, 0x0000FF, 0xFF00FF, 0xFFFFFF, 0xFEFEFE, 0x010101 };

	private static final class Placed {
		private final RemovablePathingMapInstance instance;
		private final float x;
		private final float y;
		private final int turn;
		private final ArgbImage texture;
		private boolean tall;

		private Placed(final PathingGrid grid, final float x, final float y, final int turn, final ArgbImage texture) {
			this.x = x;
			this.y = y;
			this.turn = turn;
			this.texture = texture;
			this.instance = grid.blitRemovablePathingOverlayTexture(x, y, turn, texture);
		}

		/** Pixel by pixel. */
		private void close(final PathingGrid grid, final short[] cells) {
			final int turned = (this.turn + 450) % 360;
			final int w = this.texture.getWidth();
			final int h = this.texture.getHeight();
			final int spanX = (turned % 180) != 0 ? h : w;
			final int spanY = (turned % 180) != 0 ? w : h;
			for (int row = 0; row < h; row++) {
				for (int column = 0; column < w; column++) {
					// the last row of a texture is its south edge
					final int up = h - 1 - row;
					int x = column;
					int y = up;
					if (turned == 90) {
						x = h - 1 - up;
						y = column;
					}
					else if (turned == 180) {
						x = w - 1 - column;
						y = h - 1 - up;
					}
					else if (turned == 270) {
						x = up;
						y = w - 1 - column;
					}
					x += grid.getCellX(this.x) - (spanX / 2);
					y += grid.getCellY(this.y) - (spanY / 2);
					if ((x < 0) || (y < 0) || (x >= WIDTH) || (y >= HEIGHT)) {
						continue;
					}
					final int source = this.texture.getRGB(column, row);
					int flags = (source & 1) != 0 ? PathingFlags.UNBUILDABLE : 0;
					flags |= (source & 0xFF00) != 0 ? PathingFlags.UNFLYABLE : 0;
					if ((source & 0x010000) != 0) {
						flags |= PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE;
						flags |= this.tall ? PathingFlags.BLOCKVISION : 0;
					}
					cells[(y * WIDTH) + x] |= (short) flags;
				}
			}
		}
	}

	@Test
	void theCellsAreThoseOfWhatStands() throws IOException {
		final Random random = new Random(5);
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = WIDTH;
		wpm.getSize()[1] = HEIGHT;
		wpm.setPathing(new short[WIDTH * HEIGHT]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final List<ArgbImage> textures = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			final int w = 1 + random.nextInt(9);
			final int h = (i % 3) == 0 ? w : 1 + random.nextInt(9);
			final int[] pixels = new int[w * h];
			for (int p = 0; p < pixels.length; p++) {
				pixels[p] = COLOURS[random.nextInt(COLOURS.length)];
			}
			textures.add(new ArgbImage(w, h, pixels));
		}
		final List<Placed> placed = new ArrayList<>();
		for (int step = 0; step < 3000; step++) {
			if ((placed.size() > 120) || (!placed.isEmpty() && (random.nextInt(5) < 2))) {
				placed.remove(random.nextInt(placed.size())).instance.remove();
			}
			else {
				final ArgbImage texture = textures.get(random.nextInt(textures.size()));
				// only a square one lies in the box of its cells whatever its turn is
				final int turns = texture.getWidth() == texture.getHeight() ? TURNS.length : 4;
				placed.add(new Placed(grid, (random.nextInt(WIDTH + 12) - 6) * 32f, (random.nextInt(HEIGHT + 12) - 6) * 32f,
						TURNS[random.nextInt(turns)], texture));
				if (random.nextInt(3) == 0) {
					placed.get(placed.size() - 1).tall = true;
					placed.get(placed.size() - 1).instance.setOccluderHeight(200);
				}
			}
			final short[] cells = new short[WIDTH * HEIGHT];
			for (final Placed one : placed) {
				one.close(grid, cells);
			}
			for (int i = 0; i < cells.length; i++) {
				assertEquals(cells[i], grid.getCellPathing(i % WIDTH, i / WIDTH),
						"cell " + (i % WIDTH) + "," + (i / WIDTH) + " in step " + step);
			}
		}
	}
}
