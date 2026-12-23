package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.ArenaOptions;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;
import com.etheller.warsmash.launcher.CustomFolderChooser;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.launcher.RenderScaleStore;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameClass;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.datamodel.SetPointDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.FloatFrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.StringFrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.TextJustifyFrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.DebugPaths;

/**
 * The Options dialog of the game menu and the main menu. Controls are filled from {@link GameOptions} when a panel
 * opens and written back only on OK. A control this engine cannot honor on this device is disabled.
 */
final class GameOptionsDialog {
	interface Host {
		void closed();

		void applied();

		/** Whether this menu can use another content folder at once; only the main menu can. */
		default boolean offersCustomFolder() {
			return false;
		}

		/** Whether this menu is a game's, whose touch buttons the player can arrange on the interface. */
		default boolean offersTouchLayoutEditor() {
			return false;
		}

		/** The player asked to arrange the touch buttons; the menu is over and the editor opens on the interface. */
		default void touchLayoutEditorRequested() {
		}

		/** The player chose the folder to keep their own maps in (null: none); the game uses it from now on. */
		default void customFolderChosen(final File folder) {
		}
	}

	// The data gives the panel no size of its own; it shares the backdrop of the main panel of the game menu.
	private static final float PANEL_WIDTH = 0.288f;
	private static final float PANEL_HEIGHT = 0.384f;
	private static final float TOUCH_ROWS_HEIGHT = 0.07f;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final SimpleFrame holder;
	private final UIFrame backdrop;
	private final Host host;
	private final boolean catchCursor;
	private final boolean enableMusic;
	private final List<PopupMenuFrame> popups = new ArrayList<>();
	private UIFrame panel;
	private UIFrame optionsPanel;
	private UIFrame bottomPanel;
	private UIFrame activePanel;
	private UIFrame gameplayPanel;
	private UIFrame videoPanel;
	private UIFrame soundPanel;
	private boolean touchRows;
	private int optionButtons;
	private GlueTextButtonFrame schemeButton;
	private GlueTextButtonFrame arenaButton;
	private GlueTextButtonFrame arenaStickButton;
	private GlueTextButtonFrame arenaPrevious;
	private GlueTextButtonFrame arenaNext;
	private StringFrame arenaTitle;
	private final List<ArenaRow> arenaRows = new ArrayList<>();
	private final List<UIFrame> arenaFrames = new ArrayList<>();
	private final List<UIFrame> hiddenForArena = new ArrayList<>();
	private boolean arenaMode;
	private int arenaPage;
	/** While the page is filled: each slider set would write the texts of every row, which are written once at the end. */
	private boolean arenaFilling;
	private ArenaSettings arenaBase = ArenaSettings.DEFAULTS;
	private ArenaSettings arenaPending = ArenaSettings.DEFAULTS;
	private GlueTextButtonFrame debuggingButton;
	private CheckBoxFrame debugPaths;
	private Runnable activeWrite;
	private boolean showing;

	private ScrollBarFrame mouseScroll;
	private CheckBoxFrame mouseScrollDisable;
	private ScrollBarFrame keyScroll;
	private CheckBoxFrame tooltips;
	private CheckBoxFrame healthBars;
	private CheckBoxFrame formationToggle;
	private CheckBoxFrame cinematicPortraits;
	private CheckBoxFrame newHeroBars;

	private ScrollBarFrame gamma;
	private CheckBoxFrame vSync;
	private int particles;
	private int fireQuality;
	private PopupMenuFrame fireQualityMenu;
	private int unitShadows;
	private int renderScale;
	private int frameCap;
	private int perfIndicator;
	private PopupMenuFrame perfIndicatorMenu;
	private PopupMenuFrame renderScaleMenu;
	private PopupMenuFrame frameCapMenu;

	private CheckBoxFrame sound;
	private ScrollBarFrame soundVolume;
	private CheckBoxFrame music;
	private ScrollBarFrame musicVolume;
	private CheckBoxFrame ambient;
	private CheckBoxFrame movement;
	private CheckBoxFrame unit;
	private CheckBoxFrame subtitles;

	GameOptionsDialog(final GameUI rootFrame, final Viewport uiViewport, final SimpleFrame holder,
			final UIFrame backdrop, final Host host, final boolean catchCursor, final boolean enableMusic) {
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.holder = holder;
		this.backdrop = backdrop;
		this.host = host;
		this.catchCursor = catchCursor;
		this.enableMusic = enableMusic;
	}

	SimpleFrame getHolder() {
		return this.holder;
	}

	boolean isShowing() {
		return this.showing;
	}

	/** Makes the panel's frames and lays every page out once, so none of it is left to the first opening. */
	void prepare() {
		if (this.panel != null) {
			return;
		}
		create();
		openGameplay();
		if ((this.arenaButton != null) && this.arenaButton.isVisible()) {
			enterArena();
			leaveArena();
		}
		this.gameplayPanel.setVisible(false);
		openVideo();
		this.videoPanel.setVisible(false);
		openSound();
		showOptionsPanel();
		this.panel.setVisible(false);
	}

	void show() {
		if (this.panel == null) {
			create();
		}
		// a keyboard may have been connected since
		enable(this.keyScroll,
				!TouchInputRouter.isActive() || Gdx.input.isPeripheralAvailable(Input.Peripheral.HardwareKeyboard));
		this.showing = true;
		this.panel.setVisible(true);
		this.backdrop.setVisible(true);
		showOptionsPanel();
	}

	private void close() {
		this.showing = false;
		this.panel.setVisible(false);
		this.host.closed();
	}

	boolean keyDown(final int keycode) {
		if (keycode == Input.Keys.ESCAPE) {
			if (closePopups()) {
				return true;
			}
			if (this.activePanel == this.optionsPanel) {
				close();
			}
			else {
				showOptionsPanel();
			}
		}
		else if ((keycode == Input.Keys.ENTER) && (this.activePanel != this.optionsPanel)) {
			accept();
		}
		return true;
	}

	/** A press outside an open list closes it, as the list has no other way out on a touch screen. */
	void pressed(final UIFrame frame) {
		if (!this.showing) {
			return;
		}
		for (final PopupMenuFrame popup : this.popups) {
			if (popup.getPopupMenuFrame().isVisible() && !isSelfOrDescendant(frame, popup)
					&& !isSelfOrDescendant(frame, popup.getPopupMenuFrame())) {
				popup.getPopupMenuFrame().setVisible(false);
			}
		}
	}

	private static boolean isSelfOrDescendant(UIFrame frame, final UIFrame ancestor) {
		while (frame != null) {
			if (frame == ancestor) {
				return true;
			}
			frame = frame.getParent();
		}
		return false;
	}

	private boolean closePopups() {
		boolean closed = false;
		for (final PopupMenuFrame popup : this.popups) {
			closed |= popup.getPopupMenuFrame().isVisible();
			popup.getPopupMenuFrame().setVisible(false);
		}
		return closed;
	}

