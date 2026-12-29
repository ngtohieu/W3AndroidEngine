package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;

/** The texts of the loading screens can be read on what is behind them. */
class LoadingScreenContrastTest {
	private static final float TEAM_ALPHA = 0.82f;

	private static Color rgb(final int rgb) {
		return new Color((rgb << 8) | 0xff);
	}

	@Test
	void theMeasureIsThatOfTheGuidelines() {
		assertEquals(21, TextContrast.ratio(Color.BLACK, Color.WHITE), 0.01f);
		assertEquals(4.48f, TextContrast.ratio(rgb(0x777777), Color.WHITE), 0.01f);
	}

	@Test
	void everyNameIsReadOnItsBandWhereverItEnds() {
		for (int i = 0; i < CustomGame.PLAYER_COLORS.length; i++) {
			final Color player = rgb(CustomGame.PLAYER_COLORS[i] & 0xffffff);
			for (float end = 120; end <= 346; end += 2) {
				final Color name = ReforgedLoadingScreen.nameColor(player, end);
				final float from = ReforgedLoadingScreen.bandMiddle(player, end);
				for (float at = 106; at <= end; at += 2) {
					final Color band = ReforgedLoadingScreen.bandAt(player, from, at);
					final float ratio = TextContrast.ratio(TextContrast.over(name, TEAM_ALPHA, band), band);
					assertTrue(ratio >= 4.49f, "player " + i + " to " + end + " at " + at + ": " + ratio);
					// the band of a player who is still loading
					final Color grey = ReforgedLoadingScreen.bandAt(rgb(0x3c3c3c), from, at);
					assertTrue(TextContrast.ratio(TextContrast.over(name, TEAM_ALPHA, grey), grey) >= 4.49f,
							"player " + i + " loading, to " + end + " at " + at);
				}
				final Color right = ReforgedLoadingScreen.bandAt(player, from, 378);
				assertEquals(TextContrast.over(player, 0.8f, rgb(0x1e1e1e)), right, "the band ends in the player's colour");
			}
		}
	}

	@Test
	void aColourThatIsReadAsItIsStays() {
		assertEquals(rgb(0xfffc01), ReforgedLoadingScreen.nameColor(rgb(0xfffc01), 160));
	}

	private static final class Bar implements AutoCloseable {
		final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);
		final MenuLoadingScreen screen = TestObjects.allocate(MenuLoadingScreen.class);
		final StringFrame text;

		Bar(final Color color) throws ReflectiveOperationException {
			this.text = this.stage.root.createStringFrame("LoadingBarText", this.stage.root, color, TextJustify.CENTER,
					TextJustify.MIDDLE, 0.02f);
			final MenuUI menu = TestObjects.allocate(MenuUI.class);
			TestObjects.set(menu, "rootFrame", this.stage.root);
			TestObjects.set(menu, "uiViewport", this.stage.viewport);
			TestObjects.set(this.screen, "menu", menu);
			TestObjects.set(this.screen, "loadingBarText", this.text);
			// the text is set
			TestObjects.set(this.screen, "tapPulse", 0.0001f);
		}

		void shadow() throws ReflectiveOperationException {
			final Method shadow = MenuLoadingScreen.class.getDeclaredMethod("giveBarTextAShadow");
			shadow.setAccessible(true);
			shadow.invoke(this.screen);
		}

		@Override
		public void close() {
			this.stage.close();
		}
	}

	@Test
	void theLineThatAsksForATapIsNeverMixedWithTheBar() throws ReflectiveOperationException {
		final Color gold = new Color(0.99f, 0.827f, 0.0705f, 1);
		final Color blue = rgb(0x3aa0ff);
		try (Bar bar = new Bar(gold)) {
			bar.shadow();
			for (int i = 0; i < 100; i++) {
				bar.screen.showTapToContinue(0.03f);
				final float alpha = (float) TestObjects.get(bar.text, "alpha");
				final Color shown = TextContrast.over(bar.text.getColor(), alpha, blue);
				final Color shadow = bar.text.getFontShadowColor();
				final float ratio = TextContrast.ratio(shown, TextContrast.over(shadow, shadow.a * alpha, blue));
				assertTrue(ratio >= TextContrast.READABLE, i + ": " + ratio);
				assertTrue(TextContrast.luminance(shown) >= (TextContrast.luminance(gold) - 0.001f), "darker than gold");
			}
			assertEquals(GameUI.convertX(bar.stage.viewport, 0.001f),
					(float) TestObjects.get(bar.text, "fontShadowOffsetX"), 0.0001f);
		}
	}

	@Test
	void theShadowOfTheDefinitionStays() throws ReflectiveOperationException {
		try (Bar bar = new Bar(Color.WHITE)) {
			final Color own = new Color(0, 0, 0.1f, 1);
			bar.text.setFontShadowColor(own);
			bar.shadow();
			assertEquals(own, bar.text.getFontShadowColor());
			assertEquals(0f, (float) TestObjects.get(bar.text, "fontShadowOffsetX"));
		}
	}
}
