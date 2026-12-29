package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/**
 * While it is on, for Data F mana a second, the friends in the area have Data A percent attack rate, Data B percent
 * movement speed, Data C percent critical strike chance, Data D percent critical damage and Data G percent ability
 * speed, and with Data E no damage kills them.
 */
public class CAbilityInspiringPresence extends CAbilityNoTargetSpellBase {
	private static final float PULSE = 1f;
	/** How long after a pulse a unit that left the area keeps it. */
	private static final float PULSE_DURATION = 1.5f;

	private float attackSpeed;
	private float movementSpeed;
	private float criticalChance;
	private float criticalDamage;
	private boolean undying;
	private float manaPerSecond;
	private float abilitySpeed;
	private float area;
	private boolean active;
	private int nextPulseTick;

	public CAbilityInspiringPresence(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return this.active ? OrderIds.unguidinghand : OrderIds.guidinghand;
	}

	@Override
	public boolean isToggleOn() {
		return this.active;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.attackSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0) / 100f;
		this.movementSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0) / 100f;
		this.criticalChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.criticalDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.undying = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_E + level, 0);
		this.manaPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		this.abilitySpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0) / 100f;
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public int getUIManaCost() {
		return this.active ? 0 : super.getUIManaCost();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (this.active) {
			receiver.useOk();
			return;
		}
		super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (this.active && (orderId == OrderIds.unguidinghand)) {
			end(game, caster);
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	/** Like the other spells that are only turned on, it does not stop the caster. */
	@Override
	public boolean isInstantCast() {
		return true;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		this.active = true;
		this.nextPulseTick = simulation.getGameTurnTick();
		return false;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (!this.active) {
			return;
		}
		final float drain = CReleaseCheats.isManaFree(game, unit) ? 0f
				: this.manaPerSecond * WarsmashConstants.SIMULATION_STEP_TIME;
		if (unit.getMana() < drain) {
			end(game, unit);
			return;
		}
		unit.setMana(unit.getMana() - drain);
		if (game.getGameTurnTick() >= this.nextPulseTick) {
			this.nextPulseTick = game.getGameTurnTick() + CTimer.ceilSteps(PULSE);
			for (final CUnit friend : unitsInArea(game, unit)) {
				CBuffStatChanges.renew(game, friend, new CBuffStatChanges(game.getHandleIdAllocator().createId(),
						getAlias(), War3ID.NONE, PULSE_DURATION, true, gifts()));
			}
		}
	}

	private List<CUnit> unitsInArea(final CSimulation game, final CUnit unit) {
		return CSpellArea.unitsIn(game, unit, unit.getX(), unit.getY(), this.area, getTargetsAllowed());
	}

	private CStatChanges gifts() {
		final CStatChanges gifts = new CStatChanges().stat(NonStackingStatBuffType.ATKSPD, this.attackSpeed)
				.stat(NonStackingStatBuffType.MVSPDPCT, this.movementSpeed)
				.bonus(CUnitBonus.ATTACK_CRITICAL_CHANCE, this.criticalChance)
				.bonus(CUnitBonus.ATTACK_CRITICAL_DAMAGE, this.criticalDamage)
				.bonus(CUnitBonus.COOLDOWN_SHARE, this.abilitySpeed);
		return this.undying ? gifts.undying() : gifts;
	}

	private void end(final CSimulation game, final CUnit unit) {
		if (this.active) {
			this.active = false;
			for (final CUnit friend : unitsInArea(game, unit)) {
				CBuffStatChanges.removeOf(game, friend, getAlias());
			}
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		super.onRemove(game, unit);
		end(game, unit);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		super.onDeath(game, unit);
		end(game, unit);
	}
}
