package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;

public class ControlFrame extends AbstractRenderableFrame {

	private UIFrame controlBackdrop;
	/** The frames the definition gives it, in the order of the definition, as scripts count them. */
	private final List<UIFrame> scriptChildren = new ArrayList<>();

	public ControlFrame(final String name, final UIFrame parent) {
		super(name, parent);
	}

	/** Keeps a frame the control was given among the children scripts see, in the place of the one it replaces. */
	protected final void scriptChild(final UIFrame replaced, final UIFrame child) {
		GlueButtonFrame.keepScriptChild(this.scriptChildren, replaced, child);
		notifyWatcher();
	}

	/**
	 * The children of the control as BlzFrameGetChild counts them: the frames of its definition, in its order. The
	 * rows and highlights a list or a text area makes itself are not among them.
	 */
	public List<UIFrame> getScriptChildren() {
		return Collections.unmodifiableList(this.scriptChildren);
	}

	public void setControlBackdrop(final UIFrame controlBackdrop) {
		scriptChild(this.controlBackdrop, controlBackdrop);
		this.controlBackdrop = controlBackdrop;
	}

	public UIFrame getControlBackdrop() {
		return this.controlBackdrop;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		if (this.controlBackdrop != null) {
			this.controlBackdrop.positionBounds(gameUI, viewport);
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (this.controlBackdrop != null) {
			this.controlBackdrop.render(batch, baseFont, glyphLayout);
		}
	}

}
