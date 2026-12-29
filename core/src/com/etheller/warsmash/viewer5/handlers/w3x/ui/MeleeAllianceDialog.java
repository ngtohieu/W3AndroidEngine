package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.lan.LanDelayMark;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

import net.warsmash.lan.protocol.LanDelay;

/**
 * The Allies dialog (F11) of the original game: one row for each other player in the game, with its Ally, Vision and
 * Units boxes and the gold and lumber to send. Changes take effect only on Accept.
 */
public class MeleeAllianceDialog {
	private static final CAllianceType[] ALLY_TYPES = { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
			CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_XP, CAllianceType.SHARED_SPELLS };
	private static final float FIRST_ROW_LEFT = 0.024f;
	private static final float FIRST_ROW_TOP = -0.0745f;
	private static final float ROW_HEIGHT = 0.024f;
	/** Steps after which an accepted change that still does not show was refused: longer than a command is on its way. */
	private static final int SENT_TICKS = 60;
	private static final float NAME_GAP = 0.004f;
	private static final float DELAY_MARK_HEIGHT = 0.009f;
	private static final float DELAY_FONT_SIZE = 0.009f;
	private static final long AVAILABLE_RECHECK_NANOS = 250_000_000L;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final CSimulation simulation;
	private final CPlayer localPlayer;
	private final CPlayerUnitOrderListener commandListener;
	private final SimpleFrame container;
	private final UIFrame dialog;
	private final List<Row> rows = new ArrayList<>();
	private final List<Row> listed = new ArrayList<>();
	private final ScrollBarFrame scrollBar;
	private final UIFrame[] underRows;
	private int firstRow;
	private final CheckBoxFrame alliedVictory;
	private boolean victoryShown;
	private int victorySentTick = -1;
	/**
	 * Campaign missions are scripted, so their alliances are not the player's to change: the button stays grey and
	 * F11 does nothing. 1.29 does this in every single player game; Custom Game keeps the dialog (owner's choice).
	 */
	private final boolean campaign;
	private java.util.function.Consumer<Runnable> simulationHold = Runnable::run;
	/** Runs the action when no step runs and says whether it did; for the look at the slots, which can wait. */
	private java.util.function.Predicate<Runnable> availabilityHold = action -> {
		action.run();
		return true;
	};
	private java.util.function.BooleanSupplier simulationThreaded = () -> false;
	/** In a LAN game the delay of the player in a slot, 0 while it is not known; null in any other game. */
	private IntUnaryOperator delays;
	private final Texture[] delayMarks = new Texture[LanDelay.GOOD + 1];
	private boolean availableShown;
	private long availableCheckedAt;

	public MeleeAllianceDialog(final GameUI rootFrame, final Viewport uiViewport, final CSimulation simulation,
			final CPlayer localPlayer, final boolean campaignGame, final CPlayerUnitOrderListener commandListener) {
		this.campaign = campaignGame;
		this.commandListener = commandListener;
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.simulation = simulation;
		this.localPlayer = localPlayer;
		this.container = (SimpleFrame) rootFrame.createSimpleFrame("SmashAllianceDialog", rootFrame, 0);
		this.container.addAnchor(new AnchorDefinition(FramePoint.CENTER, 0, 0));
		this.dialog = rootFrame.createFrame("AllianceDialog", this.container, 0, 0);
		this.dialog.addSetPoint(new SetPoint(FramePoint.CENTER, this.container, FramePoint.CENTER, 0, 0));
		this.container.add(this.dialog);
		this.container.setWidth(this.dialog.getAssignedWidth());
		this.container.setHeight(this.dialog.getAssignedHeight());

		for (int playerIndex = 0; playerIndex < (this.simulation.getGameData().getMaxPlayers() - 4); playerIndex++) {
			final CPlayer other = simulation.getPlayer(playerIndex);
			if ((playerIndex == localPlayer.getId()) || (other.getSlotState() != CPlayerSlotState.PLAYING)) {
				continue;
			}
			this.rows.add(new Row(other));
		}

		final GlueTextButtonFrame acceptButton = (GlueTextButtonFrame) rootFrame
				.getFrameByName("AllianceAcceptButton", 0);
		acceptButton.setOnClick(() -> {
			apply();
			setVisible(false);
		});
		final GlueTextButtonFrame cancelButton = (GlueTextButtonFrame) rootFrame
				.getFrameByName("AllianceCancelButton", 0);
		cancelButton.setOnClick(() -> setVisible(false));
		// Melee victory (Blizzard.j MeleeCheckForVictors) reads this as the player's allied victory state.
		this.alliedVictory = (CheckBoxFrame) rootFrame.getFrameByName("AlliedVictoryCheckBox", 0);
		this.underRows = new UIFrame[] { this.alliedVictory, acceptButton, cancelButton };
		this.scrollBar = (ScrollBarFrame) rootFrame.getFrameByName("AllianceDialogScrollBar", 0);
		if (this.scrollBar != null) {
			this.scrollBar.setVisible(false);
			this.scrollBar.setStepSize(1);
			// As in a list box, the value counts the rows hidden below the shown ones.
			this.scrollBar.setChangeListener((gameUI, viewport,
					value) -> showFrom(this.scrollBar.getMaxValue() - value));
		}
		this.container.setVisible(false);
	}

