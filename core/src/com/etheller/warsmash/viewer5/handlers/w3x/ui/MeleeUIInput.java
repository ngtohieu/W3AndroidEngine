package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.ListIterator;
import java.util.function.Supplier;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.SelectionRoles;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.input.touch.PointKind;
import com.etheller.warsmash.input.touch.TapOrders;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.input.touch.VirtualModifiers;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.PickCache;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.OncePerStep;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.WorldObjectFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.PointAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

/**
 * Keyboard, mouse and touch input of the game interface and the selection it changes: clicks,
 * drag selection, right-click orders and the hover state.
 */
final class MeleeUIInput {
	final HeldKeys heldKeys = new HeldKeys();
	/** The trackable the mouse is on, whose track event already fired. */
	private CTrackable trackedTrackable;
	private final Rectangle besideLeft = new Rectangle();
	private final Rectangle besideRight = new Rectangle();
	private final Vector3 mouseEventLocation = new Vector3();
	private final Vector2 mouseEventScreen = new Vector2();
	private int mouseMoveSentTick = -1;
	private boolean mouseMovePending;
	private float mouseMovePendingX;
	private float mouseMovePendingY;
	private static final AbilityPointTarget clickLocationTemp2 = new AbilityPointTarget();
	/** How far from the clicked unit the same-type selection looks; the picture is narrower than this at any zoom. */
	private static final float NEARBY_SELECT_RANGE = 4096;
	private final Vector3 nearbyWorld = new Vector3();
	private final Vector2 nearbyScreen = new Vector2();
	private final TouchReach touchReach = new TouchReach();
	private final Rectangle worldClip = new Rectangle();
	private final Vector2 reachPoint = new Vector2();
	private final Vector3 dragCameraTargetOrigin = new Vector3();
	/** The press moved the camera to a point of the minimap, and its drag over the minimap goes on doing so. */
	private boolean minimapHeld;
	/** What a touchpad has scrolled of the next row of the alliance window. */
	private float scrolledRows;
	private boolean mouseShiftHeld;
	/** The unit whose portrait is held down: the camera follows it until the press ends. */
	private RenderUnit portraitHeldUnit;
	private final Runnable askPortrait = this::askPortrait;
	private RenderUnit portraitAsked;
	private boolean portraitKnown;
	private final List<MultiSelectUnitStateListener> multiSelectUnitStateListeners = new ArrayList<>();
	private long lastUnitClickTime = 0;
	private RenderWidget lastClickUnit;
	private final AnyClickableUnitFilter anyClickableUnitFilter = new AnyClickableUnitFilter();
	private final AnyTargetableUnitFilter anyTargetableUnitFilter = new AnyTargetableUnitFilter();
	private final SelectionHarvestsTreeFilter selectionHarvestsTreeFilter = new SelectionHarvestsTreeFilter();
	private final MagnetUnitFilter magnetUnitFilter = new MagnetUnitFilter();
	private final CWidgetFilterFunction takenItemFilter = this::isTakenBySelection;

	final MeleeUI ui;
	final TypedLineView typedLine;

	MeleeUIInput(final MeleeUI ui) {
		this.ui = ui;
		this.typedLine = new TypedLineView(ui);
	}

	boolean isUnitSelectable(final RenderWidget mouseOverUnit) {
		if (mouseOverUnit instanceof RenderUnit) {
			final UnitFrameView view = this.ui.unitView;
			return view.unit((RenderUnit) mouseOverUnit) && view.isSelectableByLocal() && !view.isDead()
					&& !view.isHidden();
		}
		return mouseOverUnit.isSelectable(this.ui.war3MapViewer.simulation, this.ui.war3MapViewer.getLocalPlayerIndex())
				&& !isDead(mouseOverUnit);
	}

	/** Whether a widget is dead, from the frame being presented where it has one. */
	private boolean isDead(final RenderWidget widget) {
		final UnitFrameView view = this.ui.unitView;
		return view.widget(widget) && view.isDead();
	}

	private boolean isUntargetableByLocal(final RenderUnit unit) {
		final UnitFrameView view = this.ui.unitView;
		return view.unit(unit) && view.isUntargetableByLocal();
	}

	/** The local player gives orders to the unit: it is theirs, or its owner shares control with them. */
	private boolean isControlledByLocalPlayer(final RenderUnit unit) {
		final UnitFrameView view = this.ui.unitView;
		return view.unit(unit) && view.isControlledByLocal();
	}

	private CUnitType unitTypeOf(final RenderUnit unit) {
		final UnitFrameView view = this.ui.unitView;
		return view.unit(unit) ? view.unitType() : readSimulation(() -> unit.getSimulationUnit().getUnitType());
	}

	/** What the frame on screen does not tell of a unit (one made since) is read from the simulation between two steps. */
	private <T> T readSimulation(final Supplier<T> read) {
		final Object[] result = new Object[1];
		this.ui.war3MapViewer.whileSimulationHeld(() -> result[0] = read.get());
		@SuppressWarnings("unchecked")
		final T value = (T) result[0];
		return value;
	}

	/** The step the interface shows. */
	private int presentedTick() {
		final SimFrame frame = this.ui.unitView.presentedFrame();
		return frame != null ? frame.tick : this.ui.war3MapViewer.simulation.getGameTurnTick();
	}

