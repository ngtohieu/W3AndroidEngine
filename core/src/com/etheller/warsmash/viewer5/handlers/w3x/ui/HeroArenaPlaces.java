package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.input.touch.TouchHudDivider;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudPicture;

/**
 * The usual places of the Hero Arena stick and of the block of round buttons, for a screen of any size: the game asks
 * for its own, the launcher's picture of the game for the one the game will have. Both are as large on the glass as a
 * thumb needs, so unlike the other touch buttons they do not come from the interface's design alone.
 */
public final class HeroArenaPlaces {
	private static final float TABLET_HEIGHT_PART = 0.15f;
	private static final float PHONE_HEIGHT_PART = 0.18f;
	private static final float MIN_MM = 9f;

	private final ArenaHudLayout layout = new ArenaHudLayout();

	/**
	 * @param picture the picture of the screen the game will have
	 * @param widthPx that screen in pixels
	 * @param ppi the pixels per inch the screen tells, upwards
	 * @param density the system's pixels per density-independent pixel
	 * @param reforged whether the game will have the interface of the Reforged graphics, with the frames of the races
	 */
	public HeroArenaPlaces(final TouchHudPicture picture, final TouchHudEditor editor, final int widthPx,
			final int heightPx, final float ppi, final float density, final boolean reforged) {
		final float[] screen = picture.visible();
		final float[] at = new float[4];
		stick(widthPx, heightPx, ppi, density, picture.scale(), screen, at);
		editor.setUsual(Element.STICK, at[0], at[1], at[2], at[3]);
		this.layout.setFrames(reforged);
		this.layout.layout(widthPx, heightPx, ppi, density, editor.layout().skillGap(),
				((screen[7] - screen[0]) / (screen[1] - screen[0])) * widthPx);
		block(this.layout, screen, at);
		editor.setUsual(Element.ABILITIES, at[0], at[1], at[2], at[3]);
		// The column of the groups at its usual size; how far larger ones reach shows only in the game.
		final TouchHudDivider divider = new TouchHudDivider();
		this.layout.divide(screen, at, divider);
		final float top = TouchHudGeometry.groupColumnTop(screen[2]);
		TouchHudGeometry.groupsFromBottom(screen[8], screen[3] + TouchHudGeometry.GROUP_GAP, top, top, at);
		final float under = this.layout.usualTopDesign(screen, at[0], screen[8]) + TouchHudGeometry.GROUP_GAP;
		divider.addGroups(at[0], Float.isNaN(under) ? at[1] : Math.max(at[1], under));
		editor.setDivider(divider);
	}

	/** How many round buttons the block has: Attack, Deny and the spells of most heroes. */
	public int buttons() {
		return 2 + ArenaHudLayout.INNER_SLOTS;
	}

	/** A round button of the block: its middle and its radius, in shares of the block's width, from its lower left. */
	public void button(final int index, final float[] out) {
		final float[] block = this.layout.blockUsual;
		final float[] at = index == 0 ? this.layout.attack
				: index == 1 ? this.layout.deny : this.layout.abilities[index - 2];
		out[0] = (at[0] - block[0]) / block[2];
		out[1] = (at[1] - block[1]) / block[2];
		out[2] = at[2] / block[2];
	}

	/**
	 * The stick's usual place in the interface's design units, as large as a thumb needs: its left, bottom, width and
	 * height, above the console clear of the hero column.
	 *
	 * @param hudScale how much larger than usual the interface is drawn
	 * @param screen the visible screen as {@link HudScreen#bounds} gives it
	 */
	static void stick(final float widthPx, final float heightPx, final float screenPpi, final float density,
			final float hudScale, final float[] screen, final float[] out) {
		final float ppi = Math.max(1f, screenPpi);
		final boolean tablet = ArenaHudLayout.isTablet(widthPx, heightPx, ppi, density);
		final float wanted = (tablet ? TABLET_HEIGHT_PART : PHONE_HEIGHT_PART) * heightPx * hudScale;
		final float diameter = Math.max(wanted, (MIN_MM / 25.4f) * ppi);
		out[0] = screen[7] + TouchHudGeometry.STICK_LEFT;
		out[1] = TouchHudGeometry.STICK_BOTTOM;
		// On the stretched design a unit across is longer than one upwards, and the stick is round all the same.
		out[2] = diameter / (widthPx / (screen[1] - screen[0]));
		out[3] = diameter / (heightPx / (screen[6] - screen[5]));
	}

	/** The usual rectangle of the block of round buttons in the interface's design units. */
	static void block(final ArenaHudLayout layout, final float[] screen, final float[] out) {
		final float[] usual = layout.blockUsual;
		final float perX = (screen[1] - screen[0]) / Math.max(1, layout.width);
		final float perY = (screen[6] - screen[5]) / Math.max(1, layout.height);
		out[0] = screen[0] + (usual[0] * perX);
		out[1] = screen[5] + (usual[1] * perY);
		out[2] = usual[2] * perX;
		out[3] = usual[3] * perY;
	}
}
