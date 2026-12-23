package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.fx;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;

public class ABActionCreateLightningEffect implements ABAction {

	private ABUnitCallback origin;
	private ABUnitCallback target;
	private ABIDCallback id;
	private ABFloatCallback duration;
	private ABIntegerCallback index;
	private ABFloatCallback delay;

	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		int i = 0;
		if (index != null) {
			i = index.callback(game, caster, localStore, castId);
		}
		War3ID theId = null;
		if (id == null) {
			theId = (War3ID) localStore.get(ABLocalStoreKeys.ALIAS);
		} else {
			theId = id.callback(game, caster, localStore, castId);
		}
		final float theDelay = delay == null ? 0 : delay.callback(game, caster, localStore, castId);
		if (theDelay > 0) {
			// The units are asked for now: the attack they come from is over when the bolt appears.
			new LightningTimer(localStore, origin.callback(game, caster, localStore, castId),
					target.callback(game, caster, localStore, castId), theId, i,
					duration == null ? null : duration.callback(game, caster, localStore, castId)).start(game,
							theDelay);
		} else if (duration != null) {
			SimulationRenderComponentLightning ret = game.createAbilityLightning(
					origin.callback(game, caster, localStore, castId), theId, i,
					target.callback(game, caster, localStore, castId),
					duration.callback(game, caster, localStore, castId));
			localStore.put(ABLocalStoreKeys.LASTCREATEDLIGHTNING, ret);
		} else {
			SimulationRenderComponentLightning ret = game.createAbilityLightning(
					origin.callback(game, caster, localStore, castId), theId, i,
					target.callback(game, caster, localStore, castId));
			localStore.put(ABLocalStoreKeys.LASTCREATEDLIGHTNING, ret);
		}
	}

	private static final class LightningTimer extends CTimer {
		private final Map<String, Object> localStore;
		private final CUnit source;
		private final CUnit target;
		private final War3ID id;
		private final int index;
		private final Float duration;

		private LightningTimer(final Map<String, Object> localStore, final CUnit source, final CUnit target,
				final War3ID id, final int index, final Float duration) {
			this.localStore = localStore;
			this.source = source;
			this.target = target;
			this.id = id;
			this.index = index;
			this.duration = duration;
		}

		private void start(final CSimulation game, final float delay) {
			setTimeoutTime(delay);
			start(game);
		}

		@Override
		public void onFire(final CSimulation game) {
			this.localStore.put(ABLocalStoreKeys.LASTCREATEDLIGHTNING, this.duration == null
					? game.createAbilityLightning(this.source, this.id, this.index, this.target)
					: game.createAbilityLightning(this.source, this.id, this.index, this.target, this.duration));
		}
	}
}
