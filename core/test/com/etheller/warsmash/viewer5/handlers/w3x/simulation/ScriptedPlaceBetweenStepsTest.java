package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** What SetUnitX and GetUnitX do in timers that fire while a walking unit is between two steps. */
class ScriptedPlaceBetweenStepsTest {
	private static final float SPEED = 270;

	private CSimulation game;
	private CUnit unit;
	private JassProgram program;

	@BeforeEach
	void takeOneStep() throws IOException, ReflectiveOperationException {
		final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
		world.setUp();
		this.game = world.game;
		this.unit = world.unitAt(CUnitTargetChoiceTest.OWN, 100, 1000, CTargetType.GROUND, null, true);
		this.unit.walkTo(100 + (SPEED * WarsmashConstants.SIMULATION_STEP_TIME), 1000, this.game.getWorldCollision(),
				this.game.getRegionManager(), this.game.getGameTurnTick());
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);

		this.program = new JassProgram();
		for (final String type : new String[] { "widget", "unit", "destructable", "item", "location" }) {
			this.program.getGlobalScope().loadTypeDefinition(type, "handle");
		}
		final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.game);
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
				.getDeclaredConstructor(environmentType);
		constructor.setAccessible(true);
		final Object natives = constructor.newInstance(environment);
		TestObjects.call(natives, "registerPositionAndMovement", new Class<?>[0]);
	}

	/** A timer that fires so many seconds after the step. */
	private void at(final double seconds) {
		TestObjects.set(this.game, "timerFiringExactTime",
				((this.game.getGameTurnTick() - 1) * (double) WarsmashConstants.SIMULATION_STEP_TIME) + seconds);
	}

	private JassValue call(final String name, final JassValue... rest) {
		final List<JassValue> arguments = new ArrayList<>();
		arguments.add(new HandleJassValue(this.program.getGlobalScope().getHandleType("handle"), this.unit));
		arguments.addAll(List.of(rest));
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(arguments,
				this.program.getGlobalScope(), TestObjects.allocate(TriggerExecutionScope.class));
	}

	private void assertAt(final double x, final double y) {
		assertEquals(x, call("GetUnitX").visit(RealJassValueVisitor.getInstance()), 0.01);
		assertEquals(y, call("GetUnitY").visit(RealJassValueVisitor.getInstance()), 0.01);
	}

	@Test
	void aReadGivesThePlaceOfItsExactTime() {
		at(0.005);
		assertAt(101.35, 1000);
		at(0.010);
		assertAt(102.70, 1000);
	}

	@Test
	void aWrittenPlaceIsReadAtOnceAndTheWalkGoesOnFromIt() {
		at(0.010);
		call("SetUnitX", RealJassValue.of(112.70));
		assertAt(112.70, 1000);
		call("SetUnitY", RealJassValue.of(1010));
		assertAt(112.70, 1010);
		at(0.020);
		assertAt(115.40, 1010);
	}
}
