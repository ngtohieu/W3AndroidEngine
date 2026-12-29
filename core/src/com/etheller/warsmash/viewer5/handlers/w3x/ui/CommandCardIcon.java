package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Locale;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.KeyMarks;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

public class CommandCardIcon extends AbstractRenderableFrame implements ClickableActionFrame {
	/** Seconds the sweep may be off the game: frames and steps do not fall together. */
	private static final float COOLDOWN_DRIFT = 0.15f;

	private TextureFrame iconFrame;
	private TextureFrame activeHighlightFrame;
	private SpriteFrame cooldownFrame;
	/** Multiplied into the sweep while it runs, null to draw it as its data has it. */
	private Color sweepShade;
	private SpriteFrame autocastFrame;
	private SpriteFrame effectFrame;
	private boolean effectShown;
	private TextureFrame numberOverlayFrame;
	private SingleStringFrame numberOverlayStringFrame;
	private SingleStringFrame hotkeyStringFrame;
	private SingleStringFrame cooldownNumberFrame;
	private final CooldownNumber cooldownNumber = new CooldownNumber();
	private float defaultWidth;
	private float defaultHeight;
	private int abilityHandleId;
	private int orderId;
	private int autoCastOrderId;
	private boolean autoCastActive;
	private boolean cooldownActive;
	private final CommandCardCommandListener commandCardCommandListener;
	private boolean menuButton;
	private boolean missingRequirement;
	private String tip;
	private String uberTip;
	private int tipGoldCost;
	private int tipLumberCost;
	private int tipFoodCost;
	private int tipManaCost;
	private char hotkey;
	private char labelledHotkey;
	private String hotkeyLabel;
	private boolean leftClickPlacesItem;
	private Texture texture;
	private boolean active;
	private boolean notEnoughMana;
	private float cooldownRemaining;
	private float cooldownMax;
	private long cooldownSetMillis;
	private float cooldownSpeed = 1;
	private float cooldownTimeScale = 1;
	private int numberOverlay = -1;
	/** What the place shows, also while it is grey, and what it showed when it was pressed. */
	private int command;
	private boolean commandMenu;
	private int pressedCommand;
	private boolean pressedMenu;

	public CommandCardIcon(final String name, final UIFrame parent,
			final CommandCardCommandListener commandCardCommandListener) {
		super(name, parent);
		this.commandCardCommandListener = commandCardCommandListener;
	}

	public void set(final TextureFrame iconFrame, final TextureFrame activeHighlightFrame,
			final SpriteFrame cooldownFrame, final SpriteFrame autocastFrame, final TextureFrame numberOverlayFrame,
			final SingleStringFrame numberOverlayStringFrame) {
		this.iconFrame = iconFrame;
		this.activeHighlightFrame = activeHighlightFrame;
		this.cooldownFrame = cooldownFrame;
		this.autocastFrame = autocastFrame;
		this.numberOverlayFrame = numberOverlayFrame;
		this.numberOverlayStringFrame = numberOverlayStringFrame;
	}

	/** The corner letter that names the button's key on a keyboard; the touch scheme shows none. */
	public void setHotkeyFrame(final SingleStringFrame hotkeyStringFrame) {
		this.hotkeyStringFrame = hotkeyStringFrame;
	}

	/** The seconds in the middle of the button while it cools down, see {@link CooldownNumberLayer}. */
	void setCooldownNumberFrame(final SingleStringFrame cooldownNumberFrame) {
		this.cooldownNumberFrame = cooldownNumberFrame;
	}

	void renderCooldownNumber(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout,
			final long nowMillis) {
		if ((this.cooldownNumberFrame == null) || !isVisible()) {
			return;
		}
		final String number = this.cooldownNumber.of(cooldownSecondsLeft(nowMillis));
		if (number != null) {
			this.cooldownNumberFrame.setText(number);
			this.cooldownNumberFrame.setRenderScale(getRenderScale());
			this.cooldownNumberFrame.render(batch, baseFont, glyphLayout);
		}
	}

