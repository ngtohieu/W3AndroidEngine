package com.etheller.warsmash.input.touch;

import java.lang.ref.WeakReference;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;

/**
 * Gives gestures their mouse meaning on whichever screen owns input: tap is a left click, a long press on the world is
 * a right click (an order) the moment it is recognized when the layout gives orders that way, one finger drag is a left drag (selection box), two finger drag is a
 * middle drag (camera) and pinch steps are wheel steps. On an interface button a long press shows the tooltip, and on
 * a button with autocast it is the right click that toggles it, on a trade amount the one that lowers it. A two finger tap cancels an active command.
 * <p>
 * While a command waits for a target, a one finger drag aims instead of drawing a box: the cursor follows the finger
 * (raised above it for a building, so the ghost is not hidden under the finger) and releasing casts. A building ghost
 * is only put down on release; tapping the ghost builds there and tapping elsewhere moves it. A ghost that was put
 * down belongs to its map point, so the cursor follows that point when the camera moves.
 * <p>
 * An item is carried as the mouse carries it: a drag from an inventory slot, at once or after holding the slot (the
 * hold alone only shows the tooltip), picks the item up and its icon follows the finger. Releasing it on another slot
 * moves it there, in the world drops it at the point or gives it to the unit there, and on its own slot or elsewhere on
 * the interface puts it back.
 */
public final class RtsTouchAdapter implements GestureListener {
	private static final String LOG_TAG = "WarsmashTouch";
	private final TouchSettings settings;
	private final boolean debugLog;
	private static final int SHIFT_SLOT = 10;
	private static final int BOX_READY_VIBRATION_MS = 15;
	/** A drag from an item slot picks the item up, so a tap there may drift further before it becomes one. */
	private static final float INVENTORY_DRAG_SLOPS = 2.5f;
	private volatile boolean longPressOrders;
	private boolean aiming;
	/** A drag that means nothing: from the control group bar, or from a slot without an item. */
	private boolean inertDrag;
	private int groupDragSlot = -1;
	private boolean itemDrag;
	private int itemDragSlot = -1;
	private boolean aimingBuilding;
	/** Whether a button is under the aiming finger, and whether it came there by itself, with a window that opened. */
	private boolean aimOnButton;
	private boolean aimCovered;
	/** The resting finger aims a command; one chosen after it came to rest is not for the point under it. */
	private boolean restAims;
	private float aimX;
	private float aimY;
	private int aimStartCursorX;
	private int aimStartCursorY;
	private boolean ghostPlaced;
	/** The pointer was moved for a finger, a pen or the ghost since the last hover ended. */
	private boolean hovers;
	private float ghostX;
	private float ghostY;
	private final float[] ghostWorld = new float[3];
	private final float[] ghostScreen = new float[2];
	private final EdgeScroll edgeScroll;
	private final float[] scrollBounds = new float[4];
	/** What the finger that began the gesture came down on. */
	private float pressX;
	private float pressY;
	private boolean pressedInterface;
	/** Weak: the button of a finished gesture may be that of a game since left, which it would keep whole. */
	private WeakReference<Object> pressedButton;
	/** Two fingers of which the first came down on the interface: the camera does not follow them. */
	private boolean inertPan;
	/** Whether the screen has been given the press of a drag and not yet its end. */
	private boolean pressing;
	private float panOffsetX;
	private float panOffsetY;
	private float dragX;
	private float dragY;
	private long lastUpdateMs = -1;

	public RtsTouchAdapter(final TouchSettings settings, final boolean debugLog) {
		this.settings = settings;
		this.debugLog = debugLog;
		this.edgeScroll = new EdgeScroll(settings.edgeScrollZonePx, settings.edgeScrollSpeed);
		this.longPressOrders = settings.touchLayout.longPressOrders();
	}

	/** @param layout with Classic a long press on the world gives the order; elsewhere it gives none there */
	void setTouchLayout(final TouchLayout layout) {
		this.longPressOrders = layout.longPressOrders();
	}

	void distancesChanged() {
		this.edgeScroll.setZonePx(this.settings.edgeScrollZonePx);
	}

