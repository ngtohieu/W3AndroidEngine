package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.Collections;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.parsers.w3x.UnpackedMapRestore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CampaignUnlock;

/** Another process is writing the same file: what stands under a plain temporary name is not this one's to touch. */
class UniqueTempNameTest {
	@TempDir
	File folder;

	/** A folder with something in it, which can be neither written, moved over nor deleted. */
	private File taken(final String name) {
		final File other = new File(this.folder, name);
		assertTrue(new File(other, "other").mkdirs());
		return other;
	}

	private void assertOnly(final int files) {
		assertEquals(files, this.folder.list().length, String.join(", ", this.folder.list()));
	}

	private static byte[] bytes(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static String text(final File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}

	@Test
	void aSaveIsWritten() {
		taken("a.w3z.tmp");
		final File file = new File(this.folder, "a.w3z");
		assertTrue(CSaveStorage.writeAtomically(new FileHandle(file), out -> out.writeInt(1),
				patched -> patched.writeInt(2)));
		assertEquals(4, file.length());
		assertOnly(2);
	}

	@Test
	void theOpenedCampaignsAreWritten() {
		taken(CampaignUnlock.FILE + ".tmp");
		assertTrue(CampaignUnlock.write(this.folder, Collections.singleton("Human")));
		assertEquals(Collections.singleton("Human"), CampaignUnlock.read(this.folder));
		// Its copy is the third.
		assertOnly(3);
	}

	@Test
	void aProfileFileIsWritten() throws IOException {
		taken("progress.json.part");
		final File file = new File(this.folder, "progress.json");
		assertTrue(ProfileStorage.writeAtomically(file, bytes("new")));
		assertEquals("new", text(file));
		assertOnly(2);
	}

	@Test
	void theFilesOfAProfileAreCopiedAndOldLeftoversRemoved() throws IOException {
		final File from = new File(this.folder, "from");
		assertTrue(from.mkdirs());
		Files.write(new File(from, "a.w3z").toPath(), bytes("save"));
		final File to = new File(this.folder, "to");
		assertTrue(new File(to, "a.w3z.part/other").mkdirs());
		final File old = new File(to, "a.w3z." + UUID.randomUUID() + ".part");
		Files.write(old.toPath(), bytes("sa"));
		assertTrue(old.setLastModified(System.currentTimeMillis() - (25L * 60 * 60 * 1000)));
		ProfileStorage.copyTree(from, to, new File(this.folder, "conflicts"));
		assertEquals("save", text(new File(to, "a.w3z")));
		assertFalse(old.exists());
		assertEquals(2, to.list().length);
	}

	/** Bytes that are no map get as far as the check, which says so; a copy that fails is told as an input error. */
	@Test
	void anImportedMapOrCampaignIsCopied() {
		assertTrue(new File(this.folder, CustomContent.IMPORT_FOLDER + "/a.w3x.part/other").mkdirs());
		assertTrue(new File(this.folder, CustomCampaigns.FOLDER + "/a.w3n.part/other").mkdirs());
		assertEquals(CustomContent.Problem.UNREADABLE, assertThrows(CustomContent.ImportException.class,
				() -> CustomContent.importMap(this.folder, "a.w3x", new ByteArrayInputStream(bytes("no map")))).problem);
		assertEquals(CustomContent.Problem.UNREADABLE,
				assertThrows(CustomContent.ImportException.class, () -> CustomCampaigns.importCampaign(this.folder,
						"a.w3n", new ByteArrayInputStream(bytes("no campaign")))).problem);
		assertEquals(1, new File(this.folder, CustomCampaigns.FOLDER).list().length);
	}

	@Test
	void aProblemReportIsWritten() throws IOException {
		final ZoneId zone = ZoneId.of("UTC");
		final ProblemReport.Request request = new ProblemReport.Request();
		taken(ProblemReport.fileName(request.time, zone) + ".part");
		assertTrue(ProblemReport.write(request, this.folder, zone).file.isFile());
		assertOnly(2);
	}

	@Test
	void theMapOfADownloadedArchiveIsUnpacked() throws IOException {
		final File downloads = new File(this.folder, "Downloads");
		assertTrue(new File(downloads, "pack.zip.entry/other").mkdirs());
		final File zip = new File(downloads, "pack.zip");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			out.putNextEntry(new ZipEntry("a.w3x"));
			out.write(bytes("no map"));
			out.closeEntry();
		}
		assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(new File(this.folder, "content"), zip, "pack.zip"));
		assertEquals(2, downloads.list().length);
	}

	@Test
	void anotherProcessUnpackingTheSameMapKeepsItsFolder() throws IOException {
		final File other = taken("a.w3x.unpack");
		final File old = taken("a.w3x." + UUID.randomUUID() + ".unpack");
		assertTrue(old.setLastModified(System.currentTimeMillis() - (25L * 60 * 60 * 1000)));
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.write(bytes("war3map.j"));
		out.writeByte(0);
		out.writeLong(6);
		out.write(bytes("script"));
		final File map = new File(this.folder, "a.w3x");
		Files.write(map.toPath(), bytes.toByteArray());
		assertTrue(UnpackedMapRestore.restoreInPlace(map));
		assertEquals("script", text(new File(map, "war3map.j")));
		assertTrue(new File(other, "other").isDirectory());
		assertFalse(old.exists(), "What a stopped process left is removed");
	}

	/** A letter that is half of a pair cannot be written, which stands for a disk that fills up half way. */
	@Test
	void keysThatCannotBeWrittenLeaveTheEarlierOnes() throws IOException {
		final File file = new File(this.folder, CustomKeys.FILE);
		final CustomKeys keys = new CustomKeys(false);
		keys.set("hfoo", CustomKeys.HOTKEY, "F");
		keys.write(file);
		final String before = text(file);
		assertEquals("[hfoo]\r\nHotkey=F\r\n\r\n// End\r\n", before);
		keys.set("hpea", CustomKeys.HOTKEY, "\ud800");
		assertThrows(IOException.class, () -> keys.write(file));
		assertEquals(before, text(file));
		assertTrue(text(new File(this.folder, CustomKeys.FILE + ".bak")).startsWith(before));
		assertOnly(2);
	}

	/** A second name of the old file still holds the old content when the file was replaced and not written into. */
	private File secondName(final File file) throws IOException {
		Files.write(file.toPath(), bytes("old"));
		final File second = new File(this.folder, "second-name");
		Files.createLink(second.toPath(), file.toPath());
		return second;
	}

	@Test
	void theKeyLayoutIsReplacedWhole() throws IOException {
		final File keys = new File(this.folder, CustomKeys.FILE);
		final File second = secondName(CustomKeys.layoutFile(keys));
		assertTrue(CustomKeys.writeLayout(keys, true));
		assertTrue(CustomKeys.gridLayout(keys, null));
		assertEquals("old", text(second));
	}

	@Test
	void theNoteOfAnImportIsReplacedWhole() throws IOException {
		final File target = new File(this.folder, "GameData");
		GameImport.rememberSource(target, "/first");
		final File note = this.folder.listFiles()[0];
		final File second = secondName(note);
		GameImport.rememberSource(target, "/second");
		assertEquals("/second", text(note));
		assertEquals("old", text(second));
	}

	@Test
	void theListOfAnOldPackageIsReplacedWhole() throws IOException {
		final File second = secondName(new File(this.folder, DataManifest.PENDING_REMOVAL));
		DataManifest.removePackageFiles(this.folder, Collections.singletonList("units/a.txt"));
		assertEquals("old", text(second));
	}
}
