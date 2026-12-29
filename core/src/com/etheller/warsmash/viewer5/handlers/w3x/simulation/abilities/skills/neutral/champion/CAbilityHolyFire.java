package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CDispel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/**
 * Holy fire on an area: living friends are healed once (Data D), enemy Undead burn for Data A damage every Data B
 * seconds of the duration. With Data F it takes all magic off the units and summoned enemies take Data C damage; with
 * Data E an Undead that dies burning sets the enemy Undead within Data G of it on fire.
 */
public class CAbilityHolyFire extends CAbilityPointTargetSpellBase {
	private float burnDamage;
	private float burnInterval;
	private float summonedDamage;
	private float heal;
	private boolean spreads;
	private boolean dispels;
	private float spreadArea;
	private float area;
	private War3ID buffId;

	public CAbilityHolyFire(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.lightsmercy;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.burnDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.burnInterval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.summonedDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.heal = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.spreads = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_E + level, 0);
		this.dispels = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_F + level, 0);
		this.spreadArea = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.spawnTemporarySpellEffectOnPoint(target.getX(), target.getY(), 0, getAlias(), CEffectType.SPECIAL,
				0);
		for (final CUnit unit : CSpellArea.unitsIn(simulation, caster, target.getX(), target.getY(), this.area,
				getTargetsAllowed())) {
			if (this.dispels) {
				CDispel.removeBuffs(simulation, unit, true);
				CDispel.removeBuffs(simulation, unit, false);
			}
			if (CSpellArea.isFriend(simulation, caster, unit)) {
				if (!unit.isUnitType(CUnitTypeJass.UNDEAD) && !unit.isUnitType(CUnitTypeJass.MECHANICAL)) {
					simulation.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET);
					unit.heal(simulation, this.heal);
				}
				continue;
			}
			if (this.dispels && unit.isUnitType(CUnitTypeJass.SUMMONED)) {
				hurt(simulation, caster, unit, this.summonedDamage);
			}
			ignite(simulation, caster, unit);
		}
		return false;
	}

	private void ignite(final CSimulation simulation, final CUnit caster, final CUnit unit) {
		if (!unit.isDead() && unit.isUnitType(CUnitTypeJass.UNDEAD)) {
			CBuffStatChanges.renew(simulation, unit, new CBuffHolyFire(simulation.getHandleIdAllocator().createId(),
					this.buffId, getDurationForTarget(unit), this, caster));
		}
	}

	float getBurnInterval() {
		return this.burnInterval;
	}

	void burn(final CSimulation simulation, final CUnit caster, final CUnit unit) {
		hurt(simulation, caster, unit, this.burnDamage);
	}

	private static void hurt(final CSimulation simulation, final CUnit caster, final CUnit unit, final float damage) {
		unit.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
				CWeaponSoundTypeJass.WHOKNOWS.name(), damage);
	}

	void onBurningDeath(final CSimulation simulation, final CUnit caster, final CUnit unit) {
		if (!this.spreads) {
			return;
		}
		simulation.spawnTemporarySpellEffectOnPoint(unit.getX(), unit.getY(), 0, getAlias(), CEffectType.SPECIAL, 0);
		for (final CUnit enemy : CSpellArea.enemiesIn(simulation, caster, unit.getX(), unit.getY(), this.spreadArea,
				getTargetsAllowed())) {
			if (enemy != unit) {
				ignite(simulation, caster, enemy);
			}
		}
	}
}
