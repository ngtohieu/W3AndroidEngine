package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.SharedDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

/** The launcher takes other game data (another language, a content folder, an import) while its pages show. */
class OtherDataTest {
	private final Application before = Gdx.app;
	private final List<Runnable> posted = new ArrayList<>();
	private final LauncherScreen screen = TestObjects.allocate(LauncherScreen.class);

	@BeforeEach
	void app() {
		Gdx.app = (Application) Proxy.newProxyInstance(OtherDataTest.class.getClassLoader(),
				new Class<?>[] { Application.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("postRunnable")) {
						this.posted.add((Runnable) arguments[0]);
					}
					return null;
				});
	}

	@AfterEach
	void back() {
		Gdx.app = this.before;
	}

	private void call(final String name, final Class<?>[] types, final Object... arguments) throws Exception {
		final Method method = LauncherScreen.class.getDeclaredMethod(name, types);
		method.setAccessible(true);
		method.invoke(this.screen, arguments);
	}

	@Test
	void theFrameThatAskedForOtherDataIsDrawnToItsEndWithTheArtItHas() throws Exception {
		final LauncherArt art = TestObjects.allocate(LauncherArt.class);
		TestObjects.set(this.screen, "art", art);
		call("reopen", new Class<?>[] { DataTable.class, File.class }, new DataTable(StringBundle.EMPTY),
				new File("warsmash.ini"));
		assertSame(art, TestObjects.get(this.screen, "art"));
		assertEquals(1, this.posted.size());
	}

	@Test
	void aGameStartedAtOnceDoesNotCostTheVersionOfItsData() throws Exception {
		final Class<?>[] types = { DataSource.class, BytesFile.class, boolean.class, String.class };
		final DataSource data = new SharedDataSource(null);
		TestObjects.set(this.screen, "data", data);
		// A game's start reads the settings anew.
		TestObjects.set(this.screen, "ini", new DataTable(StringBundle.EMPTY));
		call("takeFacts", types, data, null, true, "2.0");
		assertEquals("2.0", TestObjects.get(this.screen, "dataVersion"));
		call("takeFacts", types, new SharedDataSource(null), null, true, "1.27");
		assertEquals("2.0", TestObjects.get(this.screen, "dataVersion"));
	}

	@Test
	void aMapSavedWhileTheDataIsBeingOpenedWaitsForItsList() throws Exception {
		call("readMaps", new Class<?>[0]);
		call("readCampaigns", new Class<?>[0]);
		assertNull(TestObjects.get(this.screen, "maps"));
	}
}