	/** While a finger drags a box, an aimed command or a ghost near the edge, the camera scrolls under it. */
	private void updateEdgeScroll(final long nowMs) {
		final float dt = (this.lastUpdateMs < 0) ? 0 : (nowMs - this.lastUpdateMs) / 1000f;
		this.lastUpdateMs = nowMs;
		if (!this.edgeScroll.kind().scrolls) {
			return;
		}
		final TouchTarget target = target();
		final InputProcessor processor = processor();
		if ((target == null) || (processor == null) || !target.touchScrollBounds(this.scrollBounds)) {
			this.edgeScroll.reset();
			return;
		}
		if (!this.edgeScroll.update(this.dragX, this.dragY, this.scrollBounds[0], this.scrollBounds[1],
				this.scrollBounds[2], this.scrollBounds[3], dt)) {
			return;
		}
		target.touchScroll(this.edgeScroll.x(), this.edgeScroll.y());
		// The box, the target and the ghost belong to the point under the finger, which the camera moves away from.
		if (this.aiming) {
			aimAt(processor, this.dragX, this.dragY);
		}
		else if (this.edgeScroll.kind() == EdgeScroll.Kind.BOX) {
			VirtualCursor.moveTo(Math.round(this.dragX), Math.round(this.dragY));
			processor.touchDragged(Math.round(this.dragX), Math.round(this.dragY), 0);
		}
	}

	private void putGhost(final TouchTarget target, final float x, final float y) {
		if (!target.screenToWorld(Math.round(x), Math.round(y), this.ghostWorld)) {
			// Off the map: the ghost stays where it last was.
			return;
		}
		this.ghostX = x;
		this.ghostY = y;
		this.ghostPlaced = true;
	}

	/** Called once a frame after the gestures of the frame. */
	void update(final long nowMs) {
		if (this.aiming) {
			watchAim(this.dragX, this.dragY);
		}
		updateEdgeScroll(nowMs);
		if (!this.ghostPlaced) {
			return;
		}
		final TouchTarget target = target();
		if ((target == null) || !target.isPlacingBuilding()) {
			this.ghostPlaced = false;
			return;
		}
		if (this.aiming) {
			return;
		}
		followGhost(target);
	}

	private void followGhost(final TouchTarget target) {
		target.worldToScreen(this.ghostWorld, this.ghostScreen);
		// Only on a real change: the cursor may rest on a button under a finger in the meantime.
		if ((Math.round(this.ghostScreen[0]) != Math.round(this.ghostX))
				|| (Math.round(this.ghostScreen[1]) != Math.round(this.ghostY))) {
			this.ghostX = this.ghostScreen[0];
			this.ghostY = this.ghostScreen[1];
			moveTo(processor(), this.ghostX, this.ghostY);
		}
	}

	/** A button that appears under the resting finger is not what it aims at; one the finger moves onto is. */
	private void watchAim(final float nextX, final float nextY) {
		final TouchTarget target = target();
		if (target == null) {
			return;
		}
		final boolean onButton = target.isOverClickableUi(Math.round(this.dragX), Math.round(this.dragY));
		this.aimCovered |= onButton && !this.aimOnButton;
		this.aimOnButton = (nextX == this.dragX) && (nextY == this.dragY) ? onButton
				: target.isOverClickableUi(Math.round(nextX), Math.round(nextY));
		this.aimCovered &= this.aimOnButton;
	}

	private void aimAt(final InputProcessor processor, final float x, final float y) {
		this.aimX = x;
		this.aimY = this.aimingBuilding ? Math.max(0, y - this.settings.buildAimOffsetPx) : y;
		moveTo(processor, this.aimX, this.aimY);
	}

	private static InputProcessor processor() {
		return Gdx.input.getInputProcessor();
	}

	private static TouchTarget target() {
		return TouchTarget.of(processor());
	}

	private void moveTo(final InputProcessor processor, final float x, final float y) {
		this.hovers = true;
		VirtualCursor.moveTo(Math.round(x), Math.round(y));
		processor.mouseMoved(Math.round(x), Math.round(y));
	}

	private static void click(final InputProcessor processor, final float x, final float y, final int button) {
		processor.touchDown(Math.round(x), Math.round(y), 0, button);
		processor.touchUp(Math.round(x), Math.round(y), 0, button);
	}

