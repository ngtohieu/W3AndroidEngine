package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.mdx.Particle2;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxAttachment;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/** The nodes and particles of a missile that is over serve the next one, which must be in every field like a new one. */
class SpareSkeletonTest extends WorldFrameRig {
	private static final float FRAME = 1 / 60f;

	private static void moves(final MdlxGenericObject object, final War3ID kind, final float... to) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(to.length);
		timeline.name = kind;
		timeline.interpolationType = InterpolationType.LINEAR;
		final float[] from = new float[to.length];
		if (to.length == 4) {
			from[3] = 1;
		}
		timeline.frames = new long[] { 0, 1000, 2000, 3000 };
		timeline.values = new float[][] { from, to, to, from };
		object.timelines.add(timeline);
	}

	private MdxModel shot(final int bones, final int fires) throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Death", 2000));
		final MdlxTexture texture = new MdlxTexture();
		texture.setPath("skin.blp");
		file.getTextures().add(texture);
		int id = 0;
		for (int i = 0; i < bones; i++) {
			final MdlxBone bone = new MdlxBone();
			bone.setName("Bone" + i);
			bone.setObjectId(id++);
			bone.setParentId(i - 1);
			if ((i % 2) == 0) {
				moves(bone, AnimationMap.KGTR.getWar3id(), 5, 6, 7);
				moves(bone, AnimationMap.KGRT.getWar3id(), 0, 0.6f, 0, 0.8f);
				moves(bone, AnimationMap.KGSC.getWar3id(), 2, 3, 4);
			}
			file.getBones().add(bone);
			file.getPivotPoints().add(new float[] { i, 1, 2 });
		}
		final MdlxAttachment attachment = new MdlxAttachment();
		attachment.setName("Origin Ref");
		attachment.setObjectId(id++);
		file.getAttachments().add(attachment);
		file.getPivotPoints().add(new float[3]);
		for (int i = 0; i < fires; i++) {
			final MdlxParticleEmitter2 fire = new MdlxParticleEmitter2();
			fire.setName("Fire" + i);
			fire.setObjectId(id++);
			fire.setParentId(0);
			fire.setEmissionRate(30);
			fire.setLifeSpan(0.5f);
			fire.setSpeed(50);
			fire.setGravity(20);
			fire.setRows(1);
			fire.setColumns(1);
			file.getParticleEmitters2().add(fire);
			file.getPivotPoints().add(new float[] { 0, i, 0 });
		}
		return build(file);
	}

	private void frames(final MdxComplexInstance instance, final int count) {
		for (int i = 0; i < count; i++) {
			instance.updateFrame = -1;
			instance.update(FRAME, this.map.worldScene);
			this.map.worldScene.emitterObjectUpdater.update(FRAME);
		}
	}

	private MdxComplexInstance made(final MdxModel model) {
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		instance.setScene(this.map.worldScene);
		return instance;
	}

	/** Everything a missile, an effect or a script does to the nodes of a model, and more. */
	private void aWildLife(final MdxComplexInstance instance) throws Exception {
		instance.setTeamColor(3);
		instance.setVertexColor(0.1f, 0.2f, 0.3f, 0.4f);
		instance.setAnimationSpeed(2.5f);
		instance.setBlendTime(400);
		instance.setLocation(100, 200, 300);
		instance.setUniformScale(3);
		instance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		instance.setSequence(0);
		final MdxComplexInstance rider = made(shot(1, 0));
		rider.setParent(instance.getAttachment(0));
		frames(instance, 20);
		instance.setSequence(1);
		frames(instance, 5);
		instance.hide();
		frames(instance, 2);
		instance.show();
		instance.inefficientlyGetNodeByNameSearch("Bone1").setOverrideWorldRotation(new Quaternion(0, 1, 0, 0));
		instance.particleEmitters2.get(0).setBirthSource(new ParticleEmitter2.BirthSource() {
			@Override
			public int births(final float dt) {
				return 1;
			}

			@Override
			public void place(final Vector3 out) {
				out.set(9, 9, 9);
			}
		});
		for (final MdxNode node : instance.nodes) {
			node.billboarded = node.billboardedX = node.billboardedY = node.billboardedZ = true;
			node.dontInheritRotation = node.dontInheritScaling = node.dontInheritTranslation = true;
			node.visible = node.dirty = false;
			node.wasDirty = true;
		}
		instance.paused = true;
		frames(instance, 3);
		instance.paused = false;
		for (final MdxNode node : instance.nodes) {
			node.billboardedX = node.billboardedY = node.billboardedZ = false;
			node.visible = true;
		}
		frames(instance, 5);
		rider.setParent(null);
		this.map.worldScene.removeInstance(rider);
	}

	/** Out of the world as a missile leaves it: at once, or with its last particle. */
	private void over(final MdxComplexInstance instance) {
		assertTrue(this.map.worldScene.leaveParticles(instance));
		for (int i = 0; (i < 200) && (instance.scene != null); i++) {
			this.map.worldScene.update(FRAME);
		}
		assertNull(instance.scene);
	}

	private static List<Field> fields(final Class<?> of) {
		final List<Field> fields = new ArrayList<>();
		for (Class<?> type = of; type != null; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers())) {
					fields.add(field);
				}
			}
		}
		return fields;
	}

	/** Walks both side by side; what both hold in common (the model, the shared poses) is the same by being the same. */
	private static void same(final String path, final Object reused, final Object fresh, final Map<Object, Object> seen)
			throws Exception {
		if ((reused == fresh) || ((fresh != null) && (seen.get(fresh) == reused))) {
			return;
		}
		assertNotNull(reused, path);
		assertNotNull(fresh, path);
		assertSame(fresh.getClass(), reused.getClass(), path);
		if ((fresh instanceof Number) || (fresh instanceof Boolean) || (fresh instanceof String)
				|| (fresh instanceof Enum)) {
			assertEquals(fresh, reused, path);
			return;
		}
		assertNull(seen.put(fresh, reused), path + " is shared differently");
		if (fresh instanceof List) {
			final List<?> list = (List<?>) fresh;
			assertEquals(list.size(), ((List<?>) reused).size(), path);
			for (int i = 0; i < list.size(); i++) {
				same(path + "[" + i + "]", ((List<?>) reused).get(i), list.get(i), seen);
			}
			return;
		}
		if (fresh.getClass().isArray()) {
			assertEquals(Array.getLength(fresh), Array.getLength(reused), path);
			for (int i = 0; i < Array.getLength(fresh); i++) {
				same(path + "[" + i + "]", Array.get(reused, i), Array.get(fresh, i), seen);
			}
			return;
		}
		assertTrue(fresh.getClass().getName().startsWith("com."), path + " is a " + fresh.getClass());
		for (final Field field : fields(fresh.getClass())) {
			field.setAccessible(true);
			if ((fresh instanceof MdxComplexInstance) && field.getName().equals("skeleton")) {
				// where a reused one has its nodes from
				assertNull(field.get(fresh));
				continue;
			}
			if ((fresh instanceof MdxComplexInstance) && field.getName().equals("nodesPlace")) {
				// each has a place of its own in the list of its scene
				continue;
			}
			if ((fresh instanceof ParticleEmitter2) && field.getName().equals("objects")) {
				// The one thing a reused one has over a new one: particles made already, each as good as new.
				assertEquals(0, ((ParticleEmitter2) fresh).objects.size());
				for (final Particle2 kept : ((ParticleEmitter2) reused).objects) {
					same(path + ".particle", kept, new Particle2((ParticleEmitter2) reused), new IdentityHashMap<>());
				}
				continue;
			}
			same(path + "." + field.getName(), field.get(reused), field.get(fresh), seen);
		}
	}

	@Test
	void aReusedOneIsInEveryFieldLikeANewOne() throws Exception {
		final MdxModel model = shot(5, 2);
		final MdxComplexInstance wild = made(model);
		aWildLife(wild);
		final SkeletalNode[] nodes = wild.sortedNodes;
		over(wild);
		assertNull(wild.nodes);
		final MdxComplexInstance reused = made(model);
		final MdxComplexInstance fresh = made(model);
		reused.getLights();
		fresh.getLights();
		assertSame(nodes, reused.sortedNodes);
		assertNotSame(nodes, fresh.sortedNodes);
		assertNotEquals(0, reused.particleEmitters2.get(0).objects.size());
		same("instance", reused, fresh, new IdentityHashMap<>());

		reused.setSequence(0);
		fresh.setSequence(0);
		// particles are born by chance, so the two are compared without
		reused.emittersSuppressed = fresh.emittersSuppressed = true;
		for (int i = 0; i < 10; i++) {
			frames(reused, 1);
			frames(fresh, 1);
			same("instance", reused, fresh, new IdentityHashMap<>());
		}
	}

	@Test
	void oneThatIsUsedAfterItIsOverHasNodesOfItsOwn() throws Exception {
		final MdxModel model = shot(2, 1);
		final MdxComplexInstance instance = made(model);
		instance.setSequence(0);
		frames(instance, 30);
		over(instance);
		final MdxComplexInstance next = made(model);
		next.getLights();
		instance.getLights();
		assertNotSame(next.nodes, instance.nodes);
		assertSame(instance, instance.nodes[0].parent);
		assertSame(next, next.nodes[0].parent);
	}

	@Test
	void nodesThatStillCarryAnotherModelAreNotTaken() throws Exception {
		final MdxModel model = shot(2, 1);
		final MdxComplexInstance instance = made(model);
		final MdxComplexInstance rider = made(shot(1, 0));
		rider.setParent(instance.getAttachment(0));
		this.map.worldScene.removeInstance(instance);
		final MdxNode[] nodes = instance.nodes;
		instance.retire();
		assertSame(nodes, instance.nodes);
	}

	@Test
	void whatAMissileMakes() throws Exception {
		for (final int[] kind : new int[][] { { 1, 1 }, { 5, 2 }, { 12, 3 } }) {
			final MdxModel model = shot(kind[0], kind[1]);
			final long[] bytes = new long[2];
			for (int retiring = 0; retiring < 2; retiring++) {
				final boolean retires = retiring == 1;
				bytes[retiring] = AllocatedBytes.perRun(() -> {
					final MdxComplexInstance instance = made(model);
					instance.setTeamColor(1);
					instance.setSequence(0);
					frames(instance, 30);
					instance.clearEmittedObjects();
					this.map.worldScene.emitterObjectUpdater.update(FRAME);
					this.map.worldScene.removeInstance(instance);
					if (retires) {
						instance.retire();
					}
				});
			}
			System.out.println("BENCH missile of " + kind[0] + " bones and " + kind[1] + " emitters: " + bytes[0]
					+ " bytes, " + bytes[1] + " with the last one's nodes");
			assertTrue(bytes[1] < (bytes[0] / 2), bytes[1] + " of " + bytes[0] + " bytes");
			// the instance and its colors, whatever hangs on it
			assertTrue(bytes[1] <= 1300, bytes[1] + " bytes");
		}
	}
}
