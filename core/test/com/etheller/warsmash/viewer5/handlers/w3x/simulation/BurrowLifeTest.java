package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/** A burrow with a crew, whatever becomes of it: who is out again, and how fast it shoots with whom it has left. */
class BurrowLifeTest extends SimulationTestWorld {
	private static final War3ID BURROW = War3ID.fromString("otrb");
	private static final War3ID STRONGER = War3ID.fromString("otr2");
	private static final War3ID PEON = War3ID.fromString("opeo");
	private static final War3ID HOLD = War3ID.fromString("Abun");
	private static final int CREW = 4;

	private enum Event {
		NOTHING, KILLED, REMOVED, GIVEN, STRONGER_TYPE, OTHER_TYPE, HOLD_TAKEN_AWAY, PEON_KILLED, PEON_REMOVED, PEON_GIVEN,
		STOOD_DOWN
	}

	private CUnit burrow;
	private final List<CUnit> crew = new ArrayList<>();

	@BeforeEach
	void burrows() {
		type(BURROW, true, 0, 700, 700);
		final CUnitType stronger = type(STRONGER, true, 0, 700, 700);
		stronger.getAttacks().get(0).setCooldownTime(0.9f);
		stronger.getAttacks().add(stronger.getAttacks().get(0).copy());
		stronger.getAttacks().get(1).setCooldownTime(3f);
		TestObjects.set(stronger, "attacksEnabled", 3);
		for (final War3ID id : new War3ID[] { BURROW, STRONGER }) {
			TestObjects.set(this.types.get(id), "abilityList", new ArrayList<>(List.of(HOLD)));
		}
		final CUnitType peon = type(PEON, false, 1, 0, 0);
		TestObjects.set(peon, "cargoSize", 1);
		TestObjects.set(peon, "classifications", EnumSet.of(CUnitClassification.PEON));
	}

	@Override
	CAbility newAbility(final War3ID ability, final int handleId) {
		return new CAbilityCargoHoldBurrow(handleId, HOLD, HOLD, CREW, 0, 300, EnumSet.of(CTargetType.GROUND));
	}

	private void again() throws IOException {
		final int id = this.burrow.getHandleId();
		final List<Integer> ids = new ArrayList<>();
		this.crew.forEach((peon) -> ids.add(peon.getHandleId()));
		saveAndLoad();
		this.burrow = this.game.getUnit(id);
		this.crew.clear();
		ids.forEach((peon) -> this.crew.add(this.game.getUnit(peon)));
	}

	private boolean board(final CUnit peon) {
		final CAbilityCargoHold hold = this.burrow.getCargoData();
		hold.checkBeforeQueue(this.game, this.burrow, this.burrow.getPlayerIndex(), OrderIds.smart, false, peon);
		return hold.contains(peon);
	}

	/**
	 * Measured on 1.29: one to four Peons in a burrow whose weapon has 4 s shoot every 2, 1.33, 1 and 0.8 s, so each adds
	 * its whole speed once more; without a crew it does not shoot.
	 */
	private void assertRates(final String when) {
		final CAbilityCargoHold hold = this.burrow.getCargoData();
		assertEquals(hold.isEmpty(), this.burrow.isDisableAttacks(), when);
		if (hold.isEmpty()) {
			return;
		}
		final List<CUnitAttack> own = this.burrow.getUnitSpecificAttacks();
		final List<CUnitAttack> ofType = this.burrow.getUnitType().getAttacks();
		assertEquals(ofType.size(), own.size(), when);
		for (int i = 0; i < own.size(); i++) {
			assertEquals(ofType.get(i).getCooldownTime() / (hold.getCargoCount() + 1), own.get(i).getCooldownTime(), 1e-5f,
					when + " weapon " + i + " with " + hold.getCargoCount());
		}
	}