	private void create() {
		this.panel = this.rootFrame.createFrame("EscMenuOptionsPanel", this.holder, 0, 0);
		this.holder.add(this.panel);
		this.optionsPanel = frame("OptionsPanel");
		this.optionsPanel.setWidth(GameUI.convertX(this.uiViewport, PANEL_WIDTH));
		this.optionsPanel.setHeight(GameUI.convertY(this.uiViewport, PANEL_HEIGHT));
		this.bottomPanel = frame("BottomButtonPanel");

		final UIFrame gameplayPanel = frame("GameplayPanel");
		this.gameplayPanel = gameplayPanel;
		this.videoPanel = frame("VideoPanel");
		this.soundPanel = frame("SoundPanel");
		final UIFrame networkPanel = frame("NetworkPanel");
		networkPanel.setVisible(false);
		gameplayPanel.setVisible(false);
		this.videoPanel.setVisible(false);
		this.soundPanel.setVisible(false);
		this.bottomPanel.setVisible(false);

		button("GameplayButton", this::openGameplay);
		button("VideoButton", this::openVideo);
		button("SoundButton", this::openSound);
		if (DebugPaths.isAvailable() && (networkPanel instanceof AbstractUIFrame)) {
			// A test build has no network game to apply a latency to, so the button and its panel hold the debugging
			// switches.
			this.debuggingButton = (GlueTextButtonFrame) frame("NetworkButton");
			button("NetworkButton", () -> showPanel(networkPanel, this::readDebugging, this::writeDebugging));
		}
		else {
			// No network game exists to apply a latency to.
			((GlueTextButtonFrame) frame("NetworkButton")).setEnabled(false);
		}
		button("OptionsPreviousButton", this::close);
		button("OptionsOKButton", this::accept);
		button("OptionsCancelButton", this::showOptionsPanel);

		createGameplayControls();
		createVideoControls();
		createSoundControls();
		if (this.debuggingButton != null) {
			createDebuggingControls((AbstractUIFrame) networkPanel);
		}
		// The lists are made as children of the root, which is drawn under a modal holder.
		for (final PopupMenuFrame popup : this.popups) {
			this.rootFrame.remove(popup.getPopupMenuFrame());
			this.holder.add(popup.getPopupMenuFrame());
		}
	}

	private void createGameplayControls() {
		// The simulation runs at one fixed rate and the rates of the original's speeds are not measured.
		enable((ScrollBarFrame) frame("GameSpeedSlider"), false);

		this.mouseScroll = (ScrollBarFrame) frame("MouseScrollSlider");
		this.keyScroll = (ScrollBarFrame) frame("KeyScrollSlider");
		this.mouseScrollDisable = (CheckBoxFrame) frame("MouseScrollDisable");
		this.tooltips = (CheckBoxFrame) frame("TooltipsCheckBox");
		this.healthBars = (CheckBoxFrame) frame("HealthBarsCheckBox");
		// A finger scrolls by dragging, so this slider sets that speed; only the edge scrolling can be turned off.
		enable(this.mouseScroll, this.catchCursor || TouchInputRouter.isActive());
		enable(this.mouseScrollDisable, this.catchCursor || TouchInputRouter.isActive());
		disableCheckBox("SubgroupCheckBox");
		this.formationToggle = (CheckBoxFrame) frame("FormationToggleCheckBox");
		hide("CustomKeysLabel", "CustomKeysValue", "DifficultyLabel", "DifficultyValue");
		// Reforged has this choice in its own options screen; the panel gets it in the place of the hidden lines.
		this.cinematicPortraits = addCheckBox("CinematicPortraitsCheckBox", "HealthBarsCheckBox",
				"OPTIONS_SHOW_CINE_PORTRAITS",
				this.rootFrame.smashString("SMASH_SHOW_CINE_PORTRAITS", "Show Portraits in Cinematics"));
		this.newHeroBars = addCheckBox("NewHeroBarsCheckBox", "CinematicPortraitsCheckBox",
				"OPTIONS_NEW_HERO_BARS",
				this.rootFrame.smashString("SMASH_NEW_HERO_BARS", "Reforged Hero bars"));
		addCustomFolderRow();
		addTouchLayoutRow();
	}

	/**
	 * Two buttons in the place the hidden lines leave free: the touch scheme, which takes the next one of
	 * {@link TouchLayout} at each press and applies at once (the mouse scheme is never switched to or from in a game),
	 * and the editor of the touch buttons.
	 */
	private void addTouchLayoutRow() {
		final UIFrame above = frame("NewHeroBarsCheckBox");
		if (!this.host.offersTouchLayoutEditor() || !TouchInputRouter.isActive() || (above == null)
				|| !(above.getParent() instanceof AbstractUIFrame)
				|| (this.rootFrame.getTemplates().getFrame("EscMenuButtonTemplate") == null)) {
			return;
		}
		final GlueTextButtonFrame scheme = touchButton(above, null, "");
		if (scheme == null) {
			return;
		}
		this.touchRows = true;
		this.schemeButton = scheme;
		showTouchScheme(scheme);
		scheme.setOnClick(() -> {
			final TouchHudLayoutStore store = TouchHudLayoutStore.Holder.get();
			final TouchLayout[] all = TouchLayout.selectable((store != null) && store.experimentalControls());
			final TouchLayout next = all[(TouchLayout.indexOf(all, TouchInputRouter.installedRouter().touchLayout()) + 1)
					% all.length];
			final TouchInputRouter router = TouchInputRouter.installedRouter();
			if (router != null) {
				router.setTouchLayout(next);
			}
			if (store != null) {
				store.saveTouchLayout(next);
			}
			showTouchScheme(scheme);
		});
		final GlueTextButtonFrame arena = touchButton(scheme, LauncherText.get("options_arena_open"), null);
		this.arenaButton = arena;
		if (arena != null) {
			createArenaPage();
			arena.setOnClick(this::enterArena);
		}
	}

	/** Whether the touch scheme in force has a layout the player can edit here: the Hero Arena stick. */
	static boolean offersLayoutEditor(final TouchLayout layout) {
		return layout == TouchLayout.HERO_ARENA;
	}

	/** Whether the touch scheme in force hides the multiboards until the player turns them on here: the Hero Arena. */
	static boolean offersMultiboardChoice(final TouchLayout layout) {
		return layout == TouchLayout.HERO_ARENA;
	}

	/** Whether the touch scheme in force has settings of its own the player can change here: the Hero Arena's. */
	static boolean offersArenaSettings(final TouchLayout layout) {
		return layout == TouchLayout.HERO_ARENA;
	}

	private void showTouchScheme(final GlueTextButtonFrame button) {
		final TouchLayout layout = TouchInputRouter.installedRouter().touchLayout();
		if (this.arenaButton != null) {
			this.arenaButton.setVisible(offersArenaSettings(layout) && (this.arenaTitle != null));
		}
		if (this.activePanel == this.gameplayPanel) {
			fit();
		}
		if (button.getButtonText() instanceof StringFrame) {
			this.rootFrame.setText((StringFrame) button.getButtonText(),
					this.rootFrame.smashString("SMASH_TOUCH_CONTROLS", "Touch controls:") + " "
							+ this.rootFrame.smashString("SMASH_LAYOUT_" + layout.textKey.toUpperCase(java.util.Locale.ROOT),
									layout.englishName));
		}
	}

	private GlueTextButtonFrame touchButton(final UIFrame above, final String label, final String unused) {
		return textButton("SmashOptionsButton" + this.optionButtons++, label == null ? "" : label, above);
	}

