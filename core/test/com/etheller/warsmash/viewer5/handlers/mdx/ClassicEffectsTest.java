package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;

public class ClassicEffectsTest {

	@Test
	public void graftedEmitterKeepsItsPlaceRelativeToTheBone() {
		final MdlxModel model = new MdlxModel();
		model.bones.add(bone("bone_head"));
		model.pivotPoints.add(new float[] { 37, 0, 183 });

		final MdlxModel classic = new MdlxModel();
		classic.bones.add(bone("Bone_Head"));
		classic.pivotPoints.add(new float[] { -28, -1, 121 });
		final MdlxParticleEmitter2 emitter = new MdlxParticleEmitter2();
		emitter.objectId = 1;
		emitter.parentId = 0;
		classic.particleEmitters2.add(emitter);
		classic.pivotPoints.add(new float[] { -29, -3, 117 });

		assertTrue(ClassicEffects.graft(model, classic));

		final MdlxParticleEmitter2 grafted = model.particleEmitters2.get(0);
		assertEquals(0, grafted.parentId);
		assertArrayEquals(new float[] { 36, -2, 179 }, model.pivotPoints.get(grafted.objectId), 0.001f);
	}

	private static MdlxBone bone(final String name) {
		final MdlxBone bone = new MdlxBone();
		bone.name = name;
		bone.objectId = 0;
		bone.parentId = -1;
		return bone;
	}
}
