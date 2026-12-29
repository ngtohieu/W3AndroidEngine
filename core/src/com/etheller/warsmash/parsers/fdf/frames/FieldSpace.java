package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * The two places a frame can be in when the player chose a larger interface: the game's own parts are laid out on the
 * part of the design that the larger interface shows, and what a map's script puts on the screen is laid out on the
 * whole field as at the usual size. A frame of the field has its bounds in the units of the usual size, and only its
 * drawing and the pointer's place are converted, about the middle of the screen's lower edge.
 */
public final class FieldSpace {
	private final Viewport viewport;
	private final Matrix4 base = new Matrix4();
	private final Matrix4 scratch = new Matrix4();
	/** Counts the changes to points and parents, after which a frame looks again where it belongs. */
	int stamp = 1;
	/** A script has made or placed a frame. */
	private boolean used;
	/** The root is drawing its children, and puts the batch back after the last one. */
	boolean batching;
	/** The batch draws the field. */
	boolean drawing;

	public FieldSpace(final Viewport viewport) {
		this.viewport = viewport;
	}

	public void use() {
		this.used = true;
		this.stamp++;
	}

	public float zoom() {
		return this.viewport instanceof FieldViewport ? ((FieldViewport) this.viewport).getFieldZoom() : 1;
	}

	/** Whether any frame may be anywhere but where the frames of the game are. */
	public boolean isSplit() {
		return this.used && (zoom() != 1);
	}

	private float middle() {
		return ((ExtendViewport) this.viewport).getMinWorldWidth() / 2;
	}

	/** Where a point of the field is in the units of the game's own interface. */
	float toHudX(final float x) {
		final float middle = middle();
		return middle + ((x - middle) / zoom());
	}

	float toHudY(final float y) {
		return y / zoom();
	}

	float toFieldX(final float x) {
		final float middle = middle();
		return middle + ((x - middle) * zoom());
	}

	float toFieldY(final float y) {
		return y * zoom();
	}

	public void begin(final SpriteBatch batch) {
		this.base.set(batch.getTransformMatrix());
		this.batching = true;
		this.drawing = false;
	}

	public void end(final SpriteBatch batch) {
		if (this.drawing) {
			batch.setTransformMatrix(this.base);
			this.drawing = false;
		}
		this.batching = false;
	}

	/** Changes what the batch draws, whatever scales of frames are already in its matrix. */
	void enter(final SpriteBatch batch, final boolean field) {
		final float zoom = zoom();
		final float scale = field ? 1 / zoom : zoom;
		final float shift = middle() * (1 - scale);
		this.scratch.set(batch.getTransformMatrix());
		final float[] values = this.scratch.val;
		values[Matrix4.M00] = (values[Matrix4.M00] * scale) + (values[Matrix4.M30] * shift);
		values[Matrix4.M01] = (values[Matrix4.M01] * scale) + (values[Matrix4.M31] * shift);
		values[Matrix4.M02] = (values[Matrix4.M02] * scale) + (values[Matrix4.M32] * shift);
		values[Matrix4.M03] = (values[Matrix4.M03] * scale) + (values[Matrix4.M33] * shift);
		values[Matrix4.M10] *= scale;
		values[Matrix4.M11] *= scale;
		values[Matrix4.M12] *= scale;
		values[Matrix4.M13] *= scale;
		batch.setTransformMatrix(this.scratch);
		this.drawing = field;
	}
}
