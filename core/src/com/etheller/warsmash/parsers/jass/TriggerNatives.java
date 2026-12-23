package com.etheller.warsmash.parsers.jass;

import java.util.function.Supplier;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.CodeJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprAnd;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprCondition;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprNot;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprOr;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.parsers.jass.triggers.TriggerAction;
import com.etheller.warsmash.parsers.jass.triggers.TriggerCondition;
import com.etheller.warsmash.parsers.jass.triggers.TriggerEventHandle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerEnter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerLeave;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerExpireTriggerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJassBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerNativeEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.CVariableEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/**
 * Trigger natives: event registration, evaluation, waits and event responses.
 */
final class TriggerNatives extends CommonNatives {
	TriggerNatives(final CommonEnvironment environment) {
		super(environment);
	}

	@Override
	void register() {
		registerEvents();
		registerEventResponses();
	}

	private void registerEvents() {
		final HandleJassType eventType = type("event");
		final HandleJassType triggerType = type("trigger");
		final HandleJassType triggerconditionType = type("triggercondition");
		final HandleJassType triggeractionType = type("triggeraction");
		final HandleJassType boolexprType = type("boolexpr");
		final HandleJassType conditionfuncType = type("conditionfunc");
		final HandleJassType filterfuncType = type("filterfunc");
		final HandleJassType eventidType = type("eventid");

		// ============================================================================
		// Native trigger interface
		//
		setupTriggerAPI(jassProgramVisitor, triggerType, triggeractionType, triggerconditionType, boolexprType,
				conditionfuncType, filterfuncType, eventidType, this.simulation::getHandleIdAllocator);
		// ============================================================================
		// Trigger Game Event API
		// ============================================================================
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterVariableEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final String varName = arguments.get(1).visit(StringJassValueVisitor.getInstance());
					// The original ends the game on a null variable name; here the event is not made.
					if (varName == null) {
						return eventType.getNullValue();
					}
					final CLimitOp limitOp = arguments.get(2).visit(ObjectJassValueVisitor.<CLimitOp>getInstance());
					// Without a comparison there is no event, as for the states of the game and of a player.
					if (limitOp == null) {
						return eventType.getNullValue();
					}
					final Double limitval = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final RemovableTriggerEvent event = globalScope.registerVariableEvent(varName,
							new CVariableEvent(trigger, limitOp, limitval.doubleValue()));
					return newEvent(eventType, event);
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterTimerEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final Double timeout = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final Boolean periodic = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					final CTimerNativeEvent timer = new CTimerNativeEvent(globalScope, trigger);
					timer.setRepeats(periodic.booleanValue());
					timer.setTimeoutTime(timeout.floatValue());
					timer.start(this.simulation);
					return newEvent(eventType, new TimerEventRegistration(this.environment, trigger, timer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterTimerExpireEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final CTimerJassBase timer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (timer == null) {
						return eventType.getNullValue();
					}
					timer.addEvent(trigger);
					return newEvent(eventType, new CTimerExpireTriggerEvent(trigger, timer));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterGameStateEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					final CGameState whichState = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CGameState>getInstance());
					final CLimitOp opcode = arguments.get(2).visit(ObjectJassValueVisitor.<CLimitOp>getInstance());
					final Double limitval = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					if ((trigger == null) || (whichState == null) || (opcode == null)) {
						return newEvent(eventType, null);
					}
					return newEvent(eventType, this.simulation.registerGameStateEvent(globalScope, trigger, whichState,
							opcode, limitval.doubleValue()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterUnitStateEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CUnit whichUnit = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final Object whichState = nullable(arguments, 2, ObjectJassValueVisitor.getInstance());
					final Object opcode = nullable(arguments, 3, ObjectJassValueVisitor.getInstance());
					final Double limitval = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					// Measured: a null state or limitop counts as id 0 (life, LESS_THAN); an unknown state gives
					// no event, an unknown limitop an event that never fires.
					final CUnitState state = whichState == null ? CUnitState.LIFE
							: whichState instanceof CUnitState ? (CUnitState) whichState : null;
					if ((whichUnit == null) || (state == null)) {
						return eventType.getNullValue();
					}
					final CLimitOp limitOp = opcode == null ? CLimitOp.LESS_THAN
							: opcode instanceof CLimitOp ? (CLimitOp) opcode : null;
					return newEvent(eventType, whichUnit.addStateEvent(globalScope, whichTrigger, state,
							limitOp, limitval.doubleValue()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterDialogEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final CScriptDialog dialog = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (dialog == null) {
						return eventType.getNullValue();
					}
					return newEvent(eventType, dialog.addEvent(trigger));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterDialogButtonEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final CScriptDialogButton dialogButton = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (dialogButton == null) {
						return eventType.getNullValue();
					}
					return newEvent(eventType, dialogButton.addEvent(trigger));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterGameEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final JassGameEventsWar3 gameEvent = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (gameEvent == null) {
						return eventType.getNullValue();
					}
					return newEvent(eventType,
							this.simulation.registerGameEvent(globalScope, trigger, gameEvent));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterEnterRegion",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final CRegion region = arguments.get(1).visit(ObjectJassValueVisitor.<CRegion>getInstance());
					if (region == null) {
						return eventType.getNullValue();
					}
					final TriggerBooleanExpression boolexpr = nullable(arguments, 2,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					return newEvent(eventType,
							region.add(new CRegionTriggerEnter(globalScope, trigger, boolexpr)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterLeaveRegion",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final CRegion region = arguments.get(1).visit(ObjectJassValueVisitor.<CRegion>getInstance());
					if (region == null) {
						return eventType.getNullValue();
					}
					final TriggerBooleanExpression boolexpr = nullable(arguments, 2,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					return newEvent(eventType,
							region.add(new CRegionTriggerLeave(globalScope, trigger, boolexpr)));
				});
		// The button's ability and order; an order the script left empty matches every order of that ability.
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterCommandEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final int abilityId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final String order = arguments.get(2).visit(StringJassValueVisitor.getInstance());
					final int orderId = ((order == null) || order.isEmpty()) ? 0 : this.simulation.getAbilityData().getOrderId(order);
					return newEvent(eventType, this.simulation.getCommandEvents().addCommandEvent(trigger,
							new War3ID(abilityId), orderId));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterUpgradeCommandEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final int upgradeId = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					return newEvent(eventType,
							this.simulation.getCommandEvents().addUpgradeEvent(trigger, new War3ID(upgradeId)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterTrackableHitEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					final CTrackable trackable = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					if ((trigger == null) || (trackable == null)) {
						return eventType.getNullValue();
					}
					return newEvent(eventType, trackable.addHitEvent(trigger));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterTrackableTrackEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					final CTrackable trackable = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					if ((trigger == null) || (trackable == null)) {
						return eventType.getNullValue();
					}
					return newEvent(eventType, trackable.addTrackEvent(trigger));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterPlayerEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CPlayerJass whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (whichPlayer == null) {
						return eventType.getNullValue();
					}
					final JassGameEventsWar3 whichPlayerEvent = arguments.get(2)
							.visit(ObjectJassValueVisitor.getInstance());
					if (whichPlayerEvent == null) {
						return eventType.getNullValue();
					}
					return newEvent(eventType,
							whichPlayer.addEvent(globalScope, whichTrigger, whichPlayerEvent));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterPlayerStateEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CPlayerJass whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final CPlayerState whichState = arguments.get(2).visit(ObjectJassValueVisitor.getInstance());
					final CLimitOp opcode = arguments.get(3).visit(ObjectJassValueVisitor.getInstance());
					final Double limitval = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					if (!(whichPlayer instanceof CPlayer) || (whichState == null) || (opcode == null)) {
						return eventType.getNullValue();
					}
					return newEvent(eventType, ((CPlayer) whichPlayer).addStateEvent(globalScope,
							whichTrigger, whichState, opcode, limitval.doubleValue()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterPlayerAllianceChange",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CPlayerJass whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final CAllianceType whichAlliance = arguments.get(2).visit(ObjectJassValueVisitor.getInstance());
					if (!(whichPlayer instanceof CPlayer) || (whichAlliance == null)) {
						return eventType.getNullValue();
					}
					return newEvent(eventType,
							((CPlayer) whichPlayer).addAllianceEvent(globalScope, whichTrigger, whichAlliance));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterPlayerUnitEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CPlayer whichPlayer = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final JassGameEventsWar3 whichPlayerEvent = arguments.get(2)
							.visit(ObjectJassValueVisitor.getInstance());
					final TriggerBooleanExpression filter = nullable(arguments, 3,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					if ((whichPlayer == null) || (whichPlayerEvent == null)) {
						return eventType.getNullValue();
					}
					return newEvent(eventType,
							whichPlayer.addUnitEvent(globalScope, whichTrigger, whichPlayerEvent, filter));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerEvaluate",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(whichTrigger.evaluate(globalScope,
							new CommonTriggerExecutionScope(whichTrigger, triggerScope)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerExecute",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger != null) {
						whichTrigger.execute(globalScope,
								new CommonTriggerExecutionScope(whichTrigger, triggerScope));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerExecuteWait",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger != null) {
						// The original returns to the caller as soon as the trigger sleeps, like TriggerExecute.
						whichTrigger.execute(globalScope, new CommonTriggerExecutionScope(whichTrigger, triggerScope));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterDeathEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CWidget whichWidget = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (whichWidget == null) {
						return eventType.getNullValue();
					}
					return newEvent(eventType, whichWidget.addDeathEvent(globalScope, whichTrigger));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterUnitEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (whichTrigger == null) {
						return eventType.getNullValue();
					}
					final CUnit whichWidget = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final JassGameEventsWar3 whichPlayerEvent = arguments.get(2)
							.visit(ObjectJassValueVisitor.getInstance());
					if (whichWidget == null) {
						return newEvent(eventType, RemovableTriggerEvent.doNothing(whichTrigger));
					}
					if (whichPlayerEvent == null) {
						return eventType.getNullValue();
					}
					return newEvent(eventType,
							whichWidget.addEvent(globalScope, whichTrigger, whichPlayerEvent));
				});
		// Measured on 1.29: it returns no event and registers nothing, the trigger never runs.
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterFilterUnitEvent",
				(arguments, globalScope, triggerScope) -> eventType.getNullValue());
		jassProgramVisitor.getJassNativeManager().createNative("TriggerSleepAction",
				(arguments, globalScope, triggerScope) -> {
					final Trigger triggeringTrigger = triggerScope.getTriggeringTrigger();
					if ((triggeringTrigger == null) || triggeringTrigger.isWaitOnSleeps()) {
						final Double seconds = arguments.get(0).visit(RealJassValueVisitor.getInstance());
						scriptWait(this.simulation, globalScope, seconds.floatValue());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerWaitForSound",
				(arguments, globalScope, triggerScope) -> {
					final Trigger triggeringTrigger = triggerScope.getTriggeringTrigger();
					if ((triggeringTrigger == null) || triggeringTrigger.isWaitOnSleeps()) {
						final CSound sound = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
						final float offset = arguments.get(1).visit(RealJassValueVisitor.getInstance())
								.floatValue();
						float seconds = 0;
						if (sound != null) {
							seconds = sound.getRemainingTime(this.simulation.getGameTurnTick()) - offset;
						}
						scriptWait(this.simulation, globalScope, seconds);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterOnTick",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					this.simulation.registerOnTickEvent(trigger);
					return newEvent(eventType, new TickEventRegistration(this.environment, trigger));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRegisterOnUnitTick",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					if (trigger == null) {
						return eventType.getNullValue();
					}
					final CUnit unit = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (unit == null) {
						return eventType.getNullValue();
					}
					unit.registerOnTickEvent(trigger);
					return newEvent(eventType, new UnitTickEventRegistration(trigger, unit));
				});
		jassProgramVisitor.getJassNativeManager().createNative("RemoveTriggerEvent",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final Object whichEvent = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					if ((whichTrigger != null) && (whichEvent != null)) {
						whichTrigger.removeEvent(TriggerEventHandle.eventOf(whichEvent));
					}
					return null;
				});
	}

	private void registerEventResponses() {
		final HandleJassType playerType = type("player");
		final HandleJassType widgetType = type("widget");
		final HandleJassType unitType = type("unit");
		final HandleJassType destructableType = type("destructable");
		final HandleJassType itemType = type("item");
		final HandleJassType locationType = type("location");
		final HandleJassType regionType = type("region");
		final HandleJassType unitstateType = type("unitstate");
		final HandleJassType gamestateType = type("gamestate");
		final HandleJassType orderbuttontypeType = type("orderbuttontype");

		jassProgramVisitor.getJassNativeManager().createNative("GetFilterUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getFilterUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEnumUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getEnumUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetFilterDestructable",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(destructableType,
							CommonTriggerExecutionScope.of(triggerScope).getFilterDestructable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEnumDestructable",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(destructableType,
							CommonTriggerExecutionScope.of(triggerScope).getEnumDestructable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetFilterItem",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(itemType,
							CommonTriggerExecutionScope.of(triggerScope).getFilterItem());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEnumItem",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(itemType,
							CommonTriggerExecutionScope.of(triggerScope).getEnumItem());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEventUnitState",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitstateType,
							CommonTriggerExecutionScope.of(triggerScope).getEventUnitState());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEventPlayerState",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(type("playerstate"), triggerScope instanceof CommonTriggerExecutionScope
							? CommonTriggerExecutionScope.of(triggerScope).getEventPlayerState() : null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEventGameState",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(gamestateType,
							CommonTriggerExecutionScope.of(triggerScope).getEventGameState());
				});
		// Measured on 1.29: EVENT_GAME_VICTORY can be registered, but neither a player removed with a victory nor
		// anything else in a single player game fires it, so there is never a winning player.
		jassProgramVisitor.getJassNativeManager().createNative("GetWinningPlayer",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(playerType, null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggeringRegion",
				(arguments, globalScope, triggerScope) -> {
					return newHandle(regionType,
							CommonTriggerExecutionScope.of(triggerScope).getTriggeringRegion());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEnteringUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getEnteringUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLeavingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getLeavingUnit());
				});
		final HandleJassType trackableType = type("trackable");
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggeringTrackable",
				(arguments, globalScope, triggerScope) -> new HandleJassValue(trackableType,
						CommonTriggerExecutionScope.of(triggerScope).getTriggeringTrackable()));
		jassProgramVisitor.getJassNativeManager().createNative("GetChangingUnit",
				(arguments, globalScope, triggerScope) -> new HandleJassValue(unitType,
						CommonTriggerExecutionScope.of(triggerScope).getChangingUnit()));
		jassProgramVisitor.getJassNativeManager().createNative("GetChangingUnitPrevOwner",
				(arguments, globalScope, triggerScope) -> new HandleJassValue(playerType,
						CommonTriggerExecutionScope.of(triggerScope).getChangingUnitPrevOwner()));
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerWidget",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(widgetType,
							CommonTriggerExecutionScope.of(triggerScope).getTriggerWidget());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetDyingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getDyingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetAttacker",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getAttacker());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetKillingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getKillingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEventDamageSource",
				(arguments, globalScope, triggerScope) -> {
					final CUnit damageSource = CommonTriggerExecutionScope.of(triggerScope).getDamageSource();
					// Damage from a missile whose attacker was removed while it flew has no source.
					return new HandleJassValue(unitType,
							(damageSource != null) && damageSource.isRemovedFromGame() ? null : damageSource);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEventDamage",
				(arguments, globalScope, triggerScope) -> {
					final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.of(triggerScope);
					// BlzSetEventDamage stores its value in the scope of any event.
					return RealJassValue.of(scope.isDamageEvent() ? scope.getDamageTaken() : 0f);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetCancelledStructure",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getCancelledStructure());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetConstructingStructure",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getConstructingStructure());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getTriggeringUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerPlayer",
				(arguments, globalScope, triggerScope) -> {
					final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.of(triggerScope);
					CPlayerJass player = scope.getTriggeringPlayer();
					if ((player == null) && (scope.getTriggeringUnit() != null) && (scope.getTriggerEventId() != null)
							&& scope.getTriggerEventId().name().startsWith("EVENT_UNIT_")) {
						// Measured on 1.29: in the events of one unit it is the owner of the unit.
						player = this.simulation.getPlayer(scope.getTriggeringUnit().getPlayerIndex());
					}
					return new HandleJassValue(playerType, player);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerDestructable",
				(arguments, globalScope, triggerScope) -> {
					final CWidget triggerWidget = CommonTriggerExecutionScope.of(triggerScope).getTriggerWidget();
					if (triggerWidget instanceof CDestructable) {
						return new HandleJassValue(destructableType, triggerWidget);
					}
					else {
						return new HandleJassValue(destructableType, null);
					}
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderedUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getOrderedUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetManipulatedItem",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(itemType,
							CommonTriggerExecutionScope.of(triggerScope).getManipulatedItem());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetManipulatingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getManipulatingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetIssuedOrderId",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getIssuedOrderId());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderPointX",
				(arguments, globalScope, triggerScope) -> {
					return RealJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getOrderPointX());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderPointY",
				(arguments, globalScope, triggerScope) -> {
					return RealJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getOrderPointY());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderPointLoc",
				(arguments, globalScope, triggerScope) -> {
					final CommonTriggerExecutionScope commonTriggerExecutionScope = CommonTriggerExecutionScope.of(triggerScope);
					if (!commonTriggerExecutionScope.isPointOrderEvent()) {
						return locationType.getNullValue();
					}
					final LocationJass jassLocation = new LocationJass(commonTriggerExecutionScope.getOrderPointX(),
							commonTriggerExecutionScope.getOrderPointY(),
							this.simulation.getHandleIdAllocator().createHandleId());
					return new HandleJassValue(locationType, jassLocation);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderTarget",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(widgetType,
							CommonTriggerExecutionScope.of(triggerScope).getOrderTarget());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderTargetDestructable",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(destructableType,
							CommonTriggerExecutionScope.of(triggerScope).getOrderTargetDestructable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderTargetItem",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(itemType,
							CommonTriggerExecutionScope.of(triggerScope).getOrderTargetItem());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetOrderTargetUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getOrderTargetUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetEventTargetUnit",
				(arguments, globalScope, triggerScope) -> {
					if (!(triggerScope instanceof CommonTriggerExecutionScope)) {
						return unitType.getNullValue();
					}
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getEventTargetUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellAbilityUnit",
				(arguments, globalScope, triggerScope) -> {
					if (!(triggerScope instanceof CommonTriggerExecutionScope)) {
						return unitType.getNullValue();
					}
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getSpellAbilityUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getSpellTargetUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellAbility",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(type("ability"), triggerScope instanceof CommonTriggerExecutionScope
							? CommonTriggerExecutionScope.of(triggerScope).getSpellAbility() : null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetItem",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(type("item"), triggerScope instanceof CommonTriggerExecutionScope
							? CommonTriggerExecutionScope.of(triggerScope).getSpellTargetItem() : null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetDestructable",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(type("destructable"),
							triggerScope instanceof CommonTriggerExecutionScope
									? CommonTriggerExecutionScope.of(triggerScope).getSpellTargetDestructable() : null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetDecayingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType, triggerScope instanceof CommonTriggerExecutionScope
							? CommonTriggerExecutionScope.of(triggerScope).getDecayingUnit() : null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetDetectedUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType, triggerScope instanceof CommonTriggerExecutionScope
							? CommonTriggerExecutionScope.of(triggerScope).getDetectedUnit() : null);
				});
		// 1.29 never fires the detection events, so no scope carries a detecting player
		jassProgramVisitor.getJassNativeManager().createNative("GetEventDetectingPlayer",
				(arguments, globalScope, triggerScope) -> new HandleJassValue(playerType, null));
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetPoint",
				(arguments, globalScope, triggerScope) -> {
					final AbilityPointTarget spellTargetPoint = spellTargetPoint(
							CommonTriggerExecutionScope.of(triggerScope));
					final LocationJass jassLocation = new LocationJass(spellTargetPoint.x, spellTargetPoint.y,
							this.simulation.getHandleIdAllocator().createHandleId());
					return new HandleJassValue(locationType, jassLocation);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetX",
				(arguments, globalScope, triggerScope) -> {
					final AbilityPointTarget spellTargetPoint = spellTargetPoint(
							CommonTriggerExecutionScope.of(triggerScope));
					return RealJassValue.of(spellTargetPoint.x);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetY",
				(arguments, globalScope, triggerScope) -> {
					final AbilityPointTarget spellTargetPoint = spellTargetPoint(
							CommonTriggerExecutionScope.of(triggerScope));
					return RealJassValue.of(spellTargetPoint.y);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetLoc",
				(arguments, globalScope, triggerScope) -> {
					final AbilityPointTarget spellTargetPoint = spellTargetPoint(
							CommonTriggerExecutionScope.of(triggerScope));
					return new HandleJassValue(locationType, new LocationJass(spellTargetPoint.x,
							spellTargetPoint.y, this.simulation.getHandleIdAllocator().createHandleId()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellAbilityId",
				(arguments, globalScope, triggerScope) -> {
					final War3ID spellAbilityId = CommonTriggerExecutionScope.of(triggerScope).getSpellAbilityId();
					return IntegerJassValue.of(spellAbilityId == null ? 0 : spellAbilityId.getValue());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetConstructedStructure",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getConstructedStructure());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetResearchingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getResearchingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetResearched",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getResearched());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSellingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getSellingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSoldUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType, CommonTriggerExecutionScope.of(triggerScope).getSoldUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetBuyingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getBuyingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSoldItem",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(itemType, CommonTriggerExecutionScope.of(triggerScope).getSoldItem());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLevelingUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getLevelingUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLearningUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getLearningUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLearnedSkill",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getLearnedSkill());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLearnedSkillLevel",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getLearnedSkillLevel());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLoadedUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getLoadedUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTransportUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getTransportUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetRescuer",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getRescuer());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetRevivableUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getRevivableUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTrainedUnit",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(unitType,
							CommonTriggerExecutionScope.of(triggerScope).getTrainedUnit());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTrainedUnitType",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getTrainedUnitType());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellAbilityOrderId",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue
							.of(CommonTriggerExecutionScope.of(triggerScope).getSpellAbilityOrderId());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellAbilityOrderButton",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue
							.of(CommonTriggerExecutionScope.of(triggerScope).getSpellAbilityOrderId());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetSpellTargetType",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(orderbuttontypeType,
							CommonTriggerExecutionScope.of(triggerScope).getSpellAbilityTargetType());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerCastId",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(CommonTriggerExecutionScope.of(triggerScope).getTriggerCastId());
				});
	}

	/**
	 * 1.29: a unit target reads as where that unit is now; without a target (finish,
	 * endcast after it, no target spells) the point is 0,0.
	 */
	private static AbilityPointTarget spellTargetPoint(final CommonTriggerExecutionScope scope) {
		final AbilityPointTarget point = scope.getSpellTargetPoint();
		if (point != null) {
			return point;
		}
		CWidget widget = scope.getSpellTargetUnit();
		if (widget == null) {
			widget = scope.getSpellTargetItem();
		}
		if (widget == null) {
			widget = scope.getSpellTargetDestructable();
		}
		return widget == null ? new AbilityPointTarget(0, 0) : new AbilityPointTarget(widget.getX(), widget.getY());
	}

	/** Condition and Filter of one function give the same handle (measured on 1.29). */
	private static TriggerBooleanExpression functionBoolExpr(final GlobalScope globalScope, final CodeJassValue func,
			final Supplier<HandleIdAllocator> handleIds) {
		if (func == null) {
			return null;
		}
		final Object functionKey = func.getBoolExprKey();
		TriggerBooleanExpression boolExpr = globalScope.getFunctionBoolExpr(functionKey);
		if (boolExpr == null) {
			boolExpr = handleIds.get().assign(new BoolExprCondition(func, globalScope));
			globalScope.putFunctionBoolExpr(functionKey, boolExpr);
		}
		return boolExpr;
	}

	/** @param handleIds asked for each handle: loading a saved game gives the simulation another allocator */
	static void setupTriggerAPI(final JassProgram jassProgramVisitor, final HandleJassType triggerType,
			final HandleJassType triggeractionType, final HandleJassType triggerconditionType,
			final HandleJassType boolexprType, final HandleJassType conditionfuncType,
			final HandleJassType filterfuncType, final HandleJassType eventidType,
			final Supplier<HandleIdAllocator> handleIds) {
		// ============================================================================
		// Native trigger interface
		//
		jassProgramVisitor.getJassNativeManager().createNative("CreateTrigger",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(triggerType, handleIds.get().assign(new Trigger()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("DestroyTrigger",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger != null) {
						trigger.destroy();
						handleIds.get().release(trigger);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ResetTrigger",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger != null) {
						trigger.reset();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("EnableTrigger",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger != null) {
						trigger.setEnabled(true);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("DisableTrigger",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					if (trigger != null) {
						trigger.setEnabled(false);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsTriggerEnabled",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					return BooleanJassValue.of((trigger != null) && trigger.isEnabled());
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerWaitOnSleeps",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					final Boolean value = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (trigger != null) {
						trigger.setWaitOnSleeps(value.booleanValue());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsTriggerWaitOnSleeps",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					return BooleanJassValue.of((trigger != null) && trigger.isWaitOnSleeps());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggeringTrigger",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(triggerType, triggerScope.getTriggeringTrigger());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerEventId",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(eventidType, (triggerScope instanceof CommonTriggerExecutionScope)
							? CommonTriggerExecutionScope.of(triggerScope).getTriggerEventId() : null);
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerEvalCount",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					return IntegerJassValue.of((trigger == null) ? 0 : trigger.getEvalCount());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTriggerExecCount",
				(arguments, globalScope, triggerScope) -> {
					final Trigger trigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					return IntegerJassValue.of((trigger == null) ? 0 : trigger.getExecCount());
				});
		jassProgramVisitor.getJassNativeManager().createNative("ExecuteFunc",
				(arguments, globalScope, triggerScope) -> {
					final String funcName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					final Integer functionByName = globalScope.getUserFunctionInstructionPtr(funcName);
					if (functionByName != null) {
						globalScope.runThreadUntilSleep(globalScope.createThread(functionByName, triggerScope));
					}
					else {
						Log.info("ExecuteFunc (\"" + funcName + "\"): no such function");
					}
					return null;
				});

		// ============================================================================
		// Boolean Expr API ( for compositing trigger conditions and unit filter
		// funcs...)
		// ============================================================================
		jassProgramVisitor.getJassNativeManager().createNative("And", (arguments, globalScope, triggerScope) -> {
			final TriggerBooleanExpression operandA = nullable(arguments, 0,
					ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
			final TriggerBooleanExpression operandB = nullable(arguments, 1,
					ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
			return new HandleJassValue(boolexprType, handleIds.get().assign(new BoolExprAnd(operandA, operandB)));
		});
		jassProgramVisitor.getJassNativeManager().createNative("Or", (arguments, globalScope, triggerScope) -> {
			final TriggerBooleanExpression operandA = nullable(arguments, 0,
					ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
			final TriggerBooleanExpression operandB = nullable(arguments, 1,
					ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
			return new HandleJassValue(boolexprType, handleIds.get().assign(new BoolExprOr(operandA, operandB)));
		});
		jassProgramVisitor.getJassNativeManager().createNative("Not", (arguments, globalScope, triggerScope) -> {
			final TriggerBooleanExpression operand = nullable(arguments, 0,
					ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
			return new HandleJassValue(boolexprType, handleIds.get().assign(new BoolExprNot(operand)));
		});
		jassProgramVisitor.getJassNativeManager().createNative("Condition", (arguments, globalScope, triggerScope) -> {
			final CodeJassValue func = nullable(arguments, 0, CodeJassValueVisitor.getInstance());
			return new HandleJassValue(conditionfuncType, functionBoolExpr(globalScope, func, handleIds));
		});
		jassProgramVisitor.getJassNativeManager().createNative("DestroyCondition",
				(arguments, globalScope, triggerScope) -> {
					final TriggerBooleanExpression condition = arguments.get(0)
							.visit(ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					reportMissingDestructorOnce("DestroyCondition");
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("Filter", (arguments, globalScope, triggerScope) -> {
			final CodeJassValue func = nullable(arguments, 0, CodeJassValueVisitor.getInstance());
			return new HandleJassValue(filterfuncType, functionBoolExpr(globalScope, func, handleIds));
		});
		jassProgramVisitor.getJassNativeManager().createNative("DestroyFilter",
				(arguments, globalScope, triggerScope) -> {
					final TriggerBooleanExpression filter = nullable(arguments, 0,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					reportMissingDestructorOnce("DestroyFilter");
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("DestroyBoolExpr",
				(arguments, globalScope, triggerScope) -> {
					final TriggerBooleanExpression boolexpr = nullable(arguments, 0,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					reportMissingDestructorOnce("DestroyBoolExpr");
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerAddCondition",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					final TriggerBooleanExpression condition = nullable(arguments, 1,
							ObjectJassValueVisitor.<TriggerBooleanExpression>getInstance());
					if (whichTrigger == null) {
						return triggerconditionType.getNullValue();
					}
					final TriggerCondition added = handleIds.get()
							.assign(new TriggerCondition(condition, whichTrigger, whichTrigger.getConditionCount()));
					whichTrigger.addCondition(added);
					return new HandleJassValue(triggerconditionType, added);
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRemoveCondition",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
					final TriggerCondition condition = arguments.get(1)
							.visit(ObjectJassValueVisitor.<TriggerCondition>getInstance());
					if ((whichTrigger == null) || (condition == null) || (condition.getTrigger() != whichTrigger)) {
						return null;
					}
					// By the condition, not by its index: removing or clearing conditions moves the others.
					whichTrigger.removeCondition(condition.getEntry());
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerClearConditions",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					if (whichTrigger != null) {
						whichTrigger.clearConditions();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerAddAction",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					final CodeJassValue actionFunc = nullable(arguments, 1, CodeJassValueVisitor.getInstance());
					if ((whichTrigger == null) || (actionFunc == null)) {
						return triggeractionType.getNullValue();
					}
					final int actionIndex = whichTrigger.addAction(actionFunc);
					return new HandleJassValue(triggeractionType,
							handleIds.get().assign(new TriggerAction(whichTrigger, actionFunc, actionIndex)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerRemoveAction",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					final TriggerAction action = nullable(arguments, 1,
							ObjectJassValueVisitor.<TriggerAction>getInstance());
					if ((whichTrigger != null) && (action != null)) {
						whichTrigger.removeAction(action.getAction());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("TriggerClearActions",
				(arguments, globalScope, triggerScope) -> {
					final Trigger whichTrigger = nullable(arguments, 0, ObjectJassValueVisitor.<Trigger>getInstance());
					if (whichTrigger != null) {
						whichTrigger.clearActions();
					}
					return null;
				});
	}

	/** A trigger's TriggerRegisterTimerEvent registration. */
	private static final class TimerEventRegistration extends RemovableTriggerEvent {
		@SavedFormerly("this$0")
		private final CommonEnvironment environment;
		@SavedFormerly("val$timer")
		private final CTimerNativeEvent timer;

		private TimerEventRegistration(final CommonEnvironment environment, final Trigger trigger,
				final CTimerNativeEvent timer) {
			super(trigger);
			this.environment = environment;
			this.timer = timer;
		}

		@Override
		public void remove() {
			// kill, not unregister: removed from its own action it must not re-arm after firing
			this.timer.kill(this.environment.simulation);
		}
	}

	/** A trigger's TriggerRegisterOnTick registration. */
	private static final class TickEventRegistration extends RemovableTriggerEvent {
		@SavedFormerly("this$0")
		private final CommonEnvironment environment;
		@SavedFormerly("val$trigger")
		private final Trigger trigger;

		private TickEventRegistration(final CommonEnvironment environment, final Trigger trigger) {
			super(trigger);
			this.environment = environment;
			this.trigger = trigger;
		}

		@Override
		public void remove() {
			this.environment.simulation.unregisterOnTickEvent(this.trigger);
		}
	}

	/** A trigger's TriggerRegisterOnUnitTick registration. */
	private static final class UnitTickEventRegistration extends RemovableTriggerEvent {
		@SavedFormerly("val$trigger")
		private final Trigger trigger;
		@SavedFormerly("val$unit")
		private final CUnit unit;

		private UnitTickEventRegistration(final Trigger trigger, final CUnit unit) {
			super(trigger);
			this.trigger = trigger;
			this.unit = unit;
		}

		@Override
		public void remove() {
			this.unit.unregisterOnTickEvent(this.trigger);
		}

		@Override
		public boolean isOnlyFrom(final Object source) {
			return this.unit == source;
		}
	}
}
