package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentWeather;

/**
 * A weather effect over the squares of the map its rect touches, see {@link WeatherSquares}. One emitter draws the
 * particles of all its squares in view.
 */
public final class RenderWeatherEffect implements SimulationRenderComponentWeather {
	private static final Quaternion tiltHeap = new Quaternion();
	private static final Quaternion tiltHeap2 = new Quaternion();

	private final War3ID weatherId;
	private final WeatherType type;
	private final float minX;
	private final float minY;
	private final float maxX;
	private final float maxY;
	private final int[] squares = new int[4];
	/** The area of the squares. */
	private final float left;
	private final float bottom;
	private final float right;
	private final float top;
	private final MdxComplexInstance instance;
	private final WeatherEmission emission = new WeatherEmission();
	private boolean emissionConnected;
	private boolean emitting;
	private UnitSound ambientSound;
	private long ambientSoundId = -1;
	private boolean ambientSoundTried;
	private boolean enabled;
	private boolean removed;
	private Object savedForm;

	public RenderWeatherEffect(final War3MapViewer viewer, final War3ID weatherId, final WeatherType type,
			final MdxModel model, final float minX, final float minY, final float maxX, final float maxY) {
		this.weatherId = weatherId;
		this.type = type;
		this.minX = Math.min(minX, maxX);
		this.minY = Math.min(minY, maxY);
		this.maxX = Math.max(minX, maxX);
		this.maxY = Math.max(minY, maxY);
		final Rectangle map = viewer.terrain.getEntireMap();
		WeatherSquares.touched(map, this.minX, this.minY, this.maxX, this.maxY, this.squares);
		this.left = map.x + (this.squares[0] * WeatherSquares.SIDE);
		this.bottom = map.y + (this.squares[1] * WeatherSquares.SIDE);
		this.right = map.x + ((this.squares[2] + 1) * WeatherSquares.SIDE);
		this.top = map.y + ((this.squares[3] + 1) * WeatherSquares.SIDE);
		final ParticleEmitter2Object emitter = model.particleEmitters2.get(0);
		// The births come from the emission instead, see connectEmission().
		emitter.emissionRate = 0;
		emitter.width = WeatherSquares.SIDE;
		emitter.length = WeatherSquares.SIDE;
		this.instance = (MdxComplexInstance) model.addInstance();
		tiltHeap.setFromAxis(1, 0, 0, type.getTiltX());
		tiltHeap2.setFromAxis(0, 1, 0, type.getTiltY());
		this.instance.setLocalRotation(tiltHeap.mul(tiltHeap2));
		this.instance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		this.instance.setSequence(0);
		this.instance.setScene(viewer.worldScene);
	}

	/** Whether this weather is on in a square of the view, given as {@link WeatherSquares#touched} does. */
	boolean isIn(final int[] view) {
		return !this.removed && this.enabled && (Math.max(this.squares[0], view[0]) <= Math.min(this.squares[2], view[2]))
				&& (Math.max(this.squares[1], view[1]) <= Math.min(this.squares[3], view[3]));
	}

	boolean covers(final int column, final int row) {
		return (column >= this.squares[0]) && (column <= this.squares[2]) && (row >= this.squares[1])
				&& (row <= this.squares[3]);
	}

	float getHeight() {
		return this.type.getHeight();
	}

	void setSquares(final List<WeatherEmission.Square> inView) {
		this.emission.set(inView);
		this.emitting = true;
	}

	/** Off, or out of the view. */
	void stop() {
		if (this.emitting) {
			this.emission.set(new ArrayList<>());
			this.emitting = false;
		}
		stopAmbientSound();
	}

	/** Every frame with this weather in view; the particles come from the squares, see connectEmission(). */
	void show(final War3MapViewer viewer, final float targetX, final float targetY, final float viewMinX,
			final float viewMinY, final float viewMaxX, final float viewMaxY) {
		connectEmission();
		if ((this.ambientSoundId == -1) && !this.ambientSoundTried && (this.type.getAmbientSound() != null)) {
			// Weather ambience is heard over the whole view rather than from a point, and one try per time in view is
			// enough: a sound that cannot play now has no better chance on the next frame.
			this.ambientSoundTried = true;
			this.ambientSound = viewer.getUiSounds().getSound(this.type.getAmbientSound());
			if (this.ambientSound != null) {
				final AudioContext context = viewer.getUiAudioContext() != null ? viewer.getUiAudioContext()
						: viewer.worldScene.audioContext;
				this.ambientSoundId = this.ambientSound.play(context, targetX, targetY,
						viewer.terrain.getGroundHeight(targetX, targetY), true);
			}
		}
		// Only the order in which see-through things are drawn depends on this place.
		final float centerX = (Math.max(this.left, viewMinX) + Math.min(this.right, viewMaxX)) / 2;
		final float centerY = (Math.max(this.bottom, viewMinY) + Math.min(this.top, viewMaxY)) / 2;
		this.instance.setLocation(centerX, centerY,
				viewer.terrain.getGroundHeight(centerX, centerY) + this.type.getHeight());
	}

	/** The instance makes its emitters only when the scene first updates it. */
	private void connectEmission() {
		if (!this.emissionConnected && !this.instance.particleEmitters2.isEmpty()) {
			this.instance.particleEmitters2.get(0).setBirthSource(new ParticleEmitter2.BirthSource() {
				@Override
				public int births(final float dt) {
					final WeatherType type = RenderWeatherEffect.this.type;
					// The table's count is the most one square has alive. As a limit of the rate it keeps the weather
					// even: births that stopped at the count would come in waves.
					return RenderWeatherEffect.this.emission.births(dt,
							type.getEmissionRate() * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR,
							type.getMaxEmissionRate());
				}

				@Override
				public void place(final Vector3 out) {
					RenderWeatherEffect.this.emission.place(out);
				}
			});
			this.emissionConnected = true;
		}
	}

	private void stopAmbientSound() {
		if (this.ambientSoundId != -1) {
			this.ambientSound.stop(this.ambientSoundId);
			this.ambientSoundId = -1;
		}
		this.ambientSoundTried = false;
	}

	@Override
	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	@Override
	public void remove() {
		if (!this.removed) {
			this.removed = true;
			stop();
			this.instance.detach();
		}
	}

	@Override
	public boolean isRemoved() {
		return this.removed;
	}

	public War3ID getWeatherId() {
		return this.weatherId;
	}

	public float[] getRect() {
		return new float[] { this.minX, this.minY, this.maxX, this.maxY };
	}

	public Object getSavedForm() {
		return this.savedForm;
	}

	public void setSavedForm(final Object savedForm) {
		this.savedForm = savedForm;
	}
}
