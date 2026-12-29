package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABActionGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

public class ABTimedTickingBuff extends ABTimedBuff {

	private List<ABAction> onTickActions;
	/** The step in which another buff of the cast has held up the ticks they share. */
	@SavedTransient
	private int postponedInTick;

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
				postponePeriodicTicks(game, unit, skippedSteps);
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
	 * as late as the pause was long. The buffs of one cast on the unit share their ticks, so the first of them to go on
	 * holds them up for all.
	 */
	private void postponePeriodicTicks(final CSimulation game, final CUnit unit, final int skippedSteps) {
		final int tick = game.getGameTurnTick();
		if (this.postponedInTick == tick) {
			return;
		}
		int steps = skippedSteps;
		final Set<String> keys = new LinkedHashSet<>();
		addPeriodicTickKeys(keys);
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability != this) && (ability instanceof ABTimedTickingBuff)) {
				final ABTimedTickingBuff other = (ABTimedTickingBuff) ability;
				if ((other.localStore == this.localStore) && (other.castId == this.castId)) {
					steps = Math.max(steps, other.getSkippedSteps(game));
					other.addPeriodicTickKeys(keys);
					other.postponedInTick = tick;
				}
			}
		}
		for (final String key : keys) {
			final Object next = this.localStore.get(key);
			if (next instanceof Number) {
				this.localStore.put(key, ((Number) next).doubleValue() + steps);
			}
		}
	}

}
