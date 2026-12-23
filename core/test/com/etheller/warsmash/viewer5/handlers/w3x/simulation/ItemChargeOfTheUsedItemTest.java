package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.AbstractCAbilityItemInstantUse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** A use costs a charge of the item that was used, wherever the scripts it runs have put it meanwhile. */
class ItemChargeOfTheUsedItemTest {
	private static final War3ID ID = War3ID.fromString("AItt");

	private final AutocastRig rig = new AutocastRig();
	private final CAbilityInventory inventory = new CAbilityInventory(900, ID, ID, true, true, true, true, 6,
			Collections.emptyList());
	private Runnable onUse = () -> {
	};
	private Runnable onEffect = () -> {
	};
	private final CUnit unit = new CUnit(1, 0, 0, 0, 100, War3ID.fromString("Hpal"), 0, 100, 100, 0, 0, 270, 522, 0,
			AutocastRig.type(600, 0, 0)) {
		@Override
		public void fireUseItemEvents(final CSimulation game, final CItem item) {
			ItemChargeOfTheUsedItemTest.this.onUse.run();
		}
	};
	private final CItem used = item(10, 2);
	private final CItem other = item(11, 5);

	ItemChargeOfTheUsedItemTest() {
		TestObjects.set(this.rig.game, "simulationRenderController", new NoRenderController(null));
		TestObjects.set(this.rig.game, "handleIdToItem", new java.util.HashMap<Integer, CItem>());
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.unit.getAbilities().add(this.inventory);
		hold(0, this.used);
	}

	private static CItem item(final int handleId, final int charges) {
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "numberOfCharges", charges);
		TestObjects.set(type, "perishable", true);
		TestObjects.set(type, "activelyUsed", true);
		return new CItem(handleId, 0, 0, 75, War3ID.fromString("test"), type) {
			@Override
			public void setPointAndCheckUnstuck(final float newX, final float newY, final CSimulation game) {
			}
		};
	}

	@SuppressWarnings("unchecked")
	private void hold(final int slot, final CItem item) {
		((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[slot] = item;
		final AbstractCAbilityItemInstantUse ability = new AbstractCAbilityItemInstantUse(100 + slot, ID) {
			@Override
			public void populateData(final GameObject worldEditorAbility, final int level) {
			}

			@Override
			public int getBaseOrderId() {
				return OrderIds.itemheal;
			}

			@Override
			public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
					final int orderId, final boolean autoOrder, final AbilityTarget target) {
				useNow(game, caster, ItemChargeOfTheUsedItemTest.this.onEffect);
				return false;
			}
		};
		TestObjects.set(ability, "targetsAllowed", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(ability, "requirements", Collections.emptyList());
		ability.setItemAbility(item, slot);
		((List<CAbility>[]) TestObjects.get(this.inventory, "itemsHeldAbilities"))[slot].add(ability);
	}

	private void use() {
		this.inventory.checkBeforeQueue(this.rig.game, this.unit, 0, OrderIds.itemUseFirst(false), false, null);
	}

	@Test
	void anItemMovedByTheEffectPaysItself() {
		hold(1, this.other);
		this.onEffect = () -> this.inventory.moveItemToSlot(this.used, 1);
		use();
		assertSame(this.other, this.inventory.getItemInSlot(0));
		assertEquals(5, this.other.getCharges());
		assertEquals(1, this.used.getCharges());
	}

	@Test
	void anItemMovedInItsUseEventStillGoesWithItsLastCharge() {
		this.used.setCharges(1);
		this.onUse = () -> this.inventory.moveItemToSlot(this.used, 3);
		use();
		assertNull(this.inventory.getItemInSlot(0));
		assertNull(this.inventory.getItemInSlot(3));
	}

	@Test
	void anItemLeftWhereItIsPaysAsBefore() {
		use();
		assertEquals(1, this.used.getCharges());
		use();
		assertNull(this.inventory.getItemInSlot(0));
	}
}
