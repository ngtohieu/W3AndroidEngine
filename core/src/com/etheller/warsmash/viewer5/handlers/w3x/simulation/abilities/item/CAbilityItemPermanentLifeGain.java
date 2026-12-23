package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

public class CAbilityItemPermanentLifeGain extends AbstractCAbilityItemInstantUse {
	private int lifeToGain;

	public CAbilityItemPermanentLifeGain(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.lifeToGain = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (orderId == getBaseOrderId()) {
			useNow(game, caster, () -> gainLife(game, caster));
			return false;
		}
		else {
			return true;
		}
	}

	private void gainLife(final CSimulation game, final CUnit caster) {
		// Measured on 1.29: the current life rises by the gain itself, it is not scaled with the maximum.
		final float life = caster.getLife();
		caster.setMaximumLife(caster.getBaseMaximumLife() + this.lifeToGain);
		if (!caster.isDead()) {
			caster.setLife(game, Math.min(life + this.lifeToGain, caster.getMaximumLife()));
		}
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
	}

	@Override
	protected boolean hasInstantSpellForm() {
		return true;
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.itemlifegain;
	}

	public int getLifeToGain() {
		return this.lifeToGain;
	}

	public void setLifeToGain(final int lifeToGain) {
		this.lifeToGain = lifeToGain;
	}

}
