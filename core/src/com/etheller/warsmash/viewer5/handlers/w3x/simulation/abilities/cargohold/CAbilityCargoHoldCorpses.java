package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold;

import java.util.EnumSet;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/**
 * Meat Wagon cargo hold: carries corpses that do not decay while inside; they come out as bones beside the wagon when
 * dropped or when the wagon dies.
 */
public class CAbilityCargoHoldCorpses extends CAbilityCargoHold {
	private static final float DROP_DISTANCE = 100f;

	public CAbilityCargoHoldCorpses(final int handleId, final War3ID code, final War3ID alias,
			final int cargoCapacity, final float duration, final float castRange,
			final EnumSet<CTargetType> targetsAllowed) {
		super(handleId, code, alias, cargoCapacity, duration, castRange, targetsAllowed);
	}

	public boolean isFull() {
		return getCargoCount() >= getCargoCapacity();
	}

	public void addCorpse(final CSimulation game, final CUnit holder, final CUnit corpse) {
		corpse.holdCorpse(game);
		addUnit(holder, corpse);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		super.onTick(game, unit);
		for (int i = 0; i < getCargoCount(); i++) {
			getUnit(i).resetCorpseDecay(game);
		}
	}

	@Override
	public CUnit dropUnitByIndex(final CSimulation game, final CUnit caster, final int targetIndex, final float x,
			final float y) {
		game.unitSoundEffectEvent(caster, getAlias());
		final CUnit corpse = removeUnitAtIndex(caster, targetIndex);
		releaseCorpse(game, corpse, x, y);
		return corpse;
	}

	/**
	 * The next corpse of the order to drop them. Measured on 1.29: the first one loaded comes first, and each comes to
	 * lie at a random place round the wagon where the living unit could stand.
	 */
	public void dropNextCorpse(final CSimulation game, final CUnit caster) {
		final double angle = game.getSeededRandom().nextFloat() * Math.PI * 2;
		final float distance = game.getSeededRandom().nextFloat() * DROP_DISTANCE;
		dropUnitByIndex(game, caster, 0, caster.getX() + (float) (StrictMath.cos(angle) * distance),
				caster.getY() + (float) (StrictMath.sin(angle) * distance));
	}

	/** Measured on 1.29: the corpses of a killed wagon all lie on the one free place nearest to it. */
	@Override
	public void unloadAllInstant(final CSimulation game, final CUnit caster) {
		if (!isEmpty()) {
			game.unitSoundEffectEvent(caster, getAlias());
			while (!isEmpty()) {
				releaseCorpse(game, removeUnitAtIndex(caster, 0), caster.getX(), caster.getY());
			}
		}
	}

	private static void releaseCorpse(final CSimulation game, final CUnit corpse, final float x, final float y) {
		final float[] place = corpse.findFreePoint(x, y, game);
		corpse.releaseCorpse(game, place[0], place[1]);
	}
}
