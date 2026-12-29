package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;

/** Workers of all kinds whose mine, hall, tree or own nature changes in the middle of their work. */
class WorkersToTheEndTest {
	private static final int NEUTRAL = 15;
	private static final int GOLD = 300;

	/** A Peasant, a Wisp and an Acolyte with their mines, trees and halls; nobody works before a test sends it. */
	private static class Yard extends ContinuedGame.Story {
		private static final String BUILDING = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600"
				+ "\ntargType=structure\npathTex=own4\nHP=1500\nrace=human\ndeath=2\nabilList=";
		private static final String TARGETS = "targs1=ground,air,structure,friend,player,neutral,organic,tree,vuln,invu\n";

		CUnit mine, farMine, hall, hauntedMine, otherHauntedMine, peasant, acolyte, wisp;
		CDestructable tree, otherTree;
		Consumer<ContinuedGame> whenPaid;
		boolean allWork;
		/** Orders of a player only count in {@link #before}. */
		Runnable nextOrder;

		@Override
		String units() {
			final String worker = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\ntype=peon\nabilList=";
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n[x002]" + worker + "Ahar\n[x003]" + worker
					+ "Aaha\n[x005]" + worker + "Awha\n[x0h1]" + BUILDING + "Artn\n[x0m1]" + BUILDING + "Agld\n[x0m2]"
					+ BUILDING + "Abgm\n[x0m3]" + BUILDING + "Aegm,Aenc\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=300\ntargType=tree\npathTex=own4";
		}

		@Override
		String abilities() {
			return String.join("\n", "[Agld]", "code=Agld", "levels=1", "DataA1=" + GOLD, "DataB1=0.6", "DataC1=1",
					"[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116", "Dur1=0.5",
					"targs1=ground,tree,structure", "[Artn]", "code=Artn", "levels=1", "DataA1=1", "DataB1=1", "[Aaha]",
					"code=Aaha", "levels=1", "Rng1=250", "Dur1=0.5", TARGETS + "[Abgm]", "code=Abgm", "levels=1",
					"DataA1=10", "DataB1=0.7", "DataC1=5", "DataD1=200", TARGETS + "[Awha]", "code=Awha", "levels=1",
					"DataA1=5", "Dur1=0.9", "Rng1=600", TARGETS + "[Aegm]", "code=Aegm", "levels=1", "DataA1=10",
					"DataB1=0.4", TARGETS + "[Aenc]", "code=Aenc", "levels=1", "DataA1=5", "Rng1=300", "Dur1=0.5",
					TARGETS);
		}

		@Override
		String script() {
			return String.join("\n", "native ConvertPlayerState takes integer i returns playerstate",
					"native ConvertLimitOp takes integer i returns limitop",
					"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real l returns event",
					"function Paid takes nothing returns nothing", "call Say(\"paid\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(1), ConvertLimitOp(4), 1)",
					"call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(2), ConvertLimitOp(4), 1)",
					"call TriggerAddAction(t, function Paid)", "call HearAllUnits()", "endfunction", "");
		}

		@Override
		void placed(final ContinuedGame story) {
			this.tree = story.game.createDestructable(War3ID.fromString("xt01"), 1700, 900, 0, 1, 0);
			this.otherTree = story.game.createDestructable(War3ID.fromString("xt01"), 1700, 1300, 0, 1, 0);
			if (this.whenPaid != null) {
				TestObjects.set(story, "said", new ArrayList<String>() {
					@Override
					public boolean add(final String line) {
						if (line.endsWith("paid") && (Yard.this.whenPaid != null)) {
							final Consumer<ContinuedGame> act = Yard.this.whenPaid;
							Yard.this.whenPaid = null;
							act.accept(story);
						}
						return super.add(line);
					}
				});
			}
		}

