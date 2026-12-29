package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Pixmap.Blending;
import com.badlogic.gdx.graphics.Pixmap.Format;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.FilterModeTextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.ViewerTextureRenderable;
import com.etheller.warsmash.viewer5.handlers.mdx.Attachment;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.OrderButtonUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNagaBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNeutralBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.combat.CAbilityColdArrows;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericNoIconAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSpellBook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityAwakenHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileLine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.FlagsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer.FilterMode;

/**
 * The command card and the inventory of the selected unit, the order chosen on them with its
 * cursor and targeting, and the rally point and waypoint indicators of the selection.
 */
final class MeleeUICommands {
	/** The size of the seconds on a button that cools down, in widths of the button. */
	private static final float COOLDOWN_NUMBER_SIZE = 0.45f;
	private MenuCursorState cursorState;
	private Color cursorColor;
	private ArgbImage cursorModelPathing;
	private PixmapTextureData cursorModelUnderneathPathingRedGreenPixmapTextureData;
	private CUnitType cursorBuildingUnitType;
	private static final int GHOST_CELL_FREE = Color.rgba8888(0, 1, 0, 0.45f);
	private static final int GHOST_CELL_BLOCKED = Color.rgba8888(1, 0, 0, 0.7f);
	private static final int DEFAULT_GHOST_ALPHA = 96;
	final CursorTargetSetupVisitor cursorTargetSetupVisitor = new CursorTargetSetupVisitor();
	final ActiveCommandUnitTargetFilter activeCommandUnitTargetFilter = new ActiveCommandUnitTargetFilter();
	private MdxModel waypointModel;
	private final List<MdxComplexInstance> waypointModelInstances = new ArrayList<>();
	private final ItemCommandCardCommandListener itemCommandCardCommandListener = new ItemCommandCardCommandListener();

	private PlacementFootprint footprint;

	final MeleeUI ui;

	private UiFrameSource frames;
	private final PanelIcons icons = new PanelIcons();
	private long[] pushedSelection = new long[0];
	private int pushedActive;
	private int pushedSubMenu;
	private int pushedExitMenu;
	private boolean pushedTargeting;
	private long pushedHovered;
	private int pushedReserved = -1;
	private boolean pushedItemPickup;
	private long pushedGroupsHash;

	MeleeUICommands(final MeleeUI ui) {
		this.ui = ui;
	}

	/** The source the panels draw from; made on first use, when the viewer's data exists. */
	UiFrameSource frames() {
		if (this.frames == null) {
			final War3MapViewer viewer = this.ui.war3MapViewer;
			if (viewer instanceof UiFrameSource.Holder) {
				this.frames = ((UiFrameSource.Holder) viewer).uiFrameSource();
			}
			if (this.frames == null) {
				this.frames = new UiFrameSource(new UiFrameWriter(viewer.getAbilityDataUI(),
						this.ui.rootFrame.getTemplates(), viewer.miscData, viewer.getAllObjectData().getUnits(),
						viewer.getLocalPlayerIndex()));
			}
		}
		return this.frames;
	}

	/**
	 * The state every panel draws from. The render side's inputs to the writer (what is selected, which menu is open,
	 * what is under the pointer) are handed over first; the state is brought up to date when it is written here.
	 *
	 * @param force write again even when no step and no input changed
	 */
	UiFrameState frameState(final boolean force) {
		final UiFrameSource source = frames();
		final UiFrameWriter writer = source.writer();
		final War3MapViewer viewer = this.ui.war3MapViewer;
		writer.setLocalPlayerIndex(viewer.getLocalPlayerIndex());
		writer.setViewingPlayerIndex(viewer.getViewingPlayerIndex());
		writer.setTimerDialogs(this.ui.timerDialogs);
		boolean changed = false;
		final List<RenderUnit> selection = this.ui.selectedUnits;
		final int count = Math.min(selection.size(), UiFrameState.MAX_SELECTED);
		boolean sameSelection = count == this.pushedSelection.length;
		for (int i = 0; sameSelection && (i < count); i++) {
			sameSelection = key(selection.get(i).getSimulationUnit()) == this.pushedSelection[i];
		}
		final int active = this.ui.selectedUnit == null ? 0 : this.ui.selectedUnit.getSimulationUnit().getHandleId();
		final List<Integer> stack = this.ui.subMenuOrderIdStack;
		final int subMenu = stack.isEmpty() ? 0 : stack.get(stack.size() - 1);
		final int exitMenu = stack.size() > 1 ? stack.get(stack.size() - 2) : 0;
		final boolean targeting = (this.ui.activeCommand != null) && (this.ui.draggingItem == null);
		final RenderWidget hovered = this.ui.mouseOverUnit;
		final long hoveredKey = hovered == null ? 0 : key(hovered.getSimulationWidget());
		if (!sameSelection || (active != this.pushedActive)) {
			final long[] units = new long[count];
			for (int i = 0; i < count; i++) {
				units[i] = key(selection.get(i).getSimulationUnit());
			}
			this.pushedSelection = units;
			this.pushedActive = active;
			writer.setSelection(units, units.length, active);
			changed = true;
		}
		if ((subMenu != this.pushedSubMenu) || (exitMenu != this.pushedExitMenu)) {
			this.pushedSubMenu = subMenu;
			this.pushedExitMenu = exitMenu;
			writer.setSubMenu(subMenu, exitMenu);
			changed = true;
		}
		if (targeting != this.pushedTargeting) {
			this.pushedTargeting = targeting;
			writer.setTargeting(targeting);
			changed = true;
		}
		if (hoveredKey != this.pushedHovered) {
			this.pushedHovered = hoveredKey;
			writer.setHoveredUnit(hoveredKey);
			changed = true;
		}
		final int reserved = this.ui.groups.reservedLocalHeroButtons();
		if (reserved != this.pushedReserved) {
			this.pushedReserved = reserved;
			writer.setReservedHeroButtons(reserved);
			changed = true;
		}
		final boolean itemPickup = this.ui.itemPickupPossible();
		if (itemPickup != this.pushedItemPickup) {
			this.pushedItemPickup = itemPickup;
			writer.setItemPickup(itemPickup);
			changed = true;
		}
		long groupsHash = 1;
		for (int group = 0; group < this.ui.controlGroups.size(); group++) {
			final List<RenderUnit> members = this.ui.controlGroups.get(group);
			for (int i = 0; i < members.size(); i++) {
				groupsHash = (groupsHash * 31) + key(members.get(i).getSimulationUnit()) + (group << 20);
			}
			groupsHash = (groupsHash * 31) + group;
		}
		if (groupsHash != this.pushedGroupsHash) {
			this.pushedGroupsHash = groupsHash;
			final long[][] members = new long[UiFrameState.CONTROL_GROUPS][];
			for (int group = 0; group < members.length; group++) {
				final List<RenderUnit> list = group < this.ui.controlGroups.size() ? this.ui.controlGroups.get(group)
						: Collections.<RenderUnit>emptyList();
				members[group] = new long[list.size()];
				for (int i = 0; i < members[group].length; i++) {
					members[group][i] = key(list.get(i).getSimulationUnit());
				}
			}
			writer.setControlGroups(members);
			changed = true;
		}
		if (changed) {
			source.inputsChanged();
		}
		if (!viewer.isSimulationThreaded()) {
			// with the thread on, the simulation's own thread writes the state, also before its first frame is shown
			source.refresh(viewer.simulation, force);
		}
		return source.current();
	}

	/** A widget as the writer is told of it: a handle is given again to a later widget, the serial tells them apart. */
	private static long key(final CWidget widget) {
		return UiFrameWriter.unitKey(widget.getHandleId(), widget.getCreationSerial());
	}

	/** The render peer of a unit by handle, null when it has none. */
	RenderUnit renderUnitOf(final int handle) {
		if (handle == 0) {
			return null;
		}
		for (final RenderUnit unit : this.ui.war3MapViewer.units) {
			if (unit.getSimulationUnit().getHandleId() == handle) {
				return unit;
			}
		}
		return null;
	}

	/** Icon textures by path; the disabled art is the same name under the skin's disabled path. */
	Texture icon(final String path) {
		return this.icons.get(this.ui.rootFrame, path);
	}

	Texture iconDisabled(final String path) {
		return this.icons.getDisabled(this.ui.rootFrame, path);
	}

	private MenuIconReader menuIcons;

	/** Every frame: gets one more of the icons of the menus that can be opened. */
	void readMenuIcons() {
		if (this.menuIcons == null) {
			this.menuIcons = new MenuIconReader(frames().writer().getMenuIcons()::poll, new MenuIconReader.Textures() {
				@Override
				public boolean readAhead(final UiFrameWriter.MenuIcon icon) {
					return MeleeUICommands.this.icons.readAhead(MeleeUICommands.this.ui.rootFrame, icon.path,
							icon.enabled);
				}

				@Override
				public boolean isDecoded(final UiFrameWriter.MenuIcon icon) {
					return MeleeUICommands.this.icons.isDecoded(MeleeUICommands.this.ui.rootFrame, icon.path,
							icon.enabled);
				}

				@Override
				public void load(final UiFrameWriter.MenuIcon icon) {
					if (icon.enabled) {
						icon(icon.path);
					}
					else {
						iconDisabled(icon.path);
					}
				}
			});
		}
		this.menuIcons.update();
	}

