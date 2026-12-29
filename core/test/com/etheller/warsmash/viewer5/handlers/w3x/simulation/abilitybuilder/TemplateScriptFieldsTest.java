package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldValues;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffFromDataField;

/** The abilities made from a template take the values a script sets on them, as every other ability does. */
@SuppressWarnings("unchecked")
class TemplateScriptFieldsTest {
	private final BuilderBench bench = new BuilderBench();

	private CLevelingAbility ability(final String id) {
		this.bench.fields.put("levels", "2");
		for (int level = 1; level <= 2; level++) {
			this.bench.fields.put("DataA" + level, "0.1");
			this.bench.fields.put("DataB" + level, "0.2");
			this.bench.fields.put("Area" + level, "900");
			this.bench.fields.put("BuffID" + level, "Baur");
			this.bench.fields.put("targs" + level, "ground");
		}
		return this.bench.templateAbility(id);
	}

	/** What the natives that set a field do with it. */
	private void set(final CLevelingAbility ability, final String column, final String value) {
		((AbstractCAbility) ability).setScriptField(column + "#0", value);
		ScriptFieldValues.refill(this.bench.game, (AbstractCAbility) ability);
	}

	private static float bonus(final CLevelingAbility ability, final int index) {
		return ((List<?>) TestObjects.get(ability, "statBuffDataFields")).stream()
				.map(field -> ((StatBuffFromDataField) field).getBuff().getValue()).toArray(Float[]::new)[index];
	}

	@Test
	void anAuraTakesTheValuesAScriptSetsOnIt() {
		final BuilderBench.BenchUnit unit = this.bench.unit(100, 100);
		final BuilderBench.BenchUnit friend = this.bench.unit(150, 100);
		final CLevelingAbility aura = ability("AOae");
		final CLevelingAbility other = ability("AOae");
		unit.add(this.bench.game, aura);
		((List<Object>) TestObjects.get(this.bench.game, "newUnits")).add(unit);
		((Set<Object>) TestObjects.get(aura, "auraGroup")).add(friend);

		set(aura, "DataB1", "0.5");
		set(aura, "Area1", "300");
		set(aura, "DataA2", "0.7");
		assertEquals(0.5f, bonus(aura, 0));
		assertEquals(0.1f, bonus(aura, 1));
		assertEquals(300f, TestObjects.get(aura, "range"));
		assertEquals(0.2f, bonus(other, 0));
		assertEquals(900f, TestObjects.get(other, "range"));

		aura.setLevel(this.bench.game, unit, 2);
		assertEquals(0.2f, bonus(aura, 0));
		assertEquals(0.7f, bonus(aura, 1));
		assertEquals(900f, TestObjects.get(aura, "range"));
	}

	@Test
	void theBonusOfAnItemTakesTheValueAScriptSetsWhileItLiesOnTheGround() {
		final CLevelingAbility bonus = ability("AIas");
		set(bonus, "DataA1", "0.4");
		assertEquals(0.4f, bonus(bonus, 0));
		assertEquals(0.1f, bonus(ability("AIas"), 0));
	}

	@Test
	void theBonusAndTheAuraOfADroppedItemTakeItToo() {
		final BuilderBench.BenchUnit unit = this.bench.unit(100, 100);
		final BuilderBench.BenchUnit friend = this.bench.unit(150, 100);
		final CLevelingAbility bonus = ability("AIas");
		unit.add(this.bench.game, bonus);
		unit.remove(this.bench.game, bonus);
		set(bonus, "DataA1", "0.4");
		assertEquals(0.4f, bonus(bonus, 0));

		final CLevelingAbility aura = ability("AOae");
		unit.add(this.bench.game, aura);
		((Set<Object>) TestObjects.get(aura, "auraGroup")).add(friend);
		unit.remove(this.bench.game, aura);
		set(aura, "DataB1", "0.5");
		set(aura, "Area1", "300");
		assertEquals(0.5f, bonus(aura, 0));
		assertEquals(300f, TestObjects.get(aura, "range"));
	}
}
