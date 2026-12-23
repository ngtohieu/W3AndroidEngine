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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A building under construction, whatever ends it or its builders: who is free again, what is paid back and counted. */
class BuildingSiteLifeTest extends SimulationTestWorld {
	private static final War3ID TOWER = War3ID.fromString("owtw");
	private static final War3ID TREE = War3ID.fromString("etrp");
	private static final War3ID REPAIR = War3ID.fromString("Ahrp");
	private static final int GOLD = 1000;
	private static final int COST = 200;
	private static final float SITE_X = 2560;
	private static final float SITE_Y = 2560;

	private enum Race {
		ORC(TOWER, "opeo"), NIGHT_ELF(TREE, "ewsq"), HUMAN(TOWER, "hpea"), UNDEAD(TOWER, "uaco");

		private final War3ID building;
		private final War3ID worker;

		Race(final War3ID building, final String worker) {
			this.building = building;
			this.worker = War3ID.fromString(worker);
		}
	}

	private enum End {
		CANCELLED, CANCELLED_TWICE, KILLED, REMOVED, BUILDER_KILLED, BUILDER_REMOVED, BUILDER_KILLED_THEN_CANCELLED,
		BUILDER_REMOVED_THEN_CANCELLED, FINISHED
	}

	private enum Loss {
		KILLED, REMOVED, STUNNED_KILLED, STUNNED_REMOVED, STUNNED_STOPPED, GIVEN
	}

	private final List<CUnit> builders = new ArrayList<>();
	private CUnit site;

	@BeforeEach
	void moreTypes() {
		for (final War3ID id : new War3ID[] { TOWER, TREE }) {
			final CUnitType building = type(id, true, 0, 0, 0);
			TestObjects.set(building, "goldCost", COST);
			TestObjects.set(building, "lumberCost", COST / 2);
			TestObjects.set(building, "goldRepairCost", COST);
			TestObjects.set(building, "lumberRepairCost", COST / 2);
			TestObjects.set(building, "repairTime", 60);
			TestObjects.set(building, "buildTime", 20);
			TestObjects.set(building, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(building, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		TestObjects.set(this.types.get(TREE), "classifications", EnumSet.of(CUnitClassification.ANCIENT));
		for (final Race race : Race.values()) {
			TestObjects.set(type(race.worker, false, 1, 0, 0), "foodUsed", 1);
		}
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(Race.ORC.worker)) {
			unit.add(simulation, new CAbilityOrcBuild(id, List.of(TOWER)));
		}
		else if (typeId.equals(Race.NIGHT_ELF.worker)) {
			unit.add(simulation, new CAbilityNightElfBuild(id, List.of(TREE)));
		}
		else if (typeId.equals(Race.UNDEAD.worker)) {
			unit.add(simulation, new CAbilityUndeadBuild(id, List.of(TOWER)));
		}
		else if (typeId.equals(Race.HUMAN.worker)) {
			unit.add(simulation, new CAbilityHumanBuild(id, List.of(TOWER)));
			unit.add(simulation, new CAbilityHumanRepair(simulation.getHandleIdAllocator().createHandleId(), REPAIR, REPAIR,
					EnumSet.of(CTargetType.STRUCTURE), 0f, 0.15f, 0.6f, 0.35f, 1.5f, 50f));
		}
	}

	private CPlayer owner() {
		return this.game.getPlayer(OWNER);
	}

	private CUnit worker(final Race race) {
		final CUnit worker = create(race.worker, OWNER, SITE_X - 400, SITE_Y + (40 * this.builders.size()));
		owner().setUnitFoodUsed(worker, 1);
		this.builders.add(worker);
		return worker;
	}

	/** One worker has started the building; a Human one has a helper. */
	private void start(final Race race) throws IOException {
		makeGame();
		this.builders.clear();
		this.site = null;
		owner().setGold(GOLD);
		owner().setLumber(GOLD);
		TestObjects.set(this.game.getGameplayConstants(), "constructionRefundRate", 0.75f);
		final CUnit builder = worker(race);
		assertTrue(builder.order(this.game, race.building.getValue(), new AbilityPointTarget(SITE_X, SITE_Y)));
		assertEquals(GOLD - COST, owner().getGold());
		for (int i = 0; (i < (10 * SECOND)) && (this.site == null); i++) {
			run(1);
			findSite(race);
		}
		assertTrue(this.site.isConstructing());
		if (race == Race.HUMAN) {
			assertTrue(worker(race).order(this.game, OrderIds.repair, this.site));
		}
	}

	private void findSite(final Race race) {
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.getTypeId().equals(race.building)) {
				this.site = unit;
			}
		}
	}

