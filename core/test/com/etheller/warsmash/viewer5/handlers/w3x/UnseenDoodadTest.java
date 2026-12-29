package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.Model;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** On a map with very many doodads one has no model instance before its place first comes near the view. */
class UnseenDoodadTest extends WorldFrameRig {
	private static final float SCALE = 1.5f;
	private static final float DATA_SCALE = 2;

	private MdxModel model;
	private WorldScene world;

	@BeforeEach
	void aMapToLookAt() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		this.model = build(file);
		this.model.bounds.fromExtents(new float[] { -50, -50, -50 }, new float[] { 50, 50, 50 }, 90);
		TestObjects.set(this.map, "observerFogOfWar", this.map.simulation.getPlayer(0).getFogOfWar());
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
		this.world = this.map.addWorldScene();
		this.world.setGridBounds(-1000, -3000, 22000, 6000);
		this.world.camera.viewport(new Rectangle(0, 0, 800, 600));
		this.world.camera.ortho(-950, 950, -3000, 3000, -3000, 3000);
		TestObjects.set(this.map, "worldScene", this.world);
	}

	private void look(final float x) {
		this.world.camera.setLocation(new Vector3(x, 0, 0));
		this.map.frame++;
		this.world.update(1 / 60f);
	}

	private RenderDoodad doodad(final float x, final boolean lazy) {
		final Element row = new Element("LTba", new DataTable(null));
		row.setField("vertR", "10");
		row.setField("vertG", "20");
		row.setField("vertB", "30");
		row.setField("teamColor", "7");
		row.setField("showInFog", "1");
		final float[] place = { x, 100, 5 };
		final float[] scale = { SCALE, SCALE, SCALE };
		if (lazy) {
			return RenderDoodad.createLazy(this.map, this.model, row, place, scale, 1, 0.5f, 0.5f, DATA_SCALE, 0);
		}
		final RenderDoodad doodad = new RenderDoodad(this.map, this.model, row, place, scale, 1, 0.5f, 0.5f, DATA_SCALE, 0);
		doodad.getInstance().uniformScale(DATA_SCALE);
		doodad.enableLazyClock();
		return doodad;
	}

	private static MdxComplexInstance made(final RenderDoodad doodad) {
		return (MdxComplexInstance) TestObjects.get(doodad, "instance");
	}

	@Test
	void itIsMadeWhenItsPlaceComesNearTheView() {
		final RenderDoodad near = doodad(200, true);
		final RenderDoodad far = doodad(15000, true);
		assertNull(made(near));
		look(0);
		assertFalse(made(near).isWaiting(), "in view, but not loaded");
		assertNotEquals(-1, made(near).sequence);
		assertNull(made(far));
		look(15000);
		assertFalse(made(far).isWaiting());
		final MdxComplexInstance first = made(far);
		look(0);
		look(15000);
		assertEquals(first, made(far));
	}

	@Test
	void aLargeOneIsMadeWhenOnlyItsEdgeIsInView() {
		final float cell = WorldScene.GRID_CELL_SIZE;
		this.model.bounds.fromExtents(new float[] { -50, -50, -50 }, new float[] { 50, 50, 50 }, cell);
		// Its size and that of its data reach three cells to each side.
		final RenderDoodad large = doodad(-1000 + (4.5f * cell), true);
		look(-1000 + (1.6f * cell));
		assertFalse(made(large).isWaiting());
	}

	@Test
	void itLooksAsOneMadeAtOnce() {
		final RenderDoodad late = doodad(200, true);
		final RenderDoodad early = doodad(200, false);
		look(0);
		early.startStandSequence();
		look(0);
		final MdxComplexInstance a = made(early);
		final MdxComplexInstance b = made(late);
		assertArrayEquals(a.worldMatrix.val, b.worldMatrix.val);
		assertArrayEquals(a.vertexColor, b.vertexColor);
		assertEquals(7, b.getTeamColor());
		assertEquals(a.lazyClock, b.lazyClock);
		assertEquals(a.sequence, b.sequence);
		assertEquals(a.sceneryShadow, b.sceneryShadow);
	}

	@Test
	void whatScriptsAndTheFogChangedShowsOnceItIsMade() {
		final RenderDoodad doodad = doodad(200, true);
		doodad.setScriptColor(0.25f, 0.5f, 0.75f, 1);
		doodad.setPlayerColor(3);
		doodad.playScriptAnimation("hide", false);
		assertNull(made(doodad));
		assertTrue(doodad.captureLook().hidden);
		look(0);
		assertTrue(made(doodad).hidden());
		assertEquals(3, made(doodad).getTeamColor());
		assertEquals(0.5f, made(doodad).vertexColor[1]);
		doodad.playScriptAnimation("show", false);
		assertTrue(made(doodad).shown());
	}

	@Test
	void anAnimationAScriptAsksForMakesIt() {
		final RenderDoodad doodad = doodad(15000, true);
		doodad.playScriptAnimation("stand", false);
		assertEquals(0, made(doodad).sequence);
	}

	@Test
	void itIsPlacedOnceItsModelIsBuilt() throws Exception {
		TestObjects.set(this.model, "pending", true);
		this.model.ok = false;
		final RenderDoodad doodad = doodad(200, true);
		look(0);
		assertNull(made(doodad));
		this.model.ok = true;
		TestObjects.set(this.model, "pending", false);
		final java.lang.reflect.Method placed = Model.class.getDeclaredMethod("placeUnmade");
		placed.setAccessible(true);
		placed.invoke(this.model);
		look(0);
		assertNotNull(made(doodad));
		assertFalse(made(doodad).isWaiting());
	}
}
