package com.etheller.warsmash.input.touch;

import com.badlogic.gdx.InputProcessor;

/**
 * What the touch adapter needs to know about a screen beyond plain mouse input, so that gestures which mean different
 * things in different places do the right thing. Screens that neither implement it nor are a {@link Source} get plain
 * mouse synthesis.
 */
public interface TouchTarget {
	/**
	 * A screen that answers the touch adapter through an object of its own, so that every question reaches the screen
	 * the one way that object decides (for example while the game makes no step).
	 */
	interface Source {
		TouchTarget touchTarget();
	}

	/** The touch target of the screen that owns input, or null when that screen takes plain mouse input only. */
	static TouchTarget of(final InputProcessor processor) {
		if (processor instanceof Source) {
			return ((Source) processor).touchTarget();
		}
		return processor instanceof TouchTarget ? (TouchTarget) processor : null;
	}

	/** Whether a button or other clickable interface frame is under the point, in screen pixels. */
	boolean isOverClickableUi(int screenX, int screenY);

	boolean isOverInventorySlot(int screenX, int screenY);

	/** @return the inventory slot under the point that can hold an item, or -1 */
	default int inventorySlotAt(final int screenX, final int screenY) {
		return -1;
	}

	/** Whether an item is held on the cursor, picked up from the inventory and waiting for where it goes. */
	default boolean isCarryingItem() {
		return false;
	}

	/** Puts a carried item back where it was, giving no order. */
	default void cancelCarriedItem() {
	}

	/** Whether the point is on the interface rather than the world, also where the interface takes no clicks. */
	default boolean isOverInterface(final int screenX, final int screenY) {
		return isOverClickableUi(screenX, screenY);
	}

	/** What takes a click at the point, in screen pixels, or null: another object is another button. */
	default Object touchedButtonAt(final int screenX, final int screenY) {
		return null;
	}

	/** Whether a command button with autocast is under the point, in screen pixels. */
	boolean isOverAutocastButton(int screenX, int screenY);

	/**
	 * Whether a field whose amount a left click raises and a right click lowers is under the point, in screen pixels:
	 * gold or lumber to send in the Allies window.
	 */
	default boolean isOverAmountField(final int screenX, final int screenY) {
		return false;
	}

	boolean hasActiveCommand();

	/** Whether the active command shows a building ghost to place. */
	boolean isPlacingBuilding();

	/** Writes the map point under the screen point (x, y, z) to out. */
	/** False when the point is off the map; {@code out} is then left unchanged. */
	boolean screenToWorld(int screenX, int screenY, float[] out);

	/** Writes the screen point of the map point to out (x, y); it may lie outside the screen. */
	void worldToScreen(float[] world, float[] out);

	/**
	 * @return the touch overlay slot under the point: 0 to 9 for control groups, 10 for Shift, 11 for the plus button, -1 for none
	 */
	int touchOverlaySlotAt(int screenX, int screenY);

	void selectControlGroupSlot(int slot);

	void assignControlGroupSlot(int slot, boolean add);

	/**
	 * A finger dragging a control group button: while it is off the bar the button shows it will go, and dropping it
	 * there clears the group. A negative slot ends the drag without dropping.
	 */
	default void dragControlGroupSlot(final int slot, final int screenX, final int screenY, final boolean drop) {
	}

	/** Abandon a press in progress without performing it, for example a selection box. */
	void cancelPointerDrag();

	/**
	 * The finger has left the screen: a pointer no longer rests over the interface, so hover state and its tooltip
	 * end. A tooltip is shown only while a finger is held on a button.
	 */
	void endTouchHover();

	/**
	 * A one finger long press skips a cinematic on a touch screen, as Escape does on desktop.
	 *
	 * @return true if cinematic mode is on and the skip was sent
	 */
	boolean skipCinematic();

	/** What lies under the point, for orders given by double tap. Screens that cannot tell take no part in them. */
	default PointKind pointKindAt(final int screenX, final int screenY) {
		return PointKind.INTERFACE;
	}

	/** Whether the selection holds a unit of the player's that can take an order. */
	default boolean hasOrderableSelection() {
		return false;
	}

	/**
	 * The {@link TapOrders} role bits of the selection, 0 when it holds no unit of the player's that can move or building
	 * of the player's that sets a rally point.
	 */
	default int selectionRoles() {
		return 0;
	}

