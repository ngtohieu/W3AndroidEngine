package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;

/** Where the texts of the game and the interface's errors stand, in units of the 4:3 design counted from its corner. */
class MessagePlacesTest {
	private static final float UNIT = 2000;
	private static final float NONE = Float.NaN;

	private final GameUI root = TestObjects.allocate(GameUI.class);
	private final MeleeUIMessages messages;
	private final StringFrame errors;

	MessagePlacesTest() {
		final HudViewport viewport = new HudViewport(0.8f * UNIT, 0.6f * UNIT, new OrthographicCamera());
		TestObjects.set(this.root, "renderBounds", new Rectangle(0, 0, 0.8f * UNIT, 0.6f * UNIT));
		TestObjects.set(this.root, "childFrames", new ArrayList<>());
		TestObjects.set(this.root, "nameToFrame", new HashMap<>());
		TestObjects.set(this.root, "namedByContext", new HashMap<>());
		TestObjects.set(this.root, "nameStamps", new HashMap<>());
		TestObjects.set(this.root, "glyphLayout", new GlyphLayout());
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "rootFrame", this.root);
		TestObjects.set(ui, "uiViewport", viewport);
		this.messages = new MeleeUIMessages(ui);
		final BitmapFont.BitmapFontData letters = new BitmapFont.BitmapFontData();
		letters.lineHeight = 20;
		letters.capHeight = 20;
		letters.down = -20;
		this.errors = new StringFrame("errors", this.root, Color.WHITE, TextJustify.LEFT, TextJustify.BOTTOM,
				new BitmapFont(letters, Array.with(new TextureRegion()), true), "", Color.WHITE, Color.WHITE);
		TestObjects.set(this.messages, "errorMessageFrame", this.errors);
	}

	private Rectangle errorArea(final float stickRight, final float buttonsLeft) {
		this.errors.setHeight(0.05f * UNIT);
		TestObjects.call(this.messages, "placeErrorMessage", new Class<?>[] { float.class, float.class },
				stickRight * UNIT, buttonsLeft * UNIT);
		this.errors.positionBounds(this.root, null);
		return this.errors.getRenderBounds();
	}

	private static void assertArea(final float left, final float bottom, final float right, final float top,
			final Rectangle area) {
		assertEquals(left, area.x / UNIT, 1e-5f, "left");
		assertEquals(bottom, area.y / UNIT, 1e-5f, "bottom");
		assertEquals(right, (area.x + area.width) / UNIT, 1e-5f, "right");
		assertEquals(top, (area.y + area.height) / UNIT, 1e-5f, "top");
	}

	@Test
	void theAreaOfTheGamesTexts() {
		assertArea(0.0519f, 0.2305f, 0.5519f, 0.4805f,
				((AbstractRenderableFrame) this.messages.messageProxy(false)).getRenderBounds());
	}

	@Test
	void theAreaOfTheErrors() {
		assertArea(0.21f, 0.18f, 0.59f, 0.23f, errorArea(NONE, NONE));
	}

	@Test
	void theErrorsStandClearOfTheHeroArena() {
		assertArea(0.308f, 0.18f, 0.612f, 0.23f, errorArea(0.3f, 0.62f));
		assertArea(0.21f, 0.18f, 0.59f, 0.23f, errorArea(NONE, NONE));
		// stick and buttons that do not reach the area change nothing
		assertArea(0.21f, 0.18f, 0.59f, 0.23f, errorArea(0.1f, 0.7f));
	}

	@Test
	void theTextsStandClearOfTheHeroBarAndOfTheErrors() {
		final float heroBarRight = TouchHudGeometry.HERO_BAR_LEFT + TouchHudGeometry.HERO_BUTTON_SIZE;
		final Rectangle texts = ((AbstractRenderableFrame) this.messages.messageProxy(false)).getRenderBounds();
		assertTrue((texts.x / UNIT) > heroBarRight, "beside the hero bar");
		final Rectangle errors = errorArea(NONE, NONE);
		assertTrue((errors.y + errors.height) <= texts.y, "the errors end under the texts");
	}
}
