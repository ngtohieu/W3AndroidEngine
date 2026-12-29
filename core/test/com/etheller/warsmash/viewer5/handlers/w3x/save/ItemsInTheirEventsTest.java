package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * Scripts that take an item away, give it on or end its carrier inside the events of that very item. However it goes, an
 * item is in one place, a carrier has the abilities of what it holds, and each event comes once.
 */
class ItemsInTheirEventsTest {
	private static final int PASSIVE = 15;

	/** What an item is about to go through. */
	private enum Start {
		REMOVE, GIVE_BY_SCRIPT, HAND_OVER, PICK_UP, PUT_DOWN, USE, USE_LAST, POWER_UP, STACK, STACK_FULL, SELL, SET_POSITION, SWAP_DROP
	}

	/** What a script does to it in the event. */
	private enum Act {
		NOTHING, REMOVE_ITEM, DROP, GIVE_TO_SAME, GIVE_TO_OTHER, OTHER_SLOT, NO_CHARGES, KILL_CARRIER, REMOVE_CARRIER, CHANGE_OWNER,
		NO_INVENTORY, DROP_ANOTHER, KILL_ITEM, MOVE_ITEM, DROP_ANOTHER_AND_THIS, FILL_OTHER
	}

	static class Bag extends ContinuedGame.Story {
		@Override
		String units() {
			final String hero = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "abilList=");
			return String.join("\n", "[Xh01]", hero + "AInv", "[Xh02]", hero + "AIn2", "[Xh03]", hero, "[x001]",
					OldSaveWorld.FIGHTER, "acquire=0", "[x0p1]", "isbldg=1", "defType=fort", "collision=72", "sight=900", "nsight=600",
					"targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2", "HP=1500",
					"abilList=Apit");
		}

		@Override
		String misc() {
			return "ItemStackingEnabled=1\nPawnItemRange=300\nPawnItemRate=0.5\nGiveItemRange=150";
		}

