package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;

/**
 * Draws the shown multiboard from the frames of Multiboard.fdf: the minimize button in the top right corner, the title
 * bar to its left and the grid under both. Each cell shows its icon and its value text, as its style says, in a column
 * as wide as the cell's width; the text is one line, cut at the column's end. A minimized board shows only its title
 * bar. The button minimizes the board for the local player only; the script's MultiboardMinimize sets it again.
 */
final class MeleeUIMultiboard {
	private static final float BUTTON_SIZE = 0.024f;
	/** The original draws its title text this much wider than the title font of the frame file does. */
	private static final float TITLE_TEXT_SCALE = 1.075f;
	private static final float CELL_FONT_HEIGHT = 0.0115f;
	private static final float TITLE_MIN_WIDTH = 0.06f;
	private static final float TITLE_PADDING = 0.0303f;
	private static final float BODY_INSET_X = 0.0111f;
	private static final float BODY_INSET_TOP = 0.0052f;
	private static final float BODY_INSET_BOTTOM = 0.0074f;
	/** Widens the title bar and the board past the grid; the board edge is drawn inside its frame. */
	private static final float BODY_INSET_RIGHT = 0.0204f;
	private static final float ROW_HEIGHT = 0.014f;
	private static final float ICON_SIZE = 0.0115f;
	/** The least the rows shrink to when a larger interface leaves them too little room above the console. */
	private static final float LEAST_ROW_SHARE = 0.5f;
	private static final float ICON_GAP = 0.0048f;
	private static final float FIT_MARGIN = 1.08f;
	private static final float TITLE_GAP = 0.0057f;
	/** Cell widths are measured in these frame units, not in fractions of the 0.8 wide 4:3 area. */
	private static final float SCREEN_WIDTH = 1.0f;
	/** Rows further down than this, four screens, cannot be seen wherever the board is put, and get no frames. */
	private static final float LOWEST_ROW = 4 * 0.6f;
	/** Space kept after the widest content of a column the Hero Arena scheme has narrowed. */
	private static final float NARROW_PADDING = 0.005f;
	/**
	 * The most the columns of a board under the Hero Arena scheme add up to, in frame units: a board wider than that
	 * (a map's wide name column) would reach over the heroes' bar or take the screen's width on a small screen.
	 */
	static final float ARENA_MAX_GRID = 0.28f;

	private final MeleeUI ui;
	private UIFrame boardFrame;
	private UIFrame titleBackdrop;
	private StringFrame titleFrame;
	private UIFrame bodyBackdrop;
	private final List<StringFrame> cellTexts = new ArrayList<>();
	private final List<TextureFrame> cellIcons = new ArrayList<>();
	private final List<DrawnCell> drawnCells = new ArrayList<>();
	private CMultiboard shownBoard;
	private int shownVersion = -1;
	private boolean scriptMinimized;
	private boolean localMinimized;
	/** The board of a loaded game that the player had minimized or opened against its script, until it is drawn. */
	private CMultiboard switchedBoard;
	private float anchorRight = Float.NaN;
	private float anchorTop = Float.NaN;
	/** The place the game gave the board; a script that places the frame itself replaces it, and the game stops moving it. */
	private SetPoint enginePoint;
	private final Rectangle followedBody = new Rectangle();
	private final Rectangle followedTitle = new Rectangle();
	private float followedAlpha = 1f;
	private boolean followedHidden;
	/** The player's choice of showing the boards under the Hero Arena scheme, which hides them until it is turned on. */
	private boolean arenaShown;
	/**
	 * The widest content each column of the shown board has had since the board was first laid out (a column only grows,
	 * so the board does not jitter as a text changes), and the layout it was measured for.
	 */
	private float[] columnContent = new float[0];
	private CMultiboard contentBoard;
	private boolean narrowed;
	private float laidRoom = Float.NaN;
	/** Whether the board was put somewhere else since the room for its rows was last worked out. */
	private boolean moved;
	private float rowShare = 1;
	private float boardWidth;
	private boolean[] iconShownCells = new boolean[0];
	private final MeasuredTexts<Float> textWidths = new MeasuredTexts<>();

