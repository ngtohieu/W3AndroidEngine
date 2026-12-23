package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** What a player pays and gets back, whatever the triggers do between the order, the payment and the refund. */
class PaymentsToTheEndTest {
	private static final int START = 1000;
	private static final War3ID SOLDIER = War3ID.fromString("x001");
	private static final War3ID GUARD = War3ID.fromString("x003");
	private static final War3ID TOWER = War3ID.fromString("x0b2");
	private static final War3ID KEEP = War3ID.fromString("x0b3");
	private static final War3ID WEAPONS = War3ID.fromString("Rx01");

	/** A barracks that upgrades, an altar with a dead hero and a worker that builds towers. */
	private static class Base extends ContinuedGame.Story {
		private static final String BUILDING = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600"
				+ "\ntargType=structure\ntype=mechanical\npathTex=own4\nrace=human\ndeath=2\npreventPlace=unbuildable\n";

		CUnit barracks, altar, worker, hero;
		/** What a trigger does at the next event whose line ends so. */
		String when;
		Consumer<ContinuedGame> act;
		boolean busy;

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nlumbercost=20\n";
			return "[x001]" + unit + "bldtm=1\n[x003]" + unit + "fused=3\n[x002]" + unit + "fused=1\nBuilds=x0b2\n[Xh01]"
					+ unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=100\nPropernames=First\nnameCount=1\nfused=5\n"
					+ "goldcost=400\nlumbercost=100\nbldtm=2\n[x0b1]" + BUILDING
					+ "HP=1500\nTrains=x001,x003\nResearches=Rx01\ngoldcost=100\nlumbercost=40\nUpgrade=x0b3\n[x0b3]"
					+ BUILDING + "HP=2000\nfused=3\ngoldcost=350\nlumbercost=90\nbldtm=2\n[x0b2]" + BUILDING
					+ "HP=500\ngoldcost=100\nlumbercost=30\nbldtm=2\nfused=1\n[x0b4]" + BUILDING + "HP=800\nRevive=1\n";
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=3\ngoldbase=50\ngoldmod=70\nlumberbase=10\nlumbermod=30\ntimebase=2\n"
					+ "race=human\neffect1=ratx\nbase1=2\nmod1=2";
		}

		@Override
		String misc() {
			return "HeroReviveLifeFactor=1\nReviveBaseFactor=0.4\nReviveLevelFactor=0.1\nReviveLumberFactor=0.5\n"
					+ "ReviveTimeFactor=1\nReviveMaxTimeFactor=2\nHeroMaxReviveTime=120\nReviveMaxFactor=4\n"
					+ "FoodCeiling=100\nConstructionRefundRate=0.75\nUpgradeRefundRate=0.75";
		}

		@Override
		String script() {
			return String.join("\n", "native ConvertPlayerState takes integer i returns playerstate",
					"native ConvertLimitOp takes integer i returns limitop",
					"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real l returns event",
					"function Food takes nothing returns nothing", "call Say(\"food\")", "endfunction",
					"function Gold takes nothing returns nothing", "call Say(\"gold\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(5), ConvertLimitOp(3), 4)",
					"call TriggerAddAction(t, function Food)", "set t = CreateTrigger()",
					"call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(1), ConvertLimitOp(3), 0)",
					"call TriggerAddAction(t, function Gold)", "call HearAllUnits()", "endfunction", "");
		}

		@Override
		void placed(final ContinuedGame story) {
			TestObjects.set(story, "said", new ArrayList<String>() {
				@Override
				public boolean add(final String line) {
					final Consumer<ContinuedGame> next = Base.this.act;
					if ((next != null) && line.contains(Base.this.when)) {
						Base.this.act = null;
						next.accept(story);
					}
					return super.add(line);
				}
			});
		}

		@Override
		void before(final int step, final ContinuedGame story) {
			if (step == 1) {
				final CPlayer player = story.game.getPlayer(0);
				player.setGold(START);
				player.setLumber(START);
				player.setFoodCap(60);
				this.barracks = story.place("x0b1", 0, 1000, 1000);
				this.altar = story.place("x0b4", 0, 1800, 1000);
				this.worker = story.place("x002", 0, 1000, 1900);
				this.hero = story.place("Xh01", 0, 1700, 1300);
				player.setUnitFoodUsed(this.worker, 1);
				player.setUnitFoodUsed(this.hero, 5);
			}
			if (step == 2) {
				this.hero.kill(story.game);
			}
			if (this.busy && (step >= 10)) {
				orderAll(step, story);
			}
		}

