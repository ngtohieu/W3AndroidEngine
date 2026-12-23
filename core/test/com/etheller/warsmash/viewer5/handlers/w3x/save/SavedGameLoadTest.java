package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;

/** Saves in files, read as the start of a loaded game reads them. */
class SavedGameLoadTest {
	@TempDir
	Path folder;

	/** The tower defence scene: units, timers, groups, items, hash tables and a script. */
	static ContinuedGame game() throws IOException {
		final ContinuedGame game = new ContinuedGame(new TowerDefence());
		final SavingViewer viewer = (SavingViewer) game.viewer();
		TestObjects.set(viewer, "projectiles", new ArrayList<>());
		viewer.readyToLoad(OldSaveWorld.config());
		return game;
	}

	static SavingViewer viewer(final ContinuedGame game) {
		return (SavingViewer) game.viewer();
	}

	private File saved(final ContinuedGame game, final String name) {
		final File file = this.folder.resolve(name).toFile();
		viewer(game).saveTo(file);
		SavingViewer.finishWriting();
		return file;
	}

	@Test
	void aFileBringsTheGameBack() throws IOException {
		final ContinuedGame game = game();
		game.playTo(300);
		final File file = saved(game, "one.w3z");
		final ContinuedGame loaded = game();
		viewer(loaded).loadFrom(file);
		loaded.goesOn();
		assertEquals(game.checksum(), loaded.checksum());
		game.playTo(500);
		loaded.playTo(500);
		assertEquals(game.checksum(), loaded.checksum(), () -> ContinuedGame.rowDifference(game.rows(), loaded.rows()));
		game.close();
		loaded.close();
	}

	@Test
	void theObjectsAreUnpackedOnce() throws IOException {
		final ContinuedGame game = game();
		game.playTo(20);
		final File file = saved(game, "one.w3z");
		final SavedGame.Loading loading = new SavedGame.Loading(viewer(game()), new FileHandle(file), entry -> {
		});
		loading.next();
		assertTrue(TestObjects.get(loading, "bodyBytes") == null, "unpacked to check them and once more to read them");
		assertNotNull(TestObjects.get(loading, "unpackedBodies"));
		game.close();
	}
}
