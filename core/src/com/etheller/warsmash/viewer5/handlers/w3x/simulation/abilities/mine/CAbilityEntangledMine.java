package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

public class CAbilityEntangledMine extends CAbilityOverlayedMine implements CAbilitySpell {

	private int goldPerInterval;
	private float intervalDuration;

	private int activeGoldIntervalIndex;
	private int nextGoldTick;

	public CAbilityEntangledMine(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		// The first payment comes a full interval after the pause.
		this.nextGoldTick = game.getGameTurnTick() + 1 + CTimer.wholeSteps(this.intervalDuration);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		final int gameTurnTick = game.getGameTurnTick();
		if (gameTurnTick >= this.nextGoldTick) {
			this.nextGoldTick = gameTurnTick + CTimer.wholeSteps(this.intervalDuration);
			final CAbilityCargoHold cargoData = unit.getCargoData();
			if (cargoData != null) {
				this.activeGoldIntervalIndex = (this.activeGoldIntervalIndex + 1) % cargoData.getCargoCapacity();
				if (this.activeGoldIntervalIndex >= cargoData.getCargoCount()) {
					return;
				}
			}
			final CAbilityGoldMinable parentGoldMineAbility = getParentGoldMineAbility();
			if (parentGoldMineAbility != null) {
				final int totalGoldAvailable = parentGoldMineAbility.getGold();
				if (totalGoldAvailable > 0) {
					final CPlayer player = game.getPlayer(unit.getPlayerIndex());
					int goldGained = Math.min(totalGoldAvailable, this.goldPerInterval);
					if (player.getAiScript() != null) {
						goldGained = player.getAiScript().getController().scaleHarvestedAmount(goldGained);
					}
					// Taken first: a trigger on the payment may fill the mine or empty it.
					parentGoldMineAbility.setGold(totalGoldAvailable - goldGained);
					final int goldReceived = player.addHarvestedGold(game, goldGained);
					game.unitGainResourceEvent(unit, player.getId(), ResourceType.GOLD, goldReceived);
				}
				if (parentGoldMineAbility.getGold() <= 0) {
					unit.kill(game);
				}
			}
		}
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void populate(final GameObject worldEditorAbility, final int level) {
		this.goldPerInterval = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		this.intervalDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.notAnActiveAbility();
	}

}
