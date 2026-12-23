package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/** What becomes of the workers when their tree, their hall or their load changes, wherever they are at that moment. */
class TreeLifeTest extends SimulationTestWorld {
	private static final War3ID TREE = War3ID.fromString("LTlt");
	private static final War3ID MILL = War3ID.fromString("hlum");
	private static final War3ID PEON = War3ID.fromString("opeo");
	private static final War3ID GHOUL = War3ID.fromString("ugho");
	private static final War3ID SHREDDER = War3ID.fromString("ngir");
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final War3ID[] CUTTERS = { PEON, GHOUL, SHREDDER };
	private static final float WOOD_X = HALL_X + 800;
	private static final int COLUMNS = 5;
	private static final int ROWS = 5;

	private CUnit hall;
	private final List<CDestructable> wood = new ArrayList<>();

	@BeforeEach
	void moreTypes() {
		type(MILL, true, 0, 0, 0);
		for (final War3ID cutter : CUTTERS) {
			type(cutter, false, 1, 0, 0);
		}
		TestObjects.set(this.types.get(GHOUL), "classifications", EnumSet.of(CUnitClassification.UNDEAD));
		destructableType(TREE, CTargetType.TREE, 30, 230, closed(4, 4), null);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(HALL)) {
			unit.add(simulation, (CAbility) new CAbilityReturnResources(id, ID, ID,
					EnumSet.of(ResourceType.GOLD, ResourceType.LUMBER)));
		}
		else if (typeId.equals(MILL)) {
			unit.add(simulation, (CAbility) new CAbilityReturnResources(id, ID, ID, EnumSet.of(ResourceType.LUMBER)));
		}
		else if (typeId.equals(PEON)) {
			unit.add(simulation, (CAbility) new CAbilityHarvest(id, ID, ID, 1, 10, 5, 100f, 1f));
		}
		else if (typeId.equals(GHOUL)) {
			unit.add(simulation, (CAbility) new CAbilityHarvest(id, ID, ID, 2, 0, 10, 100f, 1f));
		}
		else if (typeId.equals(SHREDDER)) {
			unit.add(simulation, (CAbility) new CAbilityHarvest(id, ID, ID, 10, 0, 60, 100f, 1f));
		}
		else if (typeId.equals(WISP)) {
			unit.add(simulation, (CAbility) new CAbilityWispHarvest(id, ID, ID, 5, 0f, 800f, 2f));
		}
	}

	/** A hall and a wood of trees that stand side by side to the east of it. */
	private void hallAndWood() throws IOException {
		makeGame();
		this.hall = hall();
		this.wood.clear();
		for (int row = 0; row < ROWS; row++) {
			for (int column = 0; column < COLUMNS; column++) {
				this.wood.add(destructable(TREE, WOOD_X + (column * 128), HALL_Y + ((row - 2) * 128)));
			}
		}
	}

	/** The tree in the middle of the edge that faces the hall. */
	private CDestructable edge() {
		return this.wood.get(2 * COLUMNS);
	}

	private List<CUnit> workers(final War3ID type, final int count, final int steps) {
		final List<CUnit> workers = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final CUnit worker = create(type, OWNER, WOOD_X - 400, (HALL_Y - 80) + (i * 40));
			workers.add(worker);
			assertTrue(worker.order(this.game, type.equals(WISP) ? OrderIds.wispharvest : OrderIds.harvest, edge()));
		}
		run(steps);
		return workers;
	}

	private void loadAgain(final List<CUnit> workers) throws IOException {
		final List<Integer> trees = new ArrayList<>();
		this.wood.forEach((tree) -> trees.add(this.game.getDestructables().indexOf(tree)));
		final int hallId = this.hall.getHandleId();
		final List<Integer> ids = new ArrayList<>();
		workers.forEach((worker) -> ids.add(worker.getHandleId()));
		saveAndLoad();
		workers.clear();
		ids.forEach((id) -> workers.add(this.game.getUnit(id)));
		for (int i = 0; i < trees.size(); i++) {
			// A removed one is in no save.
			if (trees.get(i) != -1) {
				this.wood.set(i, this.game.getDestructables().get(trees.get(i)));
			}
		}
		this.hall = this.game.getUnit(hallId);
	}

	private int lumber() {
		return this.game.getPlayer(OWNER).getLumber();
	}

	private String carried(final List<CUnit> workers) {
		final StringBuilder state = new StringBuilder(describe(workers));
		for (final CUnit worker : workers) {
			final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
			if (harvest != null) {
				state.append(' ').append(harvest.getCarriedResourceAmount());
			}
		}
		this.wood.forEach((tree) -> state.append(' ').append(tree.getLife()));
		return state.toString();
	}

	/** What happens to the tree they were sent to, at many moments, with and without a load shortly before and after. */
	private void theTree(final War3ID type, final BiConsumer<CDestructable, Integer> happens) throws IOException {
		for (int steps = 1; steps < (16 * SECOND); steps += 23) {
			assertEquals(theTree(type, happens, steps, false), theTree(type, happens, steps, true),
					type + " after " + steps);
		}
	}

	private String theTree(final War3ID type, final BiConsumer<CDestructable, Integer> happens, final int steps,
			final boolean loaded) throws IOException {
		hallAndWood();
		final List<CUnit> workers = workers(type, 3, steps);
		if (loaded) {
			loadAgain(workers);
		}
		run(2);
		happens.accept(edge(), 0);
		run(1);
		if (loaded) {
			loadAgain(workers);
		}
		happens.accept(edge(), 1);
		final int lumber = lumber();
		run(30 * SECOND);
		final String when = type + " after " + steps + (loaded ? ", loaded: " : ": ");
		assertTrue(lumber() > lumber, when + "they work on, " + carried(workers));
		final String state = carried(workers);
		for (final CDestructable tree : this.wood) {
			this.game.removeDestructable(tree);
		}
		run(20 * SECOND);
		assertFree(workers, when + "no tree is left");
		return state;
	}

	@Test
	void theTreeDies() throws IOException {
		for (final War3ID type : new War3ID[] { PEON, GHOUL, SHREDDER, WISP }) {
			theTree(type, (tree, moment) -> {
				if (moment == 0) {
					tree.setLife(this.game, 0);
				}
			});
		}
	}

	@Test
	void theTreeIsRemoved() throws IOException {
		for (final War3ID type : new War3ID[] { PEON, GHOUL, SHREDDER, WISP }) {
			theTree(type, (tree, moment) -> {
				if (moment == 0) {
					this.game.removeDestructable(tree);
				}
			});
		}
	}

	@Test
	void theTreeIsRestored() throws IOException {
		for (final War3ID type : new War3ID[] { PEON, GHOUL, SHREDDER, WISP }) {
			theTree(type, (tree, moment) -> tree.setLife(this.game, moment == 0 ? 0 : 30));
		}
	}

	@Test
	void theTreeIsMadeInvulnerable() throws IOException {
		for (final War3ID type : new War3ID[] { PEON, GHOUL, SHREDDER, WISP }) {
			theTree(type, (tree, moment) -> tree.setInvulnerable(true));
		}
	}

	/** A script that lets every felled tree stand again at once must not keep the workers at one that is gone. */
	@Test
	void aTreeThatStandsUpAgainWhileItIsRemovedIsGone() throws IOException {
		for (final War3ID type : new War3ID[] { PEON, WISP }) {
			theTree(type, (tree, moment) -> {
				if (moment == 0) {
					this.game.removeDestructable(tree);
					tree.setLife(this.game, 30);
				}
			});
		}
	}

	@Test
	void theHallIsGone() throws IOException {
		for (int end = 0; end < 3; end++) {
			for (final boolean mill : new boolean[] { false, true }) {
				for (int steps = 1; steps < (16 * SECOND); steps += 17) {
					assertEquals(theHallIsGone(end, mill, steps, false), theHallIsGone(end, mill, steps, true),
							"end " + end + " after " + steps);
				}
			}
		}
	}

	private String theHallIsGone(final int end, final boolean mill, final int steps, final boolean loaded)
			throws IOException {
		hallAndWood();
		if (mill) {
			create(MILL, OWNER, HALL_X + 256, HALL_Y - 1024);
		}
		final List<CUnit> workers = workers(PEON, 3, steps);
		if (loaded) {
			loadAgain(workers);
		}
		if (end == 0) {
			this.hall.kill(this.game);
		}
		else if (end == 1) {
			this.game.removeUnit(this.hall);
		}
		else {
			this.hall.remove(this.game, this.hall.getFirstAbilityOfType(CAbilityReturnResources.class));
		}
		run(1);
		if (loaded) {
			loadAgain(workers);
		}
		final int lumber = lumber();
		run(40 * SECOND);
		final String when = "end " + end + " after " + steps + (loaded ? ", loaded: " : ": ");
		if (mill) {
			assertTrue(lumber() > lumber, when + carried(workers));
		}
		else {
			assertEquals(lumber, lumber());
			assertFree(workers, when);
		}
		return carried(workers);
	}

	/** What a worker can carry changes while it cuts or walks home: it neither loses its load nor cuts for ever. */
	@Test
	void theLoadChangesOnTheWay() throws IOException {
		for (final int capacity : new int[] { 1, 3, 20 }) {
			for (int steps = 1; steps < (16 * SECOND); steps += 13) {
				hallAndWood();
				final List<CUnit> workers = workers(PEON, 3, steps);
				final List<Integer> before = new ArrayList<>();
				for (final CUnit worker : workers) {
					final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
					before.add(harvest.getCarriedResourceAmount());
					harvest.setLumberCapacity(capacity);
				}
				if ((steps % 2) == 0) {
					loadAgain(workers);
				}
				final int lumber = lumber();
				int most = 0;
				for (int i = 0; i < (60 * SECOND); i++) {
					run(1);
					for (final CUnit worker : workers) {
						most = Math.max(most, worker.getFirstAbilityOfType(CAbilityHarvest.class).getCarriedResourceAmount());
					}
				}
				assertTrue(lumber() > lumber, capacity + " after " + steps + ": " + carried(workers));
				assertTrue(most <= Math.max(capacity, before.stream().mapToInt(i -> i).max().getAsInt()));
			}
		}
	}

	@Test
	void oneWispToATree() throws IOException {
		hallAndWood();
		final List<CUnit> wisps = workers(WISP, 6, 10 * SECOND);
		loadAgain(wisps);
		run(10 * SECOND);
		final Set<Object> trees = new HashSet<>();
		for (final CUnit wisp : wisps) {
			for (final CDestructable tree : this.wood) {
				if ((tree.getX() == wisp.getX()) && (tree.getY() == wisp.getY())) {
					assertTrue(this.game.isTreeOwned(tree));
					trees.add(tree);
				}
			}
		}
		assertEquals(6, trees.size(), describe(wisps));
	}

	/** However a Wisp leaves its tree, another one can have it. */
	@Test
	void theTreeOfAWispThatIsGoneIsFree() throws IOException {
		for (int end = 0; end < 4; end++) {
			for (final boolean loaded : new boolean[] { false, true }) {
				hallAndWood();
				for (final CDestructable tree : this.wood) {
					if (tree != edge()) {
						this.game.removeDestructable(tree);
					}
				}
				final List<CUnit> wisps = workers(WISP, 1, 6 * SECOND);
				assertTrue(this.game.isTreeOwned(edge()));
				if (loaded) {
					loadAgain(wisps);
				}
				final CUnit wisp = wisps.get(0);
				switch (end) {
				case 0:
					wisp.kill(this.game);
					break;
				case 1:
					this.game.removeUnit(wisp);
					break;
				case 2:
					// it goes on harvesting without the ability
					wisp.remove(this.game, wisp.getFirstAbilityOfType(CAbilityWispHarvest.class));
					run(2);
					wisp.order(this.game, OrderIds.stop, null);
					break;
				default:
					wisp.order(this.game, OrderIds.stop, null);
					break;
				}
				run(2);
				assertFalse(this.game.isTreeOwned(edge()), "end " + end + (loaded ? ", loaded" : ""));
				final CUnit next = create(WISP, OWNER, WOOD_X - 300, HALL_Y);
				assertTrue(next.order(this.game, OrderIds.wispharvest, edge()));
				run(5 * SECOND);
				assertEquals(edge().getX(), next.getX(), "end " + end);
			}
		}
	}

	/** Fourteen sent to one tree: the wood goes down, and who the crowd let no way through stands free. */
	@Test
	void aCrowdAtOneTree() throws IOException {
		hallAndWood();
		final List<CUnit> workers = workers(PEON, 14, 20 * SECOND);
		loadAgain(workers);
		run(100 * SECOND);
		assertTrue(lumber() > 300, "lumber " + lumber());
		assertTrue(edge().isDead());
		this.wood.forEach((tree) -> tree.setLife(this.game, 0));
		run(20 * SECOND);
		assertFree(workers, "no tree is left");
	}

	/** The wood stands behind ground nobody can walk on. */
	@Test
	void noTreeWithinReach() throws IOException {
		for (final War3ID type : new War3ID[] { PEON, WISP }) {
			hallAndWood();
			final int minX = this.grid.getCellX(WOOD_X - 300);
			final int maxX = this.grid.getCellX(WOOD_X + (COLUMNS * 128) + 300);
			final int minY = this.grid.getCellY(HALL_Y - 600);
			final int maxY = this.grid.getCellY(HALL_Y + 600);
			trees(minX, minY, minX + 1, maxY);
			trees(maxX, minY, maxX + 1, maxY);
			trees(minX, minY, maxX, minY + 1);
			trees(minX, maxY, maxX, maxY + 1);
			final List<CUnit> workers = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				workers.add(create(type, OWNER, WOOD_X - 500, HALL_Y + (i * 40)));
				assertTrue(workers.get(i).order(this.game, OrderIds.harvest, edge()));
			}
			run(5 * SECOND);
			loadAgain(workers);
			run(40 * SECOND);
			assertEquals(0, lumber());
			assertFree(workers, type + " out of reach");
		}
	}

	/** A worker that never cut a tree, sent out of a burrow to the lumber. */
	@Test
	void aNewWorkerGoesToTheNearestTree() throws IOException {
		hallAndWood();
		final CUnit worker = create(PEON, OWNER, WOOD_X - 400, HALL_Y);
		assertEquals(ResourceType.LUMBER, worker.backToWork(this.game, ResourceType.LUMBER));
		run(30 * SECOND);
		assertTrue(lumber() > 0);
	}
}