	CooldownNumber getCooldownNumber() {
		return this.cooldownNumber;
	}

	/** @return the key as the button's corner shows it, or null when the key has no printable name */
	static String hotkeyLabel(final char hotkey) {
		if (hotkey == 0x7E) {
			return "Esc";
		}
		if (Character.isLetterOrDigit(hotkey)) {
			return String.valueOf(Character.toUpperCase(hotkey));
		}
		return ((hotkey > ' ') && (hotkey < 0x7F) && (hotkey != 0x7C)) ? String.valueOf(hotkey) : null;
	}

	/**
	 * The button's models stand beside the interface's frames, not under the button, so they leave and come back with
	 * its card only when told.
	 */
	void followCard() {
		if (!isVisible()) {
			return;
		}
		final boolean shown = !isHiddenByAncestor();
		this.cooldownFrame.setVisible(shown && this.cooldownActive);
		if (this.autocastFrame != null) {
			this.autocastFrame.setVisible(shown && (this.autoCastOrderId != 0));
		}
		if (this.effectFrame != null) {
			this.effectFrame.setVisible(shown && this.effectShown);
		}
	}

	/** The model of a script's button effect; without one the active highlight stands in for it. */
	public void setEffectFrame(final SpriteFrame effectFrame) {
		this.effectFrame = effectFrame;
	}

	/** Lets the button shine for a script's command button effect. */
	public void setButtonEffect(final boolean shown) {
		if (this.effectFrame != null) {
			this.effectFrame.setVisible(shown && !isHiddenByAncestor());
			if (shown && !this.effectShown) {
				this.effectFrame.setSequence(PrimaryTag.STAND);
			}
		}
		else if (shown && (this.activeHighlightFrame != null)) {
			this.activeHighlightFrame.setVisible(true);
		}
		this.effectShown = shown;
	}

	public void clear() {
		if (this.effectFrame != null) {
			this.effectFrame.setVisible(false);
		}
		this.iconFrame.setVisible(false);
		if (this.activeHighlightFrame != null) {
			this.activeHighlightFrame.setVisible(false);
		}
		this.cooldownFrame.setVisible(false);
		if (this.autocastFrame != null) {
			this.autocastFrame.setVisible(false);
		}
		if (this.numberOverlayFrame != null) {
			this.numberOverlayFrame.setVisible(false);
			this.numberOverlayStringFrame.setVisible(false);
		}
		setVisible(false);
		this.hotkey = '\0';
		this.abilityHandleId = 0;
		this.orderId = 0;
		this.autoCastOrderId = 0;
		this.menuButton = false;
		setCommand(0, false);
		this.texture = null;
		this.cooldownRemaining = 0;
		this.numberOverlay = -1;
	}

