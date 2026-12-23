package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;

/**
 * Exhume Corpses: while the cargo hold has room, a new corpse appears in it after every interval. Measured on 1.29: the
 * ability's maximum number of corpses (5) does not matter, the hold fills up to its own capacity (8).
 */
public class CAbilityExhumeCorpses extends CAbilityPassiveSpellBase {
	private War3ID corpseUnitType;
	private int ticksTowardsCorpse;

	public CAbilityExhumeCorpses(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		final String unitType = worldEditorAbility.getFieldAsString(AbilityFields.UNIT_ID + level, 0);
		this.corpseUnitType = (unitType == null) || (unitType.length() != 4) ? null : War3ID.fromString(unitType);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (unit.isDead() || (this.corpseUnitType == null)) {
			return;
		}
		if (isDisabled()) {
			// Switched off (a polymorph), it starts the interval anew as after a pause.
			this.ticksTowardsCorpse = 0;
			return;
		}
		final CAbilityCargoHoldCorpses hold = unit.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class);
		// Measured on 1.29: a paused wagon starts the interval anew once unpaused; a hidden one keeps the interval but
		// digs nothing while hidden.
		if ((hold == null) || hold.isFull() || unit.isPaused()) {
			this.ticksTowardsCorpse = 0;
			return;
		}
		this.ticksTowardsCorpse++;
		if ((this.ticksTowardsCorpse * WarsmashConstants.SIMULATION_STEP_TIME) >= getDuration()) {
			this.ticksTowardsCorpse = 0;
			if (unit.isHidden()) {
				return;
			}
			// Measured on 1.29: it belongs to Neutral Passive and faces the same way as a Graveyard's corpses.
			final CUnit corpse = game.createUnit(this.corpseUnitType, game.getNeutralPassivePlayerIndex(), unit.getX(),
					unit.getY(), 0);
			if (corpse != null) {
				corpse.becomeCorpse(game);
				hold.addCorpse(game, unit, corpse);
			}
		}
	}
}
