package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Consumer;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWalkableState;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

public class WalkableSurfacesTest {

	/** A square plate that its bone lifts from 0 to 100 during the first second of "birth". */
	private static MdlxModel lift() {
		final MdlxModel model = new MdlxModel();
		model.sequences.add(sequence("Stand", 0, 100, 0));
		model.sequences.add(sequence("Birth", 1000, 2000, 1));
		final MdlxGeoset plate = new MdlxGeoset();
		plate.vertices = new float[] { -64, -64, 0, 64, -64, 0, 64, 64, 0, -64, 64, 0 };
		plate.faces = new short[] { 0, 1, 2, 0, 2, 3 };
		plate.vertexGroups = new short[] { 0, 0, 0, 0 };
		plate.matrixGroups = new long[] { 1 };
		plate.matrixIndices = new long[] { 0 };
		model.geosets.add(plate);
		final MdlxBone bone = new MdlxBone();
		bone.objectId = 0;
		final MdlxFloatArrayTimeline move = new MdlxFloatArrayTimeline(3);
		move.name = War3ID.fromString("KGTR");
		move.interpolationType = InterpolationType.LINEAR;
		move.frames = new long[] { 1000, 2000 };
		move.values = new float[][] { { 0, 0, 0 }, { 0, 0, 100 } };
		bone.timelines.add(move);
		model.bones.add(bone);
		model.pivotPoints.add(new float[] { 0, 0, 0 });
		return model;
	}

	private static MdlxSequence sequence(final String name, final long from, final long to, final int flags) {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = name;
		sequence.interval = new long[] { from, to };
		sequence.flags = flags;
		return sequence;
	}

	@Test
	void aBridgeOfAMapMayBeATextModel() {
		assertEquals("war3mapImported\\bridge.mdl", surfacesOver("war3mapImported\\bridge.mdl")
				.findModel("war3mapImported\\bridge0.mdx", "war3mapImported\\bridge.mdx"));
		assertEquals("bridge.mdx", surfacesOver("bridge.mdl", "bridge.mdx").findModel("bridge.mdx"));
		assertNull(surfacesOver().findModel("bridge.mdx"));
	}

