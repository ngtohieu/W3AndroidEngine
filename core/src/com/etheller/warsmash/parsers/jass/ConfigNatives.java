package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.UnknownEnumHandle;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CPlayerAPI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.PlayerSlotLayout;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigStartLoc;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.RaceSkins;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CStartLocPrio;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CGameSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CGameType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDensity;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import java.util.function.Supplier;

import static com.etheller.warsmash.parsers.jass.CommonNatives.intArg;
import static com.etheller.warsmash.parsers.jass.CommonNatives.nullable;

/**
 * Natives of the map configuration phase (start locations, players, teams, game settings), shared by the configuration and the game environments.
 */
final class ConfigNatives {
	private static boolean isNeutralSlot(final CPlayerJass player) {
		return player.getId() >= (WarsmashConstants.MAX_PLAYERS - 4);
	}

	private ConfigNatives() {
	}

	/**
	 * The point of the start location a player was given: an unassigned player reads the first one, and a location
	 * the map does not have is 0.
	 */
	static float startLocationCoordinate(final War3MapConfig mapConfig, final CPlayerJass player, final boolean x) {
		if ((mapConfig == null) || (player == null)) {
			return 0;
		}
		int index = player.isStartLocationAssigned() ? player.getStartLocationIndex() : 0;
		if ((index < 0) || (index > 23)) {
			index = 0;
		}
		final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(index);
		if (startLoc == null) {
			return 0;
		}
		return x ? startLoc.getX() : startLoc.getY();
	}

	/** The start location a script defines: an index that is no player's writes the first one. */
	private static War3MapConfigStartLoc findStartLocToDefine(final War3MapConfig mapConfig, final int whichStartLoc) {
		if ((whichStartLoc < 0) || (whichStartLoc > 23)) {
			Log.warn("The script defines start location " + whichStartLoc + " (0 to 23 exist), start location 0 is used");
			return mapConfig.findStartLoc(0);
		}
		return mapConfig.findStartLoc(whichStartLoc);
	}