	public UIFrame getFrame() {
		return this.container;
	}

	public boolean isVisible() {
		return this.container.isVisible();
	}

	public boolean contains(final float uiX, final float uiY) {
		return isVisible() && ((AbstractRenderableFrame) this.dialog).getRenderBounds().contains(uiX, uiY);
	}

	/**
	 * The original greys the Allies button out when the local player has nobody to deal with, for instance alone on the
	 * map.
	 */
	public boolean isAvailable() {
		if (!this.simulationThreaded.getAsBoolean()) {
			return computeAvailable();
		}
		// Asked every frame; the players' slots change rarely, so the simulation is looked at only now and then, and
		// only between two steps: a frame that finds one running asks again on the next.
		final long now = System.nanoTime();
		if ((now - this.availableCheckedAt) >= AVAILABLE_RECHECK_NANOS) {
			if (this.availabilityHold.test(() -> this.availableShown = computeAvailable())) {
				this.availableCheckedAt = now;
			}
		}
		return this.availableShown;
	}

	/** How the look at the slots is made: between two steps only, saying whether the action ran. */
	public void setAvailabilityHold(final java.util.function.Predicate<Runnable> hold) {
		this.availabilityHold = hold;
	}

	/**
	 * Reads of the simulation from the render thread (the dialog's own state is the render side's) go through this
	 * hold; the default runs them at once, with the simulation on the render thread.
	 */
	public void setSimulationHold(final java.util.function.Consumer<Runnable> hold,
			final java.util.function.BooleanSupplier threaded) {
		this.simulationHold = hold;
		this.simulationThreaded = threaded;
	}

	/** In a LAN game each player's delay stands at the end of its name. */
	public void setDelays(final IntUnaryOperator delays) {
		this.delays = delays;
		for (final Row row : this.rows) {
			row.addDelay();
		}
	}

	/** Every frame of the game's interface: the delays go on being measured while the window is open. */
	void updateDelays() {
		if ((this.delays == null) || !isVisible()) {
			return;
		}
		for (final Row row : this.listed) {
			if (row.delayShown != this.delays.applyAsInt(row.other.getId())) {
				row.showDelay();
				row.showName();
				row.slot.positionBounds(this.rootFrame, this.uiViewport);
			}
		}
	}

	private Texture delayMark(final int ms) {
		final int step = LanDelay.step(ms);
		if (this.delayMarks[step] == null) {
			final int height = 30;
			final int width = Math.round(height * LanDelayMark.ASPECT);
			final Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
			for (int bar = 0; bar < LanDelayMark.BARS; bar++) {
				final int argb = LanDelayMark.color(bar, ms);
				final int tall = Math.round(height * LanDelayMark.height(bar));
				pixmap.setColor((argb << 8) | (argb >>> 24));
				pixmap.fillRectangle(Math.round(width * LanDelayMark.left(bar)), height - tall,
						Math.round(width * LanDelayMark.BAR_WIDTH), tall);
			}
			this.delayMarks[step] = SessionResources.track(new Texture(pixmap));
			pixmap.dispose();
		}
		return this.delayMarks[step];
	}

	private boolean computeAvailable() {
		if (this.campaign || (this.localPlayer.getSlotState() != CPlayerSlotState.PLAYING)
				|| this.localPlayer.isObserver()) {
			return false;
		}
		for (final Row row : this.rows) {
			if (row.isInGame()) {
				return true;
			}
		}
		return false;
	}


