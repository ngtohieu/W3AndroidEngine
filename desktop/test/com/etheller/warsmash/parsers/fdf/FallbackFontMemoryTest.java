package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxNativesLoader;

/** A font of the device is tens of megabytes: it is mapped, not copied into memory as the first of its letters comes. */
class FallbackFontMemoryTest {
	@TempDir
	Path folder;

	@Test
	void aFontOfTheDeviceIsNotCopied() throws IOException {
		GdxNativesLoader.load();
		final Path file = this.folder.resolve("box.ttf");
		Files.write(file, new BoxFont(new char[] { ' ', 'l' }, new int[][] { { 0, 0, 262 }, { 80, 100, 262 } }).bytes());
		final int before = BufferUtils.getAllocatedBytesUnsafe();
		final UnroundedAdvanceFontGenerator generator = new UnroundedAdvanceFontGenerator(
				BoxFont.handle(file.toFile()), false);
		try {
			assertEquals(before, BufferUtils.getAllocatedBytesUnsafe());
			assertTrue(generator.hasGlyph('l'));
		}
		finally {
			generator.dispose();
		}
		assertEquals(before, BufferUtils.getAllocatedBytesUnsafe());
	}
}
