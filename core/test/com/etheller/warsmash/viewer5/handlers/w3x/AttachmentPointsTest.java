package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.Attachment;

/** The point of a unit's model that an effect is put on. */
class AttachmentPointsTest {
	private static final String[] RIDER = { "origin ref", "chest ref", "chest mount ref", "hand left ref",
			"hand right ref", "overhead ref" };
	/** A flying mount without a rider's points: one chest, no mount. */
	private static final String[] FLYER = { "origin ref", "overhead ref", "chest ref", "weapon ref" };

	private static String best(final boolean everyName, final String[] points, final String... names) {
		final List<Attachment> attachments = new ArrayList<>();
		for (final String point : points) {
			final Attachment attachment = TestObjects.allocate(Attachment.class);
			TestObjects.set(attachment, "name", point);
			attachments.add(attachment);
		}
		final int index = AttachmentPoints.best(attachments, Arrays.asList(names), everyName);
		return index == -1 ? null : points[index];
	}

	@Test
	void theChestOfTheMountWhereThereIsOne() {
		assertEquals("chest mount ref", best(false, RIDER, "chest", "mount"));
		assertEquals("chest mount ref", best(true, RIDER, "chest", "mount"));
	}

	@Test
	void theOnlyChestOfAUnitWithoutAMount() {
		assertEquals("chest ref", best(false, FLYER, "chest", "mount"));
	}

	@Test
	void theFirstNameIsNeeded() {
		assertEquals(null, best(false, new String[] { "origin ref", "sprite mount ref" }, "chest", "mount"));
		assertEquals(null, best(false, FLYER, "head"));
	}

	@Test
	void anEarlierNameCountsForMore() {
		assertEquals("chest mount ref",
				best(false, new String[] { "chest left ref", "chest mount ref", "chest ref" }, "chest", "mount", "left"));
	}

	@Test
	void theShortestNameOfThoseThatFitAsWell() {
		assertEquals("chest ref", best(false, RIDER, "chest"));
		assertEquals("hand left ref", best(false, RIDER, "hand", "left"));
	}

	@Test
	void aPieceOfSeveralIsOnlyShownOnItsOwnPoint() {
		assertEquals(null, best(true, FLYER, "chest", "mount"));
		assertEquals("chest ref", best(true, FLYER, "chest"));
	}
}
