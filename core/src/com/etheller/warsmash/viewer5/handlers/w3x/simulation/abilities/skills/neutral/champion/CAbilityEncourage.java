package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CDispel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * The caster gives the friends around it Data A armor and takes the share of Data B off the spell damage they take for
 * the duration. It also takes harmful magic off them (Data C) and heals them (Data D).
 */
public class CAbilityEncourage extends CAbilityNoTargetSpellBase {
	private float armor;
	private float spellResistance;
	private boolean dispels;
	private float heal;
	private float area;
	private War3ID buffId;

	public CAbilityEncourage(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.inspirecourage;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.armor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.spellResistance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.dispels = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_C + level, 0);
		this.heal = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		for (final CUnit friend : CSpellArea.unitsIn(simulation, caster, caster.getX(), caster.getY(), this.area,
				getTargetsAllowed())) {
			if (this.dispels) {
				CDispel.removeBuffs(simulation, friend, false);
			}
			if (this.heal > 0) {
				friend.heal(simulation, this.heal);
			}
			CBuffStatChanges.renew(simulation, friend, this.buffId, getDurationForTarget(friend), true,
					new CStatChanges().stat(NonStackingStatBuffType.DEF, this.armor)
							.spellResistance(this.spellResistance));
		}
		return false;
	}
}
