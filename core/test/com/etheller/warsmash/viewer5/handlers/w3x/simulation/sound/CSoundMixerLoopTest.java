package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;

/** A loop that plays already, as the ambience under a cinematic, follows the volume groups a script sets. */
class CSoundMixerLoopTest {
	private static final int AMBIENT_CHANNEL = 10;

	@Test
	void playingLoopFollowsItsGroup() {
		final List<Object> volumes = new ArrayList<>();
		final Sound sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, arguments) -> {
					volumes.add(arguments[1]);
					return null;
				});
		final CSoundMixer mixer = new CSoundMixer();
		mixer.loopStarted(sound, 3, 0.5f, AMBIENT_CHANNEL);
		mixer.setGroupScale(CSoundVolumeGroup.AMBIENTSOUNDS, 0);
		mixer.setGroupScale(CSoundVolumeGroup.AMBIENTSOUNDS, 0.5f);
		mixer.reset();
		assertEquals(Arrays.asList(0f, 0.25f, 0.5f), volumes);
	}
}
