package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderDropItemAtTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What the items of a hero go through with it: each is in one place at a time and gives what it gives to its carrier. */
class HeroItemsTest extends HeroTestWorld {
	private enum State {
		ALIVE, SLAIN, SLAIN_AND_DROPS, DISSIPATED, IN_QUEUE, OTHER_TYPE
	}

	private enum Act {
		NOTHING, REVIVED, KILLED, TYPE_CHANGED, MADE_A_UNIT_AND_BACK, INVENTORY_TAKEN, ITEM_CHANGED, POTION_CHANGED, ITEM_REMOVED,
		ITEM_BROKEN, SLOTS_SWAPPED, GIVEN, LEVELLED
	}

	private int hero;
	private int friend;
	private int altar;
	private int pendant;
	private int potion;
	private final List<Integer> items = new ArrayList<>();

	private CAbilityInventory inventory() {
		return at(this.hero).getInventoryData();
	}

	private void start(final State state) throws IOException {
		newGame();
		this.items.clear();
		final CUnit unit = unit(PALADIN, OWNER, X, Y);
		this.hero = unit.getHandleId();
		this.friend = unit(PALADIN, OWNER, X + 100, Y).getHandleId();
		this.altar = unit(ALTAR, OWNER, X + 1024, Y).getHandleId();
		this.pendant = item(PENDANT, X, Y).getHandleId();
		this.potion = item(POTION, X, Y).getHandleId();
		this.items.addAll(List.of(this.pendant, this.potion));
		run(1);
		assertEquals("", itemBooks(this.items));
		assertEquals(1, inventory().giveItem(this.game, unit, itemAt(this.pendant), 1, false));
		assertEquals(4, inventory().giveItem(this.game, unit, itemAt(this.potion), 4, false));
		assertEquals("", itemBooks(this.items));
		unit.setLife(this.game, 500);
		unit.order(this.game, OrderIds.itemuse00 + 4, null, false);
		run(1);
		assertEquals(1, itemAt(this.potion).getCharges());
		assertTrue(cooling() > 0);
		switch (state) {
		case SLAIN_AND_DROPS:
			inventory().setPermissions(true, true, true, true);
			unit.kill(this.game);
			assertNull(itemAt(this.pendant).getContainedInventory());
			break;
		case SLAIN:
			unit.kill(this.game);
			break;
		case DISSIPATED:
		case IN_QUEUE:
			unit.kill(this.game);
			run(GONE + 5);
			if (state == State.IN_QUEUE) {
				assertTrue(at(this.altar).order(this.game, OrderIds.revive, unit, false));
			}
			break;
		case OTHER_TYPE:
			unit.setTypeId(this.game, SEER, true);
			break;
		default:
			break;
		}
		run(1);
	}

	private int cooling() {
		return at(this.hero).getCooldownRemainingTicks(this.game, CAbilityItemHeal.CODE);
	}

	private void act(final Act act) {
		final CUnit unit = at(this.hero);
		switch (act) {
		case REVIVED:
			if (unit.isDead()) {
				unit.reviveHeroAtPoint(this.game, X, Y, false);
			}
			break;
		case KILLED:
			unit.kill(this.game);
			break;
		case TYPE_CHANGED:
			unit.setTypeId(this.game, unit.getTypeId().equals(SEER) ? PALADIN : SEER, true);
			break;
		case MADE_A_UNIT_AND_BACK:
			unit.setTypeId(this.game, FOOTMAN, true);
			assertEquals("", itemBooks(this.items));
			unit.setTypeId(this.game, PALADIN, true);
			break;
		case INVENTORY_TAKEN:
			unit.remove(this.game, inventory());
			assertEquals("", itemBooks(this.items));
			for (final int id : this.items) {
				assertNull(itemAt(id).getContainedInventory());
			}
			final CAbility again = newAbility(INVENTORY, nextId());
			give(unit, again);
			break;
		case ITEM_CHANGED:
			itemAt(this.pendant).setTypeId(this.game, POTION);
			break;
		case POTION_CHANGED:
			itemAt(this.potion).setTypeId(this.game, PENDANT);
			break;
		case ITEM_REMOVED:
			this.game.removeItem(itemAt(this.pendant));
			break;
		case ITEM_BROKEN:
			itemAt(this.pendant).setLife(this.game, 0);
			break;
		case SLOTS_SWAPPED:
			inventory().moveItemToSlot(itemAt(this.pendant), 4);
			break;
		case GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case LEVELLED:
			unit.getHeroData().setHeroLevel(this.game, unit, 4, false);
			break;
		default:
			break;
		}
	}

