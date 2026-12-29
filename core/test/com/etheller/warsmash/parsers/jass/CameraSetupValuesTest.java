package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** A camera setup is a set of values: the camera takes them in the call, with or without a simulation thread. */
class CameraSetupValuesTest {
	private final JassProgram program = new JassProgram();
	private int tick;
	private GameCameraManager camera;

	@BeforeEach
	void makeNatives() {
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		this.camera = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		this.camera.target = new Vector3();
		TestObjects.set(this.camera, "position", new Vector3());
		this.camera.setStepClock(() -> this.tick, (x, y) -> 0);
		steps(1);
		for (final String type : new String[] { "location", "camerasetup" }) {
			this.program.getGlobalScope().registerHandleType(type);
		}
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "war3MapViewer", TestObjects.allocate(War3MapViewer.class));
		TestObjects.set(environment, "meleeUI", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> this.camera));
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(environment, "simulation", game);
		new CameraNatives(environment).register();
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			this.camera.syncToGameStep();
		}
	}

	private JassValue call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(StagedNatives.value(argument));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	private double distance() {
		return call("GetCameraField", CCameraField.TARGET_DISTANCE).visit(RealJassValueVisitor.getInstance());
	}

	private JassValue setup(final double distance) {
		final JassValue setup = call("CreateCameraSetup");
		call("CameraSetupSetField", setup, CCameraField.TARGET_DISTANCE, distance, 0.0);
		return setup;
	}

	@Test
	void changingASetupAfterItsUseLeavesTheCamera() {
		final JassValue setup = setup(1000);
		call("CameraSetupApply", setup, false, false);
		call("CameraSetupSetField", setup, CCameraField.TARGET_DISTANCE, 3000.0, 0.0);
		steps(40);
		assertEquals(1000, distance(), 0.01, "applied at once");

		call("CameraSetupSetField", setup, CCameraField.TARGET_DISTANCE, 2000.0, 0.0);
		call("CameraSetupApplyForceDuration", setup, false, 2.0);
		call("CameraSetupSetField", setup, CCameraField.TARGET_DISTANCE, 500.0, 0.0);
		steps(20);
		assertEquals(1500, distance(), 1, "half the way");
		steps(21);
		assertEquals(2000, distance(), 0.01, "applied over a time");
	}
}
