package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Several workers at one damaged building or machine, whatever becomes of it, of them or of the gold. */
class RepairLifeTest extends SimulationTestWorld {
	private static final War3ID PEASANT = War3ID.fromString("hpea");
	private static final War3ID ACOLYTE = War3ID.fromString("uaco");
	private static final War3ID FARM = War3ID.fromString("hhou");
	private static final War3ID MACHINE = War3ID.fromString("hmtt");
	private static final float X = 2560;
	private static final float Y = 2560;
	private static final int MONEY = 5000;
	private static final int COST = 1000;
	private static final int REPAIR_TIME = 60;
	private static final int WORKERS = 3;

	private enum Event {
		HEALED, KILLED, REMOVED, GIVEN_TO_AN_ENEMY, NO_GOLD, NO_LUMBER, WORKERS_STOPPED, WORKER_KILLED, WORKER_REMOVED,
		FINISHED
	}

	private final List<CUnit> workers = new ArrayList<>();
	private CUnit target;

	@BeforeEach
	void repairs() {
		type(PEASANT, false, 1, 0, 0);
		type(ACOLYTE, false, 1, 0, 0);
		type(FARM, true, 0, 0, 0);
		TestObjects.set(type(MACHINE, false, 1, 0, 0), "targetedAs", EnumSet.of(CTargetType.GROUND, CTargetType.MECHANICAL));
		for (final War3ID id : new War3ID[] { FARM, MACHINE }) {
			final CUnitType type = this.types.get(id);
			TestObjects.set(type, "goldRepairCost", COST);
			TestObjects.set(type, "lumberRepairCost", COST / 2);
			TestObjects.set(type, "repairTime", REPAIR_TIME);
			TestObjects.set(type, "buildTime", 20);
			TestObjects.set(type, "classifications", EnumSet.of(CUnitClassification.MECHANICAL));
		}
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final int id = simulation.getHandleIdAllocator().createHandleId();
		final EnumSet<CTargetType> targets = EnumSet.of(CTargetType.STRUCTURE, CTargetType.GROUND,
				CTargetType.MECHANICAL, CTargetType.FRIEND);
		if (typeId.equals(PEASANT)) {
			final War3ID repair = War3ID.fromString("Ahrp");
			unit.add(simulation, new CAbilityHumanRepair(id, repair, repair, targets, 0f, 0.15f, 0.6f, 0.35f, 1.5f, 50f));
		}
		else if (typeId.equals(ACOLYTE)) {
			final War3ID restore = War3ID.fromString("Arst");
			unit.add(simulation, new CAbilityRepair(id, restore, restore, targets, 175f, 0.35f, 1.5f, 50f));
		}
	}

	private CPlayer owner() {
		return this.game.getPlayer(OWNER);
	}

	private void start(final War3ID worker, final War3ID damaged, final float life) throws IOException {
		makeGame();
		for (final int index : new int[] { OWNER, OWNER + 1 }) {
			this.game.getPlayer(index).setAlliance(index, CAllianceType.SHARED_SPELLS, true);
		}
		owner().setGold(MONEY);
		owner().setLumber(MONEY);
		this.target = create(damaged, OWNER, X, Y);
		this.target.setLife(this.game, life);
		this.workers.clear();
		for (int i = 0; i < WORKERS; i++) {
			this.workers.add(create(worker, OWNER, X - 300, Y + (60 * (i - 1))));
		}
		run(1);
		for (final CUnit unit : this.workers) {
			assertTrue(unit.order(this.game, orderOf(unit), this.target));
		}
	}

	private static int orderOf(final CUnit worker) {
		return worker.getFirstAbilityOfType(AbstractCAbilityRepair.class).getBaseOrderId();
	}

	private void again() throws IOException {
		final int id = this.target.getHandleId();
		final List<Integer> ids = new ArrayList<>();
		this.workers.forEach((worker) -> ids.add(worker.getHandleId()));
		saveAndLoad();
		this.target = this.game.getUnit(id);
		this.workers.clear();
		ids.forEach((worker) -> this.workers.add(this.game.getUnit(worker)));
	}

	private boolean works(final CUnit worker) {
		return !worker.isDead() && (worker.getCurrentBehavior() != null)
				&& (worker.getCurrentBehavior().getHighlightOrderId() == orderOf(worker));
	}

