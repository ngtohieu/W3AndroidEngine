package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CAbilityAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Sacred Aura: friends get magic resistance (Data A), more healing received in percent (Data B), Data C percent ability
 * speed and Data G mana a second; enemies, where the data names them, lose the shares of magic resistance (D), healing
 * (E, percent) and ability speed (F, percent).
 */
public class CAbilitySacredAura extends CAbilityAuraBase {
	private float magicResistance;
	private float healingFactor;
	@SavedDefault("0")
	private float abilitySpeed;
	@SavedDefault("0")
	private float enemyMagicWeakness;
	@SavedDefault("1")
	private float enemyHealingFactor;
	@SavedDefault("0")
	private float enemyAbilitySlow;
	@SavedDefault("0")
	private float manaPerSecond;

	public CAbilitySacredAura(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	@Override
	public void populateAuraData(final GameObject worldEditorAbility, final int level) {
		this.magicResistance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.healingFactor = 1f + (worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0) / 100f);
		this.abilitySpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0) / 100f;
		this.enemyMagicWeakness = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.enemyHealingFactor = 1f - (worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0) / 100f);
		this.enemyAbilitySlow = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0) / 100f;
		this.manaPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
	}

	@Override
	protected CBuffAuraBase createBuff(final int handleId, final CUnit source, final CUnit enumUnit) {
		return createFriendBuff(handleId);
	}

	@Override
	protected CBuffAuraBase createBuff(final CSimulation game, final int handleId, final CUnit source,
			final CUnit enumUnit) {
		if (!CSpellArea.isFriend(game, source, enumUnit)) {
			return new CBuffSacredAura(handleId, getBuffId(), -this.enemyMagicWeakness, this.enemyHealingFactor,
					new CStatChanges().bonus(CUnitBonus.COOLDOWN_SHARE, -this.enemyAbilitySlow));
		}
		return createFriendBuff(handleId);
	}

	private CBuffAuraBase createFriendBuff(final int handleId) {
		return new CBuffSacredAura(handleId, getBuffId(), this.magicResistance, this.healingFactor,
				new CStatChanges().bonus(CUnitBonus.COOLDOWN_SHARE, this.abilitySpeed)
						.stat(NonStackingStatBuffType.MPGEN, this.manaPerSecond));
	}
}
