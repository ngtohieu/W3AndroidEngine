package com.etheller.warsmash.util;

import java.awt.Transparency;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;


import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Pixmap.Format;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.viewer5.handlers.blp.BlpDecoder;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;
import com.etheller.warsmash.viewer5.handlers.tga.TgaFile;

/**
 * Uses AWT stuff
 *
 */
public final class ImageUtils {
	private static final int BYTES_PER_PIXEL = 4;
	/**
	 * False on platforms without javax.imageio (Android), where libGDX decodes the
	 * pictures that are neither BLP nor DDS nor TGA, see {@link #decodeWithoutImageIo}.
	 */
	public static final boolean IMAGE_IO_AVAILABLE = isClassPresent("javax.imageio.ImageIO");
	public static final String DEFAULT_ICON_PATH = "ReplaceableTextures\\CommandButtons\\BTNTemp.blp";

	/**
	 * The texture a splat or lightning table row names: its file in its Dir, or at the top of the files when a map's
	 * table leaves Dir empty.
	 */
	public static String tableTexturePath(final Object dir, final Object file) {
		final String folder = dir == null ? "" : dir.toString();
		return folder.isEmpty() ? String.valueOf(file) : folder + "\\" + file;
	}

	public static Texture getAnyExtensionTexture(final DataSource dataSource, final String path) {
		return loadAnyExtensionTexture(dataSource, path, false, false);
	}

	/**
	 * The texture of a picture of an interface.
	 *
	 * @param linearAlpha true where the game blends the interface in linear light, see {@link UiLinearAlpha}
	 */
	public static Texture getAnyExtensionTexture(final DataSource dataSource, final String path,
			final boolean linearAlpha) {
		return loadAnyExtensionTexture(dataSource, path, linearAlpha, true);
	}

	private static Texture loadAnyExtensionTexture(final DataSource dataSource, final String path,
			final boolean linearAlpha, final boolean ofInterface) {
		BufferedImage image;
		if ((recordedTextures != null) && (Thread.currentThread() == recordingThread)) {
			// Not linearAlpha: a list written with the classic graphics serves the next game with the newer ones too.
			recordedTextures.putIfAbsent(path, ofInterface);
		}
		final Prefetch prefetched = takePrefetched(dataSource, path, linearAlpha);
		if (prefetched != null) {
			try {
				final RgbaImage ready = prefetched.take();
				cleanConsoleTileEdges(path, ready.getWidth(), ready.getHeight(), ready.getPixels());
				applyLinearAlpha(linearAlpha && !prefetched.rewritten, ready.getWidth(), ready.getHeight(),
						ready.getPixels());
				return getTexture(ready.getWidth(), ready.getHeight(), ready.getPixels());
			}
			finally {
				prefetched.release();
			}
		}
		try {
			final String file = findPicture(dataSource, path);
			final DdsDecoder ddsImage = readDds(dataSource, file, 0);
			if (ddsImage != null) {
				cleanConsoleTileEdges(path, ddsImage.getWidth(), ddsImage.getHeight(), ddsImage.getRgba());
				applyLinearAlpha(linearAlpha, ddsImage.getWidth(), ddsImage.getHeight(), ddsImage.getRgba());
				return getTexture(ddsImage.getWidth(), ddsImage.getHeight(), ddsImage.getRgba());
			}
			final BlpDecoder blpImage = readBlp(dataSource, file, 0);
			if (blpImage != null) {
				// Raw palette colors in a plain texture match the ImageIO path, which reads
				// them as linear and then uploads with an sRGB format.
				cleanConsoleTileEdges(path, blpImage.getWidth(), blpImage.getHeight(), blpImage.getRgba());
				applyLinearAlpha(linearAlpha, blpImage.getWidth(), blpImage.getHeight(), blpImage.getRgba());
				return getTexture(blpImage.getWidth(), blpImage.getHeight(), blpImage.getRgba());
			}
			final ArgbImage tgaImage = readTga(dataSource, file);
			if (tgaImage != null) {
				return getTextureNoColorCorrection(tgaImage);
			}
			if (!IMAGE_IO_AVAILABLE && hasExtension(file, ".blp") && dataSource.has(file)) {
				final RgbaImage picture = decodeWithoutImageIo(readFully(dataSource, file).array());
				if (picture == null) {
					Log.warn("The texture " + path + " does not read: it is no image");
					return null;
				}
				return getTexture(picture.getWidth(), picture.getHeight(), picture.getPixels(), true);
			}
			final AnyExtensionImage imageInfo = getAnyExtensionImageFixRGB(dataSource,
					hasExtension(file, ".blp") ? file : path, "texture");
			image = imageInfo.getImageData();
			if (image != null) {
				return ImageUtils.getTexture(image, imageInfo.isNeedsSRGBFix());
			}
			Log.warn("The texture " + path + " does not read: it is no image");
		}
		catch (final IOException e) {
			Log.warn("The texture " + path + " does not read: " + e);
		}
		return null;
	}

