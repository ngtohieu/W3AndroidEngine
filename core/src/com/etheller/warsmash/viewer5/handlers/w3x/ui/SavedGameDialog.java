package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.SavedMaps;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.AbstractListItemProperty;
import com.etheller.warsmash.util.ListItemStringProperty;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

/**
 * The Save Game and Load Game dialogs: a list of the profile's saved games, a name to save under, and the overwrite
 * and delete questions. The game menu and the single player menu both open it.
 */
public final class SavedGameDialog {
	public interface Host {
		void focusOn(FocusableFrame frame);

		void saveGame(String name);

		void loadGame(String name);

		/** Whether the save can be loaded from here: in a game, a save of its map is also held against its scripts. */
		SavedGame.Loadability loadability(FileHandle file);

		/** Where the maps of the saves are looked for; the list closes it. */
		SavedMaps savedMaps();

		void closed();

		/** The names of the replays View Replay lists, the one the last game left first. */
		default List<String> replayNames() {
			return new ArrayList<>();
		}

		/** Why the replay cannot be played as it is, in words for the player, or null when it can. */
		default String replayProblem(final String name) {
			return null;
		}

		/** Whether a replay with a problem can still be tried, ignoring the recorded checksums. */
		default boolean replayTryable(final String name) {
			return false;
		}

		default void playReplay(final String name, final boolean forced) {
		}
	}

	/** What the list keeps with a tall keyboard: a row between its borders. */
	private static final float LEAST_LIST_HEIGHT = 0.04f;
	/** Two lines of the text's own size. */
	private static final float REASON_HEIGHT = 0.03f;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final SimpleFrame holder;
	private final UIFrame backdrop;
	private final Host host;
	private final UIFrame panel;
	private final UIFrame saveLoadContainer;
	private final UIFrame saveAndLoad;
	private final UIFrame loadOnly;
	private final UIFrame saveOnly;
	private final UIFrame overwriteContainer;
	private final UIFrame overwriteOnly;
	private final UIFrame deleteContainer;
	private final UIFrame deleteOnly;
	private final SimpleFrame fileListFrame;
	private final ListBoxFrame fileList;
	private final EditBoxFrame nameBox;
	private final GlueTextButtonFrame loadButton;
	private final GlueTextButtonFrame saveButton;
	private final GlueTextButtonFrame deleteButton;
	private final StringFrame overwriteMessage;
	private final StringFrame deleteMessage;
	private final List<ShortcutButton> loadButtons = new ArrayList<>();
	private final List<ShortcutButton> saveButtons = new ArrayList<>();
	private final List<ShortcutButton> overwriteButtons = new ArrayList<>();
	private final List<ShortcutButton> deleteButtons = new ArrayList<>();
	private List<ShortcutButton> activeButtons;
	private Runnable cancelAction;
	private Runnable enterAction;
	private boolean showing;
	private boolean selectionLoadable;
	private StringFrame reasonText;
	/** Why each save of the list cannot be loaded, in words for the player; not in it is one that can. */
	private final Map<String, String> loadProblems = new HashMap<>();
	private float keyboardLift;
	/** How much lower the list is than its file has it, which brings what stands under it up by as much. */
	private float listCut;
	/** The list and what stands under it on the save page, each as the window's file places it. */
	private List<Placed> cutPlaces;
	private boolean replayMode;
	private String armedReplay;
	private final Map<String, String> replayProblems = new HashMap<>();

