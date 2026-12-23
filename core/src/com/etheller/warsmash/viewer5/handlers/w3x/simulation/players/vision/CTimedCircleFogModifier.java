package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class CTimedCircleFogModifier extends CFogModifier {
	private final CFogState state;
	private boolean enabled = true;
	private float myX;
	private float myY;
	private float radius;
	private float duration;
	private int endTurnTick;
	private final byte detectLevels;

	public CTimedCircleFogModifier(final CFogState fogState, final float radius, final float x, final float y, final float duration) {
		this(fogState, radius, x, y, duration, (byte) 0);
	}

	public CTimedCircleFogModifier(final CFogState fogState, final float radius, final float x, final float y,
			final float duration, final byte detectLevels) {
		this.state = fogState;
		this.radius = radius;
		this.myX = x;
		this.myY = y;
		this.duration = duration;
		this.detectLevels = detectLevels;
	}

	@Override
	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
	}
	
	@Override
	public void onAdd(final CSimulation game, final CPlayer player) {
		this.endTurnTick = game.getGameTurnTick() + CTimer.wholeSteps(this.duration);
	}

	@Override
	public void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar) {
		if (game.getGameTurnTick() > endTurnTick) {
			player.removeFogModifer(game, this);
			return;
		}
		if (!this.enabled || this.radius <= 0) {
			return;
		}
		final float radSq = this.radius * this.radius;
		mark(fogOfWar, pathingGrid.getFogOfWarIndexX(this.myX), pathingGrid.getFogOfWarIndexY(this.myY));

		// Farther than the map is wide or high no cell is on it.
		final int reach = (int) Math.min(Math.floor(this.radius),
				Math.max(fogOfWar.getWidth(), fogOfWar.getHeight()) * CPlayerFogOfWar.GRID_STEP);
		for (int y = 0; y <= reach; y += 128) {
			for (int x = 0; x <= reach; x += 128) {
				float distance = x * x + y * y;
				if (distance <= radSq) {
					mark(fogOfWar, pathingGrid.getFogOfWarIndexX(myX - x),
						pathingGrid.getFogOfWarIndexY(myY - y));
					mark(fogOfWar, pathingGrid.getFogOfWarIndexX(myX - x),
						pathingGrid.getFogOfWarIndexY(myY + y));
					mark(fogOfWar, pathingGrid.getFogOfWarIndexX(myX + x),
						pathingGrid.getFogOfWarIndexY(myY - y));
					mark(fogOfWar, pathingGrid.getFogOfWarIndexX(myX + x),
						pathingGrid.getFogOfWarIndexY(myY + y));
				}
			}
		}
	}

	private void mark(final CPlayerFogOfWar fogOfWar, final int indexX, final int indexY) {
		if (this.detectLevels != 0) {
			fogOfWar.setDetecting(indexX, indexY, this.state, this.detectLevels);
		}
		else {
			fogOfWar.setVisible(indexX, indexY, this.state);
		}
	}
}
