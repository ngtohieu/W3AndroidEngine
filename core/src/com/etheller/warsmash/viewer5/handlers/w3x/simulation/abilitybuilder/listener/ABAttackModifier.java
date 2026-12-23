package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

public class ABAttackModifier implements CUnitAttackModifier {
	private ABIntegerCallback priority;
	private ABCondition preLaunchCondition;
	private List<ABAction> preLaunchModification;
	private ABCondition condition;
	private List<ABAction> modification;

	private Map<String, Object> localStore;
	private int castId = Integer.MAX_VALUE;
	private int nextAttackInstanceId = Integer.MAX_VALUE;
	private boolean useCastId;

	public ABAttackModifier(Map<String, Object> localStore, int castId, ABIntegerCallback priority,
			ABCondition preLaunchCondition, List<ABAction> preLaunchModification, ABCondition condition,
			List<ABAction> modification, boolean useCastId) {
		this.localStore = localStore;
		this.priority = priority;
		this.preLaunchCondition = preLaunchCondition;
		this.condition = condition;
		this.preLaunchModification = preLaunchModification;
		this.modification = modification;
		this.useCastId = useCastId;
		if (useCastId) {
			this.castId = castId;
		}
	}

	/**
	 * Without a cast id each attack gets its own instance id, counting down from the top so it never meets the
	 * ability's cast ids, and keeps it from the swing start to the hit.
	 */
	private int selectAttackInstance(final CUnitAttackSettings settings) {
		if (this.useCastId || (settings == null)) {
			return this.castId;
		}
		int id = settings.getInstanceId(this);
		if (id == 0) {
			id = this.nextAttackInstanceId--;
			settings.setInstanceId(this, id);
		}
		this.castId = id;
		return id;
	}

	@Override
	public int getPriority(CSimulation simulation, CUnit source, AbilityTarget target, CUnitAttack attack,
			CUnitAttackSettings settings) {
		final int id = selectAttackInstance(settings);
		localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, source);
		localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
		localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);
		int prio = this.priority.callback(simulation, source, this.localStore, id);
		localStore.remove(ABLocalStoreKeys.ATTACKINGUNIT + id);
		localStore.remove(ABLocalStoreKeys.ATTACKTARGET + id);
		localStore.remove(ABLocalStoreKeys.THEATTACK + id);
		return prio;
	}

	@Override
	public boolean checkPreLaunchApplication(CSimulation simulation, CUnit source, AbilityTarget target,
			CUnitAttack attack, CUnitAttackSettings settings) {
		final int id = selectAttackInstance(settings);
		boolean ret = true;
		if (this.preLaunchCondition != null) {
			localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, source);
			localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
			localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);
			ret = this.preLaunchCondition.callback(simulation, source, this.localStore, id);
			localStore.remove(ABLocalStoreKeys.ATTACKINGUNIT + id);
			localStore.remove(ABLocalStoreKeys.ATTACKTARGET + id);
			localStore.remove(ABLocalStoreKeys.THEATTACK + id);
		}
		return ret;
	}

	@Override
	public void applyPreLaunchModification(CSimulation simulation, CUnit source, AbilityTarget target,
			CUnitAttack attack, CUnitAttackSettings settings, CUnitPriorityLoopData loop) {
		final int id = selectAttackInstance(settings);
		if (this.preLaunchModification != null) {
			localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, source);
			localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
			localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);

			localStore.put(ABLocalStoreKeys.ATTACKSETTINGS + id, settings);
			localStore.put(ABLocalStoreKeys.ATTACKMODLOOP + id, loop);
			for (ABAction action : this.preLaunchModification) {
				action.runAction(simulation, source, this.localStore, id);
			}
			localStore.remove(ABLocalStoreKeys.ATTACKINGUNIT + id);
			localStore.remove(ABLocalStoreKeys.ATTACKTARGET + id);
			localStore.remove(ABLocalStoreKeys.THEATTACK + id);
			localStore.remove(ABLocalStoreKeys.ATTACKSETTINGS + id);
			localStore.remove(ABLocalStoreKeys.ATTACKMODLOOP + id);
		}
	}

	@Override
	public boolean checkApplication(CSimulation simulation, CUnit source, AbilityTarget target, CUnitAttack attack,
			CUnitAttackSettings settings) {
		final int id = selectAttackInstance(settings);
		boolean ret = true;
		if (this.condition != null) {
			localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, source);
			localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
			localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);
			ret = this.condition.callback(simulation, source, this.localStore, id);
			localStore.remove(ABLocalStoreKeys.ATTACKINGUNIT + id);
			localStore.remove(ABLocalStoreKeys.ATTACKTARGET + id);
			localStore.remove(ABLocalStoreKeys.THEATTACK + id);
		}
		return ret;
	}

	@Override
	public void applyModification(CSimulation simulation, CUnit source, AbilityTarget target, CUnitAttack attack,
			CUnitAttackSettings settings, CUnitPriorityLoopData loop) {
		final int id = selectAttackInstance(settings);
		if (this.modification != null) {
			localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, source);
			localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
			localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);

			localStore.put(ABLocalStoreKeys.ATTACKSETTINGS + id, settings);
			localStore.put(ABLocalStoreKeys.ATTACKMODLOOP + id, loop);
			for (ABAction action : this.modification) {
				action.runAction(simulation, source, this.localStore, id);
			}
			localStore.remove(ABLocalStoreKeys.ATTACKINGUNIT + id);
			localStore.remove(ABLocalStoreKeys.ATTACKTARGET + id);
			localStore.remove(ABLocalStoreKeys.THEATTACK + id);
			localStore.remove(ABLocalStoreKeys.ATTACKSETTINGS + id);
			localStore.remove(ABLocalStoreKeys.ATTACKMODLOOP + id);
		}
	}

}
