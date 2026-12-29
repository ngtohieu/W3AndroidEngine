package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lua.LuaState;

/** How the models read the shadow map of the other models. */
class ReceivedLightTest {
	private static final String VECTORS = "local V = {} V.__index = V "
			+ "V.__add = function(a, b) return vec2(a.x + b.x, a.y + b.y) end "
			+ "V.__sub = function(a, b) return vec2(a.x - b.x, a.y - b.y) end "
			+ "V.__mul = function(a, b) return vec2(a.x * b.x, a.y * b.y) end "
			+ "function vec2(x, y) return setmetatable({x = x, y = y or x}, V) end "
			+ "function vec3(x, y, z) return {x, y or x, z or x} end "
			+ "local function s(e, v) return v < e and 0 or 1 end "
			+ "function step(e, v) if v.x then return vec2(s(e.x, v.x), s(e.y, v.y)) end "
			+ "return {s(e[1], v[1]), s(e[2], v[2]), s(e[3], v[3])} end "
			+ "function dot(a, b) return a[1] * b[1] + a[2] * b[2] + a[3] * b[3] end "
			// a map of 8 by 8 texels with something at depth 0.5 over the left four columns
			+ "function texture2D(map, at) return {r = math.floor(at.x * 8) < 4 and 0.5 or 1} end "
			+ "u_receiveMap = 0 u_receiveParams = {y = 0.01, z = 8, w = 1 / 8} ";

	private static float softLight(final float x, final float y, final float depth) {
		final String shader = MdxShaders.fsHd(false, false, true);
		final Matcher functions = Pattern.compile("float (receivedRow|receivedLight)\\((.*?)\\) \\{\\r\\n(.*?)\\r\\n\\}", Pattern.DOTALL)
				.matcher(shader);
		final StringBuilder lua = new StringBuilder(VECTORS);
		while (functions.find()) {
			lua.append("function ").append(functions.group(1)).append('(').append(functions.group(2).replaceAll("(vec2|vec3|float) ", ""))
					.append(") ").append(functions.group(3).replaceAll("(?m)^  (vec2|float) ", "local ")
							.replaceAll("if \\((.*?)\\) \\{(.*?)\\}", "if $1 then $2 end").replaceAll("(?s)if \\((.*?)\\) \\{(.*?)\\}", "if $1 then $2 end"))
					.append(" end ");
		}
		try (LuaState state = new LuaState()) {
			state.run(lua + "local sc = {xy = vec2(" + x + ", " + y + "), z = " + depth + "} result = receivedLight(sc)", "=light");
			state.getGlobal("result");
			return (float) state.toNumber(-1);
		}
	}

	@Test
	void eachOfNineTexelsIsANinthOfTheLight() {
		assertEquals(0, softLight(0.2f, 0.5f, 0.8f), 0.0001f);
		// the texel beside the edge under the caster, and the one beside it in the light
		assertEquals(3 / 9f, softLight(3.5f / 8, 0.5f, 0.8f), 0.0001f);
		assertEquals(6 / 9f, softLight(4.5f / 8, 0.5f, 0.8f), 0.0001f);
		assertEquals(1, softLight(5.5f / 8, 0.5f, 0.8f), 0.0001f);
		// nearer the light than the caster, and as deep but for the bias
		assertEquals(1, softLight(0.2f, 0.5f, 0.4f), 0.0001f);
		assertEquals(1, softLight(0.2f, 0.5f, 0.505f), 0.0001f);
		assertEquals(0, softLight(0.2f, 0.5f, 0.52f), 0.0001f);
	}

	@Test
	void outsideTheMapAllIsLit() {
		assertEquals(1, softLight(-0.01f, 0.5f, 0.8f));
		assertEquals(1, softLight(0.2f, 1.01f, 0.8f));
	}

	@Test
	void theReforgedModelsAreNotMovedAlongTheirNormalAndTheClassicOnesKeepFourTexels() {
		final String hd = MdxShaders.fsHd(false, false, true);
		assertFalse(hd.contains("u_receiveNormalBias"));
		assertFalse(hd.contains("receivedShadow"));
		assertTrue(MdxShaders.fsHd(false, true, true).contains("normalize(v_normal) * u_receiveNormalBias"));
		assertTrue(MdxShaders.fsComplex.contains("mix(row.x, row.y, f.y)"));
		assertTrue(MdxShaders.vsComplex().contains("normal * u_receiveNormalBias"));
	}
}
