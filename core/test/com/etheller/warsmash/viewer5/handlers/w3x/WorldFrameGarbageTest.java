package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;

/** What a frame of a fight makes anew: units walking with their shadows and circles, missiles, effects and tags. */
class WorldFrameGarbageTest extends WorldFrameRig {
	private static final long FEW_ITERATORS = 80;

	@Test
	void aFrameOfAFightMakesNextToNothing() {
		final long garbage = AllocatedBytes.perRun(this::frame);
		assertTrue(this.particlesDrawn > 0);
		assertEquals(200, this.map.projectiles.size());
		// a few iterators, however many units there are
		assertTrue(garbage <= FEW_ITERATORS, "bytes a frame: " + garbage);
	}

	@Test
	void aMissileThatHasLandedMakesNothingWhileItsImpactPlays() {
		frame();
		for (final Missile missile : this.missiles) {
			missile.setDone(true);
		}
		frame();
		for (int i = 0; i < 100; i++) {
			final MdxComplexInstance shown = (MdxComplexInstance) TestObjects.get(this.map.projectiles.get(i),
					"modelInstance");
			assertEquals(DEATH, shown.sequence);
		}
		final long garbage = AllocatedBytes.perRun(this::frame);
		assertEquals(200, this.map.projectiles.size());
		assertTrue(garbage <= FEW_ITERATORS, "bytes a frame: " + garbage);
	}

	@Test
	void aUnitThatStartsAnAnimationMakesNothing() {
		final List<UnitAnimationListenerImpl> listeners = new ArrayList<>();
		for (final RenderUnit unit : this.map.units) {
			listeners.add((UnitAnimationListenerImpl) TestObjects.get(unit, "unitAnimationListenerImpl"));
		}
		final EnumSet<AnimationTokens.SecondaryTag> spell = EnumSet.of(AnimationTokens.SecondaryTag.SPELL);
		final long garbage = AllocatedBytes.perRun(() -> {
			for (int i = 0; i < listeners.size(); i++) {
				listeners.get(i).playAnimation(true, AnimationTokens.PrimaryTag.ATTACK, SequenceUtils.EMPTY, 1, true);
				// none of these: the nearest one is searched for
				listeners.get(i).playAnimation(true, AnimationTokens.PrimaryTag.STAND, spell, 1, true);
			}
		});
		assertEquals(0, garbage / listeners.size());
	}
}
