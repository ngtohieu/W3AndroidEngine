package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CFogMaskSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** The fog of war changes 64 cells at a time; here it goes through random updates next to one that has a plain cell each. */
class FogOfWarBitsTest {
	private static final int TILES = 70;
	private static final int WIDTH = TILES + 1;
	private static final int CELLS = WIDTH * WIDTH;
	private static final CFogState[] STATES = { CFogState.VISIBLE, CFogState.FOGGED, CFogState.MASKED };

	/** The rules, cell by cell. */
	private static final class PlainFog {
		final byte[] cells = new byte[CELLS];
		final byte[] detection = new byte[CELLS];
		final boolean[] hidden = new boolean[CELLS];
		boolean[] ownVisible;
		byte[] ownDetection;
		boolean privateWrite;

		PlainFog() {
			Arrays.fill(this.cells, (byte) -1);
		}

		void begin() {
			for (int i = 0; i < CELLS; i++) {
				if (this.cells[i] == 0) {
					this.cells[i] = 127;
				}
			}
			Arrays.fill(this.detection, (byte) 0);
			Arrays.fill(this.hidden, false);
		}

		void set(final int cell, final byte state) {
			if (this.privateWrite && (state == 0)) {
				this.hidden[cell] |= this.cells[cell] != 0;
			}
			else {
				this.hidden[cell] = false;
			}
			this.cells[cell] = state;
		}

		void keepOwn() {
			this.ownVisible = new boolean[CELLS];
			for (int i = 0; i < CELLS; i++) {
				this.ownVisible[i] = (this.cells[i] == 0) && !this.hidden[i];
			}
			this.ownDetection = this.detection.clone();
		}

		void addOwnOf(final PlainFog giver) {
			for (int i = 0; i < CELLS; i++) {
				if (giver.ownVisible[i]) {
					this.cells[i] = 0;
					this.detection[i] |= giver.ownDetection[i];
				}
			}
		}
	}

	static final CFogMaskSettings SETTINGS = new CFogMaskSettings() {
		@Override
		public byte getFogStateFromSettings(final byte state) {
			return state;
		}

		@Override
		public boolean isFogEnabled() {
			return true;
		}

		@Override
		public boolean isFogMaskEnabled() {
			return true;
		}
	};

	private static PathingGrid grid() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = TILES * 4;
		wpm.getSize()[1] = TILES * 4;
		wpm.setPathing(new short[TILES * TILES * 16]);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	private static void look(final Random random, final CPlayerFogOfWar fog, final PlainFog plain) {
		final int viewerX = random.nextInt(TILES);
		final int viewerY = random.nextInt(TILES);
		final int rows = 1 + random.nextInt(6);
		final int[] firstCells = new int[rows];
		final long[] masks = new long[rows];
		final int reach = random.nextInt(8);
		final int levels = 1 << random.nextInt(3);
		for (int i = 0; i < rows; i++) {
			final int y = Math.min(viewerY + i, TILES - 1);
			final int x = random.nextInt(TILES);
			firstCells[i] = (y * WIDTH) + x;
			masks[i] = (random.nextLong() | 1L) & (-1L >>> (63 - Math.min(63, TILES - 1 - x)));
		}
		fog.showCells(firstCells, masks, rows);
		fog.detectCells(firstCells, masks, rows, viewerX, viewerY, List.of((reach << 8) | levels));
		for (int i = 0; i < rows; i++) {
			for (int bit = 0; bit < 64; bit++) {
				if (((masks[i] >>> bit) & 1) != 0) {
					final int cell = firstCells[i] + bit;
					plain.set(cell, (byte) 0);
					final int dx = (cell % WIDTH) - viewerX;
					final int dy = (cell / WIDTH) - viewerY;
					if (((dx * dx) + (dy * dy)) < (reach * reach)) {
						plain.detection[cell] |= levels;
					}
				}
			}
		}
	}

	private static void modify(final Random random, final PathingGrid grid, final CPlayerFogOfWar fog,
			final PlainFog plain) {
		final CFogState state = STATES[random.nextInt(STATES.length)];
		plain.privateWrite = random.nextInt(3) == 0;
		fog.setPrivateWrite(plain.privateWrite);
		final int fromX = random.nextInt(TILES);
		final int fromY = random.nextInt(TILES);
		final int toX = fromX + random.nextInt((TILES - fromX) + 1);
		final int toY = fromY + random.nextInt((TILES - fromY) + 1);
		fog.setFogStateRect(grid, new Rectangle((fromX * 128) + 5, (fromY * 128) + 5, (toX - fromX) * 128,
				(toY - fromY) * 128), state);
		for (int y = fromY; y < toY; y++) {
			for (int x = fromX; x < toX; x++) {
				plain.set((y * WIDTH) + x, state.getMask());
			}
		}
		plain.privateWrite = false;
		fog.setPrivateWrite(false);
	}

