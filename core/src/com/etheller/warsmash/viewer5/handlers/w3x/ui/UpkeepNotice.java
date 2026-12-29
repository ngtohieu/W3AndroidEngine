package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.units.Element;

/**
 * The large text under the clock that tells of a new upkeep level, for as long as the interface's other lines stand.
 * Measured on 1.29: it comes with every change, also to a lower level, and not when a game begins.
 */
final class UpkeepNotice {
	private static final int UNKNOWN = -1;
	private static final float WIDTH = 0.4f;
	private static final float SHADOW = 0.001f;

	private final MeleeUI ui;
	private StringFrame text;
	private int playerIndex = UNKNOWN;
	private int level = UNKNOWN;
	private long fadeTime;
	private long expireTime;

	UpkeepNotice(final MeleeUI ui) {
		this.ui = ui;
	}

	void create() {
		final Element fontHeights = this.ui.war3MapViewer.miscData.get("FontHeights");
		final float height = fontHeights.getFieldFloatValue("WorldFrameTopMessage");
		this.text = this.ui.rootFrame.createStringFrame("SmashUpkeepNotice", this.ui.rootFrame, Color.WHITE,
				TextJustify.CENTER, TextJustify.TOP,
				height > 0 ? height : fontHeights.getFieldFloatValue("WorldFrameMessage"));
		this.text.setWidth(GameUI.convertX(this.ui.uiViewport, WIDTH));
		this.text.setFontShadowColor(new Color(0f, 0f, 0f, 0.9f));
		this.text.setFontShadowOffsetX(GameUI.convertX(this.ui.uiViewport, SHADOW));
		this.text.setFontShadowOffsetY(GameUI.convertY(this.ui.uiViewport, -SHADOW));
		this.text.setVisible(false);
	}

	/**
	 * @param shownPlayer the player whose resources the bar shows
	 * @param shownLevel  the upkeep level of that player, negative while it is not known
	 */
	void update(final int shownPlayer, final int shownLevel, final long now) {
		if (shownLevel >= 0) {
			follow(shownPlayer, shownLevel, now);
		}
		final boolean shown = (now <= this.expireTime) && this.ui.timeIndicator.isVisible();
		if (shown != this.text.isVisible()) {
			this.text.setVisible(shown);
		}
		if (shown && (now > this.fadeTime)) {
			this.text.setAlpha((this.expireTime - now) / (float) MeleeUIMessages.WORLD_FRAME_MESSAGE_FADE_DURATION);
		}
	}

	private void follow(final int shownPlayer, final int shownLevel, final long now) {
		if ((shownLevel == this.level) && (shownPlayer == this.playerIndex)) {
			return;
		}
		// Another player's resources shown by a replay are no change of the level.
		final boolean told = (this.level != UNKNOWN) && (shownPlayer == this.playerIndex);
		this.playerIndex = shownPlayer;
		this.level = shownLevel;
		if (told && !this.ui.war3MapViewer.isFastForwarding() && !this.ui.war3MapViewer.isObserverView()) {
			show(now);
		}
	}

	private void show(final long now) {
		float top = GameUI.convertY(this.ui.uiViewport, -MeleeUI.CLOCK_HEIGHT);
		final float arenaBar = this.ui.arenaBarBottom();
		if (!Float.isNaN(arenaBar)) {
			top = Math.min(top, arenaBar - this.ui.consoleUI.getFramePointY(FramePoint.TOP));
		}
		this.text.addSetPoint(new SetPoint(FramePoint.TOP, this.ui.consoleUI, FramePoint.TOP, 0, top));
		this.text.setColor(new Color(MeleeUITeamResources.upkeepColor(this.level)));
		this.ui.rootFrame.setDecoratedText(this.text, MeleeUIMenus.upkeepKey(this.level));
		this.text.setHeight(this.text.getPredictedViewportHeight());
		this.text.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		this.text.setAlpha(1);
		this.fadeTime = now + MeleeUIMessages.WORLD_FRAME_MESSAGE_FADEOUT_MILLIS;
		this.expireTime = this.fadeTime + MeleeUIMessages.WORLD_FRAME_MESSAGE_FADE_DURATION;
	}
}
