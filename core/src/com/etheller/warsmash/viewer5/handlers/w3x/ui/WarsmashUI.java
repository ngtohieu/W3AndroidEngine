package com.etheller.warsmash.viewer5.handlers.w3x.ui;


import com.badlogic.gdx.audio.Music;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.input.touch.PointKind;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

public interface WarsmashUI extends CommandErrorListener, WarsmashBaseUI {

	/** Once the frame is drawn, before it is shown: a screenshot the interface asked for is taken here. */
	default void afterFrame() {
	}

	/** The listener this machine's input goes through, or null when the game has none (a test). */
	default CPlayerUnitOrderListener getUnitOrderListener() {
		return null;
	}

	/** The unit under the pointer now, or null. */
	default CUnit getMouseFocusUnit() {
		return null;
	}

	/**
	 * A frame the game's own interface is made of, for BlzGetOriginFrame: the ORIGIN_FRAME_* type of Reforged and the
	 * index among those of its kind. Null when this interface has no such frame.
	 */
	default UIFrame getOriginFrame(final int originType, final int index) {
		return null;
	}

	/**
	 * A frame of the game's interface by the name the original game gives it (Multiboard, MultiboardListContainer,
	 * CommandButton_0 and the like), for BlzGetFrameByName when the script made no frame of that name. Null when this
	 * interface has no such frame.
	 */
	default UIFrame getNamedFrame(final String name) {
		return null;
	}

	/**
	 * Whether {@link #getNamedFrame} may find a frame by this name, now or later. False lets a script's lookup that found
	 * nothing be remembered; true when this interface cannot say.
	 */
	default boolean mayNameFrame(final String name) {
		return true;
	}

	/** Where the interface tells the script what the player does to its frames; null for none. */
	default void setFrameEventSink(final FrameEventSink sink) {
	}

	/** BlzFrameSetFocus: a text box takes the typed keys, or gives them back to the game. */
	default void setScriptFocus(final UIFrame frame, final boolean focus) {
	}

	CScriptDialog createScriptDialog(GlobalScope globalScope);

	void clearDialog(CScriptDialog dialog);

	void destroyDialog(CScriptDialog dialog);

	/** DialogDisplay: shows or hides the dialog; one shown now is the dialog shown last. */
	void displayScriptDialog(CScriptDialog dialog, boolean flag);

	/** DialogSetMessage. */
	void setScriptDialogTitle(CScriptDialog dialog, String text);

	CScriptDialogButton createScriptDialogButton(CScriptDialog dialog, String buttonText, char hotkeyInt);

	void quitMission();

	void endGame(boolean showScoreScreen);

	/** The local player pressed a dialog's quit button. */
	default void quitByButton(final boolean showScoreScreen) {
		endGame(showScoreScreen);
	}

	GameCameraManager getCameraManager();

	Music playMusic(String musicField, boolean random, int index);

	Music setMapMusic(String musicField, boolean random, int index);

	void playMapMusic();

	/** Music played once over the other, which goes on after it. */
	default void playThematicMusic(final String musicField, final int fromMSecs) {
	}

	default void endThematicMusic() {
	}

	Music playMusicEx(String musicField, boolean random, int index, int fromMSecs, int fadeInMSecs);

	void stopMusic(boolean fadeOut);

	void resumeMusic();

	void setMusicVolume(int volume);

	void setMusicPlayPosition(int millisecs);

	Scene getUiScene();

	CTimerDialog createTimerDialog(CTimer timer);

	void scriptSelectUnit(CUnit unit, boolean select);

	/** Runs what the simulation asked of the interface while it ran its step on its own thread. */
	default void runSimulationCalls() {
	}

	/** Whether calls the simulation thread made wait for {@link #runSimulationCalls}; any thread. */
	default boolean hasSimulationCalls() {
		return false;
	}

	void scriptClearSelection();

	boolean isOverClickableUi(int screenX, int screenY);

	boolean isOverSlider(int screenX, int screenY);

	boolean isOverInventorySlot(int screenX, int screenY);

	boolean isOverAutocastButton(int screenX, int screenY);

	boolean isOverAmountField(int screenX, int screenY);

