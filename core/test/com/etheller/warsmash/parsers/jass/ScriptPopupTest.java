package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/** The drop-down menus a map makes from a template: the button shows the chosen item, inside the button. */
class ScriptPopupTest {
	private static final String FONT = "FrameFont \"MasterFont\", 0.011, \"\",";
	private static final String[] ALIGNMENTS = { "JUSTIFYLEFT", "JUSTIFYCENTER", "JUSTIFYRIGHT" };
	private static final String[] SIZES = { "", "Width 0.2, Height 0.03," };

	private final JassProgram program = new JassProgram();
	private final ScriptUiState state = new ScriptUiState();

	/** A template with a title text and a menu of some items, and two popups that inherit it with items of their own. */
	private static String files(final boolean button, final String alignment, final String size, final String items) {
		final String text = FONT + " FontJustificationH " + alignment + ", Text \"PopTitleText\",";
		final String title = button
				? "Frame \"GLUETEXTBUTTON\" \"PopTitle\" { " + size
						+ " ButtonText \"PopTitleText\", Frame \"TEXT\" \"PopTitleText\" { " + text + " } }"
				: "Frame \"TEXT\" \"PopTitleText\" { " + size + text + " }";
		final String menu = "Frame \"MENU\" \"PopMenu\" { " + FONT + " MenuItemHeight 0.014, MenuBorder 0.009, " + items + " }\n";
		return menu + "Frame \"POPUPMENU\" \"PopTemplate\" { Width 0.1, Height 0.03, PopupButtonInset 0.01, PopupTitleFrame \""
				+ (button ? "PopTitle" : "PopTitleText") + "\", PopupArrowFrame \"PopArrow\", PopupMenuFrame \"PopMenu\", " + title
				+ " Frame \"BUTTON\" \"PopArrow\" { Width 0.01, Height 0.01, } " + menu + "}\n" + own("First") + own("Second");
	}

	private static String own(final String name) {
		return "Frame \"POPUPMENU\" \"" + name + "\" INHERITS WITHCHILDREN \"PopTemplate\" { PopupMenuFrame \"" + name
				+ "Menu\", Frame \"MENU\" \"" + name + "Menu\" INHERITS \"PopMenu\" { MenuItem \"" + name + " A\", -2, MenuItem \""
				+ name + " B\", -2, } }\n";
	}

