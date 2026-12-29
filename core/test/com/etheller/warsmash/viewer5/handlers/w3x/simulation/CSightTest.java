package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectileMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CProjectileVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CSightHeights;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitAttackVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitDeathVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/** What a unit sees over cliffs and sight blockers. */
class CSightTest {
	private static final int TILES = 32;
	/** The viewer stands in the middle of this cell. */
	private static final int AT = 16;
	private static final float TREE_HEIGHT = 230;

	private final int[][] layers = new int[TILES + 1][TILES + 1];
	private final int[][] ground = new int[TILES + 1][TILES + 1];
	private final boolean[][] water = new boolean[TILES + 1][TILES + 1];
	private final boolean[][] ramps = new boolean[TILES + 1][TILES + 1];
	private PathingGrid grid;

	@BeforeEach
	void flat() throws IOException {
		for (final int[] row : this.layers) {
			Arrays.fill(row, 2);
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = TILES * 4;
		wpm.getSize()[1] = TILES * 4;
		wpm.setPathing(new short[TILES * TILES * 16]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
	}

	CTerrainData terrain() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			ParseUtils.writeWar3ID(out, War3ID.fromString("W3E!"));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(TILES + 1);
			out.writeInt(TILES + 1);
			out.writeFloat(0);
			out.writeFloat(0);
			for (int y = 0; y <= TILES; y++) {
				for (int x = 0; x <= TILES; x++) {
					out.writeShort(8192 + (this.ground[y][x] * 4));
					out.writeShort(8192);
					out.write((this.water[y][x] ? 0b01000000 : 0) | (this.ramps[y][x] ? 0b00010000 : 0));
					out.write(0);
					out.write(this.layers[y][x]);
				}
			}
		}
		return new CTerrainData(new War3MapW3e(new LittleEndianDataInputStream(
				new ByteArrayInputStream(bytes.toByteArray()))), 'L');
	}

	/** Corners fromX..toX, fromY..toY. */
	private void raise(final int fromX, final int toX, final int fromY, final int toY, final int level) {
		for (int y = fromY; y <= toY; y++) {
			Arrays.fill(this.layers[y], fromX, toX + 1, level);
		}
	}

	private static float middle(final int cell) {
		return (cell * 128) + 64;
	}

	private RemovablePathingMapInstance tree(final float x, final float y) {
		final int[] pixels = new int[4];
		Arrays.fill(pixels, 0xFFFF0000);
		final RemovablePathingMapInstance tree = this.grid.createRemovablePathingOverlayTexture(x, y, 0,
				new ArgbImage(2, 2, pixels));
		occlude(tree);
		tree.add();
		return tree;
	}

	private static void occlude(final RemovablePathingMapInstance tree) {
		tree.setOccluderHeight(TREE_HEIGHT);
	}

	private void look(final CPlayerFogOfWar fog, final float x, final float y, final int sightCells,
			final boolean flying, final boolean floating) throws IOException {
		final CTerrainData terrain = terrain();
		CUnitVisibility.scanSight(new CSightHeights(this.grid, terrain), this.grid, fog, x, y, sightCells, flying,
				flying ? 0 : terrain.getViewerLevel(x, y, floating), Collections.emptyList(), new CUnitVisionStamp(), null);
	}

	private boolean[][] seenFrom(final int x, final int y, final int sightCells, final boolean flying)
			throws IOException {
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
		look(fog, middle(x), middle(y), sightCells, flying, false);
		return seen(fog);
	}

	private boolean[][] seen(final CPlayerFogOfWar fog) {
		final byte[] states = fog.getFogOfWarBuffer().array();
		final int width = TILES + 1;
		final boolean[][] seen = new boolean[width][width];
		for (int y = 0; y < width; y++) {
			for (int x = 0; x < width; x++) {
				seen[y][x] = states[(y * width) + x] == 0;
			}
		}
		return seen;
	}

