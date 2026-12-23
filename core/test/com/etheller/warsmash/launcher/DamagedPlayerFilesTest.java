package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CampaignUnlock;

/** What a player has gathered, with each file damaged at every place in turn: cut, zeros from there on, one byte changed. */
class DamagedPlayerFilesTest {
	@TempDir
	File temp;

	private interface Values {
		/** The records of the file, each by its name. */
		Map<String, Object> read() throws IOException;
	}

	/**
	 * @param cost how many records one changed byte may cost: none in a file only programs write; in one the player
	 *             edits it is the player's own change, whatever it takes along
	 */
	private static void damage(final File file, final int cost, final Values values) throws IOException {
		final byte[] whole = Files.readAllBytes(file.toPath());
		final Map<String, Object> right = values.read();
		final List<String> failures = new ArrayList<>();
		for (int at = 0; at < whole.length; at++) {
			// A configuration that stops at the end of a line is one the player made shorter.
			if ((cost == 0) || ((whole[at] != '\n') && ((at == 0) || (whole[at - 1] != '\n')))) {
				check(file, Arrays.copyOf(whole, at), "cut at " + at, right, 0, values, failures);
			}
			check(file, Arrays.copyOf(Arrays.copyOf(whole, at), whole.length), "zeros from " + at, right, 0, values, failures);
			for (final int flip : new int[] { 0x01, 0x02, 0x04, 0x10, 0x20, 0x80 }) {
				final byte[] changed = whole.clone();
				changed[at] ^= flip;
				check(file, changed, "byte " + at + " ('" + (char) whole[at] + "' to '" + (char) changed[at] + "')", right, cost,
						values, failures);
			}
		}
		Files.write(file.toPath(), whole);
		assertTrue(failures.isEmpty(), () -> failures.size() + " damaged places cost too much: "
				+ failures.subList(0, Math.min(5, failures.size())));
	}

	private static void check(final File file, final byte[] damaged, final String how, final Map<String, Object> right,
			final int cost, final Values values, final List<String> failures) throws IOException {
		Files.write(file.toPath(), damaged);
		final Map<String, Object> read = values.read();
		final List<String> lost = new ArrayList<>();
		for (final Map.Entry<String, Object> record : right.entrySet()) {
			if (!record.getValue().equals(read.get(record.getKey()))) {
				lost.add(record.getKey());
			}
		}
		if (lost.size() > cost) {
			failures.add(how + " lost " + lost);
		}
	}

	private static Map<String, Object> single(final Object value) {
		final Map<String, Object> records = new LinkedHashMap<>();
		records.put("all", String.valueOf(value));
		return records;
	}

	@Test
	void theOptions() throws IOException {
		final File file = new File(this.temp, "Options.dat");
		final Map<String, Integer> values = new LinkedHashMap<>();
		values.put("musicVolume", 70);
		values.put("subtitles", 1);
		new OptionsFile(file).save(values);
		damage(file, 0, () -> single(new TreeMap<>(new OptionsFile(file).read())));
	}

	@Test
	void theCampaignsOpenedByHand() throws IOException {
		CampaignUnlock.write(this.temp, new TreeSet<>(Arrays.asList("Human", "Orc", "Undead")));
		final File file = this.temp.listFiles((folder, name) -> !name.endsWith(".bak"))[0];
		damage(file, 0, () -> single(CampaignUnlock.read(this.temp)));
	}

	@Test
	void theProgress() throws IOException {
		final File file = new File(this.temp, ProfileProgress.FILE);
		final ProfileProgress progress = new ProfileProgress();
		progress.xp = 123456;
		progress.level = AccountXp.levelOf(progress.xp);
		progress.achievements.put("17", 1700000000000L);
		progress.achievements.put("4", 1700000001000L);
		progress.achievementGames.put("17", 3);
		progress.unseen.add(17);
		progress.pending.add("ach:17");
		final ProfileProgress.Campaign campaign = new ProfileProgress.Campaign();
		campaign.highestTier = 3;
		progress.campaigns.put("classic:Human", campaign);
		progress.rebuiltFrom = 0;
		progress.achievementsCounted = true;
		progress.write(file);
		damage(file, 0, () -> {
			return single(ProfileProgress.load(file, Collections.emptyList(), new ProfileProgress.Inputs()).toJson());
		});
	}