	/** Called once a frame while nothing touches the screen: whatever the gesture came to, its hover ends with it. */
	void endHover() {
		if (this.hovers) {
			this.hovers = false;
			endFingerHover(target());
		}
	}

	/** A pen goes on hovering where it lifts, as the mouse does; a finger is gone and leaves nothing lit and no tip. */
	private static void endFingerHover(final TouchTarget target) {
		if ((target != null) && VirtualCursor.isFingerInput()) {
			target.endTouchHover();
		}
	}

	@Override
	public void pressed(final float x, final float y, final long timeMillis) {
		this.pressX = x;
		this.pressY = y;
		final TouchTarget target = target();
		this.pressedInterface = (target != null) && target.isOverInterface(Math.round(x), Math.round(y));
		final Object button = target == null ? null : target.touchedButtonAt(Math.round(x), Math.round(y));
		this.pressedButton = button == null ? null : new WeakReference<>(button);
	}

	/**
	 * Whether the interface has changed under the finger since it came down: a window opened over the point, or closed.
	 * The finger was meant for what is gone, so what is there now takes nothing of it.
	 */
	private boolean isPressOutdated(final TouchTarget target) {
		if (target == null) {
			return false;
		}
		final int x = Math.round(this.pressX);
		final int y = Math.round(this.pressY);
		final Object button = target.touchedButtonAt(x, y);
		if ((target.isOverInterface(x, y) != this.pressedInterface)
				|| ((this.pressedButton != null) && (button != null) && (button != this.pressedButton.get()))) {
			log("the interface changed under the finger");
			return true;
		}
		return false;
	}

	@Override
	public boolean secondFingerJoins(final float x, final float y, final boolean dragging) {
		final InputProcessor processor = processor();
		if ((processor instanceof SliderHost) && ((SliderHost) processor).isOverSlider(Math.round(x), Math.round(y))) {
			return false;
		}
		final TouchTarget target = target();
		// Two fingers call off a command that waits for its target wherever they tap.
		return (target == null) || (!dragging && target.hasActiveCommand())
				|| !target.isOverInterface(Math.round(x), Math.round(y));
	}

	@Override
	public void pointerAt(final float x, final float y) {
		final InputProcessor processor = processor();
		final TouchTarget target = target();
		// The finger may still become a two finger pan, so the ghost waits for a tap or a drag before it moves.
		if ((target != null) && VirtualCursor.isFingerInput() && target.isPlacingBuilding()
				&& !target.isOverClickableUi(Math.round(x), Math.round(y))) {
			return;
		}
		if (processor != null) {
			moveTo(processor, x, y);
		}
	}

	@Override
	public void tap(final float x, final float y, final boolean pen) {
		final InputProcessor processor = processor();
		final TouchTarget target = target();
		if (isPressOutdated(target)) {
			return;
		}
		final int slot = (target == null) ? -1 : target.touchOverlaySlotAt(Math.round(x), Math.round(y));
		if (slot == SHIFT_SLOT) {
			return;
		}
		if (slot >= 0) {
			target.selectControlGroupSlot(slot);
			log("select group slot " + slot);
			return;
		}
		if ((processor != null) && (target != null) && target.isPlacingBuilding()
				&& !target.isOverClickableUi(Math.round(x), Math.round(y))) {
			if (target.isOverInterface(Math.round(x), Math.round(y))) {
				// The ghost stays where it is; the minimap takes the click as it takes the mouse's.
				click(processor, x, y, Input.Buttons.LEFT);
				return;
			}
			if (isTapOnGhost(target, x, y)) {
				moveTo(processor, this.ghostX, this.ghostY);
				click(processor, this.ghostX, this.ghostY, Input.Buttons.LEFT);
				this.ghostPlaced = target.isPlacingBuilding();
				log("tap on ghost -> build" + (this.ghostPlaced ? " refused, ghost kept" : ""));
			}
			else {
				moveTo(processor, x, y);
				putGhost(target, x, y);
				log("ghost moved to " + (int) x + "," + (int) y);
			}
			return;
		}
		this.ghostPlaced = false;
		if (processor != null) {
			moveTo(processor, x, y);
			click(processor, x, y, Input.Buttons.LEFT);
			log("tap " + (int) x + "," + (int) y);
			if ((target != null) && !pen) {
				target.endTouchHover();
			}
		}
	}