	public SavedGameDialog(final GameUI rootFrame, final Viewport uiViewport, final SimpleFrame holder,
			final UIFrame backdrop, final Host host) {
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.holder = holder;
		this.backdrop = backdrop;
		this.host = host;
		this.panel = rootFrame.createFrame("EscMenuSaveGamePanel", holder, 0, 0);
		holder.add(this.panel);
		this.saveLoadContainer = rootFrame.getFrameByName("EscMenuSaveLoadContainer", 0);
		this.saveAndLoad = rootFrame.getFrameByName("SaveAndLoad", 0);
		this.loadOnly = rootFrame.getFrameByName("LoadOnly", 0);
		this.saveOnly = rootFrame.getFrameByName("SaveOnly", 0);
		this.overwriteContainer = rootFrame.getFrameByName("EscMenuOverwriteContainer", 0);
		this.overwriteOnly = rootFrame.getFrameByName("OverwriteOnly", 0);
		this.deleteContainer = rootFrame.getFrameByName("EscMenuDeleteContainer", 0);
		this.deleteOnly = rootFrame.getFrameByName("DeleteOnly", 0);
		this.overwriteMessage = (StringFrame) rootFrame.getFrameByName("OverwriteMessageText", 0);
		this.deleteMessage = (StringFrame) rootFrame.getFrameByName("DeleteMessageText", 0);
		this.nameBox = (EditBoxFrame) rootFrame.getFrameByName("SaveGameFileEditBox", 0);
		this.nameBox.setFilterAllowAny();
		this.nameBox.setOnChange(this::updateButtons);
		this.nameBox.setOnEnter(this::saveClicked);
		final StringFrame nameText = (StringFrame) rootFrame.getFrameByName("SaveGameFileEditBoxText", 0);
		final SimpleFrame fileListFrame = (SimpleFrame) rootFrame.getFrameByName("FileListFrame", 0);
		this.fileListFrame = fileListFrame;
		this.fileList = (ListBoxFrame) rootFrame.createFrameByType("LISTBOX", "ListBoxWar3", fileListFrame,
				"WITHCHILDREN", 0);
		this.fileList.setSetAllPoints(true);
		this.fileList.setFrameFont(nameText.getFrameFont());
		this.fileList.setSelectionListener((index, item) -> {
			if (this.replayMode) {
				final String problem = item == null ? null : this.replayProblems.get(item);
				this.armedReplay = null;
				this.selectionLoadable = (item != null) && ((problem == null) || this.host.replayTryable(item));
				showReason(replayLine(problem, this.selectionLoadable, false,
						rootFrame.getTemplates().getDecoratedString("REPLAY_CONFIRM")));
				updateButtons();
				return;
			}
			if ((item != null) && this.saveOnly.isVisible()) {
				this.nameBox.setText(item, rootFrame, uiViewport);
			}
			final String problem = (item != null) && this.loadOnly.isVisible() ? this.loadProblems.get(item) : null;
			this.selectionLoadable = (item != null) && this.loadOnly.isVisible() && (problem == null);
			showReason(problem == null ? "" : problem);
			updateButtons();
		});
		fileListFrame.add(this.fileList);
		// The load panel has the save panel's name box place free under the list; why a save cannot be loaded goes
		// there.
		this.reasonText = (StringFrame) rootFrame.createFrame("EscMenuSaveDialogTextTemplate", this.loadOnly, 0, 0);
		this.reasonText.addSetPoint(new SetPoint(FramePoint.TOPLEFT, fileListFrame, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(uiViewport, -0.006f)));
		this.reasonText.setWidth(fileListFrame.getAssignedWidth());
		this.reasonText.setHeight(GameUI.convertY(uiViewport, REASON_HEIGHT));
		if (this.loadOnly instanceof SimpleFrame) {
			((SimpleFrame) this.loadOnly).add(this.reasonText);
		}
		rootFrame.setText(this.reasonText, "");

		this.loadButton = button("LoadGameLoadButton", "KEY_LOAD_SHORTCUT", this.loadButtons, this::loadClicked);
		button("LoadGameCancelButton", "KEY_CANCEL_SHORTCUT", this.loadButtons, this::close);
		this.saveButton = button("SaveGameSaveButton", "KEY_SAVE_SHORTCUT", this.saveButtons, this::saveClicked);
		this.deleteButton = button("SaveGameDeleteButton", "KEY_DELETE_SHORTCUT", this.saveButtons,
				this::deleteClicked);
		button("SaveGameCancelButton", "KEY_CANCEL_SHORTCUT", this.saveButtons, this::close);
		button("OverwriteOverwriteButton", "KEY_OVERWRITE_SHORTCUT", this.overwriteButtons, () -> {
			final String name = enteredName();
			hide();
			host.saveGame(name);
		});
		button("OverwriteCancelButton", "KEY_CANCEL_SHORTCUT", this.overwriteButtons, this::showSave);
		button("DeleteDeleteButton", "KEY_DELETE_SHORTCUT", this.deleteButtons, () -> {
			CSaveStorage.savedGame(enteredName()).delete();
			showSave();
		});
		button("DeleteCancelButton", "KEY_CANCEL_SHORTCUT", this.deleteButtons, this::showSave);
		this.panel.setVisible(false);
	}

