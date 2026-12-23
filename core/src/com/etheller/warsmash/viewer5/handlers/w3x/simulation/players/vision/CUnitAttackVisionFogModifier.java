package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

public class CUnitAttackVisionFogModifier extends CFogModifier {
	private CUnit unit;
	private int playerIndex;

	public CUnitAttackVisionFogModifier(final CUnit unit, final int playerIndex) {
		this.unit = unit;
		this.playerIndex = playerIndex;
	}

	public int getPlayerIndex() {
		return playerIndex;
	}

	public void setPlayerIndex(int playerIndex) {
		this.playerIndex = playerIndex;
	}

	@Override
	public void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid,
			final CPlayerFogOfWar fogOfWar) {
		final float radius = game.getGameplayConstants().getFoggedAttackRevealRadius();
		if (!this.unit.isDead() && !this.unit.isHidden() && (radius > 0)) {
			showSightOf(this.unit, getRevealCells(radius), game, fogOfWar);
		}
	}
}
