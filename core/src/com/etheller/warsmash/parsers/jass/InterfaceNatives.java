package com.etheller.warsmash.parsers.jass;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.handlers.w3x.DrawnHeight;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;
import java.util.ArrayList;
import java.util.List;

/**
 * Text tags, messages, interface and cinematic state, preloading and game end.
 */
final class InterfaceNatives extends CommonNatives {
	/** The original game cuts a Preload line at this many characters written into the file of PreloadGenEnd. */
	private static final int PRELOAD_LINE_LIMIT = 259;
	private List<String> preloadGenLines;
	/**
	 * Reforged dialogue text carries FaceFX analysis tags (["Happy" type=lt easein=0.25]...[/"Happy"]); the curves
	 * are already baked into the .animset and the original never shows the tags. The data also has unquoted
	 * ([Angry type=tt v1=4.0]), typographic-quoted, unterminated ([/"Happy]) and bare ([PH]) variants. Tags start
	 * with a letter, so color-coded bracketed text ([|cffffcc00...|r]) survives.
	 */
	private static final java.util.regex.Pattern DIALOGUE_ANIMATION_TAG = java.util.regex.Pattern
			.compile("\\[/?[\"\u201C\u201D]?\\p{L}[^\\[\\]]*\\]");

	InterfaceNatives(final CommonEnvironment environment) {
		super(environment);
	}

	@Override
	void register() {
		registerTextTags();
		registerPreload();
		registerMessagesAndInterface();
	}

