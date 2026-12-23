package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;

import net.warsmash.map.Crc32c;

/** The host's map is looked for among the downloaded ones of its name, and none of those looked at stays open. */
class DownloadedMapLookupTest {
	private static final Path OPEN_FILES = Paths.get("/proc/self/fd");
	@TempDir
	File temp;
	private DataSource data;
	private File downloads;
	private String lookupName;

	@BeforeEach
	void twoMapsOfOneName() throws Exception {
		this.data = new FolderDataSource(Files.createDirectories(new File(this.temp, "data").toPath()));
		this.downloads = Files.createDirectories(new File(this.temp, "downloads").toPath()).toFile();
		this.lookupName = this.downloads + File.separator + "Arena.w3x";
		Files.write(new File(this.downloads, "Arena.w3x").toPath(), emptyArchive(1));
		Files.write(new File(this.downloads, "Arena~1.w3x").toPath(), emptyArchive(2));
	}

	@Test
	void theMapWithTheHostsChecksumIsFound() throws Exception {
		assertEquals("Arena.w3x", lookUp(checksum(emptyArchive(1))));
		assertEquals("Arena~1.w3x", lookUp(checksum(emptyArchive(2))));
	}

	@Test
	void aMapThatIsNotThereGetsTheFirstFreeName() throws Exception {
		assertEquals("Arena~2.w3x", lookUp(checksum(emptyArchive(3))));
		assertFalse(new File(this.downloads, "Arena~2.w3x").exists());
	}

	@Test
	void aFileThatIsNoMapIsPassedOver() throws Exception {
		Files.write(new File(this.downloads, "Arena.w3x").toPath(), new byte[600]);
		assertEquals("Arena~1.w3x", lookUp(checksum(emptyArchive(2))));
	}

	@Test
	void noMapLookedAtStaysOpen() throws Exception {
		assumeTrue(Files.isDirectory(OPEN_FILES));
		lookUp(checksum(emptyArchive(2)));
		lookUp(checksum(emptyArchive(3)));
		assertEquals(List.of(), openDownloads());
	}

	private String lookUp(final long checksum) {
		return MenuBattleNetServerListener.findDownloadedMap(this.data, this.lookupName, checksum).getName();
	}

	private List<String> openDownloads() throws IOException {
		final List<String> open = new ArrayList<>();
		try (DirectoryStream<Path> descriptors = Files.newDirectoryStream(OPEN_FILES)) {
			for (final Path descriptor : descriptors) {
				if (Files.isSymbolicLink(descriptor)) {
					final Path file = Files.readSymbolicLink(descriptor);
					if (file.startsWith(this.downloads.toPath().toRealPath())) {
						open.add(file.getFileName().toString());
					}
				}
			}
		}
		return open;
	}

	private static long checksum(final byte[] file) {
		final Crc32c checksum = new Crc32c();
		checksum.update(file, 0, file.length);
		return checksum.getValue();
	}

	/** An archive with a header and an empty hash table; the bytes after them tell one from another. */
	private static byte[] emptyArchive(final int mark) {
		final int hashes = 16;
		final int size = 32 + (hashes * 16) + 4;
		final ByteBuffer archive = ByteBuffer.allocate(512 + size).order(ByteOrder.LITTLE_ENDIAN);
		archive.position(512);
		archive.putInt(0x1A51504D).putInt(32).putInt(size).putShort((short) 0).putShort((short) 3);
		archive.putInt(32).putInt(32 + (hashes * 16)).putInt(hashes).putInt(0);
		archive.position((512 + size) - 4);
		archive.putInt(mark);
		return archive.array();
	}
}
