package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;

/**
 * The optional controls of the Hero Arena console, each off until the player turns it on: the camera's lean toward an
 * aimed skill with the way back to its button to call it off, and the heroes-only toggle. With the settings off every
 * answer here is the one that changes nothing.
 */
final class ArenaExtras {
	/** How much of the way from the hero to the aimed spot the camera goes, and the most it goes. */
	static final float LEAN_SHARE = 0.35f;
	static final float LEAN_LIMIT = 520f;
	/** How long the camera takes to close most of the way to where it leans, and back. */
	static final float LEAN_SECONDS = 0.12f;

	private boolean heroesToggled;
	private float leanX;
	private float leanY;

	/** The radius round its button's middle that calls an aim off, 0 for none. */
	static float cancelZone(final ArenaSettings settings, final float buttonRadius) {
		return settings.active(ArenaSetting.DRAG_AIM) ? buttonRadius : 0;
	}

	void toggleHeroes() {
		this.heroesToggled = !this.heroesToggled;
	}

	/** Whether only enemy heroes are picked; never without the button that shows it and turns it off. */
	boolean heroesOnly(final ArenaSettings settings) {
		return this.heroesToggled && settings.on(ArenaSetting.HEROES_ONLY_BUTTON);
	}

	/**
	 * A frame of the camera's lean.
	 *
	 * @param aiming whether a skill is aimed and letting go would cast it
	 * @param wayX from the hero to the aimed spot
	 */
	void lean(final ArenaSettings settings, final boolean aiming, final float wayX, final float wayY,
			final float deltaTime) {
		float wantX = 0;
		float wantY = 0;
		if (aiming && settings.active(ArenaSetting.DRAG_AIM)) {
			final float length = (float) Math.sqrt((wayX * wayX) + (wayY * wayY));
			final float share = length > 0 ? Math.min(LEAN_SHARE, LEAN_LIMIT / length) : 0;
			wantX = wayX * share;
			wantY = wayY * share;
		}
		final float part = 1 - (float) Math.exp(-deltaTime / LEAN_SECONDS);
		this.leanX += (wantX - this.leanX) * part;
		this.leanY += (wantY - this.leanY) * part;
	}

	/** The camera stopped following the hero: it leans no more. */
	void stopLean() {
		this.leanX = 0;
		this.leanY = 0;
	}

	float leanX() {
		return this.leanX;
	}

	float leanY() {
		return this.leanY;
	}
}