	/** Whether the pixels are rewritten now. */
	private static boolean applyLinearAlpha(final boolean linearAlpha, final int width, final int height,
			final ByteBuffer rgba) {
		if (!linearAlpha || rgba.isReadOnly()) {
			return false;
		}
		UiLinearAlpha.apply(rgba, width, height);
		return true;
	}

	/** Whether nothing of the picture is seen; one that was decoded ahead for its texture is not decoded again. */
	public static boolean isFullyTransparent(final DataSource dataSource, final String path) throws IOException {
		final Prefetch prefetch = PREFETCHED.get(path);
		if ((prefetch != null) && (prefetch.dataSource == dataSource) && prefetch.await()) {
			return prefetch.fullyTransparent;
		}
		return isFullyTransparent(getAnyExtensionRgbaImage(dataSource, path, "texture", true).getPixels());
	}

	private static boolean isFullyTransparent(final ByteBuffer pixels) {
		for (int i = pixels.position() + 3; i < pixels.limit(); i += 4) {
			if (pixels.get(i) != 0) {
				return false;
			}
		}
		return true;
	}

	private static final Pattern CONSOLE_TILE = Pattern
			.compile("ui[\\\\/]console[\\\\/][^\\\\/]+[\\\\/][^\\\\/]*uitile0\\d\\.[a-z]+", Pattern.CASE_INSENSITIVE);

	/**
	 * The console tiles are drawn side by side, and the outermost pixel column of each carries a faint alpha even where
	 * the picture is open (the portrait, the minimap), which shows as a dark line along the joint. The column takes the
	 * values of its neighbour, so the tile keeps its size and the open parts stay open.
	 */
	private static void cleanConsoleTileEdges(final String path, final int width, final int height,
			final ByteBuffer rgba) {
		if ((width < 4) || rgba.isReadOnly() || !CONSOLE_TILE.matcher(path).matches()) {
			return;
		}
		final int base = rgba.position();
		for (int y = 0; y < height; y++) {
			final int row = base + (y * width * 4);
			for (int k = 0; k < 4; k++) {
				rgba.put(row + k, rgba.get(row + 4 + k));
				rgba.put(row + ((width - 1) * 4) + k, rgba.get(row + ((width - 2) * 4) + k));
			}
		}
	}

	private static final String UI_TEXTURE_LIST = "ui-textures.lst";
	private static final int MAX_UI_TEXTURES = 400;
	/** Ends the line of a picture that the interface asked for. */
	private static final String LINEAR_MARK = "|linear";
	private static final Map<String, Prefetch> PREFETCHED = new ConcurrentHashMap<>();
	private static ExecutorService prefetchExecutor;
	/**
	 * The paths textured during the game screen's setup, on the thread that began it, and whether by the interface;
	 * null outside it.
	 */
	private static Map<String, Boolean> recordedTextures;
	private static Thread recordingThread;

	private static final class Prefetch {
		private final DataSource dataSource;
		private final boolean linearAlpha;
		private Future<RgbaImage> future;
		/** Set before the future is done: whether {@link UiLinearAlpha} went over the pixels, and what the file had. */
		private boolean rewritten;
		private boolean fullyTransparent;
		/** The decoded pixels; kept outside the Java heap on Android, where this holds tens of megabytes. */
		private RgbaImage decoded;
		private OffHeapBlock pixels;
		private boolean released;
		/** The thread that uploads the pixels has them, and lets go of them itself. */
		private boolean taken;

		private Prefetch(final DataSource dataSource, final boolean linearAlpha) {
			this.dataSource = dataSource;
			this.linearAlpha = linearAlpha;
		}

		/** Keeps the decoded image, unless this prefetch is already let go. */
		private synchronized RgbaImage keep(final RgbaImage image) {
			if (this.released || (image == null)) {
				return null;
			}
			final ByteBuffer source = image.getPixels().duplicate();
			this.pixels = OffHeapBlock.allocate(source.remaining());
			this.pixels.buffer().put(source).clear();
			this.decoded = new RgbaImage(image.getWidth(), image.getHeight(), this.pixels.buffer(), false);
			return this.decoded;
		}

		/** Waits for the decoding; false when it failed or was cancelled. */
		private boolean await() {
			try {
				return this.future.get() != null;
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
			catch (final Exception e) {
				return false;
			}
		}

		private synchronized boolean isDecoded() {
			return this.decoded != null;
		}

		/** The decoded image, which stays until the {@link #release}; null when there is none or it is let go. */
		private synchronized RgbaImage take() {
			this.taken = this.decoded != null;
			return this.decoded;
		}

		/** Lets go of an image nobody has taken, from any thread. */
		private synchronized void drop() {
			this.future.cancel(false);
			if (!this.taken) {
				release();
			}
		}

		private synchronized void release() {
			this.released = true;
			this.decoded = null;
			if (this.pixels != null) {
				this.pixels.free();
				this.pixels = null;
			}
		}
	}

