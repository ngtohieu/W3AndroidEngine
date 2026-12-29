package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.interpreter.ast.util.EventLists;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.FrameTextFit;

public class CScriptDialog extends AllocatedHandle {
	private static final float LOST_TITLE_HEIGHT = 0.0001f;
	private final GlobalScope globalScope;
	private SimpleFrame scriptDialogFrame;
	private StringFrame scriptDialogTextFrame;
	private UIFrame lastAddedComponent;
	private final List<Trigger> eventTriggers = new ArrayList<>();
	private final List<CScriptDialogButton> buttons = new ArrayList<>();
	private String title;
	private boolean visible;
	private int shownOrder;
	private int shownTick;
	/**
	 * A dialog shown in the place of another one, and the one it took the place of, have no title on the screen until
	 * a script sets their message again.
	 */
	private boolean titleLost;
	/** Whether the title has been on the screen since the message was last set. */
	private boolean titleApplied;

	/** The buttons' height and the gaps above them, in the interface's 0.8 x 0.6 units. */
	public static final float BUTTON_HEIGHT = 0.034f;
	public static final float BUTTON_GAP = 0.003f;
	public static final float FIRST_BUTTON_GAP = 0.011f;
	/** The room above and below the content, and what the first button of a box without a title has above it. */
	private static final float MARGIN = 0.030f;
	private static final float UNTITLED_BUTTON_TOP = 0.027f;
	/** A box is this high at least, a higher one a whole number of tiles of its backdrop. */
	private static final float MIN_HEIGHT = 0.096f;
	private static final float TILE = 0.048f;
	/** How far above the middle of the screen the middle of the box is. */
	public static final float CENTER_LIFT = 0.056f;
	private static final float SCREEN_HEIGHT = 0.6f;

	public CScriptDialog(final GlobalScope globalScope, final SimpleFrame scriptDialogFrame,
			final StringFrame scriptDialogTextFrame) {
		this.globalScope = globalScope;
		this.scriptDialogFrame = scriptDialogFrame;
		this.scriptDialogTextFrame = scriptDialogTextFrame;
		this.lastAddedComponent = scriptDialogTextFrame;
	}

	public SimpleFrame getScriptDialogFrame() {
		return this.scriptDialogFrame;
	}

	public StringFrame getScriptDialogTextFrame() {
		return this.scriptDialogTextFrame;
	}

	public UIFrame getLastAddedComponent() {
		return this.lastAddedComponent;
	}

	public void setTitle(final GameUI rootFrame, final String text) {
		this.title = text;
		if (this.scriptDialogTextFrame != null) {
			// An empty text still stands one line high; any other has the height of its text.
			this.scriptDialogTextFrame.setHeight((text == null) || text.isEmpty() ? LOST_TITLE_HEIGHT : 0);
			// How many lines the screen has room for is known once the buttons are under it.
			fitTitle(rootFrame, Float.MAX_VALUE);
		}
		this.titleLost = false;
		this.titleApplied = false;
	}

	public String getTitle() {
		return this.title;
	}

	public List<CScriptDialogButton> getButtons() {
		return this.buttons;
	}

	public boolean isVisible() {
		return this.visible;
	}

	public void reset(final SimpleFrame scriptDialogFrame, final StringFrame scriptDialogTextFrame) {
		this.scriptDialogFrame = scriptDialogFrame;
		this.scriptDialogTextFrame = scriptDialogTextFrame;
		this.lastAddedComponent = scriptDialogTextFrame;
		this.buttons.clear();
		this.title = null;
		this.titleLost = false;
		this.titleApplied = false;
		this.visible = false;
	}

	public int getShownOrder() {
		return this.shownOrder;
	}

	/** Which dialog was shown last: the larger, the later. */
	public void setShownOrder(final int shownOrder) {
		this.shownOrder = shownOrder;
	}

	/** The game step the dialog was displayed in. */
	public int getShownTick() {
		return this.shownTick;
	}

	public void setShownTick(final int shownTick) {
		this.shownTick = shownTick;
	}

