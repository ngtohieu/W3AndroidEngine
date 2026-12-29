package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Every change of what the info panel and the grid of the selected units show has to tell the panel. */
class PanelStateTest {
	private final UiFrameState state = new UiFrameState();
	private final List<CUnit> selected = new ArrayList<>();
	private CSimulation game;
	private UiFrameWriter writer;

	@BeforeEach
	void setUp() throws IOException, ReflectiveOperationException {
		this.game = new StepBenchWorld(20).game;
		final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
		for (final Field field : AbilityDataUI.class.getDeclaredFields()) {
			if (Map.class.isAssignableFrom(field.getType())) {
				TestObjects.set(pictures, field.getName(), new HashMap<>());
			}
		}
		this.writer = new UiFrameWriter(pictures, new FrameTemplateEnvironment(), new DataTable(StringBundle.EMPTY),
				null, 0);
		for (final CUnit unit : this.game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && !unit.isBuilding() && (this.selected.size() < 3)) {
				this.selected.add(unit);
			}
		}
		select();
		write();
	}

	private void select() {
		final long[] keys = new long[this.selected.size()];
		for (int i = 0; i < keys.length; i++) {
			keys[i] = UiFrameWriter.unitKey(this.selected.get(i).getHandleId(), this.selected.get(i).getCreationSerial());
		}
		this.writer.setSelection(keys, keys.length, this.selected.get(0).getHandleId());
	}

	private int write() {
		this.writer.write(this.game, this.state, 0);
		return this.state.commandCard.layoutVersion;
	}

	private void isTold(final Runnable change) {
		final int before = write();
		assertEquals(before, write(), "nothing changed");
		change.run();
		assertNotEquals(before, write());
	}

	@Test
	void armorOfABuff() {
		isTold(() -> this.selected.get(0).setTemporaryDefenseBonus(3));
	}

	@Test
	void aMaximumOfAScript() {
		isTold(() -> this.selected.get(0).setMaximumLife(this.selected.get(0).getMaximumLife() + 100));
		isTold(() -> this.selected.get(0).setMaximumMana(this.selected.get(0).getMaximumMana() + 100));
	}

	@Test
	void aNameOfAScript() {
		isTold(() -> this.selected.get(0).setName("Another"));
	}

	@Test
	void anotherSelectedUnit() {
		isTold(() -> this.selected.get(2).setMaximumLife(this.selected.get(2).getMaximumLife() + 100));
		isTold(() -> {
			this.selected.remove(2);
			select();
		});
	}

	private void selectBuildingOf(final int owner) {
		final CUnit building = this.selected.get(0);
		final CPlayer player = this.game.getPlayer(owner);
		for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.SHARED_CONTROL }) {
			player.setAlliance(0, type, false);
		}
		TestObjects.set(building, "playerIndex", owner);
		building.getBuildQueue()[0] = building.getTypeId();
		building.getBuildQueueTypes()[0] = QueueItemType.UNIT;
	}

	@Test
	void theQueueOfAnAllysBuildingIsShownButItsOwnersToChange() {
		selectBuildingOf(0);
		write();
		assertTrue(this.state.active.queueShown);
		assertTrue(this.state.active.queueControlled);
		selectBuildingOf(1);
		write();
		assertFalse(this.state.active.queueShown, "an enemy's");
		this.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
		write();
		assertTrue(this.state.active.queueShown);
		assertEquals(1, this.state.active.queueCount);
		assertFalse(this.state.active.queueControlled);
		isTold(() -> this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, true));
		assertTrue(this.state.active.queueControlled);
	}

	@Test
	void theGoldOfAMineIsToldAndGoesDownWithoutAPanelMadeAnew() {
		assertEquals(-1, this.state.active.mineGold);
		final CAbilityGoldMine gold = TestObjects.allocate(CAbilityGoldMine.class);
		gold.setGold(12500);
		isTold(() -> this.selected.get(0).getAbilities().add(gold));
		assertEquals(12500, this.state.active.mineGold);
		final int before = this.state.commandCard.layoutVersion;
		gold.setGold(12490);
		assertEquals(before, write());
		assertEquals(12490, this.state.active.mineGold);
	}

	/** The bars and the life follow the frame by themselves; a panel made anew for them would be so in every step. */
	@Test
	void theLifeOfTheSelectedUnitsMakesNoPanelAnew() {
		write();
		final int before = this.state.commandCard.layoutVersion;
		for (final CUnit unit : this.selected) {
			unit.setLife(this.game, unit.getLife() - 1);
		}
		write();
		assertEquals(before, this.state.commandCard.layoutVersion);
	}
}
