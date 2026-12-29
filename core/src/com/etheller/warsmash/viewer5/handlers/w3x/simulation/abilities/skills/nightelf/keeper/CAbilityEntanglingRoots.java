package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper;

import java.util.Set;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Entangling Roots: holds the target in place and damages it every second for the duration.
 */
public class CAbilityEntanglingRoots extends CAbilityTargetSpellBase {
	private float damagePerSecond;
	private War3ID buffId;

	public CAbilityEntanglingRoots(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.entanglingroots;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damagePerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit != null) {
			targetUnit.add(simulation, new CBuffRoots(simulation.getHandleIdAllocator().createId(), this.buffId,
					getDurationForTarget(targetUnit), caster, this.damagePerSecond));
			simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		}
		return false;
	}

	/** Measured on 1.29: a unit held by roots has a move speed of 0 for scripts. */
	public static boolean isRooted(final CUnit unit) {
		return unit.getFirstAbilityOfType(CBuffRoots.class) != null;
	}

	private static final class CBuffRoots extends CBuffStun implements SavedAddedFields {
		private static final int TICKS_PER_SECOND = CTimer.wholeSteps(1.0f);
		private final CUnit source;
		private final float damagePerSecond;
		private int nextDamageTick = -1;
		private StateModBuff snareBuff = new StateModBuff(StateModBuffType.SNARED, 1);

		private CBuffRoots(final int handleId, final War3ID alias, final float duration, final CUnit source,
				final float damagePerSecond) {
			super(handleId, alias, duration);
			this.source = source;
			this.damagePerSecond = damagePerSecond;
		}

		/** Roots of a game saved before they snared. */
		@Override
		public void initAddedFields(final Set<String> fieldNames) {
			if (this.snareBuff == null) {
				this.snareBuff = new StateModBuff(StateModBuffType.SNARED, 1);
			}
		}

		@Override
		protected void onBuffAdd(final CSimulation game, final CUnit unit) {
			super.onBuffAdd(game, unit);
			// The stun holds the unit; a flying one is not pulled down as by a net.
			unit.addStateModBuff(this.snareBuff);
		}

		@Override
		protected void onBuffRemove(final CSimulation game, final CUnit unit) {
			super.onBuffRemove(game, unit);
			unit.removeStateModBuff(this.snareBuff);
			if (unit.isMovementDisabled()) {
				// A net that ended under the roots left the unit to them.
				unit.computeUnitState(game, StateModBuffType.SNARED);
			}
		}

		@Override
		public void onTick(final CSimulation game, final CUnit unit) {
			final int tick = game.getGameTurnTick();
			// Measured on 1.29: the first damage comes when the roots take hold, then once a second.
			if ((this.nextDamageTick < 0) || (tick >= this.nextDamageTick)) {
				this.nextDamageTick = tick + TICKS_PER_SECOND;
				unit.damage(game, this.source, CAbilitySpellBase.DAMAGE_FLAGS, CAttackType.SPELLS,
						CDamageType.UNIVERSAL, CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond);
			}
			super.onTick(game, unit);
		}
	}
}
