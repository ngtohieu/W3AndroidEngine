package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;

/**
 * The text box of a map's interface that is written in, drawn over the on-screen keyboard while that covers its place, as
 * the chat line stands there. The frame itself stays where the script put it.
 */
final class TypedLineView {
	/** How dark the ground is under a box that has none of its own. */
	private static final float GROUND_ALPHA = 0.75f;

	private final MeleeUI ui;
	/** The raised box, null while none is. */
	private EditBoxFrame box;
	private float lift;
	/** Where the box is drawn, raised. */
	private final Rectangle shown = new Rectangle();
	private final Matrix4 scales = new Matrix4();
	private final Matrix4 raised = new Matrix4();
	private final Matrix4 before = new Matrix4();
	private final Vector3 corner = new Vector3();

	TypedLineView(final MeleeUI ui) {
		this.ui = ui;
	}

	/** On every frame, after the box that is written in may have changed. */
	void follow() {
		final EditBoxFrame typed = (this.ui.scriptFocus instanceof EditBoxFrame)
				&& (this.ui.input.typingInto() == this.ui.scriptFocus) ? (EditBoxFrame) this.ui.scriptFocus : null;
		final float keyboardTop = HudScreen.keyboardTop(this.ui.uiViewport);
		this.lift = 0;
		if ((typed != null) && (keyboardTop > Float.NEGATIVE_INFINITY)) {
			typed.applyScales(this.scales.idt(), true);
			final Rectangle bounds = typed.getRenderBounds();
			this.corner.set(bounds.x, bounds.y, 0).mul(this.scales);
			this.shown.setPosition(AbstractRenderableFrame.toHudX(typed, this.corner.x),
					AbstractRenderableFrame.toHudY(typed, this.corner.y));
			this.corner.set(bounds.x + bounds.width, bounds.y + bounds.height, 0).mul(this.scales);
			this.shown.setSize(AbstractRenderableFrame.toHudX(typed, this.corner.x) - this.shown.x,
					AbstractRenderableFrame.toHudY(typed, this.corner.y) - this.shown.y);
			this.lift = Math.max(0, keyboardTop - this.shown.y);
			this.shown.y += this.lift;
		}
		final EditBoxFrame next = this.lift > 0 ? typed : null;
		if (next != this.box) {
			if (this.box != null) {
				this.box.setDrawnElsewhere(false);
			}
			if (next != null) {
				next.setDrawnElsewhere(true);
			}
			this.box = next;
		}
	}

	boolean contains(final float x, final float y) {
		return (this.box != null) && (this.box == this.ui.scriptFocus) && this.shown.contains(x, y);
	}

	/** A press on the raised box is one on the box: it puts the cursor there. */
	void press(final float x, final float y, final int button) {
		this.box.applyScales(this.scales.idt(), true);
		this.corner.set(AbstractRenderableFrame.fromHudX(this.box, x),
				AbstractRenderableFrame.fromHudY(this.box, y - this.lift), 0).mul(this.scales.inv());
		this.box.touchDown(this.corner.x, this.corner.y, button);
	}

	void render(final SpriteBatch batch, final GlyphLayout glyphLayout) {
		if ((this.box == null) || (this.box != this.ui.scriptFocus)) {
			return;
		}
		if (!this.box.hasControlBackdrop()) {
			final Texture black = this.ui.rootFrame.loadTexture("Textures\\Black32.blp");
			if (black != null) {
				batch.setColor(1, 1, 1, GROUND_ALPHA);
				batch.draw(black, this.shown.x, this.shown.y, this.shown.width, this.shown.height);
				batch.setColor(Color.WHITE);
			}
		}
		this.before.set(batch.getTransformMatrix());
		// the box puts the field's size over this matrix by itself, which the lift must not take on
		this.raised.set(this.before).translate(0, AbstractRenderableFrame.fromHudY(this.box, this.lift), 0);
		this.box.applyScales(this.raised, false);
		batch.setTransformMatrix(this.raised);
		this.box.setDrawnElsewhere(false);
		this.box.render(batch, this.ui.rootFrame.getFont20(), glyphLayout);
		this.box.setDrawnElsewhere(true);
		batch.setTransformMatrix(this.before);
	}
}