	public void setCommandButtonData(final Texture texture, final int abilityHandleId, final int orderId,
			final int autoCastOrderId, final boolean active, final boolean autoCastActive, final boolean menuButton,
			final String tip, final String uberTip, final char hotkey, final int goldCost, final int lumberCost,
			final int foodCost, final int manaCost, final boolean notEnoughMana, final float cooldownRemaining,
			final float cooldownMax, final int numberOverlay) {
		this.menuButton = menuButton;
		this.hotkey = hotkey;
		setVisible(true);
		this.iconFrame.setVisible(true);
		if (this.activeHighlightFrame != null) {
			this.activeHighlightFrame.setVisible(active);
		}
		if (this.numberOverlayFrame != null) {
			final boolean useNumberOverlay = numberOverlay != -1;
			this.numberOverlayFrame.setVisible(useNumberOverlay);
			this.numberOverlayStringFrame.setVisible(useNumberOverlay);
			this.numberOverlayStringFrame.setText(Integer.toString(numberOverlay));
		}
		if (this.autocastFrame != null) {
			this.autocastFrame.setVisible((autoCastOrderId != 0) && !isHiddenByAncestor());
			if (autoCastOrderId != 0) {
				if (this.autoCastActive != autoCastActive) {
					if (autoCastActive) {
						this.autocastFrame.setSequence(PrimaryTag.STAND);
					}
					else {
						this.autocastFrame.setSequence(-1);
					}
				}
				this.autoCastActive = autoCastActive;
			}
		}
		showCooldown(cooldownRemaining, cooldownMax, TimeUtils.millis());
		this.iconFrame.setTexture(texture);
		this.texture = texture;
		this.active = active;
		this.notEnoughMana = notEnoughMana;
		this.numberOverlay = numberOverlay;
		this.abilityHandleId = abilityHandleId;
		this.orderId = orderId;
		this.autoCastOrderId = autoCastOrderId;
		this.tip = tip;
		this.uberTip = uberTip;
		this.tipGoldCost = goldCost;
		this.tipLumberCost = lumberCost;
		this.tipFoodCost = foodCost;
		this.tipManaCost = manaCost;
		if (notEnoughMana) {
			this.iconFrame.setColor(0.3f, 0.5f, 1f, 1f);
		}
		else {
			this.iconFrame.setColor(1f, 1f, 1f, 1f);
		}
	}

	/**
	 * The later game data ship the sweep's texture, which only they have as DDS, in an almost opaque navy with a white
	 * edge; it is shaded to the translucent black of the earlier one (alpha 153 where theirs is 233).
	 */
	static Color sweepShade(final DataSource dataSource) {
		final String texture = "UI\\Feedback\\Cooldown\\cooldown";
		return (dataSource != null) && dataSource.has(texture + ".dds") && !dataSource.has(texture + ".blp") ? new Color(0, 0, 0, 153 / 233f)
				: null;
	}

	void setSweepShade(final Color sweepShade) {
		this.sweepShade = sweepShade;
	}

	private void showCooldown(final float remaining, final float max, final long nowMillis) {
		if (remaining > 0) {
			this.cooldownFrame.setVisible(!isHiddenByAncestor());
			this.cooldownFrame.setAnimationSpeed(this.cooldownTimeScale / max);
			this.cooldownFrame.setSequence(PrimaryTag.STAND);
			if (this.sweepShade != null) {
				this.cooldownFrame.setVertexColor(this.sweepShade);
			}
			this.cooldownFrame.setFrameByRatio(1.0f - (remaining / max));
			this.cooldownActive = true;
		}
		else {
			this.cooldownFrame.setVisible(false);
			this.cooldownActive = false;
		}
		this.cooldownRemaining = remaining;
		this.cooldownMax = max;
		this.cooldownSetMillis = nowMillis;
	}

	/**
	 * Every frame: the sweep runs by itself between two changes of the card, and is set right where the game did not
	 * keep up with the clock or a pause or another speed began.
	 *
	 * @param gameSpeed game seconds in a second, 0 while the game is paused
	 * @param timeScale the part of it the viewer's animations do not follow by themselves
	 */
	void followCooldown(final float remaining, final float max, final float gameSpeed, final float timeScale,
			final long nowMillis) {
		final boolean otherSpeed = gameSpeed != this.cooldownSpeed;
		this.cooldownTimeScale = timeScale;
		if (otherSpeed || (Math.abs(cooldownSecondsLeft(nowMillis) - remaining) > COOLDOWN_DRIFT)) {
			showCooldown(remaining, max, nowMillis);
		}
		this.cooldownSpeed = gameSpeed;
	}

	/** Whether the button was last shown with a cooldown, which may be over by now. */
	boolean hasCooldown() {
		return this.cooldownRemaining > 0;
	}

	float cooldownSecondsLeft(final long nowMillis) {
		return Math.max(0, this.cooldownRemaining - (((nowMillis - this.cooldownSetMillis) / 1000f) * this.cooldownSpeed));
	}

