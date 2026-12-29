package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;

/** The shapes a cinematic shades its scenes with cast a shadow and are not drawn. */
class ShadowOnlyLayerTest {
	private static final class TestViewer extends ModelViewer {
		TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}
	}

	private static boolean isShown(final int shadingFlags) {
		final MdxModel model = new MdxModel(null, TestObjects.allocate(TestViewer.class), null, null, null);
		final MdlxLayer source = new MdlxLayer();
		TestObjects.set(source, "flags", shadingFlags);
		final Material material = TestObjects.allocate(Material.class);
		TestObjects.set(material, "layers", new ArrayList<>(Arrays.asList(new Layer(model, source, 0, 0, 1))));
		final Batch batch = TestObjects.allocate(Batch.class);
		TestObjects.set(batch, "geoset", TestObjects.allocate(Geoset.class));
		TestObjects.set(batch, "material", material);
		model.batches = new ArrayList<>(Arrays.asList(batch));
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.geosetColors = new float[][] { { 1, 1, 1, 1 } };
		instance.layerAlphas = new float[] { 1 };
		return new BatchGroup(model, SkinningType.Skin, true).isShown(instance, 0);
	}

	@Test
	void aLayerThatOnlyCastsAShadowIsNotDrawn() {
		assertFalse(isShown(0x200));
	}

	@Test
	void anyOtherLayerIsDrawn() {
		assertTrue(isShown(0));
		assertTrue(isShown(0x1 | 0x10 | 0x20));
	}
}
