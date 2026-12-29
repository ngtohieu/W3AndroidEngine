package com.etheller.warsmash.viewer5;

public class Shaders {
	/**
	 * The share of its brightness the ground loses to a texel of the shadow map (r the shadow, g the mark of a boundary
	 * tile) and the fog of war over it. Measured: a boundary tile loses 230 of 255 in sight and 170 in fog, so fog
	 * makes it lighter; from there to the mask it is like any other ground, and shadows do not show on it.
	 * <p>
	 * The fog is a dark blue cover over the ground, black under the mask. With u_fogOverlay at 1 (the Reforged
	 * graphics) it is laid over the finished ground, so a shadow still shows through it; at 0 shadow and fog add up.
	 */
	public static final String GROUND_SHADE = "uniform float u_fogOverlay;\r\n" + //
			"uniform float u_noMaskTint;\r\n" + //
			"float groundShade(vec2 shadow, float fog) {\r\n" + //
			"  float boundary = max(230.0 / 255.0 - fog * (60.0 / 170.0), fog);\r\n" + //
			"  float cover = mix(clamp(shadow.r + fog, 0.0, 1.0), 1.0 - (1.0 - shadow.r) * (1.0 - fog), u_fogOverlay);\r\n" + //
			"  return mix(cover, boundary, shadow.g);\r\n" + //
			"}\r\n" + //
			"uniform float u_maskShade;\r\n" + //
			"vec3 groundTint(vec2 shadow, float fog) {\r\n" + //
			"  float towardsMask = clamp((u_maskShade - fog) / (u_maskShade - 170.0 / 255.0), 0.0, 1.0);\r\n" + //
			"  float fogged = min(fog * 1.5, towardsMask);\r\n" + //
			"  float boundary = max(230.0 / 255.0 - fog * (60.0 / 170.0), fog);\r\n" + //
			"  return vec3(16.0, 16.0, 32.0) / 255.0 * (fogged * boundary * shadow.g + towardsMask * fog * (1.0 - shadow.g) * (1.0 - u_noMaskTint));\r\n" + //
			"}\r\n";
	/** The step from the screen values of the package textures to linear light, and back for the screen. */
	public static final String LINEAR_LIGHT = "vec3 toLight(vec3 c) {\r\n" + //
			"  return ((0.305306 * c + 0.682171) * c + 0.012523) * c;\r\n" + //
			"}\r\n" + //
			"vec3 toDisplay(vec3 c) {\r\n" + //
			"  return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));\r\n" + //
			"}\r\n";
	public static final String boneTexture = ""//
			+ "    uniform sampler2D u_boneMap;\r\n" + //
			"    uniform float u_vectorSize;\r\n" + //
			"    uniform float u_rowSize;\r\n" + //
			"    uniform float u_boneBase;\r\n" + //
			"    mat4 fetchMatrix(float column, float row) {\r\n" + //
			"      // The matrices start at texel u_boneBase of a texture that may hold many instances; its width is a\r\n" + //
			"      // power of two or the matrices fit its first row, so the divisions are exact.\r\n" + //
			"      float texel = u_boneBase + column * 4.0;\r\n" + //
			"      row = floor(texel * u_vectorSize);\r\n" + //
			"      column = (texel - row / u_vectorSize) * u_vectorSize;\r\n" + //
			"      row *= u_rowSize;\r\n" + //
			"      // Add in half texel to sample in the middle of the texel.\r\n" + //
			"      // Otherwise, since the sample is directly on the boundry, small floating point errors can cause the sample to get the wrong pixel.\r\n"
			+ //
			"      // This is mostly noticable with NPOT textures, which the bone maps are.\r\n" + //
			"      column += 0.5 * u_vectorSize;\r\n" + //
			"      row += 0.5 * u_rowSize;\r\n" + //
			"      return mat4(texture2D(u_boneMap, vec2(column, row)),\r\n" + //
			"                  texture2D(u_boneMap, vec2(column + u_vectorSize, row)),\r\n" + //
			"                  texture2D(u_boneMap, vec2(column + u_vectorSize * 2.0, row)),\r\n" + //
			"                  texture2D(u_boneMap, vec2(column + u_vectorSize * 3.0, row)));\r\n" + //
			"    }";
	public static final String transforms = "#ifdef SKIN\r\n" + //
			"attribute vec4 a_bones;\r\n" + //
			"attribute vec4 a_weights;\r\n" + //
			"void transformSkin(inout vec3 position, inout vec3 normal, inout vec3 tangent, inout vec3 binormal) {\r\n"
			+ //
			"  mat4 bone = mat4(0);\r\n" + //
			"  bone += fetchMatrix(a_bones[0], 0.0) * a_weights[0];\r\n" + //
			"  bone += fetchMatrix(a_bones[1], 0.0) * a_weights[1];\r\n" + //
			"  bone += fetchMatrix(a_bones[2], 0.0) * a_weights[2];\r\n" + //
			"  bone += fetchMatrix(a_bones[3], 0.0) * a_weights[3];\r\n" + //
			"  mat3 rotation = mat3(bone);\r\n" + //
			"  position = vec3(bone * vec4(position, 1.0));\r\n" + //
			"  normal = rotation * normal;\r\n" + //
			"  tangent = rotation * tangent;\r\n" + //
			"  binormal = rotation * binormal;\r\n" + //
			"}\r\n" + //
			"#else\r\n" + //
			"attribute vec4 a_bones;\r\n" + //
			"#ifdef EXTENDED_BONES\r\n" + //
			"attribute vec4 a_extendedBones;\r\n" + //
			"#endif\r\n" + //
			"attribute float a_boneNumber;\r\n" + //
			"mat4 getVertexGroupMatrix() {\r\n" + //
			"  mat4 bone = mat4(0.0);\r\n" + //
			"  // For the broken models out there, since the game supports this.\r\n" + //
			"  if (a_boneNumber > 0.0) {\r\n" + //
			"    for (int i = 0; i < 4; i++) {\r\n" + //
			"      if (a_bones[i] > 0.0) {\r\n" + //
			"        bone += fetchMatrix(a_bones[i] - 1.0, 0.0);\r\n" + //
			"      }\r\n" + //
			"    }\r\n" + //
			"    #ifdef EXTENDED_BONES\r\n" + //
			"      for (int i = 0; i < 4; i++) {\r\n" + //
			"        if (a_extendedBones[i] > 0.0) {\r\n" + //
			"          bone += fetchMatrix(a_extendedBones[i] - 1.0, 0.0);\r\n" + //
			"        }\r\n" + //
			"      }\r\n" + //
			"    #endif\r\n" + //
			"  }\r\n" + //
			"  return bone / a_boneNumber;\r\n" + //
			"}\r\n" + //
			"void transformVertexGroups(inout vec3 position, inout vec3 normal) {\r\n" + //
			"  mat4 bone = getVertexGroupMatrix();\r\n" + //
			"  mat3 rotation = mat3(bone);\r\n" + //
			"  position = vec3(bone * vec4(position, 1.0));\r\n" + //
			"  normal = normalize(rotation * normal);\r\n" + //
			"}\r\n" + //
			"void transformVertexGroupsHD(inout vec3 position, inout vec3 normal, inout vec3 tangent, inout vec3 binormal) {\r\n"
			+ //
			"  mat4 bone = getVertexGroupMatrix();\r\n" + //
			"  mat3 rotation = mat3(bone);\r\n" + //
			"  position = vec3(bone * vec4(position, 1.0));\r\n" + //
			"  normal = normalize(rotation * normal);\r\n" + //
			"  tangent = normalize(rotation * tangent);\r\n" + //
			"  binormal = normalize(rotation * binormal);\r\n" + //
			"}\r\n" + //
			"#endif";

