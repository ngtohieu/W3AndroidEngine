package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/** Of all that lies under a finger only one thing answers it, and the world under the interface never does. */
class OneAnswerTest {
	private static final int[][] SHAPES = { { 1080, 1200 }, { 2208, 1840 }, { 1920, 1080 }, { 2400, 1080 } };

	@TempDir
	Path saves;

	private interface Check {
		void on(GameFingers fingers, HudStage.Part part, float[] at, String what);
	}

	/** On every part of the usual console a finger can use, with every layout but the Hero Arena one. */
	private void onEveryPart(final Check check) throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				for (final TouchLayout layout : new TouchLayout[] { TouchLayout.CLASSIC, TouchLayout.SMART }) {
					try (GameFingers fingers = fingers(screen, data, layout)) {
						for (final HudStage.Part part : fingers.windows.hud.parts()) {
							// the groups and Shift are asked by their places alone, and have a test of their own
							if (part.touchable && !part.name.startsWith("group") && !part.name.equals("shift")) {
								check.on(fingers, part, fingers.middle(part.at),
										part.name + " at " + screen[0] + "x" + screen[1] + ", " + data + ", " + layout);
							}
						}
					}
				}
			}
		}
	}

	private GameFingers fingers(final int[] screen, final HudStage.Data data, final TouchLayout layout)
			throws IOException {
		final HudStage hud = new HudStage(screen[0], screen[1], 100, data, false, 3, WindowFrames.all(0.4f));
		return new GameFingers(new GameWindows(hud, 4, this.saves), layout);
	}

	/** A place of the world with nothing of the interface near it. */
	private static float[] world(final GameFingers fingers) {
		return fingers.point(fingers.windows.hud.screen(), 0.45f, 0.6f);
	}

	private static void only(final GameFingers fingers, final int atMost, final boolean camera, final String what,
			final Set<String> faults) {
		final List<String> answered = fingers.answered();
		if (answered.stream().anyMatch(answer -> answer.startsWith("world") || answer.equals("zoom")
				|| (!camera && answer.equals("camera")))) {
			faults.add("the world answers: " + answered + " on " + what);
		}
		else if (answered.size() > atMost) {
			faults.add("answers: " + answered + " on " + what);
		}
		if (!fingers.atRest()) {
			faults.add("still held: " + fingers.pressed + " on " + what);
			fingers.pressed.clear();
			fingers.ui.mouseDownUIFrame = null;
		}
	}

	@Test
	void oneFinger() throws IOException {
		final Set<String> faults = new TreeSet<>();
		onEveryPart((fingers, part, at, what) -> {
			final boolean minimap = part.name.equals("minimap");
			fingers.down(0, at);
			fingers.up(0, at);
			fingers.pass(600);
			if (!minimap && !part.name.equals("portrait") && (fingers.answers.size() != 1)) {
				faults.add("a tap has " + fingers.answers + " on " + what);
			}
			only(fingers, 1, minimap, "a tap on " + what, faults);

			fingers.down(0, at);
			fingers.pass(700);
			fingers.up(0, at);
			fingers.pass(600);
			only(fingers, 1, minimap, "a long press on " + what, faults);

			final float[] world = world(fingers);
			fingers.down(0, at);
			fingers.glide(0, at, world);
			fingers.up(0, world);
			fingers.pass(600);
			// an item that is dragged out is not an answer to a click: nobody carries one here
			only(fingers, 1, minimap, "a drag from " + what, faults);
		});
		none(faults);
	}

	@Test
	void aDragThatBeganOnTheWorldIsTheWorldsToItsEnd() throws IOException {
		final Set<String> faults = new TreeSet<>();
		onEveryPart((fingers, part, at, what) -> {
			final float[] world = world(fingers);
			for (final int rest : new int[] { 0, 300 }) {
				fingers.answered();
				fingers.down(0, world);
				fingers.pass(rest);
				fingers.glide(0, world, at);
				final List<String> before = fingers.answered();
				fingers.up(0, at);
				fingers.pass(600);
				final List<String> after = fingers.answered();
				if (!fingers.answers.isEmpty() || before.stream().anyMatch(answer -> !answer.startsWith("world point")
						&& !((rest == 0) && answer.equals("camera"))) || (after.size() > 0)) {
					faults.add(before + " then " + after + " for a drag that ends on " + what);
				}
				if (!fingers.atRest()) {
					faults.add("still held: " + fingers.pressed + " after a drag to " + what);
				}
			}
		});
		none(faults);
	}

	@Test
	void twoFingersOnTheInterfaceLeaveTheWorldAlone() throws IOException {
		final Set<String> faults = new TreeSet<>();
		onEveryPart((fingers, part, at, what) -> {
			final boolean minimap = part.name.equals("minimap");
			final float[] beside = { at[0] + 20, at[1] };
			final float[] world = world(fingers);
			fingers.down(0, at);
			fingers.down(1, beside);
			fingers.up(1, beside);
			fingers.up(0, at);
			fingers.pass(600);
			only(fingers, 1, minimap, "a two finger tap on " + what, faults);

			for (final float[] second : new float[][] { beside, world }) {
				fingers.down(0, at);
				fingers.down(1, second);
				for (int step = 1; step < 8; step++) {
					fingers.move(1, new float[] { second[0] + (step * 25), second[1] - (step * 25) });
				}
				fingers.up(1, new float[] { second[0] + 175, second[1] - 175 });
				fingers.up(0, at);
				fingers.pass(600);
				only(fingers, 1, minimap, (second == world ? "a finger here and one on the world, " : "a pinch on ") + what,
						faults);
			}
		});
		none(faults);
	}

	@Test
	void anAimedCommandIsNotCarriedOutUnderTheConsole() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				try (GameFingers fingers = fingers(screen, data, TouchLayout.SMART)) {
					final Rectangle bar = fingers.windows.hud.part("resource bar").at;
					for (final float across : new float[] { 0.02f, 0.5f, 0.98f }) {
						final float[] at = fingers.point(bar, across, 0.5f);
						for (final int rest : new int[] { 0, 700 }) {
							fingers.aimCommand();
							fingers.down(0, at);
							fingers.pass(rest);
							fingers.up(0, at);
							fingers.pass(600);
							only(fingers, 1, false, "the resource bar with a command aimed at " + screen[0] + "x" + screen[1]
									+ ", " + data, faults);
						}
					}
				}
			}
		}
		none(faults);
	}

	/** The pictures of the console reach over its edge with nothing drawn there, and there the world is seen. */
	@Test
	void theWorldIsReachedOverTheConsoleAndNotThroughIt() throws IOException {
		for (final int[] screen : SHAPES) {
			try (GameFingers fingers = fingers(screen, HudStage.Data.WIDE, TouchLayout.SMART)) {
				final Rectangle world = new Rectangle();
				assertTrue(fingers.ui.worldBarClip(world));
				final float x = world.x + (world.width * 0.45f);
				final float strip = world.height * 0.04f;
				picture(fingers, fingers.ui.consoleUI, "Tall",
						new Rectangle(world.x, world.y - strip, world.width, strip * 2));
				assertTrue(aimedAt(fingers, x, world.y + (strip / 2)), "over the console");
				assertFalse(aimedAt(fingers, x, world.y - (strip / 2)), "on the console");
			}
		}
	}

	@Test
	void theErrorLineAndUnseenFramesLetTheWorldAnswer() throws IOException {
		try (GameFingers fingers = fingers(SHAPES[2], HudStage.Data.WIDE, TouchLayout.SMART)) {
			final Rectangle world = new Rectangle();
			assertTrue(fingers.ui.worldBarClip(world));
			final float x = world.x + (world.width * 0.45f);
			final float y = world.y + (world.height * 0.5f);
			final UIFrame root = (UIFrame) TestObjects.get(fingers.ui, "rootFrame");
			picture(fingers, root, "SmashErrorMessageFrame", world);
			assertTrue(aimedAt(fingers, x, y), "on the error line");
			final TextureFrame cover = picture(fingers, root, "Cover", world);
			assertFalse(aimedAt(fingers, x, y), "on a picture of the map");
			TestObjects.set(cover, "renderAlpha", 0f);
			assertTrue(aimedAt(fingers, x, y), "on one nobody sees");
		}
	}

	@SuppressWarnings("unchecked")
	private static TextureFrame picture(final GameFingers fingers, final UIFrame parent, final String name,
			final Rectangle at) {
		final TextureFrame picture = new TextureFrame(name, parent, false, null);
		TestObjects.set(picture, "renderBounds", new Rectangle(at));
		((List<UIFrame>) TestObjects.get(parent, "childFrames")).add(picture);
		return picture;
	}

	/** Whether a command aimed with a tap at this point of the interface is carried out in the world. */
	private static boolean aimedAt(final GameFingers fingers, final float x, final float y) {
		fingers.answered();
		fingers.aimCommand();
		final float[] at = fingers.pixels(x, y);
		fingers.down(0, at);
		fingers.up(0, at);
		fingers.pass(600);
		return fingers.answered().stream().anyMatch(answer -> answer.startsWith("world"));
	}

	private interface Window {
		List<GameWindows.Control> open(GameWindows windows) throws IOException;
	}

	/** Every window with things to press, as the game opens it. */
	private static Map<String, Window> windows() {
		final Map<String, Window> all = new LinkedHashMap<>();
		all.put("chat window", GameWindows::chatWindow);
		all.put("alliance window", GameWindows::allianceWindow);
		all.put("quest log", GameWindows::questLog);
		all.put("menu", windows -> {
			windows.menu();
			return windows.openMenu();
		});
		all.put("options", windows -> {
			windows.menu();
			windows.openMenu();
			windows.press("OptionsButton");
			return windows.press("SoundButton");
		});
		all.put("score screen", GameWindows::scoreScreen);
		all.put("dialog", windows -> {
			final List<GameWindows.Control> buttons = new ArrayList<>();
			for (final CScriptDialogButton button : windows.scriptDialog().getButtons()) {
				buttons.add(new GameWindows.Control("choice", windows.place(button.getButtonFrame())));
			}
			return buttons;
		});
		return all;
	}

	/** Nothing a window has is done twice or by what is behind it, whatever the fingers do on it. */
	@Test
	void inAWindow() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final Map.Entry<String, Window> window : windows().entrySet()) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int[] screen : SHAPES) {
					final int count;
					try (GameFingers fingers = fingers(screen, data, TouchLayout.SMART)) {
						count = window.getValue().open(fingers.windows).size();
					}
					for (int gesture = 0; gesture < 5; gesture++) {
						for (int i = 0; i < count; i++) {
							try (GameFingers fingers = fingers(screen, data, TouchLayout.SMART)) {
								final GameWindows.Control control = window.getValue().open(fingers.windows).get(i);
								fingers.answered();
								final float[] at = fingers.middle(control.at);
								final float[] beside = { at[0] + 20, at[1] };
								final float[] world = fingers.point(fingers.windows.hud.screen(), 0.02f, 0.5f);
								fingers.down(0, at);
								if (gesture == 1) {
									fingers.pass(700);
								}
								else if (gesture == 2) {
									fingers.glide(0, at, world);
								}
								else if (gesture > 2) {
									final float[] second = gesture == 3 ? beside : world;
									fingers.down(1, second);
									fingers.glide(1, second, new float[] { second[0] + 150, second[1] + 150 });
									fingers.up(1, new float[] { second[0] + 150, second[1] + 150 });
								}
								fingers.up(0, gesture == 2 ? world : at);
								fingers.pass(600);
								only(fingers, 1, false, GESTURES[gesture] + control.name + " of the " + window.getKey() + " at "
										+ screen[0] + "x" + screen[1] + ", " + data, faults);
							}
						}
					}
				}
			}
		}
		none(faults);
	}

	private static final String[] GESTURES = { "a tap on ", "a long press on ", "a drag from ", "a pinch on ",
			"a finger on the world and one on " };

	/** A window that comes up under a finger or goes away under it takes nothing of the press. */
	@Test
	void aWindowThatOpensOrClosesUnderAFinger() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				for (final int rest : new int[] { 0, 300, 700 }) {
					for (final TouchLayout layout : new TouchLayout[] { TouchLayout.CLASSIC, TouchLayout.SMART }) {
						for (final boolean moved : new boolean[] { false, true }) {
							for (final boolean opens : new boolean[] { false, true }) {
								try (GameFingers fingers = fingers(screen, data, layout)) {
									final CScriptDialog dialog = fingers.windows.scriptDialog();
									final Rectangle button = fingers.windows.place(dialog.getButtons().get(2).getButtonFrame());
									fingers.windows.hud.stage.messages.displayScriptDialog(dialog, !opens);
									fingers.answered();
									final float[] at = fingers.middle(button);
									final float[] to = moved ? new float[] { at[0] + 60, at[1] } : at;
									fingers.down(0, at);
									fingers.windows.hud.stage.messages.displayScriptDialog(dialog, opens);
									fingers.pass(rest);
									if (moved) {
										fingers.glide(0, at, to);
									}
									fingers.up(0, to);
									fingers.pass(600);
									only(fingers, 0, false, "a dialog that " + (opens ? "opens" : "closes") + " after " + rest
											+ (moved ? ", moved" : "") + " at " + screen[0] + "x" + screen[1] + ", " + data + ", "
											+ layout, faults);
								}
							}
						}
					}
				}
			}
		}
		none(faults);
	}

	/** Whatever takes the interface away from a held finger lets go of the button under it. */
	@Test
	void noButtonStaysPressed() throws IOException {
		final Set<String> faults = new TreeSet<>();
		final Map<String, Consumer<GameFingers>> ends = new LinkedHashMap<>();
		ends.put("a cinematic", fingers -> fingers.ui.cinematics.enableUserControl(false));
		ends.put("the system", fingers -> fingers.cancel(0));
		for (final Map.Entry<String, Consumer<GameFingers>> end : ends.entrySet()) {
			onEveryPart((fingers, part, at, what) -> {
				TestObjects.set(fingers.ui, "cursorFrame", TestObjects.allocate(SpriteFrame.class));
				fingers.down(0, at);
				fingers.glide(0, at, new float[] { at[0] + 30, at[1] });
				fingers.answered();
				end.getValue().accept(fingers);
				if (!fingers.atRest()) {
					faults.add(fingers.pressed + " after " + end.getKey() + " on " + what);
					fingers.pressed.clear();
				}
				fingers.up(0, at);
				fingers.pass(600);
				only(fingers, 0, false, end.getKey() + " on " + what, faults);
				fingers.ui.userControlEnabled = true;
			});
		}
		none(faults);
	}

	@Test
	void aMouse() throws IOException {
		final Set<String> faults = new TreeSet<>();
		onEveryPart((fingers, part, at, what) -> {
			final boolean minimap = part.name.equals("minimap");
			for (final int button : new int[] { 1, 2 }) {
				fingers.mouse(at, 0);
				fingers.mouse(at, button);
				fingers.mouse(at, 0);
				fingers.pass(600);
				only(fingers, 1, minimap, "a click with " + button + " on " + what, faults);
			}
		});
		none(faults);
	}

	/** Whichever of the two is down first has the press; what the other one does meanwhile is no answer to it. */
	@Test
	void aMouseAndAFingerTogether() throws IOException {
		final Set<String> faults = new TreeSet<>();
		onEveryPart((fingers, part, at, what) -> {
			final boolean minimap = part.name.equals("minimap");
			final float[] world = world(fingers);
			final float[] beside = { at[0] + 30, at[1] };
			fingers.down(0, at);
			fingers.glide(0, at, beside);
			fingers.mouse(at, 0);
			fingers.mouse(at, 1);
			fingers.mouse(at, 0);
			fingers.up(0, beside);
			fingers.pass(600);
			only(fingers, 1, minimap, "a click while a finger drags on " + what, faults);

			fingers.mouse(at, 0);
			fingers.mouse(at, 1);
			fingers.down(0, world);
			fingers.up(0, world);
			fingers.mouse(at, 0);
			fingers.pass(600);
			if (!minimap && !part.name.equals("portrait") && (fingers.answers.size() != 1)) {
				faults.add("the mouse has " + fingers.answers + " after a tap on the world, on " + what);
			}
			only(fingers, 1, minimap, "a tap on the world while the mouse is held on " + what, faults);
		});
		none(faults);
	}

	/** The bar of a list goes with the finger that holds it, after a rest and with another finger on the screen too. */
	@Test
	void aScrollBarStaysWithItsFinger() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				for (final int second : new int[] { 0, 1, 2, 3 }) {
					final HudStage hud = new HudStage(screen[0], screen[1], 100, data, false, 3, WindowFrames.all(0.4f));
					try (GameFingers fingers = new GameFingers(new GameWindows(hud, 24, this.saves), TouchLayout.SMART)) {
						fingers.windows.allianceWindow();
						final ScrollBarFrame bar = (ScrollBarFrame) hud.stage.root.getFrameByName("AllianceDialogScrollBar", 0);
						final float[] thumb = fingers.middle(fingers.windows.place("AllianceDialogScrollBarThumb"));
						final Rectangle whole = fingers.windows.place(bar);
						final float[] end = fingers.point(whole, 0.5f, 0);
						final int top = bar.getValue();
						fingers.down(0, thumb);
						if (second == 1) {
							fingers.pass(700);
						}
						if (second == 2) {
							fingers.down(1, world(fingers));
						}
						final float[] near = { thumb[0], thumb[1] + ((end[1] - thumb[1]) / 2) };
						fingers.move(0, near);
						if (second == 3) {
							fingers.down(1, world(fingers));
							fingers.glide(1, world(fingers), thumb);
						}
						fingers.glide(0, near, end);
						fingers.up(0, end);
						if (second > 1) {
							fingers.up(1, thumb);
						}
						fingers.pass(600);
						final String what = new String[] { "alone", "after a rest", "with a second finger",
								"with a finger that comes while it moves" }[second] + " at " + screen[0] + "x" + screen[1] + ", " + data;
						if ((top == bar.getMinValue()) || (bar.getValue() != bar.getMinValue())) {
							faults.add("the bar went from " + top + " to " + bar.getValue() + " " + what);
						}
						only(fingers, 1, false, what, faults);
					}
				}
			}
		}
		none(faults);
	}

	@Test
	void theButtonsOfAScrollBarActWhereTheyArePressed() throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
		try (GameFingers fingers = new GameFingers(new GameWindows(hud, 24, this.saves), TouchLayout.SMART)) {
			fingers.windows.allianceWindow();
			final ScrollBarFrame bar = (ScrollBarFrame) hud.stage.root.getFrameByName("AllianceDialogScrollBar", 0);
			final float[] down = fingers.middle(fingers.windows.place("AllianceDialogScrollBarDown"));
			final int top = bar.getValue();
			fingers.down(0, down);
			fingers.glide(0, down, world(fingers));
			fingers.up(0, world(fingers));
			fingers.pass(600);
			assertEquals(top, bar.getValue(), "let go of somewhere else");
			fingers.down(0, down);
			fingers.up(0, down);
			fingers.pass(600);
			assertEquals(top - 1, bar.getValue());
		}
	}

	/** While the player writes, everything beside the line itself is there for the finger as before. */
	@Test
	void theOpenChatLineTakesNoTapBesideItself() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int under = 0;
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				for (final float keyboard : new float[] { 0, 0.5f }) {
					try (GameFingers fingers = fingers(screen, data, TouchLayout.SMART)) {
						fingers.windows.openChatLine();
						fingers.windows.keyboard(keyboard);
						final Rectangle line = fingers.windows.chatLine();
						for (final HudStage.Part part : fingers.windows.hud.parts()) {
							final float[] at = fingers.middle(part.at);
							final boolean covered = line.contains(part.at.x + (part.at.width / 2), part.at.y + (part.at.height / 2));
							if (!part.touchable || part.name.startsWith("group") || part.name.equals("shift")
									|| part.name.equals("minimap") || part.name.equals("portrait")) {
								continue;
							}
							fingers.answered();
							fingers.down(0, at);
							fingers.up(0, at);
							fingers.pass(600);
							final List<String> answered = fingers.answered();
							under += covered ? 1 : 0;
							if (!covered && (answered.size() != 1)) {
								faults.add(answered + " on " + part.name + " with the line at " + line + ", " + screen[0] + "x"
										+ screen[1] + ", " + data);
							}
						}
					}
				}
			}
		}
		none(faults);
		assertTrue(under < 40, under + " parts lie under the line");
	}

	/** The group buttons and Shift are no frames: they stand over the world by their places alone. */
	@Test
	void theGroupButtonsAndShift() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int seen = 0;
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				try (GameFingers fingers = fingers(screen, data, TouchLayout.SMART)) {
					fingers.useGroups();
					for (final HudStage.Part part : fingers.windows.hud.parts()) {
						final boolean shift = part.name.equals("shift");
						if (!shift && !part.name.startsWith("group")) {
							continue;
						}
						seen++;
						final String what = part.name + " at " + screen[0] + "x" + screen[1] + ", " + data;
						final float[] at = fingers.middle(part.at);
						final float[] world = world(fingers);
						for (final int rest : new int[] { 0, 700 }) {
							fingers.down(0, at);
							fingers.pass(rest);
							fingers.up(0, at);
							fingers.pass(600);
							if (fingers.answers.size() != (shift ? 0 : 1)) {
								faults.add(fingers.answers + " for a press of " + rest + " on " + what);
							}
							only(fingers, 1, false, "a press of " + rest + " on " + what, faults);
						}
						fingers.down(0, at);
						fingers.glide(0, at, world);
						fingers.up(0, world);
						fingers.pass(600);
						only(fingers, 0, false, "a drag from " + what, faults);
						if (!shift) {
							fingers.down(0, at);
							fingers.down(1, world);
							fingers.glide(1, world, new float[] { world[0] + 200, world[1] });
							fingers.up(1, world);
							fingers.up(0, at);
							fingers.pass(600);
							only(fingers, 1, false, "another finger beside the one on " + what, faults);
						}
						fingers.ui.touchDown(Math.round(at[0]), Math.round(at[1]), screen[1] - at[1], Input.Buttons.RIGHT);
						fingers.ui.touchUp(Math.round(at[0]), Math.round(at[1]), screen[1] - at[1], Input.Buttons.RIGHT);
						only(fingers, 1, false, "the button of a pen on " + what, faults);
					}
				}
			}
		}
		assertTrue(seen > 0);
		none(faults);
	}

	/** While a finger holds one thing of the Hero Arena console another one does not go through the console. */
	@Test
	void twoFingersOnTheHeroArenaConsole() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				try (GameFingers fingers = arena(screen, data)) {
					for (final HudStage.Part first : pressed(fingers)) {
						for (final HudStage.Part second : pressed(fingers)) {
							if (first == second) {
								continue;
							}
							final float[] at = fingers.middle(second.at);
							fingers.down(0, fingers.middle(first.at));
							fingers.answered();
							fingers.down(1, at);
							fingers.pass(700);
							fingers.up(1, at);
							fingers.down(1, at);
							fingers.up(1, at);
							fingers.cancel(0);
							fingers.pass(600);
							only(fingers, 0, false, second.name + " while a finger is on " + first.name + " at " + screen[0]
									+ "x" + screen[1] + ", " + data, faults);
						}
					}
				}
			}
		}
		none(faults);
	}

	/** A finger on the Hero Arena console lets go when a cinematic takes the control away; lifted then, it does nothing. */
	@Test
	void theHeroArenaConsoleLetsGo() throws IOException {
		try (GameFingers fingers = arena(SHAPES[3], HudStage.Data.WIDE)) {
			final float[] item = fingers.middle(fingers.windows.hud.part("arena item 0").at);
			fingers.down(0, item);
			fingers.up(0, item);
			assertEquals(1, fingers.cards.size(), "the slot takes a tap");
			fingers.cards.clear();
			fingers.down(0, item);
			fingers.ui.userControlEnabled = false;
			fingers.up(0, item);
			fingers.ui.userControlEnabled = true;
			assertEquals(new ArrayList<>(), fingers.cards);
			fingers.down(0, item);
			fingers.up(0, item);
			assertEquals(1, fingers.cards.size(), "the slot takes a tap again");

			fingers.down(0, item);
			TestObjects.set(TestObjects.get(fingers.ui, "arenaHud"), "carrying", true);
			fingers.ui.draggingItem = TestObjects.allocate(CItem.class);
			fingers.cancel(0);
			assertNull(fingers.ui.draggingItem, "the item goes back when the system takes the finger");
		}
	}

	/** The stick is taken a little beside its ring too, but not from the buttons that stand there. */
	@Test
	void theStickLeavesTheButtonsBesideIt() throws IOException {
		for (final int[] screen : new int[][] { { 1920, 1080 }, { 2400, 1080 } }) {
			final HudStage hud = new HudStage(screen[0], screen[1], 150, HudStage.Data.WIDE, true, 3, WindowFrames.all(0.4f));
			try (GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.HERO_ARENA)) {
				heroOnTheConsole(fingers);
				final HudStage.Part hero = hud.part("hero button " + (screen[0] == 1920 ? 2 : 1));
				final float[] edge = fingers.point(hero.at, 0.98f, 0.5f);
				fingers.down(0, edge);
				fingers.up(0, edge);
				fingers.pass(600);
				assertEquals(1, fingers.answers.size(), fingers.answers + " on " + hero.name);
			}
		}
	}

	private static List<HudStage.Part> pressed(final GameFingers fingers) {
		final List<HudStage.Part> all = new ArrayList<>();
		for (final HudStage.Part part : fingers.windows.hud.parts()) {
			if (part.name.startsWith("arena item") || part.name.startsWith("arena spell")
					|| part.name.startsWith("arena minion")) {
				all.add(part);
			}
		}
		return all;
	}

	private GameFingers arena(final int[] screen, final HudStage.Data data) throws IOException {
		final HudStage hud = new HudStage(screen[0], screen[1], 100, data, true, 3, WindowFrames.all(0.4f));
		final GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.HERO_ARENA);
		heroOnTheConsole(fingers);
		return fingers;
	}

	/** The Hero Arena console in the place of the usual one, with a hero whose buttons are all in use. */
	static void heroOnTheConsole(final GameFingers fingers) {
		fingers.windows.hud.showArenaButtons();
		TestObjects.call(fingers.ui, "replaceConsole", new Class<?>[] { boolean.class }, true);
		final Object console = TestObjects.get(fingers.ui, "arenaHud");
		// with buttons on the outer arc the minions' stand further out than the stage has them
		final Object[] spells = (Object[]) TestObjects.get(console, "slots");
		for (int i = ArenaHudLayout.INNER_SLOTS; i < spells.length; i++) {
			TestObjects.set(spells[i], "shown", false);
		}
		TestObjects.set(TestObjects.get(console, "attackSlot"), "shown", true);
		final float[] minimap = new float[4];
		((HeroArenaHud) console).minimapBounds(minimap);
		fingers.ui.meleeUIMinimap.setDisplayArea(minimap[0], minimap[1], minimap[2], minimap[3]);
		final ArenaHudModel hero = new ArenaHudModel();
		hero.itemCapacity = 6;
		TestObjects.set(console, "model", hero);
		TestObjects.set(console, "builtUnit", 1);
	}
}
