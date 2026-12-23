package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Where new units go when what their building's rally point stands on has died, has gone or is something else by then. */
class RallyPointTargetsTest {
	private enum Target {
		OWN_UNIT, ENEMY, ITEM, TREE, MINE, POINT, POINT_OUTSIDE
	}

	private enum Fate {
		STAYS, KILLED, REMOVED, REMOVED_AND_ID_REUSED, IN_TRANSPORT, GIVEN_TO_ENEMY, HIDDEN
	}

	private static class Camp extends ContinuedGame.Story {
		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER.replace("bldtm=20", "bldtm=2") + "\nacquire=0\n";
			final String building = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "sight=900", "nsight=600",
					"targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2", "HP=1500", "");
			return String.join("\n", "[x001]", man, "[x002]", man, "abilList=Ahar,AInv", "[x0b1]", building, "fmade=50",
					"Trains=x001,x002", "[x0m1]", building, "abilList=Agld", "[x0z1]",
					man.replace("movetp=foot", "movetp=fly"), "moveHeight=200", "abilList=Acar,Aloa");
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nLevel=1\nclass=Permanent\n";
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		String abilities() {
			return String.join("\n", "[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116",
					"Dur1=0.5", "targs1=ground,tree,structure", "[Agld]", "code=Agld", "levels=1", "DataA1=300",
					"DataB1=0.6", "DataC1=1", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1",
					"DataD1=1", "DataE1=1", "[Acar]", "code=Acar", "levels=1", "DataA1=8", "[Aloa]", "code=Aloa",
					"levels=1", "Rng1=900", "Cast1=0", "targs1=air,ground,player");
		}

