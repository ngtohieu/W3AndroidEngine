package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityEquipment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The equipment places a hero's backpack opens: worn by order from its level on, and kept wherever the hero goes. */
class HeroEquipmentTest extends HeroSystemsWorld {
	private static final int HEAD = 0;
	private static final int RING = 4;

	private CItem pack;
	private CItem ring;

	@BeforeEach
	void begin() throws IOException {
		start(new Story());
		this.pack = carried("xb01");
		this.ring = carried("xr01");
		heard();
	}

	private CAbilityInventory inventory() {
		return this.hero.getInventoryData();
	}

	/** Agility one worn or carried ring gives. */
	private int worth() {
		return agility() - this.hero.getHeroData().getAgility().getBase();
	}

	@Test
	void thePlacesOpenAtTheHerosLevel() {
		final CAbilityEquipment equipment = CAbilityEquipment.of(this.hero);
		assertEquals(9, equipment.getPlaces());
		assertEquals(3, equipment.getLockedUntilLevel(this.hero));
		itemOrder(OrderIds.equipItem(RING), this.ring);
		assertEquals(1, inventory().getSlot(this.ring));
		level(3);
		assertEquals(0, equipment.getLockedUntilLevel(this.hero));
		itemOrder(OrderIds.equipItem(HEAD), this.ring);
		assertEquals(1, inventory().getSlot(this.ring));
		final int worth = worth();
		itemOrder(OrderIds.equipItem(RING + 1), this.ring);
		assertEquals(RING + 1, inventory().getLoadoutSlot(this.ring));
		assertEquals(worth, worth());
		assertNull(inventory().getItemInSlot(1));
		assertEquals("EQUIP_ITEM 0", heard(this.ring));
		both(played -> played.call("SetUnitAbilityLevel", played.unit(HERO, 0, 0), War3ID.fromString("AEqu").getValue(), 2));
		assertEquals(5, equipment.getLockedUntilLevel(this.hero));
	}

	@Test
	void withoutTheBackpackNoOrderWears() {
		level(3);
		both(played -> played.call("UnitRemoveItem", played.unit(HERO, 0, 0), played.game.getWidget(this.pack.getHandleId())));
		itemOrder(OrderIds.equipItem(RING), this.ring);
		assertEquals(1, inventory().getSlot(this.ring));
	}

	@Test
	void anItemTakenOffChangesPlacesWithOneThatFits() {
		level(3);
		final CItem second = carried("xr01");
		final CItem helmet = carried("xh01");
		itemOrder(OrderIds.equipItem(RING), this.ring);
		heard();
		itemOrder(OrderIds.equipItem(RING), second);
		assertEquals(RING, inventory().getLoadoutSlot(second));
		assertEquals(2, inventory().getSlot(this.ring));
		assertEquals("UNEQUIP_ITEM 0, EQUIP_ITEM 1", heard(this.ring, second));
		itemOrder(OrderIds.itemDragFirst(false) + 3, second);
		assertEquals(3, inventory().getSlot(helmet));
		assertEquals(RING, inventory().getLoadoutSlot(second));
		itemOrder(OrderIds.itemDragFirst(false) + 5, second);
		assertEquals(5, inventory().getSlot(second));
		assertEquals("UNEQUIP_ITEM 0", heard(second));
	}

	@Test
	void aWornItemIsDroppedByOrder() {
		level(3);
		itemOrder(OrderIds.equipItem(RING), this.ring);
		heard();
		command(player -> player.issueDropItemAtPointOrder(this.hero.getHandleId(), inventory().getHandleId(),
				OrderIds.dropitem, this.ring.getHandleId(), X + 50, Y, false));
		steps(20);
		assertFalse(inventory().isHeld(this.ring));
		assertFalse(this.ring.isHidden());
		assertEquals("UNEQUIP_ITEM 0, DROP_ITEM 0", heard(this.ring));
	}

	@Test
	void whatIsWornGoesWithTheBackpack() {
		level(3);
		final int bare = worth();
		itemOrder(OrderIds.equipItem(RING), this.ring);
		both(played -> played.call("UnitRemoveItem", played.unit(HERO, 0, 0), played.game.getWidget(this.pack.getHandleId())));
		steps(1);
		assertFalse(inventory().isHeld(this.ring));
		assertFalse(this.ring.isHidden());
		assertTrue(worth() < bare);
	}

	@Test
	void aRemovedHeroTakesAllWithIt() {
		level(3);
		itemOrder(OrderIds.equipItem(RING), this.ring);
		both(played -> played.call("RemoveUnit", played.unit(HERO, 0, 0)));
		steps(2);
		assertTrue(this.ring.isRemoved());
		assertTrue(this.pack.isRemoved());
	}

	@Test
	void aSavedGameHasThem() throws IOException {
		level(3);
		itemOrder(OrderIds.equipItem(RING), this.ring);
		final int worth = worth();
		saveAndLoad();
		final CItem worn = inventory().getItemInLoadoutSlot(RING);
		assertEquals(this.ring.getHandleId(), worn.getHandleId());
		assertEquals(worth, worth());
		itemOrder(OrderIds.itemDragFirst(false) + 1, worn);
		assertSame(worn, inventory().getItemInSlot(1));
	}

	@Test
	void theyGoWithTheHeroIntoTheNextMap() throws Exception {
		level(3);
		itemOrder(OrderIds.equipItem(RING + 1), this.ring);
		final CUnit next = nextMap();
		assertEquals(War3ID.fromString("xr01"), next.getInventoryData().getItemInLoadoutSlot(RING + 1).getTypeId());
		assertTrue(CAbilityEquipment.of(next).isOpen(next, RING));
	}
}
