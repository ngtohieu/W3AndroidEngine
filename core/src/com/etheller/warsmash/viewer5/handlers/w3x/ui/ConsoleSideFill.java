package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;

/**
 * On a screen wider than the console, the console's own art continues to the screen edges: the outer edge pieces of
 * the console (the left one ends the bottom and top bars at the left, the right one at the right) are repeated
 * outwards, cropped at the screen edge and never stretched. A brick wall is laid in courses, so every course of a piece
 * repeats by its own length: the one whose ends meet best (the same brick joint and the same surroundings), found from
 * the picture itself, so that every race's tiles and any skin's tiles join without a visible seam. It is drawn only:
 * it takes no touches and changes no clip of the world.
 */
final class ConsoleSideFill extends AbstractUIFrame {
	/** The size of an edge piece in the interface's units, and where the pieces lie around the 4:3 console. */
	private static final float PIECE_WIDTH = 0.256f;
	private static final float BOTTOM_HEIGHT = 0.192f;
	private static final float BOTTOM_TOP_V = 0.25f;
	private static final float TOP_HEIGHT = 0.032f;
	private static final float TOP_BOTTOM_V = 0.125f;
	/** A repeated part is at least this share of its piece, so that it does not show as a fine stripe. */
	private static final float MIN_REPEAT = 0.3f;
	private static final int WINDOW = 2;
	/** A row darker than its surroundings by this share of their brightness is a joint between two courses. */
	private static final float JOINT_DARKNESS = 0.12f;
	private static final int MIN_COURSE_ROWS = 6;

	/** The courses found for a picture, kept by its content so that the next game on the same console starts at once. */
	private static final Map<Long, List<List<Course>>> ANALYSED = Collections
			.synchronizedMap(new LinkedHashMap<Long, List<List<Course>>>(16, 0.75f, true) {
				private static final long serialVersionUID = 1L;

				@Override
				protected boolean removeEldestEntry(final Map.Entry<Long, List<List<Course>>> eldest) {
					return size() > 16;
				}
			});

	private final ExtendViewport viewport;
	private final Piece left;
	private final Piece right;
	private boolean bottomFilled = true;
	/** The overlay of the right piece (the leaves and the border of the openings), whose tops count as the art's too. */
	private final Piece rightOverlay;

	/** The rows [from, to) of the picture that repeat by their own length, from column start to end (junction at first). */
	static final class Course {
		int fromRow;
		int toRow;
		/** The part that repeats: columns [start, end). */
		int start;
		int end;
		/** The copy next to the piece: columns [start, first) on the left side, [first, end) on the right side. */
		int first;
	}

	private static final class Piece {
		Texture texture;
		int width;
		int height;
		List<Course> bottom;
		List<Course> top;
		/** The columns [from, to) of the top bar with any art; a skin's bar may end before the edge of its picture. */
		int topFrom;
		int topTo;
		/** For each column the first picture row at or under the band the art is drawn from that is opaque; the height if none. */
		int[] firstOpaque;
		/** The first and last column with anything opaque in the band of the bottom bar; first > last if none. */
		int firstColumn;
		int lastColumn;
	}

	/** Where the console's own right piece begins, in the interface's design units. */
	private static final float DESIGN_RIGHT = 0.8f;
	private static final int OPAQUE = 128;

	ConsoleSideFill(final GameUI gameUI, final DataSource dataSource, final ExtendViewport viewport,
			final UIFrame parent) {
		super("ConsoleSideFill", parent);
		this.viewport = viewport;
		this.left = load(gameUI, dataSource, "ConsoleTexture05", true, true);
		this.right = load(gameUI, dataSource, "ConsoleTexture06", false, true);
		this.rightOverlay = load(gameUI, dataSource, "ConsoleTexture06Overlay", false, false);
	}

