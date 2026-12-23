package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;

/** The launcher's words from game data whose string lists are damaged or missing. */
class GlueTextTest {
	@TempDir
	Path temp;

	private void write(final String path, final String text) throws IOException {
		final File file = this.temp.resolve(path.replace('\\', '/')).toFile();
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	/** The game data with a list that breaks off after the text it starts with, as one in a damaged archive does. */
	private DataSource damaged(final String damaged, final String start) {
		return new FolderDataSource(this.temp) {
			@Override
			public InputStream getResourceAsStream(final String path) throws IOException {
				if (!path.equals(damaged)) {
					return super.getResourceAsStream(path);
				}
				return new SequenceInputStream(new ByteArrayInputStream(start.getBytes(StandardCharsets.UTF_8)),
						new InputStream() {
							@Override
							public int read() throws IOException {
								throw new IOException("damaged");
							}
						});
			}
		};
	}

	@Test
	void aDamagedListLeavesTheWordsOfTheOthers() throws IOException {
		for (final String path : SkinArt.STRING_FILES) {
			write(path, "");
		}
		final String last = SkinArt.STRING_FILES[SkinArt.STRING_FILES.length - 1];
		write(last, "StringList {\n\tCANCEL \"Cancel\",\n}\n");
		final Map<String, String> found = GlueText.read(damaged(SkinArt.STRING_FILES[0], "StringList {\n"));
		assertEquals("{CANCEL=Cancel}", found.toString());
	}

	@Test
	void dataWithoutTheFirstListHasNoWords() throws IOException {
		assertNull(GlueText.read(new FolderDataSource(this.temp)));
	}
}
