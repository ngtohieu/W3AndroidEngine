package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxAttachment;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/** What is out of view for a while gives its nodes to what comes into view, and nobody sees it. */
class SkeletonsOutOfViewTest extends WorldFrameRig {
	private static final float FRAME = 1 / 60f;
	private static final int NODES = 40;
	private static final int COLUMNS = 100;
	private static final int ROWS = 20;
	private static final int STEP = 200;
	private static final int FAR = -90000;

	private WorldScene world;

	@BeforeEach
	void aWorld() {
		this.world = this.map.addWorldScene();
		this.world.setGridBounds(-1000, -3000, (COLUMNS * STEP) + 2000, 6000);
		this.world.camera.viewport(new Rectangle(0, 0, 800, 600));
		this.world.camera.ortho(-950, 950, -3000, 3000, -3000, 3000);
	}

	private static void moves(final MdlxGenericObject object, final War3ID kind, final float... to) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(to.length);
		timeline.name = kind;
		timeline.interpolationType = InterpolationType.LINEAR;
		final float[] from = new float[to.length];
		if (to.length == 4) {
			from[3] = 1;
		}
		timeline.frames = new long[] { 0, 500, 1000, 2000, 2500, 3000 };
		timeline.values = new float[][] { from, to, from, from, to, from };
		object.timelines.add(timeline);
	}

	private MdxModel model(final int seed, final int nodes, final int fires) throws Exception {
		final Random random = new Random(seed);
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Death", 2000));
		final MdlxTexture texture = new MdlxTexture();
		texture.setPath("skin.blp");
		file.getTextures().add(texture);
		for (int i = 0; i < (nodes + fires); i++) {
			final MdlxGenericObject node;
			if (i < (nodes - 1)) {
				final MdlxBone bone = new MdlxBone();
				node = bone;
				file.getBones().add(bone);
				if ((i % 2) == 0) {
					moves(node, AnimationMap.KGTR.getWar3id(), 5, 6, 7);
					moves(node, AnimationMap.KGRT.getWar3id(), 0, 0.6f, 0, 0.8f);
				}
			}
			else if (i < nodes) {
				final MdlxAttachment attachment = new MdlxAttachment();
				node = attachment;
				file.getAttachments().add(attachment);
			}
			else {
				final MdlxParticleEmitter2 fire = new MdlxParticleEmitter2();
				node = fire;
				fire.setEmissionRate(7);
				fire.setLifeSpan(0.5f);
				fire.setSpeed(50);
				fire.setRows(1);
				fire.setColumns(1);
				file.getParticleEmitters2().add(fire);
			}
			node.setName(i == 1 ? "Bone_Turret" : i == 2 ? "Bone_Head" : "Node" + i);
			node.setObjectId(i);
			node.setParentId(i == 0 ? -1 : random.nextInt(Math.min(i, nodes - 1)));
			file.getPivotPoints().add(new float[] { i, 1, 2 });
		}
		final MdxModel model = build(file);
		model.bounds.fromExtents(new float[] { -50, -50, -50 }, new float[] { 50, 50, 50 }, 90);
		return model;
	}

	private MdxComplexInstance made(final MdxModel model, final float x, final float y) {
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		instance.setLocation(x, y, 0);
		instance.setScene(this.world);
		instance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		instance.setSequence(0);
		return instance;
	}

	private void look(final float x) {
		this.world.camera.setLocation(new Vector3(x, 0, 0));
	}

	private void frames(final int count) {
		for (int i = 0; i < count; i++) {
			this.map.frame++;
			this.world.update(FRAME);
		}
	}

	private List<MdxComplexInstance> aBigMap() throws Exception {
		final MdxModel[] models = new MdxModel[10];
		for (int i = 0; i < models.length; i++) {
			models[i] = model(i, NODES, 0);
		}
		final List<MdxComplexInstance> all = new ArrayList<>();
		for (int i = 0; i < (COLUMNS * ROWS); i++) {
			all.add(made(models[(i * 7) % models.length], (i / ROWS) * STEP, ((i % ROWS) - 10) * STEP));
		}
		return all;
	}

	private static int nodesOf(final List<MdxComplexInstance> instances) {
		int nodes = 0;
		for (final MdxComplexInstance instance : instances) {
			nodes += instance.nodesHeld();
		}
		return nodes;
	}

	@Test
	void whatWasSeenOnceDoesNotHoldItsNodesForGood() throws Exception {
		final List<MdxComplexInstance> all = aBigMap();
		for (int x = 900; x < (COLUMNS * STEP); x += 10 * STEP) {
			look(x);
			frames(1);
			assertEquals(200, this.world.visibleInstances);
		}
		assertEquals(COLUMNS * ROWS * NODES, nodesOf(all));
		frames(1000);
		final int held = nodesOf(all);
		System.out.println("BENCH nodes of " + all.size() + " instances once all were seen: " + held);
		assertTrue(held <= 20000, held + " nodes");
		// what is looked at has its own
		for (final MdxComplexInstance instance : all.subList(all.size() - 200, all.size())) {
			assertEquals(NODES, instance.nodesHeld());
			assertSame(instance, instance.sortedNodes[0].parent);
		}
	}

	@Test
	void scrollingOverABigMapMakesNoGarbage() throws Exception {
		aBigMap();
		final int way = (COLUMNS - 10) * STEP;
		final int step = 20;
		final Runnable thereAndBack = () -> {
			for (int i = 0; i < (2 * way); i += step) {
				look(900 + (i < way ? i : (2 * way) - i));
				frames(1);
			}
		};
		final long bytes = AllocatedBytes.perRun(thereAndBack) / ((2 * way) / step);
		System.out.println("BENCH scrolling: " + bytes + " bytes a frame");
		assertTrue(bytes < 100, bytes + " bytes a frame");
	}

	private static float[] matrices(final MdxComplexInstance instance) throws Exception {
		return (float[]) TestObjects.get(instance, "nodeMatrices");
	}

	/** Both are far away for the same time; one of them without its nodes. */
	private void comesBackAsItWas(final int sequenceAway) throws Exception {
		final MdxModel model = model(3, 12, 2);
		final MdxComplexInstance gave = made(model, 0, 0);
		final MdxComplexInstance kept = made(model, 0, 0);
		final MdxComplexInstance another = made(model, 5000, 0);
		look(0);
		frames(20);
		look(FAR);
		// until the last particle is gone
		frames(40);
		final float[] matrices = matrices(gave);
		assertTrue(gave.letGoOfNodes());
		assertNull(gave.nodes);
		look(5000);
		frames(10);
		assertSame(matrices, matrices(another));
		for (final MdxComplexInstance instance : new MdxComplexInstance[] { gave, kept }) {
			instance.setSequence(sequenceAway);
			instance.setLocation(10, 20, 30);
		}
		look(FAR);
		frames(7);
		look(0);
		for (int i = 0; i < 40; i++) {
			frames(1);
			assertEquals(kept.frame, gave.frame);
			assertArrayEquals(matrices(kept), matrices(gave), "frame " + i);
			for (int k = 0; k < 2; k++) {
				for (final String field : new String[] { "currentEmission", "lastEmissionKey", "lastSquirtRate" }) {
					assertEquals(TestObjects.get(kept.particleEmitters2.get(k), field),
							TestObjects.get(gave.particleEmitters2.get(k), field), field + " in frame " + i);
				}
			}
		}
	}

	@Test
	void oneThatComesBackStandsAsIfItHadKeptItsNodes() throws Exception {
		comesBackAsItWas(0);
	}

	@Test
	void oneThatBeganSomethingElseMeanwhileIsSeenInIt() throws Exception {
		comesBackAsItWas(1);
	}

	@Test
	void anAttachmentPointAskedForOutOfViewIsWhereItWouldBe() throws Exception {
		final MdxModel model = model(3, 12, 0);
		final MdxComplexInstance gave = made(model, 300, 400);
		look(300);
		frames(20);
		final Vector3 before = new Vector3(gave.getAttachment(0).getWorldLocation(new Vector3()));
		assertFalse(before.epsilonEquals(new Vector3(), 1));
		assertTrue(gave.letGoOfNodes());
		assertEquals(before, gave.getAttachment(0).getWorldLocation(new Vector3()));
		assertEquals(12, gave.nodesHeld());
	}

	@Test
	void whatHangsOnTheNodesKeepsThem() throws Exception {
		final MdxModel model = model(3, 12, 1);
		final MdxComplexInstance instance = made(model, 0, 0);
		look(0);
		frames(30);
		assertFalse(instance.letGoOfNodes(), "a particle is still alive");
		instance.clearEmittedObjects();
		this.world.emitterObjectUpdater.update(FRAME);
		final MdxComplexInstance rider = made(model(4, 3, 0), 0, 0);
		rider.setParent(instance.getAttachment(0));
		assertFalse(instance.letGoOfNodes(), "a model hangs on it");
		rider.setParent(null);
		final MdxNode turned = instance.inefficientlyGetNodeByNameSearch("bone_turret");
		turned.setOverrideWorldRotation(new Quaternion(0, 0, 1, 0));
		instance.setSequence(1);
		look(FAR);
		frames(1);
		look(0);
		frames(1);
		instance.clearEmittedObjects();
		this.world.emitterObjectUpdater.update(FRAME);
		assertFalse(instance.letGoOfNodes(), "somebody turns it");
		turned.setOverrideWorldRotation(null);
		instance.setSequence(0);
		look(FAR);
		instance.forced = true;
		instance.updateFrame = -1;
		instance.update(0, this.world);
		assertTrue(instance.letGoOfNodes());
	}

	@Test
	void aTurretTurnsItsOwnBoneAfterItsNodesWentToAnother() throws Exception {
		final MdxModel model = model(3, 12, 0);
		final MdxComplexInstance instance = made(model, 0, 0);
		final UnitAnimationListenerImpl listener = new UnitAnimationListenerImpl(instance, 200, 270);
		final RenderUnit target = this.map.units.get(0);
		look(0);
		frames(2);
		listener.lockTurretFacing(target, new Vector3());
		listener.update();
		final MdxNode first = instance.inefficientlyGetNodeByNameSearch("bone_turret");
		assertNotNull(first.overrideWorldRotation);
		listener.clearTurretFacing();
		listener.update();
		instance.setSequence(1);
		frames(1);
		assertTrue(instance.letGoOfNodes());
		final MdxComplexInstance another = made(model, 0, 0);
		assertSame(first, another.inefficientlyGetNodeByNameSearch("bone_turret"));
		listener.lockTurretFacing(target, new Vector3());
		listener.update();
		assertNull(first.overrideWorldRotation);
		assertNotNull(instance.inefficientlyGetNodeByNameSearch("bone_turret").overrideWorldRotation);
	}
}
