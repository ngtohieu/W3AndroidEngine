package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.TouchHudLayout.Element;

/** The layout of the touch buttons: where it puts them, how it is stored, and the editor that changes it. */
class TouchHudLayoutTest {
	private static final float LEFT = -0.1f;
	private static final float RIGHT = 0.9f;
	private static final float TOP = 0.6f;
	private static final float EPSILON = 0.0005f;
	private static final float FREE_BOTTOM = 0.126f;
	private static final float FREE_TOP = 0.585f;
	private static final float GROUP_INSET = TouchHudGeometry.GROUP_GAP;

	private static float[] usual(final Element element) {
		final float[] out = new float[4];
		TouchHudGeometry.usual(element, LEFT, RIGHT, TOP, out);
		return out;
	}

	private static float[] placed(final TouchHudLayout layout, final Element element) {
		final float[] out = new float[4];
		layout.place(element, usual(element), LEFT, RIGHT, FREE_BOTTOM, FREE_TOP, out);
		return out;
	}

	@Test
	void theUsualLayoutLeavesEveryButtonWhereItAlwaysWas() {
		final TouchHudLayout layout = new TouchHudLayout();
		assertTrue(layout.isUsual());
		for (final Element element : Element.values()) {
			final float[] usual = usual(element);
			final float[] at = placed(layout, element);
			for (int i = 0; i < 4; i++) {
				assertEquals(usual[i], at[i], 0f);
			}
		}
		final float[] groups = usual(Element.GROUPS);
		assertEquals(RIGHT - GROUP_INSET, groups[0] + groups[2], EPSILON);
		assertEquals(LEFT + TouchHudGeometry.HERO_BAR_LEFT, usual(Element.HEROES)[0], EPSILON);
	}

	@Test
	void theGroupColumnSitsAtTheScreenEdgeWithOnlyAGapAndLargerButtons() {
		final float[] groups = usual(Element.GROUPS);
		final float span = groups[3];
		final float oldSize = (span - (TouchHudGeometry.GROUP_GAP * TouchHudGeometry.GROUP_SLOTS))
				/ (TouchHudGeometry.GROUP_SLOTS + 1);
		assertEquals(oldSize * 1.2f, groups[2], 1e-6f);
		assertEquals(RIGHT - TouchHudGeometry.GROUP_GAP, groups[0] + groups[2], 1e-6f);
		final float[] wide = new float[4];
		TouchHudGeometry.usual(Element.GROUPS, -0.3f, 1.1f, TOP, wide);
		assertEquals(1.1f - TouchHudGeometry.GROUP_GAP, wide[0] + wide[2], 1e-6f);
	}

	@Test
	void theGroupButtonsShrinkOnlyAsMuchAsTheUsedRowsNeedAndNeverBelowTheOldSize() {
		final float[] groups = usual(Element.GROUPS);
		final float gap = TouchHudGeometry.GROUP_GAP;
		final float oldSize = groups[2] / 1.2f;
		float last = Float.MAX_VALUE;
		for (int rows = 1; rows <= TouchHudGeometry.GROUP_SLOTS + 1; rows++) {
			final float size = TouchHudGeometry.groupRowSize(groups[2], groups[3], gap, rows);
			assertTrue(size >= oldSize - 1e-6f);
			assertTrue(size <= groups[2] + 1e-6f);
			assertTrue(size <= last + 1e-6f);
			last = size;
			if (size > oldSize + 1e-6f) {
				assertTrue((rows * size) + ((rows - 1) * gap) <= groups[3] + 1e-5f);
			}
		}
		assertEquals(groups[2], TouchHudGeometry.groupRowSize(groups[2], groups[3], gap, 4), 1e-6f);
		assertEquals(oldSize, TouchHudGeometry.groupRowSize(groups[2], groups[3], gap, 11), 1e-6f);
		final float ten = TouchHudGeometry.groupRowSize(groups[2], groups[3], gap, 10);
		assertTrue(ten < groups[2] && ten > oldSize);
		assertEquals(groups[3], (10 * ten) + (9 * gap), 1e-5f);
	}

