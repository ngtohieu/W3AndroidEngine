package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilitySunderingBlades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityBlink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityHardenedSkin;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityPillage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilitySpikedBarricades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbilityDisableWhileUnderConstructionVisitor;

/** What a script switches off or hides stays so, and does nothing meanwhile. */
class AbilityDisabledByScriptTest {
	private static final War3ID ID = War3ID.fromString("A000");
	private NativeTestWorld world;

	@BeforeEach
	void newWorld() throws Exception {
		this.world = new NativeTestWorld();
	}

	private void call(final String name, final CUnit unit, final War3ID ability, final boolean... flags) {
		final List<JassValue> arguments = new ArrayList<>(Arrays.asList(
				new HandleJassValue(this.world.program.getGlobalScope().getHandleType("unit"), unit),
				IntegerJassValue.of(ability.getValue())));
		for (final boolean flag : flags) {
			arguments.add(BooleanJassValue.of(flag));
		}
		this.world.program.getJassNativeManager().getUndeclaredNative(name).call(arguments,
				this.world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	private CUnit unit(final String type) {
		return this.world.game.createUnit(War3ID.fromString(type), 0, 600, 600, 270);
	}

	private static String listeners(final CUnit unit) {
		final StringBuilder counts = new StringBuilder();
		for (final Field field : CUnit.class.getDeclaredFields()) {
			if (field.getName().endsWith("Listeners")) {
				final Object held = TestObjects.get(unit, field.getName());
				final List<Object> all = new ArrayList<>();
				if (held instanceof Map) {
					((Map<?, ?>) held).values().forEach(some -> all.addAll((List<?>) some));
				}
				else {
					all.addAll((List<?>) held);
				}
				counts.append(field.getName()).append(all.size()).append(' ');
			}
		}
		return counts.toString();
	}

	@Test
	void aPassiveAbilitySwitchedOffByAScriptDoesNothing() {
		for (final CAbility ability : new CAbility[] { new CAbilitySunderingBlades(20, ID, ID),
				new CAbilityPillage(20, ID, ID),
				new CAbilitySpikedBarricades(20, ID, ID), new CAbilityHardenedSkin(20, ID, ID) }) {
			if (ability instanceof CAbilitySpell) {
				((CAbilitySpell) ability).populate(AreaSpellGame.table("[A000]\ncode=A000\nAnimnames=spell\ntargs1=ground\n").get("A000"), 1);
			}
			final String name = ability.getClass().getSimpleName();
			final CUnit unit = unit("x001");
			final String without = listeners(unit);
			unit.add(this.world.game, ability);
			final String with = listeners(unit);
			assertNotEquals(without, with, name);
			call("BlzUnitDisableAbility", unit, ID, true, false);
			assertEquals(without, listeners(unit), name);
			call("BlzUnitDisableAbility", unit, ID, false, false);
			assertEquals(with, listeners(unit), name);
			unit.remove(this.world.game, ability);
			assertEquals(without, listeners(unit), name);
		}
	}

	@Test
	void aHeroKeepsItsItemsWhenAScriptSwitchesItsInventoryOff() {
		final CUnit hero = unit("Xh01");
		final CItem ring = this.world.game.createItem(War3ID.fromString("xi01"), 600, 600);
		hero.getInventoryData().giveItem(this.world.game, hero, ring, false);
		assertNotNull(hero.getInventoryData().getItemInSlot(0));
		call("BlzUnitDisableAbility", hero, War3ID.fromString("AInv"), true, true);
		assertNotNull(hero.getInventoryData().getItemInSlot(0));
	}

	@Test
	void aFinishedBuildingDoesNotShowAHiddenAbility() {
		final CUnit building = unit("x0b1");
		final CAbility[] abilities = new CAbility[4];
		final War3ID[] ids = new War3ID[4];
		for (int i = 0; i < abilities.length; i++) {
			ids[i] = War3ID.fromString("A00" + i);
			abilities[i] = new CAbilityBlink(20 + i, ids[i]);
			building.add(this.world.game, abilities[i]);
		}
		call("BlzUnitHideAbility", building, ids[1], true);
		building.setConstructing(true);
		building.add(this.world.game, new CAbilityBuildInProgress(30));
		for (final CAbility ability : building.getAbilities()) {
			ability.visit(AbilityDisableWhileUnderConstructionVisitor.INSTANCE);
		}
		assertEquals("[false, false, false, false]", shown(abilities));
		// Hidden and shown again while the building is not finished.
		call("BlzUnitHideAbility", building, ids[2], true);
		call("BlzUnitHideAbility", building, ids[3], true);
		call("BlzUnitHideAbility", building, ids[3], false);
		building.setConstructionPercent(this.world.game, 100);
		for (int i = 0; (i < 10) && building.isConstructing(); i++) {
			this.world.game.update();
		}
		assertTrue(!building.isConstructing());
		assertEquals("[true, false, false, true]", shown(abilities));
	}

	private static String shown(final CAbility[] abilities) {
		final List<Boolean> shown = new ArrayList<>();
		for (final CAbility ability : abilities) {
			shown.add(ability.isIconShowing());
		}
		return shown.toString();
	}
}