	/** Hides or shows the button's models with the button: they hang from the root frame, not from the button. */
	public void setModelsReplaced(final boolean replaced) {
		replaceModel(this.cooldownFrame, replaced);
		replaceModel(this.autocastFrame, replaced);
		replaceModel(this.effectFrame, replaced);
	}

	private static void replaceModel(final SpriteFrame frame, final boolean replaced) {
		if ((frame != null) && (frame.isReplaced() != replaced)) {
			frame.setReplaced(replaced);
			frame.refreshInstance();
		}
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		this.iconFrame.positionBounds(gameUI, viewport);
		if (this.numberOverlayFrame != null) {
			this.numberOverlayFrame.positionBounds(gameUI, viewport);
		}
		if (this.numberOverlayStringFrame != null) {
			this.numberOverlayStringFrame.positionBounds(gameUI, viewport);
		}
		if (this.activeHighlightFrame != null) {
			this.activeHighlightFrame.positionBounds(gameUI, viewport);
		}
		this.cooldownFrame.positionBounds(gameUI, viewport);
		if (this.autocastFrame != null) {
			this.autocastFrame.positionBounds(gameUI, viewport);
		}
		if (this.effectFrame != null) {
			this.effectFrame.positionBounds(gameUI, viewport);
		}
		if (this.hotkeyStringFrame != null) {
			this.hotkeyStringFrame.positionBounds(gameUI, viewport);
		}
		if (this.cooldownNumberFrame != null) {
			this.cooldownNumberFrame.positionBounds(gameUI, viewport);
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		this.iconFrame.render(batch, baseFont, glyphLayout);
		if (this.numberOverlayFrame != null) {
			this.numberOverlayFrame.render(batch, baseFont, glyphLayout);
		}
		if (this.numberOverlayStringFrame != null) {
			this.numberOverlayStringFrame.render(batch, baseFont, glyphLayout);
		}
		if (this.activeHighlightFrame != null) {
			this.activeHighlightFrame.render(batch, baseFont, glyphLayout);
		}
		this.cooldownFrame.render(batch, baseFont, glyphLayout);
		if (this.cooldownFrame.isVisible() && this.cooldownFrame.isSequenceEnded() && this.cooldownActive) {
			this.cooldownFrame.setAnimationSpeed(1.0f);
			this.cooldownFrame.setSequence(PrimaryTag.DEATH);
			if (this.sweepShade != null) {
				this.cooldownFrame.setVertexColor(Color.WHITE);
			}
			this.cooldownActive = false;
		}
		if (this.autocastFrame != null) {
			this.autocastFrame.render(batch, baseFont, glyphLayout);
		}
		if (this.effectFrame != null) {
			this.effectFrame.render(batch, baseFont, glyphLayout);
		}
		if ((this.hotkeyStringFrame != null) && !TouchInputRouter.isActive()) {
			if (this.labelledHotkey != this.hotkey) {
				this.labelledHotkey = this.hotkey;
				this.hotkeyLabel = hotkeyLabel(this.hotkey);
			}
			final String label = this.hotkeyLabel;
			if (label != null) {
				this.hotkeyStringFrame.setText(label);
				this.hotkeyStringFrame.render(batch, baseFont, glyphLayout);
			}
		}
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			if (((button == Input.Buttons.LEFT) && ((this.orderId != 0) || placesItemOnLeftClick()))
					|| ((button == Input.Buttons.RIGHT) && (this.autoCastOrderId != 0)) || this.menuButton) {
				return this;
			}
		}
		return super.touchDown(screenX, screenY, button);
	}

	public char getHotkey() {
		return this.hotkey;
	}

	public boolean checkHotkey(final char c, final int keycode) {
		return hotkeyMatches(this.hotkey, c, keycode);
	}

	static boolean hotkeyMatches(final char hotkey, final char c, final int keycode) {
		return (c == hotkey) || (Character.toUpperCase(c) == hotkey)
				|| ((hotkey == 0x7E) && (keycode == Input.Keys.ESCAPE));
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return super.touchUp(screenX, screenY, button);
	}