	private JassValue call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(argument instanceof Integer ? IntegerJassValue.of((Integer) argument)
					: argument instanceof Double ? RealJassValue.of((Double) argument)
							: argument instanceof String ? new StringJassValue((String) argument)
									: new HandleJassValue(null, argument));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(values, this.program.getGlobalScope(),
				null);
	}

	private PopupMenuFrame popup(final String fdf, final String native_, final Object... arguments) {
		final Map<String, String> files = new LinkedHashMap<>();
		files.put("own.toc", "own.fdf\r\n");
		files.put("own.fdf", fdf);
		final ScreenlessGameUI screen = new ScreenlessGameUI(files);
		this.program.getGlobalScope().registerHandleType("framehandle");
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simulation", TestObjects.allocate(CSimulation.class));
		TestObjects.set(viewer, "scriptUiState", this.state);
		TestObjects.set(viewer, "gameUI", screen.gameUI);
		FrameNatives.register(this.program, viewer, screen.viewport, null);
		call("BlzLoadTOCFile", "own.toc");
		return make(native_, arguments);
	}

	private PopupMenuFrame make(final String native_, final Object... arguments) {
		final PopupMenuFrame popup = (PopupMenuFrame) ((HandleJassValue) call(native_, arguments)).getJavaValue();
		call("BlzFrameSetAbsPoint", popup, new ConvertedConstant("framepointtype", 0), 0.3, 0.3);
		call("BlzFrameSetSize", popup, 0.08, 0.03);
		this.state.flushFrames();
		return popup;
	}

	private static void choose(final PopupMenuFrame popup, final int item) {
		((MenuFrame) popup.getPopupMenuFrame()).doClick(0, item);
	}

	private String text(final PopupMenuFrame popup) {
		return call("BlzFrameGetText", popup).visit(StringJassValueVisitor.getInstance());
	}

	private static void assertInside(final PopupMenuFrame popup, final String which) {
		final UIFrame title = popup.getPopupTitleFrame();
		final UIFrame text = title instanceof GlueTextButtonFrame ? ((GlueTextButtonFrame) title).getButtonText() : title;
		final Rectangle lines = ((AbstractRenderableFrame) TestObjects.get(text, "internalFramesContainer")).getRenderBounds();
		final Rectangle button = popup.getRenderBounds();
		assertTrue((lines.x >= (button.x - 0.1f)) && ((lines.x + lines.width) <= (button.x + button.width + 0.1f))
				&& (lines.y >= (button.y - 0.1f)) && ((lines.y + lines.height) <= (button.y + button.height + 0.1f)),
				which + ": " + lines + " in " + button);
	}

	@Test
	void theChosenItemIsShownInsideTheButton() {
		for (final boolean button : new boolean[] { false, true }) {
			for (final String alignment : ALIGNMENTS) {
				for (final String size : SIZES) {
					final String which = button + " " + alignment + " " + size;
					final PopupMenuFrame popup = popup(files(button, alignment, size,
							"MenuItem \"One\", -2, MenuItem \"Two of words\", -2,"), "BlzCreateFrameByType", "POPUPMENU", "Mine", null,
							"PopTemplate", 0);
					assertEquals("One", text(popup), which);
					assertInside(popup, which);
					choose(popup, 1);
					assertEquals("Two of words", text(popup), which);
					assertInside(popup, which);
					call("BlzFrameSetText", popup, "a text far too long for the button");
					assertEquals("a text far too long for the button", text(popup), which);
					assertInside(popup, which);
					this.state.flushFrames();
					assertInside(popup, which + " laid out again");
				}
			}
		}
	}

	@Test
	void thePopupsOfOneTemplateHaveItemsOfTheirOwn() {
		final PopupMenuFrame first = popup(files(true, "JUSTIFYLEFT", "", "MenuItem \"Default\", -2,"), "BlzCreateFrame", "First", null, 0, 0);
		final PopupMenuFrame second = make("BlzCreateFrame", "Second", null, 0, 0);
		assertEquals(3, ((MenuFrame) first.getPopupMenuFrame()).getMenuItemCount());
		assertEquals(3, ((MenuFrame) second.getPopupMenuFrame()).getMenuItemCount());
		choose(second, 1);
		assertEquals("Second A", text(second));
	}

	@Test
	void aPopupThatOpensClosesTheOthers() {
		final PopupMenuFrame first = popup(files(true, "JUSTIFYLEFT", "", "MenuItem \"Default\", -2,"), "BlzCreateFrame", "First", null, 0, 0);
		final PopupMenuFrame second = make("BlzCreateFrame", "Second", null, 0, 0);
		first.onClick(0);
		assertTrue(first.getPopupMenuFrame().isVisible());
		second.onClick(0);
		assertTrue(second.getPopupMenuFrame().isVisible());
		assertFalse(first.getPopupMenuFrame().isVisible());
		first.onClick(0);
		assertTrue(first.getPopupMenuFrame().isVisible());
		assertFalse(second.getPopupMenuFrame().isVisible());
		choose(first, 1);
		assertFalse(first.getPopupMenuFrame().isVisible());
		assertEquals("First A", text(first));
	}

	@Test
	void aTemplateWithoutItemsDoesNotShowItsName() {
		final PopupMenuFrame popup = popup(files(true, "JUSTIFYLEFT", "", ""), "BlzCreateFrameByType", "POPUPMENU", "Mine", null,
				"PopTemplate", 0);
		assertEquals("", text(popup));
		call("BlzFrameSetText", popup, "Chosen");
		assertEquals("Chosen", text(popup));
		assertInside(popup, "set by the script");
	}
}
