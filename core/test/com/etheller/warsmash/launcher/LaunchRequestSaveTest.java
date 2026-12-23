package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;

/** The loading screen shown while the menu is built is told the save the launcher loads. */
class LaunchRequestSaveTest {
	@TempDir
	Path folder;

	private Files filesBefore;
	private File rootBefore;

	/** Preparing a game applies the options, some of them on the running application. */
	private Runnable restoreGdx;

	@BeforeEach
	void setUpStorage() {
		this.restoreGdx = new NoDrawing().install();
		this.filesBefore = Gdx.files;
		this.rootBefore = StorageRoot.root();
		Gdx.files = (Files) java.lang.reflect.Proxy.newProxyInstance(Files.class.getClassLoader(),
				new Class<?>[] { Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(this.folder.toFile());
	}

	@AfterEach
	void restoreStorage() {
		Gdx.files = this.filesBefore;
		StorageRoot.set(this.rootBefore);
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		this.restoreGdx.run();
	}

	@Test
	void theSaveIsTheOneOfTheRequestsProfile() throws ReflectiveOperationException {
		final LaunchRequest request = new LaunchRequest();
		request.saveFile = "Autosave";
		request.profile = "Another: Profile";
		assertEquals(saveOf("Another_ Profile", "Autosave"), startupSave(request).file());
	}

	@Test
	void withoutAProfileItIsTheCurrentOnes() throws ReflectiveOperationException {
		final LaunchRequest request = new LaunchRequest();
		request.saveFile = "Autosave";
		assertEquals(CSaveStorage.savedGame("Autosave").file(), startupSave(request).file());
	}

	@Test
	void anyOtherGameHasNone() throws ReflectiveOperationException {
		final LaunchRequest request = new LaunchRequest();
		request.customMap = "Maps/Test.w3x";
		request.profile = "Profile";
		assertNull(startupSave(request));
	}

	@Test
	void aSaveThatDoesNotExistIsNamedAllTheSame() throws ReflectiveOperationException {
		final LaunchRequest request = new LaunchRequest();
		request.saveFile = "Missing";
		request.profile = "Another";
		final FileHandle save = startupSave(request);
		assertEquals(saveOf("Another", "Missing"), save.file());
		assertFalse(save.exists());
	}

	@Test
	void aStartWithoutASaveForgetsTheOneBefore() throws ReflectiveOperationException {
		final WarsmashGdxMenuScreen screen = new WarsmashGdxMenuScreen(null, null);
		final LaunchRequest request = new LaunchRequest();
		request.saveFile = "Autosave";
		request.prepare(screen);
		new LaunchRequest().prepare(screen);
		assertNull(startupSave(screen));

		final FileHandle save = new FileHandle("Autosave.w3z");
		screen.startMap("Maps/Test.w3x", null, save, false);
		assertSame(save, startupSave(screen));
		screen.startMap("Maps/Other.w3x", null, save, false);
		assertNull(startupSave(screen));
		screen.startMap("Maps/Test.w3x", null, save, false);
		screen.startMap("Maps/Test.w3x");
		assertNull(startupSave(screen));
	}

	private File saveOf(final String profile, final String name) {
		return this.folder.resolve("Save").resolve(profile).resolve(name + CSaveStorage.SAVE_EXTENSION).toFile();
	}

	private static FileHandle startupSave(final LaunchRequest request) throws ReflectiveOperationException {
		final WarsmashGdxMenuScreen screen = new WarsmashGdxMenuScreen(null, null);
		request.prepare(screen);
		return startupSave(screen);
	}

	private static FileHandle startupSave(final WarsmashGdxMenuScreen screen) throws ReflectiveOperationException {
		final Field save = WarsmashGdxMenuScreen.class.getDeclaredField("startupSave");
		save.setAccessible(true);
		return (FileHandle) save.get(screen);
	}
}
