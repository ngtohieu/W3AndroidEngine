package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * The script of a computer player sends for a zeppelin and its hero comes to the laboratory, while the script of the
 * map interferes between the order and the sale. Then the hero goes to a second laboratory, where nobody interferes.
 */
class ComputerBuysInItsEventsTest {
	private static final int COMPUTER = 1;
	private static final int PASSIVE = 15;
	private static final int ALL_GOLD = 10000;
	private static final int PRICE = 240;
	private static final War3ID ZEPPELIN = War3ID.fromString("nzep");
	private static final int ON_THE_WAY = 10;
	private static final int SECOND = 200;
	private static final int END = 420;

	private enum Act {
		NOTHING, KILL_SHOP, REMOVE_SHOP, HIDE_SHOP, PAUSE_SHOP, GIVE_SHOP_TO_OTHER, GIVE_SHOP_TO_BUYER, OTHER_SHOP,
		EMPTY_SHOP, KILL_HERO, REMOVE_HERO, GIVE_HERO, NO_GOLD
	}

	private static final String[] MOMENTS = { "on the way", JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER.name(),
			"gold", JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL.name() };

	private static final class Scene extends ShopsInTheirEventsTest.Market {
		private final String moment;
		private final Act act;
		private boolean acted;
		private CUnit shop;
		private CUnit second;
		private CUnit hero;
		private int taken;
		private int sold;
		private int soldFirst;

		Scene(final String moment, final Act act) {
			this.moment = moment;
			this.act = act;
		}

		@Override
		String units() {
			final String all = super.units();
			final String shop = all.substring(all.indexOf("[x0s1]\n") + 7, all.indexOf("[x0s2]"))
					.replace("Sellunits=x001,Xh02", "Sellunits=nzep");
			final String soldier = all.substring(all.indexOf("[x001]\n") + 7, all.indexOf("[Xh01]"));
			return String.join("\n", all, "[ngad]", shop, "[nzep]", soldier, "goldcost=" + PRICE, "");
		}

		@Override
		String script() {
			return super.script().replace("Player(0), ConvertPlayerState", "Player(1), ConvertPlayerState");
		}

		@Override
		String computerScript() {
			return "native PurchaseZeppelin takes nothing returns nothing\nnative Sleep takes real seconds returns nothing\n"
					+ "function main takes nothing returns nothing\nloop\ncall Sleep(0.5)\ncall PurchaseZeppelin()\nendloop\nendfunction\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final CPlayer computer = game.game.getPlayer(COMPUTER);
			if (step == 1) {
				computer.setGold(ALL_GOLD);
				computer.setLumber(ALL_GOLD);
				computer.setFoodCap(100);
				computer.getAiScript().getController().setCaptainHome(3, 600, 600);
				this.shop = game.place("ngad", PASSIVE, 1000, 2400);
				this.second = game.place("ngad", PASSIVE, 3000, 2400);
				this.hero = ShopsInTheirEventsTest.put(game, "Xh01", COMPUTER, 1000, 600);
			}
			if (step == 5) {
				walk(game, 1000);
			}
			if ((step == ON_THE_WAY + 20) && this.moment.equals("on the way")) {
				act(game);
			}
			if (step == SECOND) {
				this.soldFirst = this.sold;
				computer.setGold(ALL_GOLD);
				if (this.hero.isDead() || this.hero.isRemovedFromGame() || (this.hero.getPlayerIndex() != COMPUTER)) {
					this.hero = ShopsInTheirEventsTest.put(game, "Xh01", COMPUTER, 2400, 1200);
				}
				walk(game, 3000);
			}
		}

		private void walk(final ContinuedGame game, final float x) {
			game.order(this.hero, "CAbilityMove", OrderIds.move, x, 2100, false);
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if (said[0].equals("event")
					&& (Integer.parseInt(said[1]) == JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL.getHandleId())) {
				this.sold++;
			}
			final boolean first = game.game.getGameTurnTick() < SECOND;
			final boolean now = said[0].equals("event")
					? this.moment.startsWith("EVENT_")
							&& (Integer.parseInt(said[1]) == JassGameEventsWar3.valueOf(this.moment).getHandleId())
							&& (Integer.parseInt(said[2]) == this.shop.getHandleId())
					: said[0].equals(this.moment) && (game.game.getGameTurnTick() > 1);
			if (now && first && !this.acted) {
				act(game);
			}
		}

