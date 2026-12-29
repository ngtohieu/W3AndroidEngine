package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.EnumSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Each attack of the caster on an enemy heals the friend within the area that lacks the most life: Data A at once,
 * Data B a second for Data E seconds, and Data C mana, at most every Data D seconds. Cast, it makes this healing Data F
 * percent stronger and the caster's attacks and movement Data G and H percent faster for the duration.
 */
public class CAbilitySurgeOfHealing extends CAbilityNoTargetSpellBase implements CUnitAttackPostDamageListener {
	/** What the healing over time is found by on a unit; the data has no buff for it. */
	private static final War3ID HEALING_OVER_TIME = War3ID.fromString("Bhot");

	private float heal;
	private float healPerSecond;
	private float mana;
	private float healCooldown;
	private float healDuration;
	private float amplification;
	private float attackSpeed;
	private float movementSpeed;
	private float area;
	private int nextHealTick;
	private int surgeEndTick;

	public CAbilitySurgeOfHealing(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.surgeoflight;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.heal = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.healPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.mana = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.healCooldown = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.healDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.amplification = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0) / 100f;
		this.attackSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0) / 100f;
		this.movementSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0) / 100f;
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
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
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		this.surgeEndTick = simulation.getGameTurnTick() + CTimer.wholeSteps(getDuration());
		CBuffStatChanges.renew(simulation, caster,
				new CBuffStatChanges(simulation.getHandleIdAllocator().createId(), getAlias(), War3ID.NONE,
						getDuration(), true,
						new CStatChanges().stat(NonStackingStatBuffType.ATKSPD, this.attackSpeed)
								.stat(NonStackingStatBuffType.MVSPDPCT, this.movementSpeed)));
		return false;
	}

	@Override
	public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
		final CUnit enemy = target.visit(AbilityTargetVisitor.UNIT);
		if ((enemy == null) || CSpellArea.isFriend(simulation, attacker, enemy)
				|| (simulation.getGameTurnTick() < this.nextHealTick)) {
			return;
		}
		final CUnit friend = mostHurtFriend(simulation, attacker);
		if (friend == null) {
			return;
		}
		this.nextHealTick = simulation.getGameTurnTick()
				+ CTimer.wholeSteps(CUnitBonuses.cooldown(attacker, this, this.healCooldown));
		final float factor = simulation.getGameTurnTick() < this.surgeEndTick ? 1f + this.amplification : 1f;
		simulation.createTemporarySpellEffectOnUnit(attacker, getAlias(), CEffectType.SPECIAL);
		simulation.createTemporarySpellEffectOnUnit(friend, getAlias(), CEffectType.TARGET);
		friend.heal(simulation, this.heal * factor);
		if (this.mana > 0) {
			friend.restoreMana(simulation, this.mana * factor);
		}
		if (this.healPerSecond > 0) {
			CBuffStatChanges.renew(simulation, friend,
					new CBuffStatChanges(simulation.getHandleIdAllocator().createId(), HEALING_OVER_TIME, War3ID.NONE,
							this.healDuration, true, new CStatChanges().stat(NonStackingStatBuffType.HPGEN,
									this.healPerSecond * factor)));
		}
	}

	private CUnit mostHurtFriend(final CSimulation simulation, final CUnit caster) {
		final EnumSet<CTargetType> targets = EnumSet.copyOf(getTargetsAllowed());
		// The data names allies and the caster, its tip every friend: also the other units of the caster's player.
		targets.add(CTargetType.PLAYERUNITS);
		CUnit best = null;
		float mostMissing = 0;
		for (final CUnit unit : CSpellArea.unitsIn(simulation, caster, caster.getX(), caster.getY(), this.area,
				targets)) {
			final float missing = unit.getMaximumLife() - unit.getLife();
			if ((missing > mostMissing) && !unit.isUnitType(CUnitTypeJass.MECHANICAL)
					&& CSpellArea.isFriend(simulation, caster, unit)) {
				best = unit;
				mostMissing = missing;
			}
		}
		return best;
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack) {
		return 0;
	}
}
