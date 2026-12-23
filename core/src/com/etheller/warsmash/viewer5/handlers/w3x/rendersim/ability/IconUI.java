package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import java.util.Collection;
import java.util.function.UnaryOperator;

import com.badlogic.gdx.graphics.Texture;

public class IconUI {
	// Written by the simulation thread's natives (Blz setters), read by it and by the interface's thread.
	private volatile IconTexture icon;
	private volatile IconTexture iconDisabled;
	private volatile int buttonPositionX;
	private volatile int buttonPositionY;
	private volatile String toolTip;
	private volatile String uberTip;
	/** Reads the object data the text refers to; null when the text is final. Run on first use, not for every icon. */
	private volatile UnaryOperator<String> uberTipParser;
	private final char hotkey;
	/**
	 * What every player of a game has, for scripts to read, where this player sees another: the icon of a graphics
	 * package or of their race's interface, a title with a key of their own. Null when it is the one shown.
	 */
	private volatile String sharedIconPath;
	private volatile String sharedToolTip;
	private char sharedHotkey;

	public IconUI(final IconTexture icon, final IconTexture iconDisabled, final int buttonPositionX, final int buttonPositionY,
			final String toolTip, final String uberTip, final char hotkey) {
		this.icon = icon;
		this.iconDisabled = iconDisabled;
		this.buttonPositionX = buttonPositionX;
		this.buttonPositionY = buttonPositionY;
		this.toolTip = toolTip;
		this.uberTip = uberTip;
		this.hotkey = hotkey;
		this.sharedHotkey = hotkey;
	}

	/**
	 * @param uberTip       the text as the data has it
	 * @param uberTipParser fills in the values the text refers to when the tip is first asked for, or null
	 */
	public IconUI(final IconTexture icon, final IconTexture iconDisabled, final int buttonPositionX,
			final int buttonPositionY, final String toolTip, final String uberTip,
			final UnaryOperator<String> uberTipParser, final char hotkey) {
		this(icon, iconDisabled, buttonPositionX, buttonPositionY, toolTip, uberTip, hotkey);
		this.uberTipParser = uberTipParser;
	}

	public Texture getIcon() {
		return this.icon.get();
	}

	public Texture getIconDisabled() {
		return this.iconDisabled.get();
	}

	/** The icon and its disabled form, not loaded by this. */
	public void addTextures(final Collection<IconTexture> to) {
		to.add(this.icon);
		to.add(this.iconDisabled);
	}

	public int getButtonPositionX() {
		return this.buttonPositionX;
	}

	public int getButtonPositionY() {
		return this.buttonPositionY;
	}

	public String getToolTip() {
		return this.toolTip;
	}

	public String getUberTip() {
		if (this.uberTipParser != null) {
			readUberTip();
		}
		return this.uberTip;
	}

	/** A script may ask for the text while the interface reads it first: neither gets it unread. */
	private synchronized void readUberTip() {
		final UnaryOperator<String> parser = this.uberTipParser;
		if (parser != null) {
			this.uberTip = parser.apply(this.uberTip);
			this.uberTipParser = null;
		}
	}

	public char getHotkey() {
		return this.hotkey;
	}

	public String getIconPath() {
		return this.icon.getPath();
	}

	/** The path scripts read: the object data's, not that of this player's graphics or interface. */
	public String getSharedIconPath() {
		final String shared = this.sharedIconPath;
		return shared != null ? shared : getIconPath();
	}

	/** The title scripts read: the object data's, without a key of this player's own. */
	public String getSharedToolTip() {
		final String shared = this.sharedToolTip;
		return shared != null ? shared : getToolTip();
	}

	/** The key scripts read: the object data's. */
	public char getSharedHotkey() {
		return this.sharedHotkey;
	}

	IconUI withShared(final String iconPath, final String toolTip, final char hotkey) {
		this.sharedIconPath = iconPath.equals(getIconPath()) ? null : iconPath;
		this.sharedToolTip = toolTip.equals(this.toolTip) ? null : toolTip;
		this.sharedHotkey = hotkey;
		return this;
	}

	/** @param sharedPath what a script reads as the path of the icon */
	public void setIcon(final IconTexture icon, final IconTexture iconDisabled, final String sharedPath) {
		this.icon = icon;
		this.iconDisabled = iconDisabled;
		this.sharedIconPath = sharedPath.equals(icon.getPath()) ? null : sharedPath;
	}

	public void setButtonPositionX(final int buttonPositionX) {
		this.buttonPositionX = buttonPositionX;
	}

	public void setButtonPositionY(final int buttonPositionY) {
		this.buttonPositionY = buttonPositionY;
	}

	public void setToolTip(final String toolTip) {
		final String shared = this.sharedToolTip;
		if ((shared != null) && !shared.isEmpty() && (toolTip != null) && toolTip.contains(shared)) {
			// a script that adds to the title it read: the player keeps their own key in it
			this.toolTip = toolTip.replace(shared, this.toolTip);
			this.sharedToolTip = toolTip;
			return;
		}
		this.toolTip = toolTip;
		this.sharedToolTip = null;
	}

	public synchronized void setUberTip(final String uberTip) {
		this.uberTipParser = null;
		this.uberTip = uberTip;
	}
}