		@Override
		void before(final int step, final ContinuedGame story) {
			if (step == 1) {
				this.mine = story.place("x0m1", NEUTRAL, 600, 1000);
				this.farMine = story.place("x0m1", NEUTRAL, 600, 2400);
				this.hall = story.place("x0h1", 0, 1100, 1000);
				story.place("x0h1", 0, 1500, 2300);
				this.hauntedMine = haunted(story, 2600, 1000);
				this.otherHauntedMine = haunted(story, 2600, 2000);
				this.peasant = story.place("x002", 0, 900, 1250);
				this.acolyte = story.place("x003", 0, 2600, 1500);
				this.wisp = story.place("x005", 0, 1600, 1100);
				if (this.allWork) {
					for (int i = 0; i < 3; i++) {
						story.place("x002", 0, 900 + (i * 50), 1400);
					}
				}
			}
			if (this.nextOrder != null) {
				this.nextOrder.run();
				this.nextOrder = null;
			}
			if (this.allWork) {
				workAll(step, story);
			}
		}

		private void workAll(final int step, final ContinuedGame story) {
			if (step == 5) {
				for (int i = 0; i < 3; i++) {
					story.order(story.unit("x002", 0, i), "Ahar", OrderIds.harvest,
							story.unit("x0m1", NEUTRAL, 0).getHandleId(), false);
				}
				final List<CDestructable> trees = story.game.getDestructables();
				story.order(story.unit("x002", 0, 3), "Ahar", OrderIds.harvest, trees.get(1).getHandleId(), false);
				story.order(story.unit("x005", 0, 0), "Awha", OrderIds.wispharvest, trees.get(0).getHandleId(), false);
				story.order(story.unit("x003", 0, 0), "Aaha", OrderIds.acolyteharvest,
						story.unit("x0m2", 0, 0).getHandleId(), false);
			}
			if (step == 70) {
				story.unit("x0h1", 0, 0).kill(story.game);
				story.order(story.unit("x005", 0, 0), "Awha", OrderIds.wispharvest,
						story.game.getDestructables().get(1).getHandleId(), false);
			}
			if (step == 82) {
				story.unit("x002", 0, 1).setTypeId(story.game, War3ID.fromString("x001"), true);
			}
			if (step == 95) {
				story.unit("x002", 0, 0).kill(story.game);
			}
			if (step == 110) {
				story.order(story.unit("x003", 0, 0), "Aaha", OrderIds.acolyteharvest,
						story.unit("x0m2", 0, 1).getHandleId(), false);
				story.unit("x0m1", NEUTRAL, 0).getGoldMineData().setGold(0);
			}
		}

		static CUnit haunted(final ContinuedGame story, final float x, final float y) {
			final CUnit beneath = story.place("x0m1", NEUTRAL, x, y);
			final CUnit haunted = story.place("x0m2", 0, x, y);
			haunted.getOverlayedGoldMineData().setParentMine(beneath, beneath.getGoldMineData());
			beneath.setHidden(true);
			beneath.setPaused(true, story.game);
			return haunted;
		}

		void mineGold(final ContinuedGame story) {
			this.nextOrder = () -> story.order(this.peasant, "Ahar", OrderIds.harvest, this.mine.getHandleId(),
					false);
		}

		int load() {
			return this.peasant.getFirstAbilityOfType(CAbilityHarvest.class).getCarriedResourceAmount();
		}
	}

	private static int gathered(final ContinuedGame story) {
		return story.game.getPlayer(0).getPlayerState(story.game, CPlayerState.GOLD_GATHERED);
	}

	/** Plays on until the condition holds; fails when it does not within 20 seconds. */
	private static void playUntil(final ContinuedGame story, final BooleanSupplier condition) {
		final int end = story.game.getGameTurnTick() + 400;
		while (!condition.getAsBoolean()) {
			assertTrue(story.game.getGameTurnTick() < end, "it never came to that");
			play(story, 1);
		}
	}

	private static void play(final ContinuedGame story, final int steps) {
		for (int i = 0; i < steps; i++) {
			story.playTo(story.game.getGameTurnTick() + 1);
		}
	}

