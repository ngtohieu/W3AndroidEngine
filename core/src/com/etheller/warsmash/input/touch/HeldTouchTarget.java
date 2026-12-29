package com.etheller.warsmash.input.touch;

import java.util.function.Consumer;

/**
 * The touch target of a game whose simulation may make its steps on a thread of its own. What changes the selection or
 * gives it orders runs inside the hold, while no step runs. What is asked on every touch or on every pointer move goes
 * straight through: the game answers it from the interface, the camera and the frame on screen, and holds the
 * simulation itself for the few answers only a unit can give.
 */
public final class HeldTouchTarget implements TouchTarget {
	private final TouchTarget game;
	private final Consumer<Runnable> hold;

	/**
	 * @param hold runs the action while the simulation makes no step; it may be entered again from inside the action
	 */
	public HeldTouchTarget(final TouchTarget game, final Consumer<Runnable> hold) {
		this.game = game;
		this.hold = hold;
	}

	@Override
	public PointKind pointKindAt(final int screenX, final int screenY) {
		return this.game.pointKindAt(screenX, screenY);
	}

	@Override
	public int selectionRoles() {
		return this.game.selectionRoles();
	}

	@Override
	public boolean isOwnOrderTargetAt(final int screenX, final int screenY) {
		return this.game.isOwnOrderTargetAt(screenX, screenY);
	}

	@Override
	public Object followTargetAt(final int screenX, final int screenY) {
		return this.game.followTargetAt(screenX, screenY);
	}

	@Override
	public boolean isWayGateAt(final int screenX, final int screenY) {
		return this.game.isWayGateAt(screenX, screenY);
	}

	@Override
	public void selectControlGroupSlot(final int slot) {
		this.hold.accept(() -> this.game.selectControlGroupSlot(slot));
	}

	@Override
	public void assignControlGroupSlot(final int slot, final boolean add) {
		this.hold.accept(() -> this.game.assignControlGroupSlot(slot, add));
	}

	@Override
	public void dragControlGroupSlot(final int slot, final int screenX, final int screenY, final boolean drop) {
		this.hold.accept(() -> this.game.dragControlGroupSlot(slot, screenX, screenY, drop));
	}

	@Override
	public boolean hasOrderableSelection() {
		return this.game.hasOrderableSelection();
	}

	@Override
	public boolean isOverClickableUi(final int screenX, final int screenY) {
		return this.game.isOverClickableUi(screenX, screenY);
	}

	@Override
	public boolean isOverInventorySlot(final int screenX, final int screenY) {
		return this.game.isOverInventorySlot(screenX, screenY);
	}

	@Override
	public int inventorySlotAt(final int screenX, final int screenY) {
		return this.game.inventorySlotAt(screenX, screenY);
	}

	@Override
	public boolean isCarryingItem() {
		return this.game.isCarryingItem();
	}

	@Override
	public void cancelCarriedItem() {
		this.game.cancelCarriedItem();
	}

	@Override
	public boolean isOverInterface(final int screenX, final int screenY) {
		return this.game.isOverInterface(screenX, screenY);
	}

	@Override
	public Object touchedButtonAt(final int screenX, final int screenY) {
		return this.game.touchedButtonAt(screenX, screenY);
	}

	@Override
	public boolean isOverAutocastButton(final int screenX, final int screenY) {
		return this.game.isOverAutocastButton(screenX, screenY);
	}

	@Override
	public boolean isOverAmountField(final int screenX, final int screenY) {
		return this.game.isOverAmountField(screenX, screenY);
	}

	@Override
	public boolean hasActiveCommand() {
		return this.game.hasActiveCommand();
	}

	@Override
	public boolean isPlacingBuilding() {
		return this.game.isPlacingBuilding();
	}

	@Override
	public boolean screenToWorld(final int screenX, final int screenY, final float[] out) {
		return this.game.screenToWorld(screenX, screenY, out);
	}

	@Override
	public void worldToScreen(final float[] world, final float[] out) {
		this.game.worldToScreen(world, out);
	}

	@Override
	public int touchOverlaySlotAt(final int screenX, final int screenY) {
		return this.game.touchOverlaySlotAt(screenX, screenY);
	}

	@Override
	public void cancelPointerDrag() {
		this.game.cancelPointerDrag();
	}

	@Override
	public void endTouchHover() {
		this.game.endTouchHover();
	}

	@Override
	public boolean skipCinematic() {
		return this.game.skipCinematic();
	}

	@Override
	public boolean touchScrollBounds(final float[] out) {
		return this.game.touchScrollBounds(out);
	}

	@Override
	public void touchScroll(final float right, final float up) {
		this.game.touchScroll(right, up);
	}

	@Override
	public void touchStick(final float right, final float up, final boolean held) {
		// The stick is asked on every frame while it is held; it works from the frame's copy and holds the
		// simulation itself for the rare things that read units.
		this.game.touchStick(right, up, held);
	}

	@Override
	public boolean touchRing(final float[] out) {
		return this.game.touchRing(out);
	}

	@Override
	public boolean touchMinimapBox(final float[] out) {
		return this.game.touchMinimapBox(out);
	}

	@Override
	public boolean touchCameraAwayFromHero() {
		return this.game.touchCameraAwayFromHero();
	}

	@Override
	public void touchCenterOnHero() {
		this.game.touchCenterOnHero();
	}

	@Override
	public int touchArenaSlotAt(final int screenX, final int screenY) {
		return this.game.touchArenaSlotAt(screenX, screenY);
	}

	@Override
	public void touchShown(final float screenX, final float screenY, final float radius) {
		this.game.touchShown(screenX, screenY, radius);
	}

	@Override
	public void touchArenaHold(final int slot) {
		this.game.touchArenaHold(slot);
	}

	@Override
	public boolean touchClearSelection() {
		final boolean[] cleared = new boolean[1];
		this.hold.accept(() -> cleared[0] = this.game.touchClearSelection());
		return cleared[0];
	}

	@Override
	public boolean touchSelectArenaHero() {
		final boolean[] selected = new boolean[1];
		this.hold.accept(() -> selected[0] = this.game.touchSelectArenaHero());
		return selected[0];
	}

	@Override
	public void touchArenaTap(final int slot) {
		this.hold.accept(() -> this.game.touchArenaTap(slot));
	}

	@Override
	public boolean touchArenaHud(final PointerEvent.Action action, final int pointerId, final float screenX,
			final float screenY, final long timeMillis) {
		return this.game.touchArenaHud(action, pointerId, screenX, screenY, timeMillis);
	}

	@Override
	public boolean touchItemPickup(final PointerEvent.Action action, final int pointerId, final float screenX,
			final float screenY) {
		return this.game.touchItemPickup(action, pointerId, screenX, screenY);
	}
}
