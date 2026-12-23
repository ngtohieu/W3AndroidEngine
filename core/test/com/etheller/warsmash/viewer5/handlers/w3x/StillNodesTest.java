package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeosetAnimation;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;

/** A model that stands still has only those nodes updated that its sequence moves, and is posed as if all were. */
class StillNodesTest extends WorldFrameRig {
	private static final int BILLBOARDED = 0x8;
	private static final int BILLBOARDED_X = 0x10;

	private static MdlxBone bone(final MdlxModel file, final int parent, final int flags) {
		final MdlxBone bone = new MdlxBone();
		final int id = file.getBones().size();
		bone.setName("Bone" + id);
		bone.setObjectId(id);
		bone.setParentId(parent);
		bone.flags = flags;
		file.getBones().add(bone);
		file.getPivotPoints().add(new float[] { id * 3, 5, id * 7 });
		return bone;
	}

	/** Turns in the sequence that starts at the time, and stands turned in the others. */
	private static void turn(final MdlxBone bone, final long at) {
		final MdlxFloatArrayTimeline turning = new MdlxFloatArrayTimeline(4);
		turning.name = AnimationMap.KGRT.getWar3id();
		turning.interpolationType = InterpolationType.LINEAR;
		turning.frames = new long[] { at, at + 500, at + 1000, 6000 };
		turning.values = new float[][] { { 0, 0, 0, 1 }, { 0, 0.6f, 0, 0.8f }, { 0, 0, 0, 1 }, { 0.6f, 0, 0, 0.8f } };
		bone.timelines.add(turning);
	}

