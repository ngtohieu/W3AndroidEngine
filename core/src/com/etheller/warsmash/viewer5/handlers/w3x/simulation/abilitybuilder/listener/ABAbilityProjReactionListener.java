package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.listeners.CUnitAbilityProjReactionListener;

public class ABAbilityProjReactionListener implements CUnitAbilityProjReactionListener {

	private Map<String, Object> localStore;
	private List<ABAction> actions;
	
	private int triggerId = 0;
	private boolean useCastId;
	
	public ABAbilityProjReactionListener(Map<String, Object> localStore, List<ABAction> actions, int castId, boolean useCastId) {
		this.localStore = localStore;
		this.actions = actions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}
	
	@Override
	public boolean onHit(final CSimulation simulation, CUnit source, CUnit target, CProjectile projectile) {
		if (!this.useCastId) {
			this.triggerId++;
		}
		final int id = this.triggerId;
		final Object allowHitBefore = localStore.put(ABLocalStoreKeys.REACTIONALLOWHIT + id, true);
		final Object casterBefore = localStore.put(ABLocalStoreKeys.REACTIONABILITYCASTER + id, source);
		final Object targetBefore = localStore.put(ABLocalStoreKeys.REACTIONABILITYTARGET + id, target);
		final Object projectileBefore = localStore.put(ABLocalStoreKeys.ABILITYPROJ + id, projectile);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, target, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.REACTIONABILITYCASTER + id, casterBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.REACTIONABILITYTARGET + id, targetBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.ABILITYPROJ + id, projectileBefore);
		final boolean allowHit = (boolean) localStore.get(ABLocalStoreKeys.REACTIONALLOWHIT + id);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.REACTIONALLOWHIT + id, allowHitBefore);
		return allowHit;
	}

}