	private UIFrame getHoveredFrame(final AbstractUIFrame startFrame, final float screenX, final float screenY,
			final String[] includeParent, final String[] ignoreFrame) {
		if (startFrame.isVisible()) {
			final ListIterator<UIFrame> curIterator = startFrame.getChildIterator();
			while (curIterator.hasPrevious()) {
				final UIFrame child = curIterator.previous();
				if ((child instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) child).isTransparent()
						|| ((AbstractRenderableFrame) child).isHiddenByAncestor())) {
					continue;
				}
				UIFrame hit = null;
				if ((child instanceof AbstractUIFrame) && !checkFrameInArray(child, includeParent)) {
					hit = getHoveredFrame((AbstractUIFrame) child, screenX, screenY, includeParent, ignoreFrame);
				}
				else {
					final AbstractRenderableFrame renderFrame = (AbstractRenderableFrame) child;
					if (renderFrame.getRenderBounds().contains(AbstractRenderableFrame.fromHudX(renderFrame, screenX),
							AbstractRenderableFrame.fromHudY(renderFrame, screenY)) && renderFrame.isVisible()
							&& !isBesideConsoleArt(renderFrame, screenX, screenY)) {
						hit = renderFrame;
					}
				}
				if ((hit != null) && !checkFrameInArray(hit, ignoreFrame)) {
					return hit;
				}
			}
		}
		return null;
	}

	/** An edge piece of the console takes up more room than its art, and beside the art is the world. */
	private boolean isBesideConsoleArt(final UIFrame frame, final float uiX, final float uiY) {
		return (frame instanceof TextureFrame) && this.ui.besideConsole(Float.MAX_VALUE, this.besideLeft,
				this.besideRight) && ((uiX < (this.besideLeft.x + this.besideLeft.width)) || (uiX > this.besideRight.x))
				&& (uiY < (this.ui.uiViewport.getWorldHeight() / 2)) && isOfConsole(frame);
	}

	private boolean isOfConsole(final UIFrame frame) {
		for (UIFrame parent = frame.getParent(); parent != null; parent = parent.getParent()) {
			if (parent == this.ui.consoleUI) {
				return true;
			}
		}
		return false;
	}

	private boolean checkFrameInArray(final UIFrame frame, final String[] targetFrames) {
		if ((targetFrames == null) || (frame == null)) {
			return false;
		}
		else {
			if (frame.getName() == null) {
				return false;
			}

			for (int ind = 0; ind < targetFrames.length; ind++) {
				if (frame.getName().startsWith(targetFrames[ind])) {
					return true;
				}
			}
			return false;
		}
	}

	private final class AnyClickableUnitFilter implements PickCache.SameWithinFrame {
		@Override
		public boolean call(final CWidget unit) {
			return isUnitSelectable(MeleeUIInput.this.ui.war3MapViewer.getRenderPeer(unit));
		}
	}

	private final class AnyTargetableUnitFilter implements PickCache.SameWithinFrame {
		@Override
		public boolean call(final CWidget unit) {
			final RenderWidget peer = MeleeUIInput.this.ui.war3MapViewer.getRenderPeer(unit);
			if (peer == null) {
				// No peer yet: a unit made since the frame shown, which only the simulation knows.
				return readSimulation(() -> !unit.isDead());
			}
			// A Locust unit takes no click at all: the click goes through to what lies behind it.
			if ((peer instanceof RenderUnit) && isUntargetableByLocal((RenderUnit) peer)) {
				return false;
			}
			return !isDead(peer);
		}
	}

	/**
	 * A tree near a finger order is only taken when a selected worker would harvest it; anyone else keeps the plain
	 * move to the touched point.
	 */
	private final class SelectionHarvestsTreeFilter implements CWidgetFilterFunction {
		@Override
		public boolean call(final CWidget tree) {
			return readSimulation(() -> isHarvested(tree));
		}

		private boolean isHarvested(final CWidget tree) {
			for (final RenderUnit unit : MeleeUIInput.this.ui.selectedUnits) {
				if (unit.getSimulationUnit().getPlayerIndex() != MeleeUIInput.this.ui.war3MapViewer
						.getLocalPlayerIndex()) {
					continue;
				}
				for (final CAbility ability : unit.getSimulationUnit().getAbilities()) {
					if (ability.isSwitchedOff()) {
						continue;
					}
					if (!(ability instanceof CAbilityHarvest) && !(ability instanceof CAbilityWispHarvest)) {
						continue;
					}
					final CWidgetAbilityTargetCheckReceiver receiver = CWidgetAbilityTargetCheckReceiver.INSTANCE
							.reset();
					ability.checkCanTarget(MeleeUIInput.this.ui.war3MapViewer.simulation, unit.getSimulationUnit(),
							MeleeUIInput.this.ui.localPlayer.getId(), OrderIds.smart, false, tree, receiver);
					if (receiver.getTarget() != null) {
						return true;
					}
				}
			}
			return false;
		}
	}

	/**
	 * Where a tap that misses every unit still takes one: the nearest unit the finger could mean. With a selection of
	 * the player's own only their units are taken, and a mine never is, as the finger meant the ground there.
	 */
	private final class MagnetUnitFilter implements CWidgetFilterFunction {
		private boolean ownOnly;

		MagnetUnitFilter reset() {
			this.ownOnly = false;
			for (final RenderUnit selected : MeleeUIInput.this.ui.selectedUnits) {
				if (isControlledByLocalPlayer(selected)) {
					this.ownOnly = true;
					break;
				}
			}
			return this;
		}

		@Override
		public boolean call(final CWidget widget) {
			SimThreadGuard.assertSim();
			final RenderWidget peer = MeleeUIInput.this.ui.war3MapViewer.getRenderPeer(widget);
			if (peer instanceof RenderItem) {
				// an item is only reached for by a selection that could be sent to it
				return this.ownOnly && isUnitSelectable(peer);
			}
			if (!(peer instanceof RenderUnit) || !isUnitSelectable(peer)) {
				return false;
			}
			if (this.ownOnly && !isControlledByLocalPlayer((RenderUnit) peer)) {
				return false;
			}
			for (final CAbility ability : ((CUnit) widget).getAbilities()) {
				if ((ability instanceof CAbilityGoldMinable) || (ability instanceof CAbilityOverlayedMine)) {
					return false;
				}
			}
			return true;
		}
	}

	private static float fingerTreeTolerancePx() {
		return 24 * Gdx.graphics.getDensity();
	}

	private RenderItem selectedItemWidget;
	private RenderDestructable selectedDestructableWidget;
	/**
	 * A unit selected while the frame on screen still showed it dead. With the simulation on its own thread that frame
	 * can be older than the step the unit came back to life in (a revival and the selection that follows it, by a
	 * script or by the Hero Arena scheme); it is shown once a frame shows it alive, while it is still the selection.
	 */
	private RenderUnit selectedBeforeItsFrame;

	/** Every frame: shows a selected unit the frame on screen showed dead when it was selected, once it lives there. */
	void showSelectionOnceInFrame() {
		final RenderUnit unit = this.selectedBeforeItsFrame;
		if (unit == null) {
			return;
		}
		if ((this.ui.selectedUnit != null) || this.ui.selectedUnits.isEmpty() || (this.ui.selectedUnits.get(0) != unit)) {
			this.selectedBeforeItsFrame = null;
			return;
		}
		if (this.ui.unitView.unit(unit) && !this.ui.unitView.isDead()) {
			selectUnit(unit);
		}
	}

	private void cancelActiveCommand() {
		this.ui.activeCommandUnit = null;
		this.ui.activeCommand = null;
		this.ui.activeCommandOrderId = -1;
	}

	public void selectUnit(RenderUnit unit) {
		flushScriptSelection();
		this.selectedItemWidget = null;
		this.selectedDestructableWidget = null;
		this.selectedBeforeItsFrame = null;
		this.ui.subMenuOrderIdStack.clear();
		if ((unit != null) && this.ui.unitView.unit(unit) && this.ui.unitView.isDead()) {
			if (this.ui.unitView.isFrameMode()) {
				this.selectedBeforeItsFrame = unit;
			}
			unit = null;
		}
		if (this.ui.selectedUnit != null) {
			this.ui.selectedUnit.getSimulationUnit().removeStateListener(this.ui);
		}
		if (unit != this.ui.selectedUnit) {
			cancelActiveCommand();
		}
		if (unit == null) {
			this.ui.infoPanel.dropPortraitWait();
			this.ui.infoPanel.forgetShownUnit();
			this.ui.portrait.setSelectedUnit(null);
		}
		if (unit != this.ui.selectedUnit) {
			this.ui.keepArenaHudModel();
		}
		this.ui.selectedUnit = unit;
		this.ui.commands.setDraggingItem(null);
		if (unit == null) {
			this.ui.commands.clearCommandCard();
			this.ui.commands.clearInventory();
			this.ui.rootFrame.setText(this.ui.simpleNameValue, "");
			this.ui.rootFrame.setText(this.ui.unitLifeText, "");
			this.ui.rootFrame.setText(this.ui.unitManaText, "");
			this.ui.rootFrame.setText(this.ui.simpleClassValue, "");
			this.ui.rootFrame.setText(this.ui.simpleBuildingActionLabel, "");
			this.ui.attack1Icon.setVisible(false);
			this.ui.attack2Icon.setVisible(false);
			this.ui.rootFrame.setText(this.ui.attack1InfoPanelIconLevel, "");
			this.ui.rootFrame.setText(this.ui.attack2InfoPanelIconLevel, "");
			this.ui.rootFrame.setText(this.ui.simpleBuildingBuildingActionLabel, "");
			this.ui.rootFrame.setText(this.ui.simpleBuildingNameValue, "");
			this.ui.armorIcon.setVisible(false);
			this.ui.rootFrame.setText(this.ui.armorInfoPanelIconLevel, "");
			this.ui.simpleBuildTimeIndicator.setVisible(false);
			this.ui.simpleHeroLevelBar.setVisible(false);
			this.ui.simpleBuildingBuildTimeIndicator.setVisible(false);
			this.ui.simpleInfoPanelBuildingDetail.setVisible(false);
			this.ui.simpleInfoPanelItemDetail.setVisible(false);
			this.ui.simpleInfoPanelDestructableDetail.setVisible(false);
			this.ui.simpleInfoPanelUnitDetail.setVisible(false);
			for (final QueueIcon queueIconFrame : this.ui.queueIconFrames) {
				queueIconFrame.setVisible(false);
			}
			this.ui.selectWorkerInsideFrame.setVisible(false);
			this.ui.heroInfoPanel.setVisible(false);
			this.ui.rallyPointInstance.hide();
			this.ui.rallyPointInstance.detach();
			this.ui.inventoryCover.setVisible(true);
			this.ui.inventoryBarFrame.setVisible(false);
			for (final MultiSelectionIcon iconFrame : this.ui.selectedUnitFrames) {
				iconFrame.setVisible(false);
			}
			for (final UIFrame frame : this.ui.selectedUnitHighlightBackdrop) {
				frame.setVisible(false);
			}
			this.ui.commands.hideFlags();
		}
		else {
			unit.getSimulationUnit().addStateListener(this.ui);
			this.ui.infoPanel.waitPortraitForFrame(unit);
			this.ui.reloadSelectedUnitUI();
		}
	}

	public boolean keyDown(final int keycode) {
		flushScriptSelection();
		if (WarsmashConstants.ENABLE_DEBUG && (typingInto() == null)) {
			if (keycode == Input.Keys.Z) {
				this.ui.war3MapViewer.debugDepth++;
			}
			if (keycode == Input.Keys.X) {
				this.ui.war3MapViewer.debugDepth = 0;
			}
			if (keycode == Input.Keys.W) {
				Terrain.WIREFRAME_TERRAIN = !Terrain.WIREFRAME_TERRAIN;
			}
		}
		if (keycode == Input.Keys.BACK) {
			// Back opens the game menu as F10 does; inside the menu or chat it steps back, and a cinematic it skips, as
			// Escape does. The cinematic of a replay goes on whatever is pressed.
			return keyDown((this.ui.isBackTaken()
					|| (this.ui.cinematicPanel.isVisible() && !this.ui.war3MapViewer.isReplayPlayback()))
							? Input.Keys.ESCAPE : Input.Keys.F10);
		}
		if (this.ui.smashEscMenu.isVisible()) {
			return this.ui.menus.menuKeyDown(keycode);
		}
		if (heldByScriptFocus()) {
			// Escape lets go of the text box; Enter reaches it, which tells the script, and the box keeps the keys.
			if (keycode == Input.Keys.ESCAPE) {
				this.ui.takeScriptFocus(null);
			}
			else {
				this.ui.scriptFocus.keyDown(keycode);
			}
			return true;
		}
		if (this.ui.chat.isEntryOpen()) {
			return this.ui.chat.entryKeyDown(keycode);
		}
		if (this.ui.messages.pressScriptDialogHotkey(keycode)) {
			return true;
		}
		if ((this.ui.replayPanel != null) && this.ui.replayPanel.keyDown(keycode)) {
			return true;
		}
		if (this.ui.menus.isUpperBarLocked()
				&& ((keycode == Input.Keys.F9) || (keycode == Input.Keys.F10) || (keycode == Input.Keys.F11)
						|| (keycode == Input.Keys.F12))) {
			return true;
		}
		if (keycode == Input.Keys.F10) {
			this.ui.openMenuAction.run();
			return true;
		}
		if (keycode == Input.Keys.F12) {
			this.ui.menus.toggleChatOrLog();
			return true;
		}
		if (this.ui.messageLog.isVisible() && this.ui.messageLog.keyDown(keycode)) {
			return true;
		}
		if ((keycode == Input.Keys.ESCAPE) && this.ui.chat.isDialogVisible()) {
			this.ui.chatOpenEntryAfterDialog = false;
			this.ui.chat.hideDialog();
			return true;
		}
		if ((keycode == Input.Keys.ENTER) || (keycode == Input.Keys.NUMPAD_ENTER)) {
			this.ui.chat.openEntry(isShiftDown() ? MeleeChat.Recipient.ALL
					: isControlDown() ? MeleeChat.Recipient.ALLIES : null);
			return true;
		}
		if ((keycode == Input.Keys.ESCAPE) && this.ui.allianceDialog.isVisible()) {
			this.ui.allianceDialog.setVisible(false);
			return true;
		}
		if ((keycode == Input.Keys.ESCAPE) && this.ui.heroPanels.isVisible()) {
			this.ui.heroPanels.close();
			return true;
		}
		if ((keycode == Input.Keys.ESCAPE) && this.ui.minimapSignalTargeting) {
			this.ui.minimapSignalTargeting = false;
			return true;
		}
		if (keycode == Input.Keys.ESCAPE) {
			this.ui.unitOrderListener.issueGuiPlayerEvent(JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId());
			if (this.ui.userControlEnabled && (this.ui.activeCommand != null) && (this.ui.draggingItem == null)) {
				this.ui.commands.openMenu(this.ui.commands.getSubMenuOrderId());
			}
			else if (this.ui.userControlEnabled && (this.ui.draggingItem == null)) {
				// Measured on 1.29: Escape presses the Cancel button of the command card, so it takes back the
				// last item of a queue, a research, an upgrade or a construction.
				if (!pressCancelOrderButton() && !this.ui.commands.leaveSubMenu()) {
					pressCommandCardKey(NO_LETTER, keycode);
				}
			}
			return true;
		}
		if (!this.ui.userControlEnabled) {
			return false;
		}
		if (keycode == Input.Keys.TAB) {
			if (this.ui.selectedUnits.size() > 1) {
				if (isShiftDown()) {
					advanceSelectedSubGroupReverse();
				}
				else {
					advanceSelectedSubGroup();
				}
				this.ui.war3MapViewer.getUiSounds().getSound("SubGroupSelectionChange")
						.play(this.ui.uiScene.audioContext, 0, 0, 0);
				return true;
			}
		}
		if ((keycode == Input.Keys.SPACE) && this.ui.getCameraManager().jumpToQuickPosition()) {
			return true;
		}
		if ((keycode == Input.Keys.BACKSPACE) && this.ui.groups.jumpToNextTownHall()) {
			return true;
		}
		if (keycode == Input.Keys.F9) {
			this.ui.menus.questKeyPressed();
			return true;
		}
		if (keycode == Input.Keys.F11) {
			this.ui.menus.allianceKeyPressed();
			return true;
		}
		if ((keycode == Input.Keys.A) && isAltDown()) {
			if (this.ui.minimapPanel.allyFilterEnabled) {
				this.ui.minimapPanel.setAllyColorFilterByPlayer(Math.max(0,
						this.ui.war3MapViewer.getAllyColorFilter().getState()) + 1);
			}
			return true;
		}
		if ((keycode == Input.Keys.G) && isAltDown()) {
			this.ui.minimapPanel.beginMinimapSignal();
			return true;
		}
		if ((keycode == Input.Keys.T) && isAltDown()) {
			this.ui.minimapPanel.setMinimapTerrain(!GameOptions.get().isMinimapTerrain());
			return true;
		}
		if ((keycode == Input.Keys.R) && isAltDown()) {
			if (this.ui.minimapPanel.creepFilterEnabled) {
				this.ui.minimapPanel.setMinimapCreeps(!this.ui.minimapPanel.isCreepCampsOn());
			}
			return true;
		}
		if ((keycode == Input.Keys.F) && isAltDown()) {
			this.ui.minimapPanel.setFormationMovement(!GameOptions.get().isFormationMovement());
			return true;
		}
		if ((keycode >= Input.Keys.F1) && (keycode < (Input.Keys.F1 + MeleeUIControlGroups.HERO_HOTKEYS))
				&& this.ui.groups.heroHotkeyPressed(keycode - Input.Keys.F1)) {
			return true;
		}
		if ((keycode == Input.Keys.F8) && !this.ui.idleWorkers.isEmpty()) {
			this.ui.groups.idleWorkerClicked(false);
			return true;
		}
		final KeyUse use = KeyUse.of(keycode, this.ui.inventoryBarFrame.isVisible() ? this.ui.inventoryWidth : 0,
				isControlDown() || isShiftDown(), this.ui.groups.hasLivingUnits(keycode - Input.Keys.NUM_0),
				isOnCommandCard(keycode));
		if (use == KeyUse.CONTROL_GROUP) {
			final int group = keycode - Input.Keys.NUM_0;
			if (isControlDown()) {
				this.ui.groups.assignControlGroup(group, false);
			}
			else if (isShiftDown()) {
				this.ui.groups.assignControlGroup(group, true);
			}
			else {
				this.ui.groups.selectControlGroup(group);
			}
			return true;
		}
		if (use == KeyUse.INVENTORY) {
			if (pressInventorySlot(KeyUse.inventorySlot(keycode, this.ui.inventoryWidth))) {
				return true;
			}
		}
		else if (pressCommandCardKey(keyLetter(keycode), keycode)) {
			return true;
		}
		final boolean camera = this.ui.cameraManager.keyDown(keycode);
		if (camera && ((keycode == Input.Keys.LEFT) || (keycode == Input.Keys.RIGHT) || (keycode == Input.Keys.UP)
				|| (keycode == Input.Keys.DOWN))) {
			// The arrow keys move the camera by hand, which lets go of the hero it followed.
			this.ui.arenaFollow = false;
		}
		return camera;
	}

	/** The key uses the item of the slot as a click on its button does; false when the slot holds nothing to use. */
	private boolean pressInventorySlot(final int slot) {
		if ((this.ui.draggingItem != null) || this.ui.war3MapViewer.isReplayPlayback()) {
			return false;
		}
		final CommandCardIcon icon = this.ui.inventoryIcons[slot / this.ui.inventoryWidth][slot % this.ui.inventoryWidth];
		if (this.ui.isPressLost(icon)) {
			return true;
		}
		if (!icon.isUsable()) {
			return false;
		}
		icon.onClick(Input.Buttons.LEFT);
		this.ui.war3MapViewer.getUiSounds().getSound("InterfaceClick").play(this.ui.uiScene.audioContext, 0, 0, 0);
		return true;
	}

	private boolean pressCancelOrderButton() {
		if (this.ui.war3MapViewer.isReplayPlayback()) {
			return false;
		}
		for (int j = 0; j < MeleeUI.COMMAND_CARD_HEIGHT; j++) {
			for (int i = 0; i < MeleeUI.COMMAND_CARD_WIDTH; i++) {
				if (this.ui.commandCard[j][i].isCancelOrderButton()) {
					if (this.ui.isPressLost(this.ui.commandCard[j][i])) {
						return true;
					}
					this.ui.commandCard[j][i].onClick(Input.Buttons.LEFT);
					this.ui.war3MapViewer.getUiSounds().getSound("InterfaceClick")
							.play(this.ui.uiScene.audioContext, 0, 0, 0);
					return true;
				}
			}
		}
		return false;
	}

	/** Whether a button of the command card shows the key, be it a grey one. */
	private boolean isOnCommandCard(final int keycode) {
		if (this.ui.war3MapViewer.isReplayPlayback()) {
			return false;
		}
		final char c = keyLetter(keycode);
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				if (icon.isVisible() && (icon.getHotkey() != 0) && icon.checkHotkey(c, keycode)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean pressCommandCardKey(final char c, final int keycode) {
		if (this.ui.war3MapViewer.isReplayPlayback()) {
			// The replay's panel covers the card, and no order of the viewer reaches the recorded game.
			return false;
		}
		final boolean grid = this.ui.war3MapViewer.getAbilityDataUI().isGridLayout();
		boolean unanswered = false;
		for (int j = 0; j < MeleeUI.COMMAND_CARD_HEIGHT; j++) {
			for (int i = 0; i < MeleeUI.COMMAND_CARD_WIDTH; i++) {
				final CommandCardIcon icon = this.ui.commandCard[j][i];
				if (!icon.isVisible()
						|| !slotMatches(grid, icon.getHotkey(), c, keycode, this.ui.commandCardGridHotkeys[j][i])) {
					continue;
				}
				// A grey button keeps its key from no other one that has the same.
				unanswered = true;
				if (icon.answers() && !this.ui.isPressLost(icon)) {
					icon.onClick(Input.Buttons.LEFT);
					this.ui.war3MapViewer.getUiSounds().getSound("InterfaceClick")
							.play(this.ui.uiScene.audioContext, 0, 0, 0);
					return true;
				}
			}
		}
		return unanswered;
	}

	/**
	 * Whether a key presses a command card button. The buttons carry the keys the player chose in the hotkey editor (the
	 * grid layout already gives each its place's key), so a button with a key answers to that key only; one without a key
	 * answers to its place's key in the grid layout.
	 */
	static boolean slotMatches(final boolean grid, final char hotkey, final char c, final int keycode,
			final int gridKeycode) {
		if (hotkey != 0) {
			return CommandCardIcon.hotkeyMatches(hotkey, c, keycode);
		}
		return grid && (keycode == gridKeycode);
	}

	/** What a key without a character gives: never equal to a button's key. */
	static final char NO_LETTER = '\0';

	/**
	 * The character of a key: a one-character key's own, a digit also for the numeric pad, a space for the space bar,
	 * {@link #NO_LETTER} for the others (Shift, arrows, function keys); libGDX has no name for some key codes.
	 */
	static char keyLetter(final int keycode) {
		if (keycode == Input.Keys.SPACE) {
			return ' ';
		}
		if ((keycode >= Input.Keys.NUMPAD_0) && (keycode <= Input.Keys.NUMPAD_9)) {
			return (char) ('0' + (keycode - Input.Keys.NUMPAD_0));
		}
		final String keyString = Input.Keys.toString(keycode);
		return (keyString != null) && (keyString.length() == 1) ? keyString.charAt(0) : NO_LETTER;
	}

	static int virtualKeyToKeycode(final int virtualKey) {
		if ((virtualKey >= 'A') && (virtualKey <= 'Z')) {
			return Input.Keys.A + (virtualKey - 'A');
		}
		if ((virtualKey >= '0') && (virtualKey <= '9')) {
			return Input.Keys.NUM_0 + (virtualKey - '0');
		}
		switch (virtualKey) {
		case 0x08:
			return Input.Keys.BACKSPACE;
		case 0x09:
			return Input.Keys.TAB;
		case 0x0D:
			return Input.Keys.ENTER;
		case 0x1B:
			return Input.Keys.ESCAPE;
		case 0x20:
			return Input.Keys.SPACE;
		default:
			return Input.Keys.UNKNOWN;
		}
	}

	/** A text box of the map's interface with the focus, still showing: the keys go to it and not to the game. */
	private boolean heldByScriptFocus() {
		if (this.ui.scriptFocus == null) {
			return false;
		}
		if (!this.ui.scriptFocus.isVisibleOnScreen()) {
			this.ui.takeScriptFocus(null);
			return false;
		}
		return true;
	}

	/** The text box that has the keys, or null while they are the game's or the menu's. */
	FocusableFrame typingInto() {
		if (this.ui.menuFocus != null) {
			return this.ui.menuFocus;
		}
		if (this.ui.smashEscMenu.isVisible()) {
			return null;
		}
		if (heldByScriptFocus()) {
			return this.ui.scriptFocus;
		}
		return this.ui.chat.isEntryOpen() ? this.ui.chat.getEntryBox() : null;
	}

	/** Every frame: the key held in a text box that moves or deletes does so again; a script hears of it as of a press. */
	void repeatHeldKey(final float deltaTime) {
		final FocusableFrame box = typingInto();
		if ((box != null) && box.isKeyRepeating(deltaTime)) {
			this.ui.war3MapViewer.whileSimulationHeld(box::repeatKey);
		}
	}

	public boolean keyTyped(final char character) {
		final FocusableFrame box = typingInto();
		final boolean forBox = this.heldKeys.types(box);
		if (box == null) {
			return false;
		}
		if (!forBox) {
			return true;
		}
		if (box == this.ui.menuFocus) {
			return box.keyTyped(character);
		}
		if (box == this.ui.scriptFocus) {
			box.keyTyped(character);
			return true;
		}
		return this.ui.chat.entryKeyTyped(character);
	}

	public boolean keyUp(final int keycode) {
		return this.ui.cameraManager.keyUp(keycode);
	}

	public boolean scrolled(final float amountX, final float amountY) {
		if ((this.ui.frameEvents != null) && (this.ui.mouseOverUIFrame != null)) {
			this.ui.frameEvents.mouseWheel(this.ui.mouseOverUIFrame, -amountY);
		}
		if (!this.ui.userControlEnabled) {
			return false;
		}
		if (scrollFrames(amountY)) {
			return true;
		}
		if (amountY == Math.rint(amountY)) {
			this.ui.cameraManager.scrolled((int) amountY);
		}
		else {
			this.ui.cameraManager.zoomed(amountY);
		}
		return false;
	}

	/** A touchpad scrolls by parts of a row, which add up. */
	private boolean scrollFrames(final float amountY) {
		MeleeUI.screenCoordsVector.set(VirtualCursor.getX(), VirtualCursor.getY());
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		final float uiX = MeleeUI.screenCoordsVector.x;
		final float uiY = MeleeUI.screenCoordsVector.y;
		final int rows = (int) (this.scrolledRows + amountY);
		if (!(this.ui.allianceDialog.isVisible() && this.ui.allianceDialog.scroll(uiX, uiY, rows))
				&& !this.ui.questDialog.scroll(uiX, uiY, rows) && !this.ui.heroPanels.scroll(uiX, uiY, rows)
				&& !scrollFrameAt(uiX, uiY, rows)) {
			this.scrolledRows = 0;
			return false;
		}
		this.scrolledRows += amountY - rows;
		return true;
	}

	/** The text area or list that is frontmost under the point; a pinch comes as a wheel too and is the camera's. */
	private boolean scrollFrameAt(final float uiX, final float uiY, final int rows) {
		if (VirtualCursor.isFingerInput()) {
			return false;
		}
		UIFrame frame = getHoveredFrame(this.ui.rootFrame, uiX, uiY, this.ui.includeFrames, this.ui.ignoreFrames);
		if (frame instanceof AbstractUIFrame) {
			// a window that counts as one frame
			frame = getHoveredFrame((AbstractUIFrame) frame, uiX, uiY, null, null);
		}
		if (frame instanceof TextAreaFrame) {
			return ((TextAreaFrame) frame).scrollLines(this.ui.rootFrame, this.ui.uiViewport, rows);
		}
		if ((frame instanceof ListBoxFrame) && (((ListBoxFrame) frame).getScrollBarFrame() != null)) {
			((ListBoxFrame) frame).scrollItems(this.ui.rootFrame, this.ui.uiViewport, rows);
			return true;
		}
		return false;
	}

	/**
	 * The local player's mouse events for the map's triggers. They go out as commands, like orders, so every machine
	 * and a replay fire them in the same step; only over the game world (not the interface), with the point of the
	 * ground under the pointer, and only while a trigger listens, as the original sends them. A move is sent at most
	 * once per game step, the last position winning. A finger is the left button; a two-finger pan the middle one.
	 */
	void sendMouseEvent(final JassGameEventsWar3 eventType, final int screenX, final int screenY,
			final float worldScreenY, final int button) {
		if (this.ui.scoreScreen.isVisible() || (this.ui.unitOrderListener == null)) {
			return;
		}
		final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
		if ((localPlayerIndex < 0) || !this.ui.localPlayerListens(eventType)) {
			return;
		}
		if ((screenX < 0) || (screenY < 0) || (screenX >= Gdx.graphics.getWidth())
				|| (screenY >= Gdx.graphics.getHeight())) {
			return;
		}
		final Vector2 uiPoint = this.mouseEventScreen.set(screenX, screenY);
		this.ui.uiViewport.unproject(uiPoint);
		if (this.ui.meleeUIMinimap.containsMouse(uiPoint.x, uiPoint.y) || (getHoveredFrame(this.ui.rootFrame,
				uiPoint.x, uiPoint.y, this.ui.includeFrames, this.ui.ignoreFrames) != null)) {
			return;
		}
		if (!this.ui.war3MapViewer.getClickLocation(this.mouseEventLocation, screenX, (int) worldScreenY, false,
				false)) {
			return;
		}
		final float x = this.mouseEventLocation.x;
		final float y = this.mouseEventLocation.y;
		if (eventType == JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE) {
			final int tick = presentedTick();
			if (tick == this.mouseMoveSentTick) {
				this.mouseMovePending = true;
				this.mouseMovePendingX = x;
				this.mouseMovePendingY = y;
				return;
			}
			this.mouseMoveSentTick = tick;
			this.mouseMovePending = false;
			this.ui.unitOrderListener.mouseEvent(eventType.getEventId(), x, y, 0);
			return;
		}
		this.ui.unitOrderListener.mouseEvent(eventType.getEventId(), x, y, mouseButtonType(button));
	}

	/** The last move of a step that already sent one goes out in the next step. */
	void flushMouseMove() {
		if (!this.mouseMovePending || (this.ui.unitOrderListener == null)) {
			return;
		}
		final int tick = presentedTick();
		if (tick != this.mouseMoveSentTick) {
			this.mouseMovePending = false;
			this.mouseMoveSentTick = tick;
			this.ui.unitOrderListener.mouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE.getEventId(),
					this.mouseMovePendingX, this.mouseMovePendingY, 0);
		}
	}

	/** The numbers of MOUSE_BUTTON_TYPE_LEFT, _MIDDLE and _RIGHT in common.j. */
	static int mouseButtonType(final int button) {
		switch (button) {
		case Input.Buttons.LEFT:
			return 1;
		case Input.Buttons.MIDDLE:
			return 2;
		case Input.Buttons.RIGHT:
			return 3;
		default:
			return 0;
		}
	}

	private void frameMouseDown(final ClickableFrame frame) {
		if (this.ui.frameEvents != null) {
			this.ui.frameEvents.mouseDown(frame);
		}
	}

	private void frameMouseUp(final ClickableFrame frame) {
		if (this.ui.frameEvents != null) {
			this.ui.frameEvents.mouseUp(frame);
		}
	}

	private void frameClick(final ClickableFrame frame) {
		if (this.ui.frameEvents != null) {
			this.ui.frameEvents.click(frame);
		}
	}

	/**
	 * The portrait of the console is pressed: the camera follows the unit it shows while the press lasts, and stays at
	 * it after the release, so that a tap too short to be followed gets there too.
	 */
	void pressPortrait() {
		final RenderUnit unit = this.ui.getSelectedUnit();
		// A camera that a map script ties to a unit is the script's.
		if ((this.ui.activeCommand != null) || (unit == null)
				|| (this.ui.getCameraManager().getTargetControllerUnit() != null) || !isKnownPlace(unit)) {
			return;
		}
		this.portraitHeldUnit = unit;
		this.ui.getCameraManager().setTargetController(unit, 0, 0, false);
	}

	void releasePortrait() {
		final RenderUnit held = this.portraitHeldUnit;
		if ((held != null) && (this.ui.getCameraManager().getTargetControllerUnit() == held) && isKnownPlace(held)) {
			this.ui.getCameraManager().panToTimed(held.getX(), held.getY(), 0);
		}
		dropPortraitHold();
	}

	private boolean isKnownPlace(final RenderUnit unit) {
		this.portraitAsked = unit;
		this.ui.war3MapViewer.whileSimulationHeld(this.askPortrait);
		return this.portraitKnown;
	}

	private void askPortrait() {
		final CUnit shown = this.portraitAsked.getSimulationUnit();
		this.portraitKnown = portraitLeadsTo(shown.isDead(), shown.isHidden(),
				shown.isVisible(this.ui.war3MapViewer.simulation, this.ui.localPlayer.getId()));
	}

	/** An enemy that left sight keeps its place to itself, and a unit that is out of the world has none. */
	static boolean portraitLeadsTo(final boolean dead, final boolean hidden, final boolean visible) {
		return !dead && !hidden && visible;
	}

	/** On every frame: a held portrait lets go of a unit whose place the player no longer knows. */
	void updatePortraitHold() {
		if ((this.portraitHeldUnit != null) && !isKnownPlace(this.portraitHeldUnit)) {
			dropPortraitHold();
		}
	}

	private void dropPortraitHold() {
		if (this.portraitHeldUnit == null) {
			return;
		}
		if (this.ui.getCameraManager().getTargetControllerUnit() == this.portraitHeldUnit) {
			this.ui.getCameraManager().setTargetController(null, 0, 0, false);
		}
		this.portraitHeldUnit = null;
	}

	public boolean touchDown(final int screenX, final int screenY, final float worldScreenY, final int button) {
		flushScriptSelection();
		this.touchReach.clear();
		this.minimapHeld = false;
		if (this.ui.scoreScreen.isVisible()) {
			// The score screen ends the game, also a game ended in a cinematic that took the player's control away;
			// nothing under it takes clicks.
			MeleeUI.screenCoordsVector.set(screenX, screenY);
			this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
			final UIFrame clickedUIFrame = this.ui.rootFrame.touchDown(MeleeUI.screenCoordsVector.x,
					MeleeUI.screenCoordsVector.y, button);
			if (clickedUIFrame instanceof ClickableFrame) {
				hold((ClickableFrame) clickedUIFrame);
			}
			return true;
		}
		if (!this.ui.userControlEnabled) {
			return false;
		}
		this.ui.allowDrag = false;
		if (button == Input.Buttons.FORWARD) {
			if (this.ui.selectedUnits.size() > 1) {
				advanceSelectedSubGroup();
				this.ui.war3MapViewer.getUiSounds().getSound("SubGroupSelectionChange")
						.play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
			return false;
		}
		else if (button == Input.Buttons.BACK) {
			if (this.ui.selectedUnits.size() > 1) {
				advanceSelectedSubGroupReverse();
				this.ui.war3MapViewer.getUiSounds().getSound("SubGroupSelectionChange")
						.play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
			return false;
		}
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		if (this.typedLine.contains(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)) {
			this.typedLine.press(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y, button);
			return true;
		}
		if (this.ui.allianceDialog.tradeClick(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y,
				button == Input.Buttons.RIGHT, isShiftDown())) {
			return true;
		}
		if ((button == Input.Buttons.LEFT) && controlGroupBarTakesClicks() && !this.ui.smashEscMenu.isVisible()) {
			final int groupSlot = this.ui.groups.touchOverlaySlotAt(screenX, screenY);
			if (groupSlot == ControlGroupBar.SHIFT_SLOT) {
				this.mouseShiftHeld = true;
				TouchInputRouter.mouseShift(true);
				return true;
			}
			if (groupSlot >= 0) {
				this.ui.groups.selectControlGroupSlot(groupSlot);
				return true;
			}
		}
		if (!this.ui.smashEscMenu.isVisible()
				&& this.ui.meleeUIMinimap.containsMouse(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)
				&& !this.ui.isMinimapCovered(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)) {
			final Vector2 worldPoint = this.ui.meleeUIMinimap.getWorldPointFromScreen(MeleeUI.screenCoordsVector.x,
					MeleeUI.screenCoordsVector.y);
			if ((button == Input.Buttons.LEFT)
					&& (this.ui.minimapSignalTargeting || ((this.ui.activeCommand == null) && isAltDown()))) {
				this.ui.minimapPanel.sendMinimapSignal(worldPoint.x, worldPoint.y);
				return true;
			}
			if (minimapClickGivesOrder(button, this.ui.activeCommand != null, this.ui.activeCommandUnit != null)) {
				// As in the original game, a click on the minimap while an order is being targeted gives it there.
				MeleeUI.clickLocationTemp.set(worldPoint.x, worldPoint.y,
						this.ui.war3MapViewer.getWalkableRenderHeight(worldPoint.x, worldPoint.y));
				issueActiveCommandAtClickLocation(isShiftDown());
				return true;
			}
			if ((button == Input.Buttons.RIGHT) && this.ui.minimapSignalTargeting) {
				this.ui.minimapSignalTargeting = false;
				return true;
			}
			if ((button == Input.Buttons.RIGHT) && (this.ui.activeCommand != null)) {
				this.ui.activeCommandUnit = null;
				this.ui.activeCommand = null;
				this.ui.activeCommandOrderId = -1;
				if (this.ui.draggingItem != null) {
					this.ui.commands.setDraggingItem(null);
				}
				this.ui.commands.clearAndRepopulateCommandCard();
				return true;
			}
			if ((button == Input.Buttons.RIGHT) && !this.ui.selectedUnits.isEmpty()) {
				// As in the original game, a right click on the minimap orders the selection there.
				rightClickMoveTo(worldPoint.x, worldPoint.y);
				return true;
			}
			this.minimapHeld = true;
			this.ui.arenaFollow = false;
			this.ui.cameraManager.jumpTo(worldPoint.x, worldPoint.y);
			return true;
		}
		if ((button == Input.Buttons.LEFT) && VirtualCursor.isFingerInput() && isBesideButtons()) {
			this.touchReach.press(screenX, screenY, TouchReach.radius(Gdx.graphics.getDensity()), this::isClickableAt);
			MeleeUI.screenCoordsVector.set(this.touchReach.x(screenX), this.touchReach.y(screenY));
			this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		}
		final UIFrame clickedUIFrame = this.ui.rootFrame.touchDown(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y, button);
		if (button == Input.Buttons.RIGHT) {
			final RenderUnit selected = this.ui.getSelectedUnit();
			TouchInputRouter.debug("right click: frame=" + (clickedUIFrame == null ? "none" : clickedUIFrame.getName())
					+ " command=" + (this.ui.activeCommand != null) + " own="
					+ ((selected != null) && isControlledByLocalPlayer(selected)));
		}
		if (!this.ui.smashEscMenu.isVisible()) {
			// A click on a text box gives it the keys; a click anywhere else takes them back.
			this.ui.takeScriptFocus((clickedUIFrame instanceof FocusableFrame)
					&& ((FocusableFrame) clickedUIFrame).isFocusable() ? (FocusableFrame) clickedUIFrame : null);
		}
		if (this.ui.smashEscMenu.isVisible()) {
			this.ui.gameMenu.pressed(clickedUIFrame);
			if (clickedUIFrame == null) {
				return true;
			}
		}
		if ((clickedUIFrame == null) && this.ui.questDialog.contains(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y)) {
			return true;
		}
		if ((clickedUIFrame == null) && (this.ui.chat.dialogContains(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y) || this.ui.messageLog.contains(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y))) {
			return true;
		}
		if ((clickedUIFrame == null) && this.ui.allianceDialog.contains(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y)) {
			// The window's background takes the click instead of the map under it.
			return true;
		}
		if ((clickedUIFrame == null) && this.ui.heroPanels.contains(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y)) {
			this.ui.heroPanels.putDown();
			return true;
		}
		if ((clickedUIFrame != null) && this.ui.minimapSignalTargeting) {
			this.ui.minimapSignalTargeting = false;
		}
		// The console between its buttons takes no click but is no ground either; only the calling off of a command, a
		// signal or a carried item goes on from there.
		final boolean onInterface = (clickedUIFrame == null) && isInterfaceAt(screenX, screenY);
		if (onInterface && ((button != Input.Buttons.RIGHT)
				|| ((this.ui.activeCommand == null) && !this.ui.minimapSignalTargeting))) {
			if (button == Input.Buttons.RIGHT) {
				this.ui.arenaRightClick(screenX, screenY);
			}
			return false;
		}
		if ((clickedUIFrame == null) && (button == Input.Buttons.LEFT)
				&& (this.ui.minimapSignalTargeting || ((this.ui.activeCommand == null) && isAltDown()))) {
			if (this.ui.war3MapViewer.getClickLocation(MeleeUI.clickLocationTemp, screenX, (int) worldScreenY, true,
					true)) {
				this.ui.minimapPanel.sendMinimapSignal(MeleeUI.clickLocationTemp.x, MeleeUI.clickLocationTemp.y);
			}
			return true;
		}
		if ((clickedUIFrame == null) && (button == Input.Buttons.RIGHT) && this.ui.minimapSignalTargeting) {
			this.ui.minimapSignalTargeting = false;
			return true;
		}
		if (clickedUIFrame == null) {
			// try to interact with world
			if ((this.ui.activeCommand != null) && (button != Input.Buttons.MIDDLE)) {
				if (button == Input.Buttons.RIGHT) {
					this.ui.activeCommandUnit = null;
					this.ui.activeCommand = null;
					this.ui.activeCommandOrderId = -1;
					if (this.ui.draggingItem != null) {
						this.ui.commands.setDraggingItem(null);
					}
					this.ui.commands.clearAndRepopulateCommandCard();
				}
				else if (button == Input.Buttons.LEFT) {
					final boolean shiftDown = isShiftDown();
					this.ui.commands.activeCommandUnitTargetFilter.reset();
					RenderWidget rayPickUnit = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY,
							this.ui.commands.activeCommandUnitTargetFilter);
					if ((rayPickUnit == null) && VirtualCursor.isFingerInput()
							&& ((this.ui.activeCommand instanceof CAbilityHarvest)
									|| (this.ui.activeCommand instanceof CAbilityWispHarvest))) {
						rayPickUnit = this.ui.war3MapViewer.pickNearestTree(screenX, worldScreenY,
								fingerTreeTolerancePx(), this.ui.commands.activeCommandUnitTargetFilter);
						if (rayPickUnit != null) {
							this.ui.commands.activeCommandUnitTargetFilter.reset();
						}
					}
					if (rayPickUnit != null) {
						this.ui.commands.useActiveCommandOnUnit(shiftDown, rayPickUnit);
					}
					else {
						if (this.ui.war3MapViewer.getClickLocation(MeleeUI.clickLocationTemp, screenX, (int) worldScreenY,
								this.ui.activeCommandUnit.getSimulationUnit().isMovementOnWaterAllowed(), true)) {
							issueActiveCommandAtClickLocation(shiftDown);
						}

					}
				}
			}
			else {
				if ((button == Input.Buttons.LEFT) && hitTrackable(screenX, worldScreenY)) {
					return true;
				}
				if (button == Input.Buttons.RIGHT) {
					if ((this.ui.getSelectedUnit() != null) && isControlledByLocalPlayer(this.ui.getSelectedUnit())) {
						RenderWidget rayPickUnit = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY,
								this.anyClickableUnitFilter);
						if (rayPickUnit == null) {
							rayPickUnit = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY,
									this.anyTargetableUnitFilter);
						}
						if (rayPickUnit == null) {
							rayPickUnit = magnetOrderTarget(screenX, worldScreenY);
						}
						rayPickUnit = itemUnderSelf(rayPickUnit, screenX, worldScreenY);
						rayPickUnit = itemBesideTree(rayPickUnit, screenX, worldScreenY);
						if ((rayPickUnit == null) && VirtualCursor.isFingerInput()) {
							rayPickUnit = this.ui.war3MapViewer.pickNearestTree(screenX, worldScreenY,
									fingerTreeTolerancePx(), this.selectionHarvestsTreeFilter);
						}
						if (rayPickUnit != null) {
							boolean ordered = false;
							boolean rallied = false;
							boolean attacked = false;
							final CUnit itemPicker = chooseItemPicker(rayPickUnit.getSimulationWidget());
							final List<RenderUnit> itemWalkers = new ArrayList<>();
							for (final RenderUnit unit : this.ui.selectedUnits) {
								CAbility abilityToUse = null;
								CWidget targetToUse = null;
								for (final CAbility ability : unit.getSimulationUnit().getAbilities()) {
									if (ability.isSwitchedOff()) {
										continue;
									}
									CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
									ability.checkCanTarget(this.ui.war3MapViewer.simulation, unit.getSimulationUnit(),
											this.ui.localPlayer.getId(), OrderIds.smart, false,
											rayPickUnit.getSimulationWidget(),
											CWidgetAbilityTargetCheckReceiver.INSTANCE);
									final CWidget targetWidget = CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget();
									if (targetWidget != null) {
										abilityToUse = ability;
										targetToUse = targetWidget;
									}
								}
								if ((abilityToUse instanceof CAbilityInventory) && (itemPicker != null)
										&& (unit.getSimulationUnit() != itemPicker)) {
									itemWalkers.add(unit);
									ordered = true;
								}
								else if (abilityToUse != null) {
									this.ui.unitOrderListener.issueTargetOrder(unit.getSimulationUnit().getHandleId(),
											abilityToUse.getHandleId(), OrderIds.smart, targetToUse.getHandleId(),
											isShiftDown());
									rallied |= abilityToUse instanceof CAbilityRally;
									attacked |= abilityToUse instanceof CAbilityAttack;
									ordered = true;
								}
							}
							if (!itemWalkers.isEmpty()) {
								rightClickMoveTo(rayPickUnit.getSimulationWidget().getX(),
										rayPickUnit.getSimulationWidget().getY(), itemWalkers, false);
							}
							if (ordered) {
								this.ui.war3MapViewer.showTargetFeedback(rayPickUnit);
								final UnitSound yesSound = attacked ? this.ui.getSelectedUnit().soundset.yesAttack
										: this.ui.getSelectedUnit().soundset.yes;
								if (yesSound.playUnitResponse(this.ui.war3MapViewer.worldScene.audioContext,
										this.ui.getSelectedUnit())) {
									this.ui.infoPanel.portraitTalk(yesSound);
								}
								if (rallied) {
									this.ui.war3MapViewer.getUiSounds().getSound("RallyPointPlace")
											.play(this.ui.uiScene.audioContext, 0, 0, 0);
								}
								this.ui.selectedSoundCount = 0;
							}
							else {
								rightClickMove(screenX, worldScreenY);
							}
						}
						else {
							rightClickMove(screenX, worldScreenY);
						}
					}
				}
				else {
					if (!this.ui.war3MapViewer.getClickLocation(this.ui.lastMouseClickLocation, screenX, (int) worldScreenY, true,
							true)) {
						return false;
					}
					this.ui.lastMouseDragStart.set(this.ui.lastMouseClickLocation);
					this.ui.lastMouseDragCameraTargetStart.set(this.ui.cameraManager.target);
					holdCamera();
					this.ui.allowDrag = true;
					this.ui.draggingMouseButton = button;
					if (button == Input.Buttons.MIDDLE) {
						this.ui.arenaFollow = false;
					}
				}
			}
		}
		else {
			if (this.ui.smashEscMenu.isVisible()) {
				this.ui.menuFocusFromTouch = true;
				this.ui.menus.setMenuFocus(clickedUIFrame instanceof FocusableFrame ? (FocusableFrame) clickedUIFrame
						: null);
				this.ui.menuFocusFromTouch = false;
			}
			if (clickedUIFrame instanceof ClickableFrame) {
				press((ClickableFrame) clickedUIFrame);
			}
		}
		return false;
	}

	void press(final ClickableFrame frame) {
		if (this.ui.isPressLost(frame)) {
			return;
		}
		hold(frame);
	}

	private void hold(final ClickableFrame frame) {
		letGo();
		this.ui.mouseDownUIFrame = frame;
		frame.mouseDown(this.ui.rootFrame, this.ui.uiViewport);
		frameMouseDown(frame);
	}

	/** The button that is held comes up without being clicked. */
	void letGo() {
		final ClickableFrame held = this.ui.mouseDownUIFrame;
		if (held != null) {
			this.ui.mouseDownUIFrame = null;
			this.ui.heroPanels.drop(null);
			held.mouseCalledOff(this.ui.rootFrame, this.ui.uiViewport);
			frameMouseUp(held);
		}
	}

	/** Whether the point in {@code screenCoordsVector}, which is this one of the screen, is on no part of the world. */
	private boolean isInterfaceAt(final int screenX, final int screenY) {
		final UIFrame frame = getHoveredFrame(this.ui.rootFrame, MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y, this.ui.includeFrames, this.ui.ignoreFrames);
		return ((frame != null) && !isWorldOverConsole(frame, MeleeUI.screenCoordsVector.y))
				|| this.ui.isOverArena(screenX, screenY);
	}

	/** The pictures of the console are higher than what is drawn on them, and the world shows over it. */
	private boolean isWorldOverConsole(final UIFrame frame, final float uiY) {
		if (!(frame instanceof TextureFrame) || !this.ui.worldBarClip(this.worldClip) || (uiY < this.worldClip.y)
				|| (((TextureFrame) frame).getRenderBounds().y >= this.worldClip.y)) {
			return false;
		}
		return isOfConsole(frame);
	}

	/** The button under the point, or null; a tap is for what was there when the finger came down. */
	public Object touchedButtonAt(final int screenX, final int screenY) {
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		final UIFrame frame = this.ui.rootFrame.getFrameChildUnderMouse(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y);
		return frame instanceof ClickableFrame ? frame : null;
	}

	void release(final ClickableFrame pressed, final UIFrame released, final int button) {
		// what the click does may take the control away, and then nothing is held any more
		this.ui.mouseDownUIFrame = null;
		if ((released == pressed) && !this.ui.isPressLost(pressed) && !this.ui.commands.isAnotherCommand(pressed)
				&& !MeleeUIInfoPanel.isAnotherUnit(pressed)) {
			pressed.onClick(button);
			frameClick(pressed);
			final String soundKey = pressed.getSoundKey();
			if (soundKey != null) {
				this.ui.war3MapViewer.getUiSounds().getSound(soundKey).play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
			pressed.mouseUp(this.ui.rootFrame, this.ui.uiViewport);
		}
		else {
			pressed.mouseCalledOff(this.ui.rootFrame, this.ui.uiViewport);
		}
		frameMouseUp(pressed);
	}

	/** The selected units the player may give orders to. */
	List<CUnit> commandedUnits() {
		SimThreadGuard.assertSim();
		final List<CUnit> units = new ArrayList<>();
		for (final RenderUnit unit : this.ui.selectedUnits) {
			if (isControlledByLocalPlayer(unit.getSimulationUnit())) {
				units.add(unit.getSimulationUnit());
			}
		}
		return units;
	}

	private void advanceSelectedSubGroup() {
		boolean foundSubSelection = false;
		for (final RenderUnit unit : this.ui.selectedUnits) {
			if (foundSubSelection) {
				if (!unit.groupsWith(this.ui.selectedUnit)) {
					selectUnit(unit);
					return;
				}
			}
			else if (unit == this.ui.selectedUnit) {
				foundSubSelection = true;
			}
		}
		if (!this.ui.selectedUnits.isEmpty()) {
			selectUnit(this.ui.selectedUnits.get(0));
		}
	}

	private void advanceSelectedSubGroupReverse() {
		boolean foundSubSelection = false;
		for (int i = this.ui.selectedUnits.size() - 1; i >= 0; i--) {
			final RenderUnit unit = this.ui.selectedUnits.get(i);
			if (foundSubSelection) {
				if (!unit.groupsWith(this.ui.selectedUnit)) {
					selectUnit(unit);
					return;
				}
			}
			else if (unit == this.ui.selectedUnit) {
				foundSubSelection = true;
			}
		}
		if (!this.ui.selectedUnits.isEmpty()) {
			selectUnit(this.ui.selectedUnits.get(this.ui.selectedUnits.size() - 1));
		}
	}

	private void issueGroupPointOrder(final List<CUnit> units, final List<CAbilityView> abilities, final int orderId,
			final float x, final float y, final boolean queue) {
		if (units.isEmpty()) {
			return;
		}
		final float[] slots = CGroupMove.slots(this.ui.war3MapViewer.simulation, units, x, y);
		final int[] unitHandleIds = new int[units.size()];
		final int[] abilityHandleIds = new int[units.size()];
		final float[] xs = new float[units.size()];
		final float[] ys = new float[units.size()];
		for (int i = 0; i < units.size(); i++) {
			unitHandleIds[i] = units.get(i).getHandleId();
			abilityHandleIds[i] = abilities.get(i).getHandleId();
			xs[i] = slots[i * 2];
			ys[i] = slots[(i * 2) + 1];
		}
		this.ui.unitOrderListener.issueGroupPointOrder(unitHandleIds, abilityHandleIds, orderId, xs, ys, queue);
	}

	private void rightClickMove(final int screenX, final float worldScreenY) {
		if (!this.ui.war3MapViewer.getClickLocation(MeleeUI.clickLocationTemp, screenX, (int) worldScreenY,
				(this.ui.getSelectedUnit() != null) && this.ui.getSelectedUnit().getSimulationUnit()
				.isMovementOnWaterAllowed(), true)) {
			return;
		}
		this.ui.war3MapViewer.showConfirmation(MeleeUI.clickLocationTemp, 0, 1, 0);
		rightClickMoveTo(MeleeUI.clickLocationTemp.x, MeleeUI.clickLocationTemp.y);
	}

	private boolean isTakenBySelection(final CWidget widget) {
		SimThreadGuard.assertSim();
		final RenderWidget peer = this.ui.war3MapViewer.getRenderPeer(widget);
		return (peer instanceof RenderItem) && isUnitSelectable(peer)
				&& (ItemPickupChooser.takingInventory(this.ui.war3MapViewer.simulation,
						this.ui.selectedUnits.get(0).getSimulationUnit(), this.ui.localPlayer.getId(),
						(CItem) widget) != null);
	}

	/**
	 * For a smart order on a ground item given to several units: the one that goes for it (see ItemPickupChooser), or
	 * null when the target is no item, only one unit is selected or none of them has an inventory. When
	 * none has room the nearest goes anyway, so the group shows one error and not one each.
	 */
	private CUnit chooseItemPicker(final CWidget target) {
		SimThreadGuard.assertSim();
		if (!(target instanceof CItem) || (this.ui.selectedUnits.size() < 2)) {
			return null;
		}
		final CItem item = (CItem) target;
		final List<CUnit> units = new ArrayList<>();
		final List<ItemPickupChooser.Candidate> candidates = new ArrayList<>();
		for (final RenderUnit unit : this.ui.selectedUnits) {
			final CUnit simUnit = unit.getSimulationUnit();
			final CAbilityInventory inventory = ItemPickupChooser.takingInventory(this.ui.war3MapViewer.simulation,
					simUnit, this.ui.localPlayer.getId(), item);
			if (inventory != null) {
				units.add(simUnit);
				candidates.add(ItemPickupChooser.candidate(this.ui.war3MapViewer.simulation, simUnit, inventory, item));
			}
		}
		final int chosen = ItemPickupChooser.choose(
				ItemPickupChooser.itemStats(this.ui.war3MapViewer.simulation, item), candidates);
		return chosen == -1 ? null : units.get(chosen);
	}

	/** The picked command is given to a point of the ground, as a click on the ground there gives it. */
	void useActiveCommandOnGround(final boolean shiftDown, final float x, final float y) {
		this.ui.commands.activeCommandUnitTargetFilter.reset();
		MeleeUI.clickLocationTemp.set(x, y, this.ui.war3MapViewer.terrain.getGroundHeight(x, y));
		issueActiveCommandAtClickLocation(shiftDown);
	}

	/** Gives the picked command its point order at clickLocationTemp, the world click or the minimap click alike. */
	private void issueActiveCommandAtClickLocation(final boolean shiftDown) {
		if (isWaitingCommandLost()) {
			return;
		}
		clickLocationTemp2.set(MeleeUI.clickLocationTemp.x, MeleeUI.clickLocationTemp.y);

		if (this.ui.draggingItem != null) {
			this.ui.war3MapViewer.showConfirmation(MeleeUI.clickLocationTemp, 0, 1, 0);

			this.ui.unitOrderListener.issueDropItemAtPointOrder(
					this.ui.activeCommandUnit.getSimulationUnit().getHandleId(),
					this.ui.activeCommand.getHandleId(), this.ui.activeCommandOrderId,
					this.ui.draggingItem.getHandleId(), clickLocationTemp2.x, clickLocationTemp2.y,
					shiftDown);
			if (this.ui.getSelectedUnit().soundset.yes.playUnitResponse(
					this.ui.war3MapViewer.worldScene.audioContext, this.ui.getSelectedUnit())) {
				this.ui.infoPanel.portraitTalk(this.ui.getSelectedUnit().soundset.yes);
			}
			this.ui.activeCommandUnit = null;
			this.ui.activeCommand = null;
			this.ui.activeCommandOrderId = -1;
			this.ui.commands.setDraggingItem(null);
			this.ui.commands.clearAndRepopulateCommandCard();
		}
		else {
			final ExternStringMsgTargetCheckReceiver<AbilityPointTarget> pointTargetReceiver = ExternStringMsgTargetCheckReceiver
					.getInstance();
			pointTargetReceiver.reset();
			this.ui.activeCommand.checkCanTarget(this.ui.war3MapViewer.simulation,
					this.ui.activeCommandUnit.getSimulationUnit(), this.ui.localPlayer.getId(),
					this.ui.activeCommandOrderId, false, clickLocationTemp2, pointTargetReceiver);
			final Vector2 target = pointTargetReceiver.getTarget();
			if (target != null) {
				if ((this.ui.activeCommand instanceof CAbilityAttack)
						&& (this.ui.activeCommandOrderId == OrderIds.attack)) {
					this.ui.war3MapViewer.showConfirmation(MeleeUI.clickLocationTemp, 1, 0, 0);
				}
				else {
					this.ui.war3MapViewer.showConfirmation(MeleeUI.clickLocationTemp, 0, 1, 0);
				}
				givePointOrder(shiftDown);
				if (this.ui.getSelectedUnit().soundset.yes.playUnitResponse(
						this.ui.war3MapViewer.worldScene.audioContext, this.ui.getSelectedUnit())) {
					this.ui.infoPanel.portraitTalk(this.ui.getSelectedUnit().soundset.yes);
				}
				this.ui.selectedSoundCount = 0;
				if (this.ui.activeCommand instanceof AbstractCAbilityBuild) {
					this.ui.war3MapViewer.getUiSounds().getSound("PlaceBuildingDefault")
							.play(this.ui.uiScene.audioContext, 0, 0, 0);
				}
				else if (this.ui.activeCommand instanceof CAbilityRally) {
					this.ui.war3MapViewer.getUiSounds().getSound("RallyPointPlace")
							.play(this.ui.uiScene.audioContext, 0, 0, 0);
				}
				if (!shiftDown) {
					this.ui.subMenuOrderIdStack.clear();
					this.ui.activeCommandUnit = null;
					this.ui.activeCommand = null;
					this.ui.activeCommandOrderId = -1;
					this.ui.commands.clearAndRepopulateCommandCard();
				}

			}
			else {
				if ((this.ui.commands.activeCommandUnitTargetFilter.lastFailureMessage != null)
						&& !this.ui.commands.activeCommandUnitTargetFilter.lastFailureMessage
								.isEmpty()) {
					this.ui.messages.showInterfaceError(
							this.ui.activeCommandUnit.getSimulationUnit().getPlayerIndex(),
							this.ui.commands.activeCommandUnitTargetFilter.lastFailureMessage);
				}
				else {
					final String externStringKey = pointTargetReceiver.getExternStringKey();
					if ((externStringKey != null) && !externStringKey.isEmpty()) {
						this.ui.messages.showInterfaceError(
								this.ui.activeCommandUnit.getSimulationUnit().getPlayerIndex(),
								externStringKey);
					}
					else {
						this.ui.messages.showInterfaceError(
								this.ui.activeCommandUnit.getSimulationUnit().getPlayerIndex(),
								CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
					}
				}
			}
		}
	}

	private void givePointOrder(final boolean shiftDown) {
		final CUnit shown = this.ui.activeCommandUnit.getSimulationUnit();
		final int orderId = this.ui.activeCommandOrderId;
		if (!this.ui.commands.isGroupCommand(this.ui.activeCommand)) {
			this.ui.unitOrderListener.issuePointOrder(shown.getHandleId(), this.ui.activeCommand.getHandleId(),
					orderId, clickLocationTemp2.x, clickLocationTemp2.y, shiftDown);
			return;
		}
		final OrderTakers takers = new OrderTakers(this.ui.war3MapViewer.simulation, this.ui.localPlayer.getId(),
				orderId, shown, this.ui.activeCommand, null, clickLocationTemp2, false);
		final boolean formation = CGroupMove.usesFormation(orderId) && this.ui.minimapPanel.isFormationOrder();
		// The places of a formation are given out in the sequence of the selection.
		final List<OrderTakers.Taker> chosen = formation ? takers.find(commandedUnits())
				: takers.choose(commandedUnits());
		final List<CUnit> walkers = new ArrayList<>();
		final List<CAbilityView> walkerAbilities = new ArrayList<>();
		for (final OrderTakers.Taker taker : chosen) {
			if (formation && CGroupMove.canTakeSlot(taker.unit)) {
				walkers.add(taker.unit);
				walkerAbilities.add(taker.ability);
			}
			else {
				this.ui.unitOrderListener.issuePointOrder(taker.unit.getHandleId(), taker.ability.getHandleId(),
						orderId, taker.x, taker.y, shiftDown);
			}
		}
		issueGroupPointOrder(walkers, walkerAbilities, orderId, clickLocationTemp2.x, clickLocationTemp2.y, shiftDown);
	}

	static boolean minimapClickGivesOrder(final int button, final boolean targeting, final boolean hasUnit) {
		return (button == Input.Buttons.LEFT) && targeting && hasUnit;
	}

	private void rightClickMoveTo(final float worldX, final float worldY) {
		rightClickMoveTo(worldX, worldY, this.ui.selectedUnits, true);
	}

	private void rightClickMoveTo(final float worldX, final float worldY, final List<RenderUnit> units,
			final boolean playSound) {
		SimThreadGuard.assertSim();
		clickLocationTemp2.set(worldX, worldY);

		boolean ordered = false;
		boolean rallied = false;
		final List<CUnit> walkers = new ArrayList<>();
		final List<CAbilityView> walkerAbilities = new ArrayList<>();
		for (final RenderUnit unit : units) {
			if (isControlledByLocalPlayer(unit)) {
				for (final CAbility ability : unit.getSimulationUnit().getAbilities()) {
					ability.checkCanUse(this.ui.war3MapViewer.simulation, unit.getSimulationUnit(),
							this.ui.localPlayer.getId(), OrderIds.smart, false,
							BooleanAbilityActivationReceiver.INSTANCE.reset());
					if (BooleanAbilityActivationReceiver.INSTANCE.isOk()) {
						ability.checkCanTarget(this.ui.war3MapViewer.simulation, unit.getSimulationUnit(),
								this.ui.localPlayer.getId(), OrderIds.smart, false, clickLocationTemp2,
								PointAbilityTargetCheckReceiver.INSTANCE);
						final Vector2 target = PointAbilityTargetCheckReceiver.INSTANCE.getTarget();
						if (target != null) {
							if (!(ability instanceof CAbilityRally) && CGroupMove.canTakeSlot(unit.getSimulationUnit())
									&& this.ui.minimapPanel.isFormationOrder()) {
								walkers.add(unit.getSimulationUnit());
								walkerAbilities.add(ability);
							}
							else {
								this.ui.unitOrderListener.issuePointOrder(unit.getSimulationUnit().getHandleId(),
										ability.getHandleId(), OrderIds.smart, target.x, target.y, isShiftDown());
							}
							rallied |= ability instanceof CAbilityRally;
							ordered = true;
							break;
						}
					}
				}
			}

		}
		issueGroupPointOrder(walkers, walkerAbilities, OrderIds.smart, clickLocationTemp2.x, clickLocationTemp2.y,
				isShiftDown());

		if (ordered && playSound) {
			if (this.ui.getSelectedUnit().soundset.yes.playUnitResponse(this.ui.war3MapViewer.worldScene.audioContext,
					this.ui.getSelectedUnit())) {
				this.ui.infoPanel.portraitTalk(this.ui.getSelectedUnit().soundset.yes);
			}
			if (rallied) {
				this.ui.war3MapViewer.getUiSounds().getSound("RallyPointPlace")
						.play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
			this.ui.selectedSoundCount = 0;
		}
	}

	void selectWidgets(final List<RenderWidget> selectedUnits) {
		flushScriptSelection();
		if ((selectedUnits.size() == 1) && (selectedUnits.get(0) instanceof RenderItem)) {
			final RenderItem selectedItem = (RenderItem) selectedUnits.get(0);
			selectItem(selectedItem);
			return;
		}
		if ((selectedUnits.size() == 1) && (selectedUnits.get(0) instanceof RenderDestructable)) {
			final RenderDestructable selectedItem = (RenderDestructable) selectedUnits.get(0);
			selectDestructable(selectedItem);
			return;
		}
		selectUnits(sortedUnits(selectedUnits));
	}

	private List<RenderUnit> sortedUnits(final List<RenderWidget> selectedUnits) {
		return sortForPanel(instancesOf(selectedUnits, RenderUnit.class));
	}

	/** The order of the group panel and of the subgroups: heroes, then the types by their priority, each type together. */
	private List<RenderUnit> sortForPanel(final List<RenderUnit> units) {
		if (units.size() > 1) {
			units.sort((unit1, unit2) -> comparePlaces(unitTypeOf(unit1), unitTypeOf(unit2)));
		}
		return units;
	}

	static int comparePlaces(final CUnitType type1, final CUnitType type2) {
		if (type1.isHero() != type2.isHero()) {
			return type1.isHero() ? -1 : 1;
		}
		if (type1.getPriority() != type2.getPriority()) {
			return Integer.compare(type2.getPriority(), type1.getPriority());
		}
		if (type1.getLevel() != type2.getLevel()) {
			return Integer.compare(type2.getLevel(), type1.getLevel());
		}
		return Integer.compare(type2.getTypeId().getValue(), type1.getTypeId().getValue());
	}

	/**
	 * Lets go of a selected item or destructable that has left the game, was picked up or felled, so its panel does not
	 * stay on screen for something no longer there.
	 */
	void dropGoneWidgetSelection() {
		final RenderItem item = this.selectedItemWidget;
		final RenderDestructable destructable = this.selectedDestructableWidget;
		final SimFrame frame = this.ui.unitView.presentedFrame();
		if (this.ui.unitView.isFrameMode()) {
			// the frame on screen lists what is in the game: an item picked up, a tree felled or a widget that left
			// the game is gone from it or marked
			if (frame == null) {
				return;
			}
			if (item != null) {
				final int row = frame.items.indexOf(item.getSimulationItem().getHandleId(),
						item.getSimulationItem().getCreationSerial());
				if ((row < 0) || ((frame.items.flags[row] & (WorldObjectFrameState.CARRIED | WorldObjectFrameState.DEAD)) != 0)) {
					selectUnit(null);
					return;
				}
			}
			if (destructable != null) {
				final int row = frame.trees.indexOf(destructable.getSimulationDestructable().getHandleId(),
						destructable.getSimulationDestructable().getCreationSerial());
				if ((row < 0) || ((frame.trees.flags(row) & WorldObjectFrameState.DEAD) != 0)) {
					selectUnit(null);
				}
			}
			return;
		}
		if ((item != null) && item.getSimulationItem().isHidden()) {
			selectUnit(null);
			return;
		}
		if ((destructable != null) && (destructable.getSimulationDestructable().isDead()
				|| destructable.getSimulationDestructable().isRemovalQueued()
				|| destructable.getSimulationDestructable().isRemovedFromGame())) {
			selectUnit(null);
		}
	}

	private void selectItem(final RenderItem selectedItem) {
		selectUnit(null);
		this.selectedItemWidget = selectedItem;
		this.ui.portrait.setSelectedItem(selectedItem);
		this.ui.simpleInfoPanelItemDetail.setVisible(true);
		final War3ID typeId = selectedItem.getSimulationItem().getTypeId();
		final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(typeId);
		final CItem item = selectedItem.getSimulationItem();
		this.ui.rootFrame.setText(this.ui.simpleItemNameValue,
				item.getNameOverride() != null ? item.getNameOverride() : itemUI.getName());
		this.ui.rootFrame.setText(this.ui.simpleItemDescriptionValue,
				item.getDescriptionOverride() != null ? item.getDescriptionOverride() : itemUI.getDescription());
	}

	/** The destructable selected alone (a gate or a tree clicked), null while units or nothing are. */
	RenderDestructable selectedDestructable() {
		return this.selectedDestructableWidget;
	}

	private void selectDestructable(final RenderDestructable selectedItem) {
		selectUnit(null);
		this.selectedDestructableWidget = selectedItem;
		this.ui.portrait.setSelectedDestructable(selectedItem);
		this.ui.simpleInfoPanelDestructableDetail.setVisible(true);
		final String name = selectedItem.getSimulationDestructable().getDestType().getName();
		this.ui.rootFrame.setText(this.ui.simpleDestructableNameValue, name);
	}

	// Measured on 1.29: SelectUnit and ClearSelection from a script fire the selection events as clicks do, a step
	// later. What the game itself takes out of the selection (death, hiding) it drops on its own, without events.
	private void fireSelectionEvents(final List<RenderUnit> before, final List<RenderUnit> after) {
		if (this.ui.isSimulationDriven()) {
			return;
		}
		final List<CUnit> deselected = new ArrayList<>();
		for (final RenderUnit unit : before) {
			if (!after.contains(unit)) {
				deselected.add(unit.getSimulationUnit());
			}
		}
		final List<CUnit> selected = new ArrayList<>();
		for (final RenderUnit unit : after) {
			if (!before.contains(unit)) {
				selected.add(unit.getSimulationUnit());
			}
		}
		if (deselected.isEmpty() && selected.isEmpty()) {
			return;
		}
		this.ui.unitOrderListener.selectUnits(simulationHandleIdsOf(deselected), simulationHandleIdsOf(selected));
	}

	private static int[] simulationHandleIdsOf(final List<CUnit> units) {
		final int[] handleIds = new int[units.size()];
		for (int i = 0; i < handleIds.length; i++) {
			handleIds[i] = units.get(i).getHandleId();
		}
		return handleIds;
	}

	void selectUnits(final List<RenderUnit> units) {
		flushScriptSelection();
		final List<RenderUnit> prevSelectedUnits = this.ui.selectedUnits;
		final List<RenderUnit> selectedUnits = applySelection(units);
		presentSelection(prevSelectedUnits, selectedUnits, selectedUnits.isEmpty() ? null : selectedUnits.get(0));
	}

	private List<RenderUnit> applySelection(List<RenderUnit> selectedUnits) {
		if (selectedUnits.size() > WarsmashConstants.MAX_SELECTION_SIZE) {
			selectedUnits = new ArrayList<>(selectedUnits.subList(0, WarsmashConstants.MAX_SELECTION_SIZE));
		}
		final List<RenderUnit> prevSelectedUnits = this.ui.selectedUnits;
		this.ui.selectedUnits = selectedUnits;
		fireSelectionEvents(prevSelectedUnits, selectedUnits);
		return selectedUnits;
	}

	/**
	 * A unit can answer its selection for the player owning it and for everyone when Neutral Passive owns it. Which of
	 * the latter do is {@link #neutralAnswers}.
	 */
	static boolean isSelectionVoiced(final int ownerIndex, final int localPlayerIndex, final int maxPlayers) {
		return (ownerIndex == localPlayerIndex) || (ownerIndex == (maxPlayers - 1));
	}

	/**
	 * Also a unit whose owner hands its control to the local player answers: maps that keep their shops with a slot
	 * of their own (a Player(15) shared with everyone) rely on that.
	 *
	 * @param neutralAnswers whether the unit is one of Neutral Passive's that answer
	 */
	static boolean isSelectionVoiced(final int ownerIndex, final int localPlayerIndex, final int maxPlayers,
			final boolean ownerSharesControl, final boolean neutralAnswers) {
		return ownerSharesControl || (((ownerIndex == localPlayerIndex) || neutralAnswers)
				&& isSelectionVoiced(ownerIndex, localPlayerIndex, maxPlayers));
	}

	/**
	 * Whether a unit of Neutral Passive answers with its voice: a shop, whatever its race (map-made shops and taverns
	 * are often of another one than the stock neutral buildings), or a critter. A fountain or a way gate clicks.
	 */
	static boolean neutralAnswers(final CUnit unit) {
		return (unit.getNeutralBuildingData() != null) || (unit.getUnitType().getRace() == CUnitRace.CRITTERS);
	}

	/** What is heard at a selection. */
	enum SelectionSound {
		NONE, VOICE, CLICK
	}

	static SelectionSound selectionSound(final boolean silent, final boolean voiced) {
		return silent ? SelectionSound.NONE : voiced ? SelectionSound.VOICE : SelectionSound.CLICK;
	}

	/** @param unit the unit whose type is the active subgroup, null when nothing is selected */
	private void presentSelection(final List<RenderUnit> prevSelectedUnits, final List<RenderUnit> selectedUnits,
			final RenderUnit unit) {
		if (!selectedUnits.isEmpty()) {
			boolean selectionChanged = (unit != this.ui.selectedUnit)
					|| (prevSelectedUnits.size() != selectedUnits.size());
			for (int i = 0; (i < prevSelectedUnits.size()) && (i < selectedUnits.size()); i++) {
				if (prevSelectedUnits.get(i) != selectedUnits.get(i)) {
					selectionChanged = true;
				}
			}
			boolean playedNewSound = false;
			if (selectionChanged) {
				this.ui.selectedSoundCount = 0;
			}
			UnitSound USAudio = null;
			final UnitFrameView selectedView = this.ui.unitView;
			final boolean selectedInFrame = selectedView.unit(unit);
			final int selectedOwner = selectedInFrame ? selectedView.ownerIndex()
					: readSimulation(() -> unit.getSimulationUnit().getPlayerIndex());
			final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
			final boolean ownerSharesControl = (selectedOwner != localPlayerIndex) && readSimulation(
					() -> this.ui.war3MapViewer.simulation.getPlayer(selectedOwner).hasAlliance(localPlayerIndex,
							CAllianceType.SHARED_CONTROL));
			final int maxPlayers = this.ui.war3MapViewer.getGameData().getMaxPlayers();
			final boolean neutralAnswers = (selectedOwner == (maxPlayers - 1))
					&& readSimulation(() -> neutralAnswers(unit.getSimulationUnit()));
			final SelectionSound sound = selectionSound(this.ui.isSelectionSilent(), isSelectionVoiced(selectedOwner,
					localPlayerIndex, maxPlayers, ownerSharesControl, neutralAnswers));
			if (sound == SelectionSound.VOICE) {
				if (unit.soundset != null) {
					UnitSound ackSoundToPlay = unit.soundset.what;
					int soundIndex;
					final int pissedSoundCount = unit.soundset.pissed.getSoundCount();
					if (selectedInFrame ? selectedView.isConstructingOrUpgrading()
							: readSimulation(() -> unit.getSimulationUnit().isConstructingOrUpgrading())) {
						ackSoundToPlay = this.ui.war3MapViewer.getUiSounds()
								.getSound(this.ui.rootFrame.getSkinField("ConstructingBuilding"));
						soundIndex = ackSoundToPlay.randomLine();
					}
					else {
						if ((this.ui.selectedSoundCount >= 3) && (pissedSoundCount > 0)) {
							soundIndex = this.ui.selectedSoundCount - 3;
							ackSoundToPlay = unit.soundset.pissed;
						}
						else {
							soundIndex = ackSoundToPlay.randomLine();
						}
					}
					if ((ackSoundToPlay != null) && ackSoundToPlay
							.playUnitResponse(this.ui.war3MapViewer.worldScene.audioContext, unit, soundIndex)) {
						this.ui.selectedSoundCount++;
						if ((this.ui.selectedSoundCount - 3) >= pissedSoundCount) {
							this.ui.selectedSoundCount = 0;
						}
						USAudio = ackSoundToPlay;
						playedNewSound = true;
					}
				}
			}
			else if (sound == SelectionSound.CLICK) {
				this.ui.selectedSoundCount = 0;
				this.ui.war3MapViewer.getUiSounds().getSound("InterfaceClick")
						.play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
			if (selectionChanged) {
				final CAbilityView waitingCommand = this.ui.draggingItem == null ? this.ui.activeCommand : null;
				final int waitingOrderId = this.ui.activeCommandOrderId;
				final RenderUnit waitingUnit = this.ui.activeCommandUnit;
				cancelActiveCommand();
				for (final MultiSelectUnitStateListener listener : this.multiSelectUnitStateListeners) {
					listener.dispose();
				}
				this.multiSelectUnitStateListeners.clear();
				selectUnit(unit);
				if (selectedUnits.size() > 1) {
					int index = 0;
					for (final RenderUnit renderUnit : selectedUnits) {
						if (index >= this.ui.selectedUnitFrames.length) {
							break;
						}
						final MultiSelectUnitStateListener multiSelectUnitStateListener = new MultiSelectUnitStateListener(
								renderUnit, index++);
						renderUnit.getSimulationUnit().addStateListener(multiSelectUnitStateListener);
						this.multiSelectUnitStateListeners.add(multiSelectUnitStateListener);
					}
				}
				if ((waitingCommand != null) && (waitingUnit != null) && (this.ui.selectedUnit == unit)) {
					carryCommand(waitingCommand, waitingOrderId, waitingUnit);
				}
			}
			if (playedNewSound) {
				this.ui.infoPanel.portraitTalk(USAudio);
			}
		}
		else {
			selectUnit(null);
		}
	}

	private void carryCommand(final CAbilityView command, final int orderId, final RenderUnit giver) {
		if (this.ui.isSimulationDriven() && (command instanceof AbstractCAbilityBuild)
				&& !this.ui.selectedUnits.contains(giver)) {
			// The builder died or is gone: its building is no longer placed.
			return;
		}
		final List<RenderUnit> subgroup = new ArrayList<>();
		final List<CUnit> units = new ArrayList<>();
		for (final RenderUnit unit : this.ui.selectedUnits) {
			if (unit.groupsWith(this.ui.selectedUnit)) {
				subgroup.add(unit);
				units.add(unit.getSimulationUnit());
			}
		}
		final CarriedCommand carried = readSimulation(() -> CarriedCommand.find(this.ui.war3MapViewer.simulation, units,
				giver.getSimulationUnit(), command, orderId, this.ui.localPlayer.getId(), this::takesOrdersOfLocalPlayer));
		if (carried != null) {
			this.ui.activeCommand = carried.ability;
			this.ui.activeCommandOrderId = orderId;
			this.ui.activeCommandUnit = subgroup.get(carried.unitIndex);
			// The card follows with the next frame that shows it (see MeleeUIInfoPanel.updateBuildTimeIndicators): with the
			// simulation on its own thread the frame at hand may still be the old selection's.
		}
	}

	/**
	 * While the simulation is held: the unit whose command waits for its target can lose the ability meanwhile. An
	 * order with it would only stop the unit, so the command goes to another unit that has it, or ends.
	 *
	 * @return whether no command waits any more
	 */
	boolean isWaitingCommandLost() {
		final CAbilityView command = this.ui.activeCommand;
		final RenderUnit giver = this.ui.activeCommandUnit;
		if (giver.getSimulationUnit().getAbilities().contains(command)) {
			return false;
		}
		final int orderId = this.ui.activeCommandOrderId;
		cancelActiveCommand();
		if (this.ui.draggingItem != null) {
			this.ui.commands.setDraggingItem(null);
		}
		else {
			carryCommand(command, orderId, giver);
		}
		this.ui.commands.clearAndRepopulateCommandCard();
		return this.ui.activeCommand == null;
	}

	/** A unit the game took out of the selection, not the shown one, gives its waiting command to another or ends it. */
	private void handOverCommand(final RenderUnit gone) {
		if ((this.ui.activeCommand == null) || (this.ui.draggingItem != null) || (this.ui.activeCommandUnit != gone)
				|| (this.ui.selectedUnit == gone)) {
			return;
		}
		final CAbilityView command = this.ui.activeCommand;
		final int orderId = this.ui.activeCommandOrderId;
		cancelActiveCommand();
		this.ui.runSimulationDriven(() -> carryCommand(command, orderId, gone));
	}

	/** While the simulation is held: the units whose orders by the local player the game takes, shops in use included. */
	private boolean takesOrdersOfLocalPlayer(final CUnit unit) {
		if (isControlledByLocalPlayer(unit)) {
			return true;
		}
		final CAbilityNeutralBuilding shop = unit.getNeutralBuildingData();
		return (shop != null) && (shop.getSelectedPlayerUnit(this.ui.war3MapViewer.getLocalPlayerIndex()) != null);
	}

	/**
	 * Under the touch scheme a finger's press on the group bar is taken by the router before it gets here, so only a
	 * pointer that is not a finger (a mouse) is handled here.
	 */
	private static boolean controlGroupBarTakesClicks() {
		return !TouchInputRouter.isActive() || !VirtualCursor.isFingerInput();
	}

	public boolean touchUp(final int screenX, final int screenY, final float worldScreenY, final int button) {
		flushScriptSelection();
		if (this.mouseShiftHeld && (button == Input.Buttons.LEFT)) {
			this.mouseShiftHeld = false;
			TouchInputRouter.mouseShift(false);
			return true;
		}
		if (button == Input.Buttons.FORWARD) {
			return false;
		}
		else if (button == Input.Buttons.BACK) {
			return false;
		}
		if (this.ui.scoreScreen.isVisible() && (this.ui.mouseDownUIFrame != null)) {
			MeleeUI.screenCoordsVector.set(screenX, screenY);
			this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
			final UIFrame clickedUIFrame = this.ui.rootFrame.touchUp(MeleeUI.screenCoordsVector.x,
					MeleeUI.screenCoordsVector.y, button);
			final ClickableFrame pressed = this.ui.mouseDownUIFrame;
			this.ui.mouseDownUIFrame = null;
			if (clickedUIFrame != pressed) {
				pressed.mouseCalledOff(this.ui.rootFrame, this.ui.uiViewport);
			}
			else {
				pressed.mouseUp(this.ui.rootFrame, this.ui.uiViewport);
				final String soundKey = pressed.getSoundKey();
				if (soundKey != null) {
					this.ui.war3MapViewer.getUiSounds().getSound(soundKey).play(this.ui.uiScene.audioContext, 0, 0, 0);
				}
				pressed.onClick(button);
				frameClick(pressed);
			}
			frameMouseUp(pressed);
			return true;
		}
		if (!this.ui.userControlEnabled) {
			return false;
		}
		MeleeUI.screenCoordsVector.set(this.touchReach.x(screenX), this.touchReach.y(screenY));
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		final UIFrame clickedUIFrame = this.ui.rootFrame.touchUp(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y, button);
		if (this.ui.mouseDownUIFrame != null) {
			release(this.ui.mouseDownUIFrame, this.ui.heroPanels.drop(clickedUIFrame) ? null : clickedUIFrame, button);
		}
		else {
			if (this.ui.draggingMouseButton == Input.Buttons.LEFT) {
				if (!this.ui.dragSelectPreviewUnits.isEmpty()) {
					if (this.ui.allowDrag && this.ui.isSelectionOn(MeleeUI.SELECT_OFF)) {
						final List<RenderWidget> selectedWidgets = new ArrayList<>();
						boolean foundGoal = false;
						for (final RenderUnit unit : this.ui.dragSelectPreviewUnits) {
							final UnitFrameView view = this.ui.unitView;
							if (view.unit(unit) && (view.ownerIndex() == this.ui.war3MapViewer.getLocalPlayerIndex())
									&& !view.isBuilding()) {
								foundGoal = true;
								selectedWidgets.add(unit);
							}
						}
						if (!foundGoal) {
							selectedWidgets.addAll(this.ui.dragSelectPreviewUnits);
						}
						final boolean shiftDown = isShiftDown();
						if (shiftDown) {
							for (final RenderUnit unit : this.ui.selectedUnits) {
								if (!selectedWidgets.contains(unit)) {
									selectedWidgets.add(unit);
								}
							}
						}

						this.ui.war3MapViewer.clearUnitMouseOverHighlight();

						this.ui.war3MapViewer.doSelectUnit(selectedWidgets);
						selectWidgets(selectedWidgets);
					}
					this.ui.dragSelectPreviewUnits.clear();
				}
				else {
					if (this.ui.allowDrag && this.ui.isSelectionOn(MeleeUI.SELECT_OFF)) {
						if (button == Input.Buttons.LEFT) {
							updateMouseOverUnit(screenX, worldScreenY);
							if ((this.ui.mouseOverUnit != null) && isUnitSelectable(this.ui.mouseOverUnit)) {
								final long currentMillis = TimeUtils.millis() - TouchInputRouter.inputAgeMillis();
								final List<RenderWidget> unitList = new ArrayList<>();
								final boolean shiftDown = isShiftDown();
								final boolean controlDown = isControlDown()
										|| (((currentMillis - this.lastUnitClickTime) < 500)
												&& (this.ui.mouseOverUnit == this.lastClickUnit));
								if (shiftDown) {
									unitList.addAll(this.ui.selectedUnits);
								}
								final boolean reclick = !shiftDown && (this.ui.mouseOverUnit instanceof RenderUnit)
										&& this.ui.selectedUnits.contains(this.ui.mouseOverUnit);
								if ((this.ui.mouseOverUnit instanceof RenderUnit) && controlDown) {
									processSelectNearbyUnits(unitList, shiftDown, (RenderUnit) this.ui.mouseOverUnit);
								}
								else {
									processClickSelect(unitList, shiftDown, this.ui.mouseOverUnit);
								}
								this.ui.war3MapViewer.doSelectUnit(unitList);
								selectWidgets(unitList);
								if (reclick && this.ui.selectedUnits.contains(this.ui.mouseOverUnit)) {
									// The selection did not change, but the click still selects the unit again.
									this.ui.unitOrderListener.selectUnits(new int[0], new int[] {
											((RenderUnit) this.ui.mouseOverUnit).getSimulationUnit().getHandleId() });
								}
								this.lastUnitClickTime = currentMillis;
								this.lastClickUnit = this.ui.mouseOverUnit;
							}
						}
					}
				}
			}
		}
		this.ui.mouseDownUIFrame = null;
		this.ui.draggingMouseButton = -1;
		this.ui.allowDrag = false;
		return false;
	}

	private void processSelectNearbyUnits(final List<RenderWidget> unitList, final boolean shiftDown,
			final RenderUnit mouseOverUnit) {
		if (!isControlledByLocalPlayer(mouseOverUnit)) {
			processClickSelect(unitList, shiftDown, mouseOverUnit);
			return;
		}
		// Every unit of the clicked one's type that the player controls and that is in the picture, as in the
		// original; the units are the ones of the frame on screen.
		final CUnitType clickedType = unitTypeOf(mouseOverUnit);
		final Rectangle area = new Rectangle(mouseOverUnit.location[0] - NEARBY_SELECT_RANGE,
				mouseOverUnit.location[1] - NEARBY_SELECT_RANGE, 2 * NEARBY_SELECT_RANGE, 2 * NEARBY_SELECT_RANGE);
		this.ui.war3MapViewer.enumPresentedUnitsInRect(area, (peer) -> {
			if ((unitTypeOf(peer) == clickedType) && ((peer == mouseOverUnit)
					|| (isControlledByLocalPlayer(peer) && isOnScreen(peer.location[0], peer.location[1])))
					&& isUnitSelectable(peer)) {
				processClickSelect(unitList, shiftDown, peer);
			}
		});
	}

	private boolean isOnScreen(final float x, final float y) {
		this.nearbyWorld.set(x, y, this.ui.war3MapViewer.terrain.getGroundHeight(x, y));
		final Camera camera = this.ui.war3MapViewer.worldScene.camera;
		camera.worldToScreen(this.nearbyScreen, this.nearbyWorld);
		return WorldViewRect.contains(camera.rect, Gdx.graphics.getHeight(), this.nearbyScreen.x, this.nearbyScreen.y)
				&& !this.ui.isWorldCovered(this.nearbyScreen.x, Gdx.graphics.getHeight() - this.nearbyScreen.y);
	}

	private void processClickSelect(final List<RenderWidget> unitList, final boolean shiftDown,
			final RenderWidget mouseOverUnit) {
		if (shiftDown) {
			if (this.ui.selectedUnits.contains(mouseOverUnit)) {
				unitList.remove(mouseOverUnit);
			}
			else {
				unitList.add(mouseOverUnit);
			}
		}
		else {
			unitList.add(mouseOverUnit);
		}
	}

	static boolean isShiftDown() {
		return Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT)
				|| VirtualModifiers.isShiftDown();
	}

	static boolean isAltDown() {
		return Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);
	}

	public boolean isOverSlider(final int screenX, final int screenY) {
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		return ScrollBarFrame.isSliderPart(this.ui.rootFrame.getFrameChildUnderMouse(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y));
	}

	static boolean isControlDown() {
		return Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT);
	}

	/** The held frame follows the pointer, whose place is given in the units the frame's bounds are in. */
	private void dragHeldFrame() {
		final ClickableFrame held = this.ui.mouseDownUIFrame;
		held.mouseDragged(this.ui.rootFrame, this.ui.uiViewport,
				AbstractRenderableFrame.fromHudX(held, MeleeUI.screenCoordsVector.x),
				AbstractRenderableFrame.fromHudY(held, MeleeUI.screenCoordsVector.y));
	}

	/** The camera's place at the press: a drag with the middle button moves it from there. */
	void holdCamera() {
		final Vector3 target = this.ui.cameraManager.target;
		this.dragCameraTargetOrigin.set(target.x, target.y, this.ui.cameraManager.getShownTargetHeight());
	}

	public boolean touchDragged(final int screenX, final int screenY, final float worldScreenY, final int pointer) {
		if (this.ui.scoreScreen.isVisible()) {
			if (this.ui.mouseDownUIFrame != null) {
				MeleeUI.screenCoordsVector.set(screenX, screenY);
				this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
				dragHeldFrame();
			}
			return true;
		}
		if (!this.ui.userControlEnabled) {
			return false;
		}
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);

		if (this.minimapHeld) {
			if (!this.ui.smashEscMenu.isVisible()
					&& this.ui.meleeUIMinimap.containsMouse(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)
					&& !this.ui.isMinimapCovered(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)) {
				final Vector2 worldPoint = this.ui.meleeUIMinimap.getWorldPointFromScreen(MeleeUI.screenCoordsVector.x,
						MeleeUI.screenCoordsVector.y);
				this.ui.arenaFollow = false;
				this.ui.cameraManager.jumpTo(worldPoint.x, worldPoint.y);
			}
		}
		else {
			if (this.ui.allowDrag) {
				if (null != this.ui.mouseOverUnit) {
					this.ui.war3MapViewer.clearUnitMouseOverHighlight();
					this.ui.dragSelectPreviewUnits.clear();
					this.ui.mouseOverUnit = null;
				}

				// A held camera takes the height it is held at along: the ground it comes to raises and sinks it, and the
				// point picked at a fixed height would answer to that with a move of its own, back and forth over a cliff.
				final boolean cameraHeld = this.ui.draggingMouseButton == Input.Buttons.MIDDLE;
				this.ui.war3MapViewer.getClickLocationOnZPlane(MeleeUI.clickLocationTemp, screenX, (int) worldScreenY,
						cameraHeld
								? this.ui.lastMouseDragStart.z
										+ (this.ui.cameraManager.getShownTargetHeight() - this.dragCameraTargetOrigin.z)
								: this.ui.lastMouseDragStart.z);
				if (cameraHeld) {
					this.ui.cameraManager.stopPan();
					// The picked point moves with the camera, so the finger's own travel is what is left after taking
					// that out; scaling the picked point itself would only change how fast the grab settles.
					final float factor = GameOptions.get().getMouseScrollFactor();
					final Vector3 origin = this.dragCameraTargetOrigin;
					final Vector3 cameraNow = this.ui.lastMouseDragCameraTargetStart;
					this.ui.cameraManager.target.set(
							origin.x - (factor * ((MeleeUI.clickLocationTemp.x - this.ui.lastMouseDragStart.x)
									- (cameraNow.x - origin.x))),
							origin.y - (factor * ((MeleeUI.clickLocationTemp.y - this.ui.lastMouseDragStart.y)
									- (cameraNow.y - origin.y))),
							cameraNow.z);
				}
				else if (this.ui.draggingMouseButton == Input.Buttons.LEFT) {
					// update mouseover
				}
				this.ui.lastMouseClickLocation.set(MeleeUI.clickLocationTemp);
			}
			else {
				if (this.ui.mouseDownUIFrame != null) {
					MeleeUI.screenCoordsVector.set(this.touchReach.x(screenX), this.touchReach.y(screenY));
					this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
					dragHeldFrame();
				}
			}
		}
		return false;
	}

	/**
	 * Whether the point in {@code screenCoordsVector} is on the interface but on no button; a disabled button is one
	 * too, a tap on it is not meant for its neighbour.
	 */
	private boolean isBesideButtons() {
		final float uiX = MeleeUI.screenCoordsVector.x;
		final float uiY = MeleeUI.screenCoordsVector.y;
		UIFrame frame = getHoveredFrame(this.ui.rootFrame, uiX, uiY, this.ui.includeFrames, this.ui.ignoreFrames);
		if ((frame == null) || (this.ui.rootFrame.getFrameChildUnderMouse(uiX, uiY) instanceof ClickableFrame)) {
			return false;
		}
		while (frame != null) {
			if (frame instanceof ClickableFrame) {
				return false;
			}
			frame = frame.getParent();
		}
		return true;
	}

	private boolean isClickableAt(final int screenX, final int screenY) {
		this.reachPoint.set(screenX, screenY);
		this.ui.uiViewport.unproject(this.reachPoint);
		return this.ui.rootFrame.getFrameChildUnderMouse(this.reachPoint.x, this.reachPoint.y) instanceof ClickableFrame;
	}

	public boolean isOverClickableUi(final int screenX, final int screenY) {
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		// The panel parts with a tool tip count too: a long press on them shows the tip, it is no right click.
		return (this.ui.rootFrame.getFrameChildUnderMouse(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y) instanceof ClickableFrame)
				|| (this.ui.tooltips.panelTipAt(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y) != -1)
				|| this.typedLine.contains(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)
				|| this.ui.isOverArena(screenX, screenY);
	}

	private boolean isOverPanel(final float uiX, final float uiY) {
		return this.ui.meleeUIMinimap.containsMouse(uiX, uiY) || this.ui.questDialog.contains(uiX, uiY)
				|| this.ui.chat.dialogContains(uiX, uiY) || this.ui.messageLog.contains(uiX, uiY)
				|| this.ui.allianceDialog.contains(uiX, uiY) || this.ui.heroPanels.contains(uiX, uiY);
	}

	/** Whether the point is on the interface rather than the world, the console art that takes no clicks included. */
	public boolean isOverInterface(final int screenX, final int screenY) {
		if (!this.ui.userControlEnabled || isOverClickableUi(screenX, screenY)
				|| (this.ui.groups.touchOverlaySlotAt(screenX, screenY) >= 0)) {
			return true;
		}
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		final float uiX = MeleeUI.screenCoordsVector.x;
		final float uiY = MeleeUI.screenCoordsVector.y;
		return isOverPanel(uiX, uiY)
				|| (getHoveredFrame(this.ui.rootFrame, uiX, uiY, this.ui.includeFrames, this.ui.ignoreFrames) != null);
	}

	/**
	 * What a double tap at the point would act on. Anything that is not the world (buttons, the minimap, the dialogs
	 * and the control group bar) is reported as interface, so those taps keep their single tap meaning.
	 */
	public PointKind pointKindAt(final int screenX, final int screenY) {
		if (!this.ui.userControlEnabled || isOverClickableUi(screenX, screenY)
				|| (this.ui.groups.touchOverlaySlotAt(screenX, screenY) >= 0)) {
			return PointKind.INTERFACE;
		}
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		// The console art between the buttons takes no click but is no ground either: no order may pass through it.
		if (isOverPanel(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y)
				|| (getHoveredFrame(this.ui.rootFrame, MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y,
						this.ui.includeFrames, this.ui.ignoreFrames) != null)) {
			return PointKind.INTERFACE;
		}
		final float worldScreenY = this.ui.war3MapViewer.canvas.getHeight() - screenY;
		RenderWidget picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyClickableUnitFilter);
		if (picked == null) {
			picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyTargetableUnitFilter);
		}
		if (picked == null) {
			picked = magnetOrderTarget(screenX, worldScreenY);
		}
		picked = itemUnderSelf(picked, screenX, worldScreenY);
		picked = itemBesideTree(picked, screenX, worldScreenY);
		if (picked == null) {
			if (!selectionHarvests()) {
				return PointKind.GROUND;
			}
			picked = this.ui.war3MapViewer.pickNearestTree(screenX, worldScreenY, fingerTreeTolerancePx(),
					this.selectionHarvestsTreeFilter);
			return picked != null ? PointKind.RESOURCE : PointKind.GROUND;
		}
		final CWidget widget = picked.getSimulationWidget();
		if (widget instanceof CItem) {
			return PointKind.ITEM;
		}
		if (widget instanceof CDestructable) {
			return selectionHarvests() && this.selectionHarvestsTreeFilter.call(widget) ? PointKind.RESOURCE : PointKind.GROUND;
		}
		if (widget instanceof CUnit) {
			final CUnit unit = (CUnit) widget;
			if (isControlledByLocalPlayer((RenderUnit) picked)) {
				// A unit the selection can act on (board, repair, return gold, heal, enter a mine) is an order target: a
				// tap on it must not replace the selection. What the abilities accept is read between two steps.
				return selectionHasSmartAction(unit) ? PointKind.OTHER : PointKind.OWN_UNIT;
			}
			if (this.ui.unitView.unit((RenderUnit) picked) && this.ui.unitView.isGoldMine()) {
				return PointKind.RESOURCE;
			}
			return (this.ui.unitView.unit((RenderUnit) picked) && this.ui.unitView.isAllyOfLocal()) ? PointKind.OTHER
					: PointKind.ENEMY;
		}
		return PointKind.OTHER;
	}

	/**
	 * Whether a smart order from the selection on the target would do something besides walking after it or setting a
	 * rally point. It resolves the order as a right click does: the last ability that accepts the target wins, and a
	 * plain walk-up is only a real action when it boards a transport, a mine or a way gate.
	 */
	private boolean selectionHasSmartAction(final CWidget target) {
		final List<RenderUnit> selection = this.ui.selectedUnits;
		if (selection.isEmpty()
				|| ((selection.size() == 1) && (selection.get(0).getSimulationWidget() == target))) {
			return false;
		}
		return readSimulation(() -> smartActionOn(target));
	}

	private boolean smartActionOn(final CWidget target) {
		SimThreadGuard.assertSim();
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		for (final RenderUnit selected : this.ui.selectedUnits) {
			final CUnit orderedUnit = selected.getSimulationUnit();
			if ((orderedUnit == target) || orderedUnit.isHidden() || !isControlledByLocalPlayer(orderedUnit)) {
				continue;
			}
			CAbility winner = null;
			for (final CAbility ability : orderedUnit.getAbilities()) {
				if (ability.isSwitchedOff()) {
					continue;
				}
				CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
				ability.checkCanTarget(simulation, orderedUnit, this.ui.localPlayer.getId(), OrderIds.smart, false,
						target, CWidgetAbilityTargetCheckReceiver.INSTANCE);
				if (CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null) {
					winner = ability;
				}
			}
			CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
			if (winner instanceof CAbilityMove) {
				if ((target instanceof CUnit) && (orderedUnit.getBoardTransportBehavior().getPartnerAbility(simulation,
						orderedUnit, (CUnit) target, true, true) != null)) {
					return true;
				}
			}
			else if ((winner != null) && !(winner instanceof CAbilityRally)) {
				return true;
			}
		}
		return false;
	}

	/** Reads the simulation's own unit: only while the simulation is held. */
	boolean isControlledByLocalPlayer(final CUnit unit) {
		return (unit.getPlayerIndex() == this.ui.war3MapViewer.getLocalPlayerIndex())
				|| this.ui.war3MapViewer.simulation.getPlayer(unit.getPlayerIndex())
						.hasAlliance(this.ui.war3MapViewer.getLocalPlayerIndex(), CAllianceType.SHARED_CONTROL);
	}

	public boolean hasOrderableSelection() {
		final RenderUnit selected = this.ui.getSelectedUnit();
		return (selected != null) && isControlledByLocalPlayer(selected);
	}

	/** The {@link TapOrders} roles of the selection: what a tap with the Tap orders layout may send it to do. */
	public int selectionRoles() {
		final UiFrameState state = this.ui.commands.frames().current();
		if (this.ui.isSelectionOf(state)) {
			return state.selectionRoles;
		}
		return readSimulation(() -> {
			int roles = 0;
			for (final RenderUnit selected : this.ui.selectedUnits) {
				roles |= SelectionRoles.of(this.ui.war3MapViewer.simulation, selected.getSimulationUnit(),
						this.ui.war3MapViewer.getLocalPlayerIndex());
			}
			return roles;
		});
	}

	/** Whether one of the units selected may gather from trees; which tree it takes only the unit itself tells. */
	private boolean selectionHarvests() {
		final UiFrameState state = this.ui.commands.frames().current();
		return !this.ui.isSelectionOf(state) || state.selectionHarvests;
	}

	/** Whether the point lies on an own unit that the selection can act on, such as a building to repair. */
	public boolean isOwnOrderTargetAt(final int screenX, final int screenY) {
		final float worldScreenY = this.ui.war3MapViewer.canvas.getHeight() - screenY;
		RenderWidget picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyClickableUnitFilter);
		if (picked == null) {
			picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyTargetableUnitFilter);
		}
		if (picked == null) {
			return false;
		}
		final CWidget widget = picked.getSimulationWidget();
		return (widget instanceof CUnit) && isControlledByLocalPlayer((RenderUnit) picked)
				&& selectionHasSmartAction(widget);
	}

	/** The own or allied unit under the point that a right click there sends the selection to, picked as that picks it. */
	public Object followTargetAt(final int screenX, final int screenY) {
		if (!this.ui.userControlEnabled || !hasOrderableSelection()
				|| (pointKindAt(screenX, screenY) == PointKind.INTERFACE)) {
			return null;
		}
		final float worldScreenY = this.ui.war3MapViewer.canvas.getHeight() - screenY;
		RenderWidget picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyClickableUnitFilter);
		if (picked == null) {
			picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyTargetableUnitFilter);
		}
		picked = itemUnderSelf(picked, screenX, worldScreenY);
		if (!(picked instanceof RenderUnit) || !isOtherThanSelection(picked, this.ui.selectedUnits)) {
			return null;
		}
		final RenderUnit unit = (RenderUnit) picked;
		return isControlledByLocalPlayer(unit)
				|| (this.ui.unitView.unit(unit) && this.ui.unitView.isAllyOfLocal() && !this.ui.unitView.isGoldMine())
						? unit : null;
	}

	/** Whether somebody is selected besides the one pointed at, who can be sent to it. */
	static boolean isOtherThanSelection(final Object pointedAt, final List<?> selected) {
		return !selected.isEmpty() && ((selected.size() > 1) || (selected.get(0) != pointedAt));
	}

	public boolean isWayGateAt(final int screenX, final int screenY) {
		final float worldScreenY = this.ui.war3MapViewer.canvas.getHeight() - screenY;
		RenderWidget picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyClickableUnitFilter);
		if (picked == null) {
			picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyTargetableUnitFilter);
		}
		if (picked == null) {
			return false;
		}
		final CWidget widget = picked.getSimulationWidget();
		return (widget instanceof CUnit) && readSimulation(() -> ArenaStickGate.isOpenGate((CUnit) widget));
	}

	public boolean screenToWorld(final int screenX, final int screenY, final float[] out) {
		if (!this.ui.war3MapViewer.getClickLocation(MeleeUI.clickLocationTemp, screenX,
				(int) (this.ui.war3MapViewer.canvas.getHeight() - screenY),
				false, false)) {
			return false;
		}
		out[0] = MeleeUI.clickLocationTemp.x;
		out[1] = MeleeUI.clickLocationTemp.y;
		out[2] = MeleeUI.clickLocationTemp.z;
		return true;
	}

	public void worldToScreen(final float[] world, final float[] out) {
		MeleeUI.clickLocationTemp.set(world[0], world[1], world[2]);
		this.ui.war3MapViewer.worldScene.camera.worldToScreen(MeleeUI.screenCoordsVector, MeleeUI.clickLocationTemp);
		out[0] = MeleeUI.screenCoordsVector.x;
		out[1] = MeleeUI.screenCoordsVector.y;
	}

	public void cancelPointerDrag() {
		letGo();
		dropPortraitHold();
		this.minimapHeld = false;
		this.ui.dragSelectPreviewUnits.clear();
		this.ui.draggingMouseButton = -1;
		this.ui.allowDrag = false;
	}

	public void endTouchHover() {
		if (this.ui.mouseOverUIFrame != null) {
			final ClickableFrame left = this.ui.mouseOverUIFrame;
			left.mouseExit(this.ui.rootFrame, this.ui.uiViewport);
			this.ui.mouseOverUIFrame = null;
			if (this.ui.frameEvents != null) {
				this.ui.frameEvents.mouseLeave(left);
			}
		}
		this.ui.tooltipFrame.setVisible(false);
		this.ui.hoveredPanelTip = -1;
		this.ui.panelTipX = Float.NaN;
		if (VirtualCursor.isFingerInput() && (this.ui.mouseOverUnit != null)) {
			// Its own circle alone: another finger may aim a spell of the Hero Arena console, which lights its target.
			this.ui.war3MapViewer.clearUnitMouseOverHighlight(this.ui.mouseOverUnit);
			this.ui.mouseOverUnit = null;
		}
	}

	/** Shows the tool tip of the panel part under the point; a refresh reloads it for the changed values. */
	void updatePanelTip(final float x, final float y, final boolean refresh) {
		final int previous = this.ui.hoveredPanelTip;
		final int tip = this.ui.tooltips.panelTipAt(x, y);
		this.ui.hoveredPanelTip = tip;
		if (tip != -1) {
			if (((tip != previous) || refresh) && !this.ui.tooltips.loadPanelTip(tip)) {
				this.ui.tooltipFrame.setVisible(false);
			}
		}
		else if (previous != -1) {
			this.ui.tooltipFrame.setVisible(false);
		}
	}

	public boolean mouseMoved(final int screenX, final int screenY, final float worldScreenY) {
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		final UIFrame mousedUIFrame = this.ui.rootFrame.getFrameChildUnderMouse(MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y);
		this.ui.tooltips.setPointer(MeleeUI.screenCoordsVector.x);
		if (mousedUIFrame != this.ui.mouseOverUIFrame) {
			if (this.ui.mouseOverUIFrame != null) {
				this.ui.mouseOverUIFrame.mouseExit(this.ui.rootFrame, this.ui.uiViewport);
				if (this.ui.frameEvents != null) {
					this.ui.frameEvents.mouseLeave(this.ui.mouseOverUIFrame);
				}
			}
			if (mousedUIFrame instanceof ClickableFrame) {
				this.ui.mouseOverUIFrame = (ClickableFrame) mousedUIFrame;
				if (this.ui.mouseOverUIFrame != null) {
					this.ui.mouseOverUIFrame.mouseEnter(this.ui.rootFrame, this.ui.uiViewport);
					if (this.ui.frameEvents != null) {
						this.ui.frameEvents.mouseEnter(this.ui.mouseOverUIFrame);
					}
				}
				if (mousedUIFrame instanceof ClickableActionFrame) {
					this.ui.tooltips.loadTooltip((ClickableActionFrame) mousedUIFrame);
				}
				else {
					this.ui.tooltips.loadFrameTooltip(mousedUIFrame);
				}
			}
			else {
				this.ui.mouseOverUIFrame = null;
				this.ui.tooltipFrame.setVisible(false);
			}
			this.ui.hoveredPanelTip = -1;
		}
		if (this.ui.mouseOverUIFrame == null) {
			this.ui.panelTipX = MeleeUI.screenCoordsVector.x;
			this.ui.panelTipY = MeleeUI.screenCoordsVector.y;
			updatePanelTip(this.ui.panelTipX, this.ui.panelTipY, false);
		}
		else {
			this.ui.panelTipX = Float.NaN;
		}
		final UIFrame hover = getHoveredFrame(this.ui.rootFrame, MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y, this.ui.includeFrames, this.ui.ignoreFrames);
		if (hover == null) {
			updateMouseOverUnit(screenX, worldScreenY);
			updateTrackedTrackable(screenX, worldScreenY);
		}
		else {
			this.ui.war3MapViewer.clearUnitMouseOverHighlight();
			this.ui.mouseOverUnit = null;
			this.trackedTrackable = null;
		}
		return false;
	}

	/** The local player's mouse came onto a trackable: its track event, once until the mouse leaves it. */
	private void updateTrackedTrackable(final int screenX, final float worldScreenY) {
		final CTrackable trackable = this.ui.userControlEnabled && !this.ui.scoreScreen.isVisible()
				? this.ui.war3MapViewer.rayPickTrackable(screenX, worldScreenY)
				: null;
		if (trackable != this.trackedTrackable) {
			this.trackedTrackable = trackable;
			if (trackable != null) {
				this.ui.unitOrderListener.trackableEvent(trackable.getHandleId(), false);
			}
		}
	}

	/**
	 * A left click on a trackable fires its hit event and takes the click. A touch has no pointer resting on it
	 * before, so the tap tracks it first.
	 */
	private boolean hitTrackable(final int screenX, final float worldScreenY) {
		final CTrackable trackable = this.ui.war3MapViewer.rayPickTrackable(screenX, worldScreenY);
		if (trackable == null) {
			return false;
		}
		if (trackable != this.trackedTrackable) {
			this.trackedTrackable = trackable;
			this.ui.unitOrderListener.trackableEvent(trackable.getHandleId(), false);
		}
		this.ui.unitOrderListener.trackableEvent(trackable.getHandleId(), true);
		return true;
	}

	/** What a finger that hit nothing still takes, or null. Reads the simulation's own widgets. */
	private RenderWidget magnetPick(final int screenX, final float worldScreenY) {
		final float magnet = TouchInputRouter.magnetTapPx();
		if ((magnet <= 0) || !VirtualCursor.isFingerInput() || (this.ui.activeCommand != null)
				|| (this.ui.draggingItem != null)) {
			return null;
		}
		return this.ui.war3MapViewer.pickNearestUnit(screenX, worldScreenY, magnet, this.magnetUnitFilter.reset());
	}

	/**
	 * The item such a finger takes, so that a second tap beside an item orders to it like one on it; the enemy, if one is
	 * nearer to the finger than the item. Beside an enemy alone the finger means the ground.
	 */
	private RenderWidget magnetOrderTarget(final int screenX, final float worldScreenY) {
		if ((TouchInputRouter.magnetTapPx() <= 0) || !VirtualCursor.isFingerInput()) {
			return null;
		}
		return readSimulation(() -> {
			final RenderWidget near = magnetPick(screenX, worldScreenY);
			if (!(near instanceof RenderItem)) {
				return null;
			}
			final CWidget item = near.getSimulationWidget();
			final RenderWidget nearest = this.ui.war3MapViewer.pickNearestUnit(screenX, worldScreenY,
					TouchInputRouter.magnetTapPx(), (widget) -> (widget == item) || isEnemy(widget));
			return nearest != null ? nearest : near;
		});
	}

	private boolean isEnemy(final CWidget widget) {
		SimThreadGuard.assertSim();
		final RenderWidget peer = this.ui.war3MapViewer.getRenderPeer(widget);
		return (peer instanceof RenderUnit) && isUnitSelectable(peer)
				&& !this.ui.localPlayer.hasAlliance(((CUnit) widget).getPlayerIndex(), CAllianceType.PASSIVE);
	}

	/**
	 * A unit standing over an item answers a finger with its own pick box. Where the pick is the one selected unit,
	 * and that unit can take an item within the finger's reach, the item is meant.
	 */
	private RenderWidget itemUnderSelf(final RenderWidget picked, final int screenX, final float worldScreenY) {
		final float magnet = TouchInputRouter.magnetTapPx();
		if ((magnet <= 0) || !VirtualCursor.isFingerInput() || (this.ui.activeCommand != null)
				|| (this.ui.draggingItem != null) || (this.ui.selectedUnits.size() != 1)
				|| (picked != this.ui.selectedUnits.get(0))
				|| !isControlledByLocalPlayer(this.ui.selectedUnits.get(0))) {
			return picked;
		}
		final RenderWidget item = readSimulation(() -> this.ui.war3MapViewer.pickNearestUnit(screenX, worldScreenY,
				magnet, this.takenItemFilter));
		return item != null ? item : picked;
	}

	/**
	 * A tree's pick box reaches far over the ground beside it, and no click takes a tree there: a finger beside an item
	 * means the item unless the selection harvests the tree.
	 */
	private RenderWidget itemBesideTree(final RenderWidget picked, final int screenX, final float worldScreenY) {
		if ((picked == null) || !(picked.getSimulationWidget() instanceof CDestructable)) {
			return picked;
		}
		final CDestructable destructable = (CDestructable) picked.getSimulationWidget();
		if (!destructable.getDestType().getTargetedAs().contains(CTargetType.TREE)
				|| this.selectionHarvestsTreeFilter.call(destructable)) {
			return picked;
		}
		final RenderWidget near = magnetOrderTarget(screenX, worldScreenY);
		return near != null ? near : picked;
	}

	private void updateMouseOverUnit(final int screenX, final float worldScreenY) {
		final RenderWidget newMouseOverUnit;
		if (this.ui.userControlEnabled && !this.ui.scoreScreen.isVisible()) {
			RenderWidget picked = this.ui.war3MapViewer.rayPickUnit(screenX, worldScreenY, this.anyClickableUnitFilter);
			if (picked == null) {
				picked = magnetPick(screenX, worldScreenY);
			}
			newMouseOverUnit = picked;
		}
		else {
			newMouseOverUnit = null;
		}
		if (newMouseOverUnit != this.ui.mouseOverUnit) {
			this.ui.war3MapViewer.clearUnitMouseOverHighlight();
			this.ui.dragSelectPreviewUnits.clear();
			if ((newMouseOverUnit != null) && this.ui.isSelectionOn(MeleeUI.PRE_SELECT_UI_OFF)) {
				this.ui.war3MapViewer.showUnitMouseOverHighlight(newMouseOverUnit);
			}
			this.ui.mouseOverUnit = newMouseOverUnit;
		}
	}

	/** The unit that leads the selection once the lead has left it: one of its kind, else the first. */
	static RenderUnit nextLead(final List<RenderUnit> left, final RenderUnit lead) {
		for (final RenderUnit unit : left) {
			if (unit.groupsWith(lead)) {
				return unit;
			}
		}
		return left.isEmpty() ? null : left.get(0);
	}

	/**
	 * The panel and the card belong to the lead, which the frame looks up in the selection. A unit of the same kind
	 * takes over with the menu and the command that are open.
	 */
	private void passLead(final RenderUnit lead) {
		final RenderUnit next = nextLead(this.ui.selectedUnits, lead);
		if ((next == null) || !next.groupsWith(lead)) {
			selectUnit(next);
			return;
		}
		lead.getSimulationUnit().removeStateListener(this.ui);
		this.ui.keepArenaHudModel();
		this.ui.selectedUnit = next;
		this.ui.commands.setDraggingItem(null);
		next.getSimulationUnit().addStateListener(this.ui);
		this.ui.infoPanel.waitPortraitForFrame(next);
		this.ui.reloadSelectedUnitUI();
	}

	private final class MultiSelectUnitStateListener implements CUnitStateListener {
		private final RenderUnit sourceUnit;
		private int index;
		private boolean disposed = false;
		/** Simulation thread: what it sent to the interface (see {@link MeleeUI#unitStateChanged}). */
		private final OncePerStep sent = new OncePerStep(MeleeUI.UNIT_STATE_KINDS);

		public MultiSelectUnitStateListener(final RenderUnit sourceUnit, final int index) {
			this.sourceUnit = sourceUnit;
			this.index = index;
		}

		public void dispose() {
			this.sourceUnit.getSimulationUnit().removeStateListener(this);
			this.disposed = true;
		}

		@Override
		public void lifeChanged() {
			MeleeUIInput.this.ui.unitStateChanged(this.sent, MeleeUI.UNIT_LIFE, this::showLife);
		}

		private void showLife() {
			final UnitFrameView view = MeleeUIInput.this.ui.unitView;
			if (this.disposed || !view.unit(this.sourceUnit)) {
				return;
			}
			if (view.isDead()) {
				if (this.sourceUnit == MeleeUIInput.this.ui.selectedUnit) {
					MeleeUIInput.this.ui.runSimulationDriven(
							MeleeUIInput.this.ui.infoPanel::removeSubGroupHighlightSelectedUnitFromSelection);
				}
				else {
					removeSourceUnitFromSelection();
				}
			}
			else {
				MeleeUIInput.this.ui.selectedUnitFrames[this.index].setLifeRatioRemaining(view.lifeRatio());
			}
		}

		@Override
		public void hideStateChanged() {
			MeleeUIInput.this.ui.unitStateChanged(this.sent, MeleeUI.UNIT_HIDDEN, () -> {
				// Not by whether this listener is still attached: another unit of the selection that left first may have
				// had the selection made anew before this one's turn, and no second notice comes.
				if (MeleeUIInput.this.ui.selectedUnits.contains(this.sourceUnit)
						&& MeleeUIInput.this.ui.unitView.leavesSelection(this.sourceUnit)) {
					removeSourceUnitFromSelection();
				}
			});
		}

		private void removeSourceUnitFromSelection() {
			MeleeUIInput.this.ui.selectedUnits.remove(this.sourceUnit);
			MeleeUIInput.this.ui.war3MapViewer.doUnselectUnit(this.sourceUnit);
			final List<MultiSelectUnitStateListener> listeners = MeleeUIInput.this.multiSelectUnitStateListeners;
			for (int i = listeners.size() - 1; i >= 0; i--) {
				if (listeners.get(i).sourceUnit == this.sourceUnit) {
					listeners.remove(i).dispose();
					for (int j = i; j < listeners.size(); j++) {
						listeners.get(j).index--;
					}
				}
			}
			dispose();
			if (this.sourceUnit == MeleeUIInput.this.ui.selectedUnit) {
				passLead(this.sourceUnit);
				handOverCommand(this.sourceUnit);
			}
			else {
				handOverCommand(this.sourceUnit);
				MeleeUIInput.this.ui.reloadSelectedUnitUI();
			}
		}

		@Override
		public void manaChanged() {
			MeleeUIInput.this.ui.unitStateChanged(this.sent, MeleeUI.UNIT_MANA, () -> {
				final UnitFrameView view = MeleeUIInput.this.ui.unitView;
				if (!this.disposed && view.unit(this.sourceUnit)) {
					MeleeUIInput.this.ui.selectedUnitFrames[this.index].setManaRatioRemaining(view.manaRatio());
				}
			});
		}

		@Override
		public void ordersChanged() {
			if (this.disposed) {
				return;
			}

		}

		@Override
		public void queueChanged() {
			if (this.disposed) {
				return;
			}

		}

		@Override
		public void rallyPointChanged() {
			if (this.disposed) {
				return;
			}

		}

		@Override
		public void waypointsChanged() {
			if (this.disposed) {
				return;
			}

		}

		@Override
		public void heroStatsChanged() {
			if (this.disposed) {
				return;
			}

		}

		@Override
		public void inventoryChanged() {
			if (this.disposed) {
				return;
			}

		}

		@Override
		public void attacksChanged() {
			if (this.disposed) {
				return;
			}
		}

		@Override
		public void abilitiesChanged() {
			if (this.disposed) {
				return;
			}
		}

		@Override
		public void upgradesChanged() {
			if (this.disposed) {
				return;
			}
		}

	}

	public void scriptSelectUnit(final CUnit unit, final boolean select) {
		selectUnitFromScript(unit, select);
	}

	// A script selecting several units in a row changes the selection (and fires its events) per call, but the
	// portrait, command card and selection circles are rebuilt once, from flushScriptSelection.
	private List<RenderUnit> scriptSelectionBefore;
	private List<RenderWidget> scriptSelectionWidgets;
	/** The selected units as the script selected them, after the one that was active before. */
	private List<RenderUnit> scriptSelectionOrder;
	/** A script took the last unit out of the selection since the Hero Arena scheme looked. */
	private boolean clearedByScript;

	boolean takeClearedByScript() {
		final boolean cleared = this.clearedByScript;
		this.clearedByScript = false;
		return cleared;
	}

	/** Whether a unit, an item or a destructable is selected, also one the frame on screen does not show alive yet. */
	boolean isAnythingSelected() {
		return (this.ui.selectedUnit != null) || (this.selectedBeforeItsFrame != null)
				|| (this.selectedItemWidget != null) || (this.selectedDestructableWidget != null);
	}

	private void selectUnitFromScript(final CUnit unit, final boolean select) {
		final RenderUnit renderUnit = this.ui.war3MapViewer.getRenderPeer(unit);
		if (renderUnit == null) {
			return;
		}
		final List<RenderWidget> widgets = new ArrayList<>(this.ui.selectedUnits);
		if (select) {
			if (!widgets.contains(renderUnit)) {
				widgets.add(renderUnit);
			}
		}
		else {
			widgets.remove(renderUnit);
		}
		changeSelectionFromScript(widgets);
	}

	private void changeSelectionFromScript(final List<RenderWidget> widgets) {
		if ((widgets.size() == 1) && !(widgets.get(0) instanceof RenderUnit)) {
			selectWidgets(widgets);
			this.ui.war3MapViewer.doSelectUnit(widgets);
			return;
		}
		if (this.scriptSelectionBefore == null) {
			this.scriptSelectionBefore = new ArrayList<>(this.ui.selectedUnits);
			this.scriptSelectionOrder = new ArrayList<>(this.ui.selectedUnits);
			if (this.scriptSelectionOrder.remove(this.ui.selectedUnit)) {
				this.scriptSelectionOrder.add(0, this.ui.selectedUnit);
			}
		}
		this.clearedByScript |= widgets.isEmpty() && !this.ui.selectedUnits.isEmpty();
		// The events name the units as the script selected them; the panel then has them in the same places as after the
		// player's own selection. The active subgroup is the type of the unit the script selected first, wherever it stands.
		this.ui.notByPlayer(() -> sortForPanel(applySelection(instancesOf(widgets, RenderUnit.class))));
		this.scriptSelectionOrder.retainAll(this.ui.selectedUnits);
		for (final RenderUnit unit : this.ui.selectedUnits) {
			if (!this.scriptSelectionOrder.contains(unit)) {
				this.scriptSelectionOrder.add(unit);
			}
		}
		this.scriptSelectionWidgets = widgets;
	}

	static <T> List<T> instancesOf(final List<?> widgets, final Class<T> type) {
		final List<T> result = new ArrayList<>();
		for (final Object widget : widgets) {
			if (type.isInstance(widget)) {
				result.add(type.cast(widget));
			}
		}
		return result;
	}

	void flushScriptSelection() {
		if (this.scriptSelectionBefore == null) {
			return;
		}
		final List<RenderUnit> before = this.scriptSelectionBefore;
		final List<RenderWidget> widgets = this.scriptSelectionWidgets;
		this.scriptSelectionBefore = null;
		this.scriptSelectionWidgets = null;
		final List<RenderUnit> order = this.scriptSelectionOrder;
		this.scriptSelectionOrder = null;
		presentSelection(before, this.ui.selectedUnits, order.isEmpty() ? null : order.get(0));
		this.ui.war3MapViewer.doSelectUnit(widgets);
	}

	public void scriptClearSelection() {
		changeSelectionFromScript(new ArrayList<>());
	}
}
