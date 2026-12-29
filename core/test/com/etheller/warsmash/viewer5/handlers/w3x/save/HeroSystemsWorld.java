package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;

import com.etheller.warsmash.lan.LanCommandValidator;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CStoredUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A hero with talents, equipment and a backpack in the games of two players, who hear each other's commands. */
abstract class HeroSystemsWorld {
	static final String HERO = "Xh05";
	static final int X = 1000;
	static final int Y = 1000;

	static class Story extends ItemsInTheirEventsTest.Bag {
		@Override
		String units() {
			return super.units() + String.join("\n", "\n[" + HERO + "]", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13",
					"INT=17", "Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv,AThg",
					"heroAbilList=AHds,AHwe", "[x0u1]", OldSaveWorld.FIGHTER, "acquire=0", "race=undead", "type=undead",
					"[x0s1]", "isbldg=1", "defType=fort", "collision=72", "targType=structure", "type=mechanical",
					"pathTex=own4", "race=human", "HP=1500", "Sellitems=xs01", "abilList=Aneu");
		}

		@Override
		String abilities() {
			return super.abilities() + String.join("\n", "\n[Aneu]", "code=Aneu", "levels=1", "DataA1=900", "DataB1=1",
					"DataC1=1", "[AThg]", "code=ATal", "levels=1", "DataA1=ATe1,ATe2,ATe3",
					"DataB1=ATe4,ATe5,ATe6", "[AThl]", "code=ATal", "levels=1", "DataA1=ATe1,ATe2",
					"DataT1=ATe4,ATe5", "[AThi]", "code=ATal", "levels=2", "DataA1=ATe1", "DataB1=ATe2", "DataC1=1000",
					"DataA2=ATe4", "DataB2=ATe5", "[AEqu]", "code=AEqu", "levels=2",
					"DataA1=9", "DataF1=3", "DataA2=9", "DataF2=5", "[AIdg]", "code=AIdg", "levels=1",
					"targs1=ground,air", "Rng1=400", "Area1=450", "Dur1=45", "HeroDur1=45", "Cool1=5", "DataA1=200",
					"DataB1=1", "BuffID1=BIrl", "[AInx]", "code=AInx", "levels=1", "DataA1=30",
					"[ATap]", "code=ATap", "levels=1", "DataA1=2", talent("ATe1", 1), talent("ATe2", 10), "[ATe3]", "code=ANeg", "levels=1",
					"DataC1=AHds,AHd2", talent("ATe4", 100), talent("ATe5", 200), talent("ATe6", 300), skill("AHds"),
					skill("AHd2"), skill("AHwe"));
		}

		@Override
		String items() {
			final String tome = "\nHP=75\ndroppable=1\nperishable=1\nuses=1\nusable=1\nabilList=ATap\n";
			final String worn = "\nHP=75\ndroppable=1\nclass=Permanent\nabilList=AIab\nequipment=";
			return super.items() + "[ritd]\nHP=75\ndroppable=1\nclass=Permanent\nusable=1\nabilList=AIdg\n[xs01]\nHP=75\ngoldcost=100\nclass=Permanent\nabilList=AIab\nstockMax=3\n"
					+ "stockRegen=5\nstockStart=0\nstockInitial=1\n[xr01]" + worn + "ring\n[xh01]" + worn + "head\n[xb01]\nHP=75\ndroppable=1\n"
					+ "class=Campaign\nabilList=AEqu,AInx\n[xt01]" + tome + "powerup=1\nclass=PowerUp\n[xt02]" + tome + "class=Charged\n";
		}

		private static String talent(final String id, final int agility) {
			return "[" + id + "]\ncode=AIab\nlevels=1\nDataA1=" + agility;
		}

		private static String skill(final String id) {
			return "[" + id + "]\ncode=AHad\nlevels=3\nreqLevel=1\nArea1=900\nDataA1=1\nBuffID1=BHad";
		}

		@Override
		String script() {
			return "native BlzResetUnitTalents takes unit u returns nothing\n"
					+ "native GetHeroAgi takes unit u, boolean bonuses returns integer\n"
					+ "native SetHeroLevel takes unit u, integer level, boolean show returns nothing\n"
					+ "native SetUnitAbilityLevel takes unit u, integer id, integer level returns integer\n"
					+ "native UnitItemInSlot takes unit u, integer slot returns item\n"
					+ "native IssueNeutralImmediateOrderById takes player p, unit u, integer id returns boolean\n"
					+ "native UnitInventorySize takes unit u returns integer\n"
					+ "native UnitInventoryCount takes unit u returns integer\n"
					+ "native UnitItemInBagSlot takes unit u, integer slot returns item\n"
					+ "native UnitHasItemBagged takes unit u, item i returns boolean\n"
					+ "native UnitExtendedInventorySize takes unit u returns integer\n"
					+ "native IsItemInBag takes item i returns boolean\n"
					+ "native UnitHasItem takes unit u, item i returns boolean\n"
					+ super.script().replace(MAIN, says("EQUIP") + says("UNEQUIP") + MAIN + told("EQUIP") + told("UNEQUIP"));
		}

		private static final String MAIN = "function main takes nothing returns nothing\nlocal trigger t\n";