	MeleeUIMultiboard(final MeleeUI ui) {
		this.ui = ui;
		reloadArenaChoice();
	}

	/** Whether the scheme keeps the boards off the screen; only the display is held back, the boards go on changing. */
	static boolean hiddenByScheme(final TouchLayout layout, final boolean arenaShown) {
		return (layout == TouchLayout.HERO_ARENA) && !arenaShown;
	}

	/**
	 * Whether the scheme shrinks the board to what it draws; the other schemes keep the widths the map sets, as the
	 * original does.
	 */
	static boolean narrowedByScheme(final TouchLayout layout) {
		return layout == TouchLayout.HERO_ARENA;
	}

	/**
	 * Narrows the map's column widths in place to what the columns hold: a column that has never held anything and has
	 * none after it that has loses its width, a column with content gets that content's width and the padding, never
	 * more than the map gave.
	 */
	static void narrowColumns(final float[] mapWidths, final float[] contentWidths, final float padding) {
		int last = -1;
		for (int column = 0; column < mapWidths.length; column++) {
			if (contentWidths[column] > 0) {
				last = column;
			}
		}
		for (int column = 0; column < mapWidths.length; column++) {
			mapWidths[column] = column > last ? 0 : Math.min(mapWidths[column], contentWidths[column] + padding);
		}
	}

	/**
	 * Squeezes the columns to the given total, each by the same share, so that every column keeps its place and a
	 * text is cut at its word instead of a column vanishing. Columns that already fit are left as they are.
	 */
	static void squeezeColumns(final float[] widths, final float maxTotal) {
		float total = 0;
		for (final float width : widths) {
			total += width;
		}
		if ((total <= maxTotal) || (total <= 0)) {
			return;
		}
		final float share = maxTotal / total;
		for (int column = 0; column < widths.length; column++) {
			widths[column] *= share;
		}
	}

	/** Reads the player's choice again after the Options menu has changed it. */
	void reloadArenaChoice() {
		final TouchHudLayoutStore store = TouchHudLayoutStore.Holder.get();
		this.arenaShown = (store != null) && store.arenaMultiboard();
	}

	boolean isShowing() {
		return (this.boardFrame != null) && this.boardFrame.isVisible();
	}

	/** Whether the shown board, its title bar or its body, lies over the rectangle. */
	boolean overlaps(final Rectangle rectangle) {
		if (!isShowing()) {
			return false;
		}
		return covers(this.titleBackdrop, rectangle) || covers(this.bodyBackdrop, rectangle);
	}

	private static boolean covers(final UIFrame frame, final Rectangle rectangle) {
		if (!(frame instanceof AbstractRenderableFrame) || !frame.isVisible()) {
			return false;
		}
		final AbstractRenderableFrame shown = (AbstractRenderableFrame) frame;
		return rectangle.overlaps(shown.isOnField() ? shown.getHudBounds(new Rectangle()) : shown.getRenderBounds());
	}

	/** Called every frame with the board the simulation shows, or null. */
	void update(final CMultiboard board) {
		final CMultiboard shown = (board != null) && board.isDisplayed() && !heldBackByScheme() ? board : null;
		if (shown == null) {
			if (this.boardFrame != null) {
				setShown(false);
			}
			this.shownBoard = null;
			return;
		}
		// A cinematic hides the board from its start on, also while the rest of the interface still fades out; the board
		// stays the shown one, so that it comes back as the player has minimized it.
		if (!this.ui.cinematics.isInterfaceShown()) {
			if ((this.boardFrame != null) && shownByGame()) {
				setShown(false);
			}
			return;
		}
		if (this.boardFrame == null) {
			createFrames();
		}
		if ((shown != this.shownBoard) || (shown.getVersion() != this.shownVersion)) {
			final boolean newBoard = shown != this.shownBoard;
			this.shownBoard = shown;
			// a script board's rows change on the simulation thread: they are read between two steps, the version
			// with them, so that a change after it shows up in the next frame
			layoutHeld(() -> {
				if (newBoard || (shown.isMinimized() != this.scriptMinimized)) {
					this.scriptMinimized = shown.isMinimized();
					this.localMinimized = this.scriptMinimized != (shown == this.switchedBoard);
					this.switchedBoard = null;
				}
				this.shownVersion = shown.getVersion();
			});
		}
		if (!shownByGame()) {
			setShown(true);
		}
		else if ((this.narrowed != narrowNow()) || (this.moved && (Float.compare(this.laidRoom, rowsRoom()) != 0))) {
			layoutHeld(null);
		}
		followScript();
	}

