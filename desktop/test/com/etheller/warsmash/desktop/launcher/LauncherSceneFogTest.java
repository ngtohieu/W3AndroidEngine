package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.GlueBackdropRenderer;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.ScenePlacement;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.Scene;
import com.hiveworkshop.rms.parsers.mdlx.MdlxCamera;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The live scenes behind the launcher's pages have the fog of the skin the launcher shows, over the same game data. */
class LauncherSceneFogTest {
	private static final String OLD_FOG = "[MenuZFog]\nStyle=0\nStart=1000\nEnd=5000\nDensity=0.5\n"
			+ "Color=255,10,20,30\n";
	private static final String NEW_FOG = "[ReforgedMenuZFog]\nStyle=0\nStart=2000\nEnd=6000\nDensity=0.4\n"
			+ "Color=255,40,50,60\nHeightStart=-50\nHeightEnd=600\nLinearStart=300\nLinearEnd=7000\n"
			+ "MaxLinearDensity=0.8\nDrawOverSky=1\n";

	@TempDir
	Path temp;
	private final int gameVersion = WarsmashConstants.GAME_VERSION;
	private Runnable restoreDriver;
	private LauncherScreen launcher;
	private DataSource data;

	@BeforeEach
	void open() throws IOException {
		GdxNativesLoader.load();
		this.restoreDriver = new NoDrawing().install();
		file("UI/war3skins.txt", "[Main]\nSkins=Human\n[Default]\nGlueSpriteLayerBackground=UI\\Glues\\Main.mdx\n[Human]\n"
				.getBytes(StandardCharsets.UTF_8));
		for (final String strings : new String[] { "UI/WorldEditStrings.txt", "UI/WorldEditGameStrings.txt" }) {
			file(strings, "[WorldEditStrings]\n".getBytes(StandardCharsets.UTF_8));
		}
		file("UI/MiscData.txt", (OLD_FOG + NEW_FOG).getBytes(StandardCharsets.UTF_8));
		final MdlxModel model = new MdlxModel();
		final MdlxSequence stand = new MdlxSequence();
		stand.name = "Stand";
		stand.interval = new long[] { 0, 1000 };
		model.sequences.add(stand);
		final MdlxCamera camera = new MdlxCamera();
		camera.name = "Camera";
		model.cameras.add(camera);
		final ByteBuffer bytes = model.saveMdx();
		final byte[] mdx = new byte[bytes.remaining()];
		bytes.get(mdx);
		file("UI/Glues/Main.mdx", mdx);
		this.data = new FolderDataSource(this.temp);
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream("[Emulator]\nMaxPlayers=16\nGameVersion=1\n"
				.getBytes(StandardCharsets.UTF_8)), true);
		this.launcher = TestObjects.allocate(LauncherScreen.class);
		TestObjects.set(this.launcher, "ini", ini);
		TestObjects.set(this.launcher, "data", this.data);
		TestObjects.set(this.launcher, "board", new LauncherBoard(false));
		TestObjects.set(this.launcher, "sceneKeys", new String[GlueBackdropRenderer.LAYERS]);
		TestObjects.set(this.launcher, "shownScenes", new GlueBackdropRenderer.Request[GlueBackdropRenderer.LAYERS]);
		TestObjects.set(this.launcher, "preferences", new DesktopStore((Preferences) Proxy.newProxyInstance(
				Preferences.class.getClassLoader(), new Class<?>[] { Preferences.class },
				(proxy, method, args) -> method.getName().equals("getBoolean") ? args[1] : null)));
	}

	@AfterEach
	void close() {
		WarsmashConstants.GAME_VERSION = this.gameVersion;
		this.restoreDriver.run();
	}

	private void file(final String path, final byte[] bytes) throws IOException {
		final Path file = this.temp.resolve(path);
		Files.createDirectories(file.getParent());
		Files.write(file, bytes);
	}

	private void skin(final boolean reforged) {
		final LauncherArt art = TestObjects.allocate(LauncherArt.class);
		TestObjects.set(art, "reforged", reforged);
		TestObjects.set(this.launcher, "art", art);
	}

	/** Shows a page's scene as the launcher does and gives the fog it is drawn with. */
	private FogSettings shown(final FogSettings own) throws InterruptedException {
		TestObjects.call(this.launcher, "startRenderer", new Class<?>[0]);
		TestObjects.call(this.launcher, "liveScene",
				new Class<?>[] { int.class, String.class, String.class, FogSettings.class, int.class, ScenePlacement.class,
						File.class },
				0, "GlueSpriteLayerBackground", null, own, 0, TestObjects.allocate(ScenePlacement.class), null);
		final GlueBackdropRenderer renderer = (GlueBackdropRenderer) TestObjects.get(this.launcher, "renderer");
		final Object layer = ((Object[]) TestObjects.get(renderer, "layers"))[0];
		renderer.render();
		for (int i = 0; (i < 1000) && (TestObjects.get(layer, "instance") == null); i++) {
			assertEquals(false, TestObjects.get(renderer, "dataFailed"));
			assertEquals(false, TestObjects.get(layer, "failed"));
			Thread.sleep(10);
			renderer.render();
		}
		assertNotNull(TestObjects.get(layer, "instance"));
		return ((Scene) TestObjects.get(layer, "scene")).fogSettings;
	}

	private static void assertFog(final FogSettings fog, final float start, final float end, final float cap,
			final float heightMin, final float heightMax, final float red, final boolean reforged) {
		assertEquals(start, fog.start);
		assertEquals(end, fog.end);
		assertEquals(cap, fog.maxOpacity);
		assertEquals(heightMin, fog.heightMin);
		assertEquals(heightMax, fog.heightMax);
		assertEquals(red / 255f, fog.color.r);
		assertEquals(reforged, fog.drawOverSky);
		assertEquals(reforged, fog.squaredFalloff);
	}

	@Test
	void theReforgedSkinHasTheMenuFogOfItsOwn() throws Exception {
		skin(true);
		assertFog(shown(null), 300, 7000, 0.8f, -50, 600, 40, true);
	}

	@Test
	void theClassicSkinKeepsTheMenuFog() throws Exception {
		skin(false);
		assertFog(shown(null), 1000, 5000, 1, 0, 0, 10, false);
	}

	@Test
	void aSkinChosenWhileTheSceneIsShownBringsItsFog() throws Exception {
		skin(false);
		shown(null);
		skin(true);
		assertFog(shown(null), 300, 7000, 0.8f, -50, 600, 40, true);
		skin(false);
		assertFog(shown(null), 1000, 5000, 1, 0, 0, 10, false);
	}

	@Test
	void aCampaignsNewerFieldsCountInTheReforgedSkin() throws Exception {
		final DataTable campaign = new DataTable(StringBundle.EMPTY);
		campaign.readTXT(new ByteArrayInputStream(("[Human]\nStyle=0\nStart=1500\nEnd=5500\nColor=255,70,1,2\n"
				+ "LinearStart=400\nLinearEnd=900\nMaxLinearDensity=0.6\nHeightStart=5\nHeightEnd=70\nDrawOverSky=1\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		final FogSettings own = FogSettings.parseScene(campaign.get("Human"), 0);
		skin(true);
		assertFog(shown(own), 400, 900, 0.6f, 5, 70, 70, true);
	}

	@Test
	void aCampaignsNewerFieldsDoNotCountInTheClassicSkin() throws Exception {
		final DataTable campaign = new DataTable(StringBundle.EMPTY);
		campaign.readTXT(new ByteArrayInputStream(("[Human]\nStyle=0\nStart=1500\nEnd=5500\nColor=255,70,1,2\n"
				+ "LinearStart=400\nLinearEnd=900\n").getBytes(StandardCharsets.UTF_8)), true);
		skin(false);
		assertFog(shown(FogSettings.parseScene(campaign.get("Human"), 0)), 1500, 5500, 1, 0, 0, 70, false);
	}
}
