package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.COrderlessEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * An item ability that acts the moment its order is issued, in checkBeforeQueue, with no behavior, no target and
 * nothing to do on add, remove or tick. An ability of a kind that has a spell form, when no item carries it (a unit
 * has it as its own ability, as a map makes its spells from item abilities), is cast like any other spell without a
 * target: mana, cast point, spell events, cooldown, and the effect at the cast point. An ability an item in a slot
 * carries acts the moment the item is used too, with the spell events of an instant spell around its effect, its
 * cooldown and mana cost; the same ability of a power-up, used when it is picked up, has no events (measured on 1.29).
 */
public abstract class AbstractCAbilityItemInstantUse extends CAbilitySpellBase implements COrderlessEffect {
	private CBehaviorNoTargetSpellBase spellBehavior;
	private boolean carried;
	@SavedTransient
	private boolean onlyEffect;

	public AbstractCAbilityItemInstantUse(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	/** Whether the ability can be cast as a spell by a unit that has it of its own; see {@link #applySpellEffect}. */
	protected boolean hasSpellForm() {
		return false;
	}

	@Override
	public void setItemAbility(final CItem item, final int slot) {
		super.setItemAbility(item, slot);
		this.carried = (item != null) && (slot >= 0);
	}

	/** Whether the ability belongs to an item held in an inventory slot, as opposed to a power-up being picked up. */
	protected final boolean isCarriedUse() {
		return (this.carried && (getItem() != null)) || ((getItem() == null) && usesItemCastWhenOwn());
	}

	/** Whether the use starts the cooldown by itself inside the order, before the finish event. */
	public boolean startsCooldownInOrder() {
		return isCarriedUse();
	}

	/** Whether a unit that has the ability of its own uses it as an item in a slot is used, not as a spell. */
	protected boolean usesItemCastWhenOwn() {
		return false;
	}

	protected final boolean isSpellCast() {
		return hasSpellForm() && (getItem() == null);
	}

	/**
	 * Whether the ability, held by a unit of its own, acts with no cast time: the order acts at once and all five spell
	 * events come in the same moment.
	 */
	protected boolean hasInstantSpellForm() {
		return false;
	}

	protected final boolean isInstantSpellCast() {
		return hasInstantSpellForm() && (getItem() == null);
	}

	/** The spell events of an instant spell form around its effect; the effect event sees the state before it. */
	protected final void castInstantly(final CSimulation game, final CUnit caster, final Runnable effect) {
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this, null);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this, null);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this, null);
		effect.run();
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this, null);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this, null);
	}

	/**
	 * The spell events of the use of a carried item around its effect, with the item's cooldown and mana cost: all in the
	 * same moment, the effect event sees the state before the effect and no cooldown, the finish event the state after.
	 */
	public static void castCarried(final CSimulation game, final CUnit caster, final CAbility ability,
			final int manaCost, final War3ID cooldownKey, final float cooldown, final Runnable effect) {
		caster.endChannelForItem(game, ability);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, ability, null);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, ability, null);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, ability, null);
		if (manaCost > 0) {
			caster.setMana(Math.max(0, caster.getMana() - CReleaseCheats.manaCost(game, caster, manaCost)));
		}
		effect.run();
		if (!caster.isRemovedFromGame()) {
			caster.beginCooldown(game, cooldownKey, cooldown);
		}
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, ability, null);
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, ability, null);
	}

	static boolean isHeld(final CUnit caster, final CItem item) {
		return (item != null) && (caster.getInventoryData() != null) && (caster.getInventoryData().getSlot(item) >= 0);
	}

	/** What an item's ability runs its cooldown under: the item's cooldown group when it has one, else the ability's code. */
	public static War3ID itemCooldownKey(final CItem item, final War3ID code) {
		if (item == null) {
			return code;
		}
		final War3ID group = item.getItemType().isIgnoreCooldown() ? null : item.getItemType().getCooldownGroup();
		return (group != null) ? group : code;
	}

	/**
	 * Does the effect the way the use calls for: a carried item as an instant spell of the item, a unit's own instant
	 * ability with its events only, a power-up picked up with its cooldown.
	 */
	protected final void useNow(final CSimulation game, final CUnit caster, final Runnable effect) {
		if (this.onlyEffect) {
			effect.run();
		}
		else if (isCarriedUse()) {
			castCarried(game, caster, this, getManaCost(), getCooldownKey(), getCooldown(), effect);
		}
		else if (isInstantSpellCast()) {
			castInstantly(game, caster, effect);
		}
		else {
			effect.run();
			if (getCooldown() > 0) {
				caster.beginCooldown(game, getCooldownKey(), getCooldown());
			}
		}
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if ((orderId == getBaseOrderId()) && isCarriedUse()) {
			useNow(game, caster, () -> {
			});
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	@Override
	public void doOrderlessEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		if (isSpellCast()) {
			applySpellEffect(game, caster);
			return;
		}
		this.onlyEffect = true;
		try {
			checkBeforeQueue(game, caster, caster.getPlayerIndex(), getBaseOrderId(), false, null);
		}
		finally {
			this.onlyEffect = false;
		}
	}

	/** The effect of the spell form, at the cast point of the unit's cast. */
	protected void applySpellEffect(final CSimulation game, final CUnit caster) {
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
		if (isSpellCast()) {
			applySpellEffect(simulation, unit);
		}
		return false;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		if (!isSpellCast()) {
			return null;
		}
		if (this.spellBehavior == null) {
			this.spellBehavior = new CBehaviorNoTargetSpellBase(caster, this);
		}
		return this.spellBehavior.reset();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if (orderId == getBaseOrderId()) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (isSpellCast()) {
			super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
			return;
		}
		final float cooldownRemaining = getCooldownRemaining(game, unit);
		if (cooldownRemaining > 0) {
			receiver.cooldownNotYetReady(cooldownRemaining,
					unit.getCooldownLengthDisplayTicks(game, this, getCooldownKey()) * WarsmashConstants.SIMULATION_STEP_TIME);
		}
		else if (isCarriedUse() && (unit.getMana() < CReleaseCheats.manaCost(game, unit, getManaCost()))) {
			receiver.activationCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_MANA);
		}
		else {
			receiver.useOk();
		}
	}
}
