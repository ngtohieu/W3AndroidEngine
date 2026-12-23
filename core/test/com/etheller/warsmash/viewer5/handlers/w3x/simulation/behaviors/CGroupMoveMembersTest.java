package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** The rest of a group walking round a wall when something happens to its slowest unit on the way. */
class CGroupMoveMembersTest {
	private static final int CELLS = 128;
	private static final int SLOW = 200;
	private static final int FAST = 350;

	private static final class Game {
		WalkingWorld world;
		CUnit slow;
		CUnit first;
		CUnit second;
	}

	private Game game;

	@BeforeEach
	void aGroupOnItsWay() throws IOException {
		final short[] cells = new short[CELLS * CELLS];
		for (int y = 0; y < 90; y++) {
			cells[(y * CELLS) + 64] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		}
		this.game = new Game();
		this.game.world = new WalkingWorld(CELLS, cells);
		this.game.slow = this.game.world.unit(500f, 1000f, 0f, SLOW, 16f, 0.6f, 1.05f);
		this.game.first = this.game.world.unit(500f, 1200f, 0f, FAST, 16f, 0.6f, 1.05f);
		this.game.second = this.game.world.unit(500f, 1400f, 0f, FAST, 16f, 0.6f, 1.05f);
		this.game.world.order(this.game.slow, new AbilityPointTarget(3500f, 1000f));
		this.game.world.order(this.game.first, new AbilityPointTarget(3500f, 1200f));
		this.game.world.order(this.game.second, new AbilityPointTarget(3500f, 1400f));
		CGroupMove.linkMoving(Arrays.asList(this.game.slow, this.game.first, this.game.second), false);
		steps(20);
		assertEquals(SLOW, pace(this.game.first), 0.01f);
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.game.world.step();
		}
	}

	private static float pace(final CUnit unit) {
		return unit.getMoveBehavior().getGroup().limitSpeed(unit, unit.getSpeed());
	}

	/** The others go on at their own speed and take their places round the point. */
	private void theOthersArriveAtTheirOwnSpeed() {
		this.game.world.step();
		assertEquals(FAST, pace(this.game.first), 0.01f);
		assertEquals(FAST, pace(this.game.second), 0.01f);
		arrive(this.game, this.game.first, 1200f);
		arrive(this.game, this.game.second, 1400f);
	}

	private static void arrive(final Game game, final CUnit unit, final float slotY) {
		for (int i = 0; (i < 800) && game.world.isWalking(unit); i++) {
			game.world.step();
		}
		assertFalse(game.world.isWalking(unit));
		assertEquals(3500f, unit.getX(), 20f);
		assertEquals(slotY, unit.getY(), 20f);
	}

	@Test
	void theOthersGoOnWhenOneDies() {
		TestObjects.set(this.game.slow, "life", 0f);
		this.game.world.halt(this.game.slow);
		this.game.world.simulation.getWorldCollision().removeUnit(this.game.slow);
		theOthersArriveAtTheirOwnSpeed();
	}

	@Test
	void theOthersGoOnWhenOneIsRemovedFromTheGame() {
		TestObjects.set(this.game.slow, "removedFromGame", true);
		this.game.world.leave(this.game.slow);
		theOthersArriveAtTheirOwnSpeed();
	}

	/** Aboard a transport a unit keeps the order it had, but it does not walk. */
	@Test
	void theOthersGoOnWhenOneIsLoaded() {
		this.game.slow.setLoadedIn(this.game.world.unit(3000f, 3000f, 0f, 0, 16f, 0.6f, 1.05f));
		this.game.world.leave(this.game.slow);
		theOthersArriveAtTheirOwnSpeed();
	}

	@Test
	void theOthersGoOnWhileOneIsStunned() {
		final CBehavior walk = this.game.slow.getCurrentBehavior();
		WalkingWorld.setBehavior(this.game.slow, new CBehaviorStun(this.game.slow, false));
		assertEquals(FAST, pace(this.game.first), 0.01f);
		WalkingWorld.setBehavior(this.game.slow, walk);
		assertEquals(SLOW, pace(this.game.first), 0.01f);
	}

	@Test
	void theOthersGoOnWhenOneIsOrderedElsewhere() {
		this.game.world.order(this.game.slow, new AbilityPointTarget(300f, 300f));
		theOthersArriveAtTheirOwnSpeed();
	}

	/** Slowed, or in the form of a slower creature, a unit on the way sets the pace; rooted to the ground it does not. */
	@Test
	void theSpeedAUnitOnTheWayHasNowIsThePace() {
		TestObjects.set(this.game.second, "finalSpeed", 100);
		assertEquals(100f, pace(this.game.first), 0.01f);
		assertEquals(100f, pace(this.game.slow), 0.01f);
		TestObjects.set(TestObjects.get(this.game.second, "movement"), "moveDisabled", true);
		assertEquals(SLOW, pace(this.game.first), 0.01f);
	}

	@Test
	void aGroupSavedOnItsWayGoesOnAsTheOneThatWasNot() throws IOException {
		final Game loaded = saveAndLoad(this.game);
		for (final CUnit unit : Arrays.asList(loaded.slow, loaded.first, loaded.second)) {
			unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		}
		final CGroupMove group = loaded.first.getMoveBehavior().getGroup();
		assertSame(group, loaded.slow.getMoveBehavior().getGroup());
		assertSame(group, loaded.second.getMoveBehavior().getGroup());
		for (int i = 0; i < 800; i++) {
			this.game.world.step();
			loaded.world.step();
			for (final List<CUnit> pair : List.of(List.of(this.game.slow, loaded.slow),
					List.of(this.game.first, loaded.first), List.of(this.game.second, loaded.second))) {
				assertEquals(pair.get(0).getX(), pair.get(1).getX(), 0f, "step " + i);
				assertEquals(pair.get(0).getY(), pair.get(1).getY(), 0f, "step " + i);
			}
		}
		assertFalse(loaded.world.isWalking(loaded.slow));
		assertTrue(loaded.slow.getX() > 3400f);
	}

	private static Game saveAndLoad(final Game saved) throws IOException {
		final Rules rules = new Rules();
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(rules, bodies);
			writer.writeRoot(saved);
		}
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			return (Game) new SavedObjectGraph.Reader(rules, writer.finishTable(), bodies).readRoot();
		}
	}

	/** The map and what draws the game are not part of what is saved here. */
	private static final class Rules implements SavedObjectGraph.Rules {
		private final Map<String, Object> externals = new LinkedHashMap<>();

		@Override
		public String externalName(final Object object) {
			if (!(object instanceof PathingGrid) && !Proxy.isProxyClass(object.getClass())) {
				return null;
			}
			final String name = object.getClass().getName();
			this.externals.put(name, object);
			return name;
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
			return this.externals.get(name);
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}
}
