package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

public class EditBoxFrame extends AbstractRenderableFrame implements FocusableFrame {
	/** Seconds a key is held before it repeats, and between two repeats, as Windows sets them. */
	private static final float REPEAT_DELAY = 0.5f;
	private static final float REPEAT_PERIOD = 0.033f;

	private UIFrame controlBackdrop;
	private final float editBorderSize;
	private final Color editCursorColor;
	private StringFrame editTextFrame;
	private boolean focused = false;
	private boolean enabled = true;
	private int cursorIndex;
	/** The frames the definition gives it, in the order of the definition, as scripts count them. */
	private final List<UIFrame> scriptChildren = new ArrayList<>();

	// TODO design in such a way that references to these are not held !! very bad
	// code design here
	private GameUI gameUI;
	private Viewport viewport;
	private GlyphLayout glyphLayout;
	private Runnable onChange;
	private Runnable scriptOnChange;
	private Runnable onEnter;
	private Runnable scriptOnEnter;
	private CharacterFilter filter = CharacterFilter.DEFAULT;
	/** The key held down that moves or deletes, 0 for none, and the seconds until it does so again. */
	private int heldKey;
	private float repeatIn;
	private boolean drawnElsewhere;

	public EditBoxFrame(final String name, final UIFrame parent, final float editBorderSize,
			final Color editCursorColor) {
		super(name, parent);
		this.editBorderSize = editBorderSize;
		this.editCursorColor = editCursorColor;
	}

	private void scriptChild(final UIFrame replaced, final UIFrame child) {
		GlueButtonFrame.keepScriptChild(this.scriptChildren, replaced, child);
		notifyWatcher();
	}

	/** The children of the box as BlzFrameGetChild counts them: the frames of its definition, in its order. */
	public List<UIFrame> getScriptChildren() {
		return Collections.unmodifiableList(this.scriptChildren);
	}