	/**
	 * Judged by where the ghost was drawn. It is built at its map point, which a camera moved meanwhile shows elsewhere,
	 * perhaps under the console, where a click would be one on a button.
	 */
	private boolean isTapOnGhost(final TouchTarget target, final float x, final float y) {
		if (!this.ghostPlaced || (Math.hypot(x - this.ghostX, y - this.ghostY) > this.settings.ghostTapRadiusPx)) {
			return false;
		}
		followGhost(target);
		return !target.isOverInterface(Math.round(this.ghostX), Math.round(this.ghostY));
	}

	@Override
	public void secondaryTap(final float x, final float y) {
		final InputProcessor processor = processor();
		if ((processor != null) && !isPressOutdated(target())) {
			moveTo(processor, x, y);
			click(processor, x, y, Input.Buttons.RIGHT);
			log("pen button tap " + (int) x + "," + (int) y + " -> right click");
		}
	}

	@Override
	public void longPress(final float x, final float y) {
		final TouchTarget aimed = target();
		this.restAims = (aimed != null) && aimed.hasActiveCommand();
		final InputProcessor processor = processor();
		if ((processor == null) || isPressOutdated(target())) {
			return;
		}
		if ((processor instanceof SliderHost) && ((SliderHost) processor).isOverSlider(Math.round(x), Math.round(y))) {
			moveTo(processor, x, y);
			return;
		}
		final TouchTarget target = target();
		if ((target != null) && target.skipCinematic()) {
			log("long press -> skip cinematic");
			return;
		}
		moveTo(processor, x, y);
		final int slot = (target == null) ? -1 : target.touchOverlaySlotAt(Math.round(x), Math.round(y));
		if ((slot >= 0) && (slot != SHIFT_SLOT)) {
			target.assignControlGroupSlot(slot, VirtualModifiers.isShiftDown());
			log("assign group slot " + slot);
			return;
		}
		if (slot == SHIFT_SLOT) {
			return;
		}
		if ((target != null) && hasRightClickOfItsOwn(target, Math.round(x), Math.round(y))) {
			click(processor, x, y, Input.Buttons.RIGHT);
			log("long press on autocast button or amount field -> right click");
			return;
		}
		if ((target != null) && target.isOverClickableUi(Math.round(x), Math.round(y))) {
			log("long press on interface: tooltip only");
			return;
		}
		// A command waiting for a target, a ghost or a carried item takes the resting finger as an aim, not an order.
		if (!this.longPressOrders || (target == null) || target.hasActiveCommand() || target.isPlacingBuilding()
				|| target.isCarryingItem() || (target.pointKindAt(Math.round(x), Math.round(y)) == PointKind.INTERFACE)) {
			log("long press on the world: no order");
			return;
		}
		click(processor, x, y, Input.Buttons.RIGHT);
		log("long press " + (int) x + "," + (int) y + " -> right click");
	}

	/** The buttons of the interface whose right click does something of its own, which a long press gives. */
	private static boolean hasRightClickOfItsOwn(final TouchTarget target, final int x, final int y) {
		return target.isOverAutocastButton(x, y) || target.isOverAmountField(x, y);
	}

	@Override
	public float dragSlopFactor(final float x, final float y) {
		final TouchTarget target = target();
		return ((target != null) && target.isOverInventorySlot(Math.round(x), Math.round(y))) ? INVENTORY_DRAG_SLOPS
				: 1;
	}

	@Override
	public boolean canDragAfterLongPress(final float x, final float y) {
		final InputProcessor processor = processor();
		if ((processor instanceof SliderHost) && ((SliderHost) processor).isOverSlider(Math.round(x), Math.round(y))) {
			return true;
		}
		final TouchTarget target = target();
		// A finger that rested on the world while aiming a spell aims on as it moves, like one that moved at once.
		return (target != null) && ((target.inventorySlotAt(Math.round(x), Math.round(y)) >= 0)
				|| (this.restAims && target.hasActiveCommand()));
	}

