package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;

/**
 * A STATUSBAR frame: its StatusBarSprite model is not stretched like a bar texture, the fill shows as how far the
 * model's stand animation has run, as the command card's cooldown sweep does.
 */
public class StatusBarSpriteFrame extends SpriteFrame {
	private float value;

	public StatusBarSpriteFrame(final String name, final UIFrame parent, final Scene scene,
			final Viewport uiViewport) {
		super(name, parent, scene, uiViewport);
	}

	@Override
	public void setModel(final com.etheller.warsmash.viewer5.handlers.mdx.MdxModel model) {
		super.setModel(model);
		applyValue();
	}

	/** The fill from 0 (the animation's start) to 1 (its end). */
	public void setValue(final float value) {
		this.value = Float.isNaN(value) ? 0 : Math.max(0, Math.min(1, value));
		notifyValues();
		applyValue();
	}

	public float getValue() {
		return this.value;
	}

	private void applyValue() {
		setAnimationSpeed(0);
		// A stand that repeats would start again at its end, so a full bar would show as an empty one.
		setSequenceLoopMode(SequenceLoopMode.NEVER_LOOP);
		setSequence(PrimaryTag.STAND);
		setFrameByRatio(this.value);
	}
}
