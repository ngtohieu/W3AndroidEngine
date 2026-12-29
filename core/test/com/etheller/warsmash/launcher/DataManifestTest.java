package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.CRC32;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.Waiting;

/** The package manifest (format 2), the old marker, and the check of a package against its files. */
class DataManifestTest {
	@TempDir
	File temp;

	private static void write(final File file, final String text) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private static String crc(final byte[] bytes) {
		final CRC32 crc = new CRC32();
		crc.update(bytes, 0, bytes.length);
		return String.format(Locale.ROOT, "%08x", crc.getValue());
	}

	/** A package of two game files as the packer writes it; returns the folder. */
	private File packageFolder(final String rules, final String features, final int format) throws IOException {
		final File folder = new File(this.temp, "data");
		write(new File(folder, "ui/worldeditgamestrings.txt"), "[WorldEditStrings]\n");
		write(new File(folder, "units/unit data.slk"), "ID;PWXL;N;E\n");
		final StringBuilder list = new StringBuilder();
		for (final String path : Arrays.asList("ui/worldeditgamestrings.txt", "units/unit data.slk")) {
			final byte[] bytes = Files.readAllBytes(new File(folder, path).toPath());
			list.append(path).append(' ').append(bytes.length).append(' ').append(crc(bytes)).append('\n');
		}
		final byte[] listBytes = list.toString().getBytes(StandardCharsets.UTF_8);
		Files.write(new File(folder, DataManifest.FILE_LIST).toPath(), listBytes);
		write(new File(folder, DataManifest.MANIFEST),
				"format=" + format + "\npacker=w3-packer 0.1.0\ntool=Warsmash launcher\nrules=" + rules
						+ "\nsource=mpq\ngameVersion=1.27.1.7085\nsourceBuild=7085\nedition=roc+tft\nlocale=esES\n"
						+ (features.isEmpty() ? "" : "features=" + features + "\n")
						+ "profile=full-classic\nentries=5\nchecksum=crc32:" + crc(listBytes) + "\n");
		write(new File(folder, DataPackage.MARKER), "tool=Warsmash launcher\ngameVersion=1.27.1.7085\nentries=5\n");
		return folder;
	}

	@Test
	void readsEveryFieldOfFormatTwo() throws IOException {
		final DataManifest manifest = DataManifest.read(packageFolder("classic=1,strings=3", "reforgedUI,movies", 2));
		assertNotNull(manifest);
		assertEquals(2, manifest.format);
		assertEquals("w3-packer 0.1.0", manifest.packer);
		assertEquals(Integer.valueOf(1), manifest.rules.get("classic"));
		assertEquals(Integer.valueOf(3), manifest.rules.get("strings"));
		assertEquals("mpq", manifest.source);
		assertEquals("1.27.1.7085", manifest.gameVersion);
		assertEquals("7085", manifest.sourceBuild);
		assertEquals(DataManifest.EDITION_ROC_TFT, manifest.edition);
		assertFalse(manifest.isReignOfChaosOnly());
		assertEquals("esES", manifest.locale);
		assertTrue(manifest.hasFeature(DataManifest.FEATURE_REFORGED_UI));
		assertTrue(manifest.hasFeature(DataManifest.FEATURE_MOVIES));
		assertFalse(manifest.hasFeature(DataManifest.FEATURE_ACHIEVEMENTS));
		assertEquals(5, manifest.entries);
		assertTrue(manifest.formatKnown());
	}

	@Test
	void anOldMarkerIsStillReadWithTheFieldsItHas() throws IOException {
		final File folder = new File(this.temp, "old");
		write(new File(folder, DataPackage.MARKER),
				"tool=Reforged Extractor toolkit 0.2.0\ngameVersion=3.0.1\nprofile=full-classic\nlocale=enUS\nentries=3\n");
		final DataManifest manifest = DataManifest.read(folder);
		assertNotNull(manifest);
		assertEquals(DataManifest.MARKER_FORMAT, manifest.format);
		assertEquals("3.0.1", manifest.gameVersion);
		assertEquals("enUS", manifest.locale);
		assertEquals("", manifest.edition);
		assertTrue(manifest.features.isEmpty());
		assertTrue(manifest.outdatedStages("classic=5").isEmpty());
		assertEquals(DataManifest.State.OK, manifest.check(folder, "classic=5", true).state);
	}

	@Test
	void aFolderWithNeitherHasNoManifest() {
		assertNull(DataManifest.read(this.temp));
	}

