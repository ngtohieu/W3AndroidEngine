package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.SellStockState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The button of a neutral camp's unit that needs two buildings, while the buyer's tech changes. */
class RequirementLinesTest {
	private static final War3ID SOLD = War3ID.fromString("nsld");
	private static final War3ID HALL = War3ID.fromString("hhal");
	private static final War3ID MILL = War3ID.fromString("hmil");

	private static final class Types extends CUnitData {
		private Map<War3ID, CUnitType> types;

		Types() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return this.types.get(rawcode);
		}
	}

	private static final class NoUpgrades extends CUpgradeData {
		NoUpgrades() {
			super(null, null, null, 1);
		}

		@Override
		public CUpgradeType getType(final War3ID typeId) {
			return null;
		}
	}

	private final CommandCardModel card = new CommandCardModel();
	private final Types types = TestObjects.allocate(Types.class);
	private CSimulation game;
	private CPlayer buyer;
	private CUnit camp;
	private CommandCardModelBuilder builder;

	private static CUnitType type(final War3ID id, final String name, final CUnitTypeRequirement... requirements) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", id);
		TestObjects.set(type, "name", name);
		TestObjects.set(type, "requirements", Arrays.asList(requirements));
		TestObjects.set(type, "dependencyOr", Collections.emptyList());
		TestObjects.set(type, "goldCost", 100);
		return type;
	}

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		this.game = TestObjects.allocate(CSimulation.class);
		for (final String list : new String[] { "units", "newUnits", "postUpdateCallbacks" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<Integer, Runnable>());
		this.types.types = new HashMap<>();
		this.types.types.put(SOLD, type(SOLD, "Sold", new CUnitTypeRequirement(HALL, 1), new CUnitTypeRequirement(MILL, 1)));
		this.types.types.put(HALL, type(HALL, "Hall"));
		this.types.types.put(MILL, type(MILL, "Mill"));
		TestObjects.set(this.game, "unitData", this.types);
		this.buyer = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 2), null);
		final CPlayer neutral = new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 2), null);
		neutral.setAlliance(0, CAllianceType.SHARED_CONTROL, true);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.buyer, neutral)));
		this.buyer.setGold(500);

		final CAbilitySellUnits sold = new CAbilitySellUnits(5, List.of(SOLD));
		@SuppressWarnings("unchecked")
		final Map<War3ID, SellStockState> stock = (Map<War3ID, SellStockState>) TestObjects.get(sold,
				"unitToSellState");
		final SellStockState state = TestObjects.allocate(SellStockState.class);
		TestObjects.set(state, "stock", 1);
		stock.put(SOLD, state);
		this.camp = TestObjects.allocate(CUnit.class);
		TestObjects.set(this.camp, "orders", TestObjects.allocate(CUnit.class.getDeclaredField("orders").getType()));
		TestObjects.set(this.camp, "stats", TestObjects.allocate(CUnit.class.getDeclaredField("stats").getType()));
		TestObjects.set(this.camp, "handleId", 1);
		TestObjects.set(this.camp, "playerIndex", 1);
		TestObjects.set(this.camp, "unitType", type(War3ID.fromString("ncmp"), "Camp"));
		TestObjects.set(this.camp, "abilities", new ArrayList<CAbility>(List.of(sold)));

		final Map<War3ID, UnitIconUI> icons = new HashMap<>();
		icons.put(SOLD, new UnitIconUI(new IconTexture(null, "sold"), new IconTexture(null, "sold"), 0, 0, "Hire",
				"A unit.", 'S', "", ""));
		final AbilityDataUI dataUI = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(dataUI, "rawcodeToUnitUI", icons);
		this.builder = new CommandCardModelBuilder(dataUI, new FrameTemplateEnvironment());
	}

	/** The one button of the card, or null when it has none. */
	private CommandButtonModel button() {
		this.builder.build(this.game, this.camp, 0, 0, false, 0, this.card, null);
		return this.card.buttonCount == 0 ? null : this.card.buttons[0];
	}

	private long layout() {
		button();
		return layout(this.card);
	}

	private static long layout(final CommandCardModel card) {
		try {
			final Method hash = UiFrameWriter.class.getDeclaredMethod("layoutHash", CommandCardModel.class);
			hash.setAccessible(true);
			return (Long) hash.invoke(null, card);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void theLinesAndTheGreyStateFollowTheBuyersTech() {
		assertFalse(button().enabled);
		assertEquals("REQUIRESTOOLTIP|n - Hall|n - Mill|n|rA unit.", button().tooltip.body);
		assertEquals(0, button().goldCost);
		this.buyer.addTechtreeUnlocked(this.game, HALL);
		assertFalse(button().enabled);
		assertEquals("REQUIRESTOOLTIP|n - Mill|n|rA unit.", button().tooltip.body);
		this.buyer.addTechtreeUnlocked(this.game, MILL);
		assertTrue(button().enabled);
		assertEquals("A unit.", button().tooltip.body);
		assertEquals(100, button().goldCost);
		this.buyer.removeTechtreeUnlocked(this.game, HALL);
		assertFalse(button().enabled);
		assertEquals("REQUIRESTOOLTIP|n - Hall|n|rA unit.", button().tooltip.body);
		this.buyer.setTechtreeMaxAllowedByScript(this.game, SOLD, 0);
		assertEquals(null, button());
		this.buyer.setTechtreeMaxAllowedByScript(this.game, SOLD, -1);
		assertFalse(button().enabled);
	}

	@Test
	void theShownCardIsMadeAgainWhenOnlyItsLinesChange() {
		final long both = layout();
		assertEquals(both, layout());
		this.buyer.addTechtreeUnlocked(this.game, HALL);
		final long one = layout();
		assertNotEquals(both, one);
		this.buyer.removeTechtreeUnlocked(this.game, HALL);
		assertEquals(both, layout());
	}

	@Test
	void theSameTechOfTheHeroAndOfItsNumberIsOneLine() {
		final CUnitType hero = this.types.types.get(SOLD);
		TestObjects.set(hero, "hero", true);
		TestObjects.set(hero, "requirementTiers", List.of(
				List.of(new CUnitTypeRequirement(MILL, 1), new CUnitTypeRequirement(HALL, 2))));
		TestObjects.set(this.buyer, "heroes", new ArrayList<>(List.of(this.camp)));
		assertEquals("REQUIRESTOOLTIP|n - 2 Halls|n - Mill|n|rA unit.", button().tooltip.body);
	}

	@Test
	void aTechGroupIsNamedAsTheDataNamesIt() throws IOException {
		final DataTable profile = new DataTable(StringBundle.EMPTY);
		profile.readTXT(new ByteArrayInputStream(("[TWN1]\nDependencyOr=hhal,hmil\nName=Any Hall\n[HERO]\nName=Any Hero\n"
				+ "[iite]\nName=Item\n").getBytes(StandardCharsets.UTF_8)), true);
		final WarcraftData items = new WarcraftData(null);
		items.add(profile, "Profile", false);
		final DataTable itemTable = new DataTable(StringBundle.EMPTY);
		itemTable.readTXT(new ByteArrayInputStream("[iite]\nHP=1\n".getBytes(StandardCharsets.UTF_8)), true);
		items.add(itemTable, "ItemData", true);
		final Map<War3ID, String> names = new CItemData(items, 1).getTechEquivalentNames();
		assertEquals(Map.of(War3ID.fromString("TWN1"), "Any Hall", War3ID.fromString("HERO"), "Any Hero"), names);
		this.types.setTechEquivalentNames(names);
		TestObjects.set(this.game, "upgradeData", TestObjects.allocate(NoUpgrades.class));
		TestObjects.set(this.types.types.get(SOLD), "requirements",
				List.of(new CUnitTypeRequirement(War3ID.fromString("TWN1"), 1),
						new CUnitTypeRequirement(War3ID.fromString("HERO"), 2)));
		assertEquals("REQUIRESTOOLTIP|n - Any Hall|n - 2 Any Hero|n|rA unit.", button().tooltip.body);
	}

	@Test
	void theCheckForAnotherCardDoesNotReadTheJoinedText() {
		final long before = layout();
		final CommandCardModel shown = new CommandCardModel();
		shown.copyFrom(this.card);
		shown.buttons[0].tooltip.body = null;
		assertEquals(before, layout(shown));
		shown.buttons[0].bodyVersion++;
		assertNotEquals(before, layout(shown));
	}
}
