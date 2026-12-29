package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/** What a computer player's unit minds between equal enemies. */
class ComputerTargetPreferenceTest {
	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CUnit chooser;
	private CUnit near;
	private CUnit far;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.chooser = footman(CUnitTargetChoiceTest.OWN, 0);
		this.near = footman(CUnitTargetChoiceTest.ENEMY, 100);
		this.far = footman(CUnitTargetChoiceTest.ENEMY, 300);
	}

	private CUnit footman(final int owner, final float distance) {
		return this.world.unitAt(owner, 2000 + distance, owner == CUnitTargetChoiceTest.OWN ? 2000 : 2001,
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, java.util.EnumSet.of(
						com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.GROUND)),
				true);
	}

	private void computer() {
		this.world.game.getPlayer(CUnitTargetChoiceTest.OWN).setController(CMapControl.COMPUTER);
	}

	private CUnit taken() {
		assertTrue(this.chooser.autoAcquireAttackTargets(this.world.game, false));
		return this.chooser.getCurrentBehavior().visit(BehaviorTargetUnitVisitor.INSTANCE);
	}

	private void ensnare(final CUnit unit) {
		unit.getAbilities().add(TestObjects.allocate(CBuffEnsnare.class));
	}

	private void poisonous(final CUnit unit) {
		final CAbility poison = TestObjects.allocate(CAbilityAttack.class);
		TestObjects.set(poison, "code", War3ID.fromString("Aspo"));
		unit.getAbilities().add(poison);
	}

	private void poison(final CUnit unit) {
		final CAbility source = TestObjects.allocate(CAbilityAttack.class);
		TestObjects.set(source, "code", War3ID.fromString("Aspo"));
		unit.getAbilities().add(new CBuffStun(9000, War3ID.fromString("Bpoi"), 10) {
			@Override
			public CAbility getSourceAbility() {
				return source;
			}
		});
	}

	@Test
	void aComputersUnitTakesTheOneNotEnsnaredThoughFarther() {
		computer();
		ensnare(this.near);
		assertSame(this.far, taken());
	}

	@Test
	void aPersonsUnitTakesTheNearerOneEnsnaredOrNot() {
		ensnare(this.near);
		assertSame(this.near, taken());
	}

	@Test
	void aComputersPoisonerTakesTheOneNotYetPoisoned() {
		computer();
		poisonous(this.chooser);
		poison(this.near);
		assertSame(this.far, taken());
	}

	@Test
	void aComputersUnitWithoutPoisonTakesTheNearerPoisonedOne() {
		computer();
		poison(this.near);
		assertSame(this.near, taken());
	}
}
