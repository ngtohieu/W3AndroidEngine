package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.SkippedMoments;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.AbstractCSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** The sound natives with a real queued link: the script's sound answers at once, the voice follows with the frame. */
class SoundVoicesQueuedTest {
	private static final class ListSink implements RenderEventSink {
		final List<RenderEvent> events = new ArrayList<>();

		@Override
		public RenderEvent begin(final int code) {
			final RenderEvent event = new RenderEvent();
			event.code = code;
			return event;
		}

		@Override
		public void emit(final RenderEvent event) {
			this.events.add(event);
		}

		void playAll() {
			for (final RenderEvent event : this.events) {
				((Runnable) event.o0).run();
			}
			this.events.clear();
		}
	}

	private static SimSound midi() {
		return new SimSound(SimSound.Kind.MIDI, "label", false, false, false, 0, 0, "", null, null, 10f);
	}

	@Test
	void aStartIsTheScriptsAtOnceAndTheVoicesWhenTheFramePlays() {
		final ListSink sink = new ListSink();
		final SoundVoices voices = new SoundVoices(TestObjects.allocate(War3MapViewer.class), null, LocalUiLink.queued(sink, null, () -> 0));
		final SimSound sound = midi();
		voices.start(sound, 5);
		assertTrue(sound.isPlaying(5), "the script sees the sound playing in the step it started it");
		assertNull(sound.getVoice(), "no voice before the frame is played");
		assertEquals(1, sink.events.size());
		assertEquals(RenderEvent.FRAME_COMMAND, sink.events.get(0).code);
		sink.playAll();
		assertNotNull(sound.getVoice());
	}

	@Test
	void changesReachTheVoiceInTheOrderTheScriptMadeThem() {
		final ListSink sink = new ListSink();
		final SoundVoices voices = new SoundVoices(TestObjects.allocate(War3MapViewer.class), null, LocalUiLink.queued(sink, null, () -> 0));
		final SimSound sound = midi();
		voices.apply(sound, s -> s.setDuration(3f));
		voices.apply(sound, s -> s.setDuration(4f));
		assertEquals(4f, sound.getDuration(), "the script reads its own last value");
		assertNull(sound.getVoice());
		sink.playAll();
		assertEquals(4f, sound.getVoice().getDuration());
	}

	@Test
	void aVoiceIsMadeOnceWhateverNumberOfChangesFollow() {
		final ListSink sink = new ListSink();
		final SoundVoices voices = new SoundVoices(TestObjects.allocate(War3MapViewer.class), null, LocalUiLink.queued(sink, null, () -> 0));
		final SimSound sound = midi();
		voices.apply(sound, s -> s.setDuration(3f));
		sink.playAll();
		final Object first = sound.getVoice();
		voices.start(sound, 7);
		sink.playAll();
		assertEquals(first, sound.getVoice());
	}

	/** 40 minutes of a map's sounds must not be heard at once when a replay has jumped ahead. */
	@Test
	void ofTheSoundsStartedInASkipOnlyThoseStillPlayingAreHeardAfterwards() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final SkippedMoments moments = new SkippedMoments();
		TestObjects.set(viewer, "skippedMoments", moments);
		final NoRenderController controller = new NoRenderController(null);
		controller.beginSkip();
		TestObjects.set(viewer, "renderController", controller);
		final ListSink sink = new ListSink();
		final SoundVoices voices = new SoundVoices(viewer, null, LocalUiLink.queued(sink, null, () -> 0));
		final List<String> heard = new ArrayList<>();
		for (int i = 0; i < 500; i++) {
			final SimSound sound = midi();
			sound.setVoice(voice(heard, "played " + i, false));
			voices.start(sound, i);
			assertTrue(sound.isPlaying(i), "the script sees it play");
		}
		final SimSound loop = midi();
		loop.setVoice(voice(heard, "loop", true));
		voices.start(loop, 10);
		final SimSound stopped = midi();
		stopped.setVoice(voice(heard, "stopped loop", true));
		voices.start(stopped, 10);
		voices.apply(stopped, CSound::stop);
		sink.playAll();
		assertTrue(heard.isEmpty(), "nothing is heard while the game skips ahead: " + heard);
		final int kept = ((java.util.Map<?, ?>) TestObjects.get(moments, "held")).size();
		assertTrue(kept < 300, "those that are over are not kept: " + kept);
		TestObjects.call(moments, "showLasting", new Class<?>[] { int.class, int.class }, 0, 498);
		assertEquals(Arrays.asList("played 489", "played 490", "played 491"), heard.subList(0, 3));
		assertEquals(12, heard.size());
		assertEquals("loop", heard.get(11));
	}

	/** Ten steps long, or a loop. */
	private static CSound voice(final List<String> heard, final String name, final boolean looping) {
		return new AbstractCSound(0.5f) {
			@Override
			protected boolean isLooping() {
				return looping;
			}

			@Override
			protected void play() {
				heard.add(name);
			}

			@Override
			protected void resume(final int gameTurnTick) {
				heard.add(name);
			}

			@Override
			protected void silence() {
			}
		};
	}
}