	private GlueTextButtonFrame button(final String frameName, final String shortcutKey,
			final List<ShortcutButton> group, final Runnable action) {
		final GlueTextButtonFrame button = (GlueTextButtonFrame) this.rootFrame.getFrameByName(frameName, 0);
		button.setOnClick(action);
		final int labelKey = MenuHotkey.of(button);
		group.add(new ShortcutButton(button, labelKey != Input.Keys.UNKNOWN ? labelKey : shortcutOf(shortcutKey),
				action));
		return button;
	}

	private int shortcutOf(final String key) {
		final String letter = this.rootFrame.getTemplates().getDecoratedString(key);
		// A missing string comes back as its own key, which is no shortcut.
		if ((letter == null) || letter.isEmpty() || letter.equals(key)) {
			return Input.Keys.UNKNOWN;
		}
		final int keycode = Input.Keys.valueOf(letter.substring(0, 1).toUpperCase(Locale.ROOT));
		return keycode < 0 ? Input.Keys.UNKNOWN : keycode;
	}

	public void showSave() {
		showFiles(false);
		this.saveOnly.setVisible(true);
		this.loadOnly.setVisible(false);
		this.activeButtons = this.saveButtons;
		this.cancelAction = this::close;
		this.enterAction = this::saveClicked;
		final String current = this.nameBox.getText();
		if ((current == null) || current.isEmpty()) {
			this.nameBox.setText(defaultName(), this.rootFrame, this.uiViewport);
		}
		updateButtons();
		this.host.focusOn(this.nameBox);
	}

	/** View Replay: the same list as Load Game, of the replays. */
	public void showReplays() {
		this.replayMode = true;
		this.armedReplay = null;
		this.replayProblems.clear();
		final List<AbstractListItemProperty> items = new ArrayList<>();
		for (final String name : this.host.replayNames()) {
			final String problem = this.host.replayProblem(name);
			if (problem != null) {
				this.replayProblems.put(name, problem);
			}
			items.add(new ListItemStringProperty(name, problem != null ? Color.GRAY : null));
		}
		this.fileList.setSelectedIndex(-1);
		this.fileList.setItems(items, this.rootFrame, this.uiViewport);
		this.rootFrame.setText(this.reasonText, "");
		showContainer(this.saveLoadContainer);
		this.saveAndLoad.setVisible(true);
		setLoadTexts("VIEW_REPLAY", "KEY_VIEW_REPLAY");
		this.saveOnly.setVisible(false);
		this.loadOnly.setVisible(true);
		this.activeButtons = this.loadButtons;
		this.cancelAction = this::close;
		this.enterAction = this::loadClicked;
		updateButtons();
		this.host.focusOn(null);
	}

	private void setLoadTexts(final String titleKey, final String buttonKey) {
		final StringFrame title = (StringFrame) this.rootFrame.getFrameByName("LoadGameTitleText", 0);
		if (title != null) {
			this.rootFrame.setText(title, this.rootFrame.getTemplates().getDecoratedString(titleKey));
		}
		final UIFrame text = this.loadButton.getButtonText();
		if (text instanceof StringFrame) {
			this.rootFrame.setText((StringFrame) text, this.rootFrame.getTemplates().getDecoratedString(buttonKey));
		}
	}

	public void showLoad() {
		if (this.replayMode) {
			this.replayMode = false;
			setLoadTexts("LOAD_GAME", "KEY_LOAD");
		}
		showFiles(true);
		this.saveOnly.setVisible(false);
		this.loadOnly.setVisible(true);
		this.activeButtons = this.loadButtons;
		this.cancelAction = this::close;
		this.enterAction = this::loadClicked;
		updateButtons();
		this.host.focusOn(null);
	}

