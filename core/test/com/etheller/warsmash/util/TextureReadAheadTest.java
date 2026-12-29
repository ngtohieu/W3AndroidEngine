package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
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
		return take(path, false);
	}

	private Object take(final String path, final boolean linearAlpha) {
		return TestObjects.call(TestObjects.allocate(ImageUtils.class), "takePrefetched",
				new Class<?>[] { DataSource.class, String.class, boolean.class }, this.data, path, linearAlpha);
	}

	@Test
	void theIconWaitsWithItsOwnPixels() throws Exception {
		icon("a", 64);
		open();
		ImageUtils.prefetchTexture(this.data, "a.blp", false);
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
		ImageUtils.prefetchTexture(this.data, "none.blp", false);
		assertFalse(ImageUtils.isPrefetched(this.data, "none.blp"));
		assertFalse(ImageUtils.isDecoding("none.blp"));
		assertNull(take("none.blp"));
	}

	private RgbaImage read(final String path) throws IOException {
		return ImageUtils.getAnyExtensionRgbaImage(this.data, path, "texture", false, 0);
	}

	@Test
	void theHelperRewritesAPictureOfTheInterface() throws Exception {
		icon("a", 64);
		open();
		ImageUtils.prefetchTexture(this.data, "a.blp", true);
		final Object prefetch = take("a.blp", true);
		assertEquals(true, TestObjects.get(prefetch, "rewritten"));
		final RgbaImage waiting = (RgbaImage) TestObjects.get(prefetch, "decoded");
		final RgbaImage expected = read("a.blp");
		assertNotEquals(expected.getPixels(), waiting.getPixels());
		UiLinearAlpha.apply(expected.getPixels(), 64, 64);
		assertEquals(expected.getPixels(), waiting.getPixels());
	}

	@Test
	void aPictureReadAheadForOthersKeepsItsPixels() throws Exception {
		icon("a", 64);
		open();
		ImageUtils.prefetchTexture(this.data, "a.blp", false);
		final Object prefetch = take("a.blp", true);
		assertEquals(false, TestObjects.get(prefetch, "rewritten"));
		assertEquals(read("a.blp").getPixels(), ((RgbaImage) TestObjects.get(prefetch, "decoded")).getPixels());
		ImageUtils.prefetchTexture(this.data, "a.blp", true);
		assertNull(take("a.blp", false), "the rewritten pixels are no use to one that asks for the file's");
	}

	@Test
	void anEmptyPictureIsKnownWithoutReadingItAgain() throws Exception {
		icon("a", 64);
		icon("b", 64);
		// its blocks have no alpha and are black
		final byte[] empty = Files.readAllBytes(this.folder.resolve("b.dds"));
		Arrays.fill(empty, 128, empty.length, (byte) 0);
		Files.write(this.folder.resolve("b.dds"), empty);
		open();
		assertFalse(ImageUtils.isFullyTransparent(this.data, "a.blp"));
		assertTrue(ImageUtils.isFullyTransparent(this.data, "b.blp"));
		ImageUtils.prefetchTexture(this.data, "a.blp", true);
		ImageUtils.prefetchTexture(this.data, "b.blp", true);
		while (ImageUtils.isDecoding("a.blp") || ImageUtils.isDecoding("b.blp")) {
			Thread.sleep(10);
		}
		Files.delete(this.folder.resolve("a.dds"));
		Files.delete(this.folder.resolve("b.dds"));
		assertFalse(ImageUtils.isFullyTransparent(this.data, "a.blp"));
		assertTrue(ImageUtils.isFullyTransparent(this.data, "b.blp"));
		assertTrue(ImageUtils.isPrefetched(this.data, "a.blp"), "it still waits for its texture");
	}

	@Test
	void theListKeepsWhichPicturesTheInterfaceAskedFor() {
		final com.badlogic.gdx.Files before = Gdx.files;
		final Path local = this.folder;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> new FileHandle(local.resolve((String) args[0]).toFile()));
		try {
			ImageUtils.beginUiTextureRecording();
			// the files are missing, which is found after the path is noted and before anything is drawn
			// the interface asks with and without the rewrite, as the newer and the classic graphics have it
			for (final boolean linearAlpha : new boolean[] { true, false }) {
				assertThrows(IllegalStateException.class,
						() -> ImageUtils.getAnyExtensionTexture(this.data, "ui" + linearAlpha + ".blp", linearAlpha));
			}
			assertThrows(IllegalStateException.class, () -> ImageUtils.getAnyExtensionTexture(this.data, "world.blp"));
			ImageUtils.endUiTextureRecording();
			final Map<String, Boolean> expected = new HashMap<>();
			expected.put("uitrue.blp", true);
			expected.put("uifalse.blp", true);
			expected.put("world.blp", false);
			assertEquals(expected, ImageUtils.readUiTextureList());
		}
		finally {
			Gdx.files = before;
		}
	}
}
