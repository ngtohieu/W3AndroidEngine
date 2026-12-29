package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.SCREENS;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.SLACK;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.outside;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.HeroSystemsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CEquipmentType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The windows of the selected hero and the buttons that open them. */
class HeroPanelsTest {
	private static final float FINGER_DP = 40;
	private static final int TALENTS = 0;
	private static final int TALENT_ABILITY = 501;
	private static final int EQUIPMENT = 1;
	private static final int BACKPACK = 2;
	private static final int INVENTORY = 502;
	private static final int STOWED = HeroSystemsModel.STOWED;
	private static final int WORN = HeroSystemsModel.WORN;

	@TempDir
	Path saves;

	private static Consumer<HeroSystemsModel> talents(final int tiers, final int entries, final int points,
			final int... chosen) {
		return model -> {
			model.talentTiers = tiers;
			model.talentAbility = TALENT_ABILITY;
			model.talentPoints = points;
			model.talentOpenTier = chosen.length;
			model.talentEntries = new int[tiers];
			model.talentChoice = new int[tiers];
			model.talentIcons = new String[tiers * HeroSystemsModel.TALENT_ENTRIES];
			model.talentNames = new String[model.talentIcons.length];
			model.talentTips = new String[model.talentIcons.length];
			for (int tier = 0; tier < tiers; tier++) {
				model.talentEntries[tier] = entries;
				model.talentChoice[tier] = tier < chosen.length ? chosen[tier] : -1;
				for (int entry = 0; entry < entries; entry++) {
					final int at = (tier * HeroSystemsModel.TALENT_ENTRIES) + entry;
					model.talentIcons[at] = InterfaceStage.ICON;
					model.talentNames[at] = "Talent " + tier + "." + entry;
					model.talentTips[at] = "What it does";
				}
			}
		};
	}

	private static Consumer<HeroSystemsModel> equipment(final int places, final int lockedUntil, final int slots) {
		return model -> {
			model.equipmentPlaces = places;
			model.equipmentLockedUntil = lockedUntil;
			model.equipmentIcon = InterfaceStage.ICON;
			model.heroIcon = InterfaceStage.ICON;
			model.heroName = "Hero";
			model.inventoryAbility = INVENTORY;
			model.slots = slots;
		};
	}

	private static Consumer<HeroSystemsModel> backpack(final int places, final int slots) {
		return equipment(8, 0, slots).andThen(model -> {
			model.backpackPlaces = places;
			model.backpackIcon = InterfaceStage.ICON;
			final int all = STOWED + places;
			model.itemHandle = new int[all];
			model.itemCharges = new int[all];
			model.itemType = new CEquipmentType[all];
			model.itemUsable = new boolean[all];
			model.itemStowable = new boolean[all];
			model.itemIcon = new String[all];
			model.itemName = new String[all];
			model.itemTip = new String[all];
		});
	}

	/** An item with the handle at the place; 0 takes it away. */
	private static void item(final GameWindows windows, final int place, final int handle, final CEquipmentType type,
			final boolean usable) {
		final HeroSystemsModel model = windows.hud.stage.ui.commands.frameState(false).heroSystems;
		model.itemHandle[place] = handle;
		model.itemType[place] = type;
		model.itemUsable[place] = usable;
		model.itemStowable[place] = true;
		model.itemIcon[place] = InterfaceStage.ICON;
		model.itemName[place] = "Item " + handle;
		model.itemTip[place] = "An item";
		windows.hud.stage.ui.heroPanels.update();
	}

	private HudStage hud(final int[] screen, final int size, final HudStage.Data data, final boolean arena)
			throws IOException {
		return new HudStage(screen[0], screen[1], size, data, arena, 3, WindowFrames.all(0.4f));
	}

	private interface Check {
		void on(GameWindows windows, String at);
	}

