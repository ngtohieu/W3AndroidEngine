package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.PickReach;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain.SoftwareGroundMesh;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The picks one tap makes at a point walk the widgets of the map once and find what each would find on its own. */
class TapPickTest {
	private static final float SIZE = 2000;
	private static int walked;

	/** Looks straight down, a pixel being a map unit. */
	private static final class DownCamera extends Camera {
		@Override
		public float[] screenToWorldRay(final float[] out, final Vector2 v) {
			out[0] = v.x;
			out[1] = v.y;
			out[2] = 1000;
			out[3] = v.x;
			out[4] = v.y;
			out[5] = -1000;
			return out;
		}

		@Override
		public Vector3 worldToCamera(final Vector3 out, final Vector3 v) {
			return out.set(v.x, v.y, 1000 - v.z);
		}
	}

	private static class FlatTerrain extends Terrain {
		FlatTerrain() throws Exception {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public float getGroundHeight(final float x, final float y) {
			return 0;
		}
	}

	private static SoftwareGroundMesh flatGround() {
		try {
			final int corners = 18;
			final Constructor<SoftwareGroundMesh> constructor = SoftwareGroundMesh.class
					.getDeclaredConstructor(float[].class, float[].class, int.class, int.class);
			constructor.setAccessible(true);
			return constructor.newInstance(new float[corners * corners], new float[2], corners, corners);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	/** Drawn as a ball. */
	private static class Ball extends MdxComplexInstance {
		private float x;
		private float y;
		private float z;
		private float radius;
		private boolean isShown;

		Ball() {
			super((MdxModel) null);
		}

		static Ball of(final float x, final float y, final float z, final float radius) {
			final Ball ball = TestObjects.allocate(Ball.class);
			ball.x = x;
			ball.y = y;
			ball.z = z;
			ball.radius = radius;
			ball.isShown = true;
			TestObjects.set(ball, "localLocation", new Vector3(x, y, z));
			return ball;
		}

		@Override
		public boolean shown() {
			return this.isShown;
		}

		@Override
		public boolean isVisible(final Camera camera) {
			return true;
		}

		@Override
		public boolean lineMissesBoundsSphere(final Ray ray, final float growth) {
			walked++;
			return PickReach.lineMissesSphere(ray, this.x, this.y, this.z, this.radius * growth);
		}

		private boolean hit(final Ray ray, final Vector3 out) {
			final float dx = ray.origin.x - this.x;
			final float dy = ray.origin.y - this.y;
			final float left = (this.radius * this.radius) - (dx * dx) - (dy * dy);
			if (left < 0) {
				return false;
			}
			out.set(ray.origin.x, ray.origin.y, this.z + (float) Math.sqrt(left));
			return true;
		}

		@Override
		public boolean intersectRayWithCollisionSimple(final Ray ray, final Vector3 intersection) {
			return hit(ray, intersection);
		}

		@Override
		public boolean intersectRayWithMeshSlow(final Ray ray, final Vector3 intersection) {
			return hit(ray, intersection);
		}
	}

	private final Random random = new Random(9);
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final Set<CWidget> clickable = new HashSet<>();
	private final Set<CWidget> targetable = new HashSet<>();
	private final PickCache.SameWithinFrame clickableFilter = this.clickable::contains;
	private final PickCache.SameWithinFrame targetableFilter = this.targetable::contains;

	@BeforeEach
	void makeViewer() {
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "camera", new DownCamera());
		final Terrain terrain = TestObjects.allocate(FlatTerrain.class);
		TestObjects.set(terrain, "softwareGroundMesh", flatGround());
		TestObjects.set(this.viewer, "worldScene", scene);
		TestObjects.set(this.viewer, "terrain", terrain);
		TestObjects.set(this.viewer, "walkableObjectsTree", new Quadtree<>(new Rectangle(0, 0, SIZE, SIZE)));
		for (final String finder : new String[] { "walkablesIntersector", "walkablesIntersectionFinder" }) {
			TestObjects.set(this.viewer, finder, fresh(finder));
		}
		TestObjects.set(this.viewer, "widgets", new War3MapViewer.WidgetList());
		TestObjects.set(this.viewer, "pickCache", new PickCache());
		TestObjects.set(this.viewer, "pickKey", new float[PickCache.KEY_LENGTH]);
		TestObjects.set(this.viewer, "rayCandidates", new PickCandidates<RenderWidget>(PickCache.KEY_LENGTH));
		TestObjects.set(this.viewer, "treePickKey", new float[PickCache.KEY_LENGTH + 1]);
		TestObjects.set(this.viewer, "treeCandidates",
				new PickCandidates<RenderDestructable>(PickCache.KEY_LENGTH + 1));
		TestObjects.set(this.viewer, "constructionPickHeap", new Vector3());
	}

	private static Object fresh(final String field) {
		try {
			final Constructor<?> constructor = War3MapViewer.class.getDeclaredField(field).getType()
					.getDeclaredConstructors()[0];
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private float anywhere() {
		return this.random.nextFloat() * SIZE;
	}

	/** Units and items, some on top of each other, and buildings, which are picked on their mesh. */
	private void addWidgets(final int count) {
		for (int i = 0; i < count; i++) {
			final boolean building = this.random.nextInt(4) == 0;
			final Ball ball = Ball.of(anywhere(), anywhere(), this.random.nextFloat() * 90, building ? 120 : 40);
			ball.isShown = this.random.nextInt(8) != 0;
			final CWidget widget = destructable(CTargetType.DEBRIS, 0, 0);
			this.viewer.widgets.add((RenderWidget) Proxy.newProxyInstance(RenderWidget.class.getClassLoader(),
					new Class<?>[] { RenderWidget.class }, (proxy, method, args) -> {
						switch (method.getName()) {
						case "getInstance":
							return ball;
						case "getSimulationWidget":
							return widget;
						case "isIntersectedOnMeshAlways":
							return building;
						case "getSelectionScale":
							return 0f;
						case "equals":
							return proxy == args[0];
						case "hashCode":
							return System.identityHashCode(proxy);
						default:
							throw new IllegalStateException(method.getName());
						}
					}));
			allow(widget);
		}
	}

	private void allow(final CWidget widget) {
		if (this.random.nextInt(3) == 0) {
			this.clickable.add(widget);
		}
		if (this.random.nextInt(3) != 0) {
			this.targetable.add(widget);
		}
	}

	private static CDestructable destructable(final CTargetType target, final float x, final float y) {
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "targetedAs", EnumSet.of(target));
		return new CDestructable(1, x, y, 50, type, null, null);
	}

	private void addTrees(final int count) {
		for (int i = 0; i < count; i++) {
			final float x = anywhere();
			final float y = anywhere();
			final CDestructable tree = destructable(this.random.nextInt(9) == 0 ? CTargetType.WALL : CTargetType.TREE, x,
					y);
			final RenderDestructable render = TestObjects.allocate(RenderDestructable.class);
			TestObjects.set(render, "map", this.viewer);
			TestObjects.set(render, "simulationDestructable", tree);
			TestObjects.set(render, "instance", Ball.of(x, y, 40, 30));
			TestObjects.set(render, "selectionScale", 72f);
			TestObjects.set(render, "x", x);
			TestObjects.set(render, "y", y);
			this.viewer.widgets.add(render);
			allow(tree);
		}
	}

	/** A filter the cache does not know walks every widget, as each pick of a tap did. */
	private RenderWidget alone(final float x, final float y, final CWidgetFilterFunction filter) {
		return MapViewerSelection.rayPickUnit(this.viewer, x, y, (CWidgetFilterFunction) filter::call);
	}

	private RenderWidget pick(final float x, final float y, final CWidgetFilterFunction filter) {
		return MapViewerSelection.rayPickUnit(this.viewer, x, y, filter);
	}

	@Test
	void eachPickOfATapFindsWhatItWouldOnItsOwn() {
		addWidgets(300);
		addTrees(300);
		int found = 0;
		int differ = 0;
		for (int tap = 0; tap < 3000; tap++) {
			this.viewer.pickFrame++;
			final float x = anywhere();
			final float y = anywhere();
			final RenderWidget clicked = pick(x, y, this.clickableFilter);
			final RenderWidget targeted = pick(x, y, this.targetableFilter);
			assertSame(alone(x, y, this.clickable::contains), clicked);
			assertSame(alone(x, y, this.targetable::contains), targeted);
			found += targeted != null ? 1 : 0;
			differ += targeted != clicked ? 1 : 0;
		}
		assertTrue((found > 300) && (differ > 300), found + " found, " + differ + " differ");
	}

	@Test
	void theSecondPickOfATapDoesNotWalkTheMapAgain() {
		addWidgets(300);
		this.viewer.pickFrame++;
		walked = 0;
		pick(500, 500, this.clickableFilter);
		final int once = walked;
		assertTrue(once > 200);
		pick(500, 500, this.targetableFilter);
		assertTrue((walked - once) < 20, "looked at " + (walked - once) + " more");
		// what lies elsewhere, or a later frame, is walked for again
		pick(900, 900, this.targetableFilter);
		assertTrue(walked >= (2 * once));
		this.viewer.pickFrame++;
		pick(900, 900, this.targetableFilter);
		assertTrue(walked >= (3 * once));
	}

	private RenderItem item(final float x, final float y) {
		final CItem item = TestObjects.allocate(CItem.class);
		TestObjects.set(item, "x", x);
		TestObjects.set(item, "y", y);
		final RenderItem render = TestObjects.allocate(RenderItem.class);
		TestObjects.set(render, "simulationItem", item);
		TestObjects.set(render, "location", new float[] { x, y, 0 });
		TestObjects.set(render, "instance", Ball.of(x, y, 40, 36));
		this.viewer.widgets.add(render);
		return render;
	}

	@Test
	void anItemIsHitOnItsShapeAndAFingerReachesAroundIt() {
		final RenderItem item = item(500, 500);
		assertSame(item, pick(530, 500, CWidgetFilterFunction.ACCEPT_ALL));
		this.viewer.pickFrame++;
		assertNull(pick(555, 500, CWidgetFilterFunction.ACCEPT_ALL));
		assertSame(item, MapViewerSelection.pickNearestUnit(this.viewer, 555, 500, 30, CWidgetFilterFunction.ACCEPT_ALL));
		assertNull(MapViewerSelection.pickNearestUnit(this.viewer, 600, 500, 30, CWidgetFilterFunction.ACCEPT_ALL));
	}

	private RenderUnit unitDrawnAt(final float x, final float y, final float simulationX, final float simulationY) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "x", simulationX);
		TestObjects.set(unit, "y", simulationY);
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		TestObjects.set(render, "location", new float[] { x, y, 0 });
		TestObjects.set(render, "instance", Ball.of(x, y, 40, 36));
		TestObjects.set(render, "selectionScale", 72f);
		this.viewer.widgets.add(render);
		return render;
	}

