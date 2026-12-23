package com.etheller.warsmash.viewer5.handlers.w3x;

/** One text, icon or button place of an ability or an item type that a map script changed. */
public final class ScriptIconChange {
	public enum What {
		TOOLTIP, EXTENDED_TOOLTIP, RESEARCH_TOOLTIP, RESEARCH_EXTENDED_TOOLTIP, ACTIVATED_TOOLTIP,
		ACTIVATED_EXTENDED_TOOLTIP, ICON, ACTIVATED_ICON, PLACE_X, PLACE_Y, ACTIVATED_PLACE_X, ACTIVATED_PLACE_Y,
		ITEM_NAME, ITEM_DESCRIPTION, ITEM_TOOLTIP, ITEM_EXTENDED_TOOLTIP, ITEM_ICON
	}

	public final What what;
	/** Of the ability or the item type. */
	public final int id;
	/** From 0; 0 for what all levels share. */
	public final int level;
	public final String text;
	public final int place;

	private ScriptIconChange(final What what, final int id, final int level, final String text, final int place) {
		this.what = what;
		this.id = id;
		this.level = level;
		this.text = text;
		this.place = place;
	}

	public static ScriptIconChange text(final What what, final int id, final int level, final String text) {
		return new ScriptIconChange(what, id, level, text, 0);
	}

	public static ScriptIconChange place(final What what, final int id, final int place) {
		return new ScriptIconChange(what, id, 0, null, place);
	}

	boolean isOfSame(final ScriptIconChange other) {
		return (this.what == other.what) && (this.id == other.id) && (this.level == other.level);
	}
}
