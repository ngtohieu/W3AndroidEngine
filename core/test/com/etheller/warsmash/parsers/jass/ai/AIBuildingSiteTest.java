package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResourcesLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** Where the computer player puts its structures. */
class AIBuildingSiteTest {
	private static final int CELLS = 160;
	private static final float SIZE = CELLS * 32f;
	/** The town, in the lower left part of the map: its structures begin toward the middle of the map. */
	private static final float TOWN = 1600f;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final CUnitType farm = structure(4);
	private PathingGrid grid;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "buildingAngle", 270f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "attackCaptain", new AICaptain());
		TestObjects.set(this.ai, "buildJobs", new ArrayList<AIBuildJob>());
	}

	private static CUnitType structure(final int cells) {
		final int[] pixels = new int[cells * cells];
		Arrays.fill(pixels, 0xFFFF00FF);
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "abilityList", List.of());
		TestObjects.set(type, "buildingPathingPixelMap", new ArgbImage(cells, cells, pixels));
		TestObjects.set(type, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		return type;
	}

	private static CUnit mine(final float x, final float y) {
		final CUnit mine = TestObjects.allocate(CUnit.class);
		TestObjects.set(mine, "unitType", structure(8));
		TestObjects.set(mine, "x", x);
		TestObjects.set(mine, "y", y);
		return mine;
	}

	/** The site the town would get for the next structure of the type. */
	private AbilityPointTarget site(final CUnitType type, final AITown town) {
		try {
			final Method find = AIConstruction.class.getDeclaredMethod("findBuildLocation", AIController.class,
					CUnitType.class, CUnit.class, AITown.class);
			find.setAccessible(true);
			return (AbilityPointTarget) find.invoke(null, this.ai, type, null, town);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private void block(final int cellX, final int cellY, final int width, final int height) {
		for (int y = cellY; y < (cellY + height); y++) {
			for (int x = cellX; x < (cellX + width); x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNBUILDABLE);
			}
		}
	}

	private static double angle(final AbilityPointTarget site) {
		return Math.toDegrees(Math.atan2(site.y - TOWN, site.x - TOWN));
	}

	private static double distance(final AbilityPointTarget site) {
		return Math.hypot(site.x - TOWN, site.y - TOWN);
	}

	private static void assertAt(final float x, final float y, final AbilityPointTarget site) {
		assertNotNull(site);
		assertEquals(x + ", " + y, site.x + ", " + site.y);
	}

	/** The cells of the structure and three more beyond each of its sides are free. */
	private void assertRoom(final AbilityPointTarget site, final int cells) {
		final int left = this.grid.getCellX(site.x) - (cells / 2);
		final int low = this.grid.getCellY(site.y) - (cells / 2);
		for (int along = 0; along < cells; along++) {
			for (int across = -3; across < (cells + 3); across++) {
				assertEquals(0, this.grid.getCellPathing(left + across, low + along), "beside " + site.x + ", " + site.y);
				assertEquals(0, this.grid.getCellPathing(left + along, low + across),
						"above or below " + site.x + ", " + site.y);
			}
		}
	}

	@Test
	void theFirstSiteIsOnTheNearestRingTowardTheMiddleOfTheMap() {
		// 352 from the hall at 45 degrees is 1848.9, cut to the grid of 64.
		assertAt(1792f, 1792f, site(this.farm, new AITown(0, TOWN, TOWN, null)));
	}

	@Test
	void theNextSitesOfTheRingAreTriedFromSideToSide() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		final double first = angle(site(this.farm, town));
		block(56, 56, 1, 1);
		final AbilityPointTarget second = site(this.farm, town);
		assertTrue(angle(second) < first, "clockwise first: " + angle(second));
		assertTrue(distance(second) < 416, "on the same ring");
		// The cells right of the hall and below its height.
		block(56, 40, 8, 14);
		final AbilityPointTarget third = site(this.farm, town);
		assertTrue(angle(third) > first, "then the other way: " + angle(third));
		assertTrue(distance(third) < 416, "on the same ring");
	}

	@Test
	void aRingWithoutRoomIsLeftForTheNext() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		block(30, 30, 40, 40);
		final AbilityPointTarget site = site(this.farm, town);
		assertRoom(site, 4);
		// The nearest place beyond the blocked square with three cells free between is nine cells from its middle.
		assertTrue(distance(site) >= ((20 + 3 + 2) * 32), "at " + distance(site));
		assertTrue(distance(site) < 1100, "at " + distance(site));
	}

	@Test
	void aSiteHasRoomForThreeCellsRound() {
		final Random random = new Random(17);
		int found = 0;
		for (int round = 0; round < 60; round++) {
			for (int y = 0; y < CELLS; y++) {
				for (int x = 0; x < CELLS; x++) {
					this.grid.setCellPathing(x, y, random.nextInt(120) == 0 ? PathingFlags.UNBUILDABLE : 0);
				}
			}
			final int cells = 4 + (2 * random.nextInt(3));
			final AbilityPointTarget site = site(structure(cells), new AITown(0, TOWN, TOWN, null));
			if (site != null) {
				assertRoom(site, cells);
				found++;
			}
		}
		assertTrue(found > 40, "found " + found);
	}

	@Test
	void noSiteIsFoundWhereNothingCanBeBuilt() {
		block(0, 0, CELLS, CELLS);
		assertNull(site(this.farm, new AITown(0, TOWN, TOWN, null)));
	}

	@Test
	void structuresGoToTheSideOfTheHallAwayFromTheMine() {
		final CUnit mine = mine(TOWN + 800, TOWN);
		final AITown town = new AITown(0, TOWN, TOWN, mine);
		for (int i = 0; i < 25; i++) {
			final AbilityPointTarget site = site(this.farm, town);
			assertNotNull(site, "structure " + i);
			if (i == 0) {
				assertEquals(180, Math.abs(angle(site)), 10, "straight away from the mine");
			}
			assertTrue(Math.hypot(site.x - mine.getX(), site.y - mine.getY()) >= (64 + 320), "at the mine");
			final boolean between = (site.x > TOWN) && (site.x < mine.getX());
			assertTrue(!between || (Math.abs(site.y - TOWN) >= (64 + 160)), "in the way to the mine");
			assertRoom(site, 4);
			this.grid.blitRemovablePathingOverlayTexture(site.x, site.y, 270, this.farm.getBuildingPathingPixelMap());
		}
	}

	@Test
	void thePlaceWhereTheArmyGathersIsKeptClear() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		final AbilityPointTarget before = site(this.farm, town);
		this.ai.attackCaptain.setHome(before.x, before.y);
		final AbilityPointTarget site = site(this.farm, town);
		assertTrue(Math.hypot(site.x - before.x, site.y - before.y) >= (64 + 400));
	}

	@Test
	void theSiteOfAStructureNotYetLaidDownIsTaken() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		for (int i = 0; i < 8; i++) {
			final AbilityPointTarget site = site(this.farm, town);
			for (final AIBuildJob job : this.ai.buildJobs) {
				assertTrue((Math.abs(job.getX() - site.x) >= (64 + 64 + 64))
						|| (Math.abs(job.getY() - site.y) >= (64 + 64 + 64)), "structure " + i);
			}
			this.ai.buildJobs.add(new AIBuildJob(null, this.farm, site.x, site.y, 0, 0));
		}
	}

	@Test
	void theFirstTownsHallGoesBackToItsPlace() {
		final CUnitType hall = structure(8);
		final CUnit mine = mine(TOWN + 800, TOWN);
		assertAt(TOWN, TOWN, AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(0, TOWN, TOWN, mine)));
		block(50, 50, 1, 1);
		assertAtMine(mine, AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(0, TOWN, TOWN, mine)));
		assertNull(AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(0, TOWN, TOWN, null)));
	}

	@Test
	void anotherTownsHallGoesToItsMine() {
		final CUnit mine = mine(TOWN, TOWN);
		final AbilityPointTarget site = AIConstruction.findTownStructureLocation(this.ai, structure(8), null,
				new AITown(1, 300, 300, mine));
		assertAtMine(mine, site);
		assertEquals(45, angle(site), 5, "on the side toward the middle of the map");
	}

	@Test
	void anExpansionsHallStandsOnADiagonalFromItsMine() {
		// The middle of the map is at 2544; the longer offset lies along the longer way to it.
		assertDiagonal(1600, 1408, 512, 576);
		assertDiagonal(1408, 1600, 576, 512);
		assertDiagonal(3200, 1600, -512, 576);
		assertDiagonal(3520, 1600, -576, 512);
		assertDiagonal(3520, 3712, -512, -576);
		assertDiagonal(1600, 3712, 512, -576);
	}

	private void assertDiagonal(final float x, final float y, final float offsetX, final float offsetY) {
		assertAt(x + offsetX, y + offsetY, AIConstruction.findTownStructureLocation(this.ai, structure(16), null,
				new AITown(1, x, y, mine(x, y))));
	}

	@Test
	void anExpansionsHallWithoutRoomOnTheDiagonalGoesToThatSideOfTheMine() {
		final CUnit mine = mine(TOWN, TOWN);
		// One cell in the farthest corner of the hall's place.
		block(75, 73, 1, 1);
		final AbilityPointTarget site = AIConstruction.findTownStructureLocation(this.ai, structure(16), null,
				new AITown(1, TOWN, TOWN, mine));
		assertAtMine(mine, site);
		assertEquals(45, angle(site), 20, "on the side toward the middle of the map");
	}

	/** Two halves of eight cells and 160 between them, less what the grid of 64 takes, and at most 384 more. */
	private static void assertAtMine(final CUnit mine, final AbilityPointTarget site) {
		assertNotNull(site);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue((distance > (416 - 91)) && (distance <= (416 + 384 + 91)), "at " + distance);
	}

	@Test
	void aStructureThatStandsOnAMineGoesToTheMinesPlace() {
		final CUnitType haunted = structure(8);
		TestObjects.set(haunted, "canBeBuiltOnThem", true);
		final AITown town = new AITown(1, 300, 300, mine(TOWN, TOWN));
		assertAt(TOWN, TOWN, AIConstruction.findTownStructureLocation(this.ai, haunted, null, town));
		assertNull(AIConstruction.findTownStructureLocation(this.ai, haunted, null, new AITown(1, 300, 300, null)));
	}

	/** A hall of 16 cells that takes gold, for a town whose mine of the same size stands left of the map's middle. */
	private AbilityPointTarget hallSite(final CUnit mine) {
		final War3ID returnGold = War3ID.fromString("Argd");
		final CAbilityData abilities = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilities, "aliasToAbilityType", new HashMap<>(Map.of(returnGold, new CAbilityTypeReturnResources(
				returnGold, War3ID.fromString("Artn"), Collections.singletonList(new CAbilityTypeReturnResourcesLevelData(
						EnumSet.noneOf(CTargetType.class), true, true))))));
		TestObjects.set(this.game, "abilityData", abilities);
		TestObjects.set(this.game, "units", new ArrayList<>(List.of(mine)));
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		final CUnitType hall = structure(16);
		TestObjects.set(hall, "typeId", War3ID.fromString("htow"));
		TestObjects.set(hall, "abilityList", List.of(returnGold));
		return AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(1, 300, 300, mine));
	}

	private CUnit goldMine() {
		final CUnit mine = new CUnit(1, 15, TOWN, SIZE / 2, 100f, War3ID.fromString("ngol"), 0f, 0f, 100, 0f, 0, 0, 0, 0,
				goldMineType());
		TestObjects.set(mine, "abilities", new ArrayList<>(List.of(
				new CAbilityGoldMine(2, War3ID.fromString("Agld"), War3ID.fromString("Agld"), 12500, 1f, 1))));
		this.grid.blitRemovablePathingOverlayTexture(TOWN, SIZE / 2, 270, mine.getUnitType().getBuildingPathingPixelMap());
		return mine;
	}

	private static CUnitType goldMineType() {
		final CUnitType type = structure(16);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return type;
	}

	@Test
	void aHallThatTakesGoldStandsNoFartherFromItsMineThanAnOrderAsks() {
		final CUnit mine = goldMine();
		final AbilityPointTarget site = hallSite(mine);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue((distance > 750) && (distance < 800), "at " + distance);
	}

	@Test
	void aHallGoesPastTheTreesInFrontOfItsMine() {
		final CUnit mine = goldMine();
		block(70, 74, 4, 12);
		final AbilityPointTarget site = hallSite(mine);
		assertNotNull(site);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue((distance > 750) && (distance <= (1056 + 91)), "at " + distance);
		assertRoom(site, 16);
	}

	@Test
	void aSiteAndTheRoomRoundItLieInsideTheMap() {
		for (final float corner : new float[] { 128, SIZE - 128 }) {
			final AITown town = new AITown(0, corner, corner, null);
			for (int i = 0; i < 12; i++) {
				final AbilityPointTarget site = site(this.farm, town);
				assertNotNull(site, "structure " + i);
				for (final float at : new float[] { site.x, site.y }) {
					assertTrue((at >= (64 + 96)) && (at <= (SIZE - 64 - 96)), site.x + ", " + site.y);
				}
				this.grid.blitRemovablePathingOverlayTexture(site.x, site.y, 270, this.farm.getBuildingPathingPixelMap());
			}
		}
	}
}
