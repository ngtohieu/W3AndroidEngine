package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayDeque;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;

/** A save picked in the game menu that cannot be loaded after all. */
class RefusedLoadMenuTest {
	@TempDir
	Path saves;

	@Test
	void theMenuClosesInsteadOfStayingEmpty() throws ReflectiveOperationException, IOException {
		final HudStage hud = new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3,
				WindowFrames.all(0.432f));
		try (GameWindows windows = new GameWindows(hud, 2, this.saves)) {
			final MeleeUI ui = hud.stage.ui;
			// the log window's frames are not part of this stage: only what it keeps of a line is needed
			final MeleeMessageLog log = TestObjects.allocate(MeleeMessageLog.class);
			TestObjects.set(log, "lines", new ArrayDeque<String>());
			TestObjects.set(ui, "messageLog", log);
			final SimpleFrame menu = TestObjects.allocate(SimpleFrame.class);
			TestObjects.set(menu, "visible", true);
			TestObjects.set(ui, "smashEscMenu", menu);
			final int[] closed = { 0 };
			final Object menus = TestObjects.get(ui, "menus");
			TestObjects.set(menus, "closeMenuAction", (Runnable) () -> closed[0]++);
			final Method load = MeleeUIMenus.class.getDeclaredMethod("loadSavedGame", FileHandle.class, boolean.class,
					boolean.class);
			load.setAccessible(true);
			load.invoke(menus, new FileHandle(this.saves.resolve("gone.w3z").toFile()), false, false);
			assertEquals(1, closed[0]);
		}
	}
}
