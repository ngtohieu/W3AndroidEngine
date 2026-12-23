package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;

class CliffMeshFileTest {
	/** A model cut before its geometry still reads as a model; the refusal names the file. */
	@Test
	void aCliffModelWithoutGeometryIsNamed(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("CliffsAAAB0.mdx"),
				"MDLXVERS\4\0\0\0\40\3\0\0".getBytes(StandardCharsets.ISO_8859_1));
		final IOException error = assertThrows(IOException.class,
				() -> new CliffMesh("CliffsAAAB0.mdx", new FolderDataSource(folder), null).load());
		assertTrue(error.getMessage().contains("CliffsAAAB0.mdx"), error.getMessage());
	}

	/** A map takes a few of the hundreds of cliff models, and each is a file of the game's archive. */
	@Test
	void aCliffModelNoCliffTakesIsNotRead() {
		final DataSource unread = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> {
					throw new AssertionError(method.getName());
				});
		new CliffMesh("CliffsAAAB0.mdx", unread, null).dispose();
	}
}
