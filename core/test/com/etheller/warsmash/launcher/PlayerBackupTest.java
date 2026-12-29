package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.PlayerBackup.BackupException;
import com.etheller.warsmash.launcher.PlayerBackup.Problem;

/** The player's files, profiles and settings in one file, and back. */
class PlayerBackupTest {
	@TempDir
	File temp;

	private static final class Device {
		final File root;
		final File ini;
		final ProfileStorageTest.MemoryStore engine = new ProfileStorageTest.MemoryStore();
		final ProfileStorageTest.MemoryStore launcher = new ProfileStorageTest.MemoryStore();
		final Profiles profiles;
		final PlayerBackup backup;

		Device(final File folder, final String platform) throws IOException {
			this.root = new File(folder, "player");
			this.ini = new File(folder, "warsmash.ini");
			this.root.mkdirs();
			this.profiles = new Profiles(this.engine, this.launcher, new File(this.root, "Save"));
			this.backup = new PlayerBackup(this.root, this.profiles, this.ini, platform);
		}

		void file(final String name, final String content) throws IOException {
			final File file = new File(this.root, name);
			file.getParentFile().mkdirs();
			Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
		}

		Map<String, String> files() throws IOException {
			final Map<String, String> files = new TreeMap<>();
			try (Stream<Path> all = Files.walk(this.root.toPath())) {
				for (final Path path : all.filter(Files::isRegularFile).collect(Collectors.toList())) {
					files.put(this.root.toPath().relativize(path).toString().replace('\\', '/'),
							new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
				}
			}
			return files;
		}
	}

	private Device from;
	private Device to;

	@BeforeEach
	void devices() throws IOException {
		this.from = new Device(new File(this.temp, "from"), "android");
		this.from.file("Save/Jaina/Tale.w3z", "saved game");
		this.from.file("Save/Jaina/Options.dat", "options");
		this.from.file("Save/Jaina/Tale.w3z.lock", "");
		this.from.file("Save/.deleted-Arthas", "");
		this.from.file("Save/.deleted.Old/x.w3z", "gone");
		this.from.file("Replay/one.w3g", "replay");
		this.from.file("CustomMapData/codes/a.txt", "code");
		this.from.file("CustomKeys.txt", "[AHbz]\nHotkey=Q\n");
		this.from.file("other.log", "log");
		new File(this.from.root, "Replay/one.w3g").setLastModified(1_600_000_000_000L);
		this.from.profiles.writeNames(Arrays.asList("Jaina", "Thrall"));
		this.from.engine.edit().putString("CurrentProfile", "Thrall").putString(CustomKeys.KEY_LAYOUT, "grid").commit();
		this.from.launcher.edit().putInt(Profiles.key("Jaina", "portrait"), 3).putBoolean(LauncherKeys.KEY_MUSIC, false)
				.putString(LauncherKeys.KEY_DIFFICULTY, "hard").putInt(LauncherKeys.KEY_RENDER_SCALE, 80)
				.putString(LauncherKeys.KEY_RETURN_PAGE, "x").commit();
		Files.write(this.from.ini.toPath(), ("[DataSources]\nPath00=/sdcard/data\n[Touch]\nScheme=arena\n"
				+ "[CustomContent]\nFolder=/sdcard/maps\n[Graphics]\nHdr=1\n").getBytes(StandardCharsets.UTF_8));

		this.to = new Device(new File(this.temp, "to"), "android");
		this.to.file("Save/Uther/Mine.w3z", "mine");
		this.to.file("Replay/two.w3g", "two");
		this.to.file("CustomKeys.txt", "mine");
		this.to.file("CustomKeys.layout", "classic");
		this.to.file("profiles.txt", "stale");
		this.to.profiles.writeNames(Arrays.asList("Uther", "Muradin", "Kael"));
		this.to.launcher.edit().putInt(Profiles.key("Uther", "portrait"), 5).putString(LauncherKeys.KEY_SAVE, "Mine")
				.putString(LauncherKeys.KEY_GRAPHICS, "Low").commit();
		Files.write(this.to.ini.toPath(), ("[DataSources]\nPath00=/other\n[Touch]\nScheme=game\nHoldMs=9\n"
				+ "[CustomContent]\nFolder=/mine\n").getBytes(StandardCharsets.UTF_8));
	}

