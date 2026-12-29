package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractCBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CBuffImmolationCaster extends AbstractCBuff {
	private final static CDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	private final CAbilityImmolation abilityImmolation;
	private SimulationRenderComponent fx;
	private int nextDamageTick;
	private boolean pulsed;
	private final Rectangle recycleRect = new Rectangle();

	public CBuffImmolationCaster(final int handleId, final War3ID alias, final CAbilityImmolation abilityImmolation) {
		super(handleId, alias, alias);
		this.abilityImmolation = abilityImmolation;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.fx = game.createPersistentSpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET, 0);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.fx.remove();
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		this.nextDamageTick++;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit caster) {
		final int currentTick = game.getGameTurnTick();
		if (currentTick >= this.nextDamageTick) {
			final int delayTicks = CTimer.wholeSteps(this.abilityImmolation.getDuration());
			final float areaOfEffect = CBuffImmolationCaster.this.abilityImmolation.getAreaOfEffect();
			this.nextDamageTick = currentTick + delayTicks;
			final boolean firstPulse = !this.pulsed;
			this.pulsed = true;
			this.recycleRect.set(caster.getX() - areaOfEffect, caster.getY() - areaOfEffect, areaOfEffect * 2,
					areaOfEffect * 2);
			game.getWorldCollision().enumUnitsInRect(this.recycleRect, new CUnitEnumFunction() {
				@Override
				public boolean call(final CUnit enumUnit) {
					if (caster.canReach(enumUnit, areaOfEffect)
							&& enumUnit.canBeAreaTargetedBy(game, caster, CAreaTargetVisibility.ANY,
							CBuffImmolationCaster.this.abilityImmolation.getTargetsAllowed())) {
						burn(game, caster, enumUnit, firstPulse,
								CBuffImmolationCaster.this.abilityImmolation.getDamagePerInterval(),
								CBuffImmolationCaster.this.abilityImmolation.getBuffId());
					}
					return false;
				}
			});
		}
	}

	/**
	 * A pulse of a fire, cast or permanent, on a unit in its area. Measured: a paused unit takes only the first pulse;
	 * its buffs do not tick while paused.
	 */
	public static void burn(final CSimulation game, final CUnit source, final CUnit target, final boolean firstPulse,
			final float damage, final War3ID buffId) {
		if (!firstPulse && target.isPaused()) {
			return;
		}
		target.damage(game, source, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.FIRE,
				CWeaponSoundTypeJass.WHOKNOWS.name(), damage);
		game.createPersistentSpellEffectOnUnit(target, buffId, CEffectType.SPECIAL, 0).remove();
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {

	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public float getDurationRemaining(final CSimulation game, final CUnit unit) {
		return 0;
	}

	@Override
	public float getDurationMax() {
		return 0;
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

}
