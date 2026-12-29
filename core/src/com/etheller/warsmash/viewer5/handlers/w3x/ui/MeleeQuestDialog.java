package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CDefeatCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestLog;

/**
 * The Quests dialog (F9) of the original game, built from QuestDialog.fdf: the main and optional quests the map
 * script made, each a button with its icon, and for the chosen quest its requirements, the map's defeat conditions
 * and the quest's description. Placement and order as measured in the original game (1.29).
 */
public class MeleeQuestDialog {
	private static final float DIALOG_TOP = -0.03f;
	private static final int LIST_ROWS = 3;
	private static final float LIST_ITEM_WIDTH = 0.2f;
	private static final float LIST_ITEM_HEIGHT = 0.035f;
	private static final float LIST_ICON_SIZE = 0.035f;
	private static final float LIST_ITEM_FRAME_HEIGHT = 0.033f;
	private static final float BUTTON_INSET = 0.003f;
	private static final float LIST_TEXT_RIGHT = 0.004f;
	// Measured places of the texts; this engine does not apply FDF FontJustificationOffset.
	private static final float LIST_TITLE_LEFT = 0.007f;
	private static final float LIST_TITLE_RAISE = 0.002f;
	private static final float LIST_STATUS_LEFT = 0.008f;
	private static final float LIST_STATUS_BOTTOM = 0.005f;
	private static final float REQUIREMENT_LEFT = 0.012f;
	private static final float REQUIREMENT_RIGHT = 0.002f;
	private static final int REQUIREMENT_ROWS = 4;
	private static final float REQUIREMENT_LINE_HEIGHT = 0.013f;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final CQuestLog questLog;
	private final SimpleFrame container;
	private final UIFrame dialog;
	private final QuestList mainList;
	private final QuestList optionalList;
	private final StringFrame detailsTitle;
	private final UIFrame requirementsContainer;
	private final ScrollBarFrame requirementsScrollBar;
	private final List<StringFrame> requirementLines = new ArrayList<>();
	private final List<Requirement> requirements = new ArrayList<>();
	private int firstRequirement;
	private int hiddenRequirements;
	/** The quest whose texts are on the page, which stay scrolled as they are while the script changes the log. */
	private CQuest shown;
	private final TextAreaFrame display;
	private final Texture undiscoveredIcon;
	private CQuest selected;
	/** Set by the script's thread, read by the interface's. */
	private volatile boolean changed;
	private volatile boolean hasQuests;
	/** Until the dialog was opened once, the text its opening shows is broken into lines ahead. */
	private boolean opened;
	private final Consumer<Runnable> simulationHold;
	/** Runs the action when no step runs and says whether it did; for the look ahead, which can wait. */
	private Predicate<Runnable> idleHold = action -> {
		action.run();
		return true;
	};