	void createInventory() {
		this.ui.inventoryBarFrame = (SimpleFrame) this.ui.rootFrame.createSimpleFrame("SmashSimpleInventoryBar",
				this.ui.smashSimpleInfoPanel, 0);
		this.ui.inventoryBarFrame.setWidth(GameUI.convertX(this.ui.uiViewport, 0.079f));
		this.ui.inventoryBarFrame.setHeight(GameUI.convertY(this.ui.uiViewport, 0.115f));
		this.ui.inventoryBarFrame.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.ui.consoleUI,
				FramePoint.BOTTOMLEFT, GameUI.convertX(this.ui.uiViewport, 0.591f),
				GameUI.convertY(this.ui.uiViewport, 0.0f)));

		if (GameUI.DEBUG) {
			final FilterModeTextureFrame placeholderPreview = new FilterModeTextureFrame(null,
					this.ui.inventoryBarFrame, false, null);
			placeholderPreview.setFilterMode(FilterMode.ADDALPHA);
			placeholderPreview.setTexture("ReplaceableTextures\\TeamColor\\TeamColor06.blp", this.ui.rootFrame);
			placeholderPreview.setSetAllPoints(true);
			this.ui.inventoryBarFrame.add(placeholderPreview);
		}

		int commandButtonIndex = 0;
		final BitmapFont inventoryNumberOverlayFont = this.ui.rootFrame
				.generateFont(MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH * 0.25f);
		final BitmapFont inventoryCooldownFont = this.ui.rootFrame
				.generateFont(MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH * COOLDOWN_NUMBER_SIZE);
		for (int j = 0; j < MeleeUI.INVENTORY_HEIGHT; j++) {
			for (int i = 0; i < this.ui.inventoryWidth; i++) {
				final CommandCardIcon commandCardIcon = new CommandCardIcon(
						"SmashInventoryButton_" + commandButtonIndex, this.ui.inventoryBarFrame,
						this.itemCommandCardCommandListener);
				this.ui.inventoryBarFrame.add(commandCardIcon);
				final TextureFrame iconFrame = new TextureFrame("SmashInventoryButton_" + commandButtonIndex + "_Icon",
						this.ui.rootFrame, false, null);
				final TextureFrame numberOverlayFrame = new TextureFrame(
						"SmashCommandButton_" + commandButtonIndex + "_NumberOverlay", this.ui.rootFrame, true, null);
				final SpriteFrame cooldownFrame = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE",
						"SmashInventoryButton_" + commandButtonIndex + "_Cooldown", this.ui.rootFrame, "", 0);
				commandCardIcon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.ui.inventoryBarFrame,
						FramePoint.TOPLEFT, GameUI.convertX(this.ui.uiViewport, 0.0037f + (0.04f * i)),
						GameUI.convertY(this.ui.uiViewport, -0.0021f - (0.03815f * j))));
				commandCardIcon.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH));
				commandCardIcon.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH));
				iconFrame.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
				iconFrame.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH));
				iconFrame.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH));
				iconFrame.setTexture(ImageUtils.DEFAULT_ICON_PATH, this.ui.rootFrame);
				cooldownFrame.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
				this.ui.rootFrame.setSpriteFrameModel(cooldownFrame,
						this.ui.rootFrame.getSkinField("CommandButtonCooldown"));
				cooldownFrame.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH));
				cooldownFrame.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH));
				cooldownFrame.setModelScale(
						MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH / MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH);

				numberOverlayFrame.addSetPoint(
						new SetPoint(FramePoint.BOTTOMRIGHT, commandCardIcon, FramePoint.BOTTOMRIGHT, 0, 0));
				numberOverlayFrame.setWidth(GameUI.convertX(this.ui.uiViewport,
						MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH) * 0.4f);
				numberOverlayFrame.setHeight(GameUI.convertY(this.ui.uiViewport,
						MeleeUI.DEFAULT_INVENTORY_ICON_WIDTH) * 0.4f);
				numberOverlayFrame.setTexture("CommandButtonNumberOverlay", this.ui.rootFrame);
				final SingleStringFrame numberOverlayStringFrame = new SingleStringFrame(
						"SmashCommandButton_NumberOverlayText", numberOverlayFrame, Color.WHITE, TextJustify.CENTER,
						TextJustify.BOTTOM, inventoryNumberOverlayFont);
				numberOverlayStringFrame.setSetAllPoints(true);

				commandCardIcon.setSweepShade(CommandCardIcon.sweepShade(this.ui.dataSource));
				commandCardIcon.set(iconFrame, null, cooldownFrame, null, numberOverlayFrame, numberOverlayStringFrame);
				addCooldownNumber(commandCardIcon, inventoryCooldownFont);
				this.ui.inventoryIcons[j][i] = commandCardIcon;
				commandCardIcon.clear();
				commandButtonIndex++;
			}
		}
		this.ui.inventoryTitleFrame = this.ui.rootFrame.createStringFrame("SmashInventoryText",
				this.ui.inventoryBarFrame, new Color(0xFCDE12FF), TextJustify.CENTER, TextJustify.MIDDLE, 0.0109f);
		this.ui.rootFrame.setText(this.ui.inventoryTitleFrame,
				this.ui.rootFrame.getTemplates().getDecoratedString("INVENTORY"));
		this.ui.inventoryTitleFrame
				.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.ui.inventoryBarFrame, FramePoint.TOPLEFT,
						GameUI.convertX(this.ui.uiViewport, 0.004f), GameUI.convertY(this.ui.uiViewport, 0.0165625f)));
		this.ui.inventoryTitleFrame.setWidth(
				GameUI.convertX(this.ui.uiViewport, this.ui.war3MapViewer.getGameData().isUseNineItemInventory() ? 0.101f : 0.071f));
		this.ui.inventoryTitleFrame.setHeight(GameUI.convertX(this.ui.uiViewport, 0.01125f));
		this.ui.inventoryTitleFrame.setFontShadowColor(new Color(0f, 0f, 0f, 0.9f));
		this.ui.inventoryTitleFrame.setFontShadowOffsetX(GameUI.convertX(this.ui.uiViewport, 0.001f));
		this.ui.inventoryTitleFrame.setFontShadowOffsetY(GameUI.convertY(this.ui.uiViewport, -0.001f));
		this.ui.rootFrame.remove(this.ui.inventoryTitleFrame);
		this.ui.inventoryBarFrame.add(this.ui.inventoryTitleFrame);
		try {
			this.ui.consoleInventoryNoCapacityTexture = ImageUtils.getAnyExtensionTexture(this.ui.dataSource,
					this.ui.rootFrame.getSkinField("ConsoleInventoryNoCapacity"));
		}
		catch (final Exception exc) {
			Log.error(exc);
		}
		// A piece of the console under the info panel: the HD and DE covers are opaque where the unit display
		// reaches over them.
		this.ui.inventoryCover = this.ui.rootFrame.createSimpleFrame("SmashConsoleInventoryCover", this.ui.consoleUI, 0);
	}

	private void addCooldownNumber(final CommandCardIcon icon, final BitmapFont font) {
		final SingleStringFrame number = new SingleStringFrame(icon.getName() + "_CooldownNumber", icon, Color.WHITE,
				TextJustify.CENTER, TextJustify.MIDDLE, font) {
			@Override
			public float getScalePivotX() {
				return icon.getScalePivotX();
			}

			@Override
			public float getScalePivotY() {
				return icon.getScalePivotY();
			}
		};
		number.setSetAllPoints(true);
		// Drawn by a layer of its own, not by the button, whose opacity it follows this way.
		number.setHeldBy(icon, this.ui.rootFrame);
		number.setFontShadowColor(new Color(0f, 0f, 0f, 0.9f));
		number.setFontShadowOffsetX(GameUI.convertX(this.ui.uiViewport, 0.001f));
		number.setFontShadowOffsetY(GameUI.convertY(this.ui.uiViewport, -0.001f));
		icon.setCooldownNumberFrame(number);
	}

	void createCommandCard() {
		int commandButtonIndex = 0;
		final BitmapFont commandCardNumberOverlayFont = this.ui.rootFrame
				.generateFont(MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH * 0.25f);
		final BitmapFont commandCardHotkeyFont = this.ui.rootFrame
				.generateFont(MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH * 0.26f);
		final BitmapFont commandCardCooldownFont = this.ui.rootFrame
				.generateFont(MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH * COOLDOWN_NUMBER_SIZE);
		this.ui.smashCommandButtons = (SimpleFrame) this.ui.rootFrame.createFrameByType("SIMPLEFRAME",
				"SmashCommandButtons", this.ui.rootFrame, "", 0);
		for (int j = 0; j < MeleeUI.COMMAND_CARD_HEIGHT; j++) {
			for (int i = 0; i < MeleeUI.COMMAND_CARD_WIDTH; i++) {
				final CommandCardIcon commandCardIcon = new CommandCardIcon("SmashCommandButton_" + commandButtonIndex,
						this.ui.rootFrame, this.ui);
				this.ui.smashCommandButtons.add(commandCardIcon);
				final TextureFrame iconFrame = new TextureFrame("SmashCommandButton_" + commandButtonIndex + "_Icon",
						this.ui.rootFrame, false, null);
				final FilterModeTextureFrame activeHighlightFrame = new FilterModeTextureFrame(
						"SmashCommandButton_" + commandButtonIndex + "_ActiveHighlight", this.ui.rootFrame, true, null);
				activeHighlightFrame.setFilterMode(FilterMode.ADDALPHA);
				final TextureFrame numberOverlayFrame = new TextureFrame(
						"SmashCommandButton_" + commandButtonIndex + "_NumberOverlay", this.ui.rootFrame, true, null);
				final SpriteFrame cooldownFrame = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE",
						"SmashCommandButton_" + commandButtonIndex + "_Cooldown", this.ui.rootFrame, "", 0);
				final SpriteFrame autocastFrame = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE",
						"SmashCommandButton_" + commandButtonIndex + "_Autocast", this.ui.rootFrame, "", 0);
				commandCardIcon.addAnchor(new AnchorDefinition(FramePoint.BOTTOMLEFT,
						GameUI.convertX(this.ui.uiViewport,
								0.6175f + (this.ui.war3MapViewer.getGameData().isUseNineItemInventory() ? 0.0405f : 0.0f) + (0.0434f * i)),
						GameUI.convertY(this.ui.uiViewport, 0.095f - (0.044f * j))));
				commandCardIcon.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				commandCardIcon.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				iconFrame.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
				iconFrame.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				iconFrame.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				iconFrame.setTexture(ImageUtils.DEFAULT_ICON_PATH, this.ui.rootFrame);
				activeHighlightFrame
						.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
				activeHighlightFrame.setWidth(GameUI.convertX(this.ui.uiViewport,
						MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				activeHighlightFrame.setHeight(GameUI.convertY(this.ui.uiViewport,
						MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				activeHighlightFrame.setTexture("CommandButtonActiveHighlight", this.ui.rootFrame);

				numberOverlayFrame.addSetPoint(
						new SetPoint(FramePoint.BOTTOMRIGHT, commandCardIcon, FramePoint.BOTTOMRIGHT, 0, 0));
				numberOverlayFrame.setWidth(GameUI.convertX(this.ui.uiViewport,
						MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH) * 0.4f);
				numberOverlayFrame.setHeight(GameUI.convertY(this.ui.uiViewport,
						MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH) * 0.4f);
				numberOverlayFrame.setTexture("CommandButtonNumberOverlay", this.ui.rootFrame);
				final SingleStringFrame numberOverlayStringFrame = new SingleStringFrame(
						"SmashCommandButton_NumberOverlayText", numberOverlayFrame, Color.WHITE, TextJustify.CENTER,
						TextJustify.BOTTOM, commandCardNumberOverlayFont);
//				numberOverlayStringFrame.addAnchor(new AnchorDefinition(FramePoint.CENTER, 0, 0));
				numberOverlayStringFrame.setSetAllPoints(true);
				cooldownFrame.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
				this.ui.rootFrame.setSpriteFrameModel(cooldownFrame,
						this.ui.rootFrame.getSkinField("CommandButtonCooldown"));
				cooldownFrame.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				cooldownFrame.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				autocastFrame.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
				this.ui.rootFrame.setSpriteFrameModel(autocastFrame,
						this.ui.rootFrame.getSkinField("CommandButtonAutocast"));
				autocastFrame.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				autocastFrame.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
				commandCardIcon.setSweepShade(CommandCardIcon.sweepShade(this.ui.dataSource));
				commandCardIcon.set(iconFrame, activeHighlightFrame, cooldownFrame, autocastFrame, numberOverlayFrame,
						numberOverlayStringFrame);
				final SingleStringFrame hotkeyStringFrame = new SingleStringFrame(
						"SmashCommandButton_" + commandButtonIndex + "_Hotkey", commandCardIcon, Color.WHITE,
						TextJustify.LEFT, TextJustify.TOP, commandCardHotkeyFont);
				hotkeyStringFrame.setSetAllPoints(true, GameUI.convertX(this.ui.uiViewport, 0.0015f));
				hotkeyStringFrame.setFontShadowColor(new Color(0f, 0f, 0f, 0.9f));
				hotkeyStringFrame.setFontShadowOffsetX(GameUI.convertX(this.ui.uiViewport, 0.0006f));
				hotkeyStringFrame.setFontShadowOffsetY(GameUI.convertY(this.ui.uiViewport, -0.0006f));
				commandCardIcon.setHotkeyFrame(hotkeyStringFrame);
				addCooldownNumber(commandCardIcon, commandCardCooldownFont);
				if (this.ui.rootFrame.hasSkinField("CommandButtonEffect")) {
					final SpriteFrame effectFrame = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE",
							"SmashCommandButton_" + commandButtonIndex + "_Effect", this.ui.rootFrame, "", 0);
					effectFrame.addSetPoint(new SetPoint(FramePoint.CENTER, commandCardIcon, FramePoint.CENTER, 0, 0));
					this.ui.rootFrame.setSpriteFrameModel(effectFrame,
							this.ui.rootFrame.getSkinField("CommandButtonEffect"));
					effectFrame.setWidth(GameUI.convertX(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
					effectFrame.setHeight(GameUI.convertY(this.ui.uiViewport, MeleeUI.DEFAULT_COMMAND_CARD_ICON_WIDTH));
					commandCardIcon.setEffectFrame(effectFrame);
				}
				this.ui.commandCard[j][i] = commandCardIcon;
				commandCardIcon.clear();
				commandButtonIndex++;
			}
		}
	}

	void createRallyIndicators() {
		final MdxModel rallyModel = this.ui.war3MapViewer.loadModelMdx(
				this.ui.rootFrame.getSkinField("RallyIndicatorDst"));
		this.ui.rallyPointInstance = (MdxComplexInstance) rallyModel.addInstance();
		this.ui.rallyPointInstance.rotate(RenderUnit.tempQuat.setFromAxis(RenderMathUtils.VEC3_UNIT_Z,
				this.ui.war3MapViewer.simulation.getGameplayConstants().getBuildingAngle()));
		this.ui.rallyPointInstance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		SequenceUtils.randomStandSequence(this.ui.rallyPointInstance);
		this.ui.rallyPointInstance.hide();
		this.waypointModel = this.ui.war3MapViewer.loadModelMdx(this.ui.rootFrame.getSkinField("WaypointIndicator"));
	}

	public void onClick(final int abilityHandleId, final int orderId, final boolean rightClick) {
		if (this.ui.selectedUnit == null) {
			return;
		}
		if (orderId == 0) {
			return;
		}
		if (this.ui.draggingItem != null) {
			// A command button replaces the held item; otherwise the next ground click would send a drop-item
			// order carrying the new command's ability.
			setDraggingItem(null);
			this.ui.activeCommandUnit = null;
			this.ui.activeCommand = null;
			this.ui.activeCommandOrderId = -1;
		}
		// TODO not O(N)
		CAbilityView abilityToUse = null;
		for (final CAbility ability : this.ui.selectedUnit.getSimulationUnit().getAbilities()) {
			if (ability.getHandleId() == abilityHandleId) {
				abilityToUse = ability;
				break;
			}
		}
		if ((abilityToUse == null) && (abilityHandleId != 0)) {
			// The unit lost the ability since the card was made; an order without one would only stop what it does.
			clearAndRepopulateCommandCard();
			return;
		}
		if (abilityToUse != null) {
			RenderUnit commanded = this.ui.selectedUnit;
			if (!rightClick && isGroupCommand(abilityToUse)) {
				final OrderUser user = orderUser(abilityToUse, orderId);
				commanded = user.unit;
				abilityToUse = user.ability;
			}
			abilityToUse.checkCanUse(this.ui.war3MapViewer.simulation, commanded.getSimulationUnit(),
					this.ui.localPlayer.getId(), orderId, false, this.ui.meleeUIAbilityActivationReceiver.reset(this.ui,
							this.ui.war3MapViewer.worldScene.audioContext, commanded));
			final CWidget buttonTarget = abilityToUse.getCommandCardTarget(this.ui.war3MapViewer.simulation,
					commanded.getSimulationUnit(), orderId);
			if (this.ui.meleeUIAbilityActivationReceiver.isUseOk() && (buttonTarget != null)) {
				this.ui.unitOrderListener.issueTargetOrder(commanded.getSimulationUnit().getHandleId(),
						abilityToUse.getHandleId(), orderId, buttonTarget.getHandleId(), MeleeUIInput.isShiftDown());
			}
			else if (this.ui.meleeUIAbilityActivationReceiver.isUseOk()) {
				final BooleanAbilityTargetCheckReceiver<Void> noTargetReceiver = BooleanAbilityTargetCheckReceiver
						.<Void>getInstance().reset();
				abilityToUse.checkCanTargetNoTarget(this.ui.war3MapViewer.simulation,
						commanded.getSimulationUnit(), this.ui.localPlayer.getId(), orderId, false,
						noTargetReceiver);
				if (noTargetReceiver.isTargetable() && !abilityToUse.needsTargetFromCommandCard(orderId)) {
					final boolean shiftDown = MeleeUIInput.isShiftDown();
					if (isGroupCommand(abilityToUse)) {
						final OrderTakers takers = new OrderTakers(this.ui.war3MapViewer.simulation,
								this.ui.localPlayer.getId(), orderId, commanded.getSimulationUnit(), abilityToUse, null,
								null, rightClick);
						for (final OrderTakers.Taker taker : takers.choose(this.ui.input.commandedUnits())) {
							this.ui.unitOrderListener.issueImmediateOrder(taker.unit.getHandleId(),
									taker.ability.getHandleId(), orderId, shiftDown);
						}
					}
					else {
						this.ui.unitOrderListener.issueImmediateOrder(commanded.getSimulationUnit().getHandleId(),
								abilityToUse.getHandleId(), orderId, shiftDown);
					}
					if (abilityToUse instanceof CAbilityInventory) {
						// Measured: a spell book has no button on the command card; using it from the inventory opens
						// the menu with its spells.
						final CAbilityItemSpellBook book = ((CAbilityInventory) abilityToUse)
								.getSpellBookForOrder(this.ui.war3MapViewer.simulation, orderId);
						if (book != null) {
							openMenu(book.getBaseOrderId());
						}
					}
					if (abilityToUse instanceof CAbilityHero) {
						if ((((CAbilityHero) abilityToUse).getSkillPoints() <= 1) && (orderId != OrderIds.skillmenu)) {
							// using up the last skill point, so close the menu
							// TODO this is kind of a stupid hack and should probably be improved later
							openMenu(0);
						}
					}
				}
				else if (isSelfCastRepeat(commanded, abilityToUse, orderId)) {
					// Clicking the button of a command that already waits for its target casts it on the caster.
					useActiveCommandOnUnit(MeleeUIInput.isShiftDown(), commanded);
				}
				else {
					this.ui.activeCommand = abilityToUse;
					this.ui.activeCommandOrderId = orderId;
					this.ui.activeCommandUnit = commanded;
					clearAndRepopulateCommandCard();
				}
			}
		}
		else {
			this.ui.unitOrderListener.issueImmediateOrder(this.ui.selectedUnit.getSimulationUnit().getHandleId(),
					abilityHandleId, orderId, MeleeUIInput.isShiftDown());
			if (this.ui.selectedUnits.size() > 1) {
				for (final RenderUnit otherSelectedUnit : this.ui.selectedUnits) {
					if (otherSelectedUnit != this.ui.selectedUnit) {
						this.ui.unitOrderListener.issueImmediateOrder(
								otherSelectedUnit.getSimulationUnit().getHandleId(), abilityHandleId, orderId,
								MeleeUIInput.isShiftDown());
					}
				}
			}
		}
		if (rightClick) {
			this.ui.war3MapViewer.getUiSounds().getSound("AutoCastButtonClick")
					.play(this.ui.uiScene.audioContext, 0, 0, 0);
		}
	}

	/**
	 * Whether the selected units are asked which of them take the order: not for the skills of a hero, learned by the
	 * hero shown on the card only, nor for an inventory slot, whose item the unit holds.
	 */
	boolean isGroupCommand(final CAbilityView ability) {
		return (this.ui.selectedUnits.size() > 1) && !(ability instanceof CAbilityHero)
				&& !(ability instanceof CAbilityInventory);
	}

	private static final class OrderUser {
		final RenderUnit unit;
		final CAbilityView ability;

		OrderUser(final RenderUnit unit, final CAbilityView ability) {
			this.unit = unit;
			this.ability = ability;
		}
	}

	/**
	 * The unit a command of the card starts with: the shown one, or the first other of its kind that can use the
	 * ability now when the shown one cannot (a cooldown, no mana).
	 */
	private OrderUser orderUser(final CAbilityView shownAbility, final int orderId) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final int player = this.ui.localPlayer.getId();
		final RenderUnit shown = this.ui.selectedUnit;
		if (!OrderTakers.canUse(game, player, orderId, shown.getSimulationUnit(), shownAbility)) {
			for (final RenderUnit unit : this.ui.selectedUnits) {
				if ((unit == shown) || !unit.groupsWith(shown)
						|| !this.ui.input.isControlledByLocalPlayer(unit.getSimulationUnit())) {
					continue;
				}
				for (final CAbility ability : unit.getSimulationUnit().getAbilities()) {
					if (Objects.equals(ability.getAlias(), shownAbility.getAlias())
							&& (ability.getClass() == shownAbility.getClass())
							&& OrderTakers.canUse(game, player, orderId, unit.getSimulationUnit(), ability)) {
						return new OrderUser(unit, ability);
					}
				}
			}
		}
		return new OrderUser(shown, shownAbility);
	}

	/**
	 * Whether the click is the second one on the button of the command that waits for its target and the caster is a
	 * target the command accepts.
	 */
	private boolean isSelfCastRepeat(final RenderUnit caster, final CAbilityView ability, final int orderId) {
		if ((this.ui.activeCommand != ability) || (this.ui.activeCommandOrderId != orderId)
				|| (this.ui.activeCommandUnit != caster) || (this.ui.draggingItem != null)) {
			return false;
		}
		final CWidgetAbilityTargetCheckReceiver receiver = CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
		ability.checkCanTarget(this.ui.war3MapViewer.simulation, caster.getSimulationUnit(),
				this.ui.localPlayer.getId(), orderId, false, caster.getSimulationUnit(), receiver);
		return receiver.getTarget() != null;
	}

	public void openMenu(final int orderId) {
		if ((this.ui.activeCommand != null) && (this.ui.draggingItem == null)) {
			// The only button shown while a command waits for a target is Cancel; it carries the open submenu's
			// order id, so reopening that submenu would leave the command (a building ghost) active.
			this.ui.activeCommandUnit = null;
			this.ui.activeCommand = null;
			this.ui.activeCommandOrderId = -1;
			clearAndRepopulateCommandCard();
			return;
		}
		if (orderId == 0) {
			this.ui.subMenuOrderIdStack.clear();
			this.ui.activeCommandUnit = null;
			this.ui.activeCommand = null;
			this.ui.activeCommandOrderId = -1;
		}
		else {
			// Cancel goes back to a menu that is already below the open one.
			final List<Integer> stack = this.ui.subMenuOrderIdStack;
			final int below = stack.indexOf(orderId);
			if (below != -1) {
				stack.subList(below + 1, stack.size()).clear();
			}
			else {
				stack.add(orderId);
			}
		}
		clearAndRepopulateCommandCard();
		if (orderId == OrderIds.skillmenu) {
			this.ui.fireMenuGameEvent(JassGameEventsWar3.EVENT_GAME_SHOW_SKILL);
		}
		else if ((orderId == OrderIds.buildmenu) || (orderId == OrderIds.humanbuild) || (orderId == OrderIds.orcbuild)
				|| (orderId == OrderIds.undeadbuild) || (orderId == OrderIds.nightelfbuild)
				|| (orderId == OrderIds.nagabuild)) {
			this.ui.fireMenuGameEvent(JassGameEventsWar3.EVENT_GAME_BUILD_SUBMENU);
		}
	}

	/** ForceUIKey names the command's own hotkey letter, whatever key layout the player has chosen. */
	public void forceUIKey(final String key) {
		if ((key == null) || key.isEmpty() || this.ui.war3MapViewer.isReplayPlayback()) {
			// A replay has what the key did in its record.
			return;
		}
		final char c = Character.toUpperCase(key.charAt(0));
		final int keycode = Input.Keys.valueOf(String.valueOf(c));
		for (int j = 0; j < MeleeUI.COMMAND_CARD_HEIGHT; j++) {
			for (int i = 0; i < MeleeUI.COMMAND_CARD_WIDTH; i++) {
				final CommandCardIcon icon = this.ui.commandCard[j][i];
				if (icon.answers() && icon.checkHotkey(c, keycode)) {
					this.ui.runSimulationDriven(() -> icon.onClick(Input.Buttons.LEFT));
					return;
				}
			}
		}
	}

	void setCursorState(final MenuCursorState state, final Color color) {
		if (state != this.cursorState) {
			if (state.getAnimationName() != null) {
				this.ui.cursorFrame.setSequence(state.getAnimationName());
			}
		}
		if (color != this.cursorColor) {
			this.ui.cursorFrame.setVertexColor(color);
		}
		this.cursorState = state;
	}

	void setCursorState(final MenuCursorState state) {
		setCursorState(state, Color.WHITE);
	}

	final class CursorTargetSetupVisitor implements CAbilityVisitor<Void> {
		private int baseMouseX;
		private int baseMouseY;

		CursorTargetSetupVisitor reset(final int baseMouseX, final int baseMouseY) {
			this.baseMouseX = baseMouseX;
			this.baseMouseY = baseMouseY;
			return this;
		}

		@Override
		public Void accept(final CAbilityAttack ability) {
			if (MeleeUICommands.this.ui.activeCommandOrderId == OrderIds.attackground) {
				float radius = 0;
				for (final CUnitAttack attack : MeleeUICommands.this.ui.activeCommandUnit.getSimulationUnit()
						.getCurrentAttacks()) {
					if (attack.getWeaponType().isAttackGroundSupported()) {
						if (attack instanceof CUnitAttackMissileSplash) {
							final int areaOfEffectSmallDamage = ((CUnitAttackMissileSplash) attack)
									.getAreaOfEffectSmallDamage();
							radius = areaOfEffectSmallDamage;
						}
						else if (attack instanceof CUnitAttackMissileLine) {
							final float areaOfEffectSmallDamage = ((CUnitAttackMissileLine) attack)
									.getDamageSpillRadius();
							radius = areaOfEffectSmallDamage;
						}
					}
				}
				handlePlacementCursor(ability, radius);
			}
			else {
				handleTargetCursor(ability);
			}
			return null;
		}

		@Override
		public Void accept(final CAbilityMove ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityOrcBuild ability) {
			handleBuildCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityHumanBuild ability) {
			handleBuildCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityUndeadBuild ability) {
			handleBuildCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityNightElfBuild ability) {
			handleBuildCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityGenericDoNothing ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final GenericSingleIconPassiveAbility ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityColdArrows ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityNagaBuild ability) {
			handleBuildCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityNeutralBuild ability) {
			handleBuildCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityBuildInProgress ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityQueue ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilitySellItems ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilitySellUnits ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityAwakenHero ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityUpgrade ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityReviveHero ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final AbilityBuilderActiveAbility ability) {
			final float uiAreaOfEffect = ability.getUIAreaOfEffect();
			if (Float.isNaN(uiAreaOfEffect)) {
				handleTargetCursor(ability);
			}
			else {
				handlePlacementCursor(ability, uiAreaOfEffect);
			}
			return null;
		}

		@Override
		public Void accept(final GenericSingleIconActiveAbility ability) {
			final float uiAreaOfEffect = ability.getUIAreaOfEffect();
			if (Float.isNaN(uiAreaOfEffect)) {
				handleTargetCursor(ability);
			}
			else {
				handlePlacementCursor(ability, uiAreaOfEffect);
			}
			return null;
		}

		@Override
		public Void accept(final GenericNoIconAbility ability) {
			// this should probably never happen
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CBuff ability) {
			// this should probably never happen
			return null;
		}

		@Override
		public Void accept(final CAbilityReturnResources ability) {
			// this should probably never happen
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityNeutralBuilding ability) {
			// this should probably never happen
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityRally ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityHero ability) {
			handleTargetCursor(ability);
			return null;
		}

		@Override
		public Void accept(final CAbilityRoot ability) {
			handleBuildCursor(null,
					MeleeUICommands.this.ui.activeCommandUnit.getSimulationUnit().getTypeId().getValue());
			return null;
		}

		@Override
		public Void accept(final CAbilityJass ability) {
			// TODO getting icon from type is currently inefficient
			final COrderButton orderCommandCardIcon = ability.getOrderCommandCardIcon(
					MeleeUICommands.this.ui.war3MapViewer.simulation,
					MeleeUICommands.this.ui.selectedUnit.getSimulationUnit(),
					MeleeUICommands.this.ui.activeCommandOrderId);
			final OrderButtonUI renderPeer = MeleeUICommands.this.ui.war3MapViewer.getAbilityDataUI()
					.getRenderPeer(orderCommandCardIcon);
			if (renderPeer.getMouseTargetRadius() > 0) {
				handlePlacementCursor(ability, renderPeer.getMouseTargetRadius());
			}
			else if (renderPeer.getPreviewBuildUnitId() != null) {
				handleBuildCursor(null, renderPeer.getPreviewBuildUnitId().getValue());
			}
			else {
				handleTargetCursor(ability);
			}
			return null;
		}

		private void handleTargetCursor(final CAbility ability) {
			if (MeleeUICommands.this.ui.cursorModelInstance != null) {
				MeleeUICommands.this.ui.cursorModelInstance.detach();
				MeleeUICommands.this.ui.cursorModelInstance = null;
				MeleeUICommands.this.ui.releaseBuildingPathingPreview();
				MeleeUICommands.this.ui.cursorFrame.setVisible(true);
			}
			MeleeUICommands.this.ui.cursorFrame.setSequence("Target");
		}

		private void handleBuildCursor(final AbstractCAbilityBuild ability) {
			handleBuildCursor(ability, MeleeUICommands.this.ui.activeCommandOrderId);
		}

		private void handleBuildCursor(final AbstractCAbilityBuild ability, final int previewBuildUnitId) {
			boolean justLoaded = false;
			final War3MapViewer viewer = MeleeUICommands.this.ui.war3MapViewer;
			if (MeleeUICommands.this.ui.cursorModelInstance == null) {
				// An area target chosen right before this building still has its marker on the ground.
				MeleeUICommands.this.ui.releaseBuildingPathingPreview();
				if (MeleeUICommands.this.ui.placementCursor != null) {
					MeleeUICommands.this.ui.placementCursor.destroy(Gdx.gl30, viewer.terrain.centerOffset);
					MeleeUICommands.this.ui.placementCursor = null;
				}
				final War3ID buildingTypeId = new War3ID(previewBuildUnitId);
				MeleeUICommands.this.cursorBuildingUnitType = viewer.simulation.getUnitData()
						.getUnitType(buildingTypeId);
				final MdxModel model = viewer.getUnitTypeData(buildingTypeId).getModel();
				MeleeUICommands.this.ui.cursorModelInstance = (MdxComplexInstance) model.addInstance();
//				MeleeUI.this.cursorModelInstance.setVertexColor(new float[] { 1, 1, 1, 0.5f });
				final int[] playerColor = new int[1];
				viewer.whileSimulationHeld(() -> playerColor[0] = viewer.simulation.getPlayer(
						MeleeUICommands.this.ui.activeCommandUnit.getSimulationUnit().getPlayerIndex()).getColor());
				final int playerColorIndex = playerColor[0];
				MeleeUICommands.this.ui.cursorModelInstance.setTeamColor(playerColorIndex);
				MeleeUICommands.this.ui.cursorModelInstance.rotate(
						RenderUnit.tempQuat.setFromAxis(RenderMathUtils.VEC3_UNIT_Z,
						viewer.simulation.getGameplayConstants().getBuildingAngle()));
				final float scalingValue = viewer.getUnitTypeData(buildingTypeId).getScalingValue();
				MeleeUICommands.this.ui.cursorModelInstance.scale(new float[] { scalingValue, scalingValue,
						scalingValue });
				MeleeUICommands.this.ui.cursorModelInstance.setAnimationSpeed(0f);
				// The ghost is see-through, so the grid under it shows which cells block the building.
				MeleeUICommands.this.ui.cursorModelInstance.setVertexColor(1f, 1f, 1f, placementGhostAlpha(viewer));
				justLoaded = true;
				MeleeUICommands.this.footprint = new PlacementFootprint(viewer.simulation, viewer.getLocalPlayerIndex(),
						MeleeUICommands.this.ui::onSimulationSide);
				final CUnitType buildingUnitType = MeleeUICommands.this.cursorBuildingUnitType;
				final ArgbImage footprint = buildingUnitType.getBuildingPathingPixelMap();
				MeleeUICommands.this.cursorModelPathing = (footprint != null) && (footprint.getWidth() > 0) ? footprint : null;

				if (MeleeUICommands.this.cursorModelPathing != null) {
					MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmap = new Pixmap(
							MeleeUICommands.this.cursorModelPathing.getWidth(),
							MeleeUICommands.this.cursorModelPathing.getHeight(), Format.RGBA8888);
					MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmap.setBlending(Blending.None);
					MeleeUICommands.this.cursorModelUnderneathPathingRedGreenPixmapTextureData = new PixmapTextureData(
							MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmap, Format.RGBA8888, false,
							false);
					MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmapTexture = new Texture(
							MeleeUICommands.this.cursorModelUnderneathPathingRedGreenPixmapTextureData);
					final ViewerTextureRenderable greenPixmap = new ViewerTextureRenderable.GdxViewerTextureRenderable(
							MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmapTexture);
					MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenSplatModel = new SplatModel(Gdx.gl30,
							greenPixmap, new ArrayList<>(), viewer.terrain.centerOffset, new ArrayList<>(), true, false,
							true, false);
					MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenSplatModel.color[3] = 1f;
				}
			}
			if (!viewer.getClickLocation(MeleeUI.clickLocationTemp, this.baseMouseX,
					Gdx.graphics.getHeight() - this.baseMouseY, false, false)) {
				// off the map the ghost stays where it was
				MeleeUICommands.this.ui.cursorFrame.setVisible(false);
				if (justLoaded) {
					MeleeUICommands.this.ui.cursorModelInstance.setScene(viewer.worldScene);
				}
				return;
			}
			if (MeleeUICommands.this.cursorModelPathing != null) {
				MeleeUI.clickLocationTemp.x = AbstractCAbilityBuild.roundToBuildGrid(MeleeUI.clickLocationTemp.x,
						MeleeUICommands.this.cursorModelPathing.getWidth());
				MeleeUI.clickLocationTemp.y = AbstractCAbilityBuild.roundToBuildGrid(MeleeUI.clickLocationTemp.y,
						MeleeUICommands.this.cursorModelPathing.getHeight());
				MeleeUI.clickLocationTemp.z = viewer.terrain.getGroundHeight(MeleeUI.clickLocationTemp.x,
						MeleeUI.clickLocationTemp.y);

				// The footprint is read from the grid and the unit collision, which the simulation thread changes: it reads
				// it between two steps, and the square stays where it was read for until the next reading is there.
				final PlacementFootprint.Reading reading = MeleeUICommands.this.footprint.at(
						MeleeUICommands.this.cursorBuildingUnitType,
						MeleeUICommands.this.ui.activeCommandUnit.getSimulationUnit(), MeleeUI.clickLocationTemp.x,
						MeleeUI.clickLocationTemp.y, viewer.getPresentedTick(), TimeUtils.millis());
				if (reading != null) {
					showFootprint(reading);
				}
			}
			MeleeUICommands.this.ui.cursorModelInstance.setLocation(MeleeUI.clickLocationTemp);
			SequenceUtils.randomSequence(MeleeUICommands.this.ui.cursorModelInstance, PrimaryTag.STAND);
			MeleeUICommands.this.ui.cursorFrame.setVisible(false);
			if (justLoaded) {
				MeleeUICommands.this.ui.cursorModelInstance.setScene(viewer.worldScene);
			}
		}

		private void showFootprint(final PlacementFootprint.Reading reading) {
			final War3MapViewer viewer = MeleeUICommands.this.ui.war3MapViewer;
			final Pixmap pixmap = MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmap;
			final int width = pixmap.getWidth();
			final int height = pixmap.getHeight();
			for (int i = 0; i < width; i++) {
				for (int j = 0; j < height; j++) {
					pixmap.drawPixel(i, height - 1 - j,
							reading.blocked[(i * height) + j] ? GHOST_CELL_BLOCKED : GHOST_CELL_FREE);
				}
			}
			MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenPixmapTexture
					.load(MeleeUICommands.this.cursorModelUnderneathPathingRedGreenPixmapTextureData);
			if (MeleeUICommands.this.ui.placementCursor == null) {
				final float halfWidth = width * 16;
				final float halfHeight = height * 16;
				viewer.terrain.addSplatBatchModel(MeleeUI.BUILDING_PATHING_PREVIEW_KEY,
						MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenSplatModel);
				MeleeUICommands.this.ui.placementCursor =
						MeleeUICommands.this.ui.cursorModelUnderneathPathingRedGreenSplatModel.add(
						reading.x - halfWidth, reading.y - halfHeight, reading.x + halfWidth, reading.y + halfHeight, 10,
						viewer.terrain.centerOffset);
			}
			MeleeUICommands.this.ui.placementCursor.setLocation(reading.x, reading.y, viewer.terrain.centerOffset);
		}

		private void handlePlacementCursor(final CAbility ability, final float radius) {
			final War3MapViewer viewer = MeleeUICommands.this.ui.war3MapViewer;
			final boolean onMap = viewer.getClickLocation(MeleeUI.clickLocationTemp, this.baseMouseX,
					Gdx.graphics.getHeight() - this.baseMouseY,
					false, true); // TODO change this to true once the placement cursor can draw over water, which
			// it should upgrade to do probs
			if (!onMap) {
				MeleeUICommands.this.ui.cursorFrame.setVisible(false);
				return;
			}
			if (MeleeUICommands.this.ui.placementCursor == null) {
				MeleeUICommands.this.ui.placementCursor = viewer.terrain.addUberSplat(
						MeleeUICommands.this.ui.rootFrame.getSkinField("PlacementCursor"), MeleeUI.clickLocationTemp.x,
						MeleeUI.clickLocationTemp.y, 10, radius, true, true, true, true);
			}
			MeleeUICommands.this.ui.placementCursor.setLocation(MeleeUI.clickLocationTemp.x,
					MeleeUI.clickLocationTemp.y, viewer.terrain.centerOffset);
			MeleeUICommands.this.ui.cursorFrame.setVisible(false);
		}
	}

	/** Puts the model of a flag where the frame says its target stands. */
	private final class FlagPlacer {
		void place(final MdxComplexInstance flag, final int kind, final float x, final float y, final int unitHandle) {
			if ((kind == FlagsModel.KIND_UNIT) && placeOnUnit(flag, renderUnitOf(unitHandle))) {
				return;
			}
			flag.setParent(null);
			flag.setLocation(x, y, MeleeUICommands.this.ui.war3MapViewer.terrain.getGroundHeight(x, y)
					+ (kind == FlagsModel.KIND_DESTRUCTABLE
							? MeleeUICommands.this.ui.war3MapViewer.simulation.getGameplayConstants().getRallyZOffset()
							: 0));
		}

		/** On the unit's rally sprite when its model has one; false when the unit has no render peer. */
		private boolean placeOnUnit(final MdxComplexInstance flag, final RenderUnit renderUnit) {
			if (renderUnit == null) {
				return false;
			}
			final MdxModel model = (MdxModel) renderUnit.instance.model;
			model.finishPending();
			int index = -1;
			for (int i = 0; i < model.attachments.size(); i++) {
				final Attachment attachment = model.attachments.get(i);
				if (attachment.getName().toLowerCase(Locale.US).startsWith("sprite rally")) {
					index = i;
					break;
				}
			}
			if (index == -1) {
				for (int i = 0; i < model.attachments.size(); i++) {
					final Attachment attachment = model.attachments.get(i);
					if (attachment.getName().toLowerCase(Locale.US).startsWith("sprite")) {
						index = i;
						break;
					}
				}
			}
			if (index == -1) {
				for (int i = 0; i < model.attachments.size(); i++) {
					final Attachment attachment = model.attachments.get(i);
					if (attachment.getName().toLowerCase(Locale.US).startsWith("overhead ref")) {
						index = i;
					}
				}
			}
			if (index == -1) {
				return false;
			}
			final MdxNode attachment = renderUnit.instance.getAttachment(index);
			flag.setParent(attachment);
			flag.setLocation(0, 0, 0);
			return true;
		}
	}

	final class ActiveCommandUnitTargetFilter implements CWidgetFilterFunction {
		String lastFailureMessage = null;

		@Override
		public boolean call(final CWidget unit) {
			final ExternStringMsgTargetCheckReceiver<CWidget> targetReceiver = ExternStringMsgTargetCheckReceiver
					.<CWidget>getInstance().reset();
			MeleeUICommands.this.ui.activeCommand.checkCanTarget(MeleeUICommands.this.ui.war3MapViewer.simulation,
					MeleeUICommands.this.ui.activeCommandUnit.getSimulationUnit(),
					MeleeUICommands.this.ui.localPlayer.getId(), MeleeUICommands.this.ui.activeCommandOrderId, false,
					unit, targetReceiver);
			this.lastFailureMessage = targetReceiver.getExternStringKey();
			return targetReceiver.getTarget() != null;
		}

		public void reset() {
			this.lastFailureMessage = null;
		}
	}

	public void setDraggingItem(final CItem itemInSlot) {
		this.ui.draggingItem = itemInSlot;
		for (final CommandCardIcon[] row : this.ui.inventoryIcons) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					icon.setLeftClickPlacesItem(itemInSlot != null);
				}
			}
		}
		if (itemInSlot != null) {
			final String iconPath = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(itemInSlot.getTypeId())
					.getItemIconPathForDragging();
			this.ui.cursorFrame.setReplaceableId(21, this.ui.war3MapViewer.blp(iconPath));

			final UnitDetailsModel inventory = inventoryOfSelected();
			if (inventory != null) {
				int index = 0;
				for (int i = 0; i < MeleeUI.INVENTORY_HEIGHT; i++) {
					for (int j = 0; j < this.ui.inventoryWidth; j++) {
						final CommandCardIcon inventoryIcon = this.ui.inventoryIcons[i][j];
						if ((inventory.itemTypeIds[index] == 0) && (index < inventory.inventoryCapacity)) {
							inventoryIcon.setCommandButtonData(null, 0, 0, index + 1, true, false, false, null, null,
									'\0', 0, 0, 0, 0, false, 0, 0, -1);
						}
						index++;
					}
				}
			}
		}
		else {
			final UnitDetailsModel inventory = inventoryOfSelected();
			if (inventory != null) {
				int index = 0;
				for (int i = 0; i < MeleeUI.INVENTORY_HEIGHT; i++) {
					for (int j = 0; j < this.ui.inventoryWidth; j++) {
						final CommandCardIcon inventoryIcon = this.ui.inventoryIcons[i][j];
						if ((inventory.itemTypeIds[index] == 0) && (index < inventory.inventoryCapacity)) {
							inventoryIcon.clear();
						}
						index++;
					}
				}
			}
		}
	}

	/** The inventory in the frame of the unit the console shows, null when it has none or the frame is another unit's. */
	private UnitDetailsModel inventoryOfSelected() {
		if (this.ui.selectedUnit == null) {
			return null;
		}
		final UnitDetailsModel active = frameState(false).active;
		return active.inventoryShown && (active.unitHandle == this.ui.shownHandle()) ? active : null;
	}

	private final FlagPlacer flagPlacer = new FlagPlacer();
	private boolean flagsShown;
	private long flagsSignature;

	/**
	 * Moves the rally point flag and the waypoint flags of the selected unit when the frame says they stand elsewhere;
	 * what the frame carries is all it reads of the unit.
	 */
	void updateFlags() {
		if (this.ui.rallyPointInstance == null) {
			return;
		}
		final UiFrameState state = frameState(false);
		final FlagsModel flags = state.flags;
		final RenderUnit selected = this.ui.selectedUnit;
		final boolean valid = (selected != null) && (state.activeUnit != 0) && (flags.unit == state.activeUnit)
				&& (state.activeUnit == selected.getSimulationUnit().getHandleId());
		if (!valid) {
			hideFlags();
			return;
		}
		if (this.flagsShown && (flags.signature == this.flagsSignature)) {
			return;
		}
		this.flagsShown = true;
		this.flagsSignature = flags.signature;
		if (flags.rallyKind != FlagsModel.NONE) {
			this.ui.rallyPointInstance.setTeamColor(flags.rallyColor);
			this.ui.rallyPointInstance.show();
			this.ui.rallyPointInstance.detach();
			this.flagPlacer.place(this.ui.rallyPointInstance, flags.rallyKind, flags.rallyX, flags.rallyY,
					flags.rallyUnit);
			this.ui.rallyPointInstance.setScene(this.ui.war3MapViewer.worldScene);
		}
		else {
			this.ui.rallyPointInstance.hide();
			this.ui.rallyPointInstance.detach();
		}
		final int total = Math.max(flags.count, this.waypointModelInstances.size());
		for (int i = 0; i < total; i++) {
			final MdxComplexInstance waypoint = getOrCreateWaypointIndicator(i);
			if ((i < flags.count) && (flags.kind[i] != FlagsModel.NONE)) {
				waypoint.show();
				waypoint.detach();
				this.flagPlacer.place(waypoint, flags.kind[i], flags.x[i], flags.y[i], flags.unitHandle[i]);
				waypoint.setScene(this.ui.war3MapViewer.worldScene);
			}
			else {
				waypoint.hide();
				waypoint.detach();
			}
		}
	}

	/** Takes the flags down, as when nothing is selected. */
	void hideFlags() {
		if (!this.flagsShown && (this.ui.rallyPointInstance != null)) {
			return;
		}
		this.flagsShown = false;
		this.flagsSignature = 0;
		if (this.ui.rallyPointInstance == null) {
			return;
		}
		this.ui.rallyPointInstance.hide();
		this.ui.rallyPointInstance.detach();
		for (final MdxComplexInstance waypoint : this.waypointModelInstances) {
			waypoint.hide();
			waypoint.detach();
		}
	}

	private MdxComplexInstance getOrCreateWaypointIndicator(final int index) {
		while (index >= this.waypointModelInstances.size()) {
			final MdxComplexInstance waypointModelInstance = (MdxComplexInstance) this.waypointModel.addInstance();
			waypointModelInstance.rotate(RenderUnit.tempQuat.setFromAxis(RenderMathUtils.VEC3_UNIT_Z,
					this.ui.war3MapViewer.simulation.getGameplayConstants().getBuildingAngle()));
			waypointModelInstance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
			SequenceUtils.randomStandSequence(waypointModelInstance);
			waypointModelInstance.hide();
			this.waypointModelInstances.add(waypointModelInstance);
		}
		return this.waypointModelInstances.get(index);
	}

	void clearCommandCard() {
		for (int j = 0; j < MeleeUI.COMMAND_CARD_HEIGHT; j++) {
			for (int i = 0; i < MeleeUI.COMMAND_CARD_WIDTH; i++) {
				this.ui.commandCard[j][i].clear();
			}
		}
		for (int i = 0; i < MeleeUI.BUFF_DISPLAY_MAX; i++) {
			this.ui.buffBarIcons[i].clear();
		}
		this.ui.currentBuffBarIconIndex = 0;
		this.ui.infoPanel.hideBuffStatus();
	}

	/**
	 * Empties the inventory buttons. They keep what they show while their bar is hidden, and the Hero Arena console and
	 * the keypad use the buttons themselves: without this they would press an item of a unit that is no longer selected.
	 */
	void clearInventory() {
		for (final CommandCardIcon[] row : this.ui.inventoryIcons) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					icon.clear();
				}
			}
		}
	}

	/** The item hints describe mouse use; on a touch screen the same actions are a tap and a drag. */
	static String touchItemHint(final GameUI strings, final String hint) {
		if (!TouchInputRouter.isActive() || (hint == null)) {
			return hint;
		}
		return hint.replace(strings.smashString("SMASH_TOUCH_CLICK_FROM", "Left-Click"),
				strings.smashString("SMASH_TOUCH_CLICK_TO", "Tap"))
				.replace(strings.smashString("SMASH_TOUCH_DROP_FROM", "Drop item on shop"),
						strings.smashString("SMASH_TOUCH_DROP_TO", "Drag item onto a shop"));
	}

	/** The card is shown from its model by {@link #showCommandCard}; nothing calls the per-button listener any more. */
	public void commandButton(final int buttonPositionX, final int buttonPositionY, final Texture icon,
			final int abilityHandleId, final int orderId, final int autoCastId, final boolean active,
			final boolean autoCastActive, final boolean menuButton, final String tip, final String uberTip,
			final char hotkey, final int goldCost, final int lumberCost, final int foodCost, final int manaCost,
			final float cooldownRemaining, final float cooldownMax, final int numberOverlay) {
	}

	/**
	 * Shows the buttons of the card model on the card; the model has placed each one on its slot. The unit's own
	 * mana tints a button blue when it cannot pay for it.
	 */
	void showCommandCard(final CommandCardModel card, final UnitDetailsModel unit) {
		for (int i = 0; i < card.buttonCount; i++) {
			final CommandButtonModel button = card.buttons[i];
			final int x = button.slot % MeleeUI.COMMAND_CARD_WIDTH;
			final int y = button.slot / MeleeUI.COMMAND_CARD_WIDTH;
			if ((y >= MeleeUI.COMMAND_CARD_HEIGHT) || (button.slot < 0)) {
				continue;
			}
			final Texture texture;
			if (button.iconPath != null) {
				texture = button.enabled ? icon(button.iconPath) : iconDisabled(button.iconPath);
			}
			else {
				texture = button.enabled ? button.iconTexture : button.iconTextureDisabled;
			}
			final CommandCardIcon cardIcon = this.ui.commandCard[y][x];
			cardIcon.setCommandButtonData(texture, button.abilityHandleId, button.enabled ? button.id : 0,
					button.autoCastOrderId, button.toggledOn, button.autocastOn,
					button.enabled && (button.kind == CommandButtonModel.KIND_MENU),
					button.tooltip.title, button.tooltip.body, (char) button.hotkey, button.goldCost, button.lumberCost,
					button.foodCost, button.manaCost, unit.mana < button.manaCost, button.cooldownRemaining,
					button.cooldownTotal, button.charges);
			cardIcon.setCommand(button.id, button.kind == CommandButtonModel.KIND_MENU);
			cardIcon.setMissingRequirement(button.disabledReason == CommandButtonModel.REQUIREMENTS);
			cardIcon.setButtonEffect(hasButtonEffect(card, button));
		}
	}

	/** Whether a command button effect of a map script points at this button of the selected unit. */
	private boolean hasButtonEffect(final CommandCardModel card, final CommandButtonModel button) {
		final List<CommandButtonEffect> effects = this.ui.war3MapViewer.scriptUiState.getCommandButtonEffects();
		if (effects.isEmpty()) {
			return false;
		}
		final boolean heroButton = (card.heroAbilityHandle != 0) && (button.abilityHandleId == card.heroAbilityHandle);
		for (final CommandButtonEffect effect : effects) {
			if (effect.matches(button.abilityAlias, button.id)) {
				return true;
			}
			// A skill to learn is first reached through the hero's skill button.
			if ((effect.getKind() == CommandButtonEffect.Kind.LEARN) && heroButton && (button.id == OrderIds.skillmenu)
					&& (card.heroSkillPoints > 0) && cardHasSkill(card, effect.getId())) {
				return true;
			}
		}
		return false;
	}

	private static boolean cardHasSkill(final CommandCardModel card, final int skillId) {
		for (int i = 0; i < card.heroSkillCount; i++) {
			if (card.heroSkillIds[i] == skillId) {
				return true;
			}
		}
		return false;
	}

	void clearAndRepopulateCommandCard() {
		if (this.ui.isPanelSetHeld()) {
			// The old unit's card stays beside its portrait and items; the new one comes with the whole set.
			return;
		}
		clearCommandCard();
		if (this.ui.arenaHud != null) {
			this.ui.arenaHud.commandCardChanged();
		}
		if (this.ui.selectedUnit == null) {
			return;
		}
		final UiFrameState state = frameState(true);
		final UnitDetailsModel active = state.active;
		if ((state.activeUnit == 0) || (active.unitHandle != state.activeUnit)
				|| (state.activeUnit != this.ui.selectedUnit.getSimulationUnit().getHandleId())) {
			return;
		}
		showCommandCard(state.commandCard, active);
		showBuffs(active);
	}

	/** The buff bar and the timed life bar of the active unit. */
	void showBuffs(final UnitDetailsModel active) {
		if (!active.building) {
			this.ui.infoPanel.showBuffStatus();
			for (int i = 0; (i < active.buffCount) && (this.ui.currentBuffBarIconIndex < this.ui.buffBarIcons.length);
					i++) {
				this.ui.buffBarIcons[this.ui.currentBuffBarIconIndex++].set(icon(active.buffIconPaths[i]),
						active.buffTips[i], active.buffUberTips[i], active.buffPositive[i], active.buffLeveled[i],
						active.buffLevels[i]);
			}
		}
		if (active.timedLifeLabel != null) {
			this.ui.infoPanel.timedLifeBar(0, active.timedLifeLabel, active.timedLifeRemaining, active.timedLifeMax);
		}
	}

	/** The menu the Cancel button of an open submenu goes back to: the one it was opened from, or the main card. */
	private int getExitMenuOrderId() {
		return this.ui.subMenuOrderIdStack.size() > 1
				? this.ui.subMenuOrderIdStack.get(this.ui.subMenuOrderIdStack.size() - 2)
				: 0;
	}

	/** Escape in an open submenu does what its Cancel button does, whatever key that button was given. */
	boolean leaveSubMenu() {
		if (getSubMenuOrderId() == 0) {
			return false;
		}
		openMenu(getExitMenuOrderId());
		return true;
	}

	int getSubMenuOrderId() {
		return this.ui.subMenuOrderIdStack.isEmpty() ? 0
				: this.ui.subMenuOrderIdStack.get(this.ui.subMenuOrderIdStack.size() - 1);
	}

	void useActiveCommandOnUnit(final boolean shiftDown, final RenderWidget rayPickUnit) {
		if (this.ui.input.isWaitingCommandLost()) {
			return;
		}
		if (this.ui.draggingItem != null) {
			this.ui.unitOrderListener.issueDropItemAtTargetOrder(
					this.ui.activeCommandUnit.getSimulationUnit().getHandleId(), this.ui.activeCommand.getHandleId(),
					this.ui.activeCommandOrderId, this.ui.draggingItem.getHandleId(),
					rayPickUnit.getSimulationWidget().getHandleId(), shiftDown);
			setDraggingItem(null);
		}
		else {
			giveTargetOrder(shiftDown, rayPickUnit.getSimulationWidget());
		}
		this.ui.war3MapViewer.showTargetFeedback(rayPickUnit);
		final UnitSound yesSound = this.ui.activeCommand instanceof CAbilityAttack ? this.ui.getSelectedUnit()
				.soundset.yesAttack : this.ui.getSelectedUnit().soundset.yes;
		if (yesSound.playUnitResponse(this.ui.war3MapViewer.worldScene.audioContext, this.ui.getSelectedUnit())) {
			this.ui.infoPanel.portraitTalk(yesSound);
		}
		this.ui.selectedSoundCount = 0;
		if (this.ui.activeCommand instanceof CAbilityRally) {
			this.ui.war3MapViewer.getUiSounds().getSound("RallyPointPlace").play(this.ui.uiScene.audioContext, 0, 0, 0);
		}
		if (!shiftDown) {
			this.ui.subMenuOrderIdStack.clear();
			this.ui.activeCommandUnit = null;
			this.ui.activeCommand = null;
			this.ui.activeCommandOrderId = -1;
			clearAndRepopulateCommandCard();
		}
	}

	private void giveTargetOrder(final boolean shiftDown, final CWidget target) {
		final CUnit unit = this.ui.activeCommandUnit.getSimulationUnit();
		final int orderId = this.ui.activeCommandOrderId;
		if (!isGroupCommand(this.ui.activeCommand)) {
			this.ui.unitOrderListener.issueTargetOrder(unit.getHandleId(), this.ui.activeCommand.getHandleId(), orderId,
					target.getHandleId(), shiftDown);
			return;
		}
		final OrderTakers takers = new OrderTakers(this.ui.war3MapViewer.simulation, this.ui.localPlayer.getId(),
				orderId, unit, this.ui.activeCommand, target, new AbilityPointTarget(target.getX(), target.getY()),
				false);
		for (final OrderTakers.Taker taker : takers.choose(this.ui.input.commandedUnits())) {
			if (taker.widget != null) {
				this.ui.unitOrderListener.issueTargetOrder(taker.unit.getHandleId(), taker.ability.getHandleId(),
						orderId, taker.widget.getHandleId(), shiftDown);
			}
			else {
				this.ui.unitOrderListener.issuePointOrder(taker.unit.getHandleId(), taker.ability.getHandleId(),
						orderId, taker.x, taker.y, shiftDown);
			}
		}
	}

	public boolean isOverInventorySlot(final int screenX, final int screenY) {
		return isInventoryIcon(frameAt(screenX, screenY));
	}

	private UIFrame frameAt(final int screenX, final int screenY) {
		MeleeUI.screenCoordsVector.set(screenX, screenY);
		this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector);
		return this.ui.rootFrame.getFrameChildUnderMouse(MeleeUI.screenCoordsVector.x, MeleeUI.screenCoordsVector.y);
	}

	boolean isInventoryIcon(final UIFrame frame) {
		return contains(this.ui.inventoryIcons, frame);
	}

	boolean isCommandCardIcon(final UIFrame frame) {
		return contains(this.ui.commandCard, frame);
	}

	/** Whether the card shows another button now where this one was pressed: the press was not meant for it. */
	boolean isAnotherCommand(final UIFrame frame) {
		return isCommandCardIcon(frame) && !((CommandCardIcon) frame).isPressedCommand();
	}

	private static boolean contains(final CommandCardIcon[][] icons, final UIFrame frame) {
		for (final CommandCardIcon[] row : icons) {
			for (final CommandCardIcon icon : row) {
				if ((icon != null) && (icon == frame)) {
					return true;
				}
			}
		}
		return false;
	}

	/** @return the inventory slot under the point that can hold an item, or -1 */
	public int inventorySlotAt(final int screenX, final int screenY) {
		final UIFrame frame = frameAt(screenX, screenY);
		final UnitDetailsModel inventory = inventoryOfSelected();
		if ((frame == null) || (inventory == null)) {
			return -1;
		}
		int index = 0;
		for (int i = 0; i < MeleeUI.INVENTORY_HEIGHT; i++) {
			for (int j = 0; j < this.ui.inventoryWidth; j++) {
				if (this.ui.inventoryIcons[i][j] == frame) {
					return index < inventory.inventoryCapacity ? index : -1;
				}
				index++;
			}
		}
		return -1;
	}

	/** Puts a carried item back where it was, giving no order. */
	public void cancelCarriedItem() {
		if (this.ui.draggingItem == null) {
			return;
		}
		this.ui.activeCommandUnit = null;
		this.ui.activeCommand = null;
		this.ui.activeCommandOrderId = -1;
		setDraggingItem(null);
		clearAndRepopulateCommandCard();
	}

	public boolean isOverAutocastButton(final int screenX, final int screenY) {
		final UIFrame frame = frameAt(screenX, screenY);
		// Inventory slots keep their slot number where command buttons keep the autocast order, for item moves.
		return (frame instanceof CommandCardIcon) && ((CommandCardIcon) frame).isAutoCastCapable()
				&& !isInventoryIcon(frame);
	}

	public boolean hasActiveCommand() {
		return this.ui.activeCommand != null;
	}

	/** The see-through of a building ghost, as the game data gives it to the ghosts of ordered buildings. */
	static float placementGhostAlpha(final War3MapViewer viewer) {
		final Element placement = viewer.miscData == null ? null : viewer.miscData.get("Placement");
		final int alpha = (placement != null) && placement.hasField("PaidStructureColor")
				? placement.getFieldValue("PaidStructureColor", 0)
				: DEFAULT_GHOST_ALPHA;
		return Math.max(0, Math.min(255, alpha)) / 255f;
	}

	public boolean isPlacingBuilding() {
		return (this.ui.activeCommand != null) && (this.ui.cursorModelInstance != null);
	}

	/** Uses the item in the numbered slot of the selected unit, as a click on it does. */
	void useItem(final int slot) {
		this.itemCommandCardCommandListener.onClick(0,
				OrderIds.itemUseFirst(this.ui.war3MapViewer.getGameData().isUseNineItemInventory()) + slot, false);
	}

	private class ItemCommandCardCommandListener implements CommandCardCommandListener {
		@Override
		public void onClick(final int abilityHandleId, final int orderId, final boolean rightClick) {
			if (MeleeUICommands.this.ui.war3MapViewer.isReplayPlayback()) {
				// An item would wait for a target that no order of the viewer can give it.
				return;
			}
			final RenderUnit selectedUnit2 = MeleeUICommands.this.ui.selectedUnit;
			final CUnit simulationUnit = selectedUnit2.getSimulationUnit();
			final CAbilityInventory inventoryData = simulationUnit.getInventoryData();
			if (inventoryData == null) {
				return;
			}
			if (rightClick) {
				final int slot = orderId - 1;
				final CItem itemInSlot = inventoryData.getItemInSlot(slot);
				if (MeleeUICommands.this.ui.draggingItem != null) {
					final CUnit activeCmdSimUnit = MeleeUICommands.this.ui.activeCommandUnit.getSimulationUnit();
					MeleeUICommands.this.ui.unitOrderListener.issueTargetOrder(activeCmdSimUnit.getHandleId(),
							activeCmdSimUnit.getInventoryData().getHandleId(), OrderIds.itemDragFirst(MeleeUICommands.this.ui.war3MapViewer.getGameData().isUseNineItemInventory()) + slot,
							MeleeUICommands.this.ui.draggingItem.getHandleId(), false);
					setDraggingItem(null);
					MeleeUICommands.this.ui.activeCommand = null;
					MeleeUICommands.this.ui.activeCommandUnit = null;
				}
				else {
					if (itemInSlot != null) {
						setDraggingItem(itemInSlot);
						MeleeUICommands.this.ui.activeCommand = inventoryData;
						MeleeUICommands.this.ui.activeCommandUnit = selectedUnit2;
						MeleeUICommands.this.ui.activeCommandOrderId = OrderIds.dropitem;
					}
				}
			}
			else if (orderId != 0) {
				// An item with nothing to use has no order, and a click on it starts no aiming.
				final CSimulation game = MeleeUICommands.this.ui.war3MapViewer.simulation;
				final ExternStringMsgAbilityActivationReceiver receiver = ExternStringMsgAbilityActivationReceiver.INSTANCE;
				receiver.reset();
				inventoryData.checkCanUse(game, simulationUnit, MeleeUICommands.this.ui.localPlayer.getId(), orderId,
						false, receiver);
				if (receiver.isUseOk()) {
					final BooleanAbilityTargetCheckReceiver<Void> targetReceiver = BooleanAbilityTargetCheckReceiver
							.getInstance();
					targetReceiver.reset();
					inventoryData.checkCanTargetNoTarget(game, simulationUnit,
							MeleeUICommands.this.ui.localPlayer.getId(), orderId, false, targetReceiver);
					if (targetReceiver.isTargetable()) {
						MeleeUICommands.this.ui.unitOrderListener.issueImmediateOrder(simulationUnit.getHandleId(),
								inventoryData.getHandleId(), orderId, MeleeUIInput.isShiftDown());
						// Measured: using a spell book from the inventory opens the menu with its spells.
						final CAbilityItemSpellBook book = inventoryData.getSpellBookForOrder(game, orderId);
						if (book != null) {
							openMenu(book.getBaseOrderId());
						}
					}
					else if (isSelfCastRepeat(selectedUnit2, inventoryData, orderId)) {
						// A second click on the item whose command waits for its target casts it on the carrier.
						useActiveCommandOnUnit(MeleeUIInput.isShiftDown(), selectedUnit2);
					}
					else {
						MeleeUICommands.this.ui.activeCommand = inventoryData;
						MeleeUICommands.this.ui.activeCommandOrderId = orderId;
						MeleeUICommands.this.ui.activeCommandUnit = selectedUnit2;
						clearAndRepopulateCommandCard();
					}
				}
				else {
					final String externStringKey = receiver.getExternStringKey();
					if ((externStringKey != null) && !externStringKey.isEmpty()) {
						MeleeUICommands.this.ui.messages.showInterfaceError(simulationUnit.getPlayerIndex(),
								externStringKey);
					}
				}
			}
		}

		@Override
		public void openMenu(final int orderId) {
			MeleeUICommands.this.openMenu(orderId);
		}

	}
}
