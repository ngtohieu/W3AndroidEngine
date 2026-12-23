package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.value.StructJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StructJassValueVisitor;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton.JassOrderButtonType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityOrderButtonJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.jass.ABConditionJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.AskedScriptLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Whether an ability with a script can be used, and at what, is asked by the interface of the player who looks at it as
 * well as by the game. What such a script changes is changed on that player's machine only. This measures what that can
 * be: two copies of a game, of which one is looked at.
 */
class AbilityCheckScriptTest {
	private static final int ORDER = 852001;

	private static final class Checked extends ContinuedGame.Story {
		private final String body;

		private Checked(final String body) {
			this.body = body;
		}

		@Override
		String units() {
			return "[hfoo]\nHP=400\nmovetp=foot\nspd=270\ncollision=16\n";
		}

		@Override
		String script() {
			return String.join("\n", "type group extends agent", "type ability extends agent",
					"type unitstate extends handle", "type playerstate extends handle", "type destructable extends widget",
					"native CreateGroup takes nothing returns group", "native CreateTimer takes nothing returns timer",
					"native GetRandomInt takes integer a, integer b returns integer",
					"native ConvertUnitState takes integer i returns unitstate",
					"native ConvertPlayerState takes integer i returns playerstate",
					"native SetUnitState takes unit u, unitstate s, real v returns nothing",
					"native SetPlayerState takes player p, playerstate s, integer v returns nothing",
					"native GroupAddUnit takes group g, unit u returns boolean",
					"native ForGroup takes group g, code c returns nothing",
					"native SetUnitUserData takes unit u, integer v returns nothing",
					"native GetUnitUserData takes unit u returns integer",
					"native GetOwningPlayer takes unit u returns player",
					"native GetUnitX takes unit u returns real",
					"native SetUnitX takes unit u, real x returns nothing",
					"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
					"native TimerStart takes timer t, real s, boolean again, code c returns nothing",
					"native TriggerSleepAction takes real s returns nothing", "globals", "integer asked = 0",
					"integer array seen", "endglobals",
					"function Later takes nothing returns nothing",
					"call SetPlayerState(Player(0), ConvertPlayerState(1), 77)", "endfunction", //
					"struct Checks", "integer kept", "method checkUsable takes unit caster, ability source returns nothing", this.body,
					"endmethod", "method checkTargetUnit takes unit caster, ability source, unit target returns nothing",
					this.body, "endmethod", "endstruct", "globals", "Checks checks", "endglobals",
					"function main takes nothing returns nothing",
					"set checks = Checks.create()", "endfunction", "");
		}
	}

	private static CUnit unit(final ContinuedGame game) {
		return game.game.createUnit(War3ID.fromString("hfoo"), 0, 500, 500, 0);
	}

	/** An ability with one button whose checks are the script's. */
	private static CAbilityJass ability(final ContinuedGame game, final CUnit unit) {
		final StructJassValue checks = game.game.getGlobalScope().getGlobal("checks")
				.visit(StructJassValueVisitor.getInstance());
		final CAbilityOrderButtonJass button = new CAbilityOrderButtonJass(1, ORDER);
		button.setStructValue(checks);
		button.setType(JassOrderButtonType.UNIT_TARGET);
		final CAbilityJass ability = TestObjects.allocate(CAbilityJass.class);
		TestObjects.set(ability, "orderButtons", new ArrayList<>(Collections.singletonList(button)));
		TestObjects.set(ability, "globalScope", game.game.getGlobalScope());
		TestObjects.set(ability, "jassAbilityBasicScope",
				CommonTriggerExecutionScope.jassAbilityBasicScope(ability, unit, War3ID.fromString("A000")));
		return ability;
	}

	/** The kinds of rows that are others once one player has looked: at the ability's button, or with it at a unit. */
	private static Set<String> changed(final String body, final boolean pointing) throws IOException {
		final ContinuedGame idle = new ContinuedGame(new Checked(body));
		final ContinuedGame busy = new ContinuedGame(new Checked(body));
		final CUnit unit = unit(busy);
		unit(idle);
		idle.playTo(3);
		busy.playTo(3);
		assertEquals(idle.rows(), busy.rows());
		final CAbilityJass ability = ability(busy, unit);
		if (pointing) {
			ability.checkCanTarget(busy.game, unit, 0, ORDER, false, unit, new BooleanAbilityTargetCheckReceiver<>());
		}
		else {
			ability.checkCanUse(busy.game, unit, 0, ORDER, false, new BooleanAbilityActivationReceiver());
		}
		idle.playTo(20);
		busy.playTo(20);
		final Set<String> rows = new LinkedHashSet<>(idle.rows());
		final Set<String> others = new LinkedHashSet<>(busy.rows());
		final Set<String> both = new LinkedHashSet<>(rows);
		both.retainAll(others);
		rows.addAll(others);
		rows.removeAll(both);
		final Set<String> kinds = new TreeSet<>();
		for (final String row : rows) {
			kinds.add(row.substring(0, row.indexOf(' ')));
		}
		idle.close();
		busy.close();
		return kinds;
	}