	/** Another bonus is added to that of the crew. */
	@Test
	void aBonusOfTheAttackSpeedIsAddedToTheCrews() throws IOException {
		makeGame();
		this.burrow = create(BURROW, OWNER, 2048, 2048);
		for (int i = 0; i < 2; i++) {
			this.crew.add(create(PEON, OWNER, 2048 - 200, 2048 + (40 * i)));
		}
		this.burrow.addNonStackingStatBuff(this.game,
				new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, "test", 0.4f));
		run(1);
		final float base = this.burrow.getUnitType().getAttacks().get(0).getCooldownTime();
		final CUnitAttack attack = this.burrow.getUnitSpecificAttacks().get(0);
		assertTrue(board(this.crew.get(0)));
		assertEquals(base / 2.4f, attack.getCooldownTime(), 1e-5f);
		assertTrue(board(this.crew.get(1)));
		assertEquals(base / 3.4f, attack.getCooldownTime(), 1e-5f);
	}

	private void happen(final Event event) {
		switch (event) {
		case KILLED:
			this.burrow.kill(this.game);
			break;
		case REMOVED:
			this.game.removeUnit(this.burrow);
			break;
		case GIVEN:
			this.burrow.changeOwner(this.game, OWNER + 1, true);
			break;
		case STRONGER_TYPE:
			this.burrow.setTypeId(this.game, STRONGER, true);
			break;
		case OTHER_TYPE:
			this.burrow.setTypeId(this.game, TOWER, true);
			break;
		case HOLD_TAKEN_AWAY:
			this.burrow.remove(this.game, (CAbility) this.burrow.getCargoData());
			break;
		case PEON_KILLED:
			this.crew.get(1).kill(this.game);
			break;
		case PEON_REMOVED:
			this.game.removeUnit(this.crew.get(1));
			break;
		case PEON_GIVEN:
			this.crew.get(1).changeOwner(this.game, OWNER + 1, true);
			break;
		case STOOD_DOWN:
			this.burrow.getCargoData().unloadAllInstant(this.game, this.burrow);
			break;
		default:
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(Event.class)
	void theCrewIsInsideOrOutAndTheRateFollows(final Event event) throws IOException {
		for (final boolean loaded : new boolean[] { false, true }) {
			final String when = event + (loaded ? " loaded" : "");
			makeGame();
			this.crew.clear();
			this.burrow = create(BURROW, OWNER, 2048, 2048);
			assertRates(when);
			for (int i = 0; i < CREW; i++) {
				this.crew.add(create(PEON, OWNER, 2048 - 200, 2048 + (40 * i)));
			}
			run(1);
			for (int i = 0; i < 3; i++) {
				assertTrue(board(this.crew.get(i)), when);
				assertRates(when);
			}
			run(SECOND);
			if (loaded) {
				again();
			}
			happen(event);
			run(1);
			if (loaded) {
				again();
			}
			run(SECOND);
			final boolean holds = (this.burrow != null) && !this.burrow.isDead() && !this.burrow.isRemovedFromGame()
					&& (this.burrow.getCargoData() != null);
			if (holds) {
				assertRates(when);
				if (this.burrow.getPlayerIndex() == OWNER) {
					assertTrue(board(this.crew.get(3)), when);
					assertRates(when + " with one more");
				}
				while (!this.burrow.getCargoData().isEmpty()) {
					this.burrow.getCargoData().dropUnitByIndex(this.game, this.burrow, 0);
					assertRates(when + " with one less");
				}
			}
			else if ((this.burrow != null) && !this.burrow.isDead() && !this.burrow.isRemovedFromGame()) {
				assertFalse(this.burrow.isDisableAttacks(), when);
				final CUnitAttack attack = this.burrow.getUnitSpecificAttacks().get(0);
				assertEquals(this.burrow.getUnitType().getAttacks().get(0).getCooldownTime(), attack.getCooldownTime(),
						1e-5f, when);
			}
			this.crew.removeIf((peon) -> peon == null);
			assertFree(this.crew, when);
		}
	}
}
