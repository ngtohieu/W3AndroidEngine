package net.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.warsmash.lan.LanTestSupport;
import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.maps.LanMapIndex;
import net.warsmash.lan.maps.MapTestFiles;
import net.warsmash.lan.protocol.LanProtocol;

class FileReplaceTest {
	@TempDir
	Path tmp;

	private final int[] tries = new int[1];

	private File partial() throws Exception {
		return Files.write(this.tmp.resolve("map.part"), new byte[] { 1, 2 }).toFile();
	}

	private FileReplace.Move heldFor(final int times) {
		return (from, to, options) -> {
			if (this.tries[0]++ < times) {
				throw new FileSystemException(to.getPath(), null, "used by another process");
			}
			Files.move(from.toPath(), to.toPath(), options);
		};
	}

	@Test
	void aFileAnotherProgramHoldsForAMomentIsReplacedOnWindows() throws Exception {
		final File file = this.tmp.resolve("map.w3x").toFile();
		FileReplace.replace(partial(), file, heldFor(5), true);
		assertArrayEquals(new byte[] { 1, 2 }, Files.readAllBytes(file.toPath()));
		assertEquals(6, this.tries[0]);
	}

	/** A map kept as a folder of its files: the scanner has one of the files in it open. */
	@Test
	void aFolderAnotherProgramHoldsForAMomentIsMovedOnWindows() throws Exception {
		final Path staging = Files.createDirectories(this.tmp.resolve("map.part"));
		Files.write(staging.resolve("war3map.j"), new byte[] { 1 });
		final File map = this.tmp.resolve("map.w3x").toFile();
		FileReplace.replace(staging.toFile(), map, heldFor(5), true);
		assertArrayEquals(new byte[] { 1 }, Files.readAllBytes(map.toPath().resolve("war3map.j")));
		assertEquals(6, this.tries[0]);
	}

	@Test
	void itIsNotTriedForeverNorWhereItCannotHelp() throws Exception {
		final File file = this.tmp.resolve("map.w3x").toFile();
		final File partial = partial();
		assertThrows(FileSystemException.class,
				() -> FileReplace.replace(partial, file, heldFor(Integer.MAX_VALUE), true));
		assertEquals(60, this.tries[0]);
		this.tries[0] = 0;
		assertThrows(FileSystemException.class, () -> FileReplace.replace(partial, file, heldFor(1), false));
		assertEquals(1, this.tries[0]);
		assertTrue(partial.delete());
		assertThrows(NoSuchFileException.class, () -> FileReplace.replace(partial, file));
	}

	@Test
	void aDiskWithoutAtomicMovesGetsAPlainOne() throws Exception {
		final File file = this.tmp.resolve("map.w3x").toFile();
		FileReplace.replace(partial(), file, (from, to, options) -> {
			if (options.length == 2) {
				throw new AtomicMoveNotSupportedException(from.getPath(), to.getPath(), "no");
			}
			Files.move(from.toPath(), to.toPath(), options);
		}, true);
		assertArrayEquals(new byte[] { 1, 2 }, Files.readAllBytes(file.toPath()));
	}

	@Test
	void theKeyOfAGameIsWrittenOverOneThatIsHeld() throws Exception {
		final File file = this.tmp.resolve("1.key").toFile();
		new RejoinKey(1, new byte[LanProtocol.TOKEN_BYTES], "old").save(file);
		LanTestSupport.whileHeld(file, () -> {
			new RejoinKey(1, new byte[LanProtocol.TOKEN_BYTES], "new").save(file);
			return null;
		});
		assertTrue(new String(Files.readAllBytes(file.toPath())).contains("new"));
	}

	@Test
	void whatTheIndexOfTheMapsKnowsIsWrittenOverOneThatIsHeld() throws Exception {
		final File cache = this.tmp.resolve("maps.txt").toFile();
		Files.write(cache.toPath(), new byte[0]);
		final File map = MapTestFiles.writeMap(this.tmp.resolve("One.w3x").toFile(), 100000, 1);
		LanTestSupport.whileHeld(cache, () -> {
			new LanMapIndex(cache, this.tmp.toFile()).describe(map);
			return null;
		});
		assertTrue(new String(Files.readAllBytes(cache.toPath())).contains("One.w3x"));
	}
}