	@Test
	void theCopyOfTheProfileList() throws IOException {
		final Profiles profiles = new Profiles(new ProfileStorageTest.MemoryStore(), new ProfileStorageTest.MemoryStore(),
				new File(this.temp, "Save"));
		profiles.create("Anna", 2, true);
		profiles.create("Boris", 3, false);
		profiles.create("Clara", 4, false);
		assertTrue(ProfileMirror.write(profiles, this.temp));
		damage(new File(this.temp, ProfileMirror.FILE), 0, () -> {
			final ProfileMirror.Entries entries = ProfileMirror.read(this.temp);
			return single(entries.names + " " + entries.current + " " + entries.extras);
		});
	}

	@Test
	void theProfileListOfALaterVersionIsReadAndKept() throws IOException {
		final Profiles profiles = new Profiles(new ProfileStorageTest.MemoryStore(), new ProfileStorageTest.MemoryStore(),
				new File(this.temp, "Save"));
		profiles.create("Anna", 2, true);
		assertTrue(ProfileMirror.write(profiles, this.temp));
		final File file = new File(this.temp, ProfileMirror.FILE);
		final byte[] later = new String(Files.readAllBytes(file.toPath()), StandardCharsets.ISO_8859_1)
				.replace("version=1", "version=2\nmore=1").getBytes(StandardCharsets.ISO_8859_1);
		Files.write(file.toPath(), later);
		assertTrue(ProfileMirror.read(this.temp).names.contains("Anna"));
		profiles.create("Boris", 3, false);
		assertTrue(ProfileMirror.write(profiles, this.temp));
		assertTrue(Arrays.equals(later, Files.readAllBytes(new File(file.getPath() + ".unread").toPath())));
		assertTrue(ProfileMirror.read(this.temp).names.contains("Boris"));
	}

	@Test
	void theEngineConfiguration() throws IOException {
		final File ini = new File(this.temp, "warsmash.ini");
		Files.write(ini.toPath(), "[DataSources]\nCount=1\nType00=Folder\nPath00=/data\n".getBytes(StandardCharsets.UTF_8));
		final EngineSettings settings = new EngineSettings(new File(this.temp, "Save"), "Anna", ini);
		settings.setTouch("HudScale", "1.25");
		settings.setTouch("TouchLayout", "Smart");
		settings.setTouch("MagnetTapDp", "12");
		settings.setGraphics("Shadows", "On");
		settings.setGraphics("Quality", "High");
		damage(ini, 5, () -> {
			final EngineSettings read = new EngineSettings(new File(this.temp, "Save"), "Anna", ini);
			final Map<String, Object> records = new LinkedHashMap<>();
			for (final String key : new String[] { "HudScale", "TouchLayout", "MagnetTapDp" }) {
				records.put(key, read.touch(key, ""));
			}
			for (final String key : new String[] { "Shadows", "Quality" }) {
				records.put(key, read.graphics(key, ""));
			}
			return records;
		});
	}

	@Test
	void theKeys() throws IOException {
		final File file = new File(this.temp, CustomKeys.FILE);
		final CustomKeys keys = new CustomKeys(false);
		keys.set("AHbz", CustomKeys.HOTKEY, "Q");
		keys.set("AHwe", CustomKeys.HOTKEY, "W");
		keys.set("AHab", CustomKeys.HOTKEY, "E");
		keys.set("CmdStop", CustomKeys.HOTKEY, "S");
		keys.write(file);
		damage(file, 4, () -> {
			final CustomKeys read = CustomKeys.read(file, false);
			final Map<String, Object> records = new LinkedHashMap<>();
			for (final String section : new String[] { "AHbz", "AHwe", "AHab", "CmdStop" }) {
				records.put(section, String.valueOf(read.own(section, CustomKeys.HOTKEY)));
			}
			return records;
		});
	}

	@Test
	void theLayoutOfTheKeys() throws IOException {
		final File keys = new File(this.temp, CustomKeys.FILE);
		for (final boolean grid : new boolean[] { true, false }) {
			assertTrue(CustomKeys.writeLayout(keys, grid));
			damage(CustomKeys.layoutFile(keys), 0, () -> single(CustomKeys.gridLayout(keys, "")));
		}
	}
}
