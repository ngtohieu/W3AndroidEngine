package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Locale;

/**
 * Frame files for the windows of a game, made for the tests: the frames the engine asks for by name, about as large as
 * windows of such games are. The places inside a window that the game data gives are made up here, so a test only says
 * something about where the engine puts the window and what the engine adds to it or moves in it.
 */
final class WindowFrames {
	static final float BUTTON_HEIGHT = 0.033f;
	private static final String FONT = "FrameFont \"MasterFont\", 0.011, \"\", ";

	private final StringBuilder text = new StringBuilder();

	private WindowFrames() {
	}

	static String all(final float saveWindowHeight) {
		return all(saveWindowHeight, false);
	}

	/** @param loose the save window's container has no place, what is in it hangs on the panel, as older files have it */
	static String all(final float saveWindowHeight, final boolean loose) {
		final WindowFrames frames = new WindowFrames();
		frames.templates();
		frames.menu();
		frames.savedGames(saveWindowHeight, loose);
		frames.options();
		frames.chat();
		frames.log();
		frames.allies();
		frames.scores();
		frames.replay();
		frames.cinematic();
		return frames.text.toString();
	}

	private void add(final String format, final Object... values) {
		this.text.append(String.format(Locale.ROOT, format, values)).append('\n');
	}

	private void open(final String type, final String name, final float width, final float height) {
		add("Frame \"%s\" \"%s\" { Width %s, Height %s,", type, name, width, height);
	}

	private void close() {
		add("}");
	}

	private static String at(final String panel, final float x, final float y) {
		return String.format(Locale.ROOT, "SetPoint TOPLEFT, \"%s\", TOPLEFT, %s, %s,", panel, x, -y);
	}

	private void label(final String name, final String panel, final float x, final float y, final float width) {
		add("Frame \"TEXT\" \"%s\" { Width %s, Height 0.02, %s %s }", name, width, FONT, at(panel, x, y));
	}

	private void button(final String name, final String panel, final float x, final float y, final float width) {
		add("Frame \"GLUETEXTBUTTON\" \"%s\" { Width %s, Height %s, ButtonText \"%sText\", %s", name, width, BUTTON_HEIGHT,
				name, at(panel, x, y));
		add("  Frame \"TEXT\" \"%sText\" { %s } }", name, FONT);
	}

	private void check(final String name, final String panel, final float x, final float y) {
		add("Frame \"GLUECHECKBOX\" \"%s\" { Width 0.024, Height 0.024, %s }", name, at(panel, x, y));
	}

	private void slider(final String name, final String panel, final float x, final float y) {
		add("Frame \"SLIDER\" \"%s\" { Width 0.2, Height 0.015, SliderMinValue 0, SliderMaxValue 100, SliderStepSize 1,"
				+ " SliderLayoutHorizontal, %s }", name, at(panel, x, y));
	}

	/** Upright, with its arrows and its thumb, and without a place, as the original's window files have them. */
	private void scrollBar(final String name, final float height) {
		add("Frame \"SCROLLBAR\" \"%s\" { Width 0.012, Height %s, SliderLayoutVertical, SliderMinValue 0, SliderMaxValue 100,"
				+ " SliderStepSize 10, ScrollBarIncButtonFrame \"%sUp\", ScrollBarDecButtonFrame \"%sDown\","
				+ " SliderThumbButtonFrame \"%sThumb\",", name, height, name, name, name);
		for (final String part : new String[] { "Up", "Down", "Thumb" }) {
			add("  Frame \"BUTTON\" \"%s%s\" { Width 0.012, Height 0.012, }", name, part);
		}
		close();
	}

	private void popup(final String name, final String panel, final float x, final float y, final float width) {
		add("Frame \"POPUPMENU\" \"%s\" { Width %s, Height 0.026, PopupButtonInset 0.01, PopupTitleFrame \"%sTitle\","
				+ " PopupMenuFrame \"%sList\", %s", name, width, name, name, at(panel, x, y));
		add("  Frame \"GLUETEXTBUTTON\" \"%sTitle\" { Width %s, Height 0.026, ButtonText \"%sTitleText\",", name,
				width - 0.02f, name);
		add("    Frame \"TEXT\" \"%sTitleText\" { %s } }", name, FONT);
		add("  Frame \"MENU\" \"%sList\" { %s MenuItemHeight 0.014, MenuBorder 0.009,"
				+ " MenuItem \"LOW\", -2, MenuItem \"MEDIUM\", -2, MenuItem \"HIGH\", -2, } }", name, FONT);
	}

