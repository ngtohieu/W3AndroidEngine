package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.PlayedFrames;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.HeroSystemsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What the frame tells the windows of the selected hero. */
class HeroPanelModelTest extends HeroSystemsWorld {
	private UiFrameWriter writer;
	private final UiFrameState read = new UiFrameState();

	@BeforeEach
	void begin() throws IOException {
		start(new Story());
		final AbilityDataUI pictures = PlayedFrames.pictures();
		@SuppressWarnings("unchecked")
		final Map<War3ID, AbilityUI> all = (Map<War3ID, AbilityUI>) TestObjects.get(pictures, "rawcodeToUI");
		final Map<War3ID, AbilityUI> own = new HashMap<War3ID, AbilityUI>() {
			@Override
			public AbilityUI get(final Object key) {
				return containsKey(key) ? super.get(key) : all.get(key);
			}
		};
		own.put(War3ID.fromString("ATe2"), ability(icon("two"), icon("learn two")));
		own.put(War3ID.fromString("ATe3"), ability(icon(ImageUtils.DEFAULT_ICON_PATH), icon("learn three")));
		TestObjects.set(pictures, "rawcodeToUI", own);
		this.writer = new UiFrameWriter(pictures, new FrameTemplateEnvironment(), new DataTable(StringBundle.EMPTY), null,
				0);
	}

	private static IconUI icon(final String name) {
		return new IconUI(new IconTexture(null, name), new IconTexture(null, name), 0, 0, name + " name", name + " tip",
				'Q');
	}

	private static AbilityUI ability(final IconUI on, final IconUI learn) {
		final AbilityUI ui = TestObjects.allocate(AbilityUI.class);
		TestObjects.set(ui, "learnIconUI", learn);
		TestObjects.set(ui, "onIconUIs", List.of(on));
		return ui;
	}

	/** What the render thread gets from the next frame with the unit selected. */
	private HeroSystemsModel frame(final CUnit unit) {
		this.writer.setSelection(new long[] { UiFrameWriter.unitKey(unit.getHandleId(), unit.getCreationSerial()) }, 1,
				unit.getHandleId());
		final UiFrameState now = new UiFrameState();
		this.writer.write(this.game.game, now, 0);
		this.read.copyFrom(now);
		return this.read.heroSystems;
	}

	@Test
	void theTalentsOfTheSelectedHero() {
		HeroSystemsModel model = frame(this.hero);
		assertEquals(this.hero.getHandleId(), model.unit);
		assertEquals(CAbilityTalents.of(this.hero).getHandleId(), model.talentAbility);
		assertEquals(2, model.talentTiers);
		assertArrayEquals(new int[] { 3, 3 }, model.talentEntries);
		assertFalse(model.mayChooseTalent(0, 0));
		assertEquals("two", model.talentIcons[1]);
		assertEquals("two name", model.talentNames[1]);
		assertEquals("two tip", model.talentTips[1]);
		assertEquals("learn three", model.talentIcons[2]);

		both(played -> CAbilityTalents.of(played.unit(HERO, 0, 0)).addPoints(played.unit(HERO, 0, 0), 2));
		model = frame(this.hero);
		assertEquals(2, model.talentPoints);
		assertTrue(model.mayChooseTalent(0, 2));
		assertFalse(model.mayChooseTalent(0, 3));
		assertFalse(model.mayChooseTalent(1, 0));
		final int hero = model.unit;
		final int ability = model.talentAbility;
		command(player -> player.issueImmediateOrder(hero, ability, OrderIds.talentChoice(0, 2), false));
		model = frame(this.hero);
		assertEquals(1, model.talentPoints);
		assertEquals(1, model.talentOpenTier);
		assertArrayEquals(new int[] { 2, -1 }, Arrays.copyOf(model.talentChoice, 2));
		assertFalse(model.mayChooseTalent(0, 1));
		assertTrue(model.mayChooseTalent(1, 0));
	}

	@Test
	void nothingForAnotherPlayersHeroADeadOneOrAUnitWithoutThem() {
		both(played -> played.place(HERO, 1, X + 400, Y));
		both(played -> played.place("x0u1", 0, X + 800, Y));
		assertEquals(0, frame(this.game.unit(HERO, 1, 0)).unit);
		assertEquals(0, frame(this.game.unit("x0u1", 0, 0)).unit);
		both(played -> played.unit(HERO, 0, 0).kill(played.game));
		assertEquals(0, frame(this.hero).unit);
	}

