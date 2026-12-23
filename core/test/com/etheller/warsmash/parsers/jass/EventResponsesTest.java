package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CShopEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/**
 * What every event response answers in every event: the whole table, read by the natives a script reads it with, in the
 * condition, in the action, in a trigger that the action runs, and again long after. An event that comes while the
 * trigger of another one runs answers the same as it does alone.
 */
class EventResponsesTest {
	private static final String[] RESPONSES = { "GetTriggerEventId", "GetTriggerUnit", "GetTriggerWidget",
			"GetTriggerDestructable", "GetTriggerPlayer", "GetEnteringUnit", "GetLeavingUnit", "GetTriggeringRegion",
			"GetTriggeringTrackable", "GetClickedButton", "GetClickedDialog", "GetExpiredTimer", "GetEventGameState",
			"GetEventPlayerState", "GetEventUnitState", "GetEventPlayerChatString", "GetEventPlayerChatStringMatched",
			"GetAttacker", "GetRescuer", "GetDyingUnit", "GetKillingUnit", "GetDecayingUnit", "GetDetectedUnit",
			"GetEventTargetUnit", "GetConstructingStructure", "GetCancelledStructure", "GetConstructedStructure",
			"GetResearchingUnit", "GetResearched", "GetTrainedUnitType", "GetTrainedUnit", "GetSellingUnit",
			"GetSoldUnit", "GetBuyingUnit", "GetSoldItem", "GetChangingUnit", "GetChangingUnitPrevOwner",
			"GetManipulatingUnit", "GetManipulatedItem", "BlzGetAbsorbingItem", "BlzGetManipulatedItemWasAbsorbed",
			"BlzGetStackingItemSource", "BlzGetStackingItemTarget", "BlzGetStackingItemTargetPreviousCharges",
			"GetOrderedUnit", "GetIssuedOrderId", "GetOrderPointX", "GetOrderPointY", "GetOrderPointLoc",
			"GetOrderTarget", "GetOrderTargetDestructable", "GetOrderTargetItem", "GetOrderTargetUnit",
			"GetSpellAbilityUnit", "GetSpellAbilityId", "GetSpellAbility", "GetSpellTargetX", "GetSpellTargetY",
			"GetSpellTargetLoc", "GetSpellTargetUnit", "GetSpellTargetDestructable", "GetSpellTargetItem",
			"GetLevelingUnit", "GetLearningUnit", "GetLearnedSkill", "GetLearnedSkillLevel", "GetRevivableUnit",
			"GetRevivingUnit", "GetSummoningUnit", "GetSummonedUnit", "GetTransportUnit", "GetLoadedUnit",
			"GetEventDamage", "GetEventDamageSource", "BlzGetEventDamageTarget", "BlzGetEventIsAttack",
			"BlzGetTriggerPlayerMouseX", "BlzGetTriggerPlayerMouseY", "BlzGetTriggerPlayerKey",
			"BlzGetTriggerPlayerMetaKey", "BlzGetTriggerPlayerIsKeyDown", "BlzGetTriggerSyncPrefix",
			"BlzGetTriggerSyncData", "GetWinningPlayer", "GetEventDetectingPlayer", "GetFilterUnit", "GetEnumUnit" };

