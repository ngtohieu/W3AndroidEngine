package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.lua.LuaMapScript;

/** A script that a protected or damaged map lists and cannot give is named in the error. */
class UnreadableScriptTest {
	@TempDir
	Path folder;

	private DataSource listedButUnreadable(final String name) throws IOException {
		Files.write(this.folder.resolve(name), "x = 1".getBytes(StandardCharsets.UTF_8));
		return new FolderDataSource(this.folder) {
			@Override
			public InputStream getResourceAsStream(final String filepath) {
				return null;
			}
		};
	}

	@Test
	void aLuaMapScriptIsNamed() throws IOException {
		final DataSource map = listedButUnreadable("war3map.lua");
		final IOException failure = assertThrows(IOException.class, () -> LuaMapScript.load(map, null, null));
		assertTrue(failure.getMessage().contains("war3map.lua"), failure.getMessage());
	}

	@Test
	void theScriptsReadAheadAreLeftToTheLoadingOneByOne() throws IOException {
		assertNull(ScriptFiles.read(listedButUnreadable("war3map.j"), new String[] { "war3map.j" }));
	}
}
