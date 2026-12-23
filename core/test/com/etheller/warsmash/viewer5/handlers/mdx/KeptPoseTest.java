package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.UpdatableObject;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/**
 * An instance whose clock stands still keeps its pose instead of working it out again, and shows the same as one that
 * works it out in every frame.
 */
class KeptPoseTest {
	private static final int LENGTH = 1000;
	private static final int SEQUENCES = 3;
	private static final int BILLBOARDED = 0x8;
	private static final int BILLBOARDED_Z = 0x40;
	private static final float MARK = 12345f;

	private final SimpleScene scene = scene();

	private static SimpleScene scene() {
		final SimpleScene scene = TestObjects.allocate(SimpleScene.class);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		camera.perspective(1, 800f / 600, 16, 5000);
		camera.update();
		TestObjects.set(scene, "camera", camera);
		TestObjects.set(scene, "allInstances", new ArrayList<>());
		return scene;
	}

	private static MdlxFloatArrayTimeline timeline(final Random random, final String name, final int size,
			final boolean global) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(size);
		timeline.name = War3ID.fromString(name);
		timeline.interpolationType = InterpolationType.LINEAR;
		timeline.globalSequenceId = global ? 0 : -1;
		final int keys = 2 + random.nextInt(6);
		timeline.frames = new long[keys];
		timeline.values = new float[keys][];
		for (int i = 0; i < keys; i++) {
			timeline.frames[i] = (i * (global ? 700L : LENGTH * SEQUENCES)) / keys;
			final float[] value = new float[size];
			for (int k = 0; k < size; k++) {
				value[k] = (random.nextFloat() * 2) - 0.5f;
			}
			if (size == 4) {
				final Quaternion rotation = new Quaternion(value[0], value[1], value[2], value[3]).nor();
				value[0] = rotation.x;
				value[1] = rotation.y;
				value[2] = rotation.z;
				value[3] = rotation.w;
			}
			timeline.values[i] = value;
		}
		return timeline;
	}

	private static MdxModel model(final Random random, final int bones, final boolean billboards) {
		final MdlxModel parsed = new MdlxModel();
		for (int i = 0; i < SEQUENCES; i++) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = "Stand " + i;
			sequence.interval = new long[] { i * LENGTH, ((i + 1) * LENGTH) - 1 };
			// the last one plays once, the others go round
			sequence.flags = i == (SEQUENCES - 1) ? 1 : 0;
			parsed.sequences.add(sequence);
		}
		parsed.globalSequences.add(700L);
		for (int i = 0; i < bones; i++) {
			final MdlxBone bone = new MdlxBone();
			bone.name = "Bone" + i;
			bone.objectId = i;
			bone.parentId = i == 0 ? -1 : random.nextInt(i + 1) - 1;
			if (billboards && (random.nextInt(3) == 0)) {
				bone.flags |= random.nextBoolean() ? BILLBOARDED : BILLBOARDED_Z;
			}
			if (random.nextInt(3) != 0) {
				bone.timelines.add(timeline(random, "KGTR", 3, random.nextInt(4) == 0));
			}
			if (random.nextInt(3) != 0) {
				bone.timelines.add(timeline(random, "KGRT", 4, random.nextInt(4) == 0));
			}
			if (random.nextInt(3) == 0) {
				bone.timelines.add(timeline(random, "KGSC", 3, false));
			}
			parsed.bones.add(bone);
			parsed.pivotPoints.add(new float[] { random.nextInt(50), random.nextInt(50), random.nextInt(50) });
		}
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "textureMappers", new HashMap<>());
		final MdxModel model = new MdxModel(null, viewer, ".mdx", null, "made.mdx");
		try {
			model.load(parsed);
		}
		catch (final java.io.IOException e) {
			throw new AssertionError(e);
		}
		model.ok = true;
		return model;
	}

	private MdxComplexInstance instance(final MdxModel model) {
		final MdxComplexInstance instance = new MdxComplexInstance(model);
		instance.load();
		instance.scene = this.scene;
		instance.setSequenceLoopMode(SequenceLoopMode.MODEL_LOOP);
		return instance;
	}

	private static Field field(final String name) throws ReflectiveOperationException {
		final Field field = MdxComplexInstance.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static float[] matrices(final MdxComplexInstance instance) throws ReflectiveOperationException {
		return (float[]) field("nodeMatrices").get(instance);
	}

	private static void frame(final MdxComplexInstance instance, final float dt) {
		instance.recalculateTransformation();
		instance.updateAnimations(dt);
	}

	/** Writes over a place of the pose, which only working it out again puts right, and tells whether it stayed. */
	private static boolean keepsPose(final MdxComplexInstance instance, final float dt)
			throws ReflectiveOperationException {
		final float[] matrices = matrices(instance);
		final float before = matrices[0];
		matrices[0] = MARK;
		frame(instance, dt);
		final boolean kept = matrices[0] == MARK;
		if (kept) {
			matrices[0] = before;
		}
		return kept;
	}

	@Test
	void whileNoTimePassesThePoseIsKept() throws ReflectiveOperationException {
		for (int seed = 0; seed < 20; seed++) {
			final MdxComplexInstance instance = instance(model(new Random(seed), 8, true));
			instance.setSequence(0);
			frame(instance, 0.1f);
			for (int i = 0; i < 5; i++) {
				assertTrue(keepsPose(instance, 0));
			}
		}
	}

	@Test
	void aSequenceThatEndedKeepsItsLastPose() throws ReflectiveOperationException {
		final MdxComplexInstance instance = instance(model(new Random(4), 8, false));
		instance.setSequence(SEQUENCES - 1);
		frame(instance, 0.5f);
		frame(instance, 2f);
		assertTrue(instance.sequenceEnded);
		frame(instance, 0.1f);
		assertTrue(keepsPose(instance, 0.1f));
		instance.setSequence(0);
		assertTrue(!keepsPose(instance, 0));
	}

	@Test
	void theObjectsOfTheNodesGoOnInAKeptPose() {
		final MdxComplexInstance instance = instance(model(new Random(4), 3, false));
		instance.setSequence(0);
		frame(instance, 0.1f);
		final int[] updates = new int[1];
		final UpdatableObject object = (dt, visible) -> updates[0] += visible ? 1 : 100;
		instance.nodes[1].object = object;
		frame(instance, 0);
		frame(instance, 0);
		assertEquals(2, updates[0]);
	}

	/** Its look was left out while the fog hid it, and it comes into sight as its update waits for the workers. */
	@Test
	void aKeptPoseGetsTheLookNobodySawItTake() {
		final int[] looks = new int[1];
		final MdxComplexInstance instance = new MdxComplexInstance(model(new Random(4), 3, false)) {
			@Override
			public void updateBatches(final boolean forced) {
				looks[0]++;
				super.updateBatches(forced);
			}
		};
		instance.load();
		instance.scene = this.scene;
		instance.setSequence(0);
		frame(instance, 0.1f);
		TestObjects.set(instance, "unseen", true);
		looks[0] = 0;
		frame(instance, 0.1f);
		frame(instance, 0);
		assertEquals(0, looks[0]);
		TestObjects.set(instance, "heldScene", this.scene);
		TestObjects.set(instance, "heldForced", false);
		TestObjects.call(instance, "seen", new Class<?>[0]);
		instance.updateIsolated();
		assertEquals(1, looks[0]);
		instance.updateIsolated();
		assertEquals(1, looks[0]);
	}

	/** Two of the same, one of which is made to work out its pose in every frame, go through the same. */
	@Test
	void aKeptPoseIsTheOneWorkedOut() throws ReflectiveOperationException {
		final Field poseKept = field("poseKept");
		int kept = 0;
		for (int seed = 0; seed < 150; seed++) {
			final Random random = new Random(seed);
			final MdxModel model = model(random, 2 + random.nextInt(10), (seed % 2) == 0);
			final MdxComplexInstance one = instance(model);
			final MdxComplexInstance other = instance(model);
			final MdxComplexInstance[] both = { one, other };
			if (random.nextInt(3) == 0) {
				one.setBlendTime(150);
				other.setBlendTime(150);
			}
			for (final MdxComplexInstance instance : both) {
				instance.setSequence(0);
				frame(instance, 0);
			}
			boolean turret = false;
			for (int step = 0; step < 300; step++) {
				final int act = random.nextInt(24);
				final int number = random.nextInt(1000);
				final Quaternion turned = new Quaternion().setFromAxisRad(0, 0, 1, number);
				if (act == 5) {
					turret = !turret;
				}
				if (act == 6) {
					this.scene.camera.setRotation(new Quaternion().setFromAxisRad(1, 0, 0, number));
					this.scene.camera.update();
				}
				for (final MdxComplexInstance instance : both) {
					switch (act) {
					case 0:
						instance.setSequence(number % SEQUENCES);
						break;
					case 1:
						instance.setLocation(number, 0, 0);
						break;
					case 2:
						instance.setFrameByRatio(number / 1000f);
						break;
					case 3:
						instance.setAnimationSpeed(number % 3);
						break;
					case 4:
						instance.setLocalRotation(turned);
						break;
					case 5:
						final MdxNode node = instance.nodes[1 % instance.nodes.length];
						node.setOverrideWorldRotation(turret ? turned : null);
						if ((number % 2) == 0) {
							// as a blend into another sequence leaves it: the turn takes effect from here on
							node.preOverrideLocalRotation = null;
						}
						break;
					case 7:
						if (turret) {
							instance.nodes[1 % instance.nodes.length].overrideWorldRotation.set(turned);
						}
						break;
					case 8:
						instance.endBlending();
						break;
					default:
						break;
					}
				}
				final float dt = random.nextBoolean() ? 0 : random.nextInt(60) / 1000f;
				poseKept.setBoolean(other, false);
				if (poseKept.getBoolean(one)) {
					kept++;
				}
				frame(one, dt);
				frame(other, dt);
				assertArrayEquals(matrices(other), matrices(one), "seed " + seed + " step " + step + " act " + act);
				assertArrayEquals((float[]) field("nodeExtras").get(other), (float[]) field("nodeExtras").get(one));
				for (int i = 0; i < one.nodes.length; i++) {
					final SkeletalNode node = one.nodes[i];
					assertEquals(other.nodes[i].visible, node.visible);
				}
			}
		}
		assertNotEquals(0, kept);
	}
}