	private void textArea(final String name, final String panel, final float x, final float y, final float width,
			final float height) {
		add("Frame \"BACKDROP\" \"%sBackdrop\" { Width %s, Height %s, %s", name, width, height, at(panel, x, y));
		add("  Frame \"TEXTAREA\" \"%s\" { %s TextAreaLineHeight 0.013, TextAreaMaxLines 128,", name, FONT);
		add("    SetPoint TOPLEFT, \"%sBackdrop\", TOPLEFT, 0.01, -0.01, Width %s, Height %s,", name, width - 0.02f,
				height - 0.02f);
		add("    TextAreaScrollBar \"%sBar\", Frame \"SCROLLBAR\" \"%sBar\" { Width 0.012, } } }", name, name);
	}

	private void templates() {
		add("Frame \"BACKDROP\" \"EscMenuBackdrop\" { }");
		add("Frame \"GLUETEXTBUTTON\" \"EscMenuButtonTemplate\" { Width 0.24, Height %s, }", BUTTON_HEIGHT);
		add("Frame \"TEXT\" \"EscMenuButtonTextTemplate\" { %s }", FONT);
		add("Frame \"GLUECHECKBOX\" \"EscMenuCheckBoxTemplate\" { Width 0.024, Height 0.024, }");
		add("Frame \"TEXT\" \"EscMenuLabelTextTemplate\" { %s }", FONT);
		add("Frame \"TEXT\" \"EscMenuSaveDialogTextTemplate\" { %s }", FONT);
		add("Frame \"SLIDER\" \"EscMenuSliderTemplate\" { Width 0.2, Height 0.015, SliderMinValue 0, SliderMaxValue 100,"
				+ " SliderStepSize 1, SliderLayoutHorizontal, }");
	}

	private void column(final String panel, final float height, final String... buttons) {
		open("FRAME", panel, 0.288f, height);
		add("SetPoint TOP, \"EscMenuMainPanel\", TOP, 0, 0,");
		float y = 0.03f;
		for (final String button : buttons) {
			button(button, panel, 0.024f, y, 0.24f);
			y += BUTTON_HEIGHT + 0.002f;
		}
		close();
	}

	private void menu() {
		add("Frame \"FRAME\" \"EscMenuMainPanel\" { SetAllPoints,");
		column("MainPanel", 0.384f, "PauseButton", "SaveGameButton", "LoadGameButton", "OptionsButton", "HelpButton",
				"TipsButton", "EndGameButton");
		this.text.setLength(this.text.lastIndexOf("}"));
		add("Frame \"GLUETEXTBUTTON\" \"ReturnButton\" { Width 0.24, Height %s, SetPoint BOTTOM, \"MainPanel\", BOTTOM, 0, 0.03, } }",
				BUTTON_HEIGHT);
		column("EndGamePanel", 0.384f, "RestartButton", "QuitButton", "ExitButton", "PreviousButton");
		column("ConfirmQuitPanel", 0.2f, "ConfirmQuitQuitButton", "ConfirmQuitCancelButton");
		open("FRAME", "HelpPanel", 0.384f, 0.432f);
		add("SetPoint TOP, \"EscMenuMainPanel\", TOP, 0, 0,");
		textArea("HelpTextArea", "HelpPanel", 0.03f, 0.05f, 0.32f, 0.3f);
		button("HelpOKButton", "HelpPanel", 0.12f, 0.37f, 0.14f);
		close();
		open("FRAME", "TipsPanel", 0.384f, 0.432f);
		add("SetPoint TOP, \"EscMenuMainPanel\", TOP, 0, 0,");
		textArea("TipsTextArea", "TipsPanel", 0.03f, 0.05f, 0.32f, 0.3f);
		button("TipsBackButton", "TipsPanel", 0.03f, 0.37f, 0.1f);
		button("TipsNextButton", "TipsPanel", 0.135f, 0.37f, 0.1f);
		button("TipsOKButton", "TipsPanel", 0.24f, 0.37f, 0.1f);
		close();
		close();
	}