	private void registerTextTags() {
		final HandleJassType texttagType = type("texttag");
		final HandleJassType texttagconfigtypeType = type("texttagconfigtype");

		// text tags
		jassProgramVisitor.getJassNativeManager().createNative("CreateTextTag",
				(arguments, globalScope, triggerScope) -> {
					return new HandleJassValue(texttagType, this.simulation.createTextTag());
				});
		jassProgramVisitor.getJassNativeManager().createNative("DestroyTextTag",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (textTag != null) {
						this.simulation.destroyTextTag(textTag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagText",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final String textValue = war3MapViewer.getGameUI()
							.getDisplayedTrigStr(nullable(arguments, 1, StringJassValueVisitor.getInstance()));
					final float height = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (textTag != null) {
						textTag.setText(textValue);
						textTag.setFontHeight(height);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagPos",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float heightOffset = arguments.get(3).visit(RealJassValueVisitor.getInstance())
							.floatValue();
					if (textTag != null) {
						textTag.setPosition(x, y,
								this.simulation.getTerrainData().getMeshGroundZ(x, y) + heightOffset);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagPosUnit",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CUnit whichUnit = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final float heightOffset = arguments.get(2).visit(RealJassValueVisitor.getInstance())
							.floatValue();
					if ((textTag != null) && (whichUnit != null)) {
						final float x = whichUnit.getX();
						final float y = whichUnit.getY();
						final float flyHeight = whichUnit.getFlyHeight();
						// NOTE: lep jassdoc on github says that the below sum also adds max Z extent of
						// whichUnit model, but according to their notes that value changes from
						// bloodlust but not SetUnitScale, some crazy bugs, we are not reproducing those
						// at the moment
						// the model's bounds and the flyer height map belong to the render side
						final boolean flyer = War3MapViewer.isDrawnOnFlyerHeight(whichUnit);
						textTag.setPosition(x, y, new DrawnHeight(() -> {
							final RenderUnit renderPeer = war3MapViewer.getRenderPeer(whichUnit);
							final Bounds bounds = renderPeer == null ? null : renderPeer.instance.getBounds();
							return war3MapViewer.getFlyHeightBase(flyer, x, y) + flyHeight
									+ (bounds == null ? 0f : bounds.getEstimatedMaxZ()) + heightOffset;
						}));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagColor",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int red = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int green = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					final int blue = arguments.get(3).visit(IntegerJassValueVisitor.getInstance());
					final int alpha = arguments.get(4).visit(IntegerJassValueVisitor.getInstance());
					if (textTag != null) {
						textTag.setColor(red, green, blue, alpha);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagVelocity",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float xVelocity = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float yVelocity = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (textTag != null) {
						textTag.setVelocity(xVelocity, yVelocity);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagVisibility",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean visiblity = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (textTag != null) {
						textTag.setVisible(visiblity);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagSuspended",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (textTag != null) {
						textTag.setSuspended(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagPermanent",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (textTag != null) {
						textTag.setPermanent(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagAge",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float age = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (textTag != null) {
						textTag.setLifetime(age);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagLifespan",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float lifespan = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (textTag != null) {
						textTag.setLifetimeDuration(lifespan);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagFadepoint",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final float fadepoint = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					if (textTag != null) {
						textTag.setFadeStart(fadepoint);
					}
					return null;
				});
		// AB floating text
		jassProgramVisitor.getJassNativeManager().createNative("SetTextTagCentered",
				(arguments, globalScope, triggerScope) -> {
					final TextTag textTag = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					if (textTag != null) {
						textTag.setCentered(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ConvertTextTagConfigType",
				(arguments, globalScope, triggerScope) -> {
					final int i = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					return enumValue(texttagconfigtypeType, TextTagConfigType.VALUES, i);
				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateTextTagFromConfig",
				(arguments, globalScope, triggerScope) -> {
					final CUnit sourceUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					TextTagConfigType configType = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					String textValue = nullable(arguments, 2, StringJassValueVisitor.getInstance());

					if (sourceUnit != null) {
						if (configType == null) {
							configType = TextTagConfigType.GOLD;
						}
						if (textValue == null) {
							textValue = "(null)";
						}
						return new HandleJassValue(texttagType, this.simulation
								.spawnTextTag(sourceUnit, sourceUnit.getPlayerIndex(), configType, textValue));
					}
					return texttagType.getNullValue();

				});
		jassProgramVisitor.getJassNativeManager().createNative("CreateIntTextTagFromConfig",
				(arguments, globalScope, triggerScope) -> {
					final CUnit sourceUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					TextTagConfigType configType = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final int intValue = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());

					if (sourceUnit != null) {
						if (configType == null) {
							configType = TextTagConfigType.GOLD;
						}
						return new HandleJassValue(texttagType, this.simulation
								.spawnTextTag(sourceUnit, sourceUnit.getPlayerIndex(), configType, intValue));
					}
					return texttagType.getNullValue();

				});
	}

	private void registerPreload() {
		jassProgramVisitor.getJassNativeManager().createNative("Preload", new JassFunction() {
			@Override
			public JassValue call(final List<JassValue> arguments, final GlobalScope globalScope,
					final TriggerExecutionScope triggerScope) {
				final String filename = nullable(arguments, 0, StringJassValueVisitor.getInstance());
				// Preload lists also name sounds and Reforged-only formats (.tif, .pkfx) that
				// have no viewer handler; sounds are loaded on demand when played.
				if ((filename != null) && (InterfaceNatives.this.preloadGenLines != null)) {
					InterfaceNatives.this.preloadGenLines.add(filename);
				}
				if (filename != null) {
					InterfaceNatives.this.link.send(RenderEvent.FRAME_COMMAND, () -> ScriptPreload.load(war3MapViewer, filename));
				}
				return null;
			}
		});
		// Measured on 1.29: PreloadStart and PreloadEnd drop the lines collected for PreloadGenEnd so far;
		// PreloadRefresh and PreloadEndEx keep them.
		jassProgramVisitor.getJassNativeManager().createNative("PreloadStart",
				(arguments, globalScope, triggerScope) -> {
					clearPreloadGenLines();
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("PreloadGenStart",
				(arguments, globalScope, triggerScope) -> {
					this.preloadGenLines = new ArrayList<>();
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("PreloadGenClear",
				(arguments, globalScope, triggerScope) -> {
					if (this.preloadGenLines != null) {
						this.preloadGenLines.clear();
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("PreloadGenEnd",
				(arguments, globalScope, triggerScope) -> {
					final String filename = nullable(arguments, 0, StringJassValueVisitor.getInstance());
					if ((filename != null) && (this.preloadGenLines != null)) {
						// The recorded game wrote it; what the player has in the file now stays when the game is watched.
						if (!war3MapViewer.isReplayPlayback()) {
							writePreloadFile(filename, this.preloadGenLines);
						}
					}
					this.preloadGenLines = null;
					return null;
				});
		createRenderNative("EndGame",
				(arguments, globalScope, triggerScope) -> {
					if (leavesForOtherPlayer(war3MapViewer, triggerScope)) {
						return null;
					}
					war3MapViewer.noteScriptEndGame();
					final boolean showScoreScreen = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					war3MapViewer.runAfterFullScreenCinematic(() -> meleeUI.endGame(showScoreScreen));
					return null;
				});
		createRenderNative("RestartGame",
				(arguments, globalScope, triggerScope) -> {
					if (leavesForOtherPlayer(war3MapViewer, triggerScope)) {
						return null;
					}
					final boolean showScoreScreen = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					war3MapViewer.runAfterPendingSave(() -> {
						if (!war3MapViewer.isReplayPlayback()) {
							war3MapViewer.setRestartAsNextLevel();
						}
						meleeUI.endGame(showScoreScreen);
					});
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("PreloadEnd", new JassFunction() {
			@Override
			public JassValue call(final List<JassValue> arguments, final GlobalScope globalScope,
					final TriggerExecutionScope triggerScope) {
				clearPreloadGenLines();
				return null;
			}
		});
		createRenderNative("Preloader",
				(arguments, globalScope, triggerScope) -> {
					final String filename = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					// Campaign maps name .pld files the game data does not ship (NightElfX05); a preload list
					// only warms the cache.
					if ((filename == null) || !PreloadFiles.isPreloadName(filename)) {
						return null;
					}
					final byte[] playersFile = PreloadFiles.playersFile(dataSource, war3MapViewer, filename);
					if (dataSource.has(filename) || (playersFile != null)) {
						Jass2.doPreloadScript(dataSource, playersFile, uiViewport, uiScene, war3MapViewer, filename, meleeUI,
								originalFiles, jassProgramVisitor, "PreloadFiles", true);
					}
					return null;
				});
	}

	/**
	 * A map's trigger for a dialog button runs on every machine, and a player's EndGame / RestartGame / ChangeLevel
	 * there is meant for the player who clicked: the other machines go on playing and see that player leave.
	 */
	static boolean leavesForOtherPlayer(final War3MapViewer viewer, final TriggerExecutionScope triggerScope) {
		return CommonTriggerExecutionScope.of(triggerScope).isDialogClickOfOtherPlayer(viewer.getLocalPlayerIndex());
	}

	/** A null message is shown as an empty line (1.29), not a failed native. */
	private String displayedText(final List<JassValue> arguments, final int index) {
		return this.gameUI.getDisplayedTrigStr(nullable(arguments, index, StringJassValueVisitor.getInstance()));
	}

	private void registerMessagesAndInterface() {
		jassProgramVisitor.getJassNativeManager().createNative("EnableUserUI",
				(arguments, globalScope, triggerScope) -> {
					final boolean enable = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					this.link.send(RenderEvent.FRAME_COMMAND, () -> meleeUI.enableUserUI(enable));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("DisplayTimedTextToPlayer",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer whichPlayer = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float duration = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					final String message = displayedText(arguments, 4);
					Log.warn("DisplayTimedTextToPlayer: " + message.replace("\\n", "\n"));
					if (whichPlayer != null) {
						final int playerIndex = whichPlayer.getId();
						// who is viewed is the interface's to say
						this.link.send(RenderEvent.DISPLAY_TEXT, () -> {
							if (war3MapViewer.isViewedPlayer(playerIndex)) {
								meleeUI.displayTimedText(x, y, duration, message);
							}
						});
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("DisplayTimedTextFromPlayer",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass fromPlayer = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float duration = arguments.get(3).visit(RealJassValueVisitor.getInstance()).floatValue();
					final String format = displayedText(arguments, 4);
					final String message = format.replace("%s",
							fromPlayer == null ? "" : fromPlayer.getName());
					Log.warn("DisplayTimedTextFromPlayer: " + message.replace("\\n", "\n"));
					this.link.send(RenderEvent.DISPLAY_TEXT, () -> meleeUI.displayTimedText(x, y, duration, message));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("DisplayTextToPlayer",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer whichPlayer = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					final String message = displayedText(arguments, 3);
					if (whichPlayer != null) {
						final int playerIndex = whichPlayer.getId();
						// Measured on 1.29: longer texts stay longer, up to about 10.7 s.
						final float duration = Math.min(2.8f + (0.1f * message.length()), 10.7f);
						this.link.send(RenderEvent.DISPLAY_TEXT, () -> {
							if (war3MapViewer.isViewedPlayer(playerIndex)) {
								meleeUI.displayTimedText(x, y, duration, message);
							}
						});
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ClearTextMessages",
				(arguments, globalScope, triggerScope) -> {
					this.link.send(RenderEvent.DISPLAY_TEXT, () -> meleeUI.clearTextMessages());
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ShowInterface",
				(arguments, globalScope, triggerScope) -> {
					final boolean show = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					final float fadeDuration = arguments.get(1).visit(RealJassValueVisitor.getInstance())
							.floatValue();
					this.link.send(RenderEvent.FRAME_COMMAND, () -> meleeUI.showInterface(show, fadeDuration));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("EnableUserControl",
				(arguments, globalScope, triggerScope) -> {
					final boolean value = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					this.link.send(RenderEvent.FRAME_COMMAND, () -> meleeUI.enableUserControl(value));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetCinematicScene",
				(arguments, globalScope, triggerScope) -> {
					final int portraitUnitId = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final Object colorValue = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final CPlayerColor color = colorValue instanceof CPlayerColor ? (CPlayerColor) colorValue : null;
					String speakerTitle = nullable(arguments, 2, StringJassValueVisitor.getInstance());
					String text = nullable(arguments, 3, StringJassValueVisitor.getInstance());
					final float sceneDuration = arguments.get(4).visit(RealJassValueVisitor.getInstance())
							.floatValue();
					final float voiceoverDuration = arguments.get(5).visit(RealJassValueVisitor.getInstance())
							.floatValue();

					speakerTitle = this.gameUI.getDisplayedTrigStr(speakerTitle);
					text = DIALOGUE_ANIMATION_TAG.matcher(this.gameUI.getDisplayedTrigStr(text)).replaceAll("").trim();

					final String title = speakerTitle;
					final String sceneText = text;
					this.link.send(RenderEvent.DISPLAY_TEXT, () -> meleeUI.setCinematicScene(portraitUnitId, color, title,
							sceneText, sceneDuration, voiceoverDuration));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("EndCinematicScene",
				(arguments, globalScope, triggerScope) -> {
					this.link.send(RenderEvent.DISPLAY_TEXT, () -> meleeUI.endCinematicScene());
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ForceCinematicSubtitles",
				(arguments, globalScope, triggerScope) -> {
					final boolean value = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					this.link.send(RenderEvent.DISPLAY_TEXT, () -> meleeUI.forceCinematicSubtitles(value));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzHideCinematicPanels",
				(arguments, globalScope, triggerScope) -> {
					final boolean hide = arguments.get(0).visit(BooleanJassValueVisitor.getInstance());
					this.link.send(RenderEvent.DISPLAY_TEXT, () -> meleeUI.hideCinematicPanels(hide));
					return null;
				});
		// Measured: it acts as an Escape press, so it also fires EVENT_PLAYER_END_CINEMATIC (skips a cinematic).
		jassProgramVisitor.getJassNativeManager().createNative("ForceUICancel",
				(arguments, globalScope, triggerScope) -> {
					// The event is one of the replay's commands; the open dialogs are those of who watches.
					if (war3MapViewer.isReplayPlayback()) {
						return null;
					}
					this.link.send(RenderEvent.FRAME_COMMAND,
							() -> meleeUI.tapKey(com.badlogic.gdx.Input.Keys.ESCAPE));
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("ShowInterfaceError",
				(arguments, globalScope, triggerScope) -> {
					final CPlayerJass whichPlayer = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final String text = nullable(arguments, 1, StringJassValueVisitor.getInstance());
					if ((whichPlayer != null) && (text != null)) {
						this.simulation.getCommandErrorListener().showInterfaceError(whichPlayer.getId(), text);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetPreferredSelectionReplacement",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnitIsGoingToBeRemoved = nullable(arguments, 0,
							ObjectJassValueVisitor.getInstance());
					final CUnit whichUnitWeWantToSelect = nullable(arguments, 1,
							ObjectJassValueVisitor.getInstance());
					if (whichUnitIsGoingToBeRemoved != null) {
						this.simulation.unitPreferredSelectionReplacement(whichUnitIsGoingToBeRemoved,
								whichUnitWeWantToSelect);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetHUDScale",
				(arguments, globalScope, triggerScope) -> RealJassValue
						.of(war3MapViewer.scriptUiState.getSwitches().hudScale));
		jassProgramVisitor.getJassNativeManager().createNative("BlzSetHUDScale",
				(arguments, globalScope, triggerScope) -> {
					war3MapViewer.scriptUiState.getSwitches().hudScale = arguments.get(0)
							.visit(IntegerJassValueVisitor.getInstance());
					return null;
				});
	}

	private void clearPreloadGenLines() {
		if (this.preloadGenLines != null) {
			this.preloadGenLines.clear();
		}
	}

	/** Byte for byte the file of the original game's PreloadGenEnd (CustomMapData), which maps read back as save codes. */
	private static void writePreloadFile(final String filename, final List<String> lines) {
		final StringBuilder text = new StringBuilder();
		text.append("function PreloadFiles takes nothing returns nothing\n\r\n");
		for (final String line : lines) {
			text.append("\tcall Preload( \"");
			appendPreloadLine(text, line);
			text.append("\" )\r\n");
		}
		text.append("\tcall PreloadEnd( 0.0 )\r\n\nendfunction\n\n\r\n");
		if (!PreloadFiles.writeInBackground(filename, text.toString())) {
			Log.error("PreloadGenEnd(\"" + filename + "\") names a file outside the preload folder");
		}
	}

	/**
	 * Measured on 1.29: the game writes a quote as it is and doubles a backslash, so that Preloader reads the line back as
	 * it was given, and cuts only what it has written; a pair that begins inside the limit stays whole.
	 */
	private static void appendPreloadLine(final StringBuilder text, final String line) {
		final int end = text.length() + PRELOAD_LINE_LIMIT;
		for (int i = 0; (i < line.length()) && (text.length() < end); i++) {
			final char c = line.charAt(i);
			text.append(c);
			if (c == '\\') {
				text.append(c);
			}
		}
	}

}
