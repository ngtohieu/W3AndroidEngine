package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * The next attack within the duration deals Data A more damage and stuns for Data B seconds, heroes for Data C, also the
 * enemies in the area around the target. The target then takes Data F percent more damage for Data D seconds, a hero
 * for Data E, and with Data G a kill makes the spell ready again.
 */
public class CAbilityEmpoweredAttack extends CAbilityNoTargetSpellBase {
	private static final War3ID STUN_BUFF = War3ID.fromString("BPSE");

	private float damage;
	private float stunDuration;
	private float heroStunDuration;
	private float weaknessDuration;
	private float heroWeaknessDuration;
	private float weakness;
	private boolean readyAfterKill;
	private float area;

	public CAbilityEmpoweredAttack(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.headsplitter;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.stunDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.heroStunDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.weaknessDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.heroWeaknessDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.weakness = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0) / 100f;
		this.readyAfterKill = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_G + level, 0);
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	/** The animation of the data is that of the attack; the cast itself does not stop the caster. */
	@Override
	public boolean isInstantCast() {
		return true;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		CBuffStatChanges.renew(simulation, caster, new CBuffEmpoweredAttack(
				simulation.getHandleIdAllocator().createId(), getAlias(), getDurationForTarget(caster), this));
		return false;
	}

	float getDamage() {
		return this.damage;
	}

	boolean canStrike(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
		return (unit != null) && !unit.isBuilding() && !CSpellArea.isFriend(simulation, caster, unit);
	}

	void strike(final CSimulation simulation, final CUnit caster, final CUnit enemy) {
		simulation.createTemporarySpellEffectOnUnit(enemy, getAlias(), CEffectType.TARGET);
		if (this.area > 0) {
			simulation.spawnTemporarySpellEffectOnPoint(enemy.getX(), enemy.getY(), 0, getAlias(),
					CEffectType.AREA_EFFECT, 0);
			for (final CUnit other : CSpellArea.enemiesIn(simulation, caster, enemy.getX(), enemy.getY(), this.area,
					getTargetsAllowed())) {
				if (other != enemy) {
					stun(simulation, other);
				}
			}
		}
		if (enemy.isDead()) {
			if (this.readyAfterKill) {
				caster.beginCooldown(simulation, getCooldownKey(), 0);
			}
			return;
		}
		stun(simulation, enemy);
		if (this.weakness > 0) {
			CBuffStatChanges.renew(simulation, enemy,
					new CBuffStatChanges(simulation.getHandleIdAllocator().createId(), getAlias(), War3ID.NONE,
							getDurationFor(enemy, this.weaknessDuration, this.heroWeaknessDuration), false,
							new CStatChanges().damageReduction(-this.weakness)));
		}
	}

	private void stun(final CSimulation simulation, final CUnit enemy) {
		final float seconds = getDurationFor(enemy, this.stunDuration, this.heroStunDuration);
		if ((seconds > 0) && !enemy.isDead()) {
			enemy.add(simulation, new CBuffStun(simulation.getHandleIdAllocator().createId(), STUN_BUFF, seconds));
		}
	}
}
