package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudPicture;
import com.etheller.warsmash.testing.TestObjects;

/** The round buttons of the Hero Arena console and the control group buttons keep out of each other's way. */
class ArenaDividerTest {
	private static final int[][] SCREENS = { { 1612, 720 }, { 2400, 1080 }, { 1280, 800 } };
	private static final float[] GROUP_SIZES = { 1, 1.4f, 2 };

	private interface Check {
		void on(HudStage hud, String at);
	}

	private static void everywhere(final Check check) throws IOException {
		for (final int[] screen : SCREENS) {
			for (final int percent : new int[] { 100, 150 }) {
				for (final HudStage.Data data : HudStage.Data.values()) {
					try (HudStage hud = new HudStage(screen[0], screen[1], percent, data, true, 3)) {
						check.on(hud, " at " + screen[0] + "x" + screen[1] + ", " + percent + " %, " + data);
					}
				}
			}
		}
	}

	private static TouchHudLayout block(final float x, final float y, final float size, final float gap) {
		final TouchHudLayout layout = new TouchHudLayout();
		layout.set(Element.ABILITIES, x, y, size);
		layout.setSkillGap(gap);
		return layout;
	}

	/** Moved and sized every way the editor can, also in a layout stored before the groups were made larger. */
	private static List<TouchHudLayout> blocks() {
		final List<TouchHudLayout> layouts = new ArrayList<>();
		for (final float size : new float[] { 0.7f, 1, 1.2f, 1.5f }) {
			for (final float x : new float[] { -0.3f, 0, 0.03f, 1 }) {
				for (final float y : new float[] { 0, 0.1f, 1 }) {
					layouts.add(block(x, y, size, 1));
				}
			}
			layouts.add(block(0, 0, size, TouchHudLayout.SKILL_GAP_MAX));
		}
		// for the left hand the other buttons change sides; these two keep theirs
		final TouchHudLayout mirrored = block(0, 0, 1.5f, 1);
		mirrored.setMirrored(true);
		layouts.add(mirrored);
		return layouts;
	}

