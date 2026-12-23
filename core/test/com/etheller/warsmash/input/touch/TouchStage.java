package com.etheller.warsmash.input.touch;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputProcessor;

/**
 * A small game behind the touch router: a world seen by a camera, a console with a minimap and buttons under it, a
 * window that opens over the world, a command that waits for its target and a building that waits for its place. Clicks
 * mean here what they mean to the game's interface, and every one that does something is written down.
 */
class TouchStage extends InputAdapter implements TouchTarget {
	static final int WIDTH = 1920;
	static final int HEIGHT = 1080;
	static final int CONSOLE_TOP = 800;
	static final int MINIMAP_RIGHT = 300;
	static final int CARD_LEFT = 1200;
	static final int BUTTON = 120;
	static final int WINDOW_LEFT = 600;
	static final int WINDOW_TOP = 200;
	static final int WINDOW_RIGHT = 1320;
	static final int WINDOW_BOTTOM = 560;
	/** The buttons of the window have numbers from here on; those of the card begin with 1. */
	static final int WINDOW_BUTTONS = 100;

	final AtomicLong clock = new AtomicLong();
	final List<String> clicks = new ArrayList<>();
	/** Where on the screen each of the clicks was. */
	final List<int[]> places = new ArrayList<>();
	private final Input savedInput = Gdx.input;
	InputProcessor owner = this;
	TouchInputRouter router;

	boolean control = true;
	boolean window;
	/** The card shows no buttons, only the bare console. */
	boolean cardEmpty;
	boolean command;
	boolean building;
	boolean selection = true;
	PointKind world = PointKind.GROUND;
	float cameraX;
	float cameraY;
	boolean scrolled;
	/** The place on the map that was asked for last, which is where a building ghost stands. */
	float askedX;
	float askedY;
	/** The on-screen Shift stands at the left edge of the world. */
	boolean shiftButton;

	int heldButton;
	int dragButton = -1;
	int hoverButton;
	int cursorX;
	int cursorY;
	private int startX;
	private int startY;
	private float startCameraX;
	private float startCameraY;