	private static Piece load(final GameUI gameUI, final DataSource dataSource, final String skinField,
			final boolean leftEdge, final boolean repeat) {
		final String path = gameUI.trySkinField(skinField);
		if ((path == null) || path.isEmpty() || path.equals(skinField)) {
			return null;
		}
		final Texture texture = gameUI.loadTexture(path, false);
		if (texture == null) {
			return null;
		}
		final String blp = AssetPathFallback.withExtension(path, ".blp");
		final RgbaImage image;
		try {
			image = ImageUtils.getAnyExtensionRgbaImage(dataSource, blp, "texture", true);
		}
		catch (final IOException | RuntimeException e) {
			return null;
		}
		final int width = image.getWidth();
		final int height = image.getHeight();
		if ((width < 16) || (height < 16)) {
			return null;
		}
		final Piece piece = new Piece();
		piece.texture = texture;
		piece.width = width;
		piece.height = height;
		piece.firstOpaque = firstOpaque(image, Math.round(height * BOTTOM_TOP_V));
		piece.firstColumn = width;
		piece.lastColumn = -1;
		for (int x = 0; x < width; x++) {
			if (piece.firstOpaque[x] < height) {
				piece.firstColumn = Math.min(piece.firstColumn, x);
				piece.lastColumn = x;
			}
		}
		if (!repeat) {
			piece.bottom = Collections.emptyList();
			piece.top = Collections.emptyList();
			return piece;
		}
		final int topRows = Math.max(1, Math.round(height * TOP_BOTTOM_V));
		final int[] art = artColumns(image.getPixels(), width, topRows);
		final long key = fingerprint(image, leftEdge);
		List<List<Course>> found = ANALYSED.get(key);
		if (found == null) {
			final byte[][] columns = readColumns(image);
			found = new ArrayList<>(2);
			found.add(courses(columns, Math.round(height * BOTTOM_TOP_V), height, leftEdge));
			found.add(coursesWithin(columns, 0, topRows, leftEdge, art[0], art[1]));
			ANALYSED.put(key, found);
		}
		piece.bottom = found.get(0);
		piece.top = found.get(1);
		piece.topFrom = art[0];
		piece.topTo = art[1];
		return piece;
	}

	/** Where the art of the console's own bottom bar ends on the left, in the design's units (0 is its 4:3 edge). */
	float artLeft() {
		return this.left == null ? 0 : ConsoleOpenings.leftEdge(this.left.firstColumn, this.left.width, PIECE_WIDTH);
	}

	/** The same on the right (0.8 is the right edge of the 4:3 console). */
	float artRight() {
		return this.right == null ? DESIGN_RIGHT
				: ConsoleOpenings.rightEdge(this.right.lastColumn, this.right.width, DESIGN_RIGHT, PIECE_WIDTH);
	}

	/** Without it the bottom bar ends with its own art and nothing is repeated beside it. */
	void setBottomFilled(final boolean bottomFilled) {
		this.bottomFilled = bottomFilled;
	}

	private static int[] firstOpaque(final RgbaImage image, final int fromRow) {
		final int width = image.getWidth();
		final int height = image.getHeight();
		final ByteBuffer pixels = image.getPixels();
		final int base = pixels.position();
		final int[] result = new int[width];
		for (int x = 0; x < width; x++) {
			result[x] = height;
			for (int y = fromRow; y < height; y++) {
				if ((pixels.get(base + (((y * width) + x) * 4) + 3) & 0xFF) >= OPAQUE) {
					result[x] = y;
					break;
				}
			}
		}
		return result;
	}

	/**
	 * Where the art of the console's right piece ends at the top over a stretch of the screen, with the vines and the
	 * ornament of its border: what stands there must stand above it.
	 *
	 * @param fromX the left end of the stretch in the interface's design units (0.8 is the right edge of the 4:3 console)
	 * @param toX the right end of the stretch
	 * @return the highest y of the art over the stretch in the same units, NaN when the console has no such piece
	 */
	float rightTop(final float fromX, final float toX) {
		if (this.right == null) {
			return Float.NaN;
		}
		float top = topOver(this.right, fromX, toX, true);
		if (this.rightOverlay != null) {
			top = Math.max(top, topOver(this.rightOverlay, fromX, toX, false));
		}
		return top;
	}

