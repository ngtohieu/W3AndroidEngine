package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** A loaded game goes on counting the checkpoint saves made before it was saved. */
class SavedCheckpointsTest {
	@TempDir
	File folder;
	private Files before;

	@BeforeEach
	void useFolder() {
		this.before = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, arguments) -> new FileHandle(new File(this.folder, (String) arguments[0])));
	}

	@AfterEach
	void leaveFolder() {
		Gdx.files = this.before;
	}

	private static FileHandle checkpoint(final ScriptUiState game, final String name) {
		final FileHandle file = CSaveStorage.savedGame(name);
		game.getCheckpointSaves().record(file);
		file.writeString(name, false);
		game.getCheckpointSaves().finished(file, true);
		return file;
	}

	@Test
	void theOldestSaveFromBeforeTheLoadIsPushedOut() throws IOException {
		final ScriptUiState game = new ScriptUiState();
		game.getCheckpointSaves().setMax(2);
		final FileHandle first = checkpoint(game, "Zones\\First");
		final FileHandle second = checkpoint(game, "Second");
		final SavedInterfaceState state = new SavedInterfaceState();
		game.capture(state);

		final ScriptUiState loaded = new ScriptUiState();
		loaded.restore(state);
		assertEquals(2, loaded.getCheckpointSaves().getMax());
		final FileHandle third = checkpoint(loaded, "Third");
		assertFalse(first.exists());
		assertTrue(second.exists());
		assertTrue(third.exists());
	}

	@Test
	void aSaveNamesNoFileOutsideTheProfile() throws IOException {
		final ScriptUiState game = new ScriptUiState();
		game.getCheckpointSaves().record(new FileHandle(new File(this.folder, "elsewhere.w3z")));
		final SavedInterfaceState state = new SavedInterfaceState();
		game.capture(state);
		assertArrayEquals(new String[0], state.checkpointSaves);

		final File precious = new File(this.folder, "precious.w3z");
		assertTrue(precious.createNewFile());
		state.maxCheckpointSaves = 1;
		state.checkpointSaves = new String[] { "../../precious", precious.getPath() };
		final ScriptUiState loaded = new ScriptUiState();
		loaded.restore(state);
		checkpoint(loaded, "New");
		assertTrue(precious.exists());
	}

	@Test
	void aSaveFromBeforeTheyWereKeptHasNoLimit() {
		final ScriptUiState loaded = new ScriptUiState();
		loaded.restore(new SavedInterfaceState());
		assertEquals(-1, loaded.getCheckpointSaves().getMax());
	}
}
