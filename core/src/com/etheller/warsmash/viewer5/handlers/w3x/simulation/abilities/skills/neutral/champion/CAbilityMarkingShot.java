package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * An arrow at a point: Data C damage to the enemies in the area, Data D armor off them for the duration and one stack
 * of the caster's {@link CAbilityStackingStrikes} on each. Data A casts are in store, one comes back every Data B
 * seconds and Data E seconds sooner for each attack of the caster.
 */
public class CAbilityMarkingShot extends CAbilityChargedPointSpell implements CUnitAttackPostDamageListener {
	private float damage;
	private float armorReduction;
	private float rechargePerAttack;
	private float area;
	private War3ID buffId;

	public CAbilityMarkingShot(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.witheringfire;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		setCharges(worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0),
				worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0));
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.armorReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.rechargePerAttack = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		super.onAdd(game, unit);
		unit.addPostDamageListener(this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		super.onRemove(game, unit);
		unit.removePostDamageListener(this);
	}

	@Override
	public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
		shortenRecharge(this.rechargePerAttack);
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack) {
		return 0;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		spendCharge(simulation, caster);
		simulation.createProjectile(caster, getAlias(), caster.getX(), caster.getY(), (float) caster.angleTo(target),
				null, null, new AbilityPointTarget(target.getX(), target.getY()), new Arrow(this, caster));
		return false;
	}

	/** A class of its own, so that a saved game keeps it. */
	private static final class Arrow implements CAbilityProjectileListener {
		private final CAbilityMarkingShot ability;
		private final CUnit caster;

		private Arrow(final CAbilityMarkingShot ability, final CUnit caster) {
			this.ability = ability;
			this.caster = caster;
		}

		@Override
		public void onLaunch(final CSimulation game, final CProjectile projectile, final AbilityTarget target) {
		}

		@Override
		public void onHit(final CSimulation game, final CProjectile projectile, final AbilityTarget target) {
			this.ability.strike(game, this.caster, target);
		}
	}

	private void strike(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		for (final CUnit enemy : CSpellArea.enemiesIn(simulation, caster, target.getX(), target.getY(), this.area,
				getTargetsAllowed())) {
			enemy.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
			if (enemy.isDead()) {
				continue;
			}
			if (this.armorReduction != 0) {
				CBuffStatChanges.renew(simulation, enemy, this.buffId, getDurationForTarget(enemy), false,
						new CStatChanges().stat(NonStackingStatBuffType.DEF, -this.armorReduction));
			}
			for (final CAbility ability : caster.getAbilities()) {
				if ((ability instanceof CAbilityStackingStrikes) && !ability.isDisabled()
						&& (((CAbilityStackingStrikes) ability).getItem() == null)) {
					((CAbilityStackingStrikes) ability).addStackBySpell(simulation, caster, enemy);
					break;
				}
			}
		}
	}
}
