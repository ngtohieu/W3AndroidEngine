package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Draws the world into a render target smaller than the screen and stretches the result over the world's rectangle,
 * for devices that cannot fill every pixel of their screen at full speed. The interface is drawn afterwards on the
 * screen itself, so it stays sharp; the world camera keeps the full rectangle, so a click maps to the same place.
 * <p>
 * The target can also hold the world in half floats, which {@link HdrResolve} turns into the screen picture (exposure,
 * tone curve, bloom) instead of a plain copy. That target is drawn at the render scale like any other.
 * <p>
 * Below the full size the stretched picture can be sharpened in the pass that stretches it ({@link SharpenPass}, or
 * the last pass of {@link HdrResolve}), so the sharpen costs no pass of its own.
 */
public final class RenderScaler {
	/** The framebuffer the world is drawn into now, for code that must come back to it from another one. */
	private static int currentTarget;

	/** The GL the targets were made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;
	private int framebuffer;
	private int colorBuffer;
	private int depthBuffer;
	private int width;
	private int height;
	/**
	 * Targets of so many pixels or more are not tried again: 0 when the device cannot make any, else the size the memory
	 * did not do for, as a smaller scale may be set later.
	 */
	private long failedFrom = Long.MAX_VALUE;
	private long hdrFailedFrom = Long.MAX_VALUE;
	private boolean hdr;
	/** The 8 bit colour is a texture the sharpen reads, rather than a buffer the stretch copies. */
	private boolean sharpenTarget;
	private boolean sharpenFailed;
	private float sharpen;
	private boolean active;
	private HdrResolve resolve;
	private SharpenPass sharpenPass;

	public static int currentTarget() {
		return currentTarget;
	}

	/**
	 * Starts drawing into a target of the given part of the full size.
	 *
	 * @return false when the device cannot make the target, which leaves the drawing on the screen
	 */
	public boolean begin(final int fullWidth, final int fullHeight, final float scale) {
		return begin(fullWidth, fullHeight, scale, false);
	}

	/** The strength of the sharpen of a picture drawn below the full size, from 0 (none) to 1. */
	public void setSharpen(final float sharpen) {
		this.sharpen = Math.max(0f, Math.min(1f, sharpen));
	}

	/** Whether the world is drawn into the target now, between {@link #begin} and {@link #end}. */
	public boolean isActive() {
		return this.active;
	}

	/** Whether the target holds half floats, which {@link #end} turns into the screen picture. */
	public boolean isHdr() {
		return this.hdr;
	}