	/**
	 * Measured: the default difficulty is its own setting, until a script sets it the game's one. It is the player's,
	 * so a replay answers with the one the recording player had and sets none.
	 *
	 * @param viewer the running game's, or null in the lobby
	 */
	static void registerDefaultDifficulty(final JassProgram jassProgramVisitor, final War3MapConfig mapConfig,
			final HandleJassType gamedifficultyType, final War3MapViewer viewer) {
		jassProgramVisitor.getJassNativeManager().createNative("GetDefaultDifficulty",
				(arguments, globalScope, triggerScope) -> {
					final int own = CCampaignProgress.getDefaultDifficulty();
					final int stored = viewer == null ? own : viewer.replayedLocalInt(own);
					return new HandleJassValue(gamedifficultyType,
							((stored >= 0) && (stored < CMapDifficulty.VALUES.length)) ? CMapDifficulty.VALUES[stored]
									: mapConfig.getGameDifficulty());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetDefaultDifficulty",
				(arguments, globalScope, triggerScope) -> {
					final CMapDifficulty difficulty = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if ((difficulty != null) && ((viewer == null) || !viewer.isReplayPlayback())) {
						CCampaignProgress.setDefaultDifficulty(difficulty.ordinal());
					}
					return null;
				});
	}

	static void register(final JassProgram jassProgramVisitor, final War3MapConfig mapConfig,
			final HandleJassType startlocprioType, final HandleJassType gametypeType,
			final HandleJassType placementType, final HandleJassType gamespeedType,
			final HandleJassType gamedifficultyType, final HandleJassType mapdensityType,
			final HandleJassType locationType, final HandleJassType playerType, final HandleJassType playercolorType,
			final HandleJassType mapcontrolType, final HandleJassType playerslotstateType, final CPlayerAPI playerAPI,
			final Supplier<HandleIdAllocator> handleIds, final GameUI mapStrings) {
		jassProgramVisitor.getJassNativeManager().createNative("SetMapName", (arguments, globalScope, triggerScope) -> {
			final String name = mapStrings
					.getDisplayedTrigStr(nullable(arguments, 0, StringJassValueVisitor.getInstance()));
			mapConfig.setMapName(name);
			return null;
		});
		jassProgramVisitor.getJassNativeManager().createNative("SetMapDescription",
				(arguments, globalScope, triggerScope) -> {
					final String name = mapStrings
							.getDisplayedTrigStr(nullable(arguments, 0, StringJassValueVisitor.getInstance()));
					mapConfig.setMapDescription(name);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTeams", (arguments, globalScope, triggerScope) -> {
			final Integer teamCount = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
			mapConfig.setTeamCount(teamCount);
			return null;
		});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayers", (arguments, globalScope, triggerScope) -> {
			final Integer playerCount = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
			mapConfig.setPlayerCount(playerCount);
			return null;
		});
		jassProgramVisitor.getJassNativeManager().createNative("DefineStartLocation",
				(arguments, globalScope, triggerScope) -> {
					final Integer whichStartLoc = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final Double x = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final Double y = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final War3MapConfigStartLoc startLoc = findStartLocToDefine(mapConfig, whichStartLoc);
					if (startLoc != null) {
						startLoc.setX(x.floatValue());
						startLoc.setY(y.floatValue());
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("DefineStartLocationLoc",
				(arguments, globalScope, triggerScope) -> {
					final Integer whichStartLoc = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final AbilityPointTarget whichLocation = arguments.get(1)
							.visit(ObjectJassValueVisitor.<AbilityPointTarget>getInstance());
					if (whichLocation == null) {
						return null;
					}
					final War3MapConfigStartLoc startLoc = findStartLocToDefine(mapConfig, whichStartLoc);
					if (startLoc != null) {
						startLoc.setX(whichLocation.x);
						startLoc.setY(whichLocation.y);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetStartLocPrioCount",
				(arguments, globalScope, triggerScope) -> {
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(intArg(arguments, 0));
					if (startLoc != null) {
						startLoc.setStartLocPrioCount(intArg(arguments, 1));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetStartLocPrio",
				(arguments, globalScope, triggerScope) -> {
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(intArg(arguments, 0));
					if (startLoc != null) {
						startLoc.setStartLocPrio(intArg(arguments, 1), intArg(arguments, 2),
								nullable(arguments, 3, ObjectJassValueVisitor.<CStartLocPrio>getInstance()));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetStartLocPrioSlot",
				(arguments, globalScope, triggerScope) -> {
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(intArg(arguments, 0));
					return IntegerJassValue.of(startLoc == null ? 0 : startLoc.getStartLocPrioSlot(intArg(arguments, 1)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetStartLocPrio",
				(arguments, globalScope, triggerScope) -> {
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(intArg(arguments, 0));
					return new HandleJassValue(startlocprioType,
							startLoc == null ? null : startLoc.getStartLocPrio(intArg(arguments, 1)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetEnemyStartLocPrioCount",
				(arguments, globalScope, triggerScope) -> {
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(intArg(arguments, 0));
					if (startLoc != null) {
						startLoc.setEnemyStartLocPrioCount(intArg(arguments, 1));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetEnemyStartLocPrio",
				(arguments, globalScope, triggerScope) -> {
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(intArg(arguments, 0));
					if (startLoc != null) {
						startLoc.setEnemyStartLocPrio(intArg(arguments, 1), intArg(arguments, 2),
								nullable(arguments, 3, ObjectJassValueVisitor.<CStartLocPrio>getInstance()));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetGameTypeSupported",
				(arguments, globalScope, triggerScope) -> {
					final CHandle gameType = arguments.get(0).visit(ObjectJassValueVisitor.<CHandle>getInstance());
					final Boolean value = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (gameType != null) {
						mapConfig.setGameTypeBitsSupported(gameType.getHandleId(), value);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetMapFlag", (arguments, globalScope, triggerScope) -> {
			final CMapFlag mapFlag = arguments.get(0).visit(ObjectJassValueVisitor.<CMapFlag>getInstance());
			final Boolean value = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
			mapConfig.setMapFlag(mapFlag, value);
			return null;
		});
		jassProgramVisitor.getJassNativeManager().createNative("SetGamePlacement",
				(arguments, globalScope, triggerScope) -> {
					final CMapPlacement placement = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CMapPlacement>getInstance());
					mapConfig.setPlacement(placement);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetGameSpeed",
				(arguments, globalScope, triggerScope) -> {
					final CGameSpeed gameSpeed = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CGameSpeed>getInstance());
					mapConfig.setGameSpeed(gameSpeed);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetGameDifficulty",
				(arguments, globalScope, triggerScope) -> {
					final CMapDifficulty gameDifficulty = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CMapDifficulty>getInstance());
					mapConfig.setGameDifficulty(gameDifficulty);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetResourceDensity",
				(arguments, globalScope, triggerScope) -> {
					final CMapDensity resourceDensity = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CMapDensity>getInstance());
					mapConfig.setResourceDensity(resourceDensity);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetCreatureDensity",
				(arguments, globalScope, triggerScope) -> {
					final CMapDensity creatureDensity = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CMapDensity>getInstance());
					mapConfig.setCreatureDensity(creatureDensity);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetTeams", (arguments, globalScope, triggerScope) -> {
			return IntegerJassValue.of(mapConfig.getTeamCount());
		});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayers", (arguments, globalScope, triggerScope) -> {
			return IntegerJassValue.of(mapConfig.getPlayerCount());
		});
		jassProgramVisitor.getJassNativeManager().createNative("IsGameTypeSupported",
				(arguments, globalScope, triggerScope) -> {
					final CHandle gameType = arguments.get(0).visit(ObjectJassValueVisitor.<CHandle>getInstance());
					// Game types are bits; 1.29 answers true for a mixed value (99) holding a supported bit.
					return BooleanJassValue.of((gameType != null)
							&& mapConfig.isAnyGameTypeBitSupported(gameType.getHandleId()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetGameTypeSelected",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(gametypeType, mapConfig.getGameTypeSelected());
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsMapFlagSet",
				(arguments, globalScope, triggerScope) -> {
					final CMapFlag mapFlag = arguments.get(0).visit(ObjectJassValueVisitor.<CMapFlag>getInstance());
					return BooleanJassValue.of(mapConfig.isMapFlagSet(mapFlag));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetGamePlacement",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(placementType, mapConfig.getPlacement());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetGameSpeed",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(gamespeedType, mapConfig.getGameSpeed());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetGameDifficulty",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(gamedifficultyType, mapConfig.getGameDifficulty());
				});
		registerDefaultDifficulty(jassProgramVisitor, mapConfig, gamedifficultyType, null);
		jassProgramVisitor.getJassNativeManager().createNative("GetResourceDensity",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(mapdensityType, mapConfig.getResourceDensity());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetCreatureDensity",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(mapdensityType, mapConfig.getCreatureDensity());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetStartLocationX",
				(arguments, globalScope, triggerScope) -> {
					final Integer whichStartLoc = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(whichStartLoc);
					return RealJassValue.of(startLoc == null ? 0 : startLoc.getX());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetStartLocationY",
				(arguments, globalScope, triggerScope) -> {
					final Integer whichStartLoc = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(whichStartLoc);
					return RealJassValue.of(startLoc == null ? 0 : startLoc.getY());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetStartLocationLoc",
				(arguments, globalScope, triggerScope) -> {
					final Integer whichStartLoc = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final War3MapConfigStartLoc startLoc = mapConfig.findStartLoc(whichStartLoc);
					if (startLoc == null) {
						return new HandleJassValue(locationType, null);
					}
					return new HandleJassValue(locationType,
							new LocationJass(startLoc.getX(), startLoc.getY(), handleIds.get().createHandleId()));
				});
		// PlayerAPI: with a null player the setters do nothing and the getters read what 1.29 reads.

		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerTeam",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Integer whichTeam = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (player != null) {
						player.setTeam(whichTeam);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerStartLocation",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Integer startLocIndex = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (player != null) {
						player.setStartLocationIndex(startLocIndex);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ForcePlayerStartLocation",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Integer startLocIndex = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (player != null) {
						player.forceStartLocation(startLocIndex);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerColor",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Object playerColor = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if (player != null) {
						if (playerColor instanceof CPlayerColor) {
							player.setUnknownColor(null);
							playerAPI.setColor(player, (CPlayerColor) playerColor);
						}
						else if (playerColor instanceof UnknownEnumHandle) {
							final int colorId = ((UnknownEnumHandle) playerColor).getHandleId();
							player.setUnknownColor(colorId);
							// Measured on 1.29: a colour past the table draws as its index modulo the table size, and
							// a negative one leaves the player's colour as it was.
							if (colorId >= 0) {
								playerAPI.setColor(player, CPlayerColor.VALUES[colorId % CPlayerColor.VALUES.length]);
							}
						}
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerAlliance",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerJass otherPlayer = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CAllianceType whichAllianceSetting = arguments.get(2)
							.visit(ObjectJassValueVisitor.<CAllianceType>getInstance());
					final Boolean value = arguments.get(3).visit(BooleanJassValueVisitor.getInstance());
					// Measured (1.29): a null player on either side changes nothing, and neither does a player towards
					// himself (DotA unallies every player from himself; he stays his own ally). Only the rescuable and the
					// forced vision setting, which he does not start with, can be given to himself.
					if ((player != null) && (otherPlayer != null) && (whichAllianceSetting != null)
							&& ((player.getId() != otherPlayer.getId())
									|| (whichAllianceSetting == CAllianceType.RESCUABLE)
									|| (whichAllianceSetting == CAllianceType.SHARED_VISION_FORCED))) {
						player.setAlliance(otherPlayer.getId(), whichAllianceSetting, value);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerAlliance",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerJass otherPlayer = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CAllianceType whichAllianceSetting = arguments.get(2)
							.visit(ObjectJassValueVisitor.<CAllianceType>getInstance());
					// 1.29 reads false for a null player; a null other player crashes the game there.
					if ((player == null) || (otherPlayer == null) || (whichAllianceSetting == null)) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(player.hasAlliance(otherPlayer.getId(), whichAllianceSetting));
				});
		// Measured: a player is another's ally exactly when it is passive toward it, and its enemy otherwise; with a null
		// player on either side 1.29 reads both as false.
		jassProgramVisitor.getJassNativeManager().createNative("IsPlayerAlly",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerJass otherPlayer = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					if ((player == null) || (otherPlayer == null)) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(player.hasAlliance(otherPlayer.getId(), CAllianceType.PASSIVE));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsPlayerEnemy",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerJass otherPlayer = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					if ((player == null) || (otherPlayer == null)) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(!player.hasAlliance(otherPlayer.getId(), CAllianceType.PASSIVE));
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerTaxRate",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerJass otherPlayer = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerState whichResource = arguments.get(2)
							.visit(ObjectJassValueVisitor.<CPlayerState>getInstance());
					final int taxRate = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
					if ((player != null) && (otherPlayer != null) && (whichResource != null)) {
						player.setTaxRate(otherPlayer.getId(), whichResource, taxRate);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerRacePreference",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CRacePreference whichRacePreference = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CRacePreference>getInstance());
					if (player != null) {
						player.setRacePref(whichRacePreference);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerRaceSkin",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = nullable(arguments, 0, ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Object skin = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					if (player != null) {
						// The Forsaken is a skin without a race, so the race table has no preference for it.
						player.setRaceSkin(skin instanceof CHandle ? RaceSkins.skin(((CHandle) skin).getHandleId()) : null);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerRaceSelectable",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Boolean value = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (player != null) {
						player.setRaceSelectable(value);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerController",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Object controlValue = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					if ((player != null) && (controlValue instanceof UnknownEnumHandle)) {
						player.setUnknownController(((UnknownEnumHandle) controlValue).getHandleId());
					}
					else if (player != null) {
						final CMapControl controlType = (CMapControl) controlValue;
						player.setController(controlType);
						player.setMapComputer(controlType == CMapControl.COMPUTER);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerName",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final String name = mapStrings
							.getTrigStr(nullable(arguments, 1, StringJassValueVisitor.getInstance()));
					// Measured: a null name leaves the player's name as it was.
					if ((player != null) && (name != null)) {
						player.setName(name);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPlayerOnScoreScreen",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final Boolean value = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (player != null) {
						player.setOnScoreScreen(value);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerTeam",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					if (player == null) {
						return IntegerJassValue.ZERO;
					}
					// An empty slot is in no team (the neutral slots always read playing, so keep their own team).
					if (!isNeutralSlot(player) && (player.getSlotState() == CPlayerSlotState.EMPTY)) {
						return IntegerJassValue.of(-1);
					}
					return IntegerJassValue.of(player.getTeam());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerStartLocation",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					return IntegerJassValue.of(player == null ? 0 : (player.isStartLocationAssigned() ? player.getStartLocationIndex() : -1));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerStartLocationX",
				(arguments, globalScope, triggerScope) -> RealJassValue.of(startLocationCoordinate(mapConfig,
						arguments.get(0).visit(ObjectJassValueVisitor.<CPlayerJass>getInstance()), true)));
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerStartLocationY",
				(arguments, globalScope, triggerScope) -> RealJassValue.of(startLocationCoordinate(mapConfig,
						arguments.get(0).visit(ObjectJassValueVisitor.<CPlayerJass>getInstance()), false)));
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerColor",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					if ((player != null) && (player.getUnknownColor() != null)) {
						return playercolorType.getUnknownEnumValue(player.getUnknownColor());
					}
					// 1.29 reads color 0 (red) for a null player.
					return new HandleJassValue(playercolorType,
							CPlayerColor.getColorByIndex(player == null ? 0 : player.getColor()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerSelectable",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					return BooleanJassValue.of((player != null) && player.isRaceSelectable());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerController",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					// 1.29 reads MAP_CONTROL_NONE for a null player.
					if (player == null) {
						return new HandleJassValue(mapcontrolType, CMapControl.NONE);
					}
					// Measured: the four neutral slots read as playing creep slots.
					if (isNeutralSlot(player)) {
						return new HandleJassValue(mapcontrolType, CMapControl.CREEP);
					}
					if (player.getUnknownController() != null) {
						return mapcontrolType.getUnknownEnumValue(player.getUnknownController());
					}
					return new HandleJassValue(mapcontrolType, player.getController());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerSlotState",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					return new HandleJassValue(playerslotstateType, player == null ? CPlayerSlotState.EMPTY
							: isNeutralSlot(player) ? CPlayerSlotState.PLAYING : player.getSlotState());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerTaxRate",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerJass otherPlayer = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CPlayerState whichResource = arguments.get(2)
							.visit(ObjectJassValueVisitor.<CPlayerState>getInstance());
					if ((player == null) || (otherPlayer == null) || (whichResource == null)) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(player.getTaxRate(otherPlayer.getId(), whichResource));
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsPlayerRacePrefSet",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					final CRacePreference racePref = arguments.get(1)
							.visit(ObjectJassValueVisitor.<CRacePreference>getInstance());
					return BooleanJassValue.of((player != null) && player.isRacePrefSet(racePref));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerName",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass player = arguments.get(0)
							.visit(ObjectJassValueVisitor.<CPlayerJass>getInstance());
					if (player == null) {
						return JassType.STRING.getNullValue();
					}
					return new StringJassValue(player.getScriptName());
				});

		jassProgramVisitor.getJassNativeManager().createNative("Player", (arguments, globalScope, triggerScope) -> {
			final int playerNumber = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
			if ((playerNumber < 0) || (playerNumber >= WarsmashConstants.MAX_PLAYERS)) {
				return playerType.getNullValue();
			}
			final CBasePlayer player = playerAPI.getPlayer(mapConfig.toSlot(playerNumber));
			// As in 1.29, a player's handle is made when the script first asks for it.
			if (player.getHandleId() == 0) {
				player.setHandleId(handleIds.get().createHandleId());
			}
			return new HandleJassValue(playerType, player);
		});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerId",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass whichPlayer = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					return (whichPlayer == null) ? IntegerJassValue.of(0) : IntegerJassValue.of(mapConfig.toNumber(whichPlayer.getId()));
				});

		// A map saved for 12 players sees the neutrals at 12 to 15 and loops over 16 slots, see PlayerSlotLayout.
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerNeutralAggressive",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(mapConfig.toNumber(WarsmashConstants.MAX_PLAYERS - 4));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetBJPlayerNeutralVictim",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(mapConfig.toNumber(WarsmashConstants.MAX_PLAYERS - 3));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetBJPlayerNeutralExtra",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(mapConfig.toNumber(WarsmashConstants.MAX_PLAYERS - 2));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetPlayerNeutralPassive",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(mapConfig.toNumber(WarsmashConstants.MAX_PLAYERS - 1));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetBJMaxPlayers",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(PlayerSlotLayout.scriptPlayers(mapConfig.isLegacyPlayerSlots(),
							WarsmashConstants.MAX_PLAYERS));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetBJMaxPlayerSlots",
				(arguments, globalScope, triggerScope) -> {
					return IntegerJassValue.of(PlayerSlotLayout.scriptSlots(mapConfig.isLegacyPlayerSlots(),
							WarsmashConstants.MAX_PLAYERS));
				});
	}
}
