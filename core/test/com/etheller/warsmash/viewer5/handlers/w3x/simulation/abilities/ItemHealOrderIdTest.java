package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaRegain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** The item abilities that restore life or mana answer to the item orders, not to those of Heal and Replenish Mana. */
class ItemHealOrderIdTest {
	private static final int HEAL = 852063;
	private static final int REPLENISH_MANA = 852548;
	private static final int ITEM_HEAL = 852272;
	private static final int ITEM_MANA_RESTORE = 852276;

	private static boolean accepts(final AbstractGenericSingleIconActiveAbility ability, final int orderId) {
		final BooleanAbilityTargetCheckReceiver<Void> receiver = new BooleanAbilityTargetCheckReceiver<>();
		ability.checkCanTargetNoTarget(null, null, 0, orderId, false, receiver);
		return receiver.isTargetable();
	}

	private static AbstractGenericSingleIconActiveAbility heal() {
		return new CAbilityItemHeal(1, CAbilityItemHeal.CODE, War3ID.fromString("AIh1"), 100, 10f, 0);
	}

	private static AbstractGenericSingleIconActiveAbility manaRegain() {
		return new CAbilityItemManaRegain(1, CAbilityItemManaRegain.CODE, War3ID.fromString("AIm1"), 100, 10f, 0);
	}

	@Test
	void theItemOrdersHaveTheirIds() {
		assertEquals(ITEM_HEAL, OrderIds.itemheal);
		assertEquals(ITEM_MANA_RESTORE, OrderIds.itemmanarestore);
	}

	@Test
	void restoringLifeAnswersToItemHeal() {
		assertEquals(ITEM_HEAL, heal().getBaseOrderId());
		assertTrue(accepts(heal(), ITEM_HEAL));
	}

	@Test
	void restoringLifeRefusesHeal() {
		assertFalse(accepts(heal(), HEAL));
	}

	@Test
	void restoringManaAnswersToItemManaRestore() {
		assertEquals(ITEM_MANA_RESTORE, manaRegain().getBaseOrderId());
		assertTrue(accepts(manaRegain(), ITEM_MANA_RESTORE));
	}

	@Test
	void restoringManaRefusesReplenishMana() {
		assertFalse(accepts(manaRegain(), REPLENISH_MANA));
	}
}
