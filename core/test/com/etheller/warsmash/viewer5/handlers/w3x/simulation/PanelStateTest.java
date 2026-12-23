package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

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
