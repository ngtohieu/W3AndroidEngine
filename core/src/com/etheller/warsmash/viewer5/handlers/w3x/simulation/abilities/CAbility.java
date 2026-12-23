package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import com.etheller.interpreter.ast.util.CExtensibleHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;

public interface CAbility extends CAbilityView, CExtensibleHandle {
	/* should fire when ability added to unit */
	void onAddDisabled(CSimulation game, CUnit unit);

	/*
	 * should fire when ability added to unit only if the ability is not disabled at
	 * the time
	 */
	void onAdd(CSimulation game, CUnit unit);

	/*
	 * should fire when ability removed from unit only if the ability is not
	 * disabled at the time
	 */
	void onRemove(CSimulation game, CUnit unit);

	/* should fire when ability removed from unit */
	void onRemoveDisabled(CSimulation game, CUnit unit);

	void onTick(CSimulation game, CUnit unit);

	void onDeath(CSimulation game, CUnit cUnit);

	/** Instead of the tick, in every step a script holds the unit paused: here a clock that a pause holds stands still. */
	default void onTickHeldByPause(final CSimulation game, final CUnit unit) {
	}

	/** Once per step while the unit is dead (abilities do not tick then): what an ability still ends after death. */
	default void onTickWhileDead(final CSimulation game, final CUnit unit) {
	}

	/** The unit leaves the game with this ability still on it: what it draws in the world must go with it. */
	default void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
	}

	/**
	 * Whether the order events of an order this ability answers before the queue (checkBeforeQueue) fire before it
	 * acts on the order rather than after.
	 */
	default boolean firesOrderEventsBeforeQueueCheck(final int orderId) {
		return false;
	}

	/*
	 * should fire for "permanent" abilities that are kept across unit type change
	 */
	void onSetUnitType(CSimulation game, CUnit cUnit);

	void onCancelFromQueue(CSimulation game, CUnit unit, int playerIndex, int orderId);

	/* return false to not do anything, such as for toggling autocast */
	boolean checkBeforeQueue(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder,
			AbilityTarget target);

	CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, CWidget target);

	CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder,
			AbilityPointTarget point);

	CBehavior beginNoTarget(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder);

	void setHero(boolean isHero);

	void setDisabled(boolean disabled, CAbilityDisableType type);

	void setClickDisabled(boolean disabled, CAbilityDisableType type);

	void setIconShowing(boolean iconShowing);

	/** Takes the icon away while the unit is built or upgraded; the end of it shows again only one that is to show. */
	void hideIconWhileBuilding(boolean hide);

	/** Disables the ability for as long as the unit lives; see CUnitTypes.makeIllusion. */
	void switchOff();

	boolean isSwitchedOff();

	void setPermanent(boolean permanent);

	/**
	 * Script permanence is a count: each "make permanent" adds one, each "not permanent" takes one away, and the ability
	 * stays through a change of form while the count is above zero.
	 */
	void addPermanentCount(int delta);

	void setItemAbility(CItem item, int slot);

	CItem getItem();

	boolean hasUniqueFlag(String flag);

	void addUniqueFlag(String flag);

	void removeUniqueFlag(String flag);

	<T> T getUniqueValue(String key, Class<T> cls);

	void addUniqueValue(Object item, String key);

	void removeUniqueValue(String key);

}
