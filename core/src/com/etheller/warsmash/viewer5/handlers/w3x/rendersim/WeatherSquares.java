package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/**
 * The squares of the map the weather is switched on in. A weather covers every square its region touches, whole; two of
 * one type count once on a square, and different types share its rate. Only the squares around the camera have
 * particles, so a weather over the whole map costs no more than one over the screen.
 */
public final class WeatherSquares {
	static final int SIDE = 512;
	// Calibration: how far around the camera target weather is emitted.
	private static final float VIEW_HALF_SIZE = 1536;
	private static final Vector3 rayHeap = new Vector3();

	private List<RenderWeatherEffect> shown = new ArrayList<>();
	private List<RenderWeatherEffect> found = new ArrayList<>();
	private final int[] view = { 0, 0, -1, -1 };
	private final int[] viewNow = new int[4];

	/**
	 * The columns and rows of the squares a region touches: first column, first row, last column, last row. A region
	 * outside the map has no squares, which leaves the last before the first.
	 */
	static void touched(final Rectangle map, final float minX, final float minY, final float maxX, final float maxY,
			final int[] out) {
		touched(map.x, map.width, minX, maxX, out, 0);
		touched(map.y, map.height, minY, maxY, out, 1);
	}

	private static void touched(final float mapStart, final float mapSize, final float min, final float max,
			final int[] out, final int at) {
		final float from = Math.max(min - mapStart, 0);
		final float to = Math.min(max - mapStart, mapSize);
		out[at] = (int) (from / SIDE);
		out[at + 2] = (from > to) || (from >= mapSize) ? out[at] - 1
				: Math.max(out[at], (int) Math.ceil(to / SIDE) - 1);
	}

	/** Every frame. */
	public void update(final War3MapViewer viewer, final List<RenderWeatherEffect> effects) {
		if (effects.isEmpty() && this.shown.isEmpty()) {
			return;
		}
		final Camera camera = viewer.worldScene.camera;
		float targetX = camera.location.x;
		float targetY = camera.location.y;
		final Vector3 forward = rayHeap.set(camera.directionZ).scl(-1);
		if (forward.z < -0.01f) {
			final float ground = viewer.terrain.getGroundHeight(targetX, targetY);
			final float distance = (ground - camera.location.z) / forward.z;
			targetX += forward.x * distance;
			targetY += forward.y * distance;
		}
		final Rectangle map = viewer.terrain.getEntireMap();
		final int[] now = this.viewNow;
		touched(map, targetX - VIEW_HALF_SIZE, targetY - VIEW_HALF_SIZE, targetX + VIEW_HALF_SIZE,
				targetY + VIEW_HALF_SIZE, now);
		boolean changed = false;
		for (int i = 0; i < now.length; i++) {
			changed |= now[i] != this.view[i];
			this.view[i] = now[i];
		}
		this.found.clear();
		for (int i = 0, n = effects.size(); i < n; i++) {
			final RenderWeatherEffect effect = effects.get(i);
			if (effect.isIn(now)) {
				this.found.add(effect);
			}
			else {
				effect.stop();
			}
		}
		changed |= !this.found.equals(this.shown);
		final List<RenderWeatherEffect> before = this.shown;
		this.shown = this.found;
		this.found = before;
		for (int i = 0, n = this.shown.size(); i < n; i++) {
			final RenderWeatherEffect effect = this.shown.get(i);
			if (changed) {
				effect.setSquares(squaresOf(viewer, map, this.shown, effect, now));
			}
			effect.show(viewer, targetX, targetY, targetX - VIEW_HALF_SIZE, targetY - VIEW_HALF_SIZE,
					targetX + VIEW_HALF_SIZE, targetY + VIEW_HALF_SIZE);
		}
	}

	private static List<WeatherEmission.Square> squaresOf(final War3MapViewer viewer, final Rectangle map,
			final List<RenderWeatherEffect> effects, final RenderWeatherEffect effect, final int[] view) {
		final List<WeatherEmission.Square> squares = new ArrayList<>();
		for (int row = view[1]; row <= view[3]; row++) {
			for (int column = view[0]; column <= view[2]; column++) {
				if (firstOfItsType(effects, effect, column, row) != effect) {
					continue;
				}
				final float x = map.x + ((column + 0.5f) * SIDE);
				final float y = map.y + ((row + 0.5f) * SIDE);
				squares.add(new WeatherEmission.Square(column, row, x, y,
						viewer.terrain.getGroundHeight(x, y) + effect.getHeight(), 1f / types(effects, column, row)));
			}
		}
		return squares;
	}

	/** The effect whose particles stand for all of this type on the square, null when none covers it. */
	private static RenderWeatherEffect firstOfItsType(final List<RenderWeatherEffect> effects,
			final RenderWeatherEffect effect, final int column, final int row) {
		if (!effect.covers(column, row)) {
			return null;
		}
		for (final RenderWeatherEffect other : effects) {
			if (other.covers(column, row) && other.getWeatherId().equals(effect.getWeatherId())) {
				return other;
			}
		}
		return null;
	}

	private static int types(final List<RenderWeatherEffect> effects, final int column, final int row) {
		int types = 0;
		for (final RenderWeatherEffect effect : effects) {
			if (firstOfItsType(effects, effect, column, row) == effect) {
				types++;
			}
		}
		return types;
	}
}