	/** The shown dialog among these that was shown last: a save from before dialogs replaced each other can hold several. */
	public static CScriptDialog shownLast(final Iterable<CScriptDialog> dialogs) {
		CScriptDialog last = null;
		for (final CScriptDialog dialog : dialogs) {
			if (dialog.isVisible() && ((last == null) || (dialog.getShownOrder() > last.getShownOrder()))) {
				last = dialog;
			}
		}
		return last;
	}

	public boolean isTitleLost() {
		return this.titleLost;
	}

	public boolean isTitleApplied() {
		return this.titleApplied;
	}

	public void setTitleApplied(final boolean titleApplied) {
		this.titleApplied = titleApplied;
	}

	/** Takes the title off the box, which closes up around the buttons. */
	public void loseTitle(final GameUI rootFrame, final Viewport uiViewport) {
		this.titleLost = true;
		if (this.scriptDialogTextFrame != null) {
			// An empty text still stands one line high.
			this.scriptDialogTextFrame.setHeight(LOST_TITLE_HEIGHT);
			rootFrame.setText(this.scriptDialogTextFrame, "");
			layOut(rootFrame, uiViewport);
		}
	}

	/** Places the buttons again after the title changed, and fits the box around them. */
	public void layOut(final GameUI rootFrame, final Viewport uiViewport) {
		if (this.scriptDialogFrame == null) {
			return;
		}
		if (!hasTitle()) {
			this.scriptDialogTextFrame.setHeight(LOST_TITLE_HEIGHT);
			this.scriptDialogTextFrame.positionBounds(rootFrame, uiViewport);
		}
		for (final CScriptDialogButton button : this.buttons) {
			button.getButtonFrame().positionBounds(rootFrame, uiViewport);
		}
		fitHeight(rootFrame, uiViewport, this.buttons.isEmpty() ? this.scriptDialogTextFrame
				: this.buttons.get(this.buttons.size() - 1).getButtonFrame());
	}

	public void setVisible(final boolean flag) {
		this.visible = flag;
		if (this.scriptDialogFrame != null) {
			this.scriptDialogFrame.setVisible(flag);
		}
	}

	public RemovableTriggerEvent addEvent(final Trigger trigger) {
		this.eventTriggers.add(trigger);
		return new EventRegistration(this, trigger);
	}

	private static final class EventRegistration extends RemovableTriggerEvent {
		@SavedFormerly("this$0")
		private final CScriptDialog dialog;
		@SavedFormerly("val$trigger")
		private final Trigger trigger;

		private EventRegistration(final CScriptDialog dialog, final Trigger trigger) {
			super(trigger);
			this.dialog = dialog;
			this.trigger = trigger;
		}

		@Override
		public void remove() {
			this.dialog.eventTriggers.remove(this.trigger);
		}
	}

	/**
	 * A click closes the dialog for the player who made it only: the other players' machines may show it as well, and
	 * the map's triggers run on all of them.
	 */
	public void onButtonClick(final CScriptDialogButton cScriptDialogButton, final CPlayerJass clickingPlayer,
			final boolean clickedHere) {
		if (clickedHere) {
			setVisible(false);
		}
		// The triggers run as they are queued and may register or remove events of this dialog meanwhile.
		for (final Trigger trigger : EventLists.firing(this.eventTriggers)) {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope
					.triggerDialogScope(JassGameEventsWar3.EVENT_DIALOG_CLICK, trigger, this, cScriptDialogButton,
							clickingPlayer);
			this.globalScope.queueTrigger(null, null, trigger, scope, scope);
		}
	}

	public void addButton(final GameUI rootFrame, final Viewport uiViewport,
			final CScriptDialogButton scriptDialogButton, final Runnable onPress) {
		this.buttons.add(scriptDialogButton);
		final GlueTextButtonFrame buttonFrame = scriptDialogButton.getButtonFrame();
		this.scriptDialogFrame.add(buttonFrame);
		this.lastAddedComponent = buttonFrame;
		buttonFrame.positionBounds(rootFrame, uiViewport);
		fitHeight(rootFrame, uiViewport, buttonFrame);
		scriptDialogButton.setupEvents(onPress);
	}

	private boolean hasTitle() {
		return (this.title != null) && !this.title.isEmpty() && !this.titleLost;
	}

