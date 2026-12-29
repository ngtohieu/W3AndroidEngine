package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;

/** A map's PNG under the name of a BLP: a platform without javax.imageio reads the pixels ImageIO reads elsewhere. */
class PictureWithoutImageIoTest {
	static {
		GdxNativesLoader.load();
	}

	/** Gives {@link ImageUtils} anew as Android has it: there is no javax.imageio. */
	private static final class WithoutImageIo extends ClassLoader {
		private WithoutImageIo() {
			super(ImageUtils.class.getClassLoader());
		}

		@Override
		protected Class<?> loadClass(final String name, final boolean resolve) throws ClassNotFoundException {
			if (name.startsWith("javax.imageio.")) {
				throw new ClassNotFoundException(name);
			}
			if (!name.startsWith(ImageUtils.class.getName())) {
				return super.loadClass(name, resolve);
			}
			final Class<?> loaded = findLoadedClass(name);
			if (loaded != null) {
				return loaded;
			}
			try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
				final byte[] bytes = StreamBytes.readAll(in);
				return defineClass(name, bytes, 0, bytes.length);
			}
			catch (final IOException e) {
				throw new ClassNotFoundException(name, e);
			}
		}
	}

	@TempDir
	Path folder;

	private Object readWithout(final DataSource data, final String path) throws Exception {
		final Class<?> without = new WithoutImageIo().loadClass(ImageUtils.class.getName());
		assertFalse(without.getField("IMAGE_IO_AVAILABLE").getBoolean(null));
		final Method read = without.getMethod("getAnyExtensionRgbaImage", DataSource.class, String.class, String.class,
				boolean.class);
		return read.invoke(null, data, path, "texture", true);
	}

	private static Object ask(final Object image, final String getter) throws Exception {
		return image.getClass().getMethod(getter).invoke(image);
	}

	@Test
	void theSamePixelsAsWithImageIo() throws Exception {
		for (final int type : new int[] { BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_INT_RGB }) {
			final BufferedImage picture = new BufferedImage(5, 3, type);
			for (int i = 0; i < 15; i++) {
				picture.setRGB(i % 5, i / 5, ((i * 17) << 24) | ((250 - (i * 9)) << 16) | ((i * 13) << 8) | (i * 5));
			}
			ImageIO.write(picture, "png", this.folder.resolve("BTNOwn.blp").toFile());
			final FolderDataSource data = new FolderDataSource(this.folder);
			final ImageUtils.RgbaImage expected = ImageUtils.getAnyExtensionRgbaImage(data, "BTNOwn.blp", "texture",
					true);
			final Object read = readWithout(data, "BTNOwn.blp");
			assertEquals(expected.getWidth(), ask(read, "getWidth"));
			assertEquals(expected.getHeight(), ask(read, "getHeight"));
			assertEquals(expected.isNeedsSRGBFix(), ask(read, "isNeedsSRGBFix"));
			assertEquals(60, expected.getPixels().remaining());
			assertEquals(expected.getPixels(), (ByteBuffer) ask(read, "getPixels"));
		}
	}

	@Test
	void aFileThatIsNoPictureIsNamed() throws Exception {
		Files.write(this.folder.resolve("WoodItem.blp"), new byte[] { 'M', 'D', 'L', 'X', 4, 0, 0, 0 });
		final InvocationTargetException thrown = assertThrows(InvocationTargetException.class,
				() -> readWithout(new FolderDataSource(this.folder), "WoodItem.blp"));
		assertEquals("The texture WoodItem.blp is no image", thrown.getCause().getMessage());
	}
}