	/**
	 * The events and what is not empty in them. "[PLAYER_]" stands for the event of a unit and the one of its player,
	 * which answer the same but for GetTriggerEventId, and that one gives the event itself where it is not named.
	 */
	private static final String[] TABLE = {
			"EVENT_[PLAYER_]UNIT_ISSUED_ORDER -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetOrderedUnit=soldier GetIssuedOrderId=851993",
			"EVENT_[PLAYER_]UNIT_ISSUED_POINT_ORDER -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetOrderedUnit=soldier GetIssuedOrderId=851986 GetOrderPointX=1280.0 "
					+ "GetOrderPointY=1408.0 GetOrderPointLoc=1280.0/1408.0",
			"EVENT_[PLAYER_]UNIT_ISSUED_TARGET_ORDER at a unit -> GetTriggerUnit=soldier "
					+ "GetTriggerWidget=soldier GetTriggerPlayer=player0 GetOrderedUnit=soldier "
					+ "GetIssuedOrderId=851971 GetOrderTarget=hero GetOrderTargetUnit=hero",
			"EVENT_[PLAYER_]UNIT_ISSUED_TARGET_ORDER at an item -> GetTriggerUnit=soldier "
					+ "GetTriggerWidget=soldier GetTriggerPlayer=player0 GetOrderedUnit=soldier "
					+ "GetIssuedOrderId=851971 GetOrderTarget=item GetOrderTargetItem=item",
			"command event -> GetTriggerEventId=EVENT_UNIT_ISSUED_ORDER GetTriggerUnit=mage "
					+ "GetTriggerWidget=mage GetTriggerPlayer=player0 GetOrderedUnit=mage GetIssuedOrderId=852095",
			"EVENT_[PLAYER_]UNIT_SPELL_CHANNEL at a unit, EVENT_[PLAYER_]UNIT_SPELL_CAST at a unit, "
					+ "EVENT_[PLAYER_]UNIT_SPELL_EFFECT at a unit, EVENT_[PLAYER_]UNIT_SPELL_ENDCAST at a unit -> "
					+ "GetTriggerUnit=mage GetTriggerPlayer=player0 GetSpellAbilityUnit=mage GetSpellAbilityId=AHtb "
					+ "GetSpellAbility=AHtb GetSpellTargetX=512.0 GetSpellTargetY=512.0 GetSpellTargetLoc=512.0/512.0 "
					+ "GetSpellTargetUnit=building",
			"EVENT_[PLAYER_]UNIT_SPELL_FINISH at a unit, EVENT_[PLAYER_]UNIT_SPELL_EFFECT without a target "
					+ "-> GetTriggerUnit=mage GetTriggerPlayer=player0 GetSpellAbilityUnit=mage "
					+ "GetSpellAbilityId=AHtb GetSpellAbility=AHtb",
			"EVENT_[PLAYER_]UNIT_SPELL_EFFECT at an item -> GetTriggerUnit=mage GetTriggerPlayer=player0 "
					+ "GetSpellAbilityUnit=mage GetSpellAbilityId=AHtb GetSpellAbility=AHtb GetSpellTargetX=1500.0 "
					+ "GetSpellTargetY=2000.0 GetSpellTargetLoc=1500.0/2000.0 GetSpellTargetItem=item",
			"EVENT_[PLAYER_]UNIT_SPELL_EFFECT at a destructable -> GetTriggerUnit=mage "
					+ "GetTriggerPlayer=player0 GetSpellAbilityUnit=mage GetSpellAbilityId=AHtb GetSpellAbility=AHtb "
					+ "GetSpellTargetX=700.0 GetSpellTargetY=700.0 GetSpellTargetLoc=700.0/700.0 "
					+ "GetSpellTargetDestructable=tree",
			"EVENT_[PLAYER_]UNIT_SPELL_EFFECT at a point -> GetTriggerUnit=mage GetTriggerPlayer=player0 "
					+ "GetSpellAbilityUnit=mage GetSpellAbilityId=AHtb GetSpellAbility=AHtb GetSpellTargetX=1280.0 "
					+ "GetSpellTargetY=1408.0 GetSpellTargetLoc=1280.0/1408.0",
			"EVENT_[PLAYER_]UNIT_ATTACKED -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetAttacker=enemy",
			"EVENT_UNIT_ACQUIRED_TARGET -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetEventTargetUnit=enemy",
			"EVENT_UNIT_TARGET_IN_RANGE -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0",
			"EVENT_[PLAYER_]UNIT_DAMAGING, EVENT_[PLAYER_]UNIT_DAMAGED -> GetTriggerUnit=soldier "
					+ "GetTriggerPlayer=player0 GetEventDamage=10.0 GetEventDamageSource=enemy "
					+ "BlzGetEventDamageTarget=soldier BlzGetEventIsAttack=true",
			"EVENT_UNIT_STATE_LIMIT -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetEventUnitState=LIFE",
			"EVENT_[PLAYER_]UNIT_DEATH -> GetTriggerUnit=victim GetTriggerWidget=victim "
					+ "GetTriggerPlayer=player0 GetDyingUnit=victim GetKillingUnit=enemy",
			"EVENT_WIDGET_DEATH of a unit -> GetTriggerUnit=victim GetTriggerWidget=victim",
			"EVENT_WIDGET_DEATH of a destructable -> GetTriggerWidget=tree GetTriggerDestructable=tree",
			"EVENT_[PLAYER_]UNIT_DECAY -> GetTriggerUnit=victim GetTriggerWidget=victim "
					+ "GetTriggerPlayer=player0 GetDecayingUnit=victim",
			"EVENT_[PLAYER_]HERO_LEVEL -> GetTriggerUnit=hero GetTriggerWidget=hero "
					+ "GetTriggerPlayer=player0 GetLevelingUnit=hero",
			"EVENT_[PLAYER_]HERO_SKILL -> GetTriggerUnit=hero GetTriggerWidget=hero "
					+ "GetTriggerPlayer=player0 GetLearningUnit=hero GetLearnedSkill=AHds GetLearnedSkillLevel=2",
			"EVENT_[PLAYER_]HERO_REVIVABLE -> GetTriggerUnit=hero GetTriggerWidget=hero "
					+ "GetTriggerPlayer=player0 GetRevivableUnit=hero",
			"EVENT_[PLAYER_]HERO_REVIVE_START, EVENT_[PLAYER_]HERO_REVIVE_CANCEL, "
					+ "EVENT_[PLAYER_]HERO_REVIVE_FINISH -> GetTriggerUnit=hero GetTriggerWidget=hero "
					+ "GetTriggerPlayer=player0 GetRevivingUnit=hero",
			"EVENT_[PLAYER_]UNIT_PICKUP_ITEM, EVENT_[PLAYER_]UNIT_USE_ITEM, EVENT_[PLAYER_]UNIT_DROP_ITEM, "
					+ "EVENT_[PLAYER_]UNIT_EQUIP_ITEM, EVENT_[PLAYER_]UNIT_UNEQUIP_ITEM -> GetTriggerUnit=hero "
					+ "GetTriggerWidget=hero GetTriggerPlayer=player0 GetManipulatingUnit=hero "
					+ "GetManipulatedItem=item",
			"EVENT_[PLAYER_]UNIT_STACK_ITEM -> GetTriggerUnit=hero GetTriggerWidget=hero "
					+ "GetTriggerPlayer=player0 GetManipulatingUnit=hero GetManipulatedItem=item "
					+ "BlzGetStackingItemSource=item BlzGetStackingItemTarget=potion "
					+ "BlzGetStackingItemTargetPreviousCharges=3",
			"EVENT_[PLAYER_]UNIT_SELL_ITEM -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0 GetSellingUnit=building GetBuyingUnit=hero GetSoldItem=item "
					+ "GetManipulatingUnit=building GetManipulatedItem=item",
			"EVENT_[PLAYER_]UNIT_PAWN_ITEM -> GetTriggerUnit=hero GetTriggerWidget=hero "
					+ "GetTriggerPlayer=player0 GetSellingUnit=hero GetBuyingUnit=building GetSoldItem=item "
					+ "GetManipulatingUnit=hero GetManipulatedItem=item",
			"EVENT_[PLAYER_]UNIT_SELL -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0 GetSellingUnit=building GetSoldUnit=mage GetBuyingUnit=hero",
			"EVENT_PLAYER_UNIT_CONSTRUCT_START -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0 GetConstructingStructure=building",
			"EVENT_[PLAYER_]UNIT_CONSTRUCT_CANCEL -> GetTriggerUnit=cancelled GetTriggerWidget=cancelled "
					+ "GetTriggerPlayer=player0 GetCancelledStructure=cancelled",
			"EVENT_[PLAYER_]UNIT_CONSTRUCT_FINISH -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0 GetConstructedStructure=building",
			"EVENT_[PLAYER_]UNIT_TRAIN_START, EVENT_[PLAYER_]UNIT_TRAIN_CANCEL -> GetTriggerUnit=building "
					+ "GetTriggerWidget=building GetTriggerPlayer=player0 GetTrainedUnitType=x001",
			"EVENT_[PLAYER_]UNIT_RESEARCH_START, EVENT_[PLAYER_]UNIT_RESEARCH_CANCEL, "
					+ "EVENT_[PLAYER_]UNIT_RESEARCH_FINISH -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0 GetResearchingUnit=building GetResearched=Rx01",
			"EVENT_[PLAYER_]UNIT_TRAIN_FINISH -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0 GetTrainedUnitType=x006 GetTrainedUnit=mage",
			"EVENT_[PLAYER_]UNIT_UPGRADE_START, EVENT_[PLAYER_]UNIT_UPGRADE_CANCEL, "
					+ "EVENT_[PLAYER_]UNIT_UPGRADE_FINISH -> GetTriggerUnit=building GetTriggerWidget=building "
					+ "GetTriggerPlayer=player0",
			"EVENT_[PLAYER_]UNIT_LOADED -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetTransportUnit=building GetLoadedUnit=soldier",
			"EVENT_UNIT_SUMMON -> GetTriggerUnit=hero GetTriggerWidget=hero GetTriggerPlayer=player0 "
					+ "GetSummoningUnit=hero",
			"EVENT_PLAYER_UNIT_SUMMON -> GetTriggerUnit=mage GetTriggerWidget=mage GetTriggerPlayer=player0 "
					+ "GetSummoningUnit=hero GetSummonedUnit=mage",
			"EVENT_[PLAYER_]UNIT_CHANGE_OWNER -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetChangingUnit=soldier GetChangingUnitPrevOwner=player1",
			"EVENT_[PLAYER_]UNIT_RESCUED -> GetTriggerUnit=soldier GetTriggerWidget=soldier "
					+ "GetTriggerPlayer=player0 GetRescuer=enemy",
			"EVENT_[PLAYER_]UNIT_SELECTED, EVENT_[PLAYER_]UNIT_DESELECTED -> GetTriggerUnit=enemy "
					+ "GetTriggerWidget=enemy GetTriggerPlayer=player0",
			"EVENT_PLAYER_DEFEAT, EVENT_PLAYER_VICTORY, EVENT_PLAYER_LEAVE, EVENT_PLAYER_END_CINEMATIC, "
					+ "EVENT_PLAYER_ARROW_LEFT_DOWN, EVENT_PLAYER_ARROW_LEFT_UP, EVENT_PLAYER_ARROW_RIGHT_DOWN, "
					+ "EVENT_PLAYER_ARROW_RIGHT_UP, EVENT_PLAYER_ARROW_DOWN_DOWN, EVENT_PLAYER_ARROW_DOWN_UP, "
					+ "EVENT_PLAYER_ARROW_UP_DOWN, EVENT_PLAYER_ARROW_UP_UP, EVENT_PLAYER_ALLIANCE_CHANGED -> "
					+ "GetTriggerPlayer=player0",
			"EVENT_PLAYER_MOUSE_DOWN, EVENT_PLAYER_MOUSE_UP, EVENT_PLAYER_MOUSE_MOVE -> "
					+ "GetTriggerPlayer=player0 BlzGetTriggerPlayerMouseX=640.0 BlzGetTriggerPlayerMouseY=768.0",
			"EVENT_PLAYER_CHAT -> GetTriggerPlayer=player0 GetEventPlayerChatString='-go home' "
					+ "GetEventPlayerChatStringMatched='-go'",
			"EVENT_PLAYER_STATE_LIMIT -> GetTriggerPlayer=player0 GetEventPlayerState=RESOURCE_GOLD",
			"EVENT_PLAYER_KEY_DOWN -> GetTriggerPlayer=player0 BlzGetTriggerPlayerKey=oskeytype(65) "
					+ "BlzGetTriggerPlayerMetaKey=2 BlzGetTriggerPlayerIsKeyDown=true",
			"EVENT_PLAYER_KEY_UP -> GetTriggerPlayer=player0 BlzGetTriggerPlayerKey=oskeytype(65)",
			"EVENT_PLAYER_SYNC_DATA -> GetTriggerPlayer=player0 BlzGetTriggerSyncPrefix='own' "
					+ "BlzGetTriggerSyncData='data'",
			"timer -> GetTriggerEventId=EVENT_GAME_TIMER_EXPIRED GetExpiredTimer=timer",
			"EVENT_GAME_TIMER_EXPIRED, EVENT_GAME_VARIABLE_LIMIT, EVENT_GAME_LOADED, EVENT_GAME_SAVE, "
					+ "EVENT_GAME_SHOW_SKILL, EVENT_GAME_BUILD_SUBMENU ->",
			"EVENT_GAME_STATE_LIMIT -> GetEventGameState=TIME_OF_DAY",
			"EVENT_GAME_ENTER_REGION -> GetTriggerUnit=mage GetEnteringUnit=mage GetTriggeringRegion=region",
			"EVENT_GAME_LEAVE_REGION -> GetTriggerUnit=mage GetLeavingUnit=mage GetTriggeringRegion=region",
			"EVENT_GAME_TRACKABLE_HIT, EVENT_GAME_TRACKABLE_TRACK -> GetTriggeringTrackable=trackable",
			"EVENT_DIALOG_CLICK, EVENT_DIALOG_BUTTON_CLICK -> GetTriggerPlayer=player0 "
					+ "GetClickedButton=button GetClickedDialog=dialog" };

