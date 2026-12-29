package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CDispel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;

/**
 * A beam between the caster and a unit, kept until the caster ends it, has no mana for it or is farther away than the
 * area. A friend first loses its harmful magic, then is healed (Data B a second) and has spell resistance, spell damage,
 * spell critical chance and movement speed (C to F, percent) for Data A mana a second. An enemy takes Data H damage a
 * second for Data G mana.
 */
public class CAbilityTether extends CAbilityTargetSpellBase {
	private static final float PULSE = 0.5f;

	private float friendManaPerSecond;
	private float healPerSecond;
	private float spellResistance;
	private float spellDamage;
	private float spellCriticalChance;
	private float movementSpeed;
	private float enemyManaPerSecond;
	private float damagePerSecond;
	private float breakDistance;
	private CUnit tethered;
	private boolean friendly;
	private CStatChanges gift;
	private int nextPulseTick;
	private SimulationRenderComponentLightning beam;
	private SimulationRenderComponent sound;

	public CAbilityTether(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return this.tethered == null ? OrderIds.soullantern : OrderIds.unsoullantern;
	}

	@Override
	public boolean isToggleOn() {
		return this.tethered != null;
	}

	@Override
	public boolean isTargetOrder(final int orderId) {
		return orderId == OrderIds.soullantern;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.friendManaPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.healPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.spellResistance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0) / 100f;
		this.spellDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0) / 100f;
		this.spellCriticalChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.movementSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0) / 100f;
		this.enemyManaPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.damagePerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0);
		this.breakDistance = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public int getUIManaCost() {
		return this.tethered == null ? super.getUIManaCost() : 0;
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (this.tethered != null) {
			receiver.useOk();
			return;
		}
		super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if ((this.tethered != null) && (orderId == OrderIds.unsoullantern)) {
			receiver.targetOk(null);
			return;
		}
		super.innerCheckCanTargetNoTarget(game, unit, orderId, receiver);
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if ((this.tethered != null) && (orderId == OrderIds.unsoullantern)) {
			end(game, caster);
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
		if (unit == null) {
			return false;
		}
		end(simulation, caster);
		this.tethered = unit;
		this.friendly = CSpellArea.isFriend(simulation, caster, unit);
		this.nextPulseTick = simulation.getGameTurnTick() + CTimer.ceilSteps(PULSE);
		if (this.friendly) {
			CDispel.removeBuffs(simulation, unit, false);
			this.gift = new CStatChanges().spellResistance(this.spellResistance)
					.stat(NonStackingStatBuffType.MVSPDPCT, this.movementSpeed)
					.bonus(CUnitBonus.SPELL_DAMAGE_SHARE, this.spellDamage)
					.bonus(CUnitBonus.SPELL_CRITICAL_CHANCE, this.spellCriticalChance);
			this.gift.give(simulation, unit);
		}
		this.beam = simulation.createAbilityLightning(caster, getAlias(), 0, unit, -1f);
		this.sound = simulation.unitLoopSoundEffectEvent(caster, getAlias());
		return false;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.tethered == null) {
			return;
		}
		final float drain = CReleaseCheats.isManaFree(game, unit) ? 0f
				: (this.friendly ? this.friendManaPerSecond : this.enemyManaPerSecond)
						* WarsmashConstants.SIMULATION_STEP_TIME;
		if (this.tethered.isDead() || this.tethered.isRemovedFromGame() || this.tethered.isHidden() || unit.isDead()
				|| (unit.getMana() < drain) || (unit.distance(this.tethered) > this.breakDistance)
				|| (this.friendly != CSpellArea.isFriend(game, unit, this.tethered))) {
			end(game, unit);
			return;
		}
		unit.setMana(unit.getMana() - drain);
		if (game.getGameTurnTick() >= this.nextPulseTick) {
			this.nextPulseTick += CTimer.ceilSteps(PULSE);
			if (this.friendly) {
				this.tethered.heal(game, this.healPerSecond * PULSE);
			}
			else {
				this.tethered.damage(game, unit, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond * PULSE);
			}
		}
	}

	private void end(final CSimulation game, final CUnit caster) {
		if (this.gift != null) {
			this.gift.take(game, this.tethered);
			this.gift = null;
		}
		this.tethered = null;
		if (this.beam != null) {
			this.beam.remove();
			this.beam = null;
		}
		if (this.sound != null) {
			this.sound.remove();
			this.sound = null;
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
