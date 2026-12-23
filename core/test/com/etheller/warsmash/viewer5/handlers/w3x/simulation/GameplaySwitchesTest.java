package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityCyclone;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** Constants that switch a rule on or off, each at 0, at 1 and missing from the data. */
class GameplaySwitchesTest {
	/** Only notes the buffs it gets: what a buff does to a unit is not what these tests are about. */
	private static class NotingUnit extends CUnit {
		private List<CBuff> added;

		NotingUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public void add(final CSimulation simulation, final CBuff ability) {
			this.added.add(ability);
		}
	}

	private static CSimulation game(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameplayConstants", new CGameplayConstants(table));
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		return game;
	}

	private static NotingUnit unit(final boolean illusion) {
		final NotingUnit unit = TestObjects.allocate(NotingUnit.class);
		unit.added = new ArrayList<>();
		final CUnitIllusionState illusionState = new CUnitIllusionState();
		illusionState.illusion = illusion;
		TestObjects.set(unit, "illusionState", illusionState);
		TestObjects.set(unit, "visibility", new CUnitVisibilityState());
		TestObjects.set(unit, "death", new CUnitDeathState());
		TestObjects.set(unit, "invulnerability", new CUnitInvulnerabilityState());
		TestObjects.set(unit, "acquisition", new CUnitAcquisitionState());
		TestObjects.set(unit, "orders", new CUnitOrderState());
		TestObjects.set(unit, "stateModBuffs", new ArrayList<StateModBuff>());
		TestObjects.set(unit, "abilities", new ArrayList<CAbility>());
		return unit;
	}

	private static boolean polymorphedBestows(final String misc) {
		final CUnit unit = unit(false);
		final CSimulation game = game(misc);
		assertTrue(unit.bestowsAuras(game), "before the polymorph");
		final StateModBuff polymorph = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
		unit.addStateModBuff(polymorph);
		final boolean bestows = unit.bestowsAuras(game);
		unit.removeStateModBuff(polymorph);
		assertTrue(unit.bestowsAuras(game), "after the polymorph");
		return bestows;
	}

	@Test
	void aPolymorphedUnitBestowsAurasOnlyWhenAllowed() {
		assertFalse(polymorphedBestows("PolymorphedUnitsBestowAuras=0\n"));
		assertFalse(polymorphedBestows(""));
		assertTrue(polymorphedBestows("PolymorphedUnitsBestowAuras=1\n"));
	}

	private static boolean isOrderAccepted(final CSimulation game, final CUnit unit, final CAbilityWeb ability,
			final int orderId) {
		final BooleanAbilityTargetCheckReceiver<Void> receiver = new BooleanAbilityTargetCheckReceiver<>();
		ability.checkCanTargetNoTarget(game, unit, 0, orderId, false, receiver);
		return receiver.isTargetable();
	}

	private static void assertAutocastSwitchesOn(final String misc, final boolean illusion, final boolean expected) {
		final CSimulation game = game(misc);
		final CUnit unit = unit(illusion);
		final CAbilityWeb ability = new CAbilityWeb(1, War3ID.fromString("Aweb"));
		assertEquals(expected, isOrderAccepted(game, unit, ability, OrderIds.webon));
		// An order from the network or a queue reaches the ability without the check above.
		assertFalse(ability.checkBeforeQueue(game, unit, 0, OrderIds.webon, false, null));
		assertEquals(expected, ability.isAutoCastOn());
		assertEquals(expected ? ability : null, unit.autocastAbility);
	}

	@Test
	void anIllusionSwitchesAnAutocastOnOnlyWhenAllowed() {
		assertAutocastSwitchesOn("IllusionsGetAutocast=0\n", true, false);
		assertAutocastSwitchesOn("", true, false);
		assertAutocastSwitchesOn("IllusionsGetAutocast=1\n", true, true);
	}

	@Test
	void anOrdinaryUnitSwitchesAnAutocastOnWhateverTheConstantSays() {
		assertAutocastSwitchesOn("IllusionsGetAutocast=0\n", false, true);
		assertAutocastSwitchesOn("", false, true);
		assertAutocastSwitchesOn("IllusionsGetAutocast=1\n", false, true);
	}

	@Test
	void anIllusionMaySwitchAnAutocastOff() {
		final CSimulation game = game("");
		final CUnit unit = unit(true);
		final CAbilityWeb ability = new CAbilityWeb(1, War3ID.fromString("Aweb"));
		ability.setAutoCastOn(game, unit, true, true);
		assertTrue(isOrderAccepted(game, unit, ability, OrderIds.weboff));
		assertFalse(ability.checkBeforeQueue(game, unit, 0, OrderIds.weboff, false, null));
		assertFalse(ability.isAutoCastOn());
	}

	private static CBuff cyclone(final String misc, final boolean abilityAllowsDispel) {
		final NotingUnit target = unit(false);
		final CAbilityCyclone ability = new CAbilityCyclone(1, War3ID.fromString("Acyc"));
		TestObjects.set(ability, "dispellable", abilityAllowsDispel);
		TestObjects.set(ability, "buffId", War3ID.fromString("Bcy2"));
		ability.doEffect(game(misc), null, target);
		assertEquals(1, target.added.size());
		return target.added.get(0);
	}

	private static boolean isCycloneDispellable(final String misc, final boolean abilityAllowsDispel) {
		return cyclone(misc, abilityAllowsDispel).isDispellable();
	}

	@Test
	void cycloneStasisOverridesTheAbilitysOwnDispelRule() {
		assertTrue(isCycloneDispellable("CycloneStasis=0\n", true));
		assertTrue(isCycloneDispellable("", true));
		assertFalse(isCycloneDispellable("CycloneStasis=1\n", true));
		for (final String misc : new String[] { "CycloneStasis=0\n", "", "CycloneStasis=1\n" }) {
			assertFalse(isCycloneDispellable(misc, false), misc);
		}
	}

	/** Dispel abilities ask only whether a buff is magic. */
	@Test
	void aCycloneIsMagicUnlessItIsStasis() {
		for (final boolean abilityAllowsDispel : new boolean[] { true, false }) {
			assertTrue(cyclone("CycloneStasis=0\n", abilityAllowsDispel).isMagic());
			assertTrue(cyclone("", abilityAllowsDispel).isMagic());
			final CBuff stasis = cyclone("CycloneStasis=1\n", abilityAllowsDispel);
			assertFalse(stasis.isMagic());
			assertFalse(stasis.isDispellable());
		}
	}
}
