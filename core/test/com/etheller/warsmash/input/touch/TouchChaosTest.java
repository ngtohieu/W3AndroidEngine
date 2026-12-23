package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/**
 * Thousands of random games with up to five fingers, in which windows, buttons, commands, the control and the camera
 * come and go under them. Whatever happened, nothing stays held afterwards, and every click belongs to a finger that
 * came down on such a thing and lifted where the click is.
 */
class TouchChaosTest {
	private static final int GAMES = 20000;
	private static final int FINGERS = 5;
	private static final float SLOP = 10;
	private static final float DOUBLE_TAP = 32;

	/** One finger from its touch to its end, noted as the player saw it and without asking the router. */
	private static final class Finger {
		int id;
		float downX;
		float downY;
		long downTime;
		boolean onInterface;
		int button;
		float x;
		float y;
		double farthest;
		long endTime;
		boolean ended;
		boolean cancelled;
		boolean spent;

		boolean lifted() {
			return this.ended && !this.cancelled;
		}
	}

	/** How often each kind of click came, so that the games are known to be about something. */
	private final Map<String, Integer> kinds = new TreeMap<>();

	private final class Game {
		private final long seed;
		private final Random random;
		private final List<Finger> fingers = new ArrayList<>();
		private final Finger[] down = new Finger[FINGERS];
		private final List<String> story = new ArrayList<>();
		private long time = 1000;
		private int checked;

		private final TouchStage stage = new TouchStage() {
			{
				this.shiftButton = true;
			}

			@Override
			void pushed(final int button) {
				if (button >= WINDOW_BUTTONS) {
					this.window = false;
					return;
				}
				switch (button) {
				case 1:
					this.command = this.selection;
					break;
				case 2:
					this.command = this.building = this.selection;
					break;
				case 3:
					this.window = true;
					break;
				case 4:
					loseSelection();
					break;
				case 5:
					this.cardEmpty = true;
					break;
				default:
					break;
				}
			}
		};

		Game(final long seed) {
			this.seed = seed;
			this.random = new Random(seed);
		}

		private boolean chance(final int percent) {
			return this.random.nextInt(100) < percent;
		}

