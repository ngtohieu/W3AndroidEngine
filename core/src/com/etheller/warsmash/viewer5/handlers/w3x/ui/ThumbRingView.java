package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.BooleanSupplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;

/**
 * Where the left thumb ring of the Hero Arena scheme sits and how it looks: a ring above the console, faint until
 * touched, with a knob that follows the finger. While the camera is away from the hero its middle shows the hero's
 * icon, which pulses, and a marker points to where the hero is.
 */
final class ThumbRingView implements Disposable {
	private static final float IDLE_ALPHA = 0.35f;
	private static final float HELD_ALPHA = 0.7f;
	private static final int TEXTURE = 128;
	/** The corners of the circle that the hero's icon is cut to. */
	private static final int FAN_SEGMENTS = 32;
	/** The share of the knob's picture that its round gold rim leaves free: the icon is cut to that circle. */
	private static final float KNOB_INNER = 0.54f;
	/** The share of the icon's picture that the round cut takes, so that the icon's own border is left out. */
	private static final float ICON_USED = 0.46f;
	private static final Color GREEN = new Color(0.45f, 0.62f, 0.25f, 1f);
	private static final Color GOLD = new Color(1.0f, 0.83f, 0.07f, 1.0f);

	private final Viewport uiViewport;
	private final Matrix4 transform = new Matrix4();
	private final Matrix4 transformBefore = new Matrix4();
	private final BooleanSupplier packageInterface;
	private final float[] screen = new float[HudScreen.SIZE];
	private final float[] usual = new float[4];
	private final float[] placed = new float[4];
	private final Vector2 temp = new Vector2();
	private final Texture ring;
	private final Texture disc;
	/** What points to the hero while the camera is away: the game's own picture when {@link ArenaSkin} has one. */
	private final Texture marker;
	private final boolean markerDrawn;
	private final float markerTurn;
	private final float markerSize;
	private final Color color = new Color();
	/** The round icon drawn as a fan of triangles, filled again where the icon is: five floats a vertex, four to a quad. */
	private final float[] fan = new float[FAN_SEGMENTS * 20];
	private float centerX;
	private float centerY;
	private float radius;

	private final Texture ringSkin;
	private final Texture knobSkin;

	/** @param skin the game's own ring and knob, which replace the drawn ones where the data has them */
	ThumbRingView(final Viewport uiViewport, final BooleanSupplier packageInterface,
			final ArenaSkin skin) {
		this.uiViewport = uiViewport;
		this.packageInterface = packageInterface;
		this.ringSkin = skin.ring;
		this.knobSkin = skin.knob;
		final Pixmap ringMap = new Pixmap(TEXTURE, TEXTURE, Pixmap.Format.RGBA8888);
		ringMap.setColor(Color.WHITE);
		ringMap.fillCircle(TEXTURE / 2, TEXTURE / 2, (TEXTURE / 2) - 1);
		ringMap.setBlending(Pixmap.Blending.None);
		ringMap.setColor(0, 0, 0, 0);
		ringMap.fillCircle(TEXTURE / 2, TEXTURE / 2, (TEXTURE / 2) - 7);
		this.ring = texture(ringMap);
		final Pixmap discMap = new Pixmap(TEXTURE, TEXTURE, Pixmap.Format.RGBA8888);
		discMap.setColor(Color.WHITE);
		discMap.fillCircle(TEXTURE / 2, TEXTURE / 2, (TEXTURE / 2) - 1);
		this.disc = texture(discMap);
		this.marker = skin.marker != null ? skin.marker : triangle();
		this.markerDrawn = skin.marker == null;
		this.markerTurn = this.markerDrawn ? 0f : skin.markerTurn;
		this.markerSize = this.markerDrawn ? 1f : skin.markerSize;
	}

	/** The plain marker for when the data has no picture chosen: a triangle that points to the right. */
	private static Texture triangle() {
		final Pixmap arrowMap = new Pixmap(TEXTURE, TEXTURE, Pixmap.Format.RGBA8888);
		arrowMap.setColor(Color.WHITE);
		arrowMap.fillTriangle(TEXTURE - 2, TEXTURE / 2, 2, 2, 2, TEXTURE - 3);
		return texture(arrowMap);
	}

	private static Texture texture(final Pixmap pixmap) {
		final Texture texture = new Texture(pixmap);
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		pixmap.dispose();
		return texture;
	}

	@Override
	public void dispose() {
		this.ring.dispose();
		this.disc.dispose();
		if (this.markerDrawn) {
			this.marker.dispose();
		}
	}

	/**
	 * The stick's usual place in the interface's design units, as large as a thumb needs: its left, bottom, width and
	 * height, above the console clear of the hero column. The player's layout moves it from here and can only enlarge it.
	 *
	 * @param hudScale how much larger than usual the interface is drawn
	 * @param screen the visible screen as {@link HudScreen#bounds} gives it
	 */
	void usualRect(final float hudScale, final float[] screen, final float[] out) {
		HeroArenaPlaces.stick(this.uiViewport.getScreenWidth(), this.uiViewport.getScreenHeight(), Gdx.graphics.getPpiY(),
				Gdx.graphics.getDensity(), hudScale, screen, out);
	}