	private ContinuedGame played;

	@AfterEach
	void close() {
		if (this.played != null) {
			this.played.close();
		}
	}

	private ContinuedGame start(final Yard yard) throws Exception {
		final ContinuedGame story = new ContinuedGame(yard);
		this.played = story;
		playUntil(story, () -> yard.wisp != null);
		play(story, 3);
		return story;
	}

	@Test
	void aWorkerWhoseHallFellOnItsWayBringsItsLoadToAnotherOne() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.mineGold(story);
		playUntil(story, () -> yard.load() == 10);
		yard.hall.kill(story.game);
		playUntil(story, () -> gathered(story) == 10);
	}

	@Test
	void aWorkerDoesNotGoBackToAMineThatIsGoneWhileAnotherHasGold() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.mineGold(story);
		playUntil(story, () -> yard.load() == 10);
		yard.mine.kill(story.game);
		playUntil(story, () -> yard.farMine.getGoldMineData().getGold() == (GOLD - 10));
	}

	@Test
	void aWorkerKilledInTheMineTakesNoGoldAndHoldsNoPlace() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.mineGold(story);
		playUntil(story, yard.peasant::isHidden);
		yard.peasant.kill(story.game);
		play(story, 2);
		assertEquals(0, yard.mine.getGoldMineData().getActiveMinerCount());
		assertFalse(yard.peasant.isHidden());
		play(story, 30);
		assertEquals(GOLD, yard.mine.getGoldMineData().getGold());
	}

	@Test
	void aWorkerTurnedIntoAnotherTypeInTheMineComesOutWithoutGold() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.mineGold(story);
		playUntil(story, yard.peasant::isHidden);
		yard.peasant.setTypeId(story.game, War3ID.fromString("x001"), true);
		play(story, 2);
		assertFalse(yard.peasant.isHidden());
		assertFalse(yard.peasant.isInvulnerable());
		play(story, 30);
		assertEquals(GOLD, yard.mine.getGoldMineData().getGold());
		assertFalse(yard.peasant.isMoving());
	}

	@Test
	void aWorkerTurnedIntoAnotherTypeOnItsWayStopsAndHandsNothingOver() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.mineGold(story);
		playUntil(story, () -> yard.load() == 10);
		yard.peasant.setTypeId(story.game, War3ID.fromString("x001"), true);
		play(story, 2);
		assertFalse(yard.peasant.isMoving());
		play(story, 60);
		assertEquals(0, gathered(story));
	}

	@Test
	void anAcolyteTurnedIntoAnotherTypeGivesItsPlaceAtTheMineBack() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.nextOrder = () -> story.order(yard.acolyte, "Aaha", OrderIds.acolyteharvest, yard.hauntedMine.getHandleId(), false);
		playUntil(story, () -> miners(yard.hauntedMine) == 1);
		yard.acolyte.setTypeId(story.game, War3ID.fromString("x001"), true);
		play(story, 2);
		assertEquals(0, miners(yard.hauntedMine));
	}

	@Test
	void anAcolyteSentToAnotherMineGivesItsPlaceAtTheFirstBack() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.nextOrder = () -> story.order(yard.acolyte, "Aaha", OrderIds.acolyteharvest, yard.hauntedMine.getHandleId(), false);
		playUntil(story, () -> miners(yard.hauntedMine) == 1);
		yard.nextOrder = () -> story.order(yard.acolyte, "Aaha", OrderIds.acolyteharvest, yard.otherHauntedMine.getHandleId(), false);
		playUntil(story, () -> miners(yard.otherHauntedMine) == 1);
		assertEquals(0, miners(yard.hauntedMine));
	}

	private static int miners(final CUnit hauntedMine) {
		return (Integer) TestObjects.get(hauntedMine.getFirstAbilityOfType(CAbilityBlightedGoldMine.class),
				"currentActiveMinerCount");
	}

	@Test
	void aWispSentToAnotherTreeLeavesTheFirstToOthers() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		yard.nextOrder = () -> story.order(yard.wisp, "Awha", OrderIds.wispharvest, yard.tree.getHandleId(), false);
		playUntil(story, () -> story.game.isTreeOwned(yard.tree));
		yard.nextOrder = () -> story.order(yard.wisp, "Awha", OrderIds.wispharvest, yard.otherTree.getHandleId(), false);
		playUntil(story, () -> story.game.isTreeOwned(yard.otherTree));
		assertFalse(story.game.isTreeOwned(yard.tree));
	}

	@Test
	void aWispKilledByATriggerOnItsLumberLeavesTheTreeToOthers() throws Exception {
		final Yard yard = new Yard();
		yard.whenPaid = story -> yard.wisp.kill(story.game);
		final ContinuedGame story = start(yard);
		yard.nextOrder = () -> story.order(yard.wisp, "Awha", OrderIds.wispharvest, yard.tree.getHandleId(), false);
		playUntil(story, yard.wisp::isDead);
		play(story, 3);
		assertFalse(story.game.isTreeOwned(yard.tree));
	}

	@Test
	void anOrderGivenByATriggerOnThePaymentIsFollowed() throws Exception {
		final Yard yard = new Yard();
		yard.whenPaid = story -> yard.peasant.order(story.game, OrderIds.move, new AbilityPointTarget(1300, 1500));
		final ContinuedGame story = start(yard);
		yard.mineGold(story);
		playUntil(story, () -> gathered(story) == 10);
		play(story, 2);
		assertTrue(yard.peasant.getCurrentBehavior() instanceof CBehaviorMove);
		assertEquals(OrderIds.move, yard.peasant.getCurrentBehavior().getHighlightOrderId());
		assertEquals(0, yard.load());
		play(story, 80);
		assertEquals(GOLD - 10, yard.mine.getGoldMineData().getGold());
	}

	@Test
	void goldGivenToAHauntedMineByATriggerOnItsPaymentStays() throws Exception {
		final Yard yard = new Yard();
		yard.whenPaid = story -> yard.hauntedMine.getOverlayedGoldMineData().setGold(5000);
		final ContinuedGame story = start(yard);
		yard.nextOrder = () -> story.order(yard.acolyte, "Aaha", OrderIds.acolyteharvest, yard.hauntedMine.getHandleId(), false);
		playUntil(story, () -> gathered(story) == 10);
		assertEquals(5000, yard.hauntedMine.getOverlayedGoldMineData().getGold());
	}

	@Test
	void anAcolyteAtAHauntedMineWithNoMineBeneathGetsNothing() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		final CUnit bare = story.place("x0m2", 0, 2600, 2800);
		play(story, 2);
		yard.nextOrder = () -> story.order(yard.acolyte, "Aaha", OrderIds.acolyteharvest, bare.getHandleId(), false);
		playUntil(story, () -> miners(bare) == 1);
		play(story, 60);
		assertEquals(0, gathered(story));
	}

	@Test
	void anEntangledMineWhoseGoldAScriptPutBelowNothingEndsAsAnEmptyOne() throws Exception {
		final Yard yard = new Yard();
		final ContinuedGame story = start(yard);
		final CUnit entangled = story.place("x0m3", 0, 600, 2400);
		entangled.getOverlayedGoldMineData().setParentMine(yard.farMine, yard.farMine.getGoldMineData());
		yard.farMine.getGoldMineData().setGold(-7);
		final CUnit inside = story.place("x005", 0, 700, 2600);
		play(story, 2);
		entangled.getCargoData().addUnit(entangled, inside);
		inside.setHidden(true);
		playUntil(story, entangled::isDead);
	}

	@Test
	void allKindsOfWorkersGoOnTheSameAfterASaveAtAnyMoment() throws Exception {
		final Yard yard = new Yard();
		yard.allWork = true;
		assertEquals("", ContinuedGame.differences(yard, 8, 160, 4, 320));
	}
}
