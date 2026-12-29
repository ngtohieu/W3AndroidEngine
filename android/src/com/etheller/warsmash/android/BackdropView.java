package com.etheller.warsmash.android;

import java.io.File;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * An original menu or campaign scene: its first frame at once, and its recording over it while the screen shows it,
 * or, without a recording, the live 3D scene drawn behind the launcher once it is ready.
 * The recording is drawn where the first frame stands (its placement on the view), silent and
 * looped without a gap. Without a recording, or when the device cannot play it, the first frame (or its stand-in) simply stays.
 */
final class BackdropView extends FrameLayout implements TextureView.SurfaceTextureListener {
	private static final String TAG = "Warsmash";
	private static final long FADE_MILLIS = 150;

	private final File recording;
	private final RectF place;
	private final View still;
	private TextureView video;
	private LoopingVideo player;
	private Surface surface;
	private int videoWidth;
	private int videoHeight;

	/** @param place where the picture stands on the view, in the view's pixels */
	BackdropView(final Context context, final Drawable poster, final File recording, final RectF place) {
		super(context);
		this.recording = recording;
		this.place = place;
		this.still = new View(context);
		this.still.setBackground(poster);
		addView(this.still, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	boolean hasRecording() {
		return this.recording != null;
	}

	/** Starts the recording from its first frame; the view must be in a window that draws hardware layers. */
	void play() {
		if ((this.recording == null) || (this.video != null)) {
			return;
		}
		this.video = new TextureView(getContext());
		this.video.setAlpha(0);
		this.video.setSurfaceTextureListener(this);
		addView(this.video, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** The scene is drawn live behind this view (its 3D model): the still fades away and lets it show through. */
	void reveal() {
		this.still.animate().alpha(0).setDuration(FADE_MILLIS);
	}

	/** Stops and lets go of the decoder; the first frame shows again until the next play. */
	void stop() {
		release();
		if (this.video != null) {
			removeView(this.video);
			this.video = null;
		}
	}

	@Override
	public void onSurfaceTextureAvailable(final SurfaceTexture texture, final int width, final int height) {
		this.surface = new Surface(texture);
		final LoopingVideo player = new LoopingVideo(this.recording, this.surface,
				Math.round(this.place.width()), Math.round(this.place.height()), new LoopingVideo.Listener() {
			@Override
			public void started() {
				post(() -> {
					final LoopingVideo shown = BackdropView.this.player;
					if ((shown != null) && (BackdropView.this.video != null)) {
						BackdropView.this.videoWidth = shown.width();
						BackdropView.this.videoHeight = shown.height();
						fit();
						BackdropView.this.video.animate().alpha(1).setDuration(FADE_MILLIS);
					}
				});
			}

			@Override
			public void failed(final Exception e) {
				Log.w(TAG, "Backdrop " + BackdropView.this.recording.getName() + " cannot play", e);
				post(BackdropView.this::stop);
			}
		});
		this.player = player;
		player.start();
	}

	@Override
	public void onSurfaceTextureSizeChanged(final SurfaceTexture texture, final int width, final int height) {
		fit();
	}

	@Override
	public boolean onSurfaceTextureDestroyed(final SurfaceTexture texture) {
		release();
		return true;
	}

	@Override
	public void onSurfaceTextureUpdated(final SurfaceTexture texture) {
	}

	/** The texture view stretches the picture over itself; this puts it where the first frame stands. */
	private void fit() {
		final TextureView view = this.video;
		if ((view == null) || (this.videoWidth <= 0) || (this.videoHeight <= 0) || (view.getWidth() <= 0)
				|| (view.getHeight() <= 0)) {
			return;
		}
		final Matrix matrix = new Matrix();
		matrix.setScale(this.place.width() / view.getWidth(), this.place.height() / view.getHeight());
		matrix.postTranslate(this.place.left, this.place.top);
		view.setTransform(matrix);
	}

	private void release() {
		if (this.player != null) {
			this.player.cancel();
			this.player = null;
		}
		if (this.surface != null) {
			this.surface.release();
			this.surface = null;
		}
	}
}