		@Override
		String script() {
			return String.join("\n", "native KillUnit takes unit u returns nothing",
					"type destructable extends widget", "native KillDestructable takes destructable d returns nothing",
					"native RemoveDestructable takes destructable d returns nothing",
					"native RemoveItem takes item i returns nothing",
					"native SetWidgetLife takes widget w, real life returns nothing",
					"native RemoveUnit takes unit u returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native IssueImmediateOrderById takes unit u, integer id returns boolean",
					"native IssueTargetOrderById takes unit u, integer id, widget t returns boolean",
					"native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean",
					"function main takes nothing returns nothing", "endfunction", "");
		}
	}

	private static final class Scene extends Camp {
		private final Target target;
		private final Fate fate;
		private final String type;
		private CUnit barracks;
		private CUnit transport;
		private CWidget rally;
		private int id;

		Scene(final Target target, final Fate fate, final String type) {
			this.target = target;
			this.fate = fate;
			this.type = type;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				this.barracks = game.place("x0b1", 0, 1200, 1200);
				game.game.getPlayer(0).setUnitFoodMade(this.barracks, 50);
				game.game.getPlayer(0).setGold(1000);
				this.transport = game.place("x0z1", 0, 1700, 1900);
				switch (this.target) {
				case OWN_UNIT:
					this.rally = game.place("x001", 0, 1800, 1800);
					break;
				case ENEMY:
					this.rally = game.place("x001", 1, 1800, 1800);
					break;
				case ITEM:
					this.rally = game.game.createItem(War3ID.fromString("xi01"), 1800, 1800);
					break;
				case TREE:
					this.rally = game.game.createDestructable(War3ID.fromString("xt01"), 1792, 1792, 0, 1, 0);
					break;
				case MINE:
					this.rally = game.place("x0m1", 15, 1800, 1800);
					((CUnit) this.rally).setGold(500);
					break;
				default:
					break;
				}
				if (this.rally != null) {
					game.call("IssueTargetOrderById", this.barracks, OrderIds.setrally, this.rally);
					this.id = this.rally.getHandleId();
				}
				else {
					game.call("IssuePointOrderById", this.barracks, OrderIds.setrally,
							this.target == Target.POINT ? 1800f : 99999f, 1800f);
				}
				game.call("IssueImmediateOrderById", this.barracks, War3ID.fromString(this.type).getValue());
			}
			if (step == 10) {
				doom(game);
			}
			if ((step == 12) && (this.fate == Fate.REMOVED_AND_ID_REUSED)) {
				for (int i = 0; (i < 40) && (game.game.getWidget(this.id) == null); i++) {
					game.game.createItem(War3ID.fromString("xi01"), 300, 300);
				}
				assertNotNull(game.game.getWidget(this.id), "the id is not given again");
			}
		}

		private void doom(final ContinuedGame game) {
			final String kind = this.target == Target.TREE ? "Destructable" : this.target == Target.ITEM ? "Item" : "Unit";
			switch (this.fate) {
			case KILLED:
				game.call("SetWidgetLife", this.rally, 0f);
				break;
			case REMOVED:
			case REMOVED_AND_ID_REUSED:
				game.call("Remove" + kind, this.rally);
				break;
			case IN_TRANSPORT:
				game.call("IssueTargetOrderById", this.transport, OrderIds.load, this.rally);
				break;
			case GIVEN_TO_ENEMY:
				game.call("SetUnitOwner", this.rally, game.game.getPlayer(1), true);
				break;
			case HIDDEN:
				game.call("ShowUnit", this.rally, false);
				break;
			default:
				break;
			}
		}

		boolean possible() {
			switch (this.target) {
			case OWN_UNIT:
			case ENEMY:
			case MINE:
				return (this.target == Target.OWN_UNIT) || (this.fate != Fate.IN_TRANSPORT);
			case ITEM:
			case TREE:
				return this.fate.ordinal() < Fate.IN_TRANSPORT.ordinal();
			default:
				return this.fate == Fate.STAYS;
			}
		}
	}

	/** Where a unit from the building at (1200, 1200) stands in the end when its rally point is at (1800, 1800). */
	@Test
	void aNewUnitGoesToWhatIsThereAndNeverForWhatTookItsId() throws IOException {
		final List<String> wrong = new ArrayList<>();
		for (final String type : new String[] { "x001", "x002" }) {
			for (final Target target : Target.values()) {
				for (final Fate fate : Fate.values()) {
					final Scene scene = new Scene(target, fate, type);
					if (!scene.possible()) {
						continue;
					}
					final ContinuedGame game = new ContinuedGame(scene);
					game.playTo(44);
					final CUnit made = newest(game, type);
					final float x = made.getX();
					final float y = made.getY();
					game.playTo(120);
					final double moved = Math.hypot(made.getX() - x, made.getY() - y);
					final boolean gone = (fate == Fate.KILLED) || (fate == Fate.REMOVED) || (fate == Fate.REMOVED_AND_ID_REUSED);
					// without hands or an axe an item and a tree are nothing to go to
					final boolean nothingToDo = type.equals("x001") && ((target == Target.ITEM) || (target == Target.TREE));
					if ((moved > 100) == (gone || nothingToDo)) {
						wrong.add(type + " " + target + " " + fate + ": goes " + (int) moved);
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
	}

	private static CUnit newest(final ContinuedGame game, final String type) {
		CUnit newest = null;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().equals(War3ID.fromString(type)) && (unit.getPlayerIndex() == 0)) {
				newest = unit;
			}
		}
		return newest;
	}

	private enum Act {
		NOTHING, KILL_NEW, REMOVE_NEW, GIVE_NEW, KILL_BARRACKS, REMOVE_BARRACKS, GIVE_BARRACKS, RALLY_ELSEWHERE, KILL_TARGET,
		REMOVE_TARGET
	}

	/** Two units come out one after the other; a script acts in the order the first is given to the rally point. */
	private static final class FirstOrder extends Camp {
		private final Act act;
		private CUnit barracks;
		private CUnit rally;
		private boolean acted;

		FirstOrder(final Act act) {
			this.act = act;
		}

		@Override
		String script() {
			return super.script().replace("function main takes nothing returns nothing\n",
					"function OnOrder takes nothing returns nothing\ncall Say(\"order\")\nendfunction\n"
							+ "function main takes nothing returns nothing\nlocal trigger t = CreateTrigger()\n"
							+ "call TriggerAddAction(t, function OnOrder)\n"
							+ "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.getEventId() + "), null)\n");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 2) {
				for (int i = 0; i < 2; i++) {
					game.game.getPlayer(i).setGold(1000);
				}
				this.barracks = game.place("x0b1", 0, 1200, 1200);
				game.game.getPlayer(0).setUnitFoodMade(this.barracks, 50);
				game.game.getPlayer(0).addTechtreeUnlocked(game.game, this.barracks.getTypeId());
				// sees the target, new units do not go for an enemy out of sight
				game.place("x0z1", 0, 1700, 1900);
				this.rally = game.place("x001", 1, 1800, 1800);
				game.call("IssueTargetOrderById", this.barracks, OrderIds.setrally, this.rally);
				for (int i = 0; i < 2; i++) {
					game.call("IssueImmediateOrderById", this.barracks, War3ID.fromString("x002").getValue());
				}
			}
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (this.acted || !what.startsWith("order") || (game.game.getGameTurnTick() < 10)) {
				return;
			}
			this.acted = true;
			final CUnit made = newest(game, "x002");
			switch (this.act) {
			case KILL_NEW:
				game.call("KillUnit", made);
				break;
			case REMOVE_NEW:
				game.call("RemoveUnit", made);
				break;
			case GIVE_NEW:
				game.call("SetUnitOwner", made, game.game.getPlayer(1), true);
				break;
			case KILL_BARRACKS:
				game.call("KillUnit", this.barracks);
				break;
			case REMOVE_BARRACKS:
				game.call("RemoveUnit", this.barracks);
				break;
			case GIVE_BARRACKS:
				game.call("SetUnitOwner", this.barracks, game.game.getPlayer(1), true);
				break;
			case RALLY_ELSEWHERE:
				game.call("IssuePointOrderById", this.barracks, OrderIds.setrally, 600f, 600f);
				break;
			case KILL_TARGET:
				game.call("KillUnit", this.rally);
				break;
			case REMOVE_TARGET:
				game.call("RemoveUnit", this.rally);
				break;
			default:
				break;
			}
		}
	}

	@Test
	void theQueueGoesOnWhateverAScriptDoesInTheFirstOrder() throws IOException {
		final War3ID type = War3ID.fromString("x002");
		final List<String> wrong = new ArrayList<>();
		for (final Act act : Act.values()) {
			final FirstOrder story = new FirstOrder(act);
			final ContinuedGame game = new ContinuedGame(story);
			game.playTo(160);
			if (!story.acted) {
				wrong.add(act + ": no order came");
			}
			int there = 0;
			for (int number = 0; number < 2; number++) {
				int count = 0;
				int used = 0;
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if ((unit.getPlayerIndex() == number) && !unit.isDead()) {
						used += unit.getFoodUsed();
						count += unit.getTypeId().equals(type) ? 1 : 0;
					}
				}
				there += count;
				final CPlayer player = game.game.getPlayer(number);
				if ((count != player.getTechtreeUnlocked(type)) || (player.getTechtreeInProgress(type) != 0)
						|| (used != player.getFoodUsed())) {
					wrong.add(act + ": player " + number + " has " + count + " counted " + player.getTechtreeUnlocked(type) + ", "
							+ player.getTechtreeInProgress(type) + " in progress, food " + player.getFoodUsed() + " for " + used);
				}
			}
			// a building given away pays its queue back
			final boolean one = (act == Act.GIVE_BARRACKS) || (act == Act.KILL_NEW) || (act == Act.REMOVE_NEW) || (act == Act.KILL_BARRACKS)
					|| (act == Act.REMOVE_BARRACKS);
			if (there != (one ? 1 : 2)) {
				wrong.add(act + ": " + there + " units");
			}
		}
		assertEquals("", String.join("\n", wrong));
	}
}
