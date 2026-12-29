package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

public class CUnitDefaultThornsListener implements CUnitAttackDamageTakenListener {
	private final static CDamageFlags DAMAGE_FLAGS = CSpellDamageFlags.notOfASpell();

	private boolean percentage;
	private float amount;

	public CUnitDefaultThornsListener(boolean percentage, float amount) {
		this.percentage = percentage;
		this.amount = amount;
	}

	@Override
	public void onDamage(final CSimulation simulation, CUnit attacker, CUnit target, final CDamageFlags flags,
			CDamageType damageType, float damage, float bonusDamage, float trueDamage) {
		float thornsAmount = amount;
		if (percentage) {
			thornsAmount *= damage;
		}
		if (thornsAmount <= 0) {
			// Every unit has the listener, and keeps it when its thorns buffs ended; returning nothing must not fire
			// damage events.
			return;
		}
		if (damageType == CDamageType.NORMAL && !flags.isRanged() && target.canBeTargetedBy(simulation, attacker, ENEMY_TARGET)
				&& (!simulation.getGameplayConstants().isMagicImmuneResistsThorns()
						|| !attacker.isUnitType(CUnitTypeJass.MAGIC_IMMUNE))) {
			attacker.damage(simulation, target, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.DEFENSIVE,
					CWeaponSoundTypeJass.WHOKNOWS.name(), thornsAmount);
		}
	}

	public float getAmount() {
		return amount;
	}

	public void setAmount(float amount) {
		this.amount = amount;
	}
}
