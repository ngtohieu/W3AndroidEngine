package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Three workers at a damaged building or at a site, and what a script does to it, to one of them or to the money. */
class RepairActsTest extends BuildingTestWorld {
	private enum Job {
		ORDERED, SELF_CHOSEN, SITE
	}

	private enum Act {
		NOTHING, WHOLE, KILLED, REMOVED, GIVEN, GIVEN_TO_AN_ALLY, TYPE_CHANGED, PAUSED, HIDDEN, INVULNERABLE, STUNNED, UPGRADING,
		NO_MONEY, NO_MONEY_FOR_A_WHILE, WORKER_KILLED, WORKER_REMOVED, WORKER_STOPPED, WORKER_SENT_AWAY, WORKER_GIVEN,
		WORKER_PAUSED, WORKER_STUNNED, WORKER_STUNNED_THEN_KILLED, WORKER_STUNNED_THEN_FREE, WORKER_HIDDEN, WORKER_TYPE_CHANGED,
		KILLED_AND_ANOTHER_IS_MADE, REMOVED_AND_ANOTHER_IS_MADE, LAST_WORKER_LEAVES
	}

	private int building;
	private final List<Integer> workers = new ArrayList<>();

	private void start(final Job job) throws IOException {
		newGame();
		this.workers.clear();
		for (int i = 0; i < 3; i++) {
			this.workers.add(unit(Race.HUMAN.worker, OWNER, SITE_X - 300, SITE_Y - 100 + (i * 100)).getHandleId());
		}
		if (job == Job.SITE) {
			this.building = startSite(Race.HUMAN, at(this.workers.get(0))).getHandleId();
			for (int i = 1; i < 3; i++) {
				assertTrue(at(this.workers.get(i)).order(this.game, OrderIds.repair, at(this.building)));
			}
			return;
		}
		this.building = unit(HALL, OWNER, SITE_X, SITE_Y).getHandleId();
		at(this.building).setLife(this.game, 200);
		run(1);
		for (final int id : this.workers) {
			final CUnit worker = at(id);
			worker.setAcquisitionRange(1500);
			if (job == Job.ORDERED) {
				assertTrue(worker.order(this.game, OrderIds.repair, at(this.building)));
			}
			else {
				final AbstractCAbilityRepair repair = worker.getFirstAbilityOfType(AbstractCAbilityRepair.class);
				assertTrue(worker.order(this.game, repair.getAutoCastOnOrderId(), null));
			}
		}
	}

	private void act(final Act act) {
		final CUnit target = at(this.building);
		final CUnit worker = at(this.workers.get(0));
		switch (act) {
		case WHOLE:
			target.setLife(this.game, target.getMaximumLife());
			break;
		case KILLED:
		case KILLED_AND_ANOTHER_IS_MADE:
			target.kill(this.game);
			break;
		case REMOVED:
		case REMOVED_AND_ANOTHER_IS_MADE:
			script("RemoveUnit", handle(target));
			break;
		case GIVEN:
			target.changeOwner(this.game, OWNER + 1, true);
			break;
		case GIVEN_TO_AN_ALLY:
			for (int i = 0; i < 2; i++) {
				player(OWNER + i).setAlliance(OWNER + 1 - i, CAllianceType.PASSIVE, true);
			}
			target.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
			target.setTypeId(this.game, TREE, true);
			if (!target.isConstructing()) {
				player(OWNER).setUnitFoodMade(target, target.getUnitType().getFoodMade());
			}
			break;
		case PAUSED:
			script("PauseUnit", handle(target), BooleanJassValue.TRUE);
			break;
		case HIDDEN:
			script("ShowUnit", handle(target), BooleanJassValue.FALSE);
			break;
		case INVULNERABLE:
			script("SetUnitInvulnerable", handle(target), BooleanJassValue.TRUE);
			break;
		case STUNNED:
			stun(target);
			break;
		case UPGRADING:
			target.order(this.game, KEEP.getValue(), null);
			break;
		case NO_MONEY:
		case NO_MONEY_FOR_A_WHILE:
			player(OWNER).setGold(0);
			player(OWNER).setLumber(0);
			break;
		case WORKER_KILLED:
			worker.kill(this.game);
			break;
		case WORKER_REMOVED:
			script("RemoveUnit", handle(worker));
			break;
		case WORKER_STOPPED:
			worker.order(this.game, OrderIds.stop, null);
			break;
		case WORKER_SENT_AWAY:
			worker.order(this.game, OrderIds.move, new AbilityPointTarget(1000, 1000));
			break;
		case WORKER_GIVEN:
			worker.changeOwner(this.game, OWNER + 1, true);
			break;
		case WORKER_PAUSED:
			script("PauseUnit", handle(worker), BooleanJassValue.TRUE);
			break;
		case WORKER_STUNNED:
		case WORKER_STUNNED_THEN_KILLED:
		case WORKER_STUNNED_THEN_FREE:
			stun(worker);
			break;
		case WORKER_HIDDEN:
			script("ShowUnit", handle(worker), BooleanJassValue.FALSE);
			break;
		case WORKER_TYPE_CHANGED:
			worker.setTypeId(this.game, FOOTMAN, true);
			break;
		case LAST_WORKER_LEAVES:
			for (final int id : this.workers) {
				at(id).order(this.game, OrderIds.stop, null);
			}
			break;
		default:
			break;
		}
	}

