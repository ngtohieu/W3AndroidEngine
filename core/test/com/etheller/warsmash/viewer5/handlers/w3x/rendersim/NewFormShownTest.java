package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A unit that takes a form whose model is still being read stays in sight: it keeps its old look until then. */
class NewFormShownTest {
	private static class Look extends MdxComplexInstance {
		private boolean waits;
		private boolean inScene;

		private Look() {
			super(null);
		}

		@Override
		public boolean isWaiting() {
			return this.waits;
		}

		@Override
		public boolean detach() {
			this.inScene = false;
			return true;
		}

		@Override
		public MdxComplexInstance setTeamColor(final int id) {
			return this;
		}

		@Override
		public boolean setScene(final Scene scene) {
			this.inScene = true;
			return true;
		}
	}

	private static class FormModel extends MdxModel {
		private Look look;
		private boolean read;

		private FormModel() {
			super(null, null, null, null, null);
		}

		@Override
		public ModelInstance addWaitingInstance() {
			return this.look;
		}

		@Override
		public boolean isPending() {
			return !this.read;
		}
	}

	private final War3MapViewer map = TestObjects.allocate(War3MapViewer.class);
	private final CUnit hero = TestObjects.allocate(CUnit.class);
	private final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
	private Look shown = look(false);

	NewFormShownTest() {
		TestObjects.set(this.unit, "location", new float[] { 100, 200, 0 });
		TestObjects.set(this.unit, "turn", new DrawnTurn());
		TestObjects.set(this.unit, "simulationUnit", this.hero);
		TestObjects.set(this.unit, "shownToLocalPlayer", true);
		this.unit.instance = this.shown;
		this.shown.inScene = true;
	}

	private static Look look(final boolean waits) {
		final Look look = TestObjects.allocate(Look.class);
		look.waits = waits;
		look.rendered = true;
		look.attachments = new ArrayList<>();
		look.childrenInstances = new ArrayList<>();
		TestObjects.set(look, "localLocation", new Vector3());
		TestObjects.set(look, "localRotation", new Quaternion());
		TestObjects.set(look, "localScale", new Vector3(1, 1, 1));
		look.vertexColor = new float[] { 1, 1, 1, 1 };
		TestObjects.set(look, "sequence", -1);
		final FormModel model = TestObjects.allocate(FormModel.class);
		model.look = look;
		model.read = !waits;
		model.sequences = new ArrayList<>();
		TestObjects.set(look, "model", model);
		return look;
	}

	private void takeForm(final Look form) {
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "model", form.model);
		TestObjects.set(type, "requiredAnimationNames", EnumSet.noneOf(SecondaryTag.class));
		TestObjects.set(type, "tintingColor", new Vector3(1, 1, 1));
		this.unit.resetRenderUnit(this.map, 600, 250, 0, 0, 0, false, 0, this.hero, type, false, null, 1, 1, 1, 1);
	}

	@Test
	void theOldLookStaysUntilTheNewOneIsRead() {
		final Look form = look(true);
		takeForm(form);
		assertSame(form, this.unit.getInstance());
		assertTrue(this.shown.inScene, "nothing of the unit is in sight");
		form.setVertexColor(1, 1, 1, 0.5f);
		this.unit.updateFormerLook();
		assertEquals(600, this.shown.localLocation.x);
		assertEquals(0.5f, this.shown.vertexColor[3]);
		form.hide();
		this.unit.updateFormerLook();
		assertTrue(this.shown.hidden());
		form.show();
		form.waits = false;
		this.unit.updateFormerLook();
		assertFalse(this.shown.inScene);
	}
}
