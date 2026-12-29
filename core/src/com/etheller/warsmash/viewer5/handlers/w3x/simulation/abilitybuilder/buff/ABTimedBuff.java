package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CIllusionRules;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural.ABActionDeleteStoredValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingFx;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class ABTimedBuff extends ABGenericTimedBuff {

	private List<ABAction> onAddActions;
	private List<ABAction> onRemoveActions;
	private List<ABAction> onExpireActions;

	private CEffectType artType = CEffectType.TARGET;
	private NonStackingFx fx;
	private SimulationRenderComponent sfx;
	private SimulationRenderComponent lsfx;

	protected int castId = 0;

	private List<StateModBuff> stateMods = null;
	private List<NonStackingStatBuff> statBuffs = null;

	/** The next ticks of its periodic actions in the store of the ability; null while there are none. */
	private List<String> periodicTickKeys = null;
	private boolean removed = false;
	/** The key of its periodic actions made last, asked for at every tick, and the unit's handle id and cast it is for. */
	@SavedTransient
	private String periodicTickKey;
	@SavedTransient
	private int periodicTickKeyUnit;
	@SavedTransient
	private int periodicTickKeyCast;
	/** Started when the unit got the buff, such as the one that lets it fade; its actions are for that unit. */
	private CTimer startedTimer = null;

	/** Whether the area is over whose buff this is; null for one that is not of an area. */
	private ABBooleanCallback areaIsOver = null;

	/** What its removal took out of the store of the ability: a stolen buff goes on with it on another unit. */
	private Map<String, Object> takenValues = null;

	public ABTimedBuff(int handleId, War3ID alias, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, float duration, boolean showTimedLifeBar, List<ABAction> onAddActions,
			List<ABAction> onRemoveActions, List<ABAction> onExpireActions, boolean showIcon, final int castId,
			final boolean leveled, final boolean positive, final boolean dispellable) {
		this(handleId, alias, localStore, sourceAbility, sourceUnit, duration, showTimedLifeBar, onAddActions,
				onRemoveActions, onExpireActions, castId, leveled, positive, dispellable);
		this.setIconShowing(showIcon);
	}

	public ABTimedBuff(int handleId, War3ID alias, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, float duration, boolean showTimedLifeBar, List<ABAction> onAddActions,
			List<ABAction> onRemoveActions, List<ABAction> onExpireActions, final int castId, final boolean leveled,
			final boolean positive, final boolean dispellable) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, showTimedLifeBar, leveled, positive,
				dispellable);
		this.onAddActions = onAddActions;
		this.onRemoveActions = onRemoveActions;
		this.onExpireActions = onExpireActions;
		this.castId = castId;

		this.setLevel(null, null, (int) localStore.getOrDefault(ABLocalStoreKeys.CURRENTLEVEL, 1));
	}

	@Override
	public boolean isReplacedBy(final ABGenericTimedBuff newer) {
		return (this.getAlias() != newer.getAlias()) && (isFromChangedAbility() || newer.isFromChangedAbility());
	}

	public void setAreaIsOver(final ABBooleanCallback areaIsOver) {
		this.areaIsOver = areaIsOver;
	}

	/**
	 * The time left of a buff stands still while a script pauses its unit. Measured on 1.29: the buff of an area (Flame
	 * Strike, Earthquake) is gone all the same when the area is over.
	 */
	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		if ((this.areaIsOver != null) && this.areaIsOver.callback(game, unit, this.localStore, this.castId)) {
			unit.remove(game, this);
		}
	}

	public void setArtType(CEffectType artType) {
		this.artType = artType;
	}

	@Override
	protected void onBuffAdd(CSimulation game, CUnit unit) {
		this.removed = false;
		if (this.takenValues != null) {
			this.localStore.putAll(this.takenValues);
		}
		if (this.fx != null) {
			unit.removeNonStackingFx(game, this.fx);
		}
		if (this.getAlias() != null) {
			if (artType != null) {
				this.fx = unit.addNonStackingFx(game, getAlias().asStringValue(), getAlias(), artType);
			}
			this.sfx = game.unitSoundEffectEvent(unit, getAlias());
			this.lsfx = game.unitLoopSoundEffectEvent(unit, getAlias());
		}
		if (this.statBuffs != null) {
			for (NonStackingStatBuff buff : this.statBuffs) {
				if (!isArmorKeptFrom(game, unit, buff)) {
					unit.addNonStackingStatBuff(game, buff);
				}
			}
		}
		if (this.stateMods != null) {
			for (StateModBuff mod : this.stateMods) {
				unit.addStateModBuff(mod);
				unit.computeUnitState(game, mod.getBuffType());
			}
		}
		if (onAddActions != null) {
			localStore.put(ABLocalStoreKeys.BUFF, this);
			final Object timerBefore = localStore.get(ABLocalStoreKeys.LASTSTARTEDTIMER);
			for (ABAction action : onAddActions) {
				action.runAction(game, unit, localStore, castId);
			}
			final Object timer = localStore.get(ABLocalStoreKeys.LASTSTARTEDTIMER);
			this.startedTimer = timer == timerBefore ? null : (CTimer) timer;
			localStore.remove(ABLocalStoreKeys.BUFF);
		}
	}

	/** Only armor: whether the regeneration of such a buff follows its constant is not known. */
	private static boolean isArmorKeptFrom(final CSimulation game, final CUnit unit, final NonStackingStatBuff buff) {
		final NonStackingStatBuffType type = buff.getBuffType();
		return ((type == NonStackingStatBuffType.DEF) || (type == NonStackingStatBuffType.DEFPCT))
				&& !CIllusionRules.getsDefense(game, unit);
	}

	@Override
	protected void onBuffRemove(CSimulation game, CUnit unit) {
		if (this.fx != null) {
			unit.removeNonStackingFx(game, this.fx);
		}
		if (this.sfx != null) {
			this.sfx.remove();
		}
		if (this.lsfx != null) {
			this.lsfx.remove();
		}
		final Map<String, Object> valuesBefore = this.takenValues;
		this.takenValues = null;
		if (onRemoveActions != null) {
			localStore.put(ABLocalStoreKeys.BUFF, this);
			for (ABAction action : onRemoveActions) {
				if (action instanceof ABActionDeleteStoredValue) {
					takeValue(((ABActionDeleteStoredValue) action).getStoreKey(game, unit, localStore, castId));
				}
				else {
					action.runAction(game, unit, localStore, castId);
				}
			}
			localStore.remove(ABLocalStoreKeys.BUFF);
		}
		forgetValues(valuesBefore);
		if (this.statBuffs != null) {
			for (NonStackingStatBuff buff : this.statBuffs) {
				if (isArmorKeptFrom(game, unit, buff)) {
					CIllusionRules.removeIfGiven(game, unit, buff);
				}
				else {
					unit.removeNonStackingStatBuff(game, buff);
				}
			}
		}
		if (this.stateMods != null) {
			for (StateModBuff mod : this.stateMods) {
				unit.removeStateModBuff(mod);
				unit.computeUnitState(game, mod.getBuffType());
			}
		}
		forgetPeriodicTicks(unit);
	}

	private void takeValue(final String key) {
		final Object value = this.localStore.remove(key);
		if (value != null) {
			if (this.takenValues == null) {
				this.takenValues = new LinkedHashMap<>();
			}
			this.takenValues.put(key, value);
		}
	}

	/** Those kept for the unit it was stolen from have other keys than the ones its end deletes. */
	private void forgetValues(final Map<String, Object> values) {
		if (values != null) {
			for (final String key : values.keySet()) {
				this.localStore.remove(key);
			}
		}
	}

	@Override
	public void cleanUpUniqueValues() {
		for (final String key : getUniqueKeys()) {
			takeValue(key);
		}
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		super.onUnitRemovedFromGame(game, unit);
		forgetValues(this.takenValues);
		if (this.startedTimer != null) {
			this.startedTimer.kill(game);
		}
		if (this.onRemoveActions != null) {
			this.localStore.put(ABLocalStoreKeys.BUFF, this);
			runEndBesideUnit(game, unit, this.castId, this.onRemoveActions);
			this.localStore.remove(ABLocalStoreKeys.BUFF);
		}
		forgetPeriodicTicks(unit);
	}

	/** The key of the next tick of a periodic action that counts for the unit of a handle id, -1: for the cast alone. */
	public String getPeriodicTickKey(final int castId, final int unitHandleId) {
		if ((this.periodicTickKey == null) || (this.periodicTickKeyCast != castId)
				|| (this.periodicTickKeyUnit != unitHandleId)) {
			this.periodicTickKeyCast = castId;
			this.periodicTickKeyUnit = unitHandleId;
			final String castKey = ABLocalStoreKeys.PERIODICNEXTTICK + castId;
			this.periodicTickKey = unitHandleId == -1 ? castKey : castKey + "$" + unitHandleId;
		}
		return this.periodicTickKey;
	}

	public void storePeriodicTick(final String key, final double tick) {
		if (this.removed) {
			return;
		}
		final Object stored = this.localStore.get(key);
		if (!(stored instanceof Double) || (((Double) stored).doubleValue() != tick)) {
			this.localStore.put(key, tick);
		}
		if (this.periodicTickKeys == null) {
			this.periodicTickKeys = new ArrayList<>();
		}
		if (!this.periodicTickKeys.contains(key)) {
			this.periodicTickKeys.add(key);
		}
	}

	void addPeriodicTickKeys(final Set<String> keys) {
		if (this.periodicTickKeys != null) {
			keys.addAll(this.periodicTickKeys);
		}
	}

	/**
	 * A next tick left behind would be long past when the unit gets the buff again, and every period since then would be
	 * made up at once. Stacked buffs of one ability share their ticks: they go on with the ones that stay.
	 */
	private void forgetPeriodicTicks(final CUnit unit) {
		this.removed = true;
		if (this.periodicTickKeys == null) {
			return;
		}
		ABTimedBuff heir = null;
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability != this) && (ability.getClass() == getClass())) {
				final ABTimedBuff other = (ABTimedBuff) ability;
				if ((other.localStore == this.localStore) && (other.castId == this.castId) && !other.removed) {
					heir = other;
					break;
				}
			}
		}
		if (heir == null) {
			for (final String key : this.periodicTickKeys) {
				this.localStore.remove(key);
			}
		}
		else if (heir.periodicTickKeys == null) {
			heir.periodicTickKeys = this.periodicTickKeys;
		}
		else {
			for (final String key : this.periodicTickKeys) {
				if (!heir.periodicTickKeys.contains(key)) {
					heir.periodicTickKeys.add(key);
				}
			}
		}
		this.periodicTickKeys = null;
	}

	@Override
	protected void onBuffExpire(CSimulation game, CUnit unit) {
		if (onExpireActions != null) {
			localStore.put(ABLocalStoreKeys.BUFF, this);
			for (ABAction action : onExpireActions) {
				action.runAction(game, unit, localStore, castId);
			}
			localStore.remove(ABLocalStoreKeys.BUFF);
		}
	}

	public void setStateMods(List<StateModBuff> stateMods) {
		this.stateMods = stateMods;
	}

	public void setStatBuffs(List<NonStackingStatBuff> statBuffs) {
		this.statBuffs = statBuffs;
	}

	/** Of the unit that has the buff. */
	public void scaleStatBuffs(final CSimulation game, final CUnit unit, final float factor) {
		if (this.statBuffs == null) {
			return;
		}
		for (final NonStackingStatBuff buff : this.statBuffs) {
			buff.setValue(buff.getValue() * factor);
			if (buff.getBuffType().isHeroStat()) {
				unit.computeDerivedHeroFields(game, buff.getBuffType());
			}
			else {
				unit.computeDerivedFields(buff.getBuffType());
			}
		}
	}

}