	public void setControlBackdrop(final UIFrame controlBackdrop) {
		scriptChild(this.controlBackdrop, controlBackdrop);
		this.controlBackdrop = controlBackdrop;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		this.gameUI = gameUI;
		this.viewport = viewport;
		if (this.controlBackdrop != null) {
			this.controlBackdrop.positionBounds(gameUI, viewport);
		}
		if (this.editTextFrame != null) {
			this.editTextFrame.positionBounds(gameUI, viewport);
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		this.glyphLayout = glyphLayout;
		if (this.drawnElsewhere) {
			return;
		}
		if (this.controlBackdrop != null) {
			this.controlBackdrop.render(batch, baseFont, glyphLayout);
		}
		if (this.editTextFrame == null) {
			return;
		}
		this.editTextFrame.render(batch, baseFont, glyphLayout);
		if (this.focused) {
			final long time = TimeUtils.millis();
			if ((time % 500) > 250) {
				final BitmapFont frameFont = this.editTextFrame.getFrameFont();
				frameFont.setColor(this.editCursorColor);
				final int cursorRenderPosition = Math.min(this.cursorIndex,
						this.editTextFrame.getDisplayText().length());
				this.cursorIndex = cursorRenderPosition;
				glyphLayout.setText(frameFont, this.editTextFrame.getDisplayText().substring(0, cursorRenderPosition));
				final float cursorXOffset = glyphLayout.width;
				glyphLayout.setText(frameFont, "|");
				frameFont.draw(batch, "|",
						(this.editTextFrame.getFramePointX(FramePoint.LEFT) + cursorXOffset) - (glyphLayout.width / 2),
						this.editTextFrame.getFramePointY(FramePoint.LEFT) + ((frameFont.getCapHeight()) / 2));
			}
		}
	}

	/** While the box is shown at another place of the screen than its own, which stays empty. */
	public void setDrawnElsewhere(final boolean drawnElsewhere) {
		this.drawnElsewhere = drawnElsewhere;
	}

	public boolean hasControlBackdrop() {
		return this.controlBackdrop != null;
	}

	public boolean hasEditTextFrame() {
		return this.editTextFrame != null;
	}

	public void setEditTextFrame(final StringFrame editTextFrame) {
		scriptChild(this.editTextFrame, editTextFrame);
		this.editTextFrame = editTextFrame;
	}

	@Override
	public boolean isFocusable() {
		return this.enabled;
	}

	/** A disabled box takes no focus, so nothing is typed into it. */
	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
		notifyValues();
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	@Override
	public void onFocusGained() {
		this.focused = true;
		OnscreenKeyboard.setTextFieldFocused(true);
		// A touch device has no keyboard of its own; its on-screen one types into the box like keys would.
		if (TouchInputRouter.isActive() && !OnscreenKeyboard.isPhysicalKeyboard()) {
			Gdx.input.setOnscreenKeyboardVisible(true);
		}
	}

	@Override
	public void onFocusLost() {
		this.focused = false;
		this.heldKey = 0;
		OnscreenKeyboard.setTextFieldFocused(false);
		// Also with a mouse scheme on a touch device: a keyboard the system opened for the box closes with it.
		Gdx.input.setOnscreenKeyboardVisible(false);
	}

	@Override
	public boolean keyDown(final int keycode) {
		if (this.editTextFrame == null) {
			return false;
		}
		final boolean repeats = (keycode == Input.Keys.LEFT) || (keycode == Input.Keys.RIGHT)
				|| (keycode == Input.Keys.BACKSPACE);
		this.heldKey = repeats ? keycode : 0;
		this.repeatIn = REPEAT_DELAY;
		switch (keycode) {
		case Input.Keys.LEFT: {
			this.cursorIndex = Math.max(0, this.cursorIndex - 1);
			break;
		}
		case Input.Keys.RIGHT: {
			final String text = this.editTextFrame.getText();
			this.cursorIndex = Math.min(text.length(), this.cursorIndex + 1);
			break;
		}
		case Input.Keys.BACKSPACE: {
			final String prevText = this.editTextFrame.getText();
			final int prevTextLength = prevText.length();
			final int cursorIndex = Math.min(this.cursorIndex, prevTextLength);
			if (cursorIndex >= 1) {
				this.cursorIndex = cursorIndex - 1;
				final String newText = prevText.substring(0, cursorIndex - 1)
						+ prevText.substring(cursorIndex, prevTextLength);
				this.editTextFrame.setText(newText, this.gameUI, this.viewport);
				if (this.onChange != null) {
					this.onChange.run();
				}
				if (this.scriptOnChange != null) {
					this.scriptOnChange.run();
				}
			}
			break;
		}
		case Input.Keys.ENTER: {
			if (TouchInputRouter.isActive()) {
				Gdx.input.setOnscreenKeyboardVisible(false);
			}
			if (this.onEnter != null) {
				this.onEnter.run();
			}
			if (this.scriptOnEnter != null) {
				this.scriptOnEnter.run();
			}
			break;
		}
		case Input.Keys.V: {
			if (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT)) {
				final String contents = Gdx.app.getClipboard().getContents();
				for (int i = 0; (contents != null) && (i < contents.length()); i++) {
					keyTyped(contents.charAt(i));
				}
			}
			break;
		}
		}
		return false;
	}

	/** libGDX tells of no repeated press: a desktop only types the letter again, and Android nothing at all. */
	@Override
	public boolean isKeyRepeating(final float deltaTime) {
		if (this.heldKey == 0) {
			return false;
		}
		if (!Gdx.input.isKeyPressed(this.heldKey)) {
			this.heldKey = 0;
			return false;
		}
		this.repeatIn -= deltaTime;
		return this.repeatIn <= 0;
	}

	@Override
	public void repeatKey() {
		final float next = Math.max(0, this.repeatIn + REPEAT_PERIOD);
		keyDown(this.heldKey);
		this.repeatIn = next;
	}

