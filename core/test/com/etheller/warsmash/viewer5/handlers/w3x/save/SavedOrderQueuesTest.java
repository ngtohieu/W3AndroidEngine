package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Units with rows of waiting orders of every kind, orders scripts give in the events of others, orders to whole groups
 * and a gate that opens and shuts, saved on the way: the loaded game goes on as the one that was not saved.
 */
class SavedOrderQueuesTest {
	private static final int SEEDS = 20;
	private static final int WORKERS = 6;
	private static final int ORDERS_FROM = 5;
	private static final int END = 260;
	private static final int GATE_BEAT = 40;

	private static final class Busy extends ContinuedGame.Story {
		private static final String WORKER = "\n" + OldSaveWorld.FIGHTER
				+ "\nrace=human\nacquire=300\nHP=700\nmanaN=300\nmana0=60\nregenMana=1\ncargoSize=1\nBuilds=x0b1\n"
				+ "abilList=Aslo,Abli,Atcl,Abrf,Arep,Ahar\n";
		private static final String BUILDING = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=900\n"
				+ "targType=structure\ntype=mechanical\npathTex=own4\nHP=900\nrace=human\npreventPlace=unbuildable\ndeath=2\n";
		private static final String[] ANSWERS = { "call IssueImmediateOrder(GetTriggerUnit(), \"stop\")",
				"call IssuePointOrder(GetTriggerUnit(), \"move\", 1500, 1700)",
				"call IssueImmediateOrder(GetTriggerUnit(), \"thunderclap\")",
				"call PauseUnit(GetTriggerUnit(), true)\ncall IssueImmediateOrder(GetTriggerUnit(), \"stop\")\n"
						+ "call PauseUnit(GetTriggerUnit(), false)",
				"call BlzQueuePointOrderById(GetTriggerUnit(), 851986, 1600, 1300)",
				"call IssuePointOrder(GetTriggerUnit(), \"patrol\", 1400, 1400)" };
		private static final int[] EVENTS = { 38, 39, 40, 18, 272, 274, 275, 276 };

		private final int seed;

