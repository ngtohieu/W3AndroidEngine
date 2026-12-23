package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

public class ABAttackPreDamageListener implements CUnitAttackPreDamageListener {

	private Map<String, Object> localStore;
	private List<ABAction> actions;

	private int triggerId = 0;
	private boolean useCastId;

	public ABAttackPreDamageListener(Map<String, Object> localStore, List<ABAction> actions, int castId,
			boolean useCastId) {
		this.localStore = localStore;
		this.actions = actions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}

	@Override
	public CUnitAttackEffectListenerStacking onAttack(CSimulation simulation, CUnit attacker, AbilityTarget target,
			AbilityPointTarget attackImpactLocation, CUnitAttack attack, CUnitAttackSettings settings,
			CUnitAttackPreDamageListenerDamageModResult damageResult) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		final Object attackerBefore = localStore.put(ABLocalStoreKeys.ATTACKINGUNIT + id, attacker);
		final Object targetBefore = localStore.put(ABLocalStoreKeys.ATTACKTARGET + id, target);
		final Object locationBefore = localStore.put(ABLocalStoreKeys.ATTACKIMPACTLOCATION + id, attackImpactLocation);
		final Object attackBefore = localStore.put(ABLocalStoreKeys.THEATTACK + id, attack);
		final Object settingsBefore = localStore.put(ABLocalStoreKeys.ATTACKSETTINGS + id, settings);
		final Object baseBefore = localStore.put(ABLocalStoreKeys.BASEDAMAGEDEALT + id, damageResult.getBaseDamage());
		final Object bonusBefore = localStore.put(ABLocalStoreKeys.BONUSDAMAGEDEALT + id, damageResult.getBonusDamage());
		final Object resultBefore = localStore.put(ABLocalStoreKeys.PREDAMAGERESULT + id, damageResult);
		CUnitAttackEffectListenerStacking stacking = new CUnitAttackEffectListenerStacking();
		final Object stackingBefore = localStore.put(ABLocalStoreKeys.PREDAMAGESTACKING + id, stacking);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, attacker, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKINGUNIT + id, attackerBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKTARGET + id, targetBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKIMPACTLOCATION + id, locationBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.THEATTACK + id, attackBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ATTACKSETTINGS + id, settingsBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.BASEDAMAGEDEALT + id, baseBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.BONUSDAMAGEDEALT + id, bonusBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.PREDAMAGERESULT + id, resultBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.PREDAMAGESTACKING + id, stackingBefore);
		return stacking;
	}

}
