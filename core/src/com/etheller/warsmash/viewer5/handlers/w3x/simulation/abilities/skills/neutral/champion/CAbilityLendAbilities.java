package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/** Gives the caster the abilities of the list in Data A for the duration. */
public class CAbilityLendAbilities extends CAbilityNoTargetSpellBase {
	private List<War3ID> abilityIds;
	private War3ID buffId;

	public CAbilityLendAbilities(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.warcry;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.abilityIds = new ArrayList<>();
		for (final String id : worldEditorAbility.getFieldAsList(AbilityFields.DATA_A + level)) {
			if (id.trim().length() == 4) {
				this.abilityIds.add(War3ID.fromString(id.trim()));
			}
		}
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		CBuffStatChanges.renew(simulation, caster, new CBuffLentAbilities(
				simulation.getHandleIdAllocator().createId(), this.buffId, getDuration(), this.abilityIds));
		return false;
	}
}
