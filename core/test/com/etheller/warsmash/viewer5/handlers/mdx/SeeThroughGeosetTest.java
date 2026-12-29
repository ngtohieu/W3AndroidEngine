package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;

public class SeeThroughGeosetTest {
	private static Batch of(final Geoset geoset) {
		final Batch batch = TestObjects.allocate(Batch.class);
		TestObjects.set(batch, "geoset", geoset);
		return batch;
	}

	@Test
	public void twoSeeThroughGeosetsAreOrderedByDepthWithoutEmitters() {
		final Geoset first = TestObjects.allocate(Geoset.class);
		final List<Batch> two = Arrays.asList(of(first), of(TestObjects.allocate(Geoset.class)));
		final List<Batch> layersOfOne = Arrays.asList(of(first), of(first));
		assertTrue(SetupGroups.needsDepthOrder(false, two, false));
		assertFalse(SetupGroups.needsDepthOrder(false, layersOfOne, false));
		assertTrue(SetupGroups.needsDepthOrder(false, layersOfOne, true));
		assertFalse(SetupGroups.needsDepthOrder(true, two, true));
	}

	@Test
	public void aModulatingLayerKeepsItsColourAndTheAlphaOfTheGeoset() {
		final float[] color = { 0.2f, 0.3f, 0.4f, 0.5f };
		final float[] white = new float[4];
		assertArrayEquals(new float[] { 1, 1, 1, 0.5f },
				BatchGroup.shownGeosetColor(MdlxLayer.FilterMode.MODULATE.ordinal(), color, white));
		assertSame(color, BatchGroup.shownGeosetColor(MdlxLayer.FilterMode.BLEND.ordinal(), color, white));
		assertSame(color, BatchGroup.shownGeosetColor(MdlxLayer.FilterMode.ADDITIVE.ordinal(), color, white));
	}
}
