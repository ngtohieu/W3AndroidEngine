package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.MdxAssetLoader;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;

/** A building stands on the highest ground at the points its type names, not on the ground under its centre. */
class BuildingHeightTest {
	private static final int CORNERS = 17;
	private static final float X = 1024f;
	private static final float Y = 1024f;

	private interface Height {
		float at(float x, float y);
	}

	private static War3MapViewer map(final Height ground, final float water) throws Exception {
		final float[] corners = new float[CORNERS * CORNERS];
		for (int row = 0; row < CORNERS; row++) {
			for (int column = 0; column < CORNERS; column++) {
				corners[(row * CORNERS) + column] = ground.at(column * 128f, row * 128f) / 128f;
			}
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = (CORNERS - 1) * 4;
		wpm.getSize()[1] = (CORNERS - 1) * 4;
		wpm.setPathing(new short[wpm.getSize()[0] * wpm.getSize()[1]]);
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(terrain, "columns", CORNERS);
		TestObjects.set(terrain, "mapSize", new int[] { CORNERS, CORNERS });
		TestObjects.set(terrain, "centerOffset", new float[] { 0, 0 });
		TestObjects.set(terrain, "groundCornerHeights", corners);
		TestObjects.set(terrain, "waterHeights", new float[CORNERS * CORNERS]);
		TestObjects.set(terrain, "waterHeightOffset", water / 128f);
		TestObjects.set(terrain, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		final War3MapViewer map = TestObjects.allocate(War3MapViewer.class);
		map.terrain = terrain;
		TestObjects.set(map, "walkableObjectsTree",
				new Quadtree<MdxComplexInstance>(new Rectangle(0, 0, CORNERS * 128f, CORNERS * 128f)));
		TestObjects.set(map, "walkablesIntersector", intersector());
		return map;
	}

	private static Object intersector() throws Exception {
		final java.lang.reflect.Constructor<?> constructor = Class
				.forName(War3MapViewer.class.getName() + "$QuadtreeIntersectorFindsWalkableRenderHeight")
				.getDeclaredConstructor();
		constructor.setAccessible(true);
		return constructor.newInstance();
	}

	private static float height(final War3MapViewer map, final int points, final float radius, final float facing,
			final MovementType movementType, final boolean building) {
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "elevationPoints", points);
		TestObjects.set(type, "sampleRadius", radius);
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "location", new float[] { X, Y, 0 });
		TestObjects.set(unit, "facing", facing);
		TestObjects.set(unit, "typeData", type);
		return unit.getStandingHeight(map, movementType, building, map.terrain.getGroundHeight(X, Y));
	}

	private static float altar(final War3MapViewer map) {
		return height(map, 4, 50f, 270f, MovementType.DISABLED, true);
	}

	private static final Height SLOPE = (x, y) -> x * 0.5f;

	@Test
	void onFlatGroundItStandsOnTheGround() throws Exception {
		assertEquals(96f, altar(map((x, y) -> 96f, -1000f)), 0.01f);
	}

	@Test
	void onASlopeItStandsOnTheHighestPoint() throws Exception {
		assertEquals((X * 0.5f) + 25f, altar(map(SLOPE, -1000f)), 0.01f);
	}

	@Test
	void onARidgeItStandsBelowTheCentre() throws Exception {
		final War3MapViewer map = map((x, y) -> 500f - Math.abs(x - X) - Math.abs(y - Y), -1000f);
		assertEquals(500f, map.terrain.getGroundHeight(X, Y), 0.01f);
		assertEquals(450f, altar(map), 0.01f);
	}

	@Test
	void aTypeWithoutPointsStandsOnItsCentre() throws Exception {
		assertEquals(X * 0.5f, height(map(SLOPE, -1000f), 0, 50f, 270f, MovementType.FOOT, false), 0.01f);
		assertEquals(X * 0.5f, height(map(SLOPE, -1000f), 1, 50f, 270f, MovementType.FOOT, false), 0.01f);
	}

	@Test
	void twoPointsAreInFrontAndAtTheBack() throws Exception {
		final War3MapViewer map = map(SLOPE, -1000f);
		assertEquals((X * 0.5f) + 50f, height(map, 2, 100f, 180f, MovementType.FOOT, false), 0.01f);
		assertEquals(X * 0.5f, height(map, 2, 100f, 90f, MovementType.FOOT, false), 0.01f);
	}

	@Test
	void threePointsAreAtTheBackAndToTheSidesOfTheFront() throws Exception {
		final War3MapViewer map = map(SLOPE, -1000f);
		assertEquals((X * 0.5f) + 25f, height(map, 3, 50f, 180f, MovementType.DISABLED, true), 0.01f);
		assertEquals((X * 0.5f) + (25f * (float) Math.sqrt(0.5)), height(map, 3, 50f, 0f, MovementType.DISABLED, true),
				0.01f);
	}

	@Test
	void aRadiusOfNothingIsFiftyForUnitsOnly() throws Exception {
		final War3MapViewer map = map(SLOPE, -1000f);
		assertEquals((X * 0.5f) + 25f, height(map, 4, 0f, 0f, MovementType.FOOT, false), 0.01f);
		assertEquals(X * 0.5f, height(map, 4, 0f, 0f, MovementType.DISABLED, true), 0.01f);
	}

	@Test
	void onlyTypesThatFloatStandOnTheWater() throws Exception {
		final War3MapViewer map = map(SLOPE, 2000f);
		assertEquals(2000f, height(map, 4, 50f, 0f, MovementType.FLOAT, false), 0.01f);
		assertEquals((X * 0.5f) + 25f, height(map, 4, 50f, 0f, MovementType.FOOT, false), 0.01f);
		assertEquals((X * 0.5f) + 25f, height(map, 4, 50f, 0f, MovementType.AMPHIBIOUS, false), 0.01f);
	}

	private static Object empty(final Class<?> type) {
		return type == int.class ? (Object) 0 : type == float.class ? (Object) 0f : type == boolean.class ? false : null;
	}

	@Test
	void theNumberOfPointsIsReadFromTheUnitsData() {
		final ClassLoader loader = getClass().getClassLoader();
		final GameObject row = (GameObject) Proxy.newProxyInstance(loader, new Class<?>[] { GameObject.class },
				(proxy, method, args) -> {
					if ((args != null) && "elevPts".equals(args[0])) {
						return 4;
					}
					if ((args != null) && "file".equals(args[0])) {
						return "none";
					}
					if (method.getName().equals("getClassic")) {
						return proxy;
					}
					return empty(method.getReturnType());
				});
		final RenderUnitTypeData data = new RenderUnitTypeData(null,
				(DataSource) Proxy.newProxyInstance(loader, new Class<?>[] { DataSource.class },
						(proxy, method, args) -> empty(method.getReturnType())),
				(MdxAssetLoader) Proxy.newProxyInstance(loader, new Class<?>[] { MdxAssetLoader.class },
						(proxy, method, args) -> empty(method.getReturnType())),
				new DataTable(null), new DataTable(null));
		final RenderUnitType type = (RenderUnitType) TestObjects.call(data, "createTypeDataNow",
				new Class<?>[] { GameObject.class }, row);
		assertEquals(4, type.getElevationPoints());
	}
}
