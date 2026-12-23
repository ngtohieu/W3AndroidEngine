package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;

/** The bones of a frame are sent only when they differ from what the texture they are drawn from already holds. */
class BoneAtlasUploadTest {
	private final Map<Integer, float[]> textures = new HashMap<>();
	private int bound;
	private int uploads;
	private final GL20 gl = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[] { GL20.class },
			(proxy, method, args) -> {
				switch (method.getName()) {
				case "glGenTexture":
					this.textures.put(this.textures.size() + 1, new float[0]);
					return this.textures.size();
				case "glBindTexture":
					this.bound = (Integer) args[1];
					return null;
				case "glTexImage2D":
					this.textures.put(this.bound, new float[(Integer) args[3] * (Integer) args[4] * 4]);
					return null;
				case "glTexSubImage2D":
					this.uploads++;
					final FloatBuffer data = ((FloatBuffer) args[8]).duplicate();
					data.get(this.textures.get(this.bound), (Integer) args[3] * BoneAtlas.WIDTH * 4, data.remaining());
					return null;
				default:
					return null;
				}
			});

	private static float[] bones(final int count, final float value) {
		final float[] bones = new float[count * 16];
		Arrays.fill(bones, value);
		return bones;
	}

	private final Map<Integer, BoneAtlas.Place> places = new HashMap<>();
	private final Map<Integer, float[]> packed = new HashMap<>();
	/** Whether the instances know when their matrices did not change; one that works them out again does not. */
	private boolean knowsTheSame;

	private void frame(final BoneAtlas atlas, final float[]... instances) {
		atlas.begin();
		final int[] bases = new int[instances.length];
		for (int i = 0; i < instances.length; i++) {
			BoneAtlas.Place place = this.places.get(i);
			if ((place == null) || !place.isIn(atlas)) {
				place = new BoneAtlas.Place(atlas);
				this.places.put(i, place);
			}
			final boolean changed = !this.knowsTheSame || !Arrays.equals(instances[i], this.packed.get(i));
			this.packed.put(i, instances[i].clone());
			if (!atlas.keeps(place, instances[i].length, changed)) {
				atlas.add(place, instances[i]);
			}
			bases[i] = place.getBase();
		}
		atlas.upload();
		final float[] shown = this.textures.get(atlas.getTexture().texture);
		for (int i = 0; i < instances.length; i++) {
			for (int k = 0; k < instances[i].length; k++) {
				assertEquals(instances[i][k], shown[(bases[i] * 4) + k]);
			}
		}
	}

	@Test
	void theSameBonesAreSentOnce() {
		final BoneAtlas atlas = new BoneAtlas(this.gl);
		for (int i = 0; i < 100; i++) {
			frame(atlas, bones(20, 1), bones(7, 2));
		}
		assertEquals(1, this.uploads);
		frame(atlas, bones(20, 1), bones(7, 3));
		assertEquals(2, this.uploads);
	}

	@Test
	void bonesAnEarlierTextureHeldAreSentToTheOneDrawnFrom() {
		final BoneAtlas atlas = new BoneAtlas(this.gl);
		frame(atlas, bones(200, 1), bones(200, 2));
		frame(atlas, bones(200, 3));
		frame(atlas, bones(200, 3), bones(200, 2));
		assertEquals(3, this.uploads);
	}

	@Test
	void aTextureTheDriverLostIsFilledAgainAfterAWhile() {
		final BoneAtlas atlas = new BoneAtlas(this.gl);
		for (int i = 0; i < 300; i++) {
			frame(atlas, bones(20, 1));
		}
		assertEquals(3, this.uploads);
	}

	@Test
	void bonesThatAreKeptAreSentOnceMoreAndThenAsRarely() {
		this.knowsTheSame = true;
		final BoneAtlas atlas = new BoneAtlas(this.gl);
		for (int i = 0; i < 25; i++) {
			frame(atlas, bones(20, 1), bones(7, 2));
		}
		assertEquals(1, this.uploads);
		for (int i = 0; i < 75; i++) {
			frame(atlas, bones(20, 1), bones(7, 2));
		}
		// they go to the rows that are kept
		final int moved = this.uploads;
		assertTrue(moved <= 3, moved + " uploads");
		for (int i = 0; i < 100; i++) {
			frame(atlas, bones(20, 1), bones(7, 2));
		}
		assertTrue(this.uploads <= (moved + 1));
	}

	@Test
	void keptBonesTheDriverLostAreThereAgainAfterAWhile() {
		this.knowsTheSame = true;
		final BoneAtlas atlas = new BoneAtlas(this.gl);
		for (int i = 0; i < 200; i++) {
			frame(atlas, bones(20, 1), bones(7, 2));
		}
		for (final float[] texels : this.textures.values()) {
			Arrays.fill(texels, 0);
		}
		for (int i = 0; i < 130; i++) {
			atlas.begin();
			assertTrue(atlas.keeps(this.places.get(0), 320, false));
			assertTrue(atlas.keeps(this.places.get(1), 112, false));
			atlas.upload();
		}
		frame(atlas, bones(20, 1), bones(7, 2));
	}

	@Test
	void whatIsDrawnFromIsAlwaysWhatWasAddedWhenSomeIsKept() {
		this.knowsTheSame = true;
		whatIsDrawnFromIsAlwaysWhatWasAdded();
	}

	@Test
	void whatIsDrawnFromIsAlwaysWhatWasAdded() {
		final Random random = new Random(3);
		for (int round = 0; round < 40; round++) {
			final BoneAtlas atlas = new BoneAtlas(this.gl);
			float[][] instances = {};
			int frames = 0;
			this.uploads = 0;
			for (int i = 0; i < 200; i++) {
				final int act = random.nextInt(6);
				if (act == 0) {
					instances = new float[1 + random.nextInt(40)][];
					for (int k = 0; k < instances.length; k++) {
						instances[k] = bones(1 + random.nextInt(random.nextInt(20) == 0 ? 400 : 60), random.nextInt(3));
					}
				}
				else if ((act == 1) && (instances.length > 1)) {
					instances = Arrays.copyOf(instances, 1 + random.nextInt(instances.length));
				}
				else if ((act == 2) && (instances.length > 0)) {
					instances[random.nextInt(instances.length)][random.nextInt(16)] = random.nextInt(3);
				}
				if (instances.length > 0) {
					frame(atlas, instances);
					frames++;
				}
			}
			assertTrue(this.uploads < frames);
		}
	}
}