	/**
	 * The paths the last game screen's setup textured, which the loading screen of the next game decodes ahead, and
	 * whether each was a picture of the interface. Empty before the first game or where the file cannot be read.
	 */
	public static Map<String, Boolean> readUiTextureList() {
		final Map<String, Boolean> paths = new LinkedHashMap<>();
		try {
			if ((Gdx.files != null) && Gdx.files.local(UI_TEXTURE_LIST).exists()) {
				for (final String line : Gdx.files.local(UI_TEXTURE_LIST).readString("UTF-8").split("\n")) {
					final String entry = line.trim();
					final boolean linear = entry.endsWith(LINEAR_MARK);
					final String path = linear ? entry.substring(0, entry.length() - LINEAR_MARK.length()) : entry;
					if (!path.isEmpty() && (paths.size() < MAX_UI_TEXTURES)) {
						paths.put(path, linear);
					}
				}
			}
		}
		catch (final RuntimeException e) {
			// Nothing is decoded ahead; the screen's setup loads them itself.
		}
		return paths;
	}

	/** Starts recording the texture paths loaded from here until {@link #endUiTextureRecording()}. */
	public static void beginUiTextureRecording() {
		recordingThread = Thread.currentThread();
		recordedTextures = new LinkedHashMap<>();
	}

	/** Saves the recorded paths for the next game's loading screen and drops the textures decoded ahead and unused. */
	public static void endUiTextureRecording() {
		final Map<String, Boolean> recorded = recordedTextures;
		recordedTextures = null;
		recordingThread = null;
		dropPrefetched();
		UiLinearAlpha.dropTables();
		if ((recorded == null) || recorded.isEmpty() || (Gdx.files == null)) {
			return;
		}
		try {
			final StringBuilder text = new StringBuilder();
			int count = 0;
			for (final Map.Entry<String, Boolean> entry : recorded.entrySet()) {
				if (count++ == MAX_UI_TEXTURES) {
					break;
				}
				text.append(entry.getKey()).append(entry.getValue() ? LINEAR_MARK : "").append('\n');
			}
			final String content = text.toString();
			final com.badlogic.gdx.files.FileHandle file = Gdx.files.local(UI_TEXTURE_LIST);
			if (!file.exists() || !content.equals(file.readString("UTF-8"))) {
				file.writeString(content, false, "UTF-8");
			}
		}
		catch (final RuntimeException e) {
			// The next game decodes nothing ahead.
		}
	}

	/**
	 * Has the file read and decoded on another thread, where the data source cannot be read there only decoded, so
	 * that the getAnyExtensionTexture of the same path only has to upload it. Takes the same file the lookup there
	 * does, and leaves paths that need ImageIO to it.
	 *
	 * @param linearAlpha as it will be asked for; the pixels are rewritten on the other thread too
	 */
	public static void prefetchTexture(final DataSource dataSource, final String path, final boolean linearAlpha) {
		if (!path.toLowerCase(Locale.ROOT).endsWith(".blp")) {
			return;
		}
		final Prefetch existing = PREFETCHED.get(path);
		if ((existing != null) && (existing.dataSource == dataSource)) {
			return;
		}
		try {
			final String basePath = path.substring(0, path.length() - 4);
			final String ddsPath = basePath + ".dds";
			final String found = dataSource.findFirst(path, basePath + ".tga", ddsPath);
			final boolean dds = ddsPath.equals(found);
			if (!dds && !path.equals(found)) {
				return;
			}
			final IndependentStream.Opener opener = dataSource.opener(found);
			if (opener != null) {
				prefetchFrom(dataSource, path, opener, dds, linearAlpha);
				return;
			}
			final ByteBuffer read = readFully(dataSource, dds ? ddsPath : path);
			if ((read == null) || (!dds && !BlpDecoder.isBlp(read))) {
				return;
			}
			// The file waits for a helper outside the Java heap too; the decoded one is kept by the prefetch itself.
			final OffHeapBlock file = OffHeapBlock.copyOf(read.array());
			final Prefetch prefetch = new Prefetch(dataSource, linearAlpha);
			prefetch.future = prefetchExecutor().submit(() -> {
				final ByteBuffer data;
				try {
					final byte[] bytes = new byte[file.buffer().capacity()];
					file.buffer().duplicate().get(bytes);
					data = ByteBuffer.wrap(bytes);
				}
				finally {
					file.free();
				}
				return decodeInto(prefetch, data, dds);
			});
			PREFETCHED.put(path, prefetch);
		}
		catch (final IOException | RuntimeException e) {
			// Left to getAnyExtensionTexture, which reports it.
		}
	}