	private float perDesignAcross(final float[] screen) {
		return this.uiViewport.getScreenWidth() / (screen[1] - screen[0]);
	}

	/**
	 * Puts the stick where the player's layout has it.
	 *
	 * @param hudScale how much larger than usual the interface is drawn
	 */
	void layout(final float hudScale) {
		HudScreen.bounds(this.uiViewport, this.packageInterface.getAsBoolean(), this.screen);
		usualRect(hudScale, this.screen, this.usual);
		TouchHudLayout.effective().place(Element.STICK, this.usual, this.screen[7], this.screen[8], this.screen[3],
				this.screen[4], this.placed);
		final float screenHeight = this.uiViewport.getScreenHeight();
		final float perDesign = screenHeight / (this.screen[6] - this.screen[5]);
		this.radius = (this.placed[3] * perDesign) / 2;
		this.centerX = this.uiViewport.getScreenX()
				+ ((this.placed[0] + (this.placed[2] / 2) - this.screen[0]) * perDesignAcross(this.screen));
		this.centerY = this.uiViewport.getTopGutterHeight()
				+ ((this.screen[6] - (this.placed[1] + (this.placed[3] / 2))) * perDesign);
	}

	/** The middle and the radius, in screen pixels with y down. */
	void box(final float[] out) {
		out[0] = this.centerX;
		out[1] = this.centerY;
		out[2] = this.radius;
	}

	/**
	 * @param heroIcon the icon of the hero to go back to, or null when there is none
	 * @param dirX where the hero lies from the middle of the view on the screen, right positive, only read when the
	 *            camera is away
	 * @param dirY the same, up positive
	 */
	void render(final SpriteBatch batch, final boolean held, final float fingerX, final float fingerY,
			final Texture heroIcon, final boolean away, final float dirX, final float dirY,
			final long nowMs) {
		this.temp.set(this.centerX, this.centerY);
		this.uiViewport.unproject(this.temp);
		final float cx = this.temp.x;
		final float cy = this.temp.y;
		final float perPixel = this.uiViewport.getWorldHeight() / Math.max(1, this.uiViewport.getScreenHeight());
		final float r = this.radius * perPixel;
		// How much wider than high the interface's units are stretched: drawn narrower by it, the stick is round again.
		final float narrower = (this.uiViewport.getWorldWidth() / Math.max(1, this.uiViewport.getScreenWidth()))
				/ perPixel;
		final boolean stretched = Math.abs(narrower - 1) > 0.01f;
		if (stretched) {
			this.transformBefore.set(batch.getTransformMatrix());
			batch.setTransformMatrix(this.transform.set(this.transformBefore).translate(cx * (1 - narrower), 0, 0)
					.scale(narrower, 1, 1));
		}
		final float alpha = held ? HELD_ALPHA : IDLE_ALPHA;
		batch.setColor(this.color.set(this.ringSkin != null ? Color.WHITE : GREEN).mul(1, 1, 1, alpha));
		batch.draw(this.ringSkin != null ? this.ringSkin : this.ring, cx - r, cy - r, 2 * r, 2 * r);
		if (away && (heroIcon != null)) {
			renderHero(batch, heroIcon, cx, cy, r, dirX, dirY, nowMs);
		}
		else {
			float knobX = cx;
			float knobY = cy;
			if (held) {
				this.temp.set(fingerX, fingerY);
				this.uiViewport.unproject(this.temp);
				final float dx = (this.temp.x - cx) / (stretched ? narrower : 1);
				final float dy = this.temp.y - cy;
				final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
				final float limit = r * 0.7f;
				final float scale = (length > limit) && (length > 0) ? limit / length : 1f;
				knobX = cx + (dx * scale);
				knobY = cy + (dy * scale);
			}
			final float knob = r * 0.4f;
			batch.setColor(this.color.set(this.knobSkin != null ? Color.WHITE : GREEN).mul(1, 1, 1, alpha + 0.1f));
			batch.draw(this.knobSkin != null ? this.knobSkin : this.disc, knobX - knob, knobY - knob, 2 * knob, 2 * knob);
		}
		batch.setColor(Color.WHITE);
		if (stretched) {
			batch.setTransformMatrix(this.transformBefore);
		}
	}

