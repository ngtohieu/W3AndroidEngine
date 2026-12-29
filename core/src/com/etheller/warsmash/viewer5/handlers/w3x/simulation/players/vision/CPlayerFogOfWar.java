package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedPending;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CFogMaskSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class CPlayerFogOfWar implements SavedAddedFields, SavedPending {
	public static final int PATHING_RATIO = 4;
	public static final int GRID_STEP = PATHING_RATIO * 32;

	// Unit sight on 1.29 (measured for 800..1800): the radius is rounded to whole cells, and along each row or column
	// the reach sqrt(r^2 - near^2) is rounded too, so the shape is wider than a plain circle of that radius.
	public static int getSightCells(final float sightRadius) {
		return (int) Math.floor((sightRadius / GRID_STEP) + 0.5f);
	}

	public static boolean isInSight(final int dx, final int dy, final int sightCells) {
		final int far = Math.max(Math.abs(dx), Math.abs(dy));
		final int near = Math.min(Math.abs(dx), Math.abs(dy));
		if (far > sightCells) {
			return false;
		}
		if (far == 0) {
			return true;
		}
		// floor(sqrt(s) + 0.5) >= far is sqrt(s) >= far - 0.5, which for whole s is s >= far * (far - 1) + 1
		return ((sightCells * sightCells) - (near * near)) >= ((far * (far - 1)) + 1);
	}
	private final int width;
	private final int height;
	private final int cellCount;
	// Plain arrays: a get or put per cell on a direct buffer is slow on Android, and vision checks touch every cell
	// in sight of every unit each second. Made when the first cell differs from the others: of the 28 players of a
	// big map many never see anything, and their fog stays masked.
	private byte[] fogOfWar;
	/** The state of every cell while there is no array of them. */
	private byte allCells = -1;
	/**
	 * Made with the first cell something detects: of a map's players only those with a detector ever need it, and it
	 * is let go again at a fog update that finds nothing was detected since the one before.
	 */
	private byte[] detection;
	private boolean detectedSinceUpdate;
	@SavedTransient
	private ByteBuffer fogOfWarBuffer;

	// The cells again, one bit each: what every change is made in, 64 cells at a time. The array gets the changes only when
	// it is asked for, which for most players is in a save.
	@SavedTransient
	private long[] visible;
	/** Not masked. */
	@SavedTransient
	private long[] explored;
	/** The two as the array has them. */
	@SavedTransient
	private long[] writtenVisible;
	@SavedTransient
	private long[] writtenExplored;
	/** The array the bits belong to, and the state of every cell while there is none. */
	@SavedTransient
	private byte[] bitsOf;
	@SavedTransient
	private byte bitsOfAllCells;
	@SavedTransient
	private int firstChanged = Integer.MAX_VALUE;
	@SavedTransient
	private int lastChanged = -1;
	/** Rises whenever the array of the cells got another content. */
	@SavedTransient
	private int cellsVersion;
	/** The detection again: for each bit of it one per cell, null where no cell has it; and the array they belong to. */
	@SavedTransient
	private long[][] detectedBy;
	@SavedTransient
	private byte[] detectedByOf;
	@SavedTransient
	private boolean detectionChanged;

	public CPlayerFogOfWar(final PathingGrid pathingGrid) {
		this.width = (pathingGrid.getWidth() / PATHING_RATIO) + 1;
		this.height = (pathingGrid.getHeight() / PATHING_RATIO) + 1;
		this.cellCount = this.width * this.height;
	}

	private byte[] cells() {
		if (this.fogOfWar == null) {
			this.fogOfWar = new byte[this.cellCount];
			Arrays.fill(this.fogOfWar, this.allCells);
		}
		return this.fogOfWar;
	}

	private byte cell(final int index) {
		final byte[] cells = this.fogOfWar;
		if (cells == null) {
			return this.allCells;
		}
		if (this.bitsOf != cells) {
			return cells[index];
		}
		return stateOf(index & 63, this.visible[index >>> 6], this.explored[index >>> 6]);
	}

	private static byte stateOf(final int bit, final long visible, final long explored) {
		return ((visible >>> bit) & 1) != 0 ? 0 : ((explored >>> bit) & 1) != 0 ? (byte) 127 : (byte) -1;
	}

	private int getWordCount() {
		return (this.cellCount + 63) >>> 6;
	}

	/** The bits of the last word that are cells. */
	private long getLastWordMask() {
		return -1L >>> (63 - ((this.cellCount - 1) & 63));
	}

	/** Reads the bits from the cells, unless they are the bits of these cells already (a loaded game brings others). */
	private void openBits() {
		if ((this.visible != null) && (this.bitsOf == this.fogOfWar)
				&& ((this.fogOfWar != null) || (this.bitsOfAllCells == this.allCells))) {
			return;
		}
		if (this.visible == null) {
			this.visible = new long[getWordCount()];
			this.explored = new long[getWordCount()];
			this.writtenVisible = new long[getWordCount()];
			this.writtenExplored = new long[getWordCount()];
		}
		Arrays.fill(this.visible, this.allCells == 0 ? -1L : 0L);
		Arrays.fill(this.explored, this.allCells >= 0 ? -1L : 0L);
		final byte[] cells = this.fogOfWar;
		if (cells != null) {
			Arrays.fill(this.visible, 0L);
			Arrays.fill(this.explored, 0L);
			for (int i = 0; i < cells.length; i++) {
				if (cells[i] == 0) {
					this.visible[i >>> 6] |= 1L << i;
				}
				if (cells[i] >= 0) {
					this.explored[i >>> 6] |= 1L << i;
				}
			}
		}
		this.visible[this.visible.length - 1] &= getLastWordMask();
		this.explored[this.explored.length - 1] &= getLastWordMask();
		this.bitsOf = cells;
		this.bitsOfAllCells = this.allCells;
		System.arraycopy(this.visible, 0, this.writtenVisible, 0, this.visible.length);
		System.arraycopy(this.explored, 0, this.writtenExplored, 0, this.explored.length);
		this.firstChanged = Integer.MAX_VALUE;
		this.lastChanged = -1;
	}

	/** Changes the cells of one word of the bits that the mask has. */
	private void putCells(final int word, final long mask, final byte state) {
		long visible = this.visible[word];
		long explored = this.explored[word];
		if (state == 0) {
			visible |= mask;
			explored |= mask;
		}
		else {
			visible &= ~mask;
			if (state > 0) {
				explored |= mask;
			}
			else {
				explored &= ~mask;
			}
		}
		if ((this.fogOfWar == null) && ((visible != this.visible[word]) || (explored != this.explored[word]))) {
			this.bitsOf = cells();
		}
		this.visible[word] = visible;
		this.explored[word] = explored;
		this.firstChanged = Math.min(this.firstChanged, word);
		this.lastChanged = Math.max(this.lastChanged, word);
	}

	/** Brings the arrays up to date with the bits. */
	private void writeChanges() {
		if ((this.fogOfWar != null) && (this.bitsOf == this.fogOfWar)) {
			long anyChanged = 0;
			for (int word = this.firstChanged; word <= this.lastChanged; word++) {
				final long visible = this.visible[word];
				final long explored = this.explored[word];
				long changed = (visible ^ this.writtenVisible[word]) | (explored ^ this.writtenExplored[word]);
				anyChanged |= changed;
				while (changed != 0) {
					final int bit = Long.numberOfTrailingZeros(changed);
					changed &= changed - 1;
					this.fogOfWar[(word << 6) + bit] = stateOf(bit, visible, explored);
				}
				this.writtenVisible[word] = visible;
				this.writtenExplored[word] = explored;
			}
			this.firstChanged = Integer.MAX_VALUE;
			this.lastChanged = -1;
			if (anyChanged != 0) {
				this.cellsVersion++;
			}
		}
		if (this.detectionChanged && (this.detection != null) && (this.detectedByOf == this.detection)) {
			this.detectionChanged = false;
			Arrays.fill(this.detection, (byte) 0);
			for (int i = 0; i < this.detectedBy.length; i++) {
				final long[] detected = this.detectedBy[i];
				for (int word = 0; (detected != null) && (word < detected.length); word++) {
					for (long bits = detected[word]; bits != 0; bits &= bits - 1) {
						this.detection[(word << 6) + Long.numberOfTrailingZeros(bits)] |= 1 << i;
					}
				}
			}
		}
	}

	@Override
	public void beforeSave() {
		writeChanges();
	}

	private void openDetection() {
		if (this.detection == null) {
			this.detection = new byte[this.cellCount];
		}
		if (this.detectedByOf != this.detection) {
			this.detectedBy = new long[Byte.SIZE][];
			for (int i = 0; i < this.detection.length; i++) {
				if (this.detection[i] != 0) {
					putDetected(i >>> 6, 1L << i, this.detection[i]);
				}
			}
			this.detectedByOf = this.detection;
			this.detectionChanged = false;
		}
	}

	private void putDetected(final int word, final long mask, final int levels) {
		for (int i = 0; i < Byte.SIZE; i++) {
			if ((levels & (1 << i)) != 0) {
				if (this.detectedBy[i] == null) {
					this.detectedBy[i] = new long[getWordCount()];
				}
				this.detectedBy[i][word] |= mask;
			}
		}
	}

	private void detect(final int word, final long mask, final int levels) {
		putDetected(word, mask, levels);
		this.detectedSinceUpdate = true;
		this.detectionChanged = true;
	}

	/**
	 * A save from before the cells could be one state for all of them has the cells as an array and none of the rest;
	 * the loading game's values for those are of its own cells, and the shared vision it passed on is of its own units.
	 */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("allCells")) {
			this.allCells = -1;
		}
		if (fieldNames.contains("detectedSinceUpdate")) {
			this.detectedSinceUpdate = this.detection != null;
		}
		if (fieldNames.contains("ownVisible") || fieldNames.contains("ownAllVisible")) {
			this.ownVisible = null;
			this.ownAllVisible = false;
		}
	}

	public void revealAll() {
		if (this.fogOfWar == null) {
			this.allCells = 0;
		}
		else {
			Arrays.fill(this.fogOfWar, (byte) 0);
			this.bitsOf = null;
			this.cellsVersion++;
		}
	}

	/**
	 * Each cell as the player who sees it best has it (visible before fogged before masked): the sight of several
	 * players together, which only a picture uses.
	 */
	public void showMostVisibleOf(final List<CPlayerFogOfWar> sources) {
		final byte[] shown = cells();
		Arrays.fill(shown, (byte) -1);
		this.bitsOf = null;
		this.cellsVersion++;
		for (final CPlayerFogOfWar source : sources) {
			source.writeChanges();
			for (int i = 0, n = Math.min(source.cellCount, shown.length); i < n; i++) {
				final byte cell = source.fogOfWar == null ? source.allCells : source.fogOfWar[i];
				if ((cell & 0xFF) < (shown[i] & 0xFF)) {
					shown[i] = cell;
				}
			}
		}
	}

	public int getWidth() {
		return this.width;
	}

	public int getHeight() {
		return this.height;
	}

	public ByteBuffer getFogOfWarBuffer() {
		// A loaded game brings the cells as a new array, which the buffer of the game before it does not wrap.
		writeChanges();
		final byte[] cells = cells();
		if ((this.fogOfWarBuffer == null) || (this.fogOfWarBuffer.array() != cells)) {
			this.fogOfWarBuffer = ByteBuffer.wrap(cells);
		}
		return this.fogOfWarBuffer;
	}

	/**
	 * While this and the array of {@link #getFogOfWarBuffer()} (which has to be asked for first) are the same, so is
	 * what is in it.
	 */
	public int getCellsVersion() {
		return this.cellsVersion;
	}

	private byte getState(CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
			final float y) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		return getState(fogMaskSettings, indexX, indexY);
	}

	private byte getState(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY) {
		final int index = (indexY * getWidth()) + indexX;
		if ((index >= 0) && (index < this.cellCount)) {
			return fogMaskSettings.getFogStateFromSettings(cell(index));
		}
		return 0;
	}

	private byte getDetectionState(final int indexX, final int indexY) {
		final int index = (indexY * getWidth()) + indexX;
		if ((this.detection == null) || (index < 0) || (index >= this.detection.length)) {
			return 0;
		}
		if (this.detectedByOf != this.detection) {
			return this.detection[index];
		}
		byte levels = 0;
		for (int i = 0; i < Byte.SIZE; i++) {
			if ((this.detectedBy[i] != null) && ((this.detectedBy[i][index >>> 6] & (1L << index)) != 0)) {
				levels |= 1 << i;
			}
		}
		return levels;
	}

	public CFogState getFogState(CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
			final float y) {
		return CFogState.getByMask(getState(fogMaskSettings, pathingGrid, x, y));
	}

	public CFogState getFogState(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY) {
		return CFogState.getByMask(getState(fogMaskSettings, indexX, indexY));
	}

	public boolean isVisible(CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
			final float y) {
		return getState(fogMaskSettings, pathingGrid, x, y) == 0;
	}

	public boolean isVisible(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY) {
		return getState(fogMaskSettings, indexX, indexY) == 0;
	}

	public boolean isDetecting(CFogMaskSettings fogMaskSettings, PathingGrid pathingGrid, float x, float y,
			byte invisLevels) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		return isVisible(fogMaskSettings, indexX, indexY)
				&& ((getDetectionState(indexX, indexY) & invisLevels) == invisLevels);
	}

	public boolean isDetecting(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY, byte invisLevels) {
		return isVisible(fogMaskSettings, indexX, indexY)
				&& ((getDetectionState(indexX, indexY) & invisLevels) == invisLevels);
	}

	private void setState(final PathingGrid pathingGrid, final float x, final float y, final byte fogOfWarState) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		setState(indexX, indexY, fogOfWarState);
	}

	private boolean isOnMap(final int indexX, final int indexY) {
		return (indexX >= 0) && (indexX < this.width) && (indexY >= 0) && (indexY < this.height);
	}

	private void setState(final int indexX, final int indexY, final byte fogOfWarState) {
		if (isOnMap(indexX, indexY)) {
			final int writeIndex = (indexY * this.width) + indexX;
			openBits();
			setCells(writeIndex >>> 6, 1L << writeIndex, fogOfWarState);
		}
	}

	private void setCells(final int word, final long mask, final byte fogOfWarState) {
		if (this.hiddenFromAllies != null) {
			// A cell that is visible only through a modifier made without shared vision stays out of what
			// allies get; a cell something else already shows stays shared.
			if (this.writingPrivate && (fogOfWarState == 0)) {
				this.hiddenFromAllies[word] |= mask & ~this.visible[word];
				this.firstHidden = Math.min(this.firstHidden, word);
				this.lastHidden = Math.max(this.lastHidden, word);
			}
			else {
				this.hiddenFromAllies[word] &= ~mask;
			}
		}
		putCells(word, mask, fogOfWarState);
	}

	private void setCellRun(final int from, final int to, final byte fogOfWarState) {
		for (int word = from >>> 6; word <= (to >>> 6); word++) {
			long mask = -1L;
			if (word == (from >>> 6)) {
				mask &= -1L << from;
			}
			if (word == (to >>> 6)) {
				mask &= -1L >>> (63 - (to & 63));
			}
			setCells(word, mask, fogOfWarState);
		}
	}

	/** During an update: the cells only a modifier made without shared vision shows. Made with the first of these. */
	@SavedTransient
	private long[] hiddenFromAllies;
	/** Outside of these words of it there is none. */
	@SavedTransient
	private int firstHidden;
	@SavedTransient
	private int lastHidden;
	private boolean writingPrivate;

	/** Cells set from now on by a modifier made without shared vision (until set false). */
	public void setPrivateWrite(final boolean privateWrite) {
		if (privateWrite && (this.hiddenFromAllies == null)) {
			this.hiddenFromAllies = new long[getWordCount()];
			this.firstHidden = Integer.MAX_VALUE;
			this.lastHidden = -1;
		}
		this.writingPrivate = privateWrite;
	}

	public void setVisible(final PathingGrid pathingGrid, final float x, final float y, final CFogState fogOfWarState) {
		setState(pathingGrid, x, y, fogOfWarState.getMask());
	}

	public void setVisible(final int indexX, final int indexY, final CFogState fogOfWarState) {
		setState(indexX, indexY, fogOfWarState.getMask());
	}

	public void setFogStateRect(PathingGrid pathingGrid, Rectangle rectangle, CFogState fogOfWarState) {
		// Measured on 1.29: the cells from the one holding the minimum edge up to, but not including, the one holding
		// the maximum edge; a rect inside one cell covers nothing.
		final int xMin = Math.max(pathingGrid.getFogOfWarIndexX(rectangle.x), 0);
		final int yMin = Math.max(pathingGrid.getFogOfWarIndexY(rectangle.y), 0);
		final int xEnd = Math.min(pathingGrid.getFogOfWarIndexX(rectangle.x + rectangle.width), this.width);
		final int yEnd = Math.min(pathingGrid.getFogOfWarIndexY(rectangle.y + rectangle.height), this.height);
		openBits();
		if (xMin < xEnd) {
			for (int j = yMin; j < yEnd; j++) {
				setCellRun((j * this.width) + xMin, ((j * this.width) + xEnd) - 1, fogOfWarState.getMask());
			}
		}
	}

	public void setDetecting(final PathingGrid pathingGrid, final float x, final float y, final CFogState fogOfWarState,
			byte detectLevels) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		setDetecting(indexX, indexY, fogOfWarState, detectLevels);
	}

	public void setDetecting(final int indexX, final int indexY, final CFogState fogOfWarState, byte detectLevels) {
		if (isOnMap(indexX, indexY)) {
			final int writeIndex = (indexY * this.width) + indexX;
			openBits();
			if (this.hiddenFromAllies != null) {
				this.hiddenFromAllies[writeIndex >>> 6] &= ~(1L << writeIndex);
			}
			putCells(writeIndex >>> 6, 1L << writeIndex, fogOfWarState.getMask());
			if (detectLevels != 0) {
				openDetection();
				detect(writeIndex >>> 6, 1L << writeIndex, detectLevels);
			}
		}
	}

	/** Shows cells, given as the first cell and the 64 bits from it on of each part. */
	public void showCells(final int[] firstCells, final long[] masks, final int count) {
		openBits();
		if ((this.fogOfWar != null) && !this.writingPrivate) {
			showSharedCells(firstCells, masks, count);
			return;
		}
		for (int i = 0; i < count; i++) {
			final int word = firstCells[i] >>> 6;
			final int shift = firstCells[i] & 63;
			final long low = masks[i] << shift;
			if (low != 0) {
				setCells(word, low, (byte) 0);
			}
			final long high = shift == 0 ? 0 : masks[i] >>> (64 - shift);
			if (high != 0) {
				setCells(word + 1, high, (byte) 0);
			}
		}
	}

	/** What every unit in sight does at every update, so without the questions {@link #setCells} asks for each word. */
	private void showSharedCells(final int[] firstCells, final long[] masks, final int count) {
		final long[] visible = this.visible;
		final long[] explored = this.explored;
		int first = Integer.MAX_VALUE;
		int last = -1;
		for (int i = 0; i < count; i++) {
			final int word = firstCells[i] >>> 6;
			final int shift = firstCells[i] & 63;
			final long low = masks[i] << shift;
			visible[word] |= low;
			explored[word] |= low;
			first = Math.min(first, word);
			last = Math.max(last, word);
			// in two steps, as a shift by 64 is one by 0
			final long high = (masks[i] >>> 1) >>> (63 - shift);
			if (high != 0) {
				visible[word + 1] |= high;
				explored[word + 1] |= high;
				last = Math.max(last, word + 1);
			}
		}
		this.firstChanged = Math.min(this.firstChanged, first);
		this.lastChanged = Math.max(this.lastChanged, last);
		if ((this.hiddenFromAllies != null) && (first <= this.lastHidden) && (last >= this.firstHidden)) {
			for (int i = 0; i < count; i++) {
				final int word = firstCells[i] >>> 6;
				final int shift = firstCells[i] & 63;
				this.hiddenFromAllies[word] &= ~(masks[i] << shift);
				final long high = (masks[i] >>> 1) >>> (63 - shift);
				if (high != 0) {
					this.hiddenFromAllies[word + 1] &= ~high;
				}
			}
		}
	}

	/**
	 * Detects in the shown cells, by detection levels which hold the reach in cells above their low byte.
	 */
	public void detectCells(final int[] firstCells, final long[] masks, final int count, final int viewerX,
			final int viewerY, final List<Integer> detectorLevels) {
		for (int d = 0, dn = detectorLevels.size(); d < dn; d++) {
			final int detectionLevel = detectorLevels.get(d);
			final int reach = detectionLevel >> 8;
			final byte levels = (byte) detectionLevel;
			if ((reach <= 0) || (levels == 0)) {
				continue;
			}
			openDetection();
			for (int i = 0; i < count; i++) {
				final int row = (firstCells[i] + Long.numberOfTrailingZeros(masks[i])) / this.width;
				final int dy = row - viewerY;
				if (Math.abs(dy) >= reach) {
					continue;
				}
				// The farthest cell each way in this row that is nearer than the reach.
				int dx = reach - 1;
				while (((dx * dx) + (dy * dy)) >= (reach * reach)) {
					dx--;
				}
				final int middle = ((row * this.width) + viewerX) - firstCells[i];
				if (((middle + dx) < 0) || ((middle - dx) > 63)) {
					continue;
				}
				final long near = masks[i] & (-1L << Math.max(middle - dx, 0)) & (-1L >>> (63 - Math.min(middle + dx, 63)));
				final int word = firstCells[i] >>> 6;
				final int shift = firstCells[i] & 63;
				if ((near << shift) != 0) {
					detect(word, near << shift, levels);
				}
				if ((shift != 0) && ((near >>> (64 - shift)) != 0)) {
					detect(word + 1, near >>> (64 - shift), levels);
				}
			}
		}
	}

	/** Begins an update: what was visible is fogged, and nothing is detected. */
	public void beginUpdate() {
		if (this.fogOfWar == null) {
			if (this.allCells == 0) {
				this.allCells = 127;
			}
		}
		else {
			openBits();
			Arrays.fill(this.visible, 0L);
			this.firstChanged = 0;
			this.lastChanged = this.visible.length - 1;
		}
		if (this.detection != null) {
			if (this.detectedSinceUpdate) {
				openDetection();
				for (final long[] detected : this.detectedBy) {
					if (detected != null) {
						Arrays.fill(detected, 0L);
					}
				}
				this.detectionChanged = true;
			}
			else {
				this.detection = null;
				this.detectedBy = null;
				this.detectedByOf = null;
			}
			this.detectedSinceUpdate = false;
		}
		if (this.hiddenFromAllies != null) {
			Arrays.fill(this.hiddenFromAllies, 0L);
			this.firstHidden = Integer.MAX_VALUE;
			this.lastHidden = -1;
		}
	}

	// Shared vision passes on only what the giver's own units and modifiers see; copying the cells first keeps vision
	// another ally passed to the giver from reaching the receiver in the same update.
	// One bit per cell the giver sees itself (a later reader only asks whether a cell is visible); no bits while all
	// cells are the same.
	private long[] ownVisible;
	private boolean ownAllVisible;
	@SavedTransient
	private long[][] ownDetectedBy;

	public void keepOwnVision() {
		if (this.fogOfWar == null) {
			this.ownVisible = null;
			this.ownAllVisible = this.allCells == 0;
		}
		else {
			openBits();
			if (this.ownVisible == null) {
				this.ownVisible = new long[getWordCount()];
			}
			for (int word = 0; word < this.ownVisible.length; word++) {
				this.ownVisible[word] = this.hiddenFromAllies == null ? this.visible[word]
						: this.visible[word] & ~this.hiddenFromAllies[word];
			}
		}
		if ((this.detection == null) || !this.detectedSinceUpdate) {
			this.ownDetectedBy = null;
			return;
		}
		openDetection();
		if (this.ownDetectedBy == null) {
			this.ownDetectedBy = new long[Byte.SIZE][];
		}
		for (int i = 0; i < Byte.SIZE; i++) {
			final long[] detected = this.detectedBy[i];
			if (detected == null) {
				this.ownDetectedBy[i] = null;
			}
			else {
				if (this.ownDetectedBy[i] == null) {
					this.ownDetectedBy[i] = new long[detected.length];
				}
				System.arraycopy(detected, 0, this.ownDetectedBy[i], 0, detected.length);
			}
		}
	}

	public void addOwnVisionOf(final CPlayerFogOfWar giver) {
		if ((giver.ownVisible == null) && !giver.ownAllVisible) {
			// The giver sees no cell of its own.
			return;
		}
		openBits();
		if (giver.ownVisible == null) {
			setCellRun(0, this.cellCount - 1, (byte) 0);
		}
		else if (this.fogOfWar == null) {
			for (int word = 0; word < this.visible.length; word++) {
				putCells(word, giver.ownVisible[word], (byte) 0);
			}
		}
		else {
			for (int word = 0; word < this.visible.length; word++) {
				this.visible[word] |= giver.ownVisible[word];
				this.explored[word] |= giver.ownVisible[word];
			}
			this.firstChanged = 0;
			this.lastChanged = this.visible.length - 1;
		}
		if (giver.ownDetectedBy != null) {
			openDetection();
			for (int i = 0; i < Byte.SIZE; i++) {
				final long[] given = giver.ownDetectedBy[i];
				if (given != null) {
					if (this.detectedBy[i] == null) {
						this.detectedBy[i] = new long[given.length];
					}
					final long[] detected = this.detectedBy[i];
					for (int word = 0; word < given.length; word++) {
						detected[word] |= given[word] & (giver.ownVisible == null ? -1L : giver.ownVisible[word]);
					}
				}
			}
			this.detectedSinceUpdate = true;
			this.detectionChanged = true;
		}
	}

	// Cells a radius modifier covers, measured on 1.29: only the cell of the centre and the radius in whole cells
	// (floor) count, not where in the cell the centre is. From 3 cells the shape is the one of a unit's sight, except
	// that the northernmost row is missing, so it spans one row more to the south. The two smaller radii are
	// irregular and kept as measured, as offsets from the centre cell.
	private static final int[][][] SMALL_RADIUS_CELLS = {
			{},
			{ { -1, 0 }, { 0, 0 }, { -1, -1 }, { 0, -1 } },
			{ { 0, 2 }, { -2, 0 }, { -1, 0 }, { 0, 0 }, { 2, 0 }, { -1, -1 }, { 0, -1 }, { 0, -2 } } };

	public void setFogStateRadius(PathingGrid pathingGrid, float myX, float myY, float radius, CFogState state) {
		if (!(radius >= GRID_STEP)) {
			return;
		}
		final int cells = (int) Math.min(radius / GRID_STEP, 1 << 15);
		final int centerX = pathingGrid.getFogOfWarIndexX(myX);
		final int centerY = pathingGrid.getFogOfWarIndexY(myY);
		if (cells < SMALL_RADIUS_CELLS.length) {
			for (final int[] offset : SMALL_RADIUS_CELLS[cells]) {
				setState(centerX + offset[0], centerY + offset[1], state.getMask());
			}
			return;
		}
		final int rowMin = Math.max(-cells, -centerY);
		final int rowMax = Math.min(cells - 1, (this.height - 1) - centerY);
		final long radiusSq = (long) cells * cells;
		openBits();
		for (int dy = rowMin; dy <= rowMax; dy++) {
			final int near = Math.abs(dy);
			// How far along the row isInSight still holds: past the row's own distance the reach of its rounded
			// square root, inside it the distance up to which the cell at that column still reaches the row.
			final double inner = radiusSq - ((near - 0.5) * (near - 0.5));
			int reach = (int) Math.floor(Math.sqrt(inner));
			if (reach >= near) {
				reach = (int) Math.floor(Math.sqrt(radiusSq - ((long) near * near)) + 0.5);
			}
			final int fromX = Math.max(-reach, -centerX);
			final int toX = Math.min(reach, (this.width - 1) - centerX);
			if (fromX <= toX) {
				final int middle = ((centerY + dy) * this.width) + centerX;
				setCellRun(middle + fromX, middle + toX, state.getMask());
			}
		}
	}
}