	private static void assertSame(final PathingGrid grid, final PlainFog plain, final CPlayerFogOfWar fog,
			final String at) {
		for (int y = 0; y < WIDTH; y++) {
			for (int x = 0; x < WIDTH; x++) {
				final int cell = (y * WIDTH) + x;
				assertEquals(plain.cells[cell] == 0, fog.isVisible(SETTINGS, x, y), at + " cell " + x + "," + y);
				for (int level = 1; level < 8; level <<= 1) {
					assertEquals((plain.cells[cell] == 0) && ((plain.detection[cell] & level) != 0),
							fog.isDetecting(SETTINGS, grid, (x * 128) + 1, (y * 128) + 1, (byte) level),
							at + " detection " + x + "," + y);
				}
			}
		}
	}

	@Test
	void everyUpdateEndsAsCellByCell() throws IOException {
		final PathingGrid grid = grid();
		final Random random = new Random(20);
		final CPlayerFogOfWar[] fogs = { new CPlayerFogOfWar(grid), new CPlayerFogOfWar(grid),
				new CPlayerFogOfWar(grid) };
		final PlainFog[] plains = { new PlainFog(), new PlainFog(), new PlainFog() };
		for (int update = 0; update < 120; update++) {
			for (int i = 0; i < 3; i++) {
				fogs[i].beginUpdate();
				plains[i].begin();
				// Some updates show nothing at all.
				final int parts = random.nextInt(4) == 0 ? 0 : random.nextInt(8);
				for (int part = 0; part < parts; part++) {
					if (random.nextInt(3) == 0) {
						modify(random, grid, fogs[i], plains[i]);
					}
					else {
						look(random, fogs[i], plains[i]);
					}
				}
			}
			for (int i = 0; i < 3; i++) {
				fogs[i].keepOwnVision();
				plains[i].keepOwn();
			}
			for (int giver = 0; giver < 3; giver++) {
				for (int receiver = 0; receiver < 3; receiver++) {
					if ((giver != receiver) && ((giver + receiver) != 2)) {
						fogs[receiver].addOwnVisionOf(fogs[giver]);
						plains[receiver].addOwnOf(plains[giver]);
					}
				}
			}
			for (int i = 0; i < 3; i++) {
				assertSame(grid, plains[i], fogs[i], "update " + update + " player " + i);
				if (random.nextInt(4) == 0) {
					// The array is behind by as many updates as nobody asked for it.
					assertArrayEquals(plains[i].cells, fogs[i].getFogOfWarBuffer().array(), "update " + update);
				}
			}
		}
	}

	/** Whoever keeps a copy of the cells makes it again only when the version or the array is another. */
	@Test
	void theVersionTellsWhenTheCellsChanged() throws IOException {
		final PathingGrid grid = grid();
		final Random random = new Random(21);
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(grid);
		final CPlayerFogOfWar shown = new CPlayerFogOfWar(grid);
		final PlainFog plain = new PlainFog();
		look(random, fog, plain);
		final byte[][] arrays = { null, null };
		final byte[][] copies = { null, null };
		final int[] versions = { 0, 0 };
		int kept = 0;
		for (int update = 0; update < 400; update++) {
			fog.beginUpdate();
			fog.showCells(new int[] { 5 }, new long[] { 255 }, 1);
			if (random.nextInt(3) == 0) {
				modify(random, grid, fog, plain);
			}
			if (random.nextInt(60) == 0) {
				fog.revealAll();
			}
			if (random.nextInt(4) == 0) {
				shown.showMostVisibleOf(List.of(fog));
			}
			for (int i = 0; i < 2; i++) {
				final CPlayerFogOfWar asked = i == 0 ? fog : shown;
				final byte[] cells = asked.getFogOfWarBuffer().array();
				if ((cells == arrays[i]) && (versions[i] == asked.getCellsVersion())) {
					assertArrayEquals(copies[i], cells, "update " + update);
					kept += i == 0 ? 1 : 0;
				}
				arrays[i] = cells;
				versions[i] = asked.getCellsVersion();
				copies[i] = cells.clone();
			}
		}
		assertTrue(kept > 100, "updates that changed nothing: " + kept);
	}

	/** What a save writes are the arrays, so they have to be up to date by then. */
	@Test
	void theArraysOfASaveHaveTheChangesOfTheLastUpdate() throws IOException {
		final PathingGrid grid = grid();
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(grid);
		fog.setDetecting(3, 4, CFogState.VISIBLE, (byte) 2);
		fog.beginUpdate();
		fog.setDetecting(5, 6, CFogState.VISIBLE, (byte) 1);
		fog.beforeSave();
		final byte[] cells = (byte[]) TestObjects.get(fog, "fogOfWar");
		final byte[] detection = (byte[]) TestObjects.get(fog, "detection");
		assertEquals(127, cells[(4 * WIDTH) + 3]);
		assertEquals(0, cells[(6 * WIDTH) + 5]);
		assertEquals(0, detection[(4 * WIDTH) + 3]);
		assertEquals(1, detection[(6 * WIDTH) + 5]);
	}
}
