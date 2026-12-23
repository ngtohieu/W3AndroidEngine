package com.etheller.warsmash.parsers.jass.scope;

import java.util.Map;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton.JassOrderButtonType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

public class CommonTriggerExecutionScope extends TriggerExecutionScope implements Cloneable {
	private CUnit triggeringUnit;
	private CUnit filterUnit;
	private CUnit enumUnit;
	private CDestructable filterDestructable;
	private CDestructable enumDestructable;
	private CItem filterItem;
	private CItem enumItem;
	private CPlayerJass filterPlayer;
	private CPlayerJass enumPlayer;
	private CTimer expiringTimer;
	private CUnit enteringUnit;
	private CUnit leavingUnit;
	private CRegion triggeringRegion;
	private CPlayerJass triggeringPlayer;
	private CUnit levelingUnit;
	private CUnit learningUnit;
	private int learnedSkill;
	private int learnedSkillLevel;
	private CUnit revivableUnit;
	private CUnit revivingUnit;
	private CUnit attacker;
	private CUnit eventTargetUnit;
	private CUnit rescuer;
	private CUnit dyingUnit;
	private CUnit killingUnit;
	private CUnit decayingUnit;
	private CUnit constructingStructure;
	private CUnit cancelledStructure;
	private CUnit constructedStructure;
	private CUnit researchingUnit;
	private int researched;
	private int trainedUnitType;
	private CUnit trainedUnit;
	private CUnit detectedUnit;
	private CUnit summoningUnit;
	private CUnit summonedUnit;
	private CUnit transportUnit;
	private CUnit loadedUnit;
	private CUnit sellingUnit;
	private CUnit soldUnit;
	private CUnit buyingUnit;
	private CItem soldItem;
	private CUnit changingUnit;
	private CPlayerJass changingUnitPrevOwner;
	private CUnit manipulatingUnit;
	private CItem manipulatedItem;
	private CItem absorbingItem;
	private CItem stackingItemSource;
	private CItem stackingItemTarget;
	private int stackingItemTargetPreviousCharges;
	private CUnit orderedUnit;
	private int issuedOrderId;
	private float orderPointX;
	private float orderPointY;
	private CWidget orderTarget;
	private CDestructable orderTargetDestructable;
	private CItem orderTargetItem;
	private CUnit orderTargetUnit;
	private CWidget triggerWidget;
	private CScriptDialog clickedDialog;
	private CScriptDialogButton clickedButton;
	private CTrackable triggeringTrackable;
	private CAbility spellAbility;
	private CUnit spellAbilityUnit;
	private CUnit spellTargetUnit;
	private CDestructable spellTargetDestructable;
	private CItem spellTargetItem;
	private AbilityPointTarget spellTargetPoint;
	private War3ID spellAbilityId;
	private int spellAbilityOrderId; // Warsmash only
	private JassOrderButtonType spellAbilityTargetType; // Warsmash only
	private COrderButton spellAbilityOrderCommandCard; // Warsmash only
	private String enumFilePath; // Warsmash only
	private Map<String, Object> triggerLocalStore; // warsmash only
	private int triggerCastId; // Warsmash only
	private float damageTaken;
	private CDamageEvent damageEvent;
	private String syncPrefix;
	private String syncData;
	private int keyCode;
	private int keyMetaKeys;
	private boolean keyDown;
	private Object frame;
	private int frameEventType;
	private float frameValue;
	private String frameText;
	private CUnit damageSource;
	private String chatString;
	private String chatStringMatched;
	private float mouseX;
	private float mouseY;
	private int mouseButton;

	private JassGameEventsWar3 triggerEventId;
	private CUnitState eventUnitState;
	private CGameState eventGameState;
	private CPlayerState eventPlayerState;

	/** Whether something still to run holds this scope, see {@link #nextFilterScope}. */
	@SavedTransient
	private boolean kept;
	/** See {@link #isChanged}. */
	@SavedTransient
	private boolean changed;

	public CommonTriggerExecutionScope(final Trigger triggeringTrigger) {
		super(triggeringTrigger);
	}

	@Override
	public void keep() {
		this.kept = true;
	}

	/** Whether a script changed what this scope tells, so that it is not for the next event any more. */
	public boolean isChanged() {
		return this.changed;
	}

	/**
	 * The scope a native reads event responses from. A thread outside any event (map main, config, ExecuteFunc,
	 * TriggerExecute) has a plain scope: its responses are empty, as in the original, not an error.
	 */
	public static CommonTriggerExecutionScope of(final TriggerExecutionScope scope) {
		if (scope instanceof CommonTriggerExecutionScope) {
			return (CommonTriggerExecutionScope) scope;
		}
		return new CommonTriggerExecutionScope(scope == null ? null : scope.getTriggeringTrigger());
	}

	public CommonTriggerExecutionScope(final Trigger triggeringTrigger, final TriggerExecutionScope parentScope) {
		super(triggeringTrigger);
		if (parentScope instanceof CommonTriggerExecutionScope) {
			copyFrom((CommonTriggerExecutionScope) parentScope);
		}
	}

	public CommonTriggerExecutionScope(final CommonTriggerExecutionScope parentScope) {
		super(parentScope.getTriggeringTrigger());
		copyFrom(parentScope);
	}

