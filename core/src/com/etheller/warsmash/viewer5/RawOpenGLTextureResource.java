package com.etheller.warsmash.viewer5;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.UploadStaging;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.handlers.ResourceHandler;
import com.etheller.warsmash.viewer5.handlers.blp.BlpDecoder;
import com.etheller.warsmash.viewer5.handlers.blp.CompressedMips;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;
import com.etheller.warsmash.viewer5.handlers.blp.MipLevels;

/**
 * Similar to GdxTextureResource, but now I'm probably replacing use of that one
 * with this one. I'm trying to fight the system here and avoid porting
 * Ghostwolf's BLP parser to java, and just use the Java BLP parser that I
 * already had, but the libraries are not playing nicely with each other, so
 * this class is written to be a lower level solution (OpenGL calls instead of
 * LibGDX api) that will work.
 *
 * My theory is that because doing it THIS way works on Retera Model Studio,
 * therefore it should work here as well.
 */
public abstract class RawOpenGLTextureResource extends Texture {
	private static final int BYTES_PER_PIXEL = 4;
	private final int target;
	protected int handle;
	private int width;
	private int height;
	private int wrapS = GL20.GL_CLAMP_TO_EDGE;
	private int wrapT = GL20.GL_CLAMP_TO_EDGE;
	private int appliedWrapS = -1;
	private int appliedWrapT = -1;
	private final int magFilter = GL20.GL_LINEAR;
	private final int minFilter = GL20.GL_LINEAR;
	private ByteBuffer data;
	private long uploadedBytes;
	private boolean disposed;
	/** The viewer's frame this texture was last drawn in, or uploaded in. */
	private int lastUsedFrame;
	/** Let go to keep the viewer's textures in their budget; read again when it is drawn next. */
	private boolean evicted;
	/** Its GL texture is drawn by something that holds the handle itself, so it is never let go. */
	private boolean handleShared;
	/** Read again after being let go and not uploaded yet. */
	private boolean reloading;
	/** A small level kept while the texture is let go, so that it is drawn blurred instead of not at all. */
	private byte[] stub;
	private int stubFormat;
	private int stubWidth;
	private int stubHeight;
	private boolean stubSrgb;
	/** Textures this small give nothing back when let go. */
	private static final int STUB_SIZE = 32;
	/** Frames before a texture whose reading again failed is read again, doubled up to this many times. */
	private static final int RELOAD_RETRY_FIRST_FRAMES = 60;
	private static final int RELOAD_RETRY_DOUBLINGS = 5;
	/** Readings again that failed in a row, and the frame from which the next may start. */
	private int failedReloads;
	private int reloadAtFrame;
	/** The most bytes of a large texture uploaded at once while others wait. */
	private static final int UPLOAD_STEP_BYTES = 1 << 20;
	/** The upload of a large texture from the queue, until the queue has seen its end. */
	private SteppedUpload upload;

