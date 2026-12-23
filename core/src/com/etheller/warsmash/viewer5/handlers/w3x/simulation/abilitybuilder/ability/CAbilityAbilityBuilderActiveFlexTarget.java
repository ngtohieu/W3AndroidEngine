package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.AbstractCAbilityItemInstantUse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

public class CAbilityAbilityBuilderActiveFlexTarget extends CAbilityAbilityBuilderGenericActive {
	private ABBehavior behavior;

	private boolean targetedSpell = false;
	private boolean pointTarget = false;
	private boolean castless;

	public CAbilityAbilityBuilderActiveFlexTarget(int handleId, War3ID alias, War3ID code,
			List<CAbilityTypeAbilityBuilderLevelData> levelData, AbilityBuilderConfiguration config,
			Map<String, Object> localStore) {
		super(handleId, alias, code, levelData, config, localStore);
	}
	
	private void setTargeted(CSimulation game, CUnit unit) {
		if (config.getSpecialFields() != null && config.getSpecialFields().getTargetedSpell() != null) {
			boolean result = true;
			for (ABCondition condition : config.getSpecialFields().getTargetedSpell()) {
				result = result && condition.callback(game, unit, localStore, castId);
			}
			this.targetedSpell = result;
		}
	}
	private void setPointTarget(CSimulation game, CUnit unit) {
		if (config.getSpecialFields() != null && config.getSpecialFields().getPointTargeted() != null) {
			boolean result = true;
			for (ABCondition condition : config.getSpecialFields().getPointTargeted()) {
				result = result && condition.callback(game, unit, localStore, castId);
			}
			this.pointTarget = result;
		}
	}
	protected void determineCastless(CUnit unit) {
		if ((this.item != null && !waitsForItemCastTime(unit)) || this.config.getDisplayFields() != null && this.config.getDisplayFields().getCastlessNoTarget() != null
				&& this.config.getDisplayFields().getCastlessNoTarget().callback(null, unit, localStore, castId)) {
			this.castless = true;
			this.behavior = null;
		} else {
			this.castless = false;
			if (this.behavior == null || !(this.behavior instanceof CBehaviorAbilityBuilderNoTarget)) {
				this.behavior = this.createNoTargetBehavior(unit);
			}
		}
	}

	/**
	 * Measured on 1.29: the spell of a carried item that has a casting time is an ordinary cast, which takes the unit's
	 * order and waits. One without acts inside the order, and so does an item that is used as it is picked up.
	 */
	private boolean waitsForItemCastTime(CUnit unit) {
		final boolean carried = isOfCarriedItem();
		final boolean instant = this.config.getDisplayFields() != null
				&& this.config.getDisplayFields().getInstantCast() != null
				&& this.config.getDisplayFields().getInstantCast().callback(null, unit, localStore, castId);
		return carried && !instant && (this.castTime > 0) && !ignoreCastTime();
	}

	private boolean isOfCarriedItem() {
		final Object slot = this.localStore.get(ABLocalStoreKeys.ITEMSLOT);
		return (slot != null) && (((Integer) slot) >= 0);
	}

	/** Whether a carried item does all of its cast, its cooldown included, inside the order. */
	public boolean isCastInOrder() {
		return !this.targetedSpell && this.castless && isOfCarriedItem();
	}

	private void setBehavior(final CUnit unit) {
		if (this.targetedSpell) {
			if (this.behavior == null || !(this.behavior instanceof CBehaviorAbilityBuilderBase)) {
				this.behavior = this.createRangedBehavior(unit);
			}
		} else {
			this.determineCastless(unit);
		}
	}

	public boolean isTargetedSpell() {
		return this.targetedSpell;
	}

	public boolean isPointTarget() {
		return this.pointTarget;
	}

	@Override
	public boolean isTargetOrder(final int orderId) {
		return this.targetedSpell && (orderId != 0) && (orderId == getBaseOrderId());
	}

	@Override
	public void setLevel(CSimulation game, CUnit unit, int level) {
		super.setLevel(game, unit, level);
		this.setTargeted(game, unit);
		this.setPointTarget(game, unit);
		this.setBehavior(unit);
		
	}

	@Override
	public void onAddDisabled(CSimulation game, CUnit unit) {
		localStore.put(ABLocalStoreKeys.ISFLEXABILITY, this);
		super.onAddDisabled(game, unit);
	}

