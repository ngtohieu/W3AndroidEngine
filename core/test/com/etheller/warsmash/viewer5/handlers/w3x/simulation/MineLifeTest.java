package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMinableMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/** What becomes of the workers of a mine that ends, whatever ends it and wherever they are at that moment. */
class MineLifeTest extends SimulationTestWorld {
	private static final War3ID MINE = War3ID.fromString("ngol");
	private static final War3ID HAUNTED = War3ID.fromString("ugol");
	private static final War3ID ENTANGLED = War3ID.fromString("egol");
	private static final War3ID MINABLE = War3ID.fromString("ngl2");
	private static final War3ID PEASANT = War3ID.fromString("hpea");
	private static final War3ID ACOLYTE = War3ID.fromString("uaco");
	private static final War3ID TREE = War3ID.fromString("etol");
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int NEUTRAL = PLAYERS - 1;
	private static final float MINE_X = HALL_X + 800;
	private static final int GOLD = 12500;

	private CUnit mine;

	@BeforeEach
	void moreTypes() {
		TestObjects.set(type(MINE, true, 0, 0, 0), "deathTime", 3f);
		type(HAUNTED, true, 0, 0, 0);
		type(ENTANGLED, true, 0, 0, 0);
		type(TREE, true, 0, 0, 0);
		type(MINABLE, true, 0, 0, 0);
		type(PEASANT, false, 1, 0, 0);
		type(ACOLYTE, false, 1, 0, 0);
		TestObjects.set(this.types.get(WISP), "cargoSize", 1);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(MINE)) {
			unit.add(simulation, new CAbilityGoldMine(id, ID, ID, GOLD, 1f, 1));
		}
		else if (typeId.equals(MINABLE)) {
			unit.add(simulation, (CAbility) new CAbilityOverlayedMinableMine(id, ID, ID, GOLD, 1f, 1));
		}
		else if (typeId.equals(HAUNTED)) {
			unit.add(simulation, (CAbility) new CAbilityBlightedGoldMine(id, ID, ID, 10, 1f, 5, 200f));
		}
		else if (typeId.equals(ENTANGLED)) {
			final CAbilityEntangledMine income = new CAbilityEntangledMine(id, ID, ID);
			TestObjects.set(income, "goldPerInterval", 10);
			TestObjects.set(income, "intervalDuration", 1f);
			unit.add(simulation, (CAbility) income);
			unit.add(simulation, (CAbility) new CAbilityCargoHoldEntangledMine(
					simulation.getHandleIdAllocator().createHandleId(), ID, ID, 5, 0.5f, 100f, EnumSet.of(CTargetType.GROUND)));
		}
		else if (typeId.equals(TREE)) {
			final CAbilityEntangleGoldMine entangle = new CAbilityEntangleGoldMine(id, ID);
			entangle.setCastRange(500);
			entangle.setTargetsAllowed(EnumSet.of(CTargetType.STRUCTURE, CTargetType.INVULNERABLE, CTargetType.VULNERABLE));
			TestObjects.set(entangle, "resultingTypeId", ENTANGLED);
			unit.add(simulation, (CAbility) entangle);
		}
		else if (typeId.equals(HALL)) {
			unit.add(simulation, (CAbility) new CAbilityReturnResources(id, ID, ID,
					EnumSet.of(ResourceType.GOLD, ResourceType.LUMBER)));
		}
		else if (typeId.equals(PEASANT)) {
			unit.add(simulation, (CAbility) new CAbilityHarvest(id, ID, ID, 1, 10, 10, 100f, 1f));
		}
		else if (typeId.equals(ACOLYTE)) {
			unit.add(simulation, (CAbility) new CAbilityAcolyteHarvest(id, ID, ID, 100f, 1f));
		}
	}

	private void goldMine() {
		this.mine = create(MINE, NEUTRAL, MINE_X, HALL_Y);
	}

	private int gold(final CUnit mineUnit) {
		return mineUnit.getGoldMineData().getGold();
	}

	/** Five peasants that have settled into their rounds between the hall and the mine. */
	private List<CUnit> fivePeasants(final int steps) {
		hall();
		goldMine();
		final List<CUnit> peasants = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			final CUnit peasant = create(PEASANT, OWNER, MINE_X - 400, HALL_Y + (i * 40));
			peasants.add(peasant);
			assertTrue(peasant.order(this.game, OrderIds.harvest, this.mine));
		}
		run(steps);
		return peasants;
	}

	/** The mine ends at many moments; a game saved and loaded shortly before and at the end goes on the same way. */
	private void theMineEnds(final Consumer<CUnit> end) throws IOException {
		for (int steps = 5 * SECOND; steps < (10 * SECOND); steps += 3) {
			assertEquals(theMineEnds(end, steps, false), theMineEnds(end, steps, true), "after " + steps);
		}
	}

	private String theMineEnds(final Consumer<CUnit> end, final int steps, final boolean loaded) throws IOException {
		makeGame();
		final List<CUnit> peasants = fivePeasants(steps);
		assertTrue(gold(this.mine) < GOLD, "they work");
		if (loaded) {
			loadAgain(peasants);
		}
		run(2);
		end.accept(this.mine);
		run(1);
		if (loaded) {
			loadAgain(peasants);
		}
		run(20 * SECOND);
		assertFree(peasants, "mine ended after " + steps + (loaded ? ", loaded" : ""));
		return describe(peasants);
	}

	private void loadAgain(final List<CUnit> workers) throws IOException {
		final int mineId = this.mine.getHandleId();
		final List<Integer> ids = new ArrayList<>();
		workers.forEach((worker) -> ids.add(worker.getHandleId()));
		saveAndLoad();
		workers.clear();
		ids.forEach((id) -> workers.add(this.game.getUnit(id)));
		final CUnit loadedMine = this.game.getUnit(mineId);
		this.mine = loadedMine != null ? loadedMine : this.mine;
	}

	@Test
	void theMineIsKilled() throws IOException {
		theMineEnds((mineUnit) -> mineUnit.kill(this.game));
	}

	@Test
	void theMineIsRemoved() throws IOException {
		theMineEnds((mineUnit) -> this.game.removeUnit(mineUnit));
	}

	@Test
	void theMineRunsDry() throws IOException {
		theMineEnds((mineUnit) -> mineUnit.getGoldMineData().setGold(15));
		theMineEnds((mineUnit) -> mineUnit.getGoldMineData().setGold(0));
	}

	@Test
	void theMineIsEntangledWhileTheyWork() throws IOException {
		theMineEnds((mineUnit) -> {
			final CUnit tree = create(TREE, OWNER, MINE_X + 500, HALL_Y);
			assertTrue(tree.order(this.game, OrderIds.entangleinstant, mineUnit));
			assertTrue(mineUnit.isHidden());
		});
	}

	@Test
	void aWorkerChangesItsOwnerInsideTheMine() throws IOException {
		for (int steps = 5 * SECOND; steps < (8 * SECOND); steps++) {
			makeGame();
			final List<CUnit> peasants = fivePeasants(steps);
			for (final CUnit peasant : peasants) {
				if (peasant.isHidden()) {
					peasant.changeOwner(this.game, OWNER + 1, true);
					peasant.order(this.game, OrderIds.harvest, this.mine);
				}
			}
			run(5 * SECOND);
			this.mine.kill(this.game);
			run(10 * SECOND);
			assertFree(peasants, "after " + steps);
		}
	}

	/** A worker that came out of an ended mine with nothing does not look as if it carried gold. */
	@Test
	void whoComesOutWithNothingShowsNoGold() {
		final List<CUnit> peasants = fivePeasants(5 * SECOND);
		for (int i = 0; (i < SECOND) && peasants.stream().noneMatch(CUnit::isHidden); i++) {
			run(1);
		}
		final CUnit inside = peasants.stream().filter(CUnit::isHidden).findFirst().get();
		final Set<Object> shown = new HashSet<>();
		inside.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("addSecondaryTag")) {
						return shown.add(args[0]);
					}
					return method.getReturnType() == boolean.class ? (Object) false : null;
				}));
		this.mine.kill(this.game);
		run(SECOND);
		assertFalse(inside.isHidden());
		assertTrue(shown.isEmpty(), shown.toString());
	}

	/** A script that ends the entangled mine as it begins: the gold mine is there again, and the tree can begin anew. */
	@Test
	void anEntangledMineThatEndsInItsStartEvent() {
		for (final boolean removed : new boolean[] { false, true }) {
			goldMine();
			final CUnit tree = create(TREE, OWNER, MINE_X + 400, HALL_Y);
			final CUnit[] begun = new CUnit[1];
			this.game.getPlayer(OWNER).addEvent(new CPlayerEvent(null, this.game.getPlayer(OWNER), null,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_START, null) {
				@Override
				public void fire(final CUnit unit, final TriggerExecutionScope scope) {
					if (begun[0] == null) {
						begun[0] = unit;
						if (removed) {
							MineLifeTest.this.game.removeUnit(unit);
						}
						else {
							unit.kill(MineLifeTest.this.game);
						}
					}
				}
			});
			assertTrue(tree.order(this.game, OrderIds.entangle, this.mine));
			for (int i = 0; (i < (5 * SECOND)) && (begun[0] == null); i++) {
				run(1);
			}
			assertEquals(!removed, begun[0].isDead());
			run(5 * SECOND);
			assertTrue(begun[0].isRemovedFromGame());
			assertFalse(this.mine.isHidden() || this.mine.isPaused());
			assertTrue(tree.order(this.game, OrderIds.entangle, this.mine));
			run(3 * SECOND);
			assertTrue(this.mine.isHidden());
			this.game.removeUnit(tree);
			this.game.removeUnit(this.mine);
		}
	}

	private CUnit overlay(final War3ID type) {
		goldMine();
		final CUnit overlay = create(type, OWNER, MINE_X, HALL_Y);
		overlay.getOverlayedGoldMineData().setParentMine(this.mine, this.mine.getGoldMineData());
		this.mine.setHidden(true);
		this.mine.setPaused(true, this.game);
		return overlay;
	}

	private List<CUnit> acolytes(final CUnit haunted, final int count) {
		final List<CUnit> acolytes = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final CUnit acolyte = create(ACOLYTE, OWNER, MINE_X - 300, HALL_Y + (i * 40));
			acolytes.add(acolyte);
			assertTrue(acolyte.order(this.game, OrderIds.acolyteharvest, haunted));
		}
		return acolytes;
	}

	@Test
	void theHauntedMineEnds() throws IOException {
		for (int end = 0; end < 3; end++) {
			for (int steps = 1; steps < (4 * SECOND); steps += 6) {
				assertEquals(theHauntedMineEnds(end, steps, false), theHauntedMineEnds(end, steps, true),
						"end " + end + " after " + steps);
			}
		}
	}

	private String theHauntedMineEnds(final int end, final int steps, final boolean loaded) throws IOException {
		makeGame();
		CUnit haunted = overlay(HAUNTED);
		final List<CUnit> acolytes = acolytes(haunted, 7);
		run(steps);
		if (loaded) {
			loadAgain(acolytes);
			haunted = this.game.getUnit(haunted.getHandleId());
		}
		run(2);
		end(haunted, end);
		run(1);
		if (loaded) {
			loadAgain(acolytes);
		}
		run(10 * SECOND);
		assertFree(acolytes, "end " + end + " after " + steps + (loaded ? ", loaded" : ""));
		assertEquals(end == 2, this.mine.isHidden() || this.mine.isDead(), "the mine below, end " + end);
		return describe(acolytes);
	}

	/** Killed, removed or dry. */
	private void end(final CUnit overlay, final int end) {
		if (end == 0) {
			overlay.kill(this.game);
		}
		else if (end == 1) {
			this.game.removeUnit(overlay);
		}
		else {
			overlay.getOverlayedGoldMineData().setGold(5);
		}
	}

	/** A script orders the haunting of a mine at the mine itself; scripts are told of an order at the mine's place. */
	@Test
	void theOrderToHauntAMineIsToldAsAPointOrder() {
		TestObjects.set(this.types.get(HAUNTED), "canBeBuiltOnThem", true);
		TestObjects.set(this.types.get(MINE), "canBuildOnMe", true);
		goldMine();
		final CUnit acolyte = create(ACOLYTE, OWNER, MINE_X - 400, HALL_Y);
		acolyte.add(this.game, new CAbilityUndeadBuild(this.game.getHandleIdAllocator().createHandleId(), List.of(HAUNTED)));
		final List<String> told = new ArrayList<>();
		for (final JassGameEventsWar3 type : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER }) {
			this.game.getPlayer(OWNER).addEvent(new CPlayerEvent(null, this.game.getPlayer(OWNER), null, type, null) {
				@Override
				public void fire(final CUnit unit, final TriggerExecutionScope scope) {
					final CommonTriggerExecutionScope order = (CommonTriggerExecutionScope) scope;
					told.add(type + " " + new War3ID(order.getIssuedOrderId()) + " " + order.getOrderPointX() + " "
							+ order.getOrderPointY());
				}
			});
		}
		assertTrue(acolyte.order(this.game, HAUNTED.getValue(), this.mine));
		assertEquals(List.of("EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER ugol " + this.mine.getX() + " " + this.mine.getY()), told);
		run(8 * SECOND);
		assertTrue(this.mine.isHidden(), "haunted");
	}

	@Test
	void aHauntedMineWithoutAMineBelowPaysNothing() {
		final CUnit haunted = create(HAUNTED, OWNER, MINE_X, HALL_Y);
		final List<CUnit> acolytes = acolytes(haunted, 3);
		run(10 * SECOND);
		assertEquals(0, this.game.getPlayer(OWNER).getGold());
		haunted.kill(this.game);
		run(1);
		assertFree(acolytes, "killed");
	}

	@Test
	void theHauntedMineLosesItsAbility() {
		final CUnit haunted = overlay(HAUNTED);
		final List<CUnit> acolytes = acolytes(haunted, 3);
		run(3 * SECOND);
		haunted.remove(this.game, haunted.getFirstAbilityOfType(CAbilityBlightedGoldMine.class));
		run(SECOND);
		assertFree(acolytes, "nothing to work at");
	}

	@Test
	void theHallNoLongerTakesGold() {
		final List<CUnit> peasants = fivePeasants(9 * SECOND);
		CUnit hall = null;
		for (final CUnit unit : this.game.getUnits()) {
			hall = unit.getTypeId().equals(HALL) ? unit : hall;
		}
		hall.remove(this.game, hall.getFirstAbilityOfType(CAbilityReturnResources.class));
		run(20 * SECOND);
		assertFree(peasants, "nowhere to bring it");
	}

	@Test
	void theEntangledMineEnds() throws IOException {
		for (int end = 0; end < 3; end++) {
			for (int steps = 1; steps < (4 * SECOND); steps += 6) {
				assertEquals(theEntangledMineEnds(end, steps, false), theEntangledMineEnds(end, steps, true),
						"end " + end + " after " + steps);
			}
		}
	}

	private String theEntangledMineEnds(final int end, final int steps, final boolean loaded) throws IOException {
		makeGame();
		CUnit entangled = overlay(ENTANGLED);
		final List<CUnit> wisps = new ArrayList<>();
		for (int wisp = 0; wisp < 5; wisp++) {
			wisps.add(create(WISP, OWNER, MINE_X - 300, HALL_Y + (wisp * 40)));
			assertTrue(CAbilityLoad.loadUnit(this.game, entangled, wisps.get(wisp), false));
		}
		run(steps);
		if (loaded) {
			loadAgain(wisps);
			entangled = this.game.getUnit(entangled.getHandleId());
		}
		run(2);
		end(entangled, end);
		run(1);
		if (loaded) {
			loadAgain(wisps);
		}
		run(5 * SECOND);
		assertFree(wisps, "end " + end + " after " + steps + (loaded ? ", loaded" : ""));
		return describe(wisps);
	}

	/** A script can place one without a gold mine, as the Haunted Gold Mine. */
	@Test
	void aMineToWalkIntoWithoutAMineBelowPaysNothing() throws IOException {
		hall();
		this.mine = create(MINABLE, OWNER, MINE_X, HALL_Y);
		final List<CUnit> peasants = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			peasants.add(create(PEASANT, OWNER, MINE_X - 400, HALL_Y + (i * 40)));
			assertTrue(peasants.get(i).order(this.game, OrderIds.harvest, this.mine));
		}
		run(10 * SECOND);
		assertEquals(0, this.game.getPlayer(OWNER).getGold());
		assertFalse(this.mine.isDead());
		loadAgain(peasants);
		this.mine.kill(this.game);
		run(1);
		assertFree(peasants, "killed");
	}

	/** Who brings home the last gold of an ended mine goes on to one that is still there, not to a nearer one that is not. */
	@Test
	void theNextMineIsOneThatIsStillThere() throws IOException {
		for (int end = 0; end < 3; end++) {
			makeGame();
			hall();
			goldMine();
			final CUnit ended = create(MINE, NEUTRAL, HALL_X - 800, HALL_Y);
			final CUnit other = create(MINE, NEUTRAL, HALL_X, HALL_Y + 1200);
			final CUnit peasant = create(PEASANT, OWNER, MINE_X - 400, HALL_Y);
			assertTrue(peasant.order(this.game, OrderIds.harvest, this.mine));
			final CAbilityHarvest harvest = peasant.getFirstAbilityOfType(CAbilityHarvest.class);
			for (int i = 0; (i < (10 * SECOND)) && (harvest.getCarriedResourceAmount() == 0); i++) {
				run(1);
			}
			for (int i = 0; (i < (10 * SECOND)) && (peasant.distance(HALL_X, HALL_Y) > 190); i++) {
				run(1);
			}
			assertEquals(10, harvest.getCarriedResourceAmount());
			for (final CUnit mineUnit : List.of(this.mine, ended)) {
				if (end == 0) {
					mineUnit.kill(this.game);
				}
				else if (end == 1) {
					this.game.removeUnit(mineUnit);
				}
				else {
					mineUnit.setHidden(true);
				}
			}
			run(30 * SECOND);
			assertTrue(this.game.getPlayer(OWNER).getGold() > 10, "end " + end + ": " + describe(peasant));
			assertTrue(gold(other) < GOLD);
		}
	}

	@Test
	void theTreeCanEntangleAgainOnceItsMineIsGone() throws IOException {
		final List<Consumer<CUnit>> ends = List.of((entangled) -> entangled.kill(this.game),
				(entangled) -> this.game.removeUnit(entangled));
		for (int i = 0; i < ends.size(); i++) {
			makeGame();
			goldMine();
			final CUnit tree = create(TREE, OWNER, MINE_X - 500, HALL_Y);
			assertTrue(tree.order(this.game, OrderIds.entangleinstant, this.mine));
			run(1);
			assertTrue(this.mine.isHidden(), "entangled");
			CUnit entangled = null;
			for (final CUnit unit : this.game.getUnits()) {
				entangled = unit.getTypeId().equals(ENTANGLED) ? unit : entangled;
			}
			ends.get(i).accept(entangled);
			run(2);
			assertFalse(this.mine.isHidden(), "back, end " + i);
			assertTrue(tree.order(this.game, OrderIds.entangleinstant, this.mine));
			run(1);
			assertTrue(this.mine.isHidden(), "entangled again, end " + i);
		}
	}
}
