package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;

/**
 * Carrying an inventory item with a finger, through the router to a screen that keeps an inventory the way the game
 * does: a right click on a slot picks its item up or puts the carried one there, a left click in the world drops it.
 */
class InventoryTouchDragTest {
	private static final int SLOT_TOP = 500;
	private static final int SLOT_LEFT = 500;
	private static final int SLOT_SIZE = 50;
	private static final int SLOTS = 6;

	private static final class Screen implements InputProcessor, TouchTarget {
		final List<String> calls = new ArrayList<>();
		final boolean[] filled = { true, true, false, false, false, false };
		int carriedFrom = -1;
		int hoverEnds;

		/** The console: everything below SLOT_TOP is interface, the slots are a row in it. */
		int slotAt(final int x, final int y) {
			if ((y < SLOT_TOP) || (y >= (SLOT_TOP + SLOT_SIZE)) || (x < SLOT_LEFT)
					|| (x >= (SLOT_LEFT + (SLOTS * SLOT_SIZE)))) {
				return -1;
			}
			return (x - SLOT_LEFT) / SLOT_SIZE;
		}

		@Override
		public boolean touchDown(final int x, final int y, final int pointer, final int button) {
			return false;
		}

		@Override
		public boolean touchUp(final int x, final int y, final int pointer, final int button) {
			final int slot = slotAt(x, y);
			if (button == Input.Buttons.RIGHT) {
				if ((slot >= 0) && (this.carriedFrom >= 0)) {
					this.calls.add("move " + this.carriedFrom + "->" + slot);
					this.filled[slot] = true;
					this.filled[this.carriedFrom] = false;
					this.carriedFrom = -1;
				}
				else if ((slot >= 0) && this.filled[slot]) {
					this.calls.add("pick " + slot);
					this.carriedFrom = slot;
				}
				else {
					this.calls.add("right " + x + "," + y);
				}
			}
			else if (button == Input.Buttons.LEFT) {
				if ((this.carriedFrom >= 0) && (y < SLOT_TOP)) {
					this.calls.add("drop " + x + "," + y);
					this.filled[this.carriedFrom] = false;
					this.carriedFrom = -1;
				}
				else if (slot >= 0) {
					this.calls.add("use " + slot);
				}
				else {
					this.calls.add("left " + x + "," + y);
				}
			}
			return false;
		}

		@Override
		public boolean touchDragged(final int x, final int y, final int pointer) {
			this.calls.add("dragged");
			return false;
		}

		@Override
		public boolean mouseMoved(final int x, final int y) {
			return false;
		}

		@Override
		public boolean keyDown(final int keycode) {
			return false;
		}

		@Override
		public boolean keyUp(final int keycode) {
			return false;
		}

		@Override
		public boolean keyTyped(final char character) {
			return false;
		}

		@Override
		public boolean scrolled(final float amountX, final float amountY) {
			return false;
		}

		@Override
		public boolean touchCancelled(final int x, final int y, final int pointer, final int button) {
			return false;
		}

		@Override
		public boolean isOverClickableUi(final int x, final int y) {
			return slotAt(x, y) >= 0;
		}

		@Override
		public boolean isOverInventorySlot(final int x, final int y) {
			return slotAt(x, y) >= 0;
		}

		@Override
		public int inventorySlotAt(final int x, final int y) {
			return slotAt(x, y);
		}

		@Override
		public boolean isCarryingItem() {
			return this.carriedFrom >= 0;
		}

		@Override
		public void cancelCarriedItem() {
			if (this.carriedFrom >= 0) {
				this.calls.add("put back " + this.carriedFrom);
				this.carriedFrom = -1;
			}
		}

		@Override
		public boolean isOverInterface(final int x, final int y) {
			return y >= SLOT_TOP;
		}

		@Override
		public PointKind pointKindAt(final int x, final int y) {
			return y >= SLOT_TOP ? PointKind.INTERFACE : PointKind.GROUND;
		}

		@Override
		public boolean hasOrderableSelection() {
			return true;
		}

		@Override
		public boolean isOverAutocastButton(final int x, final int y) {
			return false;
		}