	private void loadAgain(final Race race) throws IOException {
		final List<Integer> ids = new ArrayList<>();
		this.builders.forEach((worker) -> ids.add(worker.getHandleId()));
		saveAndLoad();
		this.builders.clear();
		ids.forEach((id) -> this.builders.add(this.game.getUnit(id)));
		findSite(race);
	}

	private void end(final End end) {
		final CUnit builder = this.builders.get(0);
		switch (end) {
		case CANCELLED_TWICE:
			this.site.order(this.game, OrderIds.cancel, null);
			// no break
		case CANCELLED:
			this.site.order(this.game, OrderIds.cancel, null);
			break;
		case KILLED:
			this.site.kill(this.game);
			break;
		case REMOVED:
			this.game.removeUnit(this.site);
			break;
		case BUILDER_KILLED:
		case BUILDER_KILLED_THEN_CANCELLED:
			builder.kill(this.game);
			break;
		case BUILDER_REMOVED:
		case BUILDER_REMOVED_THEN_CANCELLED:
			this.game.removeUnit(builder);
			break;
		default:
			break;
		}
		run(SECOND);
		if ((end == End.BUILDER_KILLED_THEN_CANCELLED) || (end == End.BUILDER_REMOVED_THEN_CANCELLED)) {
			this.site.order(this.game, OrderIds.cancel, null);
			run(SECOND);
		}
	}

	private static boolean isGone(final CUnit unit) {
		return (unit == null) || unit.isDead() || unit.isRemovedFromGame();
	}

	private String play(final Race race, final End end, final int steps, final boolean loaded) throws IOException {
		final String when = race + " " + end + " after " + steps + (loaded ? " loaded" : "");
		start(race);
		run(steps);
		if (loaded) {
			loadAgain(race);
		}
		final int goldBefore = owner().getGold();
		end(end);
		final boolean ended = end.name().contains("CANCELLED") || (end == End.KILLED) || (end == End.REMOVED);
		if (ended && (race != Race.HUMAN)) {
			assertEquals(goldBefore + (end.name().contains("CANCELLED") ? (COST * 3) / 4 : 0), owner().getGold(), when);
		}
		if (loaded && !ended) {
			loadAgain(race);
		}
		run(40 * SECOND);
		final StringBuilder state = new StringBuilder("gold " + owner().getGold() + " lumber " + owner().getLumber());
		if (!ended && !isGone(this.site)) {
			state.append(this.site.isConstructing() ? " under construction" : " built").append(this.site.getLife());
		}
		int food = 0;
		for (final CUnit builder : this.builders) {
			if (isGone(builder)) {
				state.append(" gone");
				continue;
			}
			food++;
			state.append(' ').append(builder.getX()).append(',').append(builder.getY());
			assertFalse(builder.isHidden() || builder.isInvulnerable() || builder.isPaused(), when + " inside");
			assertTrue(builder.isIdleForAttack(), when + " busy with " + builder.getCurrentBehavior());
			assertTrue(builder.order(this.game, OrderIds.move, new AbilityPointTarget(2000, 2000)), when);
			assertTrue(builder.getCurrentBehavior() == builder.getMoveBehavior(), when + " deaf");
		}
		assertEquals(food, owner().getFoodUsed(), when + " food");
		if (ended || !this.site.isConstructing()) {
			assertEquals(0, owner().getTechtreeInProgress(race.building), when + " counted as being built");
		}
		return state.toString();
	}

	@ParameterizedTest
	@EnumSource(End.class)
	void everythingIsFreeAndPaidBackOnce(final End end) throws IOException {
		for (final Race race : Race.values()) {
			for (final int steps : new int[] { 1, 50, 200, race == Race.HUMAN ? 230 : 370 }) {
				assertEquals(play(race, end, steps, false), play(race, end, steps, true), race + " " + end + " " + steps);
			}
		}
	}