	/**
	 * What the constructor with a parent makes, with every field of the parent as it is now, for the scopes made
	 * once for each unit of an enumeration: one copy of the object instead of a store for each of its fields.
	 */
	private static CommonTriggerExecutionScope derive(final TriggerExecutionScope parentScope) {
		if (parentScope instanceof CommonTriggerExecutionScope) {
			try {
				final CommonTriggerExecutionScope scope = (CommonTriggerExecutionScope) ((CommonTriggerExecutionScope) parentScope)
						.clone();
				scope.kept = false;
				scope.changed = false;
				return scope;
			}
			catch (final CloneNotSupportedException e) {
				throw new IllegalStateException(e);
			}
		}
		return new CommonTriggerExecutionScope(parentScope.getTriggeringTrigger());
	}

	private void copyFrom(final CommonTriggerExecutionScope parentScope) {
		this.triggeringUnit = parentScope.triggeringUnit;
		this.filterUnit = parentScope.filterUnit;
		this.enumUnit = parentScope.enumUnit;
		this.filterDestructable = parentScope.filterDestructable;
		this.enumDestructable = parentScope.enumDestructable;
		this.filterItem = parentScope.filterItem;
		this.enumItem = parentScope.enumItem;
		this.filterPlayer = parentScope.filterPlayer;
		this.enumPlayer = parentScope.enumPlayer;
		this.expiringTimer = parentScope.expiringTimer;
		this.enteringUnit = parentScope.enteringUnit;
		this.leavingUnit = parentScope.leavingUnit;
		this.triggeringRegion = parentScope.triggeringRegion;
		this.triggeringPlayer = parentScope.triggeringPlayer;
		this.levelingUnit = parentScope.levelingUnit;
		this.learningUnit = parentScope.learningUnit;
		this.learnedSkill = parentScope.learnedSkill;
		this.learnedSkillLevel = parentScope.learnedSkillLevel;
		this.revivableUnit = parentScope.revivableUnit;
		this.revivingUnit = parentScope.revivingUnit;
		this.spellAbility = parentScope.spellAbility;
		this.spellAbilityUnit = parentScope.spellAbilityUnit;
		this.spellTargetUnit = parentScope.spellTargetUnit;
		this.spellTargetDestructable = parentScope.spellTargetDestructable;
		this.spellTargetItem = parentScope.spellTargetItem;
		this.spellTargetPoint = parentScope.spellTargetPoint;
		this.spellAbilityId = parentScope.spellAbilityId;
		this.spellAbilityOrderId = parentScope.spellAbilityOrderId;
		this.triggerCastId = parentScope.triggerCastId;
		this.attacker = parentScope.attacker;
		this.eventTargetUnit = parentScope.eventTargetUnit;
		this.rescuer = parentScope.rescuer;
		this.dyingUnit = parentScope.dyingUnit;
		this.killingUnit = parentScope.killingUnit;
		this.decayingUnit = parentScope.decayingUnit;
		this.constructingStructure = parentScope.constructingStructure;
		this.cancelledStructure = parentScope.cancelledStructure;
		this.constructedStructure = parentScope.constructedStructure;
		this.researchingUnit = parentScope.researchingUnit;
		this.researched = parentScope.researched;
		this.trainedUnitType = parentScope.trainedUnitType;
		this.trainedUnit = parentScope.trainedUnit;
		this.detectedUnit = parentScope.detectedUnit;
		this.summoningUnit = parentScope.summoningUnit;
		this.summonedUnit = parentScope.summonedUnit;
		this.transportUnit = parentScope.transportUnit;
		this.loadedUnit = parentScope.loadedUnit;
		this.sellingUnit = parentScope.sellingUnit;
		this.soldUnit = parentScope.soldUnit;
		this.buyingUnit = parentScope.buyingUnit;
		this.soldItem = parentScope.soldItem;
		this.changingUnit = parentScope.changingUnit;
		this.changingUnitPrevOwner = parentScope.changingUnitPrevOwner;
		this.manipulatingUnit = parentScope.manipulatingUnit;
		this.manipulatedItem = parentScope.manipulatedItem;
		this.absorbingItem = parentScope.absorbingItem;
		this.stackingItemSource = parentScope.stackingItemSource;
		this.stackingItemTarget = parentScope.stackingItemTarget;
		this.stackingItemTargetPreviousCharges = parentScope.stackingItemTargetPreviousCharges;
		this.orderedUnit = parentScope.orderedUnit;
		this.issuedOrderId = parentScope.issuedOrderId;
		this.orderPointX = parentScope.orderPointX;
		this.orderPointY = parentScope.orderPointY;
		this.orderTarget = parentScope.orderTarget;
		this.orderTargetDestructable = parentScope.orderTargetDestructable;
		this.orderTargetItem = parentScope.orderTargetItem;
		this.orderTargetUnit = parentScope.orderTargetUnit;
		this.triggerWidget = parentScope.triggerWidget;
		this.clickedDialog = parentScope.clickedDialog;
		this.clickedButton = parentScope.clickedButton;
		this.triggeringTrackable = parentScope.triggeringTrackable;
		this.spellAbilityTargetType = parentScope.spellAbilityTargetType;
		this.spellAbilityOrderCommandCard = parentScope.spellAbilityOrderCommandCard;
		this.enumFilePath = parentScope.enumFilePath;
		this.triggerLocalStore = parentScope.triggerLocalStore;
		this.triggerEventId = parentScope.triggerEventId;
		this.eventUnitState = parentScope.eventUnitState;
		this.eventGameState = parentScope.eventGameState;
		this.eventPlayerState = parentScope.eventPlayerState;
		this.damageTaken = parentScope.damageTaken;
		this.damageEvent = parentScope.damageEvent;
		this.syncPrefix = parentScope.syncPrefix;
		this.syncData = parentScope.syncData;
		this.keyCode = parentScope.keyCode;
		this.keyMetaKeys = parentScope.keyMetaKeys;
		this.keyDown = parentScope.keyDown;
		this.frame = parentScope.frame;
		this.frameEventType = parentScope.frameEventType;
		this.frameValue = parentScope.frameValue;
		this.frameText = parentScope.frameText;
		this.damageSource = parentScope.damageSource;
		this.chatString = parentScope.chatString;
		this.chatStringMatched = parentScope.chatStringMatched;
		this.mouseX = parentScope.mouseX;
		this.mouseY = parentScope.mouseY;
		this.mouseButton = parentScope.mouseButton;
	}

