package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.util.Locale;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.RenderScaleStore;
import com.etheller.warsmash.launcher.SavedMaps;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelState;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameClass;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.SetPointDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.StringFrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

/**
 * The upper part of the console: the resource bar, the upper buttons with their dialogs and
 * chat, the clock, and the game menu with saving, loading and restarting.
 */
final class MeleeUIMenus {
	private FocusableFrame chatFocus;
	private SimpleButtonFrame menuButton;
	private SimpleButtonFrame alliesButton;
	private boolean questsButtonAvailable = true;
	private boolean alliesButtonAvailable = true;
	private boolean upperBarLocked;
	private SimpleButtonFrame chatButton;
	private boolean savingFromMenu;
	private Runnable closeMenuAction;
	private GlueTextButtonFrame[] escMenuButtons;
	private Runnable escMenuBackAction;

	final MeleeUI ui;
	private int shownGold = Integer.MIN_VALUE;
	private int shownLumber = Integer.MIN_VALUE;
	private int shownFoodUsed = Integer.MIN_VALUE;
	private int shownFoodCap = Integer.MIN_VALUE;

	final UpkeepNotice upkeepNotice;

	MeleeUIMenus(final MeleeUI ui) {
		this.ui = ui;
		this.upkeepNotice = new UpkeepNotice(ui);
	}

