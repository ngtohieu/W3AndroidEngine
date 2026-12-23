package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * The life of a camp from its first hit until all are home again. Each story is played once through and once for each of
 * many moments with a save there: from then on the loaded game must do the same as the one that was not saved.
 */
class CreepCampLifeTest extends SimulationTestWorld {
	private static final War3ID ARCHER = War3ID.fromString("earc");
	private static final War3ID RUNNER = War3ID.fromString("hrun");
	private static final float CAMP_X = 4096;
	private static final float CAMP_Y = 4096;
	private static final int SAVE_EVERY = 37;
	private static final int COMPARED = 60 * SECOND;

	/** What happens in which step, whichever of the two games plays it. */
	private final TreeMap<Integer, Runnable> story = new TreeMap<>();
	private final List<Integer> made = new ArrayList<>();
	private int played;

	@BeforeEach
	void moreTypes() {
		type(ARCHER, false, 2, 600, 600);
		TestObjects.set(type(RUNNER, false, 1, 0, 0), "speed", 300);
	}

	private void begin(final boolean day) throws IOException {
		makeGame();
		TestObjects.set(this.game.getGameplayConstants(), "creepCallForHelp", 600f);
		TestObjects.set(this.game.getGameplayConstants(), "callForHelp", 600f);
		TestObjects.set(this.game.getGameplayConstants(), "grantNormalXp", new int[20]);
		this.story.clear();
		this.made.clear();
		this.played = 0;
		setDay(day);
	}

	private void at(final double seconds, final Runnable event) {
		this.story.merge((int) (seconds * SECOND), event, (first, second) -> () -> {
			first.run();
			second.run();
		});
	}

	private void play(final int step) {
		final Runnable event = this.story.get(step);
		if (event != null) {
			event.run();
		}
		this.game.update();
	}

	@Override
	CUnit create(final War3ID type, final int owner, final float x, final float y) {
		final CUnit unit = super.create(type, owner, x, y);
		this.made.add(unit.getHandleId());
		return unit;
	}

	/** The one of the game that plays now, by the order in which the story made them. */
	private CUnit unit(final int index) {
		return this.game.getUnit(this.made.get(index));
	}

	private void camp(final float x, final float y) {
		create(GNOLL, CREEPS, x, y);
		create(GNOLL, CREEPS, x + 80, y);
		create(MURLOC, CREEPS, x, y + 80);
	}

	private void walk(final CUnit unit, final float x, final float y) {
		unit.order(this.game, OrderIds.move, new AbilityPointTarget(x, y));
	}

	private void hit(final CUnit victim, final CUnit source, final float damage) {
		victim.damage(this.game, source, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL,
				null, damage);
	}