	private static List<Rectangle> groups(final HudStage hud) {
		final List<Rectangle> all = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			all.add(new Rectangle(hud.part("group " + i).at));
		}
		return all;
	}

	private static float[] block(final HudStage hud) {
		return ((float[]) TestObjects.get(hud.arenaHud(), "placedDesign")).clone();
	}

	@Test
	void theGroupsStandStillWhateverTheRoundButtonsDo() throws IOException {
		everywhere((hud, at) -> {
			for (final float size : GROUP_SIZES) {
				for (final TouchHudLayout layout : blocks()) {
					final TouchHudLayout untouched = new TouchHudLayout();
					untouched.setMirrored(layout.isMirrored());
					hud.setGroupButtons(size, untouched);
					final List<Rectangle> usual = groups(hud);
					hud.setGroupButtons(size, layout);
					assertEquals(usual, groups(hud), layout.toIni() + ", groups " + size + at);
				}
			}
		});
	}

	@Test
	void theRoundButtonsStopAtTheGroups() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((hud, at) -> {
			for (final float size : GROUP_SIZES) {
				for (final TouchHudLayout layout : blocks()) {
					hud.setGroupButtons(size, layout);
					for (final HudStage.Part button : hud.parts()) {
						if (button.round && !button.name.equals("arena stick")) {
							for (int i = 0; i < 10; i++) {
								if (hud.overlap(button, hud.part("group " + i)) > HudPartsTest.SLACK) {
									faults.add(button.name + " over group " + i + ", " + layout.toIni() + ", groups "
											+ size + at);
								}
							}
							if ((button.at.x < hud.screen().x) || (button.at.y < hud.screen().y)) {
								// a small button may leave a block that was moved into the corner, as before
								assertTrue(!button.name.startsWith("arena attack"), button.name + " " + button.at + layout.toIni() + ", groups " + size + at + java.util.Arrays.toString(block(hud)));
							}
						}
					}
				}
			}
		});
		HudPartsTest.none(faults);
	}

	@Test
	void theSizeOfTheGroupsDoesNotMoveTheRoundButtonsAtTheirUsualPlace() throws IOException {
		everywhere((hud, at) -> {
			hud.setGroupButtons(1, new TouchHudLayout());
			final float[] usual = block(hud);
			for (final float size : GROUP_SIZES) {
				hud.setGroupButtons(size, new TouchHudLayout());
				assertArrayEquals(usual, block(hud), 1e-5f, "groups " + size + at);
				hud.setGroupButtons(size, block(-0.02f, 0, 0.8f, 1));
				assertEquals(usual[2] * 0.8f, block(hud)[2], 1e-5f, "groups " + size + at);
			}
			// beside a column of the usual size there is room for the largest block
			hud.setGroupButtons(1, block(0, 0, 1.5f, 1));
			assertEquals(usual[2] * 1.5f, block(hud)[2], 1e-5f, at);
			assertTrue((block(hud)[0] + block(hud)[2]) <= hud.part("group 0").at.x, at);
		});
	}

	/** What the finger in the editor does is what the game then shows, in the game and in the launcher. */
	@Test
	void theEditorStopsTheBlockWhereTheGameHasIt() throws IOException {
		everywhere((hud, at) -> {
			for (final float size : GROUP_SIZES) {
				hud.setGroupButtons(size, new TouchHudLayout());
				final float[] screen = new float[HudScreen.SIZE];
				HudScreen.bounds(hud.stage.viewport, hud.data.reforged, screen);
				final float[] usual = new float[4];
				hud.arenaHud().editorBlockUsual(usual);
				final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), screen[7], screen[8], screen[2],
						screen[3], screen[4]);
				editor.setUsual(Element.ABILITIES, usual[0], usual[1], usual[2], usual[3]);
				editor.restrictTo(Element.ABILITIES);
				editor.setDivider(hud.arenaHud().divider());
				editor.press(usual[0] + 0.01f, usual[1] + 0.01f);
				for (final float[] to : new float[][] { { 0.2f, 0 }, { 0.2f, 0.3f }, { -0.3f, 0.3f }, { 0.2f, 0.3f },
						{ 0, 0 } }) {
					editor.drag(usual[0] + 0.01f + to[0], usual[1] + 0.01f + to[1]);
					same(hud, size, editor, "moved" + at);
					assertEquals(1, editor.layout().scale(Element.ABILITIES), 1e-4f, "a move keeps the size" + at);
				}
				editor.release();
				final float[] corner = new float[2];
				editor.handle(Element.ABILITIES, corner);
				editor.press(corner[0], corner[1]);
				for (final float in : new float[] { 0.05f, 0.3f, -0.05f }) {
					editor.drag(usual[0] - in, usual[1] + usual[3] + in);
					same(hud, size, editor, "sized" + at);
				}
			}
		});
	}

	private static void same(final HudStage hud, final float size, final TouchHudEditor editor, final String what) {
		hud.setGroupButtons(size, TouchHudLayout.parse(editor.layout().toIni()));
		assertArrayEquals(editor.rect(Element.ABILITIES).clone(), block(hud), 4e-4f, what + ", groups " + size);
	}

	@Test
	void theLaunchersPictureStopsItAtTheUsualColumn() throws IOException {
		everywhere((hud, at) -> {
			if (hud.data == HudStage.Data.OLD) {
				return; // the stretched design, which the picture does not know
			}
			hud.setGroupButtons(1, block(0.1f, 0, 1.5f, 1));
			final TouchHudPicture picture = new TouchHudPicture(Gdx.graphics.getWidth() / (float) Gdx.graphics.getHeight(),
					hud.stage.viewport.getChosenScale(), hud.data.reforged);
			final TouchHudEditor editor = picture.editor(TouchHudLayout.installed());
			new HeroArenaPlaces(picture, editor, Gdx.graphics.getWidth(), Gdx.graphics.getHeight(),
					Gdx.graphics.getPpiY(), Gdx.graphics.getDensity(), hud.data.reforged);
			assertArrayEquals(block(hud), editor.rect(Element.ABILITIES), 1e-3f, at);
		});
	}
}