	private void showFiles(final boolean forLoading) {
		final List<String> names = CSaveStorage.savedGameNames();
		this.loadProblems.clear();
		if (forLoading) {
			findLoadProblems(names);
		}
		final List<AbstractListItemProperty> items = new ArrayList<>();
		for (final String name : names) {
			items.add(new ListItemStringProperty(name, this.loadProblems.containsKey(name) ? Color.GRAY : null));
		}
		this.fileList.setSelectedIndex(-1);
		this.fileList.setItems(items, this.rootFrame, this.uiViewport);
		this.rootFrame.setText(this.reasonText, "");
		showContainer(this.saveLoadContainer);
		this.saveAndLoad.setVisible(true);
	}

	private void findLoadProblems(final List<String> names) {
		try (SavedMaps maps = this.host.savedMaps()) {
			for (final String name : names) {
				final FileHandle file = CSaveStorage.savedGame(name);
				final SavedGame.Loadability state = this.host.loadability(file);
				if (state != SavedGame.Loadability.LOADABLE) {
					this.loadProblems.put(name, reasonOf(state));
					continue;
				}
				final MapIssue issue = SavedGame.mapIssue(file, maps);
				if (issue != MapIssue.NONE) {
					this.loadProblems.put(name, "|CFFFF0000" + LauncherText.inGame(issue.message));
				}
			}
		}
	}

	private void showContainer(final UIFrame container) {
		this.showing = true;
		this.panel.setVisible(true);
		this.saveLoadContainer.setVisible(container == this.saveLoadContainer);
		this.overwriteContainer.setVisible(container == this.overwriteContainer);
		this.deleteContainer.setVisible(container == this.deleteContainer);
		this.saveAndLoad.setVisible(container == this.saveLoadContainer);
		this.overwriteOnly.setVisible(container == this.overwriteContainer);
		this.deleteOnly.setVisible(container == this.deleteContainer);
		cutList(0);
		fit(this.holder, this.backdrop, container, this.rootFrame, this.uiViewport);
	}

	static void fit(final SimpleFrame holder, final UIFrame backdrop, final UIFrame sizedBy, final GameUI rootFrame,
			final Viewport uiViewport) {
		holder.setWidth(sizedBy.getAssignedWidth());
		holder.setHeight(sizedBy.getAssignedHeight());
		backdrop.setWidth(sizedBy.getAssignedWidth());
		backdrop.setHeight(sizedBy.getAssignedHeight());
		holder.positionBounds(rootFrame, uiViewport);
	}

	private void showReason(final String text) {
		FrameTextFit.lines(this.rootFrame, this.reasonText, text, this.reasonText.getAssignedWidth(),
				this.reasonText.getAssignedHeight());
	}

	private String reasonOf(final SavedGame.Loadability state) {
		final String key = reasonKey(state);
		return key == null ? "" : this.rootFrame.smashString(key, key);
	}

	/** The string list key that says why a save cannot be loaded, or null for one that can. */
	public static String reasonKey(final SavedGame.Loadability state) {
		switch (state) {
		case DAMAGED:
			return "SAVE_ERROR_BAD_SAVE";
		case OTHER_VERSION:
			return "SAVE_ERROR_OTHER_VERSION";
		case OTHER_SCRIPTS:
			return "SAVE_ERROR_OTHER_SCRIPTS";
		default:
			return null;
		}
	}

	/**
	 * What stands under the replays: nothing for one that plays, the question for one that can be tried, and the
	 * problem itself once that is asked for or when the replay cannot be tried.
	 */
	static String replayLine(final String problem, final boolean tryable, final boolean asked, final String question) {
		return problem == null ? "" : tryable && !asked ? question : problem;
	}

	private String defaultName() {
		final List<String> names = CSaveStorage.savedGameNames();
		final String base = this.rootFrame.getTemplates().getDecoratedString("SAVE_GAME");
		for (int i = 1;; i++) {
			final String name = base + " " + i;
			if (!names.contains(name)) {
				return name;
			}
		}
	}

	private String enteredName() {
		return CSaveStorage.safeName(this.nameBox.getText().trim());
	}