	private void savedGames(final float height, final boolean loose) {
		final String window = loose ? "EscMenuSaveGamePanel" : "EscMenuSaveLoadContainer";
		final float buttons = height - 0.03f - BUTTON_HEIGHT;
		final float box = buttons - 0.04f;
		add("Frame \"FRAME\" \"EscMenuSaveGamePanel\" { SetAllPoints,");
		open("FRAME", "EscMenuSaveLoadContainer", 0.384f, height);
		if (!loose) {
			add("SetPoint TOP, \"EscMenuSaveGamePanel\", TOP, 0, 0,");
		}
		add("Frame \"FRAME\" \"SaveAndLoad\" { SetAllPoints,");
		add("Frame \"FRAME\" \"FileListFrame\" { Width 0.33, Height %s, %s } }", box - 0.06f,
				at(window, 0.027f, 0.05f));
		add("Frame \"FRAME\" \"LoadOnly\" { SetAllPoints,");
		label("LoadGameTitleText", window, 0.1f, 0.025f, 0.2f);
		button("LoadGameLoadButton", window, 0.06f, buttons, 0.12f);
		button("LoadGameCancelButton", window, 0.2f, buttons, 0.12f);
		add("}");
		add("Frame \"FRAME\" \"SaveOnly\" { SetAllPoints,");
		add("Frame \"EDITBOX\" \"SaveGameFileEditBox\" { Width 0.33, Height 0.033, EditTextFrame \"SaveGameFileEditBoxText\","
				+ " EditBorderSize 0.009, %s Frame \"TEXT\" \"SaveGameFileEditBoxText\" { %s } }",
				at(window, 0.027f, box), FONT);
		button("SaveGameSaveButton", window, 0.027f, buttons, 0.1f);
		button("SaveGameDeleteButton", window, 0.14f, buttons, 0.1f);
		button("SaveGameCancelButton", window, 0.253f, buttons, 0.1f);
		add("} }");
		question("Overwrite");
		question("Delete");
		close();
	}

	private void question(final String name) {
		final String panel = "EscMenu" + name + "Container";
		open("FRAME", panel, 0.288f, 0.2f);
		add("SetPoint TOP, \"EscMenuSaveGamePanel\", TOP, 0, 0,");
		add("Frame \"FRAME\" \"%sOnly\" { SetAllPoints,", name);
		label(name + "MessageText", panel, 0.03f, 0.04f, 0.22f);
		button(name + name + "Button", panel, 0.03f, 0.13f, 0.11f);
		button(name + "CancelButton", panel, 0.15f, 0.13f, 0.11f);
		add("} }");
	}

	private void options() {
		add("Frame \"FRAME\" \"EscMenuOptionsPanel\" { SetAllPoints,");
		add("Frame \"FRAME\" \"OptionsPanel\" { SetPoint TOP, \"EscMenuOptionsPanel\", TOP, 0, 0,");
		float y = 0.03f;
		for (final String button : new String[] { "GameplayButton", "VideoButton", "SoundButton", "NetworkButton",
				"OptionsPreviousButton" }) {
			button(button, "OptionsPanel", 0.024f, y, 0.24f);
			y += BUTTON_HEIGHT + 0.004f;
		}
		close();
		add("Frame \"FRAME\" \"GameplayPanel\" { SetAllPoints,");
		slider("GameSpeedSlider", "OptionsPanel", 0.024f, 0.04f);
		slider("MouseScrollSlider", "OptionsPanel", 0.024f, 0.075f);
		check("MouseScrollDisable", "OptionsPanel", 0.024f, 0.095f);
		slider("KeyScrollSlider", "OptionsPanel", 0.024f, 0.14f);
		check("TooltipsCheckBox", "OptionsPanel", 0.024f, 0.16f);
		check("SubgroupCheckBox", "OptionsPanel", 0.024f, 0.184f);
		check("FormationToggleCheckBox", "OptionsPanel", 0.024f, 0.208f);
		check("HealthBarsCheckBox", "OptionsPanel", 0.024f, 0.232f);
		close();
		add("Frame \"FRAME\" \"VideoPanel\" { SetAllPoints,");
		label("GammaLabel", "OptionsPanel", 0.024f, 0.03f, 0.1f);
		slider("GammaSlider", "OptionsPanel", 0.024f, 0.05f);
		y = 0.08f;
		for (final String line : new String[] { "Resolution", "Particles", "Shadows", "Lights", "Occlusion" }) {
			label(line + "Label", "OptionsPanel", 0.024f, y, 0.1f);
			popup("EscOptions" + line + "Menu", "OptionsPanel", 0.124f, y, 0.14f);
			y += 0.03f;
		}
		close();
		add("Frame \"FRAME\" \"SoundPanel\" { SetAllPoints,");
		y = 0.03f;
		for (final String line : new String[] { "Sound", "Music", "Ambient", "Movement", "Unit", "Subtitles" }) {
			check(line + "CheckBox", "OptionsPanel", 0.024f, y);
			y += 0.026f;
		}
		slider("SoundVolumeSlider", "OptionsPanel", 0.024f, y + 0.01f);
		slider("MusicVolumeSlider", "OptionsPanel", 0.024f, y + 0.04f);
		close();
		// Without a place or a size, as the panels of the pages are in the game data.
		add("Frame \"FRAME\" \"NetworkPanel\" { }");
		add("Frame \"FRAME\" \"BottomButtonPanel\" { SetAllPoints,");
		for (final String button : new String[] { "OptionsOKButton", "OptionsCancelButton" }) {
			add("Frame \"GLUETEXTBUTTON\" \"%s\" { Width 0.11, Height %s, ButtonText \"%sText\","
					+ " SetPoint BOTTOMLEFT, \"OptionsPanel\", BOTTOMLEFT, %s, 0.025,", button, BUTTON_HEIGHT, button,
					button.equals("OptionsOKButton") ? 0.03f : 0.15f);
			add("Frame \"TEXT\" \"%sText\" { %s } }", button, FONT);
		}
		add("} }");
	}

