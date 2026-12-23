package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.DynamicFontGeneratorHolder;
import com.etheller.warsmash.parsers.fdf.FontGeneratorHolder;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;

/** Frames a script makes by nothing but their type, with no template, and the release of a press on a text's bar. */
class ScriptMadeFrameTest {
	private static final class Letters extends FontGeneratorHolder {
		Letters() {
			super("letters", null);
		}

		@Override
		public BitmapFont generateFont(final FreeTypeFontParameter parameter) {
			return new LetterFont().font();
		}
	}

	private static final class Bar extends ScrollBarFrame {
		private final List<String> heard = new ArrayList<>();

		Bar(final UIFrame parent) {
			super("Bar", parent, true);
		}

		@Override
		public UIFrame touchDown(final float screenX, final float screenY, final int button) {
			this.heard.add("down");
			return this;
		}

		@Override
		public UIFrame touchUp(final float screenX, final float screenY, final int button) {
			this.heard.add("up");
			return this;
		}
	}

	private final GameUI gameUI = TestObjects.allocate(GameUI.class);
	private final Viewport viewport = new FitViewport(800, 600);
	private final SimpleFrame screen = new SimpleFrame("Screen", null);

	ScriptMadeFrameTest() {
		TestObjects.set(this.gameUI, "glyphLayout", new GlyphLayout());
		TestObjects.set(this.gameUI, "viewport", this.viewport);
		TestObjects.set(this.gameUI, "dynamicFontGeneratorHolder", new DynamicFontGeneratorHolder(null, null) {
			@Override
			public FontGeneratorHolder getFontGenerator(final String font) {
				assertEquals("MasterFont", font);
				return new Letters();
			}
		});
		TestObjects.set(this.gameUI, "fontParam", new FreeTypeFontParameter());
		TestObjects.set(this.gameUI, "templates", new FrameTemplateEnvironment());
		TestObjects.set(this.gameUI, "nameToFrame", new HashMap<>());
		TestObjects.set(this.gameUI, "namedByContext", new HashMap<>());
		TestObjects.set(this.gameUI, "nameStamps", new java.util.concurrent.ConcurrentHashMap<>());
		this.screen.getRenderBounds().set(0, 0, 800, 600);
	}

	@Test
	void aMenuNeedsNoFontAndNoBackdrop() {
		final UIFrame menu = this.gameUI.createScriptFrameByType("MENU", "Menu", this.screen, "", 0);
		assertTrue(menu instanceof MenuFrame);
		menu.positionBounds(this.gameUI, this.viewport);
		menu.render(null, null, null);
	}

	@Test
	void aHighlightNeedsNoType() {
		final UIFrame highlight = this.gameUI.createScriptFrameByType("HIGHLIGHT", "Highlight", this.screen, "", 0);
		highlight.positionBounds(this.gameUI, this.viewport);
		highlight.render(null, null, null);
		assertEquals("Highlight", highlight.getName());
	}

	@Test
	void theBarOfATextHearsTheReleaseAsOne() {
		final TextAreaFrame area = new TextAreaFrame("Area", this.screen, this.viewport);
		area.getRenderBounds().set(0, 0, 100, 100);
		final Bar bar = new Bar(area);
		area.setScrollBarFrame(bar);
		assertSame(bar, area.touchDown(10, 10, Input.Buttons.LEFT));
		assertSame(bar, area.touchUp(10, 10, Input.Buttons.LEFT));
		assertEquals(Arrays.asList("down", "up"), bar.heard);
	}

	@Test
	void theBarOfAListHearsTheReleaseAsOne() {
		// Its constructor makes a texture, which needs a screen.
		final ListBoxFrame list = TestObjects.allocate(ListBoxFrame.class);
		TestObjects.set(list, "visible", true);
		TestObjects.set(list, "renderBounds", new Rectangle(0, 0, 100, 100));
		final Bar bar = new Bar(list);
		TestObjects.set(list, "scrollBarFrame", bar);
		assertSame(bar, list.touchDown(10, 10, Input.Buttons.LEFT));
		assertSame(bar, list.touchUp(10, 10, Input.Buttons.LEFT));
		assertEquals(Arrays.asList("down", "up"), bar.heard);
	}
}