		private static String says(final String event) {
			return "function On" + event + " takes nothing returns nothing\ncall Say(\"EVENT_PLAYER_UNIT_" + event
					+ "_ITEM \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetManipulatedItem())))\nendfunction\n";
		}

		private static String told(final String event) {
			return "set t = CreateTrigger()\ncall TriggerAddAction(t, function On" + event
					+ ")\ncall TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
					+ JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_" + event + "_ITEM").getEventId() + "), null)\n";
		}

		/** The item events of the first player's game: what, and the item. */
		private final List<String> heard = new ArrayList<>();
		private ContinuedGame listened;

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (what.startsWith("EVENT_PLAYER_UNIT_") && (game == this.listened)) {
				final String[] said = what.substring(18).split(" ");
				this.heard.add(said[0] + " " + said[2]);
			}
		}
	}

	ContinuedGame game;
	/** The same game on the other player's machine. */
	ContinuedGame other;
	CUnit hero;
	private Story story;
	private final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();

	void start(final Story story) throws IOException {
		this.story = story;
		this.game = new ContinuedGame(story);
		this.other = new ContinuedGame(story);
		story.listened = this.game;
		both(played -> play(played, 2));
		both(played -> played.place(HERO, 0, X, Y));
		this.hero = this.game.unit(HERO, 0, 0);
	}

	@AfterEach
	void end() {
		both(ContinuedGame::close);
	}

	private static void play(final ContinuedGame game, final int steps) {
		game.playTo(game.game.getGameTurnTick() + steps);
	}

	final void both(final Consumer<ContinuedGame> what) {
		what.accept(this.game);
		what.accept(this.other);
	}

	/** A command the way it goes over the network: the host looks at it, each machine carries it out. */
	final void command(final Consumer<CPlayerUnitOrderListener> command) {
		command.accept(this.encoder);
		final byte[] bytes = this.encoder.take();
		assertTrue(new LanCommandValidator().accept(0, bytes));
		both(played -> CPlayerCommandCodec.decode(bytes, new CPlayerUnitOrderExecutor(played.game, 0)));
		steps(1);
	}

	final void steps(final int steps) {
		both(played -> play(played, steps));
		assertEquals("", ContinuedGame.rowDifference(this.game.rows(), this.other.rows()));
	}

	/** Goes on with the first player's game as it is after saving and loading; the other player's never stopped. */
	final void saveAndLoad() throws IOException {
		final ContinuedGame loaded = this.game.savedAndLoaded();
		this.game.close();
		this.game = loaded;
		this.story.listened = loaded;
		this.hero = this.game.unit(HERO, 0, 0);
		steps(1);
	}

	final CItem item(final String type) {
		both(played -> played.game.createItem(War3ID.fromString(type), X, Y));
		return this.game.game.getItems().get(this.game.game.getItems().size() - 1);
	}

	/** The same item in the hands of the hero in both games. */
	final CItem carried(final String type) {
		final CItem item = item(type);
		both(played -> played.call("UnitAddItem", played.unit(HERO, 0, 0), played.game.getWidget(item.getHandleId())));
		return item;
	}

	/** The item events since the last call, each with the index of its item among the given ones. */
	final String heard(final CItem... items) {
		final StringBuilder heard = new StringBuilder();
		for (final String said : this.story.heard) {
			for (int i = 0; i < items.length; i++) {
				if (said.endsWith(" " + items[i].getHandleId())) {
					heard.append(heard.length() == 0 ? "" : ", ").append(said, 0, said.indexOf(' ')).append(' ').append(i);
				}
			}
		}
		this.story.heard.clear();
		return heard.toString();
	}

	/** An order the player gives with a held item. */
	final void itemOrder(final int orderId, final CItem item) {
		command(player -> player.issueTargetOrder(this.hero.getHandleId(), this.hero.getInventoryData().getHandleId(),
				orderId, item.getHandleId(), false));
	}

	final void level(final int level) {
		both(played -> played.call("SetHeroLevel", played.unit(HERO, 0, 0), level, false));
		steps(1);
	}

	final int agility() {
		return Integer.parseInt(this.game.call("GetHeroAgi", this.hero, true).toString());
	}

	/** What a game cache would bring into the next map, written to a file and read again. */
	final CUnit nextMap() throws Exception {
		final ByteArrayOutputStream file = new ByteArrayOutputStream();
		final Method write = CStoredUnit.class.getDeclaredMethod("write", DataOutputStream.class);
		write.setAccessible(true);
		write.invoke(new CStoredUnit(this.hero), new DataOutputStream(file));
		final Method read = CStoredUnit.class.getDeclaredMethod("read", DataInputStream.class);
		read.setAccessible(true);
		final List<CUnit> restored = new ArrayList<>();
		for (final ContinuedGame played : new ContinuedGame[] { this.game, this.other }) {
			final CStoredUnit stored = (CStoredUnit) read.invoke(null,
					new DataInputStream(new ByteArrayInputStream(file.toByteArray())));
			restored.add(stored.restore(played.game, 0, X + 500, Y, 0));
		}
		steps(1);
		return restored.get(0);
	}
}