	public CUnit getEnumUnit() {
		return this.enumUnit;
	}

	public CUnit getTriggeringUnit() {
		return this.triggeringUnit;
	}

	public CWidget getTriggerWidget() {
		return this.triggerWidget;
	}

	public CUnit getFilterUnit() {
		return this.filterUnit;
	}

	public CDestructable getFilterDestructable() {
		return this.filterDestructable;
	}

	public CDestructable getEnumDestructable() {
		return this.enumDestructable;
	}

	public CItem getFilterItem() {
		return this.filterItem;
	}

	public CItem getEnumItem() {
		return this.enumItem;
	}

	public CPlayerJass getFilterPlayer() {
		return this.filterPlayer;
	}

	public CPlayerJass getEnumPlayer() {
		return this.enumPlayer;
	}

	public CTimer getExpiringTimer() {
		return this.expiringTimer;
	}

	public CUnit getEnteringUnit() {
		return this.enteringUnit;
	}

	public CUnit getLeavingUnit() {
		return this.leavingUnit;
	}

	public CRegion getTriggeringRegion() {
		return this.triggeringRegion;
	}

	public CPlayerJass getTriggeringPlayer() {
		return this.triggeringPlayer;
	}

	/** Measured on 1.29: every unit event of a player has that player as its triggering player. */
	public void defaultTriggeringPlayer(final CPlayerJass player) {
		if (this.triggeringPlayer == null) {
			this.triggeringPlayer = player;
		}
	}

	/**
	 * Whether this script runs for the click of a dialog button that another player than the local one made. A click
	 * runs the map's triggers on every machine, but leaving the game is what only the clicking player's machine does.
	 */
	public boolean isDialogClickOfOtherPlayer(final int localPlayerIndex) {
		return (this.clickedButton != null) && (this.triggeringPlayer != null)
				&& (this.triggeringPlayer.getId() != localPlayerIndex);
	}

	public CUnit getLevelingUnit() {
		return this.levelingUnit;
	}

	public CUnit getLearningUnit() {
		return this.learningUnit;
	}

	public int getLearnedSkill() {
		return this.learnedSkill;
	}

	public int getLearnedSkillLevel() {
		return this.learnedSkillLevel;
	}

	public CUnit getRevivableUnit() {
		return this.revivableUnit;
	}

	public CUnit getRevivingUnit() {
		return this.revivingUnit;
	}

	public CUnit getAttacker() {
		return this.attacker;
	}

	public CUnit getEventTargetUnit() {
		return this.eventTargetUnit;
	}

	public CUnit getRescuer() {
		return this.rescuer;
	}

	public CUnit getDyingUnit() {
		return this.dyingUnit;
	}

	public CUnit getKillingUnit() {
		return this.killingUnit;
	}

	public CUnit getDecayingUnit() {
		return this.decayingUnit;
	}

	public CUnit getConstructingStructure() {
		return this.constructingStructure;
	}

	public CUnit getCancelledStructure() {
		return this.cancelledStructure;
	}

	public CUnit getConstructedStructure() {
		return this.constructedStructure;
	}

	public CUnit getResearchingUnit() {
		return this.researchingUnit;
	}

	public int getResearched() {
		return this.researched;
	}

	public int getTrainedUnitType() {
		return this.trainedUnitType;
	}

	public CUnit getTrainedUnit() {
		return this.trainedUnit;
	}

	public CUnit getDetectedUnit() {
		return this.detectedUnit;
	}

	public CUnit getSummoningUnit() {
		return this.summoningUnit;
	}

	public CUnit getSummonedUnit() {
		return this.summonedUnit;
	}

	public CUnit getTransportUnit() {
		return this.transportUnit;
	}

	public CUnit getLoadedUnit() {
		return this.loadedUnit;
	}

	public CUnit getSellingUnit() {
		return this.sellingUnit;
	}

	public CUnit getSoldUnit() {
		return this.soldUnit;
	}

	public CUnit getBuyingUnit() {
		return this.buyingUnit;
	}

	public CItem getSoldItem() {
		return this.soldItem;
	}

	public CUnit getChangingUnit() {
		return this.changingUnit;
	}

	public CPlayerJass getChangingUnitPrevOwner() {
		return this.changingUnitPrevOwner;
	}

	public CUnit getManipulatingUnit() {
		return this.manipulatingUnit;
	}

	public CItem getManipulatedItem() {
		return this.manipulatedItem;
	}

	public CItem getAbsorbingItem() {
		return this.absorbingItem;
	}

	public CItem getStackingItemSource() {
		return this.stackingItemSource;
	}

	public CItem getStackingItemTarget() {
		return this.stackingItemTarget;
	}

	public int getStackingItemTargetPreviousCharges() {
		return this.stackingItemTargetPreviousCharges;
	}

	public CUnit getOrderedUnit() {
		return this.orderedUnit;
	}

	public int getIssuedOrderId() {
		return this.issuedOrderId;
	}

