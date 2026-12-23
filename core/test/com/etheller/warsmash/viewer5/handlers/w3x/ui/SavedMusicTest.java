package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedMusicPlace;

/** The track of a saved game is given to the music player of the loaded one. */
class SavedMusicTest {
	private final List<String> calls = new ArrayList<>();
	private SavedMusicPlace place;

	private MeleeUI ui() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		ui.musicPlayer = (MusicPlayer) Proxy.newProxyInstance(MusicPlayer.class.getClassLoader(),
				new Class<?>[] { MusicPlayer.class }, (proxy, method, arguments) -> {
					this.calls.add(method.getName() + (arguments == null ? "" : arguments[0]));
					return method.getName().equals("getPlace") ? this.place : null;
				});
		return ui;
	}

	@Test
	void theTrackGoesOnWhereItWas() {
		this.place = new SavedMusicPlace("a.mp3;b.mp3", true, 1, 5000, false);
		final SavedInterfaceState state = new SavedInterfaceState();
		ui().captureMusicPlace(state);
		this.calls.clear();
		ui().restoreMusicPlace(state);
		assertEquals(Arrays.asList("goOnFrom" + this.place), this.calls);
		this.calls.clear();
		ui().restoreMusicPlace(new SavedInterfaceState());
		assertEquals(Arrays.asList(), this.calls);
	}
}