	public static final String quatTransform = "\r\n" + //
			"    // A 2D quaternion*vector.\r\n" + //
			"    // q is the zw components of the original quaternion.\r\n" + //
			"    vec2 quat_transform(vec2 q, vec2 v) {\r\n" + //
			"      vec2 uv = vec2(-q.x * v.y, q.x * v.x);\r\n" + //
			"      vec2 uuv = vec2(-q.x * uv.y, q.x * uv.x);\r\n" + //
			"      return v + 2.0 * (uv * q.y + uuv);\r\n" + //
			"    }\r\n" + //
			"    // A 2D quaternion*vector.\r\n" + //
			"    // q is the zw components of the original quaternion.\r\n" + //
			"    vec3 quat_transform(vec2 q, vec3 v) {\r\n" + //
			"      return vec3(quat_transform(q, v.xy), v.z);\r\n" + //
			"    }\r\n" + //
			"  ";

	public static String lightSystem(final String normalName, final String positionName, final String lightTexture,
			final String lightTextureHeight, final String lightCount, final boolean terrain) {
		return "        vec3 lightFactor = vec3(0.0,0.0,0.0);\r\n" + //
				"        for(float lightIndex = 0.5; lightIndex < " + lightCount + "; lightIndex += 1.0) {\r\n" + //
				"          float rowPos = (lightIndex) / " + lightTextureHeight + ";\r\n" + //
				"          vec4 lightPosition = texture2D(" + lightTexture + ", vec2(0.125, rowPos));\r\n" + //
				"          vec3 lightExtra = texture2D(" + lightTexture + ", vec2(0.375, rowPos)).xyz;\r\n" + //
				"          vec4 lightColor = texture2D(" + lightTexture + ", vec2(0.625, rowPos));\r\n" + //
				"          vec4 lightAmbColor = texture2D(" + lightTexture + ", vec2(0.875, rowPos));\r\n" + //
				"          if(lightExtra.x > 1.5) {\r\n" + //
				"            // Ambient light;\r\n" + //
				"            float dist = length(" + positionName + " - vec3(lightPosition." + (terrain ? "xyw" : "xyz")
				+ "));\r\n" + //
				"            float attenuationStart = lightExtra.y;\r\n" + //
				"            float attenuationEnd = lightExtra.z;\r\n" + //
				"            if( dist <= attenuationEnd ) {\r\n" + //
				"              float attenuationDist = clamp((dist-attenuationStart), 0.001, (attenuationEnd-attenuationStart));\r\n"
				+ //
				"              float attenuationFactor = 1.0/(attenuationDist);\r\n" + //
				"              lightFactor += attenuationFactor * lightAmbColor.a * lightAmbColor.rgb;\r\n" + //
				"              \r\n" + //
				"            }\r\n" + //
				"          } else if(lightExtra.x > 0.5) {\r\n" + //
				"            // Directional (sun) light;\r\n" + //
				"            vec3 lightDirection = vec3(lightPosition.xyz);\r\n" + //
				"            vec3 lightFactorContribution = lightColor.a * lightColor.rgb * clamp(dot(" + normalName
				+ ", lightDirection), 0.0, 1.0);\r\n" + //
				"            if(lightFactorContribution.r > 1.0 || lightFactorContribution.g > 1.0 || lightFactorContribution.b > 1.0) {\r\n"
				+ //
				"              lightFactorContribution = clamp(lightFactorContribution, 0.0, 1.0);\r\n" + //
				"            }\r\n" + //
				"            lightFactor += lightFactorContribution + lightAmbColor.a * lightAmbColor.rgb;\r\n" + //
				"          } else {\r\n" + //
				"            // Omnidirectional light;\r\n" + //
				"            vec3 deltaBtwn = " + positionName + " - lightPosition.xyz;\r\n" + //
				"            float dist = length(" + positionName + " - vec3(lightPosition." + (terrain ? "xyz" : "xyz")
				+ ")) / 64.0 + 1.0;\r\n" + //
				"            vec3 lightDirection = normalize(-deltaBtwn);\r\n" + //
				"            vec3 lightFactorContribution = (lightColor.a/(pow(dist, 2.0))) * lightColor.rgb * clamp(dot("
				+ normalName + ", lightDirection), 0.0, 1.0);\r\n" + //
				"            if(lightFactorContribution.r > 1.0 || lightFactorContribution.g > 1.0 || lightFactorContribution.b > 1.0) {\r\n"
				+ //
				"              lightFactorContribution = clamp(lightFactorContribution, 0.0, 1.0);\r\n" + //
				"            }\r\n" + //
				"            lightFactor += lightFactorContribution + (lightAmbColor.a/(pow(dist, 2.0))) * lightAmbColor.rgb;\r\n"
				+ //
				"          }\r\n" + //
				"        }\r\n";
	}

