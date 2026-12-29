package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResourcesLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/** Where CreateUnit puts a building, on a flat map of 256 x 256 pathing cells around (0, 0). */
class ScriptBuildingPlaceTest {
	private static final int CELLS = 256;
	private static final float EDGE = CELLS * 16f;
	private static final int MARKED = 0xFFFF00FF;
	private static final War3ID RETURN_GOLD = War3ID.fromString("Argd");
	private static final War3ID RETURN_LUMBER = War3ID.fromString("Arlm");
	private static final War3ID FARM = War3ID.fromString("hhou");
	private static final War3ID BARRACKS = War3ID.fromString("hbar");
	private static final War3ID SHOP = War3ID.fromString("ngme");
	private static final int PASSIVE = 27;
	private static final War3ID TOWN_HALL = War3ID.fromString("htow");

	static final class Types extends CUnitData {
		private Map<War3ID, CUnitType> types;

		Types() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return this.types.get(rawcode);
		}
	}

	private CSimulation game;
	private PathingGrid grid;
	private Types types;
	private List<CUnit> units;
	private float[] made;

	private static War3MapW3e terrain(final int cliffColumn) throws IOException {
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
			for (int row = 0; row < corners; row++) {
				for (int column = 0; column < corners; column++) {
					out.writeShort(8192);
					out.writeShort(8192);
					out.write(0);
					out.write(0);
					out.write(column >= cliffColumn ? 3 : 2);
				}
			}
		}
		return new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
	}

	@BeforeEach
	void aFlatMap() throws IOException {
		this.game = TestObjects.allocate(CSimulation.class);
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = CELLS;
		ground.getSize()[1] = CELLS;
		ground.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(ground, new float[] { -EDGE, -EDGE });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "terrainData", new CTerrainData(terrain(Integer.MAX_VALUE), 'L'));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(-EDGE, -EDGE, 2 * EDGE, 2 * EDGE),
				64f));
		this.units = new ArrayList<>();
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		TestObjects.set(this.game, "players", new ArrayList<>(Collections.nCopies(PASSIVE + 1, null)));
		TestObjects.set(this.game, "simulationRenderController", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					if (method.getName().equals("createUnit")) {
						this.made = new float[] { (Float) args[3], (Float) args[4] };
					}
					return null;
				}));

		final CAbilityData abilities = TestObjects.allocate(CAbilityData.class);
		final Map<War3ID, CAbilityType<?>> abilityTypes = new HashMap<>();
		abilityTypes.put(RETURN_GOLD, returnType(RETURN_GOLD, true));
		abilityTypes.put(RETURN_LUMBER, returnType(RETURN_LUMBER, false));
		TestObjects.set(abilities, "aliasToAbilityType", abilityTypes);
		TestObjects.set(this.game, "abilityData", abilities);

		this.types = TestObjects.allocate(Types.class);
		this.types.types = new HashMap<>();
		TestObjects.set(this.game, "unitData", this.types);
		type(FARM, square(4));
		type(BARRACKS, square(12));
		type(TOWN_HALL, square(16), RETURN_GOLD);
	}

	private static CAbilityTypeReturnResources returnType(final War3ID id, final boolean gold) {
		return new CAbilityTypeReturnResources(id, War3ID.fromString("Artn"), Collections.singletonList(
				new CAbilityTypeReturnResourcesLevelData(EnumSet.noneOf(CTargetType.class), gold, true)));
	}

	private static ArgbImage square(final int cells) {
		final int[] pixels = new int[cells * cells];
		Arrays.fill(pixels, MARKED);
		return new ArgbImage(cells, cells, pixels);
	}

	private CUnitType type(final War3ID id, final ArgbImage footprint, final War3ID... abilities) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", id);
		TestObjects.set(type, "buildingPathingPixelMap", footprint);
		TestObjects.set(type, "abilityList", Arrays.asList(abilities));
		TestObjects.set(type, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		this.types.types.put(id, type);
		return type;
	}

	/** The place the building is made at; it does not stand there until the test says so. */
	private float[] ask(final War3ID typeId, final float x, final float y) {
		return ask(typeId, 0, x, y);
	}

	private float[] ask(final War3ID typeId, final int playerIndex, final float x, final float y) {
		this.made = null;
		this.game.createUnitByScript(typeId, playerIndex, x, y, 270f);
		return this.made;
	}

	private void stand(final War3ID typeId, final float x, final float y) {
		this.grid.blitRemovablePathingOverlayTexture(x, y, 270,
				this.types.getUnitType(typeId).getBuildingPathingPixelMap());
	}

	private CUnit unit(final float x, final float y) {
		final CUnit unit = new CUnit(1, 0, x, y, 100f, FARM, 0f, 0f, 100, 0f, 0, 0, 0, 0, this.types.getUnitType(FARM));
		this.units.add(unit);
		return unit;
	}

	private CUnit mine(final float x, final float y) {
		final CUnit mine = unit(x, y);
		TestObjects.set(mine, "abilities", new ArrayList<>(List.of(
				new CAbilityGoldMine(2, War3ID.fromString("Agld"), War3ID.fromString("Agld"), 12500, 1f, 1))));
		return mine;
	}

	private static void assertPlace(final float x, final float y, final float[] place) {
		assertEquals(x + ", " + y, place[0] + ", " + place[1]);
	}

	@Test
	void aCritterInTheOpenRimMovesTheBuildingOfAPlayerButNotANeutralShop() {
		rimmedTypes();
		walker(PASSIVE, -170, -170);
		assertPlace(0, 0, ask(SHOP, PASSIVE, 0, 0));
		assertMoved(ask(SHOP, 0, 0, 0));
		assertMoved(ask(BARRACKS, 0, 0, 0));
	}

	@Test
	void aPlayersUnitInTheOpenRimMovesAShop() {
		rimmedTypes();
		walker(0, -170, -170);
		assertMoved(ask(SHOP, PASSIVE, 0, 0));
	}

	@Test
	void aCritterOnTheClosedGroundOfAShopMovesIt() {
		rimmedTypes();
		walker(PASSIVE, 0, 0);
		assertMoved(ask(SHOP, PASSIVE, 0, 0));
	}

	private void rimmedTypes() {
		final int[] pixels = new int[12 * 12];
		for (int i = 0; i < pixels.length; i++) {
			final boolean rim = ((i % 12) < 2) || ((i % 12) > 9) || (i < 24) || (i > 119);
			pixels[i] = rim ? 0xFF0000FF : MARKED;
		}
		final ArgbImage rimmed = new ArgbImage(12, 12, pixels);
		type(SHOP, rimmed);
		type(BARRACKS, rimmed);
		TestObjects.set(this.types.getUnitType(FARM), "movementType", PathingGrid.MovementType.FOOT);
	}

	private static void assertMoved(final float[] place) {
		assertNotEquals("0.0, 0.0", place[0] + ", " + place[1]);
	}

	private void walker(final int playerIndex, final float x, final float y) {
		final CUnit walker = unit(x, y);
		TestObjects.set(walker, "playerIndex", playerIndex);
		walker.setMoveBehavior(new CBehaviorMove(walker));
		this.game.getWorldCollision().addUnit(walker);
	}

	private void assertFarmsRoundAFarm(final float x, final float y, final float[][] offsets) {
		stand(FARM, x, y);
		for (final float[] offset : offsets) {
			final float[] place = ask(FARM, x, y);
			assertPlace(x + offset[0], y + offset[1], place);
			stand(FARM, place[0], place[1]);
		}
	}

	@Test
	void farmsRoundAFarmInTheNorthWest() {
		assertFarmsRoundAFarm(-3456, 2240,
				new float[][] { { -64, -128 }, { 64, -128 }, { 128, 0 }, { 128, 128 }, { 0, 128 }, { -128, 128 } });
	}

	@Test
	void farmsRoundAFarmInTheSouthEast() {
		assertFarmsRoundAFarm(3456, -2240,
				new float[][] { { 64, 128 }, { -64, 128 }, { -128, 0 }, { -128, -128 }, { 0, -128 }, { 128, -128 } });
	}

	@Test
	void farmsRoundAFarmInTheSouthWest() {
		assertFarmsRoundAFarm(-3456, -2240,
				new float[][] { { 128, -64 }, { 128, 64 }, { 0, 128 }, { -64, -128 }, { -128, 128 }, { -128, 0 } });
	}

	@Test
	void buildingsAskedForOnABarracks() {
		stand(BARRACKS, -3264, 3008);
		assertPlace(-3584, 2624, ask(BARRACKS, -3264, 3008));
		assertPlace(-3456, 2752, ask(FARM, -3264, 3008));
	}

	@Test
	void theAskedPointIsCutTowardsZeroToTheGridOfTheFootprint() {
		assertPlace(-3392, 2240, ask(FARM, -3450.9f, 2236 + 60));
		final War3ID six = War3ID.fromString("hgtw");
		type(six, square(6));
		assertPlace(-96, 96, ask(six, -100, 100));
		assertPlace(32, 32, ask(six, -0.5f, 0.5f));
		final War3ID odd = War3ID.fromString("hwtw");
		type(odd, square(5));
		assertPlace(-80, 80, ask(odd, -100, 100));
	}

	@Test
	void aPointOffTheMapIsBroughtOntoItFirst() {
		// cut to (4032, -4096), where the southern half of the farm would lie outside
		assertPlace(EDGE - 64, -EDGE + 64, ask(FARM, EDGE + 500, -EDGE - 500));
	}

	@Test
	void aSpotIsTakenOnTheLastRingAndNotBeyond() {
		final War3ID one = War3ID.fromString("hone");
		type(one, square(4));
		fillWithBlocked();
		open(960, 0);
		assertPlace(960, 0, ask(one, 0, 0));
		block(960, 0);
		open(1024, 0);
		assertPlace(0, 0, ask(one, 0, 0));
		// From a grid point at 32 only the last ring reaches 1056.
		final War3ID six = War3ID.fromString("hsix");
		type(six, square(6));
		for (int i = 0; i < 2; i++) {
			open(1024 + (i * 64), 0);
			open(1024 + (i * 64), 64);
		}
		assertPlace(1056, 32, ask(six, 0, 0));
	}

	private void fillWithBlocked() {
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < CELLS; x++) {
				this.grid.setCellPathing(x, y, (short) PathingFlags.UNBUILDABLE);
			}
		}
	}

	private void open(final float x, final float y) {
		setCells(x, y, (short) 0);
	}

	private void block(final float x, final float y) {
		setCells(x, y, (short) PathingFlags.UNBUILDABLE);
	}

	private void setCells(final float x, final float y, final short pathing) {
		for (int j = -2; j < 2; j++) {
			for (int i = -2; i < 2; i++) {
				this.grid.setCellPathing(this.grid.getCellX(x) + i, this.grid.getCellY(y) + j, pathing);
			}
		}
	}

	private CUnit ground(final float x, final float y, final PathingGrid.MovementType movementType) {
		final CUnit unit = unit(x, y);
		TestObjects.set(unit.getUnitType(), "movementType", movementType);
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	@Test
	void aGroundUnitStandingOnTheFootprintMovesTheBuilding() {
		ground(-112, 80, PathingGrid.MovementType.FOOT);
		final float[] place = ask(BARRACKS, 0, 0);
		assertTrue((Math.abs(place[0] + 112) > 192) || (Math.abs(place[1] - 80) > 192),
				"the unit is left outside the footprint: " + place[0] + ", " + place[1]);
	}

	@Test
	void aUnitWhoseCentreIsOutsideTheFootprintIsNotInTheWay() {
		// Its collision square reaches in.
		ground(-200, 0, PathingGrid.MovementType.FOOT);
		assertPlace(0, 0, ask(BARRACKS, 0, 0));
	}

	@Test
	void aFlyerDoesNotStandInTheWay() {
		ground(0, 0, PathingGrid.MovementType.FLY);
		assertPlace(0, 0, ask(BARRACKS, 0, 0));
	}

	@Test
	void unmarkedCellsOfTheFootprintNeedNoGround() {
		final War3ID hollow = War3ID.fromString("hhol");
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFF000000);
		// The first row of the picture is the northern one.
		pixels[0] = 0xFFFF0000;
		pixels[3] = 0xFF0000FF;
		type(hollow, new ArgbImage(4, 4, pixels));
		this.grid.setCellPathing(CELLS / 2, CELLS / 2, (short) PathingFlags.UNBUILDABLE);
		assertPlace(0, 0, ask(hollow, 0, 0));
		this.grid.setCellPathing((CELLS / 2) - 2, (CELLS / 2) + 1, (short) PathingFlags.UNBUILDABLE);
		assertTrue(ask(hollow, 0, 0)[1] != 0 || this.made[0] != 0);
	}

	@Test
	void aBuildingThatNeedsBlightStaysWhereItIsAskedWithoutAny() {
		final War3ID graveyard = War3ID.fromString("ugrv");
		final CUnitType type = type(graveyard, square(8));
		TestObjects.set(type, "requiredPathingTypes", EnumSet.of(CBuildingPathingType.BLIGHTED));
		stand(TOWN_HALL, -3392, 2304);
		assertPlace(-3392, 2304, ask(graveyard, -3392, 2304));
	}

	@Test
	void aHallKeepsMoreThan750FromAGoldMine() {
		final CUnit mine = mine(750, 0);
		final float[] place = ask(TOWN_HALL, 0, 0);
		assertTrue(Math.hypot(place[0] - 750, place[1]) > 750, place[0] + ", " + place[1]);
		mine.setX(751);
		assertPlace(0, 0, ask(TOWN_HALL, 0, 0));
	}

	@Test
	void onlyLiveMinesOnTheMapCount() {
		final CUnit mine = mine(500, 0);
		mine.setHidden(true);
		assertPlace(0, 0, ask(TOWN_HALL, 0, 0));
		mine.setHidden(false);
		assertTrue(ask(TOWN_HALL, 0, 0)[0] != 0 || this.made[1] != 0);
		TestObjects.set(mine, "life", 0f);
		assertPlace(0, 0, ask(TOWN_HALL, 0, 0));
	}

	@Test
	void buildingsThatTakeNoGoldAndUndeadHallsMayStandNearAMine() {
		mine(572, 0);
		final War3ID treeOfLife = War3ID.fromString("etol");
		type(treeOfLife, square(16), RETURN_LUMBER);
		assertPlace(0, 0, ask(treeOfLife, 0, 0));
		for (final String hall : new String[] { "unpl", "unp1", "unp2" }) {
			type(War3ID.fromString(hall), square(16), RETURN_GOLD);
			assertPlace(0, 0, ask(War3ID.fromString(hall), 0, 0));
		}
	}

	@Test
	void theSearchStaysOnItsCliffLayer() throws IOException {
		// The corner columns from x = 128 on are a layer higher; the corner nearest to x = 64 is that one.
		TestObjects.set(this.game, "terrainData", new CTerrainData(terrain((CELLS / 8) + 1), 'L'));
		fillWithBlocked();
		open(128, 0);
		assertPlace(0, 0, ask(FARM, 0, 0));
		open(-128, 0);
		assertPlace(-128, 0, ask(FARM, 0, 0));
	}

	@Test
	void aScriptedHauntedMineLooksForAPlaceToo() {
		final War3ID hauntedMine = War3ID.fromString("ugol");
		TestObjects.set(type(hauntedMine, square(16)), "canBeBuiltOnThem", true);
		stand(TOWN_HALL, 0, 0);
		assertTrue(Math.max(Math.abs(ask(hauntedMine, 0, 0)[0]), Math.abs(this.made[1])) >= 512);
		// One a spell or CreateBlightedGoldmine makes goes where it is told.
		this.game.createUnitSimple(hauntedMine, 0, 0f, 0f, 270f);
		assertPlace(0, 0, this.made);
	}

	/** Whether a worker's order or a computer player's search may put the building there. */
	private boolean mayBuild(final War3ID typeId, final float x, final float y) {
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "buildingAngle", 270f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		final CUnitType type = this.types.getUnitType(typeId);
		return !AbstractCAbilityBuild.isBuildLocationObstructed(this.game, type, type.getBuildingPathingPixelMap(), false, x,
				y, null, null);
	}

	@Test
	void aWorkerNeedsNoGroundUnderUnmarkedCellsEither() {
		final War3ID round = War3ID.fromString("hwtw");
		final int[] pixels = new int[16];
		Arrays.fill(pixels, MARKED);
		pixels[0] = 0xFF000000;
		type(round, new ArgbImage(4, 4, pixels));
		// the first pixel is the north west corner
		final int north = this.grid.getCellY(0) + 1;
		this.grid.setCellPathing(this.grid.getCellX(0) - 2, north, PathingFlags.UNBUILDABLE);
		assertTrue(mayBuild(round, 0, 0));
		assertFalse(mayBuild(FARM, 0, 0));
		this.grid.setCellPathing(this.grid.getCellX(0) - 1, north, PathingFlags.UNBUILDABLE);
		assertFalse(mayBuild(round, 0, 0));
	}

	@Test
	void aWorkersHallKeepsMoreThan750FromAGoldMineToo() {
		final CUnit mine = mine(750, 0);
		assertFalse(mayBuild(TOWN_HALL, 0, 0));
		assertTrue(mayBuild(FARM, 0, 0));
		mine.setX(751);
		assertTrue(mayBuild(TOWN_HALL, 0, 0));
	}

	@Test
	void noPartOfABuildingLiesOutsideTheMap() {
		for (final int side : new int[] { -1, 1 }) {
			assertTrue(mayBuild(FARM, side * (EDGE - 64), side * (EDGE - 64)), "at the edge");
			assertFalse(mayBuild(FARM, side * EDGE, 0));
			assertFalse(mayBuild(FARM, 0, side * EDGE));
			assertFalse(mayBuild(TOWN_HALL, side * (EDGE - 192), 0));
		}
		assertPlace(-EDGE + 64, 0, ask(FARM, -EDGE + 64, 0));
		final float[] place = ask(BARRACKS, -EDGE + 64, 0);
		assertTrue(place[0] >= (-EDGE + 192), "moved onto the map: " + place[0]);
		// a tree at the edge asks for blight only under what is on the map
		assertTrue(this.grid.checkPathingTexture(-EDGE, 0, 0, square(4), EnumSet.of(CBuildingPathingType.BLIGHTED),
				EnumSet.noneOf(CBuildingPathingType.class), this.game.getWorldCollision(), null));
	}
}
