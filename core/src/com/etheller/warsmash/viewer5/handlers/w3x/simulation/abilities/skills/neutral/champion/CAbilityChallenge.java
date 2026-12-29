package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffDamageShield;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTaunted;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * The enemies in the area must attack the caster for the duration and lose Data I armor. The caster gets a shield that
 * takes Data F damage within Data H seconds and returns Data G percent of the damage of attacks.
 */
public class CAbilityChallenge extends CAbilityNoTargetSpellBase {
	private float shieldLife;
	private float reflection;
	private float shieldDuration;
	private float armorReduction;
	private float area;

	public CAbilityChallenge(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.heroicchallenge;
	}

	// Magic immunity is no help against a taunt.
	@Override
	protected boolean isResistedByMagicImmunity() {
		return false;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.shieldLife = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		this.reflection = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0) / 100f;
		this.shieldDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0);
		this.armorReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_I + level, 0);
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		if ((this.shieldLife > 0) && (this.shieldDuration > 0)) {
			CBuffStatChanges.renew(simulation, caster, new CBuffDamageShield(
					simulation.getHandleIdAllocator().createId(), getAlias(), War3ID.NONE, this.shieldDuration,
					this.shieldLife, this.reflection));
		}
		for (final CUnit enemy : CSpellArea.enemiesIn(simulation, caster, caster.getX(), caster.getY(), this.area,
				getTargetsAllowed())) {
			final float seconds = getDurationForTarget(enemy);
			if ((seconds > 0) && !enemy.isBuilding()) {
				CBuffStatChanges.renew(simulation, enemy,
						new CBuffTaunted(simulation.getHandleIdAllocator().createId(), getAlias(), War3ID.NONE, seconds,
								caster, new CStatChanges().stat(NonStackingStatBuffType.DEF, -this.armorReduction)));
			}
		}
		return false;
	}
}
