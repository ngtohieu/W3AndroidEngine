package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.event;

import java.util.List;
import java.util.Map;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

public class ABWidgetEvent extends CWidgetEvent {

	private CSimulation game;
	private CUnit caster;
	private Map<String, Object> localStore;
	private int castId;

	private ABCondition condition;
	private List<ABAction> actions;

	public ABWidgetEvent(CSimulation game, CUnit caster, Map<String, Object> localStore, int castId, CWidget widget,
			JassGameEventsWar3 eventType, ABCondition condition, List<ABAction> actions) {
		super(game.getGlobalScope(), widget, null, eventType, null);
		this.game = game;
		this.caster = caster;
		this.localStore = localStore;
		this.castId = castId;

		this.condition = condition;
		this.actions = actions;
	}

	@Override
	public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
		final Object[] outerValues = new Object[7];
		if (scope instanceof CommonTriggerExecutionScope) {
			final CommonTriggerExecutionScope eventScope = (CommonTriggerExecutionScope) scope;
			swapEventValues(outerValues, eventScope.getSpellTargetUnit(), eventScope.getSpellTargetPoint(),
					eventScope.getSpellTargetItem(), eventScope.getSpellTargetDestructable(),
					eventScope.getSpellAbilityUnit(), eventScope.getSpellAbilityId(), eventScope.getSpellAbility());
		}
		if (condition == null || condition.callback(game, caster, localStore, castId)) {
			if (actions != null) {
				for (ABAction action : actions) {
					action.runAction(game, caster, localStore, castId);
				}
			}
		}
		// The event may have fired in the middle of another one of the same cast, which goes on with its own values.
		swapEventValues(null, outerValues);
	}

	private void swapEventValues(final Object[] previousValues, final Object... values) {
		final String[] keys = { ABLocalStoreKeys.EVENTTARGETEDUNIT, ABLocalStoreKeys.EVENTTARGETEDLOCATION,
				ABLocalStoreKeys.EVENTTARGETEDITEM, ABLocalStoreKeys.EVENTTARGETEDDESTRUCTABLE,
				ABLocalStoreKeys.EVENTCASTINGUNIT, ABLocalStoreKeys.EVENTABILITYID, ABLocalStoreKeys.EVENTABILITY };
		for (int i = 0; i < keys.length; i++) {
			final String key = keys[i] + castId;
			final Object previous = (values[i] == null) ? this.localStore.remove(key)
					: this.localStore.put(key, values[i]);
			if (previousValues != null) {
				previousValues[i] = previous;
			}
		}
	}

}
