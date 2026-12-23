package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;

/**
 * Food used, food made, the counts of types and the scores equal what the units of the players add up to, also when a
 * script gives, ends, brings back or changes a unit in the events of its own food.
 */
class CountersInFoodEventsTest {
	private static final War3ID SOLDIER = War3ID.fromString("x001");
	private static final War3ID OTHER = War3ID.fromString("x002");
	private static final War3ID HERO = War3ID.fromString("Xh01");
	private static final War3ID BARRACKS = War3ID.fromString("x0b1");

	/** What happens to the unit; the second one happens in the food events of the first. */
	private enum Act {
		NOTHING, CREATE, GIVE, GIVE_BACK, KILL, REMOVE, REVIVE, OTHER_TYPE, NO_FOOD, WITH_FOOD, GIVE_BARRACKS, KILL_BARRACKS,
		REMOVE_BARRACKS, TRAIN
	}

	private enum Start {
		SOLDIER, LIVING_HERO, DEAD_HERO, TRAINING_BARRACKS
	}

	private static final class Scene extends ContinuedGame.Story {
		private final Start start;
		private final Act first;
		private final int time;
		private final Act second;
		private CUnit unit;
		private CUnit barracks;
		private boolean firstActs;
		private int heard;
		private boolean acted;
		private final int[] created = new int[2];

		Scene(final Start start, final Act first, final int time, final Act second) {
			this.start = start;
			this.first = first;
			this.time = time;
			this.second = second;
		}

		@Override
		String units() {
			final String counted = "\nfused=2\nfmade=3\nbldtm=2\ngoldcost=100\nlumbercost=10\nacquire=0\n";
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, counted, "[x002]", OldSaveWorld.FIGHTER, counted,
					"fused=5\nfmade=1", "[Xh01]", OldSaveWorld.FIGHTER, counted, "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "[x0b1]", "isbldg=1", "defType=fort",
					"collision=72", "sight=900", "nsight=600", "targType=structure", "type=mechanical", "pathTex=own4",
					"race=human", "death=2", "HP=1500", "fmade=10", "Trains=x001,x002", "goldcost=100");
		}

