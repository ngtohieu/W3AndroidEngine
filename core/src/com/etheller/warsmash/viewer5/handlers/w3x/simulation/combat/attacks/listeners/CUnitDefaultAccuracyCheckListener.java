package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners;

import com.etheller.warsmash.util.RandomBounds;
import java.util.Random;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

public class CUnitDefaultAccuracyCheckListener implements CUnitAttackPreDamageListener {

	public CUnitDefaultAccuracyCheckListener() {
		super();
	}

	@Override
	public CUnitAttackEffectListenerStacking onAttack(CSimulation simulation, CUnit attacker, AbilityTarget target,
			AbilityPointTarget attackImpactLocation, CUnitAttack attack, CUnitAttackSettings settings,
			CUnitAttackPreDamageListenerDamageModResult damageResult) {
		boolean miss = false;
		if (target instanceof CUnit) {
			if (simulation.getTerrainHeight(attacker.getX(), attacker.getY()) < simulation
					.getTerrainHeight(target.getX(), target.getY())) {
				Random random = simulation.getSeededRandom();
				if (RandomBounds.nextFloat(random, 1f) < simulation.getGameplayConstants().getChanceToMiss()) {
					miss = true;
				}
			}
			miss = miss || ((CUnit) target).checkForMiss(simulation, attacker, true,
					attack.getWeaponType().isRanged(), attack.getAttackType(), attack.getWeaponType().getDamageType(),
					damageResult.getBaseDamage(), damageResult.getBonusDamage());

		}
		if (miss) {
			damageResult.setMiss(true);
			if (!settings.isApplyEffectsOnMiss()) {
				return new CUnitAttackEffectListenerStacking(false, true);
			}
		}
		return new CUnitAttackEffectListenerStacking();
	}
}