	/**
	 * Whether the unit under the point is an own unit that the selection can act on (repair, board, return gold), which
	 * a tap orders instead of selecting.
	 */
	default boolean isOwnOrderTargetAt(final int screenX, final int screenY) {
		return false;
	}

	/**
	 * The own or allied unit under the point that the selection can be sent to follow, by a finger held on it in the
	 * Double tap scheme; null when there is none, or when it is itself all that is selected.
	 */
	default Object followTargetAt(final int screenX, final int screenY) {
		return null;
	}

	/** Whether the unit under the point is a Way Gate that takes units now. */
	default boolean isWayGateAt(final int screenX, final int screenY) {
		return false;
	}

	/**
	 * The part of the screen in which a drag scrolls the camera at its edges, in screen pixels with y down: left, top,
	 * right and the top of the console. Not while the player has no control (cinematics).
	 *
	 * @return false when no drag scrolls the camera now
	 */
	default boolean touchScrollBounds(final float[] out) {
		return false;
	}

	/** Scrolls the camera on the coming frame: sideways (right is positive) and up (positive), -1 to 1 of its speed. */
	default void touchScroll(final float right, final float up) {
	}

	/**
	 * The ring under the left thumb that the Hero Arena scheme shows, in screen pixels with y down.
	 *
	 * @param out the middle's x and y and the radius
	 * @return false when no ring is shown now (no control of the game, a menu, a cinematic)
	 */
	default boolean touchRing(final float[] out) {
		return false;
	}

	/**
	 * A finger on the console of the Hero Arena scheme, in screen pixels with y down: the press, and the moves and the
	 * lift of a finger whose press it took.
	 *
	 * @return whether the console takes the finger; one it does not take goes on to the gestures
	 */
	default boolean touchArenaHud(final PointerEvent.Action action, final int pointerId, final float screenX,
			final float screenY, final long timeMillis) {
		return false;
	}

	/**
	 * A finger on the round button that stands over an item on the ground, in screen pixels with y down: the press, and
	 * the moves and the lift of a finger whose press it took. The lift sends the hero that suits the item to pick it up.
	 *
	 * @return whether a button takes the finger; one it does not take goes on to the gestures
	 */
	default boolean touchItemPickup(final PointerEvent.Action action, final int pointerId, final float screenX,
			final float screenY) {
		return false;
	}

	/**
	 * The stick of the Hero Arena scheme, given on every frame while a finger leans on it past its middle, and once
	 * more with held false when the finger lets go or comes back to the middle.
	 *
	 * @param right how far the finger leans to the right, -1 to 1
	 * @param up how far it leans up the screen, -1 to 1
	 */
	default void touchStick(final float right, final float up, final boolean held) {
	}

	/** A finger went down here, in screen pixels with y down, beside every button. */
	default void touchShown(final float screenX, final float screenY, final float radius) {
	}

	/** Whether the camera has left the player's hero, so that the ring offers the way back. */
	default boolean touchCameraAwayFromHero() {
		return false;
	}

	/**
	 * A tap on the ring: brings the camera back to the player's hero in a short glide, to follow it from then on
	 * unless another unit is selected for the stick; the selection stays as it is.
	 */
	default void touchCenterOnHero() {
	}

	/**
	 * Clears the selection, for a hold released on open ground in the Smart scheme, where every tap on the ground is an
	 * order.
	 *
	 * @return false when nothing was selected or selecting is off
	 */
	default boolean touchClearSelection() {
		return false;
	}

	/**
	 * Selects the player's hero of the Hero Arena scheme alone, for an order a tap gives it.
	 *
	 * @return false when the player has no living hero to select, or selecting is off
	 */
	default boolean touchSelectArenaHero() {
		return false;
	}

	/** The hero of the Hero Arena bar under the point, in screen pixels, or -1; a finger there gives no order. */
	default int touchArenaSlotAt(final int screenX, final int screenY) {
		return -1;
	}

	/** A finger rests on the bar's hero (its tip shows meanwhile), or -1 when it has left. */
	default void touchArenaHold(final int slot) {
	}

	/** A short tap on the bar's hero: its own hero acts as the hero button does. */
	default void touchArenaTap(final int slot) {
	}

	/**
	 * @param out the minimap's left, top, right and bottom in screen pixels with y down
	 * @return whether a minimap takes presses now
	 */
	default boolean touchMinimapBox(final float[] out) {
		return false;
	}
}
