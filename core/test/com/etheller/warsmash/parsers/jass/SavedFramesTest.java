package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.FramePointAssignment;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** The frames of a script in a loaded game are the ones of the saved game, made again and set as they were. */
class SavedFramesTest {
	private static final int COMMAND_BUTTON = 1;
	private static final int MINIMAP = 8;

	private static Map<String, String> files() {
		final Map<String, String> files = new LinkedHashMap<>();
		files.put("war3mapImported\\Own.toc", "war3mapImported\\Own.fdf\r\n");
		files.put("war3mapImported\\Own.fdf", String.join("\n",
				"Frame \"FRAME\" \"OwnWindow\" {", "  Width 0.3,", "  Height 0.2,",
				"  Frame \"TEXT\" \"OwnTitle\" {", "    SetPoint TOP, \"OwnWindow\", TOP, 0.0, -0.01,",
				"    FrameFont \"MasterFont\", 0.013, \"\",", "    Text \"Title\",", "  }",
				"  Frame \"GLUETEXTBUTTON\" \"OwnClose\" {", "    Width 0.05,", "    Height 0.02,",
				"    ControlBackdrop \"OwnCloseBackdrop\",", "    Frame \"BACKDROP\" \"OwnCloseBackdrop\" {",
				"      BackdropBackground \"Own\\Close.blp\",", "    }", "    ButtonText \"OwnCloseText\",",
				"    Frame \"TEXT\" \"OwnCloseText\" {", "      FrameFont \"MasterFont\", 0.011, \"\",",
				"      Text \"Close\",", "    }", "  }", "}",
				"Frame \"CHECKBOX\" \"OwnCheck\" {", "  Width 0.02,", "  Height 0.02,", "}",
				"Frame \"EDITBOX\" \"OwnEdit\" {", "  Width 0.1,", "  Height 0.03,", "  EditTextFrame \"OwnEditText\",",
				"  Frame \"TEXT\" \"OwnEditText\" {", "    FrameFont \"MasterFont\", 0.011, \"\",", "  }", "}",
				"Frame \"SLIDER\" \"OwnSlider\" {", "  Width 0.1,", "  Height 0.01,", "  SliderLayoutHorizontal,",
				"  SliderMinValue 0,", "  SliderMaxValue 100,", "}",
				"Frame \"TEXTAREA\" \"OwnArea\" {", "  Width 0.2,", "  Height 0.1,",
				"  FrameFont \"MasterFont\", 0.011, \"\",", "  TextAreaLineHeight 0.01,", "  TextAreaLineGap 0.0,",
				"  TextAreaInset 0.005,", "  TextAreaMaxLines 100,", "}",
				"Frame \"TEXTAREA\" \"OwnLog\" {", "  Width 0.2,", "  Height 0.1,",
				"  FrameFont \"MasterFont\", 0.011, \"\",", "  TextAreaLineHeight 0.01,", "}",
				"Frame \"POPUPMENU\" \"OwnPopup\" {", "  Width 0.1,", "  Height 0.03,", "  PopupButtonInset 0.01,",
				"  PopupTitleFrame \"OwnPopupTitle\",", "  PopupArrowFrame \"OwnPopupArrow\",",
				"  PopupMenuFrame \"OwnPopupMenu\",", "  Frame \"GLUETEXTBUTTON\" \"OwnPopupTitle\" {",
				"    ButtonText \"OwnPopupText\",", "    Frame \"TEXT\" \"OwnPopupText\" {",
				"      FrameFont \"MasterFont\", 0.011, \"\",", "      Text \"OwnPopupText\",", "    }", "  }",
				"  Frame \"BUTTON\" \"OwnPopupArrow\" {", "    Width 0.01,", "    Height 0.01,", "  }",
				"  Frame \"MENU\" \"OwnPopupMenu\" {", "    FrameFont \"MasterFont\", 0.011, \"\",",
				"    MenuItemHeight 0.014,", "    MenuItem \"One\", -2,", "    MenuItem \"Two\", -2,", "  }", "}", ""));
		return files;
	}

	/** The interface of a game: its own console, minimap and buttons, and the natives of a script. */
	private static final class Game {
		final JassProgram program = new JassProgram();
		final ScreenlessGameUI screen = new ScreenlessGameUI(files());
		final GameUI ui = this.screen.gameUI;
		final ScriptUiState state = new ScriptUiState();
		final SimpleFrame console = new SimpleFrame("Console", this.ui);
		final SimpleFrame minimap = new SimpleFrame("Minimap", this.console);
		final List<SimpleFrame> buttons = new ArrayList<>();
		final SimpleFrame bar = new SimpleFrame("Bar", this.ui);
		int timesShownAgain;

		Game() {
			this(null);
		}

