package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandButtonEffect;

/** The switches of the game interface a map script flips with the Reforged natives; local to this machine. */
public final class ScriptUiState {
	private volatile ScriptSwitches switches = new ScriptSwitches();
	private boolean cursorEnabled = true;
	private boolean selectionEnabled = true;
	private boolean selectionCircleEnabled = true;
	private boolean targetIndicatorEnabled = true;
	private boolean originFramesHidden;
	private boolean uiAutoPosition = true;
	private boolean terrainShown = true;
	private boolean skyBoxShown = true;
	private boolean clientActive = true;
	private boolean pauseThematicMusicOnFocusLost;
	private String minimapTerrainTexture;
	private final List<CommandButtonEffect> commandButtonEffects = new ArrayList<>();
	private int commandButtonEffectsVersion;
	private final CheckpointSaves checkpointSaves = new CheckpointSaves();
	private Runnable frameFlush;
	private Consumer<List<Object>> frameRegistrationRestore;
	private FrameSaver frameSaver;
	private UIFrame worldFrame;
	/** By what changed, so a text a script sets every second is kept once. */
	private final Map<Long, List<ScriptIconChange>> iconChanges = new LinkedHashMap<>();
	private Consumer<ScriptIconChange> iconChangeRestore;

	/** The Frame API's part in a saved game: its frames are written apart from the game and made before it is read. */
	public interface FrameSaver {
		/** Render thread, while the simulation waits. */
		byte[] capture();

		void restore(byte[] saved) throws IOException;

		/** The frame event registrations, in the order a loaded game has to take them. */
		List<Object> registrations();

		/** The number by which a save names a frame a script holds, or 0 for a frame no script has. */
		int idOf(UIFrame frame);

		/** Takes a frame that stands for one destroyed in the saved game. */
		void addGone(UIFrame frame);

		/** Whether a script held the frame when it was destroyed. */
		boolean isGone(UIFrame frame);

		UIFrame frameOf(int id);
	}

	public ScriptSwitches getSwitches() {
		return this.switches;
	}

	void capture(final SavedInterfaceState state) {
		state.scriptSwitches = this.switches;
		state.cursorDisabled = !this.cursorEnabled;
		state.selectionDisabled = !this.selectionEnabled;
		state.selectionCirclesHidden = !this.selectionCircleEnabled;
		state.targetIndicatorHidden = !this.targetIndicatorEnabled;
		state.terrainHidden = !this.terrainShown;
		state.skyBoxHidden = !this.skyBoxShown;
		state.musicHeldOnFocusLost = this.pauseThematicMusicOnFocusLost;
		state.minimapTerrainTexture = this.minimapTerrainTexture;
		state.commandButtonEffects = new ArrayList<>(this.commandButtonEffects);
		state.maxCheckpointSaves = this.checkpointSaves.getMax();
		state.checkpointSaves = this.checkpointSaves.captureNames();
		state.iconChanges = getIconChanges();
	}

	void restore(final SavedInterfaceState state) {
		if (state.scriptSwitches != null) {
			this.switches = state.scriptSwitches;
		}
		setCursorEnabled(!state.cursorDisabled);
		setSelectionEnabled(!state.selectionDisabled);
		setSelectionCircleEnabled(!state.selectionCirclesHidden);
		setTargetIndicatorEnabled(!state.targetIndicatorHidden);
		setTerrainShown(!state.terrainHidden);
		setSkyBoxShown(!state.skyBoxHidden);
		setPauseThematicMusicOnFocusLost(state.musicHeldOnFocusLost);
		setMinimapTerrainTexture(state.minimapTerrainTexture);
		if (state.checkpointSaves != null) {
			this.checkpointSaves.restore(state.maxCheckpointSaves, state.checkpointSaves);
		}
		if (state.commandButtonEffects != null) {
			for (final CommandButtonEffect effect : state.commandButtonEffects) {
				addCommandButtonEffect(effect);
			}
		}
		if ((state.iconChanges != null) && (this.iconChangeRestore != null)) {
			for (final ScriptIconChange change : state.iconChanges) {
				this.iconChangeRestore.accept(change);
			}
		}
	}

	/** Where a loaded game hands the texts, icons and button places its script had changed back to the natives. */
	public void setIconChangeRestore(final Consumer<ScriptIconChange> iconChangeRestore) {
		this.iconChangeRestore = iconChangeRestore;
	}

	/** On the thread of the scripts, while a save may be written on another. */
	public void addIconChange(final ScriptIconChange change) {
		synchronized (this.iconChanges) {
			final List<ScriptIconChange> ofSameId = this.iconChanges.computeIfAbsent(
					((long) change.what.ordinal() << 32) | (change.id & 0xFFFFFFFFL), key -> new ArrayList<>(1));
			for (int i = 0; i < ofSameId.size(); i++) {
				if (ofSameId.get(i).isOfSame(change)) {
					ofSameId.set(i, change);
					return;
				}
			}
			ofSameId.add(change);
		}
	}

	private List<ScriptIconChange> getIconChanges() {
		synchronized (this.iconChanges) {
			final List<ScriptIconChange> changes = new ArrayList<>();
			for (final List<ScriptIconChange> ofSameId : this.iconChanges.values()) {
				changes.addAll(ofSameId);
			}
			return changes;
		}
	}

	/** Called by the interface every frame, for the Frame API to lay out the frames a script changed. */
	public void setFrameFlush(final Runnable frameFlush) {
		SimThreadGuard.assertGl();
		this.frameFlush = frameFlush;
	}

