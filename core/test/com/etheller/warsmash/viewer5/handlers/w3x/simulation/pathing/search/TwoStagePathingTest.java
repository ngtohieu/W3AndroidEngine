package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/** The switch for the two-stage search and what stands behind it. */
class TwoStagePathingTest {
	private static final class RecordingMove extends CBehaviorMove {
		private final List<CPathPoint> way = new ArrayList<>();
		private CPathPoint goal;
		private boolean reached;
		private int answers;

		RecordingMove(final CUnit unit) {
			super(unit);
		}

		@Override
		public boolean longWayFound(final CPathPoint searchedGoal, final SearchPath found, final boolean reachesGoal,
				final CSimulation simulation) {
			return true;
		}

		@Override
		public void wayPieceFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			this.goal = searchedGoal;
			this.way.clear();
			this.way.addAll(waypoints);
			this.reached = reachesGoal;
			this.answers++;
		}
	}

	private final PathingGrid grid = SearchMaps.drawnSquares(
			"........",
			"..####..",
			"..#..#..",
			"..####..",
			"........",
			"........");
	private final CWorldCollision collision = SearchMaps.collision(this.grid);
	private final CSimulation simulation = TestObjects.allocate(CSimulation.class);

	TwoStagePathingTest() {
		TestObjects.set(this.simulation, "players", Arrays.asList(new Object[16]));
		TestObjects.set(this.simulation, "wayGates", new CWayGates());
	}

	private static RecordingMove move(final int player, final float x, final float y) {
		final CUnit unit = SearchMaps.unit(x, y, 16f);
		TestObjects.set(unit, "playerIndex", player);
		return new RecordingMove(unit);
	}

	@Test
	void theSwitchIsOff() {
		assertFalse(TwoStagePathing.isEnabled());
	}

	@Test
	void onlyGroundUnitsUseIt() {
		assertTrue(TwoStagePathing.handles(MovementType.FOOT));
		assertTrue(TwoStagePathing.handles(MovementType.AMPHIBIOUS));
		assertFalse(TwoStagePathing.handles(MovementType.FLY));
		assertFalse(TwoStagePathing.handles(MovementType.FLOAT));
		assertFalse(TwoStagePathing.handles(MovementType.FOOT_NO_COLLISION));
	}

	@Test
	void aUnitGetsItsWay() {
		final TwoStagePathing pathing = new TwoStagePathing(this.grid, this.collision, 2);
		final RecordingMove round = move(0, 48f, 200f);
		final RecordingMove shut = move(1, 48f, 200f);
		final RecordingMove taken = move(1, 48f, 200f);
		final CPathPoint goal = new CPathPoint(460f, 200f);
		pathing.request(this.simulation, null, goal, MovementType.FOOT, 16f, true, round);
		pathing.request(this.simulation, null, new CPathPoint(260f, 230f), MovementType.FOOT, 16f, true, shut);
		pathing.request(this.simulation, null, goal, MovementType.FOOT, 16f, true, taken);
		assertEquals(2, pathing.getQueueLength(1));
		pathing.withdraw(taken);
		assertEquals(1, pathing.getQueueLength(1));
		assertEquals(0, round.answers);
		pathing.update(this.simulation);
		assertEquals(1, round.answers);
		assertSame(goal, round.goal);
		// so far only to the point some way ahead
		assertTrue(round.reached);
		assertTrue(round.getLongWay().goesOn());
		assertTrue(round.way.get(round.way.size() - 1).x < 460f);
		assertEquals(1, shut.answers);
		assertFalse(shut.reached);
		assertFalse(shut.way.isEmpty());
		assertEquals(0, taken.answers);
		pathing.update(this.simulation);
		assertEquals(1, round.answers);
		final CPathPoint end = round.way.get(round.way.size() - 1);
		TestObjects.set(round.getUnit(), "x", end.x);
		TestObjects.set(round.getUnit(), "y", end.y);
		TestObjects.set(this.simulation, "gameTurnTick", 10);
		round.getLongWay().pieceWalked();
		pathing.request(this.simulation, null, goal, MovementType.FOOT, 16f, true, round);
		pathing.update(this.simulation);
		assertEquals(2, round.answers);
		assertTrue(round.reached);
		assertFalse(round.getLongWay().goesOn());
		assertEquals(460f, round.way.get(round.way.size() - 1).x);
	}

	private static final class Rules implements SavedObjectGraph.Rules {
		private final PathingGrid grid;
		private final CWorldCollision collision;

		private Rules(final PathingGrid grid, final CWorldCollision collision) {
			this.grid = grid;
			this.collision = collision;
		}

		@Override
		public String externalName(final Object object) {
			return object == this.grid ? "grid" : object == this.collision ? "collision" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return name.equals("grid") ? this.grid : this.collision;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static final class Holder {
		private TwoStagePathing pathing;
		private RecordingMove move;
	}

	@Test
	void aWaitingSearchIsSaved() throws Exception {
		final Holder live = new Holder();
		live.pathing = new TwoStagePathing(this.grid, this.collision, 1);
		live.move = move(0, 48f, 200f);
		// a search has been made before, so there is something the save must leave out
		live.pathing.request(this.simulation, null, new CPathPoint(40f, 40f), MovementType.FOOT, 16f, true, live.move);
		live.pathing.update(this.simulation);
		live.pathing.request(this.simulation, null, new CPathPoint(460f, 200f), MovementType.FOOT, 16f, true, live.move);
		final Rules rules = new Rules(this.grid, this.collision);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bytes)) {
			writer = new SavedObjectGraph.Writer(rules, bodies);
			writer.writeRoot(live);
		}
		final Holder loaded;
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			loaded = (Holder) new SavedObjectGraph.Reader(rules, writer.finishTable(), bodies).readRoot();
		}
		final Field search = TwoStagePathing.class.getDeclaredField("search");
		search.setAccessible(true);
		assertNotNull(search.get(live.pathing));
		assertNull(search.get(loaded.pathing));
		live.pathing.update(this.simulation);
		loaded.pathing.update(this.simulation);
		assertEquals(live.move.answers, loaded.move.answers);
		assertTrue(loaded.move.reached);
		assertEquals(live.move.way.toString(), loaded.move.way.toString());
	}
}
