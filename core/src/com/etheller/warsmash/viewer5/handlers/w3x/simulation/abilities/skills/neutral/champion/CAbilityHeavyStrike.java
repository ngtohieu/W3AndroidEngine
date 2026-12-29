package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * One blow at an enemy beside the caster: Data A damage, by the share of Data B more to one under harmful magic. The
 * caster is healed for the share of Data D of what it dealt, and with Data C a kill makes the blow ready again.
 */
public class CAbilityHeavyStrike extends CAbilityTargetSpellBase {
	private float damage;
	private float debuffedBonus;
	private boolean readyAfterKill;
	private float healShare;
	private boolean killed;

	public CAbilityHeavyStrike(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.heroicslash;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.debuffedBonus = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.readyAfterKill = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_C + level, 0);
		this.healShare = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit enemy = target.visit(AbilityTargetVisitor.UNIT);
		if (enemy == null) {
			return false;
		}
		simulation.createTemporarySpellEffectOnUnit(enemy, getAlias(), CEffectType.TARGET);
		final float amount = isDebuffed(enemy) ? this.damage * (1f + this.debuffedBonus) : this.damage;
		final float dealt = enemy.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
				CWeaponSoundTypeJass.WHOKNOWS.name(), amount);
		if (this.healShare > 0) {
			caster.heal(simulation, dealt * this.healShare);
		}
		this.killed = this.readyAfterKill && enemy.isDead();
		return false;
	}

	/** The cooldown starts only after the effect, so it is ended on the next step. */
	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.killed) {
			this.killed = false;
			unit.beginCooldown(game, getCooldownKey(), 0);
		}
	}

	private static boolean isDebuffed(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuff) && !((CBuff) ability).isPositive()) {
				return true;
			}
		}
		return false;
	}
}
