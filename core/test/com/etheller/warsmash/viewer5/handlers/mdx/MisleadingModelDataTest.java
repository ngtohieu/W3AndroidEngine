package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxExtent;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** Extents and animation names of model files that would hide a unit or let a building walk in place. */
class MisleadingModelDataTest {
	private static MdxModel load(final MdlxModel parsed) throws IOException {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "textureMappers", new HashMap<>());
		final MdxModel model = new MdxModel(null, viewer, ".mdx", null, "made.mdx");
		model.load(parsed);
		return model;
	}

	private static MdlxSequence sequence(final MdlxModel parsed, final String name) {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = name;
		sequence.interval = new long[] { parsed.sequences.size() * 1000L, (parsed.sequences.size() * 1000L) + 900 };
		parsed.sequences.add(sequence);
		return sequence;
	}

	private static void extent(final MdlxExtent extent, final float x, final float half, final float radius) {
		extent.setMin(new float[] { x - half, -half, 0 });
		extent.setMax(new float[] { x + half, half, 2 * half });
		extent.setBoundsRadius(radius);
	}

	private static MdxModel hero(final float x, final float half, final float radius) throws IOException {
		final MdlxModel parsed = new MdlxModel();
		extent(parsed.extent, x, half, radius);
		extent(sequence(parsed, "Stand - 1").extent, 0, 60, 100);
		extent(sequence(parsed, "Dissipate").extent, x, half, radius);
		return load(parsed);
	}

	@Test
	void anExtentStretchedFarFromTheUnitIsNotItsPlace() throws IOException {
		final MdxModel model = hero(90000, 45000, 80000);
		assertEquals(0, model.bounds.x, 0.01f);
		assertEquals(100, model.bounds.r, 0.01f);
	}

	@Test
	void aLargeExtentAroundTheUnitStays() throws IOException {
		assertEquals(5000, hero(300, 4000, 5000).bounds.r, 0.01f);
		assertEquals(150, hero(200, 120, 150).bounds.r, 0.01f);
	}

	@Test
	void aRootedBuildingWithAStandOfItsOwnDoesNotWalkInPlace() throws IOException {
		final MdlxModel parsed = new MdlxModel();
		sequence(parsed, "Stand Alternate - 1");
		sequence(parsed, "Walk Stand Alternate 1");
		sequence(parsed, "Stand");
		final MdxModel model = load(parsed);
		assertTrue(model.sequences.get(0).getPrimaryTags().contains(PrimaryTag.STAND));
		assertFalse(model.sequences.get(1).getPrimaryTags().contains(PrimaryTag.STAND));
		assertTrue(model.sequences.get(1).getPrimaryTags().contains(PrimaryTag.WALK));
	}

	@Test
	void aWalkThatIsTheOnlyStandServesAsBoth() throws IOException {
		final MdlxModel parsed = new MdlxModel();
		sequence(parsed, "Stand Walk Alternate");
		sequence(parsed, "Stand");
		final MdxModel model = load(parsed);
		assertTrue(model.sequences.get(0).getPrimaryTags().contains(PrimaryTag.STAND));
	}
}