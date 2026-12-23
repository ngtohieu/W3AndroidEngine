package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABActionGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

public class ABTimedTickingBuff extends ABTimedBuff {

	private List<ABAction> onTickActions;

	public ABTimedTickingBuff(int handleId, War3ID alias, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, float duration, boolean showTimedLifeBar, List<ABAction> onAddActions,
			List<ABAction> onRemoveActions, List<ABAction> onExpireActions, List<ABAction> onTickActions,
			boolean showIcon, final int castId, final boolean leveled, final boolean positive,
			final boolean dispellable) {
		this(handleId, alias, localStore, sourceAbility, sourceUnit, duration, showTimedLifeBar, onAddActions,
				onRemoveActions, onExpireActions, onTickActions, castId, leveled, positive, dispellable);
		this.setIconShowing(showIcon);
	}

	public ABTimedTickingBuff(int handleId, War3ID alias, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, float duration, boolean showTimedLifeBar, List<ABAction> onAddActions,
			List<ABAction> onRemoveActions, List<ABAction> onExpireActions, List<ABAction> onTickActions,
			final int castId, final boolean leveled, final boolean positive, final boolean dispellable) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, showTimedLifeBar, onAddActions,
				onRemoveActions, onExpireActions, castId, leveled, positive, dispellable);
		this.onTickActions = onTickActions;
	}

	@Override
	public void onTick(CSimulation game, CUnit unit) {
		if (onTickActions != null) {
			final int skippedSteps = getSkippedSteps(game);
			if (skippedSteps > 0) {
				postponePeriodicTicks(skippedSteps);
			}
			localStore.put(ABLocalStoreKeys.BUFF, this);
			ABActionGuard.runAll("buff tick", onTickActions, game, unit, localStore, castId);
			localStore.remove(ABLocalStoreKeys.BUFF);
		}
		super.onTick(game, unit);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		super.onBuffRemove(game, unit);
		forgetPeriodsOf(unit);
	}

	/**
	 * An attack ability gives all its buffs one cast id, so the periods counted for the unit would still be there for its
	 * next buff, which would make up for all the time in between.
	 */
	private void forgetPeriodsOf(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability != this) && (ability instanceof ABTimedTickingBuff)
					&& (((ABTimedTickingBuff) ability).localStore == this.localStore)
					&& (((ABTimedTickingBuff) ability).castId == this.castId)) {
				return;
			}
		}
		this.localStore.remove(ABLocalStoreKeys.PERIODICNEXTTICK + this.castId + "$" + unit.getHandleId());
	}

	/**
	 * Measured on 1.29: a paused unit takes no periodic damage and none is made up afterwards; the next period comes
	 * as late as the pause was long.
	 */
	private void postponePeriodicTicks(final int skippedSteps) {
		final String key = ABLocalStoreKeys.PERIODICNEXTTICK + castId;
		final String uniquePrefix = key + "$";
		final List<String> keys = new ArrayList<>();
		for (final String storeKey : localStore.keySet()) {
			if (storeKey.equals(key) || storeKey.startsWith(uniquePrefix)) {
				keys.add(storeKey);
			}
		}
		for (final String storeKey : keys) {
			final Object next = localStore.get(storeKey);
			if (next instanceof Number) {
				localStore.put(storeKey, ((Number) next).doubleValue() + skippedSteps);
			}
		}
	}

}
