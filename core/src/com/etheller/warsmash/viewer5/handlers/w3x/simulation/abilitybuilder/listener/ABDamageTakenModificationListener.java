package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CDamageTakenPhase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

public class ABDamageTakenModificationListener implements CUnitAttackDamageTakenModificationListener {

	private Map<String, Object> localStore;
	private List<ABAction> actions;
	
	private int triggerId = 0;
	private boolean useCastId;
	/** One of {@link CDamageTakenPhase}; the first when the ability does not say. */
	private int phase;
	
	public ABDamageTakenModificationListener(Map<String, Object> localStore, List<ABAction> actions, int castId, boolean useCastId, int phase) {
		this.localStore = localStore;
		this.actions = actions;
		this.useCastId = useCastId;
		this.phase = phase;
		if (useCastId) {
			this.triggerId = castId;
		}
	}
	
	@Override
	public CUnitAttackDamageTakenModificationListenerDamageModResult onDamage(CSimulation simulation, CUnit attacker,
			CUnit target, final CDamageFlags flags, CAttackType attackType, CDamageType damageType,
			CUnitAttackDamageTakenModificationListenerDamageModResult previousDamage) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		final Object damagingUnitBefore = localStore.put(ABLocalStoreKeys.DAMAGINGUNIT + id, attacker);
		final Object damagedUnitBefore = localStore.put(ABLocalStoreKeys.DAMAGEDUNIT + id, target);
		final Object isAttackBefore = localStore.put(ABLocalStoreKeys.DAMAGEISATTACK + id, flags.isAttack());
		final Object isRangedBefore = localStore.put(ABLocalStoreKeys.DAMAGEISRANGED + id, flags.isRanged());
		final Object attackTypeBefore = localStore.put(ABLocalStoreKeys.ATTACKTYPE + id, attackType);
		final Object damageTypeBefore = localStore.put(ABLocalStoreKeys.DAMAGETYPE + id, damageType);
		final Object baseBefore = localStore.put(ABLocalStoreKeys.BASEDAMAGEDEALT + id, previousDamage.getBaseDamage());
		final Object bonusBefore = localStore.put(ABLocalStoreKeys.BONUSDAMAGEDEALT + id, previousDamage.getBonusDamage());
		final Object resultBefore = localStore.put(ABLocalStoreKeys.DAMAGEMODRESULT + id, previousDamage);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, target, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGINGUNIT + id, damagingUnitBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGEDUNIT + id, damagedUnitBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGEISATTACK + id, isAttackBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGEISRANGED + id, isRangedBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKTYPE + id, attackTypeBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGETYPE + id, damageTypeBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.BASEDAMAGEDEALT + id, baseBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.BONUSDAMAGEDEALT + id, bonusBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGEMODRESULT + id, resultBefore);
		return previousDamage;
	}

	@Override
	public int getPhase() {
		return this.phase;
	}

}
