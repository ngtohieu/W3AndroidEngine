package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class ABDeathReplacementEffect implements CUnitDeathReplacementEffect {

	private Map<String, Object> localStore;
	private List<ABAction> actions;
	
	private int triggerId = 0;
	private boolean useCastId;
	
	public ABDeathReplacementEffect(Map<String, Object> localStore, List<ABAction> actions, int castId, boolean useCastId) {
		this.localStore = localStore;
		this.actions = actions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}

	@Override
	public CUnitDeathReplacementStacking onDeath(CSimulation simulation, CUnit unit, CUnit killer,
			CUnitDeathReplacementResult result) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		final Object killerBefore = localStore.put(ABLocalStoreKeys.KILLINGUNIT + id, killer);
		final Object dyingBefore = localStore.put(ABLocalStoreKeys.DYINGUNIT + id, unit);
		final Object resultBefore = localStore.put(ABLocalStoreKeys.DEATHRESULT + id, result);
		CUnitDeathReplacementStacking stacking = new CUnitDeathReplacementStacking();
		final Object stackingBefore = localStore.put(ABLocalStoreKeys.DEATHSTACKING + id, stacking);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, unit, localStore, id);
			}
		}
		if (result.isReincarnating()) {
			unit.setReincarnation((CTimer) this.localStore.get(ABLocalStoreKeys.LASTSTARTEDTIMER),
					(SimulationRenderComponent) this.localStore.get(ABLocalStoreKeys.LASTCREATEDFX));
		}
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.KILLINGUNIT + id, killerBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DYINGUNIT + id, dyingBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DEATHRESULT + id, resultBefore);
		ABListenerValues.takeBack(localStore, ABLocalStoreKeys.DEATHSTACKING + id, stackingBefore);
		return stacking;
	}

}