	private void chat() {
		open("FRAME", "ChatDialog", 0.45f, 0.5f);
		check("ChatPlayerRadioButton", "ChatDialog", 0.03f, 0.05f);
		popup("ChatPlayerMenu", "ChatDialog", 0.2f, 0.05f, 0.2f);
		check("ChatAlliesRadioButton", "ChatDialog", 0.03f, 0.08f);
		check("ChatObserversRadioButton", "ChatDialog", 0.03f, 0.11f);
		check("ChatEveryoneRadioButton", "ChatDialog", 0.03f, 0.14f);
		textArea("ChatHistoryDisplay", "ChatDialog", 0.03f, 0.18f, 0.39f, 0.25f);
		button("ChatAcceptButton", "ChatDialog", 0.15f, 0.445f, 0.15f);
		close();
	}

	private void log() {
		open("FRAME", "LogDialog", 0.5f, 0.45f);
		textArea("LogArea", "LogDialog", 0.03f, 0.03f, 0.44f, 0.34f);
		button("LogOkButton", "LogDialog", 0.18f, 0.39f, 0.14f);
		close();
	}

	private void allies() {
		open("FRAME", "AllianceDialog", 0.5f, 0.48f);
		check("AlliedVictoryCheckBox", "AllianceDialog", 0.03f, 0.39f);
		scrollBar("AllianceDialogScrollBar", 0.3f);
		button("AllianceAcceptButton", "AllianceDialog", 0.12f, 0.42f, 0.12f);
		button("AllianceCancelButton", "AllianceDialog", 0.26f, 0.42f, 0.12f);
		close();
		open("FRAME", "AllianceSlot", 0.45f, 0.024f);
		add("Frame \"BACKDROP\" \"ColorBackdrop\" { Width 0.02, Height 0.02, %s }", at("AllianceSlot", 0, 0));
		label("PlayerNameLabel", "AllianceSlot", 0.025f, 0, 0.15f);
		check("AllyCheckBox", "AllianceSlot", 0.18f, 0);
		check("VisionCheckBox", "AllianceSlot", 0.22f, 0);
		check("UnitsCheckBox", "AllianceSlot", 0.26f, 0);
		for (final String kind : new String[] { "Gold", "Lumber" }) {
			add("Frame \"BACKDROP\" \"%sBackdrop\" { Width 0.07, Height 0.022, %s Frame \"TEXT\" \"%sText\" { %s } }", kind,
					at("AllianceSlot", kind.equals("Gold") ? 0.295f : 0.37f, 0), kind, FONT);
		}
		close();
	}

