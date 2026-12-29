package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/** Map scripts reach the clock, the bars and the idle worker button by their numbers among their parent's children. */
class NumberedPartsTest {
	private static List<UIFrame> children(final UIFrame frame) {
		return ((AbstractUIFrame) frame).getScriptChildren();
	}

	@Test
	void thePartsOfTheInterfaceHaveTheNumbersScriptsKnow() throws Exception {
		try (HudStage hud = new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3)) {
			final MeleeUI ui = hud.stage.ui;
			ui.timeIndicator = new SpriteFrame("TimeOfDayIndicator", hud.stage.root, null, hud.stage.viewport);
			hud.stage.root.add(2, ui.timeIndicator);
			final UIFrame under = hud.stage.root.getChildFrames().get(1);
			final Rectangle idleBefore = new Rectangle(ui.idleWorkerIcon.getRenderBounds());

			new MeleeUIOriginFrames(ui).numberChildren();
			hud.stage.root.positionBounds(hud.stage.root, hud.stage.viewport);

			final UIFrame clockHolder = children(hud.stage.root).get(5);
			assertSame(ui.timeIndicator, children(clockHolder).get(0));
			assertSame(under, hud.stage.root.getChildFrames().get(1));
			assertSame(clockHolder, hud.stage.root.getChildFrames().get(2), "drawn where the clock was");
			clockHolder.setVisible(false);
			assertFalse(ui.timeIndicator.isVisibleOnScreen());

			final List<UIFrame> console = children(ui.consoleUI);
			assertSame(ui.resourceBar, console.get(2));
			assertSame(ui.upperButtonBar, console.get(3));
			assertSame(ui.minimapButtonBar, console.get(4));
			assertNull(console.get(5));
			assertSame(ui.heroBar, console.get(6));
			assertSame(ui.idleWorkerIcon, children(console.get(7)).get(0));
			assertEquals("TopQuests", children(ui.upperButtonBar).get(0).getName());
			assertEquals("TopChat", children(ui.upperButtonBar).get(3).getName());

			assertEquals(idleBefore, ui.idleWorkerIcon.getRenderBounds());
			ui.idleWorkerIcon.setVisible(true);
			assertTrue(ui.idleWorkerIcon.isVisibleOnScreen());
			final AbstractRenderableFrame idle = (AbstractRenderableFrame) console.get(7);
			idle.clearFramePointAssignments();
			idle.setFramePointX(FramePoint.LEFT, 500);
			idle.setFramePointY(FramePoint.BOTTOM, 400);
			ui.idleWorkerIcon.positionBounds(hud.stage.root, hud.stage.viewport);
			assertEquals(500, ui.idleWorkerIcon.getRenderBounds().x, 0.01f);
			assertEquals(400, ui.idleWorkerIcon.getRenderBounds().y, 0.01f);
			idle.setVisible(false);
			assertFalse(ui.idleWorkerIcon.isVisibleOnScreen());
		}
	}
}