	private static boolean[][] circle(final int sightCells) {
		final boolean[][] seen = new boolean[TILES + 1][TILES + 1];
		for (int y = 0; y < TILES; y++) {
			for (int x = 0; x < TILES; x++) {
				seen[y][x] = CPlayerFogOfWar.isInSight(x - AT, y - AT, sightCells);
			}
		}
		return seen;
	}

	private static void assertSeen(final boolean[][] expected, final boolean[][] seen) {
		for (int y = 0; y < expected.length; y++) {
			assertArrayEquals(expected[y], seen[y], "row " + y);
		}
	}

	@Test
	void theFirstRowOfAHigherCliffIsSeenAndNothingBehindIt() throws IOException {
		raise(AT + 4, TILES, 0, TILES, 3);
		final boolean[][] seen = seenFrom(AT, AT, 9, false);
		// The cell between the corners of the two levels is as high as the higher one.
		for (int y = AT - 3; y <= (AT + 3); y++) {
			assertTrue(seen[y][AT + 3], "first higher cell, row " + y);
			assertFalse(seen[y][AT + 4], "behind it, row " + y);
			assertFalse(seen[y][AT + 5], "farther behind it, row " + y);
		}
		assertTrue(seen[AT][AT - 9]);
	}

	@Test
	void lookingDownOrLevelSeesTheWholeCircle() throws IOException {
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
		raise(AT - 1, AT + 2, AT - 1, AT + 2, 3);
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
	}

	@Test
	void oneHigherCornerMakesTheCellBlock() throws IOException {
		// The upper right corner of the cell four to the right, and so of the three others around it.
		this.layers[AT + 1][AT + 5] = 3;
		final boolean[][] seen = seenFrom(AT, AT, 9, false);
		assertTrue(seen[AT][AT + 4]);
		assertFalse(seen[AT][AT + 5]);
		assertFalse(seen[AT][AT + 9]);
	}