	@Test
	void theMirrorPutsEveryButtonAtTheOtherEdgeAndKeepsItsSize() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.setMirrored(true);
		final float[] groups = placed(layout, Element.GROUPS);
		assertEquals(LEFT + GROUP_INSET, groups[0], EPSILON);
		assertEquals(usual(Element.GROUPS)[2], groups[2], EPSILON);
		final float[] heroes = placed(layout, Element.HEROES);
		assertEquals(RIGHT - TouchHudGeometry.HERO_BAR_LEFT, heroes[0] + heroes[2], EPSILON);
		final float[] shift = placed(layout, Element.SHIFT);
		assertEquals(RIGHT - TouchHudGeometry.HERO_BAR_LEFT - TouchHudGeometry.HERO_BUTTON_SIZE
				- TouchHudGeometry.GROUP_GAP, shift[0] + shift[2], EPSILON);
		layout.setMirrored(false);
		assertTrue(layout.isUsual());
	}

	@Test
	void aMoveSurvivesMirroringAsItsMirrorImage() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.IDLE, 0.1f, 0.05f, 1);
		final float[] before = placed(layout, Element.IDLE);
		layout.setMirrored(true);
		final float[] after = placed(layout, Element.IDLE);
		assertEquals((LEFT + RIGHT) - (before[0] + before[2]), after[0], EPSILON);
		assertEquals(before[1], after[1], EPSILON);
	}

	@Test
	void aButtonThatIsResizedKeepsTheCornerAtItsScreenEdge() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.GROUPS, 0, 0, 1.1f);
		final float[] groups = placed(layout, Element.GROUPS);
		assertEquals(RIGHT - GROUP_INSET, groups[0] + groups[2], EPSILON);
		assertEquals(usual(Element.GROUPS)[2] * 1.1f, groups[2], EPSILON);
		assertEquals(usual(Element.GROUPS)[3] * 1.1f, groups[3], EPSILON);
		assertEquals(usual(Element.GROUPS)[1] + usual(Element.GROUPS)[3] - groups[3], groups[1], EPSILON);
	}

	@Test
	void aButtonCanNotBeTakenOffTheScreen() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.SHIFT, -1, 1, 1);
		final float[] shift = placed(layout, Element.SHIFT);
		assertEquals(LEFT, shift[0], EPSILON);
		assertEquals(FREE_TOP - shift[3], shift[1], EPSILON);
	}

	@Test
	void theIniTextBringsTheLayoutBackAndDamageLeavesTheUsualPlace() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.HEROES, 0.12f, -0.03f, 1.25f);
		layout.set(Element.GROUPS, -0.05f, 0.02f, 0.8f);
		layout.setMirrored(true);
		final TouchHudLayout read = TouchHudLayout.parse(layout.toIni());
		assertEquals(layout, read);
		assertTrue(read.isMirrored());
		assertEquals(1.25f, read.scale(Element.HEROES), 0.001f);
		assertTrue(TouchHudLayout.parse(null).isUsual());
		assertTrue(TouchHudLayout.parse("").isUsual());
		assertTrue(TouchHudLayout.parse("G:x,y,z S:1,2 Q:1,2,3 Mirror:0").isUsual());
		assertTrue(TouchHudLayout.parse("G:NaN,Infinity,NaN").isUsual());
		assertEquals(TouchHudLayout.MAX_SCALE, TouchHudLayout.parse("S:0,0,99").scale(Element.SHIFT), 0f);
		assertEquals(TouchHudLayout.MIN_SCALE, TouchHudLayout.parse("S:0,0,0.01").scale(Element.SHIFT), 0f);
	}

	@Test
	void theMouseSchemeAlwaysGetsTheUsualLayout() {
		final TouchHudLayout moved = new TouchHudLayout();
		moved.set(Element.IDLE, 0.2f, 0.2f, 1.5f);
		TouchHudLayout.install(moved);
		TouchInputRouter.install(null);
		try {
			// No touch router is installed, as under the mouse scheme.
			assertTrue(TouchHudLayout.effective().isUsual());
			assertFalse(TouchHudLayout.installed().isUsual());
		}
		finally {
			TouchHudLayout.install(new TouchHudLayout());
		}
	}

	@Test
	void everyGeometryFitsTheScreenItIsMadeFor() {
		final float[] visible = new float[TouchHudGeometry.VISIBLE_SIZE];
		TouchHudGeometry.visible(2.05f, 1, false, visible);
		assertEquals(0.6f, visible[2], EPSILON);
		assertEquals(2.05f * 0.6f, visible[1] - visible[0], EPSILON);
		assertTrue(visible[0] < 0);
		assertTrue(visible[1] > TouchHudGeometry.DESIGN_WIDTH);
		TouchHudGeometry.visible(2.05f, 1.5f, false, visible);
		assertEquals(0.4f, visible[2], EPSILON);
		assertEquals(2.05f * 0.4f, visible[1] - visible[0], EPSILON);
		// A 4:3 screen has no room for a larger interface.
		TouchHudGeometry.visible(4f / 3f, 1.5f, false, visible);
		assertEquals(0.6f, visible[2], EPSILON);
		assertEquals(0f, visible[0], EPSILON);
	}

	@Test
	void theEditorMovesAButtonByTheDistanceTheFingerWent() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		final float[] shift = usual(Element.SHIFT).clone();
		assertTrue(editor.press(shift[0] + 0.01f, shift[1] + 0.01f));
		assertEquals(Element.SHIFT, editor.selected());
		editor.drag(shift[0] + 0.11f, shift[1] + 0.06f);
		editor.release();
		final float[] at = editor.rect(Element.SHIFT);
		assertEquals(shift[0] + 0.1f, at[0], EPSILON);
		assertEquals(shift[1] + 0.05f, at[1], EPSILON);
		assertEquals(0.1f, editor.layout().offsetX(Element.SHIFT), EPSILON);
	}

	@Test
	void aMovedButtonStaysBetweenTheTopBarAndTheConsole() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		final float[] idle = usual(Element.IDLE).clone();
		assertTrue(editor.press(idle[0] + 0.01f, idle[1] + 0.01f));
		editor.drag(idle[0] + 0.01f, -1);
		assertEquals(FREE_BOTTOM, editor.rect(Element.IDLE)[1], EPSILON);
		editor.drag(idle[0] + 0.01f, 2);
		assertEquals(FREE_TOP, editor.rect(Element.IDLE)[1] + editor.rect(Element.IDLE)[3], EPSILON);
	}

	@Test
	void aPressOnNothingSelectsNothing() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		assertFalse(editor.press(0.4f, 0.4f));
		assertNull(editor.selected());
		editor.drag(0.5f, 0.5f);
		assertTrue(editor.layout().isUsual());
	}

	@Test
	void theCornerOfAChosenButtonResizesIt() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		final float[] groups = usual(Element.GROUPS).clone();
		assertTrue(editor.press(groups[0] + (groups[2] / 2), groups[1] + (groups[3] / 2)));
		editor.release();
		final float[] corner = new float[2];
		editor.handle(Element.GROUPS, corner);
		assertEquals(groups[0], corner[0], EPSILON);
		assertEquals(groups[1], corner[1], EPSILON);
		assertTrue(editor.press(corner[0], corner[1]));
		editor.drag(corner[0], (groups[1] + groups[3]) - (groups[3] * 1.1f));
		editor.release();
		assertEquals(1.1f, editor.layout().scale(Element.GROUPS), 0.01f);
		// Further out, the column stops where the console and the top bar leave no more room.
		assertTrue(editor.press(editor.rect(Element.GROUPS)[0], editor.rect(Element.GROUPS)[1]));
		editor.drag(corner[0], 0);
		editor.release();
		assertEquals((FREE_TOP - FREE_BOTTOM) / groups[3], editor.layout().scale(Element.GROUPS), 0.01f);
		final float[] at = editor.rect(Element.GROUPS);
		assertEquals(RIGHT - GROUP_INSET, at[0] + at[2], EPSILON);
		assertEquals(FREE_BOTTOM, at[1], EPSILON);
		assertEquals(FREE_TOP, at[1] + at[3], EPSILON);
	}

	@Test
	void theEditorMirrorsAndResets() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		editor.mirror();
		assertTrue(editor.layout().isMirrored());
		assertEquals(LEFT + GROUP_INSET, editor.rect(Element.GROUPS)[0], EPSILON);
		editor.reset();
		assertTrue(editor.layout().isUsual());
		assertNotNull(editor.rect(Element.GROUPS));
	}

	@Test
	void theEditorStartsFromAnEarlierLayoutWithoutChangingIt() {
		final TouchHudLayout earlier = new TouchHudLayout();
		earlier.set(Element.IDLE, 0.05f, 0.05f, 1.2f);
		final TouchHudEditor editor = new TouchHudEditor(earlier, LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		assertTrue(editor.press(-0.02f, 0.23f));
		editor.drag(0.3f, 0.3f);
		assertEquals(0.05f, earlier.offsetX(Element.IDLE), 0f);
	}

	@Test
	void theStickCanOnlyGrowFromItsUsualSize() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.STICK, 0, 0, 0.5f);
		assertEquals(1f, layout.scale(Element.STICK), 0f);
		layout.set(Element.STICK, 0, 0, 1.7f);
		assertEquals(1.7f, layout.scale(Element.STICK), 0f);
		layout.set(Element.STICK, 0, 0, 50f);
		assertEquals(TouchHudLayout.STICK_MAX_SCALE, layout.scale(Element.STICK), 0f);
		assertEquals(1f, TouchHudLayout.parse("T:0,0,0.2").scale(Element.STICK), 0f);
		assertEquals(0.6f, TouchHudLayout.parse("S:0,0,0.2").scale(Element.SHIFT), 0f);
	}

	@Test
	void theStickLayoutIsStoredMovedAndEnlargedAndResetPutsItBack() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.STICK, 0.2f, 0.1f, 1.5f);
		final TouchHudLayout read = TouchHudLayout.parse(layout.toIni());
		assertEquals(layout, read);
		assertEquals(0.2f, read.offsetX(Element.STICK), 1e-4f);
		assertEquals(0.1f, read.offsetY(Element.STICK), 1e-4f);
		assertEquals(1.5f, read.scale(Element.STICK), 1e-3f);
		assertFalse(read.isUsual());
		// A layout stored before the stick existed still reads.
		assertTrue(TouchHudLayout.parse("Mirror:0 G:0.0000,0.0000,1.000 S:0.0000,0.0000,1.000").isUsual());
		read.set(Element.GROUPS, 0.1f, 0, 1);
		read.reset(Element.STICK);
		assertTrue(read.isUsual(Element.STICK));
		assertFalse(read.isUsual(Element.GROUPS));
	}

	@Test
	void theStickKeepsItsSideWhenTheOthersAreMirrored() {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.STICK, 0.1f, 0, 1);
		layout.setMirrored(true);
		assertEquals(0.1f, layout.offsetX(Element.STICK), 0f);
		final float[] usual = usual(Element.STICK);
		final float[] at = placed(layout, Element.STICK);
		assertEquals(usual[0] + 0.1f, at[0], EPSILON);
	}

	@Test
	void theStickEditorTakesOnlyTheStickResizesItAtItsCornerAndNeverBelowItsUsualSize() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		editor.setUsual(Element.STICK, 0.0f, 0.215f, 0.15f, 0.15f);
		editor.restrictTo(Element.STICK);
		final float[] shift = editor.rect(Element.SHIFT);
		assertFalse(editor.press(shift[0] + (shift[2] / 2), shift[1] + (shift[3] / 2)));
		assertTrue(editor.press(0.075f, 0.29f));
		editor.drag(0.275f, 0.39f);
		editor.release();
		final float[] moved = editor.rect(Element.STICK).clone();
		assertEquals(0.2f, moved[0], EPSILON);
		assertEquals(0.315f, moved[1], EPSILON);
		final float[] corner = new float[2];
		editor.handle(Element.STICK, corner);
		assertTrue(editor.press(corner[0], corner[1]));
		editor.drag(corner[0] + 0.1f, corner[1] + 0.1f);
		editor.release();
		final float[] bigger = editor.rect(Element.STICK);
		assertEquals(moved[0], bigger[0], EPSILON);
		assertEquals(moved[1], bigger[1], EPSILON);
		assertEquals(0.25f, bigger[2], EPSILON);
		editor.handle(Element.STICK, corner);
		assertTrue(editor.press(corner[0], corner[1]));
		editor.drag(moved[0] + 0.01f, moved[1] + 0.01f);
		editor.release();
		assertEquals(0.15f, editor.rect(Element.STICK)[2], EPSILON);
		editor.reset();
		assertEquals(0.0f, editor.rect(Element.STICK)[0], EPSILON);
		assertEquals(0.15f, editor.rect(Element.STICK)[2], EPSILON);
	}

	@Test
	void theStickEditorResetLeavesTheOtherButtonsAsTheyWere() {
		final TouchHudLayout start = new TouchHudLayout();
		start.set(Element.GROUPS, -0.05f, 0, 1.1f);
		final TouchHudEditor editor = new TouchHudEditor(start, LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		editor.restrictTo(Element.STICK);
		editor.reset();
		assertEquals(1.1f, editor.layout().scale(Element.GROUPS), 1e-6f);
	}

	@Test
	void shiftIsGoneInHeroArenaAndStaysInTheOtherSchemes() {
		assertFalse(TouchInputRouter.shiftShownFor(TouchLayout.HERO_ARENA));
		for (final TouchLayout layout : TouchLayout.values()) {
			assertEquals(layout != TouchLayout.HERO_ARENA, TouchInputRouter.shiftShownFor(layout));
		}
	}
}