	/** A button that takes back the unit's queue, research, upgrade or construction. */
	public boolean isCancelOrderButton() {
		return !this.menuButton && (this.orderId == OrderIds.cancel);
	}

	/** Whether a click on the button gives an order. */
	public boolean isUsable() {
		return isVisible() && (this.orderId != 0);
	}

	public boolean isMenuButton() {
		return this.menuButton;
	}

	/** Whether a press on the button gives an order or opens a menu; an empty, a passive and a grey one do nothing. */
	public boolean answers() {
		return isVisible() && (this.menuButton || (this.orderId != 0));
	}

	void setCommand(final int command, final boolean menu) {
		this.command = command;
		this.commandMenu = menu;
		this.missingRequirement = false;
	}

	/** The button is grey because the player has not met what its command requires. */
	void setMissingRequirement(final boolean missingRequirement) {
		this.missingRequirement = missingRequirement;
	}

	/** The order the button gives or, while it is grey for a missing requirement, will give; 0 for any other one. */
	int getShownOrderId() {
		return this.missingRequirement ? this.command : this.orderId;
	}

	/** Whether the button opens a menu, or will once its requirement is met. */
	boolean isShownMenu() {
		return this.missingRequirement ? this.commandMenu : this.menuButton;
	}

	/**
	 * Whether the place shows the button that was pressed there; the card can be made anew while it is held. The same
	 * command of the unit that took over from a fallen one, or one that is ready again, is the button that was pressed.
	 */
	boolean isPressedCommand() {
		return (this.pressedCommand == this.command) && (this.pressedMenu == this.commandMenu);
	}

	@Override
	public void onClick(final int button) {
		if (!this.menuButton && (this.orderId == 0) && (this.autoCastOrderId == 0)) {
			// An empty button: the interface does not press it, but a script can (BlzFrameClick).
			return;
		}
		if ((button == Input.Buttons.LEFT) && placesItemOnLeftClick()) {
			this.commandCardCommandListener.onClick(this.abilityHandleId, this.autoCastOrderId, true);
		}
		else if (button == Input.Buttons.LEFT) {
			if (this.menuButton) {
				this.commandCardCommandListener.openMenu(this.orderId);
			}
			else {
				this.commandCardCommandListener.onClick(this.abilityHandleId, this.orderId, false);
			}
		}
		else if (button == Input.Buttons.RIGHT) {
			this.commandCardCommandListener.onClick(this.abilityHandleId, this.autoCastOrderId, true);
		}
	}

	/**
	 * Inventory slots while an item is held on the cursor: a left click places (moves or swaps) the item like a right
	 * click does, instead of using the item in the slot.
	 */
	public void setLeftClickPlacesItem(final boolean leftClickPlacesItem) {
		this.leftClickPlacesItem = leftClickPlacesItem;
	}

	private boolean placesItemOnLeftClick() {
		return this.leftClickPlacesItem && (this.autoCastOrderId != 0);
	}

	int getAutoCastOrderId() {
		return this.autoCastOrderId;
	}

	public boolean isAutoCastCapable() {
		return this.autoCastOrderId != 0;
	}

	@Override
	public void mouseDragged(final GameUI rootFrame, final Viewport uiViewport, final float x, final float y) {

	}

