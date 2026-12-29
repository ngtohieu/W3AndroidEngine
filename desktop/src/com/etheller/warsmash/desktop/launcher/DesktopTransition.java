package com.etheller.warsmash.desktop.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

import org.bytedeco.ffmpeg.avcodec.AVCodec;
import org.bytedeco.ffmpeg.avcodec.AVCodecContext;
import org.bytedeco.ffmpeg.avcodec.AVPacket;
import org.bytedeco.ffmpeg.avformat.AVFormatContext;
import org.bytedeco.ffmpeg.avutil.AVDictionary;
import org.bytedeco.ffmpeg.avutil.AVFrame;
import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avformat;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.ffmpeg.global.swscale;
import org.bytedeco.ffmpeg.swscale.SwsContext;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.javacpp.IntPointer;
import org.bytedeco.javacpp.PointerPointer;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.MenuScene;

/**
 * The game's recorded change from one main menu picture to another, drawn over the launcher. The transparency of the
 * recording is a second stream that only libvpx reads, which puts both into one picture with an alpha channel. The
 * picture underneath is changed while the screen is covered.
 */
final class DesktopTransition implements Runnable {
	private static final class Picture {
		final long millis;
		final ByteBuffer pixels;

		Picture(final long millis, final ByteBuffer pixels) {
			this.millis = millis;
			this.pixels = pixels;
		}
	}

	private static final Picture END = new Picture(-1, null);
	private static final int WIDTH = 1280;
	private static final int HEIGHT = 720;
	/** A recording that gives no picture for this long is given up. */
	private static final long STALL_MILLIS = 3000;

	private final DataSource data;
	private final String path;
	private final MenuScene scene;
	private final Runnable swap;
	private final BlockingQueue<Picture> ready = new ArrayBlockingQueue<>(8);
	private final Thread thread;
	private volatile boolean cancelled;
	private final long asked = TimeUtils.millis();
	private long startedAt = -1;
	private boolean swapped;
	private Picture next;
	private Texture texture;
	private Pixmap pixmap;