	@Test
	void aFingerTakesAUnitWhereItIsDrawnNotWhereTheSimulationHasIt() {
		final RenderUnit walking = unitDrawnAt(500, 500, 700, 500);
		assertSame(walking,
				MapViewerSelection.pickNearestUnit(this.viewer, 555, 500, 30, CWidgetFilterFunction.ACCEPT_ALL));
		assertNull(MapViewerSelection.pickNearestUnit(this.viewer, 700, 500, 30, CWidgetFilterFunction.ACCEPT_ALL));
		final RenderItem dropped = item(1000, 1000);
		TestObjects.set(dropped.getSimulationWidget(), "x", 1300f);
		assertSame(dropped,
				MapViewerSelection.pickNearestUnit(this.viewer, 1050, 1000, 30, CWidgetFilterFunction.ACCEPT_ALL));
		assertNull(MapViewerSelection.pickNearestUnit(this.viewer, 1300, 1000, 30, CWidgetFilterFunction.ACCEPT_ALL));
	}

	@Test
	void anItemIsFoundAmongOthersAndBeforeATree() {
		final RenderItem first = item(500, 500);
		item(500, 500);
		addTreeAt(900, 900);
		final RenderItem underTree = item(900, 900);
		assertSame(first, pick(500, 500, CWidgetFilterFunction.ACCEPT_ALL));
		this.viewer.pickFrame++;
		assertSame(underTree, pick(900, 900, CWidgetFilterFunction.ACCEPT_ALL));
	}

