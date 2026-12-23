package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;

public class GlueButtonFrame extends AbstractRenderableFrame implements ClickableFrame {
	private UIFrame controlBackdrop;
	private UIFrame controlPushedBackdrop;
	private UIFrame controlDisabledBackdrop;
	private UIFrame controlMouseOverHighlight;
	/** Kept for scripts only: the engine draws a disabled button with its disabled backdrop alone. */
	private UIFrame controlDisabledPushedBackdrop;
	/** The frames the button's definition gives it, in the order of the definition, as scripts count them. */
	private final List<UIFrame> scriptChildren = new ArrayList<>();

	private boolean enabled = true;
	private boolean highlightOnMouseOver;
	private boolean mouseOver = false;

	private UIFrame activeChild;

	private Runnable onClick;
	private ButtonListener buttonListener = ButtonListener.DO_NOTHING;
	private Runnable scriptOnClick;
	private ButtonListener scriptButtonListener = ButtonListener.DO_NOTHING;

	public GlueButtonFrame(final String name, final UIFrame parent) {
		super(name, parent);
	}

	/**
	 * Keeps a frame the button was given among the children scripts see, in the place of the one it replaces.
	 *
	 * @return the new frame
	 */
	protected final UIFrame scriptChild(final UIFrame replaced, final UIFrame child) {
		keepScriptChild(this.scriptChildren, replaced, child);
		return child;
	}

	/** Puts a frame among the children scripts see, in the place of the one it replaces. */
	static void keepScriptChild(final List<UIFrame> scriptChildren, final UIFrame replaced, final UIFrame child) {
		final int place = replaced == null ? -1 : scriptChildren.indexOf(replaced);
		if (child == null) {
			if (place >= 0) {
				scriptChildren.remove(place);
			}
		}
		else if (place >= 0) {
			scriptChildren.set(place, child);
		}
		else if (!scriptChildren.contains(child)) {
			scriptChildren.add(child);
		}
	}

	/** The children of the button as BlzFrameGetChild counts them: the frames of its definition, in its order. */
	public List<UIFrame> getScriptChildren() {
		return Collections.unmodifiableList(this.scriptChildren);
	}

	public void setControlDisabledPushedBackdrop(final UIFrame controlDisabledPushedBackdrop) {
		this.controlDisabledPushedBackdrop = scriptChild(this.controlDisabledPushedBackdrop,
				controlDisabledPushedBackdrop);
	}

	public void setControlBackdrop(final UIFrame controlBackdrop) {
		scriptChild(this.controlBackdrop, controlBackdrop);
		this.controlBackdrop = controlBackdrop;
		if (this.activeChild == null) {
			this.activeChild = controlBackdrop;
		}
	}

	public void setControlPushedBackdrop(final UIFrame controlPushedBackdrop) {
		this.controlPushedBackdrop = scriptChild(this.controlPushedBackdrop, controlPushedBackdrop);
	}

	public void setControlDisabledBackdrop(final UIFrame controlDisabledBackdrop) {
		this.controlDisabledBackdrop = scriptChild(this.controlDisabledBackdrop, controlDisabledBackdrop);
	}

	public UIFrame getControlBackdrop() {
		return this.controlBackdrop;
	}

	public UIFrame getControlPushedBackdrop() {
		return this.controlPushedBackdrop;
	}

	public UIFrame getControlDisabledBackdrop() {
		return this.controlDisabledBackdrop;
	}

	public void setControlMouseOverHighlight(final UIFrame controlMouseOverHighlight) {
		this.controlMouseOverHighlight = scriptChild(this.controlMouseOverHighlight, controlMouseOverHighlight);
	}

	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
		notifyValues();
		if (this.enabled) {
			this.activeChild = this.controlBackdrop;
		}
		else {
			this.activeChild = this.controlDisabledBackdrop;
		}
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	public void setHighlightOnMouseOver(final boolean highlightOnMouseOver) {
		this.highlightOnMouseOver = highlightOnMouseOver;
	}

