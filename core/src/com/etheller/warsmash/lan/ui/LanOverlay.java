package com.etheller.warsmash.lan.ui;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.lan.LanText;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeChat;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

import net.warsmash.lan.protocol.LanProtocol;

/**
 * The window of a LAN game that waits: who is waited for and why, for how long, and what the others may do about it
 * (go on without them, claim the victory), or that the host is gone. It is built from the same frames as a map
 * script's dialog, so it looks and takes clicks like one. The rules of when it shows and what it offers are
 * {@link LanPlay}'s; this class only draws them. Also moves the lines about players who left into the game's
 * message area.
 */
public final class LanOverlay {
	/** The game's interface, as far as the window needs it. */
	public interface Host {
		/** A line for the game's message area. */
		void showLine(String line);

		/** A line a referee or an observer said. */
		void showChat(LanPlay.WatcherChat chat);

		/** The player leaves the game (the window of a lost host offers it). */
		void leave();
	}


	/** The window's text and buttons keep this far from the frame's inner edge, in the interface's 0.8 x 0.6 units. */
	private static final float TEXT_PADDING = 0.022f;
	private static final float TEXT_SLACK = 0.012f;
	private static final float BUTTON_PADDING = 0.02f;
	private static final float MAX_WIDTH = 0.64f;
	private final GameUI rootFrame;
	private final Viewport viewport;
	private final LanPlay play;
	private final Host host;
	private SimpleFrame frame;
	private StringFrame text;
	private GlueTextButtonFrame continueButton;
	private StringFrame continueLabel;
	private GlueTextButtonFrame claimButton;
	private StringFrame claimLabel;
	private UIFrame lastComponent;
	private float minWidth;
	private float titleInset;
	private float minButtonWidth;
	private float shownWidth;
	private String shownLayout = "";
	private String shownText = "";
	private String shownContinue = "";
	private String shownClaim = "";

	public LanOverlay(final GameUI rootFrame, final Viewport viewport, final LanPlay play, final Host host) {
		this.rootFrame = rootFrame;
		this.viewport = viewport;
		this.play = play;
		this.host = host;
	}

	/** Every frame of the game's interface. */
	public void update(final float deltaTime) {
		String line;
		while ((line = this.play.pollMessage()) != null) {
			this.host.showLine(line);
		}
		LanPlay.WatcherChat chat;
		while ((chat = this.play.pollChat()) != null) {
			this.host.showChat(chat);
		}
		final LanPlay.Window window = this.play.window();
		if (window == null) {
			close();
			return;
		}
		final String layout = layoutOf(window);
		if (!layout.equals(this.shownLayout) || (this.shownWidth != this.viewport.getWorldWidth())) {
			build(window, layout);
		}
		refresh(window);
	}

	public boolean isShown() {
		return this.frame != null;
	}

	/** What decides which frames the window has; the texts change under the same frames. */
	static String layoutOf(final LanPlay.Window window) {
		return (window.cannotSync ? "sync" : window.rejoinPercent >= 0 ? "rejoin"
				: window.migrating ? "migrating" : window.hostLost ? "host" : window.loading ? "loading"
						: window.absentOnly ? "absent" : "wait")
				+ ":" + window.rows.size() + ":"
				+ (window.continueInSeconds >= 0) + ":" + (window.claimInSeconds >= 0);
	}

	static String reasonText(final int reason) {
		switch (reason) {
		case LanProtocol.LAG_BACKGROUND:
			return LauncherText.inGame("lan_wait_background");
		case LanProtocol.LAG_RECONNECTING:
			return LauncherText.inGame("lan_wait_reconnecting");
		case LanProtocol.LAG_MIGRATING:
			return LauncherText.inGame("lan_wait_migrating");
		default:
			return LauncherText.inGame("lan_wait_not_responding");
		}
	}

