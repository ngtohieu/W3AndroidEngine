package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPool;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

/** Whatever the data of a unit type leave out or set, its selected unit has a name and its life in the panel. */
class UnitDataPanelTest {
	private static final String UNIT = "x001";
	private static final String HERO = "Xh01";
	private static final String BUILDING = "x0b1";

	private static final Class<?> BACKDROPS = Arrays.stream(MeleeUIInfoPanel.class.getDeclaredClasses())
			.filter(type -> type.getSimpleName().equals("InfoPanelIconBackdrops")).findFirst().get();

	@TempDir
	Path saves;

	private GestureEndTest.World world;
	private MeleeUI ui;
	private CSimulation game;
	private WarcraftData data;
	private UiFrameWriter writer;
	private int types;

	@BeforeEach
	void setUp() throws IOException {
		this.world = new GestureEndTest.World(this.saves, HudStage.Data.values()[0], TouchLayout.values()[0]);
		this.ui = this.world.ui;
		this.game = new StepBenchWorld(20).game;
		this.data = (WarcraftData) TestObjects.get(this.game.getUnitData(), "unitData");
		final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
		for (final Field field : AbilityDataUI.class.getDeclaredFields()) {
			if (Map.class.isAssignableFrom(field.getType())) {
				TestObjects.set(pictures, field.getName(), new HashMap<>());
			}
		}
		this.writer = new UiFrameWriter(pictures, new FrameTemplateEnvironment(), new DataTable(StringBundle.EMPTY),
				null, 0);
		frames();
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	/** The frames of the panel itself; those of the interface are there. */
	private void frames() {
		this.ui.simpleHeroLevelBar = new SimpleStatusBarFrame("level", null, true, true, 3);
		final MeleeUIInfoPanel panel = this.ui.infoPanel;
		for (final Field field : MeleeUIInfoPanel.class.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()
					|| (TestObjects.get(panel, field.getName()) != null)) {
				continue;
			}
			if (field.getType() == StringFrame.class) {
				TestObjects.set(panel, field.getName(), this.ui.rootFrame.createStringFrame(field.getName(),
						this.ui.rootFrame, Color.WHITE, TextJustify.LEFT, TextJustify.MIDDLE, 0.01f));
			}
			else if (field.getType() == TextureFrame.class) {
				TestObjects.set(panel, field.getName(), new TextureFrame(field.getName(), null, false, null));
			}
			else if (field.getType() == SimpleFrame.class) {
				TestObjects.set(panel, field.getName(), new SimpleFrame(field.getName(), null));
			}
		}
		final Texture icon = TestObjects.allocate(Texture.class);
		TestObjects.set(icon, "data", Proxy.newProxyInstance(TextureData.class.getClassLoader(),
				new Class<?>[] { TextureData.class }, (proxy, method, args) -> 64));
		for (final String pictures : new String[] { "damageBackdrops", "damageBackdropsNeutral", "defenseBackdrops",
				"defenseBackdropsNeutral" }) {
			final Object backdrops = TestObjects.allocate(BACKDROPS);
			final Texture[] textures = new Texture[16];
			Arrays.fill(textures, icon);
			TestObjects.set(backdrops, "damageBackdropTextures", textures);
			TestObjects.set(panel, pictures, backdrops);
		}
		TestObjects.set(panel, "cargoUnitFrames", new MultiSelectionIcon[0]);
		TestObjects.set(panel, "cargoBackdrop", new UIFrame[0]);
	}

	/** @param fields names and values the type has instead of its parent's */
	private CUnit unit(final String parent, final String... fields) {
		final String id = parent.charAt(0) + "z" + (10 + this.types++);
		this.data.cloneUnit(parent, id);
		for (int i = 0; i < fields.length; i += 2) {
			this.data.get(id).setField(fields[i], fields[i + 1]);
		}
		return this.game.createUnit(War3ID.fromString(id), 0, 1000, 1000, 0);
	}

	private void select(final CUnit unit, final RenderUnit expected) {
		final SimFrame frame = new SimFrame();
		new SimFrameWriter(new SimFrameRing(SimFrameRing.DEFAULT_CAPACITY, new RenderEventPool()), 0).write(this.game, frame);
		TestObjects.set(this.world, "frame", frame);
		final UiFrameState state = new UiFrameState();
		this.writer.setSelection(new long[] { UiFrameWriter.unitKey(unit.getHandleId(), unit.getCreationSerial()) }, 1,
				unit.getHandleId());
		this.writer.write(this.game, state, 0);
		this.world.viewer.uiFrameSource().present(state);
		final RenderUnit shown = (RenderUnit) this.world.things.get("own");
		TestObjects.set(shown, "simulationUnit", unit);
		this.ui.selectedUnits = new ArrayList<>(Arrays.asList(shown));
		this.ui.input.selectUnit(null);
		this.ui.input.selectUnit(shown);
		assertSame(expected, this.ui.selectedUnit, "the unit the panel is of");
	}

