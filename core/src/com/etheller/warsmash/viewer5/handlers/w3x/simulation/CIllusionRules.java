package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * What a map's constants keep from illusions. Asked where something is given, not where a unit takes it: measured, some
 * sources (Holy Light, Death Coil, items that restore at once) still work on an illusion with every constant off.
 */
public final class CIllusionRules {
	private CIllusionRules() {
	}

	public static boolean canRestoreLife(final CSimulation game, final CUnit unit) {
		return !unit.isIllusion() || game.getGameplayConstants().isIllusionsCanRestoreLife();
	}

	public static boolean canRestoreMana(final CSimulation game, final CUnit unit) {
		return !unit.isIllusion() || game.getGameplayConstants().isIllusionsCanRestoreMana();
	}

	public static boolean getsDefense(final CSimulation game, final CUnit unit) {
		return !unit.isIllusion() || game.getGameplayConstants().isIllusionsGetDefenseBonus();
	}

	public static boolean getsMoveSpeed(final CSimulation game, final CUnit unit) {
		return !unit.isIllusion() || game.getGameplayConstants().isIllusionsGetMoveSpeedBonus();
	}

	/**
	 * Whether a buff of this stat counts for the unit. Move speed is not among the answers: it depends on the source
	 * (boots and Unholy Aura follow their constant, Endurance Aura, slows and hastes do not).
	 */
	public static boolean getsStat(final CSimulation game, final CUnit unit, final NonStackingStatBuffType type) {
		switch (type) {
		case DEF:
		case DEFPCT:
			return getsDefense(game, unit);
		case HPGEN:
		case HPGENPCT:
		case MAXHPGENPCT:
			return canRestoreLife(game, unit);
		case MPGEN:
		case MPGENPCT:
		case MAXMPGENPCT:
			return canRestoreMana(game, unit);
		default:
			return true;
		}
	}

	/**
	 * Takes back a buff the rules may have kept from the unit. One given before the unit became an illusion is there
	 * and goes; one that was never given is no error.
	 */
	public static void removeIfGiven(final CSimulation game, final CUnit unit, final NonStackingStatBuff buff) {
		final List<NonStackingStatBuff> given = unit.nonStackingStatBuffs.get(buff.getBuffType())
				.get(buff.getStackingKey());
		if ((given != null) && given.contains(buff)) {
			unit.removeNonStackingStatBuff(game, buff);
		}
	}
}
