package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

public class PathingGrid implements SavedAddedFields {
	public static final ArgbImage BLANK_PATHING = new ArgbImage(1, 1, new int[1]);
	private static final Map<String, MovementType> movetpToMovementType = new HashMap<>();
	static {
		for (final MovementType movementType : MovementType.values()) {
			if (!movementType.typeKey.isEmpty()) {
				movetpToMovementType.put(movementType.typeKey, movementType);
			}
		}
	}

	private final short[] pathingGrid;
	private final byte[] dynamicPathingOverlay; // for buildings and trees; their flags fit in a byte
	private final int[] pathingGridSizes;
	private final float[] centerOffset;
	private final Set<RemovablePathingMapInstance> dynamicPathingInstances;
	/**
	 * Tells an older save apart, whose overlay may still have cells of instances that were taken out. Now the overlay is
	 * that of the instances in the grid at any time: were it brought up to date by the next question, a search under way
	 * would depend on whether one player's screen asked something in between.
	 */
	private boolean clearedAtRemoval = true;
	private static final int BLOCK_SHIFT = 3;
	/** Empty since {@link #blockInstances} replaced it; kept as saves have it. */
	private final Map<Long, List<RemovablePathingMapInstance>> instanceBlocks = new HashMap<>();
	/**
	 * The instances by the blocks of cells they reach, to find those near a removed one without going through all: row by
	 * row, null for a block without any, with nulls after a block's last instance.
	 */
	private final RemovablePathingMapInstance[][] blockInstances;
	private int refreshStamp;

	private int blockColumns() {
		return blocks(this.pathingGridSizes[0]);
	}

	private static int blocks(final int cells) {
		return ((cells - 1) >> BLOCK_SHIFT) + 1;
	}

	private int blockIndex(final int blockX, final int blockY) {
		return (blockY * blockColumns()) + blockX;
	}

	private void indexInstance(final RemovablePathingMapInstance instance) {
		final int[] cells = instance.cells();
		if ((cells[2] < 0) || (cells[3] < 0) || (cells[0] >= this.pathingGridSizes[0])
				|| (cells[1] >= this.pathingGridSizes[1])) {
			return;
		}
		final int maxBlockX = Math.min(cells[2] >> BLOCK_SHIFT, blockColumns() - 1);
		final int maxBlockY = Math.min(cells[3] >> BLOCK_SHIFT, blocks(this.pathingGridSizes[1]) - 1);
		for (int by = Math.max(cells[1], 0) >> BLOCK_SHIFT; by <= maxBlockY; by++) {
			for (int bx = Math.max(cells[0], 0) >> BLOCK_SHIFT; bx <= maxBlockX; bx++) {
				final int block = blockIndex(bx, by);
				this.blockInstances[block] = with(this.blockInstances[block], instance);
			}
		}
	}

	private static RemovablePathingMapInstance[] with(final RemovablePathingMapInstance[] inBlock,
			final RemovablePathingMapInstance instance) {
		if (inBlock == null) {
			return new RemovablePathingMapInstance[] { instance };
		}
		int count = inBlock.length;
		while ((count > 0) && (inBlock[count - 1] == null)) {
			count--;
		}
		final RemovablePathingMapInstance[] grown = (count < inBlock.length) ? inBlock
				: Arrays.copyOf(inBlock, count * 2);
		grown[count] = instance;
		return grown;
	}

	private static RemovablePathingMapInstance[] without(final RemovablePathingMapInstance[] inBlock,
			final RemovablePathingMapInstance instance) {
		if (inBlock == null) {
			return null;
		}
		for (int i = 0; i < inBlock.length; i++) {
			if (inBlock[i] == instance) {
				System.arraycopy(inBlock, i + 1, inBlock, i, inBlock.length - i - 1);
				inBlock[inBlock.length - 1] = null;
				break;
			}
		}
		return (inBlock[0] == null) ? null : inBlock;
	}

	private int overlayVersion;
	/**
	 * The pathing cells each recent change of the overlay touched, newest last in a ring, each with the version the
	 * change ended on; a reader that knows the version it last saw takes the cells changed since
	 * ({@link #collectOverlayChanges}). A change that touches no cell of the grid is not listed.
	 */
	private static final int CHANGE_LOG = 256;
	private final int[] changeVersions = new int[CHANGE_LOG];
	private final int[] changeCells = new int[CHANGE_LOG * 4];
	private int changesLogged;
	private int changesDroppedVersion = Integer.MIN_VALUE;
	public static final short SCRIPT_PEON_BLOCKED = 1;
	public static final short SCRIPT_PEON_OPEN = 2;
	public static final short SCRIPT_AMPHIBIOUS_BLOCKED = 4;
	public static final short SCRIPT_AMPHIBIOUS_OPEN = 8;
	/** Allocated by the first script change of peon harvest or amphibious pathing; parallel to the grid. */
	private short[] scriptFlags;
	/** How many cells of {@link #scriptFlags} have a peon harvest flag set; zero lets a scripted-terrain query return at once. */
	private int scriptedCells;
	/**
	 * The box around every cell that has had a peon harvest flag; a scripted-terrain query of a point away from it
	 * (as most of a path search's queries are) returns without reading the flags around the point.
	 */
	private int scriptedMinX = Integer.MAX_VALUE;
	private int scriptedMinY = Integer.MAX_VALUE;
	private int scriptedMaxX = Integer.MIN_VALUE;
	private int scriptedMaxY = Integer.MIN_VALUE;

	public PathingGrid(final War3MapWpm terrainPathing, final float[] centerOffset) {
		this.centerOffset = centerOffset;
		this.pathingGrid = terrainPathing.getPathing();
		this.pathingGridSizes = terrainPathing.getSize();
		this.dynamicPathingOverlay = new byte[this.pathingGrid.length];
		this.dynamicPathingInstances = new LinkedHashSet<>();
		this.blockInstances = new RemovablePathingMapInstance[blocks(this.pathingGridSizes[0])
				* blocks(this.pathingGridSizes[1])][];
	}

