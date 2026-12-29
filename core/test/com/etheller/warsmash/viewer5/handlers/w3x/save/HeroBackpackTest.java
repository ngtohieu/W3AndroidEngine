package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityBackpack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The backpack: more places for items, which do nothing for the hero there, and go with it like the others. */
class HeroBackpackTest extends HeroSystemsWorld {
	private static final int RING = 4;
	private static final int PASSIVE_PLAYER = 15;

	private CItem pack;
	private CItem ring;
	private int bare;

	@BeforeEach
	void begin() throws IOException {
		start(new Story());
		this.pack = carried("xb01");
		this.bare = agility();
		this.ring = carried("xr01");
		heard();
	}

	private CAbilityInventory inventory() {
		return this.hero.getInventoryData();
	}

	private void stow(final int place, final CItem item) {
		itemOrder(OrderIds.stowItem(place), item);
	}

	private void drag(final int slot, final CItem item) {
		itemOrder(OrderIds.itemDragFirst(false) + slot, item);
	}

	private void fillSlots() {
		for (int i = 0; i < 4; i++) {
			carried("xr01");
		}
	}

	private void removeItem(final CItem item) {
		both(played -> played.call("UnitRemoveItem", played.unit(HERO, 0, 0), played.game.getWidget(item.getHandleId())));
		steps(1);
	}

	@Test
	void anItemInItDoesNothingForTheHero() {
		final int with = agility();
		assertTrue(with > this.bare);
		stow(7, this.ring);
		assertEquals(7, inventory().getBackpackPlace(this.ring));
		assertNull(inventory().getItemInSlot(1));
		assertEquals(this.bare, agility());
		assertTrue(this.ring.isHidden());
		stow(29, this.ring);
		assertEquals(29, inventory().getBackpackPlace(this.ring));
		stow(30, this.ring);
		assertEquals(29, inventory().getBackpackPlace(this.ring));
		drag(4, this.ring);
		assertEquals(4, inventory().getSlot(this.ring));
		assertEquals(with, agility());
		assertEquals("", heard(this.ring));
	}

	@Test
	void itemsChangePlacesAndTheBackpackStaysOut() {
		final CItem second = carried("xh01");
		stow(0, this.ring);
		stow(0, second);
		assertEquals(0, inventory().getBackpackPlace(second));
		assertEquals(2, inventory().getSlot(this.ring));
		stow(1, this.pack);
		assertEquals(0, inventory().getSlot(this.pack));
		drag(0, second);
		assertEquals(0, inventory().getSlot(this.pack));
		assertEquals(0, inventory().getBackpackPlace(second));
	}

	@Test
	void itemsAreWornFromItAndPutBack() {
		level(3);
		final int with = agility();
		stow(3, this.ring);
		itemOrder(OrderIds.equipItem(RING), this.ring);
		assertEquals(RING, inventory().getLoadoutSlot(this.ring));
		assertEquals(with, agility());
		stow(3, this.ring);
		assertEquals(3, inventory().getBackpackPlace(this.ring));
		assertTrue(agility() < with);
		assertEquals("EQUIP_ITEM 0, UNEQUIP_ITEM 0", heard(this.ring));
	}

	@Test
	void aFullInventoryPicksUpIntoIt() {
		fillSlots();
		final int with = agility();
		final CItem picked = item("xr01");
		itemOrder(OrderIds.getitem, picked);
		steps(5);
		assertEquals(0, inventory().getBackpackPlace(picked));
		assertEquals(with, agility());
		assertEquals("PICKUP_ITEM 0", heard(picked));
		final CItem given = carried("xh01");
		assertEquals(1, inventory().getBackpackPlace(given));
	}

	@Test
	void aShopSellsIntoIt() {
		fillSlots();
		both(played -> {
			played.place("x0s1", PASSIVE_PLAYER, X + 150, Y);
			played.game.getPlayer(0).setGold(1000);
		});
		steps(60);
		both(played -> played.call("IssueNeutralImmediateOrderById", played.game.getPlayer(0),
				played.unit("x0s1", PASSIVE_PLAYER, 0), War3ID.fromString("xs01").getValue()));
		steps(5);
		assertEquals(War3ID.fromString("xs01"), inventory().getItemInBackpack(0).getTypeId());
	}