	public void setFrameSaver(final FrameSaver frameSaver) {
		this.frameSaver = frameSaver;
	}

	/** Null in a game without the Frame API. */
	public FrameSaver getFrameSaver() {
		return this.frameSaver;
	}

	/** Where a loaded game hands the frame event registrations of its script back to the Frame API. */
	public void setFrameRegistrationRestore(final Consumer<List<Object>> frameRegistrationRestore) {
		this.frameRegistrationRestore = frameRegistrationRestore;
	}

	/** What a saved game keeps of the frame event registrations; null in a game without the Frame API. */
	public List<Object> captureFrameRegistrations() {
		return this.frameSaver == null ? null : this.frameSaver.registrations();
	}

	public void restoreFrameRegistrations(final List<Object> registrations) {
		if (this.frameRegistrationRestore != null) {
			this.frameRegistrationRestore.accept(registrations);
		}
	}

	public void flushFrames() {
		if (this.frameFlush != null) {
			this.frameFlush.run();
		}
	}

	/** The script's handle of the world frame, whose rectangle the 3D world follows once the game's own frames are hidden. */
	public UIFrame getWorldFrame() {
		return this.worldFrame;
	}

	public void setWorldFrame(final UIFrame worldFrame) {
		this.worldFrame = worldFrame;
	}

	public boolean isCursorEnabled() {
		return this.cursorEnabled;
	}

	public void setCursorEnabled(final boolean cursorEnabled) {
		SimThreadGuard.assertGl();
		this.cursorEnabled = cursorEnabled;
	}

	public boolean isSelectionEnabled() {
		return this.selectionEnabled;
	}

	public void setSelectionEnabled(final boolean selectionEnabled) {
		SimThreadGuard.assertGl();
		this.selectionEnabled = selectionEnabled;
	}

	public boolean isSelectionCircleEnabled() {
		return this.selectionCircleEnabled;
	}

	public void setSelectionCircleEnabled(final boolean selectionCircleEnabled) {
		SimThreadGuard.assertGl();
		this.selectionCircleEnabled = selectionCircleEnabled;
	}

	public boolean isTargetIndicatorEnabled() {
		return this.targetIndicatorEnabled;
	}

	public void setTargetIndicatorEnabled(final boolean targetIndicatorEnabled) {
		SimThreadGuard.assertGl();
		this.targetIndicatorEnabled = targetIndicatorEnabled;
	}

	public boolean isOriginFramesHidden() {
		return this.originFramesHidden;
	}

	public void setOriginFramesHidden(final boolean originFramesHidden) {
		SimThreadGuard.assertGl();
		this.originFramesHidden = originFramesHidden;
	}

	public boolean isUiAutoPosition() {
		return this.uiAutoPosition;
	}

	public void setUiAutoPosition(final boolean uiAutoPosition) {
		SimThreadGuard.assertGl();
		this.uiAutoPosition = uiAutoPosition;
	}

	public boolean isTerrainShown() {
		return this.terrainShown;
	}

	public void setTerrainShown(final boolean terrainShown) {
		SimThreadGuard.assertGl();
		this.terrainShown = terrainShown;
	}

	public boolean isSkyBoxShown() {
		return this.skyBoxShown;
	}

	public void setSkyBoxShown(final boolean skyBoxShown) {
		SimThreadGuard.assertGl();
		this.skyBoxShown = skyBoxShown;
	}

	/** Whether the window or app has the user's attention; the backend tells it on every focus change. */
	public boolean isClientActive() {
		return this.clientActive;
	}

	public void setClientActive(final boolean clientActive) {
		SimThreadGuard.assertGl();
		this.clientActive = clientActive;
	}

	public boolean isPauseThematicMusicOnFocusLost() {
		return this.pauseThematicMusicOnFocusLost;
	}

	public void setPauseThematicMusicOnFocusLost(final boolean pause) {
		SimThreadGuard.assertGl();
		this.pauseThematicMusicOnFocusLost = pause;
	}

	/** Whether the thematic music must stand still now: the map asked for it and the client has no focus. */
	public boolean isMusicHeldByFocus() {
		return this.pauseThematicMusicOnFocusLost && !this.clientActive;
	}

	/** The picture a script put in place of the minimap's terrain (BlzChangeMinimapTerrainTex), or null. */
	public String getMinimapTerrainTexture() {
		return this.minimapTerrainTexture;
	}

	public void setMinimapTerrainTexture(final String minimapTerrainTexture) {
		SimThreadGuard.assertGl();
		this.minimapTerrainTexture = minimapTerrainTexture;
	}

	public List<CommandButtonEffect> getCommandButtonEffects() {
		return Collections.unmodifiableList(this.commandButtonEffects);
	}

	public void addCommandButtonEffect(final CommandButtonEffect effect) {
		this.commandButtonEffects.add(effect);
		this.commandButtonEffectsVersion++;
	}

	public void removeCommandButtonEffect(final CommandButtonEffect effect) {
		if (this.commandButtonEffects.remove(effect)) {
			this.commandButtonEffectsVersion++;
		}
	}

	/** Changes with every effect added or destroyed, for the command card to be filled again. */
	public int getCommandButtonEffectsVersion() {
		return this.commandButtonEffectsVersion;
	}

	public CheckpointSaves getCheckpointSaves() {
		return this.checkpointSaves;
	}
}
