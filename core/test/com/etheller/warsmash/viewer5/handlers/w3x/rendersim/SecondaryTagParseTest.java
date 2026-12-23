package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;

/** The animation tags a unit type's data lists, separated by commas. */
class SecondaryTagParseTest {
	@Test
	void blanksAroundATagAreNotPartOfIt() {
		assertEquals(EnumSet.of(SecondaryTag.ALTERNATE, SecondaryTag.UPGRADE),
				RenderUnitTypeData.parseSecondaryTags("alternate, upgrade"));
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.FIRST),
				RenderUnitTypeData.parseSecondaryTags(" upgrade ,\tfirst "));
	}

	@Test
	void tagsWithoutBlanksAreReadAsBefore() {
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.SECOND),
				RenderUnitTypeData.parseSecondaryTags("upgrade,SECOND"));
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE), RenderUnitTypeData.parseSecondaryTags("upgrade,unknown"));
	}

	@Test
	void noTextIsNoTags() {
		assertEquals(EnumSet.noneOf(SecondaryTag.class), RenderUnitTypeData.parseSecondaryTags(null));
		assertEquals(EnumSet.noneOf(SecondaryTag.class), RenderUnitTypeData.parseSecondaryTags(""));
	}
}
