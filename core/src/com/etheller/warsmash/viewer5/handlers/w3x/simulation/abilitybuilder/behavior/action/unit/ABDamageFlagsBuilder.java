package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;

/** Builds the damage flags shared by the damage actions from their optional boolean fields. */
final class ABDamageFlagsBuilder {
	private ABDamageFlagsBuilder() {
	}

	static CDamageFlags build(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, final ABBooleanCallback isAttack, final ABBooleanCallback isRanged,
			final ABBooleanCallback damageInvulnerable, final ABBooleanCallback explodeOnDeath,
			final ABBooleanCallback onlyDamageSummons, final ABBooleanCallback nonlethal) {
		final CDamageFlags flags = new CGenericDamageFlags(false, true);
		// The passive ones only add to attacks (poison, cleaving) or send a missile back.
		flags.setSpell(localStore.get(ABLocalStoreKeys.ABILITY) instanceof AbilityBuilderActiveAbility);
		if (isAttack != null) {
			flags.setAttack(isAttack.callback(game, caster, localStore, castId));
		}
		if (isRanged != null) {
			flags.setRanged(isRanged.callback(game, caster, localStore, castId));
		}
		if (damageInvulnerable != null) {
			flags.setIgnoreInvulnerable(damageInvulnerable.callback(game, caster, localStore, castId));
		}
		if (explodeOnDeath != null) {
			flags.setExplode(explodeOnDeath.callback(game, caster, localStore, castId));
		}
		if (onlyDamageSummons != null) {
			flags.setOnlyDamageSummons(onlyDamageSummons.callback(game, caster, localStore, castId));
		}
		if (nonlethal != null) {
			flags.setNonlethal(nonlethal.callback(game, caster, localStore, castId));
		}
		return flags;
	}
}
