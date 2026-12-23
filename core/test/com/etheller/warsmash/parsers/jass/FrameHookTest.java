package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** A trigger that listens to a frame of the script gets its events beside what the frame does by itself, after it. */
class FrameHookTest {
	private static final int CLICK = 1;
	private static final int MOUSE_UP = 4;
	private static final int MOUSE_DOWN = 5;
	private static final int CHECKED = 7;
	private static final int VALUE_CHANGED = 13;

	/** What happened, in order: the frame's own part or the event sent. */
	private final List<String> log = new ArrayList<>();
	private final FrameNatives natives = TestObjects.allocate(FrameNatives.class);
	private final FrameKeep keep = new FrameKeep();

	@BeforeEach
	void connect() {
		final CPlayerUnitOrderListener orders = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("frameEvent")) {
						this.log.add("event " + arguments[1] + " " + Math.round((Float) arguments[2]));
					}
					return null;
				});
		TestObjects.set(this.natives, "ui", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class },
				(proxy, method, arguments) -> method.getName().equals("getUnitOrderListener") ? orders : null));
		TestObjects.set(this.natives, "keep", this.keep);
	}

	/** As registering an event of the script's frame does, for each of its events. */
	private void listen(final UIFrame frame) {
		this.keep.scriptFrames.add(frame);
		for (int event = 0; event < 2; event++) {
			TestObjects.call(this.natives, "hook", new Class<?>[] { UIFrame.class, int.class }, frame,
					this.keep.idOf(frame));
		}
	}

	private List<String> taken() {
		final List<String> taken = new ArrayList<>(this.log);
		this.log.clear();
		return taken;
	}

	private ScrollBarFrame bar(final GlueButtonFrame inc, final GlueButtonFrame dec, final GlueButtonFrame thumb) {
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", null, true);
		bar.setIncButtonFrame(inc);
		bar.setDecButtonFrame(dec);
		bar.setThumbButtonFrame(thumb);
		bar.setChangeListener((gameUI, viewport, value) -> this.log.add("bar " + value));
		return bar;
	}

	private static GlueButtonFrame button(final String name) {
		return new GlueButtonFrame(name, null);
	}

	@Test
	void arrowsScrollAndTellTheTrigger() {
		final GlueButtonFrame inc = button("Inc");
		final GlueButtonFrame dec = button("Dec");
		final ScrollBarFrame bar = bar(inc, dec, button("Thumb"));
		listen(inc);
		listen(dec);
		inc.mouseDown(null, null);
		inc.mouseUp(null, null);
		inc.onClick(0);
		assertEquals(Arrays.asList("event " + MOUSE_DOWN + " 0", "bar 60", "event " + MOUSE_UP + " 0",
				"event " + CLICK + " 0"), taken());
		dec.mouseUp(null, null);
		assertEquals(50, bar.getValue());
		assertEquals(Arrays.asList("bar 50", "event " + MOUSE_UP + " 0"), taken());
	}

	@Test
	void thumbDragsAndTellsTheTrigger() {
		final GlueButtonFrame thumb = button("Thumb");
		final ScrollBarFrame bar = bar(button("Inc"), button("Dec"), thumb);
		bar.getRenderBounds().set(0, 0, 10, 100);
		listen(thumb);
		thumb.mouseDown(null, null);
		thumb.mouseDragged(null, null, 5, 80);
		assertEquals(80, bar.getValue());
		assertEquals(Arrays.asList("event " + MOUSE_DOWN + " 0", "bar 80"), taken());
	}

	@Test
	void barTellsItsListFirstAndThenTheTrigger() {
		final ScrollBarFrame bar = bar(button("Inc"), button("Dec"), button("Thumb"));
		listen(bar);
		bar.setValue(null, null, 70);
		assertEquals(Arrays.asList("bar 70", "event " + VALUE_CHANGED + " 70"), taken());
	}

	@Test
	void barKeepsItsTriggerWhenItGetsAnOwnerLater() {
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", null, true);
		listen(bar);
		bar.setChangeListener((gameUI, viewport, value) -> this.log.add("bar " + value));
		bar.setValue(null, null, 70);
		assertEquals(Arrays.asList("bar 70", "event " + VALUE_CHANGED + " 70"), taken());
	}

	@Test
	void listBoxStillFollowsItsBar() {
		final ListBoxFrame box = TestObjects.allocate(ListBoxFrame.class);
		TestObjects.set(box, "scriptChildren", new ArrayList<UIFrame>());
		final ScrollBarFrame bar = bar(button("Inc"), button("Dec"), button("Thumb"));
		box.setScrollBarFrame(bar);
		listen(bar);
		assertEquals(box, TestObjects.get(bar, "changeListener"));
	}

	@Test
	void itemOfAMenuIsStillChosen() {
		final MenuFrame menu = new MenuFrame("Menu", null);
		menu.setOnClick((button, index) -> this.log.add("item " + index));
		menu.setItems(null, Arrays.asList(new MenuItem("a", 0), new MenuItem("b", 1)));
		final GlueButtonFrame item = (GlueButtonFrame) menu.getChildFrames().get(1);
		listen(item);
		item.onClick(0);
		assertEquals(Arrays.asList("item 1", "event " + CLICK + " 0"), taken());
	}

	@Test
	void checkBoxTellsTheClickAndTheCheck() {
		final CheckBoxFrame box = new CheckBoxFrame("Box", null);
		box.setOnClick(() -> this.log.add("own"));
		listen(box);
		box.onClick(0);
		assertEquals(Arrays.asList("own", "event " + CLICK + " 0", "event " + CHECKED + " 0"), taken());
	}
}
