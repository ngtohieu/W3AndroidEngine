package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Measured (1.29): a script that switches the autocast of an arrow on or off during a walk ends the walk at once. */
class AutocastOfArrowsOrderTest {
	/** The game takes the prepared behaviors away when it starts. */
	@BeforeEach
	@SuppressWarnings("unchecked")
	void prepareAbilityBehaviors() throws Exception {
		final List<AbilityBuilderParser> behaviors = new ArrayList<>();
		AbilityBuilderParserUtil.loadAbilityBuilderFiles(behaviors::add, "assets/abilityBehaviors");
		final Field prepared = AbilityBuilderParserUtil.class.getDeclaredField("PREPARED");
		prepared.setAccessible(true);
		((Map<String, Future<List<AbilityBuilderParser>>>) prepared.get(null)).put("abilityBehaviors",
				CompletableFuture.completedFuture(behaviors));
	}

	private static String arrow(final String id) {
		return "[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=700\nCost1=0\nCool1=0\nDataA1=10\nDataB1=0\n"
				+ "targs1=ground,enemy\nBuffID1=Bdef\n";
	}

	private static void call(final ScriptedMap map, final String function) {
		final GlobalScope globals = map.program.getGlobalScope();
		globals.queueThread(globals.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
		ComputerPlayerNativesTest.run(map.game, 1);
	}

	private static void endsTheWalk(final String give, final String id, final String on, final String off) throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				ComputerPlayersEnduranceTest.unit("arch", 4200, 270, 31, 1, 600, 1.35f, false).replace("abilList=_\n", "")
						+ "abilList=" + id + "\nmanaN=200\nmana0=200\n",
				"", "", arrow(id), new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game,
				"native GroupImmediateOrder takes group g, string order returns boolean\n"
						+ "globals\nunit u\ngroup g\ninteger taken = 0\ninteger order = -1\nendglobals\n"
						+ "function Switch takes string name returns nothing\n"
						+ "if " + give + ", name) then\nset taken = taken + 1\nendif\n"
						+ "set order = GetUnitCurrentOrder(u)\nendfunction\n"
						+ "function On takes nothing returns nothing\ncall Switch(\"" + on + "\")\nendfunction\n"
						+ "function Off takes nothing returns nothing\ncall Switch(\"" + off + "\")\nendfunction\n"
						+ "function Walk takes nothing returns nothing\ncall IssuePointOrder(u, \"move\", 4000, 3100)\n"
						+ "endfunction\nfunction main takes nothing returns nothing\n"
						+ "set u = CreateUnit(Player(0), 'arch', 3000, 3100, 0)\nset g = CreateGroup()\n"
						+ "call GroupAddUnit(g, u)\nendfunction\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		final CUnit unit = map.object("u");
		int taken = 0;
		for (final String order : new String[] { "On", "Off" }) {
			call(map, "Walk");
			ComputerPlayerNativesTest.run(map.game, 20);
			assertEquals(OrderIds.move, unit.getCurrentOrderId());
			call(map, order);
			assertEquals(++taken, map.integer("taken"), order);
			assertEquals(0, map.integer("order"), order);
			final float x = unit.getX();
			ComputerPlayerNativesTest.run(map.game, 20);
			assertEquals(x, unit.getX(), order);
			assertTrue(unit.getCurrentOrderId() == 0);
		}
	}

	@Test
	void searingArrows() throws Exception {
		endsTheWalk("IssueImmediateOrder(u", "AHfa", "flamingarrows", "unflamingarrows");
	}

	@Test
	void blackArrow() throws Exception {
		endsTheWalk("IssueImmediateOrder(u", "ANba", "blackarrowon", "blackarrowoff");
	}

	@Test
	void anOrderToAGroup() throws Exception {
		endsTheWalk("GroupImmediateOrder(g", "AHfa", "flamingarrows", "unflamingarrows");
	}
}
