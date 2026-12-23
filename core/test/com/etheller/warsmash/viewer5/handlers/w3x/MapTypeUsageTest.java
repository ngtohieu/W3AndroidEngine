package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.blp.CompressedMips;
import com.etheller.warsmash.viewer5.handlers.blp.TextureTranscoder;

class MapTypeUsageTest {
	private static final War3ID A = War3ID.fromString("nogm");
	private static final War3ID B = War3ID.fromString("nkol");
	private static final War3ID C = War3ID.fromString("ngst");

	private Object folderBefore;
	private boolean triedBefore;

	/** The cache folder is looked for once a run, so a test that asks for it decides it for the ones after it. */
	@BeforeEach
	void withoutACacheFolder() throws Exception {
		this.folderBefore = cacheFolder("folder").get(null);
		this.triedBefore = cacheFolder("folderTried").getBoolean(null);
		cacheFolder("folder").set(null, null);
		cacheFolder("folderTried").setBoolean(null, true);
	}

	@AfterEach
	void restoreTheCacheFolder() throws Exception {
		cacheFolder("folder").set(null, this.folderBefore);
		cacheFolder("folderTried").setBoolean(null, this.triedBefore);
	}

	private static Field cacheFolder(final String name) throws Exception {
		final Field field = TextureTranscoder.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	@Test
	void typesComeEarliestMadeFirstAndOnlyTheFirstUnitOfATypeCounts() {
		final MapTypeUsage usage = new MapTypeUsage("function main takes nothing returns nothing");
		usage.created(A, 1500);
		usage.created(B, 500);
		usage.created(A, 700);
		assertEquals(Arrays.asList(B, A), usage.typesByTick());
	}

	@Test
	void theOpeningStepsAndTheLateGameAreNotKept() {
		final MapTypeUsage usage = new MapTypeUsage("another script");
		usage.created(A, 0);
		usage.created(B, 1);
		usage.created(C, MapTypeUsage.MAX_TICK + 1);
		assertEquals(0, usage.typesByTick().size());
		usage.created(C, MapTypeUsage.MAX_TICK);
		assertEquals(Arrays.asList(C), usage.typesByTick());
	}

	/** Another engine in the same folder is writing: what stands under the plain temporary name is not this one's. */
	@Test
	void theCacheFilesAreKeptWhileAnotherEngineWritesTheirs(@TempDir final File cache) throws Exception {
		cacheFolder("folder").set(null, cache);
		for (final String name : new String[] { "script-type-usage.lst", "script-type-costs.lst", "blocks.tx" }) {
			assertTrue(new File(cache, name + ".tmp/other").mkdirs());
		}
		final MapTypeUsage usage = new MapTypeUsage("a script");
		usage.created(A, 700);
		usage.flush();
		assertEquals(Arrays.asList(A), new MapTypeUsage("a script").typesByTick());

		final Method writeCosts = MapViewerPrewarm.class.getDeclaredMethod("writeTypeCosts", Map.class);
		writeCosts.setAccessible(true);
		writeCosts.invoke(null, Collections.singletonMap("nogm", 5L));
		assertEquals("nogm 5\n", new String(
				Files.readAllBytes(new File(cache, "script-type-costs.lst").toPath()), StandardCharsets.UTF_8));

		final Method writeBlocks = TextureTranscoder.class.getDeclaredMethod("write", File.class,
				CompressedMips.class);
		writeBlocks.setAccessible(true);
		writeBlocks.invoke(null, new File(cache, "blocks.tx"), new CompressedMips(CompressedMips.FORMAT_RGB8_ETC2));
		// The magic number, the version, the format and a count of no levels.
		assertEquals(16, new File(cache, "blocks.tx").length());
		assertEquals(6, cache.list().length);
	}
}