	private String slots() {
		final StringBuilder slots = new StringBuilder();
		for (int i = 0; i < 6; i++) {
			final CItem item = inventory().getItemInSlot(i);
			slots.append(item == null ? "-" : item.getHandleId() == this.pendant ? "a" : "b");
		}
		return slots.toString();
	}

	@ParameterizedTest
	@EnumSource(State.class)
	void everyItemIsInOnePlace(final State state) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			for (int loaded = 0; loaded < 3; loaded++) {
				final int save = loaded;
				cases.add(() -> check(state, act, save));
			}
		}
		assertAll(cases);
	}

	private void check(final State state, final Act act, final int loaded) throws IOException {
		final String when = state + " " + act + " loaded " + loaded;
		start(state);
		if (loaded == 1) {
			saveAndLoad();
		}
		assertEquals("", itemBooks(this.items), when + " before");
		final String slots = slots();
		final int cooling = cooling();
		act(act);
		assertEquals("", itemBooks(this.items) + heroBooks(), when + " at once");
		if (loaded == 2) {
			run(1);
			saveAndLoad();
		}
		switch (act) {
		case MADE_A_UNIT_AND_BACK:
		case INVENTORY_TAKEN:
			assertEquals("------", slots(), when);
			break;
		case ITEM_REMOVED:
			assertEquals(slots.replace('a', '-'), slots(), when);
			assertNull(itemAt(this.pendant), when);
			break;
		case ITEM_BROKEN:
			break;
		case SLOTS_SWAPPED:
			assertEquals(slots.equals("------") ? slots : "-b--a-", slots(), when);
			break;
		default:
			assertEquals(slots, slots(), when);
			break;
		}
		assertEquals(cooling - (loaded == 2 ? 1 : 0), cooling(), when);
		for (int step = 0; step < 10; step++) {
			run(1);
			assertEquals("", itemBooks(this.items) + heroBooks(), when + " step " + step);
		}
		final String later = slots();
		run(GONE + 10);
		if (at(this.hero).isDead()) {
			at(this.hero).reviveHeroAtPoint(this.game, X, Y, false);
		}
		run(1);
		assertEquals("", itemBooks(this.items) + heroBooks(), when + " back");
		assertEquals(later, slots(), when + " back");
		// Dropped, taken up and used.
		for (int i = 0; i < 6; i++) {
			inventory().dropItem(this.game, at(this.hero), i, X, Y, false);
		}
		assertEquals("", itemBooks(this.items), when + " dropped");
		for (final int id : this.items) {
			if ((itemAt(id) != null) && !itemAt(id).isDead()) {
				assertTrue(inventory().giveItem(this.game, at(this.hero), itemAt(id), false) >= 0, when);
			}
		}
		assertEquals("", itemBooks(this.items), when + " taken up");
	}

	/** Two heroes hand each other their items while one of them dies, goes, or gets out of the way. */
	@Test
	void aTradeOneOfThemDoesNotSurvive() throws IOException {
		for (int act = 0; act < 8; act++) {
			for (int step = 0; step < 6; step++) {
				for (int loaded = 0; loaded < 2; loaded++) {
					start(State.ALIVE);
					final String when = "act " + act + " step " + step + " loaded " + loaded;
					final int theirs = item(PENDANT, X, Y).getHandleId();
					this.items.add(theirs);
					at(this.friend).getInventoryData().giveItem(this.game, at(this.friend), itemAt(theirs), false);
					at(this.friend).setPoint(X + 260, Y, this.game.getWorldCollision(), this.game.getRegionManager());
					hand(this.hero, this.pendant, this.friend);
					hand(this.friend, theirs, this.hero);
					run(step);
					if (loaded == 1) {
						saveAndLoad();
					}
					final CUnit first = at(this.hero);
					switch (act) {
					case 1:
						first.kill(this.game);
						break;
					case 2:
						first.getInventoryData().setPermissions(true, true, true, true);
						first.kill(this.game);
						break;
					case 3:
						at(this.friend).kill(this.game);
						break;
					case 4:
						first.setTypeId(this.game, FOOTMAN, true);
						break;
					case 5:
						this.game.removeItem(itemAt(this.pendant));
						break;
					case 6:
						itemAt(this.pendant).setTypeId(this.game, POTION);
						break;
					case 7:
						first.kill(this.game);
						first.reviveHeroAtPoint(this.game, X, Y, false);
						break;
					default:
						break;
					}
					for (int i = 0; i < 60; i++) {
						assertEquals("", itemBooks(this.items) + heroBooks(), when + " after " + i);
						run(1);
					}
					if (act == 0) {
						assertEquals(this.friend, itemAt(this.pendant).getContainedUnit().getHandleId(), when);
						assertEquals(this.hero, itemAt(theirs).getContainedUnit().getHandleId(), when);
					}
				}
			}
		}
	}

	private void hand(final int from, final int item, final int to) {
		at(from).order(this.game, new COrderDropItemAtTargetWidget(OWNER,
				at(from).getInventoryData().getHandleId(), OrderIds.dropitem, item, to, false), false);
	}

	/** A script on the drop event of the item that is being changed takes it away, gives it on or kills the carrier. */
	@Test
	void anItemChangedWhileAScriptWatches() throws IOException {
		for (int act = 0; act < 4; act++) {
			start(State.ALIVE);
			final int script = act;
			final boolean[] done = new boolean[1];
			player(OWNER).addEvent(new CPlayerEvent(null, player(OWNER), null, JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM, null) {
				@Override
				public void fire(final CUnit unit, final TriggerExecutionScope scope) {
					if (done[0]) {
						return;
					}
					done[0] = true;
					switch (script) {
					case 0:
						HeroItemsTest.this.game.removeItem(itemAt(HeroItemsTest.this.pendant));
						break;
					case 1:
						at(HeroItemsTest.this.hero).kill(HeroItemsTest.this.game);
						break;
					case 2:
						at(HeroItemsTest.this.hero).remove(HeroItemsTest.this.game, inventory());
						break;
					default:
						inventory().giveItem(HeroItemsTest.this.game, unit, item(POTION, X, Y), 1, false);
						break;
					}
				}
			});
			itemAt(this.pendant).setTypeId(this.game, POTION);
			assertTrue(done[0]);
			run(3);
			assertEquals("", itemBooks(this.items) + heroBooks(), "act " + act);
		}
	}

	/** An illusion is given nothing: what it held would go with it. */
	@Test
	void anIllusionIsHandedNothing() throws IOException {
		for (int loaded = 0; loaded < 2; loaded++) {
			start(State.ALIVE);
			final int image = CIllusions.create(this.game, at(this.friend), OWNER, X + 60, Y + 60, 0, 1, 1, 60, SKILL).getHandleId();
			run(1);
			hand(this.hero, this.pendant, image);
			if (loaded == 1) {
				saveAndLoad();
			}
			run(20);
			assertNull(at(image).getInventoryData().getItemInSlot(0));
			at(image).kill(this.game);
			run(3 * SECOND);
			assertNotNull(itemAt(this.pendant));
			assertEquals("", itemBooks(this.items) + heroBooks());
		}
	}
}