	/** Whether {@link #prefetchTexture} read the file and nobody has asked for the texture since. */
	public static boolean isPrefetched(final DataSource dataSource, final String path) {
		final Prefetch prefetch = PREFETCHED.get(path);
		return (prefetch != null) && (prefetch.dataSource == dataSource);
	}

	/** Whether the other thread still works on it, so that asking for the texture now would wait. */
	public static boolean isDecoding(final String path) {
		final Prefetch prefetch = PREFETCHED.get(path);
		return (prefetch != null) && !prefetch.future.isDone();
	}

	private static void prefetchFrom(final DataSource dataSource, final String path,
			final IndependentStream.Opener opener, final boolean dds, final boolean linearAlpha) {
		final Prefetch prefetch = new Prefetch(dataSource, linearAlpha);
		prefetch.future = prefetchExecutor().submit(() -> {
			final InputStream opened = opener.open();
			if (opened == null) {
				return null;
			}
			try (InputStream stream = opened) {
				final ByteBuffer data = ByteBuffer.wrap(StreamBytes.readAll(stream));
				return !dds && !BlpDecoder.isBlp(data) ? null : decodeInto(prefetch, data, dds);
			}
		});
		PREFETCHED.put(path, prefetch);
	}

	private static RgbaImage decodeInto(final Prefetch prefetch, final ByteBuffer data, final boolean dds)
			throws IOException {
		if (dds) {
			final DdsDecoder image = DdsDecoder.decode(data, 0, false);
			return image == null ? null : finish(prefetch, image.getWidth(), image.getHeight(), image.getRgba());
		}
		final BlpDecoder image = BlpDecoder.decode(data, 0, false);
		return finish(prefetch, image.getWidth(), image.getHeight(), image.getRgba());
	}

	private static RgbaImage finish(final Prefetch prefetch, final int width, final int height, final ByteBuffer rgba) {
		prefetch.fullyTransparent = isFullyTransparent(rgba);
		prefetch.rewritten = applyLinearAlpha(prefetch.linearAlpha, width, height, rgba);
		return prefetch.keep(new RgbaImage(width, height, rgba, false));
	}

	/** Whether the file of a {@link #prefetchTexture} is still being read or decoded. */
	public static boolean isPrefetchRunning(final DataSource dataSource, final String path) {
		final Prefetch prefetch = PREFETCHED.get(path);
		return (prefetch != null) && (prefetch.dataSource == dataSource) && !prefetch.future.isDone();
	}

	/** Whether getAnyExtensionTexture of the path only has to upload it. */
	public static boolean isDecodedAhead(final DataSource dataSource, final String path) {
		final Prefetch prefetch = PREFETCHED.get(path);
		return (prefetch != null) && (prefetch.dataSource == dataSource) && prefetch.isDecoded();
	}

	private static synchronized ExecutorService prefetchExecutor() {
		if (prefetchExecutor == null) {
			prefetchExecutor = Executors.newFixedThreadPool(2, runnable -> {
				final Thread thread = new Thread(runnable, "Texture prefetch");
				thread.setDaemon(true);
				thread.setPriority(Thread.MIN_PRIORITY + 1);
				return thread;
			});
		}
		return prefetchExecutor;
	}

	private static Prefetch takePrefetched(final DataSource dataSource, final String path, final boolean linearAlpha) {
		if (PREFETCHED.isEmpty()) {
			return null;
		}
		final Prefetch prefetch = PREFETCHED.get(path);
		if ((prefetch == null) || (prefetch.dataSource != dataSource)) {
			return null;
		}
		PREFETCHED.remove(path);
		if (!prefetch.await() || (prefetch.rewritten && !linearAlpha) || (prefetch.take() == null)) {
			prefetch.release();
			return null;
		}
		return prefetch;
	}

	/** Lets go of what was decoded ahead and never asked for. */
	public static void dropPrefetched() {
		for (final Map.Entry<String, Prefetch> entry : PREFETCHED.entrySet()) {
			if (PREFETCHED.remove(entry.getKey(), entry.getValue())) {
				entry.getValue().drop();
			}
		}
	}

	/** Lets go of what was decoded ahead from a data source that is no longer used. */
	public static void dropPrefetched(final DataSource dataSource) {
		for (final Map.Entry<String, Prefetch> entry : PREFETCHED.entrySet()) {
			final Prefetch prefetch = entry.getValue();
			if ((prefetch.dataSource == dataSource) && PREFETCHED.remove(entry.getKey(), prefetch)) {
				prefetch.drop();
			}
		}
	}

