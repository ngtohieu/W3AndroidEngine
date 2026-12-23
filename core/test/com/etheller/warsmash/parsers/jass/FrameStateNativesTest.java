package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.ControlFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame2;
import com.etheller.warsmash.parsers.fdf.frames.StatusBarSpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** The natives that set and read a frame's state, called on every kind of frame as a script calls them. */
class FrameStateNativesTest {
	private final JassProgram program = new JassProgram();
	private final FrameNatives natives = TestObjects.allocate(FrameNatives.class);
	private final List<String> log = new ArrayList<>();

	@BeforeEach
	void register() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "gameUI", TestObjects.allocate(GameUI.class));
		TestObjects.set(this.natives, "program", this.program);
		TestObjects.set(this.natives, "viewer", viewer);
		TestObjects.set(this.natives, "keep", new FrameKeep());
		TestObjects.set(this.natives, "reads", new FrameReadCache());
		TestObjects.set(this.natives, "commands", new RenderCommands(TestObjects.allocate(LocalUiLink.class)));
		TestObjects.set(this.natives, "ui", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
					this.log.add(method.getName() + " " + arguments[1]);
					return null;
				}));
		for (final String part : new String[] { "registerLayout", "registerContent", "registerState",
				"registerEvents" }) {
			TestObjects.call(this.natives, part, new Class<?>[0]);
		}
	}

	private JassValue call(final String name, final UIFrame frame, final JassValue... arguments) {
		final List<JassValue> all = new ArrayList<>();
		all.add(new HandleJassValue(null, frame));
		all.addAll(Arrays.asList(arguments));
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(all, null, null);
	}

	private void value(final UIFrame frame, final double value) {
		call("BlzFrameSetValue", frame, RealJassValue.of(value));
	}

	private void range(final UIFrame frame, final double min, final double max) {
		call("BlzFrameSetMinMaxValue", frame, RealJassValue.of(min), RealJassValue.of(max));
	}

	private void step(final UIFrame frame, final double step) {
		call("BlzFrameSetStepSize", frame, RealJassValue.of(step));
	}

	private float value(final UIFrame frame) {
		return call("BlzFrameGetValue", frame).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private boolean isEnabled(final UIFrame frame) {
		return call("BlzFrameGetEnable", frame).visit(BooleanJassValueVisitor.getInstance());
	}

	private static SimpleStatusBarFrame bar() {
		return new SimpleStatusBarFrame("Bar", null, false, false, 0);
	}

	private static List<UIFrame> everyKind() {
		final SpriteFrame2 sprite = TestObjects.allocate(SpriteFrame2.class);
		TestObjects.set(sprite, "childFrames", new ArrayList<>());
		return Arrays.asList(new SimpleFrame("Frame", null), new ControlFrame("Control", null),
				new BackdropFrame("Backdrop", null, false, false, null, null, 0, 0, new Vector4Definition(0, 0, 0, 0),
						null, false),
				new TextureFrame("Texture", null, false, null), new StringFrame("Text", null, Color.WHITE, null, null,
						null, "", null, null),
				new GlueButtonFrame("Button", null), new GlueTextButtonFrame("TextButton", null),
				new CheckBoxFrame("CheckBox", null), new PopupMenuFrame("Popup", null), new MenuFrame("Menu", null),
				new SimpleButtonFrame("SimpleButton", null), new SimpleCheckBoxFrame("SimpleCheckBox", null),
				new EditBoxFrame("EditBox", null, 0, Color.WHITE), new TextAreaFrame("TextArea", null, null),
				new ScrollBarFrame("Slider", null, false), bar(), new StatusBarSpriteFrame("StatusBar", null, null, null),
				new SpriteFrame("Sprite", null, null, null), sprite);
	}

	@Test
	void noKindOfFrameFailsAndEachTellsWhatWasSet() {
		for (final UIFrame frame : everyKind()) {
			final String kind = frame.getClass().getSimpleName();
			assertTrue(isEnabled(frame), kind);
			call("BlzFrameSetEnable", frame, BooleanJassValue.FALSE);
			assertFalse(isEnabled(frame), kind);
			call("BlzFrameSetEnable", frame, BooleanJassValue.TRUE);
			assertTrue(isEnabled(frame), kind);
			for (final int alpha : new int[] { 0, 1, 127, 254, 255 }) {
				call("BlzFrameSetAlpha", frame, IntegerJassValue.of(alpha));
				assertEquals(IntegerJassValue.of(alpha).toString(), call("BlzFrameGetAlpha", frame).toString(), kind);
			}
			call("BlzFrameSetScale", frame, RealJassValue.of(2));
			call("BlzFrameSetLevel", frame, IntegerJassValue.of(3));
			call("BlzFrameSetVertexColor", frame, IntegerJassValue.of(0x80FF0000));
			call("BlzFrameSetSpriteAnimate", frame, IntegerJassValue.of(2), IntegerJassValue.of(0));
			call("BlzFrameSetFocus", frame, BooleanJassValue.TRUE);
			call("BlzFrameCageMouse", frame, BooleanJassValue.TRUE);
			range(frame, 0, 10);
			step(frame, 1);
			value(frame, 4);
		}
	}

	@Test
	void noFrameIsPassedOver() {
		assertFalse(isEnabled(null));
		call("BlzFrameSetEnable", null, BooleanJassValue.FALSE);
		value(null, 1);
		assertEquals(0, value(null));
	}

	@Test
	void disabledTextBoxLosesTheFocusAndTakesNone() {
		final EditBoxFrame box = new EditBoxFrame("EditBox", null, 0, Color.WHITE);
		call("BlzFrameSetEnable", box, BooleanJassValue.FALSE);
		assertFalse(box.isFocusable());
		assertEquals(Arrays.asList("setScriptFocus false"), this.log);
	}

	@Test
	void colorOfAModelLeavesTheOpacityOfItsFrame() {
		final SpriteFrame sprite = new SpriteFrame("Sprite", null, null, new FitViewport(800, 600));
		final MdxComplexInstance model = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(model, "vertexColor", new float[] { 1, 1, 1, 1 });
		TestObjects.set(model, "localLocation", new Vector3());
		TestObjects.set(model, "localScale", new Vector3(1, 1, 1));
		TestObjects.set(sprite, "instance", model);
		call("BlzFrameSetAlpha", sprite, IntegerJassValue.of(51));
		call("BlzFrameSetVertexColor", sprite, IntegerJassValue.of(0xFFFF0000));
		assertArrayEquals(new float[] { 1, 0, 0, 0.2f }, model.vertexColor, 0.001f);
		call("BlzFrameSetVertexColor", sprite, IntegerJassValue.of(0x3300FF00));
		assertArrayEquals(new float[] { 0, 1, 0, 0.04f }, model.vertexColor, 0.001f);
	}

	@Test
	void checkMarkIsThatOfTheDisabledBox() {
		final CheckBoxFrame box = new CheckBoxFrame("CheckBox", null);
		final UIFrame mark = new SimpleFrame("Mark", box);
		final UIFrame disabledMark = new SimpleFrame("DisabledMark", box);
		box.setCheckBoxCheckHighlight(mark);
		box.setCheckBoxDisabledCheckHighlight(disabledMark);
		box.setChecked(true);
		call("BlzFrameSetEnable", box, BooleanJassValue.FALSE);
		assertEquals(disabledMark, TestObjects.get(box, "activeChildHighlight"));
	}

	@Test
	void statusBarKeepsItsValueWhenTheRangeChanges() {
		for (final UIFrame bar : new UIFrame[] { bar(), new StatusBarSpriteFrame("StatusBar", null, null, null) }) {
			range(bar, 0, 100);
			value(bar, 33);
			assertEquals(33, value(bar));
			range(bar, 0, 200);
			assertEquals(33, value(bar));
			range(bar, 0, 20);
			assertEquals(20, value(bar));
			value(bar, -5);
			assertEquals(0, value(bar));
		}
		final SimpleStatusBarFrame bar = bar();
		value(bar, 50);
		range(bar, 0, 100);
		assertEquals(50, value(bar));
		assertEquals(0.5f, bar.getValue());
	}

	@Test
	void aStepGivesAStatusBarNoRange() {
		for (final UIFrame bar : new UIFrame[] { bar(), new StatusBarSpriteFrame("StatusBar", null, null, null) }) {
			value(bar, 0.5);
			step(bar, 0.1);
			assertEquals(0.5f, value(bar));
			assertEquals(0.5f, bar instanceof SimpleStatusBarFrame ? ((SimpleStatusBarFrame) bar).getValue()
					: ((StatusBarSpriteFrame) bar).getValue());
			value(bar, 50);
			step(bar, 1);
			range(bar, 0, 100);
			step(bar, 10);
			assertEquals(50, value(bar));
		}
	}

	@Test
	void barTheGameFillsTellsWhatItShows() {
		final SimpleStatusBarFrame bar = bar();
		value(bar, 0.25);
		bar.setValue(0.75f);
		assertEquals(0.75f, value(bar));
		range(bar, 0, 100);
		assertEquals(75, value(bar));
		assertEquals(0.75f, bar.getValue());
	}

	@Test
	void sliderTellsTheValueItWasGiven() {
		final ScrollBarFrame slider = new ScrollBarFrame("Slider", null, false);
		range(slider, 0, 5000);
		value(slider, 1234);
		assertEquals(1234, value(slider));
		value(slider, 9999);
		assertEquals(5000, value(slider));
		slider.setValue(null, null, 500);
		assertEquals(2500, value(slider));
		step(slider, 100);
		value(slider, 1234);
		assertEquals(1200, value(slider));
	}

	@Test
	void stepOfASliderLeavesTheRangeOfItsDefinition() {
		final ScrollBarFrame slider = new ScrollBarFrame("Slider", null, false);
		slider.setMinValue(2);
		slider.setMaxValue(12);
		slider.setValue(null, null, 4);
		step(slider, 2);
		assertEquals(4, value(slider));
		value(slider, 50);
		assertEquals(12, value(slider));
		value(slider, 0);
		assertEquals(2, value(slider));
	}

	@Test
	void valueOfAPopupMenuIsItsItem() {
		final PopupMenuFrame popup = new PopupMenuFrame("Popup", null);
		final MenuFrame menu = new MenuFrame("Menu", popup);
		menu.add(new MenuItem("a", 0));
		menu.add(new MenuItem("b", 1));
		popup.setPopupMenuFrame(menu);
		value(popup, 1);
		assertEquals(1, value(popup));
		value(popup, 7);
		assertEquals(1, value(popup));
	}

	@Test
	void textOfATextAreaIsRead() {
		final TextAreaFrame area = new TextAreaFrame("TextArea", null, null);
		TestObjects.set(area, "text", "a|nb");
		assertEquals("a|nb", call("BlzFrameGetText", area).visit(StringJassValueVisitor.getInstance()));
	}

	@Test
	void forgottenFrameLeavesNothing() {
		final FrameKeep keep = (FrameKeep) TestObjects.get(this.natives, "keep");
		final UIFrame bar = bar();
		value(bar, 1);
		call("BlzFrameSetEnable", bar, BooleanJassValue.FALSE);
		keep.forget(Arrays.asList(bar));
		assertNull(keep.values.get(bar));
		assertTrue(keep.disabled.isEmpty());
	}
}
