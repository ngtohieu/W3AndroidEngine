package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/** How large everything is that a finger can press in a game, and whether it is pressed where it is drawn. */
class FingerTargetsTest {
	/** The size below which the platform calls a target small for a finger, in dp. */
	private static final float SMALL = 40;
	/** How far the touched area may reach further on one side of the drawn one than on the other, in dp. */
	private static final float ASIDE = 1;

	@TempDir
	Path saves;

	/** Something drawn, in pixels of the window with y down. */
	private static final class Target {
		final String name;
		final Rectangle drawn;
		final boolean round;
		/** Shown but switched off, as there is nothing to choose. */
		boolean off;
		/** How far the touched area reaches beyond the drawn one to the left, the right, the top and the bottom. */
		final float[] beyond = new float[4];

		Target(final String name, final Rectangle drawn, final boolean round) {
			this.name = name;
			this.drawn = drawn;
			this.round = round;
		}

		/** The row of the table: the buttons of a kind share one. */
		String kind() {
			return this.name.replaceAll(" ?[0-9]+$", "");
		}
	}

	private static final class Row {
		float width = Float.MAX_VALUE;
		float height = Float.MAX_VALUE;
		String smallest;
		float gap = Float.MAX_VALUE;
		String neighbour;
		final float[] least = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
		final float[] most = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
	}

	private final Map<String, Row> phone = new TreeMap<>();
	private final Map<String, Row> tablet = new TreeMap<>();
	private final Set<String> faults = new TreeSet<>();

	private interface Window {
		List<GameWindows.Control> open(GameWindows windows) throws IOException;
	}

