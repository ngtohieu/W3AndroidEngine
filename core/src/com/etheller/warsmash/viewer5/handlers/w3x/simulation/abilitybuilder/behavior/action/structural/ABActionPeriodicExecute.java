package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.stringcallbacks.ABCallbackGetUnitHandleAsString;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class ABActionPeriodicExecute implements ABAction {
	private final static int HARD_LOOP_CAP = 100;

	private List<ABAction> periodicActions;
	private ABFloatCallback delaySeconds;
	private ABBooleanCallback initialTick;

	private ABCallback unique;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final Object buff = localStore.get(ABLocalStoreKeys.BUFF);
		final ABTimedBuff owner = buff instanceof ABTimedBuff ? (ABTimedBuff) buff : null;
		final String key = key(owner, game, caster, localStore, castId);
		final Number stored = (Number) localStore.get(key);
		double nextActiveTick = stored == null ? 0 : stored.doubleValue();

		final int currentTick = game.getGameTurnTick();
		int iter = 0;
		boolean run = true;
		boolean ended = false;
		while (run && currentTick >= (int)nextActiveTick && iter < HARD_LOOP_CAP) {
			final boolean wasChanneling = Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.CHANNELING));
			if (nextActiveTick <= 0) {
				if ((this.initialTick != null) && this.initialTick.callback(game, caster, localStore, castId)) {
					for (final ABAction periodicAction : this.periodicActions) {
						periodicAction.runAction(game, caster, localStore, castId);
						final Boolean brk = (Boolean) localStore.remove(ABLocalStoreKeys.BREAK);
						if ((brk != null) && brk) {
							run = false;
							break;
						}
					}
				}
				nextActiveTick = currentTick
						+ periodSteps(this.delaySeconds.callback(game, caster, localStore, castId));
			}
			else {
				for (final ABAction periodicAction : this.periodicActions) {
					periodicAction.runAction(game, caster, localStore, castId);
					final Boolean brk = (Boolean) localStore.remove(ABLocalStoreKeys.BREAK);
					if ((brk != null) && brk) {
						run = false;
						break;
					}
				}
				nextActiveTick += periodSteps(this.delaySeconds.callback(game, caster, localStore, castId));
			}
			if (wasChanneling && !Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.CHANNELING))) {
				// The channel ended in this period: the periods that were still owed belong to a channel that is over.
				ended = true;
				break;
			}
			iter++;
		}

		if (ended) {
			localStore.remove(key);
		}
		else if (owner == null) {
			localStore.put(key, nextActiveTick);
		}
		else {
			// A period that killed the unit has ended the buff as well.
			owner.storePeriodicTick(key, nextActiveTick);
		}
	}

	private String key(final ABTimedBuff owner, final CSimulation game, final CUnit caster,
			final Map<String, Object> localStore, final int castId) {
		if ((owner != null) && (this.unique == null)) {
			return owner.getPeriodicTickKey(castId, -1);
		}
		if ((owner != null) && (this.unique instanceof ABCallbackGetUnitHandleAsString)) {
			return owner.getPeriodicTickKey(castId,
					((ABCallbackGetUnitHandleAsString) this.unique).handleId(game, caster, localStore, castId));
		}
		final String castKey = ABLocalStoreKeys.PERIODICNEXTTICK + castId;
		return this.unique == null ? castKey
				: castKey + "$" + this.unique.callback(game, caster, localStore, castId);
	}

	/**
	 * A period keeps its part of a step, but one that is a whole number of steps (0.65 s is 12.9999995 steps as a
	 * float) counts as exactly that, so its periods neither come a step early nor drift.
	 */
	private static double periodSteps(final float seconds) {
		if (!(seconds > 0)) {
			// no delay: the actions run once in each step, not over and over in the same step
			return 1;
		}
		final double steps = seconds / (double) WarsmashConstants.SIMULATION_STEP_TIME;
		final int whole = CTimer.wholeSteps(seconds);
		return Math.abs(steps - whole) < 1e-3 ? whole : steps;
	}

	@Override
	public void generateJassEquivalent(final int indent, final JassTextGenerator jassTextGenerator) {
		String uniquenessKeyExpression;
		if (this.unique != null) {
			uniquenessKeyExpression = "I2S(" + jassTextGenerator.getCastId() + ") + \"$\" + "
					+ this.unique.generateJassEquivalent(jassTextGenerator);
		}
		else {
			uniquenessKeyExpression = "I2S(" + jassTextGenerator.getCastId() + ")";
		}
		String initialTickExpression;
		if (this.initialTick != null) {
			initialTickExpression = this.initialTick.generateJassEquivalent(jassTextGenerator);
		}
		else {
			initialTickExpression = "false";
		}

		final StringBuilder sb = new StringBuilder();
		JassTextGenerator.Util.indent(indent, sb);
		sb.append("if PeriodicExecuteAU(");
		sb.append(jassTextGenerator.getTriggerLocalStore());
		sb.append(", ");
		sb.append(this.delaySeconds.generateJassEquivalent(jassTextGenerator));
		sb.append(", ");
		sb.append(initialTickExpression);
		sb.append(", ");
		sb.append(uniquenessKeyExpression);
		sb.append(") then");
		jassTextGenerator.println(sb.toString());
		final int childIndent = indent + 1;
		if (this.periodicActions != null) {
			for (final ABAction action : this.periodicActions) {
				action.generateJassEquivalent(childIndent, jassTextGenerator);
			}
		}
		sb.setLength(0);
		JassTextGenerator.Util.indent(indent, sb);
		sb.append("endif");
		jassTextGenerator.println(sb.toString());
	}
}
