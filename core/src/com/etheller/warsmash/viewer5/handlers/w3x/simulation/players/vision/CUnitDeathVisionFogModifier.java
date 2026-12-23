package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CUnitDeathVisionFogModifier extends CFogModifier {
	private CUnit unit;
	private int endTurnTick;

	public CUnitDeathVisionFogModifier(final CUnit unit) {
		this.unit = unit;
	}

	@Override
	public void onAdd(final CSimulation game, final CPlayer player) {
		this.endTurnTick = game.getGameTurnTick()
				+ CTimer.wholeSteps(game.getGameplayConstants().getFogFlashTime());
	}

	@Override
	public void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid,
			final CPlayerFogOfWar fogOfWar) {
		final float radius = this.unit.getDyingSightRadius(game);
		if (radius > 0) {
			showSightOf(this.unit, getRevealCells(radius), game, fogOfWar);
		}
		if (game.getGameTurnTick() >= endTurnTick) {
			player.removeFogModifer(game, this);
		}
	}
}
