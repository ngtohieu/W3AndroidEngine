package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShaders;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xShaders;

/** The dark tiles at the map's edge: which texels they are, what goes to the GPU for them, and how they are shaded. */
class BoundaryTilesTest {
	private static final int TILES = 6;
	private static final int TEXELS = TILES * 4;
	private static final float FOGGED = 170 / 255f;
	private static final float MASKED = 230 / 255f;

	private GL30 previousGl;
	/** The shadow map as the GPU has it: the shadow and the boundary mark of each texel. */
	private final byte[] gpu = new byte[TEXELS * TEXELS * 2];
	private int uploadedRows;

	@BeforeEach
	void recordTheUploads() {
		this.previousGl = Gdx.gl30;
		Gdx.gl30 = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if (method.getName().equals("glTexSubImage2D")) {
						assertEquals(TEXELS, args[4]);
						assertEquals(GL30.GL_RG, args[6]);
						final ByteBuffer rows = (ByteBuffer) args[8];
						assertEquals(TEXELS * (int) args[5] * 2, rows.remaining());
						rows.get(this.gpu, (int) args[3] * TEXELS * 2, rows.remaining());
						this.uploadedRows += (int) args[5];
					}
					return null;
				});
	}

	@AfterEach
	void restoreGl() {
		Gdx.gl30 = this.previousGl;
	}

	private static Corner[][] corners() {
		final Corner[][] corners = new Corner[TILES + 1][TILES + 1];
		for (final Corner[] column : corners) {
			for (int y = 0; y < column.length; y++) {
				column[y] = new Corner();
			}
		}
		return corners;
	}

	private static RenderCorners drawn(final Corner[][] corners) {
		final Corner[][] rows = new Corner[TILES + 1][TILES + 1];
		for (int x = 0; x <= TILES; x++) {
			for (int y = 0; y <= TILES; y++) {
				rows[y][x] = corners[x][y];
			}
		}
		return new RenderCorners(rows);
	}

	private static void flag(final Corner corner, final String name) {
		TestObjects.call(corner, "setFlag", new Class<?>[] { int.class, boolean.class },
				TestObjects.get(corner, name), true);
	}

	private static void assertMarked(final byte[] marks, final int fromX, final int toX, final int fromY,
			final int toY) {
		for (int y = 0; y < TEXELS; y++) {
			for (int x = 0; x < TEXELS; x++) {
				final boolean marked = (x >= fromX) && (x < toX) && (y >= fromY) && (y < toY);
				assertEquals(marked ? 255 : 0, marks[(y * TEXELS) + x] & 0xFF, x + " " + y);
			}
		}
	}

	@Test
	void aTileOfEitherFlagIsMarkedWithTheTexelsAroundItAndNoSoftEdge() {
		for (final String name : new String[] { "MAP_EDGE", "BOUNDARY" }) {
			final Corner[][] corners = corners();
			flag(corners[2][3], name);
			assertMarked(marks(corners), 7, 13, 11, 17);
		}
		final Corner[][] corners = corners();
		flag(corners[2][3], "BLIGHT");
		assertMarked(marks(corners), 0, 0, 0, 0);
	}

	@Test
	void theMarksEndAtTheMapsEdge() {
		final Corner[][] corners = corners();
		flag(corners[0][5], "MAP_EDGE");
		assertMarked(marks(corners), 0, 5, 19, 24);
	}

	private static Terrain terrain(final Corner[][] corners) {
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(terrain, "columns", TILES + 1);
		TestObjects.set(terrain, "rows", TILES + 1);
		TestObjects.set(terrain, "worldFogBoundary", true);
		TestObjects.set(terrain, "initShadowsFinished", true);
		TestObjects.set(terrain, "centerOffset", new float[2]);
		TestObjects.set(terrain, "shadowTextures", new HashMap<>());
		TestObjects.set(terrain, "shadowData", new byte[TEXELS * TEXELS]);
		final byte[] mapShadows = new byte[TEXELS * TEXELS];
		for (int i = 0; i < mapShadows.length; i++) {
			mapShadows[i] = (byte) (i % 96);
		}
		TestObjects.set(terrain, "mapShadowData", mapShadows);
		TestObjects.set(terrain, "corners", drawn(corners));
		return terrain;
	}

	/** The marks the GPU gets for a map with these corners. */
	private byte[] marks(final Corner[][] corners) {
		upload(terrain(corners));
		return channel(1);
	}

	private static void upload(final Terrain terrain) {
		TestObjects.call(terrain, "reloadShadowDataToGPU", new Class<?>[0]);
	}

	private byte[] channel(final int index) {
		final byte[] channel = new byte[TEXELS * TEXELS];
		for (int i = 0; i < channel.length; i++) {
			channel[i] = this.gpu[(i * 2) + index];
		}
		return channel;
	}

	@Test
	void theWorldFogBoundarySettingOnlyTakesTheMarksAway() {
		final Corner[][] corners = corners();
		flag(corners[2][3], "BOUNDARY");
		final Terrain terrain = terrain(corners);
		upload(terrain);
		assertEquals(TEXELS, this.uploadedRows);
		assertMarked(channel(1), 7, 13, 11, 17);
		final byte[] shadows = channel(0);
		assertArrayEquals((byte[]) TestObjects.get(terrain, "mapShadowData"), shadows);

		terrain.setWorldFogBoundary(true);
		assertFalse((boolean) TestObjects.get(terrain, "shadowsChanged"));
		terrain.setWorldFogBoundary(false);
		assertTrue((boolean) TestObjects.get(terrain, "shadowsChanged"));
		upload(terrain);
		assertMarked(channel(1), 0, 0, 0, 0);
		assertArrayEquals(shadows, channel(0));

		terrain.setWorldFogBoundary(true);
		upload(terrain);
		assertMarked(channel(1), 7, 13, 11, 17);
	}

	/** Buildings send any rows of the map: each must bring the marks it has when the whole map is sent. */
	@Test
	void anyRowsBringTheMarksOfTheWholeMap() {
		final Corner[][] corners = corners();
		flag(corners[0][0], "MAP_EDGE");
		flag(corners[2][3], "BOUNDARY");
		flag(corners[3][3], "BOUNDARY");
		flag(corners[5][5], "MAP_EDGE");
		final Terrain terrain = terrain(corners);
		upload(terrain);
		final byte[] whole = channel(1);
		for (int from = 0; from < TEXELS; from++) {
			for (int to = from + 1; to <= TEXELS; to++) {
				Arrays.fill(this.gpu, (byte) 1);
				TestObjects.call(terrain, "uploadShadowData", new Class<?>[] { int.class, int.class, int.class }, TEXELS,
						from, to);
				assertArrayEquals(Arrays.copyOfRange(whole, from * TEXELS, to * TEXELS),
						Arrays.copyOfRange(channel(1), from * TEXELS, to * TEXELS), from + " to " + to);
			}
		}
	}

	@Test
	void aBuildingsShadowSendsOnlyItsRowsAndLeavesTheMarks() {
		final Corner[][] corners = corners();
		flag(corners[2][3], "BOUNDARY");
		final Terrain terrain = terrain(corners);
		TestObjects.set(terrain, "mapShadowData", null);
		upload(terrain);
		final BlpTexture texture = TestObjects.allocate(BlpTexture.class);
		TestObjects.set(texture, "width", 4);
		TestObjects.set(texture, "height", 10);
		final boolean[] mask = new boolean[40];
		Arrays.fill(mask, true);
		TestObjects.set(terrain, "shadowMasks", new IdentityHashMap<>(Collections.singletonMap(texture, mask)));
		TestObjects.set(terrain, "shadowTextures", new HashMap<>(Collections.singletonMap("Shadow", texture)));
		TestObjects.set(terrain, "shadows",
				new HashMap<>(Collections.singletonMap("Shadow", new ArrayList<>())));

		this.uploadedRows = 0;
		terrain.addShadow("Shadow", 10 * 32, 12 * 32, true);
		assertEquals(10, this.uploadedRows);
		assertMarked(channel(1), 7, 13, 11, 17);
		assertArrayEquals((byte[]) TestObjects.get(terrain, "shadowData"), channel(0));
		assertEquals(128, channel(0)[(19 * TEXELS) + 9] & 0xFF);

		// partly and wholly past the map's edges
		this.uploadedRows = 0;
		terrain.addShadow("Shadow", 10 * 32, 20 * 32, true);
		assertEquals(6, this.uploadedRows);
		terrain.addShadow("Shadow", 10 * 32, -40 * 32, true);
		terrain.addShadow("Shadow", 10 * 32, 60 * 32, true);
		assertEquals(6, this.uploadedRows);
		assertArrayEquals((byte[]) TestObjects.get(terrain, "shadowData"), channel(0));
	}

	private static final Pattern FUNCTION = Pattern.compile("float groundShade\\(vec2 shadow, float fog\\) \\{(.*?)\\}",
			Pattern.DOTALL);

	/** Runs the shaders' own text: the arithmetic of this function reads the same in Lua. */
	private static float brightness(final float shadow, final float mark, final float fog) {
		return brightness(shadow, mark, fog, 0);
	}

	private static float brightness(final float shadow, final float mark, final float fog, final int overlay) {
		final Matcher matcher = FUNCTION.matcher(Shaders.GROUND_SHADE);
		assertTrue(matcher.find());
		try (LuaState state = new LuaState()) {
			state.run("max = math.max u_fogOverlay = " + overlay + " "
					+ "function clamp(v, low, high) return math.min(math.max(v, low), high) end "
					+ "function mix(a, b, t) return a * (1 - t) + b * t end "
					+ "function groundShade(shadow, fog) " + matcher.group(1).replace("float ", "local ") + " end "
					+ "result = groundShade({r = " + shadow + ", g = " + mark + "}, " + fog + ")", "=shade");
			state.getGlobal("result");
			return 1 - (float) state.toNumber(-1);
		}
	}

	@Test
	void aBoundaryTileIsLighterInFogThanInSight() {
		assertEquals(25 / 255f, brightness(0, 1, 0), 0.0001f);
		assertEquals(85 / 255f, brightness(0, 1, FOGGED), 0.0001f);
		assertEquals(25 / 255f, brightness(0, 1, MASKED), 0.0001f);
		assertEquals(0, brightness(0, 1, 1), 0.0001f);
		assertEquals(55 / 255f, brightness(0, 1, FOGGED / 2), 0.0001f);
		assertEquals(55 / 255f, brightness(0, 1, (FOGGED + MASKED) / 2), 0.0001f);
		assertEquals(25 / 255f, brightness(0.4f, 1, 0), 0.0001f);
	}

	@Test
	void otherGroundKeepsTheSumOfShadowAndFog() {
		assertEquals(1, brightness(0, 0, 0));
		assertEquals(85 / 255f, brightness(0, 0, FOGGED), 0.0001f);
		assertEquals(0.75f, brightness(0.25f, 0, 0), 0.0001f);
		assertEquals(0, brightness(0.5f, 0, FOGGED), 0.0001f);
	}

	/** The colour laid over the ground, from the shaders' own text like the brightness. */
	private static float[] tint(final float mark, final float fog, final float maskShade) {
		return tint(mark, fog, maskShade, 0);
	}

	private static float[] tint(final float mark, final float fog, final float maskShade, final int overlay) {
		final Matcher matcher = Pattern.compile("vec3 groundTint\\(vec2 shadow, float fog\\) \\{(.*?)\\}", Pattern.DOTALL)
				.matcher(Shaders.GROUND_SHADE);
		assertTrue(matcher.find());
		try (LuaState state = new LuaState()) {
			state.run("max = math.max min = math.min "
					+ "function clamp(v, low, high) return math.min(math.max(v, low), high) end "
					+ "local scaled = {} scaled.__mul = function(c, s) return setmetatable({c[1] * s, c[2] * s, c[3] * s}, scaled) end "
					+ "scaled.__div = function(c, s) return c * (1 / s) end "
					+ "function vec3(r, g, b) return setmetatable({r, g, b}, scaled) end "
					+ "u_maskShade = " + maskShade + " u_fogOverlay = " + overlay + " u_noMaskTint = 0 "
					+ "function groundTint(shadow, fog) " + matcher.group(1).replace("float ", "local ") + " end "
					+ "red, green, blue = table.unpack(groundTint({r = 0, g = " + mark + "}, " + fog + "))", "=tint");
			final float[] color = new float[3];
			final String[] names = { "red", "green", "blue" };
			for (int i = 0; i < 3; i++) {
				state.getGlobal(names[i]);
				color[i] = (float) state.toNumber(-1) * 255;
			}
			return color;
		}
	}

	@Test
	void fogTintsBoundaryTilesAndOtherGroundAlike() {
		for (final float maskShade : new float[] { MASKED, 1 }) {
			assertArrayEquals(new float[] { 10.67f, 10.67f, 21.33f }, tint(1, FOGGED, maskShade), 0.01f);
			assertArrayEquals(new float[3], tint(1, 0, maskShade), 0.01f);
			assertArrayEquals(new float[3], tint(1, maskShade, maskShade), 0.01f);
			assertArrayEquals(new float[] { 10.67f, 10.67f, 21.33f }, tint(0, FOGGED, maskShade), 0.01f);
			// halfway the colour is half that of fog and the cover halfway between the two
			assertArrayEquals(new float[] { 6.27f, 6.27f, 12.55f }, tint(1, FOGGED / 2, maskShade), 0.01f);
			final float half = (FOGGED + maskShade) / 2;
			assertArrayEquals(new float[] { 8 * half, 8 * half, 16 * half }, tint(1, half, maskShade), 0.01f);
		}
		// a white picture in fog
		assertEquals(96, (brightness(0, 1, FOGGED) * 255) + tint(1, FOGGED, 1)[0], 0.5f);
		assertEquals(106, (brightness(0, 1, FOGGED) * 255) + tint(1, FOGGED, 1)[2], 0.5f);
	}

	@Test
	void theFogOfTheReforgedGraphicsIsLaidOverTheFinishedGround() {
		assertEquals(1, brightness(0, 0, 0, 1), 0.0001f);
		assertEquals(0.75f, brightness(0.25f, 0, 0, 1), 0.0001f);
		assertEquals(170 / 255f, brightness(0, 0, FOGGED / 2, 1), 0.0001f);
		assertEquals(85 / 255f, brightness(0, 0, FOGGED, 1), 0.0001f);
		// a shadow in the fog still shows instead of adding up to black
		assertEquals(42.5f / 255f, brightness(0.5f, 0, FOGGED, 1), 0.0001f);
		assertEquals(0, brightness(0.5f, 0, 1, 1), 0.0001f);
		for (final float maskShade : new float[] { MASKED, 1 }) {
			assertArrayEquals(new float[3], tint(0, 0, maskShade, 1), 0.01f);
			assertArrayEquals(new float[] { 5.33f, 5.33f, 10.67f }, tint(0, FOGGED / 2, maskShade, 1), 0.01f);
			assertArrayEquals(new float[] { 10.67f, 10.67f, 21.33f }, tint(0, FOGGED, maskShade, 1), 0.01f);
			final float half = (FOGGED + maskShade) / 2;
			assertArrayEquals(new float[] { 8 * half, 8 * half, 16 * half }, tint(0, half, maskShade, 1), 0.01f);
			assertArrayEquals(new float[3], tint(0, maskShade, maskShade, 1), 0.01f);
		}
		// a white picture in fog
		assertEquals(0.375f, brightness(0, 0, FOGGED, 1) + (tint(0, FOGGED, 1, 1)[0] / 255), 0.001f);
		assertEquals(0.417f, brightness(0, 0, FOGGED, 1) + (tint(0, FOGGED, 1, 1)[2] / 255), 0.001f);
	}

	@Test
	void theBoundaryTilesAreTheSameInBothGraphics() {
		for (float fog = 0; fog <= 1; fog += 0.05f) {
			assertEquals(brightness(0.4f, 1, fog), brightness(0.4f, 1, fog, 1), 0.0001f);
			assertArrayEquals(tint(1, fog, 1), tint(1, fog, 1, 1), 0.0001f);
		}
	}

	@Test
	void waterHasTheFogOfTheGround() {
		final String water = TerrainShaders.Water.frag;
		assertTrue(water.contains(Shaders.GROUND_SHADE));
		// over the finished water, after the shadows on it
		assertTrue(water.indexOf("color.rgb += groundTint(vec2(0.0), fogOfWarData)") > water.indexOf("u_shadowMask, screen"));
	}

	@Test
	void everyShaderThatReadsTheShadowMapUsesTheRule() {
		for (final String shader : new String[] { TerrainShaders.Terrain.frag, TerrainShaders.Cliffs.frag,
				W3xShaders.UberSplat.frag, MdxShaders.fsComplex, MdxShaders.fsHd(false, true) }) {
			assertTrue(shader.contains(Shaders.GROUND_SHADE));
			assertTrue(Pattern.compile("ground = texture(2D)?\\((shadowMap|u_shadowMap|u_groundShadowMap), \\w+\\)\\.rg")
					.matcher(shader).find());
			assertTrue(Pattern.compile("1\\.0 - groundShade\\(ground, \\w+\\)|shadow = groundShade\\(ground, fog\\)")
					.matcher(shader).find());
			assertTrue(Pattern.compile("\\+=? groundTint\\(ground, \\w+\\)").matcher(shader).find());
			assertFalse(Pattern.compile("hadowMap, \\w+\\)\\.r\\b(?!g)").matcher(shader).find());
		}
	}
}
