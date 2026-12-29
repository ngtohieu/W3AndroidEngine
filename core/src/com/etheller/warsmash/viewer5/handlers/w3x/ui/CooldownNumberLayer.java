package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;

/**
 * The seconds on the buttons of the command card and the inventory that cool down. The clocks on the buttons are
 * models, drawn after the buttons and before the frames made after the minimap; this is the first of those, so that the
 * numbers stand over the clocks and under all else.
 */
final class CooldownNumberLayer extends AbstractRenderableFrame {
	private final MeleeUI ui;

	CooldownNumberLayer(final MeleeUI ui) {
		super("SmashCooldownNumbers", ui.rootFrame);
		this.ui = ui;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (!GameOptions.get().isCooldownNumbers()) {
			return;
		}
		final long now = TimeUtils.millis();
		// The card's buttons are held by this frame without being its children, so they do not know when it is hidden.
		if (this.ui.smashCommandButtons.isVisible()) {
			render(this.ui.commandCard, batch, baseFont, glyphLayout, now);
		}
		render(this.ui.inventoryIcons, batch, baseFont, glyphLayout, now);
	}

	private static void render(final CommandCardIcon[][] rows, final SpriteBatch batch, final BitmapFont baseFont,
			final GlyphLayout glyphLayout, final long now) {
		for (final CommandCardIcon[] row : rows) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					icon.renderCooldownNumber(batch, baseFont, glyphLayout, now);
				}
			}
		}
	}
}
