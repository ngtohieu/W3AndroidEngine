package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CDamageTakenPhase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/** Takes the damage of the unit until its own life or time is over, and returns a share of that of attacks. */
public class CBuffDamageShield extends CBuffStatChanges implements CUnitAttackDamageTakenModificationListener {
	private static final CSpellDamageFlags REFLECTION_FLAGS = CSpellDamageFlags.notOfASpell();

	private final float reflection;
	private float life;

	public CBuffDamageShield(final int handleId, final War3ID code, final War3ID alias, final float duration,
			final float life, final float reflection) {
		super(handleId, code, alias, duration, true, new CStatChanges());
		this.life = life;
		this.reflection = reflection;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		unit.addDamageTakenModificationListener(this);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		super.onBuffRemove(game, unit);
		unit.removeDamageTakenModificationListener(this);
	}

	@Override
	public int getPhase() {
		return CDamageTakenPhase.SHIELD;
	}

	@Override
	public CUnitAttackDamageTakenModificationListenerDamageModResult onDamage(final CSimulation simulation,
			final CUnit attacker, final CUnit target, final CDamageFlags flags, final CAttackType attackType,
			final CDamageType damageType, final CUnitAttackDamageTakenModificationListenerDamageModResult result) {
		final float damage = result.computeFinalDamage();
		if ((damage <= 0) || (this.life <= 0)) {
			return result;
		}
		final float absorbed = Math.min(this.life, damage);
		this.life -= absorbed;
		result.setTotalDamage(damage - absorbed);
		if ((this.reflection > 0) && (attacker != null) && (flags != null) && flags.isAttack()) {
			attacker.damage(simulation, target, REFLECTION_FLAGS, CAttackType.SPELLS, CDamageType.DEFENSIVE,
					CWeaponSoundTypeJass.WHOKNOWS.name(), damage * this.reflection);
		}
		if ((this.life <= 0) && target.getAbilities().contains(this)) {
			target.remove(simulation, this);
		}
		return result;
	}
}