	private void scores() {
		add("Frame \"FRAME\" \"ScoreScreenFrame\" { ");
		for (final String model : new String[] { "ScoreScreenRaceArt", "ScoreScreenBackground", "ScoreScreenPageTab" }) {
			add("Frame \"SPRITE\" \"%s\" { }", model);
		}
		add("Frame \"SPRITE\" \"ScoreScreenBarTop\" { Width 0.74, Height 0.0373, %s }", at("ScoreScreenFrame", 0.03f, 0.11f));
		for (int tab = 0; tab < 4; tab++) {
			add("Frame \"GLUEBUTTON\" \"ScoreScreenTabButton%s\" { Width 0.15, Height 0.035, %s }", tab,
					at("ScoreScreenFrame", 0.05f + (tab * 0.17f), 0.02f));
			label("ScoreScreenTabText" + tab, "ScoreScreenFrame", 0.05f + (tab * 0.17f), 0.02f, 0.15f);
		}
		label("ScoreScreenTabTextSelected", "ScoreScreenFrame", 0, 0, 0.15f);
		label("ScoreScreenElapsedTimeValue", "ScoreScreenFrame", 0.03f, 0.57f, 0.1f);
		for (int columns = 4; columns <= 5; columns++) {
			add("Frame \"FRAME\" \"ScoreScreen%sColumnFrame\" { SetAllPoints,", columns);
			for (int i = 0; i < columns; i++) {
				add("Frame \"GLUECHECKBOX\" \"ScoreScreen%sColumnButton%s\" { Width 0.09, Height 0.03, %s }", columns, i,
						at("ScoreScreenFrame", 0.24f + (i * (0.54f / columns)), 0.076f));
			}
			close();
		}
		add("Frame \"GLUEBUTTON\" \"ScoreScreenTeamColorButton\" { Width 0.033, Height 0.033, %s }",
				at("ScoreScreenFrame", 0.15f, 0.55f));
		add("Frame \"GLUECHECKBOX\" \"ScoreScreenTeamsButton\" { Width 0.09, Height 0.03, %s }",
				at("ScoreScreenFrame", 0.05f, 0.076f));
		button("ScoreScreenSaveReplayButton", "ScoreScreenFrame", 0.4f, 0.55f, 0.15f);
		button("ScoreScreenReplaySavedButton", "ScoreScreenFrame", 0.4f, 0.55f, 0.15f);
		button("ScoreScreenOkButton", "ScoreScreenFrame", 0.6f, 0.55f, 0.15f);
		add("Frame \"SCROLLBAR\" \"ScoreScreenScrollBar\" { Width 0.012, Height 0.38, SliderMinValue 0, SliderMaxValue 100,"
				+ " SliderStepSize 1, SliderLayoutVertical, %s }", at("ScoreScreenFrame", 0.78f, 0.11f));
		close();
	}

	private void cinematic() {
		add("Frame \"FRAME\" \"CinematicPanel\" { SetAllPoints,");
		for (final String border : new String[] { "CinematicTopBorder", "CinematicBottomBorder", "HDCinematicBackground" }) {
			add("Frame \"BACKDROP\" \"%s\" { Height 0.13, }", border);
		}
		add("Frame \"FRAME\" \"CinematicScenePanel\" { SetAllPoints,");
		add("Frame \"FRAME\" \"CinematicPortraitContainer\" { SetAllPoints,");
		for (final String picture : new String[] { "CinematicPortraitBackground", "CinematicPortraitCover",
				"HDCinematicPortraitCover" }) {
			add("Frame \"BACKDROP\" \"%s\" { Width 0.12, Height 0.12, SetPoint BOTTOMLEFT, \"CinematicPanel\", BOTTOMLEFT,"
					+ " 0.02, 0.01, }", picture);
		}
		add("Frame \"SPRITE\" \"CinematicPortrait\" { Width 0.08, Height 0.08, SetPoint BOTTOMLEFT, \"CinematicPanel\","
				+ " BOTTOMLEFT, 0.04, 0.03, } }");
		add("Frame \"TEXT\" \"CinematicSpeakerText\" { %s }", FONT);
		add("Frame \"TEXT\" \"CinematicDialogueText\" { %s } } }", FONT);
	}

	private void replay() {
		add("Frame \"SIMPLEFRAME\" \"SimpleReplayPanel\" { SetAllPoints,");
		for (final String name : new String[] { "ReplayVisionLabel", "ReplayElapsedTimeLabel", "ReplayElapsedTime",
				"ReplaySpeedAtLabel", "ReplaySpeedMultiplier", "ReplaySpeedLabel" }) {
			add("Frame \"TEXT\" \"%s\" { %s Text \"A replay's text\", }", name, FONT);
		}
		add("Frame \"TEXT\" \"ReplayFogString\" { %s Text \"Fog\", %s }", FONT, at("SimpleReplayPanel", 0.026f, 0.064f));
		add("Frame \"TEXT\" \"ReplayCameraString\" { %s Text \"Camera\", %s }", FONT,
				at("SimpleReplayPanel", 0.108f, 0.064f));
		add("Frame \"SIMPLESTATUSBAR\" \"ReplayStatusBar\" { Width 0.15, Height 0.01, %s }",
				at("SimpleReplayPanel", 0.01f, 0.05f));
		popup("ReplayVisionMenu", "SimpleReplayPanel", 0.005f, 0.012f, 0.16f);
		add("Frame \"SIMPLECHECKBOX\" \"ReplayFogCheckBox\" { Width 0.016, Height 0.016, %s }",
				at("SimpleReplayPanel", 0.008f, 0.066f));
		add("Frame \"SIMPLECHECKBOX\" \"ReplayCameraCheckBox\" { Width 0.016, Height 0.016, %s }",
				at("SimpleReplayPanel", 0.09f, 0.066f));
		close();
	}
}
