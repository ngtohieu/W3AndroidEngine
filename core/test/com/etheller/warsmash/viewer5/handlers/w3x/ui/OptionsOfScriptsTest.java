package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;

/** What a map's script chose for its own game is not the player's choice for the next one. */
class OptionsOfScriptsTest {
	@TempDir
	Path files;
	private File rootBefore;
	private Files filesBefore;
	private Object optionsBefore;

	@BeforeEach
	void ownOptions() throws ReflectiveOperationException {
		this.rootBefore = StorageRoot.root();
		this.filesBefore = Gdx.files;
		this.optionsBefore = current().get(null);
		Gdx.files = (Files) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		StorageRoot.set(this.files.toFile());
		current().set(null, null);
	}

	@AfterEach
	void optionsAsBefore() throws ReflectiveOperationException {
		current().set(null, this.optionsBefore);
		StorageRoot.set(this.rootBefore);
		Gdx.files = this.filesBefore;
	}

	private static Field current() throws ReflectiveOperationException {
		final Field current = GameOptions.class.getDeclaredField("current");
		current.setAccessible(true);
		return current;
	}

	private static MeleeUI game() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final GameUI rootFrame = TestObjects.allocate(GameUI.class);
		TestObjects.set(rootFrame, "nameToFrame", new HashMap<>());
		TestObjects.set(rootFrame, "namedByContext", new HashMap<>());
		TestObjects.set(ui, "rootFrame", rootFrame);
		TestObjects.set(ui, "minimapPanel", new MeleeUIMinimapPanel(ui));
		return ui;
	}

	@Test
	void theNextGameShowsTheCreepCampsAsThePlayerHadThem() throws ReflectiveOperationException {
		final MeleeUI first = game();
		first.setCreepCampFilterState(false);
		assertFalse(first.getCreepCampFilterState());
		assertTrue(game().getCreepCampFilterState(), "the next game");

		// the player changes another option in that game, and starts the program again
		GameOptions.get().save();
		current().set(null, null);
		assertTrue(game().getCreepCampFilterState(), "the next start");
	}

	@Test
	void aLoadedGameKeepsWhatItsScriptChose() {
		final MeleeUI saved = game();
		final SavedInterfaceState state = new SavedInterfaceState();
		saved.minimapPanel.captureFilters(state);
		final MeleeUI untouched = game();
		untouched.minimapPanel.restoreFilters(state);
		assertTrue(untouched.getCreepCampFilterState());

		saved.setCreepCampFilterState(false);
		saved.minimapPanel.captureFilters(state);
		final MeleeUI loaded = game();
		loaded.minimapPanel.restoreFilters(state);
		assertFalse(loaded.getCreepCampFilterState());
	}

	@Test
	void thePlayersOwnChoiceStays() throws ReflectiveOperationException {
		final MeleeUI first = game();
		first.setCreepCampFilterState(true);
		first.minimapPanel.setMinimapCreeps(false);
		assertFalse(first.getCreepCampFilterState());
		current().set(null, null);
		assertFalse(game().getCreepCampFilterState());
	}
}