	private static float topOver(final Piece piece, final float fromX, final float toX, final boolean repeated) {
		final int width = piece.width;
		int first = Math.round(((fromX - DESIGN_RIGHT) / PIECE_WIDTH) * width);
		int last = Math.round(((toX - DESIGN_RIGHT) / PIECE_WIDTH) * width);
		if (last >= width) {
			if (!repeated && (first >= width)) {
				return 0f;
			}
			if (repeated) {
				// Beyond the piece it is repeated in courses, of which any part may stand there.
				first = 0;
			}
			last = width - 1;
		}
		first = Math.max(0, Math.min(width - 1, first));
		last = Math.max(first, Math.min(width - 1, last));
		int row = piece.height;
		for (int x = first; x <= last; x++) {
			row = Math.min(row, piece.firstOpaque[x]);
		}
		return PIECE_WIDTH * (1f - (row / (float) piece.height));
	}

	/** What the courses depend on: every byte of the picture, its size and the side it is the edge piece of. */
	private static long fingerprint(final RgbaImage image, final boolean leftEdge) {
		final ByteBuffer pixels = image.getPixels();
		long hash = (image.getWidth() * 31L) + image.getHeight() + (leftEdge ? 1 : 0);
		for (int i = pixels.position(); i < pixels.limit(); i++) {
			hash = (hash * 1099511628211L) ^ (pixels.get(i) & 0xFF);
		}
		return hash;
	}

	/** The picture by columns, each as RGBA values in rows, with the outermost columns as the interface draws them. */
	private static byte[][] readColumns(final RgbaImage image) {
		final int width = image.getWidth();
		final int height = image.getHeight();
		final ByteBuffer pixels = image.getPixels();
		final int base = pixels.position();
		final byte[][] columns = new byte[width][height * 4];
		for (int x = 0; x < width; x++) {
			final int source = x == 0 ? 1 : x == (width - 1) ? width - 2 : x;
			for (int y = 0; y < height; y++) {
				final int at = base + (((y * width) + source) * 4);
				for (int k = 0; k < 4; k++) {
					columns[x][(y * 4) + k] = pixels.get(at + k);
				}
			}
		}
		return columns;
	}

