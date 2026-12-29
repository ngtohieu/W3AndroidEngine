package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;

/** The key at the end of a button's name, which only who has a keyboard sees. */
class ButtonLabelKeyTest {
	private final InterfaceStage stage = new InterfaceStage(1600, 900, 1);
	private final TouchInputRouter router = new TouchInputRouter(TouchSettings.defaults(1, ControlScheme.TOUCH),
			() -> 0, false);
	private StringFrame label;

	@BeforeEach
	void makeButton() {
		TouchInputRouter.install(this.router);
		final GlueTextButtonFrame button = (GlueTextButtonFrame) this.stage.root.createFrame("ScriptDialogButton",
				this.stage.root, 0, 0);
		this.label = (StringFrame) button.getButtonText();
	}

	@AfterEach
	void close() {
		TouchInputRouter.install(null);
		this.stage.close();
	}

	/** What the label is laid out from in the next picture; its letters need no drawing for that. */
	private String drawn() {
		((SimpleFrame) TestObjects.get(this.label, "internalFramesContainer")).setVisible(false);
		this.label.render(null, null, null);
		return (String) TestObjects.get(this.label, "layoutText");
	}

	@Test
	void theKeyComesAndGoesWithTheControlSchemeWhileTheTextStaysWhole() {
		this.stage.root.setText(this.label, "Quests (F9)");
		this.label.setVisible(true);
		assertEquals("Quests", drawn());
		assertEquals("Quests (F9)", this.label.getText());
		this.router.setScheme(ControlScheme.MOUSE_KEYBOARD);
		assertEquals("Quests (F9)", drawn());
		this.router.setScheme(ControlScheme.TOUCH);
		assertEquals("Quests", drawn());
	}

	@Test
	void aTextThatNamesNoButtonStaysAsItIs() {
		this.label.setButtonLabel(false);
		this.stage.root.setText(this.label, "Captain (C)");
		assertEquals("Captain (C)", drawn());
	}
}