	@Test
	void slopesWaterAndRampsHaveNoPart() throws IOException {
		for (int y = 0; y <= TILES; y++) {
			for (int x = AT + 3; x <= TILES; x++) {
				this.ground[y][x] = 40;
			}
		}
		Arrays.fill(this.ramps[AT - 2], true);
		Arrays.fill(this.water[AT + 2], true);
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));

		// Water on the far side of a cliff is as hidden as ground is.
		raise(AT + 4, AT + 4, 0, TILES, 3);
		for (int y = 0; y <= TILES; y++) {
			Arrays.fill(this.water[y], AT + 5, TILES + 1, true);
		}
		assertFalse(seenFrom(AT, AT, 9, false)[AT][AT + 6]);
	}

	@Test
	void aFlyerSeesOverEverything() throws IOException {
		raise(AT + 3, TILES, 0, TILES, 5);
		tree(middle(AT - 3), middle(AT));
		assertSeen(circle(9), seenFrom(AT, AT, 9, true));
	}

	@Test
	void theSmallestCirclesHaveNoHeightTest() throws IOException {
		raise(AT + 1, TILES, 0, TILES, 5);
		final boolean[][] one = new boolean[TILES + 1][TILES + 1];
		for (int y = AT - 1; y <= (AT + 1); y++) {
			Arrays.fill(one[y], AT - 1, AT + 2, true);
		}
		assertSeen(one, seenFrom(AT, AT, 1, false));
		one[AT][AT - 2] = true;
		one[AT][AT + 2] = true;
		one[AT - 2][AT] = true;
		one[AT + 2][AT] = true;
		assertSeen(one, seenFrom(AT, AT, 2, false));
	}

	@Test
	void aTreeRaisesTheCellsItStandsOnUntilItIsGone() throws IOException {
		final RemovablePathingMapInstance tree = tree(middle(AT + 4), middle(AT));
		boolean[][] seen = seenFrom(AT, AT, 9, false);
		assertTrue(seen[AT][AT + 4]);
		assertFalse(seen[AT][AT + 5]);
		tree.remove();
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));

		// One that is fat to sight is in both cells when it stands on their border.
		tree((AT + 4) * 128, (AT + 1) * 128).setOccludesAtCentre(false);
		seen = seenFrom(AT, AT, 9, false);
		assertFalse(seen[AT][AT + 4]);
		assertFalse(seen[AT + 1][AT + 4]);
	}

	@Test
	void aTreeOnTheBorderOfTwoCellsStandsInTheWayInTheOneOfItsMiddle() throws IOException {
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "occlusionHeight", TREE_HEIGHT);
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFF0000);
		final RemovablePathingMapInstance pathing = this.grid.createRemovablePathingOverlayTexture((AT + 4) * 128,
				middle(AT), 0, new ArgbImage(4, 4, pixels));
		final CDestructable tree = new CDestructable(1, (AT + 4) * 128, middle(AT), 50, type, pathing, null);
		pathing.add();
		boolean[][] seen = seenFrom(AT, AT, 9, false);
		assertTrue(seen[AT][AT + 4], "the cell of its middle, not the one before it");
		assertFalse(seen[AT][AT + 5]);
		final CSightHeights heights = new CSightHeights(this.grid, terrain());
		tree.setOccluderHeight(0);
		heights.update();
		tree.setOccluderHeight(TREE_HEIGHT);
		heights.update();
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
		CUnitVisibility.scanSight(heights, this.grid, fog, middle(AT), middle(AT), 9, false, 2, Collections.emptyList(),
				new CUnitVisionStamp(), null);
		assertSeen(seen, seen(fog));

		type.setFatLineOfSight(true);
		tree.setOccluderHeight(TREE_HEIGHT);
		seen = seenFrom(AT, AT, 9, false);
		assertTrue(seen[AT][AT + 3]);
		assertFalse(seen[AT][AT + 4]);
	}

	@Test
	void aScriptChangesHowHighADestructableStands() throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "destructableChanges", new CDestructableChanges());
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "occlusionHeight", TREE_HEIGHT);
		final int[] pixels = new int[4];
		Arrays.fill(pixels, 0xFFFF0000);
		final RemovablePathingMapInstance pathing = this.grid.createRemovablePathingOverlayTexture(middle(AT + 4),
				middle(AT), 0, new ArgbImage(2, 2, pixels));
		final CDestructable tree = new CDestructable(1, middle(AT + 4), middle(AT), 50, type, pathing, null);
		pathing.add();
		assertFalse(seenFrom(AT, AT, 9, false)[AT][AT + 5]);
		tree.setOccluderHeight(0);
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
		tree.setOccluderHeight(500);
		assertFalse(seenFrom(AT, AT, 9, false)[AT][AT + 5]);

		tree.setLife(game, 0);
		tree.setOccluderHeight(0);
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
		// Grown again, it has the height the script gave it.
		tree.setLife(game, 50);
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
		tree.setOccluderHeight(500);
		assertFalse(seenFrom(AT, AT, 9, false)[AT][AT + 5]);
	}

	@Test
	void aTreeIsLowerThanAViewerHighEnough() throws IOException {
		tree(middle(AT + 4), middle(AT));
		raise(AT, AT + 1, AT, AT + 1, 3);
		assertFalse(seenFrom(AT, AT, 9, false)[AT][AT + 5], "one level up");
		raise(AT, AT + 1, AT, AT + 1, 4);
		assertTrue(seenFrom(AT, AT, 9, false)[AT][AT + 5], "two levels up");
	}

	@Test
	void aStructureWithAnOccluderHeightRaisesItsCells() throws IOException {
		final CTerrainData terrain = terrain();
		final CSightHeights heights = new CSightHeights(this.grid, terrain);
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFF0000);
		final ArgbImage pathing = new ArgbImage(4, 4, pixels);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "pathingGrid", this.grid);
		standAlone(game);
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		final CUnit structure = TestObjects.allocate(CUnit.class);
		TestObjects.set(structure, "unitType", type);
		TestObjects.set(structure, "placement", new CUnitPlacementState());
		structure.setX(middle(AT + 4));
		structure.setY(middle(AT));

		final int before = heights.update();
		structure.regeneratePathingInstance(game, pathing);
		assertEquals(before, heights.update(), "one without does not count");
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
		structure.killPathingInstance();
		type.setOccluderHeight(128);
		structure.regeneratePathingInstance(game, pathing);
		assertTrue(heights.update() != before);
		assertFalse(seenFrom(AT, AT, 9, false)[AT][AT + 5]);
	}

	/** What making a structure asks of the game besides its pathing. */
	private static void standAlone(final CSimulation game) {
		TestObjects.set(game, "worldCollision", new CWorldCollision(new Rectangle(-100000, -100000, 200000, 200000), 1000f));
		TestObjects.set(game, "removedUnits", new ArrayList<CUnit>());
		TestObjects.set(game, "units", new ArrayList<CUnit>());
		TestObjects.set(game, "newUnits", new ArrayList<CUnit>());
	}

	/** A structure three cells of the fog of war wide and high, in the middle of the map. */
	private CUnit wideStructure(final CSimulation game, final float occluderHeight) throws IOException {
		TestObjects.set(game, "pathingGrid", this.grid);
		standAlone(game);
		TestObjects.set(game, "terrainData", terrain());
		TestObjects.set(game, "daytime", true);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "foggedAttackRevealRadius", 1000f);
		TestObjects.set(constants, "dyingRevealRadius", 1000f);
		TestObjects.set(game, "gameplayConstants", constants);
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "sightRadiusDay", 900);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		type.setOccluderHeight(occluderHeight);
		final CUnit structure = TestObjects.allocate(CUnit.class);
		TestObjects.set(structure, "unitType", type);
		TestObjects.set(structure, "placement", new CUnitPlacementState());
		TestObjects.set(structure, "visibility", new CUnitVisibilityState());
		TestObjects.set(structure, "movement", new CUnitMovementState());
		TestObjects.set(structure, "life", 100f);
		structure.setX(middle(AT));
		structure.setY(middle(AT));
		final int[] pixels = new int[144];
		Arrays.fill(pixels, 0xFFFF0000);
		structure.regeneratePathingInstance(game, new ArgbImage(12, 12, pixels));
		return structure;
	}

	private boolean[][] shownBy(final CSimulation game, final CFogModifier modifier) {
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "mapControl", CMapControl.USER);
		modifier.update(game, player, this.grid, fog);
		return seen(fog);
	}

	private boolean[][] shownByDeath(final CSimulation game, final CUnit unit) {
		TestObjects.set(unit.getUnitType(), "sightRadiusDay", 1400);
		final CUnitDeathVisionFogModifier death = new CUnitDeathVisionFogModifier(unit);
		TestObjects.set(death, "endTurnTick", Integer.MAX_VALUE);
		return shownBy(game, death);
	}

	@Test
	void aStructureIsNotInTheWayOfItsOwnSight() throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final CUnit structure = wideStructure(game, 300);
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
		structure.updateFogOfWar(game, fog);
		assertSeen(circle(7), seen(fog));
		assertSeen(circle(7), shownBy(game, new CUnitVisionFogModifier(structure, false)));

		// Another one on the same cells is, and its own height is in the way of others.
		tree(middle(AT + 1), middle(AT));
		final CPlayerFogOfWar behindTree = new CPlayerFogOfWar(this.grid);
		structure.updateFogOfWar(game, behindTree);
		assertTrue(seen(behindTree)[AT][AT + 1]);
		assertFalse(seen(behindTree)[AT][AT + 2]);
		assertTrue(seen(behindTree)[AT][AT - 7]);
		final CPlayerFogOfWar other = new CPlayerFogOfWar(this.grid);
		look(other, middle(AT - 5), middle(AT), 9, false, false);
		assertTrue(seen(other)[AT][AT - 1]);
		assertFalse(seen(other)[AT][AT]);
	}

	@Test
	void whatAStructureRevealsIsNotHiddenByItself() throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final CUnit structure = wideStructure(game, 300);
		assertSeen(circle(7), shownBy(game, new CUnitAttackVisionFogModifier(structure, 0)));
		assertSeen(circle(7), shownByDeath(game, structure));
	}

	/** The radius of a reveal, 7.8 cells here, is cut to whole ones. */
	@Test
	void revealsGoByTheRuleOfAUnitsSight() throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		raise(AT + 4, TILES, 0, TILES, 3);
		final CUnit structure = wideStructure(game, 0);
		final boolean[][] expected = seenFrom(AT, AT, 7, false);
		assertTrue(expected[AT][AT + 3]);
		assertFalse(expected[AT][AT + 4]);
		assertSeen(expected, shownBy(game, new CUnitAttackVisionFogModifier(structure, 0)));
		assertSeen(expected, shownByDeath(game, structure));

		final CProjectile projectile = TestObjects.allocate(CAttackProjectileMissile.class);
		TestObjects.set(projectile, "x", middle(AT));
		TestObjects.set(projectile, "y", middle(AT));
		assertSeen(circle(7), shownBy(game, new CProjectileVisionFogModifier(projectile, 1000)));
	}

	/** A load reads the pathing grid in place, with the save's own count of changes. */
	@Test
	void aLoadedGameWorksTheHeightsOutAgain() throws IOException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "pathingGrid", this.grid);
		standAlone(game);
		TestObjects.set(game, "terrainData", terrain());
		final CSightHeights before = game.getSightHeights();
		assertTrue(before == game.getSightHeights());
		game.renewSightHeights();
		assertTrue(before != game.getSightHeights());
	}

	@Test
	void theViewersOwnCellNeverBlocks() throws IOException {
		tree(middle(AT), middle(AT));
		assertSeen(circle(9), seenFrom(AT, AT, 9, false));
	}

	@Test
	void whatAnotherUnitSeesDoesNotCarryOn() throws IOException {
		raise(AT + 4, AT + 4, 0, TILES, 3);
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
		look(fog, middle(AT + 4), middle(AT), 1, true, false);
		look(fog, middle(AT), middle(AT), 9, false, false);
		final boolean[][] seen = seen(fog);
		assertTrue(seen[AT][AT + 5]);
		assertFalse(seen[AT][AT + 6]);
	}

	@Test
	void theCircleEndsAtTheMapsEdge() throws IOException {
		final boolean[][] seen = seenFrom(TILES - 1, AT, 9, false);
		assertTrue(seen[AT][TILES - 1]);
		for (int y = 0; y <= TILES; y++) {
			assertFalse(seen[y][TILES], "row " + y);
			assertFalse(seen[y][0], "row " + y);
		}
	}

	@Test
	void aFloatingUnitLooksFromTheWatersSurface() throws IOException {
		raise(0, TILES, 0, TILES, 1);
		for (final boolean[] row : this.water) {
			Arrays.fill(row, true);
		}
		final CTerrainData terrain = terrain();
		assertEquals(1, terrain.getViewerLevel(middle(AT), middle(AT), false));
		assertEquals(2, terrain.getViewerLevel(middle(AT), middle(AT), true));
	}

	@Test
	void theViewersLevelIsThatOfTheNearestCorner() throws IOException {
		this.layers[AT][AT + 1] = 3;
		final CTerrainData terrain = terrain();
		assertEquals(2, terrain.getViewerLevel((AT * 128) + 63, (AT * 128) + 10, false));
		assertEquals(3, terrain.getViewerLevel((AT * 128) + 64, (AT * 128) + 10, false));
	}

	/** The rule cell by cell, straight from the terrain and the trees. */
	private static final class Plain {
		int[][] heights;
		int viewerX;
		int viewerY;
		int level;
		int radius;
		boolean flying;
		/** Each cell asks two others: without the answers kept a far one would ask the near ones millions of times. */
		private final Map<Integer, Boolean> known = new HashMap<>();

		boolean hidden(final int dx, final int dy) {
			final Integer cell = (dx * 1000) + dy;
			Boolean hidden = this.known.get(cell);
			if (hidden == null) {
				hidden = isHidden(dx, dy);
				this.known.put(cell, hidden);
			}
			return hidden;
		}

		private boolean isHidden(final int dx, final int dy) {
			final int x = this.viewerX + dx;
			final int y = this.viewerY + dy;
			if ((x < 0) || (y < 0) || (x >= TILES) || (y >= TILES)) {
				return true;
			}
			final int far = Math.max(Math.abs(dx), Math.abs(dy));
			if (this.flying || (far <= 1)) {
				return false;
			}
			final int sx = Integer.signum(dx);
			final int sy = Integer.signum(dy);
			if ((dx != 0) && (dy != 0) && blocks(dx - sx, dy - sy)) {
				return true;
			}
			if (Math.abs(dx) == Math.abs(dy)) {
				return false;
			}
			return Math.abs(dx) > Math.abs(dy) ? blocks(dx - sx, dy) : blocks(dx, dy - sy);
		}

		private boolean blocks(final int dx, final int dy) {
			return ((dx != 0) || (dy != 0)) && (hidden(dx, dy)
					|| (this.heights[this.viewerY + dy][this.viewerX + dx] > this.level));
		}
	}

	/** What is kept of a viewer's sight, and of the heights, never goes stale. */
	@Test
	void keptSightIsTheSameAsTheRuleCellByCell() throws IOException {
		final Random random = new Random(3);
		for (int y = 0; y <= TILES; y++) {
			for (int x = 0; x <= TILES; x++) {
				this.layers[y][x] = random.nextInt(14) == 0 ? 3 + random.nextInt(3) : 2;
			}
		}
		final CTerrainData terrain = terrain();
		final CSightHeights heights = new CSightHeights(this.grid, terrain);
		final int viewers = 12;
		final float[] xs = new float[viewers];
		final float[] ys = new float[viewers];
		final int[] radii = new int[viewers];
		final CUnitVisionStamp[] stamps = new CUnitVisionStamp[viewers];
		for (int i = 0; i < viewers; i++) {
			xs[i] = random.nextInt(TILES * 128);
			ys[i] = random.nextInt(TILES * 128);
			radii[i] = 3 + random.nextInt(i == 0 ? 40 : 12);
			stamps[i] = new CUnitVisionStamp();
		}
		final List<RemovablePathingMapInstance> trees = new ArrayList<>();
		final List<int[]> treeCells = new ArrayList<>();
		for (int step = 0; step < 300; step++) {
			if (random.nextInt(3) == 0) {
				if ((trees.size() > 8) && random.nextBoolean()) {
					final int gone = random.nextInt(trees.size());
					trees.remove(gone).remove();
					treeCells.remove(gone);
				}
				else {
					// Two pathing cells each way around a corner of the pathing cells.
					final int cornerX = 1 + random.nextInt((TILES * 4) - 1);
					final int cornerY = 1 + random.nextInt((TILES * 4) - 1);
					trees.add(tree(cornerX * 32, cornerY * 32));
					treeCells.add(new int[] { cornerX, cornerY });
				}
			}
			final int[][] plain = new int[TILES][TILES];
			for (int y = 0; y < TILES; y++) {
				for (int x = 0; x < TILES; x++) {
					plain[y][x] = Math.max(Math.max(this.layers[y][x], this.layers[y][x + 1]),
							Math.max(this.layers[y + 1][x], this.layers[y + 1][x + 1]));
				}
			}
			final int[][] terrainOnly = new int[TILES][];
			for (int y = 0; y < TILES; y++) {
				terrainOnly[y] = plain[y].clone();
			}
			for (final int[] tree : treeCells) {
				for (int y = (tree[1] - 1) / 4; y <= (tree[1] / 4); y++) {
					for (int x = (tree[0] - 1) / 4; x <= (tree[0] / 4); x++) {
						plain[y][x] = terrainOnly[y][x] + 2;
					}
				}
			}
			for (int i = 0; i < viewers; i++) {
				if (random.nextInt(4) == 0) {
					xs[i] = Math.max(0, Math.min((TILES * 128) - 1, (xs[i] + random.nextInt(300)) - 150));
					ys[i] = Math.max(0, Math.min((TILES * 128) - 1, (ys[i] + random.nextInt(300)) - 150));
				}
				final int detectorReach = random.nextInt(8);
				final Plain rule = new Plain();
				rule.heights = plain;
				rule.viewerX = (int) (xs[i] / 128);
				rule.viewerY = (int) (ys[i] / 128);
				rule.radius = radii[i];
				rule.flying = random.nextInt(6) == 0;
				rule.level = terrain.getViewerLevel(xs[i], ys[i], false);
				final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
				CUnitVisibility.scanSight(heights, this.grid, fog, xs[i], ys[i], radii[i], rule.flying,
						rule.flying ? 0 : rule.level, Arrays.asList((detectorReach << 8) | 4), stamps[i], null);
				final boolean[][] seen = seen(fog);
				final byte[] detection = (byte[]) TestObjects.get(fog, "detection");
				for (int y = 0; y < TILES; y++) {
					for (int x = 0; x < TILES; x++) {
						final int dx = x - rule.viewerX;
						final int dy = y - rule.viewerY;
						final boolean expected = CPlayerFogOfWar.isInSight(dx, dy, rule.radius)
								&& !rule.hidden(dx, dy);
						final String where = "step " + step + " viewer " + i + " cell " + dx + ", " + dy;
						assertEquals(expected, seen[y][x], where);
						final boolean detected = (detection != null)
								&& (detection[(y * (TILES + 1)) + x] == 4);
						assertEquals(expected && ((detectorReach * detectorReach) > ((dx * dx) + (dy * dy))), detected,
								"detection, " + where);
					}
				}
			}
		}
	}

	/** The fog of war has one column and row more than the map has cells; nobody sees those, whoever stands beside them. */
	@Test
	void sightEndsAtTheEastAndNorthEdgeOfTheMap() throws IOException {
		final int last = TILES - 1;
		for (final boolean flying : new boolean[] { false, true }) {
			for (final int sightCells : new int[] { 1, 2, 5, 11, 40 }) {
				for (final int[] at : new int[][] { { last, last }, { last, AT }, { AT, last }, { last - 3, last - 2 },
						{ 0, 0 }, { 0, last } }) {
					final boolean[][] seen = seenFrom(at[0], at[1], sightCells, flying);
					for (int y = 0; y <= TILES; y++) {
						for (int x = 0; x <= TILES; x++) {
							final int dx = Math.abs(x - at[0]);
							final int dy = Math.abs(y - at[1]);
							final boolean inSight = sightCells == 1 ? (dx <= 1) && (dy <= 1)
									: sightCells == 2 ? ((dx <= 1) && (dy <= 1)) || ((dx + dy) == 2 && (dx * dy) == 0)
											: CPlayerFogOfWar.isInSight(dx, dy, sightCells);
							assertEquals(inSight && (x < TILES) && (y < TILES), seen[y][x],
									"from " + at[0] + "," + at[1] + " sight " + sightCells + " cell " + x + "," + y);
						}
					}
				}
			}
		}
	}

	/** A cliff in the last column is seen from the west like any other, and so is the cell of a viewer at the very edge. */
	@Test
	void theLastColumnAndRowOfTheMapAreSeen() throws IOException {
		raise(TILES, TILES, 0, TILES, 3);
		final boolean[][] seen = seenFrom(TILES - 5, AT, 11, false);
		assertTrue(seen[AT][TILES - 1]);
		assertFalse(seen[AT][TILES]);
		final CPlayerFogOfWar fog = new CPlayerFogOfWar(this.grid);
		look(fog, (TILES * 128) - 1, (TILES * 128) - 1, 5, true, false);
		assertTrue(seen(fog)[TILES - 1][TILES - 1]);
	}

	/** Whether the plain rule sees a cell: neither of the cells before it on the way out is hidden or higher. */
	private boolean seenByRule(final int[][] heights, final int fromX, final int fromY, final int x, final int y,
			final int level, final int sightCells) {
		final int dx = Math.abs(x - fromX);
		final int dy = Math.abs(y - fromY);
		if (!CPlayerFogOfWar.isInSight(dx, dy, sightCells)) {
			return false;
		}
		if ((dx <= 1) && (dy <= 1)) {
			return true;
		}
		final int inX = x - Integer.signum(x - fromX);
		final int inY = y - Integer.signum(y - fromY);
		final boolean diagonal = (dx > 0) && (dy > 0);
		return (!diagonal || opens(heights, fromX, fromY, inX, inY, level, sightCells))
				&& ((dx == dy) || opens(heights, fromX, fromY, dx > dy ? inX : x, dx > dy ? y : inY, level, sightCells));
	}

	private boolean opens(final int[][] heights, final int fromX, final int fromY, final int x, final int y,
			final int level, final int sightCells) {
		if ((x == fromX) && (y == fromY)) {
			return true;
		}
		if (heights[y][x] > level) {
			return false;
		}
		if (this.seenKnown[y][x] == 0) {
			this.seenKnown[y][x] = seenByRule(heights, fromX, fromY, x, y, level, sightCells) ? 1 : 2;
		}
		return this.seenKnown[y][x] == 1;
	}

	private int[][] seenKnown;

	/** Up to 31 cells the way out goes a row of cells at a time, beyond that cell by cell. */
	@Test
	void everyRadiusFollowsTheRuleOnRoughGround() throws IOException {
		final Random random = new Random(7);
		for (int round = 0; round < 6; round++) {
			for (int i = 0; i < 25; i++) {
				final int x = random.nextInt(TILES);
				final int y = random.nextInt(TILES);
				raise(x, x + random.nextInt(2), y, Math.min(y + random.nextInt(3), TILES), 1 + random.nextInt(4));
			}
			final CTerrainData terrain = terrain();
			final int[][] heights = new int[TILES][TILES];
			for (int y = 0; y < TILES; y++) {
				for (int x = 0; x < TILES; x++) {
					heights[y][x] = terrain.getHighestLevel(x, y);
				}
			}
			for (int sightCells = 3; sightCells <= 34; sightCells++) {
				final int fromX = random.nextInt(TILES);
				final int fromY = random.nextInt(TILES);
				final int level = terrain.getViewerLevel(middle(fromX), middle(fromY), false);
				this.seenKnown = new int[TILES][TILES];
				final boolean[][] seen = seenFrom(fromX, fromY, sightCells, false);
				for (int y = 0; y < TILES; y++) {
					for (int x = 0; x < TILES; x++) {
						assertEquals(seenByRule(heights, fromX, fromY, x, y, level, sightCells), seen[y][x],
								"round " + round + " sight " + sightCells + " from " + fromX + "," + fromY + " cell " + x
										+ "," + y);
					}
				}
			}
		}
	}

	@Test
	void theDrawnFogRepeatsTheLastCellsPastTheEdge() {
		final byte[] states = { 1, 2, -1, 3, 4, -1, -1, -1, -1 };
		Terrain.drawOverMapEdge(states, 3);
		assertArrayEquals(new byte[] { 1, 2, 2, 3, 4, 4, 3, 4, 4 }, states);
	}
}
