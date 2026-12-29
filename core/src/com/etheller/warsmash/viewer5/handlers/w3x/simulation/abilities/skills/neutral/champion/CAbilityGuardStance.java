package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * A stance for the duration: Data A percent less damage, Data B percent less movement speed. Damage it takes in the
 * stance gives the caster Data C percent attack rate and Data H percent ability speed for Data D seconds; attacks
 * return Data F percent and Data G flat damage to a melee attacker and make the caster's cone strike ready Data E
 * seconds sooner.
 */
public class CAbilityGuardStance extends CAbilityNoTargetSpellBase {
	private float damageReduction;
	private float movementReduction;
	private float attackSpeed;
	private float hasteDuration;
	private float strikeCooldownPerHit;
	private float reflection;
	private float flatReflection;
	private float abilitySpeed;
	private War3ID stanceBuffId;
	private War3ID hasteBuffId;

	public CAbilityGuardStance(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.unyieldingguard;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damageReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0) / 100f;
		this.movementReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0) / 100f;
		this.attackSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0) / 100f;
		this.hasteDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.strikeCooldownPerHit = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.reflection = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0) / 100f;
		this.flatReflection = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.abilitySpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0) / 100f;
		this.stanceBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, 0);
		this.hasteBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, 1);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.SPECIAL);
		CBuffStatChanges.renew(simulation, caster,
				new CBuffGuardStance(simulation.getHandleIdAllocator().createId(), this.stanceBuffId,
						getDurationForTarget(caster), this,
						new CStatChanges().damageReduction(this.damageReduction)
								.stat(NonStackingStatBuffType.MVSPDPCT, -this.movementReduction)
								.stat(NonStackingStatBuffType.THORNSPCT, this.reflection)
								.stat(NonStackingStatBuffType.THORNS, this.flatReflection)));
		return false;
	}

	void onDamageInStance(final CSimulation simulation, final CUnit unit, final CUnit attacker,
			final boolean isAttack) {
		if (attacker == unit) {
			return;
		}
		CBuffStatChanges.renew(simulation, unit, this.hasteBuffId, this.hasteDuration, true,
				new CStatChanges().stat(NonStackingStatBuffType.ATKSPD, this.attackSpeed)
						.bonus(CUnitBonus.COOLDOWN_SHARE, this.abilitySpeed));
		if (isAttack && (this.strikeCooldownPerHit > 0)) {
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAbilityConeStrike) {
					unit.shortenCooldown(simulation, ((CAbilityConeStrike) ability).getCooldownKey(),
							this.strikeCooldownPerHit);
				}
			}
		}
	}
}