	/** The text of the window, with the players' names in their colors. */
	static String textOf(final LanPlay.Window window) {
		final StringBuilder b = new StringBuilder();
		if (window.cannotSync) {
			return LanText.cannotSync();
		}
		if (window.rejoinPercent >= 0) {
			return LauncherText.inGame("lan_rejoining", window.rejoinPercent, window.rejoinTime);
		}
		if (window.migrating) {
			return LauncherText.inGame("lan_wait_host_migration");
		}
		if (window.hostLost) {
			return LauncherText.inGame("lan_wait_host_left") + "|n" + LauncherText.inGame("lan_wait_cannot_go_on");
		}
		if (window.loading) {
			b.append(LauncherText.inGame("lan_wait_players_load"));
			for (final LanPlay.Row row : window.rows) {
				b.append("|n").append(LauncherText.inGame("lan_wait_loading", nameOf(row), row.loadPercent));
			}
			return b.toString();
		}
		if (window.absentOnly) {
			return LauncherText.inGame("lan_wait_absent");
		}
		b.append(LauncherText.inGame("lan_wait_players"));
		for (final LanPlay.Row row : window.rows) {
			b.append("|n").append(LauncherText.inGame("lan_wait_row", nameOf(row), reasonText(row.reason),
					(int) (row.waitedMs / 1000)));
		}
		return b.toString();
	}

	private static String nameOf(final LanPlay.Row row) {
		return "|cff" + MeleeChat.playerTextHex(row.color) + row.name + "|r";
	}

	static String continueLabelOf(final LanPlay.Window window) {
		final String label = LauncherText.inGame("lan_wait_continue");
		return window.canContinue() ? label : LauncherText.inGame("lan_wait_count", label, window.continueInSeconds);
	}

	static String claimLabelOf(final LanPlay.Window window) {
		final String label = LauncherText.inGame("lan_wait_claim");
		return window.canClaim() ? label : LauncherText.inGame("lan_wait_count", label, window.claimInSeconds);
	}

	/** Takes the window off the screen, if it is on it. */
	public void close() {
		if (this.frame != null) {
			Log.warn("LAN: the waiting window is closed");
			this.rootFrame.remove(this.frame);
			this.frame = null;
			this.text = null;
			this.continueButton = null;
			this.lastComponent = null;
			this.claimButton = null;
			this.shownLayout = "";
		}
	}

