package com.etheller.warsmash.desktop;

import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.IntBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.Pixmap;
import com.etheller.warsmash.input.touch.VirtualCursor;

/** The LWJGL window on Windows, whose own pointer clipping is not public. */
public final class WindowsPointerWindow implements HeldPointer.Window {
	private final IntBuffer clip = BufferUtils.createIntBuffer(4);
	private final int[] client = new int[4];
	private final Object display;
	private final Method hwnd;
	private final Method clientRect;
	private final Method clipCursor;
	private final Object rect;
	private final Field[] sides = new Field[4];
	private Cursor blank;
	private int[] workArea;
	private int workAreaFor = -1;

	private WindowsPointerWindow() throws ReflectiveOperationException {
		final Field impl = Display.class.getDeclaredField("display_impl");
		impl.setAccessible(true);
		this.display = impl.get(null);
		final Class<?> type = this.display.getClass();
		final Class<?> rectType = Class.forName("org.lwjgl.opengl.WindowsDisplay$Rect");
		this.hwnd = type.getDeclaredMethod("getHwnd");
		this.clientRect = type.getDeclaredMethod("getGlobalClientRect", long.class, rectType);
		this.clipCursor = type.getDeclaredMethod("clipCursor", IntBuffer.class);
		this.hwnd.setAccessible(true);
		this.clientRect.setAccessible(true);
		this.clipCursor.setAccessible(true);
		final java.lang.reflect.Constructor<?> constructor = rectType.getDeclaredConstructor();
		constructor.setAccessible(true);
		this.rect = constructor.newInstance();
		final String[] names = { "left", "top", "right", "bottom" };
		for (int i = 0; i < 4; i++) {
			this.sides[i] = rectType.getDeclaredField(names[i]);
			this.sides[i].setAccessible(true);
		}
	}

	/** @return the window, or null off Windows and where LWJGL is not as expected: libGDX's grab serves then */
	public static WindowsPointerWindow open() {
		if (!System.getProperty("os.name", "").startsWith("Windows")) {
			return null;
		}
		try {
			return new WindowsPointerWindow();
		}
		catch (final ReflectiveOperationException | RuntimeException e) {
			Gdx.app.error("WindowsPointerWindow", "The pointer is grabbed instead of confined", e);
			return null;
		}
	}

	@Override
	public boolean isActive() {
		return Display.isActive();
	}

	@Override
	public int[] client() {
		try {
			this.clientRect.invoke(null, (Long) this.hwnd.invoke(this.display), this.rect);
			for (int i = 0; i < 4; i++) {
				this.client[i] = this.sides[i].getInt(this.rect);
			}
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		return this.client;
	}

	@Override
	public int[] workArea() {
		if (Display.isFullscreen()) {
			return this.client;
		}
		// Asked once per window place: the taskbar does not move in the middle of a game.
		final int place = (31 * ((31 * Display.getX()) + Display.getY())) + Display.getHeight();
		if ((this.workArea == null) || (place != this.workAreaFor)) {
			this.workAreaFor = place;
			final GraphicsEnvironment screens = GraphicsEnvironment.getLocalGraphicsEnvironment();
			this.workArea = pixels(screens.getMaximumWindowBounds(),
					screens.getDefaultScreenDevice().getDefaultConfiguration().getDefaultTransform());
		}
		return this.workArea;
	}

	/** AWT measures a scaled display in its own units; the window's place and the clipping are in pixels. */
	static int[] pixels(final Rectangle bounds, final AffineTransform scale) {
		return new int[] { (int) Math.round(bounds.x * scale.getScaleX()),
				(int) Math.round(bounds.y * scale.getScaleY()),
				(int) Math.round((bounds.x + bounds.width) * scale.getScaleX()),
				(int) Math.round((bounds.y + bounds.height) * scale.getScaleY()) };
	}

	@Override
	public void confine(final int[] area) {
		if (area != null) {
			this.clip.clear();
			this.clip.put(area).flip();
		}
		clip(area == null ? null : this.clip);
	}

	private void clip(final IntBuffer area) {
		try {
			this.clipCursor.invoke(null, area);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void hideArrow(final boolean hidden) {
		if (!hidden) {
			Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
			return;
		}
		if (this.blank == null) {
			final Pixmap empty = new Pixmap(32, 32, Pixmap.Format.RGBA8888);
			this.blank = Gdx.graphics.newCursor(empty, 0, 0);
			empty.dispose();
		}
		Gdx.graphics.setCursor(this.blank);
	}

	@Override
	public int pointerX() {
		return Gdx.input.getX();
	}

	@Override
	public int pointerY() {
		return Gdx.input.getY();
	}

	@Override
	public void standAt(final int x, final int y) {
		VirtualCursor.standAt(x, y);
	}

	@Override
	public void followPointer() {
		VirtualCursor.followSystemPointer();
	}
}