	/** The columns [from, to) of the first rows between the outermost ones with anything opaque; all when none has. */
	static int[] artColumns(final ByteBuffer pixels, final int width, final int rows) {
		final int base = pixels.position();
		int from = width;
		int to = 0;
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < rows; y++) {
				if ((pixels.get(base + (((y * width) + x) * 4) + 3) & 0xFF) >= OPAQUE) {
					from = Math.min(from, x);
					to = x + 1;
					break;
				}
			}
		}
		return from < to ? new int[] { from, to } : new int[] { 0, width };
	}

	/** The courses of the part [from, to) of the columns, given in the columns of the whole picture. */
	static List<Course> coursesWithin(final byte[][] columns, final int rowFrom, final int rowTo,
			final boolean leftEdge, final int from, final int to) {
		final List<Course> result = courses(Arrays.copyOfRange(columns, from, to), rowFrom, rowTo, leftEdge);
		for (final Course course : result) {
			course.start += from;
			course.end += from;
			course.first += from;
		}
		return result;
	}

	/** The courses of a band of rows, cut at the dark joints between them, each with the length it repeats by. */
	static List<Course> courses(final byte[][] columns, final int rowFrom, final int rowTo, final boolean leftEdge) {
		final int width = columns.length;
		final int count = rowTo - rowFrom;
		final float[] brightness = new float[count];
		for (int y = 0; y < count; y++) {
			float sum = 0;
			for (int x = 0; x < width; x++) {
				final byte[] column = columns[x];
				final int at = (rowFrom + y) * 4;
				sum += (((column[at] & 0xFF) + (column[at + 1] & 0xFF) + (column[at + 2] & 0xFF)) / 3f)
						* ((column[at + 3] & 0xFF) / 255f);
			}
			brightness[y] = sum / width;
		}
		final List<Integer> cuts = new ArrayList<>();
		cuts.add(0);
		final int reach = 6;
		for (int y = reach; y < (count - reach); y++) {
			float around = 0;
			boolean lowest = true;
			for (int k = -reach; k <= reach; k++) {
				around += brightness[y + k];
				if ((k != 0) && (Math.abs(k) <= 2) && (brightness[y + k] < brightness[y])) {
					lowest = false;
				}
			}
			around /= (2 * reach) + 1;
			if (lowest && ((around - brightness[y]) > (JOINT_DARKNESS * around))
					&& ((y - cuts.get(cuts.size() - 1)) >= MIN_COURSE_ROWS)) {
				cuts.add(y);
			}
		}
		cuts.add(count);
		final List<Course> result = new ArrayList<>();
		for (int i = 0; i < (cuts.size() - 1); i++) {
			final Course course = new Course();
			course.fromRow = rowFrom + cuts.get(i);
			course.toRow = rowFrom + cuts.get(i + 1);
			seam(columns, course, leftEdge);
			result.add(course);
		}
		return result;
	}

	/**
	 * Picks the columns [start, end) whose end meets its start the way the picture goes on (the same columns around both),
	 * and, for the copy beside the piece, where that copy ends (left) or begins (right) so that it meets the piece.
	 */
	private static void seam(final byte[][] columns, final Course course, final boolean leftEdge) {
		final int width = columns.length;
		final int stride = Math.max(1, width / 256);
		final int minimum = Math.max(2 * WINDOW, Math.round(width * MIN_REPEAT));
		float best = Float.MAX_VALUE;
		course.start = 0;
		course.end = width;
		for (int start = WINDOW; start < (width - minimum - WINDOW); start += stride) {
			for (int end = start + minimum; end < (width - WINDOW); end += stride) {
				float difference = 0;
				for (int k = -WINDOW; (k <= WINDOW) && (difference < best); k++) {
					difference = difference(columns[start + k], columns[end + k], course, difference, best);
				}
				if (difference < best) {
					best = difference;
					course.start = start;
					course.end = end;
				}
			}
		}
		float junction = Float.MAX_VALUE;
		course.first = leftEdge ? course.end : course.start;
		if (leftEdge) {
			// The copy [start, first) is followed by the piece, whose first columns should be what follows column first.
			for (int first = course.start + (2 * WINDOW); first <= course.end; first++) {
				float difference = 0;
				for (int k = 0; k <= WINDOW; k++) {
					difference = difference(columns[Math.min(width - 1, first + k)], columns[k], course, difference,
							Float.MAX_VALUE);
				}
				if (difference < junction) {
					junction = difference;
					course.first = first;
				}
			}
		}
		else {
			// The copy [first, end) follows the piece, whose last columns should be what precedes column first.
			for (int first = course.start; first <= (course.end - (2 * WINDOW)); first++) {
				float difference = 0;
				for (int k = 1; k <= (WINDOW + 1); k++) {
					difference = difference(columns[Math.max(0, first - k)], columns[width - k], course, difference,
							Float.MAX_VALUE);
				}
				if (difference < junction) {
					junction = difference;
					course.first = first;
				}
			}
		}
	}

	/**
	 * The mean absolute difference of two columns over the rows of the course, added to the sum so far. It stops as soon as
	 * the sum cannot stay under the limit (the rest only adds), so a candidate that is not better is not read to its end;
	 * what it returns for a candidate that is better is exact.
	 */
	private static float difference(final byte[] a, final byte[] b, final Course course, final float sofar,
			final float limit) {
		final int rows = Math.max(1, course.toRow - course.fromRow);
		final int end = course.toRow * 4;
		int sum = 0;
		int i = course.fromRow * 4;
		while (i < end) {
			final int chunkEnd = Math.min(end, i + 64);
			for (; i < chunkEnd; i++) {
				sum += Math.abs((a[i] & 0xFF) - (b[i] & 0xFF));
			}
			if ((sofar + (sum / (float) rows)) >= limit) {
				break;
			}
		}
		return sofar + (sum / (float) rows);
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		final float designWidth = this.viewport.getMinWorldWidth();
		final float screenLeft = (designWidth - this.viewport.getWorldWidth()) / 2;
		final float screenRight = screenLeft + this.viewport.getWorldWidth();
		final float pieceWidth = GameUI.convertX(this.viewport, PIECE_WIDTH);
		final float leftEdge = -pieceWidth;
		final float rightEdge = designWidth + pieceWidth;
		final float shownTop = Math.min(GameUI.convertY(this.viewport, 0.6f), this.viewport.getWorldHeight());
		final float bottomHeight = GameUI.convertY(this.viewport, BOTTOM_HEIGHT);
		final float topHeight = GameUI.convertY(this.viewport, TOP_HEIGHT);
		if (this.left != null) {
			if (this.bottomFilled && (screenLeft < leftEdge)) {
				fill(batch, this.left, true, screenLeft, leftEdge, 0, bottomHeight, BOTTOM_TOP_V, 1,
						this.left.bottom, pieceWidth);
			}
			final float topLeft = leftEdge + ((pieceWidth * this.left.topFrom) / this.left.width);
			if (screenLeft < topLeft) {
				fill(batch, this.left, true, screenLeft, topLeft, shownTop - topHeight, topHeight, 0, TOP_BOTTOM_V,
						this.left.top, pieceWidth);
			}
		}
		if (this.right != null) {
			if (this.bottomFilled && (screenRight > rightEdge)) {
				fill(batch, this.right, false, rightEdge, screenRight, 0, bottomHeight, BOTTOM_TOP_V, 1,
						this.right.bottom, pieceWidth);
			}
			final float topRight = designWidth + ((pieceWidth * this.right.topTo) / this.right.width);
			if (screenRight > topRight) {
				fill(batch, this.right, false, topRight, screenRight, shownTop - topHeight, topHeight, 0, TOP_BOTTOM_V,
						this.right.top, pieceWidth);
			}
		}
	}

	/**
	 * Draws each course over [from, to] of a band whose picture rows map to [y, y + height]; on the left side the copies go
	 * outwards to the left from the piece, on the right side to the right, and the outermost copy is the one cropped.
	 */
	private void fill(final SpriteBatch batch, final Piece piece, final boolean leftSide, final float from,
			final float to, final float y, final float height, final float bandTopV, final float bandBottomV,
			final List<Course> courses, final float pieceWidth) {
		final float perColumn = pieceWidth / piece.width;
		final float rowsInBand = (bandBottomV - bandTopV) * piece.height;
		for (final Course course : courses) {
			final float topV = course.fromRow / (float) piece.height;
			final float bottomV = course.toRow / (float) piece.height;
			final float courseTop = y + (height * ((bandBottomV - topV) / (bandBottomV - bandTopV)));
			final float courseBottom = y + (height * ((bandBottomV - bottomV) / (bandBottomV - bandTopV)));
			final float courseHeight = courseTop - courseBottom;
			if ((courseHeight <= 0) || (rowsInBand <= 0)) {
				continue;
			}
			if (leftSide) {
				float x = to;
				int startColumn = course.start;
				int endColumn = course.first;
				while (x > from) {
					final float full = (endColumn - startColumn) * perColumn;
					final float width = Math.min(full, x - from);
					final float uEnd = endColumn / (float) piece.width;
					final float uStart = uEnd - (width / perColumn / piece.width);
					batch.draw(piece.texture, x - width, courseBottom, width, courseHeight, uStart, bottomV, uEnd,
							topV);
					x -= width;
					startColumn = course.start;
					endColumn = course.end;
				}
			}
			else {
				float x = from;
				int startColumn = course.first;
				int endColumn = course.end;
				while (x < to) {
					final float full = (endColumn - startColumn) * perColumn;
					final float width = Math.min(full, to - x);
					final float uStart = startColumn / (float) piece.width;
					final float uEnd = uStart + (width / perColumn / piece.width);
					batch.draw(piece.texture, x, courseBottom, width, courseHeight, uStart, bottomV, uEnd, topV);
					x += width;
					startColumn = course.start;
					endColumn = course.end;
				}
			}
		}
	}
}