	int inventorySlotAt(int screenX, int screenY);

	boolean isCarryingItem();

	void cancelCarriedItem();

	boolean isOverInterface(int screenX, int screenY);

	/** The button under the point, or null when there is none. */
	Object touchedButtonAt(int screenX, int screenY);

	boolean hasActiveCommand();

	boolean isPlacingBuilding();

	boolean screenToWorld(int screenX, int screenY, float[] out);

	void worldToScreen(float[] world, float[] out);

	void cancelPointerDrag();

	void endTouchHover();

	boolean skipCinematic();

	/** What lies under the screen point, for orders given by double tap. */
	PointKind pointKindAt(int screenX, int screenY);

	boolean hasOrderableSelection();

	/** The TapOrders role bits of the selection, 0 when it has no own unit that can move. */
	default int selectionRoles() {
		return 0;
	}

	default boolean isOwnOrderTargetAt(final int screenX, final int screenY) {
		return false;
	}

	default Object followTargetAt(final int screenX, final int screenY) {
		return null;
	}

	default boolean isWayGateAt(final int screenX, final int screenY) {
		return false;
	}

	/** Where a drag scrolls the camera at the edges: left, top, right, console top; false if it does not now. */
	default boolean touchScrollBounds(final float[] out) {
		return false;
	}

	default void touchScroll(final float right, final float up) {
	}

	default void touchStick(final float right, final float up, final boolean held) {
	}

	default boolean touchRing(final float[] out) {
		return false;
	}

	default boolean touchMinimapBox(final float[] out) {
		return false;
	}

	default boolean touchCameraAwayFromHero() {
		return false;
	}

	default void touchCenterOnHero() {
	}

	default int touchArenaSlotAt(final int screenX, final int screenY) {
		return -1;
	}

	default void touchShown(final float screenX, final float screenY, final float radius) {
	}

	default void touchArenaHold(final int slot) {
	}

	default void touchArenaTap(final int slot) {
	}

	default boolean touchArenaHud(final PointerEvent.Action action, final int pointerId, final float screenX,
			final float screenY, final long timeMillis) {
		return false;
	}

	default boolean touchItemPickup(final PointerEvent.Action action, final int pointerId, final float screenX,
			final float screenY) {
		return false;
	}

	default boolean touchSelectArenaHero() {
		return false;
	}

	default boolean touchClearSelection() {
		return false;
	}

	int touchOverlaySlotAt(int screenX, int screenY);

	void selectControlGroupSlot(int slot);

	void assignControlGroupSlot(int slot, boolean add);

	void dragControlGroupSlot(int slot, int screenX, int screenY, boolean drop);

	void removedUnit(CUnit whichUnit);

	/** ShowUnit(false): the unit leaves the selection, whatever it is doing. */
	void hiddenByScript(CUnit whichUnit);

	void removedItem(CItem whichItem);

	void displayTimedText(float x, float y, float duration, String message);

	void clearTextMessages();

	void showInterface(boolean show, float fadeDuration);

	/** A script shows the game's own frames again after BlzHideOriginFrames. */
	default void originFramesShown() {
	}

	void setCinematicScene(int portraitUnitId, CPlayerColor color, String speakerTitle, String text,
			float sceneDuration, float voiceoverDuration);

	/** A script started the sound file of a dialogue line, which the portrait of a scene may lip sync to. */
	default void dialogueSoundStarted(final String soundPath) {
	}

	void enableUserControl(boolean value);

	void enableUserUI(boolean enable);

	CineFilter getCineFilter();

	void endCinematicScene();

	void forceCinematicSubtitles(boolean value);

	void hideCinematicPanels(boolean hide);

	void flashQuestDialogButton();

	void forceQuestDialogUpdate();

	void pingMinimap(float x, float y, float duration);

	void pingMinimap(float x, float y, float duration, int red, int green, int blue, boolean extraEffects);

	void setLeaderboard(CLeaderboard leaderboard);

	/** Takes the leaderboard off the screen, unless another one is shown there. */
	void hideLeaderboard(CLeaderboard leaderboard);

	void removeTimerDialog(CTimerDialog dialog);

}