	@Test
	void everythingIsPressedWhereItIsDrawn() throws IOException {
		final Map<String, Window> windows = new TreeMap<>();
		windows.put("chat window", GameWindows::chatWindow);
		windows.put("alliance window", GameWindows::allianceWindow);
		windows.put("quest log", GameWindows::questLog);
		windows.put("menu", all -> {
			all.menu();
			return all.openMenu();
		});
		for (final String page : new String[] { "GameplayButton", "VideoButton", "SoundButton" }) {
			windows.put("options " + page.replace("Button", ""), all -> {
				all.menu();
				all.openMenu();
				all.press("OptionsButton");
				return all.press(page);
			});
		}
		windows.put("score screen", GameWindows::scoreScreen);
		windows.put("dialog", all -> {
			final List<GameWindows.Control> buttons = new ArrayList<>();
			for (final CScriptDialogButton button : all.scriptDialog().getButtons()) {
				buttons.add(new GameWindows.Control("choice", all.place(button.getButtonFrame())));
			}
			return buttons;
		});
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : HudPartsTest.SCREENS) {
				for (final int size : new int[] { 80, 100, 120, 150 }) {
					final String at = " at " + screen[0] + "x" + screen[1] + ", " + size + " %, " + data;
					for (final boolean arena : new boolean[] { false, true }) {
						try (GameFingers fingers = fingers(screen, size, data, arena)) {
							fingers.useGroups();
							if (arena) {
								OneAnswerTest.heroOnTheConsole(fingers);
							}
							measure(fingers, parts(fingers), at);
						}
					}
				}
				for (final Map.Entry<String, Window> window : windows.entrySet()) {
					try (GameFingers fingers = fingers(screen, 100, data, false)) {
						final List<Target> targets = new ArrayList<>();
						for (final GameWindows.Control control : window.getValue().open(fingers.windows)) {
							final Target target = new Target(window.getKey() + ": " + control.name, fingers.pixels(control.at),
									false);
							final UIFrame frame = fingers.windows.hud.stage.root.getFrameByName(control.name, 0);
							target.off = (frame != null) && !(boolean) TestObjects.get(frame, "enabled");
							targets.add(target);
						}
						measure(fingers, targets, " at " + screen[0] + "x" + screen[1] + ", " + data);
					}
				}
			}
		}
		System.out.println(table("phone", this.phone) + table("tablet", this.tablet));
		none(this.faults);
	}

	private GameFingers fingers(final int[] screen, final int size, final HudStage.Data data, final boolean arena)
			throws IOException {
		final HudStage hud = new HudStage(screen[0], screen[1], size, data, arena, 3, WindowFrames.all(0.4f));
		return new GameFingers(new GameWindows(hud, 24, this.saves),
				arena ? TouchLayout.HERO_ARENA : TouchLayout.SMART);
	}

	private static List<Target> parts(final GameFingers fingers) {
		final List<Target> all = new ArrayList<>();
		for (final HudStage.Part part : fingers.windows.hud.parts()) {
			// the first two are shown in some games only, and not in the one of the stage; the picture takes no press
			if (part.touchable && !part.name.equals("arena deny") && !part.name.equals("arena attribute")
					&& !part.name.equals("portrait")) {
				all.add(new Target(part.name, fingers.pixels(part.at), part.round));
			}
		}
		return all;
	}

	private void measure(final GameFingers fingers, final List<Target> targets, final String at) {
		final Map<String, Row> rows = Gdx.graphics.getWidth() / (float) Gdx.graphics.getHeight() < 1.7f ? this.tablet
				: this.phone;
		final float dp = Gdx.graphics.getDensity();
		for (final Target target : targets) {
			final Row row = rows.computeIfAbsent(target.kind(), kind -> new Row());
			final float width = target.drawn.width / dp;
			final float height = target.drawn.height / dp;
			if (Math.min(width, height) < Math.min(row.width, row.height)) {
				row.smallest = at;
			}
			row.width = Math.min(row.width, width);
			row.height = Math.min(row.height, height);
			for (final Target other : targets) {
				final float gap = gap(target, other) / dp;
				if ((other != target) && (gap < row.gap)) {
					row.gap = gap;
					row.neighbour = other.name + at;
				}
			}
			touched(fingers, target, dp, at);
			for (int side = 0; side < 4; side++) {
				row.least[side] = Math.min(row.least[side], target.beyond[side]);
				row.most[side] = Math.max(row.most[side], target.beyond[side]);
			}
		}
	}

	/** Goes from the middle to each side for as long as the same thing answers. */
	private void touched(final GameFingers fingers, final Target target, final float dp, final String at) {
		final float x = target.drawn.x + (target.drawn.width / 2);
		final float y = target.drawn.y + (target.drawn.height / 2);
		final Object self = fingers.under(x, y);
		if ((self == null) && target.off) {
			return;
		}
		if (self == null) {
			this.faults.add(target.name + " takes no press in its middle" + at);
			return;
		}
		final boolean[] cut = new boolean[4];
		for (int side = 0; side < 4; side++) {
			final float drawn = (side < 2 ? target.drawn.width : target.drawn.height) / 2;
			float reach = 0;
			Object there = self;
			while (self.equals(there) && (reach < (drawn + (30 * dp)))) {
				reach++;
				there = fingers.under(x + (side == 0 ? -reach : side == 1 ? reach : 0),
						y + (side == 2 ? -reach : side == 3 ? reach : 0));
			}
			cut[side] = (there != null) && !self.equals(there);
			target.beyond[side] = (reach - 0.5f - drawn) / dp;
			// the buttons at the ends of a scroll bar and its thumb are parts of it
			if ((target.beyond[side] < -ASIDE) && !(there instanceof UIFrame && target.name.endsWith("ScrollBar"))) {
				this.faults.add(target.name + " is not pressed on " + -target.beyond[side] + " dp of its "
						+ new String[] { "left", "right", "top", "bottom" }[side] + at + (cut[side] ? ", " + there : ""));
			}
		}
		for (int side = 0; side < 4; side += 2) {
			// where a neighbour begins the touched area ends early
			if (!cut[side] && !cut[side + 1] && (Math.abs(target.beyond[side] - target.beyond[side + 1]) > ASIDE)) {
				this.faults.add(target.name + " is pressed beside itself: " + target.beyond[side] + " and "
						+ target.beyond[side + 1] + " dp" + at);
			}
		}
	}

	private static float gap(final Target a, final Target b) {
		final float apartX = Math.abs((a.drawn.x + (a.drawn.width / 2)) - b.drawn.x - (b.drawn.width / 2));
		final float apartY = Math.abs((a.drawn.y + (a.drawn.height / 2)) - b.drawn.y - (b.drawn.height / 2));
		final float reach = ((a.round ? a.drawn.height : 0) + (b.round ? b.drawn.height : 0)) / 2;
		final float x = apartX - (((a.round ? 0 : a.drawn.width) + (b.round ? 0 : b.drawn.width)) / 2);
		final float y = apartY - (((a.round ? 0 : a.drawn.height) + (b.round ? 0 : b.drawn.height)) / 2);
		return ((x > 0) && (y > 0) ? (float) Math.hypot(x, y) : Math.max(x, y)) - reach;
	}

	private static String table(final String device, final Map<String, Row> rows) {
		final StringBuilder all = new StringBuilder(device + ": width x height in dp at the least, gap, touched beyond the"
				+ " drawn on the left, right, top, bottom\n");
		for (final Map.Entry<String, Row> entry : rows.entrySet()) {
			final Row row = entry.getValue();
			all.append(String.format("%-46s %5.1f x %5.1f %s%s; beyond", entry.getKey(), row.width, row.height,
					Math.min(row.width, row.height) < SMALL ? "SMALL" + row.smallest : "",
					row.neighbour == null ? "" : String.format(" gap %5.1f to %s", row.gap, row.neighbour)));
			for (int side = 0; side < 4; side++) {
				all.append(String.format(" %.1f..%.1f", row.least[side], row.most[side]));
			}
			all.append('\n');
		}
		return all.toString();
	}
}