	public static AnyExtensionImage getAnyExtensionImageFixRGB(final DataSource dataSource, final String path,
			final String errorType) throws IOException {
		if (path.toLowerCase(Locale.ROOT).endsWith(".blp")) {
			try (InputStream stream = dataSource.getResourceAsStream(path)) {
				if (stream == null) {
					final String tgaPath = path.substring(0, path.length() - 4) + ".tga";
					try (final InputStream tgaStream = dataSource.getResourceAsStream(tgaPath)) {
						if (tgaStream != null) {
							final BufferedImage tgaData = TgaFile.readTGA(tgaPath, tgaStream);
							return new AnyExtensionImage(false, tgaData);
						}
						else {
							final String ddsPath = path.substring(0, path.length() - 4) + ".dds";
							try (final InputStream ddsStream = dataSource.getResourceAsStream(ddsPath)) {
								if (ddsStream != null) {
									final BufferedImage image = ImageIO.read(ddsStream);
									return new AnyExtensionImage(false, image);
								}
								else {
									throw new IllegalStateException("Missing " + errorType + ": " + path);
								}
							}
						}
					}
				}
				else {
					final BufferedImage image = ImageIO.read(stream);
					return new AnyExtensionImage(true, image);
				}
			}
		}
		else {
			throw new IllegalStateException("Missing " + errorType + ": " + path);
		}
	}

	/**
	 * The file the path of a picture stands for, null when there is none. For a BLP path that is the BLP, then the TGA,
	 * then the DDS of one data source, and a later source (an override folder) wins with any of the three. A picture
	 * that is none of them is what {@link AssetPathFallback} finds: Reforged data has some textures only as the new
	 * material (TerrainArt\Misc\Alpha_Cliff0 is alpha_cliff0_diffuse.dds alone).
	 */
	public static String findPicture(final DataSource dataSource, final String path) {
		if (hasExtension(path, ".blp")) {
			final String basePath = path.substring(0, path.length() - 4);
			final String found = dataSource.findFirst(path, basePath + ".tga", basePath + ".dds");
			if (found != null) {
				return hasExtension(found, ".tga") && dataSource.has(path) ? path : found;
			}
		}
		else if (AssetPathFallback.isTexturePath(path) && dataSource.has(path)) {
			return path;
		}
		final String fallback = AssetPathFallback.find(dataSource, path);
		return (fallback != null) && AssetPathFallback.isTexturePath(fallback) ? fallback : null;
	}

	private static boolean hasExtension(final String path, final String extension) {
		return (path != null) && path.regionMatches(true, path.length() - extension.length(), extension, 0,
				extension.length());
	}

	/** The TGA, decoded without java.awt, which Android does not have; null when the file is no TGA. */
	private static ArgbImage readTga(final DataSource dataSource, final String file) throws IOException {
		if (!hasExtension(file, ".tga")) {
			return null;
		}
		try (InputStream stream = dataSource.getResourceAsStream(file)) {
			return stream == null ? null : TgaFile.readTGAPixels(file, stream);
		}
	}

	private static DdsDecoder readDds(final DataSource dataSource, final String file, final int maxSize)
			throws IOException {
		if (!hasExtension(file, ".dds")) {
			return null;
		}
		final ByteBuffer ddsData = readFully(dataSource, file);
		return ddsData == null ? null : DdsDecoder.decode(ddsData, maxSize, false);
	}

	/**
	 * Reads through getResourceAsStream, which unlike read also sees the files inside
	 * a map archive.
	 */
	private static ByteBuffer readFully(final DataSource dataSource, final String path) throws IOException {
		try (InputStream stream = dataSource.getResourceAsStream(path)) {
			return stream == null ? null : ByteBuffer.wrap(StreamBytes.readAll(stream));
		}
	}

	private static boolean isClassPresent(final String className) {
		try {
			Class.forName(className, false, ImageUtils.class.getClassLoader());
			return true;
		}
		catch (final ClassNotFoundException e) {
			return false;
		}
	}

	private static BlpDecoder readBlp(final DataSource dataSource, final String file, final int maxSize)
			throws IOException {
		if (!hasExtension(file, ".blp")) {
			return null;
		}
		final ByteBuffer blpData = readFully(dataSource, file);
		if (blpData == null) {
			return null;
		}
		return BlpDecoder.isBlp(blpData) ? BlpDecoder.decode(blpData, maxSize, false) : null;
	}

	/**
	 * @param rgba width * height RGBA pixels, rows from the top
	 */
	public static Texture getTexture(final int width, final int height, final ByteBuffer rgba) {
		return getTexture(width, height, rgba, false);
	}

	private static Texture getTexture(final int width, final int height, final ByteBuffer rgba,
			final boolean sRGBFix) {
		final Pixmap pixmap = newPixmap(width, height, sRGBFix);
		final ByteBuffer pixels = pixmap.getPixels();
		pixels.position(0);
		pixels.put(rgba.duplicate());
		pixels.position(0);
		// An unmanaged texture has its pixels on the GPU once constructed; only the native copy would stay behind.
		final Texture texture = SessionResources.track(new Texture(pixmap));
		pixmap.dispose();
		texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
		return texture;
	}