	DesktopTransition(final DataSource data, final String path, final MenuScene scene, final Runnable swap) {
		this.data = data;
		this.path = path;
		this.scene = scene;
		this.swap = swap;
		this.thread = new Thread(this, "LauncherTransition");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	/** Changes the picture, if not yet done. */
	void skip() {
		if (!this.swapped) {
			this.swapped = true;
			this.swap.run();
		}
	}

	/** Draws the picture due now over the whole window; true once nothing more is to be shown. */
	boolean draw(final SpriteBatch batch, final float width, final float height) {
		final long now = TimeUtils.millis();
		if (this.next == null) {
			this.next = this.ready.poll();
		}
		Picture due = null;
		while ((this.next != null) && (this.next != END)) {
			if (this.startedAt < 0) {
				this.startedAt = now - (this.next.millis - this.scene.startMillis);
			}
			if ((this.startedAt + (this.next.millis - this.scene.startMillis)) > now) {
				break;
			}
			due = this.next;
			this.next = this.ready.poll();
			if (due.millis >= this.scene.swapMillis) {
				break;
			}
		}
		if (due != null) {
			upload(due);
		}
		if (this.texture != null) {
			// The recording covers the window, cut at the sides of a narrower one.
			final float scale = Math.max(width / WIDTH, height / HEIGHT);
			batch.draw(this.texture, (width - (WIDTH * scale)) / 2, (height - (HEIGHT * scale)) / 2, WIDTH * scale,
					HEIGHT * scale);
		}
		// Changed only after a covering picture is on screen; the page is rebuilt under it on the next frame.
		if ((due != null) && (due.millis >= this.scene.swapMillis)) {
			skip();
		}
		final boolean stalled = (this.startedAt < 0) && ((now - this.asked) > STALL_MILLIS);
		if ((this.next == END) || stalled) {
			skip();
			return true;
		}
		return false;
	}

	private void upload(final Picture picture) {
		if (this.pixmap == null) {
			this.pixmap = new Pixmap(WIDTH, HEIGHT, Pixmap.Format.RGBA8888);
			this.pixmap.setBlending(Pixmap.Blending.None);
		}
		final ByteBuffer pixels = this.pixmap.getPixels();
		pixels.clear();
		pixels.put(picture.pixels.duplicate());
		pixels.flip();
		if (this.texture == null) {
			this.texture = new Texture(this.pixmap);
			this.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		}
		else {
			this.texture.draw(this.pixmap, 0, 0);
		}
	}

	/** Stops the decoding and lets go of the picture; on the render thread. */
	void close() {
		this.cancelled = true;
		this.thread.interrupt();
		if (this.texture != null) {
			this.texture.dispose();
			this.texture = null;
		}
		if (this.pixmap != null) {
			this.pixmap.dispose();
			this.pixmap = null;
		}
		this.ready.clear();
	}

	@Override
	public void run() {
		try {
			try {
				decode();
			}
			catch (final IOException | RuntimeException | LinkageError e) {
				if (!this.cancelled) {
					LauncherLog.w("The menu transition cannot play", e);
				}
			}
			this.ready.put(END);
		}
		catch (final InterruptedException e) {
			// closed
		}
	}

	private void decode() throws IOException, InterruptedException {
		File file = this.data.getFile(this.path);
		File copy = null;
		if ((file == null) || !file.isFile()) {
			copy = File.createTempFile("transition", ".webm");
			copy.deleteOnExit();
			try (InputStream in = this.data.getResourceAsStream(this.path)) {
				if (in == null) {
					throw new IOException("No " + this.path);
				}
				Files.copy(in, copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			file = copy;
		}
		final AVFormatContext format = new AVFormatContext(null);
		if (avformat.avformat_open_input(format, file.getAbsolutePath(), null, null) < 0) {
			throw new IOException("Unable to open " + this.path);
		}
		final AVPacket packet = avcodec.av_packet_alloc();
		final AVFrame frame = avutil.av_frame_alloc();
		AVCodecContext context = null;
		SwsContext scaler = null;
		final BytePointer rgba = new BytePointer(avutil.av_malloc((long) WIDTH * HEIGHT * 4));
		try {
			if (avformat.avformat_find_stream_info(format, (PointerPointer<?>) null) < 0) {
				throw new IOException("Unable to read " + this.path);
			}
			final int stream = avformat.av_find_best_stream(format, avutil.AVMEDIA_TYPE_VIDEO, -1, -1, (AVCodec) null,
					0);
			final AVCodec codec = avcodec.avcodec_find_decoder_by_name("libvpx-vp9");
			if ((stream < 0) || (codec == null)) {
				throw new IOException("No decoder for " + this.path);
			}
			context = avcodec.avcodec_alloc_context3(codec);
			avcodec.avcodec_parameters_to_context(context, format.streams(stream).codecpar());
			context.thread_count(2);
			if (avcodec.avcodec_open2(context, codec, (AVDictionary) null) < 0) {
				throw new IOException("Unable to decode " + this.path);
			}
			final double seconds = avutil.av_q2d(format.streams(stream).time_base());
			final PointerPointer<BytePointer> target = new PointerPointer<BytePointer>(4).put(0, rgba);
			final IntPointer stride = new IntPointer(4).put(0, WIDTH * 4);
			boolean end = false;
			while (!this.cancelled && !end) {
				end = avformat.av_read_frame(format, packet) < 0;
				if (end) {
					avcodec.avcodec_send_packet(context, null);
				}
				else {
					if (packet.stream_index() == stream) {
						avcodec.avcodec_send_packet(context, packet);
					}
					avcodec.av_packet_unref(packet);
				}
				while (!this.cancelled && (avcodec.avcodec_receive_frame(context, frame) >= 0)) {
					final long millis = Math.round(frame.pts() * seconds * 1000);
					if (millis < this.scene.startMillis) {
						continue;
					}
					if (millis >= this.scene.endMillis) {
						return;
					}
					scaler = swscale.sws_getCachedContext(scaler, frame.width(), frame.height(), frame.format(), WIDTH,
							HEIGHT, avutil.AV_PIX_FMT_RGBA, swscale.SWS_BILINEAR, null, null, (DoublePointer) null);
					swscale.sws_scale(scaler, frame.data(), frame.linesize(), 0, frame.height(), target, stride);
					final ByteBuffer pixels = ByteBuffer.allocate(WIDTH * HEIGHT * 4);
					rgba.position(0).limit(pixels.capacity());
					pixels.put(rgba.asByteBuffer()).flip();
					this.ready.put(new Picture(millis, pixels));
				}
			}
		}
		finally {
			if (scaler != null) {
				swscale.sws_freeContext(scaler);
			}
			if (context != null) {
				avcodec.avcodec_free_context(context);
			}
			avutil.av_free(rgba);
			avutil.av_frame_free(frame);
			avcodec.av_packet_free(packet);
			avformat.avformat_close_input(format);
			if (copy != null) {
				copy.delete();
			}
		}
	}
}
