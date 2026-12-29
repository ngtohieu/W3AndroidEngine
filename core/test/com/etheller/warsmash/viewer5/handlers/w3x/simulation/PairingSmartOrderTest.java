package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePairing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;

/** A smart order on the partner of a pairing ability does what its button does, where the ability is set so. */
class PairingSmartOrderTest extends SimulationTestWorld {
	private static final War3ID WORKER = War3ID.fromString("hpea");
	private static final War3ID PARTNER = War3ID.fromString("Asac");

	private CUnit caster;
	private CUnit partner;

	private CAbilityAbilityBuilderActivePairing pairing(final boolean takesSmartOrder) {
		final CAbilityAbilityBuilderActivePairing pairing = TestObjects
				.allocate(CAbilityAbilityBuilderActivePairing.class);
		TestObjects.set(pairing, "config", TestObjects.allocate(AbilityBuilderConfiguration.class));
		TestObjects.set(pairing, "localStore", new HashMap<String, Object>());
		TestObjects.set(pairing, "targetsAllowed", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(pairing, "pairAbilityId", PARTNER);
		TestObjects.set(pairing, "orderId", 852201);
		TestObjects.set(pairing, "takesSmartOrder", takesSmartOrder);
		return pairing;
	}

	private void start() throws Exception {
		type(WORKER, false, 1, 0, 0);
		makeGame();
		this.caster = create(WORKER, OWNER, 2560, 2560);
		this.partner = create(WORKER, OWNER, 2460, 2560);
		this.partner.add(this.game, new AbilityGenericSingleIconPassiveAbility(
				PARTNER, PARTNER, this.game.getHandleIdAllocator().createId()) {
			@Override
			public void onAdd(final CSimulation game, final CUnit unit) {
			}

			@Override
			public void onRemove(final CSimulation game, final CUnit unit) {
			}
		});
	}

	private CWidget smartTarget(final CAbilityAbilityBuilderActivePairing pairing, final CWidget target) {
		final CWidgetAbilityTargetCheckReceiver receiver = new CWidgetAbilityTargetCheckReceiver();
		pairing.checkCanTarget(this.game, this.caster, OWNER, OrderIds.smart, false, target, receiver);
		return receiver.getTarget();
	}

	@Test
	void aSmartOrderOnAPartnerIsTheButtons() throws Exception {
		start();
		assertSame(this.partner, smartTarget(pairing(true), this.partner));
		assertNull(smartTarget(pairing(false), this.partner));
		assertNull(smartTarget(pairing(true), this.caster), "a unit that is no partner is left to the other abilities");
	}
}