	@Test
	void anItemIsHitWhereItShowsBesideAUnit() {
		final RenderItem item = item(500, 500);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final RenderUnit hero = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(hero, "simulationUnit", unit);
		TestObjects.set(hero, "frameMode", true);
		TestObjects.set(hero, "location", new float[] { 500, 500, 0 });
		TestObjects.set(hero, "instance", Ball.of(500, 500, 120, 30));
		this.viewer.widgets.add(hero);
		assertSame(item, pick(534, 500, CWidgetFilterFunction.ACCEPT_ALL));
	}

	private void addTreeAt(final float x, final float y) {
		final CDestructable tree = destructable(CTargetType.TREE, x, y);
		final RenderDestructable render = TestObjects.allocate(RenderDestructable.class);
		TestObjects.set(render, "map", this.viewer);
		TestObjects.set(render, "simulationDestructable", tree);
		TestObjects.set(render, "instance", Ball.of(x, y, 40, 30));
		TestObjects.set(render, "selectionScale", 72f);
		TestObjects.set(render, "x", x);
		TestObjects.set(render, "y", y);
		this.viewer.widgets.add(render);
	}

	private RenderWidget tree(final float x, final float y, final float tolerance, final CWidgetFilterFunction filter) {
		return MapViewerSelection.pickNearestTree(this.viewer, x, y, tolerance, filter);
	}