	private static WalkableSurfaces surfacesOver(final String... files) {
		final DataSource[] data = new DataSource[1];
		data[0] = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> method.getName().equals("has")
						? (Object) Arrays.asList(files).contains(arguments[0]) : proxy);
		return new WalkableSurfaces(data[0]);
	}

	@Test
	public void theHeightFollowsTheAnimationByTheGamesTime() {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(lift());
		final CWalkableState state = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		final WalkableSurfaces.Placed lift = new WalkableSurfaces.Placed(null, surface);

		assertEquals(0, surface.top(lift, state, 0, 0, 0), 0.01f);
		state.play("birth", 100);
		// ten steps of a twentieth of a second are half of the second the rise takes
		assertEquals(50, surface.top(lift, state, 110, 0, 0), 0.5f);
		assertEquals(100, surface.top(lift, state, 500, 0, 0), 0.01f);
		assertEquals(Float.NEGATIVE_INFINITY, surface.top(lift, state, 500, 200, 0), 0);
	}

	@Test
	public void aChangedSpeedCountsFromWhenItChanges() {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(lift());
		final CWalkableState state = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		final WalkableSurfaces.Placed lift = new WalkableSurfaces.Placed(null, surface);
		state.play("birth", 0);
		state.setSpeed(0, 5);

		assertEquals(25, surface.top(lift, state, 400, 0, 0), 0.5f);
	}

	@Test
	void aQueuedAnimationBeginsWhenTheOnePlayingThenEnds() {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(lift());
		final CWalkableState state = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		final WalkableSurfaces.Placed lift = new WalkableSurfaces.Placed(null, surface);
		// "stand" goes round in two steps
		state.queue("birth", 401);

		assertEquals(0, surface.top(lift, state, 401, 0, 0), 0.01f);
		assertEquals(0, surface.top(lift, state, 402, 0, 0), 0.01f);
		assertEquals(50, surface.top(lift, state, 412, 0, 0), 0.5f);
		assertEquals(100, surface.top(lift, state, 500, 0, 0), 0.01f);
	}

	@Test
	void anAnimationQueuedAfterTheLastHasEndedBeginsAtOnce() {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(lift());
		final CWalkableState state = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		final WalkableSurfaces.Placed lift = new WalkableSurfaces.Placed(null, surface);
		state.play("birth", 0);
		assertEquals(100, surface.top(lift, state, 100, 0, 0), 0.01f);
		state.queue("birth", 100);
		assertEquals(50, surface.top(lift, state, 110, 0, 0), 0.5f);
	}

	@Test
	void oneWithoutWidthIsNowhere() {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(lift());
		final CWalkableState state = new CWalkableState("lift.mdx", 0, 0, 0, 0, 0);
		final WalkableSurfaces.Placed lift = new WalkableSurfaces.Placed(null, surface);
		assertEquals(Float.NEGATIVE_INFINITY, surface.top(lift, state, 1, 0f / 0f, 0f / 0f), 0);
	}

	private static float heightOf(final MdlxModel model, final int tick) {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(model);
		final CWalkableState state = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		state.play("birth", 100);
		return surface.top(new WalkableSurfaces.Placed(null, surface), state, tick, 0, 0);
	}

	@Test
	void aFaceWithACornerTheModelHasNotIsLeftOut() {
		final MdlxModel model = lift();
		model.geosets.get(0).faces = new short[] { 0, 1, 99, 0, 1, 2, 0, 2, 3 };
		assertEquals(50, heightOf(model, 110), 0.5f);
	}

	@Test
	void aBoneGroupSizeBeyondTheBonesTakesThoseThatAreLeft() {
		final MdlxModel model = lift();
		model.geosets.get(0).matrixGroups = new long[] { 3 };
		assertEquals(50, heightOf(model, 110), 0.5f);
		model.geosets.get(0).matrixGroups = new long[] { 0xFFFFFFFFL };
		assertEquals(50, heightOf(model, 110), 0.5f);
	}

	@Test
	void aSkinShorterThanTheVerticesMovesThoseItHas() {
		final MdlxModel model = lift();
		model.geosets.get(0).skin = new short[] { 0, 0, 0, 0, 255, 0, 0, 0 };
		assertEquals(0, heightOf(model, 100), 0.01f);
		assertEquals(25, heightOf(model, 110), 0.5f);
	}

	@Test
	void aTrackOfAGlobalSequenceTheModelHasNotPlaysOnTheNormalOnes() {
		final MdlxModel model = lift();
		model.bones.get(0).timelines.get(0).globalSequenceId = 7;
		assertEquals(50, heightOf(model, 110), 0.5f);
	}

	@Test
	void aRadiusThatIsNoNumberLeavesTheReachOfTheVertices() {
		final MdlxModel model = lift();
		final float reach = new WalkableSurfaces.Surface(model).reach;
		model.extent.boundsRadius = Float.NaN;
		assertEquals(reach, new WalkableSurfaces.Surface(model).reach, 0);
	}

	@Test
	void aTurnOfFourZerosTurnsNothing() {
		final MdlxModel model = lift();
		final MdlxFloatArrayTimeline turn = new MdlxFloatArrayTimeline(4);
		turn.name = War3ID.fromString("KGRT");
		turn.interpolationType = InterpolationType.LINEAR;
		turn.frames = new long[] { 1000 };
		turn.values = new float[][] { { 0, 0, 0, 0 } };
		model.bones.get(0).timelines.add(turn);
		assertEquals(50, heightOf(model, 110), 0.5f);
	}

	@Test
	void aModelIsPosedOnceForEachMoment() {
		final WalkableSurfaces.Surface surface = new WalkableSurfaces.Surface(lift());
		final CWalkableState moving = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		moving.play("birth", 100);
		final CWalkableState standing = new CWalkableState("lift.mdx", 0, 0, 1, 1, 1);
		final WalkableSurfaces.Placed first = new WalkableSurfaces.Placed(null, surface);
		final WalkableSurfaces.Placed second = new WalkableSurfaces.Placed(null, surface);
		for (int i = 0; i < 100; i++) {
			surface.top(first, moving, 110, 0, 0);
			surface.top(second, standing, 110, 0, 0);
		}

		assertEquals(2, surface.posesTaken);
	}

	@Test
	void aRemovedWalkableIsGoneAndTheOthersStay() {
		final DataSource[] data = new DataSource[1];
		data[0] = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> "graphicsIndependent".equals(method.getName()) ? data[0] : null);
		final WalkableSurfaces surfaces = new WalkableSurfaces(data[0]);
		@SuppressWarnings("unchecked")
		final Map<String, Object> models = (Map<String, Object>) TestObjects.get(surfaces, "surfaces");
		models.put("lift.mdx", new WalkableSurfaces.Surface(lift()));
		final CDestructable low = walkable(surfaces, 1000, 10);
		final CDestructable high = walkable(surfaces, 1000, 20);
		walkable(surfaces, 9000, 30);

		assertEquals(20, surfaces.getHeight(1000, 0, 1), 0.01f);
		high.setWalkableRemoval(null);
		surfaces.restore(Arrays.asList(low, high));
		assertEquals(20, surfaces.getHeight(1000, 0, 1), 0.01f);
		((Consumer<CDestructable>) TestObjects.get(high, "walkableRemoval")).accept(high);
		assertEquals(10, surfaces.getHeight(1000, 0, 1), 0.01f);
		assertEquals(Float.NEGATIVE_INFINITY, surfaces.getHeight(9000, 0, 1), 0);
		assertEquals(10, surfaces.getHeight(1000, 0, 1), 0.01f);
		((Consumer<CDestructable>) TestObjects.get(low, "walkableRemoval")).accept(low);
		assertEquals(Float.NEGATIVE_INFINITY, surfaces.getHeight(1000, 0, 1), 0);
	}

	private static CDestructable walkable(final WalkableSurfaces surfaces, final float x, final float z) {
		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		TestObjects.set(destructable, "x", x);
		destructable.setWalkableState(new CWalkableState("lift.mdx", z, 0, 1, 1, 1));
		surfaces.add(destructable);
		return destructable;
	}
}
