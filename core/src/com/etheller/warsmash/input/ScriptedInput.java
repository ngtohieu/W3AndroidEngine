package com.etheller.warsmash.input;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Test input: a text file named by the system property {@value #PROPERTY} that a test tool appends lines to while the
 * game runs. Every new line is played through the screen's normal input handlers, one step per frame, so no window
 * focus or operating system input is needed. Lines (upper or lower case):
 * <ul>
 * <li>{@code key NAME}: the key goes down and up; NAME as libGDX {@link Input.Keys} names it, any case (B, Tab, Escape ...),
 * or NUMPAD_0 .. NUMPAD_9 for the numeric keypad</li>
 * <li>{@code click mid}: left click in the middle of the window</li>
 * <li>{@code click X Y}: left click at window pixel X Y, from the top left</li>
 * <li>{@code text ANY TEXT}: Enter, the rest of the line typed as characters, Enter again (chat messages and chat
 * commands); the spaces of the text are kept</li>
 * <li>{@code card COL ROW}: left click on a command card button, from the top left, both from 0</li>
 * <li>{@code tap X Y}: a finger down and up at window pixel X Y through the touch scheme's own input (windows and
 * lists of the Hero Arena, which only take fingers); {@code swipe X Y X2 Y2}: a finger down at X Y, moved to X2 Y2 in
 * steps, up there (scrolls a list)</li>
 * <li>{@code save NAME}, {@code load NAME}: the game is saved to, or loaded from, the profile's saved game NAME as the game
 * menu does; {@code restart}: Restart Mission</li>
 * <li>{@code arena PART [INDEX] [hold MS] [to X Y] [keep MS]}: a finger on a part of the Hero Arena console (attack, deny, ability,
 * minion, item, portrait; INDEX from 0 for the last three; ring for the left thumb's stick), held MS milliseconds, and
 * moved to window pixel X Y before it lets go, when given and then kept there for KEEP milliseconds (a number with a sign, +40 or -40, is a distance from the
 * part). Needs the touch scheme with the Hero Arena layout.</li>
 * <li>{@code stick DX DY MS}: a second finger leans the Hero Arena stick by DX DY pixels for MS milliseconds, while the
 * lines after it are played</li>
 * </ul>
 */
public final class ScriptedInput {
	public static final String PROPERTY = "warsmash.uiinput";
	private static final int CHECK_FRAMES = 4;
	private static final int STICK_FINGER = 1;

	private final File file;
	private final ArrayDeque<String[]> queue = new ArrayDeque<>();
	private int readLines;
	private int frame;
	private String[] current;
	private int step;
	private int x;
	private int y;
	private final float[] point = new float[2];
	private long pressedAt;
	private long arenaHold;
	private long arenaKeep;
	private long movedAt;
	private boolean arenaTo;
	private int arenaToX;
	private int arenaToY;
	private boolean arenaToRelativeX;
	private boolean arenaToRelativeY;
	private float stickX;
	private float stickY;
	private long stickUntil;

	private ScriptedInput(final File file) {
		this.file = file;
	}

	/** The input of the property, or null when it is not set (the game takes no scripted input). */
	public static ScriptedInput fromProperty() {
		final String path = System.getProperty(PROPERTY);
		return (path == null) || path.isEmpty() ? null : new ScriptedInput(new File(path));
	}

	public void update(final WarsmashGdxMapScreen screen) {
		if ((this.stickUntil != 0) && (TimeUtils.millis() >= this.stickUntil)) {
			this.stickUntil = 0;
			final TouchInputRouter router = TouchInputRouter.installedRouter();
			if (router != null) {
				router.post(new PointerEvent(STICK_FINGER, PointerEvent.Tool.FINGER, PointerEvent.Action.UP, this.stickX,
						this.stickY, 0, 0f, 0f, 0f, TimeUtils.millis()));
			}
		}
		if (this.current == null) {
			if ((++this.frame % CHECK_FRAMES) == 0) {
				readNewLines();
			}
			this.current = this.queue.poll();
			this.step = 0;
		}
		if (this.current != null) {
			boolean done;
			try {
				done = play(screen);
			}
			catch (final NumberFormatException | ArrayIndexOutOfBoundsException exc) {
				Log.error("Scripted input: bad line " + String.join(" ", this.current));
				done = true;
			}
			if (done) {
				this.current = null;
			}
		}
	}

	private void readNewLines() {
		if (!this.file.isFile()) {
			return;
		}
		try {
			final List<String> lines = Files.readAllLines(this.file.toPath(), StandardCharsets.UTF_8);
			for (; this.readLines < lines.size(); this.readLines++) {
				final String line = lines.get(this.readLines).trim();
				if (!line.isEmpty() && !line.startsWith("#")) {
					this.queue.add(isText(line) ? new String[] { "text", line.substring(5) } : line.split("\s+"));
				}
			}
		}
		catch (final IOException exc) {
			Log.error(exc);
		}
	}

	/** One step of the current line; true when it is done. */
	private boolean play(final WarsmashGdxMapScreen screen) {
		final String command = this.current[0].toLowerCase();
		if ("key".equals(command)) {
			final int keycode = keyCode(this.current[1]);
			if (keycode < 0) {
				Log.error("Scripted input: unknown key " + this.current[1]);
				return true;
			}
			if (this.step++ == 0) {
				screen.keyDown(keycode);
				return false;
			}
			screen.keyUp(keycode);
			return true;
		}
		if ("click".equals(command) || "card".equals(command)) {
			if (this.step == 0) {
				if (!resolvePoint(screen)) {
					return true;
				}
				screen.mouseMoved(this.x, this.y);
			}
			else if (this.step == 1) {
				screen.touchDown(this.x, this.y, 0, Input.Buttons.LEFT);
			}
			else {
				screen.touchUp(this.x, this.y, 0, Input.Buttons.LEFT);
				return true;
			}
			this.step++;
			return false;
		}
		if ("save".equals(command)) {
			// The map's scripts hear of it, as of a save from the menu.
			screen.getViewer().simulation.setSaveBasicFilename(this.current[1]);
			screen.getViewer().simulation.fireGameEvent(JassGameEventsWar3.EVENT_GAME_SAVE);
			screen.getViewer().requestSaveGame(CSaveStorage.savedGame(this.current[1]));
			return true;
		}
		if ("load".equals(command)) {
			screen.getViewer().requestLoadGame(CSaveStorage.savedGame(this.current[1]));
			return true;
		}
		if ("restart".equals(command)) {
			screen.getViewer().setRestartAsNextLevel();
			screen.quitMission();
			return true;
		}
		if ("tap".equals(command) || "swipe".equals(command)) {
			return playFinger(command);
		}
		if ("arena".equals(command)) {
			return playArena(screen);
		}
		if ("stick".equals(command)) {
			return playStick(screen);
		}
		if ("text".equals(command)) {
			return playText(screen, this.current[1]);
		}
		Log.error("Scripted input: unknown command " + command);
		return true;
	}

	/** The finger of a {@code tap} or {@code swipe} line: down, moved on in a few steps (swipe), up. */
	private boolean playFinger(final String command) {
		final String[] a = this.current;
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		final boolean swipe = "swipe".equals(command);
		if ((router == null) || (a.length < (swipe ? 5 : 3))) {
			Log.error("Scripted input: no touch router or missing numbers for " + String.join(" ", a));
			return true;
		}
		final float x0 = Integer.parseInt(a[1]);
		final float y0 = Integer.parseInt(a[2]);
		final float x1 = swipe ? Integer.parseInt(a[3]) : x0;
		final float y1 = swipe ? Integer.parseInt(a[4]) : y0;
		final int moves = swipe ? 6 : 0;
		final long now = TimeUtils.millis();
		if (this.step == 0) {
			router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.DOWN, x0, y0, 0, 1f, 0f, 0f,
					now));
		}
		else if (this.step <= moves) {
			final float t = this.step / (float) moves;
			router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, x0 + ((x1 - x0) * t),
					y0 + ((y1 - y0) * t), 0, 1f, 0f, 0f, now));
		}
		else {
			router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.UP, x1, y1, 0, 0f, 0f, 0f,
					now));
			return true;
		}
		this.step++;
		return false;
	}

	/** The finger of a {@code stick} line goes down on the stick and leans it; {@link #update} lifts it later. */
	private boolean playStick(final WarsmashGdxMapScreen screen) {
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		if ((router == null) || (this.stickUntil != 0) || !screen.arenaPartScreenPoint("ring", 0, this.point)) {
			Log.error("Scripted input: no stick for " + String.join(" ", this.current));
			return true;
		}
		final long now = TimeUtils.millis();
		this.stickX = this.point[0] + Integer.parseInt(this.current[1]);
		this.stickY = this.point[1] + Integer.parseInt(this.current[2]);
		this.stickUntil = now + Long.parseLong(this.current[3]);
		router.post(new PointerEvent(STICK_FINGER, PointerEvent.Tool.FINGER, PointerEvent.Action.DOWN, this.point[0],
				this.point[1], 0, 1f, 0f, 0f, now));
		router.post(new PointerEvent(STICK_FINGER, PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, this.stickX,
				this.stickY, 0, 1f, 0f, 0f, now));
		return true;
	}

	/** The finger of an {@code arena} line: down on the part, held, moved on, up. */
	private boolean playArena(final WarsmashGdxMapScreen screen) {
		final String[] a = this.current;
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		if (router == null) {
			Log.error("Scripted input: no touch router for " + String.join(" ", a));
			return true;
		}
		if (this.step == 0) {
			int next = 2;
			int index = 0;
			if ((a.length > 2) && Character.isDigit(a[2].charAt(0))) {
				index = Integer.parseInt(a[2]);
				next = 3;
			}
			this.arenaHold = 0;
			this.arenaKeep = 0;
			this.arenaTo = false;
			for (int i = next; i < a.length; i++) {
				if ("hold".equalsIgnoreCase(a[i]) && (i + 1 < a.length)) {
					this.arenaHold = Long.parseLong(a[++i]);
				}
				else if ("keep".equalsIgnoreCase(a[i]) && (i + 1 < a.length)) {
					this.arenaKeep = Long.parseLong(a[++i]);
				}
				else if ("to".equalsIgnoreCase(a[i]) && (i + 2 < a.length)) {
					this.arenaToRelativeX = isSigned(a[i + 1]);
					this.arenaToX = Integer.parseInt(a[++i].replace("+", ""));
					this.arenaToRelativeY = isSigned(a[i + 1]);
					this.arenaToY = Integer.parseInt(a[++i].replace("+", ""));
					this.arenaTo = true;
				}
			}
			if (!screen.arenaPartScreenPoint(a[1].toLowerCase(), index, this.point)) {
				Log.error("Scripted input: no such Hero Arena part shown: " + String.join(" ", a));
				return true;
			}
			if (this.arenaTo) {
				this.arenaToX += this.arenaToRelativeX ? Math.round(this.point[0]) : 0;
				this.arenaToY += this.arenaToRelativeY ? Math.round(this.point[1]) : 0;
			}
			this.pressedAt = TimeUtils.millis();
			router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.DOWN, this.point[0],
					this.point[1], 0, 1f, 0f, 0f, this.pressedAt));
			this.step = 1;
			return false;
		}
		final long now = TimeUtils.millis();
		if ((now - this.pressedAt) < this.arenaHold) {
			return false;
		}
		if (this.arenaTo && (this.step == 1)) {
			router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, this.arenaToX,
					this.arenaToY, 0, 1f, 0f, 0f, now));
			this.step = 2;
			this.movedAt = now;
			return false;
		}
		if ((this.step == 2) && ((now - this.movedAt) < this.arenaKeep)) {
			return false;
		}
		final float x = this.arenaTo ? this.arenaToX : this.point[0];
		final float y = this.arenaTo ? this.arenaToY : this.point[1];
		router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.UP, x, y, 0, 0f, 0f, 0f, now));
		return true;
	}

	private static boolean isSigned(final String number) {
		return number.startsWith("+") || number.startsWith("-");
	}

	private static boolean isText(final String line) {
		return (line.length() > 5) && line.regionMatches(true, 0, "text ", 0, 5);
	}

	/** Steps: Enter down and up, one character each, Enter down and up. */
	private boolean playText(final WarsmashGdxMapScreen screen, final String text) {
		final int step = this.step++;
		if (step == 0) {
			screen.keyDown(Input.Keys.ENTER);
		}
		else if (step == 1) {
			screen.keyUp(Input.Keys.ENTER);
		}
		else if (step < (2 + text.length())) {
			screen.keyTyped(text.charAt(step - 2));
		}
		else if (step == (2 + text.length())) {
			screen.keyDown(Input.Keys.ENTER);
		}
		else {
			screen.keyUp(Input.Keys.ENTER);
			return true;
		}
		return false;
	}

	private static int keyCode(final String name) {
		if ((name.length() == 8) && name.regionMatches(true, 0, "NUMPAD_", 0, 7) && Character.isDigit(name.charAt(7))) {
			return Input.Keys.NUMPAD_0 + (name.charAt(7) - '0');
		}
		for (int keycode = 0; keycode < 256; keycode++) {
			if (name.equalsIgnoreCase(Input.Keys.toString(keycode))) {
				return keycode;
			}
		}
		return -1;
	}

	private boolean resolvePoint(final WarsmashGdxMapScreen screen) {
		final String[] a = this.current;
		if ("card".equals(a[0].toLowerCase())) {
			final int[] out = new int[2];
			if ((a.length < 3) || !screen.commandCardScreenPoint(Integer.parseInt(a[1]), Integer.parseInt(a[2]), out)) {
				Log.error("Scripted input: no visible command card button for " + String.join(" ", a));
				return false;
			}
			this.x = out[0];
			this.y = out[1];
		}
		else if ((a.length >= 3)) {
			this.x = Integer.parseInt(a[1]);
			this.y = Integer.parseInt(a[2]);
		}
		else {
			this.x = Gdx.graphics.getWidth() / 2;
			this.y = Gdx.graphics.getHeight() / 2;
		}
		return true;
	}
}
