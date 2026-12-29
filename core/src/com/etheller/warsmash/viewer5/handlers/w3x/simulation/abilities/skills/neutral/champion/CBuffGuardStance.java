package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

public class CBuffGuardStance extends CBuffStatChanges implements CUnitAttackDamageTakenListener {
	private final CAbilityGuardStance ability;

	public CBuffGuardStance(final int handleId, final War3ID alias, final float duration,
			final CAbilityGuardStance ability, final CStatChanges changes) {
		super(handleId, alias, duration, true, changes);
		this.ability = ability;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		unit.addDamageTakenListener(this);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		super.onBuffRemove(game, unit);
		unit.removeDamageTakenListener(this);
	}

	@Override
	public void onDamage(final CSimulation simulation, final CUnit attacker, final CUnit target,
			final CDamageFlags flags, final CDamageType damageType, final float damage, final float bonusDamage,
			final float trueDamage) {
		this.ability.onDamageInStance(simulation, target, attacker, (flags != null) && flags.isAttack());
	}
}
