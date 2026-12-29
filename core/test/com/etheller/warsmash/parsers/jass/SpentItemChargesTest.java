package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.item.ABActionChargeItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABCallbackRawBoolean;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.item.ABItemCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** An item a script leaves without charges is gone after its next use, unless the script gives it charges again. */
class SpentItemChargesTest {
	private static final War3ID ID = War3ID.fromString("AInv");

	private static final class Holder extends CUnit {
		private CAbilityInventory inventory;
		private Runnable onUse = () -> {
		};

		Holder(final CUnitType type) {
			super(1, 0, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public CAbilityInventory getInventoryData() {
			return this.inventory;
		}

		@Override
		public void fireUseItemEvents(final CSimulation game, final CItem item) {
			this.onUse.run();
		}

		@Override
		public void fireDropItemEvents(final CSimulation game, final CItem item) {
		}

		@Override
		public void onDropItem(final CSimulation game, final CItem item, final boolean playUserUISounds) {
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final JassProgram program = new JassProgram();
	private final Holder holder;
	private final CItem item;
	private final CAbilityInventory inventory = new CAbilityInventory(3, ID, ID, true, true, true, true, 6,
			Collections.emptyList());

	SpentItemChargesTest() throws Exception {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		this.holder = new Holder(type);
		this.holder.inventory = this.inventory;
		final CItemType itemType = TestObjects.allocate(CItemType.class);
		TestObjects.set(itemType, "numberOfCharges", 3);
		this.item = new CItem(2, 0, 0, 75, War3ID.fromString("test"), itemType) {
			@Override
			public void setPointAndCheckUnstuck(final float newX, final float newY, final CSimulation game) {
			}
		};
		((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[0] = this.item;

		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToItem", new HashMap<Integer, CItem>());
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(null));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 512, 512), 64f));
		registerItemNatives();
	}

	private void registerItemNatives() throws Exception {
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.game);
		final Constructor<ItemNatives> constructor = ItemNatives.class.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		final ItemNatives natives = constructor.newInstance(environment);
		for (int attempt = 0;; attempt++) {
			try {
				natives.register();
				return;
			}
			catch (final RuntimeException exc) {
				final String message = String.valueOf(exc.getMessage());
				if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
					throw exc;
				}
				this.program.getGlobalScope().loadTypeDefinition(message.substring("Unknown type: ".length()),
						"handle");
			}
		}
	}

	private void setCharges(final int charges) {
		final GlobalScope globals = this.program.getGlobalScope();
		this.program.getJassNativeManager().getUndeclaredNative("SetItemCharges").call(
				List.of(new HandleJassValue(globals.getHandleType("handle"), this.item), IntegerJassValue.of(charges)),
				globals, null);
	}

	private void use() {
		CAbilityInventory.spendItemCharge(this.game, this.holder, this.item);
	}