	private void everywhere(final Check check) throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int[] screen : SCREENS) {
					for (final int size : new int[] { 80, 100, 150 }) {
						try (GameWindows windows = new GameWindows(hud(screen, size, data, arena), 2, this.saves)) {
							check.on(windows, " at " + screen[0] + "x" + screen[1] + ", " + size + " %, " + data
									+ (arena ? ", Hero Arena" : ""));
						}
					}
				}
			}
		}
	}

	/** All of the window is on the screen, off the minimap, and large enough for a finger. */
	private static void usable(final GameWindows windows, final List<GameWindows.Control> controls, final String at,
			final Set<String> faults) {
		final Rectangle window = windows.place(windows.hud.stage.ui.heroPanels.getFrame());
		if (outside(windows.hud.screen(), window) > SLACK) {
			faults.add("window " + window + at);
		}
		final float[] corner = new float[2];
		// the usual console's, as it is drawn on the whole design of 1600 by 1200
		final Rectangle minimap = windows.hud.stage.ui.arenaMinimapFrame(corner)
				? new Rectangle(-1, -1, corner[0] + 1, corner[1] + 1)
				: new Rectangle(0.0094f, 0.0069f, 0.1394f, 0.1381f);
		if (overlap(window, minimap) > SLACK) {
			faults.add("window " + window + " over the minimap " + minimap + at);
		}
		for (int i = 0; i < controls.size(); i++) {
			final GameWindows.Control a = controls.get(i);
			fingerSized(windows, a.name, a.at, at, faults);
			if (outside(window, a.at) > SLACK) {
				faults.add(a.name + " out of the window" + at);
			}
			for (int k = 0; k < i; k++) {
				if (overlap(a.at, controls.get(k).at) > SLACK) {
					faults.add(a.name + " over " + controls.get(k).name + at);
				}
			}
		}
	}

	private static float overlap(final Rectangle a, final Rectangle b) {
		return Math.min(Math.min(a.x + a.width, b.x + b.width) - Math.max(a.x, b.x),
				Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y));
	}

	private static void fingerSized(final GameWindows windows, final String name, final Rectangle at, final String where,
			final Set<String> faults) {
		final float pixels = (at.height * Gdx.graphics.getHeight()) / windows.hud.screen().height;
		if (((pixels / Gdx.graphics.getDensity()) < FINGER_DP) || (Math.abs(at.width - at.height) > 0.002f)) {
			faults.add(name + " is " + at + where);
		}
	}

	@Test
	void theTalentsFitOnEveryScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((windows, at) -> {
			for (final int tiers : new int[] { 1, 5, 20 }) {
				if (windows.hud.stage.ui.heroPanels.isVisible()) {
					windows.hud.stage.ui.heroPanels.close();
				}
				usable(windows, windows.heroPanel(TALENTS, talents(tiers, 4, 1, 0)), " with " + tiers + " tiers" + at, faults);
			}
		});
		none(faults);
	}

	@Test
	void theEquipmentFitsOnEveryScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((windows, at) -> {
			for (final int slots : new int[] { 6, 9 }) {
				for (final int places : new int[] { 8, 9 }) {
					if (windows.hud.stage.ui.heroPanels.isVisible()) {
						windows.hud.stage.ui.heroPanels.close();
					}
					final List<GameWindows.Control> controls = windows.heroPanel(EQUIPMENT, equipment(places, 0, slots));
					assertEquals(places + slots + 2, controls.size());
					usable(windows, controls, " with " + places + " and " + slots + at, faults);
				}
			}
		});
		none(faults);
	}

	@Test
	void theBackpackFitsOnEveryScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((windows, at) -> {
			for (final int slots : new int[] { 6, 9 }) {
				for (final int places : new int[] { 1, 30, 200 }) {
					if (windows.hud.stage.ui.heroPanels.isVisible()) {
						windows.hud.stage.ui.heroPanels.close();
					}
					final List<GameWindows.Control> controls = windows.heroPanel(BACKPACK, backpack(places, slots));
					assertTrue(controls.size() >= (slots + 2), at);
					usable(windows, controls, " with " + places + " and " + slots + at, faults);
				}
			}
		});
		none(faults);
	}

	@Test
	void theButtonsLieOverNothing() throws IOException {
		for (int kind = 0; kind <= BACKPACK; kind++) {
			buttonLiesOverNothing(kind);
		}
	}

	private void buttonLiesOverNothing(final int kind) throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((windows, at) -> {
			windows.heroPanel(kind, talents(3, 3, 1).andThen(backpack(30, 6)));
			windows.hud.stage.ui.heroPanels.close();
			windows.hud.setUnscaled(false);
			windows.hud.stage.ui.heroPanels.update();
			final HeroPanelIcon button = windows.heroPanelButton(kind);
			assertTrue(button.isVisibleOnScreen(), at);
			final Rectangle place = windows.place(button);
			fingerSized(windows, "button", place, at, faults);
			if (outside(windows.hud.screen(), place) > SLACK) {
				faults.add("button off the screen" + at);
			}
			for (final HudStage.Part part : windows.hud.parts()) {
				if (part.touchable && (overlap(place, part.at) > SLACK)) {
					faults.add("button " + place + " over " + part.name + part.at + at);
				}
			}
		});
		none(faults);
	}

	private GameFingers fingers(final boolean arena) throws IOException {
		return new GameFingers(new GameWindows(hud(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, arena), 2,
				this.saves), arena ? TouchLayout.HERO_ARENA : TouchLayout.SMART);
	}

	private static void tap(final GameFingers fingers, final UIFrame frame) {
		final float[] at = fingers.middle(fingers.windows.place(frame));
		fingers.down(1, at);
		fingers.up(1, at);
		fingers.pass(600);
	}

	private static UIFrame place(final GameFingers fingers, final int index) {
		return ((List<HeroPanelIcon>) TestObjects.get(fingers.ui.heroPanels, "places")).get(index);
	}

	private static String chosen(final int tier, final int entry) {
		return "issueImmediateOrder[" + HudStage.FIRST_HERO + ", " + TALENT_ABILITY + ", "
				+ OrderIds.talentChoice(tier, entry) + ", false]";
	}

	@Test
	void aTapChoosesAnEntryOfTheOpenTierAlone() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			final GameWindows windows = fingers.windows;
			windows.heroPanel(TALENTS, talents(3, 3, 1, 2));
			assertTrue(((HeroPanelIcon) place(fingers, 2)).isHighlighted());
			assertFalse(((HeroPanelIcon) place(fingers, 1)).isHighlighted());
			assertEquals(1, ((HeroPanelIcon) place(fingers, 4)).getLight());
			assertTrue(((HeroPanelIcon) place(fingers, 7)).getLight() < 1);
			for (final int at : new int[] { 0, 2, 7 }) {
				tap(fingers, place(fingers, at));
			}
			assertEquals(List.of(), windows.commands);
			tap(fingers, place(fingers, 4));
			assertEquals(List.of(chosen(1, 1)), windows.commands);
			windows.heroPanel(TALENTS, talents(3, 3, 0, 2));
			tap(fingers, place(fingers, 4));
			assertEquals(1, windows.commands.size());
		}
	}

	@Test
	void anEntryTellsOfItsAbility() throws IOException {
		try (GameWindows windows = new GameWindows(hud(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, false), 2,
				this.saves)) {
			windows.heroPanel(TALENTS, talents(2, 2, 1));
			final HeroPanelIcon icon = ((List<HeroPanelIcon>) TestObjects.get(windows.hud.stage.ui.heroPanels, "places"))
					.get(3);
			assertEquals("Talent 1.1", icon.getToolTip());
			assertEquals("What it does", icon.getUberTip());
		}
	}

	@Test
	void theButtonIsPressedWithAFinger() throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			try (GameFingers fingers = fingers(arena)) {
				final GameWindows windows = fingers.windows;
				windows.heroPanel(TALENTS, talents(3, 3, 1));
				tap(fingers, (UIFrame) TestObjects.get(fingers.ui.heroPanels, "close"));
				assertFalse(fingers.ui.heroPanels.isVisible());
				windows.hud.setUnscaled(false);
				fingers.ui.heroPanels.update();
				tap(fingers, windows.heroPanelButton(TALENTS));
				assertTrue(fingers.ui.heroPanels.isVisible());
			}
		}
	}

	@Test
	void backAndEscapeCloseTheWindow() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			final GameWindows windows = fingers.windows;
			windows.heroPanel(TALENTS, talents(3, 3, 1));
			assertTrue(fingers.ui.isBackTaken());
			assertTrue(fingers.ui.input.keyDown(Input.Keys.ESCAPE));
			assertFalse(fingers.ui.heroPanels.isVisible());
			assertFalse(fingers.ui.heroPanels.getFrame().isVisible());
			assertFalse(fingers.ui.isBackTaken());
		}
	}

	@Test
	void theGameMenuClosesTheWindow() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			fingers.windows.menu();
			fingers.windows.heroPanel(TALENTS, talents(3, 3, 1));
			fingers.windows.openMenu();
			assertFalse(fingers.ui.heroPanels.isVisible());
		}
	}

	@Test
	void nothingIsShownForAHeroWithoutThemOrAnotherUnit() throws IOException {
		try (GameWindows windows = new GameWindows(hud(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, false), 2,
				this.saves)) {
			windows.heroPanel(TALENTS, talents(3, 3, 1));
			assertTrue(windows.heroPanelButton(TALENTS).isVisible());
			windows.selectHero(HudStage.FIRST_HERO + 1);
			windows.hud.stage.ui.heroPanels.update();
			assertFalse(windows.hud.stage.ui.heroPanels.isVisible());
			assertFalse(windows.heroPanelButton(TALENTS).isVisible());
			windows.selectHero(HudStage.FIRST_HERO);
			windows.hud.stage.ui.heroPanels.update();
			assertTrue(windows.heroPanelButton(TALENTS).isVisible());
			windows.hud.stage.ui.commands.frameState(false).heroSystems.clear();
			windows.hud.stage.ui.heroPanels.update();
			assertFalse(windows.heroPanelButton(TALENTS).isVisible());
		}
	}

	/** What a text takes on the design where it is drawn. */
	private static Rectangle drawn(final GameWindows windows, final SingleStringFrame text, final boolean centered) {
		final Rectangle place = new Rectangle(windows.place(text));
		final float width = (new GlyphLayout((BitmapFont) TestObjects.get(text, "frameFont"),
				(String) TestObjects.get(text, "text")).width * windows.hud.screen().width)
				/ windows.hud.stage.viewport.getWorldWidth();
		place.x += centered ? (place.width - width) / 2 : 0;
		place.width = width;
		return place;
	}

	private static void inItsPlace(final GameWindows windows, final String at, final Set<String> faults) {
		final HeroPanels panels = windows.hud.stage.ui.heroPanels;
		final Rectangle window = windows.place(panels.getFrame());
		final TreeMap<String, Rectangle> parts = new TreeMap<>();
		for (final String field : new String[] { "title", "info" }) {
			parts.put(field, drawn(windows, (SingleStringFrame) TestObjects.get(panels, field), false));
		}
		for (final GameWindows.Control control : windows.controls(panels.getFrame())) {
			parts.put(control.name, control.at);
		}
		for (final String field : new String[] { "places", "labels" }) {
			for (final HeroPanelIcon icon : (List<HeroPanelIcon>) TestObjects.get(panels, field)) {
				final SingleStringFrame label = (SingleStringFrame) TestObjects.get(icon, "label");
				if (icon.isVisible() && label.isVisible()) {
					parts.put(icon.getName() + " " + TestObjects.get(label, "text"), drawn(windows, label, true));
				}
			}
		}
		for (final Map.Entry<String, Rectangle> part : parts.entrySet()) {
			if (part.getValue().width > 0) {
				if (outside(window, part.getValue()) > SLACK) {
					faults.add(part.getKey() + " out of the window" + at);
				}
				for (final Map.Entry<String, Rectangle> other : parts.headMap(part.getKey()).entrySet()) {
					if (!part.getKey().startsWith(other.getKey()) && (overlap(part.getValue(), other.getValue()) > SLACK)) {
						faults.add(part.getKey() + " over " + other.getKey() + at);
					}
				}
			}
		}
	}

	@Test
	void theTextsOfEveryLanguageHaveTheirPlace() throws IOException {
		final FrameTemplateEnvironment words = new FrameTemplateEnvironment();
		GameUI.readTOCFile(new FolderDataSource(new File("../resources").toPath()), words,
				"UI\\FrameDef\\SmashFrameDef.toc");
		final String[] titles = { "SMASH_HERO_TALENTS", "SMASH_HERO_EQUIPMENT", "SMASH_HERO_BACKPACK", "Talents", "Equipment",
			"Backpack" };
		final Set<String> faults = new TreeSet<>();
		try {
			for (final String language : LauncherLanguage.codes()) {
				final DataTable ini = new DataTable(StringBundle.EMPTY);
				final Element section = new Element(GameLanguage.SECTION, ini);
				section.setField(GameLanguage.KEY_LOCALE, language);
				ini.put(GameLanguage.SECTION, section);
				GameLanguage.useInGame(ini);
				for (final int[] screen : SCREENS) {
					for (final int size : new int[] { 80, 150 }) {
						final HudStage hud = hud(screen, size, HudStage.Data.WIDE, false);
						((FrameTemplateEnvironment) TestObjects.get(hud.stage.root, "templates")).addAll(words);
						try (GameWindows windows = new GameWindows(hud, 2, this.saves)) {
							for (int kind = 0; kind <= BACKPACK; kind++) {
								for (final int slots : new int[] { 6, 9 }) {
									if (hud.stage.ui.heroPanels.isVisible()) {
										hud.stage.ui.heroPanels.close();
									}
									windows.heroPanel(kind, talents(20, 2, 1, 0).andThen(backpack(200, slots))
											.andThen(kind == EQUIPMENT ? equipment(9, 10, slots) : model -> {
											}));
									assertEquals(hud.stage.root.smashLanguageString(titles[kind]) != null
											? hud.stage.root.smashLanguageString(titles[kind]) : titles[kind + 3],
											TestObjects.get(TestObjects.get(hud.stage.ui.heroPanels, "title"), "text"), language);
									inItsPlace(windows, " in " + language + " at " + screen[0] + "x" + screen[1] + ", " + size
											+ " %, window " + kind + " with " + slots, faults);
								}
							}
						}
					}
				}
			}
		}
		finally {
			GameLanguage.useInGame(new DataTable(StringBundle.EMPTY));
		}
		none(faults);
	}

	/** Both windows have as many tiers and as many columns, so only the entries of each tier tell them apart. */
	@Test
	void theWindowGoesOverToAnotherHeroOfTheSelection() throws IOException {
		final Set<String> faults = new TreeSet<>();
		try (GameWindows windows = new GameWindows(hud(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, false), 2,
				this.saves)) {
			windows.heroPanel(TALENTS, talents(2, 3, 1).andThen(model -> model.talentEntries[1] = 1));
			usable(windows, windows.heroPanel(TALENTS, talents(2, 3, 1).andThen(model -> model.talentEntries[0] = 1)), "",
					faults);
			final HeroPanels panels = windows.hud.stage.ui.heroPanels;
			final HeroPanelIcon first = ((List<HeroPanelIcon>) TestObjects.get(panels, "places")).get(0);
			final HeroPanelIcon second = ((List<HeroPanelIcon>) TestObjects.get(panels, "places")).get(1);
			assertEquals(HeroSystemsModel.TALENT_ENTRIES, second.place);
			assertEquals(windows.place(first).x, windows.place(second).x, SLACK);
			assertTrue(windows.place(first).y > windows.place(second).y);

			windows.heroPanel(TALENTS, talents(20, 2, 1));
			final int open = 19;
			final HeroSystemsModel model = windows.hud.stage.ui.commands.frameState(false).heroSystems;
			talents(20, 2, 1, new int[open]).accept(model);
			model.unit = HudStage.FIRST_HERO + 1;
			windows.selectHero(model.unit);
			panels.update();
			assertTrue(((List<HeroPanelIcon>) TestObjects.get(panels, "places")).stream()
					.anyMatch(icon -> icon.isVisible() && (icon.place == (open * HeroSystemsModel.TALENT_ENTRIES))));
		}
		none(faults);
	}

	@Test
	void moreTiersThanFitHavePages() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			final GameWindows windows = fingers.windows;
			final int[] all = new int[12];
			windows.heroPanel(TALENTS, talents(20, 2, 1, all));
			final Set<Integer> shown = new TreeSet<>();
			for (int page = 0; page < 20; page++) {
				tap(fingers, (UIFrame) TestObjects.get(fingers.ui.heroPanels, "previous"));
			}
			for (int page = 0; page < 20; page++) {
				for (final HeroPanelIcon icon : (List<HeroPanelIcon>) TestObjects.get(fingers.ui.heroPanels, "places")) {
					if (icon.isVisible()) {
						shown.add(icon.place / HeroSystemsModel.TALENT_ENTRIES);
					}
				}
				tap(fingers, (UIFrame) TestObjects.get(fingers.ui.heroPanels, "next"));
			}
			assertEquals(20, shown.size());
		}
	}

	@Test
	void anOpenWindowInWhichNothingHappensLeavesNoGarbage() throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			try (GameFingers fingers = fingers(arena)) {
				fingers.windows.heroPanel(TALENTS, talents(20, 4, 1, 0));
				noGarbage(fingers, "talents");
				fingers.ui.heroPanels.close();
				fingers.windows.heroPanel(EQUIPMENT, equipment(8, 5, 6));
				item(fingers.windows, 0, 900, CEquipmentType.RING, true);
				fingers.ui.commands.frameState(false).heroSystems.itemCharges[0] = 3;
				noGarbage(fingers, "equipment");
				fingers.ui.heroPanels.close();
				fingers.windows.heroPanel(BACKPACK, backpack(30, 6));
				item(fingers.windows, STOWED + 1, 901, CEquipmentType.NONE, true);
				noGarbage(fingers, "backpack");
			}
		}
	}

	private static HeroPanelIcon itemPlace(final GameFingers fingers, final int place) {
		for (final HeroPanelIcon icon : (List<HeroPanelIcon>) TestObjects.get(fingers.ui.heroPanels, "places")) {
			if (icon.isVisible() && (icon.place == place)) {
				return icon;
			}
		}
		throw new IllegalStateException("no place " + place);
	}

	private static String moved(final int item, final int order) {
		return "issueTargetOrder[" + HudStage.FIRST_HERO + ", " + INVENTORY + ", " + order + ", " + item + ", false]";
	}

	private static String slot(final int item, final int slot) {
		return moved(item, OrderIds.itemDragFirst(false) + slot);
	}

	private static String worn(final int item, final int loadoutSlot) {
		return moved(item, OrderIds.equipItem(loadoutSlot));
	}

	/** The time between taps, as the window sees it. */
	private static void taps(final GameFingers fingers, final long millisApart) {
		final long[] now = new long[1];
		TestObjects.set(fingers.ui.heroPanels, "clock", (LongSupplier) () -> now[0] += millisApart * 1_000_000L);
	}

	private static List<String> told(final GameFingers fingers) {
		final List<String> commands = new ArrayList<>(fingers.windows.commands);
		fingers.windows.commands.clear();
		return commands;
	}

	private GameFingers equipped(final int lockedUntil) throws IOException {
		final GameFingers fingers = fingers(false);
		fingers.windows.heroPanel(EQUIPMENT, equipment(8, lockedUntil, 6));
		item(fingers.windows, 0, 900, CEquipmentType.RING, false);
		item(fingers.windows, 1, 901, CEquipmentType.NONE, false);
		item(fingers.windows, WORN, 902, CEquipmentType.HEAD, false);
		taps(fingers, 1000);
		return fingers;
	}

	@Test
	void aTapTakesAnItemUpAndTheNextPutsItWhereItFits() throws IOException {
		try (GameFingers fingers = equipped(0)) {
			tap(fingers, itemPlace(fingers, 0));
			assertEquals(List.of(), told(fingers));
			assertTrue(itemPlace(fingers, WORN + 4).isHighlighted());
			assertTrue(itemPlace(fingers, WORN + 5).isHighlighted());
			assertTrue(itemPlace(fingers, 1).isHighlighted());
			assertFalse(itemPlace(fingers, WORN).isHighlighted());
			assertFalse(itemPlace(fingers, WORN + 1).isHighlighted());
			tap(fingers, itemPlace(fingers, WORN + 5));
			assertEquals(List.of(worn(900, 5)), told(fingers));
			assertFalse(itemPlace(fingers, WORN + 4).isHighlighted());
			tap(fingers, itemPlace(fingers, 0));
			tap(fingers, itemPlace(fingers, WORN + 1));
			assertEquals(List.of(), told(fingers));
			tap(fingers, itemPlace(fingers, WORN));
			// the item there cannot be worn on the head
			tap(fingers, itemPlace(fingers, 1));
			assertEquals(List.of(), told(fingers));
			tap(fingers, itemPlace(fingers, WORN));
			tap(fingers, itemPlace(fingers, 3));
			assertEquals(List.of(slot(902, 3)), told(fingers));
			tap(fingers, itemPlace(fingers, 0));
			tap(fingers, itemPlace(fingers, 0));
			assertFalse(itemPlace(fingers, WORN + 4).isHighlighted());
			assertEquals(List.of(), told(fingers));
		}
	}

	@Test
	void twoQuickTapsOrARightClickWearAnItemOrTakeItOff() throws IOException {
		try (GameFingers fingers = equipped(0)) {
			taps(fingers, 200);
			for (int i = 0; i < 2; i++) {
				tap(fingers, itemPlace(fingers, 0));
			}
			assertEquals(List.of(worn(900, 4)), told(fingers));
			item(fingers.windows, WORN + 4, 903, CEquipmentType.RING, false);
			itemPlace(fingers, 0).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(worn(900, 5)), told(fingers));
			item(fingers.windows, WORN + 5, 904, CEquipmentType.RING, false);
			itemPlace(fingers, 0).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(worn(900, 4)), told(fingers));
			itemPlace(fingers, WORN).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(slot(902, 2)), told(fingers));
			itemPlace(fingers, 1).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(), told(fingers));
		}
	}

	@Test
	void anItemIsUsedFromItsSlot() throws IOException {
		try (GameFingers fingers = equipped(0)) {
			final List<Integer> used = new ArrayList<>();
			TestObjects.set(fingers.ui.heroPanels, "itemUser", (IntConsumer) used::add);
			item(fingers.windows, 2, 905, CEquipmentType.NONE, true);
			itemPlace(fingers, 2).onClick(Input.Buttons.RIGHT);
			itemPlace(fingers, 1).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(), told(fingers));
			assertEquals(List.of(2), used);
		}
	}

	@Test
	void anItemIsDraggedToAnotherPlace() throws IOException {
		try (GameFingers fingers = equipped(0)) {
			drag(fingers, itemPlace(fingers, 0), itemPlace(fingers, WORN + 5));
			assertEquals(List.of(worn(900, 5)), told(fingers));
			drag(fingers, itemPlace(fingers, 0), itemPlace(fingers, WORN + 2));
			drag(fingers, itemPlace(fingers, 3), itemPlace(fingers, 2));
			assertEquals(List.of(), told(fingers));
			final HeroPanelIcon carried = (HeroPanelIcon) TestObjects.get(fingers.ui.heroPanels, "carriedPicture");
			final float[] from = fingers.middle(fingers.windows.place(itemPlace(fingers, 0)));
			final float[] to = fingers.middle(fingers.windows.place(itemPlace(fingers, 2)));
			fingers.down(1, from);
			fingers.move(1, new float[] { (from[0] + to[0]) / 2, (from[1] + to[1]) / 2 });
			fingers.move(1, to);
			assertTrue(carried.isVisible());
			assertEquals(itemPlace(fingers, 2).getRenderBounds().x, carried.getRenderBounds().x, 3);
			assertEquals(itemPlace(fingers, 2).getRenderBounds().y, carried.getRenderBounds().y, 3);
			fingers.cancel(1);
			assertFalse(carried.isVisible());
			assertEquals(List.of(), told(fingers));
		}
	}

	private static void drag(final GameFingers fingers, final UIFrame from, final UIFrame to) {
		final float[] a = fingers.middle(fingers.windows.place(from));
		final float[] b = fingers.middle(fingers.windows.place(to));
		fingers.down(1, a);
		fingers.move(1, new float[] { (a[0] + b[0]) / 2, (a[1] + b[1]) / 2 });
		fingers.move(1, b);
		fingers.up(1, b);
		fingers.pass(600);
	}

	@Test
	void aPenAndAMouseDoTheSameAsAFingerInEveryLayout() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			for (final PointerEvent.Tool tool : new PointerEvent.Tool[] { PointerEvent.Tool.FINGER, PointerEvent.Tool.STYLUS,
					PointerEvent.Tool.MOUSE }) {
				final String with = tool + " in " + layout;
				try (GameFingers fingers = new GameFingers(new GameWindows(hud(new int[] { 2400, 1080 }, 100,
						HudStage.Data.WIDE, layout == TouchLayout.HERO_ARENA), 2, this.saves), layout)) {
					fingers.tool = tool;
					TestObjects.set(fingers.ui, "unitView", new UnitFrameView(fingers.ui.war3MapViewer));
					fingers.windows.heroPanel(TALENTS, talents(3, 3, 1));
					press(fingers, place(fingers, 1));
					assertEquals(List.of(chosen(0, 1)), told(fingers), with);
					fingers.ui.heroPanels.close();
					fingers.windows.heroPanel(EQUIPMENT, equipment(8, 0, 6));
					item(fingers.windows, 0, 900, CEquipmentType.RING, false);
					taps(fingers, 1000);
					press(fingers, itemPlace(fingers, 0));
					press(fingers, itemPlace(fingers, WORN + 5));
					assertEquals(List.of(worn(900, 5)), told(fingers), with);
					if (tool != PointerEvent.Tool.MOUSE) {
						drag(fingers, itemPlace(fingers, 0), itemPlace(fingers, 3));
						assertEquals(List.of(slot(900, 3)), told(fingers), with);
						continue;
					}
					fingers.mouse(fingers.middle(fingers.windows.place(itemPlace(fingers, 0))), 1);
					fingers.mouse(fingers.middle(fingers.windows.place(itemPlace(fingers, 3))), 1);
					fingers.mouse(fingers.middle(fingers.windows.place(itemPlace(fingers, 3))), 0);
					assertEquals(List.of(slot(900, 3)), told(fingers), with);
					final float[] at = fingers.middle(fingers.windows.place(itemPlace(fingers, 0)));
					fingers.mouse(at, 2);
					fingers.mouse(at, 0);
					assertEquals(List.of(worn(900, 4)), told(fingers), with);
				}
			}
		}
	}

	private static void press(final GameFingers fingers, final UIFrame frame) {
		if (fingers.tool == PointerEvent.Tool.MOUSE) {
			final float[] at = fingers.middle(fingers.windows.place(frame));
			fingers.mouse(at, 0);
			fingers.mouse(at, 1);
			fingers.mouse(at, 0);
		}
		else {
			tap(fingers, frame);
		}
	}

	@Test
	void theWatcherOfAReplayLooksButChangesNothing() throws IOException {
		try (GameFingers fingers = equipped(0)) {
			TestObjects.set(fingers.ui.war3MapViewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
			item(fingers.windows, 2, 905, CEquipmentType.NONE, true);
			drag(fingers, itemPlace(fingers, 0), itemPlace(fingers, WORN + 5));
			tap(fingers, itemPlace(fingers, 0));
			tap(fingers, itemPlace(fingers, WORN + 5));
			itemPlace(fingers, 0).onClick(Input.Buttons.RIGHT);
			itemPlace(fingers, 2).onClick(Input.Buttons.RIGHT);
			fingers.ui.heroPanels.close();
			fingers.windows.heroPanel(TALENTS, talents(3, 3, 1));
			tap(fingers, place(fingers, 1));
			assertTrue(fingers.ui.heroPanels.isVisible());
			assertEquals(List.of(), told(fingers));
		}
	}

	@Test
	void theHeroDiesWhileAnItemIsDragged() throws IOException {
		try (GameFingers fingers = equipped(0)) {
			final float[] from = fingers.middle(fingers.windows.place(itemPlace(fingers, 0)));
			final float[] to = fingers.middle(fingers.windows.place(itemPlace(fingers, WORN + 5)));
			fingers.down(1, from);
			fingers.move(1, new float[] { (from[0] + to[0]) / 2, (from[1] + to[1]) / 2 });
			fingers.windows.hud.stage.ui.commands.frameState(false).heroSystems.clear();
			fingers.ui.heroPanels.update();
			assertFalse(fingers.ui.heroPanels.isVisible());
			fingers.move(1, to);
			assertFalse(((HeroPanelIcon) TestObjects.get(fingers.ui.heroPanels, "carriedPicture")).isVisible());
			fingers.up(1, to);
			assertEquals(List.of(), told(fingers));
			assertFalse(fingers.windows.heroPanelButton(EQUIPMENT).isVisible());
			assertTrue(fingers.atRest());
		}
	}

	@Test
	void itemsGoIntoTheBackpackAndOut() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			fingers.windows.heroPanel(BACKPACK, backpack(30, 6));
			item(fingers.windows, 0, 900, CEquipmentType.NONE, true);
			item(fingers.windows, STOWED + 2, 901, CEquipmentType.NONE, true);
			item(fingers.windows, STOWED + 3, 902, CEquipmentType.HEAD, false);
			taps(fingers, 1000);
			tap(fingers, itemPlace(fingers, 0));
			assertTrue(itemPlace(fingers, STOWED + 7).isHighlighted());
			tap(fingers, itemPlace(fingers, STOWED + 7));
			assertEquals(List.of(moved(900, OrderIds.stowItem(7))), told(fingers));
			drag(fingers, itemPlace(fingers, STOWED + 2), itemPlace(fingers, STOWED + 3));
			assertEquals(List.of(moved(901, OrderIds.stowItem(3))), told(fingers));
			itemPlace(fingers, STOWED + 2).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(slot(901, 1)), told(fingers));
			itemPlace(fingers, STOWED + 3).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(worn(902, 0)), told(fingers));
		}
	}

	@Test
	void anItemIsCarriedToAnotherPageOfTheBackpack() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			fingers.windows.heroPanel(BACKPACK, backpack(200, 6));
			item(fingers.windows, STOWED, 900, CEquipmentType.NONE, true);
			taps(fingers, 1000);
			tap(fingers, itemPlace(fingers, STOWED));
			for (int page = 0; page < 20; page++) {
				tap(fingers, (UIFrame) TestObjects.get(fingers.ui.heroPanels, "next"));
			}
			tap(fingers, itemPlace(fingers, STOWED + 199));
			assertEquals(List.of(moved(900, OrderIds.stowItem(199))), told(fingers));
		}
	}

	@Test
	void lockedPlacesTakeNothingAndTellTheLevel() throws IOException {
		try (GameFingers fingers = equipped(5)) {
			tap(fingers, itemPlace(fingers, 0));
			assertFalse(itemPlace(fingers, WORN + 4).isHighlighted());
			tap(fingers, itemPlace(fingers, WORN + 4));
			itemPlace(fingers, 0).onClick(Input.Buttons.RIGHT);
			assertEquals(List.of(), told(fingers));
			assertEquals("Locked until level 5", itemPlace(fingers, WORN + 4).getUberTip());
			fingers.windows.hud.stage.ui.commands.frameState(false).heroSystems.equipmentLockedUntil = 0;
			fingers.ui.heroPanels.update();
			assertEquals("", itemPlace(fingers, WORN + 4).getUberTip());
		}
	}

	/** Counts the pictures of the places instead of drawing them. */
	private static final class Pictures extends SpriteBatch {
		private int count;
		private float place;

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}

		@Override
		public void setColor(final Color tint) {
		}

		@Override
		public int getBlendDstFunc() {
			return 0;
		}

		@Override
		public int getBlendSrcFunc() {
			return 0;
		}

		@Override
		public void setBlendFunction(final int source, final int destination) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			// the edge of a place is wider than its picture
			this.count += Math.abs(width - (this.place * 0.86f)) < 0.01f ? 1 : 0;
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final int srcX, final int srcY, final int srcWidth, final int srcHeight, final boolean flipX,
				final boolean flipY) {
		}

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float originX, final float originY,
				final float width, final float height, final float scaleX, final float scaleY, final float rotation,
				final int srcX, final int srcY, final int srcWidth, final int srcHeight, final boolean flipX,
				final boolean flipY) {
		}

		@Override
		public void draw(final TextureRegion region, final float x, final float y, final float width,
				final float height) {
		}
	}

	@Test
	void everyShownPlaceIsDrawnWithItsPicture() throws IOException {
		try (GameFingers fingers = fingers(false)) {
			fingers.windows.heroPanel(TALENTS, talents(2, 3, 1, 0));
			assertEquals(6, pictures(fingers));
		}
	}

	private static int pictures(final GameFingers fingers) {
		final Pictures batch = TestObjects.allocate(Pictures.class);
		batch.place = ((HeroPanelIcon) place(fingers, 0)).getRenderBounds().width;
		fingers.ui.heroPanels.getFrame().render(batch, fingers.ui.rootFrame.getFont20(), new GlyphLayout());
		return batch.count;
	}

	private static void noGarbage(final GameFingers fingers, final String window) {
		final HeroSystemsModel shown = fingers.ui.commands.frameState(false).heroSystems;
		TestObjects.call(fingers.ui.heroPanels, "show", new Class<?>[] { HeroSystemsModel.class }, shown);
		// what the stand-ins for the screen ask for is not the window's
		final float[] stick = new float[3];
		final Vector2 point = new Vector2();
		final long outside = garbage("", () -> {
			Gdx.graphics.getDensity();
			Gdx.graphics.getHeight();
			Gdx.graphics.getDensity();
			Gdx.graphics.getHeight();
			fingers.ui.touchRing(stick);
			fingers.ui.uiViewport.unproject(point);
			fingers.ui.arenaTopLimit();
			fingers.ui.arenaMinimapFrame(stick);
			fingers.ui.arenaMinimapFrame(stick);
		});
		final long inside = garbage(window, fingers.ui.heroPanels::update) - outside;
		assertTrue(inside <= 0, inside + " bytes a frame in " + window);
	}

	private static long garbage(final String window, final Runnable run) {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		long least = Long.MAX_VALUE;
		long fastest = Long.MAX_VALUE;
		for (int i = 0; i < 20000; i++) {
			final long before = threads.getThreadAllocatedBytes(thread);
			final long start = System.nanoTime();
			run.run();
			fastest = Math.min(fastest, System.nanoTime() - start);
			least = Math.min(least, threads.getThreadAllocatedBytes(thread) - before);
		}
		System.out.println("HERO PANEL " + window + ": " + fastest + " ns, " + least + " bytes a frame");
		return least;
	}
}
