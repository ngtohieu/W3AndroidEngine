package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEvasionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

public class ABAttackEvasionListener implements CUnitAttackEvasionListener {

	private Map<String, Object> localStore;
	private List<ABCondition> conditions;
	
	private int triggerId = 0;
	private boolean useCastId;
	
	public ABAttackEvasionListener(Map<String, Object> localStore, List<ABCondition> conditions, int castId, boolean useCastId) {
		this.localStore = localStore;
		this.conditions = conditions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}
	
	@Override
	public boolean onAttack(CSimulation simulation, CUnit attacker, CUnit target, boolean isAttack, boolean isRanged,
			CAttackType attackType, CDamageType damageType) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		boolean evade = false;
		final Object attackerBefore = localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, attacker);
		final Object targetBefore = localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
		final Object isAttackBefore = localStore.put(ABLocalStoreKeys.DAMAGEISATTACK + id, isAttack);
		final Object isRangedBefore = localStore.put(ABLocalStoreKeys.DAMAGEISRANGED + id, isRanged);
		final Object attackTypeBefore = localStore.put(ABLocalStoreKeys.ATTACKTYPE + id, attackType);
		final Object damageTypeBefore = localStore.put(ABLocalStoreKeys.DAMAGETYPE + id, damageType);
		if (conditions != null) {
			for (ABCondition condition : conditions) {
				evade = evade || condition.callback(simulation, target, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKINGUNIT + id, attackerBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKTARGET + id, targetBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGEISATTACK + id, isAttackBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGEISRANGED + id, isRangedBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKTYPE + id, attackTypeBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DAMAGETYPE + id, damageTypeBefore);
		return evade;
	}

}