	@Test
	void anItemSetToNoChargesGoesWithItsNextUse() {
		for (final int charges : new int[] { 0, -5 }) {
			((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[0] = this.item;
			setCharges(3);
			setCharges(charges);
			assertEquals(0, this.item.getCharges());
			assertSame(this.item, this.inventory.getItemInSlot(0), "it stays until it is used");
			use();
			assertNull(this.inventory.getItemInSlot(0));
		}
	}

	/** The steps after the item was made: up to one it goes with its use, later it stays. */
	@Test
	void anItemThatIsNotNewStaysWithoutCharges() {
		this.item.setCreatedTick(10);
		for (final int steps : new int[] { 2, 100 }) {
			TestObjects.set(this.game, "gameTurnTick", 10 + steps);
			for (final int charges : new int[] { 0, -5 }) {
				setCharges(3);
				setCharges(charges);
				use();
				use();
				assertSame(this.item, this.inventory.getItemInSlot(0), "after " + steps);
				assertEquals(0, this.item.getCharges());
			}
		}
		TestObjects.set(this.game, "gameTurnTick", 10);
		use();
		assertNull(this.inventory.getItemInSlot(0));
	}

	@Test
	void anItemThatHadNoChargesStays() {
		this.item.setCharges(0);
		for (final int charges : new int[] { 0, -5 }) {
			setCharges(charges);
			assertEquals(0, this.item.getCharges());
			use();
			assertSame(this.item, this.inventory.getItemInSlot(0));
		}
	}

	@Test
	void aPermanentItemThatIsUsedKeepsItsUses() {
		TestObjects.set(this.item.getItemType(), "numberOfCharges", 0);
		TestObjects.set(this.item.getItemType(), "activelyUsed", true);
		final CItem permanent = new CItem(5, 0, 0, 75, War3ID.fromString("test"), this.item.getItemType());
		((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[0] = permanent;
		permanent.setChargesByScript(0);
		assertFalse(permanent.isSpent());
		for (int i = 0; i < 3; i++) {
			CAbilityInventory.spendItemCharge(this.game, this.holder, permanent);
			assertSame(permanent, this.inventory.getItemInSlot(0));
		}
	}

	@Test
	void theUseOfAnAbilityTakesTheItemAsWell() {
		for (final boolean checksForPerish : new boolean[] { true, false }) {
			((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[0] = this.item;
			this.item.setContainedInventory(this.inventory, this.holder);
			setCharges(3);
			setCharges(0);
			final ABActionChargeItem use = new ABActionChargeItem();
			TestObjects.set(use, "item", new ABItemCallback() {
				@Override
				public CItem callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					return SpentItemChargesTest.this.item;
				}

				@Override
				public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
					return null;
				}
			});
			final ABCallbackRawBoolean perish = new ABCallbackRawBoolean();
			TestObjects.set(perish, "value", checksForPerish);
			TestObjects.set(use, "checkForPerish", perish);
			use.runAction(this.game, this.holder, new HashMap<>(), 0);
			assertSame(checksForPerish ? null : this.item, this.inventory.getItemInSlot(0));
		}
	}

	@Test
	void anItemOfAnotherTypeIsNotSpent() {
		setCharges(0);
		final CItemData types = TestObjects.allocate(CItemData.class);
		TestObjects.set(types, "availableItemTypes", new HashMap<>(Map.of(ID, this.item.getItemType())));
		TestObjects.set(this.game, "itemData", types);
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(null) {
			@Override
			public void updateItemModel(final CItem changed) {
			}
		});
		this.item.setTypeId(this.game, ID);
		assertEquals(3, this.item.getCharges());
		assertFalse(this.item.isSpent());
	}

	@Test
	void settingNoChargesTwiceIsAsOnce() {
		setCharges(0);
		setCharges(0);
		use();
		assertNull(this.inventory.getItemInSlot(0));
	}

	@Test
	void chargesGivenAgainKeepTheItem() {
		setCharges(0);
		setCharges(2);
		use();
		use();
		assertEquals(0, this.item.getCharges());
		use();
		assertSame(this.item, this.inventory.getItemInSlot(0), "an item that is no perishable one stays at 0");
	}

	@Test
	void theUseEventComesBeforeTheItemGoes() {
		setCharges(0);
		this.holder.onUse = () -> setCharges(2);
		use();
		assertSame(this.item, this.inventory.getItemInSlot(0), "refilled in its use event");
		this.holder.onUse = () -> setCharges(0);
		use();
		assertSame(this.item, this.inventory.getItemInSlot(0), "emptied in its use event, it has its next use left");
		use();
		assertNull(this.inventory.getItemInSlot(0));
	}

	@Test
	void theGameTellsAnItemWhenItWasMade() throws Exception {
		final CSimulation played = new NativeTestWorld().game;
		for (int i = 0; i < 5; i++) {
			played.update();
		}
		final CItem made = played.createItem(War3ID.fromString("xi02"), 600, 600);
		made.setChargesByScript(3);
		made.setChargesByScript(0);
		assertTrue(made.goesWithItsUse(played));
		played.update();
		played.update();
		assertFalse(made.goesWithItsUse(played));
	}
}
