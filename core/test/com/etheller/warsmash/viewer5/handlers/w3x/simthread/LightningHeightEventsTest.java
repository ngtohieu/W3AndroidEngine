package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A bolt played after its units changed type still starts and ends at the heights they had when it was made. */
class LightningHeightEventsTest {
	private static final String NAME = "CLPB";
	private static final War3ID ALIAS = War3ID.fromString("AOcl");

	/** Unit data whose type ids are the launch heights themselves. */
	private static final class HeightData extends CUnitData {
		HeightData() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public float getProjectileLaunchZ(final War3ID unitTypeId) {
			return Float.intBitsToFloat(unitTypeId.getValue());
		}
	}

	static CSimulation simulation() {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "unitData", TestObjects.allocate(HeightData.class));
		return simulation;
	}

	/** Gives the unit a type with these heights, as a change of type does. */
	static void setType(final CUnit unit, final float launchHeight, final float impactHeight) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "impactZ", impactHeight);
		TestObjects.set(unit, "typeId", new War3ID(Float.floatToRawIntBits(launchHeight)));
		TestObjects.set(unit, "unitType", type);
	}

	private final CSimulation simulation = simulation();
	private final Map<Integer, CUnit> units = new HashMap<>();
	private final CUnit source = unit(1);
	private final CUnit target = unit(2);
	private final RenderEventPool pool = new RenderEventPool();
	private final List<RenderEvent> events = new ArrayList<>();
	private final List<String> played = new ArrayList<>();
	private final BufferingRenderController controller = new BufferingRenderController(new RenderEventSink() {
		@Override
		public RenderEvent begin(final int code) {
			final RenderEvent event = LightningHeightEventsTest.this.pool.obtain();
			event.code = code;
			return event;
		}

		@Override
		public void emit(final RenderEvent event) {
			LightningHeightEventsTest.this.events.add(event);
		}
	}, null);

	private CUnit unit(final int handle) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", handle);
		this.units.put(handle, unit);
		return unit;
	}

	@BeforeEach
	void giveTypes() {
		setType(this.source, 60f, 1f);
		setType(this.target, 2f, 45f);
	}

	/** Plays what was recorded into a controller of the given interfaces, which notes the calls. */
	private void play(final Class<?>... interfaces) {
		final SimulationRenderController target = (SimulationRenderController) Proxy.newProxyInstance(
				LightningHeightEventsTest.class.getClassLoader(), interfaces, (proxy, method, args) -> {
					final List<Object> shown = new ArrayList<>();
					for (final Object arg : args) {
						if (arg != this.simulation) {
							shown.add(arg == this.source ? "source" : arg == this.target ? "target" : arg);
						}
					}
					this.played.add(method.getName() + shown);
					return null;
				});
		final RenderEventPlayer player = new RenderEventPlayer(target, new RenderEventPlayer.Resolver() {
			@Override
			public CUnit unit(final int handle) {
				return LightningHeightEventsTest.this.units.get(handle);
			}

			@Override
			public CItem item(final int handle) {
				return null;
			}

			@Override
			public CDestructable destructable(final int handle) {
				return null;
			}

			@Override
			public CWidget widget(final int handle) {
				return unit(handle);
			}

			@Override
			public CProjectile projectile(final int id) {
				return null;
			}
		}, this.simulation, null);
		for (final RenderEvent event : this.events) {
			player.play(event);
			this.pool.recycle(event);
		}
		this.events.clear();
	}

	private void playWithValues() {
		play(SimulationRenderController.class, RenderEventPlayer.ValueTarget.class);
	}

	private void makeOneOfEach() {
		this.controller.createLightning(this.simulation, NAME, this.source, this.target);
		this.controller.createLightning(this.simulation, NAME, this.source, this.target, 2.5f);
		this.controller.createAbilityLightning(this.simulation, ALIAS, this.source, this.target, 1);
		this.controller.createAbilityLightning(this.simulation, ALIAS, this.source, this.target, 1, -1f);
	}

	@Test
	void boltsKeepTheHeightsOfTheMomentTheyWereMade() {
		makeOneOfEach();
		setType(this.source, 200f, 1f);
		setType(this.target, 2f, 300f);
		playWithValues();
		assertEquals(Arrays.asList(
				"createLightning[CLPB, source, target, null, 60.0, 45.0]",
				"createLightning[CLPB, source, target, 2.5, 60.0, 45.0]",
				"createAbilityLightning[AOcl, source, target, 1, null, 60.0, 45.0]",
				"createAbilityLightning[AOcl, source, target, 1, -1.0, 60.0, 45.0]"), this.played);
	}

	@Test
	void aControllerWithoutValuesGetsThePlainCalls() {
		makeOneOfEach();
		play(SimulationRenderController.class);
		assertEquals(Arrays.asList(
				"createLightning[CLPB, source, target]",
				"createLightning[CLPB, source, target, 2.5]",
				"createAbilityLightning[AOcl, source, target, 1]",
				"createAbilityLightning[AOcl, source, target, 1, -1.0]"), this.played);
	}

	@Test
	void aRecycledEventForgetsTheHeights() {
		makeOneOfEach();
		playWithValues();
		this.played.clear();
		this.controller.createLightning(this.simulation, NAME, this.source, null);
		playWithValues();
		assertEquals(Arrays.asList("createLightning[CLPB, source, null]"), this.played);
	}
}
