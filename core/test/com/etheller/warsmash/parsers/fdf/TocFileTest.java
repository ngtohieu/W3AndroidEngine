package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;

/**
 * A TOC file names one interface file per line; a file it names that is not there is passed over and the rest are
 * read.
 */
class TocFileTest {
	@Test
	void missingFilesArePassedOver() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf\r\nMissing.fdf\r\n\r\nB.fdf\r\nC.fdf");
		files.put("A.fdf", "Frame \"FRAME\" \"AFrame\" {\n}\n");
		files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
		files.put("C.fdf", "Frame \"FRAME\" \"CFrame\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNotNull(templates.getFrame("AFrame"));
		assertNotNull(templates.getFrame("BFrame"));
		assertNotNull(templates.getFrame("CFrame"));
		assertNull(templates.getFrame("Missing"));
	}

	/** A file that ends in the middle is given up there; what stands before it and the other files are read. */
	@Test
	void aDamagedFileDoesNotStopTheOthers() throws IOException {
		final String[] damaged = { "Frame \"FRAME\"", "StringList {\n A", "Frame \"FRAME\" \"X\" {\n SetPoint TOP",
				"IncludeFile", "Frame \"FRAME\" \"X\" {\n SetPoint NOWHERE, \"Y\", TOP, 0.0, 0.0,\n}\n" };
		for (final String text : damaged) {
			final Files files = new Files();
			files.put("Test.toc", "A.fdf\r\nB.fdf");
			files.put("A.fdf", "Frame \"FRAME\" \"Before\" {\n}\n" + text);
			files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
			final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
			GameUI.readTOCFile(files, templates, "Test.toc");
			assertNotNull(templates.getFrame("Before"), text);
			assertNotNull(templates.getFrame("BFrame"), text);
		}
	}

	/** Files that include each other, or one that is not there, end neither the reading nor the file. */
	@Test
	void anIncludeThatCannotBeReadIsPassedOver() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf");
		files.put("A.fdf", "IncludeFile \"b.FDF\",\nIncludeFile \"Missing.fdf\",\nFrame \"FRAME\" \"AFrame\" {\n}\n");
		files.put("b.FDF", "IncludeFile \"A.fdf\",\nFrame \"FRAME\" \"BFrame\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNotNull(templates.getFrame("AFrame"));
		assertNotNull(templates.getFrame("BFrame"));
	}

	/** A frame whose parent template is in no loaded file is built from its own fields; the files after it are read. */
	@Test
	void aMissingParentTemplateLeavesTheFrameWithoutInheritance() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf\r\nB.fdf");
		files.put("A.fdf", "Frame \"BUTTON\" \"Lone\" INHERITS \"NoSuchTemplate\" {\n  Width 0.25,\n}\n"
				+ "Frame \"BUTTON\" \"LoneWithChildren\" INHERITS WITHCHILDREN \"NoSuchTemplate\" {\n  Width 0.5,\n}\n");
		files.put("B.fdf", "Frame \"FRAME\" \"After\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertEquals(Float.valueOf(0.25f), templates.getFrame("Lone").getFloat("Width"));
		assertEquals(Float.valueOf(0.5f), templates.getFrame("LoneWithChildren").getFloat("Width"));
		assertNotNull(templates.getFrame("After"));
	}

	/** Cut or changed at any place, a list and a definition file cost what does not read and nothing else. */
	@Test
	void aFileDamagedAnywhereEndsInWhatReads() throws IOException {
		final String toc = "A.fdf\r\nB.fdf\r\n";
		final String fdf = "StringList {\n KEY \"text\",\n}\nFrame \"FRAME\" \"AFrame\" INHERITS \"Other\" {\n Width 0.25,\n"
				+ " SetPoint TOP, \"BFrame\", BOTTOM, 0.0, -0.1,\n Texture \"T\" { File \"a.blp\", }\n}\n";
		for (int at = 0; at < fdf.length(); at++) {
			for (final String other : new String[] { null, "", "\"", "{", "}", "\0", "99999999999999999999" }) {
				final Files files = new Files();
				files.put("Test.toc", damage(toc, at % toc.length(), other));
				files.put("Whole.toc", toc);
				files.put("A.fdf", damage(fdf, at, other));
				files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
				final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
				GameUI.readTOCFile(files, templates, "Test.toc");
				GameUI.readTOCFile(files, templates, "Whole.toc");
				assertNotNull(templates.getFrame("BFrame"), at + ": " + other);
			}
		}
	}

	private static String damage(final String text, final int at, final String other) {
		return other == null ? text.substring(0, at) : text.substring(0, at) + other + text.substring(at + 1);
	}

	private static final class Files implements DataSource {
		private final Map<String, byte[]> files = new HashMap<>();

		private void put(final String path, final String text) {
			this.files.put(path, text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final byte[] bytes = this.files.get(filepath);
			return bytes == null ? null : new ByteArrayInputStream(bytes);
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final byte[] bytes = this.files.get(path);
			return bytes == null ? null : ByteBuffer.wrap(bytes);
		}

		@Override
		public boolean has(final String filepath) {
			return this.files.containsKey(filepath);
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
