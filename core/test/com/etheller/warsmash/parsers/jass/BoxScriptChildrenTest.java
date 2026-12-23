package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.ControlFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/**
 * BlzFrameGetChild counts the parts of an edit box, a scroll bar, a list box, a text area and a control in the order of the definition, a
 * replaced one keeping its place.
 */
class BoxScriptChildrenTest {
	private static UIFrame part(final String name) {
		return new GlueButtonFrame(name, null);
	}

	private static StringFrame text(final String name) {
		return new StringFrame(name, null, Color.WHITE, TextJustify.LEFT, TextJustify.MIDDLE, null, "", null, null);
	}

	/** The list's own highlights need a graphics card, so it is made without its constructor. */
	private static ListBoxFrame listBox() {
		final ListBoxFrame box = TestObjects.allocate(ListBoxFrame.class);
		TestObjects.set(box, "scriptChildren", new ArrayList<UIFrame>());
		return box;
	}

	@Test
	void editBoxHasItsBackdropAndText() {
		final EditBoxFrame box = new EditBoxFrame("Box", null, 0, Color.WHITE);
		assertEquals(Collections.emptyList(), FrameNatives.scriptChildren(box));
		final UIFrame backdrop = part("Backdrop");
		final StringFrame text = text("Text");
		box.setControlBackdrop(backdrop);
		box.setEditTextFrame(text);
		assertEquals(Arrays.asList(backdrop, text), FrameNatives.scriptChildren(box));

		final UIFrame newBackdrop = part("NewBackdrop");
		box.setControlBackdrop(newBackdrop);
		assertEquals(Arrays.asList(newBackdrop, text), FrameNatives.scriptChildren(box));
	}

	@Test
	void scrollBarHasItsPartsInTheOrderTheyAreSet() {
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", null, true);
		final UIFrame backdrop = part("Backdrop");
		final UIFrame disabled = part("Disabled");
		final UIFrame inc = part("Inc");
		final UIFrame dec = part("Dec");
		final UIFrame thumb = part("Thumb");
		bar.setControlBackdrop(backdrop);
		bar.setControlDisabledBackdrop(disabled);
		bar.setIncButtonFrame(inc);
		bar.setDecButtonFrame(dec);
		bar.setThumbButtonFrame(thumb);
		assertEquals(Arrays.asList(backdrop, disabled, inc, dec, thumb), FrameNatives.scriptChildren(bar));

		final UIFrame newInc = part("NewInc");
		bar.setIncButtonFrame(newInc);
		assertEquals(Arrays.asList(backdrop, disabled, newInc, dec, thumb), FrameNatives.scriptChildren(bar));

		final ScrollBarFrame other = new ScrollBarFrame("Other", null, true);
		other.setThumbButtonFrame(thumb);
		other.setControlBackdrop(backdrop);
		assertEquals(Arrays.asList(thumb, backdrop), FrameNatives.scriptChildren(other));
	}

	@Test
	void listBoxHasItsBackdropAndScrollBar() {
		final ListBoxFrame box = listBox();
		final UIFrame backdrop = part("Backdrop");
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", box, true);
		box.setControlBackdrop(backdrop);
		box.setScrollBarFrame(bar);
		final List<UIFrame> children = FrameNatives.scriptChildren(box);
		assertEquals(2, children.size());
		assertEquals(backdrop, children.get(0));
		assertEquals(bar, children.get(1));
		assertEquals(backdrop, box.getControlBackdrop());

		final UIFrame newBackdrop = part("NewBackdrop");
		box.setControlBackdrop(newBackdrop);
		assertEquals(Arrays.asList(newBackdrop, bar), FrameNatives.scriptChildren(box));
	}

	@Test
	void controlHasItsBackdrop() {
		final ControlFrame control = new ControlFrame("Control", null);
		assertEquals(Collections.emptyList(), FrameNatives.scriptChildren(control));
		final UIFrame backdrop = part("Backdrop");
		control.setControlBackdrop(backdrop);
		assertEquals(Arrays.asList(backdrop), FrameNatives.scriptChildren(control));
	}

	@Test
	void textAreaHasItsBackdropAndScrollBar() {
		final TextAreaFrame area = new TextAreaFrame("Area", null, null);
		final UIFrame backdrop = part("Backdrop");
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", area, true);
		area.setControlBackdrop(backdrop);
		area.setScrollBarFrame(bar);
		assertEquals(Arrays.asList(backdrop, bar), FrameNatives.scriptChildren(area));

		final UIFrame newBackdrop = part("NewBackdrop");
		area.setControlBackdrop(newBackdrop);
		assertEquals(Arrays.asList(newBackdrop, bar), FrameNatives.scriptChildren(area));

		final TextAreaFrame other = new TextAreaFrame("Other", null, null);
		other.setScrollBarFrame(bar);
		other.setControlBackdrop(backdrop);
		assertEquals(Arrays.asList(bar, backdrop), FrameNatives.scriptChildren(other));
	}

	@Test
	void partSetAfterTheScriptReadTheBoxIsSeen() {
		final EditBoxFrame box = new EditBoxFrame("Box", null, 0, Color.WHITE);
		final FrameReadCache cache = new FrameReadCache();
		cache.install(cache.capture(box));
		assertEquals(0, cache.lookup(box).children.size());
		box.setControlBackdrop(part("Backdrop"));
		cache.install(cache.capture(box));
		assertEquals(1, cache.lookup(box).children.size());
		box.setEditTextFrame(text("Text"));
		assertEquals(null, cache.lookup(box));
	}

	@Test
	void destroyedBoxIsForgottenWithItsParts() {
		final ListBoxFrame box = listBox();
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", box, true);
		final UIFrame thumb = part("Thumb");
		bar.setThumbButtonFrame(thumb);
		box.setScrollBarFrame(bar);
		final Set<UIFrame> gone = Collections.newSetFromMap(new IdentityHashMap<>());
		FrameKeep.collect(box, gone);
		assertEquals(3, gone.size());
		assertTrue(gone.contains(thumb));
	}
}
