package com.etheller.warsmash.viewer5.handlers.w3x.simulation.config;

import java.util.EnumMap;
import java.util.EnumSet;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreferences;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

public abstract class CBasePlayer implements CPlayerJass, CHandle {
	private final int id;
	private int handleId;
	private String name;
	private int team;
	private int startLocationIndex;
	private boolean startLocationAssigned;
	private int forcedStartLocationIndex = -1;
	private int color;
	private final CRacePreferences racePrefs;
	private final EnumSet<CAllianceType>[] alliances;
	private final EnumMap<CPlayerState, Integer>[] taxRates;
	private final EnumMap<CPlayerState, Integer> configPlayerStates;
	/** Whether the name is the one the game gives a neutral player in the language of the interface. */
	@SavedDefault("false")
	private boolean namedByGame;
	private boolean onScoreScreen;
	/** Whether a script took the player off the score screen. */
	private boolean offScoreScreen;
	private boolean raceSelectable;
	private CRacePreference raceSkin;
	private CMapControl mapControl = CMapControl.NONE;
	private Integer unknownController;
	private Integer unknownColor;
	private boolean mapComputer;
	private CPlayerSlotState slotState = CPlayerSlotState.EMPTY;
	private AIDifficulty aiDifficulty = null;
	private float handicap = 1.0f;

