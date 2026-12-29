package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import com.badlogic.gdx.math.Quaternion;
import com.etheller.warsmash.viewer5.GenericNode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;

public class LockTargetGame implements LockTarget {
	private final AbilityTarget target;
	/** The unit as the picture shows it, null for a place on the ground: the game has it a step ahead, in jumps. */
	private final RenderUnit drawn;

	public LockTargetGame(final AbilityTarget target, final RenderUnit drawn) {
		this.target = target;
		this.drawn = drawn;
	}

	@Override
	public float getX() {
		return this.drawn != null ? this.drawn.getX() : this.target.getX();
	}

	@Override
	public float getY() {
		return this.drawn != null ? this.drawn.getY() : this.target.getY();
	}

	@Override
	public float getZ() {
		return 0;
	}

	@Override
	public void apply(GenericNode turretBone, Quaternion overrideWorldRotation) {
		final float ang = (float) Math.atan2(getY() - turretBone.worldLocationY(),
				getX() - turretBone.worldLocationX());
		overrideWorldRotation.setFromAxisRad(0, 0, 1, ang);
	}
}
