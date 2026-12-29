package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Every Data C-th attack on one target deals Data A and Data B percent more damage, also to the enemies in the area
 * around it where there is one. The count is lost after the duration. Each attack on the same target also makes the
 * attacker faster by the share of Data D, up to Data E times.
 */
public class CAbilityStackingStrikes extends CAbilityPassiveSpellBase implements CUnitAttackPreDamageListener {
	private static final CSpellDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();

	private float damage;
	private float damageShare;
	private int strikesNeeded;
	private float attackSpeedPerStrike;
	private int maximumAttackSpeedStrikes;
	private War3ID buffId;
	private CUnit lastTarget;
	private int strikesOnTarget;
	private int attackSpeedEndTick;
	private CStatChanges attackSpeed;

	public CAbilityStackingStrikes(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.damageShare = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0) / 100f;
		this.strikesNeeded = Math.max(1, worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0));
		this.attackSpeedPerStrike = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.maximumAttackSpeedStrikes = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_E + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this);
		setAttackSpeedStrikes(game, unit, 0);
	}

	@Override
	public CUnitAttackEffectListenerStacking onAttack(final CSimulation simulation, final CUnit attacker,
			final AbilityTarget target, final AbilityPointTarget attackImpactLocation, final CUnitAttack attack,
			final CUnitAttackSettings settings, final CUnitAttackPreDamageListenerDamageModResult damageResult) {
		final CUnit enemy = target.visit(AbilityTargetVisitor.UNIT);
		if ((enemy != null) && !damageResult.isMiss() && !enemy.isBuilding()
				&& enemy.canBeTargetedBy(simulation, attacker, getTargetsAllowed())) {
			countAttackSpeed(simulation, attacker, enemy);
			if (addStack(simulation, attacker, enemy)) {
				final float bonus = this.damage + (damageResult.getBaseDamage() * this.damageShare);
				damageResult.addBonusDamage(bonus);
				hurtAround(simulation, attacker, enemy, bonus);
			}
		}
		return new CUnitAttackEffectListenerStacking();
	}

	/** A spell of the attacker that counts as a strike; the damage of the last one comes at once. */
	void addStackBySpell(final CSimulation simulation, final CUnit attacker, final CUnit enemy) {
		if (addStack(simulation, attacker, enemy)) {
			hurtAround(simulation, attacker, enemy, this.damage);
			enemy.damage(simulation, attacker, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
		}
	}

	/** @return whether the strike is the one that hurts more */
	private boolean addStack(final CSimulation simulation, final CUnit attacker, final CUnit enemy) {
		int strikes = 1;
		for (final CAbility ability : enemy.getAbilities()) {
			if ((ability instanceof CBuffStrikeStacks) && ((CBuffStrikeStacks) ability).isOf(attacker, getAlias())) {
				strikes += ((CBuffStrikeStacks) ability).getStrikes();
				enemy.remove(simulation, ability);
				break;
			}
		}
		if (strikes >= this.strikesNeeded) {
			return true;
		}
		enemy.add(simulation, new CBuffStrikeStacks(simulation.getHandleIdAllocator().createId(), getAlias(),
				this.buffId, getDurationForTarget(enemy), attacker, strikes));
		return false;
	}

	private void hurtAround(final CSimulation simulation, final CUnit attacker, final CUnit enemy,
			final float amount) {
		if (getAreaOfEffect() <= 0) {
			return;
		}
		for (final CUnit other : CSpellArea.enemiesIn(simulation, attacker, enemy.getX(), enemy.getY(),
				getAreaOfEffect(), getTargetsAllowed())) {
			if (other != enemy) {
				other.damage(simulation, attacker, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), amount);
			}
		}
	}

	private void countAttackSpeed(final CSimulation simulation, final CUnit attacker, final CUnit enemy) {
		if (this.attackSpeedPerStrike <= 0) {
			return;
		}
		final int strikes = this.lastTarget == enemy ? this.strikesOnTarget : 0;
		this.lastTarget = enemy;
		setAttackSpeedStrikes(simulation, attacker, Math.min(this.maximumAttackSpeedStrikes, strikes + 1));
		this.attackSpeedEndTick = simulation.getGameTurnTick() + CTimer.wholeSteps(getDuration());
	}

	private void setAttackSpeedStrikes(final CSimulation game, final CUnit unit, final int strikes) {
		if (this.attackSpeed != null) {
			this.attackSpeed.take(game, unit);
			this.attackSpeed = null;
		}
		this.strikesOnTarget = strikes;
		if (strikes > 0) {
			this.attackSpeed = new CStatChanges().stat(NonStackingStatBuffType.ATKSPD,
					strikes * this.attackSpeedPerStrike);
			this.attackSpeed.give(game, unit);
		}
		else {
			this.lastTarget = null;
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if ((this.attackSpeed != null) && (game.getGameTurnTick() >= this.attackSpeedEndTick)) {
			setAttackSpeedStrikes(game, unit, 0);
		}
	}
}
