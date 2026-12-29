package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame.MenuClickListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.FrameTextFit;

public class PopupMenuFrame extends GlueTextButtonFrame {
	private UIFrame popupArrowFrame;
	private UIFrame popupMenuFrame;
	private MenuClickListener menuClickListener;
	private MenuClickListener scriptMenuClickListener;
	private int selectedIndex;
	private boolean closesOthers;
	/** Set for a map's popup, see {@link #keepTitleInside}. */
	private Viewport titleViewport;
	/** The size the title has of its own, and the width it was given to stay inside. */
	private float titleWidth;
	private float titleHeight;
	private float titleGivenWidth;

	public PopupMenuFrame(final String name, final UIFrame parent) {
		super(name, parent);
		setOnClick(new Runnable() {
			@Override
			public void run() {
				if (PopupMenuFrame.this.popupMenuFrame != null) {
					final boolean open = !PopupMenuFrame.this.popupMenuFrame.isVisible();
					PopupMenuFrame.this.popupMenuFrame.setVisible(open);
					if (open) {
						if (PopupMenuFrame.this.closesOthers) {
							closeOtherLists();
						}
						bringListToFront();
					}
				}
			}
		});
	}

	/** The open list is drawn and hit above the frames that were added to the root after it. */
	private void bringListToFront() {
		final UIFrame root = root();
		if ((root instanceof AbstractUIFrame) && ((AbstractUIFrame) root).getChildFrames().contains(this.popupMenuFrame)) {
			if ((root instanceof GameUI) && !this.closesOthers) {
				((GameUI) root).placeOverPlain(this.popupMenuFrame);
			}
			else {
				((AbstractUIFrame) root).placeByLevel(this.popupMenuFrame);
			}
		}
	}

	private UIFrame root() {
		UIFrame root = this;
		while (root.getParent() != null) {
			root = root.getParent();
		}
		return root;
	}

	/** A map's popup leaves no other list open when it opens its own. */
	public void setClosesOthers(final boolean closesOthers) {
		this.closesOthers = closesOthers;
	}

	/** The lists of all popups are children of the root. */
	private void closeOtherLists() {
		final UIFrame root = root();
		if (root instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) root).getChildFrames()) {
				if ((child != this.popupMenuFrame) && (child instanceof MenuFrame) && ((MenuFrame) child).isPopupList()) {
					child.setVisible(false);
				}
			}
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
			fitTitle(gameUI);
		}
	}

	/**
	 * A map gives a popup a size of its own, while the title keeps the one of the template or none: from now on the
	 * title ends where the arrow starts, so that its text stays on the button however the template aligns it.
	 */
	public void keepTitleInside(final Viewport viewport) {
		final UIFrame title = getPopupTitleFrame();
		if (title != null) {
			this.titleViewport = viewport;
			this.titleWidth = this.titleGivenWidth = title.getAssignedWidth();
			this.titleHeight = title.getAssignedHeight();
		}
	}

	/** Lays the title out again after its text changed. */
	public void fitTitle(final GameUI gameUI) {
		final UIFrame title = getPopupTitleFrame();
		if ((this.titleViewport == null) || !(title instanceof AbstractRenderableFrame)) {
			return;
		}
		final boolean button = title instanceof GlueTextButtonFrame;
		final UIFrame label = button ? ((GlueTextButtonFrame) title).getButtonText() : title;
		if (!(label instanceof StringFrame)) {
			return;
		}
		if (title.getAssignedWidth() != this.titleGivenWidth) {
			// a script gave the title a width
			this.titleWidth = title.getAssignedWidth();
		}
		final float left = ((AbstractRenderableFrame) title).getRenderBounds().x;
		final float right = this.popupArrowFrame instanceof AbstractRenderableFrame
				? ((AbstractRenderableFrame) this.popupArrowFrame).getRenderBounds().x
				: (this.renderBounds.x + this.renderBounds.width) - (left - this.renderBounds.x);
		final float room = right - left;
		if (room <= 0) {
			return;
		}
		final StringFrame text = (StringFrame) label;
		final float width = (this.titleWidth > 0) && (this.titleWidth < room) ? this.titleWidth : room;
		FrameTextFit.show(gameUI, text, width, this.renderBounds.height);
		if (button) {
			text.setWrapToAnchors(true);
			if (this.titleHeight == 0) {
				title.setHeight(this.renderBounds.height);
			}
		}
		this.titleGivenWidth = width;
		title.setWidth(width);
		title.positionBounds(gameUI, this.titleViewport);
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
		fitTitle(gameUI);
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
