package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Acid Bomb: a flask flies to the target and splashes its acid on the target and on the enemies around it. Each
 * unit hit loses armor and takes damage over time; the target takes the primary damage, the others the (smaller)
 * secondary damage.
 */
public class CAbilityAcidBomb extends CAbilityTargetSpellBase {
	private final Rectangle recycleRect = new Rectangle();

	private float moveSpeedReduction;
	private float attackSpeedReduction;
	private float armorPenalty;
	private float primaryDamage;
	private float secondaryDamage;
	private float damageInterval;
	private float areaOfEffect;
	private float projectileSpeed;
	private boolean projectileHomingEnabled;
	private War3ID buffId;

	public CAbilityAcidBomb(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.acidbomb;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.moveSpeedReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.attackSpeedReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.armorPenalty = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.primaryDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.secondaryDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.damageInterval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.projectileSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.PROJECTILE_SPEED, 0);
		this.projectileHomingEnabled = worldEditorAbility.getFieldAsBoolean(AbilityFields.PROJECTILE_HOMING_ENABLED,
				0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	// Measured on 1.29: the flask raises the damaged event twice on the unit it lands on.
	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			return false;
		}
		simulation.createProjectile(caster, getAlias(), caster.getX(), caster.getY(),
				(float) caster.angleTo(targetUnit), this.projectileSpeed, this.projectileHomingEnabled, targetUnit,
				new CAbilityProjectileListener() {
					@Override
					public void onLaunch(final CSimulation game, final CProjectile projectile,
							final AbilityTarget target) {
					}

					@Override
					public void onHit(final CSimulation game, final CProjectile projectile,
							final AbilityTarget target) {
						final CUnit hitUnit = target.visit(AbilityTargetUnitVisitor.INSTANCE);
						if (hitUnit != null) {
							splash(game, caster, hitUnit);
						}
					}
				}, 0, 2);
		return false;
	}

	private void splash(final CSimulation simulation, final CUnit caster, final CUnit center) {
		final List<CUnit> others = new ArrayList<>();
		final float x = center.getX();
		final float y = center.getY();
		simulation.getWorldCollision().enumUnitsInRect(
				this.recycleRect.set(x - this.areaOfEffect, y - this.areaOfEffect, this.areaOfEffect * 2,
						this.areaOfEffect * 2),
				new CUnitEnumFunction() {
					@Override
					public boolean call(final CUnit possibleTarget) {
						if ((possibleTarget != center) && (isFlying(possibleTarget) == isFlying(center))
								&& possibleTarget.canReach(x, y, areaOfEffect)
								&& possibleTarget.canBeAreaTargetedBy(simulation, caster, CAreaTargetVisibility.ANY,
										getTargetsAllowed(),
										new BooleanAbilityTargetCheckReceiver<CWidget>())) {
							others.add(possibleTarget);
						}
						return false;
					}
				});
		corrode(simulation, caster, center, this.primaryDamage);
		for (final CUnit other : others) {
			other.raiseSpellEffectHitEvents(simulation, caster, 1);
			corrode(simulation, caster, other, this.secondaryDamage);
		}
	}

	// Measured on 1.29: the splash reaches the units that move on the target's level only, flying ones around a flying
	// target and the others around a walking one.
	private static boolean isFlying(final CUnit unit) {
		return unit.getMovementType() == PathingGrid.MovementType.FLY;
	}

	private void corrode(final CSimulation simulation, final CUnit caster, final CUnit unit, final float damage) {
		if (unit.isDead()) {
			return;
		}
		final CBuffAcidBomb old = CBuffAcidBomb.of(unit);
		if (old != null) {
			unit.remove(simulation, old);
		}
		unit.add(simulation,
				new CBuffAcidBomb(simulation.getHandleIdAllocator().createId(), this.buffId,
						getDurationForTarget(unit), caster, damage, this.damageInterval, this.armorPenalty,
						this.moveSpeedReduction, this.attackSpeedReduction));
	}

	@Override
	public float getUIAreaOfEffect() {
		return this.areaOfEffect;
	}
}
