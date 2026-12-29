package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Burning from Breath of Fire (or the chill of Breath of Frost): damage per second while the buff lasts.
 */
public class CBuffBreathOfFire extends CBuffTimed {
	private static final CSpellDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	private static final float BURN_INTERVAL = 1.0f;

	static {
		// A unit answers the hit of the breath that set it on fire, not the burning.
		DAMAGE_FLAGS.setUnanswered(true);
	}

	private final CUnit source;
	private final float damagePerSecond;
	private final CDamageType damageType;
	private int nextBurnTick;
	private int burnsLeft;

	public CBuffBreathOfFire(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final float damagePerSecond) {
		this(handleId, alias, duration, source, damagePerSecond, CDamageType.FIRE);
	}

	public CBuffBreathOfFire(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final float damagePerSecond, final CDamageType damageType) {
		super(handleId, alias, alias, duration);
		this.source = source;
		this.damagePerSecond = damagePerSecond;
		this.damageType = damageType;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		// 1.29 burns on the first tick after ignition and then once per second, one burn per second of duration;
		this.nextBurnTick = game.getGameTurnTick();
		this.burnsLeft = Math.max(1, StrictMath.round(getDurationMax() / BURN_INTERVAL));
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		this.nextBurnTick++;
		super.onTickHeldByPause(game, unit);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if ((this.burnsLeft > 0) && (game.getGameTurnTick() >= this.nextBurnTick)) {
			this.nextBurnTick += ticks(BURN_INTERVAL);
			this.burnsLeft--;
			unit.damage(game, this.source, DAMAGE_FLAGS, CAttackType.SPELLS, this.damageType,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond * BURN_INTERVAL);
			if (unit.isDead()) {
				return;
			}
		}
		super.onTick(game, unit);
	}

	private static int ticks(final float seconds) {
		return CTimer.wholeSteps(seconds);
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
