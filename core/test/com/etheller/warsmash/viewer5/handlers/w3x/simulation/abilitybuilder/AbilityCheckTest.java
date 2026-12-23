package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.BuilderBench.BenchUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCheckStore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** The interface checks the abilities of the behavior files on one device only: a check must leave no trace. */
class AbilityCheckTest {
	/** Give other abilities, which come from the object data of the game. */
	private static final List<String> NEEDS_ABILITY_DATA = Arrays.asList("AIsb", "ANrc");

	@Test
	void noCheckWritesIntoTheStoreOfAnAbility() {
		int checked = 0;
		final List<String> writes = new ArrayList<>();
		for (final String id : BuilderBench.ids()) {
			if (NEEDS_ABILITY_DATA.contains(id)) {
				continue;
			}
			final BuilderBench bench = new BuilderBench();
			final BenchUnit caster = bench.unit(100, 100);
			final BenchUnit target = bench.unit(200, 100);
			final AbilityPointTarget point = new AbilityPointTarget(150, 100);
			final CAbility made = bench.realAbility(id, caster, 3, "1000", "1000", "1000", "1000", "1000", "1000", "1000",
					"1000", "1000");
			if (!(made instanceof AbilityBuilderActiveAbility)) {
				continue;
			}
			final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) made;
			final Map<String, Object> before = new HashMap<>(ability.getLocalStore());
			for (final int orderId : new int[] { ability.getBaseOrderId(), ability.getOffOrderId() }) {
				for (final boolean autoOrder : new boolean[] { false, true }) {
					ability.checkCanTarget(bench.game, caster, 0, orderId, autoOrder, target, receiver());
					ability.checkCanTarget(bench.game, caster, 0, orderId, autoOrder, point, receiver());
					ability.checkCanTargetNoTarget(bench.game, caster, 0, orderId, autoOrder, receiver());
				}
				ability.checkCanAutoTarget(bench.game, caster, 0, orderId, target, receiver());
				ability.checkCanAutoTarget(bench.game, caster, 0, orderId, point, receiver());
				ability.checkCanAutoTargetNoTarget(bench.game, caster, 0, orderId, receiver());
				ability.checkCanUse(bench.game, caster, 0, orderId, false, new BooleanAbilityActivationReceiver());
			}
			ability.getUIGoldCost();
			ability.getUILumberCost();
			ability.getUIFoodCost();
			final Map<String, Object> after = new HashMap<>(ability.getLocalStore());
			after.entrySet().removeAll(before.entrySet());
			if (!after.isEmpty()) {
				writes.add(id + " " + after.keySet());
			}
			checked++;
		}
		assertEquals(new ArrayList<>(), writes);
		assertTrue(checked > 100, "too few abilities");
	}

	@Test
	void theCastRemembersThePartnerItIsOrderedTo() {
		final BuilderBench bench = new BuilderBench();
		final BenchUnit peasant = bench.unit(100, 100);
		final BenchUnit townHall = bench.unit(200, 100);
		final BenchUnit otherTownHall = bench.unit(300, 100);
		final CAbility bell = bench.realAbility("Amic", townHall, 1);
		final CAbility otherBell = bench.realAbility("Amic", otherTownHall, 1);
		final AbilityBuilderActiveAbility militia = (AbilityBuilderActiveAbility) bench.realAbility("Amil", peasant, 1,
				"hpea", "hmil");
		final int orderId = OrderIdUtils.getOrderId("militiaconvert");
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = receiver();

		militia.checkCanTarget(bench.game, peasant, 0, orderId, false, otherTownHall, receiver);
		assertTrue(receiver.isTargetable());
		assertNull(militia.getLocalStore().get(ABLocalStoreKeys.LASTPARTNERABILITY));

		militia.begin(bench.game, peasant, 0, orderId, false, townHall);
		assertSame(bell, militia.getLocalStore().get(ABLocalStoreKeys.LASTPARTNERABILITY));
		militia.checkCanTarget(bench.game, peasant, 0, orderId, false, otherTownHall, receiver);
		assertSame(bell, militia.getLocalStore().get(ABLocalStoreKeys.LASTPARTNERABILITY));
		assertNotSame(bell, otherBell);
	}

	@Test
	void theStoreOfACheckHidesWhatItRemoved() {
		final ABCheckStore store = new ABCheckStore(Collections.singletonMap("a", 1));
		assertEquals(1, store.put("a", null));
		assertTrue(store.containsKey("a"));
		assertNull(store.get("a"));
		store.remove("a");
		assertFalse(store.containsKey("a"));
		for (int i = 0; i < 9; i++) {
			store.put("key" + i, i);
		}
		assertEquals(8, store.get("key8"));
	}

	private static <T> BooleanAbilityTargetCheckReceiver<T> receiver() {
		return new BooleanAbilityTargetCheckReceiver<>();
	}
}
