package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.internalActions;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAttackBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderNoIcon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;

/** Keeps the damage that items give the attacker out of a damage multiplier that is added besides. */
public class ABActionPreDamageListenerKeepItemDamage implements ABAction {
	/** Where the orbs of the behavior files keep the attack bonus they give. */
	private static final String ORB_BONUS_KEY = "_atkBuff";

	private ABFloatCallback multiplier;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final float factor = this.multiplier.callback(game, caster, localStore, castId);
		final float itemDamage = itemDamage(caster);
		if ((factor == 0) || (itemDamage == 0)) {
			return;
		}
		final CUnitAttackPreDamageListenerDamageModResult result = (CUnitAttackPreDamageListenerDamageModResult) localStore
				.get(ABLocalStoreKeys.PREDAMAGERESULT + castId);
		result.setBaseDamage((result.getBaseDamage() - itemDamage) + (itemDamage / factor));
	}

	private static float itemDamage(final CUnit unit) {
		float damage = 0;
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.isDisabled()) {
				continue;
			}
			if (ability instanceof CAbilityItemAttackBonus) {
				damage += ((CAbilityItemAttackBonus) ability).getDamageBonus();
			}
			else if ((ability instanceof CAbilityAbilityBuilderNoIcon)
					&& (((CAbilityAbilityBuilderNoIcon) ability).getItem() != null)) {
				final NonStackingStatBuff bonus = (NonStackingStatBuff) ((CAbilityAbilityBuilderNoIcon) ability)
						.getLocalStore().get(ABLocalStoreKeys.combineUserKey(ORB_BONUS_KEY, 0));
				damage += bonus == null ? 0 : bonus.getValue();
			}
		}
		return damage;
	}
}