	/** Events that nothing in the engine makes, or only the interface does. */
	private static final String NOT_MADE = "EVENT_GAME_CUSTOM_UI_FRAME EVENT_GAME_END_LEVEL "
			+ "EVENT_GAME_TOURNAMENT_FINISH_NOW EVENT_GAME_TOURNAMENT_FINISH_SOON EVENT_GAME_VICTORY EVENT_PLAYER_KEY "
			+ "EVENT_PLAYER_UNIT_DETECTED EVENT_PLAYER_UNIT_HIDDEN EVENT_UNIT_DETECTED EVENT_UNIT_HIDDEN";

	private NativeTestWorld world;
	private CSimulation game;
	private GlobalScope globals;
	private final Map<Object, String> names = new IdentityHashMap<>();
	/** The row of each event, by the event the trigger was registered for. */
	private final Map<String, String> table = new LinkedHashMap<>();
	private final List<String> faults = new ArrayList<>();
	private final List<Runnable> readAgain = new ArrayList<>();
	/** Runs what follows in the action of a trigger of another event, when there is one. */
	private boolean insideAnother;

	private CUnit soldier;
	private CUnit enemy;
	private CUnit hero;
	private CUnit mage;
	private CUnit building;
	private CItem item;
	private CItem potion;
	private CDestructable tree;

