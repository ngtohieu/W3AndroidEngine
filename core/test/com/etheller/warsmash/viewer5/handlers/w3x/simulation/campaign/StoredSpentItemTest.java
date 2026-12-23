package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** A unit stored in a game cache comes back with items whose last charge a script took as such. */
class StoredSpentItemTest {
	private static final War3ID ID = War3ID.fromString("AInv");
	private static final int[] CHARGES = { 0, 0, 2 };
	private static final boolean[] SPENT = { true, false, false };

	private static final class Game extends CSimulation {
		private CUnit made;

		Game() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			this.made = unit();
			return this.made;
		}

		@Override
		public CItem createItem(final War3ID alias, final float unitX, final float unitY) {
			return item();
		}
	}

	private static CItem item() {
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "abilityList", Collections.emptyList());
		return new CItem(2, 0, 0, 75, ID, type);
	}

	private static CUnit unit() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		final CUnit unit = new CUnit(1, 0, 0f, 0f, 100f, ID, 0f, 0f, 100, 0f, 0, 270, 522, 0, type) {
			@Override
			public void onPickUpItem(final CSimulation game, final CItem item, final boolean playUserUISounds) {
			}
		};
		unit.getAbilities().add((CAbility) new CAbilityInventory(3, ID, ID, true, true, true, true, 6,
				Collections.emptyList()));
		return unit;
	}

	@Test
	void theLastUseIsStoredWithTheItem() throws IOException {
		final CUnit unit = unit();
		final CItem[] held = (CItem[]) TestObjects.get(unit.getInventoryData(), "itemsHeld");
		for (int i = 0; i < CHARGES.length; i++) {
			held[i] = item();
			held[i].setCharges(CHARGES[i]);
			if (SPENT[i]) {
				held[i].setCharges(1);
				held[i].setChargesByScript(0);
			}
		}
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		new CStoredUnit(unit).write(new DataOutputStream(bytes));
		final Game game = TestObjects.allocate(Game.class);
		TestObjects.set(game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		CStoredUnit.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))).restore(game, 0, 0, 0, 0);
		for (int i = 0; i < CHARGES.length; i++) {
			final CItem item = game.made.getInventoryData().getItemInSlot(i);
			assertEquals(CHARGES[i], item.getCharges());
			assertEquals(SPENT[i], item.isSpent());
		}
	}
}
