package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.mdx.Particle2;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/**
 * Weather is born in whole squares of 512 of the map, at the table's rate on each square, evenly and without a random
 * number.
 */
class WeatherEmissionTest {
	private static final War3ID RAIN = War3ID.fromString("RAhr");
	private static final War3ID SNOW = War3ID.fromString("SNhs");
	private static final float RATE = 100;
	private static final float FRAME = 1 / 64f;

	private static final class GridlessScene extends WorldScene {
		private GridlessScene() {
			super(null, null);
		}

		@Override
		public void instanceMoved(final ModelInstance instance, final float x, final float y) {
		}
	}

	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final List<RenderWeatherEffect> effects = new ArrayList<>();
	private final WeatherSquares squares = new WeatherSquares();
	private final Vector3 camera = new Vector3();
	private float particleFactor;

	@BeforeEach
	void map() {
		this.particleFactor = WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = 1;
		final Camera view = TestObjects.allocate(Camera.class);
		TestObjects.set(view, "location", this.camera);
		TestObjects.set(view, "directionZ", new Vector3(0, 0, 1));
		this.viewer.worldScene = TestObjects.allocate(GridlessScene.class);
		TestObjects.set(this.viewer.worldScene, "camera", view);
		TestObjects.set(this.viewer.worldScene, "emitterObjectUpdater", new EmittedObjectUpdater());
		this.viewer.terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(this.viewer.terrain, "centerOffset", new float[2]);
		TestObjects.set(this.viewer.terrain, "mapSize", new int[2]);
		TestObjects.set(this.viewer.terrain, "entireMapRectangle", new Rectangle(-4096, -4096, 8192, 8192));
	}

	@AfterEach
	void restoreQuality() {
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = this.particleFactor;
	}

	/** A weather over a region, whose particles live for ten seconds and fall. */
	private final class Weather {
		private final RenderWeatherEffect effect;
		private final ParticleEmitter2 emitter;

		Weather(final War3ID id, final float minX, final float minY, final float maxX, final float maxY,
				final int maximum, final Quaternion tilt) {
			final WeatherType type = TestObjects.allocate(WeatherType.class);
			TestObjects.set(type, "emissionRate", RATE);
			TestObjects.set(type, "lifeSpan", 10f);
			TestObjects.set(type, "maxParticles", maximum);
			TestObjects.set(type, "height", 50f);
			final ParticleEmitter2Object emitterObject = TestObjects.allocate(ParticleEmitter2Object.class);
			emitterObject.lifeSpan = 10;
			emitterObject.speed = -10;
			emitterObject.width = 512;
			emitterObject.length = 512;
			emitterObject.headOrTail = HeadOrTail.HEAD;
			final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
			instance.scene = WeatherEmissionTest.this.viewer.worldScene;
			TestObjects.set(instance, "localLocation", new Vector3());
			instance.sequence = -1;
			final float[] matrix = new float[16];
			final float[] extras = new float[7];
			instance.nodes = new MdxNode[] { new MdxNode(matrix, 0, extras, 0) };
			tilt.toMatrix(matrix);
			extras[0] = tilt.x;
			extras[1] = tilt.y;
			extras[2] = tilt.z;
			extras[3] = tilt.w;
			instance.allowParticleSpawn = true;
			this.emitter = new ParticleEmitter2(instance, emitterObject) {
				@Override
				public void update(final float dt, final boolean visible) {
					updateEmission(dt);
					while (this.currentEmission >= 1) {
						emit();
					}
				}
			};
			instance.particleEmitters2 = Collections.singletonList(this.emitter);
			this.effect = TestObjects.allocate(RenderWeatherEffect.class);
			TestObjects.set(this.effect, "weatherId", id);
			TestObjects.set(this.effect, "type", type);
			final int[] touched = new int[4];
			final Rectangle map = WeatherEmissionTest.this.viewer.terrain.getEntireMap();
			WeatherSquares.touched(map, minX, minY, maxX, maxY, touched);
			TestObjects.set(this.effect, "squares", touched);
			TestObjects.set(this.effect, "instance", instance);
			TestObjects.set(this.effect, "ambientSoundId", -1L);
			TestObjects.set(this.effect, "emission", new WeatherEmission());
			this.effect.setEnabled(true);
			WeatherEmissionTest.this.effects.add(this.effect);
		}

		Weather(final War3ID id, final float minX, final float minY, final float maxX, final float maxY) {
			this(id, minX, minY, maxX, maxY, 1000000, new Quaternion());
		}

		Particle2 particle(final int index) {
			return this.emitter.objects.get(index);
		}
	}

	private void frame(final float dt, final Weather... weathers) {
		this.squares.update(this.viewer, this.effects);
		for (final Weather weather : weathers) {
			weather.emitter.update(dt, true);
		}
	}

	private void seconds(final int seconds, final Weather... weathers) {
		for (int i = 0; i < (seconds * 64); i++) {
			frame(FRAME, weathers);
		}
	}

	@Test
	void everySquareHasTheTablesRate() {
		final Weather rain = new Weather(RAIN, 0, 0, 1024, 1024);
		seconds(1, rain);
		assertEquals(400, rain.emitter.alive);
	}

	@Test
	void theNumberIsTheSameAtAnyFrameRate() {
		final Weather rain = new Weather(RAIN, 0, 0, 1024, 1024);
		for (int i = 0; i < 40; i++) {
			frame(1 / 8f, rain);
		}
		assertEquals(2000, rain.emitter.alive);
	}

