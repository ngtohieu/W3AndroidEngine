package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MusicPlayerLibGDX;
import com.hiveworkshop.rms.parsers.mdlx.mdl.MdlTokenInputStream;
import com.hiveworkshop.rms.util.BinaryReader;

import mpq.MPQArchive;
import mpq.util.Cryption;

/** The names custom maps give their files, in the ways all readers of files have to understand them. */
class NamesOfMapFilesTest {
	private static final String BASE = "war3mapImported\\Thing";
	private static final String[] PICTURES = { ".blp", ".tga", ".dds" };

	private interface Reader {
		boolean finds(DataSource data, String path) throws Exception;
	}

	private static final Reader VIEWER = (data, path) -> ModelViewer.lookupSource(data, path) != null;
	private static final Reader PICTURE = (data, path) -> ImageUtils.findPicture(data, path) != null;
	private static final Reader SOUND = (data, path) -> data
			.has(DataSourceFileHandle.resolveSoundPath(data, path));
	private static final Reader SCRIPT_SOUND = (data, path) -> data.has(UnitSound.resolveFilePath(data, path));
	private static final Reader MUSIC = (data, path) -> MusicPlayerLibGDX.findMusicFile(data, path) != null;
	private static final Reader TABLE = (data, path) -> AssetPathFallback.findExact(data, path) != null;

	@Test
	void everyReaderFindsAFileHoweverItsPathIsWritten() throws Exception {
		everySpelling("model", VIEWER, ".mdx");
		everySpelling("texture", VIEWER, ".blp");
		everySpelling("picture", PICTURE, ".blp");
		everySpelling("sound", SOUND, ".wav");
		everySpelling("sound of a script", SCRIPT_SOUND, ".wav");
		everySpelling("music", MUSIC, ".mp3");
		everySpelling("interface file", TABLE, ".fdf");
	}

	private static void everySpelling(final String kind, final Reader reader, final String extension)
			throws Exception {
		final DataSource data = archive(BASE + extension);
		final List<String> missed = new ArrayList<>();
		for (final String path : new String[] { BASE + extension, BASE.replace('\\', '/') + extension,
				BASE.replace("\\", "\\\\") + extension, BASE.replace("\\", "//") + extension, "\\" + BASE + extension,
				(BASE + extension).toUpperCase(), BASE + extension + " ", " " + BASE + extension + "\t" }) {
			if (!reader.finds(data, path)) {
				missed.add(path);
			}
		}
		assertEquals(Collections.emptyList(), missed, kind);
		assertTrue(!reader.finds(data, "war3mapImported\\Other" + extension), kind);
	}

	@Test
	void aPictureIsFoundInAnyOfItsFormats() throws Exception {
		for (final String there : PICTURES) {
			final DataSource data = archive(BASE + there);
			for (final String asked : PICTURES) {
				assertTrue(VIEWER.finds(data, BASE + asked), "texture " + asked + " for " + there);
				assertTrue(PICTURE.finds(data, BASE + asked), "picture " + asked + " for " + there);
			}
		}
	}

	@Test
	void aPictureThatIsThereAsNamedComesFirst() throws Exception {
		final DataSource data = archive(BASE + ".blp", BASE + ".tga", BASE + ".dds");
		for (final String asked : PICTURES) {
			assertEquals(BASE + asked, ModelViewer.lookupSource(data, BASE + asked));
			assertEquals(BASE + asked, ImageUtils.findPicture(data, BASE + asked));
		}
	}

	@Test
	void aPictureOfAnotherFormatIsRead() throws Exception {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put(BASE + ".tga", tga());
		final DataSource data = archive(files);
		for (final String asked : PICTURES) {
			assertEquals(1, ImageUtils.getAnyExtensionRgbaImage(data, BASE + asked, "texture", false).getWidth());
		}
		assertNull(ImageUtils.findPicture(archive(BASE + ".mdx"), BASE + ".mdx"), "a model is no picture");
	}

	@Test
	void aModelIsFoundAsTextAndAsBinary() throws Exception {
		assertTrue(VIEWER.finds(archive(BASE + ".mdx"), BASE + ".mdl"));
		assertTrue(VIEWER.finds(archive(BASE + ".mdl"), BASE + ".mdx"));
	}

	@Test
	void anExtensionIsPutOnTheNameAlone() {
		assertEquals("units\\a.mdx", War3MapViewer.mdx("units\\a.MDL "));
		assertEquals("units\\a.mdx", War3MapViewer.mdx("units\\a"));
		assertEquals("units\\a.v2.mdl", War3MapViewer.mdl(" units\\a.v2"));
		assertEquals("my.icons\\sword.blp", AssetPathFallback.withExtension("my.icons\\sword", ".blp"));
		assertEquals("my.icons/sword.blp", AssetPathFallback.withExtension("my.icons/sword.tga ", ".blp"));
		assertEquals(".blp", AssetPathFallback.withExtension("", ".blp"));
		assertEquals("", AssetPathFallback.withoutModelExtension(""));
	}

