package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Modifier;
import java.lang.reflect.Field;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Which gold mine the computer player expands to, who stands in its way, and which expansion of an opponent it finds. */
class ExpansionChoiceTest {
	private static final int US = 1;
	private static final int FOE = 2;
	private static final int OTHER_FOE = 3;
	private static final int CREEPS = GameDataConstants.current().getMaxPlayers() - 4;
	private static final int WIDTH = 800;
	private static final int HEIGHT = 100;
	/** Where the town stands, on a row of the map along which the mines lie. */
	private static final float HOME = 1616f;

	/** A unit that stands where it is. */
	private static final class Thing extends CUnit {
		private boolean safe;

		Thing() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean isInvulnerable() {
			return this.safe;
		}

		@Override
		public boolean isGuarding() {
			return false;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final List<CUnit> units = new ArrayList<>();
	private PathingGrid grid;
	private int searches;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = WIDTH;
		wpm.getSize()[1] = HEIGHT;
		wpm.setPathing(new short[WIDTH * HEIGHT]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "gameData", GameDataConstants.current());
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < GameDataConstants.current().getMaxPlayers(); i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[GameDataConstants.current().getMaxPlayers()];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "slotState", CPlayerSlotState.PLAYING);
			TestObjects.set(player, "mapControl", CMapControl.COMPUTER);
			TestObjects.set(player, "startLocation", new float[] { 0, 0 });
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "player", players.get(US));
		TestObjects.set(this.ai, "playerIndex", US);
		TestObjects.set(this.ai, "towns", new ArrayList<AITown>());
		TestObjects.set(this.ai, "buildJobs", new ArrayList<AIBuildJob>());
		TestObjects.set(this.ai, "attackCaptain", new AICaptain());
		this.ai.ticks = 1000;
		this.ai.attackCaptain.setHome(HOME, HOME);
		this.ai.towns.add(new AITown(0, HOME, HOME, mine(0, 5000)));
	}

	private Thing unit(final int player, final float away, final CAbility... abilities) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "level", 2);
		final Thing unit = TestObjects.allocate(Thing.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "playerIndex", player);
		TestObjects.set(unit, "abilities", new ArrayList<>(List.of(abilities)));
		TestObjects.set(unit, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(unit, "x", HOME + away);
		TestObjects.set(unit, "y", HOME);
		this.units.add(unit);
		return unit;
	}

	private Thing hall(final int player, final float away) {
		final Thing hall = unit(player, away);
		hall.getClassifications().add(CUnitClassification.TOWNHALL);
		TestObjects.set(hall, "structure", true);
		return hall;
	}

	private Thing mine(final float away, final int gold) {
		final CAbilityGoldMine ability = TestObjects.allocate(CAbilityGoldMine.class);
		ability.setGold(gold);
		final Thing mine = unit(CREEPS + 3, away, ability);
		TestObjects.set(mine, "startTypeLastIndex", new int[1]);
		return mine;
	}

	/** Cliffs across the whole row, or up to the last cells of it. */
	private void wall(final float away, final int openRows) {
		final int cellX = this.grid.getCellX(HOME + away);
		for (int y = 0; y < (HEIGHT - openRows); y++) {
			for (int x = cellX; x < (cellX + 3); x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNWALKABLE);
			}
		}
	}

	/** The mine the next town is to be at. */
	private CUnit chosen() {
		final int id = this.ai.getNextExpansion();
		assertEquals(id == -1, this.ai.pendingExpansion == null);
		return id == -1 ? null : this.ai.pendingExpansion.getMine();
	}

	private CUnit chosenAnew() {
		this.ai.pendingExpansion = null;
		return chosen();
	}

	@Test
	void theNearestMineIsTaken() {
		mine(8000, 5000);
		final CUnit near = mine(4000, 5000);
		mine(4000, 5000);
		assertSame(near, chosen(), "the first of two equal ones");
		assertEquals(1, this.ai.getNextExpansion());
	}

	@Test
	void aMineWithASoldierOfAnOpponentBesideItWaits() {
		final CUnit near = mine(4000, 5000);
		final CUnit far = mine(8000, 5000);
		final CUnit soldier = unit(FOE, 4000 + 1400);
		assertSame(far, chosen());
		TestObjects.set(soldier, "x", HOME + 4000 + 1600);
		assertSame(near, chosenAnew());
		TestObjects.set(soldier, "x", HOME + 6000);
		unit(FOE, 7500);
		unit(FOE, 4500);
		assertSame(near, chosenAnew(), "with one by either the nearest again");
	}

	@Test
	void creepsKeepNoMineFromBeingChosen() {
		final CUnit near = mine(4000, 5000);
		mine(8000, 5000);
		unit(CREEPS, 4100);
		assertSame(near, chosen());
	}

	@Test
	void aMineAlmostEmptyIsNoneToExpandTo() {
		mine(4000, 500);
		mine(4000, 600);
		assertNull(chosen());
		final CUnit enough = mine(8000, 601);
		assertSame(enough, chosen());
	}

	@Test
	void theWalkCountsNotTheStraightDistance() {
		final CUnit behindWall = mine(4000, 5000);
		final CUnit open = mine(-1000, 5000);
		TestObjects.set(open, "y", HOME + 1500);
		wall(3000, 5);
		assertSame(open, chosen());
		TestObjects.set(open, "abilities", new ArrayList<CAbility>());
		assertSame(behindWall, chosenAnew());
	}

	@Test
	void aCaptainPostedFarOffDoesNotMoveTheTown() {
		final CUnit near = mine(4000, 5000);
		final CUnit far = mine(8000, 5000);
		this.ai.attackCaptain.setHome(HOME + 9000, HOME);
		assertSame(near, chosen());
		far.setGold(0);
		assertSame(near, chosenAnew());
	}

	@Test
	void aMineNoWayLeadsToIsTheLastChoice() {
		final CUnit cutOff = mine(4000, 5000);
		final CUnit watched = mine(2500, 5000);
		unit(FOE, 2000);
		wall(3000, 0);
		assertSame(watched, chosen());
		TestObjects.set(watched, "abilities", new ArrayList<CAbility>());
		mine(8000, 5000);
		assertSame(cutOff, chosenAnew());
	}

	@Test
	void aMineWithGroundOnTheFarSideOnlyIsWalkedTo() {
		final CUnit mine = mine(4000, 5000);
		final CUnit cutOff = mine(3000, 5000);
		final int left = this.grid.getCellX(HOME + 3000) - 12;
		for (int y = 20; y < 80; y++) {
			for (int x = left; x < (left + 24); x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNWALKABLE);
			}
		}
		// The mine's own footprint, with trees up to its near side.
		final int cell = this.grid.getCellX(HOME + 4000);
		final int row = this.grid.getCellY(HOME);
		for (int y = row - 14; y < (row + 14); y++) {
			for (int x = cell - 14; x < (cell + 8); x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNWALKABLE);
			}
		}
		assertSame(mine, chosen());
		TestObjects.set(mine, "abilities", new ArrayList<CAbility>());
		assertSame(cutOff, chosenAnew());
	}

	@Test
	void aSettledMineIsOut() {
		mine(8000, 5000);
		mine(4000, 5000);
		final CUnit far = mine(12000, 5000);
		hall(FOE, 8000 + 1100);
		hall(US, 4000 - 1100);
		assertSame(far, chosen());
		unit(FOE, 12000, TestObjects.allocate(CAbilityBlightedGoldMine.class));
		assertNull(chosenAnew());
	}

	@Test
	void aMineTooFarOffOrMadeLaterIsOut() {
		mine(20100, 5000);
		final CUnit made = mine(4000, 5000);
		TestObjects.set(made, "startTypeLastIndex", null);
		assertNull(chosen());
		final CUnit inRange = mine(19900, 5000);
		assertSame(inRange, chosen());
	}

	@Test
	void theAnswerStandsForTenSeconds() {
		final CUnit near = mine(4000, 5000);
		final CUnit far = mine(8000, 5000);
		assertSame(near, chosen());
		unit(FOE, 4000);
		this.ai.ticks += 199;
		assertSame(near, chosen());
		this.ai.ticks += 1;
		assertSame(far, chosen());

		final CUnit nearest = mine(3000, 5000);
		assertSame(far, chosen());
		near.setGold(600);
		far.setGold(600);
		assertSame(nearest, chosen(), "at once when its gold runs out");
	}

	@Test
	void theTownStaysTheSameWhileItsBuilderIsOnTheWay() {
		final CUnit near = mine(4000, 5000);
		final CUnit far = mine(8000, 5000);
		assertSame(near, chosen());
		final int town = this.ai.getNextExpansion();
		this.ai.buildJobs.add(new AIBuildJob(unit(US, 1000), null, 0, 0, town, 0));
		unit(FOE, 4000);
		this.ai.ticks += 400;
		near.setGold(600);
		assertSame(near, chosen());
		assertEquals(town, this.ai.getNextExpansion());
		this.ai.buildJobs.clear();
		assertSame(far, chosen(), "free again without the builder");
	}

	/** The foe as found on a map where the units stand where they are now. */
	private CUnit foe() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, 16384, 16384), 64f);
		for (final CUnit unit : this.units) {
			TestObjects.set(unit.getUnitType(), "movementType", MovementType.FOOT);
			giveStates(unit);
			// Each search has a map of its own.
			unit.setCollisionRectangle(null);
			collision.addUnit(unit);
		}
		// The units remember the number of the last search that found them.
		this.searches += 1000;
		TestObjects.set(collision, "enumStampCounter", this.searches);
		TestObjects.set(this.game, "worldCollision", collision);
		return this.ai.getExpansionFoe();
	}

	/** Gives an allocated unit the empty state objects its constructor would have made. */
	private static void giveStates(final CUnit unit) {
		for (final Field field : CUnit.class.getDeclaredFields()) {
			if (field.getType().getSimpleName().endsWith("State") && !field.getType().isEnum()
					&& !Modifier.isStatic(field.getModifiers()) && (TestObjects.get(unit, field.getName()) == null)) {
				TestObjects.set(unit, field.getName(), TestObjects.allocate(field.getType()));
			}
		}
	}

	@Test
	void theFoeIsTheFirstEnemyFoundByTheMine() {
		assertNull(foe());
		mine(4000, 5000);
		assertNull(foe());
		unit(US, 4000);
		unit(CREEPS, 4000 + 1600);
		final Thing first = unit(CREEPS, 4000 + 1200);
		final CUnit second = unit(CREEPS, 4100);
		TestObjects.set(second.getUnitType(), "level", 9);
		// A search of the place takes a row from the west: the younger unit comes first.
		assertSame(second, foe());
		((Thing) second).safe = true;
		assertSame(first, foe());
	}

	@Test
	void aCreepRightAtTheLimitCounts() {
		mine(4000, 5000);
		final Thing creep = unit(CREEPS, 4000 + 1501);
		assertNull(foe());
		TestObjects.set(creep, "x", HOME + 4000 + 1500);
		assertSame(creep, foe());
	}

	@Test
	void anOpponentWithOneHallHasNoExpansion() {
		hall(FOE, 16000);
		hall(OTHER_FOE, 12000);
		hall(US, 3000);
		assertNull(this.ai.getEnemyExpansion());
		final CUnit second = hall(FOE, 14000);
		assertSame(second, this.ai.getEnemyExpansion());
		TestObjects.set(second, "life", 0f);
		assertNull(this.ai.getEnemyExpansion());
	}

	@Test
	void theExpansionOfAnOpponentIsTheNearestToWalkTo() {
		final CUnit cutOff = hall(FOE, 8000);
		final CUnit near = hall(FOE, 4000);
		assertSame(near, this.ai.getEnemyExpansion());
		wall(6000, 0);
		TestObjects.set(near, "life", 0f);
		hall(FOE, 9000);
		this.ai.walking = null;
		assertNull(this.ai.getEnemyExpansion());
		TestObjects.set(cutOff, "x", HOME + 5000);
		assertSame(cutOff, this.ai.getEnemyExpansion());
	}
}