	private static List<String> state(final CSimulation game) {
		final List<String> state = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			final CBehavior behavior = unit.getCurrentBehavior();
			final CUnit target = unit.getAttackBehavior() == null ? null : targetOf(unit);
			state.add(unit.getHandleId() + " of " + unit.getPlayerIndex() + " at " + unit.getX() + "," + unit.getY() + " to "
					+ unit.getFacing() + " life " + unit.getLife() + " "
					+ (behavior == null ? "nothing" : behavior.getClass().getSimpleName())
					+ (target == null ? "" : " on " + target.getHandleId()) + " return " + unit.aggro.guardReturn
					+ (unit.isNaturallyAsleep() ? " asleep" : ""));
		}
		return state;
	}

	private interface Story {
		void tell() throws IOException;
	}

	/** Plays the story with a save at each moment of its first part, and leaves the world as the story ends. */
	private void playWithSaves(final Story told, final int seconds) throws IOException {
		final int length = seconds * SECOND;
		for (int saved = 1; saved < length; saved += SAVE_EVERY) {
			told.tell();
			while (this.played < saved) {
				play(this.played++);
			}
			final CSimulation unsaved = this.game;
			saveAndLoad();
			final CSimulation loaded = this.game;
			for (int i = 0; i < COMPARED; i++, this.played++) {
				this.game = unsaved;
				this.grid = unsaved.getPathingGrid();
				play(this.played);
				final List<String> expected = state(unsaved);
				this.game = loaded;
				this.grid = loaded.getPathingGrid();
				play(this.played);
				assertEquals(expected, state(loaded), "saved in step " + saved + ", step " + this.played);
			}
		}
		told.tell();
		while (this.played < (length + COMPARED)) {
			play(this.played++);
		}
	}

	private void assertAllHome() {
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.isGuarding() && !unit.isDead()) {
				assertTrue(CUnitAggro.distanceFromGuardSpot(unit) <= 50, state(this.game).toString());
				assertTrue(unit.isIdleForAttack() || unit.isNaturallyAsleep(), state(this.game).toString());
			}
		}
	}

	@Test
	void hitFromTheEdgeOfItsReach() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(ARCHER, OWNER, CAMP_X - 680, CAMP_Y);
			at(1, () -> unit(3).order(this.game, OrderIds.attack, unit(0)));
			at(8, () -> walk(unit(3), 300, 300));
		}, 25);
		assertAllHome();
	}

	@Test
	void ledAwayBeyondTheGuardDistance() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 200, CAMP_Y);
			at(0.5, () -> walk(unit(3), 200, CAMP_Y));
			for (int i = 1; i < 9; i++) {
				at(i, () -> hit(unit(1), unit(3), 1));
			}
		}, 30);
		assertAllHome();
	}

	@Test
	void calledByTheNeighbours() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			camp(CAMP_X + 550, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 300, CAMP_Y);
			at(1, () -> hit(unit(0), unit(6), 5));
			at(2, () -> walk(unit(6), 200, 1000));
		}, 25);
		assertAllHome();
	}

	@Test
	void asleepAtNight() throws IOException {
		playWithSaves(() -> {
			begin(false);
			camp(CAMP_X, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 700, CAMP_Y);
			at(3, () -> hit(unit(0), unit(3), 5));
			at(3.5, () -> walk(unit(3), 200, 1000));
			at(18, () -> hit(unit(1), unit(3), 5));
		}, 30);
		assertAllHome();
		assertTrue(unit(0).isNaturallyAsleep() && unit(1).isNaturallyAsleep() && unit(2).isNaturallyAsleep());
	}

	@Test
	void oneIsKilledFarFromHome() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 200, CAMP_Y);
			at(0.5, () -> walk(unit(3), 200, CAMP_Y));
			at(1, () -> hit(unit(1), unit(3), 1));
			at(4, () -> hit(unit(0), unit(3), 5000));
			at(5, () -> this.game.removeUnit(unit(3)));
		}, 25);
		assertAllHome();
	}

	@Test
	void givenAndTakenByAScript() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 200, CAMP_Y);
			create(GNOLL, OWNER + 1, CAMP_X + 1500, CAMP_Y);
			at(0.5, () -> walk(unit(3), 200, CAMP_Y));
			at(1, () -> hit(unit(1), unit(3), 1));
			// the first of the camp, in the middle of the chase
			at(3, () -> unit(0).setPlayerIndex(this.game, OWNER, true));
			at(8, () -> unit(4).setPlayerIndex(this.game, CREEPS, true));
			at(14, () -> unit(0).setPlayerIndex(this.game, CREEPS, true));
			at(17, () -> hit(unit(0), unit(3), 1));
		}, 30);
		// Where another stands in its way a creep may end its walk home before its place.
		for (final CUnit unit : this.game.getUnits()) {
			assertTrue(unit.isIdleForAttack(), state(this.game).toString());
		}
	}

	private void wall(final int half) {
		final int x = this.grid.getCellX(CAMP_X - 300);
		final int y = this.grid.getCellY(CAMP_Y);
		trees(x, y - half, x + 1, y + half);
	}

	@Test
	void cutOffByTreesOnTheWayBack() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 200, CAMP_Y);
			at(0.5, () -> walk(unit(3), 200, CAMP_Y));
			at(1, () -> hit(unit(1), unit(3), 1));
			at(5, () -> wall(20));
			at(6, () -> this.game.removeUnit(unit(3)));
		}, 25);
		assertAllHome();
	}

	@Test
	void cutOffByABuildingOnItsPlace() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(RUNNER, OWNER, CAMP_X - 200, CAMP_Y);
			at(0.5, () -> walk(unit(3), 200, CAMP_Y));
			at(1, () -> hit(unit(1), unit(3), 1));
			at(6, () -> this.game.removeUnit(unit(3)));
			at(6, () -> create(HALL, CREEPS, CAMP_X, CAMP_Y));
		}, 25);
		// the hall stands on the place of one of them
		for (final CUnit unit : this.game.getUnits()) {
			assertTrue(unit.isBuilding() || unit.isIdleForAttack(), state(this.game).toString());
		}
	}

	@Test
	void shutInByTrees() throws IOException {
		playWithSaves(() -> {
			begin(true);
			camp(CAMP_X, CAMP_Y);
			create(ARCHER, OWNER, CAMP_X - 580, CAMP_Y);
			at(0.1, () -> {
				final int x = this.grid.getCellX(CAMP_X);
				final int y = this.grid.getCellY(CAMP_Y);
				for (int i = -10; i <= 10; i++) {
					for (final int side : new int[] { -10, 10 }) {
						this.grid.setCellPathing(x + i, y + side, PathingFlags.UNWALKABLE);
						this.grid.setCellPathing(x + side, y + i, PathingFlags.UNWALKABLE);
					}
				}
			});
			at(1, () -> unit(3).order(this.game, OrderIds.attack, unit(0)));
			at(12, () -> this.game.removeUnit(unit(3)));
		}, 25);
		assertAllHome();
	}
}
