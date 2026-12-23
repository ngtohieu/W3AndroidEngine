package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps;

import java.util.EnumSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Mind Rot: drains the mana of a unit that has mana, a fixed amount per second, for as long as the effect lasts.
 */
public class CAbilityMindRot extends CAbilityTargetSpellBase {
	private static final float MIN_CAST_RANGE = 100;

	private float manaPerSecond;
	private War3ID buffId;

	public CAbilityMindRot(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.mindrot;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.manaPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
		final EnumSet<CTargetType> targets = getTargetsAllowed();
		if (!targets.contains(CTargetType.ENEMIES) && !targets.contains(CTargetType.ALLIES)
				&& !targets.contains(CTargetType.NEUTRAL) && !targets.contains(CTargetType.FRIEND)
				&& !targets.contains(CTargetType.PLAYERUNITS) && !targets.contains(CTargetType.SELF)) {
			// Measured on 1.29: the data names no target types and any unit with mana, of any player, is a target.
			targets.addAll(EnumSet.of(CTargetType.GROUND, CTargetType.AIR, CTargetType.ENEMIES, CTargetType.FRIEND,
					CTargetType.SELF, CTargetType.NEUTRAL, CTargetType.ALIVE, CTargetType.VULNERABLE, CTargetType.INVULNERABLE));
		}
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
		}
		else if (targetUnit.getMaximumMana() <= 0) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_MANA);
		}
		else if (!unit.isMovementDisabled() || unit.canReach(target, getCastRange())) {
			receiver.targetOk(target);
		}
		else {
			receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_IS_OUTSIDE_RANGE);
		}
	}

	// Measured on 1.29: with no cast range in the data the caster begins from 100 away, with no walk.
	@Override
	public float getCastRange() {
		return Math.max(super.getCastRange(), MIN_CAST_RANGE);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			return false;
		}
		final CBuffMindRot old = CBuffMindRot.of(targetUnit);
		if (old != null) {
			targetUnit.remove(simulation, old);
		}
		targetUnit.add(simulation, new CBuffMindRot(simulation.getHandleIdAllocator().createId(), this.buffId,
				this.manaPerSecond));
		return false;
	}
}