	@Override
	public void longPressEnd(final float x, final float y) {
		final TouchTarget target = target();
		if (target == null) {
			return;
		}
		target.endTouchHover();
		final int sx = Math.round(x);
		final int sy = Math.round(y);
		final InputProcessor processor = processor();
		// A spell aimed with a finger that rested to see the area is cast where it lifts, as after a tap.
		if ((processor != null) && this.restAims && target.hasActiveCommand() && !target.isPlacingBuilding()
				&& !target.isOverClickableUi(sx, sy) && (target.pointKindAt(sx, sy) != PointKind.INTERFACE)) {
			moveTo(processor, x, y);
			click(processor, x, y, Input.Buttons.LEFT);
			log("hold released with a spell -> cast at " + sx + "," + sy);
		}
	}

	@Override
	public void holdTap(final float heldX, final float heldY) {
		final InputProcessor processor = processor();
		final TouchTarget target = target();
		// The hold itself has already toggled autocast or lowered an amount; another right click would do it again.
		if ((processor != null) && (target != null)
				&& target.isOverClickableUi(Math.round(heldX), Math.round(heldY))
				&& !hasRightClickOfItsOwn(target, Math.round(heldX), Math.round(heldY))) {
			click(processor, heldX, heldY, Input.Buttons.RIGHT);
			log("hold and tap -> right click on button (item pick up)");
		}
	}

	@Override
	public void dragStart(final float x, final float y, final boolean pen) {
		final InputProcessor processor = processor();
		final TouchTarget target = target();
		this.dragX = x;
		this.dragY = y;
		this.edgeScroll.setKind(EdgeScroll.Kind.INTERFACE);
		if (isPressOutdated(target)) {
			this.inertDrag = true;
			return;
		}
		final int overlaySlot = (target == null) ? -1 : target.touchOverlaySlotAt(Math.round(x), Math.round(y));
		if (overlaySlot >= 0) {
			this.inertDrag = true;
			if (overlaySlot < SHIFT_SLOT) {
				this.groupDragSlot = overlaySlot;
				target.dragControlGroupSlot(overlaySlot, Math.round(x), Math.round(y), false);
			}
			return;
		}
		if ((processor != null) && (target != null) && target.isOverInventorySlot(Math.round(x), Math.round(y))) {
			target.endTouchHover();
			target.cancelCarriedItem();
			moveTo(processor, x, y);
			click(processor, x, y, Input.Buttons.RIGHT);
			if (target.isCarryingItem()) {
				this.itemDrag = true;
				this.edgeScroll.setKind(EdgeScroll.Kind.ITEM);
				this.itemDragSlot = target.inventorySlotAt(Math.round(x), Math.round(y));
				log("item picked up from slot " + this.itemDragSlot);
			}
			else {
				this.inertDrag = true;
				log("drag from a slot without an item");
			}
			return;
		}
		if ((processor != null) && (target != null) && target.hasActiveCommand()
				&& !target.isOverClickableUi(Math.round(x), Math.round(y))) {
			this.aiming = true;
			this.aimOnButton = false;
			this.aimCovered = false;
			this.aimingBuilding = target.isPlacingBuilding() && !pen;
			this.aimStartCursorX = VirtualCursor.getX();
			this.aimStartCursorY = VirtualCursor.getY();
			this.edgeScroll.setKind(this.aimingBuilding ? EdgeScroll.Kind.BUILDING : EdgeScroll.Kind.AIM);
			aimAt(processor, x, y);
			log("aim start" + (this.aimingBuilding ? " (building)" : ""));
			return;
		}
		if (processor != null) {
			moveTo(processor, x, y);
			processor.touchDown(Math.round(x), Math.round(y), 0, Input.Buttons.LEFT);
			this.pressing = true;
			// A drag that began on a button, the minimap or a slider belongs to it and never scrolls.
			if ((target != null) && !target.isOverInterface(Math.round(x), Math.round(y))) {
				this.edgeScroll.setKind(EdgeScroll.Kind.BOX);
			}
			log("drag start " + (int) x + "," + (int) y);
		}
	}