		void play() {
			final TouchLayout layout = TouchLayout.values()[this.random.nextInt(TouchLayout.values().length)];
			this.story.add(layout.toString());
			this.stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), layout);
			try {
				final int often = 20 + this.random.nextInt(80);
				final int steps = 4 + this.random.nextInt(40);
				for (int i = 0; i < steps; i++) {
					this.time += this.random.nextInt(chance(20) ? 400 : 60);
					touch();
					if (chance(often)) {
						frame();
						if (chance(15)) {
							script();
						}
					}
				}
				for (int id = 0; id < FINGERS; id++) {
					if (this.down[id] != null) {
						this.time += 5;
						end(id, chance(30));
					}
				}
				frame();
				this.time += 1000;
				frame();
				nothingHeld();
				probe();
			}
			catch (final AssertionError | RuntimeException e) {
				throw new AssertionError("game " + this.seed + ": " + e.getMessage() + "\n" + String.join("\n", this.story), e);
			}
			finally {
				this.stage.end();
			}
		}

		private void touch() {
			final int id = this.random.nextInt(FINGERS);
			if (this.down[id] == null) {
				int free = 0;
				while (this.down[free] != null) {
					free++;
				}
				if ((free > 0) && chance(40)) {
					return;
				}
				put(free);
			}
			else if (chance(45)) {
				// Fingers of one motion event move in the same moment.
				for (int other = 0; other < FINGERS; other++) {
					if ((this.down[other] != null) && ((other == id) || chance(60))) {
						move(other);
					}
				}
			}
			else if (chance(8)) {
				// The system took the touches away: every finger is told so.
				for (int other = 0; other < FINGERS; other++) {
					if (this.down[other] != null) {
						end(other, true);
					}
				}
			}
			else {
				end(id, chance(8));
			}
		}

		private void put(final int id) {
			final Finger finger = new Finger();
			finger.id = id;
			spot(finger);
			finger.downX = finger.x;
			finger.downY = finger.y;
			finger.downTime = this.time;
			finger.onInterface = this.stage.isOverInterface((int) finger.x, (int) finger.y);
			finger.button = this.stage.buttonAt((int) finger.x, (int) finger.y);
			this.down[id] = finger;
			this.fingers.add(finger);
			send(finger, PointerEvent.Action.DOWN);
		}

		/** Somewhere worth touching, often where a finger was a moment ago. */
		private void spot(final Finger finger) {
			if (!this.fingers.isEmpty() && chance(this.stage.building ? 80 : 35)) {
				final Finger last = this.fingers.get(this.fingers.size() - 1);
				finger.x = last.x + this.random.nextInt(11);
				finger.y = last.y + this.random.nextInt(11);
				return;
			}
			switch (this.random.nextInt(5)) {
			case 0:
				finger.x = TouchStage.CARD_LEFT + this.random.nextInt(720);
				finger.y = TouchStage.CONSOLE_TOP + this.random.nextInt(240);
				break;
			case 1:
				finger.x = this.random.nextInt(TouchStage.MINIMAP_RIGHT + 200);
				finger.y = TouchStage.CONSOLE_TOP - 100 + this.random.nextInt(300);
				break;
			case 2:
				finger.x = TouchStage.WINDOW_LEFT + this.random.nextInt(720);
				finger.y = TouchStage.WINDOW_TOP + this.random.nextInt(360);
				break;
			default:
				finger.x = this.random.nextInt(TouchStage.WIDTH);
				finger.y = this.random.nextInt(TouchStage.CONSOLE_TOP);
				break;
			}
		}

		private void move(final int id) {
			final Finger finger = this.down[id];
			if (chance(50)) {
				finger.x += this.random.nextInt(7) - 3;
				finger.y += this.random.nextInt(7) - 3;
			}
			else {
				spot(finger);
			}
			send(finger, PointerEvent.Action.MOVE);
		}

		private void end(final int id, final boolean cancelled) {
			final Finger finger = this.down[id];
			this.down[id] = null;
			finger.ended = true;
			finger.cancelled = cancelled;
			finger.endTime = this.time;
			send(finger, cancelled ? PointerEvent.Action.CANCEL : PointerEvent.Action.UP);
		}

		private void send(final Finger finger, final PointerEvent.Action action) {
			this.story.add(this.time + " " + action + " " + finger.id + " at " + finger.x + "," + finger.y);
			finger.farthest = Math.max(finger.farthest, Math.hypot(finger.x - finger.downX, finger.y - finger.downY));
			this.stage.finger(finger.id, action, finger.x, finger.y, this.time);
		}

		private void frame() {
			this.stage.frame(this.time);
			this.story.add(this.time + " frame " + this.stage.clicks.subList(this.checked, this.stage.clicks.size()));
			while (this.checked < this.stage.clicks.size()) {
				check(this.stage.clicks.get(this.checked), this.stage.places.get(this.checked));
				this.checked++;
			}
		}

		/** The game goes on between two frames, whatever the fingers do. */
		private void script() {
			final int what = this.random.nextInt(11);
			switch (what) {
			case 0:
			case 1:
				this.stage.cameraX += this.random.nextInt(400) - 200;
				this.stage.cameraY += this.random.nextInt(400) - 200;
				break;
			case 2:
				this.stage.takeControl();
				break;
			case 3:
				this.stage.control = true;
				break;
			case 4:
				this.stage.loseSelection();
				break;
			case 5:
				this.stage.selection = true;
				break;
			case 6:
				this.stage.cardEmpty = !this.stage.cardEmpty;
				break;
			case 7:
				this.stage.world = PointKind.values()[this.random.nextInt(PointKind.values().length)];
				if (this.stage.world == PointKind.INTERFACE) {
					this.stage.world = PointKind.GROUND;
				}
				break;
			case 8:
				this.stage.command = this.stage.selection && this.stage.control;
				this.stage.building = this.stage.command && chance(50);
				break;
			case 9:
				// The on-screen keyboard comes with its text box; the system may take the fingers away for it.
				this.stage.window = !this.stage.window;
				if (chance(50)) {
					for (int id = 0; id < FINGERS; id++) {
						if (this.down[id] != null) {
							end(id, true);
						}
					}
				}
				break;
			default:
				this.stage.window = !this.stage.window;
				break;
			}
			this.story.add(this.time + " script " + what + " control=" + this.stage.control + " window="
					+ this.stage.window + " command=" + this.stage.command + " building=" + this.stage.building
					+ " cardEmpty=" + this.stage.cardEmpty + " world=" + this.stage.world);
		}

		private void check(final String click, final int[] at) {
			TouchChaosTest.this.kinds.merge(click.replaceAll("[ 0-9,-]+", " ").trim(), 1, Integer::sum);
			if (click.equals("called off")) {
				// By the tap of two fingers or of one, which has no other click then.
				return;
			}
			// First the finger that lifted there, then one whose click is elsewhere by a rule.
			for (final boolean here : new boolean[] { true, false }) {
				for (int n = 0; n < this.fingers.size(); n++) {
					final int i = here ? this.fingers.size() - 1 - n : n;
					final Finger finger = this.fingers.get(i);
					if (!finger.spent && (here == (finger.lifted() && (finger.x == at[0]) && (finger.y == at[1])))
							&& explains(finger, i, click, at[0], at[1])) {
						// A hold on open ground drops the selection and then clicks, both with the one lift, and a finger
						// that holds a button does so for any number of taps beside it.
						finger.spent = !click.equals("selection cleared") && !click.startsWith("R button ");
						return;
					}
				}
			}
			fail("no finger explains " + click + " at " + at[0] + "," + at[1]);
		}

		private boolean explains(final Finger finger, final int index, final String click, final int x, final int y) {
			final boolean moved = finger.farthest > SLOP;
			// A tap that rolls over the edge of the interface counts where it came down.
			final boolean endsHere = finger.lifted() && (((finger.x == x) && (finger.y == y))
					|| (!moved && (finger.downX == x) && (finger.downY == y)));
			if (click.startsWith("button ")) {
				// An aim may end on a button, as on the icon of the hero it is for.
				return endsHere && ((finger.button != 0) || moved);
			}
			if (click.startsWith("R button ")) {
				// The tap of a second finger beside one that holds the button.
				return (finger.button != 0) && (Math.hypot(finger.downX - x, finger.downY - y) <= SLOP);
			}
			if (click.startsWith("L minimap") || click.startsWith("R minimap")) {
				// A drag on the minimap takes the camera along from its beginning on.
				return finger.onInterface && (endsHere || moved);
			}
			if (click.startsWith("cast on the minimap")) {
				return endsHere;
			}
			if (click.startsWith("build ")) {
				assertEquals("build " + Math.round(this.stage.askedX) + "," + Math.round(this.stage.askedY), click);
				return finger.lifted() && !finger.onInterface;
			}
			if (click.startsWith("cast ")) {
				return endsHere && (finger.button == 0);
			}
			if (click.equals("selection cleared")) {
				return finger.lifted() && !finger.onInterface;
			}
			if (finger.onInterface) {
				return false;
			}
			if (click.startsWith("box ")) {
				return endsHere && click.startsWith("box " + (int) finger.downX + "," + (int) finger.downY + " ");
			}
			if (click.startsWith("L ")) {
				return endsHere;
			}
			if (click.startsWith("R ")) {
				// A hold gives the order while the finger is still down, whatever becomes of it then.
				final long held = (finger.ended ? finger.endTime : this.time) - finger.downTime;
				if (endsHere || ((held >= 300) && (Math.hypot(finger.downX - x, finger.downY - y) <= SLOP))) {
					return true;
				}
				// The second of two taps gives the order where the first one was.
				for (int i = 0; i < index; i++) {
					final Finger first = this.fingers.get(i);
					if (first.lifted() && !first.onInterface && (first.x == x) && (first.y == y) && finger.lifted()
							&& (Math.hypot(finger.downX - x, finger.downY - y) <= DOUBLE_TAP)) {
						return true;
					}
				}
			}
			return false;
		}

		private void nothingHeld() {
			assertEquals(0, this.stage.heldButton, "a button stays pressed");
			assertEquals(-1, this.stage.dragButton, "a box or the camera stays held");
			assertFalse(VirtualModifiers.isShiftDown(), "Shift stays held");
			final float x = this.stage.cameraX;
			final float y = this.stage.cameraY;
			final int noted = this.stage.clicks.size();
			for (int i = 0; i < 5; i++) {
				this.time += 200;
				this.stage.frame(this.time);
			}
			assertEquals(x, this.stage.cameraX, "the camera goes on by itself");
			assertEquals(y, this.stage.cameraY, "the camera goes on by itself");
			assertEquals(noted, this.stage.clicks.size(), "a click comes by itself");
		}

		/** After all that the controls work like new. */
		private void probe() {
			this.stage.control = true;
			this.stage.window = this.stage.command = this.stage.building = this.stage.cardEmpty = false;
			this.stage.selection = true;
			this.stage.world = PointKind.OWN_UNIT;
			this.stage.router.setTouchLayout(TouchLayout.CLASSIC);
			this.stage.clicks.clear();
			gesture(TouchStage.CARD_LEFT + 700, 850, TouchStage.CARD_LEFT + 700, 850);
			gesture(500, 300, 500, 300);
			gesture(500, 300, 700, 400);
			assertEquals(List.of("button 6", "L 500,300", "box 500,300 to 700,400"), this.stage.clicks);
			nothingHeldAfterProbe();
		}

		private void nothingHeldAfterProbe() {
			assertEquals(0, this.stage.heldButton);
			assertEquals(-1, this.stage.dragButton);
		}

		private void gesture(final int x, final int y, final int toX, final int toY) {
			this.time += 500;
			this.stage.finger(0, PointerEvent.Action.DOWN, x, y, this.time);
			this.stage.frame(this.time);
			this.time += 30;
			this.stage.finger(0, PointerEvent.Action.MOVE, toX, toY, this.time);
			this.stage.frame(this.time);
			this.time += 30;
			this.stage.finger(0, PointerEvent.Action.UP, toX, toY, this.time);
			this.stage.frame(this.time);
		}
	}

	@Test
	void nothingStaysHeldAndEveryClickIsAFingersOwn() {
		for (long seed = 0; seed < GAMES; seed++) {
			new Game(seed).play();
		}
		for (final String kind : new String[] { "L", "R", "box to", "button", "R button", "cast", "build", "called off",
				"cast on the minimap", "L minimap", "selection cleared" }) {
			assertTrue(this.kinds.getOrDefault(kind, 0) > 5, kind + " never came: " + this.kinds);
		}
	}
}
