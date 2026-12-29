package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.ScriptIconChange;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptSwitches;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.SavedCamera;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandButtonEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.ScriptMinimapIcon;

/**
 * What the player sees of a saved game that is not in the simulation: where the camera is and what is selected.
 */
public final class SavedInterfaceState {
	public float cameraX;
	public float cameraY;
	public int[] selectedUnitHandleIds;
	public int[][] controlGroupHandleIds;
	public boolean userControlEnabled;
	public java.util.List<com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog> timerDialogs;
	public java.util.List<com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog> scriptDialogs;
	public float[] cameraFields;
	@SavedDefault("true")
	public boolean userUIEnabled = true;
	/** False while ShowInterface(false) keeps the game interface away, as in cinematic mode; true in older saves. */
	@SavedDefault("true")
	public boolean interfaceShown = true;
	public boolean cinematicPanelsHidden;
	public boolean subtitlesForced;
	/** The cinematic filter, see CineFilter.capture; null in saves from before it was kept. */
	public float[] cineFilter;
	public String cineFilterTexture;
	/** Bits of the selection switches scripts turned off (MeleeUI.SELECTION_*); none in a game that never did. */
	public int selectionOff;
	@SavedDefault("true")
	public boolean allyFilterButtonEnabled = true;
	@SavedDefault("true")
	public boolean creepFilterButtonEnabled = true;
	/** SetCreepCampFilterState; null when no script chose, and in saves from before it was kept. */
	public Boolean creepCampsByScript;
	public String dayNightTerrainModel;
	public String dayNightUnitModel;
	public String skyModel;
	public int fogStyle;
	public float[] fogColor;
	public float fogDensity;
	/** False in saves from before the density was kept per world unit; they hold it per 1000 units. */
	public boolean fogDensityPerUnit;
	public float fogStart;
	public float fogEnd;
	/** 0 in saves from before the rest of the fog was kept; the fog then keeps what the map set. */
	public float fogMaxOpacity;
	public float fogHeightMin;
	public float fogHeightMax;
	public boolean fogDrawOverSky;
	public float[] waterColor;
	/** The values of SetHDWaterParamsEx; null when no script set them, and in saves from before they were kept. */
	public int[] hdWater;
	public float[] cameraBounds;
	public String mapMusic;
	public boolean mapMusicRandom;
	public int mapMusicIndex;
	public String playingMusic;
	/** SetMusicVolume, 0 to 127; full in saves from before it was kept. */
	@SavedDefault("127")
	public int musicVolume = 127;
	/** Whether a script stopped the music, which ResumeMusic starts again. */
	public boolean musicStopped;
	public int allyColorFilterState;
	public boolean restartMissionDisabled;
	public String altMinimapIcon;
	/** By {@code CSoundVolumeGroup} ordinal; null in saves from before it was kept, meaning every group at 1. */
	public float[] volumeGroupScales;
	/** The ground's blight and what the viewer had seen of it, a bit per corner; null in saves from before they were kept. */
	public byte[] blightGround;
	public byte[] blightSeen;
	/** The scene SetCinematicScene put up (speaker, text, portrait), with how long it had run; absent in older saves. */
	public boolean sceneActive;
	public int sceneUnitId;
	/** CPlayerColor ordinal, -1 for none. */
	@SavedDefault("-1")
	public int sceneColor = -1;
	public String sceneSpeaker;
	public String sceneText;
	public float sceneDuration;
	public float sceneVoiceover;
	public float sceneElapsed;
	/** EnableOcclusion, EnableWorldFogBoundary and SetWaterDeforms; on in saves from before they were kept. */
	@SavedDefault("true")
	public boolean occlusion = true;
	@SavedDefault("true")
	public boolean worldFogBoundary = true;
	@SavedDefault("true")
	public boolean waterDeforms = true;
	/** The camera with what moves it; null in saves from before it was kept, which hold only its place and fields. */
	public SavedCamera camera;
	/** Null in saves from before they were kept: every switch as a game starts. */
	public ScriptSwitches scriptSwitches;
	public boolean cursorDisabled;
	public boolean selectionDisabled;
	public boolean selectionCirclesHidden;
	public boolean targetIndicatorHidden;
	public boolean terrainHidden;
	public boolean skyBoxHidden;
	public boolean musicHeldOnFocusLost;
	public String minimapTerrainTexture;
	public List<CommandButtonEffect> commandButtonEffects;
	/** Null in saves from before they were kept. */
	public List<ScriptIconChange> iconChanges;
	public List<ScriptMinimapIcon> minimapIcons;
	public String portraitLight;
	public CLeaderboard leaderboard;
	/** The shown board of a script whose minimize button the player pressed; null where every board is as its script set it. */
	public CMultiboard switchedMultiboard;
	public SavedMusicPlace musicPlace;
	/** SetMaxCheckpointSaves, -1 for no limit, and the checkpoint saves it counts, oldest first, by a script's names for them. */
	@SavedDefault("-1")
	public int maxCheckpointSaves = -1;
	public String[] checkpointSaves;
	/** NewSoundEnvironment and SetCinematicAudio. */
	public String soundEnvironment;
	public boolean cinematicAudio;
	/** The texts on the screen, oldest first, and where a script has put them. */
	public List<SavedMessage> messages;
	public float messageOffsetX;
	public float messageOffsetY;
	/** The deaths of heroes that are told next, and the error line; null for none. */
	public List<SavedMessage> heroDeaths;
	public SavedMessage errorMessage;
	/** The doodads and destructables whose look a script has changed. */
	public List<SavedLook> looks;
	/** The units that do more than stand; null in saves from before they were kept. */
	public List<SavedUnitLook> unitLooks;
	/** The buildings remembered in the fog; null in saves from before they were kept, which show none. */
	public List<SavedFogGhost> fogGhosts;
	/** The lines of the message log, oldest first; null in saves from before it was kept, which have the shown texts. */
	public String[] messageLog;
	/** The selected unit whose panel and card are shown; 0 for the first, as in saves from before it was kept. */
	public int selectionLeadHandleId;
	/** The Quests button flashes for something the player has not looked at yet. */
	public boolean questsButtonFlashing;
	/** The hero the player last chose in the Hero Arena scheme and the enemy it is kept on; 0 for none. */
	public int arenaHeroHandleId;
	public int arenaTargetHandleId;
	/** The quest the player last looked at in the quest log; null for the first. */
	public CQuest selectedQuest;
	/** The pings running on the minimap, oldest first; null in saves from before they were kept. */
	public List<SavedMinimapPing> minimapPings;
}