	@Override
	public void drag(final float x, final float y) {
		if (this.aiming) {
			watchAim(x, y);
		}
		this.dragX = x;
		this.dragY = y;
		if (this.inertDrag) {
			final TouchTarget target = target();
			if ((this.groupDragSlot >= 0) && (target != null)) {
				target.dragControlGroupSlot(this.groupDragSlot, Math.round(x), Math.round(y), false);
			}
			return;
		}
		final InputProcessor processor = processor();
		if ((processor != null) && (this.aiming || this.itemDrag)) {
			if (this.itemDrag) {
				moveTo(processor, x, y);
			}
			else {
				aimAt(processor, x, y);
			}
			return;
		}
		if (processor != null) {
			VirtualCursor.moveTo(Math.round(x), Math.round(y));
			processor.touchDragged(Math.round(x), Math.round(y), 0);
		}
	}

	@Override
	public void dragEnd(final float x, final float y) {
		this.edgeScroll.setKind(EdgeScroll.Kind.NONE);
		if (this.inertDrag) {
			this.inertDrag = false;
			final TouchTarget target = target();
			if ((this.groupDragSlot >= 0) && (target != null)) {
				target.dragControlGroupSlot(this.groupDragSlot, Math.round(x), Math.round(y), true);
			}
			this.groupDragSlot = -1;
			return;
		}
		final InputProcessor processor = processor();
		if (this.itemDrag) {
			this.itemDrag = false;
			final TouchTarget target = target();
			if ((processor != null) && (target != null)) {
				moveTo(processor, x, y);
				releaseItem(processor, target, x, y);
				target.endTouchHover();
			}
			return;
		}
		if ((processor != null) && this.aiming) {
			watchAim(x, y);
			this.aiming = false;
			aimAt(processor, x, y);
			final TouchTarget target = target();
			if ((target != null) && (!target.hasActiveCommand() || (this.aimingBuilding && !target.isPlacingBuilding())
					|| this.aimCovered)) {
				// The unit died, the command was called off or a window opened: a click here would be another one.
				endFingerHover(target);
				log("aim release -> nothing left to aim");
				return;
			}
			if ((target != null) && target.isPlacingBuilding()
					&& target.isOverInterface(Math.round(this.aimX), Math.round(this.aimY))) {
				// The ground behind the console is no place for it: the ghost stays where it was before the drag.
				moveTo(processor, this.aimStartCursorX, this.aimStartCursorY);
				log("ghost released on the interface -> put back");
			}
			else if ((target != null) && target.isPlacingBuilding()) {
				putGhost(target, this.aimX, this.aimY);
				log("ghost placed at " + (int) this.aimX + "," + (int) this.aimY);
			}
			else {
				click(processor, this.aimX, this.aimY, Input.Buttons.LEFT);
				endFingerHover(target);
				log("aim release -> cast at " + (int) this.aimX + "," + (int) this.aimY);
			}
			return;
		}
		if (processor != null) {
			// Not moveTo: a hover here would take what lies under the finger in place of the box.
			drag(x, y);
			processor.touchUp(Math.round(x), Math.round(y), 0, Input.Buttons.LEFT);
			this.pressing = false;
			endFingerHover(target());
			log("drag end " + (int) x + "," + (int) y);
		}
	}

	private void releaseItem(final InputProcessor processor, final TouchTarget target, final float x, final float y) {
		if (!target.isCarryingItem()) {
			log("item released, but it is no longer carried");
			return;
		}
		final int slot = target.inventorySlotAt(Math.round(x), Math.round(y));
		if (slot == this.itemDragSlot) {
			target.cancelCarriedItem();
			log("item released on its own slot -> put back");
		}
		else if (slot >= 0) {
			// A right click on a slot moves the carried item there, as with the mouse.
			click(processor, x, y, Input.Buttons.RIGHT);
			log("item released on slot " + slot);
		}
		else if (target.isOverInterface(Math.round(x), Math.round(y))) {
			target.cancelCarriedItem();
			log("item released on the interface -> put back");
		}
		else {
			// A left click in the world drops the item at the point or gives it to the unit there.
			click(processor, x, y, Input.Buttons.LEFT);
			log("item released in the world");
		}
	}

	@Override
	public boolean panOnDrag(final float x, final float y) {
		final InputProcessor processor = processor();
		if ((processor instanceof SliderHost) && ((SliderHost) processor).isOverSlider(Math.round(x), Math.round(y))) {
			return false;
		}
		final TouchTarget target = target();
		if (target == null) {
			return false;
		}
		final int sx = Math.round(x);
		final int sy = Math.round(y);
		return !target.hasActiveCommand() && !target.isPlacingBuilding() && !target.isCarryingItem()
				&& (target.touchOverlaySlotAt(sx, sy) < 0) && !target.isOverInterface(sx, sy)
				&& (target.pointKindAt(sx, sy) != PointKind.INTERFACE);
	}