	@BeforeEach
	void newWorld() throws Exception {
		this.table.clear();
		this.names.clear();
		this.readAgain.clear();
		this.world = new NativeTestWorld();
		this.game = this.world.game;
		this.globals = this.world.program.getGlobalScope();
		for (int i = 0; i < 2; i++) {
			this.names.put(this.game.getPlayer(i), "player" + i);
		}
		this.soldier = unit("soldier", "x001", 0, 1000, 1000);
		this.enemy = unit("enemy", "x001", 1, 3000, 1000);
		this.hero = unit("hero", "Xh01", 0, 1000, 2000);
		this.mage = unit("mage", "x006", 0, 1000, 3000);
		this.building = unit("building", "x0b1", 0, 512, 512);
		this.item = named("item", this.game.createItem(id("xi01"), 1500, 2000));
		this.potion = named("potion", this.game.createItem(id("xi02"), 1600, 2000));
		this.tree = named("tree", this.world.tree());
	}

	private static War3ID id(final String text) {
		return War3ID.fromString(text);
	}

	private <T> T named(final String name, final T object) {
		this.names.put(object, name);
		return object;
	}

	private CUnit unit(final String name, final String type, final int player, final float x, final float y) {
		return named(name, this.game.createUnit(id(type), player, x, y, 270));
	}

	private JassValue handle(final Object value) {
		return new HandleJassValue(this.globals.getHandleType("handle"), value);
	}

	private static JassValue value(final Object value, final HandleJassType handle) {
		if (value instanceof Integer) {
			return IntegerJassValue.of((Integer) value);
		}
		if (value instanceof Float) {
			return RealJassValue.of((Float) value);
		}
		if (value instanceof Boolean) {
			return BooleanJassValue.of((Boolean) value);
		}
		return value instanceof String ? new StringJassValue((String) value) : new HandleJassValue(handle, value);
	}

