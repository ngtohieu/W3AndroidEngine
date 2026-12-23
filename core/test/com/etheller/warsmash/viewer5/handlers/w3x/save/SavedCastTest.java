package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;

/** Games saved while a spell is cast, in its casting time or its channel, also by a version without the newer fields. */
class SavedCastTest {
	private static final class LastingSpell extends CAbilityNoTargetSpellBase {
		private LastingSpell() {
			super(0, War3ID.fromString("ANcl"));
		}

		@Override
		public int getBaseOrderId() {
			return 0;
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			return true;
		}

		@Override
		public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			return true;
		}
	}

	@Test
	void aSaveInTheCastingTimeKeepsWhenTheCastEventComes() throws Exception {
		final CBehaviorNoTargetSpellBase saved = new CBehaviorNoTargetSpellBase(null, null);
		TestObjects.set(saved, "castStartTick", 100);
		TestObjects.set(saved, "castEventTick", 112);
		final Object loaded = InPlaceOldSave.of(saved, "cast").loadInto(new CBehaviorNoTargetSpellBase(null, null),
				"cast");
		assertEquals(100, TestObjects.get(loaded, "castStartTick"));
		assertEquals(112, TestObjects.get(loaded, "castEventTick"));
	}

	@Test
	void anOlderSaveHasFiredItsCastEventAndWaitsForNone() throws Exception {
		final CBehaviorNoTargetSpellBase saved = new CBehaviorNoTargetSpellBase(null, null);
		TestObjects.set(saved, "castStartTick", 100);
		final Object loaded = InPlaceOldSave.of(saved, "cast")
				.without(CBehaviorNoTargetSpellBase.class, "castEventTick", "channeled")
				.loadInto(new CBehaviorNoTargetSpellBase(null, null), "cast");
		assertEquals(100, TestObjects.get(loaded, "castStartTick"));
		assertEquals(0, TestObjects.get(loaded, "castEventTick"));
	}

	@Test
	void aSaveInAChannelKeepsThatItChanneled() throws Exception {
		keepsThatItChanneled(CBehaviorNoTargetSpellBase.class);
		keepsThatItChanneled(CBehaviorTargetSpellBase.class);
		keepsThatItChanneled(CBehaviorAbilityBuilderBase.class);
		keepsThatItChanneled(CBehaviorAbilityBuilderNoTarget.class);
	}

	private static void keepsThatItChanneled(final Class<? extends CBehavior> type) throws Exception {
		final CBehavior saved = TestObjects.allocate(type);
		TestObjects.set(saved, "doneEffect", true);
		TestObjects.set(saved, "channeling", true);
		TestObjects.set(saved, "channeled", true);
		final CBehavior loaded = (CBehavior) InPlaceOldSave.of(saved, "cast").loadInto(TestObjects.allocate(type),
				"cast");
		assertTrue(loaded.isChanneling());
		assertEquals(true, TestObjects.get(loaded, "channeled"));
		final CBehavior fromOlder = (CBehavior) InPlaceOldSave.of(saved, "cast").without(type, "channeled")
				.loadInto(TestObjects.allocate(type), "cast");
		assertTrue(fromOlder.isChanneling());
		assertEquals(false, TestObjects.get(fromOlder, "channeled"));
	}

	@Test
	void theChannelOfAnOlderSaveIsOneAgainAtItsNextTick() throws Exception {
		final CBehaviorNoTargetSpellBase saved = new CBehaviorNoTargetSpellBase(null, null);
		TestObjects.set(saved, "doneEffect", true);
		TestObjects.set(saved, "channeling", true);
		final CBehaviorNoTargetSpellBase loaded = (CBehaviorNoTargetSpellBase) InPlaceOldSave.of(saved, "cast")
				.without(CBehaviorNoTargetSpellBase.class, "castEventTick", "channeled")
				.loadInto(new CBehaviorNoTargetSpellBase(null, null), "cast");
		TestObjects.set(loaded, "ability", new LastingSpell());
		final CUnit caster = TestObjects.allocate(CUnit.class);
		TestObjects.set(caster, "orders",
				TestObjects.allocate(Class.forName(CUnit.class.getPackageName() + ".CUnitOrderState")));
		TestObjects.set(caster, "life", 1f);
		TestObjects.set(loaded, "unit", caster);
		assertTrue(loaded.leavesAnimation());

		TestObjects.call(loaded, "effect", new Class<?>[] { CSimulation.class }, new Object[] { null });

		assertTrue(loaded.isChanneling());
		assertFalse(loaded.leavesAnimation(), "its caster goes to Stand when it ends");
	}
}
