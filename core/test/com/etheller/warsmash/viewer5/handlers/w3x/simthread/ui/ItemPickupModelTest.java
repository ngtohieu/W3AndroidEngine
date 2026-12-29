package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** Which items on the ground, and which units near them, the frame names for the pick-up buttons. */
class ItemPickupModelTest {
	private static final War3ID INVENTORY = War3ID.fromString("AInv");
	private static final int CELLS = 256;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final UiFrameWriter writer = TestObjects.allocate(UiFrameWriter.class);
	private final List<CItem> items = new ArrayList<>();
	private final List<CUnit> units = new ArrayList<>();
	private int nextHandle = 1;

	@BeforeEach
	void makeGame() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1),
				new CPlayerFogOfWar(grid));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "items", this.items);
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		Arrays.fill((byte[]) TestObjects.call(player.getFogOfWar(), "cells", new Class<?>[0]),
				CFogState.VISIBLE.getMask());
		TestObjects.set(this.writer, "itemPickupFound", new ItemPickupModel());
		TestObjects.set(this.writer, "itemTakers", new ArrayList<>());
		this.writer.setItemPickup(true);
	}

	private CItem item(final float x, final float y) {
		final CItem item = new CItem(this.nextHandle++, x, y, 10f, War3ID.fromString("rag1"),
				TestObjects.allocate(CItemType.class));
		this.items.add(item);
		return item;
	}

	private CUnit unit(final int player, final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		final CUnit unit = new CUnit(this.nextHandle++, player, x, y, 100f, War3ID.fromString("Hpal"), 0f, 0f, 100, 0f,
				0, 190, 522, 0, type);
		this.units.add(unit);
		return unit;
	}

	private CAbilityInventory taker(final int slots) {
		final CUnit unit = unit(0, 100, 100);
		final CAbilityInventory inventory = new CAbilityInventory(this.nextHandle++, INVENTORY, INVENTORY, true, true,
				true, true, slots, new ArrayList<>());
		TestObjects.set(unit, "abilities", new ArrayList<CAbility>(List.of(inventory)));
		return inventory;
	}

	/** What the render thread gets from the next frame. */
	private ItemPickupModel frame() {
		final UiFrameState ui = new UiFrameState();
		TestObjects.call(this.writer, "writeItemPickup",
				new Class<?>[] { CSimulation.class, UiFrameState.class, int.class }, this.game, ui, 0);
		final UiFrameState read = new UiFrameState();
		read.copyFrom(ui);
		return read.itemPickup;
	}

	private static List<Integer> handles(final ItemPickupModel model) {
		final List<Integer> handles = new ArrayList<>();
		for (int i = 0; i < model.itemCount; i++) {
			handles.add(model.itemHandle[i]);
		}
		return handles;
	}

	@Test
	void itemsOnTheGroundThatAUnitCanTakeAreNamedInTheGamesOrder() {
		taker(6);
		final CItem first = item(1000, 1000);
		first.setNameOverride("Named by a script");
		TestObjects.set(item(1000, 1000), "hidden", true);
		TestObjects.set(item(1000, 1000), "life", 0f);
		TestObjects.set(item(1000, 1000), "removed", true);
		TestObjects.set(item(1000, 1000), "containedUnit", this.units.get(0));
		for (int i = 0; i < 40; i++) {
			item(2000 + i, 3000);
		}
		final ItemPickupModel model = frame();
		assertEquals(41, model.itemCount);
		assertEquals(first.getHandleId(), model.itemHandle[0]);
		assertEquals(first.getCreationSerial(), model.itemSerial[0]);
		assertEquals("Named by a script", model.itemName[0]);
		assertEquals(null, model.itemName[40]);
		assertEquals(2039, model.itemPlace[40 * 3]);
		assertEquals(3000, model.itemPlace[(40 * 3) + 1]);
	}

	@Test
	void nothingIsNamedInTheFogOrWithoutRoom() {
		final CAbilityInventory inventory = taker(1);
		item(1000, 1000);
		assertEquals(1, frame().itemCount);
		((CItem[]) TestObjects.get(inventory, "itemsHeld"))[0] = new CItem(this.nextHandle++, 0, 0, 10f,
				War3ID.fromString("rag1"), TestObjects.allocate(CItemType.class));
		lookAgain();
		assertEquals(0, frame().itemCount);
		((CItem[]) TestObjects.get(inventory, "itemsHeld"))[0] = null;
		final CPlayerFogOfWar fog = this.game.getPlayer(0).getFogOfWar();
		final byte[] cells = (byte[]) TestObjects.call(fog, "cells", new Class<?>[0]);
		Arrays.fill(cells, CFogState.MASKED.getMask());
		lookAgain();
		assertEquals(0, frame().itemCount);
	}

	private void lookAgain() {
		TestObjects.set(this.writer, "itemPickupAge", 0);
	}

	@Test
	void livingUnitsNearAnItemAreNamed() {
		taker(6);
		item(1000, 1000);
		unit(1, 1499, 1000);
		unit(1, 1500, 1000);
		TestObjects.set(unit(1, 1000, 1001), "life", 0f);
		final ItemPickupModel model = frame();
		assertEquals(1, model.unitCount);
		assertEquals(1499, model.unitPlace[0]);
	}

	@Test
	void unitsNearAreTheSameAsMeasuredOneByOne() {
		taker(6);
		final Random random = new Random(7);
		for (int i = 0; i < 25; i++) {
			item(random.nextInt(30000) - 15000, random.nextInt(30000) - 15000);
		}
		final List<Float> expected = new ArrayList<>();
		for (int i = 0; i < 2000; i++) {
			final CUnit unit = unit(1, random.nextInt(30000) - 15000, random.nextInt(30000) - 15000);
			for (final CItem item : this.items) {
				if (Math.hypot(unit.getX() - item.getX(), unit.getY() - item.getY()) < ItemPickupModel.UNIT_NEAR) {
					expected.add(unit.getX());
					break;
				}
			}
		}
		final ItemPickupModel model = frame();
		final List<Float> named = new ArrayList<>();
		for (int i = 0; i < model.unitCount; i++) {
			named.add(model.unitPlace[i * 3]);
		}
		assertEquals(expected, named);
	}

	@Test
	void theFramesBetweenTwoLooksCarryTheLastOne() {
		taker(6);
		final CItem first = item(1000, 1000);
		final int version = frame().version;
		final CItem second = item(1100, 1000);
		for (int i = 0; i < 2; i++) {
			final ItemPickupModel between = frame();
			assertEquals(version, between.version);
			assertEquals(List.of(first.getHandleId()), handles(between));
		}
		final ItemPickupModel next = frame();
		assertNotEquals(version, next.version);
		assertEquals(List.of(first.getHandleId(), second.getHandleId()), handles(next));
		this.writer.setItemPickup(false);
		assertEquals(0, frame().itemCount);
	}
}