	@Test
	void aBuildingInNewHandsStillLetsItsBuilderOut() throws IOException {
		for (final Race race : Race.values()) {
			for (final boolean cancelled : new boolean[] { false, true }) {
				final String when = race + (cancelled ? " cancelled" : " finished");
				start(race);
				run(2 * SECOND);
				this.site.changeOwner(this.game, OWNER + 1, true);
				run(SECOND);
				final int gold = owner().getGold();
				if (cancelled) {
					final int newOwnersGold = this.game.getPlayer(OWNER + 1).getGold();
					this.site.order(this.game, OrderIds.cancel, null);
					assertEquals(newOwnersGold + ((COST * 3) / 4), this.game.getPlayer(OWNER + 1).getGold(), when);
					assertEquals(gold, owner().getGold(), when);
				}
				run(40 * SECOND);
				for (final int player : new int[] { OWNER, OWNER + 1 }) {
					assertEquals(0, this.game.getPlayer(player).getTechtreeInProgress(race.building), when);
				}
				assertEquals((race == Race.HUMAN) ? 2 : ((race == Race.NIGHT_ELF) && !cancelled) ? 0 : 1,
						owner().getFoodUsed(), when);
				for (final CUnit builder : this.builders) {
					assertTrue(builder.isRemovedFromGame() || (!builder.isHidden() && builder.isIdleForAttack()), when);
				}
			}
		}
	}

	private void lose(final CUnit builder, final Loss loss) {
		if (loss.name().startsWith("STUNNED")) {
			builder.addStateModBuff(new StateModBuff(StateModBuffType.STUN, 1));
			builder.computeUnitState(this.game, StateModBuffType.STUN);
			run(2);
		}
		switch (loss) {
		case KILLED:
		case STUNNED_KILLED:
			builder.kill(this.game);
			break;
		case REMOVED:
		case STUNNED_REMOVED:
			this.game.removeUnit(builder);
			break;
		case STUNNED_STOPPED:
			builder.order(this.game, OrderIds.stop, null);
			break;
		default:
			builder.changeOwner(this.game, OWNER + 1, true);
			break;
		}
	}

	/** Builders that are gone or taken away are not counted any more: the next one takes the building over for free. */
	@ParameterizedTest
	@EnumSource(Loss.class)
	void theNextWorkerTakesOverFromLostBuilders(final Loss loss) throws IOException {
		start(Race.HUMAN);
		run(3 * SECOND);
		assertEquals(1, this.site.getPowerWorkers());
		this.builders.forEach((builder) -> lose(builder, loss));
		run(2);
		assertEquals(null, this.site.getWorker());
		assertEquals(0, this.site.getPowerWorkers());
		final int gold = owner().getGold();
		final CUnit next = worker(Race.HUMAN);
		assertTrue(next.order(this.game, OrderIds.repair, this.site));
		run(25 * SECOND);
		assertFalse(this.site.isConstructing());
		assertEquals(gold, owner().getGold());
	}

	/** What was counted as being built is counted as what it has become, and no longer as what it was. */
	@Test
	void aSiteThatBecomesAnotherTypeIsCountedAsThatType() throws IOException {
		for (final Race race : Race.values()) {
			for (final End end : new End[] { End.CANCELLED, End.KILLED, End.REMOVED, End.FINISHED }) {
				final String when = race + " " + end;
				start(race);
				run(2 * SECOND);
				final War3ID other = race.building.equals(TREE) ? TOWER : TREE;
				this.site.setTypeId(this.game, other, true);
				assertEquals(0, owner().getTechtreeInProgress(race.building), when);
				assertEquals(1, owner().getTechtreeInProgress(other), when);
				assertEquals(0, owner().getTechtreeUnlocked(other), when);
				assertTrue(this.site.isConstructing(), when);
				final int gold = owner().getGold();
				end(end);
				assertEquals(gold + (end == End.CANCELLED ? (COST * 3) / 4 : 0) - ((race == Race.HUMAN) && (end == End.FINISHED)
						? gold - owner().getGold() : 0), owner().getGold(), when);
				run(40 * SECOND);
				for (final War3ID id : new War3ID[] { TOWER, TREE }) {
					assertEquals(0, owner().getTechtreeInProgress(id), when + " " + id);
					assertEquals((end == End.FINISHED) && id.equals(other) ? 1 : 0, owner().getTechtreeUnlocked(id),
							when + " " + id);
				}
				for (final CUnit builder : this.builders) {
					assertTrue(isGone(builder) || (!builder.isHidden() && builder.isIdleForAttack()), when);
				}
			}
		}
	}
}
