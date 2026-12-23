package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.AbstractCAbilityItemInstantUse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Charge Gold and Lumber: an instant ability that takes a fixed amount of gold and lumber from the player who owns the
 * caster (maps hang their own effect on its spell event, as a purchase button). The order is refused while the
 * player cannot pay both.
 */
public class CAbilityChargeGoldAndLumber extends AbstractCAbilityItemInstantUse {
	private int goldCost;
	private int lumberCost;
	private int orderId = OrderIds.neutralspell;
	private boolean chargeOwningPlayer;

	public CAbilityChargeGoldAndLumber(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return this.orderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.goldCost = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		this.lumberCost = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_B + level, 0);
		final String orderString = worldEditorAbility.getField(AbilityFields.DATA_E + level);
		final int order = ((orderString == null) || orderString.isEmpty()) ? 0
				: OrderIdUtils.getOrderId(orderString);
		this.orderId = (order != 0) ? order : OrderIds.neutralspell;
		this.chargeOwningPlayer = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_F + level, 0);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (this.chargeOwningPlayer) {
			final CPlayer player = game.getPlayer(unit.getPlayerIndex());
			if (player.getGold() < this.goldCost) {
				receiver.activationCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_GOLD);
				return;
			}
			if (player.getLumber() < this.lumberCost) {
				receiver.activationCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_LUMBER);
				return;
			}
		}
		receiver.useOk();
	}

	@Override
	public boolean startsCooldownInOrder() {
		return false;
	}

	// Measured on 1.29: the ability acts the moment the order is issued (every order of a burst pays), and only its
	// effect event fires.
	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (orderId != getBaseOrderId()) {
			return true;
		}
		if (this.chargeOwningPlayer) {
			game.getPlayer(caster.getPlayerIndex()).charge(this.goldCost, this.lumberCost);
		}
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this, null);
		return false;
	}

	@Override
	public int getUIGoldCost() {
		return this.goldCost;
	}

	@Override
	public int getUILumberCost() {
		return this.lumberCost;
	}
}
