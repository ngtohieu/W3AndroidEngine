package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.input.touch.TapOrders;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** What a unit of the selection adds to the {@link TapOrders} roles. Simulation side, or with the simulation held. */
public final class SelectionRoles {
	private SelectionRoles() {
	}

	public static int of(final CSimulation game, final CUnit unit, final int localPlayer) {
		if (unit.isHidden() || ((unit.getPlayerIndex() != localPlayer) && !game.getPlayer(unit.getPlayerIndex())
				.hasAlliance(localPlayer, CAllianceType.SHARED_CONTROL))) {
			return 0;
		}
		boolean moves = false;
		boolean rallies = false;
		boolean attacks = false;
		for (final CAbility ability : unit.getAbilities()) {
			moves |= ability instanceof CAbilityMove;
			rallies |= ability instanceof CAbilityRally;
			attacks |= ability instanceof CAbilityAttack;
		}
		if (!moves) {
			return rallies ? TapOrders.RALLY : 0;
		}
		return TapOrders.MOVABLE | (unit.getClassifications().contains(CUnitClassification.PEON) ? TapOrders.WORKER
				: attacks ? TapOrders.ARMY : 0);
	}

	/** Whether the unit is the player's own and has an ability to gather from trees. */
	static boolean harvests(final CUnit unit, final int localPlayer) {
		if (unit.getPlayerIndex() != localPlayer) {
			return false;
		}
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CAbilityHarvest) || (ability instanceof CAbilityWispHarvest)) {
				return true;
			}
		}
		return false;
	}
}
