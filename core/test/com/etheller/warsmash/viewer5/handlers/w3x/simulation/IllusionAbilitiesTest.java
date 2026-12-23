package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModelBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityTypeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePairing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectSpellLevel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/** Which abilities still work on an illusion, and what the ones that are switched off still show. */
class IllusionAbilitiesTest {
	/** Notes what the unit does with it. */
	private static final class Passive extends AbilityGenericSingleIconPassiveAbility {
		private final List<String> noted = new ArrayList<>();

		Passive(final int handleId, final String code) {
			super(War3ID.fromString(code), War3ID.fromString("A" + handleId), handleId);
		}

		@Override
		public void onAdd(final CSimulation game, final CUnit unit) {
			this.noted.add("add");
		}

		@Override
		public void onRemove(final CSimulation game, final CUnit unit) {
			this.noted.add("remove");
		}

		@Override
		public void onTick(final CSimulation game, final CUnit unit) {
			this.noted.add("tick");
		}

		@Override
		public void onDeath(final CSimulation game, final CUnit unit) {
			this.noted.add("death");
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private CUnit unit;

	@BeforeEach
	void makeUnit() {
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f));
		TestObjects.set(this.game, "players", new ArrayList<>(
				List.of(new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null))));
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", Collections.emptyList());
		this.unit = new CUnit(10, 0, 500, 500, 100, War3ID.fromString("hfoo"), 0, 200, 100, 0, 200, 0, 0, 0, type);
	}

	private Passive passive(final int handleId, final String code) {
		final Passive passive = new Passive(handleId, code);
		this.unit.abilities.add(passive);
		return passive;
	}

	private static CAbility immolation() {
		final CAbilityImmolation immolation = TestObjects.allocate(CAbilityImmolation.class);
		TestObjects.set(immolation, "handleId", 51);
		TestObjects.set(immolation, "code", War3ID.fromString("AEim"));
		TestObjects.set(immolation, "alias", War3ID.fromString("AEim"));
		TestObjects.set(immolation, "iconShowing", true);
		TestObjects.set(immolation, "level", 1);
		return immolation;
	}

	private void makeIllusion() {
		this.unit.makeIllusion(this.game, 0, 2, War3ID.fromString("BIil"));
	}

	private boolean canUse(final CAbility ability, final int orderId) {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(this.game, this.unit, 0, orderId, false, receiver);
		return receiver.isOk();
	}

	@Test
	void theAbilitiesOfTheListStayOn() {
		int handleId = 100;
		final List<Passive> passives = new ArrayList<>();
		for (final String code : ("AHbh AOcr ANdb AEev ANic Acor Afrz Aliq Afbk Aven Apoi Aspo Apo2 Aflk Afsh Aroc Abof Alit"
				+ " Apts Afra Afrb Aspa Awar ANca AUts Amim Apiv Agho Aeth Aamk Amgl Amgi Adef Amdf Ahid").split(" ")) {
			passives.add(passive(handleId++, code));
		}
		final CAbility move = new CAbilityMove(50);
		final CAbility immolation = immolation();
		this.unit.abilities.add(move);
		this.unit.abilities.add(immolation);
		makeIllusion();
		for (final Passive passive : passives) {
			assertFalse(passive.isDisabled(), passive.getCode().asStringValue());
			assertTrue(passive.noted.isEmpty(), passive.getCode().asStringValue());
		}
		assertFalse(move.isDisabled());
		assertFalse(immolation.isDisabled());
		assertTrue(immolation.isIconShowing());
	}

	@Test
	void everyOtherAbilityStaysOnTheUnitAtItsLevelButIsSwitchedOff() {
		// Reincarnation, Resistant Skin and True Sight
		final Passive[] passives = { passive(100, "AOre"), passive(101, "Arsk"), passive(102, "Atru") };
		final CAbilityWeb web = new CAbilityWeb(20, War3ID.fromString("Aweb"));
		this.unit.abilities.add(web);
		web.setLevel(this.game, this.unit, 2);
		web.setAutoCastOn(this.game, this.unit, true, true);
		makeIllusion();
		for (final Passive passive : passives) {
			assertTrue(this.unit.abilities.contains(passive));
			assertTrue(passive.isDisabled());
			assertEquals(List.of("remove"), passive.noted);
		}
		assertSame(web, this.unit.getAbilityByRawcode(War3ID.fromString("Aweb")));
		assertEquals(2, this.unit.getAbilityLevel(War3ID.fromString("Aweb")));
		assertTrue(web.isDisabled());
		assertFalse(web.isAutoCastOn());
		assertNull(this.unit.autocastAbility);
		assertFalse(canUse(web, web.getBaseOrderId()));
		assertNull(this.unit.getFirstAbilityOfType(CAbilityWeb.class), "the engine's own rules pass it over");
	}

	@Test
	void nothingSwitchesAnAbilityOfAnIllusionOnAgain() {
		final Passive passive = passive(100, "AOre");
		makeIllusion();
		passive.setDisabled(true, CAbilityDisableType.DISABLED_EFFECT);
		this.unit.checkDisabledAbilities(this.game, true);
		passive.setDisabled(false, CAbilityDisableType.DISABLED_EFFECT);
		this.unit.checkDisabledAbilities(this.game, false);
		assertTrue(passive.isDisabled());
		assertEquals(List.of("remove"), passive.noted);
	}

	@Test
	void anAbilityThatWasDisabledAlreadyIsNotRemovedTwice() {
		final Passive passive = passive(100, "AOre");
		passive.setDisabled(true, CAbilityDisableType.PLAYER);
		this.unit.checkDisabledAbilities(this.game, true);
		makeIllusion();
		assertEquals(List.of("remove"), passive.noted);
		this.unit.remove(this.game, passive);
		assertEquals(List.of("remove"), passive.noted);
		assertFalse(this.unit.abilities.contains(passive));
	}

	private static AbilityUI icon(final int x) {
		final AbilityUI ui = TestObjects.allocate(AbilityUI.class);
		final IconUI icon = new IconUI(TestObjects.allocate(IconTexture.class), null, x, 0, "", "", 'A');
		TestObjects.set(ui, "onIconUIs", new ArrayList<>(List.of(icon, icon)));
		TestObjects.set(ui, "offIconUIs", new ArrayList<>(List.of(icon, icon)));
		TestObjects.set(ui, "hasButtonPosition", true);
		return ui;
	}

	private String commandCard() {
		final Map<War3ID, AbilityUI> icons = new HashMap<>();
		icons.put(War3ID.fromString("A100"), icon(0));
		icons.put(War3ID.fromString("A101"), icon(1));
		icons.put(War3ID.fromString("Aweb"), icon(2));
		icons.put(War3ID.fromString("AEim"), icon(3));
		final AbilityDataUI data = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(data, "rawcodeToUI", icons);
		final CommandCardModel card = new CommandCardModel();
		final StringBuilder shown = new StringBuilder();
		new CommandCardModelBuilder(data, null).build(this.game, this.unit, 0, 0, false, 0, card, null);
		for (int i = 0; i < card.buttonCount; i++) {
			shown.append(card.buttons[i].slot).append(card.buttons[i].enabled ? "+" : "-").append(' ');
		}
		return shown.toString();
	}

	@Test
	void theCommandCardOfAnIllusionHasNoButtonsOfSwitchedOffSpells() {
		passive(100, "AHbh");
		passive(101, "AOre");
		this.unit.abilities.add(new CAbilityWeb(20, War3ID.fromString("Aweb")));
		this.unit.abilities.add(immolation());
		assertEquals("0+ 1+ 2+ 3+ ", commandCard());
		makeIllusion();
		assertEquals("0+ 1- 3+ ", commandCard());
	}

	@Test
	void anIllusionIsNoPartnerForItsSwitchedOffAbility() {
		final War3ID code = War3ID.fromString("Aco3");
		passive(100, "Aco3");
		final CUnit caster = new CUnit(11, 0, 550, 500, 100, War3ID.fromString("earc"), 0, 200, 100, 0, 200, 0, 0, 0,
				this.unit.getUnitType());
		this.game.getWorldCollision().addUnit(this.unit);
		final CAbilityAbilityBuilderActivePairing pairing = TestObjects
				.allocate(CAbilityAbilityBuilderActivePairing.class);
		TestObjects.set(pairing, "pairAbilityId", code);
		TestObjects.set(pairing, "pairSearchRadius", 500f);
		TestObjects.set(pairing, "localStore", new HashMap<String, Object>());
		assertEquals(Set.of(this.unit), pairing.findPairUnits(this.game, caster));
		makeIllusion();
		assertNull(pairing.findPairUnits(this.game, caster));
	}

	@Test
	void aResearchLeavesTheLevelOfASwitchedOffAbility() {
		final War3ID alias = War3ID.fromString("Aweb");
		final List<Integer> levels = new ArrayList<>();
		final CAbilityType<CAbilityTypeLevelData> type = new CAbilityType<CAbilityTypeLevelData>(alias, alias,
				Collections.emptyList()) {
			@Override
			public CAbility createAbility(final int handleId) {
				return null;
			}

			@Override
			public void setLevel(final CSimulation game, final CUnit unit, final CLevelingAbility existingAbility,
					final int level) {
				levels.add(level);
			}
		};
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", new HashMap<>(Map.of(alias, type)));
		TestObjects.set(this.game, "abilityData", abilityData);
		this.unit.abilities.add(new CAbilityWeb(20, alias));
		final CUpgradeEffectSpellLevel research = new CUpgradeEffectSpellLevel(1, 1, alias);
		research.apply(this.game, this.unit, 1);
		research.unapply(this.game, this.unit, 1);
		assertEquals(List.of(2, 1), levels);
		makeIllusion();
		research.apply(this.game, this.unit, 1);
		research.unapply(this.game, this.unit, 1);
		assertEquals(List.of(2, 1), levels);
	}
}
