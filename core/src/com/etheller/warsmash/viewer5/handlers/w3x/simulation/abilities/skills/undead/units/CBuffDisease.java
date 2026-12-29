package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Disease from a Disease Cloud: damage every second that leaves the unit at no less than 1 life.
 */
public class CBuffDisease extends CBuffTimed {
	private static final CSpellDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	/** 1.29: a unit runs from the disease it catches once, the damage of the following seconds moves no one. */
	private static final CSpellDamageFlags LATER_FLAGS = new CSpellDamageFlags() {
		@Override
		public boolean isUnanswered() {
			return true;
		}
	};
	private static final int TICKS_PER_SECOND = CTimer.wholeSteps(1.0f);

	static {
		DAMAGE_FLAGS.setNonlethal(true);
		LATER_FLAGS.setNonlethal(true);
	}

	/** Only what the ability gives; the unit may have it for a shorter time. */
	private final float duration;
	private CUnit source;
	private float damagePerSecond;
	private int expireTick;
	private int nextDamageTick;
	@SavedDefault("false")
	private boolean hurt;

	public CBuffDisease(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final float damagePerSecond) {
		super(handleId, alias, alias, duration);
		this.duration = duration;
		this.source = source;
		this.damagePerSecond = damagePerSecond;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.expireTick = game.getGameTurnTick() + CTimer.wholeSteps(getDurationMax());
		// Measured on 1.29: it hurts at once and then every second.
		this.nextDamageTick = game.getGameTurnTick();
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
	}

	public void refresh(final CSimulation game, final CUnit source, final float damagePerSecond) {
		this.source = source;
		this.damagePerSecond = Math.max(this.damagePerSecond, damagePerSecond);
		this.expireTick = game.getGameTurnTick() + CTimer.wholeSteps(getDurationMax());
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		this.expireTick++;
		this.nextDamageTick++;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		final int tick = game.getGameTurnTick();
		if (tick >= this.expireTick) {
			unit.remove(game, this);
			return;
		}
		if (tick >= this.nextDamageTick) {
			this.nextDamageTick += TICKS_PER_SECOND;
			if (unit.getLife() > 1) {
				final CSpellDamageFlags flags = this.hurt ? LATER_FLAGS : DAMAGE_FLAGS;
				this.hurt = true;
				unit.damage(game, this.source, flags, CAttackType.SPELLS, CDamageType.DISEASE,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond);
			}
		}
	}

	@Override
	public float getDurationRemaining(final CSimulation game, final CUnit unit) {
		return Math.max(0, this.expireTick - game.getGameTurnTick()) * WarsmashConstants.SIMULATION_STEP_TIME;
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

	@Override
	public boolean isPositive() {
		return false;
	}

	@Override
	public boolean isDispellable() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return true;
	}
}
