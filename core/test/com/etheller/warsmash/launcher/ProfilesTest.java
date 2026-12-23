package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;

/** A profile is renamed, switched and deleted with all that is its own, and nothing of another's. */
class ProfilesTest {
	@TempDir
	File temp;
	private final ProfileStorageTest.MemoryStore engine = new ProfileStorageTest.MemoryStore();
	private final ProfileStorageTest.MemoryStore launcher = new ProfileStorageTest.MemoryStore();
	private File saves;
	private Profiles profiles;

	@BeforeEach
	void storage() {
		Gdx.files = proxy(com.badlogic.gdx.Files.class, null);
		Gdx.app = proxy(Application.class, Application.ApplicationType.Android);
		StorageRoot.set(this.temp);
		this.saves = new File(this.temp, "Save");
		this.profiles = new Profiles(this.engine, this.launcher, this.saves);
	}

	@AfterEach
	void restore() {
		CSaveStorage.setProfile("Player");
		CSaveStorage.finishSmallWrites();
		// Setting a profile applies its options; other tests start from full volume.
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		Gdx.files = null;
		Gdx.app = null;
		StorageRoot.set(null);
	}

	private static <T> T proxy(final Class<T> type, final Object answer) {
		return type.cast(Proxy.newProxyInstance(ProfilesTest.class.getClassLoader(), new Class[] { type },
				(proxy, method, arguments) -> method.getReturnType() == FileHandle.class
						? new FileHandle((String) arguments[0])
						: method.getReturnType().isInstance(answer) ? answer : null));
	}

