package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame.MenuClickListener;

public class PopupMenuFrame extends GlueTextButtonFrame {
	private UIFrame popupArrowFrame;
	private UIFrame popupMenuFrame;
	private MenuClickListener menuClickListener;
	private MenuClickListener scriptMenuClickListener;
	private int selectedIndex;

	public PopupMenuFrame(final String name, final UIFrame parent) {
		super(name, parent);
		setOnClick(new Runnable() {
			@Override
			public void run() {
				if (PopupMenuFrame.this.popupMenuFrame != null) {
					final boolean open = !PopupMenuFrame.this.popupMenuFrame.isVisible();
					PopupMenuFrame.this.popupMenuFrame.setVisible(open);
					if (open) {
						bringListToFront();
					}
				}
			}
		});
	}

	/** The open list is drawn and hit above the frames that were added to the root after it. */
	private void bringListToFront() {
		UIFrame root = this;
		while (root.getParent() != null) {
			root = root.getParent();
		}
		if ((root instanceof AbstractUIFrame) && ((AbstractUIFrame) root).getChildFrames().contains(this.popupMenuFrame)) {
			((AbstractUIFrame) root).remove(this.popupMenuFrame);
			((AbstractUIFrame) root).add(this.popupMenuFrame);
		}
	}

	public UIFrame getPopupTitleFrame() {
		return getButtonText();
	}

	/** The item the title shows; the title takes the item's text, as the original's popup menus do. */
	public void setSelectedIndex(final GameUI gameUI, final int index) {
		if (!(this.popupMenuFrame instanceof MenuFrame)) {
			return;
		}
		final MenuFrame menu = (MenuFrame) this.popupMenuFrame;
		if ((index < 0) || (index >= menu.getMenuItemCount())) {
			return;
		}
		this.selectedIndex = index;
		notifyValues();
		final UIFrame title = getPopupTitleFrame();
		final UIFrame text = title instanceof GlueTextButtonFrame ? ((GlueTextButtonFrame) title).getButtonText()
				: title;
		if (text instanceof StringFrame) {
			gameUI.setText((StringFrame) text, menu.getMenuItem(index).getText());
		}
	}

	public int getSelectedIndex() {
		return this.selectedIndex;
	}

	public void setPopupArrowFrame(final UIFrame popupArrowFrame) {
		this.popupArrowFrame = scriptChild(this.popupArrowFrame, popupArrowFrame);
	}

	public void setPopupMenuFrame(final UIFrame popupMenuFrame) {
		this.popupMenuFrame = scriptChild(this.popupMenuFrame, popupMenuFrame);
		popupMenuFrame.setVisible(false);
	}

	public UIFrame getPopupMenuFrame() {
		return this.popupMenuFrame;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		super.innerPositionBounds(gameUI, viewport);
		if (this.popupArrowFrame != null) {
			this.popupArrowFrame.positionBounds(gameUI, viewport);
		}
		if (this.popupMenuFrame != null) {
			this.popupMenuFrame.positionBounds(gameUI, viewport);
		}
	}

	// TODO We dont do rendering or other handling of the popup menu frame because
	// it is spawned as a child of GameUI. Calling position bounds on it
	// is a hack because I do not yet have a system of anchor dependencies,
	// i.e. otherwise it will get "positionBounds" called on it by its parent
	// (the GameUI) without first calling on the stuff it depends on (i.e.
	// "this" PopupMenuFrame instance, not its sub frame that is named
	// this.popupMenuFrame of type MenuFrame)

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		super.internalRender(batch, baseFont, glyphLayout);
		if (this.popupArrowFrame != null) {
			this.popupArrowFrame.render(batch, baseFont, glyphLayout);
		}
	}

	public void onClickItem(final int button, final int menuItemIndex) {
		onClick(button);
		if (this.menuClickListener != null) {
			this.menuClickListener.onClick(button, menuItemIndex);
		}
		if (this.scriptMenuClickListener != null) {
			this.scriptMenuClickListener.onClick(button, menuItemIndex);
		}
	}

	public void setMenuClickListener(final MenuClickListener menuClickListener) {
		this.menuClickListener = menuClickListener;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptMenuClickListener(final MenuClickListener scriptMenuClickListener) {
		this.scriptMenuClickListener = scriptMenuClickListener;
	}

}