	public RawOpenGLTextureResource(final ModelViewer viewer, final String extension, final PathSolver pathSolver,
			final String fetchUrl, final ResourceHandler handler) {
		super(viewer, extension, pathSolver, fetchUrl, handler);
		final GL20 gl = this.viewer.gl;
		this.handle = gl.glGenTexture();
		this.target = GL20.GL_TEXTURE_2D;
		DrawState.forgetTextures();
		gl.glBindTexture(this.target, this.handle);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, this.minFilter);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, this.magFilter);
	}

	@Override
	public void loadData(final InputStream src, final Object options) {
		if (src == null) {
			// a texture without levels is read as black: whoever draws it takes what is neutral there instead
			setFallback(true);
		}
		super.loadData(src, options);
	}

	@Override
	public void dispose() {
		this.disposed = true;
		if (this.upload != null) {
			this.upload.abandon();
		}
		this.viewer.gl.glDeleteTexture(this.handle);
		this.viewer.addTextureBytes(-this.uploadedBytes);
		this.uploadedBytes = 0;
	}

	@Override
	protected void error(final Exception e) {
		if (this.reloading) {
			// decoded before it was let go: the file is good, and the stand-in would stay for the rest of the game
			Log.error("Texture could not be decoded again: " + this.fetchUrl, e);
			reloadFailed();
			return;
		}
		if (ranOutOfMemory(e) && !this.disposed && !isShadowTexture()) {
			Log.error("Texture is read again later: " + this.fetchUrl, e);
			standInUntilReadAgain();
			return;
		}
		recordDecodeFailure(this.fetchUrl, e);
		Log.error("Texture could not be decoded: " + this.fetchUrl, e);
		showFallback();
	}

	/** Whether the memory gave out, which says nothing against the file. */
	static boolean ranOutOfMemory(final Throwable e) {
		for (Throwable cause = e; cause != null; cause = cause.getCause()) {
			if (cause instanceof OutOfMemoryError) {
				return true;
			}
		}
		return false;
	}

	/** Nothing was decoded for want of memory: one neutral pixel is drawn until the texture is read again. */
	private void standInUntilReadAgain() {
		update(1, 1, TextureFallback.neutral(TextureFallback.kindOf(this.fetchUrl)), false);
		setFallback(true);
		this.ok = true;
		reloadFailed();
	}

	/** Whether something can be drawn in place of the texture while it is let go. */
	private boolean hasStandIn() {
		return (this.stub != null) || isFallback();
	}

	/** The other format of the same texture, else the neutral value of its kind, in place of the empty texture a failed decode leaves. */
	private void showFallback() {
		if (this.disposed || isShadowTexture()) {
			return;
		}
		try {
			final MipLevels other = TextureFallback.alternate(this.viewer.dataSource, this.fetchUrl,
					this.viewer.getTextureSizeRule());
			if (other != null) {
				update(other, false);
			}
			else {
				update(1, 1, TextureFallback.neutral(TextureFallback.kindOf(this.fetchUrl)), false);
				setFallback(true);
			}
			this.ok = true;
		}
		catch (final RuntimeException e) {
			Log.error("Texture fallback failed: " + this.fetchUrl, e);
		}
	}

	/** The file is there but could not be read as an image, which the missing file report does not cover. */
	static void recordDecodeFailure(final String fetchUrl, final Exception e) {
		DataErrors.record(DataErrors.BAD_TEXTURE, fetchUrl + " (" + e + ")");
	}

	/** Records that a texture was left empty without an exception to show for it. */
	protected final void reportUnreadable(final String reason) {
		DataErrors.report(DataErrors.BAD_TEXTURE, this.fetchUrl + " (" + reason + ")",
				"Texture left empty: " + this.fetchUrl + " (" + reason + ")");
		showFallback();
	}

	protected final boolean isDisposed() {
		return this.disposed;
	}

	@Override
	public void bind(final int unit) {
		this.viewer.webGL.bindTexture(this, unit);
	}

	@Override
	public void markDrawn() {
		this.lastUsedFrame = this.viewer.frame;
		if (this.evicted && ((this.failedReloads == 0) || ((this.viewer.frame - this.reloadAtFrame) >= 0))) {
			this.evicted = false;
			this.reloading = true;
			this.viewer.reloadTexture(this);
			if (hasStandIn()) {
				// until the levels arrive the stub is drawn, not nothing
				setPending(false);
			}
		}
	}

	final int getLastUsedFrame() {
		return this.lastUsedFrame;
	}

	/** Whether the texture can be let go now: loaded, with nothing else holding its pixels or its GL handle. */
	final boolean isEvictable() {
		return !this.disposed && !this.evicted && !this.reloading && !this.handleShared && this.ok && !isPending()
				&& (this.width > STUB_SIZE || this.height > STUB_SIZE) && (this.uploadedBytes > 0) && (this.data == null) && (this.fetchUrl != null)
				&& !this.fetchUrl.isEmpty() && !isShadowTexture();
	}

	/** Gives the texture's GPU memory back; it is read again when it is drawn next. */
	final void evict() {
		final GL20 gl = this.viewer.gl;
		gl.glDeleteTexture(this.handle);
		this.handle = gl.glGenTexture();
		DrawState.forgetTextures();
		gl.glBindTexture(this.target, this.handle);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, this.minFilter);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, this.magFilter);
		this.appliedWrapS = -1;
		this.appliedWrapT = -1;
		if (this.stub != null) {
			final ByteBuffer blocks = ByteBuffer.allocateDirect(this.stub.length).order(ByteOrder.nativeOrder());
			blocks.put(this.stub).flip();
			if (this.stubFormat != 0) {
				gl.glCompressedTexImage2D(GL20.GL_TEXTURE_2D, 0, this.stubFormat, this.stubWidth, this.stubHeight, 0,
						blocks.remaining(), blocks);
			}
			else {
				gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, this.stubSrgb ? GL30.GL_SRGB8_ALPHA8 : GL30.GL_RGBA8,
						this.stubWidth, this.stubHeight, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, blocks);
			}
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
			countUpload(this.stub.length);
		}
		else {
			countUpload(0);
			setPending(true);
		}
		this.evicted = true;
	}

	final boolean isEvicted() {
		return this.evicted;
	}

	/**
	 * Whether a texture asked for again is back: its levels are uploaded, or its reading failed and it stays as it was
	 * drawn while let go until it is read again later.
	 */
	final boolean isBack() {
		return this.disposed || (!this.evicted && !this.reloading) || (this.failedReloads > 0);
	}

	/** Reads a texture that was let go again now, in place of when it is drawn next. */
	final void restore() {
		restore(false);
	}

	/**
	 * @param defer whether the levels are read on helper threads, the stand-in being drawn until they arrive, as when
	 *              the texture is drawn next
	 */
	final void restore(final boolean defer) {
		this.evicted = false;
		this.reloading = true;
		this.lastUsedFrame = this.viewer.frame;
		this.viewer.reloadTexture(this, defer);
		// Letting go without a kept stub marked the texture pending, which only a queued load clears; one read at once is
		// ready now and is not left drawn as nothing.
		if ((!this.reloading && !this.evicted) || (defer && hasStandIn())) {
			setPending(false);
		}
	}

	/** Keeps the largest level of at most {@link #STUB_SIZE} pixels to draw while the texture is let go. */
	private void keepStub(final int format, final int levelWidth, final int levelHeight,
			final ByteBuffer pixels, final boolean sRGBFix) {
		final ByteBuffer copy = pixels.duplicate();
		if (format == 0) {
			copy.limit(Math.min(copy.limit(), copy.position() + (levelWidth * levelHeight * BYTES_PER_PIXEL)));
		}
		final byte[] bytes = new byte[copy.remaining()];
		copy.get(bytes);
		this.stub = bytes;
		this.stubFormat = format;
		this.stubWidth = levelWidth;
		this.stubHeight = levelHeight;
		this.stubSrgb = sRGBFix;
	}

	/**
	 * The file of a texture that was let go could not be read or decoded again: it was good before, so the memory or
	 * the storage failed it. It stays let go, drawn as then, and is read again when drawn after a while, longer after
	 * each failed reading.
	 */
	final void reloadFailed() {
		if (this.failedReloads == 0) {
			DataErrors.record(DataErrors.BAD_TEXTURE, this.fetchUrl + " (could not be read again)");
		}
		this.reloading = false;
		this.evicted = true;
		final int doublings = Math.min(this.failedReloads++, RELOAD_RETRY_DOUBLINGS);
		this.reloadAtFrame = this.viewer.frame + (RELOAD_RETRY_FIRST_FRAMES << doublings);
		setPending(!hasStandIn());
	}

	@Override
	public void internalBind() {
		this.viewer.gl.glBindTexture(this.target, this.handle);
		// A texture keeps its wrap modes, and setting them again makes some drivers rebuild the texture's state.
		if (this.appliedWrapS != this.wrapS) {
			this.viewer.gl.glTexParameteri(this.target, GL20.GL_TEXTURE_WRAP_S, this.wrapS);
			this.appliedWrapS = this.wrapS;
		}
		if (this.appliedWrapT != this.wrapT) {
			this.viewer.gl.glTexParameteri(this.target, GL20.GL_TEXTURE_WRAP_T, this.wrapT);
			this.appliedWrapT = this.wrapT;
		}
	}

	@Override
	public int getWidth() {
		return this.width;
	}

	@Override
	public int getHeight() {
		return this.height;
	}

	@Override
	public int getGlTarget() {
		return this.target;
	}

	@Override
	public int getGlHandle() {
		if (this.upload != null) {
			// the handle is taken for good, so it has to be the one the upload ends with
			while (!this.upload.over) {
				this.upload.next();
			}
		}
		this.handleShared = true;
		if (this.evicted) {
			// let go before anything held the handle: who binds it itself never says that it draws the texture
			markDrawn();
		}
		return this.handle;
	}

	@Override
	public void setWrapS(final boolean wrapS) {
		this.wrapS = wrapS ? GL20.GL_REPEAT : GL20.GL_CLAMP_TO_EDGE;
		final GL20 gl = this.viewer.gl;
	}

	@Override
	public void setWrapT(final boolean wrapT) {
		this.wrapT = wrapT ? GL20.GL_REPEAT : GL20.GL_CLAMP_TO_EDGE;
		final GL20 gl = this.viewer.gl;
	}

	public void update(final BufferedImage image, final boolean sRGBFix) {
		final int imageWidth = image.getWidth();
		final int imageHeight = image.getHeight();
		final int[] pixels = new int[imageWidth * imageHeight];
		image.getRGB(0, 0, imageWidth, imageHeight, pixels, 0, imageWidth);

		final ByteBuffer buffer = ByteBuffer.allocateDirect(imageWidth * imageHeight * BYTES_PER_PIXEL)
				.order(ByteOrder.nativeOrder());
		// 4
		// for
		// RGBA,
		// 3
		// for
		// RGB

		for (int y = 0; y < imageHeight; y++) {
			for (int x = 0; x < imageWidth; x++) {
				final int pixel = pixels[(y * imageWidth) + x];
				buffer.put((byte) ((pixel >> 16) & 0xFF)); // Red component
				buffer.put((byte) ((pixel >> 8) & 0xFF)); // Green component
				buffer.put((byte) (pixel & 0xFF)); // Blue component
				buffer.put((byte) ((pixel >> 24) & 0xFF)); // Alpha component.
				// Only for RGBA
			}
		}

		buffer.flip();
		update(imageWidth, imageHeight, buffer, sRGBFix);
	}

	public void update(final ArgbImage image, final boolean sRGBFix) {
		final int imageWidth = image.getWidth();
		final int imageHeight = image.getHeight();
		final ByteBuffer buffer = ByteBuffer.allocateDirect(imageWidth * imageHeight * BYTES_PER_PIXEL)
				.order(ByteOrder.nativeOrder());
		for (int y = 0; y < imageHeight; y++) {
			for (int x = 0; x < imageWidth; x++) {
				final int pixel = image.getRGB(x, y);
				buffer.put((byte) ((pixel >> 16) & 0xFF));
				buffer.put((byte) ((pixel >> 8) & 0xFF));
				buffer.put((byte) (pixel & 0xFF));
				buffer.put((byte) ((pixel >> 24) & 0xFF));
			}
		}
		buffer.flip();
		update(imageWidth, imageHeight, buffer, sRGBFix);
	}

	/**
	 * @param rgba direct buffer of imageWidth * imageHeight RGBA pixels
	 */
	public void update(final int imageWidth, final int imageHeight, final ByteBuffer rgba, final boolean sRGBFix) {
		final GL20 gl = this.viewer.gl;
		final ByteBuffer buffer = rgba;
		// Only the terrain's building shadows read pixels back. Every other texture kept its pixels on the Java heap,
		// where Android counts direct buffers too, and a game with the menu behind it ran out of heap on phones.
		this.data = keepsPixels() ? buffer : null;

		DrawState.forgetTextures();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.handle);

		gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, sRGBFix ? GL30.GL_SRGB8_ALPHA8 : GL30.GL_RGBA8, imageWidth, imageHeight,
				0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, buffer);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, this.minFilter);

		this.width = imageWidth;
		this.height = imageHeight;
		countUpload((long) imageWidth * imageHeight * BYTES_PER_PIXEL);
		if (this.viewer.keepsTextureStandIns() && (Math.max(imageWidth, imageHeight) > STUB_SIZE)) {
			keepSampledStub(imageWidth, imageHeight, buffer, sRGBFix);
		}
	}

	/** The most of a file its size is read from: the header of a BLP1, the longest there is. */
	private static final int SIZE_HEADER_BYTES = 156;

	/**
	 * Where nothing is drawn (see {@link ModelViewer#setTextureSizesOnly}) takes the size the texture would have from
	 * the start of its file, and leaves the picture alone.
	 *
	 * @return the file as it was given when its picture is needed, null when the texture is done with
	 */
	protected final InputStream readSizeOnly(final InputStream src) throws IOException {
		if (!this.viewer.isTextureSizesOnly() || keepsPixels()) {
			return src;
		}
		final byte[] header = new byte[SIZE_HEADER_BYTES];
		int length = 0;
		try {
			for (int read; (length < header.length)
					&& ((read = src.read(header, length, header.length - length)) >= 0);) {
				length += read;
			}
		}
		catch (final IOException e) {
			src.close();
			throw e;
		}
		final ByteBuffer start = ByteBuffer.wrap(header, 0, length);
		final int[] size = DdsDecoder.isDds(start) ? DdsDecoder.sizeOf(start, this.viewer.getTextureSizeRule())
				: BlpDecoder.isBlp(start) ? BlpDecoder.sizeOf(start, this.viewer.getTextureSizeRule()) : null;
		if (size == null) {
			return new SequenceInputStream(new ByteArrayInputStream(header, 0, length), src);
		}
		src.close();
		this.width = size[0];
		this.height = size[1];
		countUpload(0);
		return null;
	}

	/** A small picture of a texture that brings no smaller levels: one pixel of every so many. */
	private void keepSampledStub(final int imageWidth, final int imageHeight, final ByteBuffer rgba,
			final boolean sRGBFix) {
		final int step = ((Math.max(imageWidth, imageHeight) + STUB_SIZE) - 1) / STUB_SIZE;
		final int stubWidth = Math.max(1, imageWidth / step);
		final int stubHeight = Math.max(1, imageHeight / step);
		final ByteBuffer pixels = ByteBuffer.allocate(stubWidth * stubHeight * BYTES_PER_PIXEL).order(rgba.order());
		for (int y = 0; y < stubHeight; y++) {
			for (int x = 0; x < stubWidth; x++) {
				pixels.putInt(rgba.getInt(rgba.position() + (((y * step * imageWidth) + (x * step)) * BYTES_PER_PIXEL)));
			}
		}
		pixels.flip();
		keepStub(0, stubWidth, stubHeight, pixels, sRGBFix);
	}

	/**
	 * Uploads decoded mip levels, the largest first. The game's textures carry their own smaller levels, which are used
	 * as they are; a chain that stops before one pixel ends the texture's levels there.
	 */
	public void update(final MipLevels levels, final boolean sRGBFix) {
		final boolean keepsPixels = keepsPixels();
		if (levels.count() <= 1) {
			try {
				update(levels.getWidth(0), levels.getHeight(0),
						keepsPixels ? levels.getRgba(0) : levels.getRgbaForUpload(0), sRGBFix);
			}
			finally {
				finishUpload(levels, keepsPixels);
			}
			return;
		}
		final GL20 gl = this.viewer.gl;
		this.data = keepsPixels ? levels.getRgba(0) : null;
		DrawState.forgetTextures();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.handle);
		try {
			for (int level = 0; level < levels.count(); level++) {
				gl.glTexImage2D(GL20.GL_TEXTURE_2D, level, sRGBFix ? GL30.GL_SRGB8_ALPHA8 : GL30.GL_RGBA8,
						levels.getWidth(level), levels.getHeight(level), 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE,
						keepsPixels ? levels.getRgba(level) : levels.getRgbaForUpload(level));
				UploadStaging.done();
			}
			if (this.viewer.keepsTextureStandIns()) {
				for (int level = 0; level < levels.count(); level++) {
					if (Math.max(levels.getWidth(level), levels.getHeight(level)) <= STUB_SIZE) {
						keepStub(0, levels.getWidth(level), levels.getHeight(level),
								keepsPixels ? levels.getRgba(level) : levels.getRgbaForUpload(level), sRGBFix);
						break;
					}
				}
			}
		}
		finally {
			finishUpload(levels, keepsPixels);
		}
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, levels.count() - 1);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
		this.width = levels.getWidth(0);
		this.height = levels.getHeight(0);
		countUpload(levels.byteCount());
	}

	/**
	 * Uploads levels that are already in a block format the GPU reads, the largest first. The colors are the
	 * non sRGB ones, as the plain RGBA levels of the game's textures are.
	 */
	public void update(final CompressedMips levels) {
		final GL20 gl = this.viewer.gl;
		this.data = null;
		DrawState.forgetTextures();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.handle);
		try {
			boolean stubKept = !this.viewer.keepsTextureStandIns();
			for (int level = 0; level < levels.count(); level++) {
				final ByteBuffer view = levels.getView(level);
				final ByteBuffer blocks = view != null ? view : UploadStaging.of(levels.getBlocks(level));
				gl.glCompressedTexImage2D(GL20.GL_TEXTURE_2D, level, levels.getFormat(), levels.getWidth(level),
						levels.getHeight(level), 0, blocks.remaining(), blocks);
				if (!stubKept && (Math.max(levels.getWidth(level), levels.getHeight(level)) <= STUB_SIZE)) {
					keepStub(levels.getFormat(), levels.getWidth(level), levels.getHeight(level), blocks, false);
					stubKept = true;
				}
				UploadStaging.done();
			}
		}
		finally {
			levels.free();
		}
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, levels.count() - 1);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER,
				levels.count() > 1 ? GL20.GL_LINEAR_MIPMAP_LINEAR : this.minFilter);
		this.width = levels.getWidth(0);
		this.height = levels.getHeight(0);
		countUpload(levels.byteCount());
	}

	protected final boolean isUploading() {
		return this.upload != null;
	}

	/**
	 * Takes on the upload of a texture that is large enough to hold a frame up, to be done by {@link #uploadNext()} in
	 * parts. Until its end the texture is drawn as before: as nothing when it is pending, else from its stand-in.
	 *
	 * @param levels decoded levels, or null for blocks
	 * @return false when it is to be uploaded at once
	 */
	protected final boolean startUpload(final MipLevels levels, final CompressedMips blocks) {
		final int count = levels != null ? levels.count() : blocks != null ? blocks.count() : 0;
		if (this.disposed || this.handleShared || (count <= 1)
				|| ((levels != null ? levels.byteCount() : blocks.byteCount()) <= UPLOAD_STEP_BYTES)) {
			return false;
		}
		this.upload = new SteppedUpload(levels, blocks);
		return true;
	}

	/** @return whether the upload is over */
	protected final boolean uploadNext() {
		if (!this.upload.over) {
			this.upload.next();
		}
		if (this.upload.over) {
			this.upload = null;
			return true;
		}
		return false;
	}

	/** {@link #update(MipLevels, boolean)} or {@link #update(CompressedMips)}, a part at a time. */
	private final class SteppedUpload {
		private final MipLevels levels;
		private final CompressedMips blocks;
		/** The texture the levels go to: a new one while the old one is drawn. */
		private final int into;
		private int level;
		private int row;
		private boolean over;

		private SteppedUpload(final MipLevels levels, final CompressedMips blocks) {
			this.levels = levels;
			this.blocks = blocks;
			if (isPending()) {
				this.into = RawOpenGLTextureResource.this.handle;
			}
			else {
				final GL20 gl = RawOpenGLTextureResource.this.viewer.gl;
				this.into = gl.glGenTexture();
				DrawState.forgetTextures();
				gl.glBindTexture(GL20.GL_TEXTURE_2D, this.into);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER,
						RawOpenGLTextureResource.this.magFilter);
			}
		}

		private void next() {
			DrawState.forgetTextures();
			RawOpenGLTextureResource.this.viewer.gl.glBindTexture(GL20.GL_TEXTURE_2D, this.into);
			if ((this.level == 0) && (this.row == 0)) {
				// told first, a driver makes room for all levels at once and need not move the largest for the others
				final GL20 gl = RawOpenGLTextureResource.this.viewer.gl;
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, count() - 1);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
			}
			boolean uploaded = false;
			try {
				if (this.levels != null) {
					uploadRows();
				}
				else {
					uploadBlocks();
				}
				uploaded = true;
			}
			catch (final RuntimeException e) {
				abandon();
				setPending(false);
				error(e);
			}
			finally {
				UploadStaging.done();
				if (!uploaded && !this.over) {
					abandon();
				}
			}
			if (uploaded && (this.level >= count())) {
				finish();
			}
		}

		private int count() {
			return this.levels != null ? this.levels.count() : this.blocks.count();
		}

		private void uploadRows() {
			final GL20 gl = RawOpenGLTextureResource.this.viewer.gl;
			int left = UPLOAD_STEP_BYTES;
			while ((left > 0) && (this.level < this.levels.count())) {
				final int levelWidth = this.levels.getWidth(this.level);
				final int levelHeight = this.levels.getHeight(this.level);
				final int rowBytes = levelWidth * BYTES_PER_PIXEL;
				final int rows = Math.min(levelHeight - this.row, Math.max(1, left / rowBytes));
				if (rows == levelHeight) {
					gl.glTexImage2D(GL20.GL_TEXTURE_2D, this.level, GL30.GL_RGBA8, levelWidth, levelHeight, 0,
							GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, this.levels.getRgbaForUpload(this.level));
				}
				else {
					if (this.row == 0) {
						gl.glTexImage2D(GL20.GL_TEXTURE_2D, this.level, GL30.GL_RGBA8, levelWidth, levelHeight, 0,
								GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, null);
					}
					gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, this.level, 0, this.row, levelWidth, rows, GL20.GL_RGBA,
							GL20.GL_UNSIGNED_BYTE, this.levels.getRowsForUpload(this.level, this.row, rows));
				}
				left -= rows * rowBytes;
				this.row += rows;
				if (this.row >= levelHeight) {
					this.row = 0;
					this.level++;
				}
			}
		}

		/** Whole levels: a level of blocks cannot be made without its bytes. */
		private void uploadBlocks() {
			final GL20 gl = RawOpenGLTextureResource.this.viewer.gl;
			int left = UPLOAD_STEP_BYTES;
			while ((left > 0) && (this.level < this.blocks.count())) {
				final ByteBuffer data = blocks(this.level);
				left -= data.remaining();
				gl.glCompressedTexImage2D(GL20.GL_TEXTURE_2D, this.level, this.blocks.getFormat(),
						this.blocks.getWidth(this.level), this.blocks.getHeight(this.level), 0, data.remaining(), data);
				UploadStaging.done();
				this.level++;
			}
		}

		private ByteBuffer blocks(final int of) {
			final ByteBuffer view = this.blocks.getView(of);
			return view != null ? view : UploadStaging.of(this.blocks.getBlocks(of));
		}

		private void finish() {
			final RawOpenGLTextureResource texture = RawOpenGLTextureResource.this;
			final GL20 gl = texture.viewer.gl;
			if (texture.viewer.keepsTextureStandIns()) {
				keepStub();
			}
			if (this.into != texture.handle) {
				gl.glDeleteTexture(texture.handle);
				texture.handle = this.into;
				texture.appliedWrapS = -1;
				texture.appliedWrapT = -1;
			}
			texture.data = null;
			texture.width = this.levels != null ? this.levels.getWidth(0) : this.blocks.getWidth(0);
			texture.height = this.levels != null ? this.levels.getHeight(0) : this.blocks.getHeight(0);
			countUpload(this.levels != null ? this.levels.byteCount() : this.blocks.byteCount());
			free();
			this.over = true;
			setPending(false);
		}

		private void keepStub() {
			for (int i = 0; i < count(); i++) {
				final int levelWidth = this.levels != null ? this.levels.getWidth(i) : this.blocks.getWidth(i);
				final int levelHeight = this.levels != null ? this.levels.getHeight(i) : this.blocks.getHeight(i);
				if (Math.max(levelWidth, levelHeight) <= STUB_SIZE) {
					RawOpenGLTextureResource.this.keepStub(this.levels != null ? 0 : this.blocks.getFormat(), levelWidth,
							levelHeight, this.levels != null ? this.levels.getRgbaForUpload(i) : blocks(i), false);
					return;
				}
			}
		}

		/** Ends it without its texture. */
		private void abandon() {
			if (this.over) {
				return;
			}
			this.over = true;
			if (this.into != RawOpenGLTextureResource.this.handle) {
				RawOpenGLTextureResource.this.viewer.gl.glDeleteTexture(this.into);
				DrawState.forgetTextures();
			}
			free();
		}

		private void free() {
			if (this.levels != null) {
				this.levels.free();
			}
			else {
				this.blocks.free();
			}
		}
	}

	/** The levels are on the GPU now: what was decoded outside the Java heap for them is given back. */
	private static void finishUpload(final MipLevels levels, final boolean keepsPixels) {
		UploadStaging.done();
		if (!keepsPixels) {
			levels.free();
		}
	}

	private void countUpload(final long bytes) {
		this.viewer.addTextureBytes(bytes - this.uploadedBytes);
		this.uploadedBytes = bytes;
		if (this.reloading) {
			this.failedReloads = 0;
			setFallback(false);
		}
		this.reloading = false;
		this.lastUsedFrame = this.viewer.frame;
	}

	/**
	 * I really don't like holding the reference to the original buffer like this.
	 * Seems wasteful. It's already on the GPU. However, while porting some code for
	 * shadow maps I hit a point where I really finally felt obligated to add this
	 * (there is some code in the Terrain stuff that should've had this, but
	 * doesn't, and does its own texture management as a result).
	 *
	 * So, as a note to future authors, please reinvent the system such that this
	 * cached buffer data is only stored for shadow maps and terrain textures or
	 * whatever. Right now, this holds a reference to these guys on every texture,
	 * on every unit, on every doodad, etc. Java will not be able to garbage collect
	 * them because we hold on to the buffer in "update()".
	 */
	public ByteBuffer getData() {
		return this.data;
	}

	private boolean keepsPixels() {
		return isShadowTexture();
	}

	/**
	 * The terrain's shadow textures are read pixel by pixel into the shadow map, one pixel for one map cell, so they
	 * are neither scaled down to the texture size limit nor stored as blocks.
	 */
	protected final boolean isShadowTexture() {
		return (this.fetchUrl != null) && this.fetchUrl.toLowerCase(Locale.ROOT).contains("shadows");
	}

}