	/**
	 * @param simulationHold runs the action while the simulation makes no step: the quest log is changed by its thread
	 */
	public MeleeQuestDialog(final GameUI rootFrame, final Viewport uiViewport, final CQuestLog questLog,
			final Consumer<Runnable> simulationHold) {
		this.simulationHold = simulationHold;
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.questLog = questLog;
		this.container = (SimpleFrame) rootFrame.createSimpleFrame("SmashQuestDialog", rootFrame, 0);
		this.container.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, GameUI.convertY(uiViewport, DIALOG_TOP)));
		this.dialog = rootFrame.createFrame("QuestDialog", this.container, 0, 0);
		this.dialog.addSetPoint(new SetPoint(FramePoint.CENTER, this.container, FramePoint.CENTER, 0, 0));
		this.container.add(this.dialog);
		this.container.setWidth(this.dialog.getAssignedWidth());
		this.container.setHeight(this.dialog.getAssignedHeight());

		rootFrame.setText((StringFrame) rootFrame.getFrameByName("QuestTitleValue", 0), "");
		rootFrame.setDecoratedText((StringFrame) rootFrame.getFrameByName("QuestSubtitleValue", 0), "QUESTS");
		this.mainList = new QuestList(rootFrame.getFrameByName("QuestMainContainer", 0), "QuestMainListScrollBar");
		this.optionalList = new QuestList(rootFrame.getFrameByName("QuestOptionalContainer", 0),
				"QuestOptionalListScrollBar");
		this.detailsTitle = (StringFrame) rootFrame.getFrameByName("QuestDetailsTitle", 0);
		this.requirementsContainer = rootFrame.getFrameByName("QuestItemListContainer", 0);
		this.display = (TextAreaFrame) rootFrame.getFrameByName("QuestDisplay", 0);
		// The FDF pins the text area's lower corner to the backdrop it is inside, which is not named yet while its
		// children are made.
		this.display.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT,
				rootFrame.getFrameByName("QuestDisplayBackdrop", 0), FramePoint.BOTTOMRIGHT,
				GameUI.convertX(uiViewport, -0.01f), GameUI.convertY(uiViewport, 0.02f)));
		this.requirementsScrollBar = (ScrollBarFrame) rootFrame.createFrame("QuestItemListScrollBar", this.container,
				0, 0);
		this.container.add(this.requirementsScrollBar);
		this.requirementsScrollBar.setChangeListener((gameUI, viewport, newValue) -> {
			final int hidden = Math.max(0, this.requirements.size() - REQUIREMENT_ROWS);
			this.firstRequirement = Math.round(((100 - newValue) / 100f) * hidden);
			showRequirementLines();
		});
		for (int i = 0; i < REQUIREMENT_ROWS; i++) {
			this.requirementLines.add(createRequirementLine(i));
		}
		this.undiscoveredIcon = rootFrame.loadTexture(rootFrame.getSkinField("UndiscoveredQuestIcon"));
		final GlueTextButtonFrame acceptButton = (GlueTextButtonFrame) rootFrame.getFrameByName("QuestAcceptButton",
				0);
		acceptButton.setOnClick(() -> setVisible(false));
		questLog.setChangeListener(() -> {
			this.changed = true;
			this.hasQuests = listsAny();
		});
		this.hasQuests = listsAny();
		this.container.setVisible(false);
	}

	private StringFrame createRequirementLine(final int row) {
		final UIFrame line = this.rootFrame.createFrame("QuestItemListItem", this.container, 0, 0);
		this.container.add(line);
		line.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.requirementsContainer, FramePoint.TOPLEFT, 0,
				GameUI.convertY(this.uiViewport, -row * REQUIREMENT_LINE_HEIGHT)));
		line.setWidth(this.requirementsContainer.getAssignedWidth());
		final StringFrame text = (StringFrame) this.rootFrame.getFrameByName("QuestItemListItemTitle", 0);
		text.addSetPoint(new SetPoint(FramePoint.LEFT, line, FramePoint.LEFT,
				GameUI.convertX(this.uiViewport, REQUIREMENT_LEFT), 0));
		text.addSetPoint(new SetPoint(FramePoint.RIGHT, line, FramePoint.RIGHT,
				GameUI.convertX(this.uiViewport, -REQUIREMENT_RIGHT), 0));
		return text;
	}

	/** How the quests are read while the dialog is closed: between two steps only, saying whether the action ran. */
	public void setIdleHold(final Predicate<Runnable> hold) {
		this.idleHold = hold;
	}

	public UIFrame getFrame() {
		return this.container;
	}

	public boolean isVisible() {
		return this.container.isVisible();
	}

	public boolean contains(final float uiX, final float uiY) {
		return isVisible() && ((AbstractRenderableFrame) this.dialog).getRenderBounds().contains(uiX, uiY);
	}

	/**
	 * Turns the list under the point by rows; positive shows later ones.
	 *
	 * @return false when there is none or it is shown whole
	 */
	boolean scroll(final float uiX, final float uiY, final int rows) {
		if (!contains(uiX, uiY)) {
			return false;
		}
		if (this.mainList.scroll(uiX, uiY, rows) || this.optionalList.scroll(uiX, uiY, rows)) {
			return true;
		}
		final int hidden = this.requirements.size() - REQUIREMENT_ROWS;
		if ((hidden <= 0) || !isOver(this.requirementsContainer, this.requirementsScrollBar, uiX, uiY)) {
			return false;
		}
		this.firstRequirement = Math.max(0, Math.min(hidden, this.firstRequirement + rows));
		this.requirementsScrollBar.setRange(100, 100 - Math.round((this.firstRequirement * 100f) / hidden));
		this.requirementsScrollBar.positionBounds(this.rootFrame, this.uiViewport);
		showRequirementLines();
		return true;
	}

	private static boolean isOver(final UIFrame list, final ScrollBarFrame scrollBar, final float uiX, final float uiY) {
		return ((AbstractRenderableFrame) list).getRenderBounds().contains(uiX, uiY)
				|| scrollBar.getRenderBounds().contains(uiX, uiY);
	}

	/** Lays the dialog out behind the loading screen, so that its first opening only has to show the quests. */
	void prepare() {
		final CQuest chosen = this.selected;
		refresh();
		this.selected = chosen;
		this.shown = null;
	}

	/** The quest the player last looked at, which the next opening shows; null for the first. */
	CQuest getSelected() {
		return this.questLog.getQuests().contains(this.selected) ? this.selected : null;
	}

	void setSelected(final CQuest quest) {
		this.selected = quest;
		// A loaded game brings its quests without telling of them.
		this.hasQuests = listsAny();
	}

	public void setVisible(final boolean visible) {
		this.container.setVisible(visible);
		if (visible) {
			this.opened = true;
			this.shown = null;
			refresh();
		}
	}

	/**
	 * Shows what the script changed while the dialog is open.
	 */
	public void update() {
		if (isVisible()) {
			if (this.changed) {
				refresh();
			}
			this.mainList.showReadyIcon();
			this.optionalList.showReadyIcon();
		}
		else if (this.changed && !this.opened) {
			final String[] text = new String[1];
			if (this.idleHold.test(() -> {
				this.changed = false;
				text[0] = description(firstOf(listed(true), listed(false)));
			})) {
				this.display.prepareText(text[0], this.rootFrame);
			}
		}
	}

	public void forceUpdate() {
		this.changed = true;
		update();
	}

	private void refresh() {
		this.simulationHold.accept(this::refreshHeld);
	}

	private void refreshHeld() {
		this.changed = false;
		final List<CQuest> main = listed(true);
		final List<CQuest> optional = listed(false);
		if ((this.selected == null) || !(main.contains(this.selected) || optional.contains(this.selected))) {
			this.selected = firstOf(main, optional);
		}
		this.mainList.show(main);
		this.optionalList.show(optional);
		showTitle();
		this.container.positionBounds(this.rootFrame, this.uiViewport);
		showRequirements();
		this.mainList.positionItems();
		this.optionalList.positionItems();
		showDescription();
		this.shown = this.selected;
	}

	/** The quests of one of the two lists, in the order they are shown. */
	private List<CQuest> listed(final boolean required) {
		final List<CQuest> quests = new ArrayList<>();
		// Measured: open quests first, then failed, then completed, each in the order the script made them.
		for (int pass = 0; pass < 3; pass++) {
			for (final CQuest quest : this.questLog.getQuests()) {
				if (quest.isEnabled() && (quest.isRequired() == required) && (listPass(quest) == pass)) {
					quests.add(quest);
				}
			}
		}
		return quests;
	}

	private boolean listsAny() {
		for (final CQuest quest : this.questLog.getQuests()) {
			if (quest.isEnabled()) {
				return true;
			}
		}
		return false;
	}

	/** Whether the lists have a quest. */
	public boolean hasQuests() {
		return this.hasQuests;
	}

	/** The quest shown until the player picks one, or null. */
	private static CQuest firstOf(final List<CQuest> main, final List<CQuest> optional) {
		return !main.isEmpty() ? main.get(0) : (!optional.isEmpty() ? optional.get(0) : null);
	}

	private static int listPass(final CQuest quest) {
		if (quest.isCompleted()) {
			return 2;
		}
		return quest.isFailed() ? 1 : 0;
	}

	private void showTitle() {
		final CQuest quest = this.selected;
		if (quest == null) {
			this.rootFrame.setText(this.detailsTitle, "");
		}
		else if (quest.isDiscovered()) {
			// The title stands over the requirements and is as wide as they are.
			FrameTextFit.line(this.rootFrame, this.detailsTitle, quest.getTitle(),
					this.requirementsContainer.getAssignedWidth());
		}
		else {
			FrameTextFit.line(this.rootFrame, this.detailsTitle,
					this.rootFrame.getTemplates().getDecoratedString("UNDISCOVERED_QUEST"),
					this.requirementsContainer.getAssignedWidth());
		}
	}

	private void showRequirements() {
		final CQuest quest = this.selected;
		this.requirements.clear();
		if ((quest != null) && quest.isDiscovered()) {
			final String completed = this.rootFrame.getTemplates().getDecoratedString("QUESTCOMPLETED");
			for (final CQuestItem item : quest.getItems()) {
				if (item.isCompleted()) {
					addRequirement("- " + item.getDescription() + " ( " + completed + " )", true);
				}
				else {
					addRequirement("- " + item.getDescription(), false);
				}
			}
			for (final CDefeatCondition condition : this.questLog.getDefeatConditions()) {
				addRequirement("- " + condition.getDescription(), false);
			}
		}
		final int hidden = Math.max(0, this.requirements.size() - REQUIREMENT_ROWS);
		if (quest != this.shown) {
			this.firstRequirement = 0;
		}
		this.firstRequirement = Math.min(this.firstRequirement, hidden);
		this.requirementsScrollBar.setVisible(hidden > 0);
		if ((hidden > 0) && ((quest != this.shown) || (hidden != this.hiddenRequirements))) {
			this.requirementsScrollBar.setValue(this.rootFrame, this.uiViewport,
					100 - Math.round((this.firstRequirement * 100f) / hidden));
		}
		this.hiddenRequirements = hidden;
		showRequirementLines();
	}

	/** A requirement takes as many rows as its text needs in the width of the list. */
	private void addRequirement(final String text, final boolean completed) {
		final BitmapFont font = this.requirementLines.get(0).getFrameFont();
		final GlyphLayout glyphLayout = this.rootFrame.getGlyphLayout();
		final float width = this.requirementsContainer.getFramePointX(FramePoint.RIGHT)
				- this.requirementsContainer.getFramePointX(FramePoint.LEFT)
				- GameUI.convertX(this.uiViewport, REQUIREMENT_LEFT + REQUIREMENT_RIGHT);
		for (final String row : TextAreaFrame.wrap(text, width, shown -> {
			glyphLayout.setText(font, shown);
			return glyphLayout.width;
		})) {
			this.requirements.add(new Requirement(row, completed));
		}
	}

	private void showRequirementLines() {
		for (int row = 0; row < REQUIREMENT_ROWS; row++) {
			final StringFrame line = this.requirementLines.get(row);
			final int index = this.firstRequirement + row;
			if (index < this.requirements.size()) {
				final Requirement requirement = this.requirements.get(index);
				this.rootFrame.setText(line, requirement.text);
				line.setColor(requirement.completed ? line.getFontDisabledColor() : line.getFontOriginalColor());
			}
			else {
				this.rootFrame.setText(line, "");
			}
			line.positionBounds(this.rootFrame, this.uiViewport);
		}
	}

	private void showDescription() {
		final CQuest quest = this.selected;
		final String text = description(quest);
		final ScrollBarFrame scrollBar = this.display.getScrollBarFrame();
		if ((scrollBar != null) && ((quest != this.shown) || !text.equals(this.display.getText()))) {
			scrollBar.setValue(this.rootFrame, this.uiViewport, 100);
		}
		this.display.setText(text, this.rootFrame, this.uiViewport);
	}

	private String description(final CQuest quest) {
		if (quest == null) {
			return "";
		}
		return quest.isDiscovered() ? quest.getDescription()
				: this.rootFrame.getTemplates().getDecoratedString("QUESTNOTDISCOVERED");
	}

	private void select(final CQuest quest) {
		this.selected = quest;
		refresh();
	}

	private static final class Requirement {
		private final String text;
		private final boolean completed;

		private Requirement(final String text, final boolean completed) {
			this.text = text;
			this.completed = completed;
		}
	}

	private final class QuestList {
		private final UIFrame listContainer;
		private final ScrollBarFrame scrollBar;
		private final List<ListItem> items = new ArrayList<>();
		private List<CQuest> quests = new ArrayList<>();
		private int firstRow;
		private int hiddenRows;

		private QuestList(final UIFrame listContainer, final String scrollBarName) {
			this.listContainer = listContainer;
			this.scrollBar = (ScrollBarFrame) MeleeQuestDialog.this.rootFrame.createFrame(scrollBarName,
					MeleeQuestDialog.this.container, 0, 0);
			MeleeQuestDialog.this.container.add(this.scrollBar);
			// One for each row on the screen: a frame for each quest of a long log took longer than a frame may.
			for (int row = 0; row < LIST_ROWS; row++) {
				this.items.add(new ListItem());
			}
			this.scrollBar.setChangeListener((gameUI, uiViewport, newValue) -> {
				final int hiddenRows = Math.max(0, this.quests.size() - LIST_ROWS);
				final int firstRow = Math.round(((100 - newValue) / 100f) * hiddenRows);
				if (firstRow != this.firstRow) {
					this.firstRow = firstRow;
					showItems();
					positionItems();
				}
			});
		}

		private void show(final List<CQuest> quests) {
			this.quests = quests;
			final int hidden = Math.max(0, quests.size() - LIST_ROWS);
			this.firstRow = Math.min(this.firstRow, hidden);
			this.scrollBar.setVisible(hidden > 0);
			if ((hidden > 0) && (hidden != this.hiddenRows)) {
				// The list stays where it is; the bar, which starts in its middle, goes to the place of the list.
				this.scrollBar.setRange(100, 100 - Math.round((this.firstRow * 100f) / hidden));
			}
			this.hiddenRows = hidden;
			showItems();
		}

		private boolean scroll(final float uiX, final float uiY, final int rows) {
			final int hidden = this.quests.size() - LIST_ROWS;
			if ((hidden <= 0) || !isOver(this.listContainer, this.scrollBar, uiX, uiY)) {
				return false;
			}
			this.firstRow = Math.max(0, Math.min(hidden, this.firstRow + rows));
			this.scrollBar.setRange(100, 100 - Math.round((this.firstRow * 100f) / hidden));
			showItems();
			positionItems();
			return true;
		}

		private void showItems() {
			for (int row = 0; row < LIST_ROWS; row++) {
				final int index = this.firstRow + row;
				this.items.get(row).show(index < this.quests.size() ? this.quests.get(index) : null);
			}
		}

		/** One a frame, as each has to be uploaded. */
		private void showReadyIcon() {
			for (final ListItem item : this.items) {
				if (item.showReadyIcon()) {
					return;
				}
			}
		}

		private void positionItems() {
			final GameUI rootFrame = MeleeQuestDialog.this.rootFrame;
			final Viewport viewport = MeleeQuestDialog.this.uiViewport;
			this.scrollBar.positionBounds(rootFrame, viewport);
			for (int row = 0; row < LIST_ROWS; row++) {
				final ListItem item = this.items.get(row);
				final boolean onList = item.quest != null;
				item.frame.setVisible(onList);
				item.selectedHighlight.setVisible(onList && (item.quest == MeleeQuestDialog.this.selected));
				if (onList) {
					item.frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.listContainer, FramePoint.TOPLEFT, 0,
							GameUI.convertY(viewport, -row * LIST_ITEM_HEIGHT)));
					item.frame.positionBounds(rootFrame, viewport);
					item.selectedHighlight.positionBounds(rootFrame, viewport);
				}
			}
		}
	}

	private final class ListItem {
		private final UIFrame frame;
		private final BackdropFrame icon;
		private final GlueButtonFrame button;
		private final UIFrame normalBackdrop;
		private final UIFrame completedBackdrop;
		private final UIFrame failedBackdrop;
		private final UIFrame selectedHighlight;
		private final StringFrame status;
		private final StringFrame title;
		private CQuest quest;
		/** The icon still being decoded, or null. */
		private String awaitedIcon;

		private ListItem() {
			final GameUI rootFrame = MeleeQuestDialog.this.rootFrame;
			final Viewport viewport = MeleeQuestDialog.this.uiViewport;
			this.frame = rootFrame.createFrame("QuestListItem", MeleeQuestDialog.this.container, 0, 0);
			this.frame.setWidth(GameUI.convertX(viewport, LIST_ITEM_WIDTH));
			MeleeQuestDialog.this.container.add(this.frame);
			this.icon = (BackdropFrame) rootFrame.getFrameByName("QuestListItemIconContainer", 0);
			this.button = (GlueButtonFrame) rootFrame.getFrameByName("QuestListItemButton", 0);
			this.status = (StringFrame) rootFrame.getFrameByName("QuestListItemComplete", 0);
			this.title = (StringFrame) rootFrame.getFrameByName("QuestListItemTitle", 0);
			// The FDF pins these to the list item itself, which is not named yet while its children are made.
			this.icon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.frame, FramePoint.TOPLEFT, 0, 0));
			this.button.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.icon, FramePoint.TOPRIGHT,
					GameUI.convertX(viewport, -BUTTON_INSET), 0));
			// Sized here too: an explicit size from the template wins over the second anchor in this engine.
			this.button.setWidth(GameUI.convertX(viewport, LIST_ITEM_WIDTH - LIST_ICON_SIZE));
			this.button.setHeight(GameUI.convertY(viewport, LIST_ITEM_FRAME_HEIGHT));
			this.title.addSetPoint(new SetPoint(FramePoint.LEFT, this.button, FramePoint.LEFT,
					GameUI.convertX(viewport, LIST_TITLE_LEFT), GameUI.convertY(viewport, LIST_TITLE_RAISE)));
			// The offsets the FDF gives put the text over the title in this engine; these match a 1.29 picture.
			this.status.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.button, FramePoint.BOTTOMLEFT,
					GameUI.convertX(viewport, LIST_STATUS_LEFT), GameUI.convertY(viewport, LIST_STATUS_BOTTOM)));
			this.normalBackdrop = backdrop("QuestButtonBackdropTemplate");
			this.completedBackdrop = backdrop("QuestButtonPushedBackdropTemplate");
			this.failedBackdrop = backdrop("QuestButtonDisabledPushedBackdropTemplate");
			this.selectedHighlight = rootFrame.createFrame("QuestButtonMouseOverHighlightTemplate", this.button, 0,
					0);
			this.selectedHighlight.setSetAllPoints(true);
			MeleeQuestDialog.this.container.add(this.selectedHighlight);
			this.button.setOnClick(() -> {
				if (this.quest != null) {
					select(this.quest);
				}
			});
		}

		private UIFrame backdrop(final String template) {
			final UIFrame backdrop = MeleeQuestDialog.this.rootFrame.createFrame(template, this.button, 0, 0);
			backdrop.setSetAllPoints(true);
			return backdrop;
		}

		private void show(final CQuest quest) {
			this.quest = quest;
			this.awaitedIcon = null;
			if (quest == null) {
				this.frame.setVisible(false);
				this.selectedHighlight.setVisible(false);
				return;
			}
			final GameUI rootFrame = MeleeQuestDialog.this.rootFrame;
			if (quest.isDiscovered()) {
				setLine(this.title, quest.getTitle(), LIST_TITLE_LEFT);
				showIcon(quest.getIconPath());
			}
			else {
				setLine(this.title, rootFrame.getTemplates().getDecoratedString("UNDISCOVERED_QUEST"), LIST_TITLE_LEFT);
				this.icon.setBackground(MeleeQuestDialog.this.undiscoveredIcon);
			}
			UIFrame backdrop = this.normalBackdrop;
			String status = "";
			if (quest.isCompleted()) {
				backdrop = this.completedBackdrop;
				status = "QUESTCOMPLETED";
			}
			else if (quest.isFailed()) {
				backdrop = this.failedBackdrop;
				status = "QUESTFAILED";
			}
			this.button.setControlBackdrop(backdrop);
			this.button.setControlPushedBackdrop(backdrop);
			setLine(this.status, rootFrame.getTemplates().getDecoratedString(status), LIST_STATUS_LEFT);
		}

		private void setLine(final StringFrame frame, final String text, final float left) {
			FrameTextFit.line(MeleeQuestDialog.this.rootFrame, frame, text,
					GameUI.convertX(MeleeQuestDialog.this.uiViewport,
							LIST_ITEM_WIDTH - LIST_ICON_SIZE - left - LIST_TEXT_RIGHT));
		}

		private void showIcon(final String path) {
			final GameUI rootFrame = MeleeQuestDialog.this.rootFrame;
			if (!path.isEmpty() && rootFrame.prefetchTexture(path)) {
				this.awaitedIcon = path;
				this.icon.setBackground(null);
			}
			else {
				this.icon.setBackground(path.isEmpty() ? null : rootFrame.loadTexture(path));
			}
		}

		private boolean showReadyIcon() {
			final GameUI rootFrame = MeleeQuestDialog.this.rootFrame;
			if ((this.awaitedIcon == null) || rootFrame.isTexturePrefetching(this.awaitedIcon)) {
				return false;
			}
			this.icon.setBackground(rootFrame.loadTexture(this.awaitedIcon));
			this.awaitedIcon = null;
			return true;
		}
	}
}