	private void updateButtons() {
		final boolean hasSelection = this.fileList.getSelectedItem() != null;
		this.loadButton.setEnabled(hasSelection && this.selectionLoadable);
		final boolean hasName = (this.nameBox.getText() != null) && !this.nameBox.getText().trim().isEmpty();
		this.saveButton.setEnabled(hasName);
		this.deleteButton.setEnabled(hasName && CSaveStorage.savedGame(enteredName()).exists());
	}

	private void loadClicked() {
		final String name = this.fileList.getSelectedItem();
		if (this.replayMode) {
			if ((name == null) || !this.selectionLoadable) {
				return;
			}
			final String problem = this.replayProblems.get(name);
			if ((problem != null) && !name.equals(this.armedReplay)) {
				// The original asks before it plays a replay of another version, ignoring the recorded checksums; the
				// question names the problem this one has.
				this.armedReplay = name;
				showReason(replayLine(problem, true, true, null));
				return;
			}
			hide();
			this.host.playReplay(name, problem != null);
			return;
		}
		if ((name != null) && this.selectionLoadable) {
			hide();
			this.host.loadGame(name);
		}
	}

	private void saveClicked() {
		if ((this.nameBox.getText() == null) || this.nameBox.getText().trim().isEmpty()) {
			return;
		}
		final String name = enteredName();
		if (CSaveStorage.savedGame(name).exists()) {
			askQuestion(this.overwriteContainer, this.overwriteButtons, this.overwriteMessage, "OVERWRITE_MESSAGE", name);
		}
		else {
			hide();
			this.host.saveGame(name);
		}
	}

	private void deleteClicked() {
		final String name = enteredName();
		if (CSaveStorage.savedGame(name).exists()) {
			askQuestion(this.deleteContainer, this.deleteButtons, this.deleteMessage, "DELETE_MESSAGE", name);
		}
	}

	private void askQuestion(final UIFrame container, final List<ShortcutButton> buttons, final StringFrame message,
			final String key, final String name) {
		this.host.focusOn(null);
		showContainer(container);
		final List<UIFrame> below = new ArrayList<>();
		for (final ShortcutButton button : buttons) {
			below.add(button.frame);
		}
		showQuestion(this.rootFrame, message, this.rootFrame.getTemplates().getDecoratedString(key).replace("%s", name),
				container, below);
		this.saveOnly.setVisible(false);
		this.loadOnly.setVisible(false);
		this.activeButtons = buttons;
		this.cancelAction = this::showSave;
		this.enterAction = buttons.get(0).action;
	}

	/** The question stays between the borders of its window and above the buttons, however long the save's name is. */
	static void showQuestion(final GameUI rootFrame, final StringFrame message, final String text,
			final UIFrame container, final List<UIFrame> buttons) {
		final float width = message.getAssignedWidth() > 0 ? message.getAssignedWidth() : container.getAssignedWidth();
		float height = message.getAssignedHeight();
		if (height == 0) {
			height = Float.MAX_VALUE;
			for (final UIFrame button : buttons) {
				height = Math.min(height, message.getFramePointY(FramePoint.TOP) - button.getFramePointY(FramePoint.TOP));
			}
		}
		FrameTextFit.lines(rootFrame, message, text, width, height);
	}

	private void hide() {
		this.showing = false;
		this.host.focusOn(null);
		this.panel.setVisible(false);
	}

	private void close() {
		hide();
		this.host.closed();
	}

	public boolean isShowing() {
		return this.showing;
	}

