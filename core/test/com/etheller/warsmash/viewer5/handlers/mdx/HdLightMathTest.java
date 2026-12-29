package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.HdEnvironmentMaps;

/** The highlights and the light from around of the Reforged models. */
class HdLightMathTest {
	/** Runs the shader's own text: its arithmetic reads the same in Lua. */
	private static float highlight(final float roughness, final float change) {
		final Matcher function = Pattern.compile("float highlightRoughness\\(float roughness, float change\\) \\{(.*?)\\}",
				Pattern.DOTALL).matcher(MdxShaders.fsHd(false, false));
		assertTrue(function.find());
		try (LuaState state = new LuaState()) {
			state.run("min = math.min sqrt = math.sqrt function highlight(roughness, change) "
					+ function.group(1).replace("float ", "local ") + " end result = highlight(" + roughness + ", " + change + ")",
					"=highlight");
			state.getGlobal("result");
			return (float) state.toNumber(-1);
		}
	}

	@Test
	void aFlatSurfaceKeepsItsRoughness() {
		assertEquals(0.05f, highlight(0, 0), 0.0001f);
		assertEquals(0.5f, highlight(0.5f, 0), 0.0001f);
		assertEquals(0.95f, highlight(1, 0), 0.0001f);
	}

	@Test
	void aBentOneIsRougherUpToALimit() {
		assertEquals((float) Math.sqrt(0.25 + 0.1), highlight(0.5f, 0.05f), 0.0001f);
		assertEquals((float) Math.sqrt(0.25 + 0.18), highlight(0.5f, 0.09f), 0.0001f);
		assertEquals(highlight(0.5f, 0.09f), highlight(0.5f, 5));
		assertEquals(1, highlight(1, 5));
	}

	@Test
	void bothLightsFromAroundAreBlurredByTheRoughness() {
		assertEquals(9, HdEnvironmentMaps.LAST_LEVEL);
		for (final boolean menu : new boolean[] { false, true }) {
			final String shader = MdxShaders.fsHd(menu, false);
			assertTrue(shader.contains("getEnvironmentMapColor(worldNormal, roughness)"));
			assertTrue(shader.contains("getEnvironmentMapColor(reflect(-viewDir, worldNormal), roughness)"));
			assertTrue(shader.contains("float level = roughness * u_environmentLevels;"));
		}
	}

	@Test
	void theExtensionsComeBeforeTheFirstStatementInOpenGlEs() throws ReflectiveOperationException {
		final Method adapt = WebGL.class.getDeclaredMethod("adaptToGLES", String.class);
		adapt.setAccessible(true);
		final String shader = (String) adapt.invoke(null, MdxShaders.fsHd(false, true, true));
		assertTrue(shader.startsWith("#ifdef GL_ES\r\n#extension GL_OES_standard_derivatives : enable"));
		assertTrue(shader.lastIndexOf("#extension") < shader.indexOf("precision "));
		assertTrue(shader.contains("#define GROUND_SHADED"));
		assertTrue(((String) adapt.invoke(null, MdxShaders.vsHd)).startsWith("precision highp float;"));
	}
}
