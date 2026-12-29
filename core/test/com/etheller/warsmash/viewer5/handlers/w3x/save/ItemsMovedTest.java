package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Items on their way from the ground to a unit, from unit to unit and back, and what they leave behind on a unit. */
class ItemsMovedTest {
	/** Attribute, armour, attack, life, mana, regeneration, speed and aura items, with percent bonuses among them. */
	private static final String[] BONUSES = { "AIab DataA1=3 DataB1=2 DataC1=1", "AIab DataC1=4", "AIat DataA1=9",
			"AIde DataA1=5", "AIml DataA1=150", "AIml DataA1=37", "AImm DataA1=100", "AIas DataA1=0.15", "AIrm DataA1=0.35",
			"Arel DataA1=2.3", "AIms DataA1=60", "AHad DataA1=0.15 DataB1=1", "AHad DataA1=1.5", "AHab DataA1=0.75",
			"AOae DataA1=0.1 DataB1=0.15", "AUau DataA1=0.1 DataB1=1.5", "AEar DataA1=0.13 DataB1=1 DataC1=1" };

	private static class Packs extends ItemsInTheirEventsTest.Bag {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			// One whose inventory uses no items.
			return super.units() + "\n[x0pk]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nabilList=AInu\n";
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder(super.items());
			for (int i = 0; i < BONUSES.length; i++) {
				items.append("[").append(bonus(i)).append("]\nHP=75\ndroppable=1\nclass=Permanent\nabilList=Y")
						.append(bonus(i).substring(1)).append("\n");
			}
			return items.toString();
		}