		@Override
		String items() {
			final String carried = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\n";
			return "[xi01]" + carried + "abilList=AIab\nclass=Permanent\n[xi02]" + carried
					+ "abilList=AIhe\nusable=1\nuses=1\nperishable=1\nclass=Charged\n[xi03]" + carried
					+ "abilList=AIhe\nusable=1\nuses=2\nperishable=1\nstackMax=3\nclass=Charged\n[xi04]" + carried
					+ "abilList=AIhe\nusable=1\nuses=1\nperishable=1\npowerup=1\nclass=PowerUp\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AIn2]", "code=AInv", "levels=1", "DataA1=2", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AIhe]", "code=AIhe", "levels=1", "DataA1=150", "Cool1=1.2", "[AIab]", "code=AIab",
					"levels=1", "DataA1=3", "DataB1=2", "DataC1=1", "[Apit]", "code=Apit", "levels=1");
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(String.join("\n",
					"native GetManipulatedItem takes nothing returns item", "native RemoveItem takes item i returns nothing",
					"native UnitAddItem takes unit u, item i returns boolean",
					"native UnitRemoveItem takes unit u, item i returns nothing",
					"native UnitDropItemSlot takes unit u, item i, integer slot returns boolean",
					"native UnitDropItemPoint takes unit u, item i, real x, real y returns boolean",
					"native UnitDropItemTarget takes unit u, item i, widget t returns boolean",
					"native UnitUseItem takes unit u, item i returns boolean",
					"native SetItemCharges takes item i, integer n returns nothing",
					"native SetItemPosition takes item i, real x, real y returns nothing",
					"native SetWidgetLife takes widget w, real life returns nothing",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native UnitAddAbility takes unit u, integer id returns boolean", ""));
			final StringBuilder main = new StringBuilder("function main takes nothing returns nothing\nlocal trigger t\n");
			for (final JassGameEventsWar3 event : EVENTS) {
				script.append("function On").append(event).append(" takes nothing returns nothing\ncall Say(\"").append(event)
						.append(" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetManipulatedItem())))\nendfunction\n");
				main.append("set t = CreateTrigger()\ncall TriggerAddAction(t, function On").append(event).append(")\n");
				for (final int player : new int[] { 0, 1, PASSIVE }) {
					main.append("call TriggerRegisterPlayerUnitEvent(t, Player(").append(player)
							.append("), ConvertPlayerUnitEvent(").append(event.getEventId()).append("), null)\n");
				}
			}
			return script.append(main).append("set t = null\nendfunction\n").toString();
		}
	}

	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_PICKUP_ITEM, JassGameEventsWar3.EVENT_PLAYER_UNIT_USE_ITEM,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_STACK_ITEM, JassGameEventsWar3.EVENT_PLAYER_UNIT_PAWN_ITEM };

	static boolean flag(final JassValue value) {
		return ((BooleanJassValue) value).getValue();
	}

	/** An item, what happens to it and what the script does the first time an event comes. */
	private static final class Scene extends Bag {
		private final Start start;
		private final Act act;
		private final JassGameEventsWar3 event;
		private final List<String> wrong = new ArrayList<>();
		private final List<String> heard = new ArrayList<>();
		private final List<Integer> gold = new ArrayList<>();
		private boolean acted;
		private final Set<String> dropped = new HashSet<>();

		Scene(final Start start, final JassGameEventsWar3 event, final Act act) {
			this.start = start;
			this.event = event;
			this.act = act;
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (!what.startsWith("EVENT") || (this.item == null)) {
				return;
			}
			final String[] said = what.split(" ");
			this.heard.add(said[0].substring(18) + (said[1].equals("" + this.hero.getHandleId()) ? " hero" : " other")
					+ (said[2].equals("" + this.item.getHandleId()) ? " it" : " another"));
			this.gold.add(game.game.getPlayer(0).getGold());
			if (!said[0].endsWith("DROP_ITEM")) {
				this.dropped.remove(said[2]);
			}
			else if (!this.dropped.add(said[2])) {
				this.wrong.add(this.heard.get(this.heard.size() - 1) + " again");
			}
			if (this.heard.size() > 12) {
				throw new IllegalStateException("events without end " + this.heard);
			}
			if (this.acted || !said[0].equals(this.event.toString())) {
				return;
			}
			this.acted = true;
			final CUnit carrier = said[1].equals("" + this.other.getHandleId()) ? this.other : this.hero;
			switch (this.act) {
			case REMOVE_ITEM:
				game.call("RemoveItem", this.item);
				break;
			case DROP:
				game.call("UnitRemoveItem", carrier, this.item);
				break;
			case GIVE_TO_SAME:
				game.call("UnitAddItem", carrier, this.item);
				break;
			case GIVE_TO_OTHER:
				game.call("UnitAddItem", this.third, this.item);
				break;
			case OTHER_SLOT:
				game.call("UnitDropItemSlot", carrier, this.item, 4);
				break;
			case NO_CHARGES:
				game.call("SetItemCharges", this.item, 0);
				break;
			case KILL_CARRIER:
				game.call("KillUnit", carrier);
				break;
			case REMOVE_CARRIER:
				game.call("RemoveUnit", carrier);
				break;
			case CHANGE_OWNER:
				game.call("SetUnitOwner", carrier, game.game.getPlayer(1), true);
				break;
			case NO_INVENTORY:
				game.call("UnitRemoveAbility", carrier, War3ID.fromString("AInv").getValue());
				break;
			case DROP_ANOTHER:
				game.call("UnitRemoveItem", carrier, this.ring);
				break;
			case DROP_ANOTHER_AND_THIS:
				game.call("UnitRemoveItem", carrier, this.ring);
				game.call("UnitRemoveItem", carrier, this.item);
				break;
			case KILL_ITEM:
				game.call("SetWidgetLife", this.item, 0f);
				break;
			case MOVE_ITEM:
				game.call("SetItemPosition", this.item, 1500f, 1500f);
				break;
			case FILL_OTHER:
				for (int i = 0; i < 6; i++) {
					game.call("UnitAddItem", this.other, item(game, "xi01", 1300, 1300));
				}
				break;
			default:
				break;
			}
		}

		private static CItem item(final ContinuedGame game, final String type, final float x, final float y) {
			return game.game.createItem(War3ID.fromString(type), x, y);
		}

		private CUnit hero;
		private CUnit other;
		private CUnit third;
		private CUnit shop;
		private CItem ring;
		private CItem item;
		private CItem stack;

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				this.hero = game.place("Xh01", 0, 1000, 1000);
				this.other = game.place("Xh01", 0, 1100, 1000);
				this.third = game.place("Xh01", 0, 1000, 1100);
				this.shop = game.place("x0p1", PASSIVE, 1000, 800);
				this.ring = item(game, "xi01", 1000, 1000);
				game.call("UnitAddItem", this.hero, this.ring);
			}
			if (step == 5) {
				begin(game);
			}
			look(game, "step " + step);
		}

		private void begin(final ContinuedGame game) {
			final boolean charged = (this.start == Start.USE) || (this.start == Start.STACK) || (this.start == Start.STACK_FULL);
			final CItem made = item(game, charged ? "xi03" : this.start == Start.USE_LAST ? "xi02"
					: this.start == Start.POWER_UP ? "xi04" : "xi01", 1000, 1000);
			switch (this.start) {
			case PICK_UP:
				this.item = made;
				game.order(this.hero, "AInv", OrderIds.getitem, made.getHandleId(), false);
				return;
			case POWER_UP:
				this.item = made;
				game.call("UnitAddItem", this.hero, made);
				return;
			case STACK:
			case STACK_FULL:
				this.stack = item(game, "xi03", 1000, 1000);
				game.call("UnitAddItem", this.hero, this.stack);
				if (this.start == Start.STACK) {
					game.call("SetItemCharges", this.stack, 1);
				}
				this.item = made;
				game.call("UnitAddItem", this.hero, made);
				return;
			default:
				game.call("UnitAddItem", this.hero, made);
				this.item = made;
				break;
			}
			switch (this.start) {
			case REMOVE:
				game.call("RemoveItem", made);
				break;
			case GIVE_BY_SCRIPT:
				game.call("UnitAddItem", this.other, made);
				break;
			case HAND_OVER:
				game.call("UnitDropItemTarget", this.hero, made, this.other);
				break;
			case SELL:
				game.call("UnitDropItemTarget", this.hero, made, this.shop);
				break;
			case PUT_DOWN:
				game.call("UnitDropItemPoint", this.hero, made, 1050f, 1050f);
				break;
			case SWAP_DROP:
				game.call("UnitRemoveItem", this.hero, made);
				break;
			case SET_POSITION:
				game.call("SetItemPosition", made, 1300f, 1000f);
				break;
			default:
				this.hero.setLife(game.game, 100);
				if (!flag(game.call("UnitUseItem", this.hero, made))) {
					this.wrong.add("not used");
				}
				break;
			}
		}

		private void look(final ContinuedGame game, final String when) {
			if (this.wrong.isEmpty()) {
				final String fault = fault(game, this.act == Act.REMOVE_CARRIER);
				if (fault != null) {
					this.wrong.add(when + ": " + fault);
				}
			}
		}

	}

	private static ContinuedGame bag() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Bag());
		game.playTo(2);
		return game;
	}

	private static CItem item(final ContinuedGame game, final String type) {
		return game.game.createItem(War3ID.fromString(type), 1000, 1000);
	}

	private static void assertSound(final ContinuedGame game) {
		assertEquals(null, fault(game, false));
	}

	@Test
	void aCarrierThatChangesItsTypeLosesNoItemAndNoBonusTwice() throws IOException {
		for (final String type : new String[] { "Xh01", "Xh02", "Xh03", "x001" }) {
			final ContinuedGame game = bag();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			for (int i = 0; i < 4; i++) {
				game.call("UnitAddItem", hero, item(game, "xi01"));
			}
			game.playTo(4);
			hero.setTypeId(game.game, War3ID.fromString(type), false);
			assertSound(game);
			hero.setTypeId(game.game, War3ID.fromString("Xh01"), false);
			assertSound(game);
			game.playTo(8);
			assertSound(game);
			assertEquals(4, game.game.getItems().size());
		}
	}

	@Test
	void aCarriedItemThatBecomesAnotherStaysInItsSlot() throws IOException {
		final ContinuedGame game = bag();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CItem first = item(game, "xi02");
		final CItem second = item(game, "xi02");
		game.call("UnitAddItem", hero, first);
		game.call("UnitAddItem", hero, second);
		second.setTypeId(game.game, War3ID.fromString("xi01"));
		assertSound(game);
		assertEquals(1, hero.getInventoryData().getSlot(second));
		assertEquals(3, hero.getHeroData().getAgility().getBonus());
	}

	@Test
	void anItemGoesOnlyToAUnitThatCanHoldIt() throws IOException {
		final ContinuedGame game = bag();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit small = game.place("Xh02", 0, 1000, 1100);
		final CUnit none = game.place("x001", 0, 1000, 1200);
		final CUnit dead = game.place("Xh01", 0, 1000, 1300);
		final CUnit illusion = game.place("Xh01", 0, 1000, 1400);
		illusion.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
		dead.kill(game.game);
		final CItem ring = item(game, "xi01");
		game.call("UnitAddItem", small, item(game, "xi01"));
		game.call("UnitAddItem", small, item(game, "xi01"));
		game.playTo(4);
		assertTrue(flag(game.call("UnitAddItem", hero, ring)));
		// Twice changes nothing; one that has no room or no inventory leaves it where it is.
		assertTrue(flag(game.call("UnitAddItem", hero, ring)));
		assertFalse(flag(game.call("UnitAddItem", small, ring)));
		assertFalse(flag(game.call("UnitAddItem", none, ring)));
		assertEquals(hero, ring.getContainedUnit());
		assertEquals(3, game.said.size());
		for (final CUnit to : new CUnit[] { dead, hero, illusion, hero }) {
			game.call("UnitAddItem", to, ring);
			assertSound(game);
		}
	}

	/** Infinity less infinity is no damage, in both of the signs it can carry, and the next hit counts. */
	@Test
	void damageThatIsNoNumberLeavesAnItemWithItsLife() throws IOException {
		final CGenericDamageFlags flags = new CGenericDamageFlags(true, false);
		for (final int bits : new int[] { 0x7fc00000, 0xffc00000 }) {
			final ContinuedGame game = bag();
			final CItem item = item(game, "xi01");
			final float life = item.getLife();
			assertEquals(0, item.damage(game.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null,
					Float.intBitsToFloat(bits)));
			assertEquals(life, item.getLife());
			item.damage(game.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null, Float.POSITIVE_INFINITY);
			assertTrue(item.isDead());
			item.damage(game.game, null, flags, CAttackType.MAGIC, CDamageType.FIRE, null, Float.NEGATIVE_INFINITY);
			assertFalse(Float.isNaN(item.getLife()));
			game.close();
		}
	}

	/** The copies an illusion carries are nobody's items. */
	@Test
	void theItemsOfAnIllusionGoWithoutAnEventHoweverItGoes() throws IOException {
		for (final String end : new String[] { "killed", "removed", "time over", "dispelled", "given and removed", "no inventory" }) {
			final ContinuedGame game = bag();
			final CUnit illusion = game.place("Xh01", 0, 1000, 1400);
			final List<CItem> copies = new ArrayList<>();
			for (final String type : new String[] { "xi01", "xi02", "xi01" }) {
				copies.add(item(game, type));
				game.call("UnitAddItem", illusion, copies.get(copies.size() - 1));
			}
			illusion.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
			final int items = game.game.getItems().size();
			game.playTo(4);
			game.said.clear();
			switch (end) {
			case "killed":
				game.call("KillUnit", illusion);
				break;
			case "removed":
				game.call("RemoveUnit", illusion);
				break;
			case "time over":
				illusion.add(game.game, new CBuffTimedLife(game.game.getHandleIdAllocator().createHandleId(),
						War3ID.fromString("BTLF"), 0.2f, false));
				break;
			case "dispelled":
				final CGenericDamageFlags dispel = new CGenericDamageFlags(false, false);
				dispel.setOnlyDamageSummons(true);
				illusion.damage(game.game, null, dispel, CAttackType.SPELLS, CDamageType.UNIVERSAL, null, 100000);
				break;
			case "given and removed":
				illusion.changeOwner(game.game, 1, true);
				game.playTo(6);
				game.call("RemoveUnit", illusion);
				break;
			default:
				game.call("UnitRemoveAbility", illusion, War3ID.fromString("AInv").getValue());
				break;
			}
			game.playTo(20);
			assertEquals(end.equals("no inventory"), !illusion.isDead() && !illusion.isRemovedFromGame(), end);
			assertEquals(List.of(), game.said, end);
			assertEquals(items - copies.size(), game.game.getItems().size(), end);
			for (final CItem copy : copies) {
				assertTrue(copy.isRemoved(), end);
			}
			game.close();
		}
	}

	@Test
	void oneHeroGetsAPowerUpSeveralAreAfter() throws IOException {
		final ContinuedGame game = bag();
		final CUnit[] heroes = new CUnit[4];
		for (int i = 0; i < heroes.length; i++) {
			heroes[i] = game.place("Xh01", 0, 1300 + (i * 40), 1000);
			heroes[i].setLife(game.game, 100);
		}
		final CItem rune = game.game.createItem(War3ID.fromString("xi04"), 1360, 1060);
		for (final CUnit hero : heroes) {
			hero.order(game.game, new COrderTargetWidget(hero.getPlayerIndex(), game.ability(hero, "AInv"), OrderIds.getitem,
					rune.getHandleId(), false), false);
		}
		game.playTo(30);
		int healed = 0;
		for (final CUnit hero : heroes) {
			healed += hero.getLife() > 200 ? 1 : 0;
		}
		assertEquals(1, healed);
	}

	/**
	 * Items on their way: walked to, handed over, sold, put down, cast, stacked and cooling down, alone, with their type
	 * and with their group, while their carriers die, are loaded, change their owner or their form.
	 */
	private static final class Journey extends Bag {
		@Override
		String units() {
			return super.units() + String.join("\n", "\n[x0z1]", OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly"),
					"acquire=0", "moveHeight=200", "abilList=Acar,Aloa,Adro\n");
		}

		@Override
		String items() {
			final String carried = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\nclass=Charged\nusable=1\n";
			return super.items() + "[xi05]" + carried + "abilList=AIhe\ncooldownID=AIhx\n[xi06]" + carried
					+ "abilList=AIhx\ncooldownID=AIhx\nuses=3\n[xi07]" + carried
					+ "abilList=AIfs\nuses=2\nperishable=1\n[xi08]" + carried + "abilList=AIhy\nignoreCD=1\n";
		}

		@Override
		String abilities() {
			final String targets = "targs1=ground,air,structure,friend,player,neutral,organic,mechanical,tree,vuln,invu\n";
			return super.abilities().replace("Cool1=1.2", "Cool1=1.5") + String.join("\n", "\n[AIhx]", "code=AIhe",
					"levels=1", "DataA1=10", "Cool1=2.5", "[AIhy]", "code=AIhe", "levels=1", "DataA1=10", "Cool1=2",
					"[AIfs]", "code=AIfs", "levels=1", "Cool1=2", "Dur1=3", "HeroDur1=3", "DataA1=1", "UnitID1=x001", "[Acar]",
					"code=Acar", "levels=1", "DataA1=8", "Dur1=0.4", "Rng1=150", targets + "[Aloa]", "code=Aloa", "levels=1",
					"Rng1=250", targets + "[Adro]", "code=Adro", "levels=1", "Rng1=250", targets);
		}

		private static void give(final ContinuedGame game, final CUnit unit, final String... types) {
			for (final String type : types) {
				game.call("UnitAddItem", unit, item(game, type));
			}
		}

		private static CItem held(final CUnit unit, final int slot) {
			return unit.getInventoryData().getItemInSlot(slot);
		}

		private static void use(final ContinuedGame game, final CUnit unit, final int slot) {
			unit.setLife(game.game, 100);
			game.call("UnitUseItem", unit, held(unit, slot));
		}

		/** The end of a drop's event finds the item in another slot and another item gone; a stack finds the item given on. */
		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if ((said.length != 3) || !what.startsWith("EVENT") || (game.game.getGameTurnTick() < 60)) {
				return;
			}
			final CUnit unit = game.game.getUnit(Integer.parseInt(said[1]));
			if (what.startsWith("EVENT_PLAYER_UNIT_DROP") && (unit.getInventoryData() != null)
					&& (held(unit, 4) == null)) {
				game.call("UnitDropItemSlot", unit, game.game.getWidget(Integer.parseInt(said[2])), 4);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 5; i++) {
					game.place("Xh01", 0, 1000 + (i * 300), 1000);
				}
				game.place("x0p1", PASSIVE, 2200, 750);
				game.place("x0z1", 0, 1600, 1400);
				give(game, game.unit("Xh01", 0, 0), "xi01", "xi05", "xi05", "xi06", "xi02", "xi08");
				give(game, game.unit("Xh01", 0, 1), "xi05", "xi06", "xi07");
				give(game, game.unit("Xh01", 0, 2), "xi01", "xi03", "xi05");
				give(game, game.unit("Xh01", 0, 3), "xi01", "xi05");
				give(game, game.unit("Xh01", 0, 4), "xi01");
				return;
			}
			if (step < 3) {
				return;
			}
			final CUnit first = game.unit("Xh01", 0, 0);
			switch (step) {
			case 5:
				use(game, first, 1);
				use(game, game.unit("Xh01", 0, 1), 2);
				use(game, game.unit("Xh01", 0, 2), 2);
				break;
			case 10:
				// Carried from one hero to another while its cooldown runs, on foot and by script.
				game.call("UnitDropItemTarget", first, held(first, 1), game.unit("Xh01", 0, 1));
				game.call("UnitAddItem", game.unit("Xh01", 0, 3), held(game.unit("Xh01", 0, 2), 2));
				break;
			case 30:
				use(game, first, 5);
				use(game, game.unit("Xh01", 0, 1), 1);
				break;
			case 34:
				game.call("UnitDropItemPoint", first, held(first, 5), 900f, 1100f);
				game.call("SetItemCharges", held(game.unit("Xh01", 0, 1), 1), 0);
				break;
			case 45:
				game.call("UnitDropItemTarget", game.unit("Xh01", 0, 4), held(game.unit("Xh01", 0, 4), 0),
						game.unit("x0p1", PASSIVE, 0));
				give(game, game.unit("Xh01", 0, 2), "xi03");
				break;
			case 55:
				// Lying since step 48 with its cooldown running, which goes on on the hero that takes it.
				for (final CItem lying : game.game.getItems()) {
					if (lying.getTypeId().toString().equals("xi08")) {
						game.call("UnitAddItem", game.unit("Xh01", 0, 4), lying);
					}
				}
				break;
			case 58:
				use(game, game.unit("Xh01", 0, 4), 0);
				break;
			case 60:
				use(game, first, 4);
				use(game, game.unit("Xh01", 0, 1), 1);
				break;
			case 65:
				game.unit("Xh01", 0, 2).setTypeId(game.game, War3ID.fromString("Xh02"), false);
				game.order(game.unit("x0z1", 0, 0), "Aloa", OrderIds.load, game.unit("Xh01", 0, 2).getHandleId(), false);
				break;
			case 80:
				game.call("KillUnit", first);
				break;
			case 85:
				game.call("SetUnitOwner", game.unit("Xh01", 0, 1), game.game.getPlayer(1), true);
				break;
			case 90:
				game.call("RemoveUnit", game.unit("Xh01", 1, 0));
				break;
			default:
				break;
			}
			if (step > 95) {
				return;
			}
			final String fault = fault(game, true);
			if (fault != null) {
				throw new IllegalStateException("step " + step + ": " + fault);
			}
		}
	}

	@Test
	void savedOnTheirWayTheyArriveTheSame() throws IOException {
		assertEquals("", ContinuedGame.differences(new Journey(), 3, 100, 1, 130));
	}

	/** What is wrong with the items of a game, null when nothing is. */
	static String fault(final ContinuedGame game, final boolean carrierRemoved) {
		for (final CItem item : game.game.getItems()) {
			int places = 0;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				final CAbilityInventory inventory = unit.getInventoryData();
				for (int i = 0; (inventory != null) && (i < inventory.getItemCapacity()); i++) {
					if (inventory.getItemInSlot(i) == item) {
						places++;
						if ((item.getContainedInventory() != inventory) || (item.getContainedUnit() != unit)) {
							return "holder of " + item.getTypeId() + " is not who has it";
						}
					}
				}
			}
			if (places > 1) {
				return item.getTypeId() + " held " + places + " times";
			}
			if ((places == 1) && !item.isHidden()) {
				return item.getTypeId() + " held and on the ground";
			}
			if (carrierRemoved && (item.getContainedUnit() != null) && item.getContainedUnit().isRemovedFromGame()) {
				continue;
			}
			if ((places == 0) && (item.getContainedUnit() != null)) {
				return item.getTypeId() + " belongs to a unit that does not have it";
			}
			if ((places == 0) && item.isHidden() && !item.isDead()) {
				return item.getTypeId() + " is nowhere";
			}
		}
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			final CAbilityInventory inventory = unit.getInventoryData();
			int fromItems = 0;
			for (int i = 0; (inventory != null) && (i < inventory.getItemCapacity()); i++) {
				final CItem item = inventory.getItemInSlot(i);
				if (item != null) {
					if (item.isRemoved()) {
						return "a removed " + item.getTypeId() + " is held";
					}
					fromItems += inventory.getItemAbilities(item).size();
				}
			}
			int carried = 0;
			for (final CAbility ability : unit.getAbilities()) {
				carried += (ability.getAlias() != null) && ability.getAlias().toString().startsWith("AI")
						&& !(ability instanceof CAbilityInventory) ? 1 : 0;
			}
			if (carried != fromItems) {
				return unit.getTypeId() + " has " + carried + " abilities of items, its items give " + fromItems;
			}
			if (unit.getHeroData() != null) {
				int rings = 0;
				for (int i = 0; (inventory != null) && (i < inventory.getItemCapacity()); i++) {
					rings += (inventory.getItemInSlot(i) != null)
							&& inventory.getItemInSlot(i).getTypeId().toString().equals("xi01") ? 1 : 0;
				}
				if (unit.getHeroData().getAgility().getBonus() != (3 * rings)) {
					return unit.getTypeId() + " has " + unit.getHeroData().getAgility().getBonus() + " agility of " + rings
							+ " rings";
				}
			}
		}
		return null;
	}

	@Test
	void anItemIsPawnedBeforeItIsDroppedAndPaidForLast() throws IOException {
		final Scene scene = new Scene(Start.SELL, JassGameEventsWar3.EVENT_PLAYER_UNIT_PAWN_ITEM, Act.NOTHING);
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(4);
		final int before = game.game.getPlayer(0).getGold();
		game.playTo(40);
		assertEquals(List.of("PAWN_ITEM hero it", "DROP_ITEM hero it"), scene.heard);
		assertEquals(List.of(before, before), scene.gold);
		assertTrue(game.game.getPlayer(0).getGold() > before);
		assertTrue(scene.item.isRemoved());
		game.close();
	}

	@Test
	void anItemIsInOnePlaceWhateverItsEventsDo() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Start start : Start.values()) {
			for (final JassGameEventsWar3 event : EVENTS) {
				for (final Act act : Act.values()) {
					final Scene scene = new Scene(start, event, act);
					String fault;
					ContinuedGame game = null;
					try {
						game = new ContinuedGame(scene);
						game.playTo(40);
						if (!scene.acted) {
							break;
						}
						fault = scene.wrong.isEmpty() ? "" : scene.wrong.get(0);
					}
					catch (final RuntimeException e) {
						fault = "" + e + e.getStackTrace()[0];
					}
					if (!fault.isEmpty()) {
						wrong.append(start).append(", ").append(act).append(" in ").append(event).append(": ").append(fault)
								.append(" ").append(scene.heard).append('\n');
					}
				}
			}
		}
		assertEquals("", wrong.toString());
	}
}