	/**
	 * The colour balance the Reforged graphics give their lit models and ground as the last step of the material: a
	 * little more saturation, red and blue pushed a touch further than green. Each row sums to one, so greys stay grey.
	 * Water and the Classic models do not take it.
	 */
	public static final String HD_GRADE = "mat3(1.07, -0.03, -0.03, -0.06, 1.04, -0.06, -0.01, -0.01, 1.09)";

	public static String fogSystem(final boolean supportsUnfoggedMaterial,
			final String fogIncreasesPixelColorBranchCondition) {
		return fogSystem(supportsUnfoggedMaterial ? "!u_unfogged" : null, fogIncreasesPixelColorBranchCondition);
	}

	public static String fogSystem(final String skipFogCondition,
			final String fogIncreasesPixelColorBranchCondition) {
		String firstLine;
		if (skipFogCondition != null) {
			firstLine = "      if(" + skipFogCondition + " && u_fogParams.x > 0.5) {\r\n";
		}
		else {
			firstLine = "      if(u_fogParams.x > 0.5) {\r\n";
		}
		String rgbModification;
		if (fogIncreasesPixelColorBranchCondition != null) {
			// additive particles and geoset materials would become giant white squares
			// if we allowed fog to increase their pixel color like how it does to solid
			// objects, so for those cases we introduce a branch
			rgbModification = //
					"        if (" + fogIncreasesPixelColorBranchCondition + ") {\r\n" + //
							"          color.rgb = color.rgb * (1.0 - fogAmount) + u_fogColor.rgb * fogAmount;\r\n" + //
							"        } else {\r\n" + //
							"          color.rgb = color.rgb * (vec3(1.0 - fogAmount) + u_fogColor.rgb * fogAmount);\r\n"
							+ //
							"        }\r\n" //
			;
		}
		else {
			// if no additive support, we do the simple equation for adding to the pixel
			// color proportionally
			rgbModification = //
					"        color.rgb = color.rgb * (1.0 - fogAmount) + u_fogColor.rgb * fogAmount;\r\n" //
			;
		}
		// u_fogParams: style (FogStyle ordinal), start, end, density per world unit. u_fogHeight: draw over the sky,
		// height of full fog, height of no fog, Reforged falloff. The depth is the view depth, not the distance.
		return firstLine + //
				"        float fogDepth = 1.0 / gl_FragCoord.w;\r\n" + //
				"        float fogStyle = u_fogParams.x;\r\n" + //
				"        float fogRange = u_fogParams.z - u_fogParams.y;\r\n" + //
				"        float fogAmount;\r\n" + //
				"        if (fogStyle < 1.5) {\r\n" + //
				"          if (u_fogHeight.w > 0.5) {\r\n" + //
				"            fogRange = max(fogRange, 0.001);\r\n" + //
				"          }\r\n" + //
				"          fogAmount = clamp((fogDepth - u_fogParams.y) / fogRange, 0.0, 1.0);\r\n" + //
				"        } else {\r\n" + //
				// The styles of the Reforged maps run their ramp over at least 0.001.
				"          fogRange = max(fogRange, 0.001);\r\n" + //
				"          if (fogStyle > 3.5 && fogStyle < 4.5) {\r\n" + //
				// Height style: the ramp runs over the ground distance from the camera, thinned by height; the fog
				// is never thinner than at the camera's own height.
				"            float fogTop = u_fogHeight.z;\r\n" + //
				"            float heightFog = clamp((fogTop - min(v_fogPos.z, u_fogOrigin.z))\r\n" + //
				"                / (fogTop - min(fogTop - 0.001, u_fogHeight.y)), 0.0, 1.0);\r\n" + //
				"            fogAmount = clamp((length(v_fogPos.xy - u_fogOrigin.xy) - u_fogParams.y) / fogRange, 0.0, 1.0)\r\n"
				+ //
				"                * heightFog;\r\n" + //
				"          } else {\r\n" + //
				// The plain exponential styles take the depth itself, the ramped ones the 0 to 1 ramp.
				"            float fogExponent = u_fogParams.w * (fogStyle < 3.5 ? fogDepth\r\n" + //
				"                : clamp((fogDepth - u_fogParams.y) / fogRange, 0.0, 1.0));\r\n" + //
				"            if (fogStyle > 5.5 || (fogStyle > 2.5 && fogStyle < 3.5)) {\r\n" + //
				"              fogExponent *= fogExponent;\r\n" + //
				"            }\r\n" + //
				"            fogAmount = 1.0 - exp(-fogExponent);\r\n" + //
				"          }\r\n" + //
				"        }\r\n" + //
				"        if (u_fogHeight.w > 0.5) {\r\n" + //
				// The Reforged graphics fog by the square of the amount; the cap (squared too) limits the depth
				// styles, not the height style. Past 32768 is the sky, which takes fog only when the map says so.
				"          fogAmount *= fogAmount;\r\n" + //
				"          if (fogStyle < 3.5 || fogStyle > 4.5) {\r\n" + //
				"            fogAmount *= min(u_fogColor.a * u_fogColor.a, 1.0);\r\n" + //
				"          }\r\n" + //
				"          if (fogDepth > 32768.0 && u_fogHeight.x < 0.5) {\r\n" + //
				"            fogAmount = 0.0;\r\n" + //
				"          }\r\n" + //
				"        } else {\r\n" + //
				"          fogAmount = min(fogAmount, u_fogColor.a);\r\n" + //
				"        }\r\n" + //
				rgbModification + //
				"      }\r\n";
	}
}