		@Override
		String misc() {
			return String.join("\n", "FoodCeiling=300", "DissipateTime=1", "HeroReviveLifeFactor=1");
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(String.join("\n", "type playerstate extends handle",
					"type limitop extends eventid", "native ConvertPlayerState takes integer i returns playerstate",
					"native ConvertLimitOp takes integer i returns limitop",
					"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real v returns event",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native SetUnitUseFood takes unit u, boolean b returns nothing",
					"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
					"native IssueImmediateOrderById takes unit u, integer id returns boolean",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean", "",
					"function OnFood takes nothing returns nothing", "call Say(\"food\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerAddAction(t, function OnFood)", ""));
			for (int player = 0; player < 2; player++) {
				for (final int state : new int[] { 4, 5 }) {
					script.append("call TriggerRegisterPlayerStateEvent(t, Player(").append(player)
							.append("), ConvertPlayerState(").append(state).append("), ConvertLimitOp(4), -1.0)\n");
				}
			}
			return script.append("set t = null\nendfunction\n").toString();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 2) {
				for (int i = 0; i < 2; i++) {
					game.game.getPlayer(i).setGold(5000);
					game.game.getPlayer(i).setLumber(5000);
				}
				this.barracks = create(game, BARRACKS, 0);
				this.unit = create(game, this.start == Start.SOLDIER ? SOLDIER : this.start == Start.TRAINING_BARRACKS
						? OTHER : HERO, 0);
				if (this.start == Start.DEAD_HERO) {
					game.call("KillUnit", this.unit);
				}
				if (this.start == Start.TRAINING_BARRACKS) {
					game.call("IssueImmediateOrderById", this.barracks, SOLDIER.getValue());
					game.call("IssueImmediateOrderById", this.barracks, OTHER.getValue());
				}
			}
			if (step == 130) {
				this.firstActs = true;
				act(this.first, game);
				this.firstActs = false;
			}
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final boolean counts = this.start == Start.TRAINING_BARRACKS ? game.game.getGameTurnTick() > 3 : this.firstActs;
			if (counts && !this.acted && (++this.heard == this.time)) {
				this.acted = true;
				act(this.second, game);
			}
		}

		private CUnit create(final ContinuedGame game, final War3ID type, final int player) {
			this.created[player]++;
			game.call("CreateUnit", game.game.getPlayer(player), type.getValue(), 1000f + (player * 600f), 1000f, 0f);
			return last(game);
		}

		private static CUnit last(final ContinuedGame game) {
			CUnit last = null;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				last = unit;
			}
			return last;
		}

		private void act(final Act act, final ContinuedGame game) {
			switch (act) {
			case CREATE:
				create(game, SOLDIER, 0);
				break;
			case GIVE:
				game.call("SetUnitOwner", this.unit, game.game.getPlayer(1), true);
				break;
			case GIVE_BACK:
				game.call("SetUnitOwner", this.unit, game.game.getPlayer(1 - this.unit.getPlayerIndex()), true);
				game.call("SetUnitOwner", this.unit, game.game.getPlayer(1 - this.unit.getPlayerIndex()), true);
				break;
			case KILL:
				game.call("KillUnit", this.unit);
				break;
			case REMOVE:
				game.call("RemoveUnit", this.unit);
				break;
			case REVIVE:
				if (this.unit.isHero()) {
					game.call("ReviveHero", this.unit, 700f, 700f, false);
				}
				break;
			case OTHER_TYPE:
				if (!this.unit.isHero() && !this.unit.isDead() && !this.unit.isRemovedFromGame()) {
					this.unit.setTypeId(game.game, this.unit.getTypeId().equals(OTHER) ? SOLDIER : OTHER, true);
				}
				break;
			case NO_FOOD:
			case WITH_FOOD:
				game.call("SetUnitUseFood", this.unit, act == Act.WITH_FOOD);
				break;
			case GIVE_BARRACKS:
				game.call("SetUnitOwner", this.barracks, game.game.getPlayer(1), true);
				break;
			case KILL_BARRACKS:
				game.call("KillUnit", this.barracks);
				break;
			case REMOVE_BARRACKS:
				game.call("RemoveUnit", this.barracks);
				break;
			case TRAIN:
				game.call("IssueImmediateOrderById", this.barracks, SOLDIER.getValue());
				break;
			default:
				break;
			}
		}

		List<String> wrong(final ContinuedGame game) {
			final List<String> wrong = new ArrayList<>();
			for (int number = 0; number < 2; number++) {
				final CPlayer player = game.game.getPlayer(number);
				int used = 0;
				int made = 0;
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if (unit.getPlayerIndex() == number) {
						used += unit.getFoodUsed();
						made += unit.getFoodMade();
						// a script may let a dead unit use food
						if (unit.isDead() && (this.first != Act.WITH_FOOD) && (this.second != Act.WITH_FOOD) && ((unit.getFoodUsed() != 0) || (unit.getFoodMade() != 0))) {
							wrong.add("a dead " + unit.getTypeId() + " has food " + unit.getFoodUsed() + "/" + unit.getFoodMade());
						}
						if (!unit.isDead() && (unit.getFoodMade() != unit.getUnitType().getFoodMade())
								&& (this.first != Act.OTHER_TYPE) && (this.second != Act.OTHER_TYPE)) {
							wrong.add("a living " + unit.getTypeId() + " makes " + unit.getFoodMade());
						}
					}
				}
				check(wrong, "food used of " + number, used, player.getFoodUsed());
				check(wrong, "food made of " + number, made, player.getFoodCap());
				for (final War3ID type : new War3ID[] { SOLDIER, OTHER, HERO, BARRACKS }) {
					int there = 0;
					for (final CUnit unit : game.game.getUnitsIncludingNew()) {
						if ((unit.getPlayerIndex() == number) && !unit.isDead() && unit.getTypeId().equals(type)) {
							there++;
						}
					}
					check(wrong, "count of " + type + " of " + number, there, player.getTechtreeUnlocked(type));
					check(wrong, type + " in progress of " + number, 0, player.getTechtreeInProgress(type));
				}
				int heroes = 0;
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if (unit.isHero() && (unit.getPlayerIndex() == number)) {
						heroes++;
					}
				}
				check(wrong, "heroes of " + number, heroes, game.game.getPlayerHeroes(number).size());
			}
			if ((this.start != Start.TRAINING_BARRACKS) && (this.first != Act.TRAIN) && (this.second != Act.TRAIN)) {
				final CPlayer player = game.game.getPlayer(0);
				check(wrong, "units and buildings scored", this.created[0], player.getScore(CPlayerScore.UNITS_TRAINED)
						+ player.getScore(CPlayerScore.STRUCT_BUILT));
			}
			return wrong;
		}

		private static void check(final List<String> wrong, final String what, final int expected, final int found) {
			if (expected != found) {
				wrong.add(what + " " + found + " instead of " + expected);
			}
		}
	}

	@Test
	void countersEqualWhatTheUnitsAddUpTo() throws IOException {
		final List<String> wrong = new ArrayList<>();
		int scenes = 0;
		for (final Start start : Start.values()) {
			for (final Act first : Act.values()) {
				for (final Act second : Act.values()) {
					for (int time = 1; time <= 8; time++) {
						final Scene scene = new Scene(start, first, time, second);
						final String name = start + " " + first + " " + time + " " + second;
						try {
							final ContinuedGame game = new ContinuedGame(scene);
							game.playTo(260);
							if (!scene.acted && (time > 1)) {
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
		assertTrue(scenes > 1000, "only " + scenes + " scenes came about");
	}
}