	/** Fills and lays out the rows behind the loading screen, which the first opening did in one frame. */
	void prepare() {
		setVisible(true);
		setVisible(false);
	}

	public void setVisible(final boolean visible) {
		if (visible) {
			// The names are cut to the room beside them, which is known once the frames have their places.
			this.container.positionBounds(this.rootFrame, this.uiViewport);
			this.simulationHold.accept(this::showRows);
		}
		this.container.setVisible(visible);
		this.container.positionBounds(this.rootFrame, this.uiViewport);
		if (visible) {
			placeRows();
		}
	}

	/** The rows that fit between the title and the topmost thing under them; the FDF gives no number of rows. */
	private int rowsThatFit() {
		final Rectangle window = ((AbstractRenderableFrame) this.dialog).getRenderBounds();
		final float top = window.y + window.height + GameUI.convertY(this.uiViewport, FIRST_ROW_TOP);
		float bottom = window.y;
		for (final UIFrame frame : this.underRows) {
			final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
			if ((at.y + at.height) < top) {
				bottom = Math.max(bottom, at.y + at.height);
			}
		}
		return Math.max(1, (int) (((top - bottom) / GameUI.convertY(this.uiViewport, ROW_HEIGHT)) + 0.01f));
	}

	private void placeRows() {
		final int shown = rowsThatFit();
		final int hidden = Math.max(0, this.listed.size() - shown);
		showFrom(0);
		if (this.scrollBar != null) {
			this.scrollBar.setVisible(hidden > 0);
			if (hidden > 0) {
				placeScrollBar(shown);
				this.scrollBar.setRange(hidden, hidden);
			}
		}
		this.container.positionBounds(this.rootFrame, this.uiViewport);
	}