	private void later(final Act act) {
		if (act == Act.WORKER_STUNNED_THEN_KILLED) {
			at(this.workers.get(0)).kill(this.game);
		}
		else if (act == Act.WORKER_STUNNED_THEN_FREE) {
			final CUnit worker = at(this.workers.get(0));
			((List<?>) TestObjects.get(worker, "stateModBuffs")).clear();
			worker.computeUnitState(this.game, StateModBuffType.STUN);
		}
		else if (act == Act.NO_MONEY_FOR_A_WHILE) {
			player(OWNER).setGold(MONEY);
			player(OWNER).setLumber(MONEY);
		}
		else if (act.name().endsWith("ANOTHER_IS_MADE")) {
			for (int i = 0; i < 4; i++) {
				unit(FOOTMAN, OWNER, SITE_X + 700 + (i * 100), SITE_Y).setLife(this.game, 300);
			}
		}
	}

	private boolean works(final CUnit worker) {
		return !isGone(worker) && (worker.getCurrentBehavior() != null)
				&& (worker.getCurrentBehavior().getHighlightOrderId() == OrderIds.repair);
	}

	private String state() {
		final CUnit target = at(this.building);
		final StringBuilder state = new StringBuilder(tell(target));
		if (!isGone(target)) {
			state.append(" helpers ").append(target.getPowerWorkers()).append(target.getWorker() == null ? " alone" : " led");
		}
		for (final int id : this.workers) {
			final CUnit worker = at(id);
			state.append(" | ").append(isGone(worker) ? "gone" : worker.getCurrentBehavior().getClass().getSimpleName());
		}
		return state.append(" | ").append(money()).toString();
	}

	/** The site counts the helpers that are at work on it, no more and no fewer. */
	private void assertHelpers(final String when) {
		final CUnit target = at(this.building);
		if (isGone(target) || !target.isConstructing()) {
			return;
		}
		int atWork = 0;
		for (final int id : this.workers) {
			final CUnit worker = at(id);
			// one that is stunned at its work goes on with it afterwards and is still counted
			atWork += works(worker) || (!isGone(worker) && (worker.getCurrentBehavior() instanceof CBehaviorStun)) ? 1 : 0;
		}
		final int counted = target.getPowerWorkers() + (target.getWorker() == null ? 0 : 1);
		assertTrue(counted <= atWork, when + ": " + counted + " of " + atWork);
	}

	private String play(final Job job, final Act act, final int moment, final int loaded) throws IOException {
		final String when = job + " " + act + " at " + moment + " loaded " + loaded;
		start(job);
		run(moment);
		if (loaded == 1) {
			saveAndLoad();
		}
		act(act);
		if (loaded == 2) {
			saveAndLoad();
		}
		run(10);
		assertHelpers(when);
		final StringBuilder all = new StringBuilder(state());
		later(act);
		for (int step = 0; step < (15 * SECOND); step++) {
			run(1);
			if ((step % 10) == 0) {
				assertEquals("", accounts(), when + " step " + step);
				assertHelpers(when + " step " + step);
			}
			if (step == (2 * SECOND)) {
				all.append(" THEN ").append(state());
			}
		}
		assertTrue((player(OWNER).getGold() >= 0) && (player(OWNER).getLumber() >= 0), when);
		all.append(" THEN ").append(state());
		for (final int id : this.workers) {
			final CUnit worker = at(id);
			if (act.name().startsWith("WORKER_PAUSED") || act.name().startsWith("WORKER_HIDDEN") || act.name().equals("WORKER_STUNNED")) {
				break;
			}
			assertEquals("", free(worker), when);
		}
		return all.toString();
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void theWorkAndTheAccounts(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Job job : Job.values()) {
			for (final int moment : new int[] { 5, 60 }) {
				cases.add(() -> {
					final String state = play(job, act, moment, 0);
					assertEquals(state, play(job, act, moment, 1), job + " " + moment);
					assertEquals(state, play(job, act, moment, 2), job + " " + moment);
				});
			}
		}
		assertAll(cases);
	}
}
