package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.ScreenUnitListener;

class PendingUnitListenerTest {
	@Test
	void theGameGoingOnAfterLostGraphicsIsNoLoadToItsScripts() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
		});
		game.playTo(2);
		game.game.setSaveBasicFilename("mine");
		final Files before = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(Files.class.getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle(new File((String) args[0])));
		try {
			SavedGame.announceLoad(game.viewer, Gdx.files.local(CSaveStorage.CONTINUATION_SAVE));
			assertEquals("mine", game.game.getSaveBasicFilename());
			assertFalse(game.game.isSaveLoaded(), "the profile would count the game as one from a save");
			SavedGame.announceLoad(game.viewer, Gdx.files.local("Save/Player/theirs" + CSaveStorage.SAVE_EXTENSION));
			assertTrue(game.game.isSaveLoaded());
		}
		finally {
			Gdx.files = before;
		}
	}

	@Test
	void aListenerOfTheScreenNotYetSubscribedIsNotLoaded() throws IOException {
		final ContinuedGame.Story story = new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER);
			}
		};
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		final CUnit unit = game.place("x001", 0, 1000, 1000);
		game.playTo(4);
		// The screen starts to listen between two steps, and the save is written before the unit's next one.
		unit.addStateListener(new ScreenUnitListener());
		final ContinuedGame loaded = ContinuedGame.load(story, game.save());
		loaded.playTo(8);
		final CUnit again = loaded.unit("x001", 0, 0);
		assertDoesNotThrow(() -> again.setHidden(true));
	}
}