	void createTopBar() {
		// Resource bar is a 3 part bar with Gold, Lumber, and Food.
		// Its template does not specify where to put it, so we must
		// put it in the "TOPRIGHT" corner.
		this.ui.resourceBar = this.ui.rootFrame.createSimpleFrame("ResourceBarFrame", this.ui.consoleUI, 0);
		this.ui.resourceBar.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this.ui.consoleUI, FramePoint.TOPRIGHT, 0,
				0));
		this.ui.resourceBarGoldText = (StringFrame) this.ui.rootFrame.getFrameByName("ResourceBarGoldText", 0);
		goldChanged();
		this.ui.resourceBarLumberText = (StringFrame) this.ui.rootFrame.getFrameByName("ResourceBarLumberText", 0);
		lumberChanged();
		this.ui.resourceBarSupplyText = (StringFrame) this.ui.rootFrame.getFrameByName("ResourceBarSupplyText", 0);
		foodChanged();
		this.ui.resourceBarUpkeepText = (StringFrame) this.ui.rootFrame.getFrameByName("ResourceBarUpkeepText", 0);
		upkeepChanged();
		this.ui.resourceBarSupplyText.setWidth(this.ui.resourceBarUpkeepText.getAssignedWidth());
		this.ui.resourceBarLumberText.setWidth(this.ui.resourceBarUpkeepText.getAssignedWidth());
		this.ui.resourceBarGoldText.setWidth(this.ui.resourceBarUpkeepText.getAssignedWidth());

		this.ui.upperButtonBar = this.ui.rootFrame.createSimpleFrame("UpperButtonBarFrame", this.ui.consoleUI, 0);
		this.ui.upperButtonBar.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.ui.consoleUI, FramePoint.TOPLEFT, 0,
				0));

		this.ui.questsButton = (SimpleButtonFrame) this.ui.rootFrame.getFrameByName("UpperButtonBarQuestsButton", 0);
		this.ui.questDialog = new MeleeQuestDialog(this.ui.rootFrame, this.ui.uiViewport,
				this.ui.war3MapViewer.simulation.getQuestLog(), this.ui.war3MapViewer::whileSimulationHeld);
		this.ui.questDialog.setIdleHold(this.ui.war3MapViewer::tryWhileSimulationHeld);
		this.ui.questsButton.setOnClick(this::toggleQuestDialog);
		this.menuButton = (SimpleButtonFrame) this.ui.rootFrame.getFrameByName("UpperButtonBarMenuButton", 0);
		this.alliesButton = (SimpleButtonFrame) this.ui.rootFrame.getFrameByName("UpperButtonBarAlliesButton", 0);
		this.ui.allianceDialog = new MeleeAllianceDialog(this.ui.rootFrame, this.ui.uiViewport,
				this.ui.war3MapViewer.simulation, this.ui.localPlayer, this.ui.war3MapViewer.isCampaignGame(),
				this.ui.unitOrderListener);
		this.ui.allianceDialog.setSimulationHold(this.ui.war3MapViewer::whileSimulationHeld,
				this.ui.war3MapViewer::isSimulationThreaded);
		this.ui.allianceDialog.setAvailabilityHold(this.ui.war3MapViewer::tryWhileSimulationHeld);
		this.ui.scoreScreen = new MeleeScoreScreen(this.ui.rootFrame, this.ui.uiViewport,
				this.ui.war3MapViewer.simulation, this.ui.war3MapViewer.getAllObjectData(),
				this.ui.war3MapViewer.getLocalPlayerIndex(), this.ui::quitMission);
		this.ui.scoreScreen.setSimulationHold(this.ui.war3MapViewer::whileSimulationHeld);
		if (this.ui.war3MapViewer.getGameTurnManager() instanceof com.etheller.warsmash.lan.LockstepTurnManager) {
			final com.etheller.warsmash.lan.LanPlay play = ((com.etheller.warsmash.lan.LockstepTurnManager) this.ui.war3MapViewer
					.getGameTurnManager()).play();
			if (play != null) {
				this.ui.scoreScreen.setKeyboardAndMouse(play::usesKeyboardAndMouse);
				this.ui.allianceDialog.setDelays(play::delayOf);
			}
		}
		this.alliesButton.setOnClick(this::toggleAllianceDialog);
		this.chatButton = (SimpleButtonFrame) this.ui.rootFrame.getFrameByName("UpperButtonBarChatButton", 0);
		this.ui.chat = new MeleeChat(this.ui.rootFrame, this.ui.uiViewport, this.ui.war3MapViewer.simulation,
				this.ui.localPlayer, chatFontHeight(), new MeleeChat.Host() {
					@Override
					public void showChatMessage(final String line) {
						showChatLine(line);
					}

					@Override
					public void focusOn(final EditBoxFrame box) {
						setChatFocus(box);
					}

					@Override
					public void dialogClosed() {
						// A touch screen has no Enter key: the dialog's OK is where its player starts typing.
						if (TouchInputRouter.isActive() && MeleeUIMenus.this.ui.chatOpenEntryAfterDialog) {
							MeleeUIMenus.this.ui.chat.openEntry(null);
						}
					}

					@Override
					public void sendChatMessage(final int recipient, final int recipientPlayerIndex,
							final String message) {
						MeleeUIMenus.this.ui.unitOrderListener.chatMessage(recipient, recipientPlayerIndex, message);
					}

					@Override
					public boolean isChatReturned() {
						return MeleeUIMenus.this.ui.war3MapViewer.isLanGame();
					}

					@Override
					public boolean isCheatGame() {
						return MeleeUIMenus.this.ui.isSinglePlayerGame()
								&& !MeleeUIMenus.this.ui.war3MapViewer.isReplayPlayback();
					}

					@Override
					public void sendCheat(final String cheat) {
						MeleeUIMenus.this.ui.unitOrderListener.cheat(cheat);
					}

					@Override
					public void playCheatMusic(final String musicName) {
						MeleeUIMenus.this.ui.musicPlayer.playMusicOnce(musicName);
					}

					@Override
					public void playCampaignMission(final String race, final int mission) {
						final String level = campaignMissionFile(race, mission);
						if (level != null) {
							final War3MapViewer viewer = MeleeUIMenus.this.ui.war3MapViewer;
							viewer.runAfterPendingSave(() -> {
								viewer.getGameExit().setNextLevel(level, null);
								MeleeUIMenus.this.ui.endGame(false);
							});
						}
					}
				});
		final LanPlay lanPlay = this.ui.lanPlay();
		if ((lanPlay != null) && lanPlay.isWatcher()) {
			this.ui.chat.setWatcher(lanPlay.localName(), !lanPlay.isObserver());
		}
		this.ui.messageLog = new MeleeMessageLog(this.ui.rootFrame, this.ui.uiViewport);
		if (this.ui.isSinglePlayerGame() && TouchInputRouter.isActive() && !this.ui.war3MapViewer.isReplayPlayback()) {
			// A touch screen has no Enter key, so the button keeps opening the chat line that scripts listen to.
			this.chatButton.setOnClick(this::toggleChatEntry);
		}
		else if (this.ui.isSinglePlayerGame()) {
			// The original's single player bar has the Message Log in the Chat button's place.
			setUpperButtonLabels(this.chatButton, "KEY_LOG", "LOG");
			this.chatButton.setOnClick(this::toggleMessageLog);
		}
		else {
			this.chatButton.setOnClick(this::toggleChatDialog);
		}
	}

	void createEscMenu() {
		this.ui.smashEscMenu = (SimpleFrame) this.ui.rootFrame.createSimpleFrame("SmashEscMenu", this.ui.rootFrame, 0);
		this.ui.smashEscMenu.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, escMenuTop()));
		final UIFrame escMenuBackdrop = this.ui.rootFrame.createFrame("EscMenuBackdrop", this.ui.smashEscMenu, 0, 0);
		escMenuBackdrop.setVisible(false);
		final UIFrame escMenuMainPanel = this.ui.rootFrame.createFrame("EscMenuMainPanel", this.ui.smashEscMenu, 0, 0);
		escMenuMainPanel.setVisible(false);
		this.ui.smashEscMenu.add(escMenuBackdrop);
		this.ui.smashEscMenu.add(escMenuMainPanel);
		this.ui.smashEscMenu.setVisible(false);

		final UIFrame escMenuInnerMainPanel = this.ui.rootFrame.getFrameByName("MainPanel", 0);
		final GlueTextButtonFrame pauseButton = (GlueTextButtonFrame) this.ui.rootFrame.getFrameByName("PauseButton",
				0);
		final StringFrame pauseButtonText = (StringFrame) this.ui.rootFrame.getFrameByName("PauseButtonText", 0);
		final GlueTextButtonFrame saveGameButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("SaveGameButton", 0);
		final GlueTextButtonFrame loadGameButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("LoadGameButton", 0);
		final GlueTextButtonFrame helpButton = (GlueTextButtonFrame) this.ui.rootFrame.getFrameByName("HelpButton", 0);
		final GlueTextButtonFrame tipsButton = (GlueTextButtonFrame) this.ui.rootFrame.getFrameByName("TipsButton", 0);
		final GlueTextButtonFrame endGameButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("EndGameButton", 0);
		final GlueTextButtonFrame returnButton = (GlueTextButtonFrame) this.ui.rootFrame.getFrameByName("ReturnButton",
				0);

		final GlueTextButtonFrame markButton = addMarkButton(escMenuInnerMainPanel, endGameButton);

		final UIFrame escMenuInnerEndGamePanel = this.ui.rootFrame.getFrameByName("EndGamePanel", 0);
		final GlueTextButtonFrame endGamePreviousButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("PreviousButton", 0);
		final GlueTextButtonFrame endGameQuitButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("QuitButton", 0);
		final GlueTextButtonFrame endGameRestartButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("RestartButton", 0);
		endGameRestartButton.setEnabled(!MeleeUIMenus.this.ui.war3MapViewer.isNetworkGame());
		endGameRestartButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				restartMission();
			}
		});
		final GlueTextButtonFrame endGameExitButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("ExitButton", 0);

		final UIFrame escMenuInnerConfirmQuitPanel = this.ui.rootFrame.getFrameByName("ConfirmQuitPanel", 0);
		final GlueTextButtonFrame confirmQuitCancelButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("ConfirmQuitCancelButton", 0);
		final GlueTextButtonFrame confirmQuitQuitButton = (GlueTextButtonFrame) this.ui.rootFrame
				.getFrameByName("ConfirmQuitQuitButton", 0);
		final UIFrame escMenuInnerHelpPanel = this.ui.rootFrame.getFrameByName("HelpPanel", 0);
		final UIFrame escMenuInnerTipsPanel = this.ui.rootFrame.getFrameByName("TipsPanel", 0);
		escMenuInnerMainPanel.setVisible(false);
		escMenuInnerEndGamePanel.setVisible(false);
		escMenuInnerConfirmQuitPanel.setVisible(false);
		escMenuInnerHelpPanel.setVisible(false);
		escMenuInnerTipsPanel.setVisible(false);

		pauseButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				final War3MapViewer viewer = MeleeUIMenus.this.ui.war3MapViewer;
				final boolean pause = !viewer.isGamePaused(War3MapViewer.PauseSource.PLAYER);
				MeleeUIMenus.this.ui.unitOrderListener.setGamePaused(pause);
				MeleeUIMenus.this.ui.rootFrame.setText(pauseButtonText, MeleeUIMenus.this.ui.rootFrame.getTemplates()
						.getDecoratedString(pause ? "KEY_RESUME_GAME" : "KEY_PAUSE_GAME"));
			}
		});
		GameOptions.get().apply();
		this.ui.war3MapViewer.setInterfaceStateKeeper(this.ui);
		this.ui.war3MapViewer.setScriptDialogPause(this.ui::isScriptDialogPause);
		this.ui.war3MapViewer.setLoadGameListener(this::loadSavedGame);
		this.ui.war3MapViewer.setSaveGameListener(this::onGameSaved);
		this.ui.gameMenu = new MeleeGameMenu(this.ui.rootFrame, this.ui.uiViewport, this.ui.smashEscMenu,
				escMenuBackdrop, escMenuInnerMainPanel, this.ui.war3MapViewer.mapMpq, new SavedGameDialog.Host() {
					@Override
					public void focusOn(final FocusableFrame frame) {
						setMenuFocus(frame);
					}

					@Override
					public void saveGame(final String name) {
						saveFromMenu(name);
						returnButton.onClick(Input.Buttons.LEFT);
					}

					@Override
					public void loadGame(final String name) {
						MeleeUIMenus.this.ui.war3MapViewer.requestLoadGame(CSaveStorage.savedGame(name));
					}

					@Override
					public SavedGame.Loadability loadability(final FileHandle file) {
						return SavedGame.loadability(file, MeleeUIMenus.this.ui.war3MapViewer);
					}

					@Override
					public SavedMaps savedMaps() {
						return new SavedMaps(MeleeUIMenus.this.ui.war3MapViewer.dataSource, MeleeUIMenus.this.ui.configuration);
					}

					@Override
					public void closed() {
					}
				}, () -> {
					this.ui.musicPlayer.optionsChanged();
					this.ui.multiboard.reloadArenaChoice();
					this.ui.heatRelief.restore();
					// The world is redrawn at the new scale from the next frame.
					final RenderScaleStore store = RenderScaleStore.Holder.get();
					if (store != null) {
						this.ui.war3MapViewer.setRenderScale(store.percent() / 100f);
					}
				}, () -> {
					this.closeMenuAction.run();
					this.ui.openTouchLayoutEditor();
				}, this.ui.war3MapViewer.getGameData());
		this.ui.openMenuAction = () -> this.menuButton.onClick(Input.Buttons.LEFT);
		this.closeMenuAction = () -> returnButton.onClick(Input.Buttons.LEFT);
		this.escMenuButtons = new GlueTextButtonFrame[] { pauseButton, saveGameButton, loadGameButton,
				(GlueTextButtonFrame) this.ui.rootFrame.getFrameByName("OptionsButton", 0), helpButton, tipsButton,
				endGameButton, returnButton, endGameRestartButton, endGameQuitButton, endGameExitButton,
				endGamePreviousButton, confirmQuitQuitButton, confirmQuitCancelButton, markButton };
		this.escMenuBackAction = () -> {
			if (escMenuInnerConfirmQuitPanel.isVisible()) {
				confirmQuitCancelButton.onClick(Input.Buttons.LEFT);
			}
			else if (escMenuInnerEndGamePanel.isVisible()) {
				endGamePreviousButton.onClick(Input.Buttons.LEFT);
			}
			else {
				returnButton.onClick(Input.Buttons.LEFT);
			}
		};
		this.menuButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				if (MeleeUIMenus.this.ui.smashEscMenu.isVisible()) {
					return;
				}
				if (MeleeUIMenus.this.ui.isSinglePlayerGame()) {
					MeleeUIMenus.this.ui.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, true);
				}
				// 1.29 single player: no Pause Game button (the menu itself pauses), and the upper bar is greyed out
				// while the menu is up.
				final LanPlay lanPlay = MeleeUIMenus.this.ui.lanPlay();
				// An observer has no say in the game: its menu has no Pause Game.
				pauseButton.setVisible(!MeleeUIMenus.this.ui.isSinglePlayerGame()
						&& !((lanPlay != null) && lanPlay.isObserver()));
				setUpperButtonsEnabled(false);
				MeleeUIMenus.this.ui.chat.closeEntry();
				// A replay's menu has no Save Game, Load Game or Restart Mission (measured).
				final boolean replay = MeleeUIMenus.this.ui.war3MapViewer.isReplayPlayback();
				MeleeUIMenus.this.ui.gameMenu
						.setSaveAndLoadEnabled(!MeleeUIMenus.this.ui.war3MapViewer.isNetworkGame() && !replay);
				endGameRestartButton.setEnabled(!MeleeUIMenus.this.ui.war3MapViewer.isNetworkGame()
						&& !MeleeUIMenus.this.ui.war3MapViewer.isRestartMissionDisabled() && !replay);
				if (markButton != null) {
					markButton.setEnabled(!replay);
				}
				escMenuBackdrop.setVisible(true);
				escMenuMainPanel.setVisible(true);
				MeleeUIMenus.this.ui.smashEscMenu.setVisible(true);
				escMenuInnerMainPanel.setVisible(true);
				updateEscMenuCurrentPanel(escMenuBackdrop, escMenuMainPanel, escMenuInnerMainPanel);
			}
		});
		returnButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				MeleeUIMenus.this.ui.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
				setUpperButtonsEnabled(!isUpperBarLocked());
				escMenuBackdrop.setVisible(false);
				escMenuMainPanel.setVisible(false);
				MeleeUIMenus.this.ui.smashEscMenu.setVisible(false);
				escMenuInnerMainPanel.setVisible(false);
			}
		});
		if (markButton != null) {
			markButton.setOnClick(() -> {
				returnButton.onClick(Input.Buttons.LEFT);
				this.ui.markThisMoment();
			});
		}
		endGameButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				escMenuInnerMainPanel.setVisible(false);
				escMenuInnerEndGamePanel.setVisible(true);
				updateEscMenuCurrentPanel(escMenuBackdrop, escMenuMainPanel, escMenuInnerEndGamePanel);
			}
		});
		endGamePreviousButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				escMenuInnerEndGamePanel.setVisible(false);
				escMenuInnerMainPanel.setVisible(true);
				updateEscMenuCurrentPanel(escMenuBackdrop, escMenuMainPanel, escMenuInnerMainPanel);
			}
		});
		endGameQuitButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				escMenuInnerEndGamePanel.setVisible(false);
				final CPlayer localPlayer = MeleeUIMenus.this.ui.war3MapViewer.simulation
						.getPlayer(MeleeUIMenus.this.ui.war3MapViewer.getLocalPlayerIndex());
				final boolean resultGiven = localPlayer.getRemovedResult() != null;
				if (resultGiven || localPlayer.hasPlayerEvents(JassGameEventsWar3.EVENT_PLAYER_LEAVE)) {
					// 1.29 goes straight to the score screen: a victory already given stays, otherwise leaving
					// is a defeat. The melee leave trigger is not run, as its defeat dialog never shows there.
					MeleeUIMenus.this.ui.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
					escMenuBackdrop.setVisible(false);
					escMenuMainPanel.setVisible(false);
					MeleeUIMenus.this.ui.smashEscMenu.setVisible(false);
					MeleeUIMenus.this.ui.unitOrderListener.leaveGame();
					MeleeUIMenus.this.ui.endGameAfterLeave();
				}
				else {
					MeleeUIMenus.this.ui.quitMission();
				}
			}
		});
		endGameExitButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				escMenuInnerEndGamePanel.setVisible(false);
				escMenuInnerConfirmQuitPanel.setVisible(true);
				updateEscMenuCurrentPanel(escMenuBackdrop, escMenuMainPanel, escMenuInnerConfirmQuitPanel);
			}
		});
		confirmQuitCancelButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				escMenuInnerEndGamePanel.setVisible(true);
				escMenuInnerConfirmQuitPanel.setVisible(false);
				updateEscMenuCurrentPanel(escMenuBackdrop, escMenuMainPanel, escMenuInnerEndGamePanel);
			}
		});
		confirmQuitQuitButton.setOnClick(new Runnable() {
			@Override
			public void run() {
				Gdx.app.exit();
			}
		});
	}

	/**
	 * Capture a Bug, under End Game, for a problem report: the main panel grows by the button, so Return to Game keeps
	 * its gap at the bottom. Null when the menu's data lacks what the button is made from.
	 */
	private GlueTextButtonFrame addMarkButton(final UIFrame mainPanel, final GlueTextButtonFrame endGameButton) {
		final FrameDefinition buttonTemplate = this.ui.rootFrame.getTemplates().getFrame("EscMenuButtonTemplate");
		final FrameDefinition textTemplate = this.ui.rootFrame.getTemplates().getFrame("EscMenuButtonTextTemplate");
		if ((endGameButton == null) || !(endGameButton.getParent() instanceof AbstractUIFrame) || (mainPanel == null)
				|| (buttonTemplate == null) || (textTemplate == null)) {
			return null;
		}
		final FrameDefinition text = new FrameDefinition(FrameClass.Frame, "TEXT", "MarkMomentButtonText");
		text.inheritFrom(textTemplate, false);
		text.set("Text", new StringFrameDefinitionField(
				this.ui.rootFrame.smashString("SMASH_CAPTURE_A_BUG", "Capture a Bug")));
		final FrameDefinition button = new FrameDefinition(FrameClass.Frame, "GLUETEXTBUTTON", "MarkMomentButton");
		button.inheritFrom(buttonTemplate, true);
		button.set("ButtonText", new StringFrameDefinitionField("MarkMomentButtonText"));
		button.add(text);
		button.add(new SetPointDefinition(FramePoint.TOP, endGameButton.getName(), FramePoint.BOTTOM, 0, -0.002f));
		final AbstractUIFrame parent = (AbstractUIFrame) endGameButton.getParent();
		final UIFrame made = this.ui.rootFrame.inflate(button, parent, null, true);
		if (!(made instanceof GlueTextButtonFrame)) {
			return null;
		}
		parent.add(made);
		mainPanel.setHeight(mainPanel.getAssignedHeight() + endGameButton.getAssignedHeight()
				+ GameUI.convertY(this.ui.uiViewport, 0.004f));
		return (GlueTextButtonFrame) made;
	}

	private boolean timeIndicatorShifted;

	void createTimeIndicator() {
		// Create the Time Indicator (clock)
		this.ui.timeIndicator = (SpriteFrame) this.ui.rootFrame.createFrame("TimeOfDayIndicator", this.ui.rootFrame, 0,
				0);
		this.ui.timeIndicator.setSequence(0); // play the stand
		this.ui.timeIndicator.setAnimationSpeed(0.0f); // do not advance automatically
		this.upkeepNotice.create();
	}

	/**
	 * The clock's model is made for the top of the whole 4:3 design, so a larger interface, which shows only the lower
	 * part of its design, moves it down by what is not shown.
	 */
	void anchorTimeIndicator() {
		final float hidden = Math.min(0, this.ui.uiViewport.getWorldHeight() - this.ui.uiViewport.getMinWorldHeight());
		if ((this.ui.timeIndicator == null) || ((hidden == 0) && !this.timeIndicatorShifted)) {
			return;
		}
		this.timeIndicatorShifted = hidden != 0;
		this.ui.timeIndicator.clearFramePointAssignments();
		this.ui.timeIndicator
				.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.ui.consoleUI, FramePoint.BOTTOMLEFT, 0, hidden));
		this.ui.timeIndicator.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
	}

	private void updateEscMenuCurrentPanel(final UIFrame escMenuBackdrop, final UIFrame escMenuMainPanel,
			final UIFrame escMenuInnerMainPanel) {
		this.ui.smashEscMenu.setWidth(escMenuInnerMainPanel.getAssignedWidth());
		this.ui.smashEscMenu.setHeight(escMenuInnerMainPanel.getAssignedHeight());
		escMenuBackdrop.setWidth(escMenuInnerMainPanel.getAssignedWidth());
		escMenuBackdrop.setHeight(escMenuInnerMainPanel.getAssignedHeight());
		this.ui.smashEscMenu.positionBounds(this.ui.rootFrame, this.ui.uiViewport);

	}

	/** The key of an upper button does what the button does, so nothing while it is greyed out. */
	void allianceKeyPressed() {
		if (this.alliesButton.isEnabled()) {
			toggleAllianceDialog();
		}
	}

	void questKeyPressed() {
		if (this.ui.questsButton.isEnabled()) {
			toggleQuestDialog();
		}
	}

	private void toggleAllianceDialog() {
		if (this.ui.allianceDialog.isVisible()) {
			this.ui.allianceDialog.setVisible(false);
		}
		else if (this.ui.allianceDialog.isAvailable()) {
			this.ui.allianceDialog.setVisible(true);
		}
	}

	/**
	 * With a dialog on the screen the upper bar is greyed out and does not answer, like under the game menu. A dialog
	 * without buttons leaves it on: such a dialog stops a single player game, and only the menu leads out of it.
	 */
	boolean isUpperBarLocked() {
		return this.ui.cinematics.isScriptDialogDim() && this.ui.hasScriptDialogButton();
	}

	void updateAlliesButton() {
		final boolean locked = isUpperBarLocked();
		if (locked != this.upperBarLocked) {
			this.upperBarLocked = locked;
			setUpperButtonsEnabled(!locked && !this.ui.smashEscMenu.isVisible());
		}
		final boolean available = this.ui.allianceDialog.isAvailable() && !this.ui.smashEscMenu.isVisible()
				&& !locked && !this.ui.war3MapViewer.isReplayPlayback();
		if (available != this.alliesButtonAvailable) {
			this.alliesButtonAvailable = available;
			this.alliesButton.setEnabled(available);
			if (!available) {
				this.ui.allianceDialog.setVisible(false);
			}
		}
		final boolean quests = isQuestsButtonAvailable(!locked && !this.ui.smashEscMenu.isVisible());
		if (quests != this.questsButtonAvailable) {
			this.questsButtonAvailable = quests;
			this.ui.questsButton.setEnabled(quests);
		}
		if (this.ui.war3MapViewer.isObserverView()) {
			this.ui.meleeUIMinimap.setObserverView(true);
		}
	}

	public void goldChanged() {
		final PlayerPanelState panel = panel();
		this.ui.rootFrame.setText(this.ui.resourceBarGoldText,
				Integer.toString(panel != null ? panel.gold : (liveBar() ? resourceBarPlayer().getGold() : 0)));
	}

	public void lumberChanged() {
		final PlayerPanelState panel = panel();
		this.ui.rootFrame.setText(this.ui.resourceBarLumberText,
				Integer.toString(panel != null ? panel.lumber : (liveBar() ? resourceBarPlayer().getLumber() : 0)));
	}

	public void foodChanged() {
		final PlayerPanelState panel = panel();
		final CPlayer player = (panel != null) || !liveBar() ? null : resourceBarPlayer();
		final int foodUsed = panel != null ? panel.foodUsed : (player != null ? player.getFoodUsed() : 0);
		final int foodCap = panel != null ? panel.foodCap : (player != null ? player.getFoodCapShown() : 0);
		if (foodCap == 0) {
			this.ui.rootFrame.setText(this.ui.resourceBarSupplyText, Integer.toString(foodUsed));
			this.ui.resourceBarSupplyText.setColor(Color.WHITE);
		}
		else {
			this.ui.rootFrame.setText(this.ui.resourceBarSupplyText, foodUsed + "/" + foodCap);
			this.ui.resourceBarSupplyText.setColor(foodUsed > foodCap ? Color.RED : Color.WHITE);
		}
		upkeepChanged();
	}

	/**
	 * The player panel of the frame being presented, when it is the player the bar shows; null without a frame (the
	 * bar then asks the player). Zero in everything is a panel never written.
	 */
	private PlayerPanelState panel() {
		final SimFrame frame = this.ui.unitView.presentedFrame();
		if (frame == null) {
			return null;
		}
		final PlayerPanelState panel = frame.ui.panel;
		if ((panel.playerIndex != this.ui.war3MapViewer.getViewingPlayerIndex())
				|| ((panel.gold == 0) && (panel.lumber == 0) && (panel.foodCap == 0) && (panel.foodUsed == 0))) {
			return null;
		}
		return panel;
	}

	/**
	 * With the simulation on its own thread its resource events do not reach the bar; it follows the panel of the
	 * frame being presented instead, as the world does.
	 */
	void pollResourceBar() {
		final PlayerPanelState panel = panel();
		if (panel == null) {
			return;
		}
		if (panel.gold != this.shownGold) {
			this.shownGold = panel.gold;
			goldChanged();
		}
		if (panel.lumber != this.shownLumber) {
			this.shownLumber = panel.lumber;
			lumberChanged();
		}
		if ((panel.foodUsed != this.shownFoodUsed) || (panel.foodCap != this.shownFoodCap)) {
			this.shownFoodUsed = panel.foodUsed;
			this.shownFoodCap = panel.foodCap;
			foodChanged();
		}
	}

	/**
	 * Whether the bar may ask the player itself when no panel is there. With the simulation on its own thread the
	 * player is not the interface's to read: the bar is empty until a frame brings a panel.
	 */
	private boolean liveBar() {
		return !this.ui.war3MapViewer.isSimulationThreaded();
	}

	/** The local player, or in a replay the player Replay Vision shows (measured). */
	private CPlayer resourceBarPlayer() {
		return this.ui.war3MapViewer.simulation.getPlayer(this.ui.war3MapViewer.getViewingPlayerIndex());
	}

	void refreshResourceBar() {
		goldChanged();
		lumberChanged();
		foodChanged();
	}

	public void upkeepChanged() {
		if (this.ui.resourceBarUpkeepText == null) {
			return;
		}
		this.ui.resourceBarUpkeepText.setColor(Color.WHITE);
		this.ui.rootFrame.setDecoratedText(this.ui.resourceBarUpkeepText, upkeepKey(Math.max(0, upkeepLevel())));
	}

	/** The upkeep level of the player the bar shows, -1 while no frame has told it. */
	private int upkeepLevel() {
		final PlayerPanelState panel = panel();
		if (panel != null) {
			return panel.upkeepLevel;
		}
		return liveBar() ? this.ui.war3MapViewer.simulation.getGameplayConstants()
				.getUpkeepLevel(resourceBarPlayer().getFoodUsed()) : -1;
	}

	static String upkeepKey(final int level) {
		return level == 0 ? "UPKEEP_NONE" : (level == 1 ? "UPKEEP_LOW" : "UPKEEP_HIGH");
	}

	void updateUpkeepNotice(final long now) {
		this.upkeepNotice.update(this.ui.war3MapViewer.getViewingPlayerIndex(), upkeepLevel(), now);
	}

	/** With the menu up the keys are its own: the game behind it takes no orders. */
	boolean menuKeyDown(final int keycode) {
		if (this.ui.menuFocus != null) {
			if ((keycode == Input.Keys.ESCAPE) || (keycode == Input.Keys.ENTER)) {
				if (keycode == Input.Keys.ENTER) {
					this.ui.menuFocus.keyDown(keycode);
				}
				else {
					this.ui.gameMenu.keyDown(keycode);
				}
			}
			else {
				this.ui.menuFocus.keyDown(keycode);
			}
			return true;
		}
		if (this.ui.gameMenu.isSubPanelShowing()) {
			return this.ui.gameMenu.keyDown(keycode);
		}
		if (keycode == Input.Keys.F10) {
			this.closeMenuAction.run();
		}
		else if (keycode == Input.Keys.ESCAPE) {
			this.escMenuBackAction.run();
		}
		else {
			MenuHotkey.press(keycode, this.escMenuButtons);
		}
		return true;
	}

	private float escMenuTop() {
		return GameUI.convertY(this.ui.uiViewport, -0.05f);
	}

	void followKeyboard() {
		this.ui.gameMenu.followKeyboard(escMenuTop());
	}

	void setMenuFocus(final FocusableFrame frame) {
		if (frame == this.ui.menuFocus) {
			// A panel opened on a touch screen holds its text box without the keyboard; tapping the box brings it up,
			// also again after Back put the keyboard away.
			if ((frame != null) && this.ui.menuFocusFromTouch) {
				frame.onFocusGained();
			}
			return;
		}
		if (this.ui.menuFocus != null) {
			this.ui.menuFocus.onFocusLost();
		}
		this.ui.menuFocus = frame;
		if ((frame != null) && !(TouchInputRouter.isActive() && !this.ui.menuFocusFromTouch)) {
			frame.onFocusGained();
		}
	}

	void displayLoadDialog() {
		if (this.ui.openMenuAction == null) {
			return;
		}
		this.ui.openMenuAction.run();
		this.ui.gameMenu.showLoadDialog();
	}

	private void saveFromMenu(final String name) {
		this.ui.unitOrderListener.saveGame(name);
		this.savingFromMenu = true;
		this.ui.war3MapViewer.requestSaveGame(CSaveStorage.savedGame(name));
	}

	private void onGameSaved(final FileHandle file, final boolean saved) {
		if (this.savingFromMenu) {
			this.savingFromMenu = false;
			this.ui.messages.displayTimedText(0, 0, 10, saved ? savedMessage()
					: this.ui.rootFrame.smashString("SMASH_SAVE_FAILED", "Could not save the game."));
		}
	}

	private String savedMessage() {
		final String text = this.ui.rootFrame.getTemplates().getDecoratedString("GAME_SAVED");
		// 1.29 GlobalStrings has no GAME_SAVED; the lookup then returns the key itself.
		return "GAME_SAVED".equals(text) ? this.ui.rootFrame.smashString("SMASH_GAME_SAVED", "Game saved.") : text;
	}

	private void restartMission() {
		this.ui.war3MapViewer.setRestartAsNextLevel();
		this.ui.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
		this.ui.quitMission();
	}

	private void setUpperButtonLabels(final SimpleButtonFrame button, final String keyLabel, final String plainLabel) {
		for (final UIFrame label : new UIFrame[] { button.getButtonText(), button.getHighlightText() }) {
			if (label instanceof StringFrame) {
				this.ui.rootFrame.setText((StringFrame) label,
						this.ui.rootFrame.getTemplates().getDecoratedString(keyLabel));
			}
		}
		if (button.getDisabledText() instanceof StringFrame) {
			this.ui.rootFrame.setText((StringFrame) button.getDisabledText(),
					this.ui.rootFrame.getTemplates().getDecoratedString(plainLabel));
		}
	}

	/** Grey while the map has no quest to list; a replay has Quests and Allies greyed out (measured). */
	private boolean isQuestsButtonAvailable(final boolean barEnabled) {
		return barEnabled && !this.ui.war3MapViewer.isReplayPlayback() && this.ui.questDialog.hasQuests();
	}

	private void setUpperButtonsEnabled(final boolean enabled) {
		this.questsButtonAvailable = isQuestsButtonAvailable(enabled);
		this.ui.questsButton.setEnabled(this.questsButtonAvailable);
		this.menuButton.setEnabled(enabled);
		this.chatButton.setEnabled(enabled);
		this.alliesButtonAvailable = enabled && this.ui.allianceDialog.isAvailable()
				&& !this.ui.war3MapViewer.isReplayPlayback();
		this.alliesButton.setEnabled(this.alliesButtonAvailable);
		if (!enabled) {
			if (this.ui.heroPanels.isVisible()) {
				this.ui.heroPanels.close();
			}
			this.ui.allianceDialog.setVisible(false);
			this.ui.questDialog.setVisible(false);
			this.ui.messageLog.setVisible(false);
			if (this.ui.chat.isDialogVisible()) {
				this.ui.chatOpenEntryAfterDialog = false;
				this.ui.chat.hideDialog();
			}
		}
	}

	private void toggleMessageLog() {
		this.ui.messageLog.setVisible(!this.ui.messageLog.isVisible());
	}

	void toggleChatOrLog() {
		if (this.ui.isSinglePlayerGame()) {
			toggleMessageLog();
		}
		else {
			this.ui.chatOpenEntryAfterDialog = false;
			toggleChatDialog();
			this.ui.chatOpenEntryAfterDialog = false;
		}
	}

	private void toggleChatEntry() {
		if (this.ui.chat.isEntryOpen()) {
			this.ui.chat.closeEntry();
		}
		else {
			this.ui.chat.openEntry(null);
		}
	}

	private void toggleChatDialog() {
		if (this.ui.chat.isDialogVisible()) {
			this.ui.chatOpenEntryAfterDialog = false;
			this.ui.chat.hideDialog();
		}
		else {
			this.ui.chatOpenEntryAfterDialog = true;
			this.ui.chat.showDialog();
		}
	}

	private float chatFontHeight() {
		final Element fontHeights = this.ui.war3MapViewer.miscData.get("FontHeights");
		final float chat = fontHeights.getFieldFloatValue("WorldFrameChatMessage");
		return chat > 0 ? chat : fontHeights.getFieldFloatValue("WorldFrameMessage");
	}

	private void setChatFocus(final FocusableFrame frame) {
		if (frame == this.chatFocus) {
			return;
		}
		if (this.chatFocus != null) {
			this.chatFocus.onFocusLost();
		}
		this.chatFocus = frame;
		if (frame != null) {
			frame.onFocusGained();
		}
	}

	/**
	 * The map of motherland's campaign mission: human, orc, undead or nightelf for Reign of Chaos, the same with an x
	 * for The Frozen Throne, in whichever layout the game data have.
	 */
	private String campaignMissionFile(final String race, final int mission) {
		final boolean frozenThrone = race.endsWith("x");
		final String raceName = race.substring(0, frozenThrone ? race.length() - 1 : race.length());
		final String name = (raceName.equals("nightelf") ? "NightElf"
				: Character.toUpperCase(raceName.charAt(0)) + raceName.substring(1))
				+ (frozenThrone ? "X" : "") + String.format(Locale.US, "%02d", mission);
		final String[] candidates = frozenThrone
				? new String[] { "Maps\\Campaign\\Classic\\" + name + ".w3x",
						"Maps\\FrozenThrone\\Campaign\\" + name + ".w3x" }
				: new String[] { "Maps\\Campaign\\Classic\\" + name + ".w3m", "Maps\\Campaign\\" + name + ".w3m" };
		for (final String candidate : candidates) {
			if (this.ui.war3MapViewer.dataSource.has(candidate)) {
				return candidate;
			}
		}
		return null;
	}

	private void showChatLine(final String line) {
		this.ui.messages.showChatMessage(line, MeleeUI.CHAT_MESSAGE_SECONDS);
	}

	private void toggleQuestDialog() {
		this.ui.questButtonFlashTime = -1;
		this.ui.questsButton.setGlow(0);
		this.ui.questDialog.setVisible(!this.ui.questDialog.isVisible());
	}

	public void flashQuestDialogButton() {
		if (!this.ui.questDialog.isVisible()) {
			this.ui.questButtonFlashTime = 0;
		}
	}

	public void forceQuestDialogUpdate() {
		this.ui.questDialog.forceUpdate();
	}

	/** A loaded game is the map started again with the saved state put in place of its main function. */
	private void loadSavedGame(final FileHandle file, final boolean byScript, final boolean showScoreScreen) {
		// The script LoadGame comes here without the list, and leaving the game cannot be taken back.
		final SavedGame.Loadability state = SavedGame.wholeLoadability(file, this.ui.war3MapViewer);
		if (state != SavedGame.Loadability.LOADABLE) {
			if (byScript) {
				// The map's scene already holds the game in cinematic mode waiting for this load; the game ends to the
				// menu, which tells why, instead of staying in it.
				SavedGame.scriptLoadRefused(file, state);
				this.ui.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
				this.ui.quitMission();
				return;
			}
			refuseLoad(this.ui.rootFrame.getTemplates().getDecoratedString(SavedGameDialog.reasonKey(state)), byScript);
			return;
		}
		try {
			final SavedGame.Header header = SavedGame.readHeader(file);
			// A mission of a custom campaign is in the campaign's file and not among the maps.
			if (!byScript && (header.customCampaign == null) && (MapIssue
					.ofRecordedMap(this.ui.war3MapViewer.dataSource, header.mapFile) == MapIssue.MISSING)) {
				refuseLoad(LauncherText.inGame(MapIssue.MISSING.message), false);
				return;
			}
			this.ui.war3MapViewer.getGameExit().setNextLevel(header.mapFile, null);
			this.ui.war3MapViewer.getGameExit().setSavedGame(file, byScript);
			this.ui.war3MapViewer.getGameExit().setSavedGameOfThisGame(
					(header.gameSeed == this.ui.war3MapViewer.getGameSeed())
							&& GameResult.sameMap(header.mapFile, this.ui.war3MapViewer.getMapFileName()));
			this.ui.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
			this.ui.endGame(showScoreScreen);
		}
		catch (final IOException exc) {
			Log.error(exc);
			refuseLoad(exc.getMessage(), byScript);
		}
	}

	/** The load list has gone by now: left open, the menu would be an empty box with nothing to press. */
	private void refuseLoad(final String reason, final boolean byScript) {
		if (!byScript && this.ui.smashEscMenu.isVisible()) {
			this.closeMenuAction.run();
		}
		this.ui.messages.displayTimedText(0, 0, 10, reason);
	}
}