	@Override
	public boolean keyUp(final int keycode) {
		return false;
	}

	@Override
	public boolean keyTyped(final char character) {
		if (this.editTextFrame == null) {
			return false;
		}
		// The on-screen keyboard's Enter arrives as a typed line break rather than as the Enter key.
		if (TouchInputRouter.isActive() && ((character == '\n') || (character == '\r'))) {
			Gdx.input.setOnscreenKeyboardVisible(false);
			return false;
		}
		if (this.filter.allow(character)) {
			final String prevText = this.editTextFrame.getText();
			final int prevTextLength = prevText.length();
			final int cursorIndex = Math.min(this.cursorIndex, prevTextLength);
			final String newText = prevText.substring(0, cursorIndex) + character
					+ prevText.substring(cursorIndex, prevTextLength);
			this.editTextFrame.setText(newText, this.gameUI, this.viewport);
			this.cursorIndex++;
			if (this.onChange != null) {
				this.onChange.run();
			}
			if (this.scriptOnChange != null) {
				this.scriptOnChange.run();
			}
		}
		return false;
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			if ((this.editTextFrame == null) || (this.glyphLayout == null)) {
				return this;
			}
			final String text = this.editTextFrame.getText();
			int indexFound = -1;
			final float fpXOfEditText = this.editTextFrame.getFramePointX(FramePoint.LEFT);
			float lastX = 0;
			for (int i = 0; i < text.length(); i++) {
				final BitmapFont frameFont = this.editTextFrame.getFrameFont();
				this.glyphLayout.setText(frameFont, this.editTextFrame.getText().substring(0, i));
				final float x = fpXOfEditText + this.glyphLayout.width;
				if (((x + lastX) / 2) > screenX) {
					indexFound = i - 1;
					break;
				}
				lastX = x;
			}
			if (indexFound == -1) {
				indexFound = text.length();
			}
			this.cursorIndex = indexFound;

			return this;
		}
		return super.touchDown(screenX, screenY, button);
	}

	/** The frame that holds the text, null while the box has none. */
	public StringFrame getEditTextFrame() {
		return this.editTextFrame;
	}

	public String getText() {
		if (this.editTextFrame == null) {
			return "";
		}
		return this.editTextFrame.getText();
	}

	public void setText(final String text, final GameUI gameUI, final Viewport uiViewport) {
		if (this.editTextFrame != null) {
			this.editTextFrame.setText(text, gameUI, uiViewport);
		}
		this.cursorIndex = text == null ? 0 : text.length();
	}

	public void setOnChange(final Runnable onChange) {
		this.onChange = onChange;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptOnChange(final Runnable scriptOnChange) {
		this.scriptOnChange = scriptOnChange;
	}

	public void setOnEnter(final Runnable onEnter) {
		this.onEnter = onEnter;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptOnEnter(final Runnable scriptOnEnter) {
		this.scriptOnEnter = scriptOnEnter;
	}

	public void setFilter(final CharacterFilter filter) {
		this.filter = filter;
	}

	public void setFilterAllowAny() {
		this.filter = new CharacterFilter() {
			@Override
			public boolean allow(final char character) {
				return (EditBoxFrame.this.editTextFrame != null) && EditBoxFrame.this.editTextFrame.getFrameFont().getData().hasGlyph(character)
						&& (character >= 32);
			}
		};
	}

	public static interface CharacterFilter {
		boolean allow(char character);

		CharacterFilter DEFAULT = new CharacterFilter() {
			@Override
			public boolean allow(final char character) {
				return Character.isAlphabetic(character) || Character.isDigit(character) || (character == ' ');
			}
		};

		CharacterFilter ACCOUNT = new CharacterFilter() {
			@Override
			public boolean allow(final char character) {
				return Character.isAlphabetic(character) || Character.isDigit(character);
			}
		};
	}
}