	private static Pixmap newPixmap(final int width, final int height, final boolean sRGBFix) {
		return sRGBFix ? new Pixmap(width, height, Format.RGBA8888) {
			@Override
			public int getGLInternalFormat() {
				return GL30.GL_SRGB8_ALPHA8;
			}
		} : new Pixmap(width, height, Format.RGBA8888);
	}

	/**
	 * A picture of a common kind (a map's PNG or JPEG under the name of a BLP), decoded with libGDX where there is no
	 * javax.imageio. Its colors are those ImageIO gives, and need the sRGB format as those do.
	 *
	 * @return null when the bytes are no picture libGDX reads
	 */
	public static RgbaImage decodeWithoutImageIo(final byte[] file) {
		final Pixmap decoded;
		try {
			decoded = new Pixmap(file, 0, file.length);
		}
		catch (final GdxRuntimeException e) {
			return null;
		}
		try {
			final int width = decoded.getWidth();
			final int height = decoded.getHeight();
			final ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * BYTES_PER_PIXEL)
					.order(ByteOrder.nativeOrder());
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					final int pixel = decoded.getPixel(x, y);
					pixels.put((byte) (pixel >>> 24)).put((byte) (pixel >> 16)).put((byte) (pixel >> 8)).put((byte) pixel);
				}
			}
			pixels.flip();
			return new RgbaImage(width, height, pixels, true);
		}
		finally {
			decoded.dispose();
		}
	}

	/**
	 * The reading and decoding {@link #getAnyExtensionRgbaImage(DataSource, String, String, boolean, int)} does, for a
	 * helper thread; the file is looked up now. It gives null for a file that only that method can read.
	 *
	 * @return null when the data source reads the file only on the thread that uses it, or there is no BLP or DDS
	 */
	public static Callable<RgbaImage> rgbaImageDecoder(final DataSource dataSource, final String path,
			final int maxSize) {
		if (!path.toLowerCase(Locale.ROOT).endsWith(".blp")) {
			return null;
		}
		final String basePath = path.substring(0, path.length() - 4);
		final String ddsPath = basePath + ".dds";
		String found = dataSource.findFirst(path, basePath + ".tga", ddsPath);
		if (found == null) {
			found = AssetPathFallback.find(dataSource, path);
			if ((found == null) || !found.toLowerCase(Locale.ROOT).endsWith(".dds")) {
				return null;
			}
		}
		final boolean blp = found.equals(path);
		if (!blp && found.equals(basePath + ".tga")) {
			return null;
		}
		final IndependentStream.Opener opener = dataSource.opener(found);
		if (opener == null) {
			return null;
		}
		return () -> {
			final ByteBuffer data;
			try (InputStream stream = opener.open()) {
				if (stream == null) {
					return null;
				}
				data = ByteBuffer.wrap(StreamBytes.readAll(stream));
			}
			if (blp) {
				if (!BlpDecoder.isBlp(data)) {
					return null;
				}
				final BlpDecoder image = BlpDecoder.decode(data, maxSize, false);
				return new RgbaImage(image.getWidth(), image.getHeight(), image.getRgba(), false);
			}
			final DdsDecoder image = DdsDecoder.decode(data, maxSize, false);
			return image == null ? null : new RgbaImage(image.getWidth(), image.getHeight(), image.getRgba(), false);
		};
	}

	/**
	 * Like getAnyExtensionImageFixRGB, but returns RGBA bytes and decodes DDS and BLP without
	 * java.awt.
	 *
	 * @param sRGBCorrect whether to apply the sRGB correction of
	 *                    AnyExtensionImage.getRGBCorrectImageData
	 */
	public static RgbaImage getAnyExtensionRgbaImage(final DataSource dataSource, final String path,
			final String errorType, final boolean sRGBCorrect) throws IOException {
		return getAnyExtensionRgbaImage(dataSource, path, errorType, sRGBCorrect, 0);
	}

	/**
	 * @param maxSize the largest width and height, 0 for no limit: a BLP or DDS larger than that is read from its first
	 *                stored mip level within it
	 */
	public static RgbaImage getAnyExtensionRgbaImage(final DataSource dataSource, final String path,
			final String errorType, final boolean sRGBCorrect, final int maxSize) throws IOException {
		final String file = findPicture(dataSource, path);
		final DdsDecoder ddsImage = readDds(dataSource, file, maxSize);
		if (ddsImage != null) {
			return new RgbaImage(ddsImage.getWidth(), ddsImage.getHeight(), ddsImage.getRgba(), false);
		}
		final BlpDecoder blpImage = readBlp(dataSource, file, maxSize);
		if (blpImage != null) {
			// The raw colors in a plain RGBA texture match both ImageIO variants: the
			// sRGB corrected one keeps them, the other is uploaded with an sRGB format.
			return new RgbaImage(blpImage.getWidth(), blpImage.getHeight(), blpImage.getRgba(), false);
		}
		final ArgbImage tgaImage = readTga(dataSource, file);
		if (tgaImage != null) {
			final ByteBuffer pixels = ByteBuffer
					.allocateDirect(tgaImage.getWidth() * tgaImage.getHeight() * BYTES_PER_PIXEL)
					.order(ByteOrder.nativeOrder());
			for (int y = 0; y < tgaImage.getHeight(); y++) {
				for (int x = 0; x < tgaImage.getWidth(); x++) {
					final int pixel = tgaImage.getRGB(x, y);
					pixels.put((byte) (pixel >> 16)).put((byte) (pixel >> 8)).put((byte) pixel).put((byte) (pixel >>> 24));
				}
			}
			pixels.flip();
			return new RgbaImage(tgaImage.getWidth(), tgaImage.getHeight(), pixels, false);
		}
		if (!IMAGE_IO_AVAILABLE && hasExtension(file, ".blp") && dataSource.has(file)) {
			final RgbaImage picture = decodeWithoutImageIo(readFully(dataSource, file).array());
			if (picture == null) {
				throw new IOException("The " + errorType + " " + path + " is no image");
			}
			return picture;
		}
		final AnyExtensionImage imageInfo = getAnyExtensionImageFixRGB(dataSource,
				hasExtension(file, ".blp") ? file : path, errorType);
		if (imageInfo.getImageData() == null) {
			throw new IOException("The " + errorType + " " + path + " is no image");
		}
		final BufferedImage image = sRGBCorrect ? imageInfo.getRGBCorrectImageData() : imageInfo.getImageData();
		return new RgbaImage(image.getWidth(), image.getHeight(), (ByteBuffer) getTextureBuffer(image),
				imageInfo.isNeedsSRGBFix());
	}

	/** The mean red, green and blue, 0 to 1, of the first pixelCount RGBA pixels, each by how much it covers. */
	public static float[] meanColor(final ByteBuffer rgba, final int pixelCount) {
		final int count = Math.min(pixelCount, rgba.limit() / BYTES_PER_PIXEL);
		final long[] sums = new long[3];
		long covered = 0;
		for (int i = 0; i < count; i++) {
			final int pixel = i * BYTES_PER_PIXEL;
			final int alpha = rgba.get(pixel + 3) & 0xFF;
			covered += alpha;
			for (int part = 0; part < 3; part++) {
				sums[part] += (rgba.get(pixel + part) & 0xFF) * alpha;
			}
		}
		final float whole = 255f * Math.max(1, covered);
		return new float[] { sums[0] / whole, sums[1] / whole, sums[2] / whole };
	}

	/** The mean alpha, 0 to 1, of the first pixelCount RGBA pixels. */
	public static float meanOpacity(final ByteBuffer rgba, final int pixelCount) {
		final int count = Math.min(pixelCount, rgba.limit() / BYTES_PER_PIXEL);
		if (count <= 0) {
			return 1f;
		}
		long sum = 0;
		for (int i = 0; i < count; i++) {
			sum += rgba.get((i * BYTES_PER_PIXEL) + 3) & 0xFF;
		}
		return sum / (255f * count);
	}

	public static final class RgbaImage {
		private final int width;
		private final int height;
		private final ByteBuffer pixels;
		private final boolean needsSRGBFix;

		public RgbaImage(final int width, final int height, final ByteBuffer pixels, final boolean needsSRGBFix) {
			this.width = width;
			this.height = height;
			this.pixels = pixels;
			this.needsSRGBFix = needsSRGBFix;
		}

		public int getWidth() {
			return this.width;
		}

		public int getHeight() {
			return this.height;
		}

		/**
		 * @return width * height RGBA pixels, rows from the top
		 */
		public ByteBuffer getPixels() {
			return this.pixels;
		}

		public boolean isNeedsSRGBFix() {
			return this.needsSRGBFix;
		}
	}

	public static final class AnyExtensionImage {
		private final boolean needsSRGBFix;
		private final BufferedImage imageData;

		public AnyExtensionImage(final boolean needsSRGBFix, final BufferedImage imageData) {
			this.needsSRGBFix = needsSRGBFix;
			this.imageData = imageData;
		}

		public BufferedImage getImageData() {
			return this.imageData;
		}

		public BufferedImage getRGBCorrectImageData() {
			return this.needsSRGBFix ? forceBufferedImagesRGB(this.imageData) : this.imageData;
		}

		public boolean isNeedsSRGBFix() {
			return this.needsSRGBFix;
		}
	}

	public static Texture getTexture(final BufferedImage image, final boolean sRGBFix) {
		final int[] pixels = new int[image.getWidth() * image.getHeight()];
		image.getRGB(0, 0, image.getWidth(), image.getHeight(), pixels, 0, image.getWidth());

		// 4
		// for
		// RGBA,
		// 3
		// for
		// RGB

		final Pixmap pixmap = newPixmap(image.getWidth(), image.getHeight(), sRGBFix);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				final int pixel = pixels[(y * image.getWidth()) + x];
				pixmap.drawPixel(x, y, (pixel << 8) | (pixel >>> 24));
			}
		}
		// An unmanaged texture has its pixels on the GPU once constructed; only the native copy would stay behind.
		final Texture texture = SessionResources.track(new Texture(pixmap));
		pixmap.dispose();
		texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
		return texture;
	}

	public static Texture getTextureNoColorCorrection(final BufferedImage image) {
		final int[] pixels = new int[image.getWidth() * image.getHeight()];
		image.getRGB(0, 0, image.getWidth(), image.getHeight(), pixels, 0, image.getWidth());

		// 4
		// for
		// RGBA,
		// 3
		// for
		// RGB

		final Pixmap pixmap = new Pixmap(image.getWidth(), image.getHeight(), Format.RGBA8888);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				final int pixel = pixels[(y * image.getWidth()) + x];
				pixmap.drawPixel(x, y, (pixel << 8) | (pixel >>> 24));
			}
		}
		// An unmanaged texture has its pixels on the GPU once constructed; only the native copy would stay behind.
		final Texture texture = SessionResources.track(new Texture(pixmap));
		pixmap.dispose();
		texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
		return texture;
	}

	/**
	 * Reads a data image such as a pathing map. A BLP gives its stored values, as a TGA does; other formats are
	 * refused.
	 */
	public static ArgbImage getArgbImage(final InputStream stream, final String path) throws IOException {
		if (stream == null) {
			throw new IllegalStateException("Missing image: " + path);
		}
		final ByteBuffer data = ByteBuffer.wrap(StreamBytes.readAll(stream));
		if (BlpDecoder.isBlp(data)) {
			final BlpDecoder blp = BlpDecoder.decode(data);
			final ByteBuffer rgba = blp.getRgba();
			final int[] pixels = new int[blp.getWidth() * blp.getHeight()];
			for (int i = 0; i < pixels.length; i++) {
				final int offset = i * 4;
				pixels[i] = ((rgba.get(offset + 3) & 0xFF) << 24) | ((rgba.get(offset) & 0xFF) << 16)
						| ((rgba.get(offset + 1) & 0xFF) << 8) | (rgba.get(offset + 2) & 0xFF);
			}
			return new ArgbImage(blp.getWidth(), blp.getHeight(), pixels);
		}
		// Other kinds have a decoder on some platforms alone, and the machines of one game have to agree.
		throw new IOException(path + " is no BLP file");
	}

	public static Texture getTextureNoColorCorrection(final ArgbImage image) {
		final Pixmap pixmap = new Pixmap(image.getWidth(), image.getHeight(), Format.RGBA8888);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				final int pixel = image.getRGB(x, y);
				pixmap.drawPixel(x, y, (pixel << 8) | (pixel >>> 24));
			}
		}
		// An unmanaged texture has its pixels on the GPU once constructed; only the native copy would stay behind.
		final Texture texture = SessionResources.track(new Texture(pixmap));
		pixmap.dispose();
		texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
		return texture;
	}

	public static Buffer getTextureBuffer(final BufferedImage image) {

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
		return buffer;
	}

	/**
	 * Convert an input buffered image into sRGB color space using component values
	 * directly instead of performing a color space conversion.
	 *
	 * @param in Input image to be converted.
	 * @return Resulting sRGB image.
	 */
	public static BufferedImage forceBufferedImagesRGB(final BufferedImage in) {
		// Resolve input ColorSpace.
		final ColorSpace inCS = in.getColorModel().getColorSpace();
		final ColorSpace sRGBCS = ColorSpace.getInstance(ColorSpace.CS_sRGB);
		if (inCS == sRGBCS) {
			// Already is sRGB.
			return in;
		}
		if (inCS.getNumComponents() != sRGBCS.getNumComponents()) {
			throw new IllegalArgumentException("Input color space has different number of components from sRGB.");
		}

		// Draw input.
		final ColorModel lRGBModel = new ComponentColorModel(inCS, true, false, Transparency.TRANSLUCENT,
				DataBuffer.TYPE_BYTE);
		final ColorModel sRGBModel = new ComponentColorModel(sRGBCS, true, false, Transparency.TRANSLUCENT,
				DataBuffer.TYPE_BYTE);
		final BufferedImage lRGB = new BufferedImage(lRGBModel,
				lRGBModel.createCompatibleWritableRaster(in.getWidth(), in.getHeight()), false, null);
		for (int i = 0; i < in.getWidth(); i++) {
			for (int j = 0; j < in.getHeight(); j++) {
				lRGB.setRGB(i, j, in.getRGB(i, j));
			}
		}

		// Convert to sRGB.
		final BufferedImage sRGB = new BufferedImage(sRGBModel, lRGB.getRaster(), false, null);

		return sRGB;
	}

	private ImageUtils() {
	}
}
