package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;

/** What a script set of the sound is set in a loaded game too. */
class SavedSoundTest {
	@Test
	void theEnvironmentTheCinematicSwitchAndTheVolumesComeBack() {
		final CSoundMixer mixer = new CSoundMixer();
		mixer.setEnvironment("Mountains");
		mixer.setCinematicAudio(true);
		mixer.setGroupScale(CSoundVolumeGroup.MUSIC, 0.25f);
		final SavedInterfaceState state = new SavedInterfaceState();
		MapViewerSaves.captureSound(mixer, state);

		final CSoundMixer loaded = new CSoundMixer();
		MapViewerSaves.restoreSound(loaded, state);
		assertEquals("Mountains", loaded.getEnvironment());
		assertTrue(loaded.isCinematicAudio());
		assertEquals(0.25f, loaded.getGroupScale(CSoundVolumeGroup.MUSIC));
	}

	@Test
	void aSaveFromBeforeTheyWereKeptHasTheUsualSound() {
		final CSoundMixer loaded = new CSoundMixer();
		MapViewerSaves.restoreSound(loaded, new SavedInterfaceState());
		assertEquals("", loaded.getEnvironment());
		assertFalse(loaded.isCinematicAudio());
		assertEquals(1f, loaded.getGroupScale(CSoundVolumeGroup.MUSIC));
	}
}