	@Test
	void aReignOfChaosPackageSaysSo() throws IOException {
		final DataManifest manifest = DataManifest
				.parse(new java.io.ByteArrayInputStream("format=2\nedition=roc\n".getBytes(StandardCharsets.UTF_8)), false);
		assertTrue(manifest.isReignOfChaosOnly());
		assertEquals(-1, manifest.entries);
		assertEquals(Collections.emptyMap(), manifest.rules);
	}

	@Test
	void aWholePackageChecksOk() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		final DataManifest.Check check = DataManifest.read(folder).check(folder, "classic=1", true);
		assertEquals(DataManifest.State.OK, check.state);
	}

	@Test
	void aNewerFormatNeedsANewerApp() throws IOException {
		final File folder = packageFolder("classic=1", "", 3);
		final DataManifest manifest = DataManifest.read(folder);
		assertFalse(manifest.formatKnown());
		final DataManifest.Check check = manifest.check(folder, "classic=1", false);
		assertEquals(DataManifest.State.UNUSABLE, check.state);
		assertEquals(DataManifest.Problem.FORMAT_TOO_NEW, check.problem);
	}

	@Test
	void aStageOfANewerPackerMakesThePackageOutdated() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		final DataManifest.Check check = DataManifest.read(folder).check(folder, "classic=2,strings=1", false);
		assertEquals(DataManifest.State.STAGE_OUTDATED, check.state);
		assertEquals("classic,strings", check.detail);
	}

	@Test
	void aMissingFileMakesThePackageUnusable() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		new File(folder, "units/unit data.slk").delete();
		final DataManifest.Check check = DataManifest.read(folder).check(folder, "classic=1", false);
		assertEquals(DataManifest.State.UNUSABLE, check.state);
		assertEquals(DataManifest.Problem.FILE_MISSING, check.problem);
		assertEquals("units/unit data.slk", check.detail);
	}

	@Test
	void aChangedFileIsFoundByTheDeepCheckOnly() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		write(new File(folder, "ui/worldeditgamestrings.txt"), "[WorldEditStrinGS]\n");
		final DataManifest manifest = DataManifest.read(folder);
		assertEquals(DataManifest.State.OK, manifest.check(folder, "classic=1", false).state);
		final DataManifest.Check deep = manifest.check(folder, "classic=1", true);
		assertEquals(DataManifest.Problem.FILE_CHANGED, deep.problem);
	}

	@Test
	void aChangedFileListDoesNotMatchTheChecksum() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		final File list = new File(folder, DataManifest.FILE_LIST);
		Files.write(list.toPath(), (new String(Files.readAllBytes(list.toPath()), StandardCharsets.UTF_8) + "x 1 00000000\n")
				.getBytes(StandardCharsets.UTF_8));
		final DataManifest.Check check = DataManifest.read(folder).check(folder, "classic=1", false);
		assertEquals(DataManifest.Problem.FILE_LIST, check.problem);
	}

	@Test
	void aPointerWrittenOverAPackageTakesOnlyThePackagesFiles() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		write(new File(folder, "Maps/mine.w3x"), "the player's map");
		write(new File(folder, "units/own notes.txt"), "kept");
		final File outside = new File(this.temp, "outside.txt");
		write(outside, "not ours");
		Files.write(new File(folder, DataManifest.FILE_LIST).toPath(), (new String(
				Files.readAllBytes(new File(folder, DataManifest.FILE_LIST).toPath()), StandardCharsets.UTF_8)
				+ "../outside.txt 8 00000000\n").getBytes(StandardCharsets.UTF_8));
		final java.util.List<String> listed = DataManifest.listedFiles(folder);
		assertEquals(3, listed.size());
		assertEquals("units/unit data.slk", listed.get(1));
		write(new File(folder, DataManifest.MANIFEST), "format=2\nkind=pointer\nlocation=/somewhere\n");
		assertEquals(4, DataManifest.removePackageFiles(folder, listed));
		assertTrue(outside.isFile());
		assertTrue(new File(folder, DataManifest.MANIFEST).isFile());
		assertFalse(new File(folder, "ui").exists());
		assertFalse(new File(folder, DataManifest.FILE_LIST).exists());
		assertFalse(new File(folder, DataPackage.MARKER).exists());
		assertTrue(new File(folder, "Maps/mine.w3x").isFile());
		assertTrue(new File(folder, "units/own notes.txt").isFile());
		assertFalse(new File(folder, "units/unit data.slk").exists());
		assertTrue(DataManifest.listedFiles(folder).isEmpty());
		assertFalse(new File(folder, DataManifest.PENDING_REMOVAL).exists());
	}

	@Test
	void aLinkInTheListIsDeletedAndNeverFollowedOutOfTheFolder() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		final File outside = new File(this.temp, "outside.txt");
		write(outside, "not ours");
		final File outsideFolder = new File(this.temp, "elsewhere");
		write(new File(outsideFolder, "kept.txt"), "not ours either");
		try {
			Files.createSymbolicLink(new File(folder, "link.txt").toPath(), outside.toPath());
			Files.createSymbolicLink(new File(folder, "folderlink").toPath(), outsideFolder.toPath());
		}
		catch (final IOException | UnsupportedOperationException | SecurityException e) {
			Assumptions.assumeTrue(false, "symbolic links are not allowed here: " + e);
		}
		write(new File(folder, DataManifest.MANIFEST), "format=2\nkind=pointer\nlocation=/somewhere\n");
		final List<String> listed = Arrays.asList("link.txt", "folderlink/kept.txt", "folderlink");
		final List<String> log = new ArrayList<>();
		DataManifest.removePackageFiles(folder, listed, log::add);
		assertTrue(outside.isFile());
		assertEquals("not ours", new String(Files.readAllBytes(outside.toPath()), StandardCharsets.UTF_8));
		assertTrue(new File(outsideFolder, "kept.txt").isFile());
		assertFalse(Files.exists(new File(folder, "link.txt").toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS));
		assertFalse(Files.exists(new File(folder, "folderlink").toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS));
		assertEquals(1, log.size());
		assertTrue(log.get(0).startsWith("old package files removed: "));
	}

	@Test
	void aRemovalTheProcessDidNotFinishGoesOnFromTheKeptList() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		write(new File(folder, DataManifest.PENDING_REMOVAL), "units/unit data.slk\nui/worldeditgamestrings.txt\n");
		write(new File(folder, DataManifest.MANIFEST), "format=2\nkind=pointer\nlocation=/somewhere\n");
		final List<String> log = new ArrayList<>();
		assertEquals(4, DataManifest.resumePackageRemoval(folder, log::add));
		assertFalse(new File(folder, "units").exists());
		assertFalse(new File(folder, DataManifest.PENDING_REMOVAL).exists());
		assertEquals(0, DataManifest.resumePackageRemoval(folder, log::add));
	}

	@Test
	void aKeptListOfAFolderThatHoldsAPackageAgainIsDroppedUntouched() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		write(new File(folder, DataManifest.PENDING_REMOVAL), "units/unit data.slk\n");
		assertEquals(0, DataManifest.resumePackageRemoval(folder, line -> {
		}));
		assertTrue(new File(folder, "units/unit data.slk").isFile());
		assertFalse(new File(folder, DataManifest.PENDING_REMOVAL).exists());
	}

	@Test
	void aRemovalLeavesTheFolderAloneWhileABuildIsUnderWay() throws IOException {
		final File folder = packageFolder("classic=1", "", 2);
		write(new File(folder, DataManifest.PENDING_REMOVAL), "units/unit data.slk\n");
		write(new File(folder, DataManifest.MANIFEST), "format=2\nkind=pointer\nlocation=/somewhere\n");
		assertEquals(0, DataManifest.resumePackageRemoval(folder, line -> {
		}, () -> true));
		assertTrue(new File(folder, "units/unit data.slk").isFile());
		assertTrue(new File(folder, DataManifest.PENDING_REMOVAL).isFile());
		assertTrue(DataManifest.resumePackageRemoval(folder, line -> {
		}, () -> false) > 0);
		assertFalse(new File(folder, "units/unit data.slk").exists());
	}

	@Test
	void aBuildThatPlansWaitsForARunningRemoval() throws Exception {
		final File folder = packageFolder("classic=1", "", 2);
		write(new File(folder, DataManifest.PENDING_REMOVAL), "units/unit data.slk\n");
		write(new File(folder, DataManifest.MANIFEST), "format=2\nkind=pointer\nlocation=/somewhere\n");
		final java.util.concurrent.CountDownLatch inside = new java.util.concurrent.CountDownLatch(1);
		final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		final Thread removal = new Thread(() -> DataManifest.resumePackageRemoval(folder, line -> {
		}, () -> {
			inside.countDown();
			try {
				release.await();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			return false;
		}));
		removal.start();
		assertTrue(inside.await(Waiting.LIMIT_SECONDS, java.util.concurrent.TimeUnit.SECONDS));
		final boolean[] passed = new boolean[1];
		final Thread planning = new Thread(() -> {
			DataManifest.awaitRemoval();
			passed[0] = true;
		});
		planning.start();
		planning.join(300);
		assertFalse(passed[0]);
		release.countDown();
		planning.join();
		removal.join();
		assertTrue(passed[0]);
	}
}
