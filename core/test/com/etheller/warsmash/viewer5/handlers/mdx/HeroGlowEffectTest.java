package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitterPopcorn;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;

/** Heroes of the 3.0 data name their glow in the player's color as a PopcornFX effect, which is not played. */
class HeroGlowEffectTest {
	private static final String GUIDE = "Always=On,Death=Off,Dissipate=Off,Portrait=Off";

	private static MdlxModel hero(final String effect) {
		final MdlxModel model = new MdlxModel();
		final MdlxBone bone = new MdlxBone();
		bone.name = "Root";
		bone.objectId = 0;
		model.bones.add(bone);
		model.pivotPoints.add(new float[3]);
		final MdlxParticleEmitterPopcorn popcorn = new MdlxParticleEmitterPopcorn();
		popcorn.name = "Glow";
		popcorn.objectId = 1;
		popcorn.parentId = 0;
		popcorn.path = effect;
		popcorn.animationVisiblityGuide = GUIDE;
		model.particleEmittersPopcorn.add(popcorn);
		model.pivotPoints.add(new float[] { 1, 2, 3 });
		long start = 0;
		for (final String name : new String[] { "Stand - 1", "Death", "Walk", "Portrait Talk" }) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval[0] = start;
			sequence.interval[1] = start + 1000;
			start += 1100;
			model.sequences.add(sequence);
		}
		return model;
	}

	@Test
	void aHerosGlowIsDrawnInTheColorOfThePlayer() {
		final MdlxModel model = hero("SharedFX/Hero_Glow/Hero_Glow.pkfx");
		ClassicEffects.addHeroGlow(model);

		assertEquals(2, model.particleEmitters2.size());
		final MdlxParticleEmitter2 ground = model.particleEmitters2.get(0);
		final MdlxParticleEmitter2 body = model.particleEmitters2.get(1);
		assertEquals(2, ground.replaceableId);
		assertEquals(2, body.replaceableId);
		assertTrue((ground.flags & 0x100000) != 0, "lies on the ground");
		assertFalse((body.flags & 0x100000) != 0);
		assertEquals(0, ground.parentId);
		assertNotEquals(ground.objectId, body.objectId);
		assertTrue(ground.objectId > 1);
		assertArrayEquals(new float[] { 1, 2 },
				java.util.Arrays.copyOf(model.pivotPoints.get(ground.objectId), 2));
		assertArrayEquals(new float[] { 1, 2, 3 }, model.pivotPoints.get(1), "the effect keeps its own place");
		// an even number of particles that fade in and out over their life shines steadily
		assertEquals(0, (ground.emissionRate * ground.lifeSpan) % 2);
	}

	@Test
	void theGlowIsOutWhereTheEffectSaysSo() {
		final MdlxModel model = hero("SharedFX\\Hero_Glow\\Hero_Glow.pkfx");
		ClassicEffects.addHeroGlow(model);

		final MdlxTimeline<?> visibility = model.particleEmitters2.get(0).timelines.get(0);
		assertEquals(AnimationMap.KP2V.getWar3id(), visibility.name);
		assertArrayEquals(new long[] { 1100, 3300 }, visibility.frames);
		assertEquals(0f, ((float[]) visibility.values[0])[0]);
	}

	@Test
	void theLaterEntryOfTheGuideCounts() {
		assertTrue(ClassicEffects.shownByGuide(GUIDE, "Stand Ready"));
		assertFalse(ClassicEffects.shownByGuide(GUIDE, "Death Alternate"));
		assertTrue(ClassicEffects.shownByGuide("Always=Off,Spell 1=On", "Spell 1"));
		assertFalse(ClassicEffects.shownByGuide("Always=Off,Spell 1=On", "Spell 2"));
		assertTrue(ClassicEffects.shownByGuide("", "Stand"));
	}

	@Test
	void otherEffectsBringNoHeroGlow() {
		final MdlxModel model = hero("SharedFX/Hero_Glow/Weapon_Glow_Shaft.pkfx");
		ClassicEffects.addHeroGlow(model);
		assertTrue(model.particleEmitters2.isEmpty());
	}
}
