package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;

/** The terrain fog a map information file gives. */
class FogSettingsTest {
	private static final float[] Z_RANGE = { 3000, 5000 };
	private static final short[] ORANGE_STORED = { 0x19, 0x5e, 0xaf, 0xff };
	private static final float[] NO_HEIGHT = { 0, 0 };
	private static final float[] NO_LINEAR = { 10000, 10000 };

	private static FogSettings map(final int format, final int style, final float density, final float[] heightRange,
			final float[] linearRange, final float maxOpacity) {
		return FogSettings.ofMapInformation(format, style, Z_RANGE, density, ORANGE_STORED, heightRange, linearRange,
				maxOpacity, false);
	}

	@Test
	void olderMapsTakeTheirFogFromTheScriptAlone() {
		assertNull(map(25, 1, 0.5f, NO_HEIGHT, NO_LINEAR, 1));
		assertNull(map(31, 2, 0.5f, NO_HEIGHT, NO_LINEAR, 1));
		assertNull(map(39, 0, 0.5f, NO_HEIGHT, NO_LINEAR, 1));
		assertNull(map(39, 7, 0.5f, NO_HEIGHT, NO_LINEAR, 1));
	}

	@Test
	void theDensityIsPerWorldUnitAndTheColourIsStoredBlueFirst() {
		final FogSettings fog = map(39, 2, 0.5f, NO_HEIGHT, NO_LINEAR, 1);
		assertNotNull(fog);
		assertEquals(FogStyle.EXPONENTIAL_1, fog.style);
		assertEquals(0.5f, fog.density);
		assertEquals(0xaf / 255f, fog.color.r);
		assertEquals(0x5e / 255f, fog.color.g);
		assertEquals(0x19 / 255f, fog.color.b);
		assertEquals(1f, fog.color.a);
	}

	@Test
	void theUnsetLinearRangeKeepsTheZRange() {
		final FogSettings fog = map(39, 1, 0.5f, NO_HEIGHT, NO_LINEAR, 1);
		assertEquals(FogStyle.LINEAR, fog.style);
		assertEquals(3000f, fog.start);
		assertEquals(5000f, fog.end);
	}

	@Test
	void theHeightStyleTakesTheLinearRangeAndTheHeightPair() {
		final FogSettings fog = map(39, 4, 0.5f, new float[] { 0, 500 }, new float[] { 200, 1000 }, 1);
		assertEquals(FogStyle.HEIGHT, fog.style);
		assertEquals(200f, fog.start);
		assertEquals(1000f, fog.end);
		assertEquals(0f, fog.heightMin);
		assertEquals(500f, fog.heightMax);
	}

	@Test
	void theRampedExponentialStyles() {
		assertEquals(FogStyle.RAMPED_EXPONENTIAL_1, map(39, 5, 1, NO_HEIGHT, NO_LINEAR, 1).style);
		assertEquals(FogStyle.RAMPED_EXPONENTIAL_2, map(39, 6, 1, NO_HEIGHT, NO_LINEAR, 1).style);
	}

	@Test
	void theOpacityCapOutsideZeroToOneIsNoCap() {
		assertEquals(0.5f, map(39, 1, 0.5f, NO_HEIGHT, NO_LINEAR, 0.5f).maxOpacity);
		assertEquals(1f, map(39, 1, 0.5f, NO_HEIGHT, NO_LINEAR, 0).maxOpacity);
		assertEquals(1f, map(39, 1, 0.5f, NO_HEIGHT, NO_LINEAR, 2).maxOpacity);
	}

	private static DataTable data(final String text) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static final String OLD = "[MenuZFog]\nStyle=0,1\nStart=100,200\nEnd=3000,4000\nDensity=0.5,0.25\n"
			+ "Color=255,10,20,30,255,40,50,60\n";
	private static final String NEW = "[ReforgedMenuZFog]\nStyle=0\nStart=1000\nEnd=5000\nDensity=0.4\n"
			+ "Color=255,255,255,255\nHeightStart=-50\nHeightEnd=600\nLinearStart=0\nLinearEnd=7000\n"
			+ "MaxLinearDensity=0.8\nDrawOverSky=1\n";

	private static FogSettings scene(final FogSettings fog, final boolean reforged) {
		final FogSettings scene = new FogSettings();
		scene.takeSceneFog(fog, reforged);
		return scene;
	}

