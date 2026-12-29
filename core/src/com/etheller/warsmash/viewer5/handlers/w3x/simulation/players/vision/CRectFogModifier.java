package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class CRectFogModifier extends CFogModifier implements SavedAddedFields {
	private final CFogState state;
	private final Rectangle area;
	private boolean enabled = true;

	public CRectFogModifier(final CFogState fogState, final Rectangle area) {
		this.state = fogState;
		this.area = area;
	}

	/** Only scripts make these; the save may no longer hold the handle that says so. */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("scripted")) {
			setScripted();
		}
	}

	@Override
	public boolean isSharedWithAllies() {
		return isSharedVision();
	}

	@Override
	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
	}

	@Override
	public void applyNow(final CSimulation game, final CPlayer player) {
		player.getFogOfWar().setFogStateRect(game.getPathingGrid(), this.area, this.state);
	}

	@Override
	public void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid,
			final CPlayerFogOfWar fogOfWar) {
		if (!this.enabled) {
			return;
		}
		fogOfWar.setFogStateRect(pathingGrid, this.area, this.state);
	}
}
