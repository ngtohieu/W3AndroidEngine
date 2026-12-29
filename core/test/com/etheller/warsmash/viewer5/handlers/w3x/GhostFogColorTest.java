package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.RenderCorners;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** A building remembered in the fog at the world's edge has the colour of the fog there, also when that is switched. */
class GhostFogColorTest extends WorldFrameRig {
	private static final int CORNERS = 65;
	private static final float[] FOGGED = { 64 / 255f, 64 / 255f, 96 / 255f };
	private static final float[] FOGGED_AT_THE_EDGE = { 10 / 255f, 20 / 255f, 30 / 255f };

	private MdxComplexInstance instance;
	private RenderFogGhost ghost;

	private void leaveABuilding(final GraphicsSet graphics) throws Exception {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", graphics);
		TestObjects.set(this.map, "gameDataSource", data);
		final DataTable colors = new DataTable(StringBundle.EMPTY);
		colors.readTXT(new ByteArrayInputStream("[FogOfWar]\nFoggedObject=255,64,64,96\nFoggedBoundaryObject=255,10,20,30\n"
				.getBytes(StandardCharsets.UTF_8)), true);
		this.map.miscData = colors;
		TestObjects.set(this.map.simulation, "fogEnabled", true);
		TestObjects.set(this.map.simulation, "fogMaskEnabled", true);
		TestObjects.set(this.map, "replayVisionPlayer", TestObjects.get(this.map, "REPLAY_VISION_NONE"));
		final Corner[][] corners = new Corner[CORNERS][CORNERS];
		for (final Corner[] row : corners) {
			for (int x = 0; x < CORNERS; x++) {
				row[x] = new Corner();
			}
		}
		TestObjects.call(corners[2][3], "setFlag", new Class<?>[] { int.class, boolean.class },
				TestObjects.get(corners[0][0], "BOUNDARY"), true);
		TestObjects.set(this.map.terrain, "corners", new RenderCorners(corners));
		TestObjects.set(this.map.terrain, "worldFogBoundary", true);
		this.instance = (MdxComplexInstance) build(new MdlxModel()).addInstance();
		this.ghost = TestObjects.allocate(RenderFogGhost.class);
		this.map.getFogOfWar().setFogStateRect(this.map.simulation.getPathingGrid(),
				new Rectangle(-4096, -4096, 8192, 8192), CFogState.FOGGED);
		TestObjects.set(this.ghost, "x", -4096 + (3.5f * 128));
		TestObjects.set(this.ghost, "y", -4096 + (2.5f * 128));
		TestObjects.set(this.ghost, "instance", this.instance);
		TestObjects.set(this.ghost, "baseColor", new float[] { 1, 1, 1, 1 });
		TestObjects.set(this.ghost, "fogColor", new float[3]);
	}

	private void assertColor(final float... expected) {
		this.ghost.update(this.map);
		assertArrayEquals(expected, new float[] { this.instance.vertexColor[0], this.instance.vertexColor[1],
				this.instance.vertexColor[2] }, 0.0001f);
	}

	@Test
	void theFogAtTheEdgeSwitchedOffAndOnShowsOnWhatIsLeftInIt() throws Exception {
		leaveABuilding(GraphicsSet.REFORGED);
		assertColor(FOGGED_AT_THE_EDGE);
		this.map.terrain.setWorldFogBoundary(false);
		assertColor(FOGGED);
		this.map.terrain.setWorldFogBoundary(true);
		assertColor(FOGGED_AT_THE_EDGE);
	}

	@Test
	void theClassicGraphicsDarkenItWhicheverWayItIsSwitched() throws Exception {
		leaveABuilding(GraphicsSet.CLASSIC);
		final float shade = (255 - 170) / 255f;
		assertColor(shade, shade, shade);
		this.map.terrain.setWorldFogBoundary(false);
		assertColor(shade, shade, shade);
	}
}
