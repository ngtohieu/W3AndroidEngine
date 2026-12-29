package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.CPausedTickingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Acid Bomb on a unit: less armor, optionally slower movement and attacks, and damage once per interval while it
 * lasts.
 */
public class CBuffAcidBomb extends CBuffTimed implements CPausedTickingBuff {
	private static final CSpellDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	/** A unit answers the bomb and not the damage of the acid that follows. */
	private static final CSpellDamageFlags LATER_FLAGS = new CSpellDamageFlags();
	private static final String STACKING_KEY = "acidBomb";

	static {
		LATER_FLAGS.setUnanswered(true);
	}

	private final CUnit source;
	private final float damagePerInterval;
	private final float interval;
	private final NonStackingStatBuff armorDebuff;
	private final NonStackingStatBuff moveSpeedDebuff;
	private final NonStackingStatBuff attackSpeedDebuff;
	private int nextDamageTick;
	private int damagesLeft;
	@SavedDefault("true")
	private boolean hurt;

	public CBuffAcidBomb(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final float damagePerInterval, final float interval, final float armorPenalty,
			final float moveSpeedReduction, final float attackSpeedReduction) {
		super(handleId, alias, alias, duration);
		this.source = source;
		this.damagePerInterval = damagePerInterval;
		this.interval = interval;
		this.armorDebuff = new NonStackingStatBuff(NonStackingStatBuffType.DEF, STACKING_KEY, -armorPenalty);
		this.moveSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, STACKING_KEY,
				-moveSpeedReduction);
		this.attackSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, STACKING_KEY,
				-attackSpeedReduction);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addNonStackingStatBuff(game, this.armorDebuff);
		unit.addNonStackingStatBuff(game, this.moveSpeedDebuff);
		unit.addNonStackingStatBuff(game, this.attackSpeedDebuff);
		// Measured on 1.29: the first damage lands with the bomb, then one per interval for the whole duration.
		this.nextDamageTick = game.getGameTurnTick();
		this.damagesLeft = Math.max(1, StrictMath.round(getDurationMax() / this.interval));
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeNonStackingStatBuff(game, this.armorDebuff);
		unit.removeNonStackingStatBuff(game, this.moveSpeedDebuff);
		unit.removeNonStackingStatBuff(game, this.attackSpeedDebuff);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		// Measured on 1.29: a paused unit keeps taking the damage, and the time it spends paused is not counted.
		setTimerPaused(unit.isPaused());
		if ((this.damagePerInterval > 0) && (this.damagesLeft > 0) && (game.getGameTurnTick() >= this.nextDamageTick)) {
			this.nextDamageTick += ticks(this.interval);
			this.damagesLeft--;
			final CSpellDamageFlags flags = this.hurt ? LATER_FLAGS : DAMAGE_FLAGS;
			this.hurt = true;
			unit.damage(game, this.source, flags, CAttackType.SPELLS, CDamageType.ACID,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerInterval);
			if (unit.isDead()) {
				return;
			}
		}
		super.onTick(game, unit);
	}

	private static int ticks(final float seconds) {
		return Math.max(1, CTimer.wholeSteps(seconds));
	}

	/** The acid bomb on a unit, if any. */
	public static CBuffAcidBomb of(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuffAcidBomb) {
				return (CBuffAcidBomb) ability;
			}
		}
		return null;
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