	void start(final TouchSettings settings, final TouchLayout layout) {
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> {
					if (method.getName().equals("getInputProcessor")) {
						return this.owner;
					}
					final Class<?> type = method.getReturnType();
					return type == boolean.class ? (Object) false : type == int.class ? (Object) 0
							: type == long.class ? (Object) 0L : type == float.class ? (Object) 0f : null;
				});
		this.router = new TouchInputRouter(settings, this.clock::get, false);
		TouchInputRouter.install(this.router);
		this.router.setTouchLayout(layout);
	}

	void end() {
		TouchInputRouter.intercept(null);
		TouchInputRouter.install(null);
		VirtualModifiers.setShiftHeld(false);
		Gdx.input = this.savedInput;
	}

	void finger(final int id, final PointerEvent.Action action, final float x, final float y, final long time) {
		this.router.post(new PointerEvent(id, PointerEvent.Tool.FINGER, action, x, y, 0, 1, 10, 0, time));
	}

	/** One frame of the game: everything the fingers did up to now is worked off. */
	void frame(final long time) {
		this.clock.set(time);
		this.router.drain();
	}

	/** What a button does when it is clicked; the tests that need more than the note say what. */
	void pushed(final int button) {
	}

	private void note(final String click, final int x, final int y) {
		this.clicks.add(click);
		this.places.add(new int[] { x, y });
	}

	int buttonAt(final int x, final int y) {
		if (this.window && isInWindow(x, y)) {
			return y >= (WINDOW_BOTTOM - BUTTON) ? WINDOW_BUTTONS + ((x - WINDOW_LEFT) / BUTTON) : 0;
		}
		if (this.cardEmpty || (y < CONSOLE_TOP) || (x < CARD_LEFT)) {
			return 0;
		}
		return 1 + ((x - CARD_LEFT) / BUTTON) + (6 * ((y - CONSOLE_TOP) / BUTTON));
	}

	private static boolean isInWindow(final int x, final int y) {
		return (x >= WINDOW_LEFT) && (x < WINDOW_RIGHT) && (y >= WINDOW_TOP) && (y < WINDOW_BOTTOM);
	}

	boolean isInterface(final int x, final int y) {
		return (y >= CONSOLE_TOP) || (this.window && isInWindow(x, y));
	}

	void takeControl() {
		this.control = false;
		this.command = false;
		this.building = false;
		cancelPointerDrag();
	}

	void loseSelection() {
		this.selection = false;
		this.command = false;
		this.building = false;
	}

	@Override
	public boolean touchDown(final int x, final int y, final int pointer, final int button) {
		cancelPointerDrag();
		if (!this.control) {
			return false;
		}
		if (isInterface(x, y) && this.command && (button == Input.Buttons.RIGHT)) {
			this.command = this.building = false;
			note("called off", x, y);
			return true;
		}
		if ((button == Input.Buttons.MIDDLE) && isInterface(x, y)) {
			// Holding the camera by the interface is not what is looked at here.
			return true;
		}
		this.heldButton = buttonAt(x, y);
		if (this.heldButton != 0) {
			return true;
		}
		if (isInterface(x, y)) {
			if (x < MINIMAP_RIGHT) {
				if (this.command && (button == Input.Buttons.LEFT)) {
					this.command = this.building = false;
					note("cast on the minimap " + x + "," + y, x, y);
				}
				else if (button != Input.Buttons.MIDDLE) {
					note((button == Input.Buttons.LEFT ? "L" : "R") + " minimap " + x + "," + y, x, y);
				}
			}
			return true;
		}
		if (this.command && (button != Input.Buttons.MIDDLE)) {
			final String what = this.building ? "build " : "cast ";
			this.command = this.building = false;
			note(button == Input.Buttons.RIGHT ? "called off"
					: what + Math.round(x + this.cameraX) + "," + Math.round(y + this.cameraY), x, y);
			return true;
		}
		if (button == Input.Buttons.RIGHT) {
			if (this.selection) {
				note("R " + x + "," + y, x, y);
			}
			return true;
		}
		this.dragButton = button;
		this.startX = x;
		this.startY = y;
		this.startCameraX = this.cameraX;
		this.startCameraY = this.cameraY;
		return true;
	}

	@Override
	public boolean touchUp(final int x, final int y, final int pointer, final int button) {
		if (!this.control) {
			return false;
		}
		final int pressed = this.heldButton;
		this.heldButton = 0;
		if ((pressed != 0) && (buttonAt(x, y) == pressed)) {
			note((button == Input.Buttons.RIGHT ? "R " : "") + "button " + pressed, x, y);
			pushed(pressed);
		}
		else if (this.dragButton == Input.Buttons.LEFT) {
			note(((x == this.startX) && (y == this.startY)) ? "L " + x + "," + y
					: "box " + this.startX + "," + this.startY + " to " + x + "," + y, x, y);
		}
		this.dragButton = -1;
		return true;
	}

	@Override
	public boolean touchDragged(final int x, final int y, final int pointer) {
		if (this.control && (this.dragButton == Input.Buttons.MIDDLE)) {
			this.cameraX = this.startCameraX + (this.startX - x);
			this.cameraY = this.startCameraY + (this.startY - y);
		}
		return true;
	}

	@Override
	public boolean mouseMoved(final int x, final int y) {
		this.hoverButton = buttonAt(x, y);
		this.cursorX = x;
		this.cursorY = y;
		return true;
	}

	@Override
	public void cancelPointerDrag() {
		this.heldButton = 0;
		this.dragButton = -1;
	}

	@Override
	public void endTouchHover() {
		this.hoverButton = 0;
	}

	@Override
	public PointKind pointKindAt(final int x, final int y) {
		return isOverInterface(x, y) ? PointKind.INTERFACE : this.world;
	}

	@Override
	public int selectionRoles() {
		return this.selection ? TapOrders.MOVABLE | TapOrders.ARMY : 0;
	}

	@Override
	public boolean hasOrderableSelection() {
		return this.selection;
	}

	@Override
	public boolean isOverInterface(final int x, final int y) {
		return !this.control || isInterface(x, y);
	}

	@Override
	public boolean isOverClickableUi(final int x, final int y) {
		return buttonAt(x, y) != 0;
	}

	/** Asked by the game's own check of the button under a finger, where there is one. */
	public Object touchedButtonAt(final int x, final int y) {
		final int button = buttonAt(x, y);
		return button == 0 ? null : Integer.valueOf(button);
	}

	@Override
	public boolean isOverInventorySlot(final int x, final int y) {
		return false;
	}

	@Override
	public boolean isOverAutocastButton(final int x, final int y) {
		return false;
	}

	@Override
	public boolean hasActiveCommand() {
		return this.command;
	}

	@Override
	public boolean isPlacingBuilding() {
		return this.building;
	}

	@Override
	public boolean screenToWorld(final int x, final int y, final float[] out) {
		this.askedX = x + this.cameraX;
		this.askedY = y + this.cameraY;
		out[0] = x + this.cameraX;
		out[1] = y + this.cameraY;
		return true;
	}

	@Override
	public void worldToScreen(final float[] place, final float[] out) {
		out[0] = place[0] - this.cameraX;
		out[1] = place[1] - this.cameraY;
	}

	@Override
	public int touchOverlaySlotAt(final int x, final int y) {
		return this.shiftButton && (x < BUTTON) && (y >= (CONSOLE_TOP - BUTTON)) && (y < CONSOLE_TOP) ? 10 : -1;
	}

	@Override
	public void selectControlGroupSlot(final int slot) {
	}

	@Override
	public void assignControlGroupSlot(final int slot, final boolean add) {
	}

	@Override
	public boolean touchClearSelection() {
		this.selection = false;
		note("selection cleared", this.cursorX, this.cursorY);
		return true;
	}

	@Override
	public boolean skipCinematic() {
		return false;
	}

	@Override
	public boolean touchScrollBounds(final float[] out) {
		out[0] = 0;
		out[1] = 0;
		out[2] = WIDTH;
		out[3] = CONSOLE_TOP;
		return this.control;
	}

	@Override
	public void touchScroll(final float right, final float up) {
		this.scrolled = true;
		this.cameraX += right * 20;
		this.cameraY -= up * 20;
	}
}
