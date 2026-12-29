package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/** Buildings of all kinds from the order of a worker on, while orders and scripts come in between. */
class BuildingsToTheEndTest {
	private static final int MONEY = 1000;
	private static final int COST = 100;
	private static final int FOOD = 2;
	private static final War3ID SITE = War3ID.fromString("x0b2");
	private static final int CONSTRUCT_START = 26;
	private static final int CONSTRUCT_FINISH = 28;

	/** A worker of the race and what it can build, each building for the same price. */
	private static class Yard extends ContinuedGame.Story {
		private static final String BUILDING = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600"
				+ "\ntargType=structure\ntype=mechanical\npathTex=own4\nrace=human\ndeath=2\npreventPlace=unbuildable"
				+ "\ngoldRep=100\nlumberRep=50\nreptm=6\n";

		private final String race;
		CUnit worker;
		/** Orders of a player only count in {@link #before}. */
		Runnable nextOrder;
		/** What a trigger does at the first event of that number. */
		int actsAt = -1;
		Runnable act;

		Yard(final String race) {
			this.race = race;
		}

		@Override
		String units() {
			return "[xw01]\n" + OldSaveWorld.FIGHTER.replace("race=human", "race=" + this.race)
					+ "\nacquire=0\ntype=peon\nBuilds=x0b2\nabilList=Ahrp\n[x0b2]" + BUILDING + "HP=500\ngoldcost=" + COST
					+ "\nlumbercost=" + COST + "\nbldtm=3\nfused=" + FOOD + "\n[x001]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\ngoldcost=10\nbldtm=2\nRequires=x0b2\n[x0b1]" + BUILDING
					+ "HP=1500\nTrains=x001\nUpgrade=x0b3\ngoldcost=100\n[x0b3]" + BUILDING
					+ "HP=2000\nTrains=x001\ngoldcost=250\nbldtm=3\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[Ahrp]", "code=Arep", "levels=1", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15",
					"DataD1=0.6", "Rng1=50", "targs1=ground,structure,mechanical,friend,vuln,invu", "");
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nConstructionRefundRate=0.75\nUpgradeRefundRate=0.75";
		}

		@Override
		void placed(final ContinuedGame story) {
			TestObjects.set(story, "said", new ArrayList<String>() {
				@Override
				public boolean add(final String line) {
					if (line.contains(" event " + Yard.this.actsAt + " ")) {
						Yard.this.actsAt = -1;
						Yard.this.act.run();
					}
					return super.add(line);
				}
			});
		}