	private byte[] backup() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		this.from.backup.write(bytes);
		return bytes.toByteArray();
	}

	private void assertRestored() throws IOException {
		assertEquals(new TreeMap<>(Map.of("Save/Jaina/Tale.w3z", "saved game", "Save/Jaina/Options.dat", "options",
				"Replay/one.w3g", "replay", "CustomMapData/codes/a.txt", "code", "CustomKeys.txt", "[AHbz]\nHotkey=Q\n")),
				this.to.files());
		assertEquals(1_600_000_000_000L, new File(this.to.root, "Replay/one.w3g").lastModified());
		assertFalse(new File(this.to.root, ".restore").exists());
		assertEquals(Arrays.asList("Jaina", "Thrall"), this.to.profiles.names());
		assertEquals("Thrall", this.to.profiles.current());
		assertEquals(3, this.to.profiles.portrait("Jaina"));
		assertFalse(this.to.launcher.contains(Profiles.key("Uther", "portrait")));
		assertFalse(this.to.launcher.contains(LauncherKeys.KEY_SAVE), "a saved game of the old profile");
		assertEquals("grid", this.to.engine.getString(CustomKeys.KEY_LAYOUT, ""));
		assertFalse(this.to.launcher.getBoolean(LauncherKeys.KEY_MUSIC, true));
		assertEquals("hard", this.to.launcher.getString(LauncherKeys.KEY_DIFFICULTY, ""));
		assertFalse(this.to.launcher.contains(LauncherKeys.KEY_RETURN_PAGE));
	}

	@Test
	void aBackupTakesThePlaceOfWhatIsThere() throws IOException {
		final byte[] zip = backup();
		this.to.backup.restore(() -> new ByteArrayInputStream(zip));
		assertRestored();
		assertEquals(80, this.to.launcher.getInt(LauncherKeys.KEY_RENDER_SCALE, 100));
		assertFalse(this.to.launcher.contains(LauncherKeys.KEY_GRAPHICS), "never chosen there");
		final List<String> ini = Files.readAllLines(this.to.ini.toPath());
		assertTrue(ini.containsAll(Arrays.asList("Path00=/other", "Folder=/mine", "Scheme=arena", "Hdr=1")), ini.toString());
		assertFalse(ini.contains("HoldMs=9") || ini.contains("Scheme=game") || ini.contains("Folder=/sdcard/maps"),
				ini.toString());
	}

	@Test
	void theControlsAndGraphicsOfAnotherKindOfDeviceStayThere() throws IOException {
		final byte[] zip = backup();
		final byte[] before = Files.readAllBytes(this.to.ini.toPath());
		new PlayerBackup(this.to.root, this.to.profiles, this.to.ini, "desktop").restore(() -> new ByteArrayInputStream(zip));
		assertRestored();
		assertArrayEquals(before, Files.readAllBytes(this.to.ini.toPath()));
		assertEquals("Low", this.to.launcher.getString(LauncherKeys.KEY_GRAPHICS, ""));
		assertFalse(this.to.launcher.contains(LauncherKeys.KEY_RENDER_SCALE));
	}

	private void assertRefused(final Problem problem, final byte[] zip) throws IOException {
		final Map<String, String> files = this.to.files();
		final Map<String, Object> launcher = new TreeMap<>(this.to.launcher.values);
		final Map<String, Object> engine = new TreeMap<>(this.to.engine.values);
		final BackupException e = assertThrows(BackupException.class,
				() -> this.to.backup.restore(() -> new ByteArrayInputStream(zip)));
		assertEquals(problem, e.problem, e.toString());
		assertEquals(files, this.to.files());
		assertEquals(launcher, new TreeMap<>(this.to.launcher.values));
		assertEquals(engine, new TreeMap<>(this.to.engine.values));
	}

