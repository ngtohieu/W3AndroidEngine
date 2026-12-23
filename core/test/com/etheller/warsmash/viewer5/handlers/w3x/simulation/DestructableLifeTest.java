package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TerrainSquares;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Trees, gates, bridges and blockers that scripts make, kill, restore and remove, with units in the way. */
class DestructableLifeTest extends SimulationTestWorld {
	private static final War3ID TREE = War3ID.fromString("LTlt");
	private static final War3ID GATE = War3ID.fromString("LTg1");
	private static final War3ID BRIDGE = War3ID.fromString("LT05");
	private static final War3ID BLOCKER = War3ID.fromString("YTpb");
	private static final War3ID[] ALL = { TREE, GATE, BRIDGE, BLOCKER };
	/** The gate, or the bridge, stands in the only gap of a wall from north to south. */
	private static final float WALL_X = 4096;
	private static final float GAP_Y = 4096;
	private static final int GAP = 8;

	/** What the triggers noted, in their order; the notes of a saved trigger go on in the loaded game. */
	private static final List<String> NOTES = new ArrayList<>();

	private static final class Note implements TriggerBooleanExpression {
		private final String text;
		private final CDestructable widget;

		private Note(final String text, final CDestructable widget) {
			this.text = text;
			this.widget = widget;
		}

		@Override
		public boolean evaluate(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
			NOTES.add(this.text + (this.widget.isDead() ? " dead" : " alive"));
			return false;
		}
	}

	@BeforeEach
	void moreTypes() {
		NOTES.clear();
		destructableType(TREE, CTargetType.TREE, 50, 230, closed(4, 4), null);
		// open, only its posts are left
		destructableType(GATE, CTargetType.DEBRIS, 500, 0, closed(GAP, 4), posts());
		// what is under a bridge is closed once it is gone
		destructableType(BRIDGE, CTargetType.BRIDGE, 500, 0, null, closed(GAP, 4));
		destructableType(BLOCKER, CTargetType.DEBRIS, 50, 0, closed(2, 2), null);
	}

	private static ArgbImage posts() {
		final int[] pixels = new int[GAP * 4];
		for (int row = 0; row < 4; row++) {
			pixels[row * GAP] = 0xFFFF00FF;
			pixels[(row * GAP) + (GAP - 1)] = 0xFFFF00FF;
		}
		return new ArgbImage(GAP, 4, pixels);
	}

