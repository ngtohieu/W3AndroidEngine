package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

public class CProjectileVisionFogModifier extends CFogModifier {
	private boolean enabled = true;
	private CProjectile projectile;
	private float sightRadius;

	public CProjectileVisionFogModifier(final CProjectile projectile, final float sightRadius) {
		this.projectile = projectile;
		this.sightRadius = sightRadius;
	}

	@Override
	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
	}

	@Override
	public void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid,
			final CPlayerFogOfWar fogOfWar) {
		if (enabled && !this.projectile.isDone() && (sightRadius > 0)) {
			showCircle(this.projectile.getX(), this.projectile.getY(), getRevealCells(sightRadius), game, fogOfWar);
		}
	}
}