	@Override
	public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
		this.pressedCommand = this.command;
		this.pressedMenu = this.commandMenu;
		this.iconFrame.setWidth(this.defaultWidth * 0.95f);
		this.iconFrame.setHeight(this.defaultHeight * 0.95f);
		positionBounds(gameUI, uiViewport);
	}

	@Override
	public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
		this.iconFrame.setWidth(this.defaultWidth);
		this.iconFrame.setHeight(this.defaultHeight);
		positionBounds(gameUI, uiViewport);
	}

	@Override
	public void setWidth(final float width) {
		this.defaultWidth = width;
		super.setWidth(width);
	}

	@Override
	public void setHeight(final float height) {
		this.defaultHeight = height;
		super.setHeight(height);
	}

	@Override
	public void mouseEnter(final GameUI gameUI, final Viewport uiViewport) {
	}

	@Override
	public void mouseExit(final GameUI gameUI, final Viewport uiViewport) {
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return null;
	}

	@Override
	public String getToolTip() {
		return hotkeyTip(this.tip, this.hotkey, TouchInputRouter.isActive());
	}

	private static final String HOTKEY_COLOR = "|cffffcc00";

	/**
	 * Current game data keeps the hotkey apart from the tip and the game shows it as "(A)" in gold after the name,
	 * before the level; older map data marks the letter inside the tip instead. A touch screen has no keyboard, so
	 * neither form is shown there, nor a letter in plain brackets.
	 */
	static String hotkeyTip(final String tip, final char hotkey, final boolean touch) {
		if (tip == null) {
			return null;
		}
		final boolean marked = tip.toLowerCase(Locale.ROOT).contains(HOTKEY_COLOR);
		if (touch) {
			return KeyMarks.without(marked ? KeyMarks.withoutGold(tip)
					.replaceAll("(?i)\\|cffffcc00([^|]*)\\|r", "$1") : tip);
		}
		final String key = hotkey == 0x7E ? "ESC"
				: Character.isLetterOrDigit(hotkey) ? String.valueOf(Character.toUpperCase(hotkey))
						: ((hotkey > ' ') && (hotkey < 0x7F) && (hotkey != 0x7C)) ? String.valueOf(hotkey) : null;
		// A gold level, "[|cffffcc00Level 1|r]", is no mark of the key.
		if ((key == null) || tip.toLowerCase(Locale.ROOT).contains(HOTKEY_COLOR + key.toLowerCase(Locale.ROOT) + "|r")) {
			return tip;
		}
		final int level = tip.indexOf(" - [");
		final int at = level >= 0 ? level : tip.length();
		return tip.substring(0, at) + " (" + HOTKEY_COLOR + key + "|r)" + tip.substring(at);
	}

	@Override
	public String getUberTip() {
		return this.uberTip;
	}

	@Override
	public int getToolTipGoldCost() {
		return this.tipGoldCost;
	}

	@Override
	public int getToolTipLumberCost() {
		return this.tipLumberCost;
	}

	@Override
	public int getToolTipFoodCost() {
		return this.tipFoodCost;
	}

	@Override
	public int getToolTipManaCost() {
		return this.tipManaCost;
	}

	/** The picture the button shows, for an interface that draws the button in a look of its own. */
	public Texture getTexture() {
		return this.texture;
	}

	public int getAbilityHandleId() {
		return this.abilityHandleId;
	}

	public int getOrderId() {
		return this.orderId;
	}

	/** Whether the unit is doing what the button orders, which the button shows lit. */
	public boolean isActive() {
		return this.active;
	}

	public boolean isAutoCastActive() {
		return (this.autoCastOrderId != 0) && this.autoCastActive;
	}

	public boolean isNotEnoughMana() {
		return this.notEnoughMana;
	}

	public float getCooldownMax() {
		return this.cooldownMax;
	}

	/** The number in the button's corner (charges, stock, level), -1 for none. */
	public int getNumberOverlay() {
		return this.numberOverlay;
	}

	/** How much of the cooldown is still to run at this time, 0 to 1; 0 when the button is ready. */
	public float cooldownLeft(final long nowMillis) {
		if ((this.cooldownRemaining <= 0) || (this.cooldownMax <= 0)) {
			return 0;
		}
		return Math.min(1, cooldownSecondsLeft(nowMillis) / this.cooldownMax);
	}

	@Override
	public String getSoundKey() {
		return SOUND_KEY_INTERFACE_CLICK;
	}
}