		@Override
		String abilities() {
			final StringBuilder abilities = new StringBuilder(super.abilities()).append(
					"\n[AInu]\ncode=AInv\nlevels=1\nDataA1=2\nDataB1=1\nDataC1=0\nDataD1=1\nDataE1=1\n");
			for (int i = 0; i < BONUSES.length; i++) {
				abilities.append("[Y").append(bonus(i).substring(1)).append("]\ncode=").append(BONUSES[i].replace(' ', '\n'))
						.append("\nlevels=1\nArea1=400\ntargs1=ground,friend,self,vuln,invu\nBuffID1=B").append(bonus(i).substring(1))
						.append("\n");
			}
			return abilities.toString();
		}
	}

	private static String bonus(final int index) {
		return String.format("yb%02d", index);
	}

	private static CItem item(final ContinuedGame game, final String type) {
		return game.game.createItem(War3ID.fromString(type), 1000, 1000);
	}

	private static void pickUp(final ContinuedGame game, final CUnit unit, final String inventory, final CItem item) {
		new CPlayerUnitOrderExecutor(game.game, 0).issueTargetOrder(unit.getHandleId(), ContinuedGame.ability(unit, inventory),
				OrderIds.getitem, item.getHandleId(), false);
	}

	private static boolean flag(final JassValue value) {
		return ItemsInTheirEventsTest.flag(value);
	}

	/** Says the drops of the unit a script watches too, and notes what the natives answer in them. */
	private static final class Removal extends Packs {
		private final List<String> drops = new ArrayList<>();
		private CUnit other;
		private CItem givenOn;

		@Override
		String script() {
			return super.script()
					.replace("function OnEVENT_PLAYER_UNIT_DROP_ITEM takes",
							"native UnitHasItem takes unit u, item i returns boolean\ntype unitevent extends eventid\n"
									+ "constant native ConvertUnitEvent takes integer i returns unitevent\n"
									+ "native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event\n"
									+ "function OnUnit takes nothing returns nothing\ncall Say(\"UNIT \" + "
									+ "I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetManipulatedItem())))\nendfunction\n"
									+ "function OnEVENT_PLAYER_UNIT_DROP_ITEM takes")
					.replace("function OnEVENT_PLAYER_UNIT_PICKUP_ITEM takes nothing returns nothing\n",
							"function OnEVENT_PLAYER_UNIT_PICKUP_ITEM takes nothing returns nothing\n"
									+ "local trigger t = CreateTrigger()\ncall TriggerAddAction(t, function OnUnit)\n"
									+ "call TriggerRegisterUnitEvent(t, GetTriggerUnit(), ConvertUnitEvent("
									+ JassGameEventsWar3.EVENT_UNIT_DROP_ITEM.getEventId() + "))\n");
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (!what.startsWith("UNIT ") && !what.startsWith("EVENT_PLAYER_UNIT_DROP_ITEM ")) {
				return;
			}
			final String[] said = what.split(" ");
			final CUnit unit = game.game.getUnit(Integer.parseInt(said[1]));
			final CItem item = (CItem) game.game.getWidget(Integer.parseInt(said[2]));
			this.drops.add((said[0].equals("UNIT") ? "unit " : "player ") + unit.getTypeId() + " " + item.getTypeId()
					+ (flag(game.call("UnitHasItem", unit, item)) ? " held" : ""));
			if ((item == this.givenOn) && (item.getContainedUnit() == null)) {
				assertTrue(flag(game.call("UnitAddItem", this.other, item)));
			}
		}
	}

	@Test
	void aRemovedUnitDropsItsItemsAndTheyAreGone() throws IOException {
		for (final boolean illusion : new boolean[] { false, true }) {
			final Removal story = new Removal();
			final ContinuedGame game = new ContinuedGame(story);
			game.playTo(2);
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			story.other = game.place("Xh02", 0, 1200, 1000);
			final CItem ring = item(game, "xi01");
			assertTrue(flag(game.call("UnitAddItem", hero, ring)));
			if (illusion) {
				hero.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
			}
			game.call("RemoveUnit", hero);
			// an illusion's items are copies and nobody's: they go without an event
			final List<String> told = illusion ? List.of() : Arrays.asList("player Xh01 xi01", "unit Xh01 xi01");
			assertEquals(told, sorted(story.drops));
			assertTrue(ring.isRemoved());
			assertFalse(game.game.getItems().contains(ring));
			game.call("RemoveUnit", hero);
			game.playTo(10);
			assertEquals(told.size(), story.drops.size());
			assertNull(ItemsInTheirEventsTest.fault(game, false));
			game.close();
		}
	}

	@Test
	void anItemGivenOnInTheDropOfARemovedUnitStays() throws IOException {
		final Removal story = new Removal();
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		story.other = game.place("Xh02", 0, 1200, 1000);
		final CItem ring = item(game, "xi01");
		final CItem potion = item(game, "xi02");
		game.call("UnitAddItem", hero, ring);
		game.call("UnitAddItem", hero, potion);
		story.givenOn = potion;
		game.call("RemoveUnit", hero);
		game.playTo(10);
		assertTrue(ring.isRemoved());
		assertFalse(potion.isRemoved());
		assertEquals(story.other, potion.getContainedUnit());
		assertNull(ItemsInTheirEventsTest.fault(game, false));
		game.close();
	}

	private static List<String> sorted(final List<String> list) {
		final List<String> sorted = new ArrayList<>(list);
		sorted.sort(null);
		return sorted;
	}

	@Test
	void aHeroThatLosesItsInventoryOnTheWayLeavesTheItemWhereItLies() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Packs());
		game.playTo(2);
		final CUnit hero = game.place("Xh01", 0, 700, 1000);
		final CItem ring = item(game, "xi01");
		game.playTo(5);
		pickUp(game, hero, "AInv", ring);
		game.playTo(9);
		assertTrue(hero.getX() > 700);
		game.call("UnitRemoveAbility", hero, War3ID.fromString("AInv").getValue());
		game.playTo(80);
		assertNull(ring.getContainedUnit());
		assertFalse(ring.isHidden());
		assertNull(ItemsInTheirEventsTest.fault(game, false));
		game.close();
	}

	/** Without the use of items a power up is carried like any other, so that a full inventory has no room for it. */
	@Test
	void aFullInventoryThatUsesNoItemsHasNoRoomForAPowerUp() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Packs());
		game.playTo(2);
		final CUnit pack = game.place("x0pk", 0, 700, 1000);
		final CUnit other = game.place("x0pk", 0, 1300, 1000);
		final CItem rune = item(game, "xi04");
		assertTrue(flag(game.call("UnitAddItem", other, rune)));
		assertEquals(other, rune.getContainedUnit());
		game.call("UnitAddItem", pack, item(game, "xi01"));
		game.call("UnitAddItem", pack, item(game, "xi02"));
		assertFalse(pack.getInventoryData().hasRoomFor(game.game, pack, rune));
		assertFalse(flag(game.call("UnitAddItem", pack, rune)));
		assertEquals(other, rune.getContainedUnit());
		final CItem lying = item(game, "xi04");
		game.playTo(5);
		pickUp(game, pack, "AInu", lying);
		game.playTo(30);
		assertEquals(700, pack.getX(), 0.01f);
		game.close();
	}

	/** Two heroes gain the same levels; one of them wears and takes off what comes. */
	@Test
	void bonusesPutOnAndOffInAnyOrderLeaveNothingBehind() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Packs());
		game.playTo(2);
		final CUnit hero = game.place("Xh01", 0, 600, 600);
		final CUnit bare = game.place("Xh01", 0, 3400, 3400);
		final List<CItem> off = new ArrayList<>();
		final List<CItem> on = new ArrayList<>();
		for (int i = 0; i < BONUSES.length; i++) {
			off.add(item(game, bonus(i)));
		}
		final Random random = new Random(5);
		for (int i = 0; i < 1000; i++) {
			if ((on.size() == 6) || (!on.isEmpty() && random.nextBoolean())) {
				final CItem item = on.remove(random.nextInt(on.size()));
				game.call("UnitRemoveItem", hero, item);
				off.add(item);
			}
			else {
				final CItem item = off.remove(random.nextInt(off.size()));
				assertTrue(flag(game.call("UnitAddItem", hero, item)));
				on.add(item);
			}
			if ((i % 25) == 0) {
				game.playTo(game.game.getGameTurnTick() + 1);
			}
			if (i == 500) {
				hero.setLife(game.game, 1);
				hero.getHeroData().addXp(game.game, hero, 700, true);
				bare.getHeroData().addXp(game.game, bare, 700, true);
			}
		}
		for (final CItem item : on) {
			game.call("UnitRemoveItem", hero, item);
		}
		assertTrue(hero.getLife() >= 1);
		game.playTo(game.game.getGameTurnTick() + 100);
		for (final CUnit unit : new CUnit[] { hero, bare }) {
			unit.setLife(game.game, 500);
			unit.setMana(50);
		}
		// What they regenerate is the same too.
		game.playTo(game.game.getGameTurnTick() + 100);
		assertEquals(numbers(bare), numbers(hero));
		game.close();
	}

	private static String numbers(final CUnit unit) {
		return unit.getMaximumLife() + " " + unit.getMaximumMana() + " " + unit.getSpeed() + " "
				+ unit.getCurrentDefenseDisplay() + " " + unit.getTemporaryDefenseBonus() + " "
				+ unit.getLife() + " " + unit.getMana() + " " + unit.getHeroData().getStrength().getCurrent() + " "
				+ unit.getHeroData().getAgility().getCurrent() + " " + unit.getHeroData().getIntelligence().getCurrent() + " "
				+ unit.getUnitSpecificAttacks().get(0).getMinDamageDisplay() + " "
				+ unit.getUnitSpecificAttacks().get(0).getTotalTemporaryDamageBonus() + " "
				+ unit.getUnitSpecificAttacks().get(0).getCooldownTime() + " " + unit.getAbilities().size();
	}

	/** Worn, taken off, handed over and lost with their carrier on both sides of a save. */
	@Test
	void bonusesGoOnTheSameFromASave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Packs() {
			@Override
			void before(final int step, final ContinuedGame game) {
				if (step == 1) {
					game.place("Xh01", 0, 600, 600);
					game.place("Xh01", 0, 900, 600);
					for (int i = 0; i < 6; i++) {
						game.call("UnitAddItem", game.unit("Xh01", 0, 0), item(game, bonus(i * 2)));
						game.call("UnitAddItem", game.unit("Xh01", 0, 1), item(game, bonus((i * 2) + 5)));
					}
				}
				if ((step < 10) || ((step % 5) != 0) || (step > 60)) {
					return;
				}
				final CUnit first = game.unit("Xh01", 0, 0);
				final CUnit second = game.unit("Xh01", 0, 1);
				final CItem item = first.getInventoryData().getItemInSlot((step / 5) % 6);
				if (step == 35) {
					first.getHeroData().addXp(game.game, first, 700, true);
				}
				else if (step == 60) {
					game.call("RemoveUnit", second);
				}
				else if ((item != null) && ((step % 10) == 0)) {
					game.call("UnitRemoveItem", first, item);
				}
				else if (second.getInventoryData().getItemInSlot((step / 5) % 6) != null) {
					game.call("UnitAddItem", first, second.getInventoryData().getItemInSlot((step / 5) % 6));
				}
			}
		}, 5, 62, 6, 110));
	}
}
