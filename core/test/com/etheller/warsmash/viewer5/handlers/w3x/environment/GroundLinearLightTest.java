package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShaders;

/** The light of the Reforged ground, multiplied in linear space. */
class GroundLinearLightTest {
	/** Runs the shaders' own text for one channel: its arithmetic reads the same in Lua. */
	private static float run(final String expression) {
		final StringBuilder lua = new StringBuilder(
				"max = math.max function pow(a, b) return a ^ b end function vec3(v) return v end ");
		final Matcher functions = Pattern.compile("vec3 (\\w+)\\(vec3 c\\) \\{(.*?)\\}", Pattern.DOTALL)
				.matcher(Shaders.LINEAR_LIGHT);
		while (functions.find()) {
			lua.append("function ").append(functions.group(1)).append("(c) ").append(functions.group(2)).append(" end ");
		}
		try (LuaState state = new LuaState()) {
			state.run(lua + "result = " + expression, "=light");
			state.getGlobal("result");
			return (float) state.toNumber(-1);
		}
	}

	private static float lit(final float texture, final float light) {
		return run("toDisplay(toLight(" + texture + ") * toLight(" + light + "))");
	}

	@Test
	void linearLightAndBackIsTheSameColour() {
		assertEquals(0, run("toDisplay(toLight(0.0))"), 0.0001f);
		assertEquals(1, run("toDisplay(toLight(1.0))"), 0.0001f);
		for (float c = 0; c <= 1; c += 0.01f) {
			assertEquals(c, run("toDisplay(toLight(" + c + "))"), c < 0.35f ? 0.015f : 0.006f);
		}
	}

	@Test
	void theGroundKeepsItsBrightness() {
		for (final float light : new float[] { 0.3f, 0.6f, 1 }) {
			for (float texture = 0.4f; texture <= 1; texture += 0.1f) {
				assertEquals(1, lit(texture, light) / (texture * light), 0.03f, texture + " in " + light);
			}
		}
	}

	@Test
	void groundCliffsAndModelsUseTheSameSteps() {
		for (final String shader : new String[] { TerrainShaders.Terrain.frag, TerrainShaders.Cliffs.frag }) {
			assertTrue(shader.contains(Shaders.LINEAR_LIGHT));
			assertTrue(Pattern.compile("show_lighting && u_grade > 0\\.5\\) \\{\\s*color(\\.rgb)? = (vec4\\()?toDisplay\\(toLight\\(color\\.\\w+\\) \\* toLight\\(shadeColor\\)\\) \\* \\(1\\.0 - shadow\\)")
					.matcher(shader).find());
			assertEquals(shader.chars().filter(c -> c == '{').count(), shader.chars().filter(c -> c == '}').count());
		}
		assertTrue(MdxShaders.fsHd(false, true).contains(Shaders.LINEAR_LIGHT));
	}
}
