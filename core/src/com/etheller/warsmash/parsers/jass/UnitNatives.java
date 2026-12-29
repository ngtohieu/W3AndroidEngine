package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassTypeConstructor;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.UnknownEnumHandle;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.triggers.CUnitPool;
import com.etheller.warsmash.parsers.jass.triggers.EnumSetHandle;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CComputerWorkers;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitScriptPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityTornadoSpin;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper.CAbilityEntanglingRoots;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerDamagePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CRarityControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import java.util.ArrayList;
import java.util.List;

/**
 * Unit natives: creation, life and state, position and movement, appearance and properties.
 */
final class UnitNatives extends CommonNatives {
	private final RenderSide render;

	UnitNatives(final CommonEnvironment environment) {
		super(environment);
		this.render = RenderSide.of(this.war3MapViewer);
	}

	@Override
	void register() {
		registerProperties();
		registerLifeAndState();
		registerCreation();
		registerPositionAndMovement();
		registerAppearance();
	}

	private void registerProperties() {
		final HandleJassType playerType = type("player");
		final HandleJassType resourcetypeType = type("resourcetype");

		jassProgramVisitor.getJassNativeManager().createNative("GetUnitName",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichWidget == null) {
						return JassType.STRING.getNullValue();
					}
					return new StringJassValue(whichWidget.getName());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitOwner",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(
							arguments.get(0).visit(ObjectJassValueVisitor.<CUnit>getInstance()));
					final CPlayer whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final boolean changeColor = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());

					if ((whichUnit != null) && (whichPlayer != null)) {
						whichUnit.changeOwner(this.simulation, whichPlayer.getId(), changeColor);
						CComputerWorkers.onScriptUnitGiven(this.simulation, whichUnit);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetResourceAmount",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final int resourceAmount = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					whichUnit.setGold(resourceAmount);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddResourceAmount",
				(final List<JassValue> arguments, final GlobalScope globalScope,
						final TriggerExecutionScope triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final int resourceAmount = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					whichUnit.setGold(whichUnit.getGold() + resourceAmount);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetResourceAmount",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(whichUnit.getGold());
				});
		jassProgramVisitor.getJassNativeManager().createNative("WaygateGetDestinationX",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						final CAbilityWayGate wayGateAbility = whichUnit
								.getFirstAbilityOfType(CAbilityWayGate.class);
						if ((wayGateAbility != null) && (wayGateAbility.getDestination() != null)) {
							return RealJassValue.of(wayGateAbility.getDestination().x);
						}
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("WaygateGetDestinationY",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						final CAbilityWayGate wayGateAbility = whichUnit
								.getFirstAbilityOfType(CAbilityWayGate.class);
						if ((wayGateAbility != null) && (wayGateAbility.getDestination() != null)) {
							return RealJassValue.of(wayGateAbility.getDestination().y);
						}
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("WaygateSetDestination",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						final CAbilityWayGate wayGateAbility = whichUnit
								.getFirstAbilityOfType(CAbilityWayGate.class);
						if (wayGateAbility != null) {
							wayGateAbility.setDestination(new AbilityPointTarget(x, y));
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("WaygateActivate",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean activate = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichUnit != null) {
						final CAbilityWayGate wayGateAbility = whichUnit
								.getFirstAbilityOfType(CAbilityWayGate.class);
						if (wayGateAbility != null) {
							wayGateAbility.setGateEnabled(activate);
							if (activate) {
								whichUnit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE);
							}
							else {
								whichUnit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.ALTERNATE);
							}
							whichUnit.getUnitAnimationListener().forceResetCurrentAnimation();
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("WaygateIsActive",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						final CAbilityWayGate wayGateAbility = whichUnit
								.getFirstAbilityOfType(CAbilityWayGate.class);
						if (wayGateAbility != null) {
							return BooleanJassValue.of(wayGateAbility.isGateEnabled());
						}
					}
					return BooleanJassValue.FALSE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitType",
				(arguments, globalScope, triggerScope) -> {
					// Measured on 1.29: a removed unit is no type at all, not even dead.
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichUnit != null) {
						final CUnitTypeJass whichUnitType = arguments.get(1)
								.visit(ObjectJassValueVisitor.getInstance());
						return BooleanJassValue.of((whichUnitType != null)
								&& CBuffEnsnare.isScriptUnitType(whichUnit, whichUnitType));
					}
					return BooleanJassValue.FALSE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitInTransport",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CUnit whichTransport = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && (whichTransport != null)
							&& (whichTransport.getCargoData() != null)
							&& whichTransport.getCargoData().contains(whichUnit));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitLoaded",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						for (final CUnit transport : this.simulation.viewUnitsIncludingNew()) {
							if ((transport.getCargoData() != null) && transport.getCargoData().contains(whichUnit)) {
								return BooleanJassValue.TRUE;
							}
						}
					}
					return BooleanJassValue.FALSE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitUseFood",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean useFood = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if ((whichUnit != null) && !whichUnit.isRemovalPending() && !whichUnit.isRemovedFromGame()) {
						final CPlayer player = this.simulation.getPlayer(whichUnit.getPlayerIndex());
						// Only the food a unit eats is switched; a farm keeps the supply it makes.
						player.setUnitFoodUsed(whichUnit, useFood ? whichUnit.getUnitType().getFoodUsed() : 0);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitFoodUsed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					// Measured on 1.29: the images of Mirror Image answer the food of their type, which no player pays.
					return IntegerJassValue.of(whichUnit == null ? 0 : whichUnit.isIllusion() && !whichUnit.isDead()
							? whichUnit.getUnitType().getFoodUsed() : whichUnit.getFoodUsed());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitFoodMade",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return IntegerJassValue.of(whichUnit != null ? whichUnit.getFoodMade() : 0);
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnit", (arguments, globalScope, triggerScope) -> {
			final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
			final CUnit whichSpecifiedUnit = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());

			// Measured on 1.29: two null handles are the same unit.
			if ((whichUnit == null) || (whichSpecifiedUnit == null)) {
				return BooleanJassValue.of(whichUnit == whichSpecifiedUnit);
			}

			return new BooleanJassValue(whichUnit.getHandleId() == whichSpecifiedUnit.getHandleId());
		});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitPointValue",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichWidget == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(whichWidget.getUnitType().getPointValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitPointValueByType",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CUnitType type = this.simulation.getUnitData().getUnitType(new War3ID(rawcode));
					return IntegerJassValue.of(type == null ? 0 : type.getPointValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitIllusion",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && whichUnit.isIllusion());
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitAddType",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final CUnitTypeJass whichClassification = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (whichClassification == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(scriptEditableUnitType(whichClassification)
							&& whichUnit.addUnitType(this.simulation, whichClassification));
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitRemoveType",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final CUnitTypeJass whichClassification = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (whichClassification == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(scriptEditableUnitType(whichClassification)
							&& whichUnit.removeUnitType(this.simulation, whichClassification));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitUserData",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(whichUnit.getTriggerEditorCustomValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitUserData",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int data = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setTriggerEditorCustomValue(data);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitTypeId",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichUnit == null) {
						return IntegerJassValue.of(0);
					}
					// Measured on 1.29: on a map that is not a melee map a building has its new type for scripts from
					// the start of its upgrade, on a melee map only from its end.
					return IntegerJassValue.of((whichUnit.isUpgrading() && !this.simulation.isMeleeMap()
							? whichUnit.getUpgradeIdType()
							: whichUnit.getTypeId()).getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOwningPlayer",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichUnit == null) {
						return playerType.getNullValue();
					}
					return new HandleJassValue(playerType,
							this.simulation.getPlayer(whichUnit.getPlayerIndex()));
				});
		// Measured on 1.29: the unit natives read the fog where the unit stands, even for the player's own units, and
		// IsUnitInvisible is simply "not visible", also for units in fog or black mask.
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitVisible",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CPlayer whichPlayer = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && (whichPlayer != null)
							&& isUnitVisibleToPlayer(whichUnit, whichPlayer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitInvisible",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CPlayer whichPlayer = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && (whichPlayer != null)
							&& (!isUnitVisibleToPlayer(whichUnit, whichPlayer)
									|| isUnseenAfterCreation(whichUnit, whichPlayer)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitFogged",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CPlayer whichPlayer = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && (whichPlayer != null)
							&& (unitFogState(whichUnit, whichPlayer) == CFogState.FOGGED)
							&& !this.simulation.isUnitVisionShared(whichUnit, whichPlayer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitMasked",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CPlayer whichPlayer = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && (whichPlayer != null)
							&& (unitFogState(whichUnit, whichPlayer) == CFogState.MASKED)
							&& !this.simulation.isUnitVisionShared(whichUnit, whichPlayer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitEnemy",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final CPlayer whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (whichPlayer == null) {
						return BooleanJassValue.FALSE;
					}
					// Measured on 1.29: no unit is an enemy of every player (and a removed unit reads as none).
					if (whichUnit == null) {
						return BooleanJassValue.TRUE;
					}
					return BooleanJassValue.of(!whichUnit.isUnitAlly(whichPlayer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitAlly",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final CPlayer whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if ((whichUnit == null) || (whichPlayer == null)) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(whichUnit.isUnitAlly(whichPlayer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitDetected",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CPlayer whichPlayer = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					// Measured on 1.29: only an invisible, living unit reads as detected, and a reveal on it counts
					// even where the player's fog hides it.
					return BooleanJassValue.of((whichUnit != null) && (whichPlayer != null) && !whichUnit.isDead()
							&& (whichUnit.isRevealedTo(whichPlayer.getId()) || ((whichUnit.getInvisLevels() > 0)
									&& whichUnit.isVisible(this.simulation, whichPlayer.getId()))
									|| whichUnit.isDetectedThroughFog(this.simulation, whichPlayer.getId())));
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitInstantReturnResources",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						final CAbilityHarvest harv = targetUnit.getFirstAbilityOfType(CAbilityHarvest.class);
						if ((harv != null) && (harv.getCarriedResourceType() != null)
								&& (harv.getCarriedResourceAmount() > 0)) {
							final CPlayer pl = this.simulation.getPlayer(targetUnit.getPlayerIndex());
							switch (harv.getCarriedResourceType()) {
							case FOOD:
								// This might be a bad idea? Not sure it will ever matter
								pl.setFoodCap(Math.min(pl.getFoodCap() + harv.getCarriedResourceAmount(),
										pl.getFoodCapCeiling()));
								this.simulation.unitGainResourceEvent(targetUnit, pl.getId(),
										harv.getCarriedResourceType(), harv.getCarriedResourceAmount());
								harv.setCarriedResources(ResourceType.FOOD, 0);
								break;
							case GOLD:
								pl.addGold(harv.getCarriedResourceAmount());
								this.simulation.unitGainResourceEvent(targetUnit, pl.getId(),
										harv.getCarriedResourceType(), harv.getCarriedResourceAmount());
								harv.setCarriedResources(ResourceType.GOLD, 0);
								break;
							case LUMBER:
								pl.addLumber(harv.getCarriedResourceAmount());
								this.simulation.unitGainResourceEvent(targetUnit, pl.getId(),
										harv.getCarriedResourceType(), harv.getCarriedResourceAmount());
								harv.setCarriedResources(ResourceType.LUMBER, 0);
								break;
							case MANA:
								// ??
								break;
							default:
								break;

							}
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitGoldCost",
				(arguments, globalScope, triggerScope) -> {
					if (arguments.get(0) instanceof IntegerJassValue) {
						// Something dumb happened here, there seems to be a SmashJass version of this
						// and a CommonAI version of this both
						final Integer typeId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
						final CUnitType unitTypeData = this.simulation.getUnitData()
								.getUnitType(new War3ID(typeId));
						if (unitTypeData != null) {
							return IntegerJassValue.of(unitTypeData.getGoldCost());
						}
						return IntegerJassValue.ZERO;
					}
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						return IntegerJassValue.of(targetUnit.getUnitType().getGoldCost());
					}
					return IntegerJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitWoodCost",
				(arguments, globalScope, triggerScope) -> {
					if (arguments.get(0) instanceof IntegerJassValue) {
						// Something dumb happened here, there seems to be a SmashJass version of this
						// and a CommonAI version of this both
						final Integer typeId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
						final CUnitType unitTypeData = this.simulation.getUnitData()
								.getUnitType(new War3ID(typeId));
						if (unitTypeData != null) {
							return IntegerJassValue.of(unitTypeData.getLumberCost());
						}
						return IntegerJassValue.ZERO;
					}
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						return IntegerJassValue.of(targetUnit.getUnitType().getLumberCost());
					}
					return IntegerJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SendUnitBackToWork",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final ResourceType resourceType = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						return new HandleJassValue(resourcetypeType,
								targetUnit.backToWork(this.simulation, resourceType));
					}
					return resourcetypeType.getNullValue();
				});
		jassProgramVisitor.getJassNativeManager().createNative("StartSacrificingUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit factory = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CUnit toSacrifice = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final int resultUnitId = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					if (factory == null) {
						return null;
					}
					factory.queueSacrificingUnit(this.simulation, new War3ID(resultUnitId), toSacrifice);
					factory.notifyOrdersChanged();
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("StartTrainingUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit factory = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int resultUnitId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (factory == null) {
						return null;
					}
					factory.queueTrainingUnit(this.simulation, new War3ID(resultUnitId));
					factory.notifyOrdersChanged();
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ForceResetUnitCurrentAnimation",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					whichUnit.getUnitAnimationListener().forceResetCurrentAnimation();
					return null;
				});
	}

	private void registerLifeAndState() {
		jassProgramVisitor.getJassNativeManager().createNative("UnitDamageTarget",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CWidget target = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final double amount = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final boolean attack = arguments.get(3).visit(BooleanJassValueVisitor.getInstance());
					final boolean ranged = arguments.get(4).visit(BooleanJassValueVisitor.getInstance());
					final Object attackTypeValue = nullable(arguments, 5, ObjectJassValueVisitor.getInstance());
					if (attackTypeValue instanceof UnknownEnumHandle) {
						// 1.29 deals no damage with an attack type it has no constant for.
						return BooleanJassValue.FALSE;
					}
					CAttackType attackType = (CAttackType) attackTypeValue;
					final Object damageTypeValue = nullable(arguments, 6, ObjectJassValueVisitor.getInstance());
					final Object weaponTypeValue = nullable(arguments, 7, ObjectJassValueVisitor.getInstance());
					// 1.29 still deals the damage with an unknown damage type of 0 or more, but
					// none with a negative one or with an unknown weapon type.
					if ((weaponTypeValue instanceof UnknownEnumHandle) || ((damageTypeValue instanceof UnknownEnumHandle)
							&& (((UnknownEnumHandle) damageTypeValue).getHandleId() < 0))) {
						return BooleanJassValue.FALSE;
					}
					CDamageType damageType = damageTypeValue instanceof CDamageType ? (CDamageType) damageTypeValue
							: null;
					CWeaponSoundTypeJass weaponType = (CWeaponSoundTypeJass) weaponTypeValue;
					if (whichUnit != null) {
						if (target != null) {
							if (attackType == null) {
								attackType = CAttackType.UNKNOWN;
							}
							if (weaponType == null) {
								weaponType = CWeaponSoundTypeJass.WHOKNOWS;
							}
							if (damageType == null) {
								damageType = CDamageType.UNKNOWN;
							}
							target.damage(this.simulation, whichUnit,
									new CGenericDamageFlags(attack, ranged), attackType, damageType,
									weaponType.name(), (float) amount);
							return BooleanJassValue.TRUE;
						}
					}
					return BooleanJassValue.FALSE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitDamagePoint",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float delay = realArg(arguments, 1);
					final float radius = realArg(arguments, 2);
					final float x = realArg(arguments, 3);
					final float y = realArg(arguments, 4);
					final float amount = realArg(arguments, 5);
					final boolean attack = arguments.get(6).visit(BooleanJassValueVisitor.getInstance());
					final boolean ranged = arguments.get(7).visit(BooleanJassValueVisitor.getInstance());
					final Object attackTypeValue = nullable(arguments, 8, ObjectJassValueVisitor.getInstance());
					final Object damageTypeValue = nullable(arguments, 9, ObjectJassValueVisitor.getInstance());
					final Object weaponTypeValue = nullable(arguments, 10, ObjectJassValueVisitor.getInstance());
					if ((whichUnit == null) || (attackTypeValue instanceof UnknownEnumHandle)
							|| (weaponTypeValue instanceof UnknownEnumHandle) || ((damageTypeValue instanceof UnknownEnumHandle)
									&& (((UnknownEnumHandle) damageTypeValue).getHandleId() < 0))) {
						return BooleanJassValue.FALSE;
					}
					final CAttackType attackType = attackTypeValue == null ? CAttackType.UNKNOWN
							: (CAttackType) attackTypeValue;
					final CDamageType damageType = damageTypeValue instanceof CDamageType
							? (CDamageType) damageTypeValue : CDamageType.UNKNOWN;
					final CWeaponSoundTypeJass weaponType = weaponTypeValue == null ? CWeaponSoundTypeJass.WHOKNOWS
							: (CWeaponSoundTypeJass) weaponTypeValue;
					final CTimerDamagePoint damagePoint = new CTimerDamagePoint(whichUnit, x, y, radius, amount,
							attack, ranged, attackType, damageType, weaponType.name());
					if (delay > 0) {
						damagePoint.setTimeoutTime(delay);
						damagePoint.start(this.simulation);
					}
					else {
						damagePoint.damage(this.simulation);
					}
					return BooleanJassValue.TRUE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitState",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CUnitState whichUnitState = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final float value = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						if ((whichUnitState != null) && (inGame(whichUnit) != null)) {
							whichUnit.setUnitState(this.simulation, whichUnitState, value);
						}
					}
					else {
						// Some maps do this thousands of times: only the first one is a line, the rest a count in the report.
						final int known = DataErrors.size();
						DataErrors.record("script call", "SetUnitState null unit");
						if (DataErrors.size() > known) {
							Log.warn("got SetUnitState(null," + whichUnitState + "," + value
									+ ")  call (skipping because unit is null)");
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitState",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CUnitState whichUnitState = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if ((whichUnit == null) || (whichUnitState == null)) {
						return RealJassValue.ZERO;
					}
					return RealJassValue
							.of(whichUnit.getScriptUnitState(this.simulation, whichUnitState));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetWidgetLife",
				(arguments, globalScope, triggerScope) -> {
					final CWidget whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					if (whichWidget instanceof CUnit) {
						return new RealJassValue(((CUnit) whichWidget).getScriptLife(this.simulation));
					}
					return new RealJassValue(whichWidget == null ? 0 : whichWidget.getLife());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetWidgetLife",
				(arguments, globalScope, triggerScope) -> {
					final CWidget whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					if (whichWidget != null) {
						final float life = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
						if ((whichWidget instanceof CUnit) && ((CUnit) whichWidget).isDead()) {
							((CUnit) whichWidget).setDeadScriptLife(this.simulation, life);
						}
						else if (whichWidget instanceof CUnit) {
							// Measured on 1.29: a unit's life set above its maximum reads the maximum.
							whichWidget.setLife(this.simulation, Math.min(life, ((CUnit) whichWidget).getMaximumLife()));
						}
						else {
							whichWidget.setLife(this.simulation, life);
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitApplyTimedLife",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final int buffId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final float duration = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if ((whichUnit != null) && !whichUnit.isDead()) {
						for (final CAbility ability : new ArrayList<>(whichUnit.getAbilities())) {
							if (ability instanceof CBuffTimedLife) {
								((CBuffTimedLife) ability).markReplaced();
								whichUnit.remove(this.simulation, ability);
							}
						}
						// The original game counts these units as summoned (half experience when killed).
						whichUnit.addClassification(CUnitClassification.SUMMONED);
						whichUnit.add(this.simulation, new CBuffTimedLife(
								this.simulation.getHandleIdAllocator().createId(), new War3ID(buffId), duration,
								false, false));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitPauseTimedLife",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichUnit != null) {
						for (final CAbility ability : whichUnit.getAbilities()) {
							if (ability instanceof CBuffTimedLife) {
								((CBuffTimedLife) ability).setTimerPaused(flag);
							}
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitPaused",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && whichUnit.isPaused());
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitRemoveBuffs",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean removePositive = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final boolean removeNegative = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					// The plain form takes the buffs of either class and any kind, timed life and auras included.
					if (!removePositive && !removeNegative) {
						return null;
					}
					for (final CBuff buff : matchingBuffs(whichUnit, removePositive, removeNegative, false, false,
							true, true, false)) {
						// Measured on 1.29: a unit of Animate Dead does not outlive the buff.
						if ((buff instanceof CBuffTimedLife) && !whichUnit.isAnimatedCorpse()) {
							((CBuffTimedLife) buff).markReplaced();
						}
						whichUnit.removeByScript(this.simulation, buff);
					}
					// Measured on 1.29: stripping an illusion of its buffs ends it.
					if ((whichUnit != null) && whichUnit.isIllusion() && removePositive) {
						whichUnit.kill(this.simulation);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitRemoveBuffsEx",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					for (final CBuff buff : matchingBuffs(whichUnit, arguments, 1)) {
						// Measured on 1.29: a unit of Animate Dead does not outlive the buff.
						if ((buff instanceof CBuffTimedLife) && !whichUnit.isAnimatedCorpse()) {
							((CBuffTimedLife) buff).markReplaced();
						}
						whichUnit.removeByScript(this.simulation, buff);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitHasBuffsEx",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of(!matchingBuffs(whichUnit, arguments, 1).isEmpty());
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitCountBuffsEx",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return IntegerJassValue.of(matchingBuffs(whichUnit, arguments, 1).size());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitHidden",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance());
					if (unit == null) {
						return BooleanJassValue.FALSE;
					}
					if (unit.isRemovedFromGame()) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(unit.isHidden());
				});
		jassProgramVisitor.getJassNativeManager().createNative("PauseUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (unit != null) {
						final boolean wasPaused = unit.isPaused();
						unit.pauseByScript(flag, this.simulation);
						if (flag && !wasPaused) {
							unit.firePauseOrderEvents(this.simulation);
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitInvulnerable",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setInvulnerable(this.simulation, flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitExploded",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setExplodesOnDeath(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitAddDefenseBonus",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final Double defenseAmount = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					if (targetUnit != null) {
						targetUnit.setTemporaryDefenseBonus(
								targetUnit.getTemporaryDefenseBonus() + defenseAmount.floatValue());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitSetTemporaryDefenseBonus",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final Double defenseAmount = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					if (targetUnit != null) {
						targetUnit.setTemporaryDefenseBonus(defenseAmount.floatValue());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitGetTemporaryDefenseBonus",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit == null) {
						return RealJassValue.ZERO;
					}
					return RealJassValue.of(targetUnit.getTemporaryDefenseBonus());
				});
		final JassFunction getUnitArmor = (arguments, globalScope, triggerScope) -> {
			final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
			if (targetUnit == null) {
				return RealJassValue.ZERO;
			}
			return RealJassValue.of(targetUnit.getDefense());
		};
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitDefense", getUnitArmor);
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetUnitArmor", getUnitArmor);
		jassProgramVisitor.getJassNativeManager().createNative("HealUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float amount = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (targetUnit != null) {
						targetUnit.heal(this.simulation, amount);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitAlive",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						return BooleanJassValue.of(!targetUnit.isDead());
					}
					return BooleanJassValue.FALSE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("WidgetAlive",
				(arguments, globalScope, triggerScope) -> {
					final CWidget targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						return BooleanJassValue.of(!targetUnit.isDead());
					}
					return BooleanJassValue.FALSE;
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzUnitIsAlive",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of((whichUnit != null) && !whichUnit.isDead());
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzUnitHeal",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float life = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if ((whichUnit == null) || whichUnit.isDead()) {
						return RealJassValue.ZERO;
					}
					final float before = whichUnit.getLife();
					whichUnit.heal(this.simulation, life);
					return RealJassValue.of(whichUnit.getLife() - before);
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitExplodeOnDeathBuffId",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int buffId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setExplodesOnDeathBuffId(new War3ID(buffId));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnsetUnitExplodeOnDeathBuffId",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setExplodesOnDeathBuffId(null);
					}
					return null;
				});
	}

	private void registerCreation() {
		final HandleJassType unitType = type("unit");

		final JassFunction createUnitFxn = (arguments, globalScope, triggerScope) -> {
			final CPlayer player = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
			final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
			final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
			final double facing = arguments.get(4).visit(RealJassValueVisitor.getInstance());
			if (player == null) {
				return unitType.getNullValue();
			}
			final War3ID rawcodeId = new War3ID(rawcode);
			final CUnit newUnit = this.simulation.createUnitByScript(rawcodeId, player.getId(),
					(float) x, (float) y, (float) facing);
			CComputerWorkers.onScriptUnitGiven(this.simulation, newUnit);
			return new HandleJassValue(unitType, newUnit);
		};
		jassProgramVisitor.getJassNativeManager().createNative("CreateUnit", createUnitFxn);
		unitType.setConstructorNative(new HandleJassTypeConstructor("CreateUnit"));
		jassProgramVisitor.getJassNativeManager().createNative("PlaceRandomUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnitPool pool = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CPlayer player = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final float x = realArg(arguments, 2);
					final float y = realArg(arguments, 3);
					final float facing = realArg(arguments, 4);
					if ((pool == null) || (player == null)) {
						return unitType.getNullValue();
					}
					final War3ID picked = pool.pick(this.simulation.getSeededRandom());
					if (picked == null) {
						return unitType.getNullValue();
					}
					final CUnit newUnit = this.simulation.createUnitByScript(picked, player.getId(), x, y, facing);
					CComputerWorkers.onScriptUnitGiven(this.simulation, newUnit);
					return new HandleJassValue(unitType, newUnit);
				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateUnitByName",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer player = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String legacyName = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double facing = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					if (player == null) {
						return unitType.getNullValue();
					}
					final CUnitType unitTypeByJassLegacyName = this.simulation.getUnitData()
							.getUnitTypeByJassLegacyName(legacyName);
					if (unitTypeByJassLegacyName == null) {
						return unitType.getNullValue();
					}
					final CUnit newUnit = this.simulation.createUnitByScript(
							unitTypeByJassLegacyName.getTypeId(), player.getId(), (float) x, (float) y,
							(float) facing);
					CComputerWorkers.onScriptUnitGiven(this.simulation, newUnit);
					return new HandleJassValue(unitType, newUnit);
				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateUnitAtLoc",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer player = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final AbilityPointTarget whichLocation = nullable(arguments, 2,
							ObjectJassValueVisitor.getInstance());
					final float facing = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (player == null) {
						return unitType.getNullValue();
					}
					final War3ID rawcodeId = new War3ID(rawcode);
					final float x = whichLocation == null ? 0 : (float) whichLocation.x;
					final float y = whichLocation == null ? 0 : (float) whichLocation.y;
					final CUnit newUnit = this.simulation.createUnitByScript(rawcodeId,
							player.getId(), x, y, facing);
					CComputerWorkers.onScriptUnitGiven(this.simulation, newUnit);
					return new HandleJassValue(unitType, newUnit);
				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateUnitAtLocByName",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer player = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String legacyName = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					final AbilityPointTarget whichLocation = nullable(arguments, 2,
							ObjectJassValueVisitor.getInstance());
					final float facing = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (player == null) {
						return unitType.getNullValue();
					}
					final CUnitType unitTypeByJassLegacyName = this.simulation.getUnitData()
							.getUnitTypeByJassLegacyName(legacyName);
					if (unitTypeByJassLegacyName == null) {
						return unitType.getNullValue();
					}
					final float x = whichLocation == null ? 0 : (float) whichLocation.x;
					final float y = whichLocation == null ? 0 : (float) whichLocation.y;
					final CUnit newUnit = this.simulation
							.createUnitByScript(unitTypeByJassLegacyName.getTypeId(), player.getId(), x, y, facing);
					CComputerWorkers.onScriptUnitGiven(this.simulation, newUnit);
					return new HandleJassValue(unitType, newUnit);
				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateCorpse",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer player = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double facing = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					if (player == null) {
						return unitType.getNullValue();
					}
					final War3ID rawcodeId = new War3ID(rawcode);
					final CUnit newUnit = this.simulation.createCorpse(rawcodeId, player.getId(), (float) x, (float) y,
							(float) facing);
					return new HandleJassValue(unitType, newUnit);
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzCreateUnitWithSkin",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer player = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (player == null) {
						return unitType.getNullValue();
					}
					final int rawcode = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double facing = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					final int skinId = arguments.get(5).visit(IntegerJassValueVisitor.getInstance());
					final War3ID rawcodeId = new War3ID(rawcode);
					final CUnit newUnit = this.simulation.createUnitByScript(rawcodeId,
							player.getId(), (float) x, (float) y, (float) facing);
					if ((newUnit != null) && (skinId != rawcode)) {
						// As BlzSetUnitSkin does: the unit keeps its type, the skin's unit type gives the drawn model
						final War3ID skin = new War3ID(skinId);
						newUnit.setScriptSkinId(skin);
						if (this.simulation.getUnitData().getUnitType(skin) != null) {
							this.simulation.getSimulationRenderController().unitUpdatedType(newUnit, skin, true);
							this.simulation.redrawUnitColor(newUnit);
						}
					}
					CComputerWorkers.onScriptUnitGiven(this.simulation, newUnit);
					return new HandleJassValue(unitType, newUnit);
				});
		jassProgramVisitor.getJassNativeManager().createNative("KillUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichUnit != null) {
						whichUnit.kill(this.simulation);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						// A channel in progress ends as interrupted, as on death, so what it made
						// (locusts, a blizzard's waves) does not outlive the removed caster.
						if (!whichUnit.isDead()) {
							whichUnit.beginBehavior(this.simulation, whichUnit.getStopBehavior(), true);
						}
						if (!whichUnit.isDead() && !whichUnit.isRemovalPending() && !whichUnit.isRemovedFromGame()
								&& !whichUnit.isConstructing()
								&& (whichUnit.getOverlayedGoldMineData() instanceof CAbilityBlightedGoldMine)) {
							((CAbilityBlightedGoldMine) whichUnit.getOverlayedGoldMineData())
									.removeWithParentMine(this.simulation);
						}
						this.simulation.removeUnit(whichUnit);
						if (whichUnit.getInventoryData() != null) {
							whichUnit.getInventoryData().removeItemsWithUnit(this.simulation, whichUnit);
						}
						meleeUI.removedUnit(whichUnit);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ShowUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean show = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setHiddenByScript(!show);
						if (!show) {
							this.simulation.unitHiddenByScript(whichUnit);
							meleeUI.hiddenByScript(whichUnit);
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ResurrectUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if ((targetUnit != null) && targetUnit.isDead()) {
						targetUnit.resurrect(this.simulation);
					}
					return null;
				});
	}

	private void registerPositionAndMovement() {
		final HandleJassType unitType = type("unit");
		final HandleJassType destructableType = type("destructable");
		final HandleJassType locationType = type("location");

		jassProgramVisitor.getJassNativeManager().createNative("SetUnitX",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float positionX = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setRegionEventsDeferred(true);
						CUnitScriptPlacement.setX(whichUnit, positionX, this.simulation);
						whichUnit.setRegionEventsDeferred(false);
						this.simulation.unitRepositioned(whichUnit);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitY",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float positionX = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setRegionEventsDeferred(true);
						CUnitScriptPlacement.setY(whichUnit, positionX, this.simulation);
						whichUnit.setRegionEventsDeferred(false);
						this.simulation.unitRepositioned(whichUnit);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitPosition",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final double positionX = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final double positionY = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					if (whichUnit != null) {
						CUnitScriptPlacement.endOrder(whichUnit, this.simulation);
						whichUnit.setRegionEventsDeferred(true);
						CUnitScriptPlacement.place(whichUnit, (float) positionX, (float) positionY, this.simulation);
						whichUnit.setRegionEventsDeferred(false);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitPositionLoc",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final AbilityPointTarget positionLoc = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (positionLoc == null) {
						return null;
					}
					if (whichUnit != null) {
						CUnitScriptPlacement.endOrder(whichUnit, this.simulation);
						whichUnit.setRegionEventsDeferred(true);
						CUnitScriptPlacement.place(whichUnit, positionLoc.x, positionLoc.y, this.simulation);
						whichUnit.setRegionEventsDeferred(false);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitFacing",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final double facing = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					if (whichUnit != null) {
						// Script timers run before the units in a step: the drawn turn ticks that already passed must
						// still follow the old heading.
						this.simulation.setUnitFacingTimed(whichUnit, (float) facing, 0);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitFacingTimed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final double facing = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final double duration = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					if (whichUnit != null) {
						this.simulation.setUnitFacingTimed(whichUnit, (float) facing, (float) duration);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitMoveSpeed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final double newSpeed = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setSpeed((float) newSpeed);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitFlyHeight",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float newHeight = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float rate = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						this.simulation.setUnitFlyHeight(whichUnit, newHeight, rate);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitTurnSpeed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float newSpeed = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setTurnRate(newSpeed);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitPropWindow",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float newAngle = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setPropWindow(newAngle);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAcquireRange",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final double range = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					// The original game ignores a range of 50 or less (measured); the unit keeps the range it had.
					// A ghost without a weapon (measured on a Shade) goes for nobody after such a call all the same.
					if (unit != null) {
						if (range > 50) {
							unit.setAcquisitionRange((float) range);
						}
						unit.setGhostApproachOff(range <= 50);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitAcquireRange",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getAcquisitionRange());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitTurnSpeed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getTurnRate());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitPropWindow",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getPropWindow());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitFlyHeight",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (unit != null) {
						return RealJassValue.of(this.simulation.getFlyHeightGoal(unit));
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitDefaultAcquireRange",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getUnitType().getDefaultAcquisitionRange());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitDefaultTurnSpeed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getUnitType().getTurnRate());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitDefaultPropWindow",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getUnitType().getPropWindow());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitDefaultFlyHeight",
				(arguments, globalScope, triggerScope) -> {
					final CUnit unit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (unit != null) {
						return RealJassValue.of(unit.getUnitType().getDefaultFlyingHeight());
					}
					return RealJassValue.ZERO;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitFacing",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					return RealJassValue.of(whichUnit != null ? whichUnit.getDrawnFacing(simulation) : 0.0);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitMoveSpeed",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					// A unit type without a move speed, such as a Farm, a burrowed unit or a stone form, reads 0 and not the
					// least speed there is, and so does a stunned unit or one held by roots; a rooted Ancient keeps its own speed.
					// Measured on 1.29: a unit a Tornado spins reads its speed as before.
					return RealJassValue.of((whichUnit != null) && !(whichUnit.isStunnedBySpell()
							&& !CAbilityTornadoSpin.isSpun(whichUnit))
							&& !CAbilityEntanglingRoots.isRooted(whichUnit)
							&& ((whichUnit.getUnitType().getSpeed() > 0)
									|| (!whichUnit.isBuilding() && (whichUnit.getBaseSpeed() > 0)))
									? whichUnit.getSpeed()
									: 0.0);
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitInRange",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CUnit otherUnit = inGame(nullable(arguments, 1, ObjectJassValueVisitor.<CUnit>getInstance()));
					final Double distance = arguments.get(2).visit(RealJassValueVisitor.getInstance());

					// Measured on 1.29: the collision sizes of both units count, not only the first one's.
					if ((whichUnit != null) && (otherUnit != null) && (distance != null)
							&& ((scriptDistance(whichUnit, getScriptX(otherUnit), getScriptY(otherUnit))
									- otherUnit.getUnitType().getCollisionSize()) <= distance)) {
						return new BooleanJassValue(true);
					}

					return JassType.BOOLEAN.getNullValue();
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitInRangeXY",
				(arguments, globalScope, triggerScope) -> {
					// Measured on 1.29: a removed unit is in range of nothing.
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final Double x = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final Double y = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final Double distance = arguments.get(3).visit(RealJassValueVisitor.getInstance());

					if ((whichUnit != null) && (x != null) && (y != null) && (distance != null)
							&& (scriptDistance(whichUnit, x, y) <= distance)) {
						return new BooleanJassValue(true);
					}

					return JassType.BOOLEAN.getNullValue();
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitInRangeLoc",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final AbilityPointTarget whichLocation = nullable(arguments, 1,
							ObjectJassValueVisitor.getInstance());
					final Double distance = arguments.get(2).visit(RealJassValueVisitor.getInstance());

					if ((whichUnit != null) && (whichLocation != null) && (distance != null)
							&& (scriptDistance(whichUnit, whichLocation.x, whichLocation.y) <= distance)) {
						return new BooleanJassValue(true);
					}

					return JassType.BOOLEAN.getNullValue();
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetWidgetX",
				(arguments, globalScope, triggerScope) -> {
					final CWidget whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					return RealJassValue.of(whichWidget == null ? 0 : getScriptX(whichWidget));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetWidgetY",
				(arguments, globalScope, triggerScope) -> {
					final CWidget whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.getInstance()));
					return RealJassValue.of(whichWidget == null ? 0 : getScriptY(whichWidget));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitX",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					return RealJassValue.of(whichWidget == null ? 0 : getScriptX(whichWidget));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitY",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					return RealJassValue.of(whichWidget == null ? 0 : getScriptY(whichWidget));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitLoc",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichWidget = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichWidget == null) {
						return new HandleJassValue(locationType,
								new LocationJass(0, 0, this.simulation.getHandleIdAllocator().createHandleId()));
					}
					return new HandleJassValue(locationType, new LocationJass(getScriptX(whichWidget),
							getScriptY(whichWidget), this.simulation.getHandleIdAllocator().createHandleId()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzSetUnitFacingEx",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final double facing = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					whichUnit.setFacingAndDrawnFacing((float) facing);
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if (renderPeer != null) {
							renderPeer.setFacing((float) facing);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveGuardPosition",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.removeGuardPosition();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("RecycleGuardPosition",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						whichUnit.setGuardPosition(whichUnit.getX(), whichUnit.getY());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitCreepGuard",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean creepGuard = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (whichUnit != null) {
						if (creepGuard) {
							whichUnit.setGuardPosition(whichUnit.getX(), whichUnit.getY());
						}
						else {
							whichUnit.removeGuardPosition();
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitRallyPoint",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					float x, y;
					if (whichUnit != null) {
						final AbilityTarget rallyPoint = whichUnit.getRallyPoint();
						if (rallyPoint != null) {
							x = rallyPoint.getX();
							y = rallyPoint.getY();
						}
						else {
							x = y = 0;
						}
					}
					else {
						x = y = 0;
					}
					return new HandleJassValue(locationType,
							new LocationJass(x, y, this.simulation.getHandleIdAllocator().createHandleId()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitRallyUnit",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					HandleJassValue rallyUnit;
					if (whichUnit != null) {
						final AbilityTarget rallyPoint = whichUnit.getRallyPoint();
						if (rallyPoint != null) {
							rallyUnit = rallyPoint.visit(new AbilityTargetVisitor<HandleJassValue>() {
								@Override
								public HandleJassValue accept(final AbilityPointTarget target) {
									return unitType.getNullValue();
								}

								@Override
								public HandleJassValue accept(final CUnit target) {
									return new HandleJassValue(unitType, target);
								}

								@Override
								public HandleJassValue accept(final CDestructable target) {
									return unitType.getNullValue();
								}

								@Override
								public HandleJassValue accept(final CItem target) {
									return unitType.getNullValue();
								}
							});
						}
						else {
							rallyUnit = unitType.getNullValue();
						}
					}
					else {
						rallyUnit = unitType.getNullValue();
					}
					return rallyUnit;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitRallyDestructable",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					HandleJassValue rallyDest;
					if (whichUnit != null) {
						final AbilityTarget rallyPoint = whichUnit.getRallyPoint();
						if (rallyPoint != null) {
							rallyDest = rallyPoint.visit(new AbilityTargetVisitor<HandleJassValue>() {
								@Override
								public HandleJassValue accept(final AbilityPointTarget target) {
									return destructableType.getNullValue();
								}

								@Override
								public HandleJassValue accept(final CUnit target) {
									return destructableType.getNullValue();
								}

								@Override
								public HandleJassValue accept(final CDestructable target) {
									return new HandleJassValue(destructableType, target);
								}

								@Override
								public HandleJassValue accept(final CItem target) {
									return destructableType.getNullValue();
								}
							});
						}
						else {
							rallyDest = destructableType.getNullValue();
						}
					}
					else {
						rallyDest = destructableType.getNullValue();
					}
					return rallyDest;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitCurrentOrder",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					int orderId;
					if ((whichUnit != null) && (whichUnit.getEventOrderId() != 0)) {
						// 1.29: the cancel events of a queue item see the cancel order as the structure's order.
						orderId = whichUnit.getEventOrderId();
					}
					else if ((whichUnit != null) && whichUnit.isBuilding()
							&& !isRootingOrder(whichUnit.getCurrentOrder()) && !isOrderedTowerAttack(whichUnit)) {
						// 1.29: a structure reads 0, whatever it trains or builds, and when it attacks on its own; an
						// ancient that is uprooting or rooting still reads that order, and a tower attacking on an
						// attack order reads it.
						orderId = 0;
					}
					else if ((whichUnit != null) && whichUnit.isPaused() && whichUnit.isHidden()
							&& isInEntangledMine(whichUnit)) {
						// 1.29: a Wisp inside the Entangled Gold Mine still reads harvest.
						orderId = OrderIds.harvest;
					}
					else if ((whichUnit != null) && whichUnit.isPaused() && whichUnit.isHidden() && isLoaded(whichUnit)) {
						// 1.29: a unit inside a transport has no order.
						orderId = 0;
					}
					else if ((whichUnit != null) && ((whichUnit.isPaused() && !whichUnit.isChannelOrdersLocked())
							|| whichUnit.isStunnedBySpell())) {
						// 1.29: a paused or stunned unit reads stunned; one held in a channel that refuses other orders
						// goes on with it through a pause.
						orderId = OrderIds.stunned;
					}
					else if ((whichUnit != null) && (whichUnit.getCurrentBehavior() instanceof CBehaviorHarvest)
							&& !whichUnit.getCurrentBehavior().interruptable()
							&& (whichUnit.getOrderQueue().peek() != null)
							&& (whichUnit.getOrderQueue().peek().getOrderId() == OrderIds.stop)) {
						// 1.29: a stop given to a worker inside the mine reads 0 at once.
						orderId = 0;
					}
					else if ((whichUnit != null) && whichUnit.isOnUnseenRallyOrder()) {
						// 1.29: the events of the end of its training see a new unit without an order, though the rally
						// order has been given.
						orderId = 0;
					}
					else if ((whichUnit != null) && whichUnit.isWalkingToPost()) {
												orderId = OrderIds.move;
					}
					else if ((whichUnit != null) && (whichUnit.getCurrentOrder() != null)) {
						orderId = whichUnit.reportedOrderId(whichUnit.getCurrentOrder().getOrderId());
						// 1.29: hold position reads 0, also while it attacks, and so does the
						// ambush (Shadowmeld) state; patrol
						// reads 851991; a Peasant raising its building reads repair. Stop reads 0 also when it was
						// given through a group order, and an order on a target that a script removed reads 0 at once.
						if ((orderId == OrderIds.holdposition) || (orderId == OrderIds.ambush)
								|| (orderId == OrderIds.stop) || isOrderTargetRemoved(whichUnit.getCurrentOrder())) {
							orderId = 0;
						}
						else if (orderId == OrderIds.patrol) {
							orderId = OrderIds._instant1;
						}
						else {
							final CBehavior behavior = whichUnit.getCurrentBehavior();
							if ((behavior != null) && (behavior.getHighlightOrderId() == OrderIds.repair)) {
								orderId = OrderIds.repair;
							}
							// Measured on 1.29: a unit given smart on its transport reads board while it waits for it,
							// and smart while it walks to meet it.
							else if ((behavior != null) && (orderId == OrderIds.smart)
									&& !(behavior instanceof CBehaviorMove)
									&& (behavior.getHighlightOrderId() == OrderIds.board)) {
								orderId = OrderIds.board;
							}
							// Measured on 1.29: a harvesting worker carrying its load back reads resumeharvesting.
							else if ((behavior != null) && (orderId == OrderIds.harvest)
									&& (behavior.getHighlightOrderId() == OrderIds.returnresources)) {
								orderId = OrderIds.resumeharvesting;
							}
						}
					}
					else if ((whichUnit != null) && whichUnit.isGoingForFarStructure()) {
						orderId = OrderIds.attack;
					}
					else {
						orderId = 0;
					}
					return IntegerJassValue.of(orderId);
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitMovementTypeNoCollision",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (targetUnit != null) {
						targetUnit.setNoCollisionMovementType(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsUnitMovementDisabled",
				(arguments, globalScope, triggerScope) -> {
					final CUnit targetUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (targetUnit != null) {
						return BooleanJassValue.of(targetUnit.isMovementDisabled());
					}
					return BooleanJassValue.FALSE;
				});
	}

	/** Where a script sees the widget: a walking unit is still on its way to the place its last step ends at. */
	private float getScriptX(final CWidget widget) {
		return widget instanceof CUnit ? widget.getX() - ((CUnit) widget).getStepRestX(this.simulation) : widget.getX();
	}

	private float getScriptY(final CWidget widget) {
		return widget instanceof CUnit ? widget.getY() - ((CUnit) widget).getStepRestY(this.simulation) : widget.getY();
	}

	private double scriptDistance(final CUnit unit, final double x, final double y) {
		return unit.distance(x + unit.getStepRestX(this.simulation), y + unit.getStepRestY(this.simulation));
	}

	private boolean isOrderTargetRemoved(final COrder order) {
		if (!(order instanceof COrderTargetWidget)) {
			return false;
		}
		final CWidget target = ((COrderTargetWidget) order).getTarget(this.simulation);
		return (target == null) || ((target instanceof CUnit) && (((CUnit) target).isRemovedFromGame()
				|| this.simulation.isRemovalPending((CUnit) target)));
	}

	private static boolean isOrderedTowerAttack(final CUnit unit) {
		final COrder order = unit.getCurrentOrder();
		return (order != null) && (unit.getCurrentBehavior() instanceof CBehaviorAttack)
				&& ((order.getOrderId() == OrderIds.attack) || (order.getOrderId() == OrderIds.smart));
	}

	private static boolean isRootingOrder(final COrder order) {
		return (order != null) && ((order.getOrderId() == OrderIds.root) || (order.getOrderId() == OrderIds.unroot));
	}

	private void registerAppearance() {
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitColor",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final Object whichPlayerColor = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if ((whichUnit != null) && (whichPlayerColor instanceof CPlayerColor)) {
						war3MapViewer.simulation.setUnitTeamColor(whichUnit, ((CPlayerColor) whichPlayerColor).ordinal());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitScale",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float scaleX = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float scaleY = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float scaleZ = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setScalingOverride(scaleX);
					}
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if (renderPeer != null) {
							renderPeer.instance.setUniformScale(scaleX);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitTimeScale",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float timeScale = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setScriptTimeScale(timeScale);
					}
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if (renderPeer != null) {
							renderPeer.setScriptTimeScale(timeScale);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitBlendTime",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float blendTime = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (whichUnit != null) {
						whichUnit.setScriptBlendTime(blendTime);
					}
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if (renderPeer != null) {
							renderPeer.instance.setBlendTime(blendTime);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitVertexColor",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int red = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int green = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final int blue = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
					final int alpha = arguments.get(4).visit(IntegerJassValueVisitor.getInstance());
					if (whichUnit != null) {
						war3MapViewer.simulation.setUnitScriptColor(whichUnit, red / 255f, green / 255f,
								blue / 255f, alpha / 255f);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("QueueUnitAnimation",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String whichAnimation = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if ((renderPeer != null) && (whichAnimation != null)) {
							renderPeer.queueAnimation(whichAnimation);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAnimation",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String whichAnimation = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if ((renderPeer != null) && (whichAnimation != null)) {
							renderPeer.playAnimation(whichAnimation);
						}
					});
					if (whichUnit != null) {
						whichUnit.holdScriptAnimation();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ResetUnitAnimation",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit != null) {
						render.post(RenderSide.WORLD, () -> {
							final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
							if (renderPeer != null) {
								renderPeer.resetAnimation();
							}
						});
					}
					if (whichUnit != null) {
						whichUnit.releaseScriptAnimation();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAnimationByIndex",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int whichAnimation = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if (renderPeer != null) {
							renderPeer.playAnimation(whichAnimation);
						}
					});
					if (whichUnit != null) {
						whichUnit.holdScriptAnimation();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAnimationWithRarity",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String whichAnimation = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					final CRarityControl rarityControl = nullable(arguments, 2,
							ObjectJassValueVisitor.getInstance());
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if ((renderPeer != null) && (whichAnimation != null)) {
							renderPeer.playAnimationWithRarity(whichAnimation, rarityControl);
						}
					});
					if (whichUnit != null) {
						whichUnit.holdScriptAnimation();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddUnitAnimationProperties",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String animProperties = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					final boolean add = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					if ((whichUnit != null) && (animProperties != null)) {
						whichUnit.recordScriptAnimationProperties(animProperties, add);
					}
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if ((renderPeer != null) && (animProperties != null)) {
							renderPeer.addAnimationProperties(animProperties, add);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitLookAt",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final String boneNameString = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					final CUnit lookAtTarget = arguments.get(2).visit(ObjectJassValueVisitor.getInstance());
					final float offsetX = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float offsetY = arguments.get(4).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float offsetZ = arguments.get(5).visit(RealJassValueVisitor.getInstance()).floatValue();
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						final RenderUnit renderPeerTarget = war3MapViewer.getRenderPeer(lookAtTarget);
						if ((renderPeer != null) && (renderPeerTarget != null)) {
							renderPeer.lockTargetFacing(boneNameString, renderPeerTarget, offsetX, offsetY, offsetZ);
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ResetUnitLookAt",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					render.post(RenderSide.WORLD, () -> {
						final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
						if (renderPeer != null) {
							renderPeer.resetLookAt();
						}
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAnimationByTag",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final boolean force = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final PrimaryTag animationName = nullable(arguments, 2, ObjectJassValueVisitor.getInstance());
					final EnumSetHandle<SecondaryTag> secondaryAnimationTags = nullable(arguments, 3,
							ObjectJassValueVisitor.getInstance());
					if (secondaryAnimationTags == null) {
						return null;
					}
					final float speedRatio = arguments.get(4).visit(RealJassValueVisitor.getInstance())
							.floatValue();
					final boolean allowRarityVariations = arguments.get(5)
							.visit(BooleanJassValueVisitor.getInstance());
					whichUnit.getUnitAnimationListener().playAnimation(force, animationName,
							secondaryAnimationTags.getEnumSet(), speedRatio, allowRarityVariations);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAnimationByTagWithDuration",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final boolean force = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final PrimaryTag animationName = nullable(arguments, 2, ObjectJassValueVisitor.getInstance());
					final EnumSetHandle<SecondaryTag> secondaryAnimationTags = nullable(arguments, 3,
							ObjectJassValueVisitor.getInstance());
					if (secondaryAnimationTags == null) {
						return null;
					}
					final float duration = arguments.get(4).visit(RealJassValueVisitor.getInstance()).floatValue();
					final boolean allowRarityVariations = arguments.get(5)
							.visit(BooleanJassValueVisitor.getInstance());
					whichUnit.getUnitAnimationListener().playAnimationWithDuration(force, animationName,
							secondaryAnimationTags.getEnumSet(), duration, allowRarityVariations);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetUnitAnimationToWalk",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final boolean force = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final float currentMovementSpeed = arguments.get(2).visit(RealJassValueVisitor.getInstance())
							.floatValue();
					final boolean allowRarityVariations = arguments.get(3)
							.visit(BooleanJassValueVisitor.getInstance());
					whichUnit.getUnitAnimationListener().playWalkAnimation(force, currentMovementSpeed,
							allowRarityVariations);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("QueueUnitAnimationByTag",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return null;
					}
					final PrimaryTag animationName = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final EnumSetHandle<SecondaryTag> secondaryAnimationTags = nullable(arguments, 2,
							ObjectJassValueVisitor.getInstance());
					if (secondaryAnimationTags == null) {
						return null;
					}
					final boolean allowRarityVariations = arguments.get(3)
							.visit(BooleanJassValueVisitor.getInstance());
					whichUnit.getUnitAnimationListener().queueAnimation(animationName,
							secondaryAnimationTags.getEnumSet(), allowRarityVariations);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddUnitAnimationSecondaryTag",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final SecondaryTag whichTag = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of(whichUnit.getUnitAnimationListener().addSecondaryTag(whichTag));
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveUnitAnimationSecondaryTag",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return BooleanJassValue.FALSE;
					}
					final SecondaryTag whichTag = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return BooleanJassValue.of(whichUnit.getUnitAnimationListener().removeSecondaryTag(whichTag));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitCastPoint",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return RealJassValue.ZERO;
					}
					return RealJassValue.of(whichUnit.getCastPoint());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitCastBackswingPoint",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (whichUnit == null) {
						return RealJassValue.ZERO;
					}
					return RealJassValue.of(whichUnit.getCastBackswingPoint());
				});
	}

	private boolean isUnseenAfterCreation(final CUnit unit, final CPlayer player) {
		if (unit.getPlayerIndex() == player.getId()) {
			return false;
		}
		final CAbilityShadowmeld shadowmeld = unit.getFirstAbilityOfType(CAbilityShadowmeld.class);
		return (shadowmeld != null) && shadowmeld.isUnseenAfterCreation(this.simulation);
	}

	/** The classifications a script can add or take away; every other unit type is left alone and reads false. */
	private static boolean scriptEditableUnitType(final CUnitTypeJass whichType) {
		switch (whichType) {
		case GIANT:
		case SUMMONED:
		case UNDEAD:
		case MECHANICAL:
		case PEON:
		case SAPPER:
		case TOWNHALL:
		case ANCIENT:
		case TAUREN:
			return true;
		default:
			return false;
		}
	}

	private boolean isInEntangledMine(final CUnit unit) {
		for (final CUnit transport : this.simulation.viewUnitsIncludingNew()) {
			if ((transport.getCargoData() != null) && transport.getCargoData().contains(unit)) {
				return transport.getFirstAbilityOfType(CAbilityEntangledMine.class) != null;
			}
		}
		return false;
	}

	private boolean isLoaded(final CUnit unit) {
		for (final CUnit transport : this.simulation.viewUnitsIncludingNew()) {
			if ((transport.getCargoData() != null) && transport.getCargoData().contains(unit)) {
				return true;
			}
		}
		return false;
	}

	private static List<CBuff> matchingBuffs(final CUnit unit, final List<JassValue> arguments, final int first) {
		final boolean[] flags = new boolean[7];
		for (int i = 0; i < flags.length; i++) {
			flags[i] = arguments.get(first + i).visit(BooleanJassValueVisitor.getInstance());
		}
		return matchingBuffs(unit, flags[0], flags[1], flags[2], flags[3], flags[4], flags[5], flags[6]);
	}

	/**
	 * Measured on 1.29: asking for neither polarity, or neither magic nor physical, takes every one of them; auras and
	 * timed life are counted only when asked for, and neither goes away on its own to a dispel (autoDispel).
	 */
	private static List<CBuff> matchingBuffs(final CUnit unit, final boolean positive, final boolean negative,
			final boolean magic, final boolean physical, final boolean timedLife, final boolean aura,
			final boolean autoDispel) {
		final List<CBuff> buffs = new ArrayList<>();
		if (unit == null) {
			return buffs;
		}
		for (final CAbility ability : unit.getAbilities()) {
			if (!(ability instanceof CBuff)) {
				continue;
			}
			final CBuff buff = (CBuff) ability;
			final boolean polarityOk = (!positive && !negative) || (buff.isPositive() ? positive : negative);
			final boolean typeOk = (!magic || buff.isCountedAsMagic()) && (!physical || buff.isPhysical());
			if (polarityOk && typeOk && (timedLife || !buff.isTimedLifeBar()) && (aura || !buff.isAura())
					&& (!autoDispel || (buff.isAutoDispelled() && !buff.isAura() && !buff.isTimedLifeBar()))) {
				buffs.add(buff);
			}
		}
		return buffs;
	}
}