	private void shows(final CUnit unit, final String name, final String life) {
		select(unit, (RenderUnit) this.world.things.get("own"));
		assertEquals(name, this.ui.simpleNameValue.getText());
		assertEquals(life, this.ui.unitLifeText.getText());
		assertTrue(this.ui.simpleInfoPanelUnitDetail.isVisible());
	}

	@Test
	void aTypeWithoutHitPointsKeepsItsPanel() {
		shows(unit(UNIT, "HP", "0"), "Bench Soldier", "0 / 0");
	}

	@Test
	void aTypeWhoseHitPointsComeFromAnUpgradeOrAnItemHasThem() {
		final CUnit unit = unit(UNIT, "HP", "0");
		unit.addMaxLifeRelative(this.game, 250);
		shows(unit, "Bench Soldier", "250 / 250");
	}

	@Test
	void aHeroWithoutHitPointsHasThoseOfItsStrength() {
		shows(unit(HERO, "HP", "0", "Propernames", "First", "nameCount", "1"), "First", "550 / 550");
	}

	@Test
	void missingTextsEmptyNothingElse() {
		shows(unit(UNIT, "Name", ""), "", "900 / 900");
		shows(unit(UNIT, "EditorSuffix", "(dummy)", "Tip", "", "Ubertip", "", "Art", ""), "Bench Soldier", "900 / 900");
		for (final String names : new String[] { "", ",", " " }) {
			final CUnit hero = unit(HERO, "Propernames", names, "nameCount", "0");
			shows(hero, hero.getHeroData().getProperName(), "4550 / 4550");
		}
	}

	@Test
	void theFlagsOfAHerosPlacesLeaveThePanel() {
		shows(unit(HERO, "hideHeroBar", "1", "hideHeroMinimap", "1", "hideHeroDeathMsg", "1", "hideOnMinimap", "1",
				"Propernames", "First", "nameCount", "1"), "First", "4550 / 4550");
	}

	@Test
	void aHeroWithoutAttributesHasItsPanel() {
		shows(unit(HERO, "STR", "", "AGI", "-", "INT", "0", "STRplus", "", "AGIplus", "", "INTplus", "", "Primary", "_",
				"heroAbilList", "", "Propernames", "First", "nameCount", "1"), "First", "4000 / 4000");
	}

	@Test
	void raceLevelBuildTimeAndArmourOfNoKindLeaveThePanel() {
		for (final String[] fields : new String[][] { { "race", "" }, { "race", "unknown" }, { "race", "_" },
				{ "level", "0" }, { "level", "" }, { "bldtm", "0" }, { "defType", "" }, { "defType", "_" },
				{ "type", "_" }, { "movetp", "" }, { "movetp", "_" }, { "weapsOn", "0" }, { "atkType1", "" },
				{ "weapTp1", "" }, { "targType", "" }, { "unitClass", "" }, { "manaN", "" }, { "regenHP", "-1" } }) {
			shows(unit(UNIT, fields), "Bench Soldier", "900 / 900");
		}
	}

	@Test
	void aBuildingHasItsPanelWhateverItMakes() {
		shows(unit(BUILDING), "Bench Hall", "1500 / 1500");
		shows(unit(UNIT, "isbldg", "1"), "Bench Soldier", "900 / 900");
		shows(unit(BUILDING, "bldtm", "0", "race", "", "level", "0", "Trains", "", "Name", ""), "", "1500 / 1500");
	}

	/** Measured: the panel of an invulnerable building has its name and no life. */
	@Test
	void anInvulnerableBuildingHasItsName() {
		final CUnit building = unit(BUILDING);
		building.setInvulnerable(this.game, true);
		shows(building, "Bench Hall", "");
	}

	/** A unit that was killed is no longer shown, whatever its life was. */
	@Test
	void aKilledUnitLosesItsPanel() {
		final CUnit unit = unit(UNIT);
		unit.kill(this.game);
		select(unit, null);
		assertEquals("", this.ui.simpleNameValue.getText());
	}
}
