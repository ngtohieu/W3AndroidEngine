package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;

/** An icon read ahead waits decoded, with the pixels it has when it is read at the moment it is shown. */
class TextureReadAheadTest {
	@TempDir
	Path folder;
	private DataSource data;

	@BeforeEach
	void openFolder() {
		ImageUtils.dropPrefetched();
		open();
	}

	/** The files of a folder are listed when it is opened. */
	private void open() {
		this.data = new FolderDataSource(this.folder);
	}

	@AfterEach
	void dropWaiting() {
		ImageUtils.dropPrefetched();
	}

	private void icon(final String name, final int size) throws IOException {
		final byte[] content = new byte[128 + (size * size)];
		new Random(name.hashCode()).nextBytes(content);
		final ByteBuffer header = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN);
		header.putInt(0, 0x20534444);
		header.putInt(8, 0);
		header.putInt(12, size);
		header.putInt(16, size);
		header.putInt(28, 1);
		header.putInt(80, 0x4);
		header.putInt(84, 'D' | ('X' << 8) | ('T' << 16) | ('5' << 24));
		Files.write(this.folder.resolve(name + ".dds"), content);
	}

	private Object take(final String path) {
		return TestObjects.call(TestObjects.allocate(ImageUtils.class), "takePrefetched",
				new Class<?>[] { DataSource.class, String.class }, this.data, path);
	}

	@Test
	void theIconWaitsWithItsOwnPixels() throws Exception {
		icon("a", 64);
		open();
		ImageUtils.prefetchTexture(this.data, "a.blp");
		assertTrue(ImageUtils.isPrefetched(this.data, "a.blp"));
		for (int i = 0; ImageUtils.isDecoding("a.blp") && (i < 1000); i++) {
			Thread.sleep(10);
		}
		assertFalse(ImageUtils.isDecoding("a.blp"));
		final RgbaImage waiting = (RgbaImage) TestObjects.get(take("a.blp"), "decoded");
		final RgbaImage read = ImageUtils.getAnyExtensionRgbaImage(this.data, "a.blp", "texture", false, 0);
		assertEquals(64, waiting.getWidth());
		assertEquals(read.getPixels(), waiting.getPixels());
		assertNull(take("a.blp"));
		assertFalse(ImageUtils.isPrefetched(this.data, "a.blp"));
	}

	@Test
	void aMissingIconIsLeftToTheMomentItIsShown() {
		ImageUtils.prefetchTexture(this.data, "none.blp");
		assertFalse(ImageUtils.isPrefetched(this.data, "none.blp"));
		assertFalse(ImageUtils.isDecoding("none.blp"));
		assertNull(take("none.blp"));
	}
}
