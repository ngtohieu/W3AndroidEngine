package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The portrait of a unit, an item or a destructable whose model there is no file of stays empty. */
class PortraitOfMissingModelTest extends WorldFrameRig {
	private static final String PORTRAIT = "com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUIInfoPanel$Portrait";

	private Scene scene;
	private Object portrait;
	private MdxModel face;

	@BeforeEach
	void portrait() throws Exception {
		TestObjects.set(this.map, "lightDirection", new Vector3(0, 0, -1));
		TestObjects.set(this.map, "mapPathSolver", this.map.wc3PathSolver);
		this.scene = this.map.addSimpleScene();
		this.scene.camera.viewport(new Rectangle(0, 0, 100, 100));
		final Constructor<?> constructor = Class.forName(PORTRAIT).getDeclaredConstructor(War3MapViewer.class,
				Scene.class);
		constructor.setAccessible(true);
		this.portrait = constructor.newInstance(this.map, this.scene);
		final MdlxModel parsed = new MdlxModel();
		parsed.getSequences().add(sequence("Stand", 0));
		this.face = build(parsed);
	}

	private MdxComplexInstance shown() {
		return (MdxComplexInstance) TestObjects.get(this.portrait, "modelInstance");
	}

	private RenderUnit unit(final int index, final MdxModel model) {
		final RenderUnit unit = this.map.units.get(index);
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "portraitModel", model);
		TestObjects.set(type, "portraitLoaded", true);
		TestObjects.set(unit, "portraitType", type);
		return unit;
	}

	private void select(final String kind, final Class<?> type, final Object widget) {
		TestObjects.call(this.portrait, "setSelected" + kind, new Class<?>[] { type }, widget);
	}

	private MdxComplexInstance selectAFace() {
		select("Unit", RenderUnit.class, unit(0, this.face));
		final MdxComplexInstance before = shown();
		assertNotNull(before);
		assertEquals(this.scene, before.scene);
		return before;
	}

	private void nextFrame() {
		TestObjects.call(this.portrait, "update", new Class<?>[] { float.class }, 0.05f);
		TestObjects.call(this.portrait, "showWhenTexturesReady", new Class<?>[0]);
		TestObjects.call(this.portrait, "talk",
				new Class<?>[] { UnitSound.class, float.class }, null, 0f);
	}

	@Test
	void aUnitWithoutAModel() {
		final MdxComplexInstance before = selectAFace();
		select("Unit", RenderUnit.class, unit(1, null));
		assertNull(before.scene, "the face of the unit before is gone");
		assertNull(shown());
		nextFrame();
	}

	@Test
	void aUnitWhoseFileIsMissing() {
		for (final MdxModel missing : new MdxModel[] { this.map.emptyModel(), this.map.loadModelMdx("units\\gone.mdx") }) {
			final MdxComplexInstance before = selectAFace();
			select("Unit", RenderUnit.class, unit(1, missing));
			assertNull(before.scene);
			nextFrame();
			assertTrue((shown() == null) || (shown().model == missing));
		}
	}

	@Test
	void anItemWithoutAModel() {
		final MdxComplexInstance before = selectAFace();
		select("Item", RenderItem.class, TestObjects.allocate(RenderItem.class));
		assertNull(before.scene);
		assertNull(shown());
		nextFrame();
	}

	@Test
	void aDestructableWithoutAModel() {
		final MdxComplexInstance before = selectAFace();
		select("Destructable", RenderDestructable.class, TestObjects.allocate(RenderDestructable.class));
		assertNull(before.scene);
		assertNull(shown());
		nextFrame();
	}
}
