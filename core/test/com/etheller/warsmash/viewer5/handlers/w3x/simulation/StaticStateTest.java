package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;

/**
 * The simulation and the script runtime keep a game's state in that game's objects, so a second game in the same
 * process, or a loaded save, starts from what the map and the save give it. A static field that can change, or a
 * static collection or array, is only allowed for what is not a game's: the player's profile and options, tools,
 * per-call scratch objects and tables filled once from constants.
 */
class StaticStateTest {
	private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
			// diagnostic counters, read only with -Dwarsmash.pathprof
			"simulation.pathing.PathingProfile#TICK_EDGES_MS", "simulation.pathing.PathingProfile#partNs", "simulation.pathing.PathingProfile#counts", "simulation.pathing.PathingProfile#stack", "simulation.pathing.PathingProfile#depth", "simulation.pathing.PathingProfile#current", "simulation.pathing.PathingProfile#last", "simulation.pathing.PathingProfile#currentJob", "simulation.pathing.PathingProfile#clockCalls", "simulation.pathing.PathingProfile#updateStart", "simulation.pathing.PathingProfile#tick", "simulation.pathing.PathingProfile#firstTick", "simulation.pathing.PathingProfile#tickNs", "simulation.pathing.PathingProfile#tickIterations", "simulation.pathing.PathingProfile#tickMisses", "simulation.pathing.PathingProfile#sliceJob", "simulation.pathing.PathingProfile#sliceStartCost", "simulation.pathing.PathingProfile#slices", "simulation.pathing.PathingProfile#WORKERS", "simulation.pathing.PathingProfile#makespanNs", "simulation.pathing.PathingProfile#sliceTotalNs", "simulation.pathing.PathingProfile#multiSliceTicks", "simulation.pathing.PathingProfile#sliceCountHistogram", "simulation.pathing.PathingProfile#sliceCountNs", "simulation.pathing.PathingProfile#tickWallStart", "simulation.pathing.PathingProfile#wallTotal", "simulation.pathing.PathingProfile#WALL_EDGES_MS", "simulation.pathing.PathingProfile#wallCount", "simulation.pathing.PathingProfile#wallNs", "simulation.pathing.PathingProfile#wallPathNs", "simulation.pathing.PathingProfile#tickParts", "simulation.pathing.PathingProfile#tickHistogramNs", "simulation.pathing.PathingProfile#tickHistogramCount", "simulation.pathing.PathingProfile#pathTicks", "simulation.pathing.PathingProfile#topJobs", "simulation.pathing.PathingProfile#topTicks", "simulation.pathing.PathingProfile#byType", "simulation.pathing.PathingProfile#waitTicks", "simulation.pathing.PathingProfile#game", "simulation.pathing.PathingProfile#lastReportTick", "simulation.pathing.PathingProfile#jobsAll", "simulation.pathing.PathingProfile#distanceBuckets", "simulation.pathing.PathingProfile#byDistance", "simulation.pathing.PathingProfile#clockNanos",
			// the debug view of paths reads the processor's private corridor field through one cached reflection handle
			"simulation.pathing.PathDebugProbe#corridorField", "simulation.pathing.PathDebugProbe#corridorFieldTried",
			"save.SavedObjectGraph#RETIRED_CLASSES",
			// step, terrain and sine tables filled once from constants
			"jass.JassMath$SineTable#VALUES",
			"simulation.pathing.CPathfindingProcessor#MOVEMENT_PATHABLE", "simulation.pathing.CPathfindingProcessor#STEP_X",
			"simulation.pathing.CPathfindingProcessor#STEP_Y", "simulation.pathing.search.LocalSearch#STEP_X", "simulation.pathing.search.LocalSearch#STEP_Y", "simulation.CStructureWalk#STEP_X", "simulation.CStructureWalk#STEP_Y", "simulation.CStructureWalk#NEXT_STEPS", "simulation.CStructureWalk#STEPS_PAST_A_CORNER", "simulation.pathing.RegionGraph#STEP_X", "simulation.pathing.RegionGraph#STEP_Y", "simulation.pathing.CPathfindingProcessor#STEP_LENGTH",
			"simulation.behaviors.StepAside#STEP_X", "simulation.behaviors.StepAside#STEP_Y",
			"simulation.pathing.CPathfindingProcessor#STEP_COSTS", "simulation.pathing.CPathfindingProcessor#STEP_NEEDS",
			"simulation.CBuildingPlaceSearch#HALLS_NEAR_MINES",
			// Scratch enumerators, reset before every use within one call.
			"simulation.CGameplayConstants#NEGATIVE_ARMOR_DAMAGE_RATIO", "simulation.CUnitPlacement#regionCheckerImpl", "simulation.CUnitAcquisition#autoAttackTargetFinderEnum",
			"simulation.CUnitAcquisition#autocastTargetFinderEnum",
			// The checksum switch and its file, which holds every game the process runs.
			"simulation.MovementTrace#all", "simulation.MovementTrace#handles", "simulation.MovementTrace#writer", "simulation.MovementTrace#linesLeft", "simulation.MovementTrace#lastLine",
			"simulation.SimulationChecksum#enabled", "simulation.SimulationChecksum#fileName",
			"simulation.SimulationChecksum#detailTicks", "simulation.SimulationChecksum#writer",
			"simulation.SimulationChecksum#current", "simulation.SimulationChecksum#games",
			"simulation.SimulationChecksum#startedFile", "simulation.SimulationChecksum#shutdownHook",
			"simulation.SimulationChecksum#ended",
			// A fixed cell table for the smallest fog radii; never written.
			"simulation.players.vision.CPlayerFogOfWar#SMALL_RADIUS_CELLS",
			// The player profile: its files, campaign progress and game caches as saved on disk.
			"simulation.campaign.CSaveStorage#profile", "simulation.campaign.CSaveStorage#profileLeft", "simulation.campaign.CSaveStorage#lastBackgroundWrite",
			"simulation.campaign.CSaveStorage#lastSmallWrite",
			"simulation.campaign.CCampaignProgress#campaignList", "simulation.campaign.CCampaignProgress#loaded",
			"simulation.campaign.CCampaignProgress#allMissionsOpen",
			"simulation.campaign.CCampaignProgress#PROGRESS", "simulation.campaign.CGameCache#loadedFromDisk",
			"simulation.campaign.CGameCache#FILES",
			// The progress of the profile's custom campaigns, and the one the scripts' progress goes to.
			"simulation.campaign.CCampaignProgress#CUSTOM_PROGRESS", "simulation.campaign.CCampaignProgress#customCampaign",
			"simulation.campaign.CCampaignProgress#customLoaded",
			// Where the game caches are read from: the profile's file, or what a replay recorded.
			"simulation.campaign.CGameCache#disk",
			// The player's sound options, and which game's volume groups the sound device plays by.
			"simulation.sound.CSoundMixer#soundOption", "simulation.sound.CSoundMixer#musicOption",
			"simulation.sound.CSoundMixer#ambientOption", "simulation.sound.CSoundMixer#movementOption",
			"simulation.sound.CSoundMixer#unitOption", "simulation.sound.CSoundMixer#audible",
			// Filled once from constants.
			"simulation.CUnitClassification#UNIT_EDITOR_KEY_TO_CLASSIFICATION",
			"simulation.SimulationTypeCodes#CODES", "simulation.CItemAbilityArt#SHOWN",
			"simulation.SimulationChecksum#X_POWER_2N",
			"simulation.SimulationChecksum#CRC_TABLE",
			"simulation.orders.OrderIdUtils#orderIdToString", "simulation.orders.OrderIdUtils#stringToOrderId",
			"simulation.orders.OrderIdUtils#NO_STRING", "simulation.orders.OrderIdUtils#SCRIPT_UNNAMED_IDS",
			"simulation.orders.OrderIdUtils#SCRIPT_NO_STRING_IDS", "simulation.data.CUnitRace#keyToRace",
			"simulation.abilities.harvest.CAbilityWispHarvest#TREE_ALIVE_TYPE_ONLY",
			"simulation.abilities.skills.human.archmage.CAbilityMassTeleport#TELEPORTED_UNITS",
			"simulation.abilities.skills.nightelf.units.CAbilityBouncingMissileFilter#KINDS",
			"simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener#ENEMY_TARGET",
			// Counts the units removed from a game; only lets a group skip passes that cannot find anything new.
			"jass.triggers.UnitGroup#removalEpoch",
			// Which missing destructors were reported already, for the log.
			"jass.CommonNatives#REPORTED_MISSING_DESTRUCTORS",
			// Files that scripts wrote and the disk does not have yet; they are the profile's, not a game's.
			"jass.PreloadFiles#UNWRITTEN",
			// Tables of object field accessors, filled once and only read after.
			"jass.ObjectFieldNatives#UNIT_INT_GET", "jass.ObjectFieldNatives#UNIT_INT_SET", "jass.ObjectFieldNatives#UNIT_REAL_GET", "jass.ObjectFieldNatives#UNIT_REAL_SET", "jass.ObjectFieldNatives#UNIT_BOOL_GET", "jass.ObjectFieldNatives#UNIT_BOOL_SET",
			"jass.ObjectFieldNatives#UNIT_STRING_GET", "jass.ObjectFieldNatives#UNIT_STRING_SET", "jass.ObjectFieldNatives#ITEM_INT_GET", "jass.ObjectFieldNatives#ITEM_INT_SET", "jass.ObjectFieldNatives#ITEM_STRING_GET", "jass.ObjectFieldNatives#ITEM_STRING_SET", "jass.ObjectFieldNatives#ITEM_REAL_GET", "jass.ObjectFieldNatives#ITEM_REAL_SET", "jass.ObjectFieldNatives#ITEM_BOOL_GET", "jass.ObjectFieldNatives#ITEM_BOOL_SET", "jass.ObjectFieldNatives#ARMOR_TYPES", "jass.ObjectFieldNatives#TARGET_FLAGS", "jass.ObjectFieldNatives#UNIT_CATEGORIES", "jass.ObjectFieldNatives#REGEN_TYPES",
			"jass.CommonSupplement#ENTRIES", "jass.CommonConstants#ENTRIES", "jass.BlizzardSupplement#GLOBALS", "jass.BlizzardSupplement#FUNCTIONS", "jass.SharedUnitSequences#CLASSIC_MODEL_QUALITIES", "jass.OsKeys#VIRTUAL_TO_GDX", "jass.OsKeys#GDX_TO_VIRTUAL", "jass.ScriptAnimTypes#ANIM_NAMES", "jass.ScriptAnimTypes#SUB_ANIMS",
			// Failures of ability builder actions already logged, so that one failing timer logs once.
			"simulation.abilitybuilder.core.ABActionGuard#LOGGED_SITES",
			// Set by the tests only.
			// The script log file.
			"interpreter.ast.util.JassLog#jassLogWriter", "interpreter.ast.util.JassLog#folder",
			// Tables of the generated script lexer.
			"interpreter.JassLexer#channelNames", "interpreter.JassLexer#modeNames",
			// Shared immutable small script integers.
			"interpreter.ast.value.IntegerJassValue#CACHE",
			// Parses and the compiled form of script files, which nothing changes; a game makes its own program of them.
			"interpreter.ast.util.JassParseCache#ENTRIES", "interpreter.ast.util.JassParseCache#compiled",
			// Classes of script instructions that fit any program.
			"interpreter.ast.util.CompiledScripts#PROGRAM_INDEPENDENT",
			// What the saved games list shows of saves that failed to load.
			"save.SavedGame#FAILED_LOADS", "save.SavedGame#unreportedFailure", "save.SavedGame#CHECKED",
			// Saving and loading: what is known of classes and of script functions, and the size the last save needed.
			"save.SavedGameRules#DROPPED_CLASSES", "save.SavedGameRules#NAMEABLE_CLASSES",
			"save.SavedGameRules#REPLACEABLE_CLASSES", "save.SavedGameRules#CONSTANTS", "save.SavedObjectGraph#FIELDS", "save.SavedObjectGraph#FIELD_PLANS",
			"save.SavedObjectGraph#UNSTORABLE_CLASSES", "save.SavedObjectGraph#LIST_TYPES",
			"save.SavedObjectGraph#HASH_COLLECTIONS", "save.SavedObjectGraph#MAP_TYPES",
			"save.SavedObjectGraph#lastObjectCount", "save.SavedObjectGraph#PRIMITIVES",
			"save.SavedObjectGraph#INTEGRAL_ARRAYS",
			"save.SavedObjectGraph#FORMER_CLASS_NAMES", "save.SavedObjectGraph#FORMER_FIELD_NAMES",
			"save.SavedClassNames#PACKAGES", "save.SavedClassNames#LANG",
			"save.SavedObjectGraph#FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT",
			"save.SavedObjectGraph#FORMER_CLASS_NAMES_SINCE_NAMED_TIMER_EVENT",
			"save.SavedScriptPositions$Program#FUNCTION_HASHES",
			"save.SavedScriptPositions#HASHED_FIELDS",
			// The platform's movie player.
			"movie.Movies#player",
			// How the platform says whether it decodes the old games' video.
			"movie.Movies#oldVideo",
			// The engine's settings, read from the ini of the data source the menu and the launcher use; a running game
			// reads its GameDataConstants copy (see gameDataConstantsAreNotReadInGame).
			"constants#MAX_PLAYERS", "constants#GAME_VERSION", "constants#MODEL_DETAIL_PARTICLE_FACTOR",
			"constants#MODEL_DETAIL_FIRE_POINTS",
			"constants#CATCH_CURSOR", "constants#FULL_SCREEN_MENU_BACKDROP", "constants#FIX_FLAT_FILES_TILESET_LOADING",
			"constants#ENABLE_MUSIC", "constants#LOAD_UNITS_FROM_WORLDEDIT_DATA",
			"constants#CRASH_ON_INCOMPATIBLE_132_FEATURES", "constants#INPUT_HOTKEY_MODE",
			"constants#PARSE_REIGN_OF_CHAOS_BETA_MODELS_INSTEAD", "constants#USE_NINE_ITEM_INVENTORY",
			"constants#RACE_MANAGER", "constants#JASS_FILE_LIST", "constants#ABILITY_COMPATIBILITY",
			// Arrays of constants, never written.
			"simulation.behaviors.cargohold.CargoReach#NEIGHBOR_X",
			"simulation.behaviors.cargohold.CargoReach#NEIGHBOR_Y",
			"simulation.config.War3MapConfigStartLoc#NO_INDICES",
			"simulation.config.War3MapConfigStartLoc#NO_PRIORITIES", "simulation.data.CUnitData#REQUIRES_TIER_X",
			"simulation.data.CUpgradeData#EFFECT", "simulation.data.CUpgradeData#EFFECT_BASE",
			"simulation.data.CUpgradeData#EFFECT_MOD", "simulation.data.CUpgradeData#EFFECT_CODE",
			"simulation.SimulationChecksum#CATEGORIES", "simulation.sound.SoundFileDuration#MPEG1_BITRATES",
			"simulation.sound.SoundFileDuration#MPEG2_BITRATES",
			"simulation.sound.SoundFileDuration#MPEG1_SAMPLE_RATES",
			"simulation.sound.WavPcm#MS_ADAPT", "simulation.sound.WavPcm#IMA_INDEX", "simulation.sound.WavPcm#IMA_STEP",
			"jass.ai.AIAttack#SIEGE_UNITS", "jass.ai.AIMapKnowledge#STRUCTURE_CREEPS", "jass.ai.AIMapKnowledge#BUILDING_POWER", "jass.ai.AIWalking#STEPS", "jass.ai.AIWalking#STEP_COSTS",
			"jass.ai.AIWalking#STEP_COLUMNS", "jass.ai.AIWalking#STEP_ROWS", "save.SavedGameRules#DROPPED_PREFIXES", "movie.Movies#WIDTHS",
			"movie.Movies#AUDIO_EXTENSIONS", "constants#DEFAULT_JASS_FILE_LIST",
			"interpreter.JassParser#_decisionToDFA", "interpreter.JassParser#ruleNames",
			"interpreter.JassParser#_LITERAL_NAMES", "interpreter.JassParser#_SYMBOLIC_NAMES",
			"interpreter.JassParser#tokenNames", "interpreter.JassLexer#_decisionToDFA",
			"interpreter.JassLexer#ruleNames", "interpreter.JassLexer#_LITERAL_NAMES",
			"interpreter.JassLexer#_SYMBOLIC_NAMES", "interpreter.JassLexer#tokenNames",
			"interpreter.ast.value.ArrayJassValue#EMPTY",
			// The search area of one call, cleared at its start.
			"simulation.behaviors.cargohold.CargoReach#visited", "simulation.behaviors.cargohold.CargoReach#queue",
			// The ability behaviors a helper thread parses while a map loads, handed to the next simulation's ability
			// data once; they are the files' contents, not a game's state.
			"simulation.abilitybuilder.parser.AbilityBuilderParserUtil#PREPARED"));

	private static final Set<String> STATIC_SELECTION_READERS = new HashSet<>(Arrays.asList(
			// The data source the menu has selected: menus, lobby setup, launcher.
			"MenuCampaigns.java", "MenuLoadingScreen.java", "MenuMapStart.java", "MenuSkirmish.java", "MenuUI.java",
			"TestUI.java", "MapInfoPane.java", "PlayerSlotPane.java", "TeamSetupPane.java", "BattleNetUI.java",
			"GlueBackdropRenderer.java", "GameCatalog.java", "HotkeyCatalog.java", "DataContentCheck.java",
			"WarsmashGdxFDFTestRenderScreen.java",
			// Game launch: the script that configures the game before it exists.
			"ConfigNatives.java",
			// The skin and the game data are taken at construction of the menu or game UI; the capture itself.
			"GameUI.java", "GameDataConstants.java"));

	private static final Set<String> RENDER_ALLOWED = new HashSet<>(Arrays.asList(
			"w3x.simthread.SimThreadGuard#simThread", "w3x.simthread.SimThreadGuard#glThread", "w3x.simthread.SimThreadGuard#renderOwnsSimulation",
			"w3x.simthread.SimThreadGuard#renderHoldsSimulation", "w3x.simthread.SimThreadGuard#threadsAlternate", "w3x.simthread.SimThreadMode#current",
			// Debug list of calls that crossed threads, only filled with -Dwarsmash.simthread.guard=collect.
			"w3x.simthread.SimThreadGuard#VIOLATIONS", "w3x.simthread.SimThreadGuard#CROSSINGS", "w3x.simthread.SimThreadGuard#lastReport", "w3x.simthread.SimThreadGuard#hookInstalled", "w3x.simthread.SimThreadGuard#pendingCrossing", "w3x.simthread.SimThreadGuard#simStartNanos", "w3x.simthread.SimThreadGuard#simSteps",
			// Whether this run has logged a hold taken where none belongs.
			"w3x.simthread.SimThreadGuard#drawnLogged", "w3x.simthread.SimThreadGuard#holdLogged",
			// Scratch objects of the render thread, filled and read within one call.
			"w3x.environment.Terrain#sizeHeap", "w3x.environment.Terrain#fourComponentHeap",
			"w3x.rendersim.RenderUnit#heapZ",
			// The platform's reader of the temperature for the performance display, installed at start.
			"w3x.ui.PerfIndicator#probe",
			// The courses found for a console picture, kept by the picture's content (its bytes, size and side), bounded at 16.
			"w3x.ui.ConsoleSideFill#ANALYSED",
			// Tables of the Hero Arena console, never written: the angles of its button arcs, the verbs its shop strips
			// from names and the attribute pictures and colours of its tavern.
			"w3x.ui.ArenaFrameRace#FOLDER", "w3x.ui.ArenaFrameRace#PREFIX", "w3x.ui.ArenaFrameRace#BORDERS",
			"w3x.ui.ArenaHudLayout#INNER_ANGLES", "w3x.ui.ArenaHudLayout#OUTER_ANGLES", "w3x.ui.ArenaRecipes#VERBS",
			"w3x.ui.ArenaShopWindow#ATTRIBUTE_ICONS", "w3x.ui.ArenaShopWindow#ATTRIBUTE_COLORS",
			// The places the round pick-up buttons try in turn, never written.
			"w3x.ui.ItemPickupLayout#SHIFTS",
			"w3x.SplatModel#scratchFloatBuffer", "w3x.SplatModel#scratchShortBuffer", "w3x.TerrainDoodad#locationHeap",
			"w3x.War3MapViewer#rayHeap", "mdx.AttachmentInstance#visbilityHeap", "mdx.BatchGroup#tempFloat3Array", "mdx.BatchGroup#glowParamsHeap", "mdx.BatchGroup#glowTeamHeap",
			"mdx.EventObjectEmitter#valueHeap", "mdx.GeometryEmitterFuncs#vectorTemp", "mdx.GeometryEmitterFuncs#vector3Heap",
			"mdx.LightInstance#vectorHeap", "mdx.LightInstance#scalarHeap",
			"mdx.MdxComplexInstance#attachingModels", "mdx.MdxComplexInstance#boneUploadScratch", "mdx.MdxComplexInstance#noBones", "mdx.MdxComplexInstance#shownBones", "mdx.EmitterGroup#sessionLocations", "mdx.EmitterGroup#vertexArrayBefore", "mdx.MdxComplexInstance#UV_NOT_ANIMATED", "mdx.MdxComplexInstance#WHITE_VERTEX_COLOR", "mdx.MdxComplexInstance#NO_REPLACEABLE_TEXTURES",
			"mdx.Particle#latitudeHeap",
			"mdx.Particle#lifeSpanHeap", "mdx.Particle#gravityHeap", "mdx.Particle#speedHeap", "mdx.Particle#tempVector",
			"mdx.Particle2#widthHeap", "mdx.Particle2#lengthHeap", "mdx.Particle2#latitudeHeap", "mdx.Particle2#variationHeap",
			"mdx.Particle2#speedHeap", "mdx.Particle2#gravityHeap", "mdx.ParticleEmitter#emissionRateHeap",
			"mdx.ParticleEmitter2#emissionRateHeap", "mdx.Ribbon#vectorHeap", "mdx.Ribbon#colorHeap", "mdx.Ribbon#alphaHeap",
			"mdx.Ribbon#slotHeap",
			"mdx.SetupSimpleGroups#alphaHeap",
			"mdx.RigidPose#heap", "mdx.ModelTop#heap", "mdx.ModelTop#worlds", "mdx.ModelTop#blend",
			// Tables and shared values filled once from constants, never written.
			"w3x.DialogueLabels#GROUPS", "w3x.simthread.UiFrameState#ARROW_EVENTS", "w3x.environment.PathingGrid#movetpToMovementType",
			"w3x.environment.Terrain#colorTags", "w3x.rendersim.ability.AbilityDataUI#CASTER_ART_ATTACHMENT_POINT",
			"w3x.rendersim.ability.AbilityDataUI#TARGET_ART_ATTACHMENT_POINT",
			"w3x.rendersim.ability.AbilityDataUI#BUFF_TARGET_ART_ATTACHMENT_POINT",
			"w3x.rendersim.RenderSpellEffect#DEFAULT_ANIMATION_QUEUE",
			"w3x.rendersim.RenderSpellEffect#STAND_ONLY", "w3x.rendersim.RenderSpellEffect#DEATH_ONLY",
			"w3x.rendersim.RenderSpellEffect#STAND_THEN_DEATH", "w3x.rendersim.RenderUnit#ILLUSION_TINT",
			"w3x.rendersim.UnitFire#HUMAN", "w3x.rendersim.UnitFire#ORC", "w3x.rendersim.UnitFire#UNDEAD",
			"w3x.rendersim.UnitFire#NIGHT_ELF",
			"w3x.rendersim.RenderUnitTypeData#CLASSIC_MODEL_QUALITIES", "w3x.replay.GameReplays#DATA_FILES",
			// The platform's JPEG writer for Capture a Bug's screenshot, installed once at start, and the fixed sizes and
			// qualities it tries; nothing a game's state depends on.
			"w3x.replay.BugShot#encoder", "w3x.replay.BugShot#WIDTHS", "w3x.replay.BugShot#QUALITIES",
			"w3x.replay.W3gReplay#MAGIC", "w3x.ui.ControlGroupBar#NORMAL", "w3x.ui.ControlGroupBar#PUSHED",
			"w3x.ui.ControlGroupBar#HIGHLIGHT", "w3x.ui.FrameTextFit#SHARES", "w3x.ui.GameOptions#PARTICLE_FACTORS",
			"w3x.ui.GameOptions#FIRE_POINTS",
			"w3x.ui.mapsetup.AdvancedOptionsPane#OBSERVER_ITEMS", "w3x.ui.mapsetup.AdvancedOptionsPane#VISIBILITY_ITEMS",
			"w3x.ui.mapsetup.MapListContainer#TEST_MAP_FOLDERS", "w3x.ui.MeleeAllianceDialog#ALLY_TYPES",
			"w3x.ui.MeleeScoreScreen#COLUMN_KEYS", "w3x.ui.MeleeScoreScreen#PARTS",
			"w3x.ui.MeleeScoreScreen#BAR_FRAME_HEIGHT", "w3x.ui.MeleeScoreScreen#BAR_CENTER",
			"w3x.ui.MeleeScoreScreen#SORT_COLUMN", "w3x.ui.MeleeUICinematics#REFORGED_GRAPHICS_PACKAGES",
			"w3x.ui.MeleeUIOriginFrames#SYSTEM_BUTTONS", "w3x.ui.MeleeUIOriginFrames#MINIMAP_BUTTONS", "w3x.ui.MeleeUIOriginFrames#MULTIBOARD_NAMES",
			"w3x.ui.MeleeUIOriginFrames#LEADERBOARD_NAMES",
			"w3x.ui.MeleeUITeamResources#UPKEEP_COLORS", "w3x.ui.menu.CampaignCatalog#FORSAKEN_KINGDOM_MAPS",
			"w3x.ui.menu.CampaignCatalog#FORSAKEN_KINGDOM_SECTIONS",
			"w3x.ui.MenuCampaigns#CAMPAIGN_DIFFICULTIES", "w3x.ui.MenuCampaigns#CAMPAIGN_DIFFICULTY_KEYS",
			"w3x.ui.MenuMapStart#DEFAULT_PLAYER_NAMES",
			"w3x.ui.ReforgedLoadingScreen#BACKGROUNDS", "w3x.ui.ReforgedLoadingScreen#RACE_CRESTS",
			"w3x.ui.ReforgedLoadingScreen#RACE_ICONS",
			"w3x.ui.replay.ReplayPanel#SPEEDS", "w3x.Variations#CLIFF_VARS", "w3x.Variations#CITY_CLIFF_VARS",
			"w3x.War3MapViewer#ORIGIN_STRING_LIST", "mdx.FilterMode#ERROR_DEFAULT", "mdx.FilterMode#MODULATE_2X", "mdx.Geoset#NO_PIECES", "mdx.ModelTop#DIRECTIONS", "mdx.ModelTop#UPWARD", "mdx.ModelTop#FORM_TAGS", "mdx.ModelTop#UPGRADE_LEVELS",
			"mdx.FilterMode#MODULATE", "mdx.FilterMode#ADDITIVE_ALPHA", "mdx.FilterMode#BLEND",
			"mdx.ReplaceableIds#REPLACEABLE_ID_TO_STR", "mdx.ReplaceableIds#TEAM_TEXTURE_COUNTS", "mdx.Sd#forcedInterpMap", "mdx.Sd#defVals", "mdx.SdSequence#NO_TANS",
			"mdx.Sequence#PRIMARY_TAGS", "mdx.Sequence#SECONDARY_TAGS",
			// Animation tag sets passed to the animation API, which takes EnumSet; nothing adds to them.
			"w3x.SequenceUtils#EMPTY", "w3x.SequenceUtils#READY", "w3x.SequenceUtils#ONE", "w3x.SequenceUtils#TWO",
			"w3x.SequenceUtils#FLESH", "w3x.SequenceUtils#TALK", "w3x.SequenceUtils#BONE", "w3x.SequenceUtils#HIT",
			"w3x.SequenceUtils#SPELL", "w3x.SequenceUtils#SPELL_EATTREE", "w3x.SequenceUtils#SPELL_THROW",
			"w3x.SequenceUtils#WORK", "w3x.SequenceUtils#COMPLETE", "w3x.SequenceUtils#FAST", "w3x.SequenceUtils#ALTERNATE",
			// Process-wide switches of the graphics device and the command line, set before the viewers exist.
			"w3x.DynamicShadowManager#IS_SHADOW_MAPPING", "w3x.DynamicShadowManager#FLAT_PROBES", "w3x.environment.Terrain#WIREFRAME_TERRAIN",
			"mdx.MdxViewer#DEFAULT_SHADER_ENV", "w3x.War3MapViewer#defaultTimeScale", "mdx.ClassicEffects#emissionScale",
			// Key counters that only have to stay unique, and the player's options and replay bundle as read from disk.
			"w3x.rendersim.RenderImage#nextKey", "w3x.rendersim.RenderUbersplat#nextKey", "w3x.ui.GameOptions#current",
			"mdx.MdxModel#reportedStreamConversion"));

	private static final Set<String> PROCESS_ALLOWED = new HashSet<>(Arrays.asList(
			// Blizzard.j as the lobby wrote it in Lua; a text that is only read.
			"core.parsers.lua.LuaMapScript#writtenBlizzard",
			"core.util.PerfStats#simThreadSeen",
			// The map site list asks no faster than a set gap and reads the site's robots.txt once per run.
			"core.launcher.EpicWar#lastRequest", "core.launcher.EpicWar#robotsChecked",
			// Process-wide caches bounded by their key space or their size: the build info, the CASC mounts and parsed
			// aliases, the data folder listings (one per data folder), the shared field names and values of object data
			// (cleared past a size).
			"core.BuildInfo#current", "core.datasources.CascDataSource$Mount#MOUNTS",
			"core.datasources.CascDataSource$Mount#extractFolderCleared", "core.datasources.CascDataSource#PARSED_ALIASES",
			"core.datasources.FolderDataSource#INDEXES",
			// Where the lists of large data folders are kept, set from the files of the app, and the age a folder must have to be kept.
			"core.datasources.FolderIndexStore#directory", "core.datasources.FolderSignature#settleMillis",
			"core.datasources.FolderSignature#OPENED_FILES",
			// The hash of the path looked up last, a pure function of that path, used only for the very same string.
			"core.datasources.CascDataSource#lastQuery", "core.datasources.FolderDataSource#lastKeyHash",
			// Parse trees of interface files, kept while memory allows and checked against the file's bytes.
			"core.parsers.fdf.DataSourceFDFParserBuilder#PARSED", "core.units.HashedGameObject#SHARED_KEYS",
			"core.units.HashedGameObject#SHARED_VALUES", "core.units.HashedGameObject#SHARED_SINGLE_LISTS",
			"core.units.HashedGameObject#SHARED_LISTS",
			// what the last game made of the tables' files, known by their content; a game has a copy of its own
			"core.util.KeptBetweenGames#things",
			// The text tables of the interface, shared by equal files while memory allows.
			"core.util.WorldEditStrings#LOADED",
			// The locks between programs that this one holds.
			"core.util.ProgramLock#HELD",
			// State of the graphics device, the render thread and the platform, set up when a GL context or an activity
			// starts; scratch of the render thread; the open resource scopes of the screens.
			"core.GammaOverlay#frame", "core.GammaOverlay#shader", "core.GammaOverlay#shaderFailed",
			"core.GammaOverlay#context", "core.GammaOverlay#generation",
			"core.viewer5.ModelLoadFault#PARTS", "core.viewer5.ModelLoadFault#BUILD_PARTS", "core.viewer5.ModelLoadFault#FAILED", "core.viewer5.RenderScaler#currentTarget", "core.util.FrameLimiter#maxFps", "core.util.FrameLimiter#deadline", "core.util.DisplayRateHint$Holder#installed",
			"core.util.GraphicsContext#generation", "core.util.UiLinearAlpha#LINEAR", "core.util.UiLinearAlpha#IDLE", "core.util.HiddenFiles#PREFIXES", "core.parsers.fdf.DynamicFontGeneratorHolder#POOL",
			"core.parsers.fdf.FontGeneratorHolder#LIVE", "core.parsers.fdf.GlyphFallbackFont#ANDROID_FONTS",
			"core.parsers.fdf.GlyphFallbackFont#files", "core.parsers.fdf.GlyphFallbackFont#OPENED",
			"core.parsers.fdf.GlyphFallbackFont#MISSING", "core.parsers.fdf.frames.StringFrame#shapeRenderer",
			"core.parsers.fdf.frames.FadingSpriteBatch#SAMPLER_NAMES",
			"core.viewer5.gl.Extensions#angleInstancedArrays", "core.viewer5.gl.Extensions#dynamicShadowExtension",
			"core.viewer5.gl.Extensions#wireframeExtension", "core.viewer5.gl.Extensions#audio", "core.viewer5.FogSettings#SCENE_FIELDS", "core.viewer5.SoundLoops#PLACED", "core.viewer5.SoundLoops#nextId", "core.viewer5.PositionalLoop#clock",
			"core.viewer5.gl.Extensions#GL_LINE", "core.viewer5.gl.Extensions#GL_FILL", "core.WarsmashGdxGame#VAO",
			"core.WarsmashPreviewApplication#VAO", "core.viewer5.Node#previousWorldHeap",
			"core.util.SessionResources#OPEN",
			// The scene update's worker threads, started by the render thread's first scene update, and what updating
			// an instance took on that thread lately; no game's state.
			"core.viewer5.SceneUpdateWorkers#configured", "core.viewer5.SceneUpdateWorkers#instance",
			"core.viewer5.SceneUpdateWorkers#nanosPerInstance",
			"core.viewer5.SceneUpdateWorkers#frameId", "core.viewer5.SceneUpdateWorkers#frameAverage", "core.viewer5.SceneUpdateWorkers#targetSeconds", "core.viewer5.SceneUpdateWorkers#knownCap", "core.viewer5.SceneUpdateWorkers#knownWidth", "core.viewer5.SceneUpdateWorkers#knownHeight", "core.viewer5.SceneUpdateWorkers#refreshReadAt", "core.viewer5.SceneUpdateWorkers#workersOn", "core.viewer5.SceneUpdateWorkers#holdUntil", "core.viewer5.SceneUpdateWorkers#holdNanos", "core.viewer5.SceneUpdateWorkers#lastSwitchOff", "core.viewer5.SceneUpdateWorkers#failedSwitchOffs",
			// Constant tables of the BC7 texture format.
			"core.viewer5.handlers.blp.Bc7Decoder#PARTITIONS_2", "core.viewer5.handlers.blp.Bc7Decoder#PARTITIONS_3", "core.viewer5.handlers.blp.Bc7Decoder#ANCHOR_2", "core.viewer5.handlers.blp.Bc7Decoder#ANCHOR_3_A",
			"core.viewer5.handlers.blp.Bc7Decoder#ANCHOR_3_B", "core.viewer5.handlers.blp.Bc7Decoder#WEIGHTS_2", "core.viewer5.handlers.blp.Bc7Decoder#WEIGHTS_3", "core.viewer5.handlers.blp.Bc7Decoder#WEIGHTS_4",
			"core.viewer5.handlers.blp.Bc7Decoder#SUBSETS", "core.viewer5.handlers.blp.Bc7Decoder#PARTITION_BITS", "core.viewer5.handlers.blp.Bc7Decoder#ROTATION_BITS", "core.viewer5.handlers.blp.Bc7Decoder#COLOR_BITS",
			"core.viewer5.handlers.blp.Bc7Decoder#ALPHA_BITS", "core.viewer5.handlers.blp.Bc7Decoder#ENDPOINT_PBITS", "core.viewer5.handlers.blp.Bc7Decoder#SHARED_PBITS", "core.viewer5.handlers.blp.Bc7Decoder#INDEX_BITS",
			"core.viewer5.handlers.blp.Bc7Decoder#ALPHA_INDEX_BITS",
			// Touch input of the one screen and the player's finger; owned by the input code, not by a game.
			"core.input.touch.OnscreenKeyboard#coveredHeightPixels",
			"core.input.touch.OnscreenKeyboard#physicalKeyboard", "core.input.touch.OnscreenKeyboard#textFieldFocused",
			"core.input.touch.OnscreenKeyboard#textFieldFocusListener",
			"core.input.touch.ScreenEdges#current",
			"core.input.touch.TouchInputRouter#installed",
			"core.input.touch.TouchInputRouter#interceptor", "core.input.touch.TouchHudLayout#installed",
			"core.input.touch.VirtualCursor#active", "core.input.touch.VirtualCursor#x", "core.input.touch.VirtualCursor#y",
			"core.input.touch.VirtualCursor#fingerInput", "core.input.touch.VirtualCursor#mouseOver",
			"core.input.touch.VirtualCursor#mouseX", "core.input.touch.VirtualCursor#mouseY", "core.input.touch.VirtualCursor#touchDevice", "core.input.touch.VirtualCursor#mouseCaptured",
			"core.input.touch.CapturedMouse#samples", "core.input.touch.CapturedMouse#active", "core.input.touch.CapturedMouse#activeChanged",
			"core.input.touch.CapturedMouse#x", "core.input.touch.CapturedMouse#y", "core.input.touch.CapturedMouse#buttons", "core.input.touch.CapturedMouse#ignored", "core.input.touch.CapturedMouse#sensitivity", "core.input.touch.CapturedMouse#invertX", "core.input.touch.CapturedMouse#invertY", "core.input.touch.CapturedMouse#SENSITIVITY_FACTORS",
			"core.input.touch.VirtualModifiers#shift",
			// The one LAN session of the process (it belongs to the player, not to a game), and the test program's
			// view of it.
			"core.lan.LanSessions#current", "core.lan.LanSessions#network", "core.lan.LanSessions#rejoinStore", "core.lan.LanProperties#applied",
			"core.lan.LanHeadless#active", "core.lan.LanHeadless#desyncDone",
			// Where the launcher's words come from, one for the process.
			"core.launcher.LauncherText#source", "core.launcher.LauncherText#languages",
			"core.launcher.LauncherText#BY_LANGUAGE", "core.launcher.WordsLanguage#KEYS",
			// The launcher's language setting and the fixed list of languages it offers, one for the process.
			"core.launcher.LauncherLanguage#LANGUAGES", "core.launcher.LauncherLanguage#FOLDERS",
			"core.launcher.LauncherLanguage#current", "core.launcher.LauncherLanguage#dataLanguage",
			// The glue strings the launcher words itself, a fixed list.
			"core.launcher.GlueText#OWN_KEYS", "core.launcher.MatchLog#COLUMNS", "core.launcher.MatchLog#KNOWN",
			// The fixed order of the achievement categories' races, one for the process.
			"core.launcher.ProfileLogic#RACE_SERIES",
			// The fixed lines of the control scheme tips.
			"core.launcher.ControlTips#MOUSE", "core.launcher.ControlTips#TOUCH",
			// The classic portraits' wire names, read from the skin's fixed item list once.
			"core.launcher.lan.LanPortraitId#classicKeys", "core.launcher.lan.LanPortraitId#classicIndexes",
			// Fixed classic/Reforged portrait pairs for LAN, built once.
			"core.launcher.lan.LanPortraitTable#PAIRS", "core.launcher.lan.LanPortraitTable#CLASSIC_FOR_REFORGED",
			"core.launcher.lan.LanPortraitTable#REFORGED_FOR_CLASSIC",
			"core.launcher.lan.LanPortraitTable#REFORGED_TO_CLASSIC",
			"core.launcher.lan.LanPortraitTable#CLASSIC_TO_REFORGED",
			// The write rates the import's time estimate is made from, fixed tables.
			"core.launcher.GameImport#PHONE_RATE", "core.launcher.GameImport#DESKTOP_RATE",
			// The launcher's log sink, and what its data folder check remembers of the folder.
			"core.launcher.LauncherLog#sink", "core.launcher.MapScriptCalls#LIBRARIES", "core.launcher.MapScriptCalls#MAP_SCRIPTS", "core.launcher.MapScriptCalls#KEYWORDS", "core.launcher.MapScriptCalls#cachedFor", "core.launcher.MapScriptCalls#cached", "core.launcher.DataFolderCheck#DESCRIPTIONS",
			// Whether the player closed the prompt of an unknown update version in this session.
			"core.launcher.UpdateCheck#unknownDismissed",
			// The platform's folder chooser, installed once at start.
			"core.launcher.CustomFolderChooser$Holder#installed",
			// The debug view of paths of a test build: its switches, and the processor field its reader looks at.
			"core.util.DebugPaths#available", "core.util.DebugPaths#on", "core.util.DebugPaths#dump",
			// Where the platform keeps the render scale the launcher and the game's Options menu share.
			"core.launcher.RenderScaleStore$Holder#installed",
			// Where the platform keeps the layout of the touch buttons, which the game's Options menu edits.
			"core.launcher.TouchHudLayoutStore$Holder#installed",
			// Where the platform keeps the custom game list that the launcher and the engine's menu share.
			"core.launcher.MapListCache#shared", "core.launcher.MapListCache#UNPACKED_FILES",
			// Where the platform keeps the player's Save and Replay; set once at start, not a game's state.
			"core.launcher.StorageRoot#root",
			// The player's earlier CustomKeys file, read while the copy to the player's folder has not been made.
			"core.launcher.CustomKeys#earlier",
			// The application's own copy of the keys, written like the one in the player's folder.
			"core.launcher.CustomKeys#twin",
			// The custom campaign (.w3n) played: its files lie under the maps, as the game data do.
			"core.parsers.w3x.War3Campaign#active",
			"core.launcher.DataFolderCheck#READABILITY",
			// What the launcher kept of its walks of the game data folder; set from the files of the app, not a game's state.
			"core.launcher.DataFolderCheck#FILE_COUNTS", "core.launcher.FolderCheckCache#SNAPSHOTS",
			"core.launcher.FolderCheckCache#file", "core.launcher.FolderCheckCache#loaded",
			"core.launcher.HotkeyCatalog#BUILD_COMMANDS",
			// The GL memory accounting of a diagnostic switch; counts the platform GL objects, not a game's state.
			"core.util.GlMemory#ON", "core.util.GlMemory#OWNERS", "core.util.GlMemory#unit", "core.util.GlMemory#vao", "core.util.GlMemory#renderbuffer", "core.util.GlMemory#textureBytes", "core.util.GlMemory#bufferBytes", "core.util.GlMemory#renderbufferBytes", "core.util.GlMemory#unknownFormats",
			// The input latency probe of a diagnostic switch; times one order of this machine's player.
			"core.util.InputLatencyProbe#ENABLED", "core.util.InputLatencyProbe#watchId", "core.util.InputLatencyProbe#state", "core.util.InputLatencyProbe#eventNanos", "core.util.InputLatencyProbe#lastInputNanos", "core.util.InputLatencyProbe#submitNanos", "core.util.InputLatencyProbe#drainNanos", "core.util.InputLatencyProbe#applyNanos", "core.util.InputLatencyProbe#reactNanos", "core.util.InputLatencyProbe#haveBase", "core.util.InputLatencyProbe#movedBefore", "core.util.InputLatencyProbe#baseX", "core.util.InputLatencyProbe#baseY", "core.util.InputLatencyProbe#baseFacing",
			// Counters of the performance report; only counted when the switch is set, and not a game's state.
			"core.util.PerfStats#ENABLED", "core.util.PerfStats#WINDOW_HISTOGRAM", "core.util.PerfStats#RUN_HISTOGRAM", "core.util.PerfStats#firstFrame", "core.util.PerfStats#frameLoads", "core.util.PerfStats#frameLoadNanos", "core.util.PerfStats#frameTextureNanos", "core.util.PerfStats#slowestLoadNanos", "core.util.PerfStats#slowestLoad", "core.util.PerfStats#checkedLocalFile", "core.util.PerfStats#TOTALS", "core.viewer5.gl.DrawState#tracking", "core.viewer5.gl.DrawState#passes", "core.viewer5.gl.DrawState#blend", "core.viewer5.gl.DrawState#cullFace", "core.viewer5.gl.DrawState#depthTest", "core.viewer5.gl.DrawState#depthMask", "core.viewer5.gl.DrawState#blendSrc", "core.viewer5.gl.DrawState#blendDst", "core.viewer5.gl.DrawState#mismatches", "core.viewer5.gl.DrawState#verified", "core.viewer5.gl.DrawState#textures", "core.viewer5.gl.DrawState#verifyTextures", "core.viewer5.gl.DrawState#unitGl", "core.viewer5.gl.DrawState#activeUnit", "core.viewer5.gl.DrawState#wantedUnit", "core.viewer5.gl.DrawState#arrayBuffer", "core.viewer5.gl.DrawState#elementBuffer", "core.viewer5.gl.DrawState#attributeSource", "core.viewer5.gl.DrawState#attributeProgram", "core.viewer5.gl.DrawState#attributeVariant",
			"core.util.PerfStats#STEP_TOTALS", "core.util.PerfStats#textureBytes", "core.util.PerfStats#evictedTextures", "core.util.PerfStats#evictedModels", "core.util.PerfStats#FRAME_SECTIONS", "core.util.PerfStats#WORST_SECTIONS",
			"core.util.PerfStats#stepStart", "core.util.PerfStats#loadStartNanos", "core.util.PerfStats#frameStart", "core.util.PerfStats#sectionStart",
			"core.util.PerfStats#lastLoadingFrame", "core.util.PerfStats#worstLoadingFrame", "core.util.PerfStats#loadingFrames", "core.util.PerfStats#slowLoadingFrames", "core.units.DataTable#ACCUMULATED_LIST_FIELDS", "core.parsers.facefx.FaceFxLibrary#GAME_ANIMSETS", "core.viewer5.gl.ShaderFailure#LIMITS", "core.viewer5.gl.ShaderFailure#LIMIT_NAMES",
			"core.util.PerfStats#SITES", "core.util.PerfStats#nextSlowTimerReport", "core.util.PerfStats#frames", "core.util.PerfStats#frameTotal", "core.util.PerfStats#worstFrame",
			"core.util.PerfStats#reportStart", "core.util.PerfStats#simulationSteps", "core.util.PerfStats#pathJobs",
			"core.util.PerfStats#pathIterations", "core.util.PerfStats#pathDiscarded",
			"core.util.PerfStats#pathDiscardedIterations", "core.util.PerfStats#pathDiscardedNanos", "core.util.PerfStats#interfaceDraws",
			"core.util.PerfStats#finish", "core.util.PerfStats#drawCalls", "core.util.PerfStats#frameDrawCalls",
			"core.util.PerfStats#drawCallsWorst", "core.util.PerfStats#lastRenderEnd", "core.util.PerfStats#frameBegun",
			"core.util.PerfStats#simCpuStart", "core.util.PerfStats#simCpuFrame", "core.util.PerfStats#simCpuTotal",
			"core.util.PerfStats#simGapTotal", "core.util.PerfStats#cpuStart", "core.util.PerfStats#cpuTotal",
			"core.util.PerfStats#gcCountAtFrame", "core.util.PerfStats#gcBlockingAtFrame",
			"core.util.PerfStats#frameGcCount", "core.util.PerfStats#frameGcBlockingNanos",
			"core.util.PerfStats#gcCountAtReport", "core.util.PerfStats#gcTimeAtReport",
			"core.util.PerfStats#gcBlockingAtReport", "core.util.PerfStats#allocatedAtReport",
			"core.util.PerfStats#cpuMethod", "core.util.PerfStats#cpuTarget", "core.util.PerfStats#statMethod",
			"core.util.PerfStats#probedRuntime",
			// The engine's settings, read from the ini of the data source the menu and the launcher use (see
			// gameDataConstantsAreNotReadInGame).
			"core.util.WarsmashConstants#MAX_PLAYERS", "core.util.WarsmashConstants#GAME_VERSION",
			"core.util.WarsmashConstants#MODEL_DETAIL_PARTICLE_FACTOR", "core.util.WarsmashConstants#CATCH_CURSOR",
			"core.util.WarsmashConstants#MODEL_DETAIL_FIRE_POINTS",
			"core.util.WarsmashConstants#FULL_SCREEN_MENU_BACKDROP",
			"core.util.WarsmashConstants#FIX_FLAT_FILES_TILESET_LOADING", "core.util.WarsmashConstants#ENABLE_MUSIC",
			"core.util.WarsmashConstants#LOAD_UNITS_FROM_WORLDEDIT_DATA",
			"core.util.WarsmashConstants#CRASH_ON_INCOMPATIBLE_132_FEATURES", "core.util.WarsmashConstants#INPUT_HOTKEY_MODE",
			"core.util.WarsmashConstants#PARSE_REIGN_OF_CHAOS_BETA_MODELS_INSTEAD",
			"core.util.WarsmashConstants#USE_NINE_ITEM_INVENTORY", "core.util.WarsmashConstants#RACE_MANAGER",
			"core.util.WarsmashConstants#DEFAULT_JASS_FILE_LIST", "core.util.WarsmashConstants#JASS_FILE_LIST",
			"core.util.WarsmashConstants#ABILITY_COMPATIBILITY",
			// The GL thread's texture upload buffer, reused for every upload; it holds no game's state.
			"core.util.UploadStaging#kept", "core.util.UploadStaging#oversized",
			// Tables, arrays and sets filled once when the class loads and never written again (object data field lists,
			// launcher menus and names, skin art, anchor priorities, decoder tables, lookup maps).
			// the names of an archive's own files, which it does not list, filled once from constants
			"core.datasources.MpqDataSource#LISTS",
			"core.datasources.AssetPathFallback#GRAPHICS_PACKAGES", "core.datasources.AssetPathFallback#FORMATS", "core.datasources.GameLanguage#NAMES", "core.datasources.GameLanguage#skinLanguage", "core.datasources.GameLanguage#gameLanguage", "core.datasources.GameLanguage#languageTold", "core.datasources.GameLanguage#wordsLanguage", "core.datasources.GameLanguage#dataLanguage", "core.util.ImageUtils#PREFETCHED", "core.util.OffHeapBlock#LIVE", "core.util.ImageUtils#prefetchExecutor", "core.util.ImageUtils#recordedTextures", "core.util.ImageUtils#recordingThread", "core.datasources.GraphicsSettings#TEXTURE_SIZES",
			"core.datasources.GraphicsSettings#RENDER_SCALES", "core.datasources.GraphicsSettings#SHARPENING_LEVELS", "core.launcher.LauncherOptions#SHARPENING_NAMES", "core.datasources.GraphicsSettings#deviceMemoryMb", "core.datasources.GraphicsSettings#SOFTWARE_RENDERERS", "core.launcher.LauncherOptions#RENDER_SCALES",
			"core.launcher.LauncherOptions#FRAME_CAPS", "core.launcher.LauncherOptions#FRAME_CAP_NAMES",
			"core.datasources.LayeredDataSource#OTHER_PICTURES", "core.launcher.CampaignResult#ROWS",
			"core.launcher.CustomGame#SLOT_TYPES", "core.launcher.CustomGame#RACES", "core.launcher.CustomGame#OPTION_NAMES",
			"core.launcher.CustomGame#OPTION_SHOWN", "core.launcher.CustomGame#COLOR_NAMES",
			"core.launcher.CustomGame#PLAYER_COLORS", "core.launcher.CustomKeys#GRID",
			"core.launcher.DataPackage#SET_FOLDERS", "core.launcher.CustomContent#FOLDERS", "core.launcher.EngineSettings#OWN_SECTIONS",
			"core.launcher.EngineSettings#BACKUP_SECTIONS", "core.launcher.PlayerBackup#FILES", "core.launcher.PlayerBackup#LIST_FILES",
			"core.launcher.BackupSettings#CHOICES", "core.launcher.BackupSettings#DEVICE_CHOICES",
			"core.launcher.HotkeyCatalog#HALLS", "core.launcher.HotkeyCatalog#RACE_NAMES", "core.launcher.HotkeyCatalog#BASE",
			"core.launcher.LauncherKeys#DIFFICULTIES", "core.launcher.LauncherKeys#CAMPAIGN_MAPS",
			"core.launcher.Profiles#FIELDS", "core.launcher.Profiles#CHOSEN", "core.launcher.ProfileStorage#FOLDERS", "core.launcher.DataContentCheck#SCRIPTS", "core.launcher.DataContentCheck#REQUIRED",
			"core.launcher.LauncherOptions#ALL", "core.launcher.LauncherOptions#GRAPHICS_SETS",
			"core.launcher.LauncherOptions#TEXTURE_SIZES",
			"core.launcher.SkinArt#RACE_SYMBOLS", "core.launcher.SkinArt#SCENES", "core.launcher.CampaignChoice#FORSAKEN_SCENES",
			"core.launcher.SkinArt#STRING_FILES", "core.launcher.SkinArt#RACE_FILES", "core.launcher.SkinArt#CLASSIC_RACE_BUTTONS", "core.launcher.SkinArt#CLASSIC_BADGES", "core.launcher.SkinArt#CLASSIC_PORTRAIT_RACES",
			"core.launcher.SkinArt#CLASSIC_PORTRAITS", "core.launcher.SkinArt#EDGE_PLACES",
			"core.launcher.PlayerIcons#ALL", "core.launcher.PlayerIcons#ROWS", "core.launcher.PlayerIcons#FIRST_WINS", "core.launcher.PlayerIcons#EXPANSION_WINS", "core.launcher.PlayerIcons#RACE_KEYS",
			"core.launcher.ResultMotion#EASE",
			// The numbers of a doodad whose version has none; never written.
			"core.parsers.w3x.doo.Doodad#NONE",
			// The words of Lua that JASS names may not be, and the places a map's scripts are looked for; never written.
			"core.parsers.lua.JassToLuaTranspiler#LUA_WORDS", "core.parsers.lua.LuaEnvironment#SLEEPING_NATIVES",
			"core.parsers.lua.LuaEnvironment#CODE_ONLY_DURING_CALL", "core.parsers.lua.LuaEnvironment#CODE_OWNERSHIP",
			"core.parsers.lua.LuaEnvironment#REMOVING_NATIVES",
			"core.parsers.lua.LuaMapScript#MAP_SCRIPTS", "core.parsers.lua.LuaMapScript#JASS_MAP_SCRIPTS",
			"core.parsers.lua.LuaMapScript#COMMON", "core.parsers.lua.LuaMapScript#COMMON_AI",
			"core.parsers.lua.LuaMapScript#BLIZZARD", "core.parsers.w3x.LeftOutFiles#MAP_FILES",
			"core.parsers.fdf.frames.AbstractRenderableFrame#LEFT_ANCHOR_PRIORITY",
			"core.parsers.fdf.frames.AbstractRenderableFrame#RIGHT_ANCHOR_PRIORITY",
			"core.parsers.fdf.frames.AbstractRenderableFrame#CENTER_HORIZ_ANCHOR_PRIORITY",
			"core.parsers.fdf.frames.AbstractRenderableFrame#CENTER_VERT_ANCHOR_PRIORITY",
			"core.parsers.fdf.frames.AbstractRenderableFrame#TOP_ANCHOR_PRIORITY",
			"core.parsers.fdf.frames.AbstractRenderableFrame#BOTTOM_ANCHOR_PRIORITY", "core.StartupLoadingView#CHANNEL",
			"core.StartupLoadingView#GLASS", "core.units.custom.War3ObjectDataChangeset#UNIT_ID_SET",
			"core.units.custom.War3ObjectDataChangeset#ABILITY_ID_SET",
			"core.units.manager.MutableObjectData#CATEGORY_FIELDS",
			"core.units.manager.MutableObjectData#FIELD_SETTINGS_FIELDS", "core.units.StandardObjectData#CLASSIC_QUALITIES",
			"core.units.StandardObjectData#CLASSIC_FALLBACK_QUALITIES", "core.units.StandardObjectData#GRAPHICS_FIELDS",
			"core.units.StandardObjectData#UNIT_TEXT_FILES", "core.units.StandardObjectData#ITEM_TEXT_FILES", "core.units.StandardObjectData#ABILITY_TEXT_FILES", "core.units.StandardObjectData#UPGRADE_TEXT_FILES",
			"core.util.DataSourceFileHandle#SOUND_EXTENSIONS", "core.util.RenderMathUtils#EMPTY_FLOAT_ARRAY",
			"core.util.RenderMathUtils#FLOAT_VEC3_ZERO", "core.util.RenderMathUtils#FLOAT_QUAT_DEFAULT",
			"core.util.RenderMathUtils#FLOAT_VEC3_ONE", "core.viewer5.handlers.blp.JpegDecoder#ZIGZAG", "core.viewer5.handlers.blp.Etc2Encoder#COLOR_MODIFIERS", "core.viewer5.handlers.blp.Etc2Encoder#ALPHA_MODIFIERS", "core.viewer5.handlers.blp.Etc2Encoder$Nearest#INDEX", "core.viewer5.handlers.blp.Etc2Encoder$Nearest#SQUARED", "core.viewer5.handlers.blp.Etc2Encoder$Multipliers#OF", "core.viewer5.handlers.blp.Etc2Encoder$Classes#OF", "core.viewer5.handlers.blp.Etc2Encoder$Quantized#FIVE", "core.viewer5.handlers.blp.Etc2Encoder$Quantized#FOUR", "core.viewer5.handlers.blp.Etc2Encoder#SUBS", "core.viewer5.handlers.blp.TextureTranscoder#folder", "core.viewer5.handlers.blp.TextureTranscoder#folderTried",
			"core.viewer5.handlers.blp.JpegDecoder#IDCT_WAVES", "core.WarsmashGdxMenuScreen#STARTUP_STEP_WEIGHTS",
			"hive.lang.Hex#HEX_DIGITS", "hive.lang.Hex#CHAR_VALUES", "hive.rms.parsers.mdlx.AnimationMap#ID_TO_TAG",
			// Empty arrays shared by the path nodes of the game data; never written.
			"hive.blizzard.casc.vfs.PathNode#EMPTY_FRAGMENT", "hive.blizzard.casc.vfs.PathNode#NO_FRAGMENTS"));

	@Test
	void gameStateIsNotStatic() throws Exception {
		final List<String> found = new ArrayList<>();
		scan(CSimulation.class, "com.etheller.warsmash.viewer5.handlers.w3x.simulation", "simulation", found);
		scan(Jass2.class, "com.etheller.warsmash.parsers.jass", "jass", found);
		scan(GlobalScope.class, "com.etheller.interpreter", "interpreter", found);
		scan(CScriptDialog.class, "com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog", "dialog", found);
		scan(SavedGame.class, "com.etheller.warsmash.viewer5.handlers.w3x.save", "save", found);
		scan(Movies.class, "com.etheller.warsmash.movie", "movie", found);
		scanClass(WarsmashConstants.class, "constants", found);
		final List<String> unexpected = new ArrayList<>();
		for (final String field : found) {
			if (!ALLOWED.contains(field)) {
				unexpected.add(field);
			}
		}
		assertEquals(Collections.emptyList(), unexpected);
		final List<String> stale = new ArrayList<>(ALLOWED);
		stale.removeAll(found);
		assertEquals(Collections.emptyList(), stale, "allowed but no longer found: remove from the list");
		assertTrue(found.size() > 10, "the class folders were not found: " + found);
	}

	/**
	 * The render side keeps what belongs to one viewer in that viewer. What is left static is reviewed here, by
	 * group: GL and process state of the graphics device, scratch objects of the single render thread, caches keyed
	 * by their content, and tables filled once. A new mutable static there has to be argued for in this list.
	 */
	@Test
	void renderStateIsReviewed() throws Exception {
		final List<String> found = new ArrayList<>();
		final List<String> covered = Arrays.asList("com.etheller.warsmash.viewer5.handlers.w3x.simulation.",
				"com.etheller.warsmash.viewer5.handlers.w3x.save.",
				"com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.");
		scan(War3MapViewer.class, "com.etheller.warsmash.viewer5.handlers.w3x", "w3x", covered, found);
		scan(MdxHandler.class, "com.etheller.warsmash.viewer5.handlers.mdx", "mdx", Collections.emptyList(), found);
		final List<String> unexpected = new ArrayList<>();
		for (final String field : found) {
			if (!RENDER_ALLOWED.contains(field)) {
				unexpected.add(field);
			}
		}
		assertEquals(Collections.emptyList(), unexpected);
		final List<String> stale = new ArrayList<>(RENDER_ALLOWED);
		stale.removeAll(found);
		assertEquals(Collections.emptyList(), stale, "allowed but no longer found: remove from the list");
		assertTrue(found.size() > 5, "the class folders were not found: " + found);
	}

	/**
	 * Everything else of the engine (data sources, object data, launcher, utilities, graphics device, model parsers)
	 * is process-wide by nature: it is read by the menu, the launcher and every game in turn. What is static there is
	 * reviewed by group: caches bounded by their key space or their size, state of the graphics device and the
	 * platform, the player's settings, and tables filled once. Nothing in it may hold a game, a simulation or a map.
	 */
	@Test
	void processStateIsReviewed() throws Exception {
		final List<String> found = new ArrayList<>();
		final List<String> covered = Arrays.asList("com.etheller.warsmash.viewer5.handlers.w3x.",
				"com.etheller.warsmash.viewer5.handlers.mdx.", "com.etheller.warsmash.parsers.jass.",
				"com.etheller.warsmash.movie.");
		scan(WarsmashConstants.class, "com.etheller.warsmash", "core", covered, found);
		scan(AnimationMap.class, "com.hiveworkshop", "hive", Collections.emptyList(), found);
		final List<String> unexpected = new ArrayList<>();
		for (final String field : found) {
			if (!PROCESS_ALLOWED.contains(field)) {
				unexpected.add(field);
			}
		}
		assertEquals(Collections.emptyList(), unexpected);
		final List<String> stale = new ArrayList<>(PROCESS_ALLOWED);
		stale.removeAll(found);
		assertEquals(Collections.emptyList(), stale, "allowed but no longer found: remove from the list");
		assertTrue(found.size() > 20, "the class folders were not found: " + found);
	}

	/**
	 * The launcher and the menus keep changing the static selection in WarsmashConstants (another data source, the
	 * version switch) while a game runs, so the game reads its own GameDataConstants copy. Only the menu, launcher
	 * and launch code listed here may read the statics of those constants.
	 */
	@Test
	void gameDataConstantsAreNotReadInGame() throws IOException {
		final Pattern moved = Pattern.compile("WarsmashConstants\\.(MAX_PLAYERS|ABILITY_COMPATIBILITY|"
				+ "FIX_FLAT_FILES_TILESET_LOADING|ENABLE_MUSIC|LOAD_UNITS_FROM_WORLDEDIT_DATA|INPUT_HOTKEY_MODE|"
				+ "USE_NINE_ITEM_INVENTORY|CATCH_CURSOR|GAME_VERSION|RACE_MANAGER)\\b");
		Path source = Paths.get("src");
		if (!Files.isDirectory(source.resolve("com"))) {
			source = Paths.get("core", "src");
		}
		final List<String> found = new ArrayList<>();
		try (Stream<Path> files = Files.walk(source)) {
			for (final Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
				final String name = file.getFileName().toString();
				for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
					final String trimmed = line.trim();
					if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
						continue;
					}
					if (moved.matcher(line).find() && !found.contains(name)) {
						found.add(name);
					}
				}
			}
		}
		Collections.sort(found);
		final List<String> unexpected = new ArrayList<>(found);
		unexpected.removeAll(STATIC_SELECTION_READERS);
		assertEquals(Collections.emptyList(), unexpected, "read the game's own GameDataConstants instead");
		final List<String> stale = new ArrayList<>(STATIC_SELECTION_READERS);
		stale.removeAll(found);
		assertEquals(Collections.emptyList(), stale, "listed but no longer reading the statics: remove from the list");
	}

	private static void scanClass(final Class<?> type, final String shortName, final List<String> found) {
		for (final Field field : type.getDeclaredFields()) {
			if (isGameState(type, field)) {
				found.add(shortName + "#" + field.getName());
			}
		}
	}

	private static void scan(final Class<?> anchor, final String packageName, final String shortName,
			final List<String> found) throws IOException, URISyntaxException {
		scan(anchor, packageName, shortName, Collections.emptyList(), found);
	}

	private static void scan(final Class<?> anchor, final String packageName, final String shortName,
			final List<String> excludedPackages, final List<String> found) throws IOException, URISyntaxException {
		final Path location = Paths.get(anchor.getProtectionDomain().getCodeSource().getLocation().toURI());
		if (Files.isDirectory(location)) {
			scan(anchor, location, packageName, shortName, excludedPackages, found);
			return;
		}
		try (FileSystem jar = FileSystems.newFileSystem(location, (ClassLoader) null)) {
			scan(anchor, jar.getPath("/"), packageName, shortName, excludedPackages, found);
		}
	}

	private static void scan(final Class<?> anchor, final Path root, final String packageName,
			final String shortName, final List<String> excludedPackages, final List<String> found)
			throws IOException {
		final Path folder = root.resolve(packageName.replace('.', '/'));
		try (Stream<Path> files = Files.walk(folder)) {
			files.filter(file -> file.toString().endsWith(".class")).forEach(file -> {
				final String relative = root.relativize(file).toString().replace('\\', '/');
				final String className = relative.substring(0, relative.length() - ".class".length()).replace('/',
						'.');
				for (final String excluded : excludedPackages) {
					if (className.startsWith(excluded)) {
						return;
					}
				}
				final Class<?> type;
				final Field[] fields;
				try {
					type = Class.forName(className, false, anchor.getClassLoader());
					fields = type.getDeclaredFields();
				}
				catch (final ClassNotFoundException | LinkageError e) {
					// Needs a library the tests do not have (graphics, Android); nothing of a game's state.
					return;
				}
				for (final Field field : fields) {
					if (isGameState(type, field)) {
						found.add(shortName + className.substring(packageName.length()) + "#" + field.getName());
					}
				}
			});
		}
	}

	private static boolean isGameState(final Class<?> type, final Field field) {
		final int modifiers = field.getModifiers();
		if (!Modifier.isStatic(modifiers) || field.isSynthetic()) {
			return false;
		}
		if (type.isEnum() && field.getName().equals("VALUES") && field.getType().isArray()) {
			// values() copied once; never written.
			return false;
		}
		if (!Modifier.isFinal(modifiers)) {
			return true;
		}
		return Collection.class.isAssignableFrom(field.getType()) || Map.class.isAssignableFrom(field.getType())
				|| field.getType().isArray();
	}
}