		@Override
		public boolean hasActiveCommand() {
			return this.carriedFrom >= 0;
		}

		@Override
		public boolean isPlacingBuilding() {
			return false;
		}

		@Override
		public boolean screenToWorld(final int x, final int y, final float[] out) {
			return true;
		}

		@Override
		public void worldToScreen(final float[] world, final float[] out) {
		}

		@Override
		public int touchOverlaySlotAt(final int x, final int y) {
			return -1;
		}

		@Override
		public void selectControlGroupSlot(final int slot) {
		}

		@Override
		public void assignControlGroupSlot(final int slot, final boolean add) {
		}

		@Override
		public void cancelPointerDrag() {
		}

		@Override
		public void endTouchHover() {
			this.hoverEnds++;
		}

		@Override
		public boolean skipCinematic() {
			return false;
		}
	}

	private final AtomicLong clock = new AtomicLong();
	private final Screen screen = new Screen();
	private Input savedInput;
	private TouchInputRouter router;
	private long time = 1000;

	@BeforeEach
	void setUp() {
		this.savedInput = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> {
					if (method.getName().equals("getInputProcessor")) {
						return this.screen;
					}
					final Class<?> type = method.getReturnType();
					if (type == boolean.class) {
						return false;
					}
					if ((type == int.class) || (type == long.class)) {
						return type == int.class ? (Object) 0 : (Object) 0L;
					}
					if (type == float.class) {
						return 0f;
					}
					return null;
				});
	}

	@AfterEach
	void tearDown() {
		Gdx.input = this.savedInput;
		TouchInputRouter.install(null);
	}

	private void start() {
		final TouchSettings d = TouchSettings.defaults(1f, ControlScheme.TOUCH);
		this.router = new TouchInputRouter(new TouchSettings(d.tapSlopPx, d.penSlopPx, d.tapMaxMs, d.longPressMs,
				d.twoFingerWindowMs, d.twoFingerTapMs, d.pinchStartRatio, d.pinchStepRatio, d.buildAimOffsetPx,
				d.ghostTapRadiusPx, d.palmTouchMajorPx, d.penFingerPolicy, d.palmRejection, ControlScheme.TOUCH,
				250, 32), this.clock::get, false);
		TouchInputRouter.install(this.router);
	}

	private void finger(final int id, final PointerEvent.Action action, final float x, final float y) {
		this.clock.set(this.time);
		this.router.post(new PointerEvent(id, PointerEvent.Tool.FINGER, action, x, y, 0, 1, 10, 0, this.time));
		this.router.drain();
	}

	private void finger(final PointerEvent.Action action, final float x, final float y) {
		finger(0, action, x, y);
	}

	private void advance(final long millis) {
		this.time += millis;
		this.clock.set(this.time);
		this.router.drain();
	}

	private static float slotX(final int slot) {
		return SLOT_LEFT + (slot * SLOT_SIZE) + (SLOT_SIZE / 2f);
	}

	private static final float SLOT_Y = SLOT_TOP + (SLOT_SIZE / 2f);

	/** Holds the finger on the slot past the long press, then slides it along the given points and lifts it. */
	private void holdAndDrag(final int slot, final float[][] path) {
		finger(PointerEvent.Action.DOWN, slotX(slot), SLOT_Y);
		advance(400);
		for (final float[] point : path) {
			advance(16);
			finger(PointerEvent.Action.MOVE, point[0], point[1]);
		}
		advance(16);
		final float[] last = path[path.length - 1];
		finger(PointerEvent.Action.UP, last[0], last[1]);
	}

	@Test
	void holdingASlotStillOnlyShowsTheTooltip() {
		start();
		finger(PointerEvent.Action.DOWN, slotX(0), SLOT_Y);
		advance(400);
		advance(400);
		finger(PointerEvent.Action.UP, slotX(0) + 2, SLOT_Y);
		assertEquals(List.of(), this.screen.calls);
		assertFalse(this.screen.isCarryingItem());
		assertTrue(this.screen.hoverEnds > 0);
	}

	@Test
	void holdThenDragOntoAnotherSlotMovesTheItem() {
		start();
		holdAndDrag(0, new float[][] { { slotX(0) + 20, SLOT_Y }, { slotX(2), SLOT_Y } });
		assertEquals(List.of("pick 0", "move 0->2"), this.screen.calls);
		assertFalse(this.screen.isCarryingItem());
	}

	@Test
	void holdThenDragIntoTheWorldDropsTheItemThere() {
		start();
		holdAndDrag(1, new float[][] { { slotX(1), SLOT_Y - 30 }, { 300, 200 } });
		assertEquals(List.of("pick 1", "drop 300,200"), this.screen.calls);
		assertFalse(this.screen.isCarryingItem());
	}

	@Test
	void quickDragWithoutHoldingAlsoCarriesTheItem() {
		start();
		finger(PointerEvent.Action.DOWN, slotX(0), SLOT_Y);
		advance(16);
		finger(PointerEvent.Action.MOVE, slotX(0), SLOT_Y - 60);
		advance(16);
		finger(PointerEvent.Action.MOVE, 250, 100);
		advance(16);
		finger(PointerEvent.Action.UP, 250, 100);
		assertEquals(List.of("pick 0", "drop 250,100"), this.screen.calls);
	}

	@Test
	void releasingOnItsOwnSlotPutsTheItemBack() {
		start();
		holdAndDrag(0, new float[][] { { slotX(0), SLOT_Y - 200 }, { slotX(0) + 5, SLOT_Y } });
		assertEquals(List.of("pick 0", "put back 0"), this.screen.calls);
		assertTrue(this.screen.filled[0]);
	}

	@Test
	void releasingOnTheInterfaceOutsideTheSlotsPutsTheItemBack() {
		start();
		holdAndDrag(0, new float[][] { { slotX(0) + 30, SLOT_Y }, { 100, SLOT_Y + 100 } });
		assertEquals(List.of("pick 0", "put back 0"), this.screen.calls);
	}

	@Test
	void aTapOnASlotStillUsesTheItem() {
		start();
		finger(PointerEvent.Action.DOWN, slotX(1), SLOT_Y);
		advance(60);
		finger(PointerEvent.Action.UP, slotX(1), SLOT_Y);
		advance(500);
		assertEquals(List.of("use 1"), this.screen.calls);
	}

	@Test
	void dragFromAnEmptySlotDoesNothing() {
		start();
		holdAndDrag(3, new float[][] { { slotX(3), SLOT_Y - 100 }, { 300, 200 } });
		assertEquals(List.of("right " + Math.round(slotX(3)) + "," + Math.round(SLOT_Y)), this.screen.calls);
		assertFalse(this.screen.isCarryingItem());
	}

	@Test
	void aSecondFingerDoesNotTakeTheItemFromTheFirst() {
		start();
		finger(PointerEvent.Action.DOWN, slotX(0), SLOT_Y);
		advance(16);
		finger(PointerEvent.Action.MOVE, slotX(0), SLOT_Y - 80);
		advance(16);
		finger(1, PointerEvent.Action.DOWN, 100, 100);
		finger(1, PointerEvent.Action.MOVE, 180, 100);
		finger(1, PointerEvent.Action.UP, 180, 100);
		assertEquals(List.of("pick 0"), this.screen.calls);
		advance(16);
		finger(PointerEvent.Action.UP, slotX(1), SLOT_Y);
		assertEquals(List.of("pick 0", "move 0->1"), this.screen.calls);
	}

	@Test
	void theItemGoesBackWhenTheSystemTakesTheFinger() {
		start();
		finger(PointerEvent.Action.DOWN, slotX(0), SLOT_Y);
		advance(16);
		finger(PointerEvent.Action.MOVE, slotX(0), SLOT_Y - 80);
		advance(16);
		finger(PointerEvent.Action.CANCEL, slotX(0), SLOT_Y - 80);
		assertEquals(List.of("pick 0", "put back 0"), this.screen.calls);
		assertFalse(this.screen.isCarryingItem());
	}
}
