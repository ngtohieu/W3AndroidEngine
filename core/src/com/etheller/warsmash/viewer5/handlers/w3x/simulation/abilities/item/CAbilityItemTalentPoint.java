package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/** Tome of Talent: Data A talent points for a hero that has talents; no other unit can use it. */
public class CAbilityItemTalentPoint extends AbstractCAbilityItemInstantUse {
	private int points;

	public CAbilityItemTalentPoint(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.points = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.itemTalentGain();
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		final CAbilityTalents talents = CAbilityTalents.of(caster);
		if ((orderId == getBaseOrderId()) && (talents != null)) {
			useNow(game, caster, () -> {
				talents.addPoints(caster, this.points);
				game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
				game.unitSoundEffectEvent(caster, getAlias());
			});
		}
		return false;
	}

	@Override
	protected boolean hasInstantSpellForm() {
		return true;
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (CAbilityTalents.of(unit) == null) {
			receiver.disabled();
			return;
		}
		super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
	}
}
