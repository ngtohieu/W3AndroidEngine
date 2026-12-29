package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.util.ProgramLock;

class InterruptedImportTest {
	@TempDir
	File temp;

	@Test
	void anImportTheProcessDidNotOutliveIsToldOnce() {
		final File target = new File(this.temp, "data");
		DataPackage.noteImport(target, "p.zip");
		DataPackage.recover(target);
		assertEquals("p.zip", DataPackage.interruptedImport(target));
		assertNull(DataPackage.interruptedImport(target));
	}

	@Test
	void anImportThatEndedTellsNothing() {
		final File target = new File(this.temp, "data");
		DataPackage.noteImport(target, "p.zip");
		DataPackage.forgetImport(target);
		assertNull(DataPackage.interruptedImport(target));
	}

	@Test
	void aTargetOfItsOwnChoosingIsFoundAgainThroughTheStore() {
		final File target = new File(this.temp, "beside the zip");
		final DiskWorkTest.MemoryStore store = new DiskWorkTest.MemoryStore();
		assertNull(DataPackage.interruptedImport(store));
		DataPackage.noteImport(store, target, "p.zip");
		assertEquals("p.zip", DataPackage.interruptedImport(store));
		assertNull(DataPackage.interruptedImport(store));
	}

	private static void write(final File file, final String text) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private void importZip(final File target, final String... files) throws IOException {
		final File zip = new File(this.temp, "p.zip");
		try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
			for (final String file : files) {
				out.putNextEntry(new ZipEntry(file));
				out.write((file.equals(DataPackage.MARKER) ? "tool=T\ngameVersion=1\nentries=" + files.length + "\n" : "[A]\n")
						.getBytes(StandardCharsets.UTF_8));
				out.closeEntry();
			}
		}
		try (DataPackage dataPackage = DataPackage.open(zip)) {
			dataPackage.importInto(target, (bytes, total, count, of) -> {
			}, () -> false);
		}
	}

	/** The old files are removed and the new ones listed after the new data is in place, which takes a while. */
	@Test
	void anImportWhoseDataIsInPlaceIsNotToldAsCutOff() throws IOException {
		final File target = new File(this.temp, "data");
		DataPackage.noteImport(target, "p.zip");
		importZip(target, "ui/WorldEditGameStrings.txt", "units/UnitData.slk", DataPackage.MARKER);
		assertNull(DataPackage.interruptedImport(target));
		DataPackage.noteImport(target, "p.zip");
		importZip(target, "_de.w3mod/a.blp");
		assertNull(DataPackage.interruptedImport(target));
	}

	/** Whether the launcher asks before it finishes the import or after it. */
	@Test
	void aGraphicsSetTheNextStartAddsToItsEndIsNotToldAsCutOff() throws IOException {
		final File target = new File(this.temp, "data");
		importZip(target, "ui/WorldEditGameStrings.txt", "units/UnitData.slk", DataPackage.MARKER);
		write(new File(this.temp, "data.import-unpacking/_de.w3mod/a.blp"), "a");
		write(new File(this.temp, "data.import-merging"), "_de.w3mod/a.blp");
		DataPackage.noteImport(target, "set.zip");
		assertNull(DataPackage.interruptedImport(target));
		DataPackage.recover(target);
		assertTrue(new File(target, "_de.w3mod/a.blp").isFile());
		assertNull(DataPackage.interruptedImport(target));
	}

	@Test
	void anotherImportThatIsRefusedLeavesTheNoteOfTheOneUnderWay() throws InterruptedException {
		final File target = new File(this.temp, "data");
		DataPackage.noteImport(target, "first.zip");
		try (ProgramLock lock = ProgramLock.tryTake(target)) {
			final Thread other = new Thread(() -> {
				DataPackage.noteImport(target, "second.zip");
				DataPackage.forgetImport(target);
			});
			other.start();
			other.join();
		}
		assertEquals("first.zip", DataPackage.interruptedImport(target));
	}

	/** Game data can lie in the root of a drive; the import then says that it cannot be written. */
	@Test
	void aDriveHasNoPlaceForANote() {
		final File drive = new File(this.temp.getAbsoluteFile().toPath().getRoot().toString());
		DataPackage.noteImport(drive, "set.zip");
		DataPackage.forgetImport(drive);
		assertNull(DataPackage.interruptedImport(drive));
	}
}