	/**
	 * Keeps the name box and the Save, Delete and Cancel buttons under it above the on-screen keyboard, which covers the
	 * game surface instead of shrinking it: the dialog, whose top is anchored at holderTop below the screen's top, goes up
	 * as far as there is room, then its list gets lower. Only when that is not enough does its top leave the screen, for
	 * the name.
	 */
	public void followKeyboard(final float holderTop) {
		float lift = 0;
		float cut = 0;
		final float keyboardTop = HudScreen.keyboardTop(this.uiViewport);
		if (this.showing && this.saveOnly.isVisible() && (keyboardTop > Float.NEGATIVE_INFINITY)) {
			final float raised = this.keyboardLift + this.listCut;
			final Rectangle dialog = this.holder.getRenderBounds();
			final float screenTop = this.uiViewport.getCamera().position.y + (this.uiViewport.getWorldHeight() / 2);
			final float room = screenTop - ((dialog.y + dialog.height) - this.keyboardLift);
			final float name = this.nameBox.getRenderBounds().y - raised;
			float lowest = name;
			for (final ShortcutButton button : this.saveButtons) {
				lowest = Math.min(lowest, button.frame.getRenderBounds().y - raised);
			}
			final float needed = Math.max(0, keyboardTop - lowest);
			lift = Math.min(needed, Math.max(0, room));
			final float listHeight = this.fileListFrame.getRenderBounds().height + this.listCut;
			cut = Math.min(needed - lift,
					Math.max(0, listHeight - GameUI.convertY(this.uiViewport, LEAST_LIST_HEIGHT)));
			lift = Math.max(lift, keyboardTop - name - cut);
		}
		if ((lift != this.keyboardLift) || (cut != this.listCut)) {
			this.keyboardLift = lift;
			cutList(cut);
			this.holder.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, holderTop + lift));
			this.holder.positionBounds(this.rootFrame, this.uiViewport);
		}
	}

	/** The files of the game versions tie these frames to each other in different ways, so each gets a place of its own. */
	private void cutList(final float cut) {
		if (cut == this.listCut) {
			return;
		}
		if (this.cutPlaces == null) {
			this.cutPlaces = new ArrayList<>();
			final Rectangle list = this.fileListFrame.getRenderBounds();
			this.cutPlaces.add(new Placed(this.fileListFrame, true));
			for (final UIFrame frame : ((AbstractUIFrame) this.saveOnly).getChildFrames()) {
				final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
				if ((at.y + (at.height / 2)) < list.y) {
					this.cutPlaces.add(new Placed((AbstractRenderableFrame) frame, false));
				}
			}
		}
		final float height = this.saveLoadContainer.getAssignedHeight() - cut;
		this.holder.setHeight(height);
		this.backdrop.setHeight(height);
		for (final Placed frame : this.cutPlaces) {
			frame.place(cut);
		}
		this.listCut = cut;
	}

	/** Placed from the window's top, which stays: the container without a place of its own moves when the window gets lower. */
	private final class Placed {
		private final AbstractRenderableFrame frame;
		private final boolean shrinks;
		private final float left;
		private final float down;
		private final float width;
		private final float height;

		private Placed(final AbstractRenderableFrame frame, final boolean shrinks) {
			this.frame = frame;
			this.shrinks = shrinks;
			final Rectangle at = frame.getRenderBounds();
			final Rectangle window = SavedGameDialog.this.holder.getRenderBounds();
			this.left = at.x - window.x;
			this.down = (at.y + at.height) - (window.y + window.height);
			this.width = at.width;
			this.height = at.height;
		}

		private void place(final float cut) {
			this.frame.clearFramePointAssignments();
			this.frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, SavedGameDialog.this.holder,
					FramePoint.TOPLEFT, this.left, this.down + (this.shrinks ? 0 : cut)));
			this.frame.setWidth(this.width);
			this.frame.setHeight(this.height - (this.shrinks ? cut : 0));
		}
	}

	/** Keys for the open dialog; the name box has first go at them through the host's focus. */
	public boolean keyDown(final int keycode) {
		if (keycode == Input.Keys.ESCAPE) {
			this.cancelAction.run();
			return true;
		}
		if (keycode == Input.Keys.ENTER) {
			this.enterAction.run();
			return true;
		}
		for (final ShortcutButton button : this.activeButtons) {
			if ((button.keycode == keycode) && button.frame.isEnabled()) {
				button.action.run();
				return true;
			}
		}
		return true;
	}

	private static final class ShortcutButton {
		private final GlueTextButtonFrame frame;
		private final int keycode;
		private final Runnable action;

		private ShortcutButton(final GlueTextButtonFrame frame, final int keycode, final Runnable action) {
			this.frame = frame;
			this.keycode = keycode;
			this.action = action;
		}
	}
}
