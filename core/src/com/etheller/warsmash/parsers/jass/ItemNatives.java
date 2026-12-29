package com.etheller.warsmash.parsers.jass;

import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.CodeJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.CItemPool;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityBackpack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CEquipmentType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CItemTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CItemTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Item natives: items, inventories, shop stock and random item and creep choices.
 */
final class ItemNatives extends CommonNatives {
	private static final War3ID SELL_ITEMS_ABILITY_ID = War3ID.fromString("Asid");
	private static final War3ID SELL_UNITS_ABILITY_ID = War3ID.fromString("Asud");

	ItemNatives(final CommonEnvironment environment) {
		super(environment);
	}

	@Override
	void register() {
		registerItems();
		registerInventory();
		registerEquipment();
		registerStock();
		registerItemColor();
	}

	/**
	 * The loadout natives of the Reforged 3.0 item model. An item has an equipment type and a tag from its data; a
	 * unit with an inventory has nine loadout slots (head, chest, gloves, boots, two rings, primary, offhand,
	 * trinket) apart from its carried slots, and an item is worn in the first free slot of its type. The "bag" is the
	 * numbered carried slots and after them the places of a backpack, which the other inventory natives leave out.
	 */
	private void registerEquipment() {
		final HandleJassType itemType = type("item");
		final JassNativeManager nm = jassProgramVisitor.getJassNativeManager();
		for (final String prefix : new String[] { "", "Blz" }) {
			nm.createNative(prefix + "GetEquippedItem", (arguments, globalScope, triggerScope) -> {
				return new HandleJassValue(itemType, CommonTriggerExecutionScope.of(triggerScope).getManipulatedItem());
			});
			nm.createNative(prefix + "GetUnequippedItem", (arguments, globalScope, triggerScope) -> {
				return new HandleJassValue(itemType, CommonTriggerExecutionScope.of(triggerScope).getManipulatedItem());
			});
			nm.createNative(prefix + "IsItemEquipped", (arguments, globalScope, triggerScope) -> {
				final CItem item = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				final CAbilityInventory inventory = (item == null) ? null : item.getContainedInventory();
				return BooleanJassValue.of((inventory != null) && (inventory.getLoadoutSlot(item) >= 0));
			});
			nm.createNative(prefix + "IsItemInBag", (arguments, globalScope, triggerScope) -> {
				final CItem item = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				final CAbilityInventory inventory = (item == null) ? null : item.getContainedInventory();
				return BooleanJassValue.of(isBagged(inventory, item));
			});
			nm.createNative(prefix + "GetItemEquipmentType", (arguments, globalScope, triggerScope) -> {
				final CItem item = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				return nm.convertedConstant(
						globalScope.getHandleType(declaredName(globalScope, "equipmenttype", "equipmentType")),
						(item == null) ? 0 : item.getEquipmentType().ordinal());
			});
			nm.createNative(prefix + "GetItemTag", (arguments, globalScope, triggerScope) -> {
				final CItem item = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				return nm.convertedConstant(
						globalScope.getHandleType(declaredName(globalScope, "itemtag", "itemTag")),
						(item == null) ? 0 : item.getItemTag().ordinal());
			});
			nm.createNative(prefix + "UnitEquipItem", (arguments, globalScope, triggerScope) -> {
				final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				final CItem item = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
				final CAbilityInventory inventory = usableInventory(unit);
				return BooleanJassValue
						.of(!isGone(unit) && (inventory != null) && inventory.equipItem(this.simulation, unit, item));
			});
			nm.createNative(prefix + "UnitUnequipItem", (arguments, globalScope, triggerScope) -> {
				final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				final CItem item = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
				final CAbilityInventory inventory = usableInventory(unit);
				if (inventory != null) {
					final int slot = inventory.getLoadoutSlot(item);
					if (slot >= 0) {
						inventory.unequipSlot(this.simulation, unit, slot);
					}
				}
				return null;
			});
			nm.createNative(prefix + "UnitUnequipItemFromSlot", (arguments, globalScope, triggerScope) -> {
				final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				final CAbilityInventory inventory = usableInventory(unit);
				return new HandleJassValue(itemType, (inventory == null) ? null
						: inventory.unequipSlot(this.simulation, unit, constantValue(arguments, 1)));
			});
			nm.createNative(prefix + "UnitHasItemBagged", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				final CItem item = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
				return BooleanJassValue.of(isBagged(inventory, item));
			});
			nm.createNative(prefix + "UnitHasItemEquipped", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				final CItem item = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
				return BooleanJassValue.of((inventory != null) && (inventory.getLoadoutSlot(item) >= 0));
			});
			nm.createNative(prefix + (prefix.isEmpty() ? "UnitHasAnyItemEquiped" : "UnitHasAnyItemEquipped"), (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				return BooleanJassValue.of((inventory != null) && inventory.hasEquipment());
			});
			nm.createNative(prefix + "UnitHasItemEquipmentOfType", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				return BooleanJassValue.of((inventory != null)
						&& inventory.hasEquipmentOfType(CEquipmentType.fromId(constantValue(arguments, 1))));
			});
			nm.createNative(prefix + "UnitCanEquipItemOfEquipmentType", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				final CEquipmentType type = CEquipmentType.fromId(constantValue(arguments, 1));
				return BooleanJassValue.of((inventory != null) && inventory.isCanGetItems()
						&& (type.isWearable() || (type == CEquipmentType.ANY)));
			});
			nm.createNative(prefix + "UnitHasLoadoutSlotEmpty", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				final int slot = constantValue(arguments, 1);
				return BooleanJassValue.of((slot >= 0) && (slot < CEquipmentType.LOADOUT_SLOTS)
						&& ((inventory == null) || (inventory.getItemInLoadoutSlot(slot) == null)));
			});
			nm.createNative(prefix + "UnitItemInEquipmentSlot", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				return new HandleJassValue(itemType,
						(inventory == null) ? null : inventory.getItemInLoadoutSlot(constantValue(arguments, 1)));
			});
			nm.createNative(prefix + "UnitItemInBagSlot", (arguments, globalScope, triggerScope) -> {
				final CAbilityInventory inventory = usableInventory(nullable(arguments, 0,
						ObjectJassValueVisitor.<CUnit>getInstance()));
				return new HandleJassValue(itemType,
						(inventory == null) ? null : itemInBag(inventory, intArg(arguments, 1)));
			});
			nm.createNative(prefix + "UnitExtendedInventorySize", (arguments, globalScope, triggerScope) -> {
				final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
				final CAbilityInventory inventory = usableInventory(unit);
				return IntegerJassValue.of((inventory == null) ? 0
						: inventory.getItemCapacity() + CAbilityBackpack.placesOf(unit));
			});
		}
		for (final String name : new String[] { "ChooseRandomItemExWithFilter",
				"ChooseRandomItemExWithFilterAndIncludes" }) {
			final boolean includes = name.endsWith("AndIncludes");
			jassProgramVisitor.getJassNativeManager().createNative(name, (arguments, globalScope, triggerScope) -> {
				final CItemTypeJass whichType = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
				final int level = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
				final War3ID randomItemId = this.simulation.getItemData().chooseRandomItem(whichType, level,
						CEquipmentType.fromId(constantValue(arguments, 2)), CItemTag.fromId(constantValue(arguments, 3)),
						!includes || arguments.get(4).visit(BooleanJassValueVisitor.getInstance()),
						includes && arguments.get(5).visit(BooleanJassValueVisitor.getInstance()),
						this.simulation.getSeededRandom());
				return IntegerJassValue.of(randomItemId == null ? 0 : randomItemId.getValue());
			});
		}
	}

	private static boolean isBagged(final CAbilityInventory inventory, final CItem item) {
		return (inventory != null) && (item != null)
				&& ((inventory.getSlot(item) >= 0) || (inventory.getBackpackPlace(item) >= 0));
	}

	private static CItem itemInBag(final CAbilityInventory inventory, final int index) {
		return index < inventory.getItemCapacity() ? inventory.getItemInSlot(index)
				: inventory.getItemInBackpack(index - inventory.getItemCapacity());
	}

	/** The number a converted constant argument (an equipment type or a loadout slot) stands for. */
	private static int constantValue(final List<JassValue> arguments, final int index) {
		final Object value = arguments.get(index) == null ? null
				: arguments.get(index).visit(ObjectJassValueVisitor.getInstance());
		return (value instanceof ConvertedConstant) ? ((ConvertedConstant) value).getValue() : -1;
	}

	/** Which spelling of a type name common.j declared: the name is lower case in some versions of the file. */
	private static String declaredName(final com.etheller.interpreter.ast.scope.GlobalScope globalScope,
			final String lowerCase, final String camelCase) {
		try {
			globalScope.parseType(lowerCase);
			return lowerCase;
		}
		catch (final RuntimeException e) {
			return camelCase;
		}
	}

	private void registerItems() {
		final HandleJassType playerType = type("player");
		final HandleJassType itemType = type("item");
		final HandleJassType itemtypeType = type("itemtype");

		jassProgramVisitor.getJassNativeManager().createNative("CreateItem",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final double x = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					return new HandleJassValue(itemType, this.simulation
							.createItem(new War3ID(rawcode), (float) x, (float) y));
				});
		jassProgramVisitor.getJassNativeManager().createNative("PlaceRandomItem",
				(arguments, globalScope, triggerScope) -> {
					final CItemPool pool = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (pool == null) {
						return itemType.getNullValue();
					}
					final War3ID picked = pool.pick(this.simulation.getSeededRandom());
					if (picked == null) {
						return itemType.getNullValue();
					}
					return new HandleJassValue(itemType,
							this.simulation.createItem(picked, realArg(arguments, 1), realArg(arguments, 2)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzCreateItemWithSkin",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final double x = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final int skinId = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
					final CItem item = this.simulation.createItem(new War3ID(rawcode), (float) x, (float) y);
					if ((item != null) && (skinId != rawcode)) {
						setSkin(this.simulation, war3MapViewer, item, new War3ID(skinId));
					}
					return new HandleJassValue(itemType, item);
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveItem",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					if (whichItem != null) {
						this.simulation.removeItem(whichItem);
						RenderSide.of(war3MapViewer).post(RenderSide.WORLD, () -> meleeUI.removedItem(whichItem));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemPlayer",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return new HandleJassValue(playerType, null);
					}
					// Only SetItemPlayer gives an item an owner; carrying, giving, dropping and buying do not.
					final int itemPlayerIndex = whichItem.getPlayerIndex();
					return new HandleJassValue(playerType, this.simulation.getPlayer(
							itemPlayerIndex < 0 ? this.simulation.getGameData().getMaxPlayers() - 1 : itemPlayerIndex));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemTypeId",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if ((whichItem == null) || (whichItem.isDead() && whichItem.isHidden())) {
						return IntegerJassValue.of(0);
					}
					return IntegerJassValue.of(whichItem.getTypeId().getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemX",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					return RealJassValue.of(((whichWidget == null) || whichWidget.isRemoved()) ? 0 : whichWidget.getX());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemY",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					return RealJassValue.of(((whichWidget == null) || whichWidget.isRemoved()) ? 0 : whichWidget.getY());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemPosition",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichWidget != null) {
						whichWidget.forceDropIfHeld(this.simulation);
						whichWidget.setPointAndCheckUnstuck(x, y, this.simulation);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemDropOnDeath",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichWidget != null) {
						whichWidget.setDropOnDeath(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemDroppable",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichWidget != null) {
						whichWidget.setDroppable(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemPawnable",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichWidget != null) {
						whichWidget.setPawnable(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemInvulnerable",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichWidget != null) {
						whichWidget.setInvulernable(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemInvulnerable",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(whichItem.isInvulnerable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemVisible",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					// Measured on 1.29: a held item stays in the inventory, out of sight.
					if ((whichWidget != null) && (whichWidget.getContainedInventory() == null)) {
						whichWidget.setHidden(!flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemVisible",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(!whichItem.isHidden());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemPowerup",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(whichItem.isUseAutomaticallyWhenAcquired());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemSellable",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(whichItem.getItemType().isSellable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemPawnable",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(whichItem.isPawnable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemIdPowerup",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CItemType itemClass = this.simulation.getItemData().getItemType(new War3ID(rawcode));
					if (itemClass == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(itemClass.isUseAutomaticallyWhenAcquired());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemIdSellable",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CItemType itemClass = this.simulation.getItemData().getItemType(new War3ID(rawcode));
					if (itemClass == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(itemClass.isSellable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemIdPawnable",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CItemType itemClass = this.simulation.getItemData().getItemType(new War3ID(rawcode));
					if (itemClass == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(itemClass.isPawnable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsItemIdPerishable",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CItemType itemClass = this.simulation.getItemData().getItemType(new War3ID(rawcode));
					if (itemClass == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(itemClass.isPerishable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("EnumItemsInRect",
				(arguments, globalScope, triggerScope) -> {
					final Rectangle rect = nullable(arguments, 0, ObjectJassValueVisitor.<Rectangle>getInstance());
					if (rect == null) {
						return null;
					}
					final TriggerBooleanExpression filter = nullable(arguments, 1,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					final CodeJassValue actionFunc = nullable(arguments, 2, CodeJassValueVisitor.getInstance());
					this.simulation.getWorldCollision().enumItemsByCells(rect, (unit) -> {
						if (rectCellsContain(rect, unit.getX(), unit.getY()) && ((filter == null)
								|| filter.evaluate(globalScope,
										CommonTriggerExecutionScope.filterScope(triggerScope, unit)))) {
							// Without an action only the filter runs, which is what many maps use the call for.
							if (actionFunc != null) {
								globalScope.runThreadUntilCompletion(globalScope.createThread(actionFunc,
										CommonTriggerExecutionScope.enumScope(triggerScope, unit)));
							}
						}
						return false;
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemLevel",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return IntegerJassValue.of(0);
					}
					return IntegerJassValue.of(whichItem.getItemType().getLevel());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemType",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichItem == null) {
						return itemtypeType.getNullValue();
					}
					// Measured: a removed item reads as the unknown type.
					return itemTypeConstant(itemtypeType, globalScope,
							whichItem.isRemoved() ? CItemTypeJass.UNKNOWN : whichItem.getItemType().getItemClass());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemDropID",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					final int unitId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichItem != null) {
						whichItem.setDropId(new War3ID(unitId));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemDropID",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if ((whichItem == null) || (whichItem.getDropId() == null)) {
						return IntegerJassValue.of(0);
					}
					return IntegerJassValue.of(whichItem.getDropId().getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemName",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return JassType.STRING.getNullValue();
					}
					if (whichItem.getNameOverride() != null) {
						return new StringJassValue(whichItem.getNameOverride());
					}
					final ItemUI itemUI = war3MapViewer.getAbilityDataUI().getItemUI(whichItem.getTypeId());
					return new StringJassValue(itemUI.getName());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemCharges",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return IntegerJassValue.of(0);
					}
					return IntegerJassValue.of(whichItem.getCharges());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemCharges",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					final int charges = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichItem != null) {
						whichItem.setChargesByScript(charges);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetItemUserData",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					if (whichItem == null) {
						return IntegerJassValue.of(0);
					}
					return IntegerJassValue.of(whichItem.getUserData());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemUserData",
				(arguments, globalScope, triggerScope) -> {
					final CItem whichItem = inGame(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()));
					final int value = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichItem != null) {
						whichItem.setUserData(value);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ChooseRandomCreep",
				(arguments, globalScope, triggerScope) -> {
					final int level = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final War3ID creepId = this.simulation.getUnitData().chooseRandomCreep(level,
							this.simulation.getSeededRandom());
					return IntegerJassValue.of(creepId == null ? 0 : creepId.getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("ChooseRandomNPBuilding",
				(arguments, globalScope, triggerScope) -> {
					final War3ID buildingId = this.simulation.getUnitData()
							.chooseRandomNPBuilding(this.simulation.getSeededRandom());
					return IntegerJassValue.of(buildingId == null ? 0 : buildingId.getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("ChooseRandomItem",
				(arguments, globalScope, triggerScope) -> {
					final int level = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final War3ID randomItemId = this.simulation.getItemData()
							.chooseRandomItem(level, this.simulation.getSeededRandom());
					return IntegerJassValue.of(randomItemId == null ? 0 : randomItemId.getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("ChooseRandomItemEx",
				(arguments, globalScope, triggerScope) -> {
					final CItemTypeJass whichType = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int level = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final War3ID randomItemId = this.simulation.getItemData().chooseRandomItem(
							itemClassOf(globalScope, whichType), level, this.simulation.getSeededRandom());
					return IntegerJassValue.of(randomItemId == null ? 0 : randomItemId.getValue());
				});
	}

	/** What the script's constant means by its name; see {@link #itemTypeConstant} for the slots that differ. */
	private static CItemTypeJass itemClassOf(final GlobalScope globalScope, final CItemTypeJass constant) {
		for (final CItemTypeJass itemClass : new CItemTypeJass[] { CItemTypeJass.UNKNOWN, CItemTypeJass.ANY }) {
			final String name = "ITEM_TYPE_" + itemClass.name();
			if ((constant != null) && (globalScope.getGlobalId(name) >= 0)) {
				final JassValue named = globalScope.getGlobal(name);
				if ((named instanceof HandleJassValue) && (((HandleJassValue) named).getJavaValue() == constant)) {
					return itemClass;
				}
			}
		}
		return constant;
	}

	/**
	 * The script's own ITEM_TYPE constant for an item class, so that comparing it with the constants of the data's
	 * common.j works whatever slots they use. Measured on 1.29: its constants have no slot for the 3.0 equipment type
	 * (unknown is 7, any 8), and a Miscellaneous item reads as unknown.
	 */
	private static HandleJassValue itemTypeConstant(final HandleJassType itemtypeType, final GlobalScope globalScope,
			final CItemTypeJass itemClass) {
		CItemTypeJass shown = itemClass;
		if (globalScope.getGlobalId("ITEM_TYPE_UNKNOWN") >= 0) {
			final JassValue unknown = globalScope.getGlobal("ITEM_TYPE_UNKNOWN");
			if ((unknown instanceof HandleJassValue)
					&& (((HandleJassValue) unknown).getJavaValue() == CItemTypeJass.EQUIPMENT)
					&& (shown == CItemTypeJass.MISCELLANEOUS)) {
				shown = CItemTypeJass.UNKNOWN;
			}
		}
		final String name = "ITEM_TYPE_" + shown.name();
		if (globalScope.getGlobalId(name) >= 0) {
			final JassValue constant = globalScope.getGlobal(name);
			if (constant instanceof HandleJassValue) {
				return (HandleJassValue) constant;
			}
		}
		return new HandleJassValue(itemtypeType, shown);
	}

	/** A unit that is removed takes no item any more, and none is made for it. */
	private static boolean isGone(final CUnit unit) {
		return (unit == null) || unit.isRemovalPending() || unit.isRemovedFromGame();
	}

	// A unit inventory gated by a research (the 2-slot unit one needs Backpack) is there but does not work until then.
	private CAbilityInventory usableInventory(final CUnit unit) {
		final CAbilityInventory inventory = (unit == null) ? null : unit.getInventoryData();
		if ((inventory != null) && !inventory.isRequirementsMet(this.simulation, unit)) {
			return null;
		}
		return inventory;
	}

	private void registerInventory() {
		final HandleJassType itemType = type("item");

		jassProgramVisitor.getJassNativeManager().createNative("UnitAddItemById",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (isGone(unit)) {
						return itemType.getNullValue();
					}
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());

					final CAbilityInventory inventoryData = usableInventory(unit);
					// Measured on 1.29: a unit that cannot pick items up (not a hero with a full inventory) gets no
					// item back, but the item is left on the ground where it stands.
					final CItem newItem = this.simulation.createItem(new War3ID(rawcode),
							unit.getX(), unit.getY());
					if ((inventoryData == null) && !unit.isHero()) {
						return new HandleJassValue(itemType, null);
					}
					if ((inventoryData != null) && (newItem != null)) {
						if ((inventoryData.giveItem(this.simulation, unit, newItem, false) < 0) && !unit.isHero()) {
							return new HandleJassValue(itemType, null);
						}
					}
					return new HandleJassValue(itemType, newItem);
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitAddItemToSlotById",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (isGone(unit)) {
						return BooleanJassValue.FALSE;
					}
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int slot = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());

					final CItem newItem = this.simulation.createItem(new War3ID(rawcode),
							unit.getX(), unit.getY());
					final CAbilityInventory inventoryData = usableInventory(unit);
					int givenSlot = -1;
					// Measured on 1.29: a slot that holds an item is not given another, the item stays where it was
					// made.
					if ((inventoryData != null) && (newItem != null) && (slot >= 0)
							&& (slot < inventoryData.getItemCapacity()) && (inventoryData.getItemInSlot(slot) == null)) {
						givenSlot = inventoryData.giveItem(this.simulation, unit, newItem, slot, false);
					}

					return BooleanJassValue.of(givenSlot >= 0);
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitDropItemSlot",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final CItem whichItem = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final int slot = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					if (whichUnit.isScriptPaused() || (inventoryData == null) || (whichItem == null) || (slot < 0)
							|| (slot >= inventoryData.getItemCapacity()) || (inventoryData.getSlot(whichItem) == -1)) {
						return BooleanJassValue.FALSE;
					}
					// Measured on 1.29: the move is an instant item-drag order to the target item, so the issued
					// order events fire with the drag order id of the slot.
					this.simulation.getDefaultPlayerUnitOrderExecutor(whichUnit.getPlayerIndex()).issueTargetOrder(
							whichUnit.getHandleId(), inventoryData.getHandleId(),
							OrderIds.itemDragFirst(this.simulation.getGameData().isUseNineItemInventory()) + slot,
							whichItem.getHandleId(), false);
					return BooleanJassValue.TRUE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitRemoveItemFromSlot",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return itemType.getNullValue();
					}
					final int slot = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					if ((inventoryData == null) || (slot < 0) || (slot >= inventoryData.getItemCapacity())
							|| (inventoryData.getItemInSlot(slot) == null)) {
						return new HandleJassValue(itemType, null);
					}
					final CItem item = inventoryData.getItemInSlot(slot);
					inventoryData.dropItem(this.simulation, whichUnit, slot, whichUnit.getX(), whichUnit.getY(),
							false);
					return new HandleJassValue(itemType, item);
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitInventorySize",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					return IntegerJassValue.of(inventoryData == null ? 0 : inventoryData.getItemCapacity());
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitAddItem",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final CItem whichItem = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					// Measured on 1.29: an item that was used up or removed cannot be given to a unit.
					if (isGone(whichUnit) || (inventoryData == null) || (whichItem == null) || whichItem.isRemoved()) {
						return BooleanJassValue.FALSE;
					}
					// Measured on 1.29: an item another unit holds moves over (campaigns park a hero's items on a
					// hidden helper this way), one the unit holds already stays where it is, and one a script hid
					// on the ground is picked up.
					final CUnit holder = whichItem.getContainedUnit();
					if (holder == whichUnit) {
						return BooleanJassValue.TRUE;
					}
					final boolean scriptHidden = (holder == null) && whichItem.isHidden() && !whichItem.isDead();
					if (holder != null) {
						if (!inventoryData.hasRoomFor(this.simulation, whichUnit, whichItem)) {
							return BooleanJassValue.FALSE;
						}
						whichItem.getContainedInventory().dropItem(this.simulation, holder, whichItem,
								whichUnit.getX(), whichUnit.getY(), false);
					}
					else if (scriptHidden) {
						whichItem.setHidden(false);
					}
					final int slot = inventoryData.giveItem(this.simulation, whichUnit,
							whichItem, false);
					if (scriptHidden) {
						if (whichItem.isDead()) {
							// Measured on 1.29: a hidden power up that is used up this way is gone, not left lying.
							this.simulation.removeItem(whichItem);
							RenderSide.of(war3MapViewer).post(RenderSide.WORLD, () -> meleeUI.removedItem(whichItem));
						}
						else if (slot < 0) {
							whichItem.setHidden(true);
						}
					}
					// A power up is used at once and dies instead of taking a slot.
					return BooleanJassValue.of((slot >= 0) || whichItem.isDead());
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitDropItemTarget",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final CItem whichItem = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final CWidget target = nullable(arguments, 2, ObjectJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					if (whichUnit.isScriptPaused() || (inventoryData == null) || (whichItem == null) || !(target instanceof CUnit)
							|| !inventoryData.isHeld(whichItem) || whichUnit.isIllusion()) {
						return BooleanJassValue.FALSE;
					}
					this.simulation.getDefaultPlayerUnitOrderExecutor(whichUnit.getPlayerIndex())
							.issueDropItemAtTargetOrder(whichUnit.getHandleId(), inventoryData.getHandleId(),
									OrderIds.dropitem, whichItem.getHandleId(), target.getHandleId(), false);
					return BooleanJassValue.TRUE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitDropItemPoint",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final CItem whichItem = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final float x = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					if (whichUnit.isScriptPaused() || (inventoryData == null) || (whichItem == null) || !inventoryData.isHeld(whichItem)
							|| whichUnit.isIllusion()) {
						return BooleanJassValue.FALSE;
					}
					this.simulation.getDefaultPlayerUnitOrderExecutor(whichUnit.getPlayerIndex())
							.issueDropItemAtPointOrder(whichUnit.getHandleId(), inventoryData.getHandleId(),
									OrderIds.dropitem, whichItem.getHandleId(), x, y, false);
					return BooleanJassValue.TRUE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitRemoveItem",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final CItem whichItem = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					if ((inventoryData != null) && (whichItem != null)) {
						inventoryData.dropItem(this.simulation, whichUnit, whichItem, whichUnit.getX(),
								whichUnit.getY(), true);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitItemInSlot",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int whichSlot = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return new HandleJassValue(itemType, null);
					}
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					if (inventoryData != null) {
						return new HandleJassValue(itemType, inventoryData.getItemInSlot(whichSlot));
					}
					return new HandleJassValue(itemType, null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitHasItem",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CItem whichItem = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					return BooleanJassValue.of((inventoryData != null) && inventoryData.isHeld(whichItem));
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitInventoryCount",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CAbilityInventory inventoryData = usableInventory(whichUnit);
					int count = 0;
					if (inventoryData != null) {
						for (int slot = 0; slot < inventoryData.getItemCapacity(); slot++) {
							if (inventoryData.getItemInSlot(slot) != null) {
								count++;
							}
						}
					}
					return IntegerJassValue.of(count);
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzResetUnitTalents",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CAbilityTalents talents = isGone(whichUnit) ? null : CAbilityTalents.of(whichUnit);
					if (talents != null) {
						talents.reset(this.simulation, whichUnit);
					}
					return null;
				});
		for (final String name : new String[] { "BlzLockHUDScale", "BlzUnlockHUDScale",
				"BlzSetThematicMusicAbsoluteVolume" }) {
			jassProgramVisitor.getJassNativeManager().createNative(name,
					(arguments, globalScope, triggerScope) -> null);
		}
	}

	/** The item keeps its type; the render side shows the skin's model with the skin's own color and size. */
	static void setSkin(final CSimulation simulation, final War3MapViewer viewer, final CItem item,
			final War3ID skin) {
		final CItemType skinType = simulation.getItemData().getItemType(skin);
		if (skinType != null) {
			item.setSkinId(skin);
			item.setSkinLook(skinType);
			RenderSide.of(viewer).post(RenderSide.WORLD, () -> viewer.setItemSkin(item, skin));
		}
	}

	private void registerItemColor() {
		jassProgramVisitor.getJassNativeManager().createNative("BlzSetItemColor",
				(arguments, globalScope, triggerScope) -> {
					final CItem item = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final Object color = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					if (item != null) {
						item.setScriptColor(color instanceof ConvertedConstant ? ((ConvertedConstant) color).getValue() : 0);
					}
					return null;
				});
	}

	private void registerStock() {
		jassProgramVisitor.getJassNativeManager().createNative("SetAllItemTypeSlots",
				(arguments, globalScope, triggerScope) -> {
					final int slots = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					this.simulation.setAllItemTypeSlots(slots);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAllUnitTypeSlots",
				(arguments, globalScope, triggerScope) -> {
					final int slots = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					this.simulation.setAllUnitTypeSlots(slots);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetItemTypeSlots",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int slots = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						this.simulation.getItemStock(whichUnit, true).setItemTypeSlots(slots);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitTypeSlots",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int slots = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						this.simulation.getUnitStock(whichUnit, true).setUnitTypeSlots(slots);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddItemToStock",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int itemId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int currentStock = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final int stockMax = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
					final CSimulation game = this.simulation;
					if (whichUnit != null) {
						game.getItemStock(whichUnit, true).addToStock(game, new War3ID(itemId), currentStock,
								stockMax);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddUnitToStock",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int unitId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int currentStock = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final int stockMax = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
					final CSimulation game = this.simulation;
					if (whichUnit != null) {
						game.getUnitStock(whichUnit, true).addToStock(game, new War3ID(unitId), currentStock,
								stockMax);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddItemToAllStock",
				(arguments, globalScope, triggerScope) -> {
					final int itemId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final int currentStock = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int stockMax = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final CSimulation game = this.simulation;
					for (final CUnit shop : game.getScriptStockedShops(SELL_ITEMS_ABILITY_ID)) {
						game.getItemStock(shop, true).addToStock(game, new War3ID(itemId), currentStock, stockMax);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddUnitToAllStock",
				(arguments, globalScope, triggerScope) -> {
					final int unitId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final int currentStock = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int stockMax = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final CSimulation game = this.simulation;
					for (final CUnit shop : game.getScriptStockedShops(SELL_UNITS_ABILITY_ID)) {
						game.getUnitStock(shop, true).addToStock(game, new War3ID(unitId), currentStock, stockMax);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveItemFromStock",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int itemId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						final CAbilitySellItems stock = this.simulation.getItemStock(whichUnit,
								false);
						if (stock != null) {
							stock.removeFromStock(new War3ID(itemId));
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveUnitFromStock",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int unitId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						final CAbilitySellUnits stock = this.simulation.getUnitStock(whichUnit,
								false);
						if (stock != null) {
							stock.removeFromStock(new War3ID(unitId));
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveItemFromAllStock",
				(arguments, globalScope, triggerScope) -> {
					final int itemId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CSimulation game = this.simulation;
					for (final CUnit shop : game.getScriptStockedShops(SELL_ITEMS_ABILITY_ID)) {
						final CAbilitySellItems stock = game.getItemStock(shop, false);
						if (stock != null) {
							stock.removeFromStock(new War3ID(itemId));
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveUnitFromAllStock",
				(arguments, globalScope, triggerScope) -> {
					final int unitId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CSimulation game = this.simulation;
					for (final CUnit shop : game.getScriptStockedShops(SELL_UNITS_ABILITY_ID)) {
						final CAbilitySellUnits stock = game.getUnitStock(shop, false);
						if (stock != null) {
							stock.removeFromStock(new War3ID(unitId));
						}
					}
					return null;
				});
	}
}