		@Override
		void before(final int step, final ContinuedGame story) {
			if (step == 1) {
				final CPlayer player = story.game.getPlayer(0);
				player.setGold(MONEY);
				player.setLumber(MONEY);
				player.setFoodCap(100);
				this.worker = story.place("xw01", 0, 1024, 1700);
			}
			if (this.nextOrder != null) {
				this.nextOrder.run();
				this.nextOrder = null;
			}
		}
	}

	/** Workers start, help, stop, repair and start again beside a hall that trains, is upgraded and is upgraded no more. */
	private static final class BusyYard extends Yard {
		BusyYard(final String race) {
			super(race);
		}

		@Override
		void placed(final ContinuedGame story) {
		}

		@Override
		void before(final int step, final ContinuedGame story) {
			super.before(step, story);
			if (step == 1) {
				story.place("xw01", 0, 1200, 1700);
				story.place("xw01", 0, 800, 1700);
				story.place("x0b1", 0, 400, 1024);
				story.place("x0b2", 0, 2400, 2400);
			}
			if (step < 4) {
				return;
			}
			final CUnit first = story.unit("xw01", 0, 0);
			final CUnit second = story.unit("xw01", 0, 1);
			final CUnit third = story.unit("xw01", 0, 2);
			switch (step) {
			case 4 -> build(story, first, 1024, 2048, false);
			case 5 -> build(story, first, 1536, 2048, true);
			case 6 -> build(story, second, 1024, 2048, false);
			case 7 -> build(story, third, 512, 2048, false);
			case 40 -> repair(story, second, sites(story));
			case 60 -> build(story, first, 1536, 1536, true);
			case 90 -> repair(story, third, sites(story));
			case 100 -> second.order(story.game, OrderIds.stop, null);
			default -> {
			}
			}
			final CUnit hall = hall(story);
			switch (step) {
			case 8, 9 -> hall.queueTrainingUnit(story.game, War3ID.fromString("x001"));
			case 95, 130 -> hall.order(story.game, War3ID.fromString("x0b3").getValue(), null);
			case 110 -> hall.order(story.game, OrderIds.cancel, null);
			case 115 -> hall.setLife(story.game, 900);
			case 116 -> repair(story, second, hall);
			default -> {
			}
			}
		}

		private static CUnit hall(final ContinuedGame story) {
			for (final CUnit unit : story.game.getUnits()) {
				final String type = unit.getTypeId().toString();
				if (type.equals("x0b1") || type.equals("x0b3")) {
					return unit;
				}
			}
			throw new AssertionError("the hall is gone");
		}

		private static CUnit sites(final ContinuedGame story) {
			CUnit site = hall(story);
			for (final CUnit unit : story.game.getUnits()) {
				if (unit.isConstructing() && !unit.isUpgrading()) {
					site = unit;
				}
			}
			return site;
		}

		private static void build(final ContinuedGame story, final CUnit worker, final float x, final float y,
				final boolean queued) {
			story.order(worker, worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getClass().getSimpleName(),
					SITE.getValue(), x, y, queued);
		}

		private static void repair(final ContinuedGame story, final CUnit worker, final CUnit target) {
			story.order(worker, "CAbilityHumanRepair", OrderIds.repair, target.getHandleId(), false);
		}
	}

	private Yard yard;
	private ContinuedGame story;

	@AfterEach
	void close() {
		if (this.story != null) {
			this.story.close();
		}
	}

	private void start(final String race) throws Exception {
		close();
		this.yard = new Yard(race);
		this.story = new ContinuedGame(this.yard);
		play(4);
	}

	private void play(final int steps) {
		this.story.playTo(this.story.game.getGameTurnTick() + steps);
	}

	/** Plays on until the condition holds; fails when it does not within 20 seconds. */
	private void playUntil(final BooleanSupplier condition) {
		final int end = this.story.game.getGameTurnTick() + 400;
		while (!condition.getAsBoolean()) {
			assertTrue(this.story.game.getGameTurnTick() < end, "it never came to that");
			play(1);
		}
	}

	private void orderSite(final float x, final float y) {
		this.yard.nextOrder = () -> this.story.order(this.yard.worker,
				this.yard.worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getClass().getSimpleName(),
				SITE.getValue(), x, y, false);
	}

	private List<CUnit> living(final War3ID type) {
		final List<CUnit> living = new ArrayList<>();
		for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().equals(type) && !unit.isDead()) {
				living.add(unit);
			}
		}
		return living;
	}

	private int sites() {
		return living(SITE).size();
	}

	private CUnit site() {
		return living(SITE).get(0);
	}

	private void assertPaidFor(final int buildings, final String when) {
		final CPlayer player = this.story.game.getPlayer(0);
		assertEquals(MONEY - (buildings * COST), player.getGold(), when + " gold");
		assertEquals(MONEY - (buildings * COST), player.getLumber(), when + " lumber");
		assertEquals(buildings * FOOD, player.getFoodUsed(), when + " food");
	}

	@Test
	void anAcolyteSentToAnotherSiteWhileItStillSummonsPaysForBoth() throws Exception {
		start("undead");
		orderSite(1024, 2048);
		playUntil(() -> sites() == 1);
		play(5);
		orderSite(1536, 2048);
		play(2);
		assertPaidFor(2, "on the way");
		playUntil(() -> sites() == 2);
		play(100);
		assertPaidFor(2, "built");
	}

	@Test
	void aWorkerSentToAnotherSiteByATriggerAsItsBuildingIsFinishedPaysForBoth() throws Exception {
		for (final String race : new String[] { "human", "orc", "undead", "nightelf" }) {
			start(race);
			this.yard.actsAt = CONSTRUCT_FINISH;
			this.yard.act = () -> this.yard.worker.order(this.story.game, SITE.getValue(), new AbilityPointTarget(1536, 2048));
			orderSite(1024, 2048);
			playUntil(() -> sites() == 2);
			play(5);
			assertPaidFor(2, race);
		}
	}

	private List<Integer> spellEvents() {
		final List<Integer> events = new ArrayList<>();
		for (final String line : this.story.said) {
			final String[] words = line.split(" ");
			if (words[1].equals("event") && SpellStage.OF_A_CAST.contains(Integer.parseInt(words[2]))
					&& words[4].equals(String.valueOf(this.yard.worker.getHandleId()))) {
				events.add(Integer.parseInt(words[2]));
			}
		}
		this.story.said.clear();
		return events;
	}

	@Test
	void aPeasantCastsItsRepairOnTheBuildingItStarts() throws Exception {
		start("human");
		orderSite(1024, 2048);
		playUntil(() -> sites() == 1);
		play(5);
		assertEquals(List.of(SpellStage.CHANNEL, SpellStage.CAST, SpellStage.EFFECT), spellEvents(), "started");
		play(80);
		assertFalse(site().isConstructing());
		assertEquals(List.of(SpellStage.FINISH, SpellStage.ENDCAST), spellEvents(), "built");

		orderSite(1536, 2048);
		playUntil(() -> sites() == 2);
		play(5);
		spellEvents();
		this.yard.worker.order(this.story.game, OrderIds.stop, null);
		play(5);
		assertEquals(List.of(SpellStage.ENDCAST), spellEvents(), "stopped");
		// Who comes back to a building or repairs one does so without a spell.
		this.yard.worker.order(this.story.game, OrderIds.repair, living(SITE).get(1));
		play(100);
		assertFalse(living(SITE).get(1).isConstructing());
		assertEquals(List.of(), spellEvents(), "gone on");

		for (final int event : SpellStage.OF_A_CAST.subList(0, 3)) {
			start("human");
			this.yard.actsAt = event;
			this.yard.act = () -> this.yard.worker.order(this.story.game, OrderIds.move, new AbilityPointTarget(300, 300));
			orderSite(1024, 2048);
			playUntil(() -> sites() == 1);
			play(5);
			final List<Integer> heard = spellEvents();
			assertEquals(SpellStage.OF_A_CAST.indexOf(event) + 2, heard.size(), heard.toString());
			assertTrue(heard.contains(SpellStage.ENDCAST), heard.toString());
			assertNull(site().getWorker());
		}
	}

	@Test
	void aBuilderToldToRepairItsNewSiteInTheStartEventBuildsItAtFullSpeed() throws Exception {
		start("human");
		this.yard.actsAt = CONSTRUCT_START;
		this.yard.act = () -> this.yard.worker.order(this.story.game, OrderIds.repair, site());
		orderSite(1024, 2048);
		playUntil(() -> sites() == 1);
		play(5);
		assertSame(this.yard.worker, site().getWorker());
		assertEquals(0, site().getPowerWorkers());
		// 3 seconds, 5 steps of them gone
		play(56);
		assertFalse(site().isConstructing());
		assertPaidFor(1, "built");
	}

	@Test
	void aHeldWorkerGetsThePriceOfASiteOutOfItsReachBack() throws Exception {
		for (final String race : new String[] { "human", "orc", "undead", "nightelf" }) {
			start(race);
			this.yard.worker.addStateModBuff(new StateModBuff(StateModBuffType.SNARED, 1));
			this.yard.worker.computeUnitState(this.story.game, StateModBuffType.SNARED);
			orderSite(1024, 2048);
			play(3);
			assertPaidFor(0, race);
			assertEquals(0, sites(), race);
		}
	}

	@Test
	void aUnitIsTrainedOnlyWhileItsRequirementStands() throws Exception {
		start("human");
		final CUnit hall = finished("x0b1", 400, 1024);
		final CUnit first = finished("x0b2", 2400, 2400);
		final CUnit second = finished("x0b2", 2400, 1800);
		assertTrue(canTrain(hall));
		first.kill(this.story.game);
		assertTrue(canTrain(hall), "one of two is left");
		hall.queueTrainingUnit(this.story.game, War3ID.fromString("x001"));
		second.changeOwner(this.story.game, 1, true);
		assertFalse(canTrain(hall), "the last one was given away");
		play(50);
		assertEquals(1, living(War3ID.fromString("x001")).size(), "what was in training is finished");
		orderSite(1024, 2048);
		playUntil(() -> living(SITE).size() == 2);
		play(10);
		assertFalse(canTrain(hall), "under construction");
		play(60);
		assertTrue(canTrain(hall), "built again");
		second.changeOwner(this.story.game, 0, true);
		for (final CUnit building : living(SITE)) {
			assertTrue(canTrain(hall));
			this.story.game.removeUnit(building);
		}
		play(1);
		assertFalse(canTrain(hall), "all removed");
	}

	/** A building as a script makes it, counted by its player. */
	private CUnit finished(final String type, final float x, final float y) {
		this.story.game.getPlayer(0).addTechtreeUnlocked(this.story.game, War3ID.fromString(type));
		return this.story.place(type, 0, x, y);
	}

	private boolean canTrain(final CUnit hall) {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		hall.getFirstAbilityOfType(CAbilityQueue.class).checkCanUse(this.story.game, hall, 0,
				War3ID.fromString("x001").getValue(), false, receiver);
		return receiver.isOk();
	}

	@Test
	void theSameAfterASaveAtAnyOtherStep() throws IOException {
		for (final String race : new String[] { "human", "orc", "undead", "nightelf" }) {
			assertEquals("", ContinuedGame.differences(new BusyYard(race), 4, 230, 2, 260), race);
		}
	}
}