	/**
	 * The loading game's grid is read in place: the overlay and the instances come from the save, while a field the save
	 * lacks keeps what the new game made of it, which describes the new game's instances. What is worked out from the
	 * instances is made again from the saved ones.
	 */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("clearedAtRemoval")) {
			Arrays.fill(this.dynamicPathingOverlay, (byte) 0);
			for (final RemovablePathingMapInstance instance : this.dynamicPathingInstances) {
				instance.layDown();
			}
		}
		if (fieldNames.contains("blockInstances")) {
			this.instanceBlocks.clear();
			Arrays.fill(this.blockInstances, null);
			for (final RemovablePathingMapInstance instance : this.dynamicPathingInstances) {
				indexInstance(instance);
			}
		}
		if (fieldNames.contains("overlayVersion")) {
			this.overlayVersion++;
		}
		if (fieldNames.contains("changeVersions") || fieldNames.contains("changeCells")
				|| fieldNames.contains("changesLogged") || fieldNames.contains("changesDroppedVersion")) {
			// The log is of the new game's changes to an overlay that is gone: nothing before the loaded version is known.
			this.changesLogged = 0;
			this.changesDroppedVersion = this.overlayVersion;
		}
		if (fieldNames.contains("scriptFlags")) {
			this.scriptFlags = null;
			this.scriptedCells = 0;
		}
		else if (fieldNames.contains("scriptedCells") && (this.scriptFlags != null)) {
			int count = 0;
			for (final short flags : this.scriptFlags) {
				if ((flags & (SCRIPT_PEON_BLOCKED | SCRIPT_PEON_OPEN)) != 0) {
					count++;
				}
			}
			this.scriptedCells = count;
		}
		if (fieldNames.contains("scriptedMinX") || fieldNames.contains("scriptFlags")) {
			this.scriptedMinX = Integer.MAX_VALUE;
			this.scriptedMinY = Integer.MAX_VALUE;
			this.scriptedMaxX = Integer.MIN_VALUE;
			this.scriptedMaxY = Integer.MIN_VALUE;
			if (this.scriptFlags != null) {
				for (int index = 0; index < this.scriptFlags.length; index++) {
					if ((this.scriptFlags[index] & (SCRIPT_PEON_BLOCKED | SCRIPT_PEON_OPEN)) != 0) {
						includeScriptedCell(index % this.pathingGridSizes[0], index / this.pathingGridSizes[0]);
					}
				}
			}
		}
	}

	// this blit function is basically copied from HiveWE, maybe remember to mention
	// that in credits as well:
	// https://github.com/stijnherfst/HiveWE/blob/master/Base/PathingMap.cpp
	/**
	 * Whether a pixel of a pathing texture closes its cell to walking and swimming. Measured: an odd red value does, as
	 * an odd blue one closes the cell to building, while any green value but 0 closes it to flying. Full or empty
	 * colours make no difference; the soft ones of a compressed picture do.
	 */
	public static boolean textureBlocksWalking(final int rgb) {
		return (rgb & 0x010000) != 0;
	}

	private void blitPathingOverlayTexture(final float positionX, final float positionY, final int rotationInput,
			final ArgbImage pathingTextureTga, final boolean blocksVision, final boolean open, final int minX, final int minY, final int maxX,
			final int maxY) {
		final int rotation = (rotationInput + 450) % 360;
		final int divW = ((rotation % 180) != 0) ? pathingTextureTga.getHeight() : pathingTextureTga.getWidth();
		final int divH = ((rotation % 180) != 0) ? pathingTextureTga.getWidth() : pathingTextureTga.getHeight();
		// Width and height for centering change if rotation is not divisible by 180
		final int firstX = getCellX(positionX) - (divW / 2);
		final int firstY = getCellY(positionY) - (divH / 2);
		for (int j = 0; j < pathingTextureTga.getHeight(); j++) {
			for (int i = 0; i < pathingTextureTga.getWidth(); i++) {
				final int xx = firstX + turnedX(rotation, i, j, pathingTextureTga);
				final int yy = firstY + turnedY(rotation, i, j, pathingTextureTga);

				if ((xx < minX) || (xx > maxX) || (yy < minY) || (yy > maxY)) {
					continue;
				}

				final int rgb = pathingTextureTga.getRGB(i, pathingTextureTga.getHeight() - 1 - j);
				byte data = 0;
				if ((rgb & 0x01) != 0) {
					data |= PathingFlags.UNBUILDABLE;
				}
				if ((rgb & 0xFF00) != 0) {
					data |= PathingFlags.UNFLYABLE;
				}
				if (textureBlocksWalking(rgb)) {
					data |= PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE
							| (blocksVision ? PathingFlags.BLOCKVISION : 0);
				}
				if (open) {
					data &= PathingFlags.BLOCKVISION;
				}
				this.dynamicPathingOverlay[(yy * this.pathingGridSizes[0]) + xx] |= data;
			}
		}
	}

	private static int turnedX(final int rotation, final int i, final int j, final ArgbImage texture) {
		switch (rotation) {
		case 90:
			return texture.getHeight() - 1 - j;
		case 180:
			return texture.getWidth() - 1 - i;
		case 270:
			return j;
		default:
			return i;
		}
	}

	private static int turnedY(final int rotation, final int i, final int j, final ArgbImage texture) {
		switch (rotation) {
		case 90:
			return i;
		case 180:
			return texture.getHeight() - 1 - j;
		case 270:
			return texture.getWidth() - 1 - i;
		default:
			return j;
		}
	}

	/** Takes an instance out of the index and its cells out of the overlay, but for what the others there cover. */
	private void takeOut(final RemovablePathingMapInstance removed) {
		final int[] cells = removed.cells();
		final int minX = Math.max(cells[0], 0);
		final int minY = Math.max(cells[1], 0);
		final int maxX = Math.min(cells[2], this.pathingGridSizes[0] - 1);
		final int maxY = Math.min(cells[3], this.pathingGridSizes[1] - 1);
		if ((minX > maxX) || (minY > maxY)) {
			return;
		}
		for (int by = minY >> BLOCK_SHIFT; by <= (maxY >> BLOCK_SHIFT); by++) {
			for (int bx = minX >> BLOCK_SHIFT; bx <= (maxX >> BLOCK_SHIFT); bx++) {
				final int block = blockIndex(bx, by);
				this.blockInstances[block] = without(this.blockInstances[block], removed);
			}
		}
		layDownAnew(minX, minY, maxX, maxY);
	}

	/** The cells of a box inside the grid get what the instances of the index put there. */
	private void layDownAnew(final int minX, final int minY, final int maxX, final int maxY) {
		for (int y = minY; y <= maxY; y++) {
			final int row = y * this.pathingGridSizes[0];
			Arrays.fill(this.dynamicPathingOverlay, row + minX, row + maxX + 1, (byte) 0);
		}
		this.refreshStamp++;
		for (int by = minY >> BLOCK_SHIFT; by <= (maxY >> BLOCK_SHIFT); by++) {
			for (int bx = minX >> BLOCK_SHIFT; bx <= (maxX >> BLOCK_SHIFT); bx++) {
				final RemovablePathingMapInstance[] inBlock = this.blockInstances[blockIndex(bx, by)];
				if (inBlock == null) {
					continue;
				}
				for (int i = 0; (i < inBlock.length) && (inBlock[i] != null); i++) {
					final RemovablePathingMapInstance instance = inBlock[i];
					if (instance.stamp != this.refreshStamp) {
						instance.stamp = this.refreshStamp;
						if (instance.reaches(minX, minY, maxX, maxY)) {
							instance.layDown(minX, minY, maxX, maxY);
						}
					}
				}
			}
		}
	}

	/** The cells a texture of divW x divH cells centred on a position covers (see the blit), as a logged change. */
	private void logTextureChange(final float positionX, final float positionY, final int divW, final int divH) {
		final int minX = getCellX(positionX) - (divW / 2);
		final int minY = getCellY(positionY) - (divH / 2);
		logChange(this.overlayVersion, minX, minY, (minX + divW) - 1, (minY + divH) - 1);
	}

	private void logChange(final int version, final int minX, final int minY, final int maxX, final int maxY) {
		final int clippedMinX = Math.max(minX, 0);
		final int clippedMinY = Math.max(minY, 0);
		final int clippedMaxX = Math.min(maxX, this.pathingGridSizes[0] - 1);
		final int clippedMaxY = Math.min(maxY, this.pathingGridSizes[1] - 1);
		if ((clippedMinX > clippedMaxX) || (clippedMinY > clippedMaxY)) {
			return;
		}
		final int slot = this.changesLogged % CHANGE_LOG;
		if (this.changesLogged >= CHANGE_LOG) {
			this.changesDroppedVersion = Math.max(this.changesDroppedVersion, this.changeVersions[slot]);
		}
		this.changeVersions[slot] = version;
		this.changeCells[slot * 4] = clippedMinX;
		this.changeCells[(slot * 4) + 1] = clippedMinY;
		this.changeCells[(slot * 4) + 2] = clippedMaxX;
		this.changeCells[(slot * 4) + 3] = clippedMaxY;
		this.changesLogged++;
	}

	/**
	 * The cells (minX, minY, maxX, maxY of each, written to out) whose pathing the overlay or a terrain flag changed
	 * after the given version. Returns how many rectangles that is, or -1 when out holds too few of them or the log
	 * no longer reaches back to the version.
	 */
	public int collectOverlayChanges(final int sinceVersion, final int[] out) {
		// A reader ahead of the grid saw another overlay: a loaded game's, which is not the one it has kept up with.
		if ((sinceVersion < this.changesDroppedVersion) || (sinceVersion > this.overlayVersion)) {
			return -1;
		}
		int count = 0;
		final int oldest = this.changesLogged - Math.min(this.changesLogged, CHANGE_LOG);
		int first = this.changesLogged;
		// The versions only rise.
		while ((first > oldest) && (this.changeVersions[(first - 1) % CHANGE_LOG] > sinceVersion)) {
			first--;
		}
		for (int i = first; i < this.changesLogged; i++) {
			final int slot = i % CHANGE_LOG;
			if ((count * 4) >= out.length) {
				return -1;
			}
			System.arraycopy(this.changeCells, slot * 4, out, count * 4, 4);
			count++;
		}
		return count;
	}

	public boolean checkPathingTexture(final float positionX, final float positionY, final int rotationInput,
			ArgbImage pathingTextureTga, final EnumSet<CBuildingPathingType> preventPathingTypes,
			final EnumSet<CBuildingPathingType> requirePathingTypes, final CWorldCollision cWorldCollision,
			final CUnit unitToExcludeFromCollisionChecks) {
		return checkPathingTexture(positionX, positionY, rotationInput, pathingTextureTga, preventPathingTypes,
				requirePathingTypes, cWorldCollision, unitToExcludeFromCollisionChecks, null, -1, false);
	}

	/** Whether the cell of a footprint, counted from its south west corner, needs ground that fits the building. */
	public static boolean isMarkedCell(final ArgbImage footprint, final int column, final int row) {
		final int rgb = footprint.getRGB(column, footprint.getHeight() - 1 - row);
		return textureBlocksWalking(rgb) || ((rgb & 0x01) != 0);
	}

	/**
	 * With markedOnly the ground is asked for only under the cells that {@link #isMarkedCell} names, and none of the
	 * footprint may lie outside the map, as is right for a building. Without it what is outside does not count.
	 */
	public boolean checkPathingTexture(final float positionX, final float positionY, final int rotationInput,
			ArgbImage pathingTextureTga, final EnumSet<CBuildingPathingType> preventPathingTypes,
			final EnumSet<CBuildingPathingType> requirePathingTypes, final CWorldCollision cWorldCollision,
			final CUnit unitToExcludeFromCollisionChecks, final CSimulation simulation,
			final int ignoredControllerIndex, final boolean markedOnly) {
		if (pathingTextureTga == null) {
			pathingTextureTga = BLANK_PATHING;
		}
		final int rotation = (rotationInput + 450) % 360;
		final int divW = ((rotation % 180) != 0) ? pathingTextureTga.getHeight() : pathingTextureTga.getWidth();
		final int divH = ((rotation % 180) != 0) ? pathingTextureTga.getWidth() : pathingTextureTga.getHeight();
		short anyPathingTypesInRegion = 0;
		short pathingTypesFillingRegion = (short) 0xFFFF;
		for (int j = 0; j < pathingTextureTga.getHeight(); j++) {
			for (int i = 0; i < pathingTextureTga.getWidth(); i++) {
				int x = i;
				int y = j;

				switch (rotation) {
				case 90:
					x = pathingTextureTga.getHeight() - 1 - j;
					y = i;
					break;
				case 180:
					x = pathingTextureTga.getWidth() - 1 - i;
					y = pathingTextureTga.getHeight() - 1 - j;
					break;
				case 270:
					x = j;
					y = pathingTextureTga.getWidth() - 1 - i;
					break;
				}
				// Width and height for centering change if rotation is not divisible by 180
				final int xx = (getCellX(positionX) + x) - (divW / 2);
				final int yy = (getCellY(positionY) + y) - (divH / 2);

				if ((xx < 0) || (xx > (this.pathingGridSizes[0] - 1)) || (yy < 0)
						|| (yy > (this.pathingGridSizes[1] - 1))) {
					if (markedOnly) {
						return false;
					}
					continue;
				}

				if (markedOnly && !isMarkedCell(pathingTextureTga, i, j)) {
					continue;
				}
				final short cellPathing = getCellPathing(xx, yy);
				anyPathingTypesInRegion |= cellPathing;
				pathingTypesFillingRegion &= cellPathing;
			}
		}
		final float width = pathingTextureTga.getWidth() * 32f;
		final float height = pathingTextureTga.getHeight() * 32f;
		final float offsetX = ((pathingTextureTga.getWidth() % 2) == 1) ? 16f : 0f;
		final float offsetY = ((pathingTextureTga.getHeight() % 2) == 1) ? 16f : 0f;
		final Rectangle pathingMapRectangle = new Rectangle((positionX - (width / 2)) + offsetX,
				(positionY - (height / 2)) + offsetY, width, height);
		anyPathingTypesInRegion |= unitPlacementPathing(pathingMapRectangle, cWorldCollision,
				unitToExcludeFromCollisionChecks, simulation, ignoredControllerIndex);
		for (final CBuildingPathingType pathingType : preventPathingTypes) {
			if (PathingFlags.isPathingFlag(anyPathingTypesInRegion, pathingType)) {
				return false;
			}
		}
		for (final CBuildingPathingType pathingType : requirePathingTypes) {
			if (!PathingFlags.isPathingFlag(pathingTypesFillingRegion, pathingType)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The pathing flags that the units in the area add for a structure placed over it. Units that the player
	 * ignoredControllerIndex controls step aside and add none.
	 */
	public static short unitPlacementPathing(final Rectangle area, final CWorldCollision cWorldCollision,
			final CUnit unitToExclude, final CSimulation simulation, final int ignoredControllerIndex) {
		short pathing = 0;
		if (cWorldCollision.intersectsAnythingOtherThan(area, unitToExclude, null, MovementType.AMPHIBIOUS, true,
				simulation, ignoredControllerIndex)) {
			pathing |= PathingFlags.UNBUILDABLE | PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE;
		}
		if (cWorldCollision.intersectsAnythingOtherThan(area, unitToExclude, null, MovementType.FLOAT, true,
				simulation, ignoredControllerIndex)) {
			pathing |= PathingFlags.UNSWIMABLE;
		}
		if (cWorldCollision.intersectsAnythingOtherThan(area, unitToExclude, null, MovementType.FLY, true, simulation,
				ignoredControllerIndex)) {
			pathing |= PathingFlags.UNFLYABLE;
		}
		if (cWorldCollision.intersectsAnythingOtherThan(area, unitToExclude, null, MovementType.FOOT, true, simulation,
				ignoredControllerIndex)) {
			pathing |= PathingFlags.UNBUILDABLE | PathingFlags.UNWALKABLE;
		}
		return pathing;
	}

	public RemovablePathingMapInstance blitRemovablePathingOverlayTexture(final float positionX, final float positionY,
			final int rotationInput, final ArgbImage pathingTextureTga) {
		final RemovablePathingMapInstance removablePathingMapInstance = new RemovablePathingMapInstance(positionX,
				positionY, rotationInput, pathingTextureTga);
		removablePathingMapInstance.add();
		return removablePathingMapInstance;
	}

	public RemovablePathingMapInstance createRemovablePathingOverlayTexture(final float positionX,
			final float positionY, final int rotationInput, final ArgbImage pathingTextureTga) {
		return new RemovablePathingMapInstance(positionX, positionY, rotationInput, pathingTextureTga);
	}

	/** Changes whenever buildings or destructables add or remove pathing. */
	public int getOverlayVersion() {
		return this.overlayVersion;
	}

	public int getWidth() {
		return this.pathingGridSizes[0];
	}

	public int getHeight() {
		return this.pathingGridSizes[1];
	}

	public boolean contains(final float x, final float y) {
		final int cellX = getCellX(x);
		final int cellY = getCellY(y);
		return (cellX >= 0) && (cellY >= 0) && (cellX < this.pathingGridSizes[0]) && (cellY < this.pathingGridSizes[1]);
	}

	public short getPathing(final float x, final float y) {
		return getCellPathing(getCellX(x), getCellY(y));
	}

	public short getTerrainPathing(final float x, final float y) {
		return getCellPermanentPathing(getCellX(x), getCellY(y));
	}

	public int getCellX(final float x) {
		return floorCell((x - this.centerOffset[0]) / 32.0f);
	}

	/** Floor, so the cell column left of the map is -1 and not 0; equal to a plain cast for in-map positions. */
	private static int floorCell(final float userCellSpace) {
		return (userCellSpace < 0f) ? (int) Math.floor(userCellSpace) : (int) userCellSpace;
	}

	public int getCellY(final float y) {
		return floorCell((y - this.centerOffset[1]) / 32.0f);
	}

	public float getWorldX(final int cellX) {
		return (cellX * 32f) + this.centerOffset[0] + 16f;
	}

	public float getWorldY(final int cellY) {
		return (cellY * 32f) + this.centerOffset[1] + 16f;
	}

	public float getWorldXFromCorner(final int cornerX) {
		return (cornerX * 32f) + this.centerOffset[0];
	}

	public float getWorldYFromCorner(final int cornerY) {
		return (cornerY * 32f) + this.centerOffset[1];
	}

	public int getCornerX(final float x) {
		final float userCellSpaceX = ((x + 16f) - this.centerOffset[0]) / 32.0f;
		final int cellX = (int) userCellSpaceX;
		return cellX;
	}

	public int getCornerY(final float y) {
		final float userCellSpaceY = ((y + 16f) - this.centerOffset[1]) / 32.0f;
		final int cellY = (int) userCellSpaceY;
		return cellY;
	}

	/** What a cell outside the map reads as: the map boundary stops every kind of movement and building. */
	private static final short OUTSIDE_PATHING = PathingFlags.UNWALKABLE | PathingFlags.UNFLYABLE
			| PathingFlags.UNBUILDABLE | PathingFlags.UNSWIMABLE;

	public short getCellPathing(final int cellX, final int cellY) {
		if (!isCellInside(cellX, cellY)) {
			return OUTSIDE_PATHING;
		}
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		return (short) (this.pathingGrid[index] | this.dynamicPathingOverlay[index]);
	}

	/** getCellPathing for a cell the caller knows is inside the map. */
	public short getCellPathingInside(final int cellX, final int cellY) {
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		return (short) (this.pathingGrid[index] | this.dynamicPathingOverlay[index]);
	}

	/** The same by the cell's place in the grid, row after row. */
	public short getCellPathingInside(final int cell) {
		return (short) (this.pathingGrid[cell] | this.dynamicPathingOverlay[cell]);
	}

	private short getCellPermanentPathing(final int cellX, final int cellY) {
		if (!isCellInside(cellX, cellY)) {
			return OUTSIDE_PATHING;
		}
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		return (this.pathingGrid[index]);
	}

	public void setCellPathing(final int cellX, final int cellY, final short pathingValue) {
		if (!isCellInside(cellX, cellY)) {
			return;
		}
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		final short previous = this.pathingGrid[index];
		this.pathingGrid[index] = pathingValue;
		noteTerrainChange(cellX, cellY, previous ^ pathingValue);
	}

	/**
	 * Tells the readers of {@link #getOverlayVersion} that a terrain cell changed. Blight is not read by any movement,
	 * sight or reachability test, so a change of it alone keeps the version (and the caches built on it).
	 */
	private void noteTerrainChange(final int cellX, final int cellY, final int changedBits) {
		if ((changedBits & ~PathingFlags.BLIGHTED) == 0) {
			return;
		}
		this.overlayVersion++;
		logChange(this.overlayVersion, cellX, cellY, cellX, cellY);
	}

	public void setCellBlighted(final int cellX, final int cellY, final boolean blighted) {
		if (blighted) {
			setCellPathing(cellX, cellY, (short) (getCellPermanentPathing(cellX, cellY) | PathingFlags.BLIGHTED));
		}
		else {
			setCellPathing(cellX, cellY,
					(short) (getCellPermanentPathing(cellX, cellY) & (short) ~PathingFlags.BLIGHTED));
		}
	}

	/**
	 * SetTerrainPathable: one pathing cell of the map's own terrain gets a flag set or cleared. Peon harvest and
	 * amphibious pathing have no flag of their own in the map file, so scripts keep theirs beside the grid.
	 */
	public void setTerrainFlag(final float x, final float y, final short flag, final boolean set) {
		final int cellX = getCellX(x);
		final int cellY = getCellY(y);
		if (!isCellInside(cellX, cellY)) {
			return;
		}
		if ((flag == PathingFlags.UNWALKABLE) || (flag == PathingFlags.UNSWIMABLE)) {
			// Peon harvest and amphibious pathing keep what the map had when the cell's walking or swimming changes.
			final short scripted = getScriptFlags(x, y);
			final short pathing = this.pathingGrid[(cellY * this.pathingGridSizes[0]) + cellX];
			final boolean unwalkable = PathingFlags.isPathingFlag(pathing, PathingFlags.UNWALKABLE);
			if ((scripted & (SCRIPT_PEON_BLOCKED | SCRIPT_PEON_OPEN)) == 0) {
				setScriptFlag(x, y, SCRIPT_PEON_BLOCKED, SCRIPT_PEON_OPEN, unwalkable);
			}
			if ((scripted & (SCRIPT_AMPHIBIOUS_BLOCKED | SCRIPT_AMPHIBIOUS_OPEN)) == 0) {
				setScriptFlag(x, y, SCRIPT_AMPHIBIOUS_BLOCKED, SCRIPT_AMPHIBIOUS_OPEN,
						unwalkable && PathingFlags.isPathingFlag(pathing, PathingFlags.UNSWIMABLE));
			}
		}
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		final short previous = this.pathingGrid[index];
		this.pathingGrid[index] = (short) (set ? (previous | flag) : (previous & ~flag));
		noteTerrainChange(cellX, cellY, previous ^ this.pathingGrid[index]);
	}

	public void setScriptFlag(final float x, final float y, final short onFlag, final short offFlag,
			final boolean on) {
		final int cellX = getCellX(x);
		final int cellY = getCellY(y);
		if (!isCellInside(cellX, cellY)) {
			return;
		}
		if (this.scriptFlags == null) {
			this.scriptFlags = new short[this.pathingGrid.length];
		}
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		final short before = this.scriptFlags[index];
		final short after = (short) ((before & ~(onFlag | offFlag)) | (on ? onFlag : offFlag));
		this.scriptFlags[index] = after;
		final int peonMask = SCRIPT_PEON_BLOCKED | SCRIPT_PEON_OPEN;
		if ((before & peonMask) == 0) {
			if ((after & peonMask) != 0) {
				this.scriptedCells++;
				includeScriptedCell(cellX, cellY);
			}
		}
		else if ((after & peonMask) == 0) {
			this.scriptedCells--;
		}
	}

	private void includeScriptedCell(final int cellX, final int cellY) {
		this.scriptedMinX = Math.min(this.scriptedMinX, cellX);
		this.scriptedMinY = Math.min(this.scriptedMinY, cellY);
		this.scriptedMaxX = Math.max(this.scriptedMaxX, cellX);
		this.scriptedMaxY = Math.max(this.scriptedMaxY, cellY);
	}

	/** Whether a script has changed the walkability of a pathing cell within the given cells of a point. */
	public boolean isTerrainScripted(final float x, final float y, final int cells) {
		if ((this.scriptFlags == null) || (this.scriptedCells == 0)) {
			return false;
		}
		final int centerX = getCellX(x);
		final int centerY = getCellY(y);
		if (((centerX + cells) < this.scriptedMinX) || ((centerX - cells) > this.scriptedMaxX)
				|| ((centerY + cells) < this.scriptedMinY) || ((centerY - cells) > this.scriptedMaxY)) {
			return false;
		}
		for (int cellY = centerY - cells; cellY <= (centerY + cells); cellY++) {
			for (int cellX = centerX - cells; cellX <= (centerX + cells); cellX++) {
				if (isCellInside(cellX, cellY) && ((this.scriptFlags[(cellY * this.pathingGridSizes[0])
						+ cellX] & (SCRIPT_PEON_BLOCKED | SCRIPT_PEON_OPEN)) != 0)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether the box round every cell a script has changed the walkability of reaches into the given area. */
	public boolean isTerrainScriptedBetween(final float minX, final float minY, final float maxX, final float maxY) {
		if ((this.scriptFlags == null) || (this.scriptedCells == 0)) {
			return false;
		}
		return !((getCellX(maxX) < this.scriptedMinX) || (getCellX(minX) > this.scriptedMaxX)
				|| (getCellY(maxY) < this.scriptedMinY) || (getCellY(minY) > this.scriptedMaxY));
	}

	/** The peon harvest and amphibious flags scripts set on the cell, as {@link #SCRIPT_PEON_BLOCKED} and the like. */
	public short getScriptFlags(final float x, final float y) {
		final int cellX = getCellX(x);
		final int cellY = getCellY(y);
		if ((this.scriptFlags == null) || !isCellInside(cellX, cellY)) {
			return 0;
		}
		return this.scriptFlags[(cellY * this.pathingGridSizes[0]) + cellX];
	}

	private boolean isCellInside(final int cellX, final int cellY) {
		return (cellX >= 0) && (cellY >= 0) && (cellX < this.pathingGridSizes[0])
				&& (cellY < this.pathingGridSizes[1]);
	}

	public void setBlighted(final float x, final float y, final boolean blighted) {
		setCellBlighted(getCellX(x), getCellY(y), blighted);
	}

	public boolean isPathable(final float x, final float y, final PathingType pathingType) {
		return !PathingFlags.isPathingFlag(getPathing(x, y), pathingType.preventionFlag);
	}

	public boolean isPathable(final float x, final float y, final MovementType pathingType) {
		return pathingType.isPathable(getPathing(x, y));
	}

	/**
	 * Measured: a unit stands on a square of n x n pathing cells, n = floor(collision / 16) + 1 (collision 16 and 31:
	 * 2, 32: 3, 48: 4) and never more than 4, laid out from the cell that holds its position: that cell and (n - 1) / 2 cells toward +x and
	 * +y, n / 2 cells toward -x and -y. A Footman can stand right below or left of a wall, but keeps a cell above or
	 * right of it; with an odd n the square is centred on the cell.
	 */
	public static int getFootprintCells(final float collisionSize) {
		return collisionSize < 48f ? (int) (collisionSize / 16f) + 1 : 4;
	}

	/** The first (lowest) footprint column of a unit at x; see getFootprintCells. */
	public int getFootprintCellX(final float x, final int footprintCells) {
		return (int) Math.floor((x - this.centerOffset[0]) / 32.0f) - (footprintCells / 2);
	}

	public int getFootprintCellY(final float y, final int footprintCells) {
		return (int) Math.floor((y - this.centerOffset[1]) / 32.0f) - (footprintCells / 2);
	}

	/**
	 * The middle of the footprint of a unit at x: the lower left corner of its cell for an even number of cells, the
	 * cell centre for an odd one.
	 */
	public float getFootprintCenterX(final float x, final float collisionSize) {
		final int cells = getFootprintCells(collisionSize);
		return (getFootprintCellX(x, cells) * 32f) + this.centerOffset[0] + (cells * 16f);
	}

	public float getFootprintCenterY(final float y, final float collisionSize) {
		final int cells = getFootprintCells(collisionSize);
		return (getFootprintCellY(y, cells) * 32f) + this.centerOffset[1] + (cells * 16f);
	}

	/**
	 * What isPathable answers for the middle of each cell of a square of size x size cells from the given one on, row by
	 * row, for all of them at once: the ground is read once, not once for every place whose footprint covers it.
	 */
	public void findPathableCells(final int firstCellX, final int firstCellY, final int size,
			final MovementType pathingType, final float collisionSize, final boolean[] pathable) {
		final int cells = getFootprintCells(collisionSize);
		final int half = cells / 2;
		final int width = this.pathingGridSizes[0];
		final int height = this.pathingGridSizes[1];
		final int flags = pathingType.blockingFlags;
		final boolean blockedOnlyByAll = pathingType.blockedOnlyByAll;
		final short[] terrain = this.pathingGrid;
		final byte[] overlay = this.dynamicPathingOverlay;
		// For each column of the square the last row in which the footprint would be blocked there.
		final int[] blockedRow = new int[size];
		Arrays.fill(blockedRow, -cells);
		for (int y = 1 - cells; y < size; y++) {
			final int cellY = ((firstCellY + y + cells) - 1) - half;
			final boolean rowInside = (cellY >= 0) && (cellY < height);
			int blockedColumn = -cells;
			for (int x = 1 - cells; x < size; x++) {
				final int cellX = ((firstCellX + x + cells) - 1) - half;
				boolean open = false;
				if (rowInside && (cellX >= 0) && (cellX < width)) {
					final int index = (cellY * width) + cellX;
					final int blocking = (terrain[index] | overlay[index]) & flags;
					open = blockedOnlyByAll ? blocking != flags : blocking == 0;
				}
				if (!open) {
					blockedColumn = x;
				}
				if (x >= 0) {
					if ((x - blockedColumn) < cells) {
						blockedRow[x] = y;
					}
					if (y >= 0) {
						pathable[(y * size) + x] = (y - blockedRow[x]) >= cells;
					}
				}
			}
		}
	}

	public boolean isPathable(final float unitX, final float unitY, final MovementType pathingType,
			final float collisionSize) {
		if (collisionSize == 0f) {
			if (!contains(unitX, unitY)) {
				return false;
			}
			return pathingType.isPathable(getPathing(unitX, unitY));
		}
		final int cells = getFootprintCells(collisionSize);
		return isFootprintPathable(getFootprintCellX(unitX, cells), getFootprintCellY(unitY, cells), cells, pathingType);
	}

	/** isPathable for a unit that stands on a square of cells, given by its first column and row. */
	public boolean isFootprintPathable(final int firstX, final int firstY, final int cells,
			final MovementType pathingType) {
		if ((firstX < 0) || (firstY < 0) || (firstX > (this.pathingGridSizes[0] - cells))
				|| (firstY > (this.pathingGridSizes[1] - cells))) {
			return false;
		}
		// The footprint is inside the map, as checked above.
		final short[] terrain = this.pathingGrid;
		final byte[] overlay = this.dynamicPathingOverlay;
		final int width = this.pathingGridSizes[0];
		final int flags = pathingType.blockingFlags;
		final int lastY = firstY + cells;
		if (pathingType.blockedOnlyByAll) {
			for (int cellY = firstY; cellY < lastY; cellY++) {
				int index = (cellY * width) + firstX;
				for (int cellX = 0; cellX < cells; cellX++, index++) {
					if (((terrain[index] | overlay[index]) & flags) == flags) {
						return false;
					}
				}
			}
			return true;
		}
		// Every flag is below bit 8, so what a byte of the overlay carries above them does not matter.
		for (int cellY = firstY; cellY < lastY; cellY++) {
			final int rowStart = (cellY * width) + firstX;
			int blocking = 0;
			for (int index = rowStart; index < (rowStart + cells); index++) {
				blocking |= terrain[index] | overlay[index];
			}
			if ((blocking & flags) != 0) {
				return false;
			}
		}
		return true;
	}

	/**
	 * A step from a point where the unit already overlaps unwalkable cells (1.29 places a unit at the centre of a
	 * cell whose corner fits, so a wide unit can stand partly in trees) is allowed when it overlaps no cell it did not
	 * already overlap; otherwise such a unit could never walk out.
	 */
	public boolean isPathableFrom(final float fromX, final float fromY, final float unitX, final float unitY,
			final MovementType pathingType, final float collisionSize) {
		if (isPathable(unitX, unitY, pathingType, collisionSize)) {
			return true;
		}
		if ((collisionSize == 0f) || isPathable(fromX, fromY, pathingType, collisionSize)) {
			return false;
		}
		final int cells = getFootprintCells(collisionSize);
		final int firstX = getFootprintCellX(unitX, cells);
		final int firstY = getFootprintCellY(unitY, cells);
		if ((firstX < 0) || (firstY < 0) || (firstX > (this.pathingGridSizes[0] - cells))
				|| (firstY > (this.pathingGridSizes[1] - cells))) {
			return false;
		}
		final int fromFirstX = getFootprintCellX(fromX, cells);
		final int fromFirstY = getFootprintCellY(fromY, cells);
		for (int cellY = firstY; cellY < (firstY + cells); cellY++) {
			for (int cellX = firstX; cellX < (firstX + cells); cellX++) {
				if (!pathingType.isPathable(getCellPathing(cellX, cellY))
						&& ((cellX < fromFirstX) || (cellX >= (fromFirstX + cells)) || (cellY < fromFirstY)
								|| (cellY >= (fromFirstY + cells)))) {
					return false;
				}
			}
		}
		return true;
	}

	/** For each cell, row after row, the flags set there that the movement type looks at. */
	public byte[] getMovementCells(final MovementType pathingType) {
		final byte[] cells = new byte[this.pathingGrid.length];
		for (int i = 0; i < cells.length; i++) {
			cells[i] = (byte) ((this.pathingGrid[i] | this.dynamicPathingOverlay[i]) & pathingType.blockingFlags);
		}
		return cells;
	}

	public boolean isCellPathable(final int x, final int y, final MovementType pathingType, final float collisionSize) {
		return isPathable(getWorldX(x), getWorldY(y), pathingType, collisionSize);
	}

	public boolean isCellPathable(final int x, final int y, final MovementType pathingType) {
		return pathingType.isPathable(getCellPathing(x, y));
	}

	public static boolean isPathingFlag(final short pathingValue, final PathingType pathingType) {
		return !PathingFlags.isPathingFlag(pathingValue, pathingType.preventionFlag);
	}

	// movetp referring to the unit data field of the same name
	public static MovementType getMovementType(final String movetp) {
		return movetpToMovementType.get(movetp);
	}

	public int getFogOfWarIndexX(final float x) {
		// A fog cell spans the tile between two terrain corners (measured on 1.29), like the terrain height lookups.
		final float userCellSpaceX = (x - this.centerOffset[0]) / (32f * CPlayerFogOfWar.PATHING_RATIO);
		final int cellX = (int) userCellSpaceX;
		return cellX;
	}

	public int getFogOfWarIndexY(final float y) {
		final float userCellSpaceY = (y - this.centerOffset[1]) / (32f * CPlayerFogOfWar.PATHING_RATIO);
		final int cellY = (int) userCellSpaceY;
		return cellY;
	}

	public static int getFogOfWarDistance(final float d) {
		return getFogOfWarDistance(d, false);
	}

	public static int getFogOfWarDistance(final float d, boolean roundUp) {
		final float userCellSpace = ((d + (16f * CPlayerFogOfWar.PATHING_RATIO)))
				/ (32f * CPlayerFogOfWar.PATHING_RATIO);
		if (roundUp) {
			return (int) (Math.ceil(userCellSpace) + 0.1);
		}
		else {
			return (int) userCellSpace;
		}
	}

	public boolean isCellBlockVision(final int cellX, final int cellY) {
		if (!isCellInside(cellX, cellY)) {
			return true;
		}
		final int index = (cellY * this.pathingGridSizes[0]) + cellX;
		return PathingFlags.isPathingFlag(this.dynamicPathingOverlay[index], PathingFlags.BLOCKVISION);
	}

	/** How many cliff levels the highest sight blocker on a cell of the fog of war raises it by, 0 for none. */
	public int getOccluderLevels(final int fogX, final int fogY) {
		return getOccluderLevels(fogX, fogY, null);
	}

	/** The same without one of the sight blockers. */
	public int getOccluderLevels(final int fogX, final int fogY, final RemovablePathingMapInstance without) {
		final int minX = fogX * CPlayerFogOfWar.PATHING_RATIO;
		final int minY = fogY * CPlayerFogOfWar.PATHING_RATIO;
		final int maxX = minX + CPlayerFogOfWar.PATHING_RATIO - 1;
		final int maxY = minY + CPlayerFogOfWar.PATHING_RATIO - 1;
		int levels = 0;
		// A cell of the fog of war lies within one block.
		final RemovablePathingMapInstance[] inBlock = this.blockInstances[blockIndex(minX >> BLOCK_SHIFT,
				minY >> BLOCK_SHIFT)];
		if (inBlock != null) {
			for (int i = 0; (i < inBlock.length) && (inBlock[i] != null); i++) {
				final RemovablePathingMapInstance instance = inBlock[i];
				if ((instance != without) && (instance.occluderLevels > levels) && instance.standsOn(minX, minY, maxX, maxY)) {
					levels = instance.occluderLevels;
				}
			}
		}
		return levels;
	}

	/**
	 * The same for every cell of the fog of war at once, in rows of the given length: raises the levels to those of the
	 * highest sight blocker on each.
	 */
	public void collectOccluderLevels(final byte[] levels, final int columns) {
		for (final RemovablePathingMapInstance instance : this.dynamicPathingInstances) {
			if (instance.occluderLevels > 0) {
				instance.collectOccluderLevels(levels, columns);
			}
		}
	}

	public boolean isBlockVision(final float x, final float y) {
		return isCellBlockVision(getCellX(x), getCellY(y));
	}

	public static final class PathingFlags {
		public static final short UNWALKABLE = 0x2;
		public static final short UNFLYABLE = 0x4;
		public static final short UNBUILDABLE = 0x8;
		public static final short BLOCKVISION = 0x10;
		public static final short BLIGHTED = 0x20;
		public static final short UNSWIMABLE = 0x40; // PROBABLY, didn't confirm this flag value is accurate
		public static final short BOUDNARY = 0xF0;

		public static boolean isPathingFlag(final short pathingValue, final int flag) {
			return (pathingValue & flag) != 0;
		}

		public static boolean isPathingFlag(final short pathingValue, final CBuildingPathingType pathingType) {
			switch (pathingType) {
			case BLIGHTED:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.BLIGHTED);
			case UNAMPH:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.UNWALKABLE)
						&& PathingFlags.isPathingFlag(pathingValue, PathingFlags.UNSWIMABLE);
			case UNBUILDABLE:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.UNBUILDABLE);
			case UNFLOAT:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.UNSWIMABLE);
			case UNFLYABLE:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.UNFLYABLE);
			case UNWALKABLE:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.UNWALKABLE);
			case BLOCKVISION:
				return PathingFlags.isPathingFlag(pathingValue, PathingFlags.BLOCKVISION);
			default:
				return false;
			}
		}

		private PathingFlags() {
		}
	}

	public static enum MovementType {
		FOOT("foot", PathingFlags.UNWALKABLE, false),
		FOOT_NO_COLLISION("", PathingFlags.UNWALKABLE, false),
		HORSE("horse", PathingFlags.UNWALKABLE, false),
		FLY("fly", PathingFlags.UNFLYABLE, false),
		HOVER("hover", PathingFlags.UNWALKABLE, false),
		FLOAT("float", PathingFlags.UNSWIMABLE, false),
		AMPHIBIOUS("amph", PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE, true),
		DISABLED("", 0, false);

		private final String typeKey;
		private final int blockingFlags;
		private final boolean blockedOnlyByAll;

		// TODO windwalk pathing type can walk through units but not through items

		/**
		 * @param blockedOnlyByAll whether the type is blocked only where every one of the flags is set, rather than
		 *                         where any is
		 */
		private MovementType(final String typeKey, final int blockingFlags, final boolean blockedOnlyByAll) {
			this.typeKey = typeKey;
			this.blockingFlags = blockingFlags;
			this.blockedOnlyByAll = blockedOnlyByAll;
		}

		public boolean isPathable(final short pathingValue) {
			final int blocking = pathingValue & this.blockingFlags;
			return this.blockedOnlyByAll ? (blocking != this.blockingFlags) : (blocking == 0);
		}
	}

	public static enum PathingType {
		WALKABLE(PathingFlags.UNWALKABLE),
		FLYABLE(PathingFlags.UNFLYABLE),
		BUILDABLE(PathingFlags.UNBUILDABLE),
		SWIMMABLE(PathingFlags.UNSWIMABLE);

		private final int preventionFlag;

		private PathingType(final int preventionFlag) {
			this.preventionFlag = preventionFlag;
		}
	}

	public final class RemovablePathingMapInstance implements SavedAddedFields {
		private final float positionX;
		private final float positionY;
		private final int rotationInput;
		private final ArgbImage pathingTextureTga;
		private boolean blocksVision = false;
		/** How many cliff levels it raises the cells it stands on by, for the sight of units. */
		private int occluderLevels;
		/** It raises only the cell its centre is in, not every one its footprint reaches into. */
		private boolean occludesAtCentre;
		private boolean added = false;
		/** It blocks sight as ever, but neither ways nor building. */
		private boolean open;

		public RemovablePathingMapInstance(final float positionX, final float positionY, final int rotationInput,
				final ArgbImage pathingTextureTga) {
			this.positionX = positionX;
			this.positionY = positionY;
			this.rotationInput = rotationInput;
			this.pathingTextureTga = pathingTextureTga;
		}

		private int stamp;

		/** An older save only has that it blocks sight; two levels are what the usual height of trees comes to. */
		@Override
		public void initAddedFields(final Set<String> fieldNames) {
			if (fieldNames.contains("occluderLevels")) {
				this.occluderLevels = this.blocksVision ? 2 : 0;
			}
			if (fieldNames.contains("occludesAtCentre")) {
				this.occludesAtCentre = this.blocksVision;
			}
		}

		/** Whether a cell in the box is one it blocks. */
		private boolean standsOn(final int minX, final int minY, final int maxX, final int maxY) {
			if (this.occludesAtCentre) {
				final int x = getCellX(this.positionX);
				final int y = getCellY(this.positionY);
				return (x >= minX) && (x <= maxX) && (y >= minY) && (y <= maxY);
			}
			if (!reaches(minX, minY, maxX, maxY)) {
				return false;
			}
			final int[] own = cells();
			final int rotation = (this.rotationInput + 450) % 360;
			final ArgbImage texture = this.pathingTextureTga;
			for (int j = 0; j < texture.getHeight(); j++) {
				for (int i = 0; i < texture.getWidth(); i++) {
					final int x = own[0] + turnedX(rotation, i, j, texture);
					final int y = own[1] + turnedY(rotation, i, j, texture);
					if ((x >= minX) && (x <= maxX) && (y >= minY) && (y <= maxY)
							&& textureBlocksWalking(texture.getRGB(i, texture.getHeight() - 1 - j))) {
						return true;
					}
				}
			}
			return false;
		}

		private void collectOccluderLevels(final byte[] levels, final int columns) {
			if (this.occludesAtCentre) {
				final int x = getCellX(this.positionX) / CPlayerFogOfWar.PATHING_RATIO;
				final int y = getCellY(this.positionY) / CPlayerFogOfWar.PATHING_RATIO;
				if ((x >= 0) && (y >= 0) && (x < columns) && (y < (levels.length / columns))) {
					raise(levels, (y * columns) + x);
				}
				return;
			}
			final int[] own = cells();
			final int rotation = (this.rotationInput + 450) % 360;
			final ArgbImage texture = this.pathingTextureTga;
			final int maxX = columns * CPlayerFogOfWar.PATHING_RATIO;
			final int maxY = (levels.length / columns) * CPlayerFogOfWar.PATHING_RATIO;
			for (int j = 0; j < texture.getHeight(); j++) {
				for (int i = 0; i < texture.getWidth(); i++) {
					final int x = own[0] + turnedX(rotation, i, j, texture);
					final int y = own[1] + turnedY(rotation, i, j, texture);
					if ((x >= 0) && (y >= 0) && (x < maxX) && (y < maxY)
							&& textureBlocksWalking(texture.getRGB(i, texture.getHeight() - 1 - j))) {
						raise(levels, ((y / CPlayerFogOfWar.PATHING_RATIO) * columns) + (x / CPlayerFogOfWar.PATHING_RATIO));
					}
				}
			}
		}

		private void raise(final byte[] levels, final int index) {
			levels[index] = (byte) Math.max(levels[index], Math.min(this.occluderLevels, Byte.MAX_VALUE));
		}

		private int[] cells() {
			final boolean turned = (((this.rotationInput + 450) % 360) % 180) != 0;
			final int w = turned ? this.pathingTextureTga.getHeight() : this.pathingTextureTga.getWidth();
			final int h = turned ? this.pathingTextureTga.getWidth() : this.pathingTextureTga.getHeight();
			final int minX = getCellX(this.positionX) - (w / 2);
			final int minY = getCellY(this.positionY) - (h / 2);
			return new int[] { minX, minY, (minX + w) - 1, (minY + h) - 1 };
		}

		private boolean reaches(final int minX, final int minY, final int maxX, final int maxY) {
			final int[] own = cells();
			return (own[0] <= maxX) && (own[2] >= minX) && (own[1] <= maxY) && (own[3] >= minY);
		}

		private void blit() {
			layDown();
			PathingGrid.this.overlayVersion++;
			logChange();
		}

		private void logChange() {
			final boolean turned = (((this.rotationInput + 450) % 360) % 180) != 0;
			PathingGrid.this.logTextureChange(this.positionX, this.positionY,
					turned ? this.pathingTextureTga.getHeight() : this.pathingTextureTga.getWidth(),
					turned ? this.pathingTextureTga.getWidth() : this.pathingTextureTga.getHeight());
		}

		private void layDown() {
			layDown(0, 0, PathingGrid.this.pathingGridSizes[0] - 1, PathingGrid.this.pathingGridSizes[1] - 1);
		}

		/** Its cells inside the box go into the overlay, which its readers are not told. */
		private void layDown(final int minX, final int minY, final int maxX, final int maxY) {
			blitPathingOverlayTexture(this.positionX, this.positionY, this.rotationInput, this.pathingTextureTga,
					this.blocksVision, this.open, minX, minY, maxX, maxY);
		}

		public void remove() {
			if (!this.added) {
				return;
			}
			this.added = false;
			PathingGrid.this.dynamicPathingInstances.remove(this);
			PathingGrid.this.takeOut(this);
			PathingGrid.this.overlayVersion++;
			logChange();
		}

		public void add() {
			if (this.added) {
				return;
			}
			this.added = true;
			PathingGrid.this.dynamicPathingInstances.add(this);
			PathingGrid.this.indexInstance(this);
			blit();
		}

		public void setOpen(final boolean open) {
			if (this.open == open) {
				return;
			}
			this.open = open;
			if (this.added) {
				final int[] cells = cells();
				final int minX = Math.max(cells[0], 0);
				final int minY = Math.max(cells[1], 0);
				final int maxX = Math.min(cells[2], PathingGrid.this.pathingGridSizes[0] - 1);
				final int maxY = Math.min(cells[3], PathingGrid.this.pathingGridSizes[1] - 1);
				if ((minX <= maxX) && (minY <= maxY)) {
					layDownAnew(minX, minY, maxX, maxY);
				}
				PathingGrid.this.overlayVersion++;
				logChange();
			}
		}

		public int getRotationInput() {
			return this.rotationInput;
		}

		public boolean isSightBlocker() {
			return this.occluderLevels > 0;
		}

		/** The box of pathing cells it covers: the first column and row, the last column and row. */
		public int[] getCells() {
			return cells();
		}

		/** Measured: a tree between two cells of the fog of war stands in the way in one of them only. */
		public void setOccludesAtCentre(final boolean occludesAtCentre) {
			this.occludesAtCentre = occludesAtCentre;
		}

		/** Measured: the cells it stands on reach its height above their ground, to the nearest cliff level. */
		public void setOccluderHeight(final float height) {
			this.blocksVision = height > 0;
			this.occluderLevels = Math.min(Math.max(0, (int) Math.floor((height / 128f) + 0.5f)), Byte.MAX_VALUE);
			// An instance that is not in the grid (a dead destructable's live pathing) must not leave cells behind.
			if (this.added) {
				blit();
			}
		}
	}
}
