package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.testing.TestObjects;

class ScaledTextPlaceTest {
	private static StringFrame title(final TextJustify justifyH, final TextJustify justifyV) {
		final StringFrame text = TestObjects.allocate(StringFrame.class);
		TestObjects.set(text, "framePointToAssignment", new java.util.EnumMap<>(FramePoint.class));
		TestObjects.set(text, "filledPoints", java.util.EnumSet.noneOf(FramePoint.class));
		TestObjects.set(text, "renderBounds", new com.badlogic.gdx.math.Rectangle(10, 20, 40, 8));
		TestObjects.set(text, "justifyH", justifyH);
		TestObjects.set(text, "justifyV", justifyV);
		return text;
	}

	@Test
	void aTextBetweenTwoCornersGrowsFromTheSideItIsSetAgainst() {
		final SimpleFrame root = new SimpleFrame("root", null);
		final StringFrame text = title(TextJustify.LEFT, TextJustify.MIDDLE);
		text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, root, FramePoint.TOPLEFT, 0, 0));
		text.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, root, FramePoint.BOTTOMRIGHT, 0, 0));
		assertEquals(10, text.getScalePivotX());
		assertEquals(24, text.getScalePivotY());
	}

	@Test
	void aTextHungByOnePointKeepsThatPoint() {
		final SimpleFrame root = new SimpleFrame("root", null);
		final StringFrame text = title(TextJustify.LEFT, TextJustify.MIDDLE);
		text.addSetPoint(new SetPoint(FramePoint.TOP, root, FramePoint.TOP, 0, 0));
		assertEquals(30, text.getScalePivotX());
		assertEquals(28, text.getScalePivotY());
	}
}