	private void build(final LanPlay.Window window, final String layout) {
		close();
		this.shownLayout = layout;
		Log.warn("LAN: the waiting window shows " + layout);
		this.shownText = "";
		this.shownContinue = "";
		this.shownClaim = "";
		// Made as a map script makes a dialog, so that the frames are the ones the game's input already takes clicks on.
		this.frame = (SimpleFrame) this.rootFrame.createFrame("ScriptDialog", this.rootFrame, 0, 0);
		this.rootFrame.placeOverPlain(this.frame);
		this.frame.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, GameUI.convertY(this.viewport, -0.05f)));
		this.text = (StringFrame) this.rootFrame.getFrameByName("ScriptDialogText", 0);
		this.rootFrame.setText(this.text, textOf(window));
		this.shownText = textOf(window);
		this.frame.positionBounds(this.rootFrame, this.viewport);
		this.minWidth = this.frame.getAssignedWidth();
		this.titleInset = this.frame.getFramePointY(FramePoint.TOP) - this.text.getFramePointY(FramePoint.TOP);
		this.minButtonWidth = 0;
		UIFrame last = this.text;
		if (window.hostLost || window.migrating || window.cannotSync) {
			last = addButton(last, LauncherText.inGame("lan_wait_leave"), () -> this.host.leave(), false);
		}
		else {
			if (window.continueInSeconds >= 0) {
				last = addButton(last, continueLabelOf(window), () -> this.play.continueWithout(), true);
			}
			if (window.claimInSeconds >= 0) {
				last = addButton(last, claimLabelOf(window), () -> this.play.claimVictory(), false);
			}
		}
		fit();
		this.shownWidth = this.viewport.getWorldWidth();
		this.frame.setVisible(true);
	}

	private UIFrame addButton(final UIFrame above, final String label, final Runnable onClick,
			final boolean isContinue) {
		final GlueTextButtonFrame button = (GlueTextButtonFrame) this.rootFrame.createFrame("ScriptDialogButton",
				this.frame, 0, 0);
		button.setHeight(GameUI.convertY(this.viewport, CScriptDialog.BUTTON_HEIGHT));
		final StringFrame buttonLabel = (StringFrame) this.rootFrame.getFrameByName("ScriptDialogButtonText", 0);
		this.rootFrame.setText(buttonLabel, label);
		button.addSetPoint(new SetPoint(FramePoint.TOP, above, FramePoint.BOTTOM, 0,
				GameUI.convertY(this.viewport,
				-(above == this.text ? CScriptDialog.FIRST_BUTTON_GAP : CScriptDialog.BUTTON_GAP))));
		this.frame.add(button);
		button.positionBounds(this.rootFrame, this.viewport);
		if (this.minButtonWidth == 0) {
			this.minButtonWidth = button.getAssignedWidth();
		}
		this.lastComponent = button;
		button.setOnClick(onClick);
		if (isContinue) {
			this.continueButton = button;
			this.continueLabel = buttonLabel;
		}
		else {
			this.claimButton = button;
			this.claimLabel = buttonLabel;
		}
		return button;
	}

	/**
	 * Sizes the box from what it holds: as wide as the widest text line or button label needs, plus the same padding
	 * left and right for the text and the buttons, never narrower than the frame's own width and never wider than a
	 * share of the screen (a longer text wraps inside the frame); then places the buttons and fits the height.
	 */
	private void fit() {
		final float pad = GameUI.convertX(this.viewport, TEXT_PADDING);
		final float cap = GameUI.convertX(this.viewport, MAX_WIDTH);
		final UIFrame[] buttons = { this.continueButton, this.claimButton };
		final StringFrame[] labels = { this.continueLabel, this.claimLabel };
		this.text.clearFramePointAssignments();
		this.text.setWidth(cap - (2 * pad));
		this.text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.frame, FramePoint.TOPLEFT, pad, -this.titleInset));
		this.rootFrame.setText(this.text, this.shownText);
		// A line that fills the width exactly would wrap on the rounding of the glyph widths.
		float content = this.text.getPredictedViewportWidth() + GameUI.convertX(this.viewport, TEXT_SLACK);
		final float buttonPad = GameUI.convertX(this.viewport, BUTTON_PADDING);
		for (int i = 0; i < buttons.length; i++) {
			if (buttons[i] != null) {
				content = Math.max(content, labels[i].getPredictedViewportWidth() + (2 * buttonPad) - (2 * pad));
			}
		}
		final float boxWidth = Math.min(cap, Math.max(this.minWidth, content + (2 * pad)));
		final float inner = boxWidth - (2 * pad);
		this.frame.setWidth(boxWidth);
		this.frame.positionBounds(this.rootFrame, this.viewport);
		this.text.setWidth(inner);
		this.rootFrame.setText(this.text, this.shownText);
		for (int i = 0; i < buttons.length; i++) {
			if (buttons[i] != null) {
				final float labelWidth = labels[i].getPredictedViewportWidth() + (2 * buttonPad);
				((GlueTextButtonFrame) buttons[i]).setWidth(Math.min(inner, Math.max(this.minButtonWidth, labelWidth)));
			}
		}
		this.text.positionBounds(this.rootFrame, this.viewport);
		for (final UIFrame button : buttons) {
			if (button != null) {
				button.positionBounds(this.rootFrame, this.viewport);
			}
		}
		CScriptDialog.fitBox(this.rootFrame, this.viewport, this.frame, this.text, this.lastComponent != null
				? this.lastComponent : this.text, true);
	}

	private void refresh(final LanPlay.Window window) {
		final String content = textOf(window);
		if (!content.equals(this.shownText) && this.text != null) {
			this.shownText = content;
			this.rootFrame.setText(this.text, content);
			// A longer line can wrap, which moves the buttons.
			fit();
		}
		if (this.continueButton != null && window.continueInSeconds >= 0) {
			final String label = continueLabelOf(window);
			if (!label.equals(this.shownContinue)) {
				this.shownContinue = label;
				this.rootFrame.setText(this.continueLabel, label);
			}
			this.continueButton.setEnabled(window.canContinue());
		}
		if (this.claimButton != null && window.claimInSeconds >= 0) {
			final String label = claimLabelOf(window);
			if (!label.equals(this.shownClaim)) {
				this.shownClaim = label;
				this.rootFrame.setText(this.claimLabel, label);
			}
			this.claimButton.setEnabled(window.canClaim());
		}
	}
}
