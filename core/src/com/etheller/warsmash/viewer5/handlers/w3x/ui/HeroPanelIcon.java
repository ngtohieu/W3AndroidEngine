package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Objects;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;

/** A place in a hero's window, or a button that opens one: a frame with a picture or a few letters in it. */
final class HeroPanelIcon extends AbstractRenderableFrame implements ClickableActionFrame {
	interface Listener {
		void clicked(HeroPanelIcon icon, int button);

		/** The pointer that is held down on the button is at the point. */
		void dragged(HeroPanelIcon icon, float x, float y);
	}

	/** How much of the button the edge around the picture takes. */
	private static final float EDGE = 0.07f;
	private static final float NUMBER_SIZE = 0.4f;

	private final Listener listener;
	private final ArenaShopWindow.Backdrop art;
	private final TextureFrame highlight;
	private final TextureFrame numberBack;
	private final SingleStringFrame number;
	private final SingleStringFrame label;
	/** What the button stands for, as its owner counts. */
	int place;
	private Texture texture;
	private float light = 1;
	private String toolTip;
	private String uberTip;
	private boolean down;
	private int shownNumber = -1;
	private String shownLabel = "";

	/** @param art the empty place, null for letters alone, which take no press */
	HeroPanelIcon(final String name, final UIFrame parent, final Listener listener, final ArenaShopWindow.Backdrop art,
			final TextureFrame highlight, final TextureFrame numberBack, final SingleStringFrame number,
			final SingleStringFrame label) {
		super(name, parent);
		this.listener = listener;
		this.art = art;
		this.highlight = highlight;
		this.numberBack = numberBack;
		this.number = number;
		this.label = label;
		highlight.addSetPoint(new SetPoint(FramePoint.CENTER, this, FramePoint.CENTER, 0, 0));
		numberBack.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this, FramePoint.BOTTOMRIGHT, 0, 0));
		number.addSetPoint(new SetPoint(FramePoint.CENTER, numberBack, FramePoint.CENTER, 0, 0));
		label.addSetPoint(new SetPoint(FramePoint.CENTER, this, FramePoint.CENTER, 0, 0));
		highlight.setVisible(false);
		setNumber(0);
		setLabel(null);
	}

	void setSize(final float width, final float height) {
		setWidth(width);
		setHeight(height);
		this.highlight.setWidth(width);
		this.highlight.setHeight(height);
		this.numberBack.setWidth(height * NUMBER_SIZE);
		this.numberBack.setHeight(height * NUMBER_SIZE);
		this.number.setWidth(height * NUMBER_SIZE);
		this.number.setHeight(height * NUMBER_SIZE);
		this.label.setWidth(width);
		this.label.setHeight(height);
	}

	/** @param light how bright the picture is, 1 for as it is */
	void setPicture(final Texture texture, final float light) {
		this.texture = texture;
		this.light = light;
	}

	Texture getPicture() {
		return this.texture;
	}

	float getLight() {
		return this.light;
	}

	void setHighlighted(final boolean highlighted) {
		this.highlight.setVisible(highlighted);
	}

	boolean isHighlighted() {
		return this.highlight.isVisible();
	}

	/** The number in the corner; none below 1. */
	void setNumber(final int number) {
		if (number == this.shownNumber) {
			return;
		}
		this.shownNumber = number;
		this.numberBack.setVisible(number > 0);
		this.number.setVisible(number > 0);
		if (number > 0) {
			this.number.setText(Integer.toString(number));
		}
	}

	void setLabel(final String text) {
		if (Objects.equals(text, this.shownLabel)) {
			return;
		}
		this.shownLabel = text;
		this.label.setVisible(text != null);
		if (text != null) {
			this.label.setText(text);
		}
	}

	/** @return whether the tip is another one now */
	boolean setTip(final String toolTip, final String uberTip) {
		final String details = uberTip == null ? "" : uberTip;
		if (Objects.equals(this.toolTip, toolTip) && details.equals(this.uberTip)) {
			return false;
		}
		this.toolTip = toolTip;
		this.uberTip = details;
		return true;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		this.highlight.positionBounds(gameUI, viewport);
		this.numberBack.positionBounds(gameUI, viewport);
		this.number.positionBounds(gameUI, viewport);
		this.label.positionBounds(gameUI, viewport);
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		final float inset = this.renderBounds.height * EDGE * (this.down ? 2 : 1);
		if (this.art != null) {
			this.art.draw(batch, this.renderBounds.x, this.renderBounds.y, this.renderBounds.width,
					this.renderBounds.height);
		}
		if (this.texture != null) {
			batch.setColor(this.light, this.light, this.light, 1);
			batch.draw(this.texture, this.renderBounds.x + inset, this.renderBounds.y + inset,
					this.renderBounds.width - (2 * inset), this.renderBounds.height - (2 * inset));
			batch.setColor(1, 1, 1, 1);
		}
		this.highlight.render(batch, baseFont, glyphLayout);
		this.numberBack.render(batch, baseFont, glyphLayout);
		this.number.render(batch, baseFont, glyphLayout);
		this.label.render(batch, baseFont, glyphLayout);
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		return button == Input.Buttons.MIDDLE ? null : getFrameChildUnderMouse(screenX, screenY);
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		return getFrameChildUnderMouse(screenX, screenY);
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		return isVisible() && (this.art != null) && this.renderBounds.contains(screenX, screenY) ? this : null;
	}

	@Override
	public void onClick(final int button) {
		this.listener.clicked(this, button);
	}

	@Override
	public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
		this.down = true;
	}

	@Override
	public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
		this.down = false;
	}

	@Override
	public void mouseEnter(final GameUI gameUI, final Viewport uiViewport) {
	}

	@Override
	public void mouseExit(final GameUI gameUI, final Viewport uiViewport) {
	}

	@Override
	public void mouseDragged(final GameUI rootFrame, final Viewport uiViewport, final float x, final float y) {
		this.listener.dragged(this, x, y);
	}

	@Override
	public String getSoundKey() {
		return SOUND_KEY_INTERFACE_CLICK;
	}

	@Override
	public String getToolTip() {
		return this.toolTip;
	}

	@Override
	public String getUberTip() {
		return this.uberTip;
	}

	@Override
	public int getToolTipGoldCost() {
		return 0;
	}

	@Override
	public int getToolTipLumberCost() {
		return 0;
	}

	@Override
	public int getToolTipFoodCost() {
		return 0;
	}

	@Override
	public int getToolTipManaCost() {
		return 0;
	}
}