	/** The window lights a place exactly where the game would carry the order out. */
	private void sameAsTheGame() {
		final HeroSystemsModel model = frame(this.hero);
		final CAbilityInventory inventory = this.hero.getInventoryData();
		assertEquals(inventory.getHandleId(), model.inventoryAbility);
		int allowed = 0;
		for (int from = 0; from < (HeroSystemsModel.STOWED + model.backpackPlaces); from++) {
			final CItem item = inventory.getItemAt(inGame(from));
			assertEquals(item == null ? 0 : item.getHandleId(), model.itemHandle[from]);
			for (int to = 0; (item != null) && (to < (HeroSystemsModel.STOWED + model.backpackPlaces)); to++) {
				final boolean may = inventory.mayMove(this.game.game, this.hero, item, inGame(to));
				assertEquals(may, model.mayMove(from, to), from + " to " + to);
				allowed += may ? 1 : 0;
			}
		}
		assertTrue(allowed > 0);
	}

	private static int inGame(final int place) {
		return place < HeroSystemsModel.WORN ? place
				: place < HeroSystemsModel.STOWED ? CAbilityInventory.wornPlace(place - HeroSystemsModel.WORN)
						: CAbilityInventory.stowedPlace(place - HeroSystemsModel.STOWED);
	}

	@Test
	void theEquipmentAndWhereItsItemsMayGo() {
		assertEquals(0, frame(this.hero).equipmentPlaces);
		carried("xb01");
		final CItem ring = carried("xr01");
		final CItem second = carried("xr01");
		final CItem helmet = carried("xh01");
		HeroSystemsModel model = frame(this.hero);
		assertEquals(9, model.equipmentPlaces);
		assertEquals(3, model.equipmentLockedUntil);
		assertFalse(model.isOpen(0));
		assertEquals(6, model.slots);
		assertEquals(-1, model.otherPlace(1));
		sameAsTheGame();
		level(3);
		assertEquals(0, frame(this.hero).equipmentLockedUntil);
		sameAsTheGame();
		assertEquals(HeroSystemsModel.WORN + 4, frame(this.hero).otherPlace(1));
		itemOrder(OrderIds.equipItem(4), ring);
		sameAsTheGame();
		model = frame(this.hero);
		assertEquals(HeroSystemsModel.WORN + 4, model.placeOf(ring.getHandleId()));
		assertEquals(HeroSystemsModel.WORN + 5, model.otherPlace(model.placeOf(second.getHandleId())));
		assertEquals(1, model.otherPlace(HeroSystemsModel.WORN + 4));
		itemOrder(OrderIds.equipItem(5), second);
		itemOrder(OrderIds.equipItem(0), helmet);
		sameAsTheGame();
	}

	@Test
	void theBackpackAndWhereItsItemsMayGo() {
		assertEquals(0, frame(this.hero).backpackPlaces);
		final CItem pack = carried("xb01");
		final CItem ring = carried("xr01");
		final CItem second = carried("xr01");
		carried("ritd");
		assertEquals(30, frame(this.hero).backpackPlaces);
		sameAsTheGame();
		itemOrder(OrderIds.stowItem(29), ring);
		HeroSystemsModel model = frame(this.hero);
		assertEquals(HeroSystemsModel.STOWED + 29, model.placeOf(ring.getHandleId()));
		assertEquals(1, model.otherPlace(HeroSystemsModel.STOWED + 29));
		assertFalse(model.itemStowable[model.placeOf(pack.getHandleId())]);
		sameAsTheGame();
		level(3);
		itemOrder(OrderIds.equipItem(4), second);
		sameAsTheGame();
		model = frame(this.hero);
		assertEquals(HeroSystemsModel.WORN + 5, model.otherPlace(HeroSystemsModel.STOWED + 29));
		for (int i = 0; i < 4; i++) {
			carried("xh01");
		}
		model = frame(this.hero);
		assertEquals(HeroSystemsModel.STOWED, model.otherPlace(HeroSystemsModel.WORN + 4));
		both(played -> played.call("UnitRemoveItem", played.unit(HERO, 0, 0), played.game.getWidget(pack.getHandleId())));
		steps(1);
		model = frame(this.hero);
		assertEquals(0, model.backpackPlaces);
		assertEquals(-1, model.placeOf(ring.getHandleId()));
	}
}
