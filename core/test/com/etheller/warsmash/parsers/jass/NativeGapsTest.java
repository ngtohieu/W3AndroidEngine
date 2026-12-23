package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/**
 * What the natives of the scripts still lack: the ones without code, the ones that do nothing or always answer the
 * same, and the arguments no code reads. A native that newly belongs here, or no longer does, changes a list.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class NativeGapsTest {
	/** Natives without effect, or with the answer that is always given; measured ones are right as they are. */
	private static final String[] NOTHING_DONE = {
			// measured: nothing happens, or nothing but this is answered
			"AddSpellEffect: null", "AddSpellEffectLoc: null", "AddSpellEffectTarget: null",
			"GetEventDetectingPlayer: null", "GetTournamentFinishNowPlayer: null", "GetTournamentFinishNowRule: 0",
			"GetTournamentFinishSoonTimeRemaining: 0", "GetWinningPlayer: null", "IssueInstantPointOrder: FALSE",
			"IssueInstantPointOrderById: FALSE", "IssueInstantTargetOrder: FALSE",
			"IssueInstantTargetOrderById: FALSE", "PreloadEndEx: null", "PreloadRefresh: null",
			"SetPlayerUnitsOwner: null", "SetTerrainFog: null", "SetUnitFog: null",
			"TriggerRegisterFilterUnitEvent: null", "UnitCanSleepPerm: FALSE",
			// nothing to take back is known: what a script sees of the ids afterwards is not measured
			"DestroyBoolExpr: null", "DestroyCondition: null", "DestroyFilter: null", "DestroyIntExpr: null",
			// Java frees these objects itself
			"DestroyAbilityBehavior: null", "DestroyAbilityTargetVisitor: null",
			"DestroyAbstractRangedBehavior: null", "DestroyPrimaryTags: null", "DestroyRangedBehavior: null",
			"DestroySecondaryTags: null",
			// no such part in this engine: water of the newer graphics, depth of field, recorder, test harness, camera
			// blockers, the picture between campaign missions, memory of the original's process
			"AddCameraBlocker: null", "AutomationSetTestType: null", "AutomationTestEnd: null",
			"AutomationTestStart: null", "AutomationTestingFinished: null", "BlzEndRecording: null",
			"BlzSetHDWaterColor: null", "BlzSetHDWaterColorOverride: null", "BlzSetHDWaterEdgeSoftness: null",
			"BlzSetHDWaterEmissivity: null", "BlzSetHDWaterEnvMapStrength: null", "BlzSetHDWaterMaxOpacity: null",
			"BlzSetHDWaterMinOpacity: null", "BlzSetHDWaterReflectivity: null",
			"BlzSetHDWaterVertexDisplacement: null", "BlzSetHDWaterWaveStrength: null", "BlzStartRecording: null",
			"CameraSetDepthOfFieldScale: null", "CameraSetFocalDistance: null", "DzSetMemory: null",
			"EnableCameraBlocker: null", "JNMemorySetByte: null", "JNMemorySetInteger: null",
			"JNMemorySetReal: null", "JNMemorySetString: null", "SetHDWaterParams: null", "SetHDWaterParamsEx: null",
			"SetIntroShotModel: null", "SetIntroShotText: null",
			// what they do is not known
			"AbilityId2String: null", "AbilityId: 0", "BlzFrameCageMouse: null",
			"BlzGetDoodadIsUsingModelAxes: FALSE", "BlzLockHUDScale: null", "BlzResetUnitTalents: null",
			"BlzSetThematicMusicAbsoluteVolume: null", "BlzUnlockHUDScale: null", "GetAbilityEffect: \"\"",
			"GetAbilitySound: \"\"", "SyncSelections: null", "TriggerSyncStart: null",
			// one answer is all there is
			"DzIsWindowActive: TRUE", "GetAiPlayer: playerIndex",
			"GetSimulationStepTime: WarsmashConstants.SIMULATION_STEP_TIME", "IsHostPlayer: TRUE",
			// scripts of computer players
			"DisablePathing: null", "DoAiScriptDebug: FALSE", "SetCaptainChanges: null",
			"SetHeroesBuyItems: null", "SetRandomPaths: null", "SetSmartArtillery: null" };

	/** Arguments of natives that otherwise work and go by nothing in them; the names are of what the argument says. */
	private static final String[] ARGUMENTS_IGNORED = {
			// measured: it makes no difference
			"SetHeroAgi 2 permanent", "SetHeroInt 2 permanent", "SetHeroStr 2 permanent",
			// a destructable is not tilted
			"BlzCreateDeadDestructablePitchRoll 4,5 roll and pitch",
			"BlzCreateDeadDestructablePitchRollWithColor 4,5 roll and pitch",
			"BlzCreateDeadDestructableWithSkinPitchRoll 4,5 roll and pitch",
			"BlzCreateDeadDestructableWithSkinPitchRollColor 4,5 roll and pitch",
			"BlzCreateDeadDestructableZPitchRoll 5,6 roll and pitch",
			"BlzCreateDeadDestructableZPitchRollWithColor 5,6 roll and pitch",
			"BlzCreateDeadDestructableZWithSkinPitchRoll 5,6 roll and pitch",
			"BlzCreateDeadDestructableZWithSkinPitchRollColor 5,6 roll and pitch",
			"BlzCreateDestructablePitchRoll 4,5 roll and pitch",
			"BlzCreateDestructablePitchRollWithColor 4,5 roll and pitch",
			"BlzCreateDestructableWithSkinPitchRoll 4,5 roll and pitch",
			"BlzCreateDestructableWithSkinPitchRollColor 4,5 roll and pitch",
			"BlzCreateDestructableZPitchRoll 5,6 roll and pitch",
			"BlzCreateDestructableZPitchRollWithColor 5,6 roll and pitch",
			"BlzCreateDestructableZWithSkinPitchRoll 5,6 roll and pitch",
			"BlzCreateDestructableZWithSkinPitchRollColor 5,6 roll and pitch",
			// the text is the same at every level
			"BlzGetAbilityActivatedExtendedTooltip 1 level", "BlzGetAbilityActivatedTooltip 1 level",
			"BlzGetAbilityResearchExtendedTooltip 1 level", "BlzGetAbilityResearchTooltip 1 level",
			// units
			"BlzQueueInstantPointOrderById 4 instant target", "BlzQueueInstantTargetOrderById 3 instant target",
			"BlzResetUnitAttack 1 weapon", "BlzUnitEnableAuras 2 flag", "BlzUnitHeal 1,3,4 source and flags",
			// whose blight it is
			"SetBlight 0 player", "SetBlightPoint 0 player", "SetBlightRect 0 player",
			// camera and what is drawn
			"BlzCameraSetupApplyForceDurationSmooth 3,4,5 easing",
			"CameraSetupSetDestPosition 3 duration", "CameraSetupSetField 3 duration", "CreateImage 3,9 height",
			"MoveLightning 1 check visibility", "MoveLightningEx 1 check visibility",
			// sound
			"SetSoundFacialAnimationGroupLabel 1 label", "SetSoundFacialAnimationLabel 1 label",
			"SetSoundFacialAnimationSetFilepath 1 file", "StartSoundEx 1 fade in", "StopSound 2 fade out",
			// loading and saving
			"PreloadEnd 0 timeout", "SaveGameCheckpoint 1 show window",
			// frames
			"BlzCreateFrame 2 priority",
			"BlzFrameSetFont 3 flags", "BlzFrameSetModel 2 camera", "BlzFrameSetSpriteAnimate 2 flags",
			"BlzFrameSetTexture 2,3 flag and blend" };

	/** Read by code this test does not follow: the native hands them on, or needs more than the small game has. */
	private static final Pattern READ_ELSEWHERE = Pattern.compile("Blz(Add|Get|Remove|Set)Ability\\w+Field [2-4,]+"
			+ "|BlzGetLocalSpecialEffect[XYZ] 0|(Destroy|Finish|Reset|Show)Ubersplat 0|SetUbersplatRender(Always)? 0"
			+ "|MultiboardSet(Column|Row)Count 0|SyncStored\\w+ 0,1,2|UnitUseItemTarget 2");

	private static final String SOURCES = "src/com/etheller/warsmash/parsers/jass";
	private static final Pattern NOTHING = Pattern.compile("\\(arguments, ?globalScope, ?triggerScope\\) ?-> ?"
			+ "(?:\\{ ?return )?(null|[A-Za-z.]+\\.getNullValue\\(\\)|(?:new HandleJassValue|newHandle)\\(.*, null\\)"
			+ "|(?:Integer|Real|Boolean|String)JassValue ?\\.(?:([A-Z_]+)|of\\(([-\\w.\"]*)\\)));? ?\\}?");

	private static Path folder(final String path) {
		final Path inModule = Paths.get(path);
		return Files.exists(inModule) ? inModule : Paths.get("core").resolve(path);
	}

	private static String withoutComments(final String text) {
		return Pattern.compile("(?m)^\\s*//.*$|\\s//[^\"\\n]*$").matcher(text).replaceAll("");
	}

	/** Where the bracket that is open at the place closes. */
	private static int end(final String text, final int from) {
		int depth = 0;
		char quote = 0;
		for (int i = from; i < text.length(); i++) {
			final char c = text.charAt(i);
			if (quote != 0) {
				if (c == '\\') {
					i++;
				}
				else if (c == quote) {
					quote = 0;
				}
			}
			else if ((c == '"') || (c == '\'')) {
				quote = c;
			}
			else if ("([{".indexOf(c) >= 0) {
				depth++;
			}
			else if (")]}".indexOf(c) >= 0) {
				if (--depth < 0) {
					return i;
				}
			}
		}
		return text.length();
	}

	/** What follows each name in the sources of the natives: its code, or that of the loop over a list of names. */
	private static Map<String, String> sources(final String folder) throws IOException {
		final List<Path> files;
		try (Stream<Path> all = Files.walk(folder(folder))) {
			files = all.filter(path -> path.toString().endsWith(".java")).sorted().collect(Collectors.toList());
		}
		final Map<String, String> code = new TreeMap<>();
		for (final Path file : files) {
			final String text = withoutComments(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
			final Matcher name = Pattern.compile("\"(\\w+)\"\\s*([,})])").matcher(text);
			while (name.find()) {
				int from = name.end(1) + 1;
				int to = end(text, from);
				if ((to < text.length()) && (text.charAt(to) == '}') && text.startsWith(") {", to + 1)) {
					from = to + 4;
					to = end(text, from);
				}
				if (Pattern.compile("ignored\\([^)]*$").matcher(text.substring(Math.max(0, name.start() - 700), name.start()))
						.find()) {
					code.put(name.group(1), "(arguments, globalScope, triggerScope) -> null");
					continue;
				}
				code.merge(name.group(1), text.substring(from, to).replaceAll("\\s+", " "), String::concat);
			}
		}
		return code;
	}

	private static String answer(final Matcher nothing) {
		final String constant = nothing.group(2) != null ? nothing.group(2) : nothing.group(3);
		return constant == null ? "null" : constant.equals("false") ? "FALSE" : constant;
	}

	private static Set<String> withoutEffect(final Map<String, String> code) {
		final Set<String> found = new TreeSet<>();
		for (final Map.Entry<String, String> entry : code.entrySet()) {
			final Matcher matcher = NOTHING.matcher(entry.getValue());
			if (entry.getValue().contains("reportMissingDestructorOnce")
					|| entry.getValue().contains("setter((value) -> { })")) {
				found.add(entry.getKey() + ": null");
			}
			else if (matcher.find() && (matcher.end() >= (entry.getValue().trim().length() - 4))) {
				found.add(entry.getKey() + ": " + answer(matcher));
			}
		}
		return found;
	}

	private static Set<Integer> named(final String code) {
		final Set<Integer> indexes = new TreeSet<>();
		final Matcher number = Pattern.compile("arguments, (\\d+)|arguments\\.get\\((\\d+)\\)").matcher(code);
		while (number.find()) {
			indexes.add(Integer.valueOf(number.group(1) != null ? number.group(1) : number.group(2)));
		}
		final Matcher color = Pattern.compile("olor\\(arguments, (\\d+)").matcher(code);
		while (color.find()) {
			for (int i = 0; i < 4; i++) {
				indexes.add(Integer.parseInt(color.group(1)) + i);
			}
		}
		if (Pattern.compile("[a-z]\\(arguments\\)").matcher(code).find()) {
			indexes.add(0);
		}
		return indexes;
	}

	private static Map<String, Integer> argumentCounts() throws Exception {
		final Map<String, Integer> counts = new TreeMap<>();
		// The natives of the game's own script and how many arguments they take.
		for (final String line : Files.readAllLines(
				folder("test/com/etheller/warsmash/parsers/jass/common-natives.txt"))) {
			final String[] parts = line.split(" ");
			counts.put(parts[0], Integer.valueOf(parts[1]));
		}
		for (final NativeDeclaration declaration : NativeRegistryDeclarationsTest.supplementDeclarations()) {
			counts.put(declaration.name, declaration.types.size());
		}
		return counts;
	}

	private static String lines(final Collection<String> list) {
		return String.join("\n", new TreeSet<>(list));
	}

	@Test
	void theNativesThatDoNothingAreTheseOnes() throws Exception {
		assertEquals(lines(Arrays.asList(NOTHING_DONE)), lines(withoutEffect(sources(SOURCES))));
	}

	@Test
	void theArgumentsNoCodeReadsAreTheseOnes() throws Exception {
		final Set<String> nothingDone = new TreeSet<>();
		for (final String line : NOTHING_DONE) {
			nothingDone.add(line.substring(0, line.indexOf(':')));
		}
		final Map<String, String> meanings = new TreeMap<>();
		for (final String line : ARGUMENTS_IGNORED) {
			final int meaning = line.indexOf(' ', line.indexOf(' ') + 1);
			meanings.put(line.substring(0, meaning), line);
		}
		final Map<String, String> code = sources(SOURCES);
		final Map<String, Set<Integer>> read = new NativeStrangeValuesTest().argumentsRead();
		final Set<String> ignored = new TreeSet<>();
		for (final Map.Entry<String, Integer> entry : argumentCounts().entrySet()) {
			final String name = entry.getKey();
			final Set<Integer> seen = new TreeSet<>(read.getOrDefault(name, Collections.emptySet()));
			seen.addAll(named(code.getOrDefault(name, "")));
			final List<String> missing = new ArrayList<>();
			for (int i = 0; i < entry.getValue(); i++) {
				if (!seen.contains(i)) {
					missing.add(String.valueOf(i));
				}
			}
			final String line = name + " " + String.join(",", missing);
			if (!missing.isEmpty() && !nothingDone.contains(name) && !READ_ELSEWHERE.matcher(line).matches()) {
				ignored.add(meanings.getOrDefault(line, line));
			}
		}
		assertEquals(lines(Arrays.asList(ARGUMENTS_IGNORED)), lines(ignored));
	}

	@Test
	void everyNativeOfTheScriptsHasCode() throws Exception {
		final Map<String, Integer> counts = argumentCounts();
		counts.keySet().removeAll(new NativeStrangeValuesTest().argumentsRead().keySet());
		final Map<String, String> code = sources(SOURCES);
		// Those the small game does not register belong to the types and to the settings of a map.
		counts.keySet().removeIf(name -> code.containsKey(name) || name.startsWith("Convert"));
		assertEquals(Collections.emptySet(), counts.keySet());
	}

	@Test
	void aNativeWithoutEffectIsSeen() {
		final Map<String, String> code = new TreeMap<>();
		code.put("Empty", "(arguments, globalScope, triggerScope) -> null");
		code.put("None", "(arguments, globalScope, triggerScope) -> new HandleJassValue(playerType, null)");
		code.put("Always", "(arguments, globalScope, triggerScope) -> { return IntegerJassValue.of(7); }");
		code.put("Works", "(arguments, globalScope, triggerScope) -> { this.shown = bool(arguments, 1); return null; }");
		assertEquals(new TreeSet<>(Arrays.asList("Always: 7", "Empty: null", "None: null")), withoutEffect(code));
		assertFalse(named(code.get("Works")).contains(0));
	}
}