		/** @param wide the viewport of a screen wider than the design, null for one as wide */
		Game(final Viewport wide) {
			this.program.getGlobalScope().registerHandleType("framehandle");
			this.program.getGlobalScope().registerHandleType("originframetype");
			this.ui.add(this.console);
			this.ui.add(this.bar);
			this.console.add(this.minimap);
			for (int i = 0; i < 12; i++) {
				// The game names them all the same.
				final SimpleFrame button = new SimpleFrame("Button", this.console);
				button.add(new SimpleFrame("Icon", button));
				this.console.add(button);
				this.buttons.add(button);
			}
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "simulation", TestObjects.allocate(CSimulation.class));
			TestObjects.set(viewer, "scriptUiState", this.state);
			TestObjects.set(viewer, "gameUI", this.ui);
			final WarsmashUI interfaceOfGame = (WarsmashUI) Proxy.newProxyInstance(WarsmashUI.class.getClassLoader(),
					new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
						if (method.getName().equals("getOriginFrame")) {
							return (Integer) arguments[0] == COMMAND_BUTTON ? this.buttons.get((Integer) arguments[1])
									: (Integer) arguments[0] == MINIMAP ? this.minimap : null;
						}
						if (method.getName().equals("getNamedFrame")) {
							return "Console".equals(arguments[0]) ? this.console : null;
						}
						if (method.getName().equals("originFramesShown")) {
							assertFalse(this.state.isOriginFramesHidden());
							this.timesShownAgain++;
						}
						return method.getReturnType() == boolean.class ? false : null;
					});
			FrameNatives.register(this.program, viewer, wide == null ? this.screen.viewport : wide,
					interfaceOfGame);
		}

		/** As the interface tells its parts: a bar that lies beside the console here is its child for scripts. */
		void numberParts() {
			this.console.setScriptNumber(7, this.bar, this.ui);
		}

		JassValue call(final String name, final Object... arguments) {
			final List<JassValue> values = new ArrayList<>();
			for (final Object argument : arguments) {
				values.add(argument instanceof Integer ? IntegerJassValue.of((Integer) argument)
						: argument instanceof Double ? RealJassValue.of((Double) argument)
								: argument instanceof Boolean ? BooleanJassValue.of((Boolean) argument)
										: argument instanceof String ? new StringJassValue((String) argument)
												: new HandleJassValue(null, argument));
			}
			return this.program.getJassNativeManager().getUndeclaredNative(name).call(values,
					this.program.getGlobalScope(), null);
		}

		UIFrame frame(final String name, final Object... arguments) {
			return (UIFrame) ((HandleJassValue) call(name, arguments)).getJavaValue();
		}

		String text(final UIFrame frame) {
			return call("BlzFrameGetText", frame).visit(StringJassValueVisitor.getInstance());
		}

		double value(final UIFrame frame) {
			return call("BlzFrameGetValue", frame).visit(RealJassValueVisitor.getInstance());
		}

		Game loaded() throws IOException {
			this.state.flushFrames();
			final Game loaded = new Game();
			loaded.state.getFrameSaver().restore(this.state.getFrameSaver().capture());
			loaded.state.flushFrames();
			return loaded;
		}

		/** The frame of a loaded game a variable of the script names. */
		UIFrame same(final Game saved, final UIFrame frame) {
			final int id = saved.state.getFrameSaver().idOf(frame);
			assertTrue(id > 0, "the script knows " + frame.getName());
			return this.state.getFrameSaver().frameOf(id);
		}

		/** Everything that shows of every frame, as lines. */
		List<String> tree() {
			final Map<UIFrame, Integer> numbers = new IdentityHashMap<>();
			number(this.ui, numbers);
			final List<String> lines = new ArrayList<>();
			for (final UIFrame frame : new ArrayList<>(ordered(numbers))) {
				lines.add(describe(frame, numbers));
			}
			return lines;
		}

		private List<UIFrame> ordered(final Map<UIFrame, Integer> numbers) {
			final UIFrame[] frames = new UIFrame[numbers.size()];
			numbers.forEach((frame, number) -> frames[number] = frame);
			return Arrays.asList(frames);
		}

		private void number(final UIFrame frame, final Map<UIFrame, Integer> numbers) {
			if (numbers.containsKey(frame)) {
				return;
			}
			numbers.put(frame, numbers.size());
			final Set<UIFrame> children = new LinkedHashSet<>();
			if (frame instanceof AbstractUIFrame) {
				children.addAll(((AbstractUIFrame) frame).getChildFrames());
			}
			children.addAll(FrameNatives.scriptChildren(frame));
			for (final UIFrame child : children) {
				number(child, numbers);
			}
		}

		private String describe(final UIFrame given, final Map<UIFrame, Integer> numbers) {
			final AbstractRenderableFrame frame = (AbstractRenderableFrame) given;
			final StringBuilder line = new StringBuilder();
			line.append(frame.getClass().getSimpleName()).append(' ').append(frame.getName()).append(" in ")
					.append(numbers.get(frame.getParent())).append(" id ").append(this.state.getFrameSaver().idOf(frame))
					.append(" level ").append(frame.getLevel()).append(" shown ").append(frame.isShownByGame())
					.append(" hidden ").append(frame.isScriptHidden()).append(" alpha ").append(frame.getRenderAlpha())
					.append(" scale ").append(frame.getRenderScale()).append(" at ").append(frame.getRenderBounds());
			if (frame != this.ui) {
				line.append(" size ").append(frame.getAssignedWidth()).append('x').append(frame.getAssignedHeight());
			}
			for (final FramePointAssignment point : frame.getFramePointAssignments()) {
				final SetPoint place = (SetPoint) point;
				line.append(' ').append(place.getMyPoint()).append(frame.isFilledPoint(place.getMyPoint()) ? "~" : "=")
						.append(numbers.get(place.getOther())).append('.').append(place.getOtherPoint()).append('+')
						.append(place.getX()).append(',').append(place.getY());
			}
			if (frame instanceof StringFrame) {
				line.append(" text ").append(((StringFrame) frame).getText()).append(' ')
						.append(((StringFrame) frame).getColor()).append(' ')
						.append(TestObjects.get(frame, "justifyH")).append(TestObjects.get(frame, "justifyV")).append(' ')
						.append(this.screen.nameOf(((StringFrame) frame).getFrameFont()));
			}
			if (frame instanceof TextureFrame) {
				final TextureRegion region = (TextureRegion) TestObjects.get(frame, "texture");
				line.append(" texture ").append(this.screen.pathOf(region == null ? null : region.getTexture())).append(' ')
						.append(TestObjects.get(frame, "color"));
			}
			if (frame instanceof BackdropFrame) {
				line.append(" background ").append(this.screen.pathOf(((BackdropFrame) frame).getBackground()));
			}
			if (frame instanceof GlueButtonFrame) {
				line.append(" enabled ").append(((GlueButtonFrame) frame).isEnabled());
			}
			if (frame instanceof CheckBoxFrame) {
				line.append(" checked ").append(((CheckBoxFrame) frame).isChecked());
			}
			if (frame instanceof EditBoxFrame) {
				line.append(" enabled ").append(((EditBoxFrame) frame).isEnabled());
			}
			if (frame instanceof ScrollBarFrame) {
				line.append(" value ").append(((ScrollBarFrame) frame).getValue()).append(" of ")
						.append(((ScrollBarFrame) frame).getMinValue()).append("..")
						.append(((ScrollBarFrame) frame).getMaxValue());
			}
			if (frame instanceof TextAreaFrame) {
				line.append(" lines ").append(TestObjects.get(frame, "listItems"));
			}
			return line.toString();
		}
	}

	private static Object point(final FramePoint point) {
		return new ConvertedConstant("framepointtype", point.ordinal());
	}

	private static Object origin(final int type) {
		return new ConvertedConstant("originframetype", type);
	}

	private static void assertSameFrames(final Game saved, final Game loaded) throws IOException {
		saved.state.flushFrames();
		assertEquals(String.join("\n", saved.tree()), String.join("\n", loaded.tree()));
		final Game again = loaded.loaded();
		assertEquals(String.join("\n", saved.tree()), String.join("\n", again.tree()), "saved again");
		assertArrayEquals(loaded.state.getFrameSaver().capture(), again.state.getFrameSaver().capture());
	}

	/** A wide screen of 20:9: what hangs beside the full screen frame is beside the screen, not over the world. */
	@Test
	void theFullScreenFrameIsAsWideAsTheScreen() throws IOException {
		final float design = 1600;
		final Viewport viewport = new ExtendViewport(design, 1200);
		viewport.setWorldWidth(design * 5 / 3);
		final Game game = new Game(viewport);
		final UIFrame whole = game.frame("BlzGetFrameByName", "FullScreenHelperFrame", 0);
		assertNotNull(whole);
		assertSame(whole, game.frame("BlzGetFrameByName", "FullScreenHelperFrame", 0));
		final UIFrame left = game.frame("BlzCreateFrameByType", "FRAME", "Left", whole, "", 0);
		game.call("BlzFrameSetAbsPoint", left, point(FramePoint.BOTTOMLEFT), -0.5, 0.0);
		game.call("BlzFrameSetAbsPoint", left, point(FramePoint.TOPRIGHT), 0.0, 0.6);
		final UIFrame right = game.frame("BlzCreateFrameByType", "FRAME", "Right", whole, "", 0);
		game.call("BlzFrameSetAbsPoint", right, point(FramePoint.BOTTOMLEFT), 0.8, 0.0);
		game.call("BlzFrameSetAbsPoint", right, point(FramePoint.TOPRIGHT), 1.5, 0.6);
		final UIFrame own = game.frame("BlzCreateFrameByType", "FRAME", "Own", game.ui, "", 0);
		game.call("BlzFrameSetAbsPoint", own, point(FramePoint.BOTTOMLEFT), 0.8, 0.0);
		game.state.flushFrames();
		assertEquals(-design / 3, left.getFramePointX(FramePoint.RIGHT), 0.01f);
		assertEquals(design * 4 / 3, right.getFramePointX(FramePoint.LEFT), 0.01f);
		assertEquals(design, own.getFramePointX(FramePoint.LEFT), 0.01f);
	}

	@Test
	void aWindowOfTheMapsOwnFilesComesBackAsItWas() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", root, 0, 7);
		game.call("BlzFrameSetAbsPoint", window, point(FramePoint.CENTER), 0.4, 0.3);
		final UIFrame title = game.frame("BlzGetFrameByName", "OwnTitle", 7);
		assertNotNull(title);
		game.call("BlzFrameSetText", title, "|cffffcc00Bag|r");
		game.call("BlzFrameSetTextColor", title, 0xFF10FF20);
		game.call("BlzFrameSetFont", title, "Fonts\\Own.ttf", 0.02, 0);
		game.call("BlzFrameSetTextAlignment", title, new ConvertedConstant("textaligntype", 1),
				new ConvertedConstant("textaligntype", 4));
		final UIFrame close = game.frame("BlzFrameGetChild", window, 1);
		game.call("BlzFrameSetEnable", close, false);
		game.call("BlzFrameSetPoint", close, point(FramePoint.TOPRIGHT), title, point(FramePoint.BOTTOMRIGHT), 0.01,
				-0.02);
		game.call("BlzFrameSetText", close, "Shut");
		final UIFrame icon = game.frame("BlzCreateFrameByType", "BACKDROP", "Icon", window, "", 1);
		game.call("BlzFrameSetSize", icon, 0.04, 0.04);
		game.call("BlzFrameSetPoint", icon, point(FramePoint.LEFT), window, point(FramePoint.LEFT), 0.01, 0.0);
		game.call("BlzFrameSetTexture", icon, "ReplaceableTextures\\Own.blp", 0, true);
		game.call("BlzFrameSetAlpha", icon, 100);
		game.call("BlzFrameSetScale", icon, 1.5);
		final UIFrame sprite = game.frame("BlzCreateFrameByType", "SPRITE", "Glow", icon, "", 2);
		game.call("BlzFrameSetAllPoints", sprite, icon);
		game.call("BlzFrameSetModel", sprite, "Own\\Glow.mdx", 0);
		game.call("BlzFrameSetLevel", icon, 3);
		game.call("BlzFrameSetVisible", window, false);
		game.call("BlzFrameSetTextSizeLimit", title, 12);

		final Game loaded = game.loaded();
		assertSameFrames(game, loaded);
		assertTrue(loaded.screen.models.contains("Own\\Glow.mdx"));
		final UIFrame loadedTitle = loaded.same(game, title);
		assertEquals("|cffffcc00Bag|r", loaded.text(loadedTitle));
		assertSame(loadedTitle, loaded.frame("BlzGetFrameByName", "OwnTitle", 7));
		assertFalse(loaded.same(game, window).isVisible());
		assertEquals("Shut", loaded.text(loaded.same(game, close)));
		assertEquals(12, loaded.call("BlzFrameGetTextSizeLimit", loadedTitle).visit(IntegerJassValueVisitor.getInstance()));
		// and it goes on from there
		for (final Game each : new Game[] { game, loaded }) {
			final UIFrame shown = each == game ? window : each.same(game, window);
			each.call("BlzFrameSetVisible", shown, true);
			each.call("BlzCreateFrame", "OwnWindow", shown, 0, 8);
		}
		loaded.state.flushFrames();
		assertSameFrames(game, loaded);
	}

	@Test
	void whatThePlayerTypedChoseAndMovedStays() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final CheckBoxFrame check = (CheckBoxFrame) game.frame("BlzCreateFrame", "OwnCheck", root, 0, 0);
		final EditBoxFrame edit = (EditBoxFrame) game.frame("BlzCreateFrame", "OwnEdit", root, 0, 0);
		final ScrollBarFrame slider = (ScrollBarFrame) game.frame("BlzCreateFrame", "OwnSlider", root, 0, 0);
		final UIFrame area = game.frame("BlzCreateFrame", "OwnArea", root, 0, 0);
		final UIFrame bar = game.frame("BlzCreateFrameByType", "SIMPLESTATUSBAR", "Bar", root, "", 0);
		game.call("BlzFrameSetSize", bar, 0.1, 0.01);
		game.state.flushFrames();
		check.onClick(1);
		game.call("BlzFrameSetText", edit, "by the script");
		edit.setText("by the player", game.ui, game.screen.viewport);
		game.call("BlzFrameSetMinMaxValue", slider, 10.0, 20.0);
		game.call("BlzFrameSetStepSize", slider, 2.5);
		slider.setValue(game.ui, game.screen.viewport, 3);
		game.call("BlzFrameSetText", area, "a text of many words that does not fit on a line of the area");
		game.call("BlzFrameAddText", area, "added");
		game.call("BlzFrameSetMinMaxValue", bar, 0.0, 400.0);
		game.call("BlzFrameSetValue", bar, 130.0);

		final Game loaded = game.loaded();
		assertSameFrames(game, loaded);
		assertTrue(((CheckBoxFrame) loaded.same(game, check)).isChecked());
		assertEquals("by the player", loaded.text(loaded.same(game, edit)));
		assertEquals(17.5, loaded.value(loaded.same(game, slider)), 0.001);
		assertEquals(130, loaded.value(loaded.same(game, bar)), 0.001);
		assertEquals(game.text(area), loaded.text(loaded.same(game, area)));
	}

	@Test
	void theTextAddedToAnAreaWithoutALimitStays() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame area = game.frame("BlzCreateFrame", "OwnLog", root, 0, 0);
		game.call("BlzFrameAddText", area, "a text of many words that does not fit on a line of the area at all");
		game.call("BlzFrameAddText", area, "added");
		assertEquals("a text of many words that does not fit on a line of the area at all|nadded", game.text(area));

		final Game loaded = game.loaded();
		assertSameFrames(game, loaded);
		assertEquals(game.text(area), loaded.text(loaded.same(game, area)));
		loaded.call("BlzFrameAddText", loaded.same(game, area), "more");
		assertEquals(game.text(area) + "|nmore", loaded.text(loaded.same(game, area)));
	}

	@Test
	void whatIsChosenInADropDownMenuStays() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final PopupMenuFrame chosen = (PopupMenuFrame) game.frame("BlzCreateFrame", "OwnPopup", root, 0, 0);
		chosen.onClick(0);
		((MenuFrame) chosen.getPopupMenuFrame()).doClick(0, 1);
		final UIFrame named = game.frame("BlzCreateFrameByType", "POPUPMENU", "Named", root, "OwnPopup", 0);
		game.call("BlzFrameSetSize", named, 0.08, 0.03);
		game.call("BlzFrameSetText", named, "a text of the script that is too long");

		final Game loaded = game.loaded();
		for (final UIFrame each : new UIFrame[] { chosen, named }) {
			final PopupMenuFrame before = (PopupMenuFrame) each;
			final PopupMenuFrame after = (PopupMenuFrame) loaded.same(game, each);
			assertEquals(before.getRenderBounds(), after.getRenderBounds());
			assertEquals(titleText(before).getRenderBounds(), titleText(after).getRenderBounds());
			assertEquals(titleText(before).getDisplayText(), titleText(after).getDisplayText());
			assertFalse(after.getPopupMenuFrame().isVisible());
		}
		assertEquals("Two", loaded.text(loaded.same(game, chosen)));
		assertEquals(1, ((PopupMenuFrame) loaded.same(game, chosen)).getSelectedIndex());
		assertEquals("a text of the script that is too long", loaded.text(loaded.same(game, named)));
	}

	@Test
	void aDialogOfTheScriptStaysWhenTheScriptHidesTheGamesFrames() throws IOException {
		final Game game = new Game();
		final SimpleFrame dialog = new SimpleFrame("ScriptDialog", game.ui);
		dialog.setVisible(true);
		game.ui.add(dialog);
		game.call("BlzHideOriginFrames", true);
		assertTrue(dialog.isVisible());
		assertFalse(game.console.isVisible());
	}

	@Test
	void theInterfaceTakesItsPlaceAgainWhenTheScriptShowsTheGamesFrames() throws IOException {
		final Game game = new Game();
		game.call("BlzHideOriginFrames", true);
		game.state.flushFrames();
		assertEquals(0, game.timesShownAgain);
		game.call("BlzHideOriginFrames", false);
		game.state.flushFrames();
		assertEquals(1, game.timesShownAgain);
	}

	private static StringFrame titleText(final PopupMenuFrame popup) {
		return (StringFrame) ((GlueTextButtonFrame) popup.getPopupTitleFrame()).getButtonText();
	}

	@Test
	void whatTheScriptDidToTheGamesOwnFramesIsDoneAgain() throws IOException {
		final Game game = new Game();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame button = game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 5);
		final UIFrame icon = game.frame("BlzFrameGetChild", button, 0);
		final UIFrame minimap = game.frame("BlzGetOriginFrame", origin(MINIMAP), 0);
		final UIFrame console = game.frame("BlzGetFrameByName", "Console", 0);
		assertSame(game.console, console);
		game.call("BlzEnableUIAutoPosition", false);
		game.call("BlzFrameSetVisible", button, false);
		game.call("BlzFrameClearAllPoints", icon);
		game.call("BlzFrameSetAbsPoint", icon, point(FramePoint.TOPLEFT), 0.1, 0.5);
		game.call("BlzFrameSetSize", icon, 0.03, 0.03);
		final UIFrame own = game.frame("BlzCreateFrameByType", "FRAME", "Own", root, "", 0);
		game.call("BlzHideOriginFrames", true);
		game.call("BlzFrameSetParent", minimap, own);
		game.call("BlzFrameSetAllPoints", minimap, own);

		final Game loaded = game.loaded();
		assertSameFrames(game, loaded);
		assertTrue(loaded.state.isOriginFramesHidden());
		assertFalse(loaded.state.isUiAutoPosition());
		assertFalse(loaded.ui.isAutoPosition());
		assertFalse(loaded.console.isVisible());
		assertTrue(loaded.buttons.get(5).isScriptHidden());
		assertSame(loaded.same(game, own), loaded.minimap.getParent());
		loaded.call("BlzHideOriginFrames", false);
		assertTrue(loaded.console.isVisible());
	}

	@Test
	void framesMovedAndDestroyedLeaveNothingBehind() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame first = game.frame("BlzCreateFrameByType", "FRAME", "First", root, "", 0);
		final UIFrame moved = game.frame("BlzCreateFrameByType", "TEXT", "Moved", first, "", 0);
		final UIFrame second = game.frame("BlzCreateFrameByType", "FRAME", "Second", root, "", 0);
		game.call("BlzFrameSetAbsPoint", first, point(FramePoint.BOTTOMLEFT), 0.2, 0.2);
		game.call("BlzFrameSetSize", first, 0.1, 0.1);
		game.call("BlzFrameSetPoint", second, point(FramePoint.BOTTOMLEFT), first, point(FramePoint.TOPRIGHT), 0.01,
				0.01);
		game.call("BlzFrameSetSize", second, 0.1, 0.1);
		game.call("BlzFrameSetParent", moved, second);
		final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", root, 0, 0);
		final UIFrame close = game.frame("BlzFrameGetChild", window, 1);
		game.call("BlzDestroyFrame", close);
		game.state.flushFrames();
		game.call("BlzDestroyFrame", first);
		// A frame behind the others, brought up again.
		game.call("BlzFrameSetLevel", second, 0);

		assertTrue(game.state.getFrameSaver().isGone(first));
		final Game loaded = game.loaded();
		// The point of the one destroyed is now a point of the screen; it is at the same place.
		assertEquals(0.31f / 0.8f * 1600, ((AbstractRenderableFrame) loaded.same(game, second)).getRenderBounds().x, 0.01f);
		assertEquals(0.31f / 0.6f * 1200, ((AbstractRenderableFrame) loaded.same(game, second)).getRenderBounds().y, 0.01f);
		assertSame(loaded.same(game, second), loaded.same(game, moved).getParent());
		assertEquals(names(game.ui), names(loaded.ui));
		assertEquals(1, ((AbstractUIFrame) loaded.same(game, window)).getChildFrames().size());
		final Game again = loaded.loaded();
		assertSameFrames(loaded, again);
	}

	private static List<String> names(final AbstractUIFrame frame) {
		final List<String> names = new ArrayList<>();
		for (final UIFrame child : frame.getChildFrames()) {
			names.add(child.getName());
		}
		return names;
	}

	@Test
	void aLongGameKeepsNoMoreThanItsFrames() {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame text = game.frame("BlzCreateFrameByType", "TEXT", "Time", root, "", 0);
		int size = 0;
		for (int i = 0; i < 1000; i++) {
			game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
			game.call("BlzFrameSetText", text, "time " + (1000 + i));
			final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", root, 0, i);
			final UIFrame close = game.frame("BlzFrameGetChild", window, 1);
			game.call("BlzFrameSetTooltip", window, text);
			game.call("BlzDestroyFrame", close);
			game.call("BlzDestroyFrame", window);
			// A script may go on with a frame it destroyed.
			game.call("BlzFrameSetText", close, "gone");
			game.call("BlzFrameSetVisible", window, false);
			if (i == 0) {
				size = kept(game);
			}
		}
		assertEquals(size, kept(game));
	}

	private static int kept(final Game game) {
		final Object saver = game.state.getFrameSaver();
		final FrameJournal journal = ((FrameNatives) TestObjects.get(saver, "natives")).keep().journal;
		return journal.tocs.size() + journal.made.size() + journal.settings.size() + journal.destroyed.size()
				+ journal.routes.size() + journal.partOf.size() + journal.firstChildren.size() + journal.firstParent.size();
	}

	@Test
	void aPartReachedByItsNumberIsFoundAgainInALoadedGame() throws IOException {
		final Game game = new Game();
		game.numberParts();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame bar = game.frame("BlzFrameGetChild", game.console, 7);
		assertSame(game.bar, bar);
		assertNull(game.frame("BlzFrameGetChild", game.console, 5), "no other frame in the place of one not known");
		assertEquals(8 + 13, game.call("BlzFrameGetChildrenCount", game.console).visit(IntegerJassValueVisitor.getInstance()));
		game.call("BlzFrameSetVisible", bar, false);
		final Game loaded = game.loaded();
		assertSame(loaded.bar, loaded.same(game, bar));
		assertFalse(loaded.bar.isVisible());
		game.call("BlzFrameSetParent", bar, game.minimap);
		assertNull(game.frame("BlzFrameGetChild", game.console, 7));
		game.call("BlzDestroyFrame", game.console);
		assertSame(root, game.ui);
	}

	@Test
	void aFrameTheInterfaceNoLongerHasIsAFrameOfItsOwn() throws IOException {
		final Game game = new Game();
		final UIFrame lost = new SimpleFrame("Lost", game.console);
		game.console.add(lost);
		final UIFrame found = game.frame("BlzFrameGetChild", game.console, 13);
		assertSame(lost, found);
		final Game loaded = game.loaded();
		assertNotNull(loaded.same(game, lost));
		assertNull(loaded.same(game, lost).getParent());
	}

	private static Game withOwnFiles() {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		return game;
	}

	@Test
	void aPartFoundByItsNameAndDestroyedStaysAway() throws IOException {
		final Game game = withOwnFiles();
		game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
		game.call("BlzDestroyFrame", game.frame("BlzGetFrameByName", "OwnTitle", 0));
		assertNull(game.frame("BlzGetFrameByName", "OwnTitle", 0));
		final Game loaded = game.loaded();
		assertNull(loaded.frame("BlzGetFrameByName", "OwnTitle", 0));
		assertSameFrames(game, loaded);
	}

	@Test
	void partsFoundByTheirNamesAreNotKeptAfterTheirWindows() {
		final Game game = withOwnFiles();
		int size = 0;
		for (int i = 0; i < 100; i++) {
			final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
			game.call("BlzDestroyFrame", game.frame("BlzGetFrameByName", "OwnTitle", 0));
			game.call("BlzDestroyFrame", window);
			if (i == 0) {
				size = kept(game);
			}
		}
		assertEquals(size, kept(game));
	}

	@Test
	void aFrameOfTheGameMovedAwayFromItsParentIsTheSameOne() throws IOException {
		final Game game = new Game();
		final UIFrame console = game.frame("BlzGetFrameByName", "Console", 0);
		final UIFrame minimap = game.frame("BlzFrameGetChild", console, 0);
		assertSame(game.minimap, minimap);
		final UIFrame icon = game.frame("BlzFrameGetChild", game.frame("BlzFrameGetChild", console, 3), 0);
		final UIFrame own = game.frame("BlzCreateFrameByType", "FRAME", "Own", game.ui, "", 0);
		game.call("BlzFrameSetParent", minimap, game.ui);
		game.call("BlzFrameSetParent", icon, own);
		game.call("BlzFrameSetVisible", console, false);
		final Game loaded = game.loaded();
		assertSame(loaded.minimap, loaded.same(game, minimap));
		assertSameFrames(game, loaded);
	}

	@Test
	void aSiblingIsTheSameOneAfterOthersWereDestroyedMovedOrRaised() throws IOException {
		final Game game = new Game();
		final UIFrame console = game.frame("BlzGetFrameByName", "Console", 0);
		final UIFrame fifth = game.frame("BlzFrameGetChild", console, 6);
		assertSame(game.buttons.get(5), fifth);
		game.call("BlzDestroyFrame", game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 2));
		game.call("BlzFrameSetParent", game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 1), game.ui);
		game.call("BlzFrameSetLevel", game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 3), 5);
		game.call("BlzFrameSetVisible", fifth, false);
		final Game loaded = game.loaded();
		assertSame(loaded.buttons.get(5), loaded.same(game, fifth));
		assertSameFrames(game, loaded);
	}

	@Test
	void aFrameOfTheGameThatWasDestroyedStaysAway() throws IOException {
		final Game game = new Game();
		final UIFrame console = game.frame("BlzGetFrameByName", "Console", 0);
		game.call("BlzDestroyFrame", game.frame("BlzFrameGetChild", game.frame("BlzFrameGetChild", console, 1), 0));
		game.call("BlzDestroyFrame", game.frame("BlzFrameGetChild", console, 0));
		assertSameFrames(game, game.loaded());
	}

	@Test
	void aPartTakenOutOfAWindowOutlivesIt() throws IOException {
		final Game game = withOwnFiles();
		final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
		final UIFrame title = game.frame("BlzFrameGetChild", window, 0);
		game.call("BlzFrameSetParent", title, game.ui);
		game.call("BlzDestroyFrame", window);
		game.call("BlzFrameSetText", title, "Score");
		final Game loaded = game.loaded();
		assertEquals("Score", loaded.text(loaded.same(game, title)));
		assertSameFrames(game, loaded);
		// Moved again, after the window has gone.
		game.call("BlzFrameSetParent", title, game.frame("BlzCreateFrameByType", "FRAME", "Own", game.ui, "", 0));
		assertSameFrames(game, game.loaded());
		game.call("BlzDestroyFrame", title);
		final FrameJournal journal = ((FrameNatives) TestObjects.get(game.state.getFrameSaver(), "natives")).keep().journal;
		assertEquals(0, journal.destroyed.size());
		assertEquals(1, journal.made.size());
	}

	@Test
	void whatWasPutInAWindowGoesWithItForGood() throws IOException {
		final Game game = withOwnFiles();
		final UIFrame console = game.frame("BlzGetFrameByName", "Console", 0);
		final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
		final UIFrame other = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 1);
		final UIFrame button = game.frame("BlzFrameGetChild", console, 4);
		final UIFrame icon = game.frame("BlzFrameGetChild", button, 0);
		game.call("BlzFrameSetParent", button, window);
		game.call("BlzFrameSetParent", icon, game.ui);
		game.call("BlzFrameSetParent", game.frame("BlzFrameGetChild", other, 0), window);
		final UIFrame made = game.frame("BlzCreateFrameByType", "FRAME", "Made", window, "", 0);
		game.call("BlzFrameSetParent", made, game.ui);
		game.call("BlzDestroyFrame", window);
		game.call("BlzFrameSetParent", made, other);
		final Game loaded = game.loaded();
		assertNotNull(loaded.same(game, made));
		assertNotNull(loaded.same(game, icon));
		assertSameFrames(game, loaded);
	}

	@Test
	void aWindowWithATakenOutPartIsForgottenWithTheLastPart() throws IOException {
		final Game game = withOwnFiles();
		int size = 0;
		for (int i = 0; i < 50; i++) {
			final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
			final UIFrame title = game.frame("BlzFrameGetChild", window, 0);
			final UIFrame close = game.frame("BlzFrameGetChild", window, 1);
			final UIFrame own = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 1);
			game.call("BlzFrameSetParent", title, game.ui);
			game.call("BlzFrameSetParent", close, own);
			game.call("BlzDestroyFrame", window);
			assertSameFrames(game, game.loaded());
			game.call("BlzDestroyFrame", title);
			assertSameFrames(game, game.loaded());
			game.call("BlzDestroyFrame", own);
			if (i == 0) {
				size = kept(game);
			}
		}
		assertEquals(size, kept(game));
	}

	@Test
	void aHiddenFrameOfTheGameInOneOfTheScriptStaysHiddenUntilItIsShown() throws IOException {
		final Game game = new Game();
		final UIFrame button = game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 5);
		game.call("BlzFrameSetVisible", button, false);
		game.call("BlzFrameSetParent", button, game.frame("BlzCreateFrameByType", "FRAME", "Own", game.ui, "", 0));
		assertFalse(button.isVisible());
		final Game loaded = game.loaded();
		assertFalse(loaded.same(game, button).isVisible());
		game.call("BlzFrameSetVisible", button, true);
		assertTrue(button.isVisible());
		assertTrue(game.loaded().same(game, button).isVisible());
	}

	@Test
	void aHiddenPartOfAWindowPutIntoTheGamesOwnFramesStaysHiddenUntilItIsShown() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
		final UIFrame title = game.frame("BlzFrameGetChild", window, 0);
		game.call("BlzFrameSetVisible", title, false);
		game.call("BlzFrameSetParent", title, game.minimap);

		final Game loaded = game.loaded();
		assertSameFrames(game, loaded);
		for (final Game each : new Game[] { game, loaded }) {
			final UIFrame part = each == game ? title : each.same(game, title);
			assertFalse(part.isVisible());
			each.call("BlzFrameSetVisible", part, true);
			assertTrue(part.isVisible());
		}
		assertSameFrames(game, loaded);
	}

	@Test
	void aFrameMadeUnderATextIsInOneWindowAtATimeAndInNoneOnceDestroyed() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final AbstractUIFrame first = (AbstractUIFrame) game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 0);
		final AbstractUIFrame second = (AbstractUIFrame) game.frame("BlzCreateFrame", "OwnWindow", game.ui, 0, 1);
		final UIFrame title = game.frame("BlzFrameGetChild", first, 0);
		final int parts = first.getChildFrames().size();
		final UIFrame icon = game.frame("BlzCreateFrameByType", "BACKDROP", "Icon", title, "", 0);
		assertTrue(first.getChildFrames().contains(icon));
		game.call("BlzFrameSetParent", icon, second);
		assertEquals(parts, first.getChildFrames().size());
		assertSameFrames(game, game.loaded());
		game.call("BlzDestroyFrame", icon);
		for (int i = 0; i < 3; i++) {
			game.call("BlzDestroyFrame", game.frame("BlzCreateFrameByType", "BACKDROP", "Icon", title, "", 0));
		}
		assertEquals(parts, first.getChildFrames().size());
		assertEquals(parts, second.getChildFrames().size());
		assertSameFrames(game, game.loaded());
	}

	@Test
	void aCallThatChangedNothingIsNotTheLastOne() throws IOException {
		final Game game = withOwnFiles();
		final UIFrame icon = game.frame("BlzCreateFrameByType", "BACKDROP", "Icon", game.ui, "", 0);
		game.call("BlzFrameSetTexture", icon, "Own\\A.blp", 0, true);
		game.call("BlzFrameSetTexture", icon, null, 0, true);
		game.call("BlzFrameSetScale", icon, 2.0);
		game.call("BlzFrameSetScale", icon, 0.0);
		final UIFrame text = game.frame("BlzCreateFrameByType", "TEXT", "Text", game.ui, "", 0);
		game.call("BlzFrameSetFont", text, "Fonts\\Own.ttf", 0.02, 0);
		game.call("BlzFrameSetFont", text, "Fonts\\Own.ttf", 0.0, 0);
		assertSameFrames(game, game.loaded());
	}

	/** SubString cuts between the bytes of a letter, as a text that appears letter by letter does. */
	@Test
	void aTextCutInsideALetterIsKept() throws IOException {
		final Game game = new Game();
		final UIFrame text = game.frame("BlzCreateFrameByType", "TEXT", "Text", game.ui, "", 0);
		final String cut = JassStrings.substring("a\u00e4", 0, 2);
		game.call("BlzFrameSetText", text, cut);
		final Game loaded = game.loaded();
		assertEquals(cut, loaded.text(loaded.same(game, text)));
	}
}
