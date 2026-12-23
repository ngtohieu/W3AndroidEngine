package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The length of an animation a script waits for is the same on every computer, however many variants the model has. */
class AnimationDurationTest {
	private static Sequence sequence(final String name, final long length) {
		final MdlxSequence parsed = new MdlxSequence();
		parsed.name = name;
		parsed.interval = new long[] { 1000, 1000 + length };
		return new Sequence(parsed);
	}

	private static final List<Sequence> MODEL = Arrays.asList(sequence("Stand", 2000), sequence("Attack - 1", 700),
			sequence("Attack - 2", 900), sequence("Attack - 3", 1100), sequence("Cinematic Bow - 1", 1500),
			sequence("Cinematic Bow - 2", 1700));

	@Test
	void theSameVariantAnswersEveryTime() {
		for (int i = 0; i < 200; i++) {
			assertEquals(0.7f, ReforgedEffectNatives.duration(MODEL, "attack"));
			assertEquals(1.5f, ReforgedEffectNatives.duration(MODEL, "Cinematic Bow"));
			assertEquals(2f, ReforgedEffectNatives.duration(MODEL, "stand"));
		}
	}
}
