package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;

public class EffectOnUnseenUnitTest {
	@Test
	public void theGeosetsOfAnEffectAreGoneWhileItsUnitHasNoVertexAlpha() {
		final MdxComplexInstance host = TestObjects.allocate(MdxComplexInstance.class);
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "instance", host);
		final MdxComplexInstance shown = TestObjects.allocate(MdxComplexInstance.class);
		final RenderSpellEffect effect = TestObjects.allocate(RenderSpellEffect.class);
		TestObjects.set(effect, "modelInstance", shown);
		effect.setHostUnit(unit);
		for (final float alpha : new float[] { 1, 0, 0.5f }) {
			host.vertexColor = new float[] { 1, 1, 1, alpha };
			effect.followHostAlpha();
			assertEquals(alpha == 0, TestObjects.get(shown, "geosetsHidden"));
		}
	}
}
