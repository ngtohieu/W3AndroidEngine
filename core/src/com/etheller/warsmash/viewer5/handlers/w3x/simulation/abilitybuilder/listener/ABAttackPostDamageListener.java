package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;

public class ABAttackPostDamageListener implements CUnitAttackPostDamageListener {

	private Map<String, Object> localStore;
	private ABIntegerCallback priority;
	private List<ABAction> actions;
	
	private int triggerId = 0;
	private boolean useCastId;
	
	public ABAttackPostDamageListener(Map<String, Object> localStore, ABIntegerCallback priority, List<ABAction> actions, int castId, boolean useCastId) {
		this.localStore = localStore;
		this.priority = priority;
		this.actions = actions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}
	
	@Override
	public void onHit(CSimulation simulation, CUnit attacker, AbilityTarget target, CUnitAttack attack, float damage, CUnitPriorityLoopData loop) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		final Object attackerBefore = localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, attacker);
		final Object targetBefore = localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
		final Object totalBefore = localStore.put(ABLocalStoreKeys.TOTALDAMAGEDEALT + id, damage);
		final Object attackBefore = localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);
		final Object loopBefore = localStore.put(ABLocalStoreKeys.LISTENERLOOP + id, loop);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, attacker, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKINGUNIT + id, attackerBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKTARGET + id, targetBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.TOTALDAMAGEDEALT + id, totalBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.THEATTACK + id, attackBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.LISTENERLOOP + id, loopBefore);
	}

	@Override
	public int getPriority(CSimulation simulation, CUnit attacker, AbilityTarget target, CUnitAttack attack) {
		final int id = this.triggerId;
		final Object attackerBefore = localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, attacker);
		final Object targetBefore = localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
		final Object attackBefore = localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);
		int prio = this.priority.callback(simulation, attacker, this.localStore, id);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKINGUNIT + id, attackerBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKTARGET + id, targetBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.THEATTACK + id, attackBefore);
		return prio;
	}

}