	@Override
	public void boxReady() {
		if (Gdx.input != null) {
			Gdx.input.vibrate(BOX_READY_VIBRATION_MS);
		}
		log("box ready");
	}

	@Override
	public void panStart(final float x, final float y) {
		final InputProcessor processor = processor();
		final TouchTarget target = target();
		// A screen without a target is a menu: there is no camera to hold, and the press would be one on its buttons.
		this.inertPan = (target == null) || this.pressedInterface || isPressOutdated(target);
		this.panOffsetX = 0;
		this.panOffsetY = 0;
		if (this.inertPan) {
			return;
		}
		if (target.isOverInterface(Math.round(x), Math.round(y))) {
			// The middle of two fingers in the world can lie on the interface; the camera is held by the first one then.
			this.panOffsetX = this.pressX - x;
			this.panOffsetY = this.pressY - y;
		}
		if (processor != null) {
			processor.touchDown(Math.round(x + this.panOffsetX), Math.round(y + this.panOffsetY), 0, Input.Buttons.MIDDLE);
			this.edgeScroll.setKind(EdgeScroll.Kind.PAN);
			log("pan start");
		}
	}

	@Override
	public void pan(final float x, final float y) {
		final InputProcessor processor = processor();
		if ((processor != null) && !this.inertPan) {
			processor.touchDragged(Math.round(x + this.panOffsetX), Math.round(y + this.panOffsetY), 0);
		}
	}

	@Override
	public void panEnd(final float x, final float y) {
		final InputProcessor processor = processor();
		if ((processor != null) && !this.inertPan) {
			processor.touchUp(Math.round(x + this.panOffsetX), Math.round(y + this.panOffsetY), 0, Input.Buttons.MIDDLE);
			this.edgeScroll.setKind(EdgeScroll.Kind.NONE);
			log("pan end");
		}
	}

	@Override
	public void zoom(final float steps) {
		final InputProcessor processor = processor();
		if ((processor != null) && (!this.inertPan || (target() == null))) {
			processor.scrolled(0, -steps);
			log("zoom " + steps);
		}
	}

	@Override
	public void twoFingerTap(final float x, final float y) {
		final InputProcessor processor = processor();
		final TouchTarget target = target();
		if ((processor != null) && (target != null) && target.hasActiveCommand()) {
			// The right click calls the command off anywhere but on a button, which would take it for itself.
			if (!target.isOverClickableUi(Math.round(x), Math.round(y))) {
				click(processor, x, y, Input.Buttons.RIGHT);
			}
			else if (!target.isOverClickableUi(Math.round(this.pressX), Math.round(this.pressY))) {
				click(processor, this.pressX, this.pressY, Input.Buttons.RIGHT);
			}
			log("two finger tap -> cancel command");
		}
	}

	@Override
	public void cancel() {
		final InputProcessor processor = processor();
		if ((processor != null) && this.aiming && this.aimingBuilding) {
			// A second finger turned the drag into a pan, so the ghost goes back to where it was before the drag.
			moveTo(processor, this.aimStartCursorX, this.aimStartCursorY);
		}
		final TouchTarget target = target();
		if (this.itemDrag && (target != null)) {
			target.cancelCarriedItem();
		}
		this.aiming = false;
		this.itemDrag = false;
		this.inertDrag = false;
		if ((this.groupDragSlot >= 0) && (target != null)) {
			target.dragControlGroupSlot(-1, 0, 0, false);
		}
		this.groupDragSlot = -1;
		this.edgeScroll.setKind(EdgeScroll.Kind.NONE);
		if (target != null) {
			target.cancelPointerDrag();
			endFingerHover(target);
		}
		else if ((processor != null) && this.pressing) {
			processor.touchCancelled(Math.round(this.dragX), Math.round(this.dragY), 0, Input.Buttons.LEFT);
		}
		this.pressing = false;
		log("cancel");
	}

	private void log(final String message) {
		if (this.debugLog) {
			Gdx.app.log(LOG_TAG, message);
		}
	}
}
