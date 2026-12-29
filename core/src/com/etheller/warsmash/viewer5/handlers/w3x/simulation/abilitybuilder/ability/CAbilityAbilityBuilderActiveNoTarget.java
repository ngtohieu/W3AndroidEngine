package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityAbilityBuilderActiveNoTarget extends CAbilityAbilityBuilderGenericActive {

	private ABBehavior behavior;
	private boolean castless;
	@SavedTransient
	private boolean castingInOrder;

	public CAbilityAbilityBuilderActiveNoTarget(int handleId, War3ID code, War3ID alias,
			List<CAbilityTypeAbilityBuilderLevelData> levelData, AbilityBuilderConfiguration config,
			Map<String, Object> localStore) {
		super(handleId, code, alias, levelData, config, localStore);
	}

	@Override
	public void onAdd(CSimulation game, CUnit unit) {
		super.onAdd(game, unit);
		determineCastless(unit);
	}

	@Override
	public void setLevel(CSimulation game, CUnit unit, int level) {
		super.setLevel(game, unit, level);
		determineCastless(unit);
	}

	private boolean firesNoSpellEvents(CUnit unit) {
		return this.config.getDisplayFields() != null && this.config.getDisplayFields().getNoSpellEvents() != null
				&& this.config.getDisplayFields().getNoSpellEvents().callback(null, unit, localStore, castId);
	}

	/**
	 * Measured on 1.29: Wind Walk ends the order the caster carries out (an attack or a walk) as it is cast; a fight the
	 * caster took up by itself (it acquired a target, answered a call for help) goes on.
	 */
	private boolean stopsOrderWhenCast(CUnit unit) {
		return this.config.getDisplayFields() != null && this.config.getDisplayFields().getCastlessStopsOrder() != null
				&& this.config.getDisplayFields().getCastlessStopsOrder().callback(null, unit, localStore, castId);
	}

	private boolean stopsLookingWhenCast(CUnit unit) {
		return this.config.getDisplayFields() != null && this.config.getDisplayFields().getCastlessStopsLooking() != null
				&& this.config.getDisplayFields().getCastlessStopsLooking().callback(null, unit, localStore, castId);
	}

	private boolean firesNoFinishEvent(CUnit unit) {
		return this.config.getDisplayFields() != null && this.config.getDisplayFields().getNoFinishEvent() != null
				&& this.config.getDisplayFields().getNoFinishEvent().callback(null, unit, localStore, castId);
	}

	protected void determineCastless(CUnit unit) {
		if ((this.item != null && !waitsForItemCastTime(unit)) || this.config.getDisplayFields() != null
				&& this.config.getDisplayFields().getCastlessNoTarget() != null
				&& this.config.getDisplayFields().getCastlessNoTarget().callback(null, unit, localStore, castId)) {
			this.castless = true;
			this.behavior = null;
		} else {
			this.castless = false;
			this.behavior = this.createNoTargetBehavior(unit);
		}
	}

	/**
	 * Measured on 1.29: the spell of a carried item that has a casting time is an ordinary cast, which takes the unit's
	 * order and waits. One without acts inside the order, and so does an item that is used as it is picked up.
	 */
	private boolean waitsForItemCastTime(CUnit unit) {
		final boolean instant = this.config.getDisplayFields() != null
				&& this.config.getDisplayFields().getInstantCast() != null
				&& this.config.getDisplayFields().getInstantCast().callback(null, unit, localStore, castId);
		return isCarried() && !instant && (this.castTime > 0) && !ignoreCastTime();
	}

	/** Whether the item is in a slot of the unit, not one that is used as it is picked up. */
	private boolean isCarried() {
		final Object slot = this.localStore.get(ABLocalStoreKeys.ITEMSLOT);
		return (slot != null) && (((Integer) slot) >= 0);
	}

	@Override
	public void onRemove(CSimulation game, CUnit unit) {
		super.onRemove(game, unit);
		if ((this.item != null) && (this.behavior instanceof CBehaviorAbilityBuilderNoTarget)
				&& !((CBehaviorAbilityBuilderNoTarget) this.behavior).isEffectDone()) {
			// Measured on 1.29: a hero that loses the item during the casting time stops casting.
			unit.releaseBehaviors(game, this.behavior);
		}
	}

	@Override
	public CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, AbilityPointTarget point) {
		return null;
	}

	/** Measured: the order event of a spell done at once comes before its spell events. */
	@Override
	public boolean firesOrderEventsBeforeQueueCheck(final int orderId) {
		return this.castless && (orderId == getBaseOrderId());
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, int playerIndex, final int orderId, boolean autoOrder,
			final AbilityTarget target) {
		this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);

		if (castless && orderId == this.getBaseOrderId()) {
			if (this.castingInOrder) {
				// ordered again by a trigger of this very cast, whose cooldown has yet to start
				return false;
			}
			// Two orders given one after the other may both arrive when it could still be used.
			final ExternStringMsgAbilityActivationReceiver activation = new ExternStringMsgAbilityActivationReceiver();
			checkCanUse(game, caster, playerIndex, orderId, autoOrder, activation);
			if (!activation.isUseOk()) {
				game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(), activation.getExternStringKey());
				return false;
			}
			if (this.toggleable && this.active) {
				return false;
			}
			final int manaCost = CReleaseCheats.manaCost(game, caster, this.getChargedManaCost());
			if (caster.getMana() < manaCost) {
				game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
						CommandStringErrorKeys.NOT_ENOUGH_MANA);
				return false;
			}
			this.castingInOrder = true;
			try {
				castInsideOrder(game, caster, orderId, manaCost);
			}
			finally {
				this.castingInOrder = false;
			}
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	/**
	 * Measured on 1.29: the effect event sees the mana from before the cast, and the cooldown begins only after the
	 * endcast event; that of a used item runs in its finish event already. The effect event of a carried item sees the
	 * life and mana from before what the item gives.
	 */
	private void castInsideOrder(final CSimulation game, final CUnit caster, final int orderId, final int manaCost) {
		caster.endChannelForItem(game, this);
		// The actions may take the ability from the unit or change its numbers.
		final War3ID cooldownKey = CBehaviorAbilityBuilderBase.cooldownKey(this);
		final float cooldown = CUnitBonuses.cooldown(caster, this, getCooldown());
		// A script may take the item away in an event.
		final boolean itemUsed = this.item != null;
		final boolean actsAfterEffectEvent = itemUsed && isCarried() && !firesNoSpellEvents(caster);
		this.runBeginCastingActions(game, caster, orderId);
		if (!actsAfterEffectEvent) {
			act(game, caster, orderId);
		}
		if (!firesNoSpellEvents(caster)) {
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this, null);
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this, null);
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this, null);
			pay(caster, manaCost);
			if (actsAfterEffectEvent) {
				act(game, caster, orderId);
			}
			if (itemUsed) {
				beginCooldownAfterEffect(game, caster, cooldownKey, cooldown);
			}
			if (!firesNoFinishEvent(caster)) {
				caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this, null);
			}
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this, null);
		}
		else {
			pay(caster, manaCost);
			beginCooldownAfterEffect(game, caster, cooldownKey, cooldown);
			return;
		}
		if (!itemUsed) {
			beginCooldownAfterEffect(game, caster, cooldownKey, cooldown);
		}
	}

	private void act(final CSimulation game, final CUnit caster, final int orderId) {
		final boolean attackedByItself = caster.isAttackingByItself();
		final boolean inOwnFight = caster.isInFightOfItsOwn();
		this.runEndCastingActions(game, caster, orderId);
		if (stopsOrderWhenCast(caster) && !caster.isFightingByItself() && !caster.isIdleForAttack()) {
			caster.order(game, OrderIds.stop, null);
			if (stopsLookingWhenCast(caster)) {
				caster.stopLookingForTargets();
			}
		}
		if (attackedByItself && !caster.isAttackingByItself()) {
			caster.setCastInOwnFight(inOwnFight);
		}
	}

	/** A script may have taken some of the mana in the events before. */
	private static void pay(final CUnit caster, final int manaCost) {
		if (manaCost > 0) {
			caster.setMana(Math.max(0, caster.getMana() - manaCost));
		}
	}

	/** A reset of the cooldown in the events of the cast does not end this cooldown. */
	private void beginCooldownAfterEffect(final CSimulation game, final CUnit caster, final War3ID cooldownKey,
			final float cooldown) {
		this.castingInOrder = false;
		if ((cooldownKey != null) && !caster.isRemovedFromGame()
				&& !CBehaviorAbilityBuilderBase.hasEndedOwnCooldown(this)) {
			caster.beginCooldown(game, cooldownKey, cooldown);
		}
	}

	/** Whether the ability does all of its cast, its cooldown included, inside the order. */
	public boolean isCastless() {
		return this.castless;
	}

	@Override
	public CBehavior beginNoTarget(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder) {
		this.internalBegin(game, caster, playerIndex, orderId, autoOrder, null);
		if (castless) {
			return null;
		} else {
			this.behavior.setCastId(castId);
			return this.behavior.reset(playerIndex, orderId, autoOrder);
		}
	}

	@Override
	public void internalBegin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, AbilityTarget target) {
		this.castId++;
		if (!castless) {
			this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
			this.localStore.put(ABLocalStoreKeys.PREVIOUSBEHAVIOR, caster.getCurrentBehavior());
			this.runOnOrderIssuedActions(game, caster, orderId);
		}
	}

	@Override
	public void cleanupInputs(int theCastId) {
		this.localStore.remove(ABLocalStoreKeys.PREVIOUSBEHAVIOR);
	}

	@Override
	protected boolean innerCheckCanTargetSpell(CSimulation game, CUnit unit, int orderId, CWidget target,
			AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
		return false;
	}

	@Override
	protected boolean innerCheckCanTargetSpell(CSimulation game, CUnit unit, int orderId, AbilityPointTarget target,
			AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
		return false;
	}

	@Override
	protected boolean innerCheckCanTargetSpell(CSimulation game, CUnit unit, int orderId,
			AbilityTargetCheckReceiver<Void> receiver) {
		return true;
	}

	@Override
	protected boolean innerCheckCanUseSpell(CSimulation game, CUnit unit, int orderId,
			AbilityActivationReceiver receiver) {
		return true;
	}

}
