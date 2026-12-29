package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.lang.reflect.Proxy;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;

/** The launcher used with the keyboard alone. */
class LauncherKeysTest {
	@TempDir
	Path temp;
	private final Input input = Gdx.input;
	private final com.badlogic.gdx.Files files = Gdx.files;
	private Runnable restoreDriver;
	private LauncherScreen launcher;
	private Gui gui;

	@BeforeEach
	void open() {
		GdxNativesLoader.load();
		this.restoreDriver = new NoDrawing().install();
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null);
		Gdx.files = new com.badlogic.gdx.backends.lwjgl.LwjglFiles();
		this.launcher = TestObjects.allocate(LauncherScreen.class);
		this.gui = new Gui();
		TestObjects.set(this.launcher, "gui", this.gui);
		TestObjects.set(this.launcher, "art", TestObjects.allocate(LauncherArt.class));
		dialog("NONE");
	}

	@AfterEach
	void close() {
		Gdx.input = this.input;
		Gdx.files = this.files;
		this.restoreDriver.run();
	}

	private void dialog(final String name) {
		for (final Object value : LauncherScreen.class.getDeclaredClasses()) {
			final Class<?> type = (Class<?>) value;
			if (type.getSimpleName().equals("Dialog")) {
				for (final Object constant : type.getEnumConstants()) {
					if (constant.toString().equals(name)) {
						TestObjects.set(this.launcher, "dialog", constant);
					}
				}
			}
		}
	}

	/** Draws a frame with one button; whether it was pressed. */
	private boolean frame(final String button, final int layer) {
		this.gui.topLayer = layer;
		this.gui.begin(null, LauncherBoard.window(1280, 720, 100), 1280, 720);
		this.gui.layer = layer;
		final boolean pressed = (this.gui.hit(button, 100, 100, 200, 80) & Gui.CLICK) != 0;
		final boolean enter = this.gui.keys.contains(Input.Keys.ENTER);
		this.gui.end();
		return pressed || (enter && (layer > 0));
	}

	@Test
	void enterAnswersAQuestionThatTheKeyboardOpened() {
		frame("quit", 0);
		this.launcher.keyDown(Input.Keys.TAB);
		frame("quit", 0);
		this.launcher.keyDown(Input.Keys.ENTER);
		assertEquals(true, frame("quit", 0));
		dialog("EXIT");
		frame("no", 1);
		this.launcher.keyDown(Input.Keys.ENTER);
		assertEquals(true, frame("no", 1));
	}

	@Test
	void escapeClosesTheMessageOfAnImportThatWasCutOff() throws java.io.IOException {
		TestObjects.set(this.launcher, "strings",
				new com.etheller.warsmash.launcher.LauncherStrings(LauncherScreen.class.getResourceAsStream("/strings.xml")));
		TestObjects.set(this.launcher, "importInterrupted", "data.zip was not imported");
		TestObjects.call(this.launcher, "tellInterruptedImport", new Class<?>[0]);
		assertNotEquals("NONE", TestObjects.get(this.launcher, "dialog").toString());
		this.launcher.keyDown(Input.Keys.ESCAPE);
		TestObjects.call(this.launcher, "tellInterruptedImport", new Class<?>[0]);
		assertEquals("NONE", TestObjects.get(this.launcher, "dialog").toString());
	}

	@Test
	void theWindowThatAsksForTheGameFolderIsUsedWithTheKeyboard() {
		TestObjects.set(this.launcher, "art", null);
		frame("setup:CHOOSE_FOLDER", 0);
		this.launcher.keyDown(Input.Keys.TAB);
		frame("setup:CHOOSE_FOLDER", 0);
		this.launcher.keyDown(Input.Keys.ENTER);
		assertEquals(true, frame("setup:CHOOSE_FOLDER", 0));
	}

	@Test
	void lettersGoIntoTheTextFieldTheKeyboardIsOn() {
		final StringBuilder text = new StringBuilder();
		search(text);
		this.launcher.keyDown(Input.Keys.TAB);
		search(text);
		search(text);
		// The letter that opens the campaigns otherwise.
		this.launcher.keyDown(Input.Keys.C);
		this.launcher.keyTyped('c');
		search(text);
		assertEquals("c", text.toString());
	}

	private void search(final StringBuilder text) {
		final LauncherArt art = new LauncherArt(new FolderDataSource(this.temp), false);
		this.gui.begin(art, LauncherBoard.window(1280, 720, 100), 1280, 720);
		this.gui.field("search", text, 100, 100, 300, 80, 30, 60, "");
		this.gui.end();
	}
}