	public void setOnClick(final Runnable onClick) {
		this.onClick = onClick;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptOnClick(final Runnable scriptOnClick) {
		this.scriptOnClick = scriptOnClick;
	}

	public void setButtonListener(final ButtonListener buttonListener) {
		this.buttonListener = buttonListener;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptButtonListener(final ButtonListener scriptButtonListener) {
		this.scriptButtonListener = scriptButtonListener;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		if (this.controlBackdrop != null) {
			this.controlBackdrop.positionBounds(gameUI, viewport);
		}
		if (this.controlPushedBackdrop != null) {
			this.controlPushedBackdrop.positionBounds(gameUI, viewport);
		}
		if (this.controlDisabledBackdrop != null) {
			this.controlDisabledBackdrop.positionBounds(gameUI, viewport);
		}
		if (this.controlMouseOverHighlight != null) {
			this.controlMouseOverHighlight.positionBounds(gameUI, viewport);
		}
		if (this.enabled) {
			this.activeChild = this.controlBackdrop;
		}
		else {
			this.activeChild = this.controlDisabledBackdrop;
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (this.activeChild != null) {
			this.activeChild.render(batch, baseFont, glyphLayout);
		}
		if (this.mouseOver) {
			if (this.controlMouseOverHighlight != null) {
				this.controlMouseOverHighlight.render(batch, baseFont, glyphLayout);
			}
		}
	}

	@Override
	public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
		if (this.enabled) {
			if (this.controlPushedBackdrop != null) {
				this.activeChild = this.controlPushedBackdrop;
			}
			this.buttonListener.mouseDown(gameUI, uiViewport);
			this.scriptButtonListener.mouseDown(gameUI, uiViewport);
		}
	}

	@Override
	public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
		if (this.enabled) {
			if (this.controlBackdrop != null) {
				this.activeChild = this.controlBackdrop;
			}
			this.buttonListener.mouseUp(gameUI, uiViewport);
			this.scriptButtonListener.mouseUp(gameUI, uiViewport);
		}
	}

	@Override
	public void mouseCalledOff(final GameUI gameUI, final Viewport uiViewport) {
		if (this.enabled) {
			if (this.controlBackdrop != null) {
				this.activeChild = this.controlBackdrop;
			}
			this.buttonListener.mouseCalledOff(gameUI, uiViewport);
			this.scriptButtonListener.mouseCalledOff(gameUI, uiViewport);
		}
	}

	@Override
	public void mouseEnter(final GameUI gameUI, final Viewport uiViewport) {
		if (this.highlightOnMouseOver) {
			this.mouseOver = true;
			onMouseEnter();
		}
	}

	protected void onMouseEnter() {
	}

	@Override
	public void mouseExit(final GameUI gameUI, final Viewport uiViewport) {
		this.mouseOver = false;
		onMouseExit();
	}

	protected void onMouseExit() {
	}

	@Override
	public void onClick(final int button) {
		if (this.onClick != null) {
			this.onClick.run();
		}
		if (this.scriptOnClick != null) {
			this.scriptOnClick.run();
		}
	}

	@Override
	public void mouseDragged(final GameUI rootFrame, final Viewport uiViewport, final float x, final float y) {
		this.buttonListener.mouseDragged(rootFrame, uiViewport, x, y);
		this.scriptButtonListener.mouseDragged(rootFrame, uiViewport, x, y);
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.enabled && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return super.touchUp(screenX, screenY, button);
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.enabled && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return super.touchDown(screenX, screenY, button);
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		if (isVisible() && this.enabled && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return super.getFrameChildUnderMouse(screenX, screenY);
	}

	public interface ButtonListener {
		void mouseDown(GameUI gameUI, Viewport uiViewport);

		void mouseUp(GameUI gameUI, Viewport uiViewport);

		/** The button came up without having been clicked. */
		default void mouseCalledOff(final GameUI gameUI, final Viewport uiViewport) {
			mouseUp(gameUI, uiViewport);
		}

		void mouseDragged(GameUI rootFrame, Viewport uiViewport, float x, float y);

		ButtonListener DO_NOTHING = new ButtonListener() {
			@Override
			public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public void mouseDragged(final GameUI rootFrame, final Viewport uiViewport, final float x, final float y) {
			}
		};

	}

	@Override
	public String getSoundKey() {
		return SOUND_KEY_GLUE_SCREEN_CLICK;
	}
}
