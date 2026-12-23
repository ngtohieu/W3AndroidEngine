package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

public class CAbilityItemExperienceGain extends AbstractCAbilityItemInstantUse {
	private int xpToGain;

	public CAbilityItemExperienceGain(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.xpToGain = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (orderId == OrderIds.itemxpgain) {
			useNow(game, caster, () -> gainXp(game, caster));
			return false;
		}
		else {
			return true;
		}
	}

	private void gainXp(final CSimulation game, final CUnit caster) {
		final CAbilityHero heroData = caster.getHeroData();
		if (heroData == null) {
			return;
		}
		heroData.addXpUnscaled(game, caster, this.xpToGain, true);
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
	}

	@Override
	protected boolean hasInstantSpellForm() {
		return true;
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.itemxpgain;
	}

	public int getXpToGain() {
		return this.xpToGain;
	}

	public void setXpToGain(final int xpToGain) {
		this.xpToGain = xpToGain;
	}
}