	@Test
	void theNearestTreeIsTheSameWhenAskedAgain() {
		addTrees(400);
		int found = 0;
		for (int tap = 0; tap < 3000; tap++) {
			this.viewer.pickFrame++;
			final float x = (int) anywhere();
			final float y = (int) anywhere();
			final RenderWidget any = tree(x, y, 30, CWidgetFilterFunction.ACCEPT_ALL);
			final RenderWidget second = tree(x, y, 30, this.targetable::contains);
			final RenderWidget near = tree(x, y, 5, this.targetable::contains);
			assertSame(any, tree(x, y, 30, CWidgetFilterFunction.ACCEPT_ALL));
			this.viewer.pickFrame++;
			assertSame(second, tree(x, y, 30, this.targetable::contains));
			assertSame(brute(x, y, 30), second);
			this.viewer.pickFrame++;
			assertSame(near, tree(x, y, 5, this.targetable::contains));
			found += second != null ? 1 : 0;
		}
		assertTrue(found > 300, found + " found");
	}

	private RenderWidget brute(final float x, final float y, final float tolerance) {
		RenderWidget best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final RenderDestructable widget : this.viewer.widgets.destructables) {
			final CDestructable tree = widget.getSimulationDestructable();
			final float dx = tree.getX() - x;
			final float dy = tree.getY() - y;
			final float distance = (dx * dx) + (dy * dy);
			final float radius = 36 + tolerance;
			if (this.targetable.contains(tree) && tree.getDestType().getTargetedAs().contains(CTargetType.TREE)
					&& (distance <= (radius * radius)) && (distance < bestDistance)) {
				best = widget;
				bestDistance = distance;
			}
		}
		return best;
	}

	@Test
	void aTreeFelledWithinTheFrameIsNotTaken() {
		addTrees(1);
		final RenderDestructable only = this.viewer.widgets.destructables.get(0);
		final CDestructable tree = only.getSimulationDestructable();
		TestObjects.set(tree.getDestType(), "targetedAs", EnumSet.of(CTargetType.TREE));
		assertNotNull(tree(tree.getX(), tree.getY(), 30, CWidgetFilterFunction.ACCEPT_ALL));
		TestObjects.set(tree, "life", 0f);
		assertEquals(null, tree(tree.getX(), tree.getY(), 30, CWidgetFilterFunction.ACCEPT_ALL));
	}
}