	@Test
	void anItemInItIsDroppedAndGiven() {
		both(played -> played.place("Xh01", 0, X + 60, Y));
		final CUnit friend = this.game.unit("Xh01", 0, 0);
		final CItem second = carried("xh01");
		stow(0, this.ring);
		stow(1, second);
		command(player -> player.issueDropItemAtPointOrder(this.hero.getHandleId(), inventory().getHandleId(),
				OrderIds.dropitem, this.ring.getHandleId(), X + 50, Y, false));
		steps(20);
		assertFalse(this.ring.isHidden());
		assertEquals("DROP_ITEM 0", heard(this.ring));
		command(player -> player.issueDropItemAtTargetOrder(this.hero.getHandleId(), inventory().getHandleId(),
				OrderIds.dropitem, second.getHandleId(), friend.getHandleId(), false));
		steps(40);
		assertEquals(0, friend.getInventoryData().getSlot(second));
		assertFalse(inventory().isHeld(second));
	}

	@Test
	void itsContentsArePutDownWithIt() {
		stow(12, this.ring);
		removeItem(this.pack);
		assertFalse(inventory().isHeld(this.ring));
		assertFalse(this.ring.isHidden());
		assertEquals(this.hero.getX(), this.ring.getX(), 200);
		assertEquals(0, CAbilityBackpack.placesOf(this.hero));
		assertEquals("DROP_ITEM 1, DROP_ITEM 0", heard(this.ring, this.pack));
	}

	@Test
	void aRemovedHeroTakesAllWithIt() {
		stow(0, this.ring);
		both(played -> played.call("RemoveUnit", played.unit(HERO, 0, 0)));
		steps(2);
		assertTrue(this.ring.isRemoved());
		assertTrue(this.pack.isRemoved());
		assertEquals("DROP_ITEM 1, DROP_ITEM 0", heard(this.ring, this.pack));
	}

	@Test
	void aCooldownGoesOnInIt() {
		final CItem scroll = carried("xi03");
		both(played -> played.unit(HERO, 0, 0).setLife(played.game, 10));
		command(player -> player.issueImmediateOrder(this.hero.getHandleId(), inventory().getHandleId(),
				OrderIds.itemuse00 + 2, false));
		assertEquals(1, scroll.getCharges());
		stow(0, scroll);
		drag(2, scroll);
		both(played -> played.unit(HERO, 0, 0).setLife(played.game, 10));
		command(player -> player.issueImmediateOrder(this.hero.getHandleId(), inventory().getHandleId(),
				OrderIds.itemuse00 + 2, false));
		assertEquals(1, scroll.getCharges());
	}

	@Test
	void scriptsSeeItAfterTheSlots() {
		stow(2, this.ring);
		assertEquals("6", this.game.call("UnitInventorySize", this.hero).toString());
		assertEquals("1", this.game.call("UnitInventoryCount", this.hero).toString());
		assertEquals("36", this.game.call("UnitExtendedInventorySize", this.hero).toString());
		assertSame(this.pack, ((HandleJassValue) this.game.call("UnitItemInBagSlot", this.hero, 0)).getJavaValue());
		assertSame(this.ring, ((HandleJassValue) this.game.call("UnitItemInBagSlot", this.hero, 8)).getJavaValue());
		assertTrue(ItemsInTheirEventsTest.flag(this.game.call("UnitHasItem", this.hero, this.ring)));
		assertTrue(ItemsInTheirEventsTest.flag(this.game.call("UnitHasItemBagged", this.hero, this.ring)));
		assertTrue(ItemsInTheirEventsTest.flag(this.game.call("IsItemInBag", this.ring)));
	}

	@Test
	void aSavedGameHasThem() throws IOException {
		final int with = agility();
		stow(5, this.ring);
		saveAndLoad();
		final CItem stowed = inventory().getItemInBackpack(5);
		assertEquals(this.ring.getHandleId(), stowed.getHandleId());
		assertEquals(this.bare, agility());
		drag(1, stowed);
		assertEquals(with, agility());
	}

	@Test
	void theyGoWithTheHeroIntoTheNextMap() throws Exception {
		stow(5, this.ring);
		final CUnit next = nextMap();
		assertEquals(War3ID.fromString("xr01"), next.getInventoryData().getItemInBackpack(5).getTypeId());
		assertNull(next.getInventoryData().getItemInSlot(1));
	}
}