	/**
	 * Where the hero lies on the screen, from the ground: the hero's offset from the middle of the view on the ground
	 * turned into the camera's own right and up. Unlike the hero's projected point it keeps its sense when the hero is far
	 * off and behind the camera, where the projection mirrors.
	 *
	 * @param dx the hero's x minus the view's middle x on the ground
	 * @param dy the same in y
	 * @param right the camera's right axis in the world, x then y
	 * @param up the camera's up axis in the world, x then y; too short (looking along the ground) it is replaced by
	 *            the camera's forward axis
	 * @param forward the camera's forward axis in the world, x then y
	 * @param out right positive, then up positive
	 */
	static void screenDirection(final float dx, final float dy, final float rightX, final float rightY,
			final float upX, final float upY, final float forwardX, final float forwardY, final float[] out) {
		float ux = upX;
		float uy = upY;
		if (((ux * ux) + (uy * uy)) < 1e-4f) {
			ux = forwardX;
			uy = forwardY;
		}
		final float upLength = (float) Math.sqrt((ux * ux) + (uy * uy));
		final float rightLength = (float) Math.sqrt((rightX * rightX) + (rightY * rightY));
		out[0] = rightLength > 0 ? ((dx * rightX) + (dy * rightY)) / rightLength : 0f;
		out[1] = upLength > 0 ? ((dx * ux) + (dy * uy)) / upLength : 0f;
	}

	/**
	 * Fills a fan of triangles, as quads whose last two corners meet, round a middle: the corners lie on the circle and
	 * the picture's coordinates on the circle of the same turn of the picture.
	 *
	 * @param uvRadius the radius of the picture's circle in the picture's own units
	 */
	static void fillFan(final float[] out, final float cx, final float cy, final float radius, final float colorBits,
			final float uvRadius) {
		final int segments = out.length / 20;
		for (int i = 0; i < segments; i++) {
			final double a0 = (2 * Math.PI * i) / segments;
			final double a1 = (2 * Math.PI * (i + 1)) / segments;
			int at = i * 20;
			at = vertex(out, at, cx, cy, colorBits, 0.5f, 0.5f);
			at = vertex(out, at, cx + (float) (Math.cos(a0) * radius), cy + (float) (Math.sin(a0) * radius), colorBits,
					0.5f + (float) (Math.cos(a0) * uvRadius), 0.5f - (float) (Math.sin(a0) * uvRadius));
			at = vertex(out, at, cx + (float) (Math.cos(a1) * radius), cy + (float) (Math.sin(a1) * radius), colorBits,
					0.5f + (float) (Math.cos(a1) * uvRadius), 0.5f - (float) (Math.sin(a1) * uvRadius));
			vertex(out, at, cx + (float) (Math.cos(a1) * radius), cy + (float) (Math.sin(a1) * radius), colorBits,
					0.5f + (float) (Math.cos(a1) * uvRadius), 0.5f - (float) (Math.sin(a1) * uvRadius));
		}
	}

	private static int vertex(final float[] out, final int at, final float x, final float y, final float colorBits,
			final float u, final float v) {
		out[at] = x;
		out[at + 1] = y;
		out[at + 2] = colorBits;
		out[at + 3] = u;
		out[at + 4] = v;
		return at + 5;
	}

	private void renderHero(final SpriteBatch batch, final Texture icon, final float cx, final float cy,
			final float r, final float dirX, final float dirY, final long nowMs) {
		final float pulse = 0.8f + (0.2f * (float) Math.sin(nowMs / 260.0));
		// The icon takes the knob's place: the knob's own round rim, the icon cut to the circle inside it.
		final float knob = r * 0.4f;
		final float inner = knob * KNOB_INNER;
		batch.setColor(this.color.set(this.knobSkin != null ? Color.WHITE : GOLD).mul(1, 1, 1, pulse));
		batch.draw(this.knobSkin != null ? this.knobSkin : this.ring, cx - knob, cy - knob, 2 * knob, 2 * knob);
		batch.setColor(Color.WHITE);
		// Opaque: the knob's green orb under it would tint a see-through icon.
		fillFan(this.fan, cx, cy, inner, Color.WHITE.toFloatBits(), ICON_USED);
		batch.draw(icon, this.fan, 0, this.fan.length);
		final float angle = (float) Math.toDegrees(Math.atan2(dirY, dirX));
		final float reach = r * 1.3f;
		final float size = r * 0.2f;
		final float ax = cx + (float) Math.cos(Math.toRadians(angle)) * reach;
		final float ay = cy + (float) Math.sin(Math.toRadians(angle)) * reach;
		batch.setColor(this.color.set(this.markerDrawn ? GOLD : Color.WHITE).mul(1, 1, 1, pulse));
		// The picture keeps its own shape: its longer side is as long as the square the triangle fills.
		final float longer = Math.max(this.marker.getWidth(), this.marker.getHeight());
		final float width = 2 * size * this.markerSize * this.marker.getWidth() / longer;
		final float height = 2 * size * this.markerSize * this.marker.getHeight() / longer;
		batch.draw(this.marker, ax - (width / 2), ay - (height / 2), width / 2, height / 2, width, height, 1f, 1f,
				angle + this.markerTurn, 0, 0, this.marker.getWidth(), this.marker.getHeight(), false, false);
	}
}