		private void act(final ContinuedGame game) {
			this.acted = true;
			switch (this.act) {
			case KILL_SHOP:
				game.call("KillUnit", this.shop);
				break;
			case REMOVE_SHOP:
				game.call("RemoveUnit", this.shop);
				break;
			case HIDE_SHOP:
				game.call("ShowUnit", this.shop, false);
				break;
			case PAUSE_SHOP:
				game.call("PauseUnit", this.shop, true);
				break;
			case GIVE_SHOP_TO_OTHER:
				game.call("SetUnitOwner", this.shop, game.game.getPlayer(0), true);
				break;
			case GIVE_SHOP_TO_BUYER:
				game.call("SetUnitOwner", this.shop, game.game.getPlayer(COMPUTER), true);
				break;
			case OTHER_SHOP:
				this.shop.setTypeId(game.game, War3ID.fromString("x0s2"), true);
				break;
			case EMPTY_SHOP:
				game.call("AddUnitToStock", this.shop, ZEPPELIN.getValue(), 0, 3);
				break;
			case KILL_HERO:
				game.call("KillUnit", this.hero);
				break;
			case REMOVE_HERO:
				game.call("RemoveUnit", this.hero);
				break;
			case GIVE_HERO:
				game.call("SetUnitOwner", this.hero, game.game.getPlayer(0), true);
				break;
			case NO_GOLD:
				this.taken = game.game.getPlayer(COMPUTER).getGold();
				game.game.getPlayer(COMPUTER).setGold(0);
				break;
			default:
				break;
			}
		}

		private String result(final ContinuedGame game) {
			final CPlayer computer = game.game.getPlayer(COMPUTER);
			int zeppelins = 0;
			int food = 0;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if ((unit.getPlayerIndex() == COMPUTER) && !unit.isDead() && !unit.isBuilding()) {
					food += unit.getUnitType().getFoodUsed();
					zeppelins += unit.getTypeId().equals(ZEPPELIN) ? 1 : 0;
				}
			}
			final List<String> wrong = new ArrayList<>();
			if (zeppelins != this.sold) {
				wrong.add(zeppelins + " zeppelins of " + this.sold + " sold");
			}
			if (computer.getTechtreeUnlocked(ZEPPELIN) != zeppelins) {
				wrong.add("counted " + computer.getTechtreeUnlocked(ZEPPELIN) + " zeppelins of " + zeppelins);
			}
			if (computer.getFoodUsed() != food) {
				wrong.add("food " + computer.getFoodUsed() + " instead of " + food);
			}
			final int spent = PRICE * (this.sold - this.soldFirst);
			if (computer.getGold() != (ALL_GOLD - spent)) {
				wrong.add("gold " + computer.getGold() + " after " + (this.sold - this.soldFirst) + " bought later");
			}
			return this.soldFirst + " then " + (this.sold - this.soldFirst) + " " + wrong;
		}
	}

	@Test
	void undisturbedItBuysOneAtEach() throws IOException {
		final Scene scene = new Scene("none", Act.NOTHING);
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(END);
		assertEquals("1 then 1 []", scene.result(game));
	}

	/** What it pays for it gets, once; what the sale lacks before it is paid stops it; and it buys on elsewhere. */
	@Test
	void whateverAScriptDoesItGetsWhatItPaysForAndBuysOnElsewhere() throws IOException {
		final Set<Act> stopTheOrder = EnumSet.of(Act.KILL_SHOP, Act.REMOVE_SHOP, Act.OTHER_SHOP, Act.EMPTY_SHOP,
				Act.KILL_HERO, Act.REMOVE_HERO, Act.NO_GOLD);
		final Set<Act> stopTheHero = EnumSet.of(Act.PAUSE_SHOP, Act.GIVE_HERO);
		stopTheHero.addAll(stopTheOrder);
		final StringBuilder found = new StringBuilder();
		final StringBuilder expected = new StringBuilder();
		for (final String moment : MOMENTS) {
			for (final Act act : Act.values()) {
				final Scene scene = new Scene(moment, act);
				final ContinuedGame game = new ContinuedGame(scene);
				game.playTo(SECOND);
				final int gold = game.game.getPlayer(COMPUTER).getGold();
				game.playTo(END);
				assertTrue(scene.acted, moment + " " + act);
				final String name = moment + " " + act + ": ";
				found.append(name).append(ALL_GOLD - gold - scene.taken).append(" for ").append(scene.result(game))
						.append('\n');
				final boolean stopped = moment.equals(MOMENTS[0]) ? stopTheHero.contains(act)
						: moment.equals(MOMENTS[1]) && stopTheOrder.contains(act);
				expected.append(name).append(stopped ? "0 for 0 then 1 []\n" : PRICE + " for 1 then 1 []\n");
			}
		}
		assertEquals(expected.toString(), found.toString());
	}
}