		private void orderAll(final int step, final ContinuedGame story) {
			final CUnit trainer = story.unit("x0b1", 0, 0);
			if (step == 10) {
				trainer.queueTrainingUnit(story.game, SOLDIER);
				trainer.queueResearch(story.game, WEAPONS);
				trainer.queueTrainingUnit(story.game, GUARD);
				story.unit("x0b4", 0, 0).queueRevivingHero(story.game, story.unit("Xh01", 0, 0));
			}
			if (step == 20) {
				story.game.getPlayer(0).setTechResearched(story.game, WEAPONS, 1);
				final CUnit dead = story.unit("Xh01", 0, 0);
				dead.getHeroData().setHeroLevel(story.game, dead, 5, false);
			}
			if (step == 24) {
				trainer.cancelBuildQueueItem(story.game, 1);
				story.unit("x0b4", 0, 0).cancelBuildQueueItem(story.game, 0);
			}
		}
	}

	private final Base base = new Base();
	private ContinuedGame story;
	private CPlayer player;

	private void begin() throws Exception {
		this.story = new ContinuedGame(this.base);
		this.story.playTo(3);
		this.player = this.story.game.getPlayer(0);
	}

	@AfterEach
	void close() {
		if (this.story != null) {
			this.story.close();
		}
	}

	private void onNext(final String event, final Consumer<ContinuedGame> act) {
		this.base.when = event;
		this.base.act = act;
	}

	private void assertMoney(final int gold, final int lumber) {
		assertEquals(gold + "/" + lumber, this.player.getGold() + "/" + this.player.getLumber());
	}

	private void order(final CUnit unit, final int orderId, final AbilityTarget target) {
		unit.order(this.story.game, orderId, target);
	}

	private void onNextOrder(final Consumer<ContinuedGame> act) {
		onNext("order ", act);
	}

	@Test
	void aWorkerKilledInItsOrderEventPaysForNoBuilding() throws Exception {
		begin();
		onNextOrder(game -> this.base.worker.kill(game.game));
		order(this.base.worker, TOWER.getValue(), new AbilityPointTarget(1000, 2300));
		this.story.playTo(10);
		assertMoney(START, START);
		assertEquals(0, this.player.getFoodUsed());
	}

	@Test
	void aBuildingKilledInItsOrderEventTakesNothingIntoItsQueue() throws Exception {
		begin();
		onNextOrder(game -> this.base.barracks.kill(game.game));
		order(this.base.barracks, SOLDIER.getValue(), null);
		this.story.playTo(10);
		assertMoney(START, START);
		assertEquals(1, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(SOLDIER));
	}

	@Test
	void aBuildingKilledInTheOrderEventOfItsUpgradeUsesNoFood() throws Exception {
		begin();
		onNextOrder(game -> this.base.barracks.kill(game.game));
		order(this.base.barracks, KEEP.getValue(), null);
		this.story.playTo(10);
		assertMoney(START, START);
		assertEquals(1, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(KEEP));
	}

	/** The food goes back at the end of the step, the price at once. */
	@Test
	void aWorkerRemovedOnItsWayIsPaidBack() throws Exception {
		begin();
		order(this.base.worker, TOWER.getValue(), new AbilityPointTarget(1000, 2300));
		this.story.playTo(6);
		assertEquals(2, this.player.getFoodUsed());
		this.story.game.removeUnit(this.base.worker);
		this.story.playTo(8);
		assertEquals(0, this.player.getFoodUsed());
		assertMoney(START, START);
	}

	@Test
	void eachItemIsPaidBackOnceWhenTheFoodEventOfTheNextOneKillsTheBuilding() throws Exception {
		begin();
		this.base.barracks.queueTrainingUnit(this.story.game, SOLDIER);
		this.base.barracks.queueTrainingUnit(this.story.game, GUARD);
		this.base.barracks.queueTrainingUnit(this.story.game, SOLDIER);
		onNext("food", game -> this.base.barracks.kill(game.game));
		this.base.barracks.cancelBuildQueueItem(this.story.game, 0);
		assertNull(this.base.act, "no food event");
		assertMoney(START, START);
		assertEquals(1, this.player.getFoodUsed());
	}

	@Test
	void anItemCancelledInTheEventOfTheFoodItTakesCostsNothing() throws Exception {
		begin();
		onNext("food", game -> this.base.barracks.cancelBuildQueueItem(game.game, 0));
		this.base.barracks.queueTrainingUnit(this.story.game, GUARD);
		assertNull(this.base.act, "no food event");
		assertMoney(START, START);
		assertEquals(1, this.player.getFoodUsed());
		assertNull(this.base.barracks.getBuildQueue()[0]);
	}

	@Test
	void aRevivalCancelledInTheEventOfItsFoodCostsNothingAndCanBeOrderedAgain() throws Exception {
		begin();
		onNext("food", game -> this.base.altar.cancelBuildQueueItem(game.game, 0));
		this.base.altar.queueRevivingHero(this.story.game, this.base.hero);
		assertMoney(START, START);
		assertFalse(this.base.hero.getHeroData().isReviving());
		this.base.altar.queueRevivingHero(this.story.game, this.base.hero);
		assertMoney(START - 160, START);
	}

	@Test
	void anUpgradeCancelledInTheEventOfItsFoodCostsNothing() throws Exception {
		begin();
		onNext("food", game -> order(this.base.barracks, OrderIds.cancel, null));
		this.base.barracks.beginUpgrade(this.story.game, KEEP);
		assertNull(this.base.act, "no food event");
		assertMoney(START, START);
		assertFalse(this.base.barracks.isUpgrading());
		assertEquals(0, this.player.getTechtreeInProgress(KEEP));
		assertEquals(1, this.player.getFoodUsed());
	}

	/** The food is taken first and its event spends the money. */
	private void assertNothingStartsWhenTheFoodEventSpendsTheMoney(final Runnable order) {
		onNext("food", game -> {
			this.player.setGold(30);
			this.player.setLumber(30);
		});
		order.run();
		assertNull(this.base.act, "no food event");
		assertMoney(30, 30);
		assertEquals(1, this.player.getFoodUsed());
	}

	@Test
	void aUnitWhoseFoodEventSpendsTheMoneyIsNotTrained() throws Exception {
		begin();
		assertNothingStartsWhenTheFoodEventSpendsTheMoney(
				() -> this.base.barracks.queueTrainingUnit(this.story.game, GUARD));
		assertNull(this.base.barracks.getBuildQueue()[0]);
		assertEquals(0, this.player.getTechtreeInProgress(GUARD));
	}

	@Test
	void aHeroWhoseFoodEventSpendsTheMoneyIsNotRevived() throws Exception {
		begin();
		assertNothingStartsWhenTheFoodEventSpendsTheMoney(
				() -> this.base.altar.queueRevivingHero(this.story.game, this.base.hero));
		assertFalse(this.base.hero.getHeroData().isReviving());
	}

	@Test
	void anUpgradeWhoseFoodEventSpendsTheMoneyDoesNotBegin() throws Exception {
		begin();
		assertNothingStartsWhenTheFoodEventSpendsTheMoney(
				() -> this.base.barracks.beginUpgrade(this.story.game, KEEP));
		assertFalse(this.base.barracks.isUpgrading());
	}

	@Test
	void lumberSpentInTheEventOfTheGoldGivenAwayIsNotGivenToo() throws Exception {
		begin();
		onNext("gold", game -> this.player.setLumber(100));
		new CPlayerUnitOrderExecutor(this.story.game, 0).transferResources(1, 300, 400);
		assertMoney(START - 300, 0);
		assertEquals(300, this.story.game.getPlayer(1).getGold());
		assertEquals(100, this.story.game.getPlayer(1).getLumber());
	}

	/** Upkeep is that of the food used when the gold arrives, also when the unit over the limit died in the same step. */
	@Test
	void goldIsTaxedByTheFoodUsedWhenItArrives() throws Exception {
		begin();
		this.player.setFoodUsed(50);
		assertEquals(100, this.player.addHarvestedGold(this.story.game, 100));
		this.player.setFoodUsed(51);
		assertEquals(70, this.player.addHarvestedGold(this.story.game, 100));
		this.player.setFoodUsed(50);
		assertEquals(100, this.player.addHarvestedGold(this.story.game, 100));
		assertMoney(START + 270, START);
	}

	@Test
	void theQueuesStayInASavedGame() throws Exception {
		this.base.busy = true;
		assertEquals("", ContinuedGame.differences(this.base, 8, 60, 3, 120));
	}
}