	public CBasePlayer(final CBasePlayer other) {
		this.id = other.id;
		this.name = other.name;
		this.namedByGame = other.namedByGame;
		this.team = other.team;
		this.startLocationIndex = other.startLocationIndex;
		this.startLocationAssigned = other.startLocationAssigned;
		this.forcedStartLocationIndex = other.forcedStartLocationIndex;
		this.color = other.color;
		this.racePrefs = other.racePrefs;
		this.alliances = other.alliances;
		this.taxRates = other.taxRates;
		this.configPlayerStates = other.configPlayerStates;
		this.onScoreScreen = other.onScoreScreen;
		this.offScoreScreen = other.offScoreScreen;
		this.raceSelectable = other.raceSelectable;
		this.raceSkin = other.raceSkin;
		this.mapControl = other.mapControl;
		this.unknownController = other.unknownController;
		this.unknownColor = other.unknownColor;
		this.mapComputer = other.mapComputer;
		this.slotState = other.slotState;
		this.aiDifficulty = other.aiDifficulty;
		this.handicap = other.handicap;
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	public CBasePlayer(final int id, final int maxPlayers) {
		this.id = id;
		this.color = id;
		// A slot the map information does not list reads as "Player N" in the original.
		this.name = numberedName();
		this.alliances = new EnumSet[maxPlayers];
		this.taxRates = new EnumMap[maxPlayers];
		this.racePrefs = new CRacePreferences();
		this.configPlayerStates = new EnumMap<>(CPlayerState.class);
		for (int i = 0; i < this.alliances.length; i++) {
			if (i == id) {
				// player is fully allied with self
				this.alliances[i] = EnumSet.complementOf(
						EnumSet.of(CAllianceType.RESCUABLE, CAllianceType.SHARED_VISION_FORCED));
			}
			else {
				this.alliances[i] = EnumSet.noneOf(CAllianceType.class);
			}
			this.taxRates[i] = new EnumMap<>(CPlayerState.class);
		}
	}

	@Override
	public int getId() {
		return this.id;
	}

	@Override
	public void setName(final String name) {
		this.name = name;
		this.namedByGame = false;
	}

	/** The name the interface shows for a neutral player; scripts do not get it. */
	public void setNameOfGame(final String name) {
		this.name = name;
		this.namedByGame = true;
	}

	/** Measured on 1.29: scripts get "Player 25" to "Player 28" for the four neutral players. */
	@Override
	public String getScriptName() {
		return this.namedByGame ? numberedName() : this.name;
	}

	private String numberedName() {
		return "Player " + (this.id + 1);
	}

	@Override
	public String getName() {
		return this.name;
	}

	@Override
	public void setOnScoreScreen(final boolean onScoreScreen) {
		this.onScoreScreen = onScoreScreen;
		this.offScoreScreen = !onScoreScreen;
	}

	/** Whether the score screen lists the player if it played; it does unless a script said otherwise. */
	public boolean isOnScoreScreen() {
		// Saves from before this was read have every player's onScoreScreen false.
		return !this.offScoreScreen;
	}

	@Override
	public void setRaceSelectable(final boolean raceSelectable) {
		this.raceSelectable = raceSelectable;
	}

	/**
	 * The race whose interface skin this player sees; null (the user selectable preference) means the skin of the
	 * player's own race.
	 */
	@Override
	public void setRaceSkin(final CRacePreference raceSkin) {
		this.raceSkin = raceSkin;
	}

	public CRacePreference getRaceSkin() {
		return this.raceSkin;
	}

	@Override
	public void setTeam(final int team) {
		this.team = team;
	}

	@Override
	public int getTeam() {
		return this.team;
	}

	@Override
	public int getStartLocationIndex() {
		return this.startLocationIndex;
	}

	@Override
	public void setStartLocationIndex(final int startLocationIndex) {
		this.startLocationIndex = startLocationIndex;
		this.startLocationAssigned = true;
	}

	@Override
	public boolean isStartLocationAssigned() {
		return this.startLocationAssigned;
	}

	@Override
	public void setColor(final int color) {
		this.color = color;
	}

	@Override
	public int getColor() {
		return this.color;
	}

	public CRacePreferences getRacePreferences() {
		return this.racePrefs;
	}

	@Override
	public boolean isRacePrefSet(final CRacePreference racePref) {
		return this.racePrefs.contains(racePref);
	}

	@Override
	public void setRacePref(final CRacePreference racePref) {
		// TODO should this clear? there's a case to be made for keeping old value
		// perhaps
		this.racePrefs.clear();
		this.racePrefs.add(racePref);
	}

	@Override
	public void setAlliance(final int otherPlayerIndex, final CAllianceType allianceType, final boolean value) {
		final EnumSet<CAllianceType> alliancesWithOtherPlayer = this.alliances[otherPlayerIndex];
		if (value) {
			alliancesWithOtherPlayer.add(allianceType);
		}
		else {
			alliancesWithOtherPlayer.remove(allianceType);
		}
	}

	@Override
	public boolean hasAlliance(final int otherPlayerIndex, final CAllianceType allianceType) {
		final EnumSet<CAllianceType> alliancesWithOtherPlayer = this.alliances[otherPlayerIndex];
		return alliancesWithOtherPlayer.contains(allianceType);
	}

	@Override
	public void forceStartLocation(final int startLocIndex) {
		this.forcedStartLocationIndex = startLocIndex;
	}

	@Override
	public void setTaxRate(final int otherPlayerIndex, final CPlayerState whichResource, final int rate) {
		this.taxRates[otherPlayerIndex].put(whichResource, rate);
	}

	@Override
	public void setController(final CMapControl mapControl) {
		this.mapControl = mapControl;
		this.unknownController = null;
	}

	/**
	 * A controller value the engine has no constant for: scripts read it back (measured on 1.29), and the engine keeps
	 * treating the player as its last controller says.
	 */
	@Override
	public void setUnknownController(final int controller) {
		this.unknownController = controller;
	}

	/** A color the engine cannot draw: kept for the script only, the units keep their last color. Null for none. */
	@Override
	public void setUnknownColor(final Integer color) {
		this.unknownColor = color;
	}

	@Override
	public Integer getUnknownColor() {
		return this.unknownColor;
	}

	/** Null while the player has a controller the engine knows. */
	@Override
	public Integer getUnknownController() {
		return this.unknownController;
	}

	@Override
	public void setMapComputer(final boolean mapComputer) {
		this.mapComputer = mapComputer;
	}

	@Override
	public boolean isMapComputer() {
		return this.mapComputer;
	}

	@Override
	public boolean isRaceSelectable() {
		return this.raceSelectable;
	}

	@Override
	public CMapControl getController() {
		return this.mapControl;
	}

	@Override
	public CPlayerSlotState getSlotState() {
		return this.slotState;
	}

	@Override
	public void setSlotState(final CPlayerSlotState slotState) {
		this.slotState = slotState;
	}

	@Override
	public AIDifficulty getAIDifficulty() {
		return this.aiDifficulty;
	}

	@Override
	public void setAIDifficulty(final AIDifficulty aiDifficulty) {
		this.aiDifficulty = aiDifficulty;
	}

	@Override
	public int getTaxRate(final int otherPlayerIndex, final CPlayerState whichResource) {
		final Integer taxRate = this.taxRates[otherPlayerIndex].get(whichResource);
		if (taxRate == null) {
			return 0;
		}
		return taxRate;
	}

	/**
	 * Player states a map's config function sets; 1.29 carries all of them into the game.
	 */
	public void setConfigPlayerState(final CPlayerState whichPlayerState, final int value) {
		this.configPlayerStates.put(whichPlayerState, value);
	}

	public EnumMap<CPlayerState, Integer> getConfigPlayerStates() {
		return this.configPlayerStates;
	}

	public void setHandicap(final float handicap) {
		this.handicap = handicap;
	}

	public float getHandicap() {
		return this.handicap;
	}
}
