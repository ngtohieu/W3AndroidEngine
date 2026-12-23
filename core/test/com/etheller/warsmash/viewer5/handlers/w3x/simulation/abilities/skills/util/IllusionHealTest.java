package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * The illusion of a caster has the mana of the original and reads its spell, but does not take the orders of it. The rule
 * was read from the original's code. An earlier measurement (a start mana of its own for a unit with an autocast heal,
 * no mana and level 0 for any other) read the wrong illusion; a new one is still to be made.
 */
class IllusionHealTest {
	private static final War3ID BUFF = War3ID.fromString("BIil");
	private static final int START_MANA = 75;
	private static final int MANA = 150;

	private static final class Caster extends CUnit {
		Caster(final int handleId, final CUnitType type) {
			super(handleId, 0, 0f, 0f, 100f, War3ID.fromString("hmpr"), 0f, START_MANA, 100, 0f, 200, 270, 522, 0,
					type);
		}

		// the length of an illusion's life is not what this test is about
		@Override
		public void add(final CSimulation simulation, final CBuff ability) {
		}
	}

	private static class Simulation extends CSimulation {
		private CUnit next;

		private Simulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			return this.next;
		}
	}

	private static CUnit caster(final CSimulation game, final int handleId, final String code, final String order) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		final CUnit unit = new Caster(handleId, type);
		final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
		TestObjects.set(config, "castId", order);
		TestObjects.set(config, "autoCastOnId", order + "on");
		TestObjects.set(config, "autoCastOffId", order + "off");
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 250, 0, 1, 0, 0, Collections.<War3ID>emptyList(),
				Collections.<War3ID>emptyList(), 5, Collections.<String>emptyList(), null, Collections.emptyList());
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element(code, new DataTable(null)));
		final War3ID id = War3ID.fromString(code);
		final CAbility spell = new CAbilityAbilityBuilderActiveUnitTarget(handleId + 1, id, id,
				Collections.singletonList(level), config, localStore);
		TestObjects.set(spell, "manaCost", 5);
		unit.getAbilities().add(spell);
		return unit;
	}

	private static CUnit illusionOf(final String code, final String order) {
		final Simulation game = TestObjects.allocate(Simulation.class);
		TestObjects.set(game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "scores", new int[64]);
		TestObjects.set(player, "heroes", new ArrayList<CUnit>());
		TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(game, "players", new ArrayList<>(Collections.singletonList(player)));
		final CUnit original = caster(game, 10, code, order);
		original.setMana(MANA);
		assertTrue(takesOrder(game, original, order), "the unit itself takes the order");
		game.next = caster(game, 20, code, order);
		final CUnit image = CIllusions.create(game, original, 0, 0f, 0f, 0f, 0f, 2f, 60f, BUFF);
		assertTrue(image.isIllusion());
		assertFalse(takesOrder(game, image, order));
		return image;
	}

	private static boolean takesOrder(final CSimulation game, final CUnit unit, final String order) {
		boolean taken = false;
		final BooleanAbilityActivationReceiver usable = new BooleanAbilityActivationReceiver();
		final BooleanAbilityTargetCheckReceiver<Void> receiver = BooleanAbilityTargetCheckReceiver.getInstance();
		for (final int orderId : new int[] { OrderIdUtils.getOrderId(order + "on"), OrderIdUtils.getOrderId(order + "off") }) {
			for (final CAbility ability : List.copyOf(unit.getAbilities())) {
				ability.checkCanUse(game, unit, 0, orderId, false, usable.reset());
				ability.checkCanTargetNoTarget(game, unit, 0, orderId, false, receiver.reset());
				taken |= usable.isOk() && receiver.isTargetable();
			}
		}
		return taken;
	}

	@Test
	void anAutocastHealKeepsItsLevelAndTheMana() {
		assertEquals(OrderIds.healon, OrderIdUtils.getOrderId("healon"));
		for (final String[] heal : new String[][] { { "Ahea", "heal" }, { "Anhe", "creepheal" } }) {
			final CUnit image = illusionOf(heal[0], heal[1]);
			assertEquals(1, image.getAbilityLevel(War3ID.fromString(heal[0])));
			assertEquals(200, image.getMaximumMana());
			assertEquals(MANA, image.getMana(), "the mana of the original, not its own start mana");
		}
	}

	@Test
	void anotherAutocastSpellKeepsThemToo() {
		final CUnit image = illusionOf("Aslo", "slow");
		assertEquals(1, image.getAbilityLevel(War3ID.fromString("Aslo")));
		assertEquals(200, image.getMaximumMana());
		assertEquals(MANA, image.getMana());
	}
}