	/**
	 * The height a larger interface leaves for the rows between the title and the console, in design units; NaN at the
	 * usual size, where the rows keep the original's height.
	 */
	private float rowsRoom() {
		this.moved = false;
		if (!this.ui.isLargerInterface() || Float.isNaN(this.anchorTop) || scriptPlaced()) {
			return Float.NaN;
		}
		return (GameUI.unconvertY(this.ui.uiViewport, this.ui.rootFrame.getFramePointY(FramePoint.TOP) + this.anchorTop)
				- BUTTON_SIZE - BODY_INSET_TOP - BODY_INSET_BOTTOM) - this.ui.consoleTop();
	}

	/** The part of their usual height rows are drawn at to fit in the room; all of it when there is no limit. */
	static float rowShare(final float rowsHeight, final float room) {
		return !(rowsHeight > room) ? 1 : Math.max(LEAST_ROW_SHARE, room / rowsHeight);
	}

	private void setRowShare(final float share) {
		if (share == this.rowShare) {
			return;
		}
		this.rowShare = share;
		for (int i = 0; i < this.cellTexts.size(); i++) {
			sizeCell(this.cellTexts.get(i), this.cellIcons.get(i));
		}
	}

	private void sizeCell(final StringFrame text, final TextureFrame icon) {
		text.setFrameFont(this.ui.rootFrame.generateFont(CELL_FONT_HEIGHT * this.rowShare));
		text.setHeight(GameUI.convertY(this.ui.uiViewport, ROW_HEIGHT * this.rowShare));
		icon.setWidth(GameUI.convertX(this.ui.uiViewport, ICON_SIZE * this.rowShare));
		icon.setHeight(GameUI.convertY(this.ui.uiViewport, ICON_SIZE * this.rowShare));
	}

	private boolean narrowNow() {
		return this.ui.arenaSchemeOn() && narrowedByScheme(TouchInputRouter.installedRouter().touchLayout());
	}

	private boolean heldBackByScheme() {
		return this.ui.arenaSchemeOn()
				&& hiddenByScheme(TouchInputRouter.installedRouter().touchLayout(), this.arenaShown);
	}

	/** The frames of the board by their names exist before the board is shown, for a script to hide or place. */
	void ensureFrames() {
		if (this.boardFrame == null) {
			createFrames();
		}
	}

	/** What the game shows, whatever a script has hidden over it with the frame's name. */
	private boolean shownByGame() {
		return (this.boardFrame instanceof AbstractRenderableFrame)
				? ((AbstractRenderableFrame) this.boardFrame).isShownByGame()
				: this.boardFrame.isVisible();
	}

	private boolean scriptPlaced() {
		return (this.boardFrame instanceof AbstractRenderableFrame)
				&& !((AbstractRenderableFrame) this.boardFrame).isPlacedOnlyBy(this.enginePoint);
	}

	private void placeUnderTimers() {
		if (!Float.isNaN(this.anchorRight) && !scriptPlaced()) {
			this.enginePoint = new SetPoint(FramePoint.TOPRIGHT, this.ui.rootFrame, FramePoint.TOPRIGHT, this.anchorRight,
					this.anchorTop);
			this.boardFrame.addSetPoint(this.enginePoint);
		}
	}