	/**
	 * A standing bone (0) with one that turns in the first sequence (1) and what hangs on it (2), two that face the
	 * camera (3, 5) with one on the first (4), and one that hides in the second sequence (6) with one on it (7).
	 */
	private MdxModel statue() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Stand - 2", 2000));
		file.getSequences().add(sequence("Stand - 3", 4000));
		file.getSequences().add(sequence("Stand - 4", 6000));
		final MdlxTexture texture = new MdlxTexture();
		texture.setPath("skin.blp");
		file.getTextures().add(texture);
		bone(file, -1, 0);
		turn(bone(file, 0, 0), 0);
		bone(file, 1, 0);
		bone(file, 0, BILLBOARDED);
		bone(file, 3, 0);
		bone(file, 0, BILLBOARDED_X);
		final MdlxBone hiding = bone(file, 0, 0);
		hiding.setGeosetId(0);
		hiding.setGeosetAnimationId(0);
		bone(file, 6, 0);
		final MdlxLayer layer = new MdlxLayer();
		layer.setTextureId(0);
		final MdlxMaterial material = new MdlxMaterial();
		material.getLayers().add(layer);
		file.getMaterials().add(material);
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.setVertices(new float[] { 0, 0, 0, 50, 0, 0, 0, 0, 50 });
		geoset.setNormals(new float[9]);
		geoset.setFaces(new short[] { 0, 1, 2 });
		geoset.setFaceTypeGroups(new long[] { 4 });
		geoset.setFaceGroups(new long[] { 3 });
		geoset.setVertexGroups(new short[3]);
		geoset.setMatrixGroups(new long[] { 1 });
		geoset.setMatrixIndices(new long[] { 6 });
		geoset.setUvSets(new float[][] { new float[6] });
		file.getGeosets().add(geoset);
		final MdlxFloatTimeline hide = new MdlxFloatTimeline();
		hide.name = AnimationMap.KGAO.getWar3id();
		hide.interpolationType = InterpolationType.DONT_INTERP;
		hide.frames = new long[] { 0, 2000, 2400, 2700, 4000 };
		hide.values = new float[][] { { 1 }, { 1 }, { 0 }, { 0.5f }, { 0 } };
		final MdlxGeosetAnimation hides = new MdlxGeosetAnimation();
		hides.setGeosetId(0);
		hides.timelines.add(hide);
		file.getGeosetAnimations().add(hides);
		return build(file);
	}

	private MdxComplexInstance raise(final MdxModel model) {
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		instance.setLocation(0, 0, 0);
		instance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		instance.setSequence(0);
		instance.setScene(this.map.worldScene);
		return instance;
	}

	private boolean paused;

	private void play(final MdxComplexInstance allUpdated) {
		TestObjects.call(allUpdated, "unsettle", new Class<?>[0]);
		this.map.frame++;
		this.map.worldScene.update(this.paused ? 0 : 1 / 60f);
	}

	private static int updated(final MdxComplexInstance instance) {
		return ((int[]) TestObjects.get(TestObjects.call(instance.model, "sequenceMotion", new Class<?>[] { int.class },
				instance.sequence), "nodes")).length;
	}

	private static Object settled(final MdxComplexInstance instance) {
		return TestObjects.get(instance, "settledOrientation");
	}

	@Test
	void onlyWhatTheSequenceMovesIsUpdated() throws Exception {
		final MdxComplexInstance instance = raise(statue());
		final int[] expected = { 2, 2, 0, 0 };
		for (int sequence = 0; sequence < expected.length; sequence++) {
			instance.setSequence(sequence);
			this.map.worldScene.update(1 / 60f);
			this.map.frame++;
			this.map.worldScene.update(1 / 60f);
			this.map.frame++;
			this.map.worldScene.update(1 / 60f);
			this.map.frame++;
			assertNotNull(settled(instance));
			assertEquals(expected[sequence], updated(instance));
		}
		instance.setLocation(5, 0, 0);
		this.map.worldScene.update(1 / 60f);
		assertNull(settled(instance));
	}

	/** A unit that stands is placed again every frame, which changes nothing about it. */
	@Test
	void whatIsPutWhereItIsAlreadyIsNotPlacedAgain() throws Exception {
		final MdxComplexInstance instance = raise(statue());
		final Quaternion facing = new Quaternion(new Vector3(0, 0, 1), 40);
		instance.moveTo(new float[] { 5, 6, 7 });
		instance.setLocalRotation(facing);
		assertTrue(instance.dirty);
		play(instance);
		assertFalse(instance.dirty);
		instance.moveTo(new float[] { 5, 6, 7 });
		instance.setLocalRotation(facing);
		assertFalse(instance.dirty);
		instance.moveTo(new float[] { 5, 6, 8 });
		assertTrue(instance.dirty);
		play(instance);
		instance.setLocalRotation(new Quaternion());
		assertTrue(instance.dirty);
	}

	@Test
	void aBoneLetGoOfGoesBackInASequenceWithoutKeysForIt() throws Exception {
		final MdxModel model = statue();
		final MdxComplexInstance untouched = raise(model);
		final MdxComplexInstance turned = raise(model);
		play(untouched);
		turned.nodes[1].setOverrideWorldRotation(new Quaternion(new Vector3(0, 0, 1), 40));
		turned.setBlendTime(1);
		untouched.setSequence(2);
		turned.setSequence(2);
		for (int i = 0; i < 5; i++) {
			play(untouched);
		}
		final float expected = untouched.nodes[1].worldRotationZ();
		assertEquals(Math.sin(Math.toRadians(20)), turned.nodes[1].worldRotationZ(), 0.0001);
		turned.nodes[1].setOverrideWorldRotation(null);
		play(untouched);
		assertEquals(expected, turned.nodes[1].worldRotationZ());
	}

	/** The nodes that face the camera are none of those a standing model has updated. */
	@Test
	void aPausedGamesModelsTurnToACameraThatTurns() throws Exception {
		final MdxModel model = statue();
		final MdxComplexInstance instance = raise(model);
		final MdxComplexInstance all = raise(model);
		for (int i = 0; i < 5; i++) {
			play(all);
		}
		assertNotNull(settled(instance));
		this.paused = true;
		play(all);
		final float[] before = ((float[]) TestObjects.get(instance, "nodeMatrices")).clone();
		play(all);
		assertArrayEquals(before, (float[]) TestObjects.get(instance, "nodeMatrices"));
		this.map.worldScene.camera.setRotation(new Quaternion(new Vector3(1, 2, 3).nor(), 50));
		play(all);
		final float[] turned = (float[]) TestObjects.get(instance, "nodeMatrices");
		assertFalse(java.util.Arrays.equals(before, turned));
		assertArrayEquals((float[]) TestObjects.get(all, "nodeMatrices"), turned);
	}

	@Test
	void whateverHappensItIsPosedAsIfAllNodesWereUpdated() throws Exception {
		final MdxModel model = statue();
		final MdxComplexInstance instance = raise(model);
		final MdxComplexInstance all = raise(model);
		final MdxComplexInstance[] both = { instance, all };
		final MdxComplexInstance[] worn = { raise(model), raise(model) };
		final Random random = new Random(3);
		int still = 0;
		for (int frame = 0; frame < 4000; frame++) {
			final int what = random.nextInt(60);
			final float to = random.nextInt(100);
			final int node = random.nextInt(8);
			if (what == 0) {
				this.map.worldScene.camera.setRotation(new Quaternion(new Vector3(1, to, 3).nor(), to / 10));
			}
			else if (what == 12) {
				this.paused = !this.paused;
			}
			else if (what == 1) {
				this.map.worldScene.camera.move(new Vector3(to - 50, 0, 0));
			}
			for (int i = 0; i < 2; i++) {
				switch (what) {
				case 2:
				case 3:
					both[i].setSequence((int) to % 4);
					break;
				case 4:
					both[i].setLocation(to, 0, 0);
					break;
				case 5:
					both[i].setLocalRotation(new Quaternion(new Vector3(0, 0, 1), to));
					break;
				case 6:
					both[i].nodes[node].setOverrideWorldRotation(new Quaternion(new Vector3(0, 0, 1), to));
					break;
				case 7:
					for (int j = 0; j < 8; j++) {
						if (both[i].nodes[j].overrideWorldRotation != null) {
							both[i].nodes[j].setOverrideWorldRotation(null);
						}
					}
					break;
				case 8:
					worn[i].setParent(both[i].nodes[node]);
					break;
				case 9:
					worn[i].setParent(null);
					break;
				case 10:
					if (this.map.worldScene.instances.contains(both[i])) {
						both[i].hide();
					}
					break;
				case 11:
					both[i].setBlendTime(100);
					both[i].setSequence((int) to % 4);
					both[i].setBlendTime(0);
					break;
				default:
					break;
				}
				if (what > 14) {
					both[i].show();
				}
			}
			play(all);
			if ((settled(instance) != null) && (updated(instance) < 8)) {
				still++;
			}
			assertEquals(all.frame, instance.frame);
			assertArrayEquals((float[]) TestObjects.get(all, "nodeMatrices"),
					(float[]) TestObjects.get(instance, "nodeMatrices"), "frame " + frame);
			assertArrayEquals(worn[1].worldMatrix.val, worn[0].worldMatrix.val);
			assertArrayEquals(all.geosetColors[0], instance.geosetColors[0]);
			assertEquals(TestObjects.get(all, "hiddenBones"), TestObjects.get(instance, "hiddenBones"));
			for (int j = 0; j < 8; j++) {
				assertEquals(all.nodes[j].visible, instance.nodes[j].visible);
			}
		}
		assertTrue(still > 500, "still for " + still);
	}
}
