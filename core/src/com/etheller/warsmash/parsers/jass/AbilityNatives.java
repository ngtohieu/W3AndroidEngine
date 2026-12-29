package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.HandleJassTypeConstructor;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAttackBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemDefenseBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemStatBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.blight.CAbilityBlight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaRegain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CBuffJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CAbilityPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.GetABAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import java.util.List;

/**
 * Unit abilities: adding, levels, flags, cooldowns and activation.
 */
final class AbilityNatives extends CommonNatives {
	private static final War3ID INVENTORY_CODE = War3ID.fromString("AInv");
	/** The attack and move the engine gives units itself; the original does not add them by script. */
	private static final War3ID ATTACK_CODE = War3ID.fromString("Aatk");
	private static final War3ID MOVE_CODE = War3ID.fromString("Amov");
	private static final War3ID REVIVE_CODE = War3ID.fromString("Arev");

	AbilityNatives(final CommonEnvironment environment) {
		super(environment);
	}

	@Override
	void register() {
		registerUnitAbilities();
		registerAbilityState();
		registerCooldowns();
	}

	private void registerUnitAbilities() {
		final HandleJassType abilityType = type("ability");
		final HandleJassType buffType = type("buff");

		jassProgramVisitor.getJassNativeManager().createNative("GetUnitAbilityLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichWidget == null) {
						return IntegerJassValue.ZERO;
					}
					final War3ID abilityId = new War3ID(rawcode);
					final CAbility ability = whichWidget.getAbilityByRawcode(abilityId);
					if (ability == null) {
						// Measured: the original reports the inventory under its code too (a unit with a plain
						// inventory alias).
						if (abilityId.equals(INVENTORY_CODE)
								&& (whichWidget.getFirstAbilityOfType(CAbilityInventory.class) != null)) {
							return IntegerJassValue.of(leveledLevel(whichWidget.getInventoryData()));
						}
						// Measured: a rooted ancient (and one whose Root was removed) still reads its move ability.
						if (abilityId.equals(MOVE_CODE) && whichWidget.isBuilding()
								&& (whichWidget.getUnitType().getSpeed() > 0)) {
							return IntegerJassValue.of(1);
						}
						final int illusionLevel = whichWidget.getIllusionAbilityLevel(rawcode);
						if (illusionLevel > 0) {
							return IntegerJassValue.of(illusionLevel);
						}
						return IntegerJassValue.ZERO;
					}
					// Measured: the original reads level 1 for a buff, whatever level of spell placed it.
					if (ability instanceof CBuff) {
						return IntegerJassValue.of(1);
					}
					if (ability instanceof CLevelingAbility) {
						return IntegerJassValue.of(leveledLevel((CLevelingAbility) ability));
					}
					return IntegerJassValue.of(scriptLevel(ability));
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitMakeAbilityPermanent",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final boolean permanent = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final int rawcode = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final CAbility ability = whichUnit.getAbilityByRawcode(new War3ID(rawcode));
					if (ability == null) {
						return BooleanJassValue.FALSE;
					}
					ability.addPermanentCount(permanent ? 1 : -1);
					return BooleanJassValue.TRUE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IncUnitAbilityLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final War3ID war3id = new War3ID(rawcode);
					final CAbility found = findAbility(whichWidget, war3id);
					if (found == null) {
						// Measured: raising an ability the unit lacks adds nothing and reads 0, whether or not the
						// data knows it.
						return IntegerJassValue.ZERO;
					}
					final int levelCount = this.simulation.getAbilityData().getLevelCount(war3id);
					if (!(found instanceof CLevelingAbility)) {
						// Measured: a built-in ability reads one level past the data's level count at most (attack
						// and move, with no levels in the data, stay at 1).
						// An ability the data has no row for (the production queue) counts as one level.
						final int level = scriptLevel(found);
						if ((found instanceof AbstractCAbility) && (level <= ((levelCount < 0) ? 1 : levelCount))) {
							((AbstractCAbility) found).setScriptLevel(level + 1);
							return IntegerJassValue.of(level + 1);
						}
						return IntegerJassValue.of(level);
					}
					final CLevelingAbility ability = (CLevelingAbility) found;
					final int shown = leveledLevel(ability);
					if ((levelCount >= 0) && (ability.getLevel() >= Math.max(levelCount, 1))) {
						// Measured: the original reads one level past the data's level count. The engine's level data
						// ends at the count, so that last step is only a reported level.
						if ((found instanceof AbstractCAbility) && (shown <= levelCount)) {
							((AbstractCAbility) found).setScriptLevel(shown + 1);
							return IntegerJassValue.of(shown + 1);
						}
						return IntegerJassValue.of(shown);
					}
					final int newLevel = ability.getLevel() + 1;
					applyLevel(this.simulation, whichWidget, war3id, ability, newLevel);
					return IntegerJassValue.of(newLevel);
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAbilityLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int newLevel = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final War3ID war3id = new War3ID(rawcode);
					final CAbility found = findAbility(whichUnit, war3id);
					if (whichUnit == null) {
						return IntegerJassValue.ZERO;
					}
					if (found == null) {
						// Measured: a missing alarm reads 0, it cannot be added by script.
						return IntegerJassValue.of(war3id.equals(CUnitData.ALARM_ABILITY_ID) ? 0 : newLevel);
					}
					// Measured: the level is capped at the data's level count, so a built-in ability whose data has
					// no levels (attack, move) reads 0 afterwards. An ability the data has no row for (the production
					// queue) is a single level that cannot be set below 1.
					final int levelCount = this.simulation.getAbilityData().getLevelCount(war3id);
					final int level;
					if (levelCount >= 0) {
						level = Math.min(newLevel, levelCount);
					}
					else if (found instanceof CLevelingAbility) {
						level = newLevel;
					}
					else {
						level = 1;
					}
					if (found instanceof CLevelingAbility) {
						final int leveled = Math.max(1, level);
						stepToLevel(whichUnit, war3id, (CLevelingAbility) found, leveled);
						if (found instanceof AbstractCAbility) {
							((AbstractCAbility) found).setScriptLevel(1);
						}
						return IntegerJassValue.of(leveled);
					}
					if (found instanceof AbstractCAbility) {
						((AbstractCAbility) found).setScriptLevel(Math.max(0, level));
					}
					return IntegerJassValue.of(scriptLevel(found));
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitAddAbility",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int abilityId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final War3ID rawcode = new War3ID(abilityId);
					final CAbilityType<?> abilityTypeTmp = this.simulation.getAbilityData()
							.getAbilityType(rawcode);
					if (rawcode.equals(CUnitData.ALARM_ABILITY_ID)) {
						// Measured: the alarm cannot be added by script, not even back to a building it was removed from.
						return BooleanJassValue.FALSE;
					}
					if ((abilityTypeTmp == null) && (rawcode.equals(ATTACK_CODE) || rawcode.equals(MOVE_CODE)
							|| (this.simulation.getAbilityData().getLevelCount(rawcode) < 0))) {
						return BooleanJassValue.FALSE;
					}
					if (this.simulation.getAbilityData().isLevellessMarker(rawcode)) {
						return BooleanJassValue.FALSE;
					}
					final CAbility existingAbility = whichUnit.getAbilityByRawcode(rawcode);
					if ((existingAbility != null)
							|| (rawcode.equals(INVENTORY_CODE) && (whichUnit.getInventoryData() != null))) {
						return BooleanJassValue.FALSE;
					}
					// Measured: an ability the data knows is added even where the engine has no behaviour for it
					// (level 1, removable), as units made with such abilities already carry them.
					final int abilityHandleId = this.simulation.getHandleIdAllocator().createId();
					final CAbility ability = abilityTypeTmp != null ? abilityTypeTmp.createAbility(abilityHandleId)
							: this.simulation.getAbilityData().createAbility(rawcode, abilityHandleId);
					if (ability instanceof CAbilityInventory) {
						// Measured: a unit has one inventory; adding the other alias replaces the one it has.
						final CAbilityInventory previous = whichUnit.getInventoryData();
						if (previous != null) {
							whichUnit.remove(this.simulation, previous);
						}
					}
					whichUnit.add(this.simulation, ability);
					if (isAutocastOnAsGiven(whichUnit, ability)) {
						whichUnit.turnOnGivenAutocast(this.simulation, (CAutocastAbility) ability);
					}
					if (rawcode.equals(REVIVE_CODE) && (whichUnit.getFirstAbilityOfType(CAbilityRally.class) == null)) {
						// Measured (1.29): a unit given the revive ability takes a rally point like an altar.
						whichUnit.add(this.simulation,
								new CAbilityRally(this.simulation.getHandleIdAllocator().createId()));
					}
					return BooleanJassValue.TRUE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitRemoveAbility",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int abilityId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final War3ID rawcode = new War3ID(abilityId);

					final CAbility abil = findAbility(whichUnit, rawcode);
					if (abil != null) {
						if (abil instanceof CBuff) {
							whichUnit.removeByScript(this.simulation, (CBuff) abil);
						}
						else {
							removeAbility(whichUnit, abil);
						}
						return BooleanJassValue.TRUE;
					}
					return BooleanJassValue.FALSE;
				});
		final JassFunction createAbilityFxn = (arguments, globalScope, triggerScope) -> {
			final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
			final CAbilityType<?> type = this.simulation.getAbilityData().getAbilityType(new War3ID(rawcode));
			if (type == null) {
				return abilityType.getNullValue();
			}
			return new HandleJassValue(abilityType,
					type.createAbility(this.simulation.getHandleIdAllocator().createId()));
		};
		jassProgramVisitor.getJassNativeManager().createNative("CreateAbility", createAbilityFxn);
		final JassFunction createJassAbilityFxn = (arguments, globalScope, triggerScope) -> {
			final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
			final CAbility ability = new CAbilityJass(this.simulation.getHandleIdAllocator().createId(),
					new War3ID(rawcode), globalScope);
			return new HandleJassValue(abilityType, ability);
		};
		jassProgramVisitor.getJassNativeManager().createNative("CreateJassAbility", createJassAbilityFxn);
		abilityType.setConstructorNative(new HandleJassTypeConstructor("CreateJassAbility"));
		final JassFunction createJassBuffFxn = (arguments, globalScope, triggerScope) -> {
			final int codeId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
			final int aliasId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
			final CBuffJass ability = new CBuffJass(this.simulation.getHandleIdAllocator().createId(),
					new War3ID(codeId), new War3ID(aliasId), globalScope);
			return new HandleJassValue(buffType, ability);
		};
		jassProgramVisitor.getJassNativeManager().createNative("CreateJassBuff", createJassBuffFxn);
		buffType.setConstructorNative(new HandleJassTypeConstructor("CreateJassBuff"));
		final JassFunction getUnitAbilityByIndex = (arguments, globalScope, triggerScope) -> {
			final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (whichUnit == null) {
				return abilityType.getNullValue();
			}
			final int whichAbilityIndex = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());

			final List<CAbility> abilities = whichUnit.getAbilities();
			return new HandleJassValue(abilityType,
					((whichAbilityIndex >= 0) && (whichAbilityIndex < abilities.size())) ? abilities.get(whichAbilityIndex) : null);
		};
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitAbilityByIndex", getUnitAbilityByIndex);
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetUnitAbilityByIndex", getUnitAbilityByIndex);
		final JassFunction getUnitAbilityById = (arguments, globalScope, triggerScope) -> {
			final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (whichUnit == null) {
				return abilityType.getNullValue();
			}
			final int whichAbilityId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());

			return new HandleJassValue(abilityType, whichUnit.getAbilityByRawcode(new War3ID(whichAbilityId)));
		};
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitAbility", getUnitAbilityById);
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetUnitAbility", getUnitAbilityById);
		jassProgramVisitor.getJassNativeManager().createNative("AddUnitAbility",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (unit == null) {
						return null;
					}
					final CAbility ability = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (ability != null) {
						unit.add(this.simulation, ability);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveUnitAbility",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (unit == null) {
						return null;
					}
					final CAbility ability = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (ability instanceof CBuff) {
						// NOTE: Retera writing this native, but I was not author of
						// the remove(CBuff) function being independent from remove(CAbility).
						// The difference is probably dumb.
						unit.removeByScript(this.simulation, (CBuff) ability);
					}
					else if (ability != null) {
						removeAbility(unit, ability);
					}
					return null;
				});
		final JassFunction getAbilityAliasId = (arguments, globalScope, triggerScope) -> {
			final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (ability == null) {
				return IntegerJassValue.ZERO;
			}
			// a buff an ability builder made without an id has none
			final War3ID alias = ability.getAlias();
			return (alias == null) ? IntegerJassValue.ZERO : IntegerJassValue.of(alias.getValue());
		};
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilityAliasId", getAbilityAliasId);
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetAbilityId", getAbilityAliasId);
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilityCodeId",
				(arguments, globalScope, triggerScope) -> {
					final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return IntegerJassValue.ZERO;
					}
					final War3ID code = ability.getCode();
					return (code == null) ? IntegerJassValue.ZERO : IntegerJassValue.of(code.getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilityLevel",
				(arguments, globalScope, triggerScope) -> {
					final CLevelingAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(ability.getLevel());
				});
	}

	private void registerAbilityState() {
		final HandleJassType itemType = type("item");
		final HandleJassType abilitydisabletypeType = type("abilitydisabletype");

		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final CLevelingAbility whichAbility = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					final int newLevel = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					if (whichAbility != null) {
						final War3ID alias = whichAbility.getAlias();
						final int levelCount = this.simulation.getAbilityData().getLevelCount(alias);
						// The nearest level the data has, as SetUnitAbilityLevel.
						final int level = Math.max(1, levelCount >= 0 ? Math.min(newLevel, levelCount) : newLevel);
						applyLevel(this.simulation, whichUnit, alias, whichAbility, level);
						if (whichAbility instanceof AbstractCAbility) {
							((AbstractCAbility) whichAbility).setScriptLevel(1);
						}
						return IntegerJassValue.of(level);
					}
					return IntegerJassValue.of(newLevel);
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityIconShowing",
				(arguments, globalScope, triggerScope) -> {
					final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					ability.setIconShowing(flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityPermanent",
				(arguments, globalScope, triggerScope) -> {
					final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					ability.setPermanent(flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityPhysical",
				(arguments, globalScope, triggerScope) -> {
					final CAbilityJass ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					ability.setPhysical(flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityUniversal",
				(arguments, globalScope, triggerScope) -> {
					final CAbilityJass ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					ability.setUniversal(flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsAbilityPermanent",
				(arguments, globalScope, triggerScope) -> {
					final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(ability.isPermanent());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsAbilityPhysical",
				(arguments, globalScope, triggerScope) -> {
					final CAbilityJass ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(ability.isPhysical());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsAbilityUniversal",
				(arguments, globalScope, triggerScope) -> {
					final CAbilityJass ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(ability.isUniversal());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityEnabledWhileUpgrading",
				(arguments, globalScope, triggerScope) -> {
					final CAbilityJass ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					ability.setEnabledWhileUpgrading(flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityEnabledWhileUnderConstruction",
				(arguments, globalScope, triggerScope) -> {
					final CAbilityJass ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					ability.setEnabledWhileUnderConstruction(flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ConvertAbilityDisableType",
				(arguments, globalScope, triggerScope) -> {
					final int i = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					return enumValue(abilitydisabletypeType, CAbilityDisableType.VALUES, i);
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityDisabled",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (unit == null) {
						return null;
					}
					final CAbility ability = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final boolean flag = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					CAbilityDisableType disableType = nullable(arguments, 3, ObjectJassValueVisitor.getInstance());
					if (disableType == null) {
						disableType = CAbilityDisableType.TRIGGER;
					}
					ability.setDisabled(flag, disableType);
					unit.checkDisabledAbilities(this.simulation, flag);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilityItem",
				(arguments, globalScope, triggerScope) -> {
					final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return itemType.getNullValue();
					}
					return new HandleJassValue(itemType, ability.getItem());
				});
		jassProgramVisitor.getJassNativeManager().createNative("AbilityActivate",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final AbilityBuilderActiveAbility ability = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					ability.activate(this.simulation, unit);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AbilityDeactivate",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final AbilityBuilderActiveAbility ability = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					ability.deactivate(this.simulation, unit);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsToggleAbilityActive",
				(arguments, globalScope, triggerScope) -> {
					final GenericSingleIconActiveAbility ability = arguments.get(0)
							.visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(ability.isToggleOn());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetAbilityCastRange",
				(arguments, globalScope, triggerScope) -> {
					final AbilityBuilderActiveAbility ability = arguments.get(0)
							.visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					final float range = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					ability.setCastRange(range);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("WarsmashGetAbilityClassName",
				(arguments, globalScope, triggerScope) -> {
					final CAbility ability = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return JassType.STRING.getNullValue();
					}
					return new StringJassValue(ability.getClass().getSimpleName());
				});
	}

	/** A hero skill taken away is no longer learned either: it neither comes back with a form nor gives its points back. */
	private void removeAbility(final CUnit unit, final CAbility ability) {
		final CAbilityHero hero = unit.getHeroData();
		if (hero != null) {
			hero.deleteAbility(this.simulation, unit, ability);
		}
		else {
			unit.remove(this.simulation, ability);
		}
	}

	/** The unit's ability by rawcode; a unit inventory (alias Aihn) answers to the plain inventory code too. */
	private static CAbility findAbility(final CUnit unit, final War3ID rawcode) {
		if (unit == null) {
			return null;
		}
		final CAbility found = unit.getAbilityByRawcode(rawcode);
		if ((found == null) && rawcode.equals(INVENTORY_CODE)) {
			return unit.getInventoryData();
		}
		return found;
	}

	/** Sets a leveling ability's level; a spell also loads the new level's mana cost, cooldown and effect numbers. */
	static void applyLevel(final CSimulation simulation, final CUnit unit, final War3ID id,
			final CLevelingAbility ability, final int level) {
		ability.setLevel(simulation, unit, level);
		if ((ability instanceof CAbilitySpell) || (ability instanceof AbilityBuilderAbility)
				|| isFilledByType(ability)) {
			final CAbilityType<?> type = simulation.getAbilityData().getAbilityType(id);
			if (type != null) {
				type.setLevel(simulation, unit, ability, level);
			}
		}
	}

	/** Those that hold the numbers of their level without being a spell; the life bonus of items is not among them. */
	private static boolean isFilledByType(final CLevelingAbility ability) {
		return (ability instanceof CAbilityImmolation) || (ability instanceof CAbilityPhoenixFire)
				|| (ability instanceof CAbilityBlight) || (ability instanceof CAbilityCargoHold)
				|| (ability instanceof CAbilityLoad) || (ability instanceof CAbilityDrop)
				|| (ability instanceof CAbilityRoot) || (ability instanceof CAbilityItemAttackBonus)
				|| (ability instanceof CAbilityItemDefenseBonus) || (ability instanceof CAbilityItemStatBonus)
				|| (ability instanceof CAbilityItemHeal) || (ability instanceof CAbilityItemManaRegain);
	}

	// A leveling ability's own level, or the one past its data that IncUnitAbilityLevel can report.
	static int leveledLevel(final CLevelingAbility ability) {
		final int level = Math.max(1, ability.getLevel());
		return (ability instanceof AbstractCAbility) ? Math.max(level, ((AbstractCAbility) ability).getScriptLevel())
				: level;
	}

	static int scriptLevel(final CAbility ability) {
		return ability instanceof AbstractCAbility ? ((AbstractCAbility) ability).getScriptLevel() : 1;
	}

	private void registerCooldowns() {
		final JassFunction endUnitAbilityCooldown = (arguments, globalScope, triggerScope) -> {
			final CUnit theUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (theUnit == null) {
				return null;
			}
			final int aliasId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
			if (beginItemCooldown(this.simulation, theUnit, new War3ID(aliasId), 0)) {
				return null;
			}
			final AbilityBuilderAbility abil = theUnit
					.getAbility(GetABAbilityByRawcodeVisitor.getInstance().reset(new War3ID(aliasId)));
			if (abil != null) {
				abil.resetCooldown(this.simulation, theUnit);
			}
			else {
				final War3ID alias = new War3ID(aliasId);
				theUnit.beginCooldown(this.simulation, alias, 0);
				theUnit.beginCooldown(this.simulation, cooldownKey(theUnit, alias), 0);
			}
			return null;
		};
		jassProgramVisitor.getJassNativeManager().createNative("EndUnitAbilityCooldown", endUnitAbilityCooldown);
		jassProgramVisitor.getJassNativeManager().createNative("BlzEndUnitAbilityCooldown", endUnitAbilityCooldown);
		jassProgramVisitor.getJassNativeManager().createNative("EndAbilityCooldown",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final AbilityBuilderAbility ability = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (ability == null) {
						return null;
					}
					if (!beginItemCooldown(this.simulation, unit, ability, 0)) {
						ability.resetCooldown(this.simulation, unit);
					}
					return null;
				});
		final JassFunction startUnitAbilityCooldown = (arguments, globalScope, triggerScope) -> {
			final CUnit theUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (theUnit == null) {
				return null;
			}
			final int aliasIdRawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
			final float cooldown = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
			final War3ID aliasId = new War3ID(aliasIdRawcode);
			if (!beginItemCooldown(this.simulation, theUnit, aliasId, cooldown)) {
				theUnit.beginCooldown(this.simulation, cooldownKey(theUnit, aliasId), cooldown);
			}
			return null;
		};
		jassProgramVisitor.getJassNativeManager().createNative("StartUnitAbilityCooldown",
				startUnitAbilityCooldown);
		jassProgramVisitor.getJassNativeManager().createNative("BlzStartUnitAbilityCooldown",
				startUnitAbilityCooldown);
		jassProgramVisitor.getJassNativeManager().createNative("StartUnitAbilityDefaultCooldown",
				(arguments, globalScope, triggerScope) -> {
					final CUnit theUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (theUnit == null) {
						return null;
					}
					final int aliasIdRawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final War3ID aliasId = new War3ID(aliasIdRawcode);
					final AbilityBuilderAbility abil = theUnit
							.getAbility(GetABAbilityByRawcodeVisitor.getInstance().reset(aliasId));
					if ((abil != null) && !beginItemCooldown(this.simulation, theUnit, abil, abil.getCooldown())) {
						abil.startCooldown(this.simulation, theUnit);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("StartAbilityDefaultCooldown",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final CAbility ability = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (ability instanceof AbilityBuilderAbility) {
						final AbilityBuilderAbility abilityBuilderAbility = (AbilityBuilderAbility) ability;
						if (!beginItemCooldown(this.simulation, unit, ability, abilityBuilderAbility.getCooldown())) {
							abilityBuilderAbility.startCooldown(this.simulation, unit);
						}
					}
					return null;
				});
		final JassFunction getUnitAbilityCooldownRemaining = (arguments, globalScope, triggerScope) -> {
			final CUnit theUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (theUnit == null) {
				return RealJassValue.ZERO;
			}
			final int aliasIdRawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
			final War3ID aliasId = new War3ID(aliasIdRawcode);
			// Measured on 1.29: a code the unit has no ability for reads 0 (the ability's own id and the code it is made
			// from, such as the cooldown group of an item, both find it).
			if (!hasAbilityFor(theUnit, aliasId)) {
				final CAbility spent = spentItemSpell(theUnit, aliasId, triggerScope);
				return spent == null ? RealJassValue.ZERO
						: RealJassValue.of(theUnit.getCooldownRemainingTicks(this.simulation, cooldownKey(spent))
								* WarsmashConstants.SIMULATION_STEP_TIME);
			}
			final CAbility itemAbility = itemAbilityWithCooldown(theUnit, aliasId);
			if (itemAbility != null) {
				return RealJassValue.of(theUnit.getCooldownRemainingTicks(this.simulation, itemAbility,
						CAbilityInventory.cooldownKey(itemAbility.getItem(), itemAbility))
						* WarsmashConstants.SIMULATION_STEP_TIME);
			}
			return RealJassValue.of(Math.max(theUnit.getCooldownRemainingTicks(this.simulation, aliasId),
					theUnit.getCooldownRemainingTicks(this.simulation, cooldownKey(theUnit, aliasId)))
					* WarsmashConstants.SIMULATION_STEP_TIME);
		};
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitAbilityCooldownRemaining",
				getUnitAbilityCooldownRemaining);
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetUnitAbilityCooldownRemaining",
				getUnitAbilityCooldownRemaining);
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitAbilityCooldownLengthDisplay",
				(arguments, globalScope, triggerScope) -> {
					final CUnit theUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (theUnit == null) {
						return RealJassValue.ZERO;
					}
					final int aliasIdRawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final War3ID aliasId = new War3ID(aliasIdRawcode);
					if (!hasAbilityFor(theUnit, aliasId)) {
						return RealJassValue.ZERO;
					}
					final CAbility itemAbility = itemAbilityWithCooldown(theUnit, aliasId);
					if (itemAbility != null) {
						return RealJassValue.of(theUnit.getCooldownLengthDisplayTicks(this.simulation, itemAbility,
								CAbilityInventory.cooldownKey(itemAbility.getItem(), itemAbility))
								* WarsmashConstants.SIMULATION_STEP_TIME);
					}
					return RealJassValue.of(Math.max(theUnit.getCooldownLengthDisplayTicks(this.simulation, aliasId),
							theUnit.getCooldownLengthDisplayTicks(this.simulation, cooldownKey(theUnit, aliasId)))
							* WarsmashConstants.SIMULATION_STEP_TIME);
				});
	}

	/**
	 * The ability of a held item that a script means by this code: the one with that id, else the first made from it.
	 * Null when the unit's own ability is meant or the item runs no cooldown.
	 */
	static CAbility itemAbilityWithCooldown(final CUnit unit, final War3ID rawcode) {
		CAbility found = unit.getAbilityByRawcode(rawcode);
		if (found == null) {
			for (final CAbility ability : unit.getAbilities()) {
				if (rawcode.equals(ability.getCode())) {
					found = ability;
					break;
				}
			}
		}
		return ((found != null) && (found.getItem() != null)
				&& (CAbilityInventory.cooldownKey(found.getItem(), found) != null)) ? found : null;
	}

	/**
	 * Measured on 1.29: using an item starts the cooldown of its whole group, but a script ends or starts only that of
	 * the one ability it names; the other items of the group keep theirs.
	 */
	static boolean beginItemCooldown(final CSimulation simulation, final CUnit unit, final War3ID rawcode,
			final float cooldown) {
		final CAbility ability = itemAbilityWithCooldown(unit, rawcode);
		return (ability != null) && beginItemCooldown(simulation, unit, ability, cooldown);
	}

	private static boolean beginItemCooldown(final CSimulation simulation, final CUnit unit, final CAbility ability,
			final float cooldown) {
		final CItem item = ability.getItem();
		final War3ID key = (item == null) ? null : CAbilityInventory.cooldownKey(item, ability);
		if (key == null) {
			return false;
		}
		unit.beginOwnCooldown(simulation, ability, key, cooldown);
		return true;
	}

	/**
	 * Measured: the events at the end of a spell still read the cooldown of an item whose last charge the spell took. Null
	 * unless this is such an event.
	 */
	private static CAbility spentItemSpell(final CUnit unit, final War3ID rawcode,
			final TriggerExecutionScope triggerScope) {
		if (!(triggerScope instanceof CommonTriggerExecutionScope)) {
			return null;
		}
		final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.of(triggerScope);
		final CAbility spell = scope.getSpellAbility();
		return (spell != null) && (spell.getItem() != null) && (scope.getSpellAbilityUnit() == unit)
				&& (rawcode.equals(spell.getAlias()) || rawcode.equals(spell.getCode())) ? spell : null;
	}

	private static boolean hasAbilityFor(final CUnit unit, final War3ID rawcode) {
		if (unit.getAbilityByRawcode(rawcode) != null) {
			return true;
		}
		for (final CAbility ability : unit.getAbilities()) {
			if (rawcode.equals(ability.getCode())) {
				return true;
			}
		}
		return false;
	}

	static War3ID cooldownKey(final CUnit unit, final War3ID rawcode) {
		final CAbility ability = unit.getAbilityByRawcode(rawcode);
		return (ability == null) ? rawcode : cooldownKey(ability);
	}

	// An ability runs its cooldown under its own id, so one made from another's code does not share it; an item's
	// ability under the cooldown group of its item, or else the code it is made from (a potion's 'AIh1' under 'AIhe').
	static War3ID cooldownKey(final CAbility ability) {
		final CItem item = ability.getItem();
		if (item == null) {
			// These two run it under their code on a unit that has them of its own as well.
			return (ability instanceof CAbilityItemHeal) || (ability instanceof CAbilityItemManaRegain)
					? ability.getCode() : ability.getAlias();
		}
		final War3ID itemKey = CAbilityInventory.cooldownKey(item, ability);
		return (itemKey != null) ? itemKey : ability.getCode();
	}

	/** The level moves one step at a time, so each level between the old and the new one takes its turn. */
	private void stepToLevel(final CUnit unit, final War3ID id, final CLevelingAbility ability, final int target) {
		int level = ability.getLevel();
		if (level == target) {
			applyLevel(this.simulation, unit, id, ability, target);
			return;
		}
		final int step = (target > level) ? 1 : -1;
		while (level != target) {
			level += step;
			applyLevel(this.simulation, unit, id, ability, level);
		}
	}

	/**
	 * Measured on 1.29: a computer player's Priest given Slow by a script casts it by himself at once. A Kaboom of a
	 * player's unit is off as it is made (measured); repairing and Moon Wells are not spells.
	 */
	private boolean isAutocastOnAsGiven(final CUnit unit, final CAbility ability) {
		return (ability instanceof CAutocastAbility) && !ability.isDisabled() && !(ability instanceof CAbilityKaboom)
				&& !(ability instanceof AbstractCAbilityRepair) && !(ability instanceof CAbilityMoonWell)
				&& (this.simulation.getPlayer(unit.getPlayerIndex()).getController() == CMapControl.COMPUTER);
	}
}