	/** Measured on 1.29: only these two events have an order point; in any other one its location is null. */
	public boolean isPointOrderEvent() {
		return (this.triggerEventId == JassGameEventsWar3.EVENT_UNIT_ISSUED_POINT_ORDER)
				|| (this.triggerEventId == JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER);
	}

	public float getOrderPointX() {
		return this.orderPointX;
	}

	public float getOrderPointY() {
		return this.orderPointY;
	}

	public CWidget getOrderTarget() {
		return this.orderTarget;
	}

	public CDestructable getOrderTargetDestructable() {
		return this.orderTargetDestructable;
	}

	public CItem getOrderTargetItem() {
		return this.orderTargetItem;
	}

	public CUnit getOrderTargetUnit() {
		return this.orderTargetUnit;
	}

	public CScriptDialogButton getClickedButton() {
		return this.clickedButton;
	}

	public CScriptDialog getClickedDialog() {
		return this.clickedDialog;
	}

	public CTrackable getTriggeringTrackable() {
		return this.triggeringTrackable;
	}

	public JassGameEventsWar3 getTriggerEventId() {
		return this.triggerEventId;
	}

	public CUnitState getEventUnitState() {
		return this.eventUnitState;
	}

	public CGameState getEventGameState() {
		return this.eventGameState;
	}

	public CPlayerState getEventPlayerState() {
		return this.eventPlayerState;
	}

	public CUnit getSpellAbilityUnit() {
		return this.spellAbilityUnit;
	}

	public CUnit getSpellTargetUnit() {
		return this.spellTargetUnit;
	}

	public CItem getSpellTargetItem() {
		return this.spellTargetItem;
	}

	public CDestructable getSpellTargetDestructable() {
		return this.spellTargetDestructable;
	}

	public AbilityPointTarget getSpellTargetPoint() {
		return this.spellTargetPoint;
	}

	public CAbility getSpellAbility() {
		return this.spellAbility;
	}

	public War3ID getSpellAbilityId() {
		return this.spellAbilityId;
	}

	public int getSpellAbilityOrderId() {
		return this.spellAbilityOrderId;
	}

	public JassOrderButtonType getSpellAbilityTargetType() {
		return this.spellAbilityTargetType;
	}

	public COrderButton getSpellAbilityOrderCommandCard() {
		return this.spellAbilityOrderCommandCard;
	}

	public String getEnumFilePath() {
		return this.enumFilePath;
	}

	public Map<String, Object> getTriggerLocalStore() {
		return this.triggerLocalStore;
	}

	public int getTriggerCastId() {
		return this.triggerCastId;
	}

	public float getDamageTaken() {
		return this.damageTaken;
	}

	/** Whether the event being handled is that of a hit, the only events with a damage for a script to read. */
	public boolean isDamageEvent() {
		return (this.triggerEventId == JassGameEventsWar3.EVENT_UNIT_DAMAGED)
				|| (this.triggerEventId == JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED)
				|| (this.triggerEventId == JassGameEventsWar3.EVENT_UNIT_DAMAGING)
				|| (this.triggerEventId == JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING);
	}

	public void setDamageTaken(final float damageTaken) {
		// What this script set is not for the next one that would use the scope again.
		this.kept = true;
		this.changed = true;
		this.damageTaken = damageTaken;
		if (this.damageEvent != null) {
			this.damageEvent.setDamage(damageTaken);
		}
	}

	public CDamageEvent getDamageEvent() {
		return this.damageEvent;
	}

	public String getSyncPrefix() {
		return this.syncPrefix;
	}

	public String getSyncData() {
		return this.syncData;
	}

	public int getKeyCode() {
		return this.keyCode;
	}

	public int getKeyMetaKeys() {
		return this.keyMetaKeys;
	}

	public boolean isKeyDown() {
		return this.keyDown;
	}

	/** The frame of a frame event: the object the script frame handle wraps. */
	public Object getFrame() {
		return this.frame;
	}

	public int getFrameEventType() {
		return this.frameEventType;
	}

	public float getFrameValue() {
		return this.frameValue;
	}

	public String getFrameText() {
		return this.frameText;
	}

	public CUnit getDamageSource() {
		return this.damageSource;
	}

	public String getChatString() {
		return this.chatString;
	}

	public float getMouseX() {
		return this.mouseX;
	}

	public float getMouseY() {
		return this.mouseY;
	}

	public int getMouseButton() {
		return this.mouseButton;
	}

	public String getChatStringMatched() {
		return this.chatStringMatched;
	}

