package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;
import com.etheller.warsmash.viewer5.ModelViewer;

/**
 * The pictures of the ground, the cliffs and the water, decoded on the threads that decode the models' textures while
 * the terrain is laid out. They are asked for in the order they were added; one that cannot be decoded there, or was
 * not added, is read when it is asked for.
 */
final class TerrainPictures {
	private final DataSource dataSource;
	/** How many large pictures are decoded ahead: some are tens of megabytes. */
	private final int window = 2 * ModelViewer.textureThreads();
	private final Deque<Picture> pictures = new ArrayDeque<>();

	private static final class Picture {
		private final String path;
		private final int maxSize;
		private final boolean large;
		private boolean started;
		private Future<RgbaImage> decoding;

		private Picture(final String path, final int maxSize, final boolean large) {
			this.path = path;
			this.maxSize = maxSize;
			this.large = large;
		}
	}

	TerrainPictures(final DataSource dataSource) {
		this.dataSource = dataSource;
	}

	void add(final String path, final int maxSize, final boolean large) {
		this.pictures.add(new Picture(path, maxSize, large));
	}

	void start() {
		int ahead = 0;
		for (final Picture picture : this.pictures) {
			if (picture.large && (++ahead > this.window)) {
				return;
			}
			if (!picture.started) {
				picture.started = true;
				final Callable<RgbaImage> decoder = ImageUtils.rgbaImageDecoder(this.dataSource, picture.path,
						picture.maxSize);
				if (decoder != null) {
					picture.decoding = ModelViewer.prepareTexture(decoder);
				}
			}
		}
	}

	/** As {@link ImageUtils#getAnyExtensionRgbaImage(DataSource, String, String, boolean, int)}. */
	RgbaImage get(final String path, final String errorType, final boolean sRGBCorrect, final int maxSize)
			throws IOException {
		RgbaImage image = null;
		if (isAdded(path, maxSize)) {
			Picture picture;
			do {
				picture = this.pictures.remove();
			}
			while (!matches(picture, path, maxSize));
			start();
			image = decoded(picture);
		}
		return image != null ? image
				: ImageUtils.getAnyExtensionRgbaImage(this.dataSource, path, errorType, sRGBCorrect, maxSize);
	}

	private boolean isAdded(final String path, final int maxSize) {
		for (final Picture picture : this.pictures) {
			if (matches(picture, path, maxSize)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matches(final Picture picture, final String path, final int maxSize) {
		return picture.path.equals(path) && (picture.maxSize == maxSize);
	}

	private static RgbaImage decoded(final Picture picture) {
		if (picture.decoding == null) {
			return null;
		}
		try {
			return picture.decoding.get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
		catch (final ExecutionException e) {
			// reading it again tells what is wrong with it
			return null;
		}
	}
}
