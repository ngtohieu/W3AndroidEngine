package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Buildings that train, research, are upgraded and revive, while a script interferes inside the events of just that.
 * Whatever it does, a thing is paid once, given back once and made once, and what the players count is what there is.
 */
class ProductionInItsEventsTest {
	private enum Act {
		NOTHING, KILL, REMOVE, HIDE, PAUSE, GIVE_AWAY, OTHER_TYPE, CANCEL, CANCEL_TWICE, ORDER_AGAIN, NO_GOLD, NO_LUMBER,
		FULL_FOOD, NO_FOOD_CAP, LEVEL_UP, LEVEL_DOWN, NO_MAXIMUM, KILL_MADE, REMOVE_MADE, GIVE_MADE, REVIVE_HERO,
		REMOVE_HERO, KILL_OTHER_LAB, CANCEL_AND_ORDER, KILL_ALL
	}

	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_START,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_CANCEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_START, JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_CANCEL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_START,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_CANCEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_START, JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_CANCEL,
			JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER };
	/** The player's states a script can wait for, by their numbers. */
	private static final String[] STATES = { "gold 1", "lumber 2", "cap 4", "used 5" };

	private static final War3ID TECH = War3ID.fromString("Rx01");
	private static final int ALL_GOLD = 100000;

	private static class Town extends ContinuedGame.Story {
		private static final String BUILDING = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "sight=900",
				"nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2",
				"preventPlace=unbuildable", "HP=1500", "goldcost=100", "lumbercost=50");

		@Override
		String units() {
			final String soldier = OldSaveWorld.FIGHTER.replace("bldtm=20", "bldtm=2") + "\nacquire=0\nlumbercost=10\n";
			return String.join("\n", "[x001]", soldier, "upgrades=Rx01", "[Xh01]", soldier, "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "fused=5", "bldtm=4", "[x0b1]",
					BUILDING, "Trains=x001", "Researches=Rx01", "fmade=9", "bldtm=10", "Upgrade=x0b3", "[x0b3]", BUILDING,
					"fmade=20", "goldcost=200", "bldtm=4", "Trains=x001", "Researches=Rx01", "[x0b4]", BUILDING, "Revive=1",
					"[x0b5]", BUILDING, "fmade=9");
		}

		@Override
		String upgrades() {
			return String.join("\n", "[Rx01]", "class=melee", "maxlevel=9", "goldbase=10", "lumberbase=5", "timebase=3",
					"race=human", "effect1=ratx", "base1=2", "mod1=2");
		}

		@Override
		String misc() {
			return String.join("\n", "ReviveBaseFactor=1", "ReviveTimeFactor=1", "ReviveMaxTimeFactor=2",
					"HeroMaxReviveTime=120", "ReviveMaxFactor=4", "FoodCeiling=100", "ReviveRefundRate=1", "TrainRefundRate=1",
					"ResearchRefundRate=1", "UpgradeRefundRate=1", "DissipateTime=1", "HeroReviveLifeFactor=1");
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(String.join("\n", "type playerstate extends handle",
					"type limitop extends eventid", "native ConvertPlayerState takes integer i returns playerstate",
					"native ConvertLimitOp takes integer i returns limitop",
					"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real v returns event",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native IssueImmediateOrderById takes unit u, integer id returns boolean",
					"native IssueTargetOrderById takes unit u, integer id, widget t returns boolean",
					"native SetPlayerTechResearched takes player p, integer id, integer n returns nothing",
					"native BlzDecPlayerTechResearched takes player p, integer id, integer n returns nothing",
					"native SetPlayerTechMaxAllowed takes player p, integer id, integer n returns nothing",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean", ""));
			final StringBuilder main = new StringBuilder(
					"function main takes nothing returns nothing\nlocal trigger t\ncall HearAllUnits()\n");
			for (final String state : STATES) {
				final String[] name = state.split(" ");
				script.append("function On").append(name[0]).append(" takes nothing returns nothing\ncall Say(\"")
						.append(state).append("\")\nendfunction\n");
				main.append("set t = CreateTrigger()\ncall TriggerAddAction(t, function On").append(name[0])
						.append(")\ncall TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(").append(name[1])
						.append("), ConvertLimitOp(4), -1.0)\n");
			}
			return script.append(main).append("set t = null\nendfunction\n").toString();
		}
	}

	private static final class Scene extends Town {
		private final String event;
		private final int time;
		private final Act act;
		private final int place;
		private int heard;
		private boolean acted;
		private boolean acting;
		/** The buildings: one that trains, two that research, one that is upgraded, two that revive. */
		private final List<CUnit> buildings = new ArrayList<>();
		private final List<CUnit> heroes = new ArrayList<>();
		/** A lab of the other player: with one that is given away, it has two that research the same. */
		private CUnit otherLab;
		private final Set<Object> begun = Collections.newSetFromMap(new IdentityHashMap<>());
		private final List<String> order = new ArrayList<>();
		private int spent;
		private int lost;
		private int revivedByScript;
		private int foodUsedMoved;
		private int foodCapMoved;
		private final Map<String, Integer> finished = new LinkedHashMap<>();

		Scene(final String event, final int time, final Act act, final int place) {
			this.event = event;
			this.time = time;
			this.act = act;
			this.place = place;
		}

		private static CUnit put(final ContinuedGame game, final String type, final float x, final float y) {
			final CUnit unit = game.place(type, 0, x, y);
			final CPlayer player = game.game.getPlayer(0);
			player.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			player.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			player.addTechtreeUnlocked(game.game, unit.getTypeId());
			return unit;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final CPlayer player = game.game.getPlayer(0);
			if (step == 1) {
				player.setGold(ALL_GOLD);
				player.setLumber(ALL_GOLD);
				game.game.getPlayer(1).setFoodCap(100);
				game.game.getPlayer(1).setGold(ALL_GOLD);
				game.game.getPlayer(1).setLumber(ALL_GOLD);
				for (int i = 0; i < 4; i++) {
					this.buildings.add(put(game, "x0b1", 700 + (i * 300), 1600));
				}
				this.buildings.add(put(game, "x0b4", 700, 1100));
				this.buildings.add(put(game, "x0b4", 1300, 1100));
				this.otherLab = game.place("x0b1", 1, 2200, 1600);
				game.game.getPlayer(1).setUnitFoodMade(this.otherLab, 9);
				game.game.getPlayer(1).addTechtreeUnlocked(game.game, this.otherLab.getTypeId());
				this.heroes.add(put(game, "Xh01", 600, 700));
				this.heroes.add(put(game, "Xh01", 800, 700));
			}
			if (step == 3) {
				for (final CUnit hero : this.heroes) {
					hero.kill(game.game);
				}
			}
			if (step == 140) {
				// more than the queue holds
				for (int i = 0; i < 8; i++) {
					game.call("IssueImmediateOrderById", this.buildings.get(0), War3ID.fromString("x001").getValue());
				}
				for (int i = 1; i <= 2; i++) {
					game.call("IssueImmediateOrderById", this.buildings.get(i), TECH.getValue());
				}
				game.call("IssueImmediateOrderById", this.otherLab, TECH.getValue());
				game.call("IssueImmediateOrderById", this.buildings.get(3), War3ID.fromString("x0b3").getValue());
				for (final CUnit hero : this.heroes) {
					game.call("IssueTargetOrderById", this.buildings.get(4), OrderIds.revive, hero);
				}
			}
			if (step == 150) {
				cancel(game, this.buildings.get(0));
				if (this.event.contains("CANCEL") || this.event.length() < 9) {
					for (int i = 1; i < 5; i++) {
						cancel(game, this.buildings.get(i));
					}
				}
			}
			if ((step == 450) && (this.act == Act.PAUSE)) {
				for (final CUnit building : this.buildings) {
					building.setPaused(false, game.game);
				}
				this.otherLab.setPaused(false, game.game);
			}
			if ((step == 450) && (this.act == Act.FULL_FOOD)) {
				player.setFoodUsed(player.getFoodUsed() - this.foodUsedMoved);
				this.foodUsedMoved = 0;
			}
			if ((step == 450) && (this.act == Act.NO_FOOD_CAP)) {
				player.setFoodCap(player.getFoodCap() - this.foodCapMoved);
				this.foodCapMoved = 0;
			}
		}

		private static void cancel(final ContinuedGame game, final CUnit building) {
			if (building.getUnitType().isRevivesHeroes()) {
				// as the player's button does: a script gives an altar no order without a target
				building.cancelLastBuildQueueItem(game.game);
				return;
			}
			game.call("IssueImmediateOrderById", building, OrderIds.cancel);
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			String name = said[0];
			CUnit told = null;
			if (name.equals("event")) {
				name = said[1];
				for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
					if (event.name().startsWith("EVENT_PLAYER_") && (event.getHandleId() == Integer.parseInt(said[1]))) {
						name = event.name();
					}
				}
				told = game.game.getUnit(Integer.parseInt(said[3]));
				this.finished.merge(name, 1, Integer::sum);
				if (name.contains("TRAIN_START") || name.contains("RESEARCH_START")) {
					if (!this.begun.add(told.getBuildQueue()[0])) {
						this.order.add(name + " comes twice");
					}
				}
				if (name.contains("TRAIN_FINISH") && !this.begun.contains(told.getBuildQueue()[0])) {
					this.order.add(name + " without a start");
				}
			}
			if (this.acted || (game.game.getGameTurnTick() < 140) || !name.equals(this.event) || (++this.heard < this.time)) {
				return;
			}
			this.acted = true;
			CUnit building = told;
			if ((told == null) || !told.isBuilding()) {
				building = this.buildings.get(told == null ? this.place : 4);
			}
			act(game, building);
		}

		private void act(final ContinuedGame game, final CUnit building) {
			final CPlayer player = game.game.getPlayer(0);
			final CUnit made = lastMade(game);
			switch (this.act) {
			case KILL:
				this.lost += building.isUpgrading() ? 100 : 0;
				game.call("KillUnit", building);
				break;
			case KILL_ALL:
				for (final CUnit other : this.buildings) {
					this.lost += other.isUpgrading() ? 100 : 0;
					game.call("KillUnit", other);
				}
				break;
			case REMOVE:
				this.lost += building.isUpgrading() ? 100 : 0;
				game.call("RemoveUnit", building);
				break;
			case HIDE:
				game.call("ShowUnit", building, false);
				break;
			case PAUSE:
				game.call("PauseUnit", building, true);
				break;
			case GIVE_AWAY:
				game.call("SetUnitOwner", building, game.game.getPlayer(1), true);
				break;
			case OTHER_TYPE:
				building.setTypeId(game.game, War3ID.fromString("x0b5"), true);
				game.game.getPlayer(building.getPlayerIndex()).setUnitFoodMade(building, building.getUnitType().getFoodMade());
				break;
			case CANCEL_TWICE:
				cancel(game, building);
				cancel(game, building);
				break;
			case CANCEL:
				cancel(game, building);
				break;
			case CANCEL_AND_ORDER:
				cancel(game, building);
				orderAgain(game, building);
				break;
			case ORDER_AGAIN:
				orderAgain(game, building);
				break;
			case NO_GOLD:
				this.spent += player.getGold();
				player.setGold(0);
				break;
			case NO_LUMBER:
				player.setLumber(0);
				break;
			case FULL_FOOD:
				this.foodUsedMoved = 200 - player.getFoodUsed();
				player.setFoodUsed(200);
				break;
			case NO_FOOD_CAP:
				this.foodCapMoved = -player.getFoodCap();
				player.setFoodCap(0);
				break;
			case LEVEL_UP:
				game.call("SetPlayerTechResearched", player, TECH.getValue(), player.getTechtreeUnlocked(TECH) + 1);
				break;
			case LEVEL_DOWN:
				game.call("BlzDecPlayerTechResearched", player, TECH.getValue(), 1);
				break;
			case NO_MAXIMUM:
				game.call("SetPlayerTechMaxAllowed", player, TECH.getValue(), 0);
				game.call("SetPlayerTechMaxAllowed", player, War3ID.fromString("x001").getValue(), 0);
				break;
			case KILL_MADE:
				if (made != null) {
					made.kill(game.game);
				}
				break;
			case REMOVE_MADE:
				if (made != null) {
					game.call("RemoveUnit", made);
				}
				break;
			case GIVE_MADE:
				if (made != null) {
					game.call("SetUnitOwner", made, game.game.getPlayer(1), true);
				}
				break;
			case REVIVE_HERO:
				if (this.heroes.get(0).isDead()) {
					this.revivedByScript++;
					game.call("ReviveHero", this.heroes.get(0), 1000f, 700f, false);
				}
				break;
			case REMOVE_HERO:
				game.call("RemoveUnit", this.heroes.get(0));
				break;
			case KILL_OTHER_LAB:
				game.call("KillUnit", this.buildings.get(2));
				break;
			default:
				break;
			}
		}

		private void orderAgain(final ContinuedGame game, final CUnit building) {
			final int index = this.buildings.indexOf(building);
			if (index < 4) {
				game.call("IssueImmediateOrderById", building,
						index == 0 ? War3ID.fromString("x001").getValue() : index == 3 ? War3ID.fromString("x0b3").getValue()
								: TECH.getValue());
			}
			else {
				for (final CUnit hero : this.heroes) {
					if (hero.isDead()) {
						game.call("IssueTargetOrderById", building, OrderIds.revive, hero);
					}
				}
			}
		}

		private static CUnit lastMade(final ContinuedGame game) {
			CUnit made = null;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (!unit.isBuilding() && !unit.isDead()) {
					made = unit;
				}
			}
			return made;
		}

		private int count(final JassGameEventsWar3 event) {
			return this.finished.getOrDefault(event.name(), 0);
		}

		/** What is not as it should be once all is done. */
		List<String> wrong(final ContinuedGame game) {
			final List<String> wrong = new ArrayList<>(this.order);
			int trained = 0;
			int gold = 0;
			for (int number = 0; number < 2; number++) {
				final CPlayer player = game.game.getPlayer(number);
				gold += player.getGold();
				int used = number == 0 ? this.foodUsedMoved : 0;
				int made = number == 0 ? this.foodCapMoved : 100;
				final Map<String, Integer> types = new LinkedHashMap<>();
				for (final String type : new String[] { "x001", "Xh01", "x0b1", "x0b3", "x0b4", "x0b5" }) {
					types.put(type, 0);
				}
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if ((unit.getPlayerIndex() != number) || unit.isDead()) {
						continue;
					}
					final CUnitType type = unit.getUnitType();
					used += type.getFoodUsed();
					made += type.getFoodMade();
					if (unit.getFoodUsed() != type.getFoodUsed() || unit.getFoodMade() != type.getFoodMade()) {
						wrong.add(type.getTypeId() + " holds food " + unit.getFoodUsed() + "/" + unit.getFoodMade());
					}
					types.merge(type.getTypeId().toString(), 1, Integer::sum);
					if (type.getTypeId().toString().equals("x0b3") && (this.act != Act.OTHER_TYPE)) {
						types.merge("x0b1", 1, Integer::sum);
					}
					if (unit.isBuilding() && !unit.isHidden() && (unit.isBuildQueueActive() || unit.isConstructingOrUpgrading())) {
						wrong.add(type.getTypeId() + " is stuck at " + unit.getBuildQueueTypes()[0]);
					}
				}
				check(wrong, "food used of " + number, used, player.getFoodUsed());
				check(wrong, "food made of " + number, made, player.getFoodCap());
				for (final Map.Entry<String, Integer> type : types.entrySet()) {
					final War3ID id = War3ID.fromString(type.getKey());
					if (this.act != Act.OTHER_TYPE) {
						check(wrong, "count of " + type.getKey() + " of " + number, type.getValue(),
								player.getTechtreeUnlocked(id));
					}
					check(wrong, type.getKey() + " in progress of " + number, 0, player.getTechtreeInProgress(id));
				}
				check(wrong, "tech in progress of " + number, 0, player.getTechtreeInProgress(TECH));
			}
			trained = count(JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_FINISH);
			// Raising the level ends the other researches of it as finished: each was paid.
			final int researched = count(JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_FINISH);
			final int revived = count(JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH)
					- this.revivedByScript;
			final int upgraded = count(JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_FINISH);
			check(wrong, "gold (trained " + trained + " researched " + researched + " revived " + revived + " upgraded "
					+ upgraded + " lost " + this.lost + ")",
					(2 * ALL_GOLD) - this.spent - this.lost - (100 * (trained + revived)) - (10 * researched) - (100 * upgraded), gold);
			return wrong;
		}

		private static void check(final List<String> wrong, final String what, final int expected, final int found) {
			if (expected != found) {
				wrong.add(what + " " + found + " instead of " + expected);
			}
		}
	}

	@Test
	void undisturbedAllThatIsNotCancelledIsMade() throws IOException {
		final Scene scene = new Scene("none", 1, Act.NOTHING, 0);
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(900);
		assertEquals(List.of(), scene.wrong(game));
		assertEquals("6 trained, 1 researched, 0 upgraded, 1 revived",
				scene.count(JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_FINISH) + " trained, "
						+ scene.count(JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_FINISH) + " researched, "
						+ scene.count(JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_FINISH) + " upgraded, "
						+ scene.count(JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH) + " revived");
	}

	@Test
	void whateverAScriptDoesAllIsPaidAndMadeOnce() throws IOException {
		final List<String> events = new ArrayList<>();
		for (final JassGameEventsWar3 event : EVENTS) {
			events.add(event.name());
		}
		for (final String state : STATES) {
			events.add(state.split(" ")[0]);
		}
		final List<String> wrong = new ArrayList<>();
		int scenes = 0;
		for (final String event : events) {
			final boolean state = !event.startsWith("EVENT");
			for (final Act act : Act.values()) {
				for (int place = 0; place < (state ? 5 : 1); place++) {
					for (int time = 1; time <= (state || event.endsWith("ORDER") ? 14 : 3); time++) {
						final Scene scene = new Scene(event, time, act, place);
						final String name = event + " " + time + " " + act + (state ? " at " + place : "");
						try {
							final ContinuedGame game = new ContinuedGame(scene);
							game.playTo(900);
							if (!scene.acted) {
								break;
							}
							scenes++;
							for (final String fault : scene.wrong(game)) {
								wrong.add(name + ": " + fault);
							}
						}
						catch (final RuntimeException | StackOverflowError e) {
							wrong.add(name + ": " + e + " at " + e.getStackTrace()[0] + " " + e.getStackTrace()[1]);
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
		assertTrue(scenes > 1800, "only " + scenes + " scenes came about");
	}

	/** The type a script reads of a building, and when it is told of the upgrade. */
	@Test
	void anUpgradedBuildingHasItsNewTypeForScriptsFromTheStart() throws IOException {
		final List<String> read = new ArrayList<>();
		final ContinuedGame game = new ContinuedGame(new Town() {
			@Override
			String script() {
				return "native GetUnitTypeId takes unit u returns integer\n" + super.script().replace("call HearAllUnits()",
						"set t = CreateTrigger()\ncall TriggerAddAction(t, function SaidType)\n" + hear(
								JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_START)
								+ hear(JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_CANCEL)
								+ hear(JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_FINISH))
						.replace("function main ", "function SaidType takes nothing returns nothing\n"
								+ "call Say(I2S(GetUnitTypeId(GetTriggerUnit())))\nendfunction\nfunction main ");
			}

			private String hear(final JassGameEventsWar3 event) {
				return "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + event.getEventId()
						+ "), null)\n";
			}

			@Override
			void whileSaid(final String what, final ContinuedGame told) {
				if (what.matches("[0-9]+")) {
					read.add(new War3ID(Integer.parseInt(what)).toString());
				}
			}
		});
		game.playTo(2);
		game.game.getPlayer(0).setGold(ALL_GOLD);
		game.game.getPlayer(0).setLumber(ALL_GOLD);
		final CUnit building = Scene.put(game, "x0b1", 1000, 1600);
		final int newType = War3ID.fromString("x0b3").getValue();
		game.playTo(4);
		game.call("IssueImmediateOrderById", building, newType);
		game.playTo(10);
		assertEquals(List.of("x0b3"), read);
		assertEquals("x0b3", type(game, building));
		assertEquals("x0b1", building.getTypeId().toString());
		game.call("IssueImmediateOrderById", building, OrderIds.cancel);
		assertEquals(List.of("x0b3", "x0b1"), read);
		assertEquals("x0b1", type(game, building));
		game.call("IssueImmediateOrderById", building, newType);
		game.playTo(200);
		assertEquals(List.of("x0b3", "x0b1", "x0b3", "x0b3"), read);
		assertEquals("x0b3", building.getTypeId().toString());
	}

	private static String type(final ContinuedGame game, final CUnit unit) {
		return new War3ID(((IntegerJassValue) game.call("GetUnitTypeId", unit)).getValue()).toString();
	}
}
