package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import java.util.EnumSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Ritual Dagger: kills a unit of the user's own, an undead one if Data B says so, and heals Data A over the duration on
 * each unit around the user that Data H names, or each friend if it names none.
 */
public class CAbilityItemRitualDagger extends CAbilityTargetSpellBase {
	private float life;
	private float areaOfEffect;
	private boolean undeadOnly;
	private EnumSet<CTargetType> healed;
	private War3ID buffId;

	public CAbilityItemRitualDagger(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.life = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.undeadOnly = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_B + level, 0);
		this.healed = CTargetType.parseTargetTypeSet(worldEditorAbility.getFieldAsList(AbilityFields.DATA_H + level));
		if (this.healed.isEmpty()) {
			this.healed = EnumSet.of(CTargetType.FRIEND, CTargetType.SELF);
		}
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.ritualDagger();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
		}
		else if (targetUnit == unit) {
			receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_SELF);
		}
		else if (targetUnit.getPlayerIndex() != unit.getPlayerIndex()) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_ONE_OF_YOUR_OWN_UNITS);
		}
		else if (this.undeadOnly && !targetUnit.getClassifications().contains(CUnitClassification.UNDEAD)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_AN_UNDEAD_UNIT);
		}
		else {
			super.innerCheckCanTarget(game, unit, orderId, target, receiver);
		}
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit sacrificed = target.visit(AbilityTargetVisitor.UNIT);
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		simulation.createTemporarySpellEffectOnUnit(sacrificed, getAlias(), CEffectType.TARGET);
		sacrificed.setRaisable(false);
		sacrificed.setDecays(false);
		sacrificed.kill(simulation);
		simulation.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.areaOfEffect, (unit) -> {
			if (!unit.isDead() && unit.canBeTargetedBy(simulation, caster, false, this.healed,
					new BooleanAbilityTargetCheckReceiver<CWidget>())) {
				CBuffHealOverTime.renew(simulation, unit, this.buffId, getDurationForTarget(unit), this.life);
			}
			return false;
		});
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.ITEM;
	}
}