	@Test
	void anInterfaceFileIsReadUnderTheNamesOfItsList() throws Exception {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3mapImported\\ui.toc", "war3mapImported\\\\one.fdf \r\n\r\n".getBytes(StandardCharsets.UTF_8));
		files.put("war3mapImported\\one.fdf",
				"IncludeFile \"war3mapImported\\\\two.fdf\",\nFrame \"FRAME\" \"One\" { }"
						.getBytes(StandardCharsets.UTF_8));
		files.put("war3mapImported\\two.fdf", "Frame \"FRAME\" \"Two\" { }".getBytes(StandardCharsets.UTF_8));
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(archive(files), templates, "war3mapImported\\\\ui.toc");
		assertNotNull(templates.getFrame("One"));
		assertNotNull(templates.getFrame("Two"));
	}

	/** The archive's hash knows upper case for the letters of ASCII only. */
	@Test
	void aLetterOutsideAsciiIsHashedAsItIs() {
		for (final int type : new int[] { Cryption.MPQ_HASH_TABLE_OFFSET, Cryption.MPQ_HASH_NAME_A,
				Cryption.MPQ_HASH_NAME_B, Cryption.MPQ_HASH_FILE_KEY }) {
			assertEquals(Cryption.HashString("A\\\u00fcBER.BLP".getBytes(StandardCharsets.UTF_8), type),
					Cryption.HashString("a\\\u00fcber.blp", type));
		}
	}

	@Test
	void aModelFindsATextureWithLettersOutsideAscii() throws Exception {
		final String name = "\u043c\u0435\u0447 \u00fc.blp";
		for (final Charset charset : new Charset[] { StandardCharsets.UTF_8, Charset.forName("windows-1251") }) {
			final byte[] bytes = name.replace(charset == StandardCharsets.UTF_8 ? "" : "\u00fc", "").getBytes(charset);
			final byte[] archive = archiveOf(bytes, "x".getBytes(StandardCharsets.UTF_8));
			final DataSource data = open(archive);

			final byte[] field = Arrays.copyOf(bytes, 260);
			final String binary = new BinaryReader(ByteBuffer.wrap(field)).read(260);
			assertTrue(VIEWER.finds(data, binary), "binary model, " + charset);

			final byte[] text = Arrays.copyOf(new byte[] { '"' }, bytes.length + 2);
			System.arraycopy(bytes, 0, text, 1, bytes.length);
			text[bytes.length + 1] = '"';
			assertEquals(binary, new MdlTokenInputStream(ByteBuffer.wrap(text)).read(), "text model, " + charset);
			assertNotNull(data.getResourceAsStream(binary));
		}
	}

	@Test
	void aTextModelMayEndWithASlash() {
		assertNull(new MdlTokenInputStream(ByteBuffer.wrap("/".getBytes(StandardCharsets.UTF_8))).read());
	}

	/** An archive of one stored file whose name has the given bytes. */
	private static byte[] archiveOf(final byte[] name, final byte[] content) {
		final ByteBuffer archive = ByteBuffer.allocate(32 + content.length + 16 + 16).order(ByteOrder.LITTLE_ENDIAN);
		final int hashes = 32 + content.length;
		archive.putInt(0x1A51504D).putInt(32).putInt(archive.capacity()).putShort((short) 0).putShort((short) 3);
		archive.putInt(hashes).putInt(hashes + 16).putInt(1).putInt(1);
		archive.put(content);
		// The hashes of the name are taken from the bytes, whatever the letters they stand for.
		final byte[] upper = name.clone();
		for (int i = 0; i < upper.length; i++) {
			if ((upper[i] >= 'a') && (upper[i] <= 'z')) {
				upper[i] -= 32;
			}
		}
		final ByteBuffer hash = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
		hash.putInt(Cryption.HashString(upper, Cryption.MPQ_HASH_NAME_A));
		hash.putInt(Cryption.HashString(upper, Cryption.MPQ_HASH_NAME_B)).putInt(0).putInt(0).flip();
		final ByteBuffer block = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
		block.putInt(32).putInt(content.length).putInt(content.length).putInt(0x80000000).flip();
		final ByteBuffer out = ByteBuffer.allocate(16);
		Cryption.encryptData(hash, out, 16, Cryption.KEY_HASH_TABLE);
		archive.put(out.array());
		out.clear();
		Cryption.encryptData(block, out, 16, Cryption.KEY_BLOCK_TABLE);
		archive.put(out.array());
		return archive.array();
	}

	/** One white pixel, 24 bits. */
	private static byte[] tga() {
		final byte[] tga = new byte[21];
		tga[2] = 2;
		tga[12] = 1;
		tga[14] = 1;
		tga[16] = 24;
		Arrays.fill(tga, 18, 21, (byte) 0xFF);
		return tga;
	}

	private static DataSource archive(final String... names) throws Exception {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		for (final String name : names) {
			files.put(name, "x".getBytes(StandardCharsets.UTF_8));
		}
		return archive(files);
	}

	private static DataSource archive(final Map<String, byte[]> files) throws Exception {
		return open(TestArchive.archive(files));
	}

	private static DataSource open(final byte[] archive) throws Exception {
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(archive);
		return new CompoundDataSource(Arrays.asList(new MpqDataSource(new MPQArchive(channel), channel)));
	}
}