	@Test
	void aLongFrameCountsAsHalfASecond() {
		final Weather rain = new Weather(RAIN, 0, 0, 1024, 1024);
		frame(5, rain);
		assertEquals(200, rain.emitter.alive);
	}

	@Test
	void theParticleSettingScalesTheRate() {
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = 0.5f;
		final Weather rain = new Weather(RAIN, 0, 0, 1024, 1024);
		seconds(1, rain);
		assertEquals(200, rain.emitter.alive);
	}

	@Test
	void aSmallRegionFillsItsWholeSquare() {
		final Weather rain = new Weather(RAIN, 700, 100, 800, 200);
		seconds(20, rain);
		assertEquals(2000, rain.emitter.alive);
		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float minY = Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		for (int i = 0; i < rain.emitter.alive; i++) {
			final Vector3 location = rain.particle(i).location;
			minX = Math.min(minX, location.x);
			maxX = Math.max(maxX, location.x);
			minY = Math.min(minY, location.y);
			maxY = Math.max(maxY, location.y);
			assertEquals(50, location.z, 0.01f);
		}
		assertTrue((minX >= 512) && (minX < 532), "from x " + minX);
		assertTrue((maxX <= 1024) && (maxX > 1004), "to x " + maxX);
		assertTrue((minY >= 0) && (minY < 20), "from y " + minY);
		assertTrue((maxY <= 512) && (maxY > 492), "to y " + maxY);
	}

	@Test
	void theSquaresCountFromTheMapsCornerAndEndWithTheMap() {
		final Rectangle map = new Rectangle(-1000, -4096, 2048, 8192);
		final int[] touched = new int[4];
		WeatherSquares.touched(map, -5000, 0, 5000, 10, touched);
		assertArrayEquals(new int[] { 0, 8, 3, 8 }, touched);
		WeatherSquares.touched(map, -488, 0, 24, 512, touched);
		assertArrayEquals(new int[] { 1, 8, 1, 8 }, touched);
		WeatherSquares.touched(map, 3000, 0, 4000, 512, touched);
		assertTrue(touched[2] < touched[0]);
		WeatherSquares.touched(map, -4000, 0, -3000, 512, touched);
		assertTrue(touched[2] < touched[0]);
	}

	@Test
	void differentTypesShareTheRateOfASquare() {
		final Weather rain = new Weather(RAIN, 0, 0, 1024, 512);
		final Weather snow = new Weather(SNOW, 0, 0, 512, 512);
		seconds(1, rain, snow);
		assertEquals(150, rain.emitter.alive);
		assertEquals(50, snow.emitter.alive);
	}

	@Test
	void twoOfOneTypeCountOnceOnASquare() {
		final Weather first = new Weather(RAIN, 0, 0, 512, 512);
		final Weather second = new Weather(RAIN, 100, 0, 1024, 512);
		seconds(1, first, second);
		assertEquals(100, first.emitter.alive);
		assertEquals(100, second.emitter.alive);
		first.effect.setEnabled(false);
		seconds(1, first, second);
		assertEquals(100, first.emitter.alive);
		assertEquals(300, second.emitter.alive);
	}

	@Test
	void onlyTheSquaresAroundTheCameraHaveParticles() {
		final Weather rain = new Weather(RAIN, -4096, -4096, 4096, 4096);
		seconds(1, rain);
		assertEquals(36 * 100, rain.emitter.alive);
		this.camera.set(100, 100, 0);
		seconds(1, rain);
		assertEquals((36 + 49) * 100, rain.emitter.alive);
	}

	@Test
	void theTablesCountLimitsASquare() {
		final Weather rain = new Weather(RAIN, 0, 0, 1024, 1024, 500, new Quaternion());
		seconds(1, rain);
		assertEquals(200, rain.emitter.alive);
	}

	@Test
	void aWeatherSwitchedOffHasNoBirths() {
		final Weather rain = new Weather(RAIN, 0, 0, 512, 512);
		seconds(1, rain);
		rain.effect.setEnabled(false);
		seconds(1, rain);
		assertEquals(100, rain.emitter.alive);
	}

	/** Turned about X, then about the emitter's own Y: the falling direction and the area of birth tilt together. */
	@Test
	void theAreaOfBirthIsTiltedWithTheDirection() {
		final Quaternion tilt = new Quaternion(Vector3.X, 20).mul(new Quaternion(Vector3.Y, 30));
		final Weather rain = new Weather(RAIN, 0, 0, 512, 512, 1000000, tilt);
		seconds(1, rain);
		final double x = Math.toRadians(20);
		final double y = Math.toRadians(30);
		final Vector3 falling = new Vector3((float) -Math.sin(y), (float) (Math.sin(x) * Math.cos(y)),
				(float) (-Math.cos(x) * Math.cos(y)));
		final Vector3 middle = new Vector3(256, 256, 50);
		assertEquals(100, rain.emitter.alive);
		for (int i = 0; i < rain.emitter.alive; i++) {
			final Particle2 particle = rain.particle(i);
			assertEquals(0, new Vector3(falling).scl(10).dst(particle.velocity), 0.001f);
			assertEquals(0, new Vector3(particle.location).sub(middle).dot(falling), 0.05f);
		}
	}
}