	@Test
	void whatTheScriptOfACheckDoesIsDoneOnTheMachineThatAsksOnly() throws IOException {
		final Map<String, String> changes = new LinkedHashMap<>();
		changes.put("local real x = GetUnitX(caster)", "[]");
		changes.put("local player p = GetOwningPlayer(caster)", "[]");
		changes.put("local integer i = GetHandleId(ConvertUnitState(1))", "[]");
		// a check that sleeps ends there, as a condition does
		changes.put("call TriggerSleepAction(0.1)\nset asked = 1", "[]");
		changes.put("set asked = asked + 1", "[jass]");
		changes.put("set seen[3] = 5", "[jass]");
		changes.put("local group g = CreateGroup()", "[handles]");
		changes.put("local integer i = GetRandomInt(1, 100)", "[random]");
		changes.put("call SetUnitState(caster, ConvertUnitState(0), 50)", "[units]");
		changes.put("call SetUnitUserData(caster, GetUnitUserData(caster) + 1)", "[units]");
		changes.put("call SetUnitX(caster, 700)", "[units]");
		changes.put("call SetPlayerState(Player(0), ConvertPlayerState(1), 99)", "[handles, players]");
		changes.put("call CreateUnit(Player(0), 'hfoo', 100, 100, 0)", "[handles, order, players, random, units]");
		changes.put("call TimerStart(CreateTimer(), 0.1, false, function Later)", "[handles, players]");
		final Map<String, String> button = new LinkedHashMap<>();
		final Map<String, String> pointing = new LinkedHashMap<>();
		for (final String body : changes.keySet()) {
			button.put(body, changed(body, false).toString());
			pointing.put(body, changed(body, true).toString());
		}
		assertEquals(changes, button);
		assertEquals(changes, pointing);
	}

	/** A button that cannot be used is asked again for the reason. */
	@Test
	void aRefusedCheckRunsTwice() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Checked("set asked = asked + 1"));
		final CUnit unit = unit(game);
		game.playTo(3);
		ability(game, unit).checkCanUse(game.game, unit, 0, ORDER, false, new BooleanAbilityActivationReceiver());
		assertEquals(2, game.game.getGlobalScope().getGlobal("asked").visit(IntegerJassValueVisitor.getInstance()));
		game.close();
	}

	private static List<String> logged(final String body, final boolean atWork) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Checked(body));
		final CUnit unit = unit(game);
		game.playTo(3);
		final CAbilityJass ability = ability(game, unit);
		final AskedScriptLog log = game.game.getAskedScriptLog();
		game.game.setAtWork(atWork);
		for (int i = 0; i < 3; i++) {
			ability.checkCanUse(game.game, unit, 0, ORDER, false, new BooleanAbilityActivationReceiver());
		}
		game.game.setAtWork(false);
		assertNull(game.game.getGlobalScope().getScriptWatch());
		game.close();
		return log.getLines();
	}

	@Test
	void whatAScriptChangesWhileTheInterfaceAsksIsFoundOnce() throws IOException {
		final Map<String, String> found = new LinkedHashMap<>();
		found.put("local real x = GetUnitX(caster)", "[]");
		found.put("local player p = GetOwningPlayer(caster)", "[]");
		found.put("local integer array a\nset a[1] = 5", "[]");
		found.put("set asked = asked + 1", "[checkUsable sets the global asked]");
		found.put("set seen[3] = 5", "[checkUsable sets an element of seen]");
		found.put("set this.kept = 5", "[checkUsable sets a member of a Checks]");
		found.put("local group g = CreateGroup()", "[checkUsable calls CreateGroup]");
		found.put("local integer i = GetRandomInt(1, 100)", "[checkUsable calls GetRandomInt]");
		found.put("call SetUnitState(caster, ConvertUnitState(0), 50)", "[checkUsable calls SetUnitState]");
		found.put("call SetUnitX(caster, 700)\ncall SetUnitX(caster, 600)", "[checkUsable calls SetUnitX]");
		found.put("local group g = CreateGroup()\ncall GroupAddUnit(g, caster)\ncall ForGroup(g, function Later)",
				"[checkUsable calls CreateGroup, checkUsable calls GroupAddUnit, "
						// the first use of a player gives it its id
						+ "Later calls Player, Later calls SetPlayerState]");
		for (final Map.Entry<String, String> script : found.entrySet()) {
			assertEquals(script.getValue(), logged(script.getKey(), false).toString(), script.getKey());
			assertEquals("[]", logged(script.getKey(), true).toString(), script.getKey());
		}
	}

	@Test
	void aConditionOfAnAbilityIsWatchedWhenTheInterfaceAsksAndNotInAStep() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Checked("set asked = 1"));
		final CUnit unit = unit(game);
		game.playTo(3);
		final ABConditionJass condition = new ABConditionJass(new TriggerBooleanExpression() {
			@Override
			public boolean evaluate(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
				globalScope.runThreadUntilCompletion(
						globalScope.createThread("Later", Collections.emptyList(), triggerScope));
				return true;
			}
		});
		game.game.setAtWork(true);
		assertTrue(condition.callback(game.game, unit, new HashMap<>(), 0));
		game.game.setAtWork(false);
		assertEquals("[]", game.game.getAskedScriptLog().getLines().toString());
		assertTrue(condition.callback(game.game, unit, new HashMap<>(), 0));
		assertEquals("[Later calls SetPlayerState]", game.game.getAskedScriptLog().getLines().toString());
		game.close();
	}
	//BENCH
}
