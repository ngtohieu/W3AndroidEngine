package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.ChannelSpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

class ChannelSpellTest {
	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return null;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	/** A unit whose orders are only noted: what an order does to a unit is not what these tests are about. */
	private static final class NotingUnit extends CUnit {
		private List<Boolean> lockedAtOrder;

		NotingUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public void order(final CSimulation game, final COrder order, final boolean queue) {
			this.lockedAtOrder.add(isChannelOrdersLocked());
			// a stop that is not refused ends the channel
			for (final CAbility ability : getAbilities()) {
				if (ability instanceof CAbilityChannel) {
					((CAbilityChannel) ability).doChannelEnd(game, this, null, true);
				}
			}
		}
	}

	private static CAbilityChannel channel(final int handleId) {
		final CAbilityChannel ability = new CAbilityChannel(handleId, War3ID.fromString("ANcl"));
		final ChannelSpell spell = ability.getChannelSpell();
		TestObjects.set(spell, "followThroughTime", 5f);
		TestObjects.set(spell, "disableOtherAbilities", true);
		return ability;
	}

	private static CSimulation simulation() {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(simulation, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> null));
		return simulation;
	}

	private static CUnit unitWith(final CAbility... abilities) {
		final CUnit unit = TestObjects.allocate(NotingUnit.class);
		TestObjects.set(unit, "orders", new CUnitOrderState());
		TestObjects.set(unit, "abilities", new ArrayList<>(List.of(abilities)));
		TestObjects.set(unit, "disabledAbilities", new ArrayList<CAbility>());
		TestObjects.set(unit, "stateNotifier", new CUnitStateListener.CUnitStateNotifier());
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "lockedAtOrder", new ArrayList<Boolean>());
		return unit;
	}

	@Test
	void theLockComesOnWhenTheChannelBeginsAndOffWhenItEnds() {
		final CAbilityChannel cast = channel(1);
		final CAbilityChannel other = channel(2);
		final CUnit unit = unitWith(cast, other);
		assertFalse(unit.isChannelOrdersLocked());

		assertTrue(cast.doEffect(simulation(), unit, null));
		assertTrue(unit.isChannelOrdersLocked());
		assertTrue(other.isDisabled());

		cast.doChannelEnd(simulation(), unit, null, false);
		assertFalse(unit.isChannelOrdersLocked());
		assertFalse(other.isDisabled());
		assertFalse(cast.isDisabled());
	}

	@Test
	void aChannelThatLosesItsAbilityLiftsTheLockAndEnablesTheOthersAgain() {
		final CAbilityChannel cast = channel(1);
		final CAbilityChannel other = channel(2);
		final CUnit unit = unitWith(cast, other);
		cast.doEffect(simulation(), unit, null);
		assertTrue(unit.isChannelOrdersLocked());

		unit.remove(simulation(), cast);
		assertFalse(unit.isChannelOrdersLocked());
		assertFalse(other.isDisabled());
		assertEquals(1, unit.getAbilities().size());
	}

	@Test
	void aRemovedAbilityThatDoesNotChannelLeavesTheLock() {
		final CAbilityChannel cast = channel(1);
		final CAbilityChannel idle = channel(2);
		final CUnit unit = unitWith(cast, idle);
		cast.doEffect(simulation(), unit, null);

		unit.remove(simulation(), idle);
		assertTrue(unit.isChannelOrdersLocked());
	}

	@Test
	void anIdleOrderTheEngineGivesIsNotRefusedByTheLockAndEndsTheChannel() {
		final CAbilityChannel cast = channel(1);
		final CAbilityChannel other = channel(2);
		final NotingUnit unit = (NotingUnit) unitWith(cast, other);
		cast.doEffect(simulation(), unit, null);

		unit.orderIdleByEngine(simulation());
		assertEquals(List.of(false), unit.lockedAtOrder);
		assertFalse(unit.isChannelOrdersLocked());
		assertFalse(other.isDisabled());
	}

	@Test
	void aUnitThatDiesOrIsRaisedWhileLockedLosesTheLock() {
		final CAbilityChannel cast = channel(1);
		final CAbilityChannel other = channel(2);
		final CUnit unit = unitWith(cast, other);
		cast.doEffect(simulation(), unit, null);

		unit.releaseChannelOrdersLock(simulation());
		assertFalse(unit.isChannelOrdersLocked());
		assertFalse(other.isDisabled());
		assertFalse(cast.getChannelSpell().isLockingOrders());
	}

	@Test
	void theLockAndTheDisabledAbilitiesSurviveASavedGame() throws IOException {
		final CAbilityChannel cast = channel(1);
		final CAbilityChannel other = channel(2);
		final CUnit unit = unitWith(cast, other);
		cast.doEffect(simulation(), unit, null);

		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(unit);
		}
		final CUnit loaded;
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			loaded = (CUnit) new SavedObjectGraph.Reader(new Rules(), writer.finishTable(), bodies).readRoot();
		}
		assertTrue(loaded.isChannelOrdersLocked());
		final CAbilityChannel loadedCast = (CAbilityChannel) loaded.getAbilities().get(0);
		final CAbilityChannel loadedOther = (CAbilityChannel) loaded.getAbilities().get(1);
		assertTrue(loadedCast.getChannelSpell().isLockingOrders());
		assertTrue(loadedOther.isDisabled());

		// and the loaded channel ends as a new one does
		loadedCast.doChannelEnd(simulation(), loaded, null, false);
		assertFalse(loaded.isChannelOrdersLocked());
		assertFalse(loadedOther.isDisabled());
	}

	/** The effect types shown at the cast of a spell with this follow through and art duration. */
	private static List<Object> artAtCast(final float followThroughTime, final float artDuration) {
		final CAbilityChannel cast = channel(1);
		TestObjects.set(cast.getChannelSpell(), "followThroughTime", followThroughTime);
		TestObjects.set(cast.getChannelSpell(), "artDuration", artDuration);
		final List<Object> shown = new ArrayList<>();
		final CSimulation simulation = simulation();
		TestObjects.set(simulation, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
							if (method.getName().equals("spawnTemporarySpellEffectOnUnit")) {
								shown.add(args[2]);
							}
							return null;
						}));
		cast.getChannelSpell().showCastArt(simulation, unitWith(cast), cast, null);
		return shown;
	}

	@Test
	void theCasterArtIsShownAtTheCastOfAChannelWithNoArtDuration() {
		assertEquals(List.of(CEffectType.CASTER), artAtCast(2f, 0f));
		assertEquals(List.of(CEffectType.CASTER), artAtCast(0f, 0f));
		assertEquals(List.of(CEffectType.CASTER), artAtCast(0f, 1f));
		// with both, the channel's first tick shows it
		assertEquals(List.of(), artAtCast(2f, 1f));
	}
}
