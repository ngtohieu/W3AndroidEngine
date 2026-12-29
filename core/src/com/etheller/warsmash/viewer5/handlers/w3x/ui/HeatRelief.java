package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.concurrent.TimeUnit;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.DisplayRateHint;
import com.etheller.warsmash.util.FrameLimiter;
import com.etheller.warsmash.util.HeatGuard;
import com.etheller.warsmash.util.SessionResources;

/**
 * Draws the running game smaller and less often while the device is hot, when the player chose that, and shows a small
 * thermometer meanwhile. What the player chose stays stored as it is and comes back when the device has cooled.
 */
final class HeatRelief {
	/** What the world is drawn at. */
	interface World {
		float getRenderScale();

		void setRenderScale(float scale);
	}

	private static final long ASK_NANOS = TimeUnit.SECONDS.toNanos(2);
	private static final int BADGE = 32;
	private static final float BADGE_SIZE = 18;

	private final World world;
	private final HeatGuard guard = new HeatGuard();
	private boolean asked;
	private long askedAt;
	private boolean on;
	private float chosenScale;
	private Texture badge;

	HeatRelief(final World world) {
		this.world = world;
	}

	/** Called once a frame; asks the device every two seconds, and only with the option on. */
	void update(final long nowNanos) {
		if (this.asked && ((nowNanos - this.askedAt) < ASK_NANOS)) {
			return;
		}
		this.asked = true;
		this.askedAt = nowNanos;
		final GameOptions options = GameOptions.get();
		if (!options.isHeatRelief() || !this.guard.report(PerfIndicator.thermalStatus(), nowNanos)) {
			restore();
			return;
		}
		if (!this.on) {
			this.on = true;
			this.chosenScale = this.world.getRenderScale();
			this.world.setRenderScale(HeatGuard.renderScale(Math.round(this.chosenScale * 100)) / 100f);
		}
		cap(HeatGuard.frameCap(options.getFrameCap()));
	}

	boolean isOn() {
		return this.on;
	}

	/** Gives back what the player chose, also before that is changed; a device still hot is lowered again next frame. */
	void restore() {
		if (!this.on) {
			return;
		}
		this.on = false;
		this.asked = false;
		this.world.setRenderScale(this.chosenScale);
		cap(GameOptions.get().getFrameCap());
	}

	private static void cap(final int fps) {
		if (FrameLimiter.getMaxFps() != fps) {
			FrameLimiter.setMaxFps(fps);
			DisplayRateHint.Holder.frameCap(fps);
		}
	}

	/**
	 * Draws the thermometer while less is drawn, where the frame rate would stand.
	 *
	 * @return where what stands to its right starts
	 */
	float drawBadge(final Batch batch, final float left, final float viewTop, final float barsLeft,
			final double barsBottom, final float margin, final Rectangle taken) {
		if (!this.on) {
			return left;
		}
		if (this.badge == null) {
			this.badge = SessionResources.track(thermometer());
		}
		final float top = PerfIndicator.top(viewTop,
				PerfIndicator.reaches(left + BADGE_SIZE + margin, barsLeft) ? barsBottom : Double.NaN, margin);
		final float x = PerfIndicator.beside(left, BADGE_SIZE, top, BADGE_SIZE, taken, margin);
		batch.setColor(1f, 1f, 1f, 1f);
		batch.draw(this.badge, x, top - BADGE_SIZE, BADGE_SIZE, BADGE_SIZE);
		return x + BADGE_SIZE + (margin / 2);
	}

	private static Texture thermometer() {
		final Pixmap pixmap = new Pixmap(BADGE, BADGE, Pixmap.Format.RGBA8888);
		pixmap.setColor(0f, 0f, 0f, 0.8f);
		pixmap.fillCircle(16, 24, 7);
		pixmap.fillRectangle(11, 3, 11, 20);
		pixmap.setColor(1f, 1f, 1f, 1f);
		pixmap.fillCircle(16, 24, 5);
		pixmap.fillRectangle(13, 5, 7, 18);
		pixmap.setColor(1f, 0.25f, 0.1f, 1f);
		pixmap.fillCircle(16, 24, 3);
		pixmap.fillRectangle(15, 8, 3, 16);
		final Texture texture = new Texture(pixmap);
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		pixmap.dispose();
		return texture;
	}
}