	@Override
	public void onAdd(CSimulation game, CUnit unit) {
		// The spell of an item has no cast point and no backswing.
		this.behavior = (this.item != null) ? createRangedBehavior(unit)
				: new CBehaviorAbilityBuilderBase(unit, localStore, this);
		this.setTargeted(game, unit);
		this.setPointTarget(game, unit);
		this.setBehavior(unit);
		super.onAdd(game, unit);
		if (this.item != null) {
			// Only now the casting time is known.
			this.setBehavior(unit);
		}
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
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, int playerIndex, final int orderId,
			boolean autoOrder, final AbilityTarget target) {
		this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
		if (!this.isTargetedSpell() && castless && orderId == this.getBaseOrderId()) {
			final Runnable effect = () -> {
				this.runBeginCastingActions(game, caster, orderId);
				this.runEndCastingActions(game, caster, orderId);
			};
			if (isCastInOrder()) {
				AbstractCAbilityItemInstantUse.castCarried(game, caster, this, this.getChargedManaCost(),
						CBehaviorAbilityBuilderBase.cooldownKey(this), getCooldown(), effect);
			}
			else {
				effect.run();
			}
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	@Override
	public CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, CWidget target) {
		if (this.isTargetedSpell() && !this.isPointTarget()) {
			this.castId++;
			this.behavior.setCastId(this.castId);
			this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
			this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId, target.visit(AbilityTargetVisitor.UNIT));
			this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDITEM + castId, target.visit(AbilityTargetVisitor.ITEM));
			this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDDESTRUCTABLE + castId, target.visit(AbilityTargetVisitor.DESTRUCTABLE));
			this.runOnOrderIssuedActions(game, caster, orderId);
			return this.behavior.reset(game, target, playerIndex, orderId, autoOrder);
		} else {
			return null;
		}
	}

	@Override
	public CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, AbilityPointTarget point) {
		if (this.isTargetedSpell() && this.isPointTarget()) {
			this.castId++;
			this.behavior.setCastId(this.castId);
			this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
			localStore.put(ABLocalStoreKeys.ABILITYTARGETEDLOCATION+this.castId, point);
			this.runOnOrderIssuedActions(game, caster, orderId);
			return this.behavior.reset(game, point, playerIndex, orderId, autoOrder);
		} else {
			return null;
		}
	}

	@Override
	public CBehavior beginNoTarget(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder) {
		if (!this.isTargetedSpell()) {
			if (castless) {
				return null;
			} else {
				this.castId++;
				this.behavior.setCastId(this.castId);
				this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
				this.runOnOrderIssuedActions(game, caster, orderId);
				return this.behavior.reset(playerIndex, orderId, autoOrder);
			}
		} else {
			return null;
		}
	}

	@Override
	public void internalBegin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, AbilityTarget target) {
		this.castId++;
		this.localStore.put(ABLocalStoreKeys.PREVIOUSBEHAVIOR, caster.getCurrentBehavior());
		if (this.isTargetedSpell()) {
			if (this.isPointTarget()) {
				this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
				localStore.put(ABLocalStoreKeys.ABILITYTARGETEDLOCATION+this.castId, target.visit(AbilityTargetVisitor.POINT));
				this.runOnOrderIssuedActions(game, caster, orderId);
			} else {
				this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
				this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId, target.visit(AbilityTargetVisitor.UNIT));
				this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDITEM + castId, target.visit(AbilityTargetVisitor.ITEM));
				this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDDESTRUCTABLE + castId, target.visit(AbilityTargetVisitor.DESTRUCTABLE));
				this.runOnOrderIssuedActions(game, caster, orderId);
			}
		} else {
			if (!castless) {
				this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
				this.runOnOrderIssuedActions(game, caster, orderId);
			}
		}
	}

	@Override
	protected boolean innerCheckCanTargetSpell(CSimulation game, CUnit unit, int orderId, CWidget target,
			AbilityTargetCheckReceiver<CWidget> receiver) {
		if (this.isTargetedSpell() && !this.isPointTarget()) {
			return true;
		} else {
			receiver.orderIdNotAccepted();
			return false;
		}
	}

	@Override
	protected boolean innerCheckCanTargetSpell(CSimulation game, CUnit unit, int orderId, AbilityPointTarget target,
			AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		if (this.isTargetedSpell() && this.isPointTarget()) {
			return true;
		} else {
			receiver.orderIdNotAccepted();
			return false;
		}
	}

	@Override
	protected boolean innerCheckCanTargetSpell(CSimulation game, CUnit unit, int orderId,
			AbilityTargetCheckReceiver<Void> receiver) {
		if (!this.isTargetedSpell()) {
			return true;
		} else {
			receiver.orderIdNotAccepted();
			return false;
		}
	}

	@Override
	protected boolean innerCheckCanUseSpell(CSimulation game, CUnit unit, int orderId,
			AbilityActivationReceiver receiver) {
		return true;
	}

}