	/**
	 * The cells are frames of the root, so what a script does to the board by its names does not reach them: they
	 * follow it where it is put, with its see-through and with the hiding of its list container.
	 */
	private void followScript() {
		if (!this.boardFrame.isVisible() || !(this.boardFrame instanceof AbstractRenderableFrame)
				|| !(this.bodyBackdrop instanceof AbstractRenderableFrame)
				|| !(this.titleBackdrop instanceof AbstractRenderableFrame)) {
			return;
		}
		final UIFrame container = this.ui.rootFrame.getFrameByNameInContext("MultiboardListContainer", 0);
		final boolean hidden = (container instanceof AbstractRenderableFrame)
				&& ((AbstractRenderableFrame) container).isScriptHidden();
		float alpha = ((AbstractRenderableFrame) this.boardFrame).getRenderAlpha();
		if (container instanceof AbstractRenderableFrame) {
			alpha *= ((AbstractRenderableFrame) container).getRenderAlpha();
		}
		final Rectangle body = ((AbstractRenderableFrame) this.bodyBackdrop).getRenderBounds();
		final Rectangle title = ((AbstractRenderableFrame) this.titleBackdrop).getRenderBounds();
		if ((alpha == this.followedAlpha) && (hidden == this.followedHidden) && body.equals(this.followedBody)
				&& title.equals(this.followedTitle)) {
			return;
		}
		// a script may have given the board a place of its own
		this.moved = true;
		this.followedAlpha = alpha;
		this.followedHidden = hidden;
		this.followedBody.set(body);
		this.followedTitle.set(title);
		for (int i = 0; i < this.cellTexts.size(); i++) {
			final StringFrame text = this.cellTexts.get(i);
			final TextureFrame icon = this.cellIcons.get(i);
			text.setScriptHidden(hidden);
			icon.setScriptHidden(hidden);
			text.setRenderAlpha(alpha);
			icon.setRenderAlpha(alpha);
		}
		positionAll();
	}

	/** Under the timer dialogs, where the leaderboard would be: a shown multiboard takes its place. */
	void anchor(final float right, final float top) {
		if ((right == this.anchorRight) && (top == this.anchorTop)) {
			return;
		}
		this.anchorRight = right;
		this.anchorTop = top;
		this.moved = true;
		if ((this.boardFrame != null) && !scriptPlaced()) {
			placeUnderTimers();
			positionAll();
		}
	}

	/** The shown board of a script that the player has minimized or opened against it, or null. */
	CMultiboard getSwitchedBoard() {
		if (this.switchedBoard != null) {
			return this.switchedBoard;
		}
		return (this.localMinimized != this.scriptMinimized) && !this.ui.teamResources.isBoard(this.shownBoard)
				? this.shownBoard
				: null;
	}

	void restoreSwitchedBoard(final CMultiboard board) {
		this.switchedBoard = board;
	}

	/** The board drawn now, or null. */
	CMultiboard getShownBoard() {
		return isShowing() ? this.shownBoard : null;
	}

	/** The width of the board as laid out last, the minimize button and the title bar, in viewport units. */
	float getWidth() {
		// a board that a map's script put on the screen is laid out in the units of the field
		return AbstractRenderableFrame.toHudX(this.boardFrame, this.boardWidth)
				- AbstractRenderableFrame.toHudX(this.boardFrame, 0);
	}

	float getAnchorRight() {
		return this.anchorRight;
	}

	float getAnchorTop() {
		return this.anchorTop;
	}

	/** The bottom edge of the drawn board, in the root frame's coordinates. */
	float getBottom() {
		final UIFrame lowest = this.bodyBackdrop.isVisible() ? this.bodyBackdrop : this.titleBackdrop;
		return AbstractRenderableFrame.toHudY(lowest, lowest.getFramePointY(FramePoint.BOTTOM));
	}

	void resetAnchor() {
		this.anchorRight = Float.NaN;
		this.anchorTop = Float.NaN;
	}

