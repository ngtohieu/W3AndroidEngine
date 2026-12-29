package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;

/** What a script hangs on the console's backdrop is seen while the script has hidden the console. */
class StandAloneBackdropTest {
	@Test
	void theBackdropsChildrenOutliveTheHidingOfItsParentOnlyWhileItStandsAlone() {
		final SimpleFrame root = new SimpleFrame("root", null);
		final SimpleFrame console = new SimpleFrame("ConsoleUI", root);
		final BackdropFrame backdrop = new BackdropFrame("ConsoleUIBackdrop", console, false, false, null,
				EnumSet.noneOf(BackdropCornerFlags.class), 0, 0, new Vector4Definition(0, 0, 0, 0), null, false);
		final SimpleFrame art = new SimpleFrame("art", console);
		final SimpleFrame scripts = new SimpleFrame("scripts", backdrop);
		final SimpleFrame button = new SimpleFrame("button", scripts);
		final boolean[] alone = { false };
		final StandAloneBackdrop standIn = new StandAloneBackdrop(root, backdrop, () -> alone[0]);
		final SimpleFrame pressed = new SimpleFrame("pressed", backdrop) {
			@Override
			public UIFrame touchDown(final float x, final float y, final int which) {
				return this;
			}

			@Override
			public UIFrame touchUp(final float x, final float y, final int which) {
				return this;
			}

			@Override
			public UIFrame getFrameChildUnderMouse(final float x, final float y) {
				return this;
			}
		};
		backdrop.add(pressed);
		console.setVisible(false);
		assertTrue(button.isHiddenByAncestor());
		assertFalse(button.isVisibleOnScreen());

		assertNull(standIn.touchDown(0, 0, 0));

		alone[0] = true;
		assertSame(pressed, standIn.getFrameChildUnderMouse(0, 0));
		assertSame(pressed, standIn.touchDown(0, 0, 0));
		assertSame(pressed, standIn.touchUp(0, 0, 0), "a click is what comes up where it went down");
		assertFalse(backdrop.isHiddenByAncestor());
		assertFalse(button.isHiddenByAncestor());
		assertTrue(button.isVisibleOnScreen());
		assertTrue(art.isHiddenByAncestor(), "the console's own art stays hidden");

		backdrop.setVisible(false);
		assertTrue(button.isHiddenByAncestor(), "a script that hides the backdrop hides what it holds");
		assertFalse(button.isVisibleOnScreen());
	}
}
