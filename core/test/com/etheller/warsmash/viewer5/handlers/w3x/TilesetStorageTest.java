package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;

class TilesetStorageTest {
	@Test
	void theStorageIndexUnderATilesetsNameIsNotReadAsAnArchive() throws Exception {
		// The storage of 1.30 answers for the name of a folder with its index of the files.
		assertEquals(2, sourcesOf("TVFS index"));
	}

	@Test
	void aDamagedArchiveOfATilesetLeavesTheFolders() throws Exception {
		assertEquals(2, sourcesOf("cut off"));
	}

	private static int sourcesOf(final String stored) throws Exception {
		final DataSource storage = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> "getResourceAsStream".equals(method.getName())
						? new ByteArrayInputStream(stored.getBytes(StandardCharsets.US_ASCII))
						: null);
		final List<DataSource> sources = new ArrayList<>();
		War3MapViewer.addTileset(sources, storage, 'A');
		return sources.size();
	}
}
