package com.etheller.warsmash.launcher;

/**
 * The mouse pointer in the pictures of the game's cursors: a sheet of eight columns and four rows whose first picture is
 * the resting hand, shown 0.025 high where the screen is 0.6, with the finger tip 0.006 from its left edge.
 */
public final class PointerPicture {
	private static final int COLUMNS = 8;
	private static final int ROWS = 4;
	private static final float SHOWN_HEIGHT = 0.025f / 0.6f;
	private static final float TIP = 0.006f / 0.025f;

	private PointerPicture() {
	}

	/** The name the sheet of a section of the game's skins is kept under. */
	public static String file(final String section) {
		return "pointer-" + section;
	}

	/** The sheet's path in the game data, without its ending. */
	public static String path(final String section) {
		return "UI\\Cursor\\" + section + "Cursor";
	}

	/** The width of the hand's picture in a sheet this wide, 0 for a picture that cannot be a sheet. */
	public static int cellWidth(final int sheetWidth, final int sheetHeight) {
		return sheetHeight < ROWS ? 0 : sheetWidth / COLUMNS;
	}

	public static int cellHeight(final int sheetHeight) {
		return sheetHeight / ROWS;
	}

	/** How large the hand is on a screen, in pixels. */
	public static int size(final int screenHeight) {
		return Math.max(1, Math.round(screenHeight * SHOWN_HEIGHT));
	}

	/** Where in the hand's picture, from its left edge, the pointer points; it does so at the top edge. */
	public static float tip(final int size) {
		return size * TIP;
	}
}
