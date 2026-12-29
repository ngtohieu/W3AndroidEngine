package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.IntIntMap;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilitySentinel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDropCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDiseaseCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The button of an ability its unit has but cannot use yet: without its research, or by day. */
class WaitingAbilityButtonTest {
	private static final War3ID CLOUD = War3ID.fromString("Aapl");
	private static final War3ID HIDE = War3ID.fromString("Ashm");
	private static final War3ID DROP = War3ID.fromString("Amed");
	private static final War3ID OWL = War3ID.fromString("Aesn");
	private static final War3ID RESEARCH = War3ID.fromString("Rupc");

	private static final class NoUpgrades extends CUpgradeData {
		NoUpgrades() {
			super(null, null, null, 1);
		}

		@Override
		public CUpgradeType getType(final War3ID typeId) {
			return null;
		}
	}

	private static final class Types extends CUnitData {
		Types() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			if (!RESEARCH.equals(rawcode)) {
				return null;
			}
			final CUnitType type = TestObjects.allocate(CUnitType.class);
			TestObjects.set(type, "name", "Disease Cloud Research");
			TestObjects.set(type, "dependencyOr", List.of());
			return type;
		}
	}

	/** An ability with an autocast. */
	private static final class Autocast extends CAbilityNoTargetSpellBase {
		Autocast(final int handleId, final War3ID alias) {
			super(handleId, alias);
		}

		@Override
		public int getBaseOrderId() {
			return OrderIds.web;
		}

		@Override
		public int getAutoCastOnOrderId() {
			return OrderIds.webon;
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			return false;
		}
	}

	private final CommandCardModel card = new CommandCardModel();
	private CSimulation game;
	private CPlayer owner;
	private CommandCardModelBuilder builder;

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(CSimulation.class);
		for (final String list : new String[] { "units", "newUnits", "postUpdateCallbacks" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<Integer, Runnable>());
		TestObjects.set(this.game, "unitData", TestObjects.allocate(Types.class));
		TestObjects.set(this.game, "upgradeData", TestObjects.allocate(NoUpgrades.class));
		this.owner = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.owner)));
		final Map<War3ID, AbilityUI> looks = new HashMap<>();
		for (final War3ID id : List.of(CLOUD, HIDE, DROP, OWL)) {
			final IconUI icon = new IconUI(new IconTexture(null, "on"), new IconTexture(null, "off"), 0, 2, id.toString(),
					"What it does.", 'X');
			looks.put(id, new AbilityUI(icon, List.of(icon), List.of(icon), List.of(), List.of(), List.of(), List.of(),
					List.of(), List.of(), List.of(), null, null, true));
		}
		final AbilityDataUI dataUI = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(dataUI, "rawcodeToUI", looks);
		this.builder = new CommandCardModelBuilder(dataUI, new FrameTemplateEnvironment());
	}

	private CUnit unit(final CAbility ability) throws NoSuchFieldException {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "orders", TestObjects.allocate(CUnit.class.getDeclaredField("orders").getType()));
		TestObjects.set(unit, "stats", TestObjects.allocate(CUnit.class.getDeclaredField("stats").getType()));
		TestObjects.set(unit, "unitType", TestObjects.allocate(CUnitType.class));
		TestObjects.set(unit, "abilities", new ArrayList<>(List.of(ability)));
		TestObjects.set(unit, "rawcodeToCooldownExpireTime", new IntIntMap(4));
		TestObjects.set(unit, "rawcodeToCooldownStartTime", new IntIntMap(4));
		TestObjects.set(unit, "ownCooldowns", new ArrayList<>());
		TestObjects.set(ability, "level", 1);
		return unit;
	}

	private CommandButtonModel button(final CUnit unit) {
		this.builder.build(this.game, unit, 0, 0, false, 0, this.card, null);
		assertEquals(1, this.card.buttonCount);
		return this.card.buttons[0];
	}

	@Test
	void aPassiveWithoutItsResearchIsGreyAndNamesIt() throws NoSuchFieldException {
		final CAbilityDiseaseCloud cloud = new CAbilityDiseaseCloud(5, CLOUD);
		TestObjects.set(cloud, "requirements", List.of(new CUnitTypeRequirement(RESEARCH, 1)));
		final CUnit abomination = unit(cloud);
		cloud.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
		assertFalse(button(abomination).enabled);
		assertEquals("REQUIRESTOOLTIP|n - Disease Cloud Research|n|rWhat it does.", button(abomination).tooltip.body);
		this.owner.addTechtreeUnlocked(this.game, RESEARCH);
		cloud.setDisabled(false, CAbilityDisableType.REQUIREMENTS);
		assertTrue(button(abomination).enabled);
		assertEquals("What it does.", button(abomination).tooltip.body);
	}

	@Test
	void aPassiveAScriptTookAwayHasNoButton() throws NoSuchFieldException {
		final CAbilityDiseaseCloud cloud = new CAbilityDiseaseCloud(5, CLOUD);
		final CUnit abomination = unit(cloud);
		cloud.setDisabled(true, CAbilityDisableType.PLAYER);
		this.builder.build(this.game, abomination, 0, 0, false, 0, this.card, null);
		assertEquals(0, this.card.buttonCount);
	}

	@Test
	void aWagonHasTheButtonToDropCorpsesOnlyWhileOneIsAboard() throws NoSuchFieldException {
		final CAbilityDropCorpses drop = new CAbilityDropCorpses(7, DROP);
		final CUnit wagon = unit(drop);
		final CAbilityCargoHoldCorpses hold = new CAbilityCargoHoldCorpses(8, War3ID.fromString("Amtc"),
				War3ID.fromString("Amtc"), 8, 0, 0, EnumSet.noneOf(CTargetType.class));
		hold.setIconShowing(false);
		wagon.getAbilities().add(hold);
		this.builder.build(this.game, wagon, 0, 0, false, 0, this.card, null);
		assertEquals(0, this.card.buttonCount);
		((List<CUnit>) TestObjects.get(hold, "cargoUnits")).add(TestObjects.allocate(CUnit.class));
		assertEquals(OrderIds.unloadallcorpses, button(wagon).id);
	}

	@Test
	void theSentinelShowsItsNumberOfOwls() throws NoSuchFieldException {
		final CAbilitySentinel sentinel = new CAbilitySentinel(9, OWL);
		final CUnit huntress = unit(sentinel);
		TestObjects.set(sentinel, "numberOfOwls", 1);
		assertEquals(1, button(huntress).charges);
		TestObjects.set(sentinel, "numberOfOwls", 0);
		assertEquals(-1, button(huntress).charges);
	}

	@Test
	void anAutocastHasNoFrameWithoutItsResearch() throws NoSuchFieldException {
		final Autocast web = new Autocast(10, DROP);
		final CUnit fiend = unit(web);
		assertEquals(OrderIds.webon, button(fiend).autoCastOrderId);
		assertTrue(button(fiend).autocastable);
		web.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
		assertFalse(button(fiend).enabled);
		assertEquals(0, button(fiend).autoCastOrderId);
		assertFalse(button(fiend).autocastable);
	}

	@Test
	void hideIsGreyByDayAndLitAtNight() throws NoSuchFieldException {
		final CAbilityShadowmeld hide = new CAbilityShadowmeld(6, HIDE);
		final CUnit archer = unit(hide);
		TestObjects.set(this.game, "daytime", true);
		assertFalse(button(archer).enabled);
		assertEquals("What it does.", button(archer).tooltip.body);
		TestObjects.set(this.game, "daytime", false);
		assertTrue(button(archer).enabled);
		assertEquals(OrderIds.ambush, button(archer).id);
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(hide, "permanent", true);
		assertTrue(button(archer).enabled, "the kind that hides by day too");
	}
}