	public static CommonTriggerExecutionScope playerSyncScope(final Trigger trigger, final CPlayerJass player,
			final String prefix, final String data) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = player;
		scope.triggerEventId = JassGameEventsWar3.EVENT_PLAYER_SYNC_DATA;
		scope.syncPrefix = prefix;
		scope.syncData = data;
		return scope;
	}

	public static CommonTriggerExecutionScope playerKeyScope(final Trigger trigger, final CPlayerJass player,
			final int keyCode, final int metaKeys, final boolean down) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = player;
		scope.triggerEventId = down ? JassGameEventsWar3.EVENT_PLAYER_KEY_DOWN : JassGameEventsWar3.EVENT_PLAYER_KEY_UP;
		scope.keyCode = keyCode;
		scope.keyMetaKeys = metaKeys;
		scope.keyDown = down;
		return scope;
	}

	public static CommonTriggerExecutionScope frameScope(final Trigger trigger, final CPlayerJass player,
			final Object frame, final int eventType, final float value, final String text) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = player;
		scope.triggerEventId = JassGameEventsWar3.EVENT_GAME_CUSTOM_UI_FRAME;
		scope.frame = frame;
		scope.frameEventType = eventType;
		scope.frameValue = value;
		scope.frameText = text;
		return scope;
	}

	public static CommonTriggerExecutionScope playerChatScope(final Trigger trigger, final CPlayerJass player,
			final String chatString, final String chatStringMatched) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = player;
		scope.triggerEventId = JassGameEventsWar3.EVENT_PLAYER_CHAT;
		scope.chatString = chatString;
		scope.chatStringMatched = chatStringMatched;
		return scope;
	}

	/**
	 * Measured on 1.29: a group filter (and an enum callback) keeps the event responses of the code that enumerates,
	 * and an enumeration inside a filter does not change GetFilterUnit there; outside them it reads null.
	 */
	public static CommonTriggerExecutionScope filterScope(final TriggerExecutionScope parentScope,
			final CUnit filterUnit) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.filterUnit = filterUnit;
		return scope;
	}

	/**
	 * The same for the next unit of an enumeration: the scope of the unit before, unless a thread or a command that is
	 * still to run holds it.
	 *
	 * @param previous null for the first unit
	 */
	public static CommonTriggerExecutionScope nextFilterScope(final CommonTriggerExecutionScope previous,
			final TriggerExecutionScope parentScope, final CUnit filterUnit) {
		if ((previous == null) || previous.kept) {
			return filterScope(parentScope, filterUnit);
		}
		previous.filterUnit = filterUnit;
		return previous;
	}

	public static CommonTriggerExecutionScope enumScope(final TriggerExecutionScope parentScope, final CUnit enumUnit) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.enumUnit = enumUnit;
		return scope;
	}

	public static CommonTriggerExecutionScope filterScope(final TriggerExecutionScope parentScope,
			final CItem filterItem) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.filterItem = filterItem;
		return scope;
	}

	public static CommonTriggerExecutionScope enumScope(final TriggerExecutionScope parentScope, final CItem enumItem) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.enumItem = enumItem;
		return scope;
	}

	public static CommonTriggerExecutionScope filterScope(final TriggerExecutionScope parentScope,
			final CDestructable filterDestructable) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.filterDestructable = filterDestructable;
		return scope;
	}

	public static CommonTriggerExecutionScope enumScope(final TriggerExecutionScope parentScope,
			final CDestructable enumDestructable) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.enumDestructable = enumDestructable;
		// Measured on 1.29: in the action of EnumDestructablesInRect, GetFilterDestructable is the enumerated one too
		// (Reforged Human03 opens its barricades with KillDestructable(GetFilterDestructable())).
		scope.filterDestructable = enumDestructable;
		return scope;
	}

	public static CommonTriggerExecutionScope filterScope(final TriggerExecutionScope parentScope,
			final CPlayerJass filterPlayer) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.filterPlayer = filterPlayer;
		return scope;
	}

	public static CommonTriggerExecutionScope enumScope(final TriggerExecutionScope parentScope,
			final CPlayerJass enumPlayer) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.enumPlayer = enumPlayer;
		return scope;
	}

	public static CommonTriggerExecutionScope expiringTimer(final Trigger trigger, final CTimer cTimerJass) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.expiringTimer = cTimerJass;
		if (trigger != null) {
			scope.triggerEventId = JassGameEventsWar3.EVENT_GAME_TIMER_EXPIRED;
		}
		return scope;
	}

	/** The scope of the timer's last callback again, unless something still holds it or a script changed it. */
	public static CommonTriggerExecutionScope nextExpiringTimer(final CommonTriggerExecutionScope previous,
			final CTimer timer) {
		return (previous == null) || previous.kept ? expiringTimer(null, timer) : previous;
	}

	public static CommonTriggerExecutionScope timerEventScope(final Trigger trigger) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerEventId = JassGameEventsWar3.EVENT_GAME_TIMER_EXPIRED;
		return scope;
	}

	public static CommonTriggerExecutionScope unitEnterRegionScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final TriggerExecutionScope parentScope, final CUnit enteringUnit,
			final CRegion triggeringRegion) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, parentScope);
		scope.enteringUnit = enteringUnit;
		scope.triggeringUnit = enteringUnit;
		scope.triggeringRegion = triggeringRegion;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitLeaveRegionScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final TriggerExecutionScope parentScope, final CUnit leavingUnit,
			final CRegion triggeringRegion) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, parentScope);
		scope.leavingUnit = leavingUnit;
		scope.triggeringUnit = leavingUnit;
		scope.triggeringRegion = triggeringRegion;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSummonScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit summoner, final CUnit summoned, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = summoned;
		scope.summoningUnit = summoner;
		scope.summonedUnit = summoned;
		scope.triggeringPlayer = player;
		scope.triggerWidget = summoned;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitRescuedScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit unit, final CUnit rescuer, final CPlayerJass owner) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = unit;
		scope.rescuer = rescuer;
		scope.triggeringPlayer = owner;
		scope.triggerWidget = unit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitChangeOwnerScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit unit, final CPlayerJass newOwner, final CPlayerJass previousOwner) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = unit;
		scope.changingUnit = unit;
		scope.changingUnitPrevOwner = previousOwner;
		scope.triggeringPlayer = newOwner;
		scope.triggerWidget = unit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	/** On 1.29 the unit event gives no summoned unit: GetSummonedUnit is null there, unlike the player event. */
	public static CommonTriggerExecutionScope unitSummonerScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit summoner, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = summoner;
		scope.summoningUnit = summoner;
		scope.triggeringPlayer = player;
		scope.triggerWidget = summoner;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope simpleUnitScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit unit, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = unit;
		scope.triggeringPlayer = player;
		scope.triggerWidget = unit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope heroLevelScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit hero, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = hero;
		scope.triggeringUnit = hero;
		scope.levelingUnit = hero;
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope heroReviveScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit hero, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = hero;
		scope.triggeringUnit = hero;
		scope.revivingUnit = hero;
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope heroRevivableScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit hero, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = hero;
		scope.triggeringUnit = hero;
		scope.revivableUnit = hero;
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope heroSkillScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit hero, final int skill, final int skillLevel, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = hero;
		scope.triggeringUnit = hero;
		scope.triggeringPlayer = player;
		scope.learningUnit = hero;
		scope.learnedSkill = skill;
		scope.learnedSkillLevel = skillLevel;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitLoadedScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit loadedUnit, final CUnit transport) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = loadedUnit;
		scope.triggeringUnit = loadedUnit;
		scope.transportUnit = transport;
		scope.loadedUnit = loadedUnit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitDeathScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit dyingUnit, final CUnit killingUnit, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.dyingUnit = dyingUnit;
		scope.triggerWidget = dyingUnit;
		scope.triggeringUnit = dyingUnit;
		scope.killingUnit = killingUnit;
		scope.triggerEventId = triggerEventId;
		scope.triggeringPlayer = player;
		return scope;
	}

	public static CommonTriggerExecutionScope unitDecayScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit decayingUnit, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.decayingUnit = decayingUnit;
		scope.triggerWidget = decayingUnit;
		scope.triggeringUnit = decayingUnit;
		scope.triggerEventId = triggerEventId;
		scope.triggeringPlayer = player;
		return scope;
	}

	public static CommonTriggerExecutionScope widgetTriggerScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CWidget triggerWidget) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = triggerWidget;
		// Measured on 1.29: GetTriggerUnit answers the unit of a widget event (TriggerRegisterDeathEvent on a unit).
		if (triggerWidget instanceof CUnit) {
			scope.triggeringUnit = (CUnit) triggerWidget;
		}
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitTriggerScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit triggerUnit) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = triggerUnit;
		scope.triggeringUnit = triggerUnit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitStateLimitScope(final Trigger trigger, final CUnit triggerUnit,
			final CUnitState state) {
		final CommonTriggerExecutionScope scope = unitTriggerScope(JassGameEventsWar3.EVENT_UNIT_STATE_LIMIT, trigger,
				triggerUnit);
		scope.eventUnitState = state;
		return scope;
	}

	/** An event that comes with nothing but itself. */
	public static CommonTriggerExecutionScope gameEventScope(final JassGameEventsWar3 event, final Trigger trigger) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerEventId = event;
		return scope;
	}

	public static CommonTriggerExecutionScope gameStateLimitScope(final Trigger trigger, final CGameState state) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerEventId = JassGameEventsWar3.EVENT_GAME_STATE_LIMIT;
		scope.eventGameState = state;
		return scope;
	}

	public static CommonTriggerExecutionScope playerStateLimitScope(final Trigger trigger,
			final CPlayerJass player, final CPlayerState state) {
		final CommonTriggerExecutionScope scope = triggerPlayerScope(JassGameEventsWar3.EVENT_PLAYER_STATE_LIMIT,
				trigger, player);
		scope.eventPlayerState = state;
		return scope;
	}

	public static CommonTriggerExecutionScope triggerDialogScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CScriptDialog clickedDialog, final CScriptDialogButton clickedButton,
			final CPlayerJass clickingPlayer) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = clickingPlayer;
		scope.clickedDialog = clickedDialog;
		scope.clickedButton = clickedButton;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope trackableScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CTrackable trackable) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringTrackable = trackable;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitPickupItemScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit orderedUnit, final CItem whichItem) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = orderedUnit;
		scope.triggeringUnit = orderedUnit;
		scope.triggerEventId = triggerEventId;
		scope.manipulatedItem = whichItem;
		scope.manipulatingUnit = orderedUnit;
		return scope;
	}

	public static CommonTriggerExecutionScope unitPickupItemScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit orderedUnit, final CItem whichItem, final CItem absorbingItem) {
		final CommonTriggerExecutionScope scope = unitPickupItemScope(triggerEventId, trigger, orderedUnit, whichItem);
		scope.absorbingItem = absorbingItem;
		return scope;
	}

	public static CommonTriggerExecutionScope unitStackItemScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit stackingUnit, final CItem source, final CItem target,
			final int targetPreviousCharges) {
		final CommonTriggerExecutionScope scope = unitPickupItemScope(triggerEventId, trigger, stackingUnit, source);
		scope.stackingItemSource = source;
		scope.stackingItemTarget = target;
		scope.stackingItemTargetPreviousCharges = targetPreviousCharges;
		return scope;
	}

	public static CommonTriggerExecutionScope unitOrderScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit orderedUnit, final int issuedOrderId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = orderedUnit;
		scope.triggeringUnit = orderedUnit;
		scope.orderedUnit = orderedUnit;
		scope.triggerEventId = triggerEventId;
		scope.issuedOrderId = issuedOrderId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitOrderPointScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit orderedUnit, final int issuedOrderId, final float orderPointX,
			final float orderPointY) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = orderedUnit;
		scope.triggeringUnit = orderedUnit;
		scope.orderedUnit = orderedUnit;
		scope.triggerEventId = triggerEventId;
		scope.issuedOrderId = issuedOrderId;
		scope.orderPointX = orderPointX;
		scope.orderPointY = orderPointY;
		return scope;
	}

	public static CommonTriggerExecutionScope unitOrderTargetScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit orderedUnit, final int issuedOrderId, final CWidget target) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = orderedUnit;
		scope.triggeringUnit = orderedUnit;
		scope.orderedUnit = orderedUnit;
		scope.triggerEventId = triggerEventId;
		scope.issuedOrderId = issuedOrderId;
		scope.orderTarget = target;
		target.visit(new CWidgetVisitor<Void>() {
			@Override
			public Void accept(final CUnit target) {
				scope.orderTargetUnit = target;
				return null;
			}

			@Override
			public Void accept(final CDestructable target) {
				scope.orderTargetDestructable = target;
				return null;
			}

			@Override
			public Void accept(final CItem target) {
				scope.orderTargetItem = target;
				return null;
			}
		});
		return scope;
	}

	public static CommonTriggerExecutionScope unitConstructStartScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit constructingStructure) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = constructingStructure;
		scope.triggeringUnit = constructingStructure;
		scope.constructingStructure = constructingStructure;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitConstructFinishScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit constructedStructure, final CUnit constructingUnit) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = constructedStructure;
		scope.triggeringUnit = constructedStructure;
		scope.constructedStructure = constructedStructure;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitConstructCancelScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit cancelledStructure, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = cancelledStructure;
		scope.triggeringUnit = cancelledStructure;
		scope.cancelledStructure = cancelledStructure;
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSellScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit sellingUnit, final CUnit soldUnit, final CUnit buyingUnit) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = sellingUnit;
		scope.triggeringUnit = sellingUnit;
		scope.sellingUnit = sellingUnit;
		scope.soldUnit = soldUnit;
		scope.buyingUnit = buyingUnit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSellItemScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit triggeringUnit, final CUnit sellingUnit, final CItem soldItem,
			final CUnit buyingUnit) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = triggeringUnit;
		scope.triggeringUnit = triggeringUnit;
		scope.sellingUnit = sellingUnit;
		scope.soldItem = soldItem;
		scope.buyingUnit = buyingUnit;
		scope.manipulatedItem = soldItem;
		scope.manipulatingUnit = triggeringUnit;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitTrainFinishScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit trainingUnit, final CUnit trainedUnit, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = trainingUnit;
		scope.triggeringUnit = trainingUnit;
		scope.trainedUnit = trainedUnit;
		scope.trainedUnitType = trainedUnit.getUnitType().getTypeId().getValue();
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	/**
	 * Train start and cancel: GetTrainedUnitType is the queued type, GetTrainedUnit stays null.
	 */
	public static CommonTriggerExecutionScope unitTrainScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit trainingUnit, final War3ID trainedUnitType, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = trainingUnit;
		scope.triggeringUnit = trainingUnit;
		scope.trainedUnitType = trainedUnitType.getValue();
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitResearchFinishScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit researchingUnit, final War3ID researched, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerWidget = researchingUnit;
		scope.triggeringUnit = researchingUnit;
		scope.researchingUnit = researchingUnit;
		scope.researched = researched.getValue();
		scope.triggerEventId = triggerEventId;
		scope.triggeringPlayer = player;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSpellTargetUnitScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CAbility spellAbility, final CUnit spellAbilityUnit, final CUnit targetUnit,
			final War3ID spellAbilityId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetUnit = targetUnit;
		scope.spellAbilityId = spellAbilityId;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSpellTargetItemScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CAbility spellAbility, final CUnit spellAbilityUnit, final CItem targetItem,
			final War3ID spellAbilityId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetItem = targetItem;
		scope.spellAbilityId = spellAbilityId;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSpellTargetDestructableScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CAbility spellAbility, final CUnit spellAbilityUnit,
			final CDestructable targetDest, final War3ID spellAbilityId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetDestructable = targetDest;
		scope.spellAbilityId = spellAbilityId;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSpellPointScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CAbility spellAbility, final CUnit spellAbilityUnit,
			final AbilityPointTarget targetPoint, final War3ID spellAbilityId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetPoint = targetPoint;
		scope.spellAbilityId = spellAbilityId;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope unitAttackedScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit attackedUnit, final CUnit attacker, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = attackedUnit;
		scope.triggerWidget = attackedUnit;
		scope.attacker = attacker;
		scope.triggerEventId = triggerEventId;
		scope.triggeringPlayer = player;
		return scope;
	}

	public static CommonTriggerExecutionScope unitAcquiredTargetScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit unit, final CUnit target, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringUnit = unit;
		scope.triggerWidget = unit;
		scope.eventTargetUnit = target;
		scope.triggerEventId = triggerEventId;
		scope.triggeringPlayer = player;
		return scope;
	}

	public static CommonTriggerExecutionScope unitDamageTakenScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CUnit damagedUnit, final CUnit source, final float damage) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggerEventId = triggerEventId;
		scope.damageTaken = damage;
		scope.damageSource = source;
		scope.triggeringUnit = damagedUnit;
		return scope;
	}

	/** The scope of a damage event; the shared event object carries the hit's fields and the changes made to them. */
	public static CommonTriggerExecutionScope unitDamageScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CDamageEvent damageEvent, final CPlayerJass triggeringPlayer) {
		final CommonTriggerExecutionScope scope = unitDamageTakenScope(triggerEventId, trigger,
				damageEvent.getTarget(), damageEvent.getSource(), damageEvent.getDamage());
		scope.damageEvent = damageEvent;
		scope.triggeringPlayer = triggeringPlayer;
		return scope;
	}

	public static CommonTriggerExecutionScope unitSpellNoTargetScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CAbility spellAbility, final CUnit spellAbilityUnit,
			final War3ID spellAbilityId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellAbilityId = spellAbilityId;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope guiPlayerEventTriggerScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope playerMouseScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CPlayerJass player, final float x, final float y, final int button) {
		final CommonTriggerExecutionScope scope = guiPlayerEventTriggerScope(triggerEventId, trigger, player);
		scope.mouseX = x;
		scope.mouseY = y;
		scope.mouseButton = button;
		return scope;
	}

	public static CommonTriggerExecutionScope triggerPlayerScope(final JassGameEventsWar3 triggerEventId,
			final Trigger trigger, final CPlayerJass player) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(trigger, TriggerExecutionScope.EMPTY);
		scope.triggeringPlayer = player;
		scope.triggerEventId = triggerEventId;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityTargetScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final CUnit targetUnit, final War3ID spellAbilityId,
			final int spellAbilityOrderId, final JassOrderButtonType spellAbilityTargetType,
			final COrderButton spellAbilityOrderCommandCard) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetUnit = targetUnit;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		scope.spellAbilityTargetType = spellAbilityTargetType;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityTargetScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final CItem targetItem, final War3ID spellAbilityId,
			final int spellAbilityOrderId, final JassOrderButtonType spellAbilityTargetType,
			final COrderButton spellAbilityOrderCommandCard) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetItem = targetItem;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		scope.spellAbilityTargetType = spellAbilityTargetType;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityTargetScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final CDestructable targetDestructable, final War3ID spellAbilityId,
			final int spellAbilityOrderId, final JassOrderButtonType spellAbilityTargetType,
			final COrderButton spellAbilityOrderCommandCard) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetDestructable = targetDestructable;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		scope.spellAbilityTargetType = spellAbilityTargetType;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityPointScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final AbilityPointTarget targetPoint, final War3ID spellAbilityId,
			final int spellAbilityOrderId, final JassOrderButtonType spellAbilityTargetType,
			final COrderButton spellAbilityOrderCommandCard) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellTargetPoint = targetPoint;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		scope.spellAbilityTargetType = spellAbilityTargetType;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityNoTargetScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final War3ID spellAbilityId, final int spellAbilityOrderId,
			final JassOrderButtonType spellAbilityTargetType, final COrderButton spellAbilityOrderCommandCard) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		scope.spellAbilityTargetType = spellAbilityTargetType;
		scope.spellAbilityOrderCommandCard = spellAbilityOrderCommandCard;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityBasicScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final War3ID spellAbilityId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellAbilityId = spellAbilityId;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityBasicScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final War3ID spellAbilityId, final int spellAbilityOrderId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		return scope;
	}

	public static CommonTriggerExecutionScope jassAbilityBasicScope(final CAbility spellAbility,
			final CUnit spellAbilityUnit, final War3ID spellAbilityId, final int spellAbilityOrderId,
			final JassOrderButtonType spellAbilityTargetType, final COrderButton spellAbilityOrderCommandCard) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbility = spellAbility;
		scope.spellAbilityUnit = spellAbilityUnit;
		scope.triggeringUnit = spellAbilityUnit;
		scope.spellAbilityId = spellAbilityId;
		scope.spellAbilityOrderId = spellAbilityOrderId;
		scope.spellAbilityTargetType = spellAbilityTargetType;
		scope.spellAbilityOrderCommandCard = spellAbilityOrderCommandCard;
		return scope;
	}

	public static TriggerExecutionScope abilityBuilder(final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CommonTriggerExecutionScope scope = new CommonTriggerExecutionScope(null, TriggerExecutionScope.EMPTY);
		scope.spellAbilityUnit = caster;
		scope.triggeringUnit = caster;
		scope.triggerLocalStore = localStore;
		scope.triggerCastId = castId;
		// TODO: below: makes it easier on the outside, but it still is very bad for
		// performance
		scope.spellTargetUnit = (CUnit) localStore.get(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId);
		scope.spellTargetItem = (CItem) localStore.get(ABLocalStoreKeys.ABILITYTARGETEDITEM + castId);
		scope.spellTargetDestructable = (CDestructable) localStore
				.get(ABLocalStoreKeys.ABILITYTARGETEDDESTRUCTABLE + castId);
		scope.spellTargetPoint = (AbilityPointTarget) localStore.get(ABLocalStoreKeys.ABILITYTARGETEDLOCATION + castId);
		scope.spellAbility = (CAbility) localStore.get(ABLocalStoreKeys.ABILITY);
		scope.spellAbilityId = (War3ID) localStore.get(ABLocalStoreKeys.ALIAS);
		return scope;
	}

	public static CommonTriggerExecutionScope enumFileScope(final TriggerExecutionScope parentScope,
			final String enumFile) {
		final CommonTriggerExecutionScope scope = derive(parentScope);
		scope.enumFilePath = enumFile;
		return scope;
	}

	public static interface UnitEventScopeBuilder {
		CommonTriggerExecutionScope create(JassGameEventsWar3 triggerEventId, Trigger trigger, CUnit unit);
	}

	public static interface WidgetEventScopeBuilder {
		CommonTriggerExecutionScope create(JassGameEventsWar3 triggerEventId, Trigger trigger, CWidget unit);
	}

	public static interface PlayerEventScopeBuilder {
		CommonTriggerExecutionScope create(JassGameEventsWar3 triggerEventId, Trigger trigger, CPlayerJass player);
	}
}