	/**
	 * Starts drawing into a target of the given part of the full size, in half floats when the caller wants the
	 * Reforged picture and the device can draw into such a target (otherwise the plain 8 bit target, or none at full
	 * size).
	 *
	 * @return false when the device cannot make the target, which leaves the drawing on the screen
	 */
	public boolean begin(final int fullWidth, final int fullHeight, final float scale, final boolean wantHdr) {
		final int wantedWidth = Math.max(1, (int) Math.ceil(fullWidth * scale));
		final int wantedHeight = Math.max(1, (int) Math.ceil(fullHeight * scale));
		final long pixels = (long) wantedWidth * wantedHeight;
		if (pixels >= this.failedFrom) {
			dispose();
			return false;
		}
		final boolean useHdr = wantHdr && (pixels < this.hdrFailedFrom) && hdrDrawable();
		final boolean useSharpenTarget = !useHdr && !this.sharpenFailed && (this.sharpen > 0) && (scale < 1f);
		if (((this.hdr != useHdr) || (this.sharpenTarget != useSharpenTarget)) && (this.framebuffer != 0)) {
			dispose();
		}
		final GL30 gl = Gdx.gl30;
		if ((this.framebuffer == 0) || (wantedWidth != this.width) || (wantedHeight != this.height)) {
			dispose();
			this.gl = gl;
			TargetMemory.begin(gl);
			this.framebuffer = gl.glGenFramebuffer();
			this.depthBuffer = gl.glGenRenderbuffer();
			if (useHdr || useSharpenTarget) {
				this.colorBuffer = gl.glGenTexture();
				gl.glBindTexture(GL20.GL_TEXTURE_2D, this.colorBuffer);
				if (useHdr) {
					gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, wantedWidth, wantedHeight, 0, GL20.GL_RGBA,
							GL30.GL_HALF_FLOAT, null);
				}
				else {
					gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, wantedWidth, wantedHeight, 0, GL20.GL_RGBA,
							GL20.GL_UNSIGNED_BYTE, null);
				}
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
			}
			else {
				this.colorBuffer = gl.glGenRenderbuffer();
				gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, this.colorBuffer);
				gl.glRenderbufferStorage(GL20.GL_RENDERBUFFER, GL30.GL_RGBA8, wantedWidth, wantedHeight);
			}
			gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, this.depthBuffer);
			gl.glRenderbufferStorage(GL20.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT24, wantedWidth, wantedHeight);
			gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, 0);
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
			if (useHdr || useSharpenTarget) {
				gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D,
						this.colorBuffer, 0);
			}
			else {
				gl.glFramebufferRenderbuffer(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_RENDERBUFFER,
						this.colorBuffer);
			}
			gl.glFramebufferRenderbuffer(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_RENDERBUFFER,
					this.depthBuffer);
			final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
			final boolean outOfMemory = TargetMemory.ranOut(gl);
			if (outOfMemory || (status != GL20.GL_FRAMEBUFFER_COMPLETE)) {
				final String cause = outOfMemory ? "has no memory" : "is incomplete (" + status + ")";
				gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
				this.hdr = useHdr;
				this.sharpenTarget = useSharpenTarget;
				dispose();
				if (useHdr) {
					Log.error("The half float world target " + cause + "; drawing without it");
					this.hdrFailedFrom = outOfMemory ? pixels : 0;
					return begin(fullWidth, fullHeight, scale, false);
				}
				if (useSharpenTarget) {
					Log.error("The sharpened render scale target " + cause + "; drawing without sharpen");
					this.sharpenFailed = true;
					return begin(fullWidth, fullHeight, scale, false);
				}
				Log.error("The render scale target " + cause + "; drawing at full size");
				this.failedFrom = outOfMemory ? pixels : 0;
				return false;
			}
			// A new target holds whatever the driver had; the bloom reads the parts the world does not cover.
			gl.glDisable(GL20.GL_SCISSOR_TEST);
			gl.glClearColor(0, 0, 0, 1);
			gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
			gl.glEnable(GL20.GL_SCISSOR_TEST);
			this.width = wantedWidth;
			this.height = wantedHeight;
			this.hdr = useHdr;
			this.sharpenTarget = useSharpenTarget;
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
		currentTarget = this.framebuffer;
		this.active = true;
		return true;
	}

	/**
	 * Compiles what {@link #end} draws a picture begun with these values with: done with the first picture, it held up
	 * the first frame of the game.
	 */
	public void prepare(final WebGL webGL, final float scale, final boolean wantHdr) {
		final boolean sharpened = (scale < 1f) && (this.sharpen > 0);
		if (wantHdr && (this.hdrFailedFrom > 0) && hdrDrawable()) {
			resolve().prepare(webGL, sharpened);
		}
		else if (sharpened && !this.sharpenFailed) {
			sharpenPass().prepare(webGL);
		}
	}

	private HdrResolve resolve() {
		if (this.resolve == null) {
			this.resolve = new HdrResolve();
		}
		return this.resolve;
	}

	private SharpenPass sharpenPass() {
		if (this.sharpenPass == null) {
			this.sharpenPass = new SharpenPass();
		}
		return this.sharpenPass;
	}

	/** Half float colour needs the float colour buffer extension on a phone; a desktop driver always draws to it. */
	private static boolean hdrDrawable() {
		if (Gdx.graphics.getGLVersion().getType() != com.badlogic.gdx.graphics.glutils.GLVersion.Type.GLES) {
			return true;
		}
		return Gdx.graphics.supportsExtension("GL_EXT_color_buffer_float")
				|| Gdx.graphics.supportsExtension("GL_EXT_color_buffer_half_float");
	}

	/**
	 * Goes back to the screen and stretches the drawn part into the world's rectangle.
	 *
	 * @param world the world camera's rectangle
	 * @param scale the scale the scenes drew with, see {@link Scene#scaled}
	 */
	public void end(final WebGL webGL, final Rectangle world, final float scale) {
		final GL30 gl = Gdx.gl30;
		currentTarget = 0;
		this.active = false;
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
		if (this.hdr) {
			resolve().draw(webGL, this.colorBuffer, this.width, this.height, world, scale,
					scale < 1f ? this.sharpen : 0f);
			return;
		}
		if (this.sharpenTarget) {
			sharpenPass().draw(webGL, this.colorBuffer, this.width, this.height, world, scale, this.sharpen);
			return;
		}
		final int sourceX = Scene.scaled(world.x, scale);
		final int sourceY = Scene.scaled(world.y, scale);
		final int sourceWidth = Math.max(1, Scene.scaled(world.width, scale));
		final int sourceHeight = Math.max(1, Scene.scaled(world.height, scale));
		final int x = (int) world.x;
		final int y = (int) world.y;
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.framebuffer);
		gl.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glColorMask(true, true, true, true);
		gl.glBlitFramebuffer(sourceX, sourceY, sourceX + sourceWidth, sourceY + sourceHeight, x, y,
				x + (int) world.width, y + (int) world.height, GL20.GL_COLOR_BUFFER_BIT, GL20.GL_LINEAR);
		gl.glEnable(GL20.GL_SCISSOR_TEST);
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
	}

	public void dispose() {
		if (currentTarget == this.framebuffer) {
			currentTarget = 0;
		}
		this.active = false;
		if (this.framebuffer != 0) {
			this.gl.glDeleteFramebuffer(this.framebuffer);
			if (this.hdr || this.sharpenTarget) {
				this.gl.glDeleteTexture(this.colorBuffer);
			}
			else {
				this.gl.glDeleteRenderbuffer(this.colorBuffer);
			}
			this.gl.glDeleteRenderbuffer(this.depthBuffer);
		}
		this.hdr = false;
		this.sharpenTarget = false;
		this.framebuffer = 0;
		this.colorBuffer = 0;
		this.depthBuffer = 0;
		this.width = 0;
		this.height = 0;
	}

	/** Frees the picture's own targets as well; the viewer calls it when the game ends. */
	public void disposeAll() {
		dispose();
		if (this.resolve != null) {
			this.resolve.dispose();
			this.resolve = null;
		}
		if (this.sharpenPass != null) {
			this.sharpenPass.dispose();
			this.sharpenPass = null;
		}
	}
}