	private short[] cells() {
		final short[] cells = new short[CELLS * CELLS];
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < CELLS; x++) {
				cells[(y * CELLS) + x] = this.grid.getCellPathing(x, y);
			}
		}
		return cells;
	}

	private int[] sightLevels() {
		final int size = CELLS / 4;
		final int[] levels = new int[size * size];
		for (int i = 0; i < levels.length; i++) {
			levels[i] = this.grid.getOccluderLevels(i % size, i / size);
		}
		return levels;
	}

	private int at(final CDestructable destructable) {
		return this.game.getDestructables().indexOf(destructable);
	}

	private void note(final CDestructable destructable, final String text) {
		final Trigger trigger = new Trigger();
		trigger.addCondition(new Note(text, destructable));
		destructable.addDeathEvent(this.game.getGlobalScope(), trigger);
	}

	private void on(final CDestructable destructable, final Runnable action) {
		final Trigger trigger = new Trigger();
		trigger.addCondition((globalScope, triggerScope) -> {
			action.run();
			return false;
		});
		destructable.addDeathEvent(this.game.getGlobalScope(), trigger);
	}

	/** After any order of kills, restores and removals the cells are those of a map that only ever had what is left. */
	@Test
	void theCellsAreAsIfNothingElseHadBeen() throws IOException {
		final Random random = new Random(3);
		final List<CDestructable> standing = new ArrayList<>();
		for (int step = 0; step < 600; step++) {
			final CDestructable one = standing.isEmpty() ? null : standing.get(random.nextInt(standing.size()));
			switch (one == null ? 0 : random.nextInt(8)) {
			case 0:
			case 1:
				standing.add(destructable(ALL[random.nextInt(ALL.length)], 3000 + (random.nextInt(14) * 64),
						3000 + (random.nextInt(14) * 64)));
				break;
			case 2:
			case 3:
				one.setLife(this.game, 0);
				break;
			case 4:
				one.setLife(this.game, 1 + random.nextInt(900));
				break;
			case 5:
				one.setOccluderHeight(random.nextInt(4) * 128);
				break;
			case 6:
				one.setMaxLife(this.game, 10 + random.nextInt(500));
				break;
			default:
				this.game.removeDestructable(one);
				if (random.nextBoolean()) {
					one.setLife(this.game, 20);
				}
				standing.remove(one);
				break;
			}
			if (random.nextInt(3) == 0) {
				run(1);
				if (random.nextInt(20) == 0) {
					final List<Integer> places = new ArrayList<>();
					standing.forEach((destructable) -> places.add(at(destructable)));
					saveAndLoad();
					standing.clear();
					places.forEach((place) -> standing.add(this.game.getDestructables().get(place)));
				}
				assertCells(standing, "step " + step);
			}
		}
	}

	private void assertCells(final List<CDestructable> standing, final String when) throws IOException {
		final PathingGrid played = this.grid;
		final short[] cells = cells();
		final int[] levels = sightLevels();
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		for (final CDestructable destructable : standing) {
			final CDestructableType type = destructable.getDestType();
			final var texture = destructable.isDead() ? type.getPathingDeathPixelMap() : type.getPathingPixelMap();
			if (texture != null) {
				final RemovablePathingMapInstance instance = this.grid.createRemovablePathingOverlayTexture(
						destructable.getX(), destructable.getY(), 270, texture);
				instance.add();
				if (!destructable.isDead()) {
					instance.setOccludesAtCentre(true);
					instance.setOccluderHeight(destructable.getOccluderHeight());
				}
			}
		}
		final short[] fresh = cells();
		final int[] freshLevels = sightLevels();
		this.grid = played;
		for (int i = 0; i < cells.length; i++) {
			final int cell = i;
			// whether a cell blocks sight at all is only asked together with the levels
			assertEquals(fresh[i] & ~PathingFlags.BLOCKVISION, cells[i] & ~PathingFlags.BLOCKVISION,
					() -> when + ", cell " + (cell % CELLS) + "," + (cell / CELLS));
		}
		assertArrayEquals(freshLevels, levels, when);
	}

	@Test
	void eachDeathIsToldOnceAndInOrder() throws IOException {
		final CDestructable tree = destructable(TREE, 3000, 3000);
		final CDestructable gate = destructable(GATE, 3400, 3000);
		note(tree, "tree 1");
		note(tree, "tree 2");
		note(gate, "gate");
		tree.setLife(this.game, 0);
		assertEquals(List.of("tree 1 dead", "tree 2 dead"), NOTES);
		tree.setLife(this.game, 0);
		tree.setLife(this.game, -5);
		tree.setMaxLife(this.game, 70);
		assertEquals(2, NOTES.size());
		tree.setLife(this.game, 50);
		run(1);
		final int treeAt = at(tree);
		final int gateAt = at(gate);
		saveAndLoad();
		final CDestructable loadedTree = this.game.getDestructables().get(treeAt);
		final CDestructable loadedGate = this.game.getDestructables().get(gateAt);
		loadedGate.setLife(this.game, 0);
		loadedTree.setLife(this.game, 0);
		assertEquals(List.of("tree 1 dead", "tree 2 dead", "gate dead", "tree 1 dead", "tree 2 dead"), NOTES);
		// removing a living one kills it first, a dead one tells of its death again (measured)
		NOTES.clear();
		loadedGate.setLife(this.game, 10);
		this.game.removeDestructable(loadedGate);
		this.game.removeDestructable(loadedGate);
		this.game.removeDestructable(loadedTree);
		run(2);
		this.game.removeDestructable(loadedTree);
		assertEquals(List.of("gate dead", "tree 1 dead", "tree 2 dead"), NOTES);
	}

	/** Saved between the script's removal and the end of the next step, when it takes place. */
	@Test
	void aRemovalThatWaitsInASaveIsNotDoneTwice() throws IOException {
		final CDestructable gate = destructable(GATE, 3000, 3000);
		note(gate, "gate");
		final int place = at(gate);
		this.game.removeDestructable(gate);
		saveAndLoad();
		final CDestructable loaded = this.game.getDestructables().get(place);
		this.game.removeDestructable(loaded);
		assertEquals(List.of("gate dead"), NOTES);
		run(2);
		assertTrue(loaded.isRemovedFromGame());
		// its id is free once, not for two at a time
		assertFalse(destructable(TREE, 3000, 3000).getHandleId() == destructable(TREE, 3400, 3000).getHandleId());
	}

	/** What the search for paths keeps of the map is that of a search made anew after every change. */
	@Test
	void theSearchForPathsKnowsAtOnce() {
		final Random random = new Random(5);
		final List<TerrainSquares> kept = new ArrayList<>();
		for (final PathingGrid.MovementType movementType : PathingGrid.MovementType.values()) {
			kept.add(new TerrainSquares(this.grid, movementType, false));
			kept.add(new TerrainSquares(this.grid, movementType, true));
		}
		final List<CDestructable> made = new ArrayList<>();
		for (int step = 0; step < 150; step++) {
			for (int changes = random.nextInt(step % 25 == 0 ? 60 : 4); changes >= 0; changes--) {
				if (made.isEmpty() || (random.nextInt(3) == 0)) {
					made.add(destructable(ALL[random.nextInt(ALL.length)], 3000 + (random.nextInt(14) * 64),
							3000 + (random.nextInt(14) * 64)));
				}
				else {
					final CDestructable one = made.get(random.nextInt(made.size()));
					if (random.nextInt(4) == 0) {
						this.game.removeDestructable(one);
						made.remove(one);
					}
					else {
						one.setLife(this.game, one.isDead() ? 40 : 0);
					}
				}
			}
			for (int i = 0; i < kept.size(); i++) {
				kept.get(i).refresh();
				final TerrainSquares fresh = new TerrainSquares(this.grid,
						PathingGrid.MovementType.values()[i / 2], (i % 2) == 1);
				assertArrayEquals((byte[]) TestObjects.get(fresh, "sizes"),
						(byte[]) TestObjects.get(kept.get(i), "sizes"), "step " + step + ", search " + i);
			}
			if (random.nextInt(4) == 0) {
				run(1);
			}
		}
	}

	/** The usual trigger that clears away what died. */
	@Test
	void aDeathTriggerThatRemovesWhatDiedRunsNoMoreThanForTheTwoDeathEvents() {
		for (final boolean removed : new boolean[] { false, true }) {
			final short[] before = cells();
			final CDestructable tree = destructable(TREE, 3000, 3000);
			final int[] runs = new int[1];
			on(tree, () -> {
				assertTrue(++runs[0] < 10, "the trigger sets itself off");
				this.game.removeDestructable(tree);
			});
			if (removed) {
				this.game.removeDestructable(tree);
			}
			else {
				tree.setLife(this.game, 0);
			}
			// killed: its death, and the event of removing a dead one
			assertEquals(removed ? 1 : 2, runs[0]);
			run(1);
			assertTrue(tree.isRemovedFromGame());
			assertArrayEquals(before, cells());
			run(1);
		}
	}

	/** A trigger that lets what died stand again at once. */
	@Test
	void aDeathTriggerThatRestoresWhatDiedLeavesItStanding() {
		final CDestructable gate = destructable(GATE, 3000, 3000);
		final short[] standing = cells();
		on(gate, () -> gate.setLife(this.game, 500));
		gate.setLife(this.game, 0);
		run(1);
		assertEquals(500, gate.getLife());
		assertArrayEquals(standing, cells());
	}

	private void wall() {
		final int x = this.grid.getCellX(WALL_X);
		final int y = this.grid.getCellY(GAP_Y);
		trees(x - 2, 0, x + 1, y - (GAP / 2) - 1);
		trees(x - 2, y + (GAP / 2), x + 1, CELLS - 1);
	}

	private void sendAcross(final List<CUnit> units) {
		for (final CUnit unit : units) {
			unit.order(this.game, OrderIds.move, new AbilityPointTarget(WALL_X + 800, GAP_Y));
		}
	}

	private List<CUnit> soldiers(final float x) {
		final List<CUnit> soldiers = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			soldiers.add(create(WISP, OWNER, x, GAP_Y + ((i - 1) * 60)));
		}
		run(1);
		return soldiers;
	}

	private int across(final List<CUnit> units) {
		int across = 0;
		for (final CUnit unit : units) {
			across += unit.getX() > (WALL_X + 80) ? 1 : 0;
		}
		return across;
	}

	private boolean standsFree(final CUnit unit) {
		return this.grid.isPathable(unit.getX(), unit.getY(), PathingGrid.PathingType.WALKABLE);
	}

	/** The gate (closed while it lives) or the bridge (closed once it is dead) shuts and opens while they walk. */
	private void shutsAndOpens(final War3ID type, final Consumer<CDestructable> shut, final Consumer<CDestructable> open)
			throws IOException {
		for (int steps = 1; steps < (7 * SECOND); steps += 6) {
			for (final boolean loaded : new boolean[] { false, true }) {
				makeGame();
				wall();
				CDestructable way = this.game.createDestructable(type, WALL_X, GAP_Y, 0, 1, 0);
				open.accept(way);
				List<CUnit> soldiers = soldiers(WALL_X - 600);
				sendAcross(soldiers);
				run(steps);
				shut.accept(way);
				final int across = across(soldiers);
				final String when = type + " after " + steps + (loaded ? ", loaded" : "");
				if (loaded) {
					run(1);
					final List<Integer> ids = new ArrayList<>();
					soldiers.forEach((soldier) -> ids.add(soldier.getHandleId()));
					saveAndLoad();
					way = this.game.getDestructables().get(0);
					soldiers = new ArrayList<>();
					for (final int id : ids) {
						soldiers.add(this.game.getUnit(id));
					}
				}
				// no new one comes through what is shut; who stood in it may leave to either side
				final List<CUnit> before = new ArrayList<>();
				for (final CUnit soldier : soldiers) {
					if (soldier.getX() < (WALL_X - 100)) {
						before.add(soldier);
					}
				}
				run(12 * SECOND);
				assertEquals(0, across(before), when);
				assertTrue(across(soldiers) >= across, when);
				open.accept(way);
				run(1);
				sendAcross(soldiers);
				run(12 * SECOND);
				assertEquals(3, across(soldiers), when + ": " + describe(soldiers));
				for (final CUnit soldier : soldiers) {
					assertTrue(standsFree(soldier), when);
				}
			}
		}
	}

	@Test
	void aGateShutsAndOpensWithUnitsInTheWay() throws IOException {
		shutsAndOpens(GATE, (gate) -> gate.setLife(this.game, 500), (gate) -> gate.setLife(this.game, 0));
	}

	@Test
	void aBridgeFallsUnderUnitsAndStandsAgain() throws IOException {
		shutsAndOpens(BRIDGE, (bridge) -> bridge.setLife(this.game, 0), (bridge) -> bridge.setLife(this.game, 500));
	}

	/** Who stands where a blocker is made or a gate shuts can walk away. */
	@Test
	void whoStandsInABlockerWalksOut() throws IOException {
		for (final War3ID type : new War3ID[] { BLOCKER, GATE, TREE }) {
			for (final boolean loaded : new boolean[] { false, true }) {
				makeGame();
				CUnit unit = create(WISP, OWNER, 3000, 3000);
				run(1);
				final CDestructable blocker = destructable(type, 3008, 3008);
				run(SECOND);
				if (loaded) {
					saveAndLoad();
					unit = this.game.getUnit(unit.getHandleId());
				}
				assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(3600, 3000)));
				run(6 * SECOND);
				assertEquals(3600, unit.getX(), 40, type + (loaded ? ", loaded" : ""));
				this.game.removeDestructable(this.game.getDestructables().get(0));
				run(1);
				assertFalse(blocker.isDead() && !loaded && !blocker.isRemovedFromGame());
				for (final short cell : cells()) {
					assertEquals(0, cell);
				}
			}
		}
	}

	private boolean hallFits(final float x, final float y) {
		return this.grid.checkPathingTexture(x, y, 270, this.types.get(HALL).getBuildingPathingPixelMap(),
				EnumSet.of(CBuildingPathingType.UNBUILDABLE), EnumSet.noneOf(CBuildingPathingType.class),
				this.game.getWorldCollision(), null);
	}

	@Test
	void aBuildingPlaceIsTakenAndFreeAgain() {
		assertTrue(hallFits(3072, 3072));
		final CDestructable blocker = destructable(BLOCKER, 3072, 3072);
		assertFalse(hallFits(3072, 3072));
		blocker.setLife(this.game, 0);
		assertTrue(hallFits(3072, 3072));
		blocker.setLife(this.game, 5);
		assertFalse(hallFits(3072, 3072));
		this.game.removeDestructable(blocker);
		run(1);
		assertTrue(hallFits(3072, 3072));
	}

	/** Who keeps up with the map is told of one change for each, not of one more for the sight over it. */
	@Test
	void aTreeThatFallsOrStandsUpChangesItsCellsOnce() {
		final CDestructable tree = destructable(TREE, 3000, 3000);
		final int[] changes = new int[16];
		for (final float life : new float[] { 0, 50, 0, 50 }) {
			final int version = this.grid.getOverlayVersion();
			tree.setLife(this.game, life);
			assertEquals(1, this.grid.collectOverlayChanges(version, changes), "life " + life);
		}
	}

	/** Few or many that fall before the map is read again leave the same cells. */
	@Test
	void manyThatFallAtOnceLeaveTheCellsOfTheOthers() throws IOException {
		for (final int count : new int[] { 1, 16, 17, 32, 33, 127, 128, 129, 200 }) {
			for (final boolean loaded : new boolean[] { false, true }) {
				makeGame();
				final List<CDestructable> all = new ArrayList<>();
				for (int i = 0; i < 225; i++) {
					// some cells are closed by two of them
					all.add(destructable(ALL[i % ALL.length], 2500 + ((i % 15) * 96), 2500 + ((i / 15) * 96)));
				}
				cells();
				for (int i = 0; i < count; i++) {
					all.get((i * 7) % all.size()).setLife(this.game, 0);
				}
				if (loaded) {
					saveAndLoad();
					all.clear();
					all.addAll(this.game.getDestructables());
				}
				assertCells(all, count + (loaded ? " fallen, loaded" : " fallen"));
			}
		}
	}

	/** Infinity less infinity, in both of the signs it can carry, and the infinities themselves. */
	@Test
	void damageThatIsNoNumberIsNoDamageAndTheNextHitCounts() {
		final CGenericDamageFlags flags = new CGenericDamageFlags(true, false);
		for (final float none : new float[] { Float.intBitsToFloat(0x7fc00000), Float.intBitsToFloat(0xffc00000) }) {
			final CDestructable tree = destructable(TREE, 3000, 3000);
			final float life = tree.getLife();
			assertEquals(0, tree.damage(this.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null, none));
			tree.damage(this.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null, Float.POSITIVE_INFINITY,
					Float.NEGATIVE_INFINITY);
			assertEquals(life, tree.getLife());
			tree.damage(this.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null, life - 1);
			assertEquals(1, tree.getLife());
			tree.damage(this.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null, Float.POSITIVE_INFINITY);
			assertTrue(tree.isDead());
			this.game.removeDestructable(tree);
		}
	}
}