	private JassValue call(final TriggerExecutionScope scope, final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(value(argument, this.globals.getHandleType("handle")));
		}
		final JassFunction function = this.world.program.getJassNativeManager().getUndeclaredNative(name);
		if (function == null) {
			throw new IllegalStateException("no native " + name);
		}
		while (true) {
			try {
				return function.call(values, this.globals, scope);
			}
			catch (final RuntimeException exc) {
				if (!this.world.declareMissingType(exc)) {
					throw exc;
				}
			}
		}
	}

	private String text(final JassValue value) {
		if (value instanceof HandleJassValue) {
			final Object object = ((HandleJassValue) value).getJavaValue();
			if (object == null) {
				return null;
			}
			if (object instanceof LocationJass) {
				// Outside a spell the place of its target is 0, 0.
				if ((((LocationJass) object).x == 0) && (((LocationJass) object).y == 0)) {
					return null;
				}
				return ((LocationJass) object).x + "/" + ((LocationJass) object).y;
			}
			if (object.toString().equals("oskeytype(0)")) {
				return null;
			}
			final String name = this.names.get(object);
			return name != null ? name : object instanceof CAbility ? String.valueOf(((CAbility) object).getAlias())
					: object.toString();
		}
		if (value instanceof IntegerJassValue) {
			final int number = ((IntegerJassValue) value).getValue();
			return number == 0 ? null : number > 0x20000000 ? new War3ID(number).toString() : String.valueOf(number);
		}
		if (value instanceof RealJassValue) {
			final double number = ((RealJassValue) value).getValue();
			return number == 0 ? null : String.valueOf(number);
		}
		if (value instanceof BooleanJassValue) {
			return ((BooleanJassValue) value).getValue() ? "true" : null;
		}
		return (value instanceof StringJassValue) && (((StringJassValue) value).getValue() != null)
				&& !((StringJassValue) value).getValue().isEmpty()
				? "'" + ((StringJassValue) value).getValue() + "'"
				: null;
	}

	/** All responses that are not empty, as the natives give them to a script with this scope. */
	private String read(final TriggerExecutionScope scope) {
		final StringBuilder row = new StringBuilder();
		for (final String response : RESPONSES) {
			final String text = text(call(scope, response));
			if (text != null) {
				row.append(row.length() == 0 ? "" : " ").append(response).append('=').append(text);
			}
		}
		return row.toString();
	}

	private void check(final String where, final String expected, final String row) {
		if (!expected.equals(row)) {
			this.faults.add(where + ": " + row + " but in its condition " + expected);
		}
	}

	private interface Registration {
		void register(Trigger trigger);
	}

	/** Registers a trigger, makes the event happen, and keeps what the first run of the trigger reads. */
	private void event(final String label, final Registration registration, final Runnable happen) {
		final Trigger trigger = new Trigger();
		final Trigger nested = new Trigger();
		final String[] rows = new String[1];
		trigger.addCondition((globals, scope) -> {
			if (rows[0] == null) {
				rows[0] = read(scope);
				this.table.put(label, rows[0]);
			}
			return true;
		});
		nested.addCondition((globals, scope) -> {
			check(label + " in TriggerEvaluate", rows[0], read(scope));
			return true;
		});
		nested.addAction((JassFunction) (arguments, globals, scope) -> {
			check(label + " in TriggerExecute", rows[0], read(scope));
			return null;
		});
		trigger.addAction((JassFunction) (arguments, globals, scope) -> {
			if (this.readAgain.stream().anyMatch(again -> again instanceof Again && ((Again) again).label.equals(label))) {
				return null;
			}
			check(label + " in the action", rows[0], read(scope));
			call(scope, "TriggerEvaluate", nested);
			call(scope, "TriggerExecute", nested);
			this.readAgain.add(new Again(label, () -> check(label + " after a wait", rows[0], read(scope))));
			return null;
		});
		registration.register(trigger);
		if (this.insideAnother) {
			final Trigger outer = new Trigger();
			outer.addAction((JassFunction) (arguments, globals, scope) -> {
				happen.run();
				return null;
			});
			call(TriggerExecutionScope.EMPTY, "TriggerRegisterUnitEvent", outer, this.enemy,
					JassGameEventsWar3.EVENT_UNIT_ISSUED_TARGET_ORDER);
			this.enemy.fireOrderEvents(this.game, new COrderTargetWidget(1, 0, OrderIds.smart,
					this.soldier.getHandleId(), false));
			outer.destroy();
		}
		else {
			happen.run();
		}
		this.game.update();
		trigger.destroy();
		this.table.putIfAbsent(label, "does not come");
	}

	private static final class Again implements Runnable {
		private final String label;
		private final Runnable read;

		private Again(final String label, final Runnable read) {
			this.label = label;
			this.read = read;
		}

		@Override
		public void run() {
			this.read.run();
		}
	}

	private void register(final String name, final Trigger trigger, final Object... arguments) {
		final Object[] all = new Object[arguments.length + 1];
		all[0] = trigger;
		System.arraycopy(arguments, 0, all, 1, arguments.length);
		call(TriggerExecutionScope.EMPTY, name, all);
	}

	/** The event of a unit and the one of its player. */
	private void unitEvent(final String event, final String how, final CUnit unit, final Runnable happen) {
		final String unitEvent = "EVENT_UNIT_" + event;
		event(unitEvent + how, trigger -> register("TriggerRegisterUnitEvent", trigger, unit,
				JassGameEventsWar3.valueOf(unitEvent)), happen);
		playerUnitEvent("EVENT_PLAYER_" + (event.startsWith("HERO_") ? "" : "UNIT_") + event, how, unit, happen);
	}

	private void playerUnitEvent(final String event, final String how, final CUnit unit, final Runnable happen) {
		event(event + how, trigger -> register("TriggerRegisterPlayerUnitEvent", trigger,
				this.game.getPlayer(unit.getPlayerIndex()), JassGameEventsWar3.valueOf(event), null), happen);
	}

	private void playerEvent(final String event, final Runnable happen) {
		event(event, trigger -> register("TriggerRegisterPlayerEvent", trigger, this.game.getPlayer(0),
				JassGameEventsWar3.valueOf(event)), happen);
	}

	/** Calls one of the methods that fire events, which only the simulation itself calls. */
	private static void fire(final String owner, final String method, final Object... arguments) {
		try {
			for (final Method declared : Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation." + owner).getDeclaredMethods()) {
				if (declared.getName().equals(method) && (declared.getParameterCount() == arguments.length)) {
					declared.setAccessible(true);
					declared.invoke(null, arguments);
					return;
				}
			}
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
		throw new IllegalStateException("no " + method);
	}

	private void everythingHappens() {
		this.game.update();
		final CPlayer player = this.game.getPlayer(0);
		final CPlayer other = this.game.getPlayer(1);
		orders();
		spells();
		combat(player);
		heroes();
		items();
		production();
		owners(player, other);
		playersAndGame(player, other);
		for (int i = 0; i < 40; i++) {
			this.game.update();
		}
		this.readAgain.forEach(Runnable::run);
	}

	private void orders() {
		unitEvent("ISSUED_ORDER", "", this.soldier, () -> this.soldier.fireOrderEvents(this.game,
				new COrderNoTarget(0, 0, OrderIds.holdposition, false)));
		unitEvent("ISSUED_POINT_ORDER", "", this.soldier, () -> this.soldier.fireOrderEvents(this.game,
				new COrderTargetPoint(0, 0, OrderIds.move, new AbilityPointTarget(1280, 1408), false)));
		unitEvent("ISSUED_TARGET_ORDER", " at a unit", this.soldier, () -> this.soldier.fireOrderEvents(this.game,
				new COrderTargetWidget(0, 0, OrderIds.smart, this.hero.getHandleId(), false)));
		unitEvent("ISSUED_TARGET_ORDER", " at an item", this.soldier, () -> this.soldier.fireOrderEvents(this.game,
				new COrderTargetWidget(0, 0, OrderIds.smart, this.item.getHandleId(), false)));
		event("command event", trigger -> register("TriggerRegisterCommandEvent", trigger, id("AHtb").getValue(), ""),
				() -> this.game.getCommandEvents().fire(this.globals, this.mage, id("AHtb"), OrderIds.thunderbolt));
	}

	private void spells() {
		final CAbility bolt = this.mage.getAbilityByRawcode(id("AHtb"));
		for (final String phase : new String[] { "CHANNEL", "CAST", "EFFECT", "ENDCAST", "FINISH" }) {
			final JassGameEventsWar3 event = JassGameEventsWar3.valueOf("EVENT_UNIT_SPELL_" + phase);
			unitEvent("SPELL_" + phase, " at a unit", this.mage,
					() -> this.mage.fireSpellEvents(this.game, event, bolt, this.building));
		}
		final JassGameEventsWar3 effect = JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT;
		unitEvent("SPELL_EFFECT", " at an item", this.mage,
				() -> this.mage.fireSpellEvents(this.game, effect, bolt, this.item));
		unitEvent("SPELL_EFFECT", " at a destructable", this.mage,
				() -> this.mage.fireSpellEvents(this.game, effect, bolt, this.tree));
		unitEvent("SPELL_EFFECT", " at a point", this.mage, () -> this.mage.fireSpellEvents(this.game, effect, bolt,
				new AbilityPointTarget(1280, 1408)));
		unitEvent("SPELL_EFFECT", " without a target", this.mage,
				() -> this.mage.fireSpellEvents(this.game, effect, bolt, null));
	}

	private void combat(final CPlayer player) {
		unitEvent("ATTACKED", "", this.soldier, () -> this.soldier.fireAttackedEvents(this.game, this.enemy));
		event("EVENT_UNIT_ACQUIRED_TARGET", trigger -> register("TriggerRegisterUnitEvent", trigger, this.soldier,
				JassGameEventsWar3.EVENT_UNIT_ACQUIRED_TARGET),
				() -> this.soldier.fireAcquiredTargetEvents(this.game, this.enemy));
		event("EVENT_UNIT_TARGET_IN_RANGE", trigger -> register("TriggerRegisterUnitInRange", trigger, this.enemy,
				200f, null), () -> this.soldier.setPointAndCheckUnstuck(3000, 1100, this.game));
		unitEvent("DAMAGING", "", this.soldier, () -> hit(this.soldier));
		unitEvent("DAMAGED", "", this.soldier, () -> hit(this.soldier));
		event("EVENT_UNIT_STATE_LIMIT", trigger -> register("TriggerRegisterUnitStateEvent", trigger, this.soldier,
				CUnitState.LIFE, CLimitOp.LESS_THAN, 100f), () -> this.soldier.setLife(this.game, 50));
		final CUnit victim = unit("victim", "x005", 0, 2000, 2000);
		event("EVENT_UNIT_DEATH", trigger -> register("TriggerRegisterUnitEvent", trigger, victim,
				JassGameEventsWar3.EVENT_UNIT_DEATH), () -> kill(victim));
		final CUnit second = unit("victim", "x005", 0, 2000, 2000);
		playerUnitEvent("EVENT_PLAYER_UNIT_DEATH", "", second, () -> kill(second));
		final CUnit third = unit("victim", "x005", 0, 2000, 2000);
		event("EVENT_WIDGET_DEATH of a unit", trigger -> register("TriggerRegisterDeathEvent", trigger, third),
				() -> kill(third));
		event("EVENT_WIDGET_DEATH of a destructable",
				trigger -> register("TriggerRegisterDeathEvent", trigger, this.tree),
				() -> this.tree.setLife(this.game, 0));
		unitEvent("DECAY", "", second, () -> fire("CUnitDeath", "fireDecayEvents", second, this.game));
	}

	private void kill(final CUnit unit) {
		call(TriggerExecutionScope.EMPTY, "UnitDamageTarget", this.enemy, unit, 1000f, true, false,
				CAttackType.NORMAL, null, null);
	}

	private void hit(final CUnit unit) {
		call(TriggerExecutionScope.EMPTY, "UnitDamageTarget", this.enemy, unit, 10f, true, false, CAttackType.NORMAL,
				null, null);
	}

	private void heroes() {
		unitEvent("HERO_LEVEL", "", this.hero, () -> this.hero.fireHeroLevelEvents(this.game));
		unitEvent("HERO_SKILL", "", this.hero, () -> this.hero.fireHeroSkillEvents(this.game, id("AHds"), 2));
		unitEvent("HERO_REVIVABLE", "", this.hero, () -> this.hero.fireHeroRevivableEvents(this.game));
		for (final String phase : new String[] { "START", "CANCEL", "FINISH" }) {
			unitEvent("HERO_REVIVE_" + phase, "", this.hero,
					() -> this.hero.fireHeroReviveEvents(this.game,
							JassGameEventsWar3.valueOf("EVENT_UNIT_HERO_REVIVE_" + phase),
							JassGameEventsWar3.valueOf("EVENT_PLAYER_HERO_REVIVE_" + phase)));
		}
	}

	private void items() {
		unitEvent("PICKUP_ITEM", "", this.hero, () -> this.hero.firePickUpItemEvents(this.game, this.item));
		unitEvent("USE_ITEM", "", this.hero, () -> this.hero.fireUseItemEvents(this.game, this.item));
		unitEvent("DROP_ITEM", "", this.hero, () -> this.hero.fireDropItemEvents(this.game, this.item));
		unitEvent("STACK_ITEM", "", this.hero,
				() -> this.hero.fireStackItemEvents(this.game, this.item, this.potion, 3));
		unitEvent("EQUIP_ITEM", "", this.hero, () -> this.hero.fireEquipItemEvents(this.game, this.item));
		unitEvent("UNEQUIP_ITEM", "", this.hero, () -> this.hero.fireUnequipItemEvents(this.game, this.item));
		unitEvent("SELL_ITEM", "", this.building,
				() -> CShopEvents.fireSellItemEvents(this.game, this.building, this.item, this.hero));
		unitEvent("PAWN_ITEM", "", this.hero,
				() -> CShopEvents.firePawnItemEvents(this.game, this.hero, this.item, this.building));
		unitEvent("SELL", "", this.building,
				() -> CShopEvents.fireSellEvents(this.game, this.building, this.mage, this.hero));
	}

	private void production() {
		playerUnitEvent("EVENT_PLAYER_UNIT_CONSTRUCT_START", "", this.building,
				() -> this.game.unitConstructedEvent(this.soldier, this.building));
		for (final String event : new String[] { "EVENT_UNIT_CONSTRUCT_CANCEL", "EVENT_PLAYER_UNIT_CONSTRUCT_CANCEL" }) {
			final CUnit cancelled = unit("cancelled", "x0b2", 0, 2560, 2560);
			final boolean ofUnit = event.startsWith("EVENT_UNIT");
			event(event, trigger -> register(ofUnit ? "TriggerRegisterUnitEvent" : "TriggerRegisterPlayerUnitEvent",
					trigger, ofUnit ? cancelled : this.game.getPlayer(0), JassGameEventsWar3.valueOf(event), null),
					() -> fire("CUnitProduction", "cancelConstruction", cancelled, this.game));
		}
		unitEvent("CONSTRUCT_FINISH", "", this.building, () -> this.building.fireConstructFinishEvents(this.game));
		for (final String phase : new String[] { "START", "CANCEL" }) {
			unitEvent("TRAIN_" + phase, "", this.building,
					() -> fire("CUnitEvents", "fireTrainEvents", this.building, this.game,
							JassGameEventsWar3.valueOf("EVENT_UNIT_TRAIN_" + phase),
							JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_TRAIN_" + phase), id("x001")));
			unitEvent("RESEARCH_" + phase, "", this.building,
					() -> fire("CUnitEvents", "fireResearchEvents", this.building, this.game,
							JassGameEventsWar3.valueOf("EVENT_UNIT_RESEARCH_" + phase),
							JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_RESEARCH_" + phase), id("Rx01")));
		}
		unitEvent("TRAIN_FINISH", "", this.building,
				() -> this.building.fireTrainFinishEvents(this.game, this.mage));
		unitEvent("RESEARCH_FINISH", "", this.building,
				() -> this.building.fireResearchFinishEvents(this.game, id("Rx01")));
		for (final String phase : new String[] { "START", "CANCEL", "FINISH" }) {
			unitEvent("UPGRADE_" + phase, "", this.building,
					() -> fire("CUnitEvents", "firePlayerThenUnitEvents", this.building, this.game,
							JassGameEventsWar3.valueOf("EVENT_UNIT_UPGRADE_" + phase),
							JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_UPGRADE_" + phase)));
		}
		unitEvent("LOADED", "", this.soldier, () -> this.soldier.fireLoadedEvents(this.game, this.building));
		unitEvent("SUMMON", "", this.hero, () -> {
			this.hero.fireSummonEvents(this.game);
			this.game.getPlayer(0).fireUnitSummonEvents(this.hero, this.mage);
		});
	}

	private void owners(final CPlayer player, final CPlayer other) {
		unitEvent("CHANGE_OWNER", "", this.soldier,
				() -> fire("CUnitEvents", "fireChangeOwnerEvents", this.soldier, this.game, other, player));
		this.enemy.setPointAndCheckUnstuck(this.soldier.getX() + 100, this.soldier.getY(), this.game);
		call(TriggerExecutionScope.EMPTY, "SetUnitRescuable", this.soldier, other, true);
		event("EVENT_UNIT_RESCUED", trigger -> register("TriggerRegisterUnitEvent", trigger, this.soldier,
				JassGameEventsWar3.EVENT_UNIT_RESCUED), () -> { });
		call(TriggerExecutionScope.EMPTY, "SetUnitRescuable", this.soldier, other, false);
		playerUnitEvent("EVENT_PLAYER_UNIT_RESCUED", "", this.soldier,
				() -> player.fireUnitRescuedEvents(this.soldier, this.enemy));
		for (final String phase : new String[] { "SELECTED", "DESELECTED" }) {
			event("EVENT_UNIT_" + phase, trigger -> register("TriggerRegisterUnitEvent", trigger, this.enemy,
					JassGameEventsWar3.valueOf("EVENT_UNIT_" + phase)),
					() -> this.enemy.fireSelectionEvents(this.game, player, phase.equals("SELECTED")));
			event("EVENT_PLAYER_UNIT_" + phase, trigger -> register("TriggerRegisterPlayerUnitEvent", trigger,
					player, JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_" + phase), null),
					() -> this.enemy.fireSelectionEvents(this.game, player, phase.equals("SELECTED")));
		}
	}

	private void playersAndGame(final CPlayer player, final CPlayer other) {
		for (final String event : new String[] { "EVENT_PLAYER_DEFEAT", "EVENT_PLAYER_VICTORY", "EVENT_PLAYER_LEAVE" }) {
			playerEvent(event, () -> player.firePlayerEvents(CommonTriggerExecutionScope::triggerPlayerScope,
					JassGameEventsWar3.valueOf(event)));
		}
		for (final String event : new String[] { "EVENT_PLAYER_END_CINEMATIC", "EVENT_PLAYER_ARROW_LEFT_DOWN", "EVENT_PLAYER_ARROW_LEFT_UP",
				"EVENT_PLAYER_ARROW_RIGHT_DOWN", "EVENT_PLAYER_ARROW_RIGHT_UP", "EVENT_PLAYER_ARROW_DOWN_DOWN",
				"EVENT_PLAYER_ARROW_DOWN_UP", "EVENT_PLAYER_ARROW_UP_DOWN", "EVENT_PLAYER_ARROW_UP_UP" }) {
			playerEvent(event, () -> commands().issueGuiPlayerEvent(JassGameEventsWar3.valueOf(event).getEventId()));
		}
		for (final String event : new String[] { "EVENT_PLAYER_MOUSE_DOWN", "EVENT_PLAYER_MOUSE_UP",
				"EVENT_PLAYER_MOUSE_MOVE" }) {
			playerEvent(event, () -> commands()
					.mouseEvent(JassGameEventsWar3.valueOf(event).getEventId(), 640, 768, 1));
		}
		event("EVENT_PLAYER_CHAT", trigger -> register("TriggerRegisterPlayerChatEvent", trigger, player, "-go",
				false), () -> player.fireChatEvents("-go home"));
		event("EVENT_PLAYER_STATE_LIMIT", trigger -> register("TriggerRegisterPlayerStateEvent", trigger, player,
				CPlayerState.RESOURCE_GOLD, CLimitOp.GREATER_THAN, 4000f),
				() -> player.setGold(player.getGold() < 5000 ? 5000 : 6000));
		event("EVENT_PLAYER_ALLIANCE_CHANGED", trigger -> register("TriggerRegisterPlayerAllianceChange", trigger,
				player, CAllianceType.HELP_REQUEST),
				() -> player.setAlliance(other, CAllianceType.HELP_REQUEST,
						!player.hasAlliance(1, CAllianceType.HELP_REQUEST)));
		event("EVENT_PLAYER_KEY_DOWN", trigger -> register("BlzTriggerRegisterPlayerKeyEvent", trigger, player,
				key(), 2, true), () -> player.fireKeyEvents(65, 2, true));
		event("EVENT_PLAYER_KEY_UP", trigger -> register("BlzTriggerRegisterPlayerKeyEvent", trigger, player,
				key(), 0, false), () -> player.fireKeyEvents(65, 0, false));
		event("EVENT_PLAYER_SYNC_DATA", trigger -> register("BlzTriggerRegisterPlayerSyncEvent", trigger, player,
				"own", false), () -> player.fireSyncEvents("own", "data"));

		final CTimerJass timer = named("timer", new CTimerJass(this.game.getHandleIdAllocator().createHandleId()));
		event("timer", trigger -> register("TriggerRegisterTimerExpireEvent", trigger, timer),
				() -> timer.onFire(this.game));
		event("EVENT_GAME_TIMER_EXPIRED", trigger -> register("TriggerRegisterTimerEvent", trigger, 0.01f, false),
				() -> { });
		event("EVENT_GAME_STATE_LIMIT", trigger -> register("TriggerRegisterGameStateEvent", trigger,
				CGameState.TIME_OF_DAY, CLimitOp.EQUAL, 20f), () -> this.game.setGameTimeOfDay(20));
		event("EVENT_GAME_VARIABLE_LIMIT", trigger -> register("TriggerRegisterVariableEvent", trigger, "own",
				CLimitOp.EQUAL, 1f), () -> this.globals.scriptVariableChanged("own", 0, 1));
		for (final String event : new String[] { "EVENT_GAME_LOADED", "EVENT_GAME_SAVE", "EVENT_GAME_SHOW_SKILL",
				"EVENT_GAME_BUILD_SUBMENU" }) {
			event(event, trigger -> register("TriggerRegisterGameEvent", trigger, JassGameEventsWar3.valueOf(event)),
					() -> this.game.fireGameEvent(JassGameEventsWar3.valueOf(event)));
		}
		final CRegion region = named("region", new CRegion());
		region.addRect(new Rectangle(3500, 3500, 256, 256), this.game.getRegionManager());
		event("EVENT_GAME_ENTER_REGION", trigger -> register("TriggerRegisterEnterRegion", trigger, region, null),
				() -> this.mage.setPointAndCheckUnstuck(3600, 3600, this.game));
		event("EVENT_GAME_LEAVE_REGION", trigger -> register("TriggerRegisterLeaveRegion", trigger, region, null),
				() -> this.mage.setPointAndCheckUnstuck(1000, 3000, this.game));
		final CTrackable trackable = named("trackable", new CTrackable("", 0, 0, 0));
		event("EVENT_GAME_TRACKABLE_HIT", trigger -> register("TriggerRegisterTrackableHitEvent", trigger,
				trackable), () -> trackable.hit(this.globals));
		event("EVENT_GAME_TRACKABLE_TRACK", trigger -> register("TriggerRegisterTrackableTrackEvent", trigger,
				trackable), () -> trackable.track(this.globals));
		final CScriptDialog dialog = named("dialog", new CScriptDialog(this.globals, null, null));
		final CScriptDialogButton button = named("button", new CScriptDialogButton(null, null, "own", 0));
		event("EVENT_DIALOG_CLICK", trigger -> register("TriggerRegisterDialogEvent", trigger, dialog),
				() -> button.click(dialog, player, false));
		event("EVENT_DIALOG_BUTTON_CLICK", trigger -> register("TriggerRegisterDialogButtonEvent", trigger, button),
				() -> button.click(dialog, player, false));
	}

	private Object key() {
		if (this.globals.getHandleType("oskeytype") == null) {
			this.globals.loadTypeDefinition("oskeytype", "handle");
		}
		return this.world.program.getJassNativeManager()
				.convertedConstant(this.globals.getHandleType("oskeytype"), 65).getJavaValue();
	}

	private CPlayerUnitOrderExecutor commands() {
		return new CPlayerUnitOrderExecutor(this.game, 0);
	}

	@Test
	void everyEventHasItsOwnResponsesAndNoOthers() throws Exception {
		everythingHappens();
		final Map<String, String> alone = new LinkedHashMap<>(this.table);
		newWorld();
		this.insideAnother = true;
		everythingHappens();
		for (final Map.Entry<String, String> row : alone.entrySet()) {
			check(row.getKey() + " inside another event", row.getValue(), this.table.get(row.getKey()));
		}
		assertEquals("", String.join("\n", this.faults));
		final Map<String, String> expected = expected();
		final Map<String, String> found = new TreeMap<>();
		alone.forEach((event, row) -> {
			final String itself = "GetTriggerEventId=" + event.split(" ")[0];
			found.put(event, row.startsWith(itself) ? row.substring(itself.length()).trim()
					: row.startsWith("GetTriggerEventId=") ? row : "no event " + row);
		});
		assertEquals(lines(expected), lines(found));

		final Set<String> notMade = new TreeSet<>();
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			if (!event.name().startsWith("EVENT_UNKNOWN_") && found.keySet().stream().noneMatch(name -> name.split(" ")[0].equals(event.name()))) {
				notMade.add(event.name());
			}
		}
		assertEquals(NOT_MADE, String.join(" ", notMade));
	}

	private static Map<String, String> expected() {
		final Map<String, String> expected = new TreeMap<>();
		for (final String line : TABLE) {
			final String[] parts = line.split(" -> ?", 2);
			for (final String event : parts[0].split(", ")) {
				expected.put(event.replace("[PLAYER_]HERO", "PLAYER_HERO").replace("[PLAYER_]", "PLAYER_"), parts[1]);
				expected.put(event.replace("[PLAYER_]HERO", "UNIT_HERO").replace("[PLAYER_]", ""), parts[1]);
			}
		}
		return expected;
	}

	private static String lines(final Map<String, String> rows) {
		final StringBuilder lines = new StringBuilder();
		rows.forEach((event, row) -> lines.append(event).append(": ").append(row).append('\n'));
		return lines.toString();
	}
}
