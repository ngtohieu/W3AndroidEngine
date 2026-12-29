package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * The caster gives Data A percent of its life for strength (Data B) and percentages of resolve, life steal and spell
 * vamp (C to E) for the duration. Below Data F percent of its life it gets twice of each. The later kind also deals
 * Data G damage to the enemies around and gives spell critical chance and damage (H, I).
 */
public class CAbilityLifeForPower extends CAbilityNoTargetSpellBase {
	private static final float BONUS_FACTOR_AT_LOW_LIFE = 2f;

	private final int defaultOrderId;
	private int orderId;
	private float lifeCost;
	private float strength;
	private float resolve;
	private float lifesteal;
	private float spellVamp;
	private float lowLife;
	private float damage;
	private float spellCriticalChance;
	private float spellCriticalDamage;
	private float area;
	private War3ID buffId;

	public CAbilityLifeForPower(final int handleId, final War3ID alias, final int defaultOrderId) {
		super(handleId, alias);
		this.defaultOrderId = defaultOrderId;
		this.orderId = defaultOrderId;
	}

	@Override
	public int getBaseOrderId() {
		return this.orderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.orderId = OrderIdUtils.getFieldOrderId(worldEditorAbility.getField("Order"), this.defaultOrderId);
		this.lifeCost = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0) / 100f;
		this.strength = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.resolve = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0) / 100f;
		this.lifesteal = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0) / 100f;
		this.spellVamp = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0) / 100f;
		this.lowLife = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0) / 100f;
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.spellCriticalChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0);
		this.spellCriticalDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_I + level, 0);
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		final float factor = caster.getLife() < (caster.getMaximumLife() * this.lowLife) ? BONUS_FACTOR_AT_LOW_LIFE
				: 1f;
		caster.setLife(simulation, caster.getLife() * (1f - this.lifeCost));
		CBuffStatChanges.renew(simulation, caster, this.buffId, getDurationForTarget(caster), true,
				new CStatChanges().stat(NonStackingStatBuffType.STR, this.strength * factor)
						.stat(NonStackingStatBuffType.HPSTEAL, this.lifesteal * factor)
						.bonus(CUnitBonus.BAD_BUFF_TIME_SHARE, this.resolve * factor)
						.bonus(CUnitBonus.SPELL_LIFE_STEAL_SHARE, this.spellVamp * factor)
						.bonus(CUnitBonus.SPELL_CRITICAL_CHANCE, this.spellCriticalChance * factor)
						.bonus(CUnitBonus.SPELL_CRITICAL_DAMAGE, this.spellCriticalDamage * factor));
		if (this.damage > 0) {
			for (final CUnit enemy : CSpellArea.enemiesIn(simulation, caster, caster.getX(), caster.getY(), this.area,
					getTargetsAllowed())) {
				enemy.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
			}
		}
		return false;
	}
}