	/**
	 * A button of the menu's own look under another frame, made as the menu's other added buttons are: the text is a
	 * frame of its own that the button names, which a button made from the bare template does not have. Null when
	 * the data lacks the templates.
	 */
	private GlueTextButtonFrame textButton(final String name, final String label, final UIFrame above) {
		if (!(above.getParent() instanceof AbstractUIFrame)) {
			return null;
		}
		final AbstractUIFrame panel = (AbstractUIFrame) above.getParent();
		final GlueTextButtonFrame made = MenuButtons.make(this.rootFrame, name, label, panel, 0.2f, 0.028f);
		if (made == null) {
			return null;
		}
		made.addSetPoint(new SetPoint(FramePoint.TOPLEFT, above, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.uiViewport, -0.004f)));
		panel.add(made);
		return made;
	}

	/**
	 * Where the player's own maps and campaigns are kept: a button and the folder under it, in the place the hidden
	 * lines leave free, when the platform can ask for a folder here.
	 */
	private void addCustomFolderRow() {
		final CustomFolderChooser chooser = CustomFolderChooser.Holder.get();
		final UIFrame above = frame("NewHeroBarsCheckBox");
		final FrameDefinition buttonTemplate = this.rootFrame.getTemplates().getFrame("EscMenuButtonTemplate");
		final FrameDefinition labelTemplate = this.rootFrame.getTemplates().getFrame("EscMenuLabelTextTemplate");
		if ((chooser == null) || !this.host.offersCustomFolder() || (above == null) || !(above.getParent() instanceof AbstractUIFrame)
				|| (buttonTemplate == null) || (labelTemplate == null)) {
			return;
		}
		final AbstractUIFrame panel = (AbstractUIFrame) above.getParent();
		final GlueTextButtonFrame button = textButton("SmashCustomFolderButton",
				this.rootFrame.smashString("SMASH_CUSTOM_CONTENT_FOLDER", "Custom Content Folder..."), above);
		if (button == null) {
			return;
		}

		final FrameDefinition label = new FrameDefinition(FrameClass.Frame, "TEXT", "CustomFolderValue");
		label.inheritFrom(labelTemplate, false);
		label.set("Width", new FloatFrameDefinitionField(0.26f));
		label.set("Height", new FloatFrameDefinitionField(0.02f));
		label.set("Text", new StringFrameDefinitionField(customFolderText(chooser.current())));
		label.add(new SetPointDefinition(FramePoint.TOPLEFT, button.getName(), FramePoint.BOTTOMLEFT, 0, 0));
		final UIFrame value = this.rootFrame.inflate(label, panel, null, label.has("DecorateFileNames"));
		panel.add(value);
		button.setOnClick(() -> chooser.choose(kept -> {
			if (kept != null) {
				this.host.customFolderChosen(kept);
				if (value instanceof StringFrame) {
					this.rootFrame.setText((StringFrame) value, customFolderText(kept));
				}
			}
		}));
	}

	private String customFolderText(final File folder) {
		return folder == null ? this.rootFrame.smashString("SMASH_NONE_CHOSEN", "None chosen") : folder.getPath();
	}

	/**
	 * A check box with its label under another one of the panel, made from the templates of the panel's own boxes;
	 * null when the data lacks them.
	 */
	private CheckBoxFrame addCheckBox(final String name, final String below, final String textKey,
			final String absentText) {
		final UIFrame above = frame(below);
		if ((above == null) || !(above.getParent() instanceof AbstractUIFrame)) {
			return null;
		}
		return addCheckBox((AbstractUIFrame) above.getParent(), name, FramePoint.BOTTOMLEFT, below, 0, 0, textKey,
				absentText);
	}

	/** The box takes the place at the offset from the anchor point of the named frame, which is in the panel or is it. */
	private CheckBoxFrame addCheckBox(final AbstractUIFrame panel, final String name, final FramePoint anchorPoint,
			final String below, final float offsetX, final float offsetY, final String textKey,
			final String absentText) {
		return addCheckBox(panel, name, anchorPoint, below, offsetX, offsetY, textKey, absentText, 0.195f);
	}

	private CheckBoxFrame addCheckBox(final AbstractUIFrame panel, final String name, final FramePoint anchorPoint,
			final String below, final float offsetX, final float offsetY, final String textKey,
			final String absentText, final float labelWidth) {
		final FrameDefinition boxTemplate = this.rootFrame.getTemplates().getFrame("EscMenuCheckBoxTemplate");
		final FrameDefinition labelTemplate = this.rootFrame.getTemplates().getFrame("EscMenuLabelTextTemplate");
		if ((boxTemplate == null) || (labelTemplate == null)) {
			return null;
		}
		final FrameDefinition box = new FrameDefinition(FrameClass.Frame, "GLUECHECKBOX", name);
		box.inheritFrom(boxTemplate, true);
		box.add(new SetPointDefinition(FramePoint.TOPLEFT, below, anchorPoint, offsetX, offsetY));
		final UIFrame boxFrame = this.rootFrame.inflate(box, panel, null, box.has("DecorateFileNames"));
		panel.add(boxFrame);
		final String text = this.rootFrame.getTemplates().getDecoratedString(textKey);
		final FrameDefinition label = new FrameDefinition(FrameClass.Frame, "TEXT", name + "Label");
		label.inheritFrom(labelTemplate, false);
		label.set("Width", new FloatFrameDefinitionField(labelWidth));
		label.set("Height", new FloatFrameDefinitionField(0.024f));
		label.set("Text", new StringFrameDefinitionField(textKey.equals(text) ? absentText : text));
		label.add(new SetPointDefinition(FramePoint.LEFT, name, FramePoint.RIGHT, 0.003f, 0));
		panel.add(this.rootFrame.inflate(label, panel, null, label.has("DecorateFileNames")));
		return boxFrame instanceof CheckBoxFrame ? (CheckBoxFrame) boxFrame : null;
	}

	/** One setting of the Hero Arena page: its place on the page and the controls that show and change it. */
	private static final class ArenaRow {
		final ArenaSetting setting;
		final int page;
		CheckBoxFrame box;
		GlueTextButtonFrame minus;
		GlueTextButtonFrame plus;
		/** The slider of a number, as the panel's own settings have; the minus and plus above are its fallback. */
		ScrollBarFrame slider;
		StringFrame label;
		/** The label's own colour, which it gets back when what it hangs on is turned on again. */
		com.badlogic.gdx.graphics.Color labelColor;

		ArenaRow(final ArenaSetting setting, final int page) {
			this.setting = setting;
			this.page = page;
		}
	}

	/**
	 * The Hero Arena settings as a page of the gameplay panel, shown in the place of its other controls while the
	 * player is on it: one group of {@link ArenaOptions} at a time, with the arrows next to the title going from group to
	 * group. A check is a check box, a number has a minus and a plus; what hangs on a check that is off is greyed.
	 * Like the rest of the panel the page is written on OK only.
	 */
	private void createArenaPage() {
		if (!buildArenaPage()) {
			// A page the data cannot make in full is not offered at all.
			for (final UIFrame frame : this.arenaFrames) {
				frame.setVisible(false);
			}
			this.arenaTitle = null;
		}
	}

	private boolean buildArenaPage() {
		final UIFrame gameplay = this.gameplayPanel;
		final FrameDefinition labelTemplate = this.rootFrame.getTemplates().getFrame("EscMenuLabelTextTemplate");
		if (!(gameplay instanceof AbstractUIFrame) || (labelTemplate == null)
				|| (this.rootFrame.getTemplates().getFrame("EscMenuCheckBoxTemplate") == null)) {
			return false;
		}
		final AbstractUIFrame panel = (AbstractUIFrame) gameplay;
		this.arenaTitle = arenaLabel(panel, labelTemplate, "SmashArenaTitle", null, 0.15f);
		if (this.arenaTitle == null) {
			return false;
		}
		// The gameplay panel's own frame has no extent of its own, so the page hangs from the box drawn around it.
		this.arenaTitle.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.optionsPanel, FramePoint.TOPLEFT,
				GameUI.convertX(this.uiViewport, 0.024f), GameUI.convertY(this.uiViewport, -0.03f)));
		this.arenaFrames.add(this.arenaTitle);
		this.arenaPrevious = arenaStep(panel, "SmashArenaPrevious", "<", this.arenaTitle, -1);
		if (this.arenaPrevious == null) {
			return false;
		}
		this.arenaNext = arenaStep(panel, "SmashArenaNext", ">", this.arenaPrevious, 1);
		final ArenaOptions[] groups = ArenaOptions.values();
		for (int page = 0; page < groups.length; page++) {
			UIFrame previous = this.arenaTitle;
			for (int cell = 0; cell < groups[page].size(); cell++) {
				final ArenaRow row = new ArenaRow(groups[page].cell(cell), page);
				previous = row.setting.check ? createArenaCheck(panel, row, previous)
						: createArenaNumber(panel, labelTemplate, row, previous);
				if (previous == null) {
					return false;
				}
				this.arenaRows.add(row);
			}
			if (page == (groups.length - 1)) {
				this.arenaStickButton = textButton("SmashArenaStickButton", LauncherText.get("options_arena_stick_edit"),
						previous);
				if (this.arenaStickButton != null) {
					this.arenaFrames.add(this.arenaStickButton);
					this.arenaStickButton.setOnClick(() -> {
						writeArena();
						this.host.applied();
						close();
						this.host.touchLayoutEditorRequested();
					});
				}
			}
		}
		for (final UIFrame frame : this.arenaFrames) {
			frame.setVisible(false);
		}
		return (this.arenaPrevious != null) && (this.arenaNext != null);
	}

	private StringFrame arenaLabel(final AbstractUIFrame panel, final FrameDefinition labelTemplate, final String name,
			final SetPointDefinition place, final float width) {
		final FrameDefinition label = new FrameDefinition(FrameClass.Frame, "TEXT", name);
		label.inheritFrom(labelTemplate, false);
		label.set("Width", new FloatFrameDefinitionField(width));
		label.set("Height", new FloatFrameDefinitionField(0.024f));
		label.set("Text", new StringFrameDefinitionField(""));
		label.set("FontJustificationH", new TextJustifyFrameDefinitionField(TextJustify.LEFT));
		if (place != null) {
			label.add(place);
		}
		final UIFrame made = this.rootFrame.inflate(label, panel, null, label.has("DecorateFileNames"));
		panel.add(made);
		return made instanceof StringFrame ? (StringFrame) made : null;
	}

	/** The arrow of the page's title that goes to the next group (or back to the one before). */
	private GlueTextButtonFrame arenaStep(final AbstractUIFrame panel, final String name, final String label,
			final UIFrame left, final int direction) {
		final GlueTextButtonFrame button = MenuButtons.make(this.rootFrame, name, label, panel, 0.04f, 0.026f);
		if (button == null) {
			return null;
		}
		button.addSetPoint(new SetPoint(FramePoint.LEFT, left, FramePoint.RIGHT,
				GameUI.convertX(this.uiViewport, 0.004f), 0));
		panel.add(button);
		button.setOnClick(() -> {
			final int pages = ArenaOptions.values().length;
			this.arenaPage = (this.arenaPage + direction + pages) % pages;
			showArenaPage();
		});
		this.arenaFrames.add(button);
		return button;
	}

	private UIFrame createArenaCheck(final AbstractUIFrame panel, final ArenaRow row, final UIFrame previous) {
		final String name = "SmashArena" + row.setting.name();
		final CheckBoxFrame box = addCheckBox(panel, name, FramePoint.BOTTOMLEFT, previous.getName(), 0, -0.002f,
				row.setting.label(), LauncherText.get(row.setting.label()), 0.225f);
		if (box == null) {
			return null;
		}
		row.box = box;
		this.arenaFrames.add(box);
		final UIFrame label = frame(name + "Label");
		if (label instanceof StringFrame) {
			row.label = (StringFrame) label;
			this.arenaFrames.add(label);
		}
		box.setOnClick(() -> {
			this.arenaPending = this.arenaPending.with(row.setting, box.isChecked() ? 1 : 0);
			showArenaEnabled();
		});
		return box;
	}

	private UIFrame createArenaNumber(final AbstractUIFrame panel, final FrameDefinition labelTemplate,
			final ArenaRow row, final UIFrame previous) {
		final String name = "SmashArena" + row.setting.name();
		if (this.rootFrame.getTemplates().getFrame("EscMenuSliderTemplate") != null) {
			return createArenaSlider(panel, labelTemplate, row, previous, name);
		}
		final GlueTextButtonFrame minus = MenuButtons.make(this.rootFrame, name + "Minus", "-", panel, 0.026f, 0.026f);
		final GlueTextButtonFrame plus = MenuButtons.make(this.rootFrame, name + "Plus", "+", panel, 0.026f, 0.026f);
		if ((minus == null) || (plus == null)) {
			return null;
		}
		minus.addSetPoint(new SetPoint(FramePoint.TOPLEFT, previous, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.uiViewport, -0.002f)));
		panel.add(minus);
		plus.addSetPoint(new SetPoint(FramePoint.LEFT, minus, FramePoint.RIGHT,
				GameUI.convertX(this.uiViewport, 0.004f), 0));
		panel.add(plus);
		final StringFrame label = arenaLabel(panel, labelTemplate, name + "Value",
				new SetPointDefinition(FramePoint.LEFT, plus.getName(), FramePoint.RIGHT, 0.006f, 0), 0.19f);
		if (label == null) {
			return null;
		}
		row.minus = minus;
		row.plus = plus;
		row.label = label;
		this.arenaFrames.add(minus);
		this.arenaFrames.add(plus);
		this.arenaFrames.add(label);
		minus.setOnClick(() -> stepArena(row, -row.setting.step));
		plus.setOnClick(() -> stepArena(row, row.setting.step));
		return minus;
	}

	/** A number as the panel's own settings show one: its name and value over a slider that goes from the least to the most. */
	private UIFrame createArenaSlider(final AbstractUIFrame panel, final FrameDefinition labelTemplate,
			final ArenaRow row, final UIFrame previous, final String name) {
		final StringFrame label = arenaLabel(panel, labelTemplate, name + "Value",
				new SetPointDefinition(FramePoint.TOPLEFT, previous.getName(), FramePoint.BOTTOMLEFT, 0, -0.004f), 0.26f);
		if (label == null) {
			return null;
		}
		final FrameDefinition definition = new FrameDefinition(FrameClass.Frame, "SLIDER", name + "Slider");
		definition.inheritFrom(this.rootFrame.getTemplates().getFrame("EscMenuSliderTemplate"), true);
		definition.set("Width", new FloatFrameDefinitionField(0.2f));
		definition.add(new SetPointDefinition(FramePoint.TOPLEFT, label.getName(), FramePoint.BOTTOMLEFT, 0, -0.002f));
		final UIFrame made = this.rootFrame.inflate(definition, panel, null, definition.has("DecorateFileNames"));
		if (!(made instanceof ScrollBarFrame)) {
			return null;
		}
		panel.add(made);
		final ScrollBarFrame slider = (ScrollBarFrame) made;
		final ArenaSetting setting = row.setting;
		slider.setMinValue(0);
		slider.setMaxValue((setting.max - setting.min) / setting.step);
		slider.setStepSize(1);
		slider.setChangeListener((gameUI, viewport, value) -> {
			this.arenaPending = this.arenaPending.with(setting, setting.min + (value * setting.step));
			showArenaEnabled();
		});
		row.slider = slider;
		row.label = label;
		this.arenaFrames.add(label);
		this.arenaFrames.add(slider);
		return slider;
	}

	private void stepArena(final ArenaRow row, final int by) {
		this.arenaPending = this.arenaPending.with(row.setting, this.arenaPending.value(row.setting) + by);
		showArenaEnabled();
	}

	/** Opens the page in the place of the panel's other controls, which come back when it is left. */
	private void enterArena() {
		if (this.arenaMode || (this.arenaTitle == null) || !(this.gameplayPanel instanceof AbstractUIFrame)) {
			return;
		}
		this.arenaMode = true;
		this.hiddenForArena.clear();
		for (final UIFrame child : new ArrayList<>(((AbstractUIFrame) this.gameplayPanel).getChildFrames())) {
			if (!this.arenaFrames.contains(child) && child.isVisible()) {
				this.hiddenForArena.add(child);
				child.setVisible(false);
			}
		}
		final Runnable gameplayWrite = this.activeWrite;
		this.activeWrite = () -> {
			if (gameplayWrite != null) {
				gameplayWrite.run();
			}
			writeArena();
		};
		readArena();
		fit();
	}

	private void leaveArena() {
		if (!this.arenaMode) {
			return;
		}
		this.arenaMode = false;
		for (final UIFrame frame : this.arenaFrames) {
			frame.setVisible(false);
		}
		for (final UIFrame frame : this.hiddenForArena) {
			frame.setVisible(true);
		}
		this.hiddenForArena.clear();
	}

	private void readArena() {
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		final TouchHudLayoutStore store = TouchHudLayoutStore.Holder.get();
		ArenaSettings settings = router == null ? ArenaSettings.DEFAULTS : router.arenaSettings();
		if (store != null) {
			settings = settings.with(ArenaSetting.MULTIBOARD, store.arenaMultiboard() ? 1 : 0);
		}
		this.arenaBase = settings;
		this.arenaPending = settings;
		this.arenaPage = 0;
		this.arenaFilling = true;
		for (final ArenaRow row : this.arenaRows) {
			if (row.box != null) {
				row.box.setChecked(settings.on(row.setting));
			}
			if (row.slider != null) {
				row.slider.setValue(this.rootFrame, this.uiViewport,
						(settings.value(row.setting) - row.setting.min) / row.setting.step);
			}
		}
		showArenaPage();
	}

	private void writeArena() {
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		final TouchHudLayoutStore store = TouchHudLayoutStore.Holder.get();
		if (store != null) {
			for (final ArenaSetting setting : ArenaSetting.values()) {
				if (this.arenaPending.value(setting) != this.arenaBase.value(setting)) {
					store.saveArena(setting, this.arenaPending.value(setting));
				}
			}
		}
		if (router != null) {
			router.setArenaSettings(this.arenaPending);
		}
		this.arenaBase = this.arenaPending;
	}

	private void showArenaPage() {
		final ArenaOptions[] groups = ArenaOptions.values();
		this.arenaFilling = true;
		for (final ArenaRow row : this.arenaRows) {
			final boolean visible = row.page == this.arenaPage;
			setVisible(row.box, visible);
			setVisible(row.minus, visible);
			setVisible(row.plus, visible);
			setVisible(row.slider, visible);
			setVisible(row.label, visible);
			if ((row.slider != null) && visible) {
				// The thumb of a slider that was hidden sits where its bounds were last known, so it is put where the value is.
				row.slider.setValue(this.rootFrame, this.uiViewport,
						(this.arenaPending.value(row.setting) - row.setting.min) / row.setting.step);
			}
		}
		if (this.arenaStickButton != null) {
			this.arenaStickButton.setVisible(this.arenaPage == (groups.length - 1));
		}
		this.arenaTitle.setVisible(true);
		setVisible(this.arenaPrevious, true);
		setVisible(this.arenaNext, true);
		this.rootFrame.setText(this.arenaTitle, LauncherText.get(groups[this.arenaPage].label) + " ("
				+ (this.arenaPage + 1) + "/" + groups.length + ")");
		this.arenaFilling = false;
		showArenaEnabled();
	}

	/** The texts and the greying of the page's rows after one of its settings changed. */
	private final com.badlogic.gdx.graphics.Color arenaGreyed = new com.badlogic.gdx.graphics.Color(0.5f, 0.5f,
			0.5f, 1);

	private void showArenaEnabled() {
		if (this.arenaFilling) {
			return;
		}
		for (final ArenaRow row : this.arenaRows) {
			final ArenaSetting setting = row.setting;
			final boolean live = ArenaOptions.shown(setting, this.arenaPending);
			if (row.label != null) {
				if (row.labelColor == null) {
					row.labelColor = new com.badlogic.gdx.graphics.Color(row.label.getColor());
				}
				row.label.setColor(live ? row.labelColor : this.arenaGreyed);
			}
			if (row.box != null) {
				row.box.setEnabled(live);
				if (row.label != null) {
					this.rootFrame.setText(row.label, LauncherText.get(setting.label()));
				}
				continue;
			}
			final int value = this.arenaPending.value(setting);
			if (row.slider != null) {
				row.slider.setEnabled(live);
			}
			if (row.minus != null) {
				row.minus.setEnabled(live && (value > setting.min));
				row.plus.setEnabled(live && (value < setting.max));
				showButtonText(row.minus, "-");
				showButtonText(row.plus, "+");
			}
			this.rootFrame.setText(row.label,
					LauncherText.get(setting.label()) + ": " + LauncherText.get(ArenaOptions.unit(setting), value));
		}
		showButtonText(this.arenaPrevious, "<");
		showButtonText(this.arenaNext, ">");
		if (this.arenaStickButton != null) {
			showButtonText(this.arenaStickButton, LauncherText.get("options_arena_stick_edit"));
		}
	}

	private void showButtonText(final GlueTextButtonFrame button, final String text) {
		if ((button != null) && (button.getButtonText() instanceof StringFrame)) {
			this.rootFrame.setText((StringFrame) button.getButtonText(), text);
		}
	}

	private static void setVisible(final UIFrame frame, final boolean visible) {
		if (frame != null) {
			frame.setVisible(visible);
		}
	}

	/** The panel of a test build's debugging switches: the frames of the network panel are hidden and the switches added. */
	private void createDebuggingControls(final AbstractUIFrame panel) {
		for (final UIFrame child : panel.getChildFrames()) {
			child.setVisible(false);
		}
		this.debugPaths = addCheckBox(panel, "DebugPathsCheckBox", FramePoint.TOPLEFT, "NetworkPanel", 0.03f, -0.04f,
				"SMASH_DEBUG_PATHS", this.rootFrame.smashString("SMASH_DEBUG_PATHS", "Show paths of selected units"));
	}

	private void showDebuggingLabel() {
		if ((this.debuggingButton != null) && (this.debuggingButton.getButtonText() instanceof StringFrame)) {
			this.rootFrame.setText((StringFrame) this.debuggingButton.getButtonText(),
					this.rootFrame.smashString("SMASH_DEBUGGING", "Debugging"));
		}
	}

	private void readDebugging() {
		check(this.debugPaths, GameOptions.get().isDebugPaths());
	}

	private void writeDebugging() {
		final GameOptions options = GameOptions.get();
		options.setDebugPaths(checked(this.debugPaths, options.isDebugPaths()));
	}

	private void createVideoControls() {
		this.gamma = (ScrollBarFrame) frame("GammaSlider");
		this.vSync = (CheckBoxFrame) frame("VSyncCheckBox");
		if (GameOptions.isVSyncAdjustable()) {
			enable(this.vSync, true);
		}
		else {
			// The screen's own refresh always syncs here and the screen has one fixed mode, so these lines are left
			// out and the ones below move up.
			this.vSync = null;
			hide("VSyncLabel", "VSyncCheckBox", "WindowModeLabel", "EscOptionsWindowModeMenu");
			final UIFrame particlesLabel = frame("ParticlesLabel");
			final UIFrame gammaLabel = frame("GammaLabel");
			// The resolution line stays, as the performance display's, and takes the place the lines above it left.
			final UIFrame resolutionLabel = frame("ResolutionLabel");
			UIFrame above = gammaLabel;
			if ((resolutionLabel != null) && (gammaLabel != null)) {
				resolutionLabel.addSetPoint(new SetPoint(FramePoint.TOPLEFT, gammaLabel, FramePoint.BOTTOMLEFT, 0,
						GameUI.convertY(this.uiViewport, -0.03f)));
				above = resolutionLabel;
			}
			if ((particlesLabel != null) && (above != null)) {
				particlesLabel.addSetPoint(new SetPoint(FramePoint.TOPLEFT, above, FramePoint.BOTTOMLEFT, 0,
						GameUI.convertY(this.uiViewport, -0.03f)));
			}
		}
		setUpPopup("EscOptionsParticlesMenu", index -> this.particles = index);
		// The panel offers shadows on or off; the launcher's four qualities take its place, named as there.
		final PopupMenuFrame shadows = (PopupMenuFrame) frame("EscOptionsShadowsMenu");
		if ((shadows != null) && (shadows.getPopupMenuFrame() instanceof MenuFrame)) {
			final List<MenuItem> modes = new ArrayList<>();
			for (final String name : LauncherOptions.SHADOW_QUALITY.choices) {
				modes.add(new MenuItem(LauncherText.get(name), -2));
			}
			((MenuFrame) shadows.getPopupMenuFrame()).setItems(this.uiViewport, modes);
		}
		relabel("ShadowsLabel", "SMASH_SHADOW_QUALITY", "Shadow Quality:");
		relabel("GammaLabel", "SMASH_BRIGHTNESS", "Brightness:");
		setUpPopup("EscOptionsShadowsMenu", index -> this.unitShadows = index);
		if (GameOptions.isVSyncAdjustable()) {
			disablePopup("EscOptionsWindowModeMenu", this.rootFrame.getTemplates().getDecoratedString(
					Gdx.graphics.isFullscreen() ? "WINDOW_MODE_FULLSCREEN" : "WINDOW_MODE_WINDOWED"));
		}
		// The panel has no lines for these two; the lights and occlusion lines, which no setting backs, make room.
		final List<String> scales = new ArrayList<>();
		for (final int percent : GraphicsSettings.RENDER_SCALES) {
			scales.add(percent + "%");
		}
		if (RenderScaleStore.Holder.get() != null) {
			this.renderScaleMenu = reuseLine("EscOptionsLightsMenu", "LightsLabel",
					this.rootFrame.smashString("SMASH_RENDER_SCALE", "Render scale:"), scales,
					index -> this.renderScale = index);
		}
		else {
			disablePopup("EscOptionsLightsMenu", "");
		}
		final List<String> caps = new ArrayList<>();
		for (final int fps : LauncherOptions.FRAME_CAPS) {
			caps.add(fps == 0 ? this.rootFrame.smashString("SMASH_NO_LIMIT", "No limit") : fps + " FPS");
		}
		this.frameCapMenu = reuseLine("EscOptionsOcclusionMenu", "OcclusionLabel",
				this.rootFrame.smashString("SMASH_FRAME_RATE_LIMIT", "FPS limit:"), caps,
				index -> this.frameCap = index);
		// The resolution line, which shows what no setting backs, makes room for the performance display.
		this.perfIndicatorMenu = reuseLine("EscOptionsResolutionMenu", "ResolutionLabel",
				this.rootFrame.smashString("SMASH_PERF_INDICATOR", "Overlay:"),
				Arrays.asList(this.rootFrame.smashString("SMASH_PERF_OFF", "Off"),
						this.rootFrame.smashString("SMASH_PERF_FPS", "FPS only"),
						this.rootFrame.smashString("SMASH_PERF_FULL", "Detailed")),
				index -> this.perfIndicator = index);
		hide("ModelDetailLabel", "ModelDetailValue", "AnimQualityLabel", "AnimQualityValue", "TextureQualityLabel",
				"TextureQualityValue", "ResolutionValue", "SpellFilterLabel", "SpellFilterValue",
				"SpellDetailLabel", "SpellDetailValue", "GammaValue");
		addFireQualityLine();
	}

	/**
	 * The panel has no line for it either: one more, made from the definitions of the FPS limit line and placed under
	 * it, in the room the hidden lines leave.
	 */
	private void addFireQualityLine() {
		final UIFrame lastLabel = frame("OcclusionLabel");
		final UIFrame lastMenu = frame("EscOptionsOcclusionMenu");
		final FrameDefinition panel = this.rootFrame.getTemplates().getFrame("EscMenuOptionsPanel");
		final FrameDefinition labelDefinition = panel == null ? null : definition(panel, "OcclusionLabel");
		final FrameDefinition menuDefinition = panel == null ? null : definition(panel, "EscOptionsOcclusionMenu");
		if ((lastLabel == null) || (lastMenu == null) || (labelDefinition == null) || (menuDefinition == null)
				|| !(lastLabel.getParent() instanceof AbstractUIFrame)) {
			return;
		}
		final AbstractUIFrame videoPanel = (AbstractUIFrame) lastLabel.getParent();
		final FrameDefinition label = new FrameDefinition(labelDefinition.getFrameClass(),
				labelDefinition.getFrameType(), "SmashFireQualityLabel");
		label.inheritFrom(labelDefinition, true);
		final FrameDefinition menu = new FrameDefinition(menuDefinition.getFrameClass(), menuDefinition.getFrameType(),
				"SmashFireQualityMenu");
		menu.inheritFrom(menuDefinition, true);
		final UIFrame labelFrame = this.rootFrame.inflate(label, videoPanel, null,
				label.has("DecorateFileNames") || panel.has("DecorateFileNames"));
		final UIFrame menuFrame = this.rootFrame.inflate(menu, videoPanel, null,
				menu.has("DecorateFileNames") || panel.has("DecorateFileNames"));
		if (!(labelFrame instanceof StringFrame) || !(menuFrame instanceof PopupMenuFrame)
				|| !(((PopupMenuFrame) menuFrame).getPopupMenuFrame() instanceof MenuFrame)) {
			return;
		}
		// The lines above are as far apart as their own heights and this gap.
		final float gap = GameUI.convertY(this.uiViewport, -0.004f);
		labelFrame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, lastLabel, FramePoint.BOTTOMLEFT, 0, gap));
		menuFrame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, lastMenu, FramePoint.BOTTOMLEFT, 0, gap));
		videoPanel.add(labelFrame);
		videoPanel.add(menuFrame);
		this.rootFrame.setText((StringFrame) labelFrame, this.rootFrame.smashString("SMASH_FIRE_QUALITY",
				LauncherText.get(LauncherOptions.FIRE_QUALITY.label) + ":"));
		final List<MenuItem> levels = new ArrayList<>();
		for (final String name : LauncherOptions.FIRE_QUALITY.choices) {
			levels.add(new MenuItem(LauncherText.get(name), -2));
		}
		((MenuFrame) ((PopupMenuFrame) menuFrame).getPopupMenuFrame()).setItems(this.uiViewport, levels);
		this.fireQualityMenu = (PopupMenuFrame) menuFrame;
		setUpPopup("SmashFireQualityMenu", index -> this.fireQuality = index);
	}

	/** The definition of a frame of the panel, at any depth. */
	private static FrameDefinition definition(final FrameDefinition parent, final String name) {
		for (final FrameDefinition child : parent.getInnerFrames()) {
			if (name.equals(child.getName())) {
				return child;
			}
			final FrameDefinition found = definition(child, name);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/** A line of the panel under the launcher's name for its setting. */
	private void relabel(final String labelName, final String key, final String english) {
		final UIFrame label = frame(labelName);
		if (label instanceof StringFrame) {
			this.rootFrame.setText((StringFrame) label, this.rootFrame.smashString(key, english));
		}
	}

	private void createSoundControls() {
		this.sound = (CheckBoxFrame) frame("SoundCheckBox");
		this.soundVolume = (ScrollBarFrame) frame("SoundVolumeSlider");
		this.music = (CheckBoxFrame) frame("MusicCheckBox");
		this.musicVolume = (ScrollBarFrame) frame("MusicVolumeSlider");
		this.ambient = (CheckBoxFrame) frame("AmbientCheckBox");
		this.movement = (CheckBoxFrame) frame("MovementCheckBox");
		this.unit = (CheckBoxFrame) frame("UnitCheckBox");
		this.subtitles = (CheckBoxFrame) frame("SubtitlesCheckBox");
		// warsmash.ini can leave out music altogether.
		enable(this.music, this.enableMusic);
		enable(this.musicVolume, this.enableMusic);
		disableCheckBox("EnviroCheckBox");
		disableCheckBox("PositionalCheckBox");
		hide("ProviderLabel", "ProviderValue");
	}

	/** The panel differs between game data versions: older data has no frame for some of the controls. */
	private UIFrame frame(final String name) {
		return this.rootFrame.getFrameByName(name, 0);
	}

	private static void enable(final ScrollBarFrame slider, final boolean enabled) {
		if (slider != null) {
			slider.setEnabled(enabled);
		}
	}

	private static void enable(final CheckBoxFrame checkBox, final boolean enabled) {
		if (checkBox != null) {
			checkBox.setEnabled(enabled);
		}
	}

	private static void check(final CheckBoxFrame checkBox, final boolean checked) {
		if (checkBox != null) {
			checkBox.setChecked(checked);
		}
	}

	private static boolean checked(final CheckBoxFrame checkBox, final boolean absent) {
		return checkBox != null ? checkBox.isChecked() : absent;
	}

	private static int value(final ScrollBarFrame slider, final int absent) {
		return slider != null ? slider.getValue() : absent;
	}

	private void button(final String name, final Runnable action) {
		((GlueTextButtonFrame) frame(name)).setOnClick(action);
	}

	private void hide(final String... names) {
		for (final String name : names) {
			final UIFrame frame = frame(name);
			if (frame != null) {
				frame.setVisible(false);
			}
		}
	}

	private void disableCheckBox(final String name) {
		final CheckBoxFrame checkBox = (CheckBoxFrame) frame(name);
		enable(checkBox, false);
		check(checkBox, false);
	}

	private interface IndexListener {
		void selected(int index);
	}

	private void setUpPopup(final String name, final IndexListener listener) {
		final PopupMenuFrame popup = (PopupMenuFrame) frame(name);
		if (popup == null) {
			return;
		}
		this.popups.add(popup);
		popup.setMenuClickListener((button, index) -> {
			listener.selected(index);
			showPopupValue(popup, index);
		});
	}

	private void showPopupValue(final PopupMenuFrame popup, final int index) {
		if (popup == null) {
			return;
		}
		final MenuFrame menu = (MenuFrame) popup
				.getPopupMenuFrame();
		setPopupTitle(popup, menu.getMenuItem(index).getText());
	}

	private void setPopupTitle(final PopupMenuFrame popup, final String text) {
		this.rootFrame.setText((StringFrame) ((GlueTextButtonFrame) popup.getPopupTitleFrame()).getButtonText(), text);
	}

	/** A line of the panel that offers no choice, turned into one with these values; null when the data lacks it. */
	private PopupMenuFrame reuseLine(final String popupName, final String labelName, final String label,
			final List<String> values, final IndexListener listener) {
		final PopupMenuFrame popup = (PopupMenuFrame) frame(popupName);
		if ((popup == null) || !(popup.getPopupMenuFrame() instanceof MenuFrame)) {
			return null;
		}
		final UIFrame labelFrame = frame(labelName);
		if (labelFrame instanceof StringFrame) {
			this.rootFrame.setText((StringFrame) labelFrame, label);
		}
		final List<MenuItem> items = new ArrayList<>();
		for (final String value : values) {
			items.add(new MenuItem(value, -2));
		}
		((MenuFrame) popup.getPopupMenuFrame()).setItems(this.uiViewport, items);
		setUpPopup(popupName, listener);
		return popup;
	}

	private void disablePopup(final String name, final String shownValue) {
		final PopupMenuFrame popup = (PopupMenuFrame) frame(name);
		if (popup == null) {
			return;
		}
		popup.setEnabled(false);
		((GlueTextButtonFrame) popup.getPopupTitleFrame()).setEnabled(false);
		setPopupTitle(popup, shownValue);
	}

	private void showOptionsPanel() {
		closePopups();
		leaveArena();
		if (this.activePanel != null) {
			this.activePanel.setVisible(false);
		}
		this.bottomPanel.setVisible(false);
		this.activePanel = this.optionsPanel;
		this.activeWrite = null;
		this.optionsPanel.setVisible(true);
		showDebuggingLabel();
		fit();
	}

	private void openGameplay() {
		showPanel(this.gameplayPanel, this::readGameplay, this::writeGameplay);
	}

	private void openVideo() {
		showPanel(this.videoPanel, this::readVideo, this::writeVideo);
	}

	private void openSound() {
		showPanel(this.soundPanel, this::readSound, this::writeSound);
	}

	private void showPanel(final UIFrame subPanel, final Runnable read, final Runnable write) {
		this.optionsPanel.setVisible(false);
		this.activePanel = subPanel;
		this.activeWrite = write;
		subPanel.setVisible(true);
		this.bottomPanel.setVisible(true);
		fit();
		read.run();
		fit();
	}

	private void fit() {
		// The two touch buttons take two lines under the usual ones, so the gameplay panel is taller with them.
		final float extra = (this.touchRows && (this.activePanel == this.gameplayPanel)) ? TOUCH_ROWS_HEIGHT : 0;
		this.optionsPanel.setHeight(GameUI.convertY(this.uiViewport, PANEL_HEIGHT + extra));
		SavedGameDialog.fit(this.holder, this.backdrop, this.optionsPanel, this.rootFrame, this.uiViewport);
	}

	private void accept() {
		final GameOptions options = GameOptions.get();
		this.activeWrite.run();
		options.save();
		options.apply();
		this.host.applied();
		showOptionsPanel();
	}

	private void setSlider(final ScrollBarFrame slider, final int value) {
		if (slider != null) {
			slider.setValue(this.rootFrame, this.uiViewport, value);
		}
	}

	private void readGameplay() {
		final GameOptions options = GameOptions.get();
		// The labels are set again with the panel on view, where the text of a button made in a hidden panel shows.
		if (this.schemeButton != null) {
			showTouchScheme(this.schemeButton);
		}
		if ((this.arenaButton != null) && (this.arenaButton.getButtonText() instanceof StringFrame)) {
			this.rootFrame.setText((StringFrame) this.arenaButton.getButtonText(), LauncherText.get("options_arena_open"));
		}
		setSlider(this.mouseScroll, options.getMouseScroll());
		setSlider(this.keyScroll, options.getKeyboardScroll());
		check(this.mouseScrollDisable, options.isMouseScrollDisabled());
		check(this.tooltips, options.isEnhancedTooltips());
		check(this.healthBars, options.isAlwaysShowStatusBars());
		check(this.formationToggle, options.isFormationToggle());
		check(this.cinematicPortraits, options.isCinematicPortraits());
		check(this.newHeroBars, options.isNewHeroBars());
	}

	private void writeGameplay() {
		final GameOptions options = GameOptions.get();
		options.setMouseScroll(value(this.mouseScroll, options.getMouseScroll()));
		options.setKeyboardScroll(value(this.keyScroll, options.getKeyboardScroll()));
		options.setMouseScrollDisabled(checked(this.mouseScrollDisable, options.isMouseScrollDisabled()));
		options.setEnhancedTooltips(checked(this.tooltips, options.isEnhancedTooltips()));
		options.setAlwaysShowStatusBars(checked(this.healthBars, options.isAlwaysShowStatusBars()));
		options.setFormationToggle(checked(this.formationToggle, options.isFormationToggle()));
		options.setCinematicPortraits(checked(this.cinematicPortraits, options.isCinematicPortraits()));
		options.setNewHeroBars(checked(this.newHeroBars, options.isNewHeroBars()));
	}

	private void readVideo() {
		final GameOptions options = GameOptions.get();
		setSlider(this.gamma, options.getGamma());
		check(this.vSync, options.isVSync());
		this.particles = options.getParticles();
		this.fireQuality = options.getFireQuality();
		showPopupValue(this.fireQualityMenu, this.fireQuality);
		this.unitShadows = options.shownShadowQuality();
		showPopupValue((PopupMenuFrame) frame("EscOptionsParticlesMenu"), this.particles);
		showPopupValue((PopupMenuFrame) frame("EscOptionsShadowsMenu"), this.unitShadows);
		final RenderScaleStore store = RenderScaleStore.Holder.get();
		if ((store != null) && (this.renderScaleMenu != null)) {
			this.renderScale = GraphicsSettings.renderScaleChoice(store.percent());
			showPopupValue(this.renderScaleMenu, this.renderScale);
		}
		if (this.frameCapMenu != null) {
			this.frameCap = LauncherOptions.frameCapChoice(options.getFrameCap());
			showPopupValue(this.frameCapMenu, this.frameCap);
		}
		if (this.perfIndicatorMenu != null) {
			this.perfIndicator = options.getPerfIndicator();
			showPopupValue(this.perfIndicatorMenu, this.perfIndicator);
		}
	}

	private void writeVideo() {
		final GameOptions options = GameOptions.get();
		options.setGamma(value(this.gamma, options.getGamma()));
		options.setVSync(checked(this.vSync, options.isVSync()));
		options.setParticles(this.particles);
		if (this.fireQualityMenu != null) {
			options.setFireQuality(this.fireQuality);
		}
		if (this.unitShadows != options.shownShadowQuality()) {
			options.setShadowQuality(this.unitShadows);
		}
		final RenderScaleStore store = RenderScaleStore.Holder.get();
		if ((store != null) && (this.renderScaleMenu != null)) {
			final int percent = GraphicsSettings.RENDER_SCALES[this.renderScale];
			if (percent != GraphicsSettings.RENDER_SCALES[GraphicsSettings.renderScaleChoice(store.percent())]) {
				store.set(percent);
			}
		}
		if (this.frameCapMenu != null) {
			options.setFrameCap(LauncherOptions.FRAME_CAPS[this.frameCap]);
		}
		if (this.perfIndicatorMenu != null) {
			options.setPerfIndicator(this.perfIndicator);
		}
	}

	private void readSound() {
		final GameOptions options = GameOptions.get();
		check(this.sound, options.isSound());
		setSlider(this.soundVolume, options.getSoundVolume());
		check(this.music, options.isMusic());
		setSlider(this.musicVolume, options.getMusicVolume());
		check(this.ambient, options.isAmbientSounds());
		check(this.movement, options.isMovementSounds());
		check(this.unit, options.isUnitSounds());
		check(this.subtitles, options.isSubtitles());
	}

	private void writeSound() {
		final GameOptions options = GameOptions.get();
		options.setSound(checked(this.sound, options.isSound()));
		options.setSoundVolume(value(this.soundVolume, options.getSoundVolume()));
		options.setMusic(checked(this.music, options.isMusic()));
		options.setMusicVolume(value(this.musicVolume, options.getMusicVolume()));
		options.setAmbientSounds(checked(this.ambient, options.isAmbientSounds()));
		options.setMovementSounds(checked(this.movement, options.isMovementSounds()));
		options.setUnitSounds(checked(this.unit, options.isUnitSounds()));
		options.setSubtitles(checked(this.subtitles, options.isSubtitles()));
	}
}
