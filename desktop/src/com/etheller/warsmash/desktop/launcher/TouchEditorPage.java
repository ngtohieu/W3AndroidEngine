package com.etheller.warsmash.desktop.launcher;

import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudPicture;
import com.etheller.warsmash.launcher.EngineSettings;
import com.etheller.warsmash.launcher.LauncherBoard;

/**
 * The editor of the touch buttons on a picture of the game screen, in the launcher's Options: the same editor model the
 * game and the Android launcher use. Every change is kept at once.
 */
final class TouchEditorPage {
	private final EngineSettings engine;
	private final TouchHudEditor editor;
	private final TouchHudPicture picture;
	private final float[] handle = new float[2];
	private boolean held;

	TouchEditorPage(final EngineSettings engine, final float aspect) {
		this(engine, aspect, Element.GROUPS, Element.SHIFT, Element.IDLE, Element.HEROES);
	}

	TouchEditorPage(final EngineSettings engine, final float aspect, final Element... editable) {
		this.engine = engine;
		this.picture = new TouchHudPicture(aspect, engine.hudScalePercent() / 100f, false);
		this.editor = this.picture.editor(engine.touchHudLayout());
		this.editor.restrictTo(editable);
	}

	/** @return whether the editor is done and the Options page comes back */
	boolean draw(final Gui g, final LauncherBoard b, final String mirror, final String reset, final String done,
			final Runnable click) {
		final float pf = b.pageFrame;
		g.panel(b.contentX, b.contentY, b.contentW, b.contentH, pf);
		final float buttonH = b.tablet ? 96 : 64;
		final float gap = b.tablet ? 28 : 16;
		final float x0 = b.contentX + pf + gap;
		final float y0 = b.contentY + pf + gap;
		final float w = b.contentW - (2 * (pf + gap));
		final float previewH = b.contentH - (2 * (pf + gap)) - buttonH - gap;
		final TouchHudPicture picture = this.picture;
		picture.fit(x0, y0, w, previewH);
		final float ax = picture.left();
		final float ay = picture.top();
		final float pw = picture.right() - ax;
		final float ph = picture.bottom() - ay;
		final float unit = picture.unit();

		g.fill(ax, ay, pw, ph, 0xFF263E22);
		g.fill(ax, picture.consoleTop(), pw, picture.bottom() - picture.consoleTop(), 0xFF2A211B);
		g.fill(picture.x(0.01f), picture.y(0.12f), 0.14f * unit, 0.11f * unit, 0xFF14281E);
		g.fill(picture.x(0.60f), picture.y(0.12f), 0.19f * unit, 0.11f * unit, 0xFF1A1A1A);

		final int state = g.hit("touchPreview", ax, ay, pw, ph);
		final boolean down = (state & Gui.HELD) != 0;
		final float designX = picture.designX(g.mouseX);
		final float designY = picture.designY(g.mouseY);
		if (down && !this.held) {
			this.editor.press(designX, designY);
		}
		else if (down) {
			this.editor.drag(designX, designY);
		}
		else if (this.held) {
			this.editor.release();
			this.engine.setTouchHudLayout(this.editor.layout());
		}
		this.held = down;

		final Element selected = this.editor.selected();
		for (final Element element : Element.values()) {
			if (!this.editor.isEditable(element)) {
				continue;
			}
			final float[] at = this.editor.rect(element);
			final float left = picture.x(at[0]);
			final float top = picture.y(at[1] + at[3]);
			final int color = element == selected ? g.palette.gold : g.palette.text;
			g.fill(left, top, at[2] * unit, at[3] * unit, (color & 0x00FFFFFF) | (element == selected ? 0x38000000 : 0x1E000000));
			g.outline(left, top, at[2] * unit, at[3] * unit, Math.max(2, unit * 0.003f), color);
			final String label = element == Element.SHIFT ? "Shift"
					: element == Element.IDLE ? "Idle" : element == Element.STICK ? "Stick"
							: element == Element.ABILITIES ? "Buttons" : "";
			if (!label.isEmpty()) {
				g.text(label, left, top, at[2] * unit, at[3] * unit,
						Math.max(14, unit * 0.026f), color, Align.center);
			}
			if (element == Element.HEROES) {
				final float step = (at[3] * unit) * TouchHudGeometry.HERO_BUTTON_STEP
						/ (((TouchHudGeometry.HERO_BAR_SIZE - 1) * TouchHudGeometry.HERO_BUTTON_STEP)
								+ TouchHudGeometry.HERO_BUTTON_SIZE);
				for (int i = 0; i < TouchHudGeometry.HERO_BAR_SIZE; i++) {
					g.outline(left, top + (i * step), at[2] * unit, at[2] * unit, Math.max(1.5f, unit * 0.002f), color);
				}
			}
			this.editor.handle(element, this.handle);
			final float half = TouchHudEditor.HANDLE_REACH * unit / 2;
			g.fill(picture.x(this.handle[0]) - half, picture.y(this.handle[1]) - half, 2 * half, 2 * half, color);
		}

		final float buttonW = Math.min(b.tablet ? 460 : 300, (w - (2 * gap)) / 3);
		final int buttons = this.editor.canMirror() ? 3 : 2;
		final float rowW = (buttons * buttonW) + ((buttons - 1) * gap);
		final float by = y0 + previewH + gap;
		final float bx = x0 + ((w - rowW) / 2);
		final float size = b.tablet ? 34 : 24;
		final float resetX = bx + ((buttons - 2) * (buttonW + gap));
		if (this.editor.canMirror()
				&& g.button("touchMirror", mirror, bx, by, buttonW, buttonH, size, Gui.TONE_NORMAL)) {
			click.run();
			this.editor.mirror();
			this.engine.setTouchHudLayout(this.editor.layout());
		}
		if (g.button("touchReset", reset, resetX, by, buttonW, buttonH, size, Gui.TONE_NORMAL)) {
			click.run();
			this.editor.reset();
			this.engine.setTouchHudLayout(this.editor.layout());
		}
		if (g.button("touchDone", done, resetX + buttonW + gap, by, buttonW, buttonH, size, Gui.TONE_CONFIRM)) {
			click.run();
			this.engine.setTouchHudLayout(this.editor.layout());
			return true;
		}
		return false;
	}

	TouchHudLayout layout() {
		return this.editor.layout();
	}
}
