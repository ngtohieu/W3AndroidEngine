package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.ItemPickupChooser;

/**
 * The items on the ground that one of the local player's units can take, for the pick-up buttons over them, and the
 * units near these items. Writer: the simulation thread, with the frame. Reader: the render thread.
 */
public final class ItemPickupModel {
	/** Units this close to an item (map units) keep their bars clear of its button. */
	public static final float UNIT_NEAR = 500f;

	/** Changes with every new look at the game. */
	public int version;
	public int itemCount;
	public int[] itemHandle = new int[16];
	public int[] itemSerial = new int[16];
	public War3ID[] itemType = new War3ID[16];
	/** The name a script gave the item, or null where it has that of its type. */
	public String[] itemName = new String[16];
	/** x, y and fly height of each item. */
	public float[] itemPlace = new float[48];
	public int unitCount;
	/** x, y and fly height of each living unit near one of the items. */
	public float[] unitPlace = new float[48];
	/** Squares of {@link #UNIT_NEAR} at and around the items, a bit each: most units are ruled out by one look. */
	private final long[] nearSquares = new long[64];

	public void clear() {
		this.version = 0;
		this.itemCount = 0;
		this.unitCount = 0;
	}

	public void copyFrom(final ItemPickupModel other) {
		this.version = other.version;
		reserveItems(other.itemCount);
		this.itemCount = other.itemCount;
		System.arraycopy(other.itemHandle, 0, this.itemHandle, 0, this.itemCount);
		System.arraycopy(other.itemSerial, 0, this.itemSerial, 0, this.itemCount);
		System.arraycopy(other.itemType, 0, this.itemType, 0, this.itemCount);
		System.arraycopy(other.itemName, 0, this.itemName, 0, this.itemCount);
		System.arraycopy(other.itemPlace, 0, this.itemPlace, 0, this.itemCount * 3);
		reserveUnits(other.unitCount);
		this.unitCount = other.unitCount;
		System.arraycopy(other.unitPlace, 0, this.unitPlace, 0, this.unitCount * 3);
	}

	private void reserveItems(final int count) {
		if (count > this.itemHandle.length) {
			final int capacity = Math.max(count, this.itemHandle.length * 2);
			this.itemHandle = Arrays.copyOf(this.itemHandle, capacity);
			this.itemSerial = Arrays.copyOf(this.itemSerial, capacity);
			this.itemType = Arrays.copyOf(this.itemType, capacity);
			this.itemName = Arrays.copyOf(this.itemName, capacity);
			this.itemPlace = Arrays.copyOf(this.itemPlace, capacity * 3);
		}
	}

	private void reserveUnits(final int count) {
		if ((count * 3) > this.unitPlace.length) {
			this.unitPlace = Arrays.copyOf(this.unitPlace, Math.max(count * 3, this.unitPlace.length * 2));
		}
	}

	/** Looks at the game anew; only reads it. */
	void write(final CSimulation game, final int playerIndex, final List<CUnit> takers) {
		this.version++;
		this.itemCount = 0;
		this.unitCount = 0;
		takers.clear();
		addLivingTakers(game, playerIndex, takers);
		if (takers.isEmpty()) {
			return;
		}
		final CPlayerFogOfWar fog = game.getPlayer(playerIndex).getFogOfWar();
		for (final CItem item : game.getItems()) {
			if (item.isHidden() || item.isDead() || item.isRemoved() || (item.getContainedUnit() != null)
					|| (item.getContainedInventory() != null)
					|| !fog.isVisible(game, game.getPathingGrid(), item.getX(), item.getY())
					|| !anyoneCanTake(game, takers, playerIndex, item)) {
				continue;
			}
			reserveItems(this.itemCount + 1);
			final int at = this.itemCount++;
			this.itemHandle[at] = item.getHandleId();
			this.itemSerial[at] = item.getCreationSerial();
			this.itemType[at] = item.getTypeId();
			this.itemName[at] = item.getNameOverride();
			this.itemPlace[at * 3] = item.getX();
			this.itemPlace[(at * 3) + 1] = item.getY();
			this.itemPlace[(at * 3) + 2] = item.getFlyHeight();
		}
		takers.clear();
		if (this.itemCount == 0) {
			return;
		}
		markNearSquares();
		for (final CUnit unit : game.getUnits()) {
			if (unit.isDead() || unit.isHidden() || !isNearItem(unit.getX(), unit.getY())) {
				continue;
			}
			reserveUnits(this.unitCount + 1);
			final int at = this.unitCount++ * 3;
			this.unitPlace[at] = unit.getX();
			this.unitPlace[at + 1] = unit.getY();
			this.unitPlace[at + 2] = unit.getFlyHeight();
		}
	}

	private static int square(final float at) {
		return (int) Math.floor(at / UNIT_NEAR);
	}

	private void markNearSquares() {
		Arrays.fill(this.nearSquares, 0L);
		for (int i = 0; i < this.itemCount; i++) {
			final int column = square(this.itemPlace[i * 3]);
			final int row = square(this.itemPlace[(i * 3) + 1]);
			final long columns = (1L << (column - 1)) | (1L << column) | (1L << (column + 1));
			this.nearSquares[(row - 1) & 63] |= columns;
			this.nearSquares[row & 63] |= columns;
			this.nearSquares[(row + 1) & 63] |= columns;
		}
	}

	private boolean isNearItem(final float x, final float y) {
		if ((this.nearSquares[square(y) & 63] & (1L << square(x))) == 0) {
			return false;
		}
		for (int i = 0; i < this.itemCount; i++) {
			final float dx = x - this.itemPlace[i * 3];
			final float dy = y - this.itemPlace[(i * 3) + 1];
			if (((dx * dx) + (dy * dy)) < (UNIT_NEAR * UNIT_NEAR)) {
				return true;
			}
		}
		return false;
	}

	/** Adds the player's living heroes, then the player's other living units that carry an inventory. */
	public static void addLivingTakers(final CSimulation game, final int playerIndex, final List<CUnit> out) {
		final CPlayer player = game.getPlayer(playerIndex);
		for (final CUnit hero : player.getHeroes()) {
			if (!hero.isDead() && !hero.isHidden() && !hero.isIllusion()) {
				out.add(hero);
			}
		}
		for (final CUnit unit : game.getUnits()) {
			if ((unit.getPlayerIndex() == playerIndex) && !unit.isHero() && (unit.getInventoryData() != null)
					&& !unit.isBuilding() && !unit.isDead() && !unit.isHidden() && !unit.isIllusion()) {
				out.add(unit);
			}
		}
	}

	private static boolean anyoneCanTake(final CSimulation game, final List<CUnit> takers, final int playerIndex,
			final CItem item) {
		for (int i = 0; i < takers.size(); i++) {
			if (ItemPickupChooser.takingInventory(game, takers.get(i), playerIndex, item) != null) {
				return true;
			}
		}
		return false;
	}
}
