package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.utils.viewport.Viewport;

/** The rings that show for a moment where fingers went down. */
final class TouchMarker {
	static final long SHOWN_NANOS = 400_000_000L;
	/** The fingers of a hand; a further one takes the place of the oldest. */
	private static final int RINGS = 5;

	private final float[] x = new float[RINGS];
	private final float[] y = new float[RINGS];
	private final float[] radius = new float[RINGS];
	private final long[] since = new long[RINGS];
	private final boolean[] shown = new boolean[RINGS];
	private int next;

	/** All in screen pixels, y down. */
	void show(final float screenX, final float screenY, final float screenRadius, final long nowNanos) {
		this.x[this.next] = screenX;
		this.y[this.next] = screenY;
		this.radius[this.next] = screenRadius;
		this.since[this.next] = nowNanos;
		this.shown[this.next] = true;
		this.next = (this.next + 1) % RINGS;
	}

	void draw(final Batch batch, final Viewport viewport, final Texture ring, final long nowNanos) {
		boolean drawn = false;
		for (int i = 0; i < RINGS; i++) {
			if (!this.shown[i]) {
				continue;
			}
			final long age = nowNanos - this.since[i];
			if ((age >= SHOWN_NANOS) || (ring == null)) {
				this.shown[i] = false;
				continue;
			}
			MeleeUI.screenCoordsVector.set(this.x[i], this.y[i]);
			viewport.unproject(MeleeUI.screenCoordsVector);
			final float rx = (this.radius[i] * viewport.getWorldWidth()) / Math.max(1, viewport.getScreenWidth());
			final float ry = (this.radius[i] * viewport.getWorldHeight()) / Math.max(1, viewport.getScreenHeight());
			batch.setColor(1f, 1f, 1f, 1f - ((float) age / SHOWN_NANOS));
			final float left = MeleeUI.screenCoordsVector.x - rx;
			final float bottom = MeleeUI.screenCoordsVector.y - ry;
			// The picture is half see-through: twice over it shows on grass and on dark ground alike.
			batch.draw(ring, left, bottom, 2 * rx, 2 * ry);
			batch.draw(ring, left, bottom, 2 * rx, 2 * ry);
			drawn = true;
		}
		if (drawn) {
			batch.setColor(Color.WHITE);
		}
	}
}
