package com.etheller.warsmash.viewer5.handlers.w3x.save;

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

class PendingRemovalLoadTest {
	@Test
	void aUnitRemovedInTheStepOfTheSaveIsGoneBeforeTheScriptsHearOfTheLoad() throws IOException {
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
		// A zone transition removes the summoned units and saves in the same step.
		game.game.removeUnit(unit);
		final ContinuedGame loaded = ContinuedGame.load(story, game.save());
		final CUnit again = loaded.unit("x001", 0, 0);
		assertTrue(loaded.game.isRemovalPending(again));
		final Files before = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(Files.class.getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle(new File((String) args[0])));
		try {
			SavedGame.announceLoad(loaded.viewer, Gdx.files.local("zone.w3z"));
		}
		finally {
			Gdx.files = before;
		}
		assertFalse(loaded.game.getUnits().contains(again));
	}
}
