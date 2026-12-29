package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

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
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTextureAnimation;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;

/** The colors and texture animations of an effect in the fog wait until it is seen; its particles do not. */
class UnseenLookTest extends WorldFrameRig {
	private static final float DT = 1 / 60f;
	private boolean foggy;

	/** A model that fades and scrolls its texture in its first sequence, and stands bright and still in the second. */
	private MdxModel spell() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Death", 2000));
		final MdlxTexture texture = new MdlxTexture();
		texture.setPath("skin.blp");
		file.getTextures().add(texture);
		final MdlxBone bone = new MdlxBone();
		bone.setName("Bone");
		bone.setObjectId(0);
		file.getBones().add(bone);
		final MdlxFloatArrayTimeline scroll = new MdlxFloatArrayTimeline(3);
		scroll.name = AnimationMap.KTAT.getWar3id();
		scroll.interpolationType = InterpolationType.LINEAR;
		scroll.frames = new long[] { 0, 1000, 2000 };
		scroll.values = new float[][] { { 0, 0, 0 }, { 1, 2, 0 }, { 5, 5, 0 } };
		final MdlxTextureAnimation scrolling = new MdlxTextureAnimation();
		scrolling.timelines.add(scroll);
		file.getTextureAnimations().add(scrolling);
		final MdlxLayer layer = new MdlxLayer();
		layer.setTextureId(0);
		layer.setTextureAnimationId(0);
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
		geoset.setMatrixIndices(new long[] { 0 });
		geoset.setUvSets(new float[][] { new float[6] });
		file.getGeosets().add(geoset);
		final MdlxFloatTimeline fade = new MdlxFloatTimeline();
		fade.name = AnimationMap.KGAO.getWar3id();
		fade.interpolationType = InterpolationType.LINEAR;
		fade.frames = new long[] { 0, 1000, 2000 };
		fade.values = new float[][] { { 1 }, { 0.2f }, { 0.75f } };
		final MdlxGeosetAnimation fading = new MdlxGeosetAnimation();
		fading.setGeosetId(0);
		fading.timelines.add(fade);
		file.getGeosetAnimations().add(fading);
		final MdlxParticleEmitter2 fire = new MdlxParticleEmitter2();
		fire.setName("Fire");
		fire.setObjectId(1);
		fire.setParentId(0);
		fire.setEmissionRate(100);
		fire.setLifeSpan(0.5f);
		fire.setRows(1);
		fire.setColumns(1);
		file.getParticleEmitters2().add(fire);
		file.getPivotPoints().add(new float[3]);
		file.getPivotPoints().add(new float[3]);
		return build(file);
	}

	private MdxComplexInstance cast(final MdxModel spell, final boolean hiddenInFog) {
		final MdxComplexInstance instance = (MdxComplexInstance) spell.addInstance();
		instance.setLocation(0, 0, 0);
		instance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		instance.setSequence(0);
		instance.hiddenInFog = hiddenInFog;
		instance.setScene(this.map.worldScene);
		return instance;
	}

	private void play(final int frames) {
		for (int i = 0; i < frames; i++) {
			this.map.frame++;
			this.map.worldScene.update(DT);
		}
	}

	private static void assertSameLook(final MdxComplexInstance expected, final MdxComplexInstance actual) {
		assertEquals(expected.frame, actual.frame);
		assertArrayEquals(expected.geosetColors[0], actual.geosetColors[0]);
		assertArrayEquals(expected.layerAlphas, actual.layerAlphas);
		assertArrayEquals(expected.layerTextures, actual.layerTextures);
		assertArrayEquals(expected.uvAnims[0], actual.uvAnims[0]);
	}

	@Test
	void anEffectInTheFogIsReadAgainWhenItIsSeen() throws Exception {
		this.map.worldScene.fogFilter = (x, y) -> !this.foggy;
		final MdxModel spell = spell();
		final MdxComplexInstance shown = cast(spell, false);
		final MdxComplexInstance fogged = cast(spell, true);
		for (int round = 0; round < 6; round++) {
			this.foggy = false;
			play(1);
			assertTrue(this.map.worldScene.instances.contains(fogged));
			assertSameLook(shown, fogged);
			play(3);
			assertSameLook(shown, fogged);
			this.foggy = true;
			play(1);
			final float[] left = fogged.uvAnims[0].clone();
			if (round == 3) {
				shown.setSequence(1);
				fogged.setSequence(1);
			}
			play(17);
			assertFalse(this.map.worldScene.instances.contains(fogged));
			assertArrayEquals(left, fogged.uvAnims[0]);
			assertEquals(shown.particleEmitters2.get(0).alive, fogged.particleEmitters2.get(0).alive);
		}
	}

	/** One that hangs on another is updated at once and not with the others. */
	@Test
	void anEffectOnAHiddenUnitIsReadAgainWhenTheUnitIsSeen() throws Exception {
		final MdxModel spell = spell();
		final MdxComplexInstance unit = cast(spell, false);
		final MdxComplexInstance effect = cast(spell, false);
		play(1);
		effect.setParent(unit.nodes[0]);
		for (int round = 0; round < 6; round++) {
			unit.show();
			for (int i = 0; i < 4; i++) {
				play(1);
				assertTrue(this.map.worldScene.instances.contains(effect));
				final float[] look = effect.uvAnims[0].clone();
				final float alpha = effect.geosetColors[0][3];
				effect.updateBatches(true);
				assertArrayEquals(effect.uvAnims[0], look);
				assertEquals(effect.geosetColors[0][3], alpha);
			}
			unit.hide();
			if (round == 3) {
				effect.setSequence(1);
			}
			play(17);
			assertFalse(this.map.worldScene.instances.contains(effect));
		}
	}

	/** What goes to another scene is not hidden there by the fog of this one. */
	@Test
	void anEffectOnAUnitNeverInViewIsNotDrawnInTheMiddleOfTheMap() throws Exception {
		final MdxModel spell = spell();
		final MdxComplexInstance unit = cast(spell, false);
		unit.setLocation(1000000, 1000000, 0);
		final MdxComplexInstance effect = cast(spell, false);
		// the unit's points are asked for without the scene ever working it out, as putting art on one does
		final java.lang.reflect.Method skeleton = MdxComplexInstance.class.getDeclaredMethod("ensureSkeleton");
		skeleton.setAccessible(true);
		skeleton.invoke(unit);
		effect.setParent(unit.nodes[0]);
		play(3);
		assertFalse(this.map.worldScene.instances.contains(effect));
		unit.setLocation(0, 0, 0);
		play(3);
		assertTrue(this.map.worldScene.instances.contains(effect));
	}

	@Test
	void anEffectOnAUnitThatLeftTheViewIsNotDrawnWhereItWasLastSeen() throws Exception {
		final MdxModel spell = spell();
		final MdxComplexInstance unit = cast(spell, false);
		final MdxComplexInstance effect = cast(spell, false);
		play(1);
		effect.setParent(unit.nodes[0]);
		play(3);
		assertTrue(this.map.worldScene.instances.contains(effect));
		unit.setLocation(1000000, 1000000, 0);
		play(3);
		assertFalse(this.map.worldScene.instances.contains(effect));
		unit.setLocation(0, 0, 0);
		play(3);
		assertTrue(this.map.worldScene.instances.contains(effect));
	}

	@Test
	void anEffectTakenOutOfTheFogIsReadAgain() throws Exception {
		this.map.worldScene.fogFilter = (x, y) -> !this.foggy;
		final MdxModel spell = spell();
		final MdxComplexInstance shown = cast(spell, false);
		final MdxComplexInstance fogged = cast(spell, true);
		play(2);
		this.foggy = true;
		play(10);
		assertFalse(java.util.Arrays.equals(shown.uvAnims[0], fogged.uvAnims[0]));
		fogged.detach();
		fogged.setScene(this.map.worldScene);
		assertSameLook(shown, fogged);
	}
}