	private static void assertFog(final FogSettings fog, final float start, final float end, final float cap,
			final float heightMin, final float heightMax, final boolean overSky) {
		assertEquals(start, fog.start);
		assertEquals(end, fog.end);
		assertEquals(cap, fog.maxOpacity);
		assertEquals(heightMin, fog.heightMin);
		assertEquals(heightMax, fog.heightMax);
		assertEquals(overSky, fog.drawOverSky);
	}

	@Test
	void aSceneBlockWithoutTheNewerFieldsIsAsBefore() throws IOException {
		final FogSettings fog = FogSettings.parseScene(data(OLD).get("MenuZFog"), 1);
		for (final boolean reforged : new boolean[] { false, true }) {
			final FogSettings scene = scene(fog, reforged);
			assertEquals(FogStyle.EXPONENTIAL_1, scene.style);
			assertEquals(0.25f, scene.density);
			assertEquals(new Color(40 / 255f, 50 / 255f, 60 / 255f, 1), scene.color);
			assertEquals(reforged, scene.squaredFalloff);
			assertFog(scene, 200, 4000, 1, 0, 0, false);
		}
	}

	@Test
	void theNewerFieldsCountForTheReforgedGraphicsAlone() throws IOException {
		final FogSettings fog = FogSettings.parseScene(data(NEW).get("ReforgedMenuZFog"), 1);
		assertEquals(FogStyle.LINEAR, fog.style);
		assertFog(scene(fog, true), 0, 7000, 0.8f, -50, 600, true);
		assertFog(scene(fog, false), 1000, 5000, 1, 0, 0, false);
	}

	@Test
	void anUnsetLinearRangeAndACapOutsideZeroToOneAreIgnored() throws IOException {
		final String block = "[MenuZFog]\nStyle=0\nStart=1000\nEnd=5000\n";
		for (final String unset : new String[] { "LinearStart=10000\nLinearEnd=10000\n", "MaxLinearDensity=1\n",
				"MaxLinearDensity=0\n", "MaxLinearDensity=3\n", "LinearStart=-20\nLinearEnd=-10\n" }) {
			assertFog(scene(FogSettings.parseScene(data(block + unset).get("MenuZFog"), 0), true), 1000, 5000, 1, 0, 0,
					false);
		}
	}

	@Test
	void theReforgedGraphicsHaveAMenuBlockOfTheirOwn() throws IOException {
		final DataTable both = data(OLD + NEW);
		assertSame(both.get("ReforgedMenuZFog"), FogSettings.menuFogOf(both, true));
		assertSame(both.get("MenuZFog"), FogSettings.menuFogOf(both, false));
		final DataTable old = data(OLD);
		assertSame(old.get("MenuZFog"), FogSettings.menuFogOf(old, true));
		assertNull(FogSettings.menuFogOf(data("[Other]\nA=1\n"), true));
	}

	@Test
	void campaignScreensHaveTheNewerFieldsUnderTheirOwnNames() throws IOException {
		final String campaign = "[Human]\nHeader=A\nName=B\nBackgroundFogStyle=0\nBackgroundFogColor=255,1,2,3\n"
				+ "BackgroundFogDensity=0.5\nBackgroundFogStart=1000\nBackgroundFogEnd=5000\n";
		final FogSettings old = new CampaignMenuData(data(campaign).get("Human")).getBackgroundFogSettings();
		assertFog(scene(old, true), 1000, 5000, 1, 0, 0, false);
		final FogSettings fog = new CampaignMenuData(data(campaign + "BackgroundFogHeightStart=5\n"
				+ "BackgroundFogHeightEnd=70\nBackgroundFogLinearStart=300\nBackgroundFogLinearEnd=900\n"
				+ "BackgroundFogMaxLinearDensity=0.6\nBackgroundFogDrawOverSky=1\n").get("Human")).getBackgroundFogSettings();
		assertFog(scene(fog, true), 300, 900, 0.6f, 5, 70, true);
		assertFog(scene(fog, false), 1000, 5000, 1, 0, 0, false);
	}

	@Test
	void theDrawOverSkyFlagIsKept() {
		assertTrue(FogSettings.ofMapInformation(39, 1, Z_RANGE, 0, ORANGE_STORED, NO_HEIGHT, NO_LINEAR, 1,
				true).drawOverSky);
		assertFalse(map(39, 1, 0, NO_HEIGHT, NO_LINEAR, 1).drawOverSky);
	}
}