	private void createFrames() {
		final GameUI root = this.ui.rootFrame;
		final UIFrame previous = this.ui.enterBoardLayer();
		try {
			this.boardFrame = root.createFrame("Multiboard", root, 0, 0);
		}
		finally {
			this.ui.leaveBoardLayer(previous);
		}
		this.titleBackdrop = root.getFrameByName("MultiboardTitleBackdrop", 0);
		this.titleFrame = (StringFrame) root.getFrameByName("MultiboardTitle", 0);
		this.bodyBackdrop = root.getFrameByName("MultiboardBackdrop", 0);
		final UIFrame button = root.getFrameByName("MultiboardMinimizeButton", 0);
		// The file ends the title bar with SetAllPoints after its two points; the game keeps the points, which put the
		// bar left of the button.
		this.titleBackdrop.setSetAllPoints(false);
		if (this.titleBackdrop instanceof AbstractRenderableFrame) {
			((AbstractRenderableFrame) this.titleBackdrop).clearFramePointAssignments();
		}
		final float titleGap = GameUI.convertX(this.ui.uiViewport, TITLE_GAP);
		this.titleBackdrop.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, button, FramePoint.TOPLEFT, titleGap, 0));
		this.titleBackdrop
				.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, button, FramePoint.BOTTOMLEFT, titleGap, 0));
		if (button instanceof GlueTextButtonFrame) {
			((GlueTextButtonFrame) button).setOnClick(() -> {
				this.localMinimized = !this.localMinimized;
				layoutHeld(null);
			});
		}
		this.boardFrame.setWidth(GameUI.convertX(this.ui.uiViewport, BUTTON_SIZE));
		this.boardFrame.setHeight(GameUI.convertY(this.ui.uiViewport, BUTTON_SIZE));
		placeUnderTimers();
		this.boardFrame.setVisible(false);
	}

	private void setShown(final boolean shown) {
		this.boardFrame.setVisible(shown);
		if (!shown) {
			for (final StringFrame text : this.cellTexts) {
				text.setVisible(false);
			}
			for (final TextureFrame icon : this.cellIcons) {
				icon.setVisible(false);
			}
		}
		else {
			layoutHeld(null);
		}
	}

	/**
	 * Lays the board out between two steps, as a script board is changed by the simulation thread; the team resources
	 * board belongs to the interface. The action runs first, inside the hold.
	 */
	private void layoutHeld(final Runnable beforeLayout) {
		final CMultiboard board = this.shownBoard;
		if ((board == null) || this.ui.teamResources.isBoard(board)) {
			if (beforeLayout != null) {
				beforeLayout.run();
			}
			layout();
			return;
		}
		this.ui.war3MapViewer.whileSimulationHeld(() -> {
			if (beforeLayout != null) {
				beforeLayout.run();
			}
			layout();
		});
	}

	private void layout() {
		final CMultiboard board = this.shownBoard;
		if ((board == null) || (this.boardFrame == null)) {
			return;
		}
		final GameUI root = this.ui.rootFrame;
		this.textWidths.beginLayout();
		root.setText(this.titleFrame, board.getTitle());
		this.titleFrame.setColor(board.isTitleColorSet() ? rgba(board.getTitleColor()) : new Color(0xFFCC00FF));

		final List<List<CMultiboard.Item>> rows = board.getRows();
		final int columnCount = board.getColumnCount();
		final float[] columnWidths = new float[columnCount];
		for (final List<CMultiboard.Item> row : rows) {
			for (int column = 0; column < columnCount; column++) {
				columnWidths[column] = Math.max(columnWidths[column], row.get(column).width * SCREEN_WIDTH);
			}
		}
		this.laidRoom = rowsRoom();
		setRowShare(rowShare(rows.size() * ROW_HEIGHT, this.laidRoom));
		final float rowHeight = ROW_HEIGHT * this.rowShare;
		this.narrowed = narrowNow();
		if (this.narrowed) {
			measureColumns(board, rows, columnCount);
			narrowColumns(columnWidths, this.columnContent, NARROW_PADDING);
			squeezeColumns(columnWidths, ARENA_MAX_GRID);
		}
		float gridWidth = 0;
		for (final float width : columnWidths) {
			gridWidth += width;
		}
		// A minimized board is only its title bar, as wide as its title: its columns are not on the screen.
		if (this.localMinimized) {
			gridWidth = 0;
		}
		showArrow(arrowSkin(this.localMinimized));
		final float titleWidth = Math.max(TITLE_MIN_WIDTH, Math.max(
				gridWidth + BODY_INSET_X + BODY_INSET_RIGHT - BUTTON_SIZE, measureTitle(board.getTitle()) + TITLE_PADDING));
		this.titleBackdrop.setWidth(GameUI.convertX(this.ui.uiViewport, titleWidth));
		this.boardWidth = GameUI.convertX(this.ui.uiViewport, titleWidth + TITLE_GAP + BUTTON_SIZE);

		final boolean showGrid = !this.localMinimized && !rows.isEmpty() && (columnCount > 0);
		this.bodyBackdrop.setVisible(showGrid);
		this.bodyBackdrop.setHeight(GameUI.convertY(this.ui.uiViewport,
				BODY_INSET_TOP + (rows.size() * rowHeight) + BODY_INSET_BOTTOM));

		int cell = 0;
		if (showGrid) {
			float y = BODY_INSET_TOP;
			for (final List<CMultiboard.Item> row : rows) {
				if (y > LOWEST_ROW) {
					break;
				}
				float x = BODY_INSET_X;
				for (int column = 0; column < columnCount; column++) {
					layoutCell(cell, row.get(column), x, y, columnWidths[column],
							this.narrowed && this.iconShownCells[cell]);
					cell++;
					x += columnWidths[column];
				}
				y += rowHeight;
			}
		}
		for (int i = cell; i < this.cellTexts.size(); i++) {
			this.cellTexts.get(i).setVisible(false);
			this.cellIcons.get(i).setVisible(false);
		}
		positionAll();
	}

	static String arrowSkin(final boolean minimized) {
		return minimized ? "MultiboardMaximizeButton" : "MultiboardMinimizeButton";
	}

	/** The button shows what a press does: the arrow down opens a minimized board, the arrow up closes an open one. */
	private void showArrow(final String skinName) {
		final UIFrame button = this.ui.rootFrame.getFrameByName("MultiboardMinimizeButton", 0);
		if (button instanceof GlueButtonFrame) {
			final GlueButtonFrame glue = (GlueButtonFrame) button;
			setPicture(glue.getControlBackdrop(), skinName + "Enabled");
			setPicture(glue.getControlPushedBackdrop(), skinName + "Pushed");
			setPicture(glue.getControlDisabledBackdrop(), skinName + "Disabled");
		}
	}

	private void setPicture(final UIFrame backdrop, final String skinName) {
		if (backdrop instanceof BackdropFrame) {
			final Texture picture = this.ui.rootFrame.loadTexture(this.ui.rootFrame.trySkinField(skinName));
			if (picture != null) {
				((BackdropFrame) backdrop).setBackground(picture);
			}
		}
	}

	private void ensureCells(final int index) {
		final GameUI root = this.ui.rootFrame;
		while (this.cellTexts.size() <= index) {
			final int n = this.cellTexts.size();
			final UIFrame previous = this.ui.enterBoardLayer();
			try {
				final StringFrame text = root.createStringFrame("SmashMultiboardCell" + n, this.bodyBackdrop,
						Color.WHITE, TextJustify.LEFT, TextJustify.MIDDLE, CELL_FONT_HEIGHT);
				this.cellTexts.add(text);
				final TextureFrame icon = root.createTextureFrame("SmashMultiboardIcon" + n, this.bodyBackdrop,
						false, null);
				this.cellIcons.add(icon);
				sizeCell(text, icon);
				// a frame is made with its name as its text, and a cell with nothing in it is never laid out
				text.setVisible(false);
				icon.setVisible(false);
				text.setScriptHidden(this.followedHidden);
				icon.setScriptHidden(this.followedHidden);
				text.setRenderAlpha(this.followedAlpha);
				icon.setRenderAlpha(this.followedAlpha);
				this.drawnCells.add(new DrawnCell());
			}
			finally {
				this.ui.leaveBoardLayer(previous);
			}
		}
	}

	/** The texture lookup finds the .dds names of the newer data too, which a plain file check does not. */
	private boolean iconShown(final CMultiboard.Item item) {
		final String path = item.showIcon ? iconPath(item) : null;
		return (path != null) && (this.ui.rootFrame.loadTexture(path) != null);
	}

	/**
	 * A cell whose style shows an icon has the default one until the map gives it another. A board shrunk to what the map
	 * put into it does without.
	 */
	private String iconPath(final CMultiboard.Item item) {
		if ((item.icon != null) && !item.icon.isEmpty()) {
			return item.icon;
		}
		return this.narrowed ? null : ImageUtils.DEFAULT_ICON_PATH;
	}

	private static boolean textShown(final CMultiboard.Item item) {
		return item.showValue && (item.value != null) && !item.value.isEmpty();
	}

	/**
	 * Grows each column's content width by what the board's cells draw now: the icon, the gap and the text in the
	 * cell's font, at most as wide as the map's column. A new board or a changed column count starts again.
	 */
	private void measureColumns(final CMultiboard board, final List<List<CMultiboard.Item>> rows,
			final int columnCount) {
		if ((board != this.contentBoard) || (this.columnContent.length != columnCount)) {
			this.contentBoard = board;
			this.columnContent = new float[columnCount];
		}
		final int cells = rows.size() * columnCount;
		if (this.iconShownCells.length < cells) {
			this.iconShownCells = new boolean[cells];
		}
		if (cells == 0) {
			return;
		}
		ensureCells(0);
		final GameUI root = this.ui.rootFrame;
		final BitmapFont font = this.cellTexts.get(0).getFrameFont();
		final float unit = GameUI.convertX(this.ui.uiViewport, 1f);
		int cell = 0;
		for (final List<CMultiboard.Item> row : rows) {
			for (int column = 0; column < columnCount; column++, cell++) {
				final CMultiboard.Item item = row.get(column);
				final boolean icon = iconShown(item);
				this.iconShownCells[cell] = icon;
				final boolean text = textShown(item) && !item.value.trim().isEmpty();
				float content = 0;
				if (icon) {
					content += ICON_SIZE;
				}
				if (text) {
					content += (icon ? ICON_GAP : 0)
							+ this.textWidths.get(item.value, font, 0,
									value -> visibleWidth(root.getGlyphLayout(), font, value)) / unit;
				}
				content = Math.min(content, item.width * SCREEN_WIDTH);
				if (content > this.columnContent[column]) {
					this.columnContent[column] = content;
				}
			}
		}
	}

	private void layoutCell(final int index, final CMultiboard.Item item, final float x, final float y,
			final float width, final boolean knownIconShown) {
		final GameUI root = this.ui.rootFrame;
		if ((index >= this.cellTexts.size()) && !textShown(item) && !knownIconShown
				&& (this.narrowed || !iconShown(item))) {
			return;
		}
		ensureCells(index);
		final StringFrame text = this.cellTexts.get(index);
		final TextureFrame icon = this.cellIcons.get(index);
		final DrawnCell drawn = this.drawnCells.get(index);
		final float unitX = GameUI.convertX(this.ui.uiViewport, 1f);
		final float unitY = GameUI.convertY(this.ui.uiViewport, 1f);
		if (!drawn.shows(item, x, y, width, this.rowShare, unitX, unitY, text.getFrameFont(), this.narrowed)) {
			drawn.iconShown = knownIconShown || (!this.narrowed && iconShown(item));
			drawn.textShown = textShown(item);
			float textLeft = x;
			if (drawn.iconShown) {
				icon.setTexture(iconPath(item), root);
				icon.addSetPoint(new SetPoint(FramePoint.LEFT, this.bodyBackdrop, FramePoint.TOPLEFT,
						GameUI.convertX(this.ui.uiViewport, x),
						GameUI.convertY(this.ui.uiViewport, -(y + ((ROW_HEIGHT * this.rowShare) / 2)))));
				textLeft += (ICON_SIZE * this.rowShare) + ICON_GAP;
			}
			if (drawn.textShown) {
				final float available = Math.max(0.001f, (x + width) - textLeft);
				// A cell is one line: the cut above fits it to the column, and a frame width would wrap what is left
				// (the trailing spaces a map pads a name with) into a second, empty line that lifts the text.
				text.setWidth(0);
				text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.bodyBackdrop, FramePoint.TOPLEFT,
						GameUI.convertX(this.ui.uiViewport, textLeft), GameUI.convertY(this.ui.uiViewport, -y)));
				text.setColor(item.valueColor == -1 ? Color.WHITE : rgba(item.valueColor));
				root.setText(text,
						fitToWidth(text, root, item.value, GameUI.convertX(this.ui.uiViewport, available)));
			}
		}
		icon.setVisible(drawn.iconShown);
		text.setVisible(drawn.textShown);
	}

	/**
	 * What the frames of a cell were last made for. A map that counts something changes one cell of a large board many
	 * times a second, and only that one is measured and cut again.
	 */
	private static final class DrawnCell {
		private String value;
		private int valueColor;
		private String icon;
		private boolean showValue;
		private boolean showIcon;
		private float x = Float.NaN;
		private float y;
		private float width;
		private float rowShare;
		private float unitX;
		private float unitY;
		private BitmapFont font;
		private boolean narrowed;
		private boolean iconShown;
		private boolean textShown;

		/** Whether the frames are made for this already; from here on they are to be. */
		boolean shows(final CMultiboard.Item item, final float x, final float y, final float width, final float rowShare,
				final float unitX, final float unitY, final BitmapFont font, final boolean narrowed) {
			if ((this.x == x) && (this.y == y) && (this.width == width) && (this.rowShare == rowShare)
					&& (this.unitX == unitX)
					&& (this.unitY == unitY) && (this.font == font) && (this.narrowed == narrowed)
					&& (this.valueColor == item.valueColor) && (this.showValue == item.showValue)
					&& (this.showIcon == item.showIcon) && Objects.equals(this.value, item.value)
					&& Objects.equals(this.icon, item.icon)) {
				return true;
			}
			this.x = x;
			this.y = y;
			this.width = width;
			this.rowShare = rowShare;
			this.unitX = unitX;
			this.unitY = unitY;
			this.font = font;
			this.narrowed = narrowed;
			this.valueColor = item.valueColor;
			this.showValue = item.showValue;
			this.showIcon = item.showIcon;
			this.value = item.value;
			this.icon = item.icon;
			return false;
		}
	}

	/**
	 * A cell shows one line: what wraps or does not fit the column is cut, at a word when the line has one, else at a
	 * letter.
	 */
	private static String fitToWidth(final StringFrame frame, final GameUI root, final String value,
			final float columnWidth) {
		// The original's digits are narrower and its letters wider than this font's, so a cut by this font's own
		// widths falls a few letters off; the margin keeps the digit columns whole.
		final float width = columnWidth * FIT_MARGIN;
		final GlyphLayout layout = root.getGlyphLayout();
		final BitmapFont font = frame.getFrameFont();
		final String cut = LineCut.cut(value, line -> visibleWidth(layout, font, line) < width);
		return cut.isEmpty() ? LineCut.firstLetter(value) : cut;
	}

	private static float visibleWidth(final GlyphLayout layout, final BitmapFont font, final String value) {
		layout.setText(font, ColorCodedText.withoutCodes(value));
		return layout.width;
	}

	private float measureTitle(final String title) {
		if ((title == null) || title.isEmpty()) {
			return 0;
		}
		return (visibleWidth(this.ui.rootFrame.getGlyphLayout(), this.titleFrame.getFrameFont(), title)
				/ GameUI.convertX(this.ui.uiViewport, 1f)) * TITLE_TEXT_SCALE;
	}

	private void positionAll() {
		final GameUI root = this.ui.rootFrame;
		this.boardFrame.positionBounds(root, this.ui.uiViewport);
		// The cell frames belong to the root frame, so moving the board does not move them.
		for (int i = 0; i < this.cellTexts.size(); i++) {
			if (this.cellTexts.get(i).isVisible()) {
				this.cellTexts.get(i).positionBounds(root, this.ui.uiViewport);
			}
			if (this.cellIcons.get(i).isVisible()) {
				this.cellIcons.get(i).positionBounds(root, this.ui.uiViewport);
			}
		}
	}

	private static Color rgba(final int color) {
		return new Color(((color >>> 24) & 0xFF) / 255f, ((color >>> 16) & 0xFF) / 255f,
				((color >>> 8) & 0xFF) / 255f, (color & 0xFF) / 255f);
	}
}
