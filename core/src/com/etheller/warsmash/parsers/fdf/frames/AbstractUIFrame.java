package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.List;
import java.util.ListIterator;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;

public abstract class AbstractUIFrame extends AbstractRenderableFrame implements UIFrame {
	private final List<UIFrame> childFrames = new ArrayList<>();

	public List<UIFrame> getChildFrames() {
		return this.childFrames;
	}

	/** Over the children of its level and lower ones, under the children of a higher level (BlzFrameSetLevel). */
	public void add(final UIFrame childFrame) {
		if (childFrame == null) {
			return;
		}
		this.childFrames.add(levelIndex(levelOf(childFrame)), childFrame);
		notifyWatcher();
	}

	/** Puts a child whose level changed among its siblings, over those of its level that were there before. */
	public void placeByLevel(final UIFrame childFrame) {
		if (this.childFrames.remove(childFrame)) {
			this.childFrames.add(levelIndex(levelOf(childFrame)), childFrame);
			notifyWatcher();
		}
	}

	private int levelIndex(final int level) {
		int index = this.childFrames.size();
		while ((index > 0) && (levelOf(this.childFrames.get(index - 1)) > level)) {
			index--;
		}
		return index;
	}

	private static int levelOf(final UIFrame frame) {
		return frame instanceof AbstractRenderableFrame ? ((AbstractRenderableFrame) frame).getLevel() : 0;
	}

	public void add(final int index, final UIFrame childFrame) {
		if (childFrame == null) {
			return;
		}
		this.childFrames.add(index, childFrame);
		notifyWatcher();
	}

	public void remove(final UIFrame childFrame) {
		if (childFrame == null) {
			return;
		}
		this.childFrames.remove(childFrame);
		notifyWatcher();
	}

	public ListIterator<UIFrame> getChildIterator() {
		return this.childFrames.listIterator(this.childFrames.size());
	}

	public AbstractUIFrame(final String name, final UIFrame parent) {
		super(name, parent);
	}

	@Override
	public void setVisible(final boolean visible) {
		super.setVisible(visible);
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		// By index: an iterator for every frame of the interface in every frame drawn is garbage on Android.
		for (int i = 0; i < this.childFrames.size(); i++) {
			this.childFrames.get(i).render(batch, baseFont, glyphLayout);
		}
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		for (int i = 0; i < this.childFrames.size(); i++) {
			this.childFrames.get(i).positionBounds(gameUI, viewport);
		}
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible()) {
			// we render from front to back, then back is showing as top. So we iterate back
			// to front, so that we mouse interact with something corresponding to its
			// order.
			final ListIterator<UIFrame> reverseIterator = this.childFrames.listIterator(this.childFrames.size());
			while (reverseIterator.hasPrevious()) {
				final UIFrame childFrame = reverseIterator.previous();
				if ((childFrame instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) childFrame).isHiddenByAncestor()
						|| ((AbstractRenderableFrame) childFrame).isTransparent())) {
					continue;
				}
				final UIFrame clickedChild = childFrame.touchDown(AbstractRenderableFrame.childX(this, childFrame, screenX),
						AbstractRenderableFrame.childY(this, childFrame, screenY), button);
				if (clickedChild != null) {
					return clickedChild;
				}
			}
		}
		return super.touchDown(screenX, screenY, button);
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		if (isVisible()) {
			// we render from front to back, then back is showing as top. So we iterate back
			// to front, so that we mouse interact with something corresponding to its
			// order.
			final ListIterator<UIFrame> reverseIterator = this.childFrames.listIterator(this.childFrames.size());
			while (reverseIterator.hasPrevious()) {
				final UIFrame childFrame = reverseIterator.previous();
				if ((childFrame instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) childFrame).isHiddenByAncestor()
						|| ((AbstractRenderableFrame) childFrame).isTransparent())) {
					continue;
				}
				final UIFrame clickedChild = childFrame.touchUp(AbstractRenderableFrame.childX(this, childFrame, screenX),
						AbstractRenderableFrame.childY(this, childFrame, screenY), button);
				if (clickedChild != null) {
					return clickedChild;
				}
			}
		}
		return super.touchUp(screenX, screenY, button);
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		if (isVisible()) {
			// we render from front to back, then back is showing as top. So we iterate back
			// to front, so that we mouse interact with something corresponding to its
			// order.
			final ListIterator<UIFrame> reverseIterator = this.childFrames.listIterator(this.childFrames.size());
			while (reverseIterator.hasPrevious()) {
				final UIFrame childFrame = reverseIterator.previous();
				if ((childFrame instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) childFrame).isHiddenByAncestor()
						|| ((AbstractRenderableFrame) childFrame).isTransparent())) {
					continue;
				}
				final UIFrame clickedChild = childFrame.getFrameChildUnderMouse(AbstractRenderableFrame.childX(this, childFrame, screenX),
						AbstractRenderableFrame.childY(this, childFrame, screenY));
				if (clickedChild != null) {
					return clickedChild;
				}
			}
		}
		return super.getFrameChildUnderMouse(screenX, screenY);
	}
}
