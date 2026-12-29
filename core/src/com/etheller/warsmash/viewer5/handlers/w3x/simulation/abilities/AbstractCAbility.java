package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import com.etheller.interpreter.ast.util.CExtensibleHandleAbstract;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

public abstract class AbstractCAbility extends CExtensibleHandleAbstract implements CAbility {
	private final int handleId;
	private byte disabled = 0;
	/** Off for as long as the unit lives (an ability of an illusion), whatever else enables and disables it. */
	private boolean switchedOff;
	private boolean hero = false;
	private boolean iconShowing = true;
	/** What was last asked for, also while a construction or an upgrade hides the icon. */
	private boolean iconUnwanted;
	private int containerMenuOrderId;
	private boolean permanent = false;
	private int permanentCount = 0;
	/**
	 * The level scripts read for an ability without levels of its own (attack, move, train queue): 1, or what
	 * SetUnitAbilityLevel left, capped at the data's level count, which is 0 for most of them.
	 */
	@SavedDefault("1")
	private int scriptLevel = 1;
	// Values a script set through the ability field natives; they read back from here.
	private Map<String, String> scriptFields;

	private final War3ID code;

	public AbstractCAbility(final int handleId, final War3ID code) {
		this.handleId = handleId;
		this.code = code;
	}

	@Override
	public final int getHandleId() {
		return this.handleId;
	}

	@Override
	public War3ID getCode() {
		return this.code;
	}

	@Override
	public War3ID getAlias() {
		return getCode();
	}

	public String getScriptField(final String key) {
		return this.scriptFields == null ? null : this.scriptFields.get(key);
	}

	public Map<String, String> getScriptFields() {
		return this.scriptFields == null ? Collections.<String, String>emptyMap() : this.scriptFields;
	}

	public void setScriptField(final String key, final String value) {
		if (this.scriptFields == null) {
			this.scriptFields = new HashMap<>();
		}
		this.scriptFields.put(key, value);
	}

	/** Whether a script set a value of its own on this ability. */
	public boolean hasScriptValues() {
		return this.scriptFields != null;
	}

	/** Gets a copy of the values a script set on another ability of the kind. */
	public void copyScriptValues(final AbstractCAbility from) {
		this.scriptFields = from.scriptFields == null ? null : new HashMap<>(from.scriptFields);
	}

	public int getScriptLevel() {
		return this.scriptLevel;
	}

	public void setScriptLevel(final int scriptLevel) {
		this.scriptLevel = scriptLevel;
	}

	@Override
	public boolean isHero() {
		return this.hero;
	}

	@Override
	public void setHero(final boolean hero) {
		this.hero = hero;
	}

	@Override
	public final boolean isDisabled() {
		return (this.disabled != 0) || this.switchedOff;
	}

	@Override
	public final boolean isSwitchedOff() {
		return this.switchedOff;
	}

	@Override
	public final void switchOff() {
		this.switchedOff = true;
	}

	public final boolean isDisabled(final CAbilityDisableType type) {
		return (this.disabled & type.getMask()) != 0;
	}

	/** Whether anything but unmet requirements disables it. */
	public final boolean isSwitchedOffByEffect() {
		return ((this.disabled & ~CAbilityDisableType.REQUIREMENTS.getMask()) != 0) || this.switchedOff;
	}

	protected void onSetDisabled(final boolean disabled, final boolean wasDisabled, final CAbilityDisableType type) {

	}

	@Override
	public final void setDisabled(final boolean disabled, final CAbilityDisableType type) {
		final boolean wasDisabled = this.isDisabled();
		if (disabled) {
			this.disabled |= type.getMask();
		}
		else {
			this.disabled &= ~type.getMask();
		}
		onSetDisabled(disabled, wasDisabled, type);
	}

	@Override
	public boolean isClickDisabled() {
		return isDisabled();
	}

	@Override
	public void setClickDisabled(final boolean disabled, final CAbilityDisableType type) {
	}

	@Override
	public int getContainerMenuOrderId() {
		return this.containerMenuOrderId;
	}

	public void setContainerMenuOrderId(final int containerMenuOrderId) {
		this.containerMenuOrderId = containerMenuOrderId;
	}

	@Override
	public final boolean isIconShowing() {
		return this.iconShowing;
	}

	protected void onSetIconShowing(final boolean iconShowing) {

	}

	@Override
	public final void setIconShowing(final boolean iconShowing) {
		this.iconUnwanted = !iconShowing;
		this.iconShowing = iconShowing;
		onSetIconShowing(iconShowing);
	}

	@Override
	public final void hideIconWhileBuilding(final boolean hide) {
		this.iconShowing = !hide && !this.iconUnwanted;
		onSetIconShowing(this.iconShowing);
	}

	@Override
	public final boolean isPermanent() {
		return this.permanent;
	}

	protected void onSetPermanent(final boolean permanent) {

	}

	@Override
	public final void setPermanent(final boolean permanent) {
		this.permanentCount = permanent ? 1 : 0;
		applyPermanent();
	}

	@Override
	public final void addPermanentCount(final int delta) {
		this.permanentCount += delta;
		applyPermanent();
	}

	private void applyPermanent() {
		final boolean permanent = this.permanentCount > 0;
		this.permanent = permanent;
		onSetPermanent(permanent);
	}

	/** Takes over what the unit and scripts made of an ability this one stands in for. */
	public void continueAs(final AbstractCAbility replaced) {
		this.disabled = replaced.disabled;
		this.hero = replaced.hero;
		this.permanentCount = replaced.permanentCount;
		this.permanent = replaced.permanent;
		this.scriptLevel = replaced.scriptLevel;
		this.scriptFields = replaced.scriptFields;
	}

	@Override
	public void setItemAbility(final CItem item, final int slot) {
		// do nothing
	}

	@Override
	public CItem getItem() {
		// do nothing
		return null;
	}

	@Override
	public boolean hasUniqueFlag(final String flag) {
		return false;
	}

	@Override
	public void addUniqueFlag(final String flag) {
	}

	@Override
	public void removeUniqueFlag(final String flag) {
	}

	@Override
	public <T> T getUniqueValue(final String key, final Class<T> cls) {
		return null;
	}

	@Override
	public void addUniqueValue(final Object item, final String key) {
	}

	@Override
	public void removeUniqueValue(final String key) {
	}

	@Override
	public final void checkCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityActivationReceiver receiver) {
		if (isDisabled()) {
			receiver.disabled();
			checkRequirementsMet(game, unit, receiver);
			innerCheckCooldownDisabled(game, unit, playerIndex, orderId, receiver);
		}
		else {
			innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
		}
	}

	protected void innerCheckCooldownDisabled(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final AbilityActivationReceiver receiver) {
		// do nothing
	}

	protected abstract void innerCheckCanUse(final CSimulation game, final CUnit unit, int playerIndex,
			final int orderId, final AbilityActivationReceiver receiver);

	@Override
	public void onSetUnitType(final CSimulation game, final CUnit cUnit) {
	}

	@Override
	public void checkRequirementsMet(final CSimulation game, final CUnit unit,
			final AbilityActivationReceiver receiver) {

	}

	@Override
	public boolean isRequirementsMet(final CSimulation game, final CUnit unit) {
		return true;
	}

	@Override
	public void onAddDisabled(final CSimulation game, final CUnit unit) {
		// do nothing
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		// do nothing
	}
}
