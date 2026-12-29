package com.etheller.warsmash.android;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.etheller.warsmash.launcher.MenuScene;
import com.etheller.warsmash.launcher.WebmAlphaReader;

/**
 * Plays the game's recorded change from one main menu picture to another over the launcher. Android's video player
 * drops the transparency of such a recording, so the colour and the transparency streams are decoded side by side and
 * put together on a surface above the window, which also keeps moving while the page under it is built. The picture
 * underneath is changed while the screen is covered. A tap ends it at once; so does anything that goes wrong.
 */
final class BackdropTransition implements SurfaceHolder.Callback {
	private static final String TAG = "Warsmash";
	private static final long STALL_MILLIS = 2000;
	/** The longest the covering picture is held for the page under it to be drawn. */
	private static final long SWAP_WAIT_MILLIS = 800;

	private final Context context;
	private final File recording;
	private final MenuScene scene;
	private final Runnable swap;
	private final Runnable done;
	private final Handler main = new Handler(Looper.getMainLooper());
	private final FrameLayout overlay;
	private final SurfaceView surface;
	private final CountDownLatch swapped = new CountDownLatch(1);
	private volatile boolean cancelled;
	private boolean swapRun;
	private boolean finished;
	private Thread thread;
	private MediaPlayer sound;

	BackdropTransition(final Context context, final File recording, final MenuScene scene, final Runnable swap,
			final Runnable done) {
		this.context = context;
		this.recording = recording;
		this.scene = scene;
		this.swap = swap;
		this.done = done;
		this.overlay = new FrameLayout(context);
		this.overlay.setClickable(true);
		this.overlay.setOnClickListener(v -> skip());
		this.surface = new SurfaceView(context);
		this.surface.setZOrderOnTop(true);
		this.surface.getHolder().setFormat(PixelFormat.TRANSLUCENT);
		this.surface.getHolder().addCallback(this);
		this.overlay.addView(this.surface, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	void start(final FrameLayout root) {
		root.addView(this.overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** Changes the picture, if not yet done, and takes the recording away. */
	void skip() {
		runSwap();
		finish();
	}

	private void runSwap() {
		if (!this.swapRun) {
			this.swapRun = true;
			this.swap.run();
		}
		this.overlay.post(this.swapped::countDown);
	}

	private void finish() {
		if (this.finished) {
			return;
		}
		this.finished = true;
		this.cancelled = true;
		if (this.sound != null) {
			this.sound.release();
			this.sound = null;
		}
		final ViewGroup parent = (ViewGroup) this.overlay.getParent();
		if (parent != null) {
			parent.removeView(this.overlay);
		}
		this.done.run();
	}

	@Override
	public void surfaceCreated(final SurfaceHolder holder) {
		if (this.thread != null) {
			return;
		}
		final Surface target = holder.getSurface();
		final int width = this.surface.getWidth();
		final int height = this.surface.getHeight();
		this.thread = new Thread(() -> {
			try {
				play(target, width, height);
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "The menu transition cannot play", e);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			this.main.post(this::skip);
		}, "menu-transition");
		this.thread.start();
	}

	@Override
	public void surfaceChanged(final SurfaceHolder holder, final int format, final int width, final int height) {
	}

	@Override
	public void surfaceDestroyed(final SurfaceHolder holder) {
		this.cancelled = true;
		// The surface may not be drawn on after this returns.
		if (this.thread != null) {
			try {
				this.thread.join(500);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
	}

	private void startSound() {
		if (this.scene != MenuScene.FORSAKEN) {
			return;
		}
		this.main.post(() -> {
			if (this.finished) {
				return;
			}
			final MediaPlayer player = new MediaPlayer();
			this.sound = player;
			try {
				player.setDataSource(this.recording.getAbsolutePath());
				player.setOnPreparedListener(prepared -> {
					if (this.sound == prepared) {
						prepared.seekTo(this.scene.startMillis);
						prepared.start();
					}
				});
				player.prepareAsync();
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "No sound for the menu transition", e);
			}
		});
	}

	/** One of the two streams: its decoder and the texture its pictures arrive in. */
	private static final class Stream {
		final Semaphore arrived = new Semaphore(0);
		final float[] matrix = new float[16];
		final int texture;
		final SurfaceTexture frames;
		final Surface surface;
		MediaCodec codec;
		final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
		int held = -1;
		boolean ended;

		Stream(final int texture, final Handler listener) {
			this.texture = texture;
			this.frames = new SurfaceTexture(texture);
			this.frames.setOnFrameAvailableListener(t -> this.arrived.release(), listener);
			this.surface = new Surface(this.frames);
		}

		void open() throws IOException {
			final MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_VP9, 1920, 1080);
			this.codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_VP9);
			this.codec.configure(format, this.surface, null, 0);
			this.codec.start();
		}

		void drain() {
			if ((this.held >= 0) || this.ended) {
				return;
			}
			final int index = this.codec.dequeueOutputBuffer(this.info, 3000);
			if (index >= 0) {
				this.held = index;
				if ((this.info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
					this.ended = true;
					if (this.info.size == 0) {
						this.codec.releaseOutputBuffer(index, false);
						this.held = -1;
					}
				}
			}
		}

		void drop() {
			this.codec.releaseOutputBuffer(this.held, false);
			this.held = -1;
		}

		boolean take() throws InterruptedException {
			this.codec.releaseOutputBuffer(this.held, true);
			this.held = -1;
			if (!this.arrived.tryAcquire(500, TimeUnit.MILLISECONDS)) {
				return false;
			}
			this.frames.updateTexImage();
			this.frames.getTransformMatrix(this.matrix);
			return true;
		}

		void close() {
			if (this.codec != null) {
				this.codec.release();
			}
			this.surface.release();
			this.frames.release();
		}
	}

	private static final String VERTEX = "attribute vec2 position;\n" + "attribute vec2 corner;\n"
			+ "uniform mat4 colorMatrix;\n" + "uniform mat4 alphaMatrix;\n" + "varying vec2 colorAt;\n"
			+ "varying vec2 alphaAt;\n" + "void main() {\n" + "  gl_Position = vec4(position, 0.0, 1.0);\n"
			+ "  colorAt = (colorMatrix * vec4(corner, 0.0, 1.0)).xy;\n"
			+ "  alphaAt = (alphaMatrix * vec4(corner, 0.0, 1.0)).xy;\n" + "}\n";
	private static final String FRAGMENT = "#extension GL_OES_EGL_image_external : require\n"
			+ "precision mediump float;\n" + "uniform samplerExternalOES colorFrames;\n"
			+ "uniform samplerExternalOES alphaFrames;\n" + "varying vec2 colorAt;\n" + "varying vec2 alphaAt;\n"
			+ "void main() {\n" + "  float a = texture2D(alphaFrames, alphaAt).r;\n"
			+ "  gl_FragColor = vec4(texture2D(colorFrames, colorAt).rgb * a, a);\n" + "}\n";

	private void play(final Surface target, final int width, final int height)
			throws IOException, InterruptedException {
		final long began = SystemClock.elapsedRealtime();
		final EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
		EGL14.eglInitialize(display, new int[2], 0, new int[2], 1);
		final EGLConfig[] configs = new EGLConfig[1];
		EGL14.eglChooseConfig(display, new int[] { EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
				EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
				EGL14.EGL_NONE }, 0, configs, 0, 1, new int[1], 0);
		final EGLContext egl = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
				new int[] { EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE }, 0);
		final EGLSurface window = EGL14.eglCreateWindowSurface(display, configs[0], target,
				new int[] { EGL14.EGL_NONE }, 0);
		final HandlerThread listener = new HandlerThread("menu-transition-frames");
		Stream color = null;
		Stream alpha = null;
		try {
			if (!EGL14.eglMakeCurrent(display, window, window, egl)) {
				throw new IOException("No drawing context: " + EGL14.eglGetError());
			}
			listener.start();
			final int[] textures = new int[2];
			GLES20.glGenTextures(2, textures, 0);
			for (final int texture : textures) {
				GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture);
				GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER,
						GLES20.GL_LINEAR);
				GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER,
						GLES20.GL_LINEAR);
				GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S,
						GLES20.GL_CLAMP_TO_EDGE);
				GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T,
						GLES20.GL_CLAMP_TO_EDGE);
			}
			final Handler frames = new Handler(listener.getLooper());
			color = new Stream(textures[0], frames);
			alpha = new Stream(textures[1], frames);
			color.open();
			alpha.open();
			final int program = program();
			draw(display, window, width, height, program, color, alpha);
			try (WebmAlphaReader reader = new WebmAlphaReader(new FileInputStream(this.recording))) {
				decode(reader, display, window, width, height, program, color, alpha, began);
			}
		}
		finally {
			if (color != null) {
				color.close();
			}
			if (alpha != null) {
				alpha.close();
			}
			listener.quitSafely();
			EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
			EGL14.eglDestroySurface(display, window);
			EGL14.eglDestroyContext(display, egl);
		}
	}

	private void decode(final WebmAlphaReader reader, final EGLDisplay display, final EGLSurface window,
			final int width, final int height, final int program, final Stream color, final Stream alpha,
			final long began) throws IOException, InterruptedException {
		WebmAlphaReader.Frame next = reader.next();
		boolean endQueued = false;
		int colorInput = -1;
		int alphaInput = -1;
		long start = 0;
		long progress = SystemClock.elapsedRealtime();
		long last = 0;
		long worst = 0;
		long longest = 0;
		int shown = 0;
		int late = 0;
		boolean asked = false;
		boolean held = false;
		while (!this.cancelled) {
			// Both decoders are fed in step, or not at all.
			if (!endQueued) {
				if (colorInput < 0) {
					colorInput = color.codec.dequeueInputBuffer(0);
				}
				if (alphaInput < 0) {
					alphaInput = alpha.codec.dequeueInputBuffer(0);
				}
				if ((colorInput >= 0) && (alphaInput >= 0)) {
					if (next == null) {
						color.codec.queueInputBuffer(colorInput, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
						alpha.codec.queueInputBuffer(alphaInput, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
						endQueued = true;
					}
					else {
						if (next.alpha == null) {
							throw new IOException("The recording has no transparency");
						}
						queue(color.codec, colorInput, next.color, next.millis);
						queue(alpha.codec, alphaInput, next.alpha, next.millis);
						next = reader.next();
					}
					colorInput = -1;
					alphaInput = -1;
				}
			}
			color.drain();
			alpha.drain();
			if ((color.held < 0) || (alpha.held < 0)) {
				if (color.ended || alpha.ended) {
					break;
				}
				if ((SystemClock.elapsedRealtime() - progress) > STALL_MILLIS) {
					throw new IOException("The video decoders stalled");
				}
				continue;
			}
			progress = SystemClock.elapsedRealtime();
			final long millis = color.info.presentationTimeUs / 1000;
			final long other = alpha.info.presentationTimeUs / 1000;
			if (millis != other) {
				(millis < other ? color : alpha).drop();
				continue;
			}
			if (millis < this.scene.startMillis) {
				color.drop();
				alpha.drop();
				continue;
			}
			if (millis >= this.scene.endMillis) {
				break;
			}
			if (!color.take() || !alpha.take()) {
				throw new IOException("A decoded picture did not arrive");
			}
			long now = SystemClock.elapsedRealtime();
			if (start == 0) {
				start = now - (millis - this.scene.startMillis);
				Log.i(TAG, "Menu transition " + this.scene.key + ": first picture after " + (now - began) + " ms");
				startSound();
			}
			final long due = start + (millis - this.scene.startMillis);
			if ((now - due) > 45) {
				late++;
				continue;
			}
			if (due > now) {
				Thread.sleep(due - now);
			}
			final long drawing = SystemClock.elapsedRealtimeNanos();
			draw(display, window, width, height, program, color, alpha);
			worst = Math.max(worst, (SystemClock.elapsedRealtimeNanos() - drawing) / 1000);
			now = SystemClock.elapsedRealtime();
			if (last != 0) {
				longest = Math.max(longest, now - last);
			}
			last = now;
			shown++;
			if (!asked && (millis >= this.scene.swapMillis)) {
				asked = true;
				this.main.post(this::runSwapUnlessFinished);
			}
			else if (asked && !held) {
				// The screen stays covered until the page under it is drawn.
				held = true;
				final long waiting = SystemClock.elapsedRealtime();
				this.swapped.await(SWAP_WAIT_MILLIS, TimeUnit.MILLISECONDS);
				final long waited = SystemClock.elapsedRealtime() - waiting;
				Log.i(TAG, "Menu transition " + this.scene.key + ": page changed in " + waited + " ms");
				start += waited;
				last = 0;
			}
		}
		if (shown > 1) {
			Log.i(TAG, String.format(Locale.ROOT,
					"Menu transition %s: %d pictures, %d skipped as late, longest interval %d ms, longest draw %.1f ms",
					this.scene.key, shown, late, longest, worst / 1000f));
		}
	}

	private void runSwapUnlessFinished() {
		if (!this.finished) {
			runSwap();
		}
	}

	private static void queue(final MediaCodec codec, final int index, final byte[] frame, final long millis) {
		final ByteBuffer buffer = codec.getInputBuffer(index);
		buffer.clear();
		buffer.put(frame);
		codec.queueInputBuffer(index, 0, frame.length, millis * 1000, 0);
	}

	private static int program() throws IOException {
		final int program = GLES20.glCreateProgram();
		final int[] types = { GLES20.GL_VERTEX_SHADER, GLES20.GL_FRAGMENT_SHADER };
		final String[] sources = { VERTEX, FRAGMENT };
		for (int i = 0; i < 2; i++) {
			final int shader = GLES20.glCreateShader(types[i]);
			GLES20.glShaderSource(shader, sources[i]);
			GLES20.glCompileShader(shader);
			GLES20.glAttachShader(program, shader);
			GLES20.glDeleteShader(shader);
		}
		GLES20.glBindAttribLocation(program, 0, "position");
		GLES20.glBindAttribLocation(program, 1, "corner");
		GLES20.glLinkProgram(program);
		final int[] linked = new int[1];
		GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
		if (linked[0] == 0) {
			throw new IOException("Shader: " + GLES20.glGetProgramInfoLog(program));
		}
		return program;
	}

	/** The pictures cover the whole screen, cut at the sides of a narrower one; before the first, nothing shows. */
	private static void draw(final EGLDisplay display, final EGLSurface window, final int width, final int height,
			final int program, final Stream color, final Stream alpha) {
		GLES20.glViewport(0, 0, width, height);
		GLES20.glClearColor(0, 0, 0, 0);
		GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
		if (color.frames.getTimestamp() != 0) {
			final float cover = (16f / 9f) / (width / (float) height);
			final float x = Math.max(1, cover);
			final float y = Math.max(1, 1 / cover);
			GLES20.glUseProgram(program);
			final FloatBuffer quad = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
			quad.put(new float[] { -x, -y, 0, 0, x, -y, 1, 0, -x, y, 0, 1, x, y, 1, 1 });
			quad.position(0);
			GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 16, quad);
			GLES20.glEnableVertexAttribArray(0);
			quad.position(2);
			GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 16, quad);
			GLES20.glEnableVertexAttribArray(1);
			GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
			GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, color.texture);
			GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
			GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, alpha.texture);
			GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "colorFrames"), 0);
			GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "alphaFrames"), 1);
			GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "colorMatrix"), 1, false, color.matrix, 0);
			GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "alphaMatrix"), 1, false, alpha.matrix, 0);
			GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
		}
		EGL14.eglSwapBuffers(display, window);
	}
}