	private void happen(final Event event) {
		switch (event) {
		case HEALED:
			this.target.setLife(this.game, 1000);
			break;
		case KILLED:
			this.target.kill(this.game);
			break;
		case REMOVED:
			this.game.removeUnit(this.target);
			break;
		case GIVEN_TO_AN_ENEMY:
			this.target.changeOwner(this.game, OWNER + 1, true);
			break;
		case NO_GOLD:
			owner().setGold(0);
			break;
		case NO_LUMBER:
			owner().setLumber(0);
			break;
		case WORKERS_STOPPED:
			this.workers.forEach((worker) -> worker.order(this.game, OrderIds.stop, null));
			break;
		case WORKER_KILLED:
			this.workers.get(0).kill(this.game);
			break;
		case WORKER_REMOVED:
			this.game.removeUnit(this.workers.get(0));
			break;
		default:
			run(60 * SECOND);
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(Event.class)
	void theWorkEndsWithItsReason(final Event event) throws IOException {
		for (final War3ID worker : new War3ID[] { PEASANT, ACOLYTE }) {
			for (final War3ID damaged : new War3ID[] { FARM, MACHINE }) {
				for (final boolean loaded : new boolean[] { false, true }) {
					final String when = event + " " + worker + " at " + damaged + (loaded ? " loaded" : "");
					start(worker, damaged, 100);
					run(4 * SECOND);
					assertTrue(this.workers.stream().allMatch(this::works), when + ": " + describe(this.workers));
					assertTrue(this.target.getLife() > 100, when);
					if (loaded) {
						again();
					}
					happen(event);
					run(2 * SECOND);
					final int gold = owner().getGold();
					final int lumber = owner().getLumber();
					assertTrue((gold >= 0) && (lumber >= 0), when);
					if ((event == Event.WORKER_KILLED) || (event == Event.WORKER_REMOVED)) {
						final float life = this.target.getLife();
						run(SECOND);
						assertEquals((WORKERS - 1) * 1000f / (REPAIR_TIME * 1.5f), this.target.getLife() - life, 0.2f, when);
						continue;
					}
					assertFalse(this.workers.stream().anyMatch(this::works), when + ": " + describe(this.workers));
					run(2 * SECOND);
					assertEquals(gold, owner().getGold(), when);
					assertEquals(lumber, owner().getLumber(), when);
					assertFree(this.workers, when);
				}
			}
		}
	}

	/** Three are three times as fast, and together they pay what one would, but for the first piece of each. */
	@Test
	void manyWorkersPayAsMuchAsOne() throws IOException {
		for (final War3ID worker : new War3ID[] { PEASANT, ACOLYTE }) {
			start(worker, FARM, 100);
			run(50 * SECOND);
			assertEquals(1000, this.target.getLife());
			assertEquals(0.9f * 0.35f * COST, MONEY - owner().getGold(), WORKERS + 1);
			assertEquals(0.9f * 0.35f * (COST / 2), MONEY - owner().getLumber(), WORKERS + 1);
		}
	}

	/** They go after a machine that drives away and work on where it stops. */
	@Test
	void followAMachineThatDrivesAway() throws IOException {
		for (final War3ID worker : new War3ID[] { PEASANT, ACOLYTE }) {
			start(worker, MACHINE, 100);
			run(4 * SECOND);
			this.target.order(this.game, OrderIds.move, new AbilityPointTarget(X + 1500, Y));
			run(10 * SECOND);
			assertTrue(this.target.getX() > (X + 1400));
			final float life = this.target.getLife();
			run(3 * SECOND);
			assertTrue(this.workers.stream().allMatch(this::works), describe(this.workers));
			assertTrue(this.target.getLife() > (life + 50));
		}
	}

	private void startSite() throws IOException {
		start(PEASANT, FARM, 100);
		this.workers.forEach((worker) -> worker.order(this.game, OrderIds.stop, null));
		this.target.setConstructing(true);
		this.target.setConstructingPaused(true);
		this.target.setLife(this.game, 100);
	}

	/** A helper that was sent to a site and comes when it is finished pays for a repair and not for building. */
	@Test
	void aHelperThatComesAfterTheEndRepairsAtThePriceOfARepair() throws IOException {
		startSite();
		final CUnit helper = this.workers.get(1);
		assertTrue(helper.order(this.game, OrderIds.repair, this.target));
		run(1);
		this.target.setConstructing(false);
		this.target.setConstructingPaused(false);
		run(3 * SECOND);
		final float life = this.target.getLife();
		final int gold = owner().getGold();
		run(10 * SECOND);
		assertEquals(10 * 1000f / (REPAIR_TIME * 1.5f), this.target.getLife() - life, 0.5f);
		assertEquals((10 * 0.35f * COST) / (REPAIR_TIME * 1.5f), gold - owner().getGold(), 1);
	}

	/** The one that goes on when the building is finished under its hands, too. */
	@Test
	void aHelperThatGoesOnAfterTheEndPaysForARepair() throws IOException {
		startSite();
		final CUnit helper = this.workers.get(1);
		assertTrue(this.workers.get(0).order(this.game, OrderIds.repair, this.target));
		run(3 * SECOND);
		assertTrue(helper.order(this.game, OrderIds.repair, this.target));
		run(3 * SECOND);
		assertEquals(1, this.target.getPowerWorkers());
		this.workers.get(0).order(this.game, OrderIds.stop, null);
		this.target.setLife(this.game, 100);
		this.target.setConstructing(false);
		this.target.setConstructingPaused(false);
		run(1);
		final float life = this.target.getLife();
		final int gold = owner().getGold();
		run(10 * SECOND);
		assertEquals(10 * 1000f / (REPAIR_TIME * 1.5f), this.target.getLife() - life, 0.5f);
		assertEquals((10 * 0.35f * COST) / (REPAIR_TIME * 1.5f), gold - owner().getGold(), 1);
	}

	/** Left to themselves they take the nearest that needs it, also all the same one, and the next when that is done. */
	@Test
	void chooseTheNearestThatIsDamaged() throws IOException {
		for (final War3ID worker : new War3ID[] { PEASANT, ACOLYTE }) {
			start(worker, FARM, 990);
			this.workers.forEach((unit) -> unit.order(this.game, OrderIds.stop, null));
			final CUnit whole = create(FARM, OWNER, X - 300, Y + 400);
			final CUnit enemy = create(FARM, OWNER + 1, X - 300, Y - 400);
			enemy.setLife(this.game, 500);
			final CUnit next = create(FARM, OWNER, X + 500, Y);
			next.setLife(this.game, 900);
			for (final CUnit unit : this.workers) {
				TestObjects.set(unit.getUnitType(), "defaultAcquisitionRange", 1500f);
				final AbstractCAbilityRepair repair = unit.getFirstAbilityOfType(AbstractCAbilityRepair.class);
				assertTrue(unit.order(this.game, repair.getAutoCastOnOrderId(), null));
				assertTrue(repair.isAutoCastOn());
			}
			run(30 * SECOND);
			assertEquals(1000, this.target.getLife(), describe(this.workers));
			assertEquals(1000, next.getLife(), describe(this.workers));
			assertEquals(1000, whole.getLife());
			assertEquals(500, enemy.getLife());
			this.workers.forEach((unit) -> assertFalse(works(unit)));
		}
	}

	/** All find a place at the building, and nobody is left standing about when it is whole. */
	@Test
	void twelveFindTheirPlaces() throws IOException {
		for (final War3ID worker : new War3ID[] { PEASANT, ACOLYTE }) {
			start(worker, FARM, 100);
			for (int i = 0; i < 9; i++) {
				final CUnit more = create(worker, OWNER, X - 360 - (40 * (i / 3)), Y + (60 * ((i % 3) - 1)));
				this.workers.add(more);
				assertTrue(more.order(this.game, orderOf(more), this.target));
			}
			// the last one walks around the others; the building must not be whole before
			for (int i = 0; i < 12; i++) {
				run(SECOND);
				this.target.setLife(this.game, 100);
			}
			assertTrue(this.workers.stream().allMatch(this::works), describe(this.workers));
			final float life = this.target.getLife();
			run(SECOND);
			assertEquals((12 * 1000f) / (REPAIR_TIME * 1.5f), this.target.getLife() - life, 1f, describe(this.workers));
			run(20 * SECOND);
			assertEquals(1000, this.target.getLife());
			assertFree(this.workers, "whole");
		}
	}

	/** A ship is reached from the shore; one that sails away is not repaired from afar. */
	@Test
	void repairAShipFromTheShore() throws IOException {
		TestObjects.set(this.types.get(MACHINE), "movementType", MovementType.FLOAT);
		start(ACOLYTE, MACHINE, 100);
		for (final CUnit worker : this.workers) {
			worker.order(this.game, OrderIds.stop, null);
		}
		final int shore = this.grid.getCellX(X - 120);
		trees(shore, 0, CELLS - 1, CELLS - 1);
		for (final CUnit worker : this.workers) {
			assertTrue(worker.order(this.game, orderOf(worker), this.target));
		}
		run(4 * SECOND);
		assertTrue(this.workers.stream().allMatch(this::works), describe(this.workers));
		assertTrue(this.target.getLife() > 120);
		this.target.order(this.game, OrderIds.move, new AbilityPointTarget(X + 1500, Y));
		run(10 * SECOND);
		final float life = this.target.getLife();
		final int gold = owner().getGold();
		run(5 * SECOND);
		assertEquals(life, this.target.getLife());
		assertEquals(gold, owner().getGold());
		this.workers.forEach((worker) -> worker.order(this.game, OrderIds.stop, null));
		run(1);
		this.workers.forEach((worker) -> assertTrue(worker.isIdleForAttack(), describe(worker)));
	}
}