	private void fitTitle(final GameUI rootFrame, final float height) {
		FrameTextFit.lines(rootFrame, this.scriptDialogTextFrame, this.title, this.scriptDialogTextFrame.getAssignedWidth(),
				height);
	}

	private void fitHeight(final GameUI rootFrame, final Viewport uiViewport, final UIFrame lastButtonFrame) {
		fitBox(rootFrame, uiViewport, this.scriptDialogFrame, this.scriptDialogTextFrame, lastButtonFrame, hasTitle());
		if (hasTitle() && (this.scriptDialogFrame.getAssignedHeight() > GameUI.convertY(uiViewport, SCREEN_HEIGHT))) {
			final float room = TILE * (float) Math.floor(SCREEN_HEIGHT / TILE);
			final float over = contentHeight(uiViewport, this.scriptDialogTextFrame, lastButtonFrame, true) - room;
			fitTitle(rootFrame, this.scriptDialogTextFrame.getPredictedViewportHeight() - GameUI.convertY(uiViewport, over));
			for (final CScriptDialogButton button : this.buttons) {
				button.getButtonFrame().positionBounds(rootFrame, uiViewport);
			}
			fitBox(rootFrame, uiViewport, this.scriptDialogFrame, this.scriptDialogTextFrame, lastButtonFrame, true);
		}
		// A box too tall to stand that high goes down as far as it has to for its top to be on the screen.
		final float height = GameUI.unconvertY(uiViewport, this.scriptDialogFrame.getAssignedHeight());
		this.scriptDialogFrame.addAnchor(new AnchorDefinition(FramePoint.CENTER, 0,
				GameUI.convertY(uiViewport, Math.min(CENTER_LIFT, (SCREEN_HEIGHT - height) / 2))));
		this.scriptDialogFrame.positionBounds(rootFrame, uiViewport);
	}

	/**
	 * The box is as tall as its content, from the title down to the last component, needs with the margins, rounded up
	 * to whole tiles of its backdrop, and the content stands in its middle. Without a title the first button has a
	 * fixed place under the top. Every dialog built from the script dialog's frames (a map's, the LAN waiting window)
	 * is fitted by this one rule, so a box never ends inside its buttons.
	 */
	public static void fitBox(final GameUI rootFrame, final Viewport uiViewport, final SimpleFrame box,
			final StringFrame title, final UIFrame lastComponent, final boolean titled) {
		final float content = contentHeight(uiViewport, title, lastComponent, titled);
		final float height = boxHeight(content);
		final float inset = titled ? titleInset(content) : UNTITLED_BUTTON_TOP - FIRST_BUTTON_GAP - LOST_TITLE_HEIGHT;
		final float x = title.getFramePointX(FramePoint.TOP) - box.getFramePointX(FramePoint.TOP);
		box.setHeight(GameUI.convertY(uiViewport, height));
		title.clearFramePointAssignments();
		title.addSetPoint(new SetPoint(FramePoint.TOP, box, FramePoint.TOP, x, GameUI.convertY(uiViewport, -inset)));
		box.positionBounds(rootFrame, uiViewport);
	}

	/** What the title and the components under it need with the margins, in the interface's units. */
	private static float contentHeight(final Viewport uiViewport, final StringFrame title, final UIFrame lastComponent,
			final boolean titled) {
		final float unused = titled ? 0 : lastComponent == title ? LOST_TITLE_HEIGHT : LOST_TITLE_HEIGHT + FIRST_BUTTON_GAP;
		return (GameUI.unconvertY(uiViewport,
				title.getFramePointY(FramePoint.TOP) - lastComponent.getFramePointY(FramePoint.BOTTOM)) - unused)
				+ (2 * MARGIN);
	}

	static float boxHeight(final float content) {
		// the frames' places are rounded, and an exact number of tiles stays
		return content < MIN_HEIGHT ? MIN_HEIGHT : TILE * (float) Math.ceil((content / TILE) - 0.001f);
	}

	/** How far under the top of the box its title starts. */
	static float titleInset(final float content) {
		return content < MIN_HEIGHT ? MARGIN : MARGIN + ((boxHeight(content) - content) / 2);
	}

	public GlobalScope getGlobalScope() {
		return this.globalScope;
	}
}
