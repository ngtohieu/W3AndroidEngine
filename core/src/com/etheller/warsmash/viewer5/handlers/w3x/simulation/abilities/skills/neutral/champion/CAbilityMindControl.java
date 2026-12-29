package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Takes a unit up to level Data A for the duration, for good where that is less than 0. The caster holds up to Data C
 * units; one more sets the first free. With Data B a unit whose time is up explodes and deals that damage to the
 * enemies of its master within Data D, or else within the area.
 */
public class CAbilityMindControl extends CAbilityTargetSpellBase {
	private static final float FOR_GOOD = 1000000f;

	private int maximumLevel;
	private float explosionDamage;
	private int maximumUnits;
	private float explosionArea;
	private War3ID buffId;
	private final List<CUnit> controlled = new ArrayList<>();

	public CAbilityMindControl(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.mindcontrol;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.maximumLevel = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		this.explosionDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.maximumUnits = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
		final float radius = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.explosionArea = radius > 0 ? radius
				: worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	protected void innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
		}
		else if (targetUnit.getUnitType().getLevel() > this.maximumLevel) {
			receiver.targetCheckFailed(CommandStringErrorKeys.THAT_CREATURE_IS_TOO_POWERFUL);
		}
		else {
			receiver.targetOk(target);
		}
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
		if (unit == null) {
			return false;
		}
		simulation.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET);
		CBuffStatChanges.removeOf(simulation, unit, this.buffId);
		this.controlled.removeIf(slave -> !(CBuffStatChanges.find(slave, this.buffId) instanceof CBuffMindControl));
		while ((this.maximumUnits > 0) && (this.controlled.size() >= this.maximumUnits)) {
			CBuffStatChanges.removeOf(simulation, this.controlled.remove(0), this.buffId);
		}
		this.controlled.add(unit);
		unit.add(simulation, new CBuffMindControl(simulation.getHandleIdAllocator().createId(), this.buffId,
				getDuration() < 0 ? FOR_GOOD : getDuration(), this, caster));
		unit.markTakenBySpell(simulation);
		return false;
	}

	/** @return whether the unit blew up */
	boolean onTimeUp(final CSimulation simulation, final CUnit master, final CUnit unit) {
		if (this.explosionDamage <= 0) {
			return false;
		}
		simulation.spawnTemporarySpellEffectOnPoint(unit.getX(), unit.getY(), 0, getAlias(), CEffectType.SPECIAL, 0);
		for (final CUnit enemy : CSpellArea.enemiesIn(simulation, master, unit.getX(), unit.getY(),
				this.explosionArea, getTargetsAllowed())) {
			if (enemy != unit) {
				enemy.damage(simulation, master, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.explosionDamage);
			}
		}
		unit.setExplodesOnDeath(true);
		unit.kill(simulation);
		return true;
	}
}