	private void write(final String path) throws IOException {
		final File file = new File(this.saves, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), path.getBytes(StandardCharsets.UTF_8));
	}

	private List<String> files() throws IOException {
		final List<String> found = new ArrayList<>();
		if (this.saves.isDirectory()) {
			try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(this.saves.toPath())) {
				all.filter(Files::isRegularFile)
						.forEach(file -> found.add(this.saves.toPath().relativize(file).toString().replace('\\', '/')));
			}
		}
		Collections.sort(found);
		return found;
	}

	@Test
	void everyFileGoesAlongAndNoOtherProfilesIsTouched() throws IOException {
		this.profiles.create("Bob", 1, true);
		this.profiles.create("Bobby", 2, false);
		for (final String file : new String[] { "Campaigns.w3v", "a.w3z", "Zones/Hub/z.w3z", "matches.tsv" }) {
			write("Bob/" + file);
			write("Bobby/" + file);
		}
		assertTrue(this.profiles.rename("Bob", "Rob"));
		assertEquals(Arrays.asList("Bobby/Campaigns.w3v", "Bobby/Zones/Hub/z.w3z", "Bobby/a.w3z", "Bobby/matches.tsv",
				"Rob/Campaigns.w3v", "Rob/Zones/Hub/z.w3z", "Rob/a.w3z", "Rob/matches.tsv"), files());
		assertEquals("Rob", this.profiles.current());
		this.profiles.delete("Rob");
		assertEquals(Arrays.asList("Bobby/Campaigns.w3v", "Bobby/Zones/Hub/z.w3z", "Bobby/a.w3z", "Bobby/matches.tsv"),
				files());
		assertEquals("Bobby", this.profiles.current());
		assertEquals("Bobby", GameCatalog.currentProfile(this.engine));
		this.profiles.delete("Bobby");
		assertEquals(Arrays.asList("Bobby"), this.profiles.names());
	}

	@Test
	void renamingToTheSameNameLosesNothing() {
		this.profiles.create("Bob", 3, true);
		this.profiles.setIcon("Bob", "tier2-orc");
		assertTrue(this.profiles.rename("Bob", " Bob "));
		assertEquals(3, this.profiles.portrait("Bob"));
		assertEquals("tier2-orc", this.profiles.icon("Bob"));
		assertTrue(this.profiles.created("Bob") > 0);
	}

	@Test
	void namesDifferByMoreThanTheirCaseAndAFolderThatIsThereIsNotMixedIn() throws IOException {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Žaidėjas Ą", 0, false);
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("bOB ", null));
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("žaidėjas ą", null));
		assertEquals(Profiles.NameProblem.NONE, this.profiles.check("BOB", "Bob"));
		for (final String odd : new String[] { "a/b", "..", ".x", "a:b", "x?", "a\tb" }) {
			assertEquals(Profiles.NameProblem.CHARACTERS, this.profiles.check(odd, null), odd);
		}
		write("Bob/mine");
		write("Left/other");
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("Left", "Bob"));
		assertTrue(this.profiles.rename("Bob", "BOB"));
		assertEquals(Arrays.asList("BOB/mine", "Left/other"), files());
	}

	@Test
	void aResultWorkedOutWhileItsProfileGoesDoesNotBringItBack() throws IOException {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.profiles.create("Eve", 0, false);
		final ProfileProgress progress = new ProfileProgress();
		final Runnable deleted = this.profiles.progressWriter("Ann", progress);
		final Runnable renamed = this.profiles.progressWriter("Bob", progress);
		final Runnable kept = this.profiles.progressWriter("Eve", progress);
		this.profiles.delete("Ann");
		this.profiles.rename("Bob", "Rob");
		deleted.run();
		renamed.run();
		kept.run();
		ProfileData.load(this.profiles, "Ann", null, null);
		assertEquals(Arrays.asList("Eve/" + ProfileProgress.FILE, "Eve/" + ProfileProgress.FILE + ".bak"), files());
		assertFalse(this.launcher.contains(Profiles.key("Ann", "unseen")));
	}

	@Test
	void aSaveStillBeingWrittenGoesAlong() throws IOException {
		this.profiles.create("Bob", 0, true);
		CSaveStorage.setProfile("Bob");
		final CountDownLatch asked = new CountDownLatch(1);
		CSaveStorage.writeInBackground(CSaveStorage.profileFile("auto.w3z"), out -> {
			asked.countDown();
			try {
				Thread.sleep(200);
			}
			catch (final InterruptedException e) {
				throw new IOException(e);
			}
			out.writeInt(1);
		});
		assertTrue(this.profiles.rename("Bob", "Rob"));
		CSaveStorage.finishBackgroundWrites();
		assertEquals(0, asked.getCount());
		assertEquals(Arrays.asList("Rob/auto.w3z"), files());
	}

	/** The thread that writes progress and game caches is busy with something else for a while. */
	private static void holdSmallWrites() {
		CSaveStorage.writeSmallInBackground(() -> {
			try {
				Thread.sleep(200);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	@Test
	void progressStillToBeWrittenGoesAlongAndBringsNoDeletedProfileBack() {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		CSaveStorage.setProfile("Bob");
		holdSmallWrites();
		CCampaignProgress.setMissionAvailable(1, 4, true);
		final CGameCache cache = new CGameCache("One.w3v");
		cache.storeInteger("m", "gold", 5);
		cache.save();
		assertTrue(this.profiles.rename("Bob", "Rob"));
		CSaveStorage.finishSmallWrites();
		assertFalse(new File(this.saves, "Bob").exists());
		CSaveStorage.setProfile("Rob");
		assertTrue(CCampaignProgress.isMissionAvailable(1, 4));
		assertEquals(5, new CGameCache("One.w3v").getInteger("m", "gold"));

		holdSmallWrites();
		CCampaignProgress.setMissionAvailable(1, 5, true);
		this.profiles.delete("Rob");
		CSaveStorage.finishSmallWrites();
		assertFalse(new File(this.saves, "Rob").exists());
	}

	@Test
	void aNewProfileOfADeletedNameStartsWithNothingOfTheOldOne() throws IOException {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.profiles.setIcon("Bob", "tier5-orc");
		this.profiles.setCampaignMaps("Bob", LaunchRequest.CAMPAIGN_MAPS_CLASSIC);
		CSaveStorage.setProfile("Bob");
		CCampaignProgress.setMissionAvailable(1, 4, true);
		this.profiles.delete("Bob");
		this.profiles.create("Bob", 0, true);
		CSaveStorage.setProfile("Bob");
		assertFalse(CCampaignProgress.isMissionAvailable(1, 4));
		assertEquals("", this.profiles.icon("Bob"));
		assertEquals(Profiles.DEFAULT_CAMPAIGN_MAPS, this.profiles.campaignMaps("Bob"));
		assertFalse(Profiles.retired(this.saves, "Bob"));
	}

	@Test
	void aProfileTheEnginesMenuRemovedLeavesNothingToANewOneOfItsName() {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.profiles.setIcon("Ann", "tier5-orc");
		this.profiles.writeNames(Arrays.asList("Bob"));
		this.profiles.create("Ann", 0, false);
		assertEquals("", this.profiles.icon("Ann"));
	}

	@Test
	void twoNamesOfOneFolderDoNotTakeEachOthersFiles() throws IOException {
		this.profiles.writeNames(Arrays.asList("a/b", "a_b"));
		write("a_b/save.w3z");
		this.profiles.delete("a/b");
		assertEquals(Arrays.asList("a_b"), this.profiles.names());
		assertEquals(Arrays.asList("a_b/save.w3z"), files());
	}

	@Test
	void theChoicesOfAProfileAreNotTheNextOnes() {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.launcher.edit().putString(LauncherKeys.KEY_SAVE, "quick").putInt(LauncherKeys.KEY_CAMPAIGN, 3)
				.putInt(LauncherKeys.KEY_MISSION, 5).putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, "x.w3n").apply();
		this.profiles.select("Bob");
		assertEquals("quick", this.launcher.getString(LauncherKeys.KEY_SAVE, null));
		this.profiles.select("Ann");
		for (final String key : new String[] { LauncherKeys.KEY_SAVE, LauncherKeys.KEY_CAMPAIGN,
			LauncherKeys.KEY_MISSION, LauncherKeys.KEY_CUSTOM_CAMPAIGN }) {
			assertFalse(this.launcher.contains(key), key);
		}
	}

	@Test
	void thePagesReadTheProfileTheListShowsAsTheCurrentOne() {
		this.profiles.create("Bob", 0, true);
		this.engine.edit().putString("CurrentProfile", "Gone").commit();
		assertEquals("Bob", this.profiles.current());
		assertEquals("Bob", GameCatalog.currentProfile(this.engine));
	}

	@Test
	void aNameDeletedTwiceMarksNoOtherName() throws IOException {
		for (int i = 0; i < 2; i++) {
			write("Bob/save.w3z");
			assertTrue(Profiles.retire(this.saves, "Bob"));
		}
		assertTrue(Profiles.retired(this.saves, "Bob"));
		assertFalse(Profiles.retired(this.saves, "Bob-2"));
		assertEquals(2, files().size());
		assertEquals(0, ProfileMirror.restore(this.profiles, this.temp));
	}
}
