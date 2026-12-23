package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.EnumSet;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CBuffUnsummoning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;

/** Every repair ability takes and refuses the same targets, with the same text. */
class RepairOrderTest extends BuildingTestWorld {
	private CUnit worker;
	private CUnit hall;
	private AbstractCAbilityRepair repair;

	private void start(final String code) throws IOException {
		newGame();
		this.worker = unit(Race.HUMAN.worker, OWNER, SITE_X - 300, SITE_Y);
		this.repair = this.worker.getFirstAbilityOfType(AbstractCAbilityRepair.class);
		if (!code.equals("Ahrp")) {
			this.worker.remove(this.game, this.repair);
			final War3ID id = War3ID.fromString(code);
			this.repair = new CAbilityRepair(this.game.getHandleIdAllocator().createHandleId(), id, id,
					EnumSet.of(CTargetType.STRUCTURE, CTargetType.FRIEND), 0f, 0.35f, 1.5f, 50f);
			this.worker.add(this.game, this.repair);
		}
		this.hall = unit(HALL, OWNER, SITE_X, SITE_Y);
		this.hall.setLife(this.game, 200);
		run(1);
	}

	/** Why the order is refused, or that it is taken. */
	private String answer(final int orderId) {
		final ExternStringMsgTargetCheckReceiver<CWidget> receiver = ExternStringMsgTargetCheckReceiver.getInstance();
		this.repair.checkCanTarget(this.game, this.worker, OWNER, orderId, false, this.hall, receiver.reset());
		return receiver.getTarget() != null ? "taken"
				: receiver.getExternStringKey();
	}

	private String answer(final String code, final Consumer<CUnit> change) throws IOException {
		start(code);
		change.accept(this.hall);
		return answer(this.repair.getBaseOrderId());
	}

	private void unsummon(final CUnit unit) {
		final War3ID id = War3ID.fromString("Buns");
		unit.add(this.game, new CBuffUnsummoning(this.game.getHandleIdAllocator().createHandleId(), id, 0.5f, 50f));
	}

	private void money(final int gold, final int lumber) {
		player(OWNER).setGold(gold);
		player(OWNER).setLumber(lumber);
	}

	@ParameterizedTest
	@ValueSource(strings = { "Ahrp", "Arep", "Aren", "Arst" })
	void eachRefusalHasItsText(final String code) throws IOException {
		assertEquals("taken", answer(code, (unit) -> {
		}));
		assertEquals(CommandStringErrorKeys.TARGET_MUST_BE_LIVING, answer(code, (unit) -> unit.kill(this.game)));
		assertEquals(CommandStringErrorKeys.TARGET_IS_NOT_DAMAGED, answer(code, (unit) -> unit.setLife(this.game, 1000)));
		assertEquals(CommandStringErrorKeys.TARGET_IS_NOT_DAMAGED,
				answer(code, (unit) -> unit.setLife(this.game, 999.5f)));
		assertEquals("taken", answer(code, (unit) -> unit.setLife(this.game, 999)));
		assertEquals(CommandStringErrorKeys.TARGET_IS_BEING_UNSUMMONED, answer(code, this::unsummon));
		assertEquals(CommandStringErrorKeys.UNABLE_TO_TARGET_ILLUSIONS,
				answer(code, (unit) -> TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", true)));
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_GOLD, answer(code, (unit) -> money(0, 1)));
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_LUMBER, answer(code, (unit) -> money(1, 0)));
		assertEquals("taken", answer(code, (unit) -> money(1, 1)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "Ahrp", "Arep" })
	void theFirstReasonIsTold(final String code) throws IOException {
		assertEquals(CommandStringErrorKeys.TARGET_IS_NOT_DAMAGED, answer(code, (unit) -> {
			unit.setLife(this.game, 1000);
			unsummon(unit);
			money(0, 0);
		}));
		assertEquals(CommandStringErrorKeys.TARGET_IS_BEING_UNSUMMONED, answer(code, (unit) -> {
			TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", true);
			unsummon(unit);
			money(0, 0);
		}));
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_GOLD, answer(code, (unit) -> money(0, 0)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "Ahrp", "Arep" })
	void whatTheTypeDoesNotCostIsNotNeeded(final String code) throws IOException {
		assertEquals("taken", answer(code, (unit) -> {
			TestObjects.set(unit.getUnitType(), "goldRepairCost", 0);
			TestObjects.set(unit.getUnitType(), "lumberRepairCost", 0);
			money(0, 0);
		}));
	}

	@ParameterizedTest
	@ValueSource(strings = { "Ahrp", "Arep" })
	void aRightClickIsRefusedWithoutAText(final String code) throws IOException {
		start(code);
		assertEquals("taken", answer(OrderIds.smart));
		money(0, 0);
		assertEquals("", answer(OrderIds.smart));
	}

	@Test
	void aSiteTakesHelpWhateverThePlayerHas() throws IOException {
		start("Ahrp");
		this.hall = startSite(Race.HUMAN, unit(Race.HUMAN.worker, OWNER, SITE_X - 300, SITE_Y - 1000));
		money(0, 0);
		assertEquals("taken", answer(OrderIds.repair));
	}

	/** A map may let a repair ability target items: they have no price for a repair and are refused. */
	@ParameterizedTest
	@ValueSource(strings = { "Ahrp", "Arep" })
	void aDamagedItemIsRefused(final String code) throws IOException {
		start(code);
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "maxLife", 75);
		final CItem item = new CItem(5000, SITE_X, SITE_Y, 20, War3ID.fromString("xi01"), type);
		this.repair.setTargetsAllowed(EnumSet.of(CTargetType.ITEM));
		final ExternStringMsgTargetCheckReceiver<CWidget> receiver = ExternStringMsgTargetCheckReceiver.getInstance();
		this.repair.checkCanTarget(this.game, this.worker, OWNER, this.repair.getBaseOrderId(), false, item,
				receiver.reset());
		assertEquals(CommandStringErrorKeys.UNABLE_TO_TARGET_ITEMS, receiver.getExternStringKey());
	}
}