	/** The backup with one more file, or with the text of one changed; its end tells the right numbers. */
	private byte[] with(final String name, final String content, final boolean endFits) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		int files = 0;
		long length = 0;
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(backup()));
				ZipOutputStream out = new ZipOutputStream(bytes)) {
			boolean put = false;
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				byte[] text = in.readAllBytes();
				if (entry.getName().equals(name)) {
					text = content.getBytes(StandardCharsets.UTF_8);
					put = true;
				}
				if (entry.getName().equals("end.txt")) {
					if (!put) {
						out.putNextEntry(new ZipEntry(name));
						out.write(content.getBytes(StandardCharsets.UTF_8));
						files++;
						length += content.length();
					}
					text = ("files=" + (endFits ? files : files + 1) + "\nbytes=" + length).getBytes(StandardCharsets.UTF_8);
				}
				out.putNextEntry(new ZipEntry(entry.getName()));
				out.write(text);
				files++;
				length += text.length;
			}
		}
		return bytes.toByteArray();
	}

	@Test
	void whatIsNoWholeBackupChangesNothing() throws IOException {
		final byte[] zip = backup();
		assertRefused(Problem.NOT_A_BACKUP, "no zip at all".getBytes(StandardCharsets.UTF_8));
		assertRefused(Problem.NOT_A_BACKUP, new byte[0]);
		final ByteArrayOutputStream other = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(other)) {
			out.putNextEntry(new ZipEntry("Save/Jaina/Tale.w3z"));
		}
		assertRefused(Problem.NOT_A_BACKUP, other.toByteArray());
		assertRefused(Problem.DAMAGED, Arrays.copyOf(zip, zip.length / 2));
		final byte[] flipped = zip.clone();
		final int place = new String(zip, StandardCharsets.ISO_8859_1).indexOf("Replay/one.w3g") + 40;
		flipped[place] ^= 0x55;
		assertRefused(Problem.DAMAGED, flipped);
		assertRefused(Problem.DAMAGED, with("Replay/z.w3g", "z", false));
		assertRefused(Problem.NEWER, with("backup.txt", "format=2", true));
		assertRefused(Problem.DAMAGED, with("settings.txt", "nothing", true));
		assertRefused(Problem.DAMAGED, around(false, false));
		assertRefused(Problem.DAMAGED, around(true, true));
	}

	/** The backup with or without its end, and with one more file at the end. */
	private byte[] around(final boolean end, final boolean more) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(backup()));
				ZipOutputStream out = new ZipOutputStream(bytes)) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				if (end || !entry.getName().equals("end.txt")) {
					out.putNextEntry(new ZipEntry(entry.getName()));
					out.write(in.readAllBytes());
				}
			}
			if (more) {
				out.putNextEntry(new ZipEntry("Replay/more.w3g"));
			}
		}
		return bytes.toByteArray();
	}

	@Test
	void aFileOutsideThePlayersFoldersIsRefused() throws IOException {
		for (final String name : new String[] { "../evil", "Save/../../evil", "/etc/evil", "Save/../CustomKeys.txt",
			"Save\\..\\evil", "Save/a\\..\\..\\evil", "warsmash.ini", "Save//x", "Save/./x", "Conflicts/x", "C:/x", "Save",
			"replay/one.w3g" }) {
			assertRefused(Problem.DAMAGED, with(name, "evil", true));
		}
		assertFalse(new File(this.to.root.getParentFile(), "evil").exists());
	}

	@Test
	void aRestoreThatWasStoppedIsFinishedOrClearedAtTheNextStart() throws IOException {
		final byte[] zip = backup();
		this.to.file(".restore/new/Save/half.w3z", "half");
		assertFalse(this.to.backup.recover());
		assertEquals("mine", this.to.files().get("Save/Uther/Mine.w3z"));
		assertFalse(new File(this.to.root, ".restore").exists());

		// As after the program ended between any two moves.
		for (int step = 0; step <= 4; step++) {
			devices();
			final File work = new File(this.to.root, ".restore");
			unpack(zip, work);
			if (step >= 1) {
				move("Save", ".restore/old/Save");
			}
			if (step >= 2) {
				move(".restore/new/Save", "Save");
			}
			if (step >= 3) {
				move("Replay", ".restore/old/Replay");
				// The new process made the folder again before it finished the restore.
				this.to.file("Replay/empty.txt", "");
			}
			if (step >= 4) {
				move("CustomKeys.layout", ".restore/old/CustomKeys.layout");
			}
			assertTrue(this.to.backup.recover(), "step " + step);
			assertRestored();
			assertFalse(this.to.backup.recover());
		}
	}

	@Test
	void aBackupSaysWhenItWasMade() throws IOException {
		final long before = System.currentTimeMillis();
		final byte[] zip = backup();
		final long made = PlayerBackup.made(() -> new ByteArrayInputStream(zip)).getTime();
		assertTrue((made >= before) && (made <= System.currentTimeMillis()));
		final BackupException other = assertThrows(BackupException.class,
				() -> PlayerBackup.made(() -> new ByteArrayInputStream("a picture".getBytes(StandardCharsets.UTF_8))));
		assertEquals(Problem.NOT_A_BACKUP, other.problem);
	}

	@Test
	void nothingIsRestoredWhileSomethingElseRuns() {
		assertTrue(PlayerBackup.mayRestore(false, true, false));
		assertFalse(PlayerBackup.mayRestore(true, true, false));
		assertFalse(PlayerBackup.mayRestore(false, false, false));
		assertFalse(PlayerBackup.mayRestore(false, true, true));
	}

	/** Android makes the launcher again while a restore runs; its look for a stopped one must not take part. */
	@Test
	void aLauncherOpenedDuringARestoreLeavesItAlone() throws IOException {
		final byte[] zip = backup();
		final boolean[] recovered = new boolean[1];
		new PlayerBackup(this.to.root, this.to.profiles, this.to.ini, "android") {
			@Override
			void move(final File from, final File to) throws IOException {
				recovered[0] |= new PlayerBackup(PlayerBackupTest.this.to.root, PlayerBackupTest.this.to.profiles,
						PlayerBackupTest.this.to.ini, "android").recover();
				super.move(from, to);
			}
		}.restore(() -> new ByteArrayInputStream(zip));
		assertFalse(recovered[0]);
		assertRestored();
	}

	@Test
	void aFolderThatCannotBeMovedLeavesEverythingAsItWas() throws IOException {
		final byte[] zip = backup();
		int refused = 0;
		for (int step = 0; step < 20; step++) {
			devices();
			final Map<String, String> files = this.to.files();
			final int[] left = { step };
			final PlayerBackup stuck = new PlayerBackup(this.to.root, this.to.profiles, this.to.ini, "android") {
				@Override
				void move(final File from, final File to) throws IOException {
					if (left[0]-- == 0) {
						throw new IOException("in use: " + from);
					}
					super.move(from, to);
				}
			};
			try {
				stuck.restore(() -> new ByteArrayInputStream(zip));
				assertRestored();
			}
			catch (final BackupException e) {
				refused++;
				assertEquals(Problem.FAILED, e.problem);
				assertEquals(files, this.to.files(), "step " + step);
				assertEquals(Arrays.asList("Uther", "Muradin", "Kael"), this.to.profiles.names());
			}
		}
		// Save, Replay and the keys out and in, the saves of maps in, the layout and the profile list out.
		assertEquals(9, refused);
	}

	private void move(final String from, final String to) throws IOException {
		final File target = new File(this.to.root, to);
		target.getParentFile().mkdirs();
		Files.move(new File(this.to.root, from).toPath(), target.toPath());
	}

	private static void unpack(final byte[] zip, final File work) throws IOException {
		final File made = new File(work, "new");
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				final String name = entry.getName();
				final File file = new File(name.startsWith("settings") || name.startsWith("profiles") ? work : made, name);
				if (!name.equals("backup.txt") && !name.equals("end.txt")) {
					file.getParentFile().mkdirs();
					Files.write(file.toPath(), in.readAllBytes());
					if (entry.getLastModifiedTime() != null) {
						file.setLastModified(entry.getLastModifiedTime().toMillis());
					}
				}
			}
		}
		Files.write(new File(work, "ready").toPath(), String.join("\n", made.list()).getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void theFileIsNamedAfterItsDay() {
		assertEquals("W3-Backup-2024-02-09.zip", PlayerBackup.fileName(java.time.LocalDate.of(2024, 2, 9)));
		assertNull(BackupSettings.read("a=b".getBytes(StandardCharsets.UTF_8)));
	}
}