		private Busy(final int seed) {
			this.seed = seed;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final StringBuilder units = new StringBuilder();
			for (int i = 0; i < WORKERS; i++) {
				units.append("[x0h").append(i).append(']').append(WORKER);
			}
			return units.append("[x0f1]\n").append(OldSaveWorld.FIGHTER).append("\nHP=700\nmanaN=100\nabilList=Abrf\n")
					.append("[x0e1]\n").append(OldSaveWorld.FIGHTER).append("\nHP=150\n[x0b1]").append(BUILDING)
					.append("goldcost=10\nbldtm=2\nreptm=2\n[x0b2]").append(BUILDING).append("abilList=Artn\n[x0b3]")
					.append(BUILDING).append("abilList=Agld\n[x0z1]\n")
					.append(OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly"))
					.append("\nacquire=0\nmoveHeight=200\nabilList=Acar,Aloa,Adro\n").toString();
		}

		@Override
		String abilities() {
			final String cargo = "targs1=ground,air,friend,player,organic,mechanical,vuln,invu\n";
			return "[Aslo]\ncode=Aslo\nlevels=1\nRng1=400\nDur1=2\nHeroDur1=2\nCost1=5\ntargs1=ground,enemy\nDataA1=0.6\n"
					+ "DataB1=0.25\nBuffID1=Bslo\n[Abli]\ncode=AHfs\nlevels=1\nRng1=500\nCost1=15\nArea1=100\nDur1=1\n"
					+ "HeroDur1=1\nDataA1=1\nDataB1=1\nDataC1=1\nDataD1=1\nDataF1=9\ntargs1=ground,enemy\nBuffID1=BHfs\n"
					+ "[Atcl]\ncode=AHtc\nlevels=1\nCost1=5\nCool1=1\nArea1=150\nDur1=1\nHeroDur1=1\nDataA1=5\nDataC1=0.5\n"
					+ "DataD1=0.5\ntargs1=ground,enemy\nBuffID1=BHtc\n[Abrf]\ncode=Abrf\nlevels=1\nDataA1=x0h5\n"
					+ "UnitID1=x0f1\nDur1=1\nHeroDur1=0\nCost1=1\nBuffID1=Bbrf\n[Arep]\ncode=Arep\nlevels=1\nRng1=100\n"
					+ "DataA1=0.35\nDataB1=1.5\nDataC1=0.15\nDataD1=0.6\ntargs1=ground,structure,mechanical,friend,player\n"
					+ "[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=5\nRng1=116\nDur1=0.5\n"
					+ "targs1=ground,tree,structure\n[Artn]\ncode=Artn\nlevels=1\nDataA1=1\nDataB1=1\n[Agld]\ncode=Agld\n"
					+ "levels=1\nDataA1=1500\nDataB1=0.6\nDataC1=1\n[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.4\nRng1=150\n"
					+ cargo + "[Aloa]\ncode=Aloa\nlevels=1\nRng1=250\n" + cargo + "[Adro]\ncode=Adro\nlevels=1\nRng1=250\n"
					+ cargo;
		}

		@Override
		String destructables() {
			return "[xgat]\nHP=500\ntargType=wall\npathTex=own4\npathTexDeath=none\n"
					+ "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String script() {
			final Random plan = new Random(1000 + this.seed);
			final StringBuilder triggers = new StringBuilder();
			final StringBuilder actions = new StringBuilder();
			for (int i = 0; i < 3; i++) {
				final int event = EVENTS[plan.nextInt(EVENTS.length)];
				actions.append("function Answer").append(i).append(" takes nothing returns nothing\nif left").append(i)
						.append(" > 0 then\nset left").append(i).append(" = left").append(i).append(" - 1\n")
						.append(ANSWERS[plan.nextInt(ANSWERS.length)]).append("\nendif\nendfunction\n");
				triggers.append("set t = CreateTrigger()\ncall TriggerRegisterPlayerUnitEvent(t, Player(0), ")
						.append("ConvertPlayerUnitEvent(").append(event).append("), null)\ncall TriggerAddAction(t, function Answer")
						.append(i).append(")\n");
			}
			final String[] orders = { "GroupImmediateOrder(g, \"holdposition\")",
					"GroupPointOrder(g, \"attack\", 1700, 1700)", "GroupPointOrder(g, \"move\", 1250, 1500)" };
			return "\nglobals\ngroup g = null\ninteger left0 = 4\ninteger left1 = 4\ninteger left2 = 4\nendglobals\n"
					+ "native CreateGroup takes nothing returns group\n"
					+ "native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing\n"
					+ "native GroupImmediateOrder takes group g, string o returns boolean\n"
					+ "native GroupPointOrder takes group g, string o, real x, real y returns boolean\n"
					+ "native IssueImmediateOrder takes unit u, string o returns boolean\n"
					+ "native IssuePointOrder takes unit u, string o, real x, real y returns boolean\n"
					+ "native BlzQueuePointOrderById takes unit u, integer o, real x, real y returns boolean\n"
					+ "native PauseUnit takes unit u, boolean f returns nothing\n"
					+ "native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event\n" + actions
					+ "function Together takes nothing returns nothing\ncall GroupEnumUnitsOfPlayer(g, Player(0), null)\ncall "
					+ orders[this.seed % orders.length] + "\nendfunction\n"
					+ "function main takes nothing returns nothing\nlocal trigger t = CreateTrigger()\ncall HearAllUnits()\n"
					+ "set g = CreateGroup()\ncall TriggerRegisterTimerEvent(t, " + (5 + (this.seed % 5)) + ".0, false)\n"
					+ "call TriggerAddAction(t, function Together)\n" + triggers + "endfunction\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xgat"), 1792, 1472, 0, 1, 0);
			game.game.createDestructable(War3ID.fromString("xt01"), 1088, 1728, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(500);
				for (int i = 0; i < WORKERS; i++) {
					game.place("x0h" + i, 0, 1300 + (60 * (i % 3)), 1400 + (60 * (i / 3)));
				}
				for (int i = 0; i < 4; i++) {
					game.place("x0e1", 1, 1950, 1400 + (60 * i));
				}
				game.place("x0b2", 0, 1088, 1088);
				game.place("x0b1", 0, 1472, 1984).setLife(game.game, 200);
				game.place("x0b3", 15, 1088, 1408);
				game.place("x0z1", 0, 1500, 1250);
			}
			if ((step % GATE_BEAT) == (this.seed % GATE_BEAT)) {
				final CDestructable gate = game.game.getDestructables().get(0);
				gate.setLife(game.game, gate.isDead() ? 500 : 0);
			}
			final Random plan = new Random((this.seed * 1000L) + step);
			if ((step == ORDERS_FROM) || ((step > ORDERS_FROM) && (plan.nextInt(30) == 0))) {
				for (final CUnit unit : new ArrayList<>(game.game.getUnits())) {
					if ((unit.getPlayerIndex() == 0) && !unit.isDead() && unit.getTypeId().toString().startsWith("x0h")
							&& ((step == ORDERS_FROM) || plan.nextBoolean())) {
						final int orders = 3 + plan.nextInt(6);
						for (int i = 0; i < orders; i++) {
							give(game, unit, plan, i > 0);
						}
					}
				}
			}
		}

