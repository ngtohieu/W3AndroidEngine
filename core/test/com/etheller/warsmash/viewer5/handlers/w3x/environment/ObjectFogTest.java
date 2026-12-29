package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.handlers.mdx.GroundFog;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShaders;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** What the models standing on the ground are multiplied with in the fog of war. */
class ObjectFogTest {
	private static final float FOGGED = 170 / 255f;
	private static final float LEFT = -4096;
	private static final float BOTTOM = -2048;

	/** A ground of 64 by 32 tiles, of which (0, 2) and (3, 2) are boundary tiles. */
	private static Terrain terrain(final GraphicsSet graphics) {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", graphics);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.frame = 1;
		TestObjects.set(viewer, "gameDataSource", data);
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(terrain, "viewer", viewer);
		TestObjects.set(terrain, "gl", Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> null));
		TestObjects.set(terrain, "columns", 65);
		TestObjects.set(terrain, "rows", 33);
		TestObjects.set(terrain, "centerOffset", new float[] { LEFT, BOTTOM });
		final CPlayerFogOfWar fog = TestObjects.allocate(CPlayerFogOfWar.class);
		TestObjects.set(fog, "width", 65);
		TestObjects.set(fog, "height", 33);
		TestObjects.set(terrain, "fogOfWarData", fog);
		final Corner[][] corners = new Corner[33][65];
		for (final Corner[] row : corners) {
			for (int x = 0; x < row.length; x++) {
				row[x] = new Corner();
			}
		}
		for (final String flag : new String[] { "MAP_EDGE", "BOUNDARY" }) {
			TestObjects.call(corners[2][flag.equals("BOUNDARY") ? 3 : 0], "setFlag",
					new Class<?>[] { int.class, boolean.class }, TestObjects.get(corners[0][0], flag), true);
		}
		TestObjects.set(terrain, "corners", new RenderCorners(corners));
		TestObjects.set(terrain, "worldFogBoundary", true);
		return terrain;
	}

	/** Runs the shader's own text for one channel: its arithmetic reads the same in Lua. */
	private static float channel(final String shader, final int mode, final float shade, final float maskShade) {
		final Matcher matcher = Pattern.compile("vec3 objectFog\\(float shade\\) \\{\\s*(?:if \\((u_groundFog > .*?)\\) \\{\\s*return (.*?);\\s*\\}\\s*)?"
				+ "if \\((.*?)\\) \\{\\s*return (.*?);\\s*\\}"
				+ "\\s*(.*?)return (.*?)\\s*\\? (.*?)\\s*: (.*?);\\s*\\}", Pattern.DOTALL).matcher(shader);
		assertTrue(matcher.find());
		try (LuaState state = new LuaState()) {
			final String lua = "max = math.max function mix(a, b, t) return a * (1 - t) + b * t end function vec3(v) return v end "
					+ "function clamp(v, low, high) return math.min(math.max(v, low), high) end "
					+ "u_groundFog = " + mode + " u_boundaryObject = 0 u_foggedBoundaryObject = 0.375 "
					+ "u_foggedObject = {a = " + FOGGED + ", rgb = 0.25} u_maskedObject = {a = " + maskShade
					+ ", rgb = 0.125} local shade = " + shade
					+ (matcher.group(1) == null ? " if "
							: " if " + matcher.group(1) + " then result = " + matcher.group(2) + " elseif ")
					+ matcher.group(3) + " then result = " + matcher.group(4) + " else "
					+ matcher.group(5).replace("vec3 ", "local ").replaceAll("= (.*?) \\? (.*?) : (.*?);", "= $1 and $2 or $3;")
					+ " if " + matcher.group(6) + " then result = " + matcher.group(7) + " else result = "
					+ matcher.group(8) + " end end";
			state.run(lua, "=object");
			state.getGlobal("result");
			return (float) state.toNumber(-1);
		}
	}

	@Test
	void aModelIsMultipliedWithTheColoursOfObjects() {
		for (final String shader : new String[] { MdxShaders.vsComplex(), MdxShaders.fsHd(false, false) }) {
			assertTrue(shader.contains("*= objectFog(groundFog("));
			for (final float maskShade : new float[] { 230 / 255f, 1 }) {
				assertEquals(1, channel(shader, GroundFog.COLOURED, 0, maskShade), 0.0001f);
				assertEquals(0.625f, channel(shader, GroundFog.COLOURED, FOGGED / 2, maskShade), 0.0001f);
				assertEquals(0.25f, channel(shader, GroundFog.COLOURED, FOGGED, maskShade), 0.0001f);
				assertEquals(0.1875f, channel(shader, GroundFog.COLOURED, (FOGGED + maskShade) / 2, maskShade), 0.0001f);
				assertEquals(0.125f, channel(shader, GroundFog.COLOURED, maskShade, maskShade), 0.0001f);

				assertEquals(0, channel(shader, GroundFog.COLOURED_ON_BOUNDARY, 0, maskShade), 0.0001f);
				assertEquals(0.375f, channel(shader, GroundFog.COLOURED_ON_BOUNDARY, FOGGED, maskShade), 0.0001f);
				assertEquals(0.125f, channel(shader, GroundFog.COLOURED_ON_BOUNDARY, maskShade, maskShade), 0.0001f);
			}
			for (float shade = 0; shade <= 1; shade += 0.125f) {
				assertEquals(1 - shade, channel(shader, GroundFog.DARKENED, shade, 1));
			}
		}
	}

	@Test
	void theTileAModelStandsOnChoosesItsColoursInTheReforgedGraphics() {
		final Terrain terrain = terrain(GraphicsSet.REFORGED);
		terrain.bindGroundFog(9);
		assertEquals(GroundFog.COLOURED_ON_BOUNDARY, terrain.groundFogMode(LEFT + 64, BOTTOM + 320));
		assertEquals(GroundFog.COLOURED_ON_BOUNDARY, terrain.groundFogMode(LEFT + 384, BOTTOM + 256));
		assertEquals(GroundFog.COLOURED_ON_BOUNDARY, terrain.groundFogMode(LEFT + 511, BOTTOM + 383));
		assertEquals(GroundFog.COLOURED, terrain.groundFogMode(LEFT + 383, BOTTOM + 256));
		assertEquals(GroundFog.COLOURED, terrain.groundFogMode(LEFT + 512, BOTTOM + 256));
		assertEquals(GroundFog.COLOURED, terrain.groundFogMode(5000, 5000));
		TestObjects.set(terrain, "worldFogBoundary", false);
		assertEquals(GroundFog.COLOURED, terrain.groundFogMode(LEFT + 64, BOTTOM + 320));
	}

	/** The fog map is drawn on past the ground's end with its last cells, and so are the boundary tiles. */
	@Test
	void aModelPastTheEndOfTheGroundTakesTheTileAtTheEnd() {
		for (final GraphicsSet graphics : GraphicsSet.values()) {
			final Terrain terrain = terrain(graphics);
			terrain.bindGroundFog(9);
			final boolean coloured = graphics == GraphicsSet.REFORGED;
			final int dark = coloured ? GroundFog.COLOURED_ON_BOUNDARY : GroundFog.DARKENED_ON_BOUNDARY;
			final int plain = coloured ? GroundFog.COLOURED : GroundFog.DARKENED;
			assertEquals(dark, terrain.groundFogMode(LEFT - 10, BOTTOM + 320));
			assertEquals(dark, terrain.groundFogMode(LEFT - 5000, BOTTOM + 320));
			assertEquals(plain, terrain.groundFogMode(LEFT - 10, BOTTOM - 10));
			assertEquals(plain, terrain.groundFogMode(5000, 5000));
		}
	}

	/** What is left of the brightness of the ground on a boundary tile, from the ground's own shader text. */
	private static float groundBrightness(final float mark, final float fog) {
		final Matcher matcher = Pattern.compile("float groundShade\\(vec2 shadow, float fog\\) \\{(.*?)\\}", Pattern.DOTALL)
				.matcher(Shaders.GROUND_SHADE);
		assertTrue(matcher.find());
		try (LuaState state = new LuaState()) {
			state.run("max = math.max u_fogOverlay = 0 "
					+ "function clamp(v, low, high) return math.min(math.max(v, low), high) end "
					+ "function mix(a, b, t) return a * (1 - t) + b * t end function groundShade(shadow, fog) "
					+ matcher.group(1).replace("float ", "local ") + " end result = groundShade({r = 0, g = " + mark + "}, "
					+ fog + ")", "=shade");
			state.getGlobal("result");
			return 1 - (float) state.toNumber(-1);
		}
	}

	/** With the fog switched off (0) no less than in fog and under the mask. */
	@Test
	void theOtherGraphicsDarkenModelsAsTheGroundAlsoOnABoundaryTile() {
		for (final GraphicsSet graphics : new GraphicsSet[] { GraphicsSet.CLASSIC, GraphicsSet.DE }) {
			final Terrain terrain = terrain(graphics);
			terrain.bindGroundFog(9);
			assertEquals(GroundFog.DARKENED, terrain.groundFogMode(LEFT + 200, BOTTOM + 320));
			assertEquals(GroundFog.DARKENED_ON_BOUNDARY, terrain.groundFogMode(LEFT + 64, BOTTOM + 320));
			assertEquals(GroundFog.DARKENED_ON_BOUNDARY, terrain.groundFogMode(LEFT + 384, BOTTOM + 256));
			for (final int shade : new int[] { 0, 85, 170, 200, 230, 255 }) {
				for (final float x : new float[] { LEFT + 64, LEFT + 200 }) {
					final float ground = groundBrightness(x == (LEFT + 64) ? 1 : 0, shade / 255f);
					final float[] color = new float[3];
					terrain.readObjectFogColor(shade, x, BOTTOM + 320, color);
					assertArrayEquals(new float[] { ground, ground, ground }, color, 0.0001f);
					for (final String shader : new String[] { MdxShaders.vsComplex(), MdxShaders.fsHd(false, false) }) {
						assertEquals(ground, channel(shader, terrain.groundFogMode(x, BOTTOM + 320), shade / 255f, 1), 0.0001f);
					}
				}
			}
			terrain.setWorldFogBoundary(false);
			assertEquals(GroundFog.DARKENED, terrain.groundFogMode(LEFT + 64, BOTTOM + 320));
		}
	}

	@Test
	void theGroundGivesTheColoursWithItsPlacement() {
		assertArrayEquals(new float[] { LEFT, BOTTOM, 1 / 8192f, 1 / 4096f, 1.5f / 65, 1.5f / 33, 64 / 255f, 64 / 255f,
				96 / 255f, FOGGED, 0, 0, 0, 1, 0, 0, 0, 64 / 255f, 64 / 255f, 96 / 255f },
				terrain(GraphicsSet.REFORGED).bindGroundFog(9), 0.0000001f);
	}

	@Test
	void aBuildingLeftInTheFogHasTheColoursOfTheModelsBesideIt() {
		final Terrain terrain = terrain(GraphicsSet.REFORGED);
		final float[] color = new float[3];
		terrain.readObjectFogColor(170, LEFT + 200, BOTTOM + 320, color);
		assertArrayEquals(new float[] { 64 / 255f, 64 / 255f, 96 / 255f }, color, 0.0001f);
		terrain.readObjectFogColor(0, LEFT + 200, BOTTOM + 320, color);
		assertArrayEquals(new float[] { 1, 1, 1 }, color, 0.0001f);
		terrain.readObjectFogColor(0, LEFT + 64, BOTTOM + 320, color);
		assertArrayEquals(new float[3], color, 0.0001f);
	}
}
