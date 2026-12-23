package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityBlink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer.CAbilityFarSight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** When Blink takes effect and when its cast ends, measured on 1.29 with casters of different cast points. */
class BlinkCastPointTest {
	private static final float BLINK_DURATION = 0.33f;
	/** Cast point, cast backswing and the end of a Blink cast, in seconds. */
	private static final float[][] CASTERS = { { 0.4f, 0.5f, 0.83f }, { 0.5f, 1.67f, 2.00f }, { 0.3f, 2.4f, 2.73f } };

	private static CUnit caster(final float castPoint, final float castBackswing) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "castPoint", castPoint);
		TestObjects.set(type, "castBackswingPoint", castBackswing);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "abilities", new ArrayList<CAbility>());
		return unit;
	}

	private static <T extends CAbilitySpellBase> T withDuration(final T ability, final float duration) {
		TestObjects.set(ability, "duration", duration);
		return ability;
	}

	private static CAbilityBlink blink(final float duration) {
		return withDuration(new CAbilityBlink(1, War3ID.fromString("AEbl")), duration);
	}

	private static void assertTimes(final float effect, final float end, final CUnit caster,
			final CAbilitySpellBase ability) {
		final CBehaviorTargetSpellBase cast = new CBehaviorTargetSpellBase(caster, ability);
		assertEquals(effect, (float) TestObjects.call(cast, "castPointSeconds", new Class<?>[0]), 1e-5f);
		assertEquals(end, (float) TestObjects.call(cast, "backswingEndSeconds", new Class<?>[0]), 1e-5f);
	}

	@Test
	void blinkTakesEffectAtItsDurationForEveryCasterAndTheBackswingFollows() {
		for (final float[] row : CASTERS) {
			assertTimes(BLINK_DURATION, row[2], caster(row[0], row[1]), blink(BLINK_DURATION));
		}
	}

	@Test
	void anotherSpellWithADurationKeepsTheCastPointOfItsCaster() {
		for (final float[] row : CASTERS) {
			assertTimes(row[0], row[0] + row[1], caster(row[0], row[1]),
					withDuration(new CAbilityFarSight(1, War3ID.fromString("AOfs")), BLINK_DURATION));
		}
	}

	@Test
	void blinkWithADurationOfZeroTakesEffectAtOnceAndTheBackswingFollows() {
		for (final float[] row : CASTERS) {
			assertTimes(0, row[1], caster(row[0], row[1]), blink(0));
		}
	}

	/** Notes the spell events and stands in for everything else a cast asks of its caster. */
	private static class CastingUnit extends CUnit {
		private List<String> log;
		private CBehavior current;

		private CastingUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 event, final CAbility ability,
				final AbilityTarget target) {
			this.log.add(event.name().substring("EVENT_UNIT_SPELL_".length()));
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return this.current;
		}

		@Override
		public void beginCooldown(final CSimulation game, final War3ID abilityId, final float cooldownDuration) {
		}

		@Override
		public float getMana() {
			return 0;
		}

		@Override
		public void setMana(final float mana) {
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			this.log.add("next order");
			return null;
		}
	}

	private static Object ignoring(final Class<?> type) {
		return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, arguments) -> null);
	}

	@Test
	void theFirstStepOfACastWithADurationOfZeroBringsTheEffect() {
		final CUnit plain = caster(0.55f, 0.8f);
		final CastingUnit caster = TestObjects.allocate(CastingUnit.class);
		caster.log = new ArrayList<>();
		TestObjects.set(caster, "unitType", plain.getUnitType());
		TestObjects.set(caster, "abilities", new ArrayList<CAbility>());
		TestObjects.set(caster, "unitAnimationListener", ignoring(CUnitAnimationListener.class));
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "gameTurnTick", 100);
		TestObjects.set(simulation, "timerFiringExactTime", Double.NaN);
		TestObjects.set(simulation, "players", Arrays.asList(TestObjects.allocate(CPlayer.class)));
		TestObjects.set(simulation, "simulationRenderController", ignoring(SimulationRenderController.class));
		final CAbilityBlink blink = withDuration(new CAbilityBlink(1, War3ID.fromString("AEbl")) {
			@Override
			public boolean doEffect(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
				caster.log.add("moved");
				return false;
			}
		}, 0);
		final CBehaviorTargetSpellBase cast = new CBehaviorTargetSpellBase(caster, blink);
		caster.current = cast;
		assertSame(cast, TestObjects.call(cast, "update", new Class<?>[] { CSimulation.class, boolean.class },
				simulation, true));
		assertEquals(Arrays.asList("CHANNEL", "CAST", "EFFECT", "moved"), caster.log);
		assertTrue(cast.isInBackswing());
	}

	@Test
	void blinkFromAnItemTakesEffectAtOnceWithoutABackswing() {
		final CAbilityBlink blink = blink(BLINK_DURATION);
		final CAbilityInventory inventory = TestObjects.allocate(CAbilityInventory.class);
		TestObjects.set(inventory, "chargeOnEffectAbility", blink);
		final CUnit caster = caster(0.4f, 0.5f);
		final ArrayList<CAbility> abilities = new ArrayList<>();
		abilities.add(inventory);
		TestObjects.set(caster, "abilities", abilities);
		assertTimes(0, 0, caster, blink);
	}

	@Test
	void withoutABackswingTheCastEndsAtTheEffect() {
		final CAbilitySpellBase ability = withDuration(new CAbilityBlink(1, War3ID.fromString("AEbl")) {
			@Override
			public boolean hasCastBackswing() {
				return false;
			}
		}, BLINK_DURATION);
		assertTimes(BLINK_DURATION, BLINK_DURATION, caster(0.4f, 0.5f), ability);
	}

	/** Such a save has no exact end of the backswing and counts whole steps of 0.05 s: 16 in 0.83 s. */
	@Test
	void aBlinkInAnOlderSaveEndsOnTheStepOfItsOwnTime() {
		final CBehaviorTargetSpellBase cast = new CBehaviorTargetSpellBase(caster(0.4f, 0.5f), blink(BLINK_DURATION));
		TestObjects.set(cast, "castStartTick", 100);
		assertFalse(backswingOverAt(cast, 115));
		assertTrue(backswingOverAt(cast, 116));
	}

	private static boolean backswingOverAt(final CBehaviorTargetSpellBase cast, final int tick) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "gameTurnTick", tick);
		return (boolean) TestObjects.call(cast, "backswingOver", new Class<?>[] { CSimulation.class }, simulation);
	}
}