		private static CUnit first(final ContinuedGame game, final String type) {
			final War3ID id = War3ID.fromString(type);
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.getTypeId().equals(id) && !unit.isDead()) {
					return unit;
				}
			}
			return null;
		}

		private static void onUnit(final ContinuedGame game, final CUnit unit, final String ability, final int order,
				final String target, final boolean queue) {
			final CUnit found = first(game, target);
			if (found != null) {
				game.order(unit, ability, order, found.getHandleId(), queue);
			}
		}

		private static void give(final ContinuedGame game, final CUnit unit, final Random plan, final boolean queue) {
			final float x = 1200 + plan.nextInt(900);
			final float y = 1200 + plan.nextInt(700);
			switch (plan.nextInt(18)) {
			case 0:
			case 1:
				game.order(unit, "CAbilityMove", OrderIds.move, x, y, queue);
				break;
			case 2:
			case 3:
				game.order(unit, "CAbilityAttack", OrderIds.attack, x, y, queue);
				break;
			case 4:
				game.order(unit, "CAbilityMove", OrderIds.patrol, x, y, queue);
				break;
			case 5:
				game.order(unit, "CAbilityMove", OrderIds.holdposition, queue);
				break;
			case 6:
				game.command(0, player -> player.issueImmediateOrder(unit.getHandleId(), 0, OrderIds.stop, queue));
				break;
			case 7:
			case 8:
				onUnit(game, unit, "CAbilityAttack", OrderIds.attack, "x0e1", queue);
				break;
			case 9:
				onUnit(game, unit, "Aslo", OrderIds.slow, "x0e1", queue);
				break;
			case 10:
				game.order(unit, "Abli", OrderIds.flamestrike, x, y, queue);
				break;
			case 11:
				game.order(unit, "Atcl", OrderIds.thunderclap, queue);
				break;
			case 12:
				game.order(unit, "Abrf", OrderIds.bearform, queue);
				break;
			case 13:
				game.order(unit, "CAbilityHumanBuild", War3ID.fromString("x0b1").getValue(),
						1024 + (64 * plan.nextInt(20)), 2112, queue);
				break;
			case 14:
				onUnit(game, unit, "Arep", OrderIds.repair, "x0b1", queue);
				break;
			case 15:
				onUnit(game, unit, "Ahar", OrderIds.harvest, "x0b3", queue);
				break;
			case 16:
				game.order(unit, "Ahar", OrderIds.harvest, game.game.getDestructables().get(1).getHandleId(), queue);
				break;
			default:
				onUnit(game, unit, "CAbilityMove", OrderIds.move, "x0z1", queue);
				break;
			}
		}
	}

	@Test
	void aGameSavedWithOrdersWaitingGoesOnTheSame() throws IOException {
		for (int seed = 0; seed < SEEDS; seed++) {
			assertEquals("", ContinuedGame.differences(new Busy(seed), ORDERS_FROM + (seed % 11), 230, 17, END),
					"seed " + seed);
		}
	}

	@Test
	void theseGamesHaveLongQueuesAndOrdersOfEveryKind() throws IOException {
		int longest = 0;
		final TreeSet<Integer> kinds = new TreeSet<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			final ContinuedGame game = new ContinuedGame(new Busy(seed));
			for (int step = ORDERS_FROM; step <= END; step++) {
				game.playTo(step);
				for (final CUnit unit : game.game.getUnits()) {
					longest = Math.max(longest, unit.getOrderQueue().size());
					kinds.add(unit.getCurrentOrderId());
				}
			}
			game.close();
		}
		assertTrue(longest >= 6, "waiting " + longest);
		final List<Integer> missing = new ArrayList<>();
		for (final int order : new int[] { OrderIds.move, OrderIds.attack, OrderIds.patrol, OrderIds.holdposition,
				OrderIds.slow, OrderIds.flamestrike, OrderIds.thunderclap, OrderIds.bearform, OrderIds.repair,
				OrderIds.harvest, War3ID.fromString("x0b1").getValue() }) {
			if (!kinds.contains(order)) {
				missing.add(order);
			}
		}
		assertTrue(missing.isEmpty(), "never begun " + missing);
	}
}