	/** Beside the shown rows, in the middle of what is free there: the FDF gives the bar no place. */
	private void placeScrollBar(final int shown) {
		final Rectangle window = ((AbstractRenderableFrame) this.dialog).getRenderBounds();
		final Rectangle last = this.listed.get(0).lumberField.getRenderBounds();
		final float free = (window.x + window.width) - (last.x + last.width);
		this.scrollBar.setHeight(GameUI.convertY(this.uiViewport, shown * ROW_HEIGHT));
		this.scrollBar.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this.dialog, FramePoint.TOPRIGHT,
				-Math.max(0, (free - this.scrollBar.getAssignedWidth()) / 2),
				GameUI.convertY(this.uiViewport, FIRST_ROW_TOP)));
	}

	private void showFrom(final int first) {
		this.firstRow = first;
		final int shown = rowsThatFit();
		for (int i = 0; i < this.listed.size(); i++) {
			final Row row = this.listed.get(i);
			final int line = i - first;
			row.slot.setVisible((line >= 0) && (line < shown));
			if (row.slot.isVisible()) {
				row.moveTo(line);
				row.slot.positionBounds(this.rootFrame, this.uiViewport);
			}
		}
	}

	/** Moves the list by rows, positive for later ones; false when the point is not on the window or all rows show. */
	public boolean scroll(final float uiX, final float uiY, final int rowCount) {
		final int hidden = this.listed.size() - rowsThatFit();
		if (!contains(uiX, uiY) || (hidden <= 0)) {
			return false;
		}
		final int first = Math.max(0, Math.min(hidden, this.firstRow + rowCount));
		if (this.scrollBar != null) {
			this.scrollBar.setValue(this.rootFrame, this.uiViewport, hidden - first);
		}
		else {
			showFrom(first);
		}
		return true;
	}

	private void showRows() {
		{
			this.listed.clear();
			for (final Row row : this.rows) {
				if (row.isInGame()) {
					this.listed.add(row);
					row.refresh();
				}
				else {
					row.slot.setVisible(false);
				}
			}
			final boolean victory = this.localPlayer.getPlayerState(this.simulation, CPlayerState.ALLIED_VICTORY) != 0;
			if ((victory == this.victoryShown) || !isOnItsWay(this.victorySentTick)) {
				this.victorySentTick = -1;
				this.victoryShown = victory;
			}
			this.alliedVictory.setChecked(this.victoryShown);
			this.alliedVictory.setEnabled(!this.simulation.isAllianceChangesLocked());
		}
	}

	/**
	 * A click on a row's gold or lumber field: the left button (a tap) adds to the amount to send, the right button (a
	 * long press) takes away, and Shift doubles the step, as in the original game.
	 */
	public boolean tradeClick(final float uiX, final float uiY, final boolean decrease, final boolean largeStep) {
		if (!isVisible()) {
			return false;
		}
		final boolean[] handled = new boolean[1];
		this.simulationHold.accept(() -> handled[0] = tradeClickHeld(uiX, uiY, decrease, largeStep));
		return handled[0];
	}

	/** Whether a row's gold or lumber field is at the point; of the frames alone, so it needs no hold. */
	public boolean isOverTradeField(final float uiX, final float uiY) {
		if (!isVisible()) {
			return false;
		}
		for (final Row row : this.rows) {
			if (row.slot.isVisible() && (row.goldField.getRenderBounds().contains(uiX, uiY)
					|| row.lumberField.getRenderBounds().contains(uiX, uiY))) {
				return true;
			}
		}
		return false;
	}

	private boolean tradeClickHeld(final float uiX, final float uiY, final boolean decrease,
			final boolean largeStep) {
		final int step = largeStep ? this.simulation.getGameplayConstants().getTradingIncLarge()
				: this.simulation.getGameplayConstants().getTradingIncSmall();
		for (final Row row : this.rows) {
			if (!row.slot.isVisible() || !row.isInGame() || !row.canTrade()) {
				continue;
			}
			if (row.goldField.getRenderBounds().contains(uiX, uiY)) {
				row.gold = changeAmount(row.gold, decrease ? -step : step, this.localPlayer.getGold() - sentGold(row));
				row.updateTradeTexts();
				return true;
			}
			if (row.lumberField.getRenderBounds().contains(uiX, uiY)) {
				row.lumber = changeAmount(row.lumber, decrease ? -step : step,
						this.localPlayer.getLumber() - sentLumber(row));
				row.updateTradeTexts();
				return true;
			}
		}
		return false;
	}

	private static int changeAmount(final int amount, final int change, final int available) {
		return Math.max(0, Math.min(amount + change, Math.max(0, available)));
	}

	private int sentGold(final Row except) {
		int total = 0;
		for (final Row row : this.rows) {
			if (row != except) {
				total += row.gold;
			}
		}
		return total;
	}

	private int sentLumber(final Row except) {
		int total = 0;
		for (final Row row : this.rows) {
			if (row != except) {
				total += row.lumber;
			}
		}
		return total;
	}

	private void apply() {
		this.simulationHold.accept(this::applyHeld);
	}

	/** Whether a choice sent in this step, -1 for none, may not have reached the simulation yet. */
	private boolean isOnItsWay(final int sentTick) {
		return (sentTick != -1) && ((this.simulation.getGameTurnTick() - sentTick) <= SENT_TICKS);
	}

	private void applyHeld() {
		for (final Row row : this.rows) {
			if (row.isInGame()) {
				row.apply();
			}
		}
		final boolean victory = this.alliedVictory.isChecked();
		if (victory != this.victoryShown) {
			this.commandListener.setAlliedVictory(victory);
			this.victoryShown = victory;
			this.victorySentTick = this.simulation.getGameTurnTick();
		}
	}

	private final class Row {
		private final CPlayer other;
		private final UIFrame slot;
		private final CheckBoxFrame ally;
		private final CheckBoxFrame vision;
		private final CheckBoxFrame units;
		private final AbstractRenderableFrame goldField;
		private final AbstractRenderableFrame lumberField;
		private final StringFrame goldText;
		private final StringFrame lumberText;
		private final StringFrame nameLabel;
		private StringFrame delayText;
		private TextureFrame delayMark;
		private int delayShown;
		private boolean allyShown;
		private boolean visionShown;
		private boolean unitsShown;
		/** The step in which what is shown was sent, or -1: until it arrives the simulation still has the old state. */
		private int sentTick = -1;
		private int gold;
		private int lumber;

		private Row(final CPlayer other) {
			this.other = other;
			final int context = other.getId();
			this.slot = MeleeAllianceDialog.this.rootFrame.createFrame("AllianceSlot",
					MeleeAllianceDialog.this.container, 0, context);
			moveTo(MeleeAllianceDialog.this.rows.size());
			MeleeAllianceDialog.this.container.add(this.slot);
			final GameUI rootFrame = MeleeAllianceDialog.this.rootFrame;
			((BackdropFrame) rootFrame.getFrameByName("ColorBackdrop", context))
					.setBackground(rootFrame.loadTeamColorTexture(other.getColor()));
			this.nameLabel = (StringFrame) rootFrame.getFrameByName("PlayerNameLabel", context);
			this.ally = (CheckBoxFrame) rootFrame.getFrameByName("AllyCheckBox", context);
			this.vision = (CheckBoxFrame) rootFrame.getFrameByName("VisionCheckBox", context);
			this.units = (CheckBoxFrame) rootFrame.getFrameByName("UnitsCheckBox", context);
			this.ally.setOnClick(this::updateEnabled);
			this.goldField = (AbstractRenderableFrame) rootFrame.getFrameByName("GoldBackdrop", context);
			this.lumberField = (AbstractRenderableFrame) rootFrame.getFrameByName("LumberBackdrop", context);
			this.goldText = (StringFrame) rootFrame.getFrameByName("GoldText", context);
			this.lumberText = (StringFrame) rootFrame.getFrameByName("LumberText", context);
			updateTradeTexts();
		}

		/** The name ends before the box beside it, or before the delay that stands there. */
		private void showName() {
			final float gap = GameUI.convertX(MeleeAllianceDialog.this.uiViewport, NAME_GAP);
			final float delay = this.delayShown == 0 ? 0
					: this.delayMark.getAssignedWidth() + this.delayText.getPredictedViewportWidth() + (2 * gap);
			FrameTextFit.line(MeleeAllianceDialog.this.rootFrame, this.nameLabel, this.other.getName(),
					this.ally.getFramePointX(FramePoint.LEFT) - this.nameLabel.getFramePointX(FramePoint.LEFT) - delay
							- gap);
		}

		private void addDelay() {
			final GameUI root = MeleeAllianceDialog.this.rootFrame;
			final Viewport viewport = MeleeAllianceDialog.this.uiViewport;
			final int player = this.other.getId();
			final float gap = GameUI.convertX(viewport, NAME_GAP);
			this.delayMark = root.createTextureFrame("SmashAllianceDelayMark" + player, this.slot, false, null);
			this.delayMark.setWidth(GameUI.convertX(viewport, DELAY_MARK_HEIGHT * LanDelayMark.ASPECT));
			this.delayMark.setHeight(GameUI.convertY(viewport, DELAY_MARK_HEIGHT));
			this.delayMark.addSetPoint(new SetPoint(FramePoint.RIGHT, this.ally, FramePoint.LEFT, -gap, 0));
			this.delayText = root.createStringFrame("SmashAllianceDelay" + player, this.slot, Color.WHITE,
					TextJustify.RIGHT, TextJustify.MIDDLE, DELAY_FONT_SIZE);
			this.delayText.addSetPoint(new SetPoint(FramePoint.RIGHT, this.delayMark, FramePoint.LEFT, -gap, 0));
			for (final UIFrame frame : new UIFrame[] { this.delayMark, this.delayText }) {
				root.remove(frame);
				((AbstractUIFrame) this.slot).add(frame);
				frame.setVisible(false);
			}
		}

		private void showDelay() {
			if (MeleeAllianceDialog.this.delays == null) {
				return;
			}
			this.delayShown = MeleeAllianceDialog.this.delays.applyAsInt(this.other.getId());
			this.delayMark.setVisible(this.delayShown > 0);
			this.delayText.setVisible(this.delayShown > 0);
			if (this.delayShown > 0) {
				this.delayMark.setTexture(delayMark(this.delayShown));
				MeleeAllianceDialog.this.rootFrame.setText(this.delayText, LauncherText.inGame("lan_delay", this.delayShown));
			}
		}

		private void moveTo(final int rowIndex) {
			this.slot.addSetPoint(new SetPoint(FramePoint.TOPLEFT, MeleeAllianceDialog.this.dialog, FramePoint.TOPLEFT,
					GameUI.convertX(MeleeAllianceDialog.this.uiViewport, FIRST_ROW_LEFT),
					GameUI.convertY(MeleeAllianceDialog.this.uiViewport, FIRST_ROW_TOP - (rowIndex * ROW_HEIGHT))));
		}

		private boolean isInGame() {
			return (this.other.getSlotState() == CPlayerSlotState.PLAYING) && !this.other.isObserver();
		}

		private boolean canTrade() {
			final CSimulation simulation = MeleeAllianceDialog.this.simulation;
			final boolean[] result = new boolean[1];
			MeleeAllianceDialog.this.simulationHold.accept(() -> result[0] = !simulation.isResourceTradingLocked()
					&& (!simulation.isResourceTradingAlliesOnly() || this.ally.isChecked()));
			return result[0];
		}

		private void updateTradeTexts() {
			MeleeAllianceDialog.this.rootFrame.setText(this.goldText, Integer.toString(this.gold));
			MeleeAllianceDialog.this.rootFrame.setText(this.lumberText, Integer.toString(this.lumber));
		}

		private void refresh() {
			showDelay();
			// A script renames players, and a loaded game's names are read after the dialog is built.
			showName();
			this.gold = 0;
			this.lumber = 0;
			updateTradeTexts();
			final CPlayer local = MeleeAllianceDialog.this.localPlayer;
			final int otherIndex = this.other.getId();
			final boolean ally = local.hasAlliance(otherIndex, CAllianceType.PASSIVE);
			final boolean vision = local.hasAlliance(otherIndex, CAllianceType.SHARED_VISION);
			final boolean units = local.hasAlliance(otherIndex, CAllianceType.SHARED_CONTROL);
			if (!isOnItsWay(this.sentTick) || ((ally == this.allyShown) && (vision == this.visionShown)
					&& (units == this.unitsShown))) {
				this.sentTick = -1;
				this.allyShown = ally;
				this.visionShown = vision;
				this.unitsShown = units;
			}
			this.ally.setChecked(this.allyShown);
			this.vision.setChecked(this.visionShown);
			this.units.setChecked(this.unitsShown);
			this.ally.setEnabled(!MeleeAllianceDialog.this.simulation.isAllianceChangesLocked());
			updateEnabled();
		}

		// Vision and units can only be shared with an ally, as in the original game.
		private void updateEnabled() {
			this.vision.setEnabled(this.ally.isChecked());
			this.units.setEnabled(this.ally.isChecked());
			final boolean canTrade = canTrade();
			if (!canTrade) {
				this.gold = 0;
				this.lumber = 0;
				updateTradeTexts();
			}
			this.goldText.setColor(canTrade ? Color.WHITE : Color.GRAY);
			this.lumberText.setColor(canTrade ? Color.WHITE : Color.GRAY);
		}

		private void apply() {
			final CPlayerUnitOrderListener commands = MeleeAllianceDialog.this.commandListener;
			final int otherIndex = this.other.getId();
			final boolean allied = this.ally.isChecked();
			// Only what the player changed is set: a script's partial alliance stays as it is on a plain Accept.
			if (allied != this.allyShown) {
				for (final CAllianceType type : ALLY_TYPES) {
					commands.setAlliance(otherIndex, type.ordinal(), allied);
				}
			}
			final boolean shareVision = allied && this.vision.isChecked();
			if (shareVision != this.visionShown) {
				commands.setAlliance(otherIndex, CAllianceType.SHARED_VISION.ordinal(), shareVision);
			}
			final boolean shareUnits = allied && this.units.isChecked();
			if (shareUnits != this.unitsShown) {
				commands.setAlliance(otherIndex, CAllianceType.SHARED_CONTROL.ordinal(), shareUnits);
				if (MeleeAllianceDialog.this.simulation.isSharedAdvancedControl()) {
					commands.setAlliance(otherIndex, CAllianceType.SHARED_ADVANCED_CONTROL.ordinal(), shareUnits);
				}
			}
			if ((allied != this.allyShown) || (shareVision != this.visionShown) || (shareUnits != this.unitsShown)) {
				this.allyShown = allied;
				this.visionShown = shareVision;
				this.unitsShown = shareUnits;
				this.sentTick = MeleeAllianceDialog.this.simulation.getGameTurnTick();
			}
			if ((this.gold > 0) || (this.lumber > 0)) {
				commands.transferResources(otherIndex, this.gold, this.lumber);
			}
		}
	}
}
