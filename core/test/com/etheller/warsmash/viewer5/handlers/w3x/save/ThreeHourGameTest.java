package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ScriptHandleTable;

/**
 * A map that makes and destroys ten of each kind of handle every second: after three hours no table of the game holds
 * more than it did in the first minutes.
 */
class ThreeHourGameTest {
	private static final int STEPS_OF_AN_HOUR = 20 * 60 * 60;

	private static final class Busy extends ContinuedGame.Story {
		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nName=Fighter\n";
		}

		@Override
		String items() {
			return String.join("\n", "[xi01]", "HP=75", "class=Permanent", "Level=1", "uses=2", "");
		}

		@Override
		String script() {
			return String.join("\n", "type event extends agent", "type group extends agent", "type force extends agent",
					"type location extends agent", "type rect extends agent", "type region extends agent",
					"type effect extends agent", "type texttag extends handle", "type triggercondition extends agent",
					"type triggeraction extends handle", "type conditionfunc extends boolexpr",
					"type filterfunc extends boolexpr", "type unitevent extends eventid", "type limitop extends eventid",
					"type gamestate extends handle", "type igamestate extends gamestate",
					"type fgamestate extends gamestate", "type unitstate extends handle", "type unitpool extends handle",
					"type fogstate extends handle", "type fogmodifier extends agent", "type quest extends agent",
					"type hashtable extends agent", "type playerstate extends handle", "type camerasetup extends handle",
					"type lightning extends handle", "type destructable extends widget", "type questitem extends agent",
					"type defeatcondition extends agent", "type playerevent extends eventid",
					"type itempool extends handle",
					"native Location takes real x, real y returns location",
					"native RemoveLocation takes location l returns nothing",
					"native CreateGroup takes nothing returns group", "native DestroyGroup takes group g returns nothing",
					"native GroupAddUnit takes group g, unit u returns boolean",
					"native GroupEnumUnitsInRange takes group g, real x, real y, real r, boolexpr f returns nothing",
					"native CreateForce takes nothing returns force", "native DestroyForce takes force f returns nothing",
					"native ForceAddPlayer takes force f, player p returns nothing",
					"native CreateTimer takes nothing returns timer", "native DestroyTimer takes timer t returns nothing",
					"native TimerStart takes timer t, real r, boolean b, code c returns nothing",
					"native GetExpiredTimer takes nothing returns timer",
					"native AddSpecialEffect takes string s, real x, real y returns effect",
					"native DestroyEffect takes effect e returns nothing",
					"native BlzRemoveEffect takes effect e returns nothing",
					"native CreateTextTag takes nothing returns texttag",
					"native DestroyTextTag takes texttag t returns nothing",
					"native SetTextTagText takes texttag t, string s, real h returns nothing",
					"native SetTextTagPermanent takes texttag t, boolean b returns nothing",
					"native SetTextTagLifespan takes texttag t, real r returns nothing",
					"native DestroyTrigger takes trigger t returns nothing",
					"native Condition takes code c returns conditionfunc", "native Filter takes code c returns filterfunc",
					"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
					"native TriggerRemoveAction takes trigger t, triggeraction a returns nothing",
					"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
					"native TriggerRegisterTimerExpireEvent takes trigger t, timer m returns event",
					"native TriggerRegisterVariableEvent takes trigger t, string s, limitop o, real r returns event",
					"native TriggerRegisterGameStateEvent takes trigger t, gamestate s, limitop o, real r returns event",
					"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
					"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
					"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
					"native TriggerRegisterUnitStateEvent takes trigger t, unit u, unitstate s, limitop o, real r returns event",
					"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real r returns event",
					"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
					"native TriggerRegisterPlayerChatEvent takes trigger t, player p, string s, boolean b returns event",
					"native TriggerRegisterDeathEvent takes trigger t, widget w returns event",
					"native TriggerRegisterUnitInRange takes trigger t, unit u, real r, boolexpr f returns event",
					"native ConvertLimitOp takes integer i returns limitop",
					"native ConvertFGameState takes integer i returns fgamestate",
					"native ConvertUnitState takes integer i returns unitstate",
					"native ConvertPlayerState takes integer i returns playerstate",
					"native ConvertPlayerEvent takes integer i returns playerevent",
					"native ConvertUnitEvent takes integer i returns unitevent",
					"native Rect takes real a, real b, real c, real d returns rect",
					"native RemoveRect takes rect r returns nothing", "native CreateRegion takes nothing returns region",
					"native RemoveRegion takes region r returns nothing",
					"native RegionAddRect takes region r, rect c returns nothing",
					"native InitHashtable takes nothing returns hashtable",
					"native SaveInteger takes hashtable t, integer a, integer b, integer c returns nothing",
					"native SaveGroupHandle takes hashtable t, integer a, integer b, group g returns boolean",
					"native FlushChildHashtable takes hashtable t, integer a returns nothing",
					"native CreateUnitPool takes nothing returns unitpool",
					"native DestroyUnitPool takes unitpool p returns nothing",
					"native UnitPoolAddUnitType takes unitpool p, integer i, real r returns nothing",
					"native CreateItemPool takes nothing returns itempool",
					"native DestroyItemPool takes itempool p returns nothing",
					"native ConvertFogState takes integer i returns fogstate",
					"native CreateFogModifierRadius takes player p, fogstate s, real x, real y, real r, boolean a, boolean b returns fogmodifier",
					"native FogModifierStart takes fogmodifier f returns nothing",
					"native DestroyFogModifier takes fogmodifier f returns nothing",
					"native CreateQuest takes nothing returns quest", "native DestroyQuest takes quest q returns nothing",
					"native CreateDefeatCondition takes nothing returns defeatcondition",
					"native DestroyDefeatCondition takes defeatcondition d returns nothing",
					"native CreateUnit takes player p, integer i, real x, real y, real f returns unit",
					"native RemoveUnit takes unit u returns nothing", "native KillUnit takes unit u returns nothing",
					"native CreateItem takes integer i, real x, real y returns item",
					"native RemoveItem takes item i returns nothing",
					"native ExecuteFunc takes string s returns nothing", "native TriggerSleepAction takes real r returns nothing",
					"native TriggerExecute takes trigger t returns nothing",
					"globals", "hashtable table = null", "unit walker = null", "integer rounds = 0", "integer expired = 0",
					"integer fired = 0", "real watched = 0", "group g = null", "force f = null", "timer m = null",
					"trigger t = null", "location l = null", "rect r = null", "region n = null", "effect e = null",
					"texttag x = null", "unitpool p = null", "itempool ip = null", "fogmodifier fm = null",
					"quest q = null", "defeatcondition d = null", "unit u = null", "item it = null",
					"triggeraction act = null", "endglobals",
					"function Nothing takes nothing returns nothing", "set fired = fired + 1", "endfunction",
					"function Yes takes nothing returns boolean", "return true", "endfunction",
					"function Expired takes nothing returns nothing", "set expired = expired + 1",
					"call DestroyTimer(GetExpiredTimer())", "endfunction",
					"function Sleeper takes nothing returns nothing", "call TriggerSleepAction(0.1)",
					"set fired = fired + 1", "endfunction",
					"function Locals takes nothing returns nothing", "local location a = Location(1, 2)",
					"local group b = CreateGroup()", "call GroupAddUnit(b, walker)", "call RemoveLocation(a)",
					"call DestroyGroup(b)", "set a = null", "set b = null", "endfunction",
					"function Round takes nothing returns nothing", "set rounds = rounds + 1", "call ExecuteFunc(\"Locals\")",
					"set l = Location(5, 6)", "call GetHandleId(l)", "call RemoveLocation(l)",
					"set g = CreateGroup()", "call GroupEnumUnitsInRange(g, 1000, 1000, 500, Filter(function Yes))",
					"call SaveInteger(table, GetHandleId(g), 1, 5)", "call SaveGroupHandle(table, GetHandleId(g), 2, g)",
					"call FlushChildHashtable(table, GetHandleId(g))", "call DestroyGroup(g)",
					"set f = CreateForce()", "call ForceAddPlayer(f, Player(0))", "call DestroyForce(f)",
					"set m = CreateTimer()", "call TimerStart(m, 0.07, false, function Expired)",
					"set r = Rect(500, 500, 1500, 1500)", "set n = CreateRegion()", "call RegionAddRect(n, r)",
					"set t = CreateTrigger()", "call GetHandleId(t)",
					"call TriggerAddCondition(t, Condition(function Yes))",
					"set act = TriggerAddAction(t, function Nothing)", "call TriggerRemoveAction(t, act)",
					"call TriggerAddAction(t, function Nothing)", "call TriggerRegisterTimerEvent(t, 5, true)",
					"call TriggerRegisterTimerEvent(t, 3, false)", "call TriggerRegisterTimerExpireEvent(t, m)",
					"call TriggerRegisterVariableEvent(t, \"watched\", ConvertLimitOp(4), 5)",
					"call TriggerRegisterGameStateEvent(t, ConvertFGameState(2), ConvertLimitOp(4), 5)",
					"call TriggerRegisterEnterRegion(t, n, null)", "call TriggerRegisterLeaveRegion(t, n, null)",
					"call TriggerRegisterUnitEvent(t, walker, ConvertUnitEvent(52))",
					"call TriggerRegisterUnitStateEvent(t, walker, ConvertUnitState(0), ConvertLimitOp(1), 5)",
					"call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(1), ConvertLimitOp(4), 5)",
					"call TriggerRegisterPlayerEvent(t, Player(0), ConvertPlayerEvent(17))",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(20), null)",
					"call TriggerRegisterPlayerChatEvent(t, Player(0), \"-go\", true)",
					"call TriggerRegisterDeathEvent(t, walker)", "call TriggerRegisterUnitInRange(t, walker, 200, null)",
					"call TriggerExecute(t)", "call DestroyTrigger(t)", "call RemoveRegion(n)", "call RemoveRect(r)",
					"set t = CreateTrigger()", "call TriggerAddAction(t, function Sleeper)", "call TriggerExecute(t)",
					"call DestroyTrigger(t)",
					"set e = AddSpecialEffect(\"own.mdx\", 900, 900)", "call DestroyEffect(e)",
					"set e = AddSpecialEffect(\"own.mdx\", 800, 800)", "call BlzRemoveEffect(e)",
					"set x = CreateTextTag()", "call SetTextTagText(x, \"text\", 0.02)", "call DestroyTextTag(x)",
					"set x = CreateTextTag()", "call SetTextTagPermanent(x, false)", "call SetTextTagLifespan(x, 0.2)",
					"set p = CreateUnitPool()", "call UnitPoolAddUnitType(p, 'x001', 1)", "call DestroyUnitPool(p)",
					"set ip = CreateItemPool()", "call DestroyItemPool(ip)",
					"set fm = CreateFogModifierRadius(Player(0), ConvertFogState(4), 900, 900, 300, true, false)",
					"call FogModifierStart(fm)", "call DestroyFogModifier(fm)",
					"set q = CreateQuest()", "call DestroyQuest(q)", "set d = CreateDefeatCondition()",
					"call DestroyDefeatCondition(d)",
					"set it = CreateItem('xi01', 1400, 1400)", "call RemoveItem(it)",
					"if rounds / 10 * 10 == rounds then", "set u = CreateUnit(Player(0), 'x001', 1500, 1500, 0)",
					"call RemoveUnit(u)", "endif", "endfunction",
					"function main takes nothing returns nothing", "local trigger start = CreateTrigger()",
					"set table = InitHashtable()", "set walker = CreateUnit(Player(0), 'x001', 1000, 1000, 0)",
					"call TriggerRegisterTimerEvent(start, 0.1, true)", "call TriggerAddAction(start, function Round)",
					"set start = null", "endfunction", "");
		}
	}

	/** The number of entries of every list, map and array the game's objects hold, by class and field. */
	private static Map<String, Long> tables(final Object... roots) throws IllegalAccessException {
		final Map<String, Long> sizes = new TreeMap<>();
		final Map<Object, Boolean> seen = new IdentityHashMap<>();
		final Deque<Object> left = new ArrayDeque<>();
		for (final Object root : roots) {
			left.add(root);
		}
		while (!left.isEmpty()) {
			final Object object = left.poll();
			if (seen.put(object, true) != null) {
				continue;
			}
			final Class<?> type = object.getClass();
			if (object instanceof Collection) {
				addAll((Collection<?>) object, left);
			}
			else if (object instanceof Map) {
				addAll(((Map<?, ?>) object).keySet(), left);
				addAll(((Map<?, ?>) object).values(), left);
			}
			else if (type.isArray()) {
				for (int i = 0; !type.getComponentType().isPrimitive() && (i < Array.getLength(object)); i++) {
					if (Array.get(object, i) != null) {
						left.add(Array.get(object, i));
					}
				}
			}
			for (Class<?> at = type; (at != null) && isOwn(at); at = at.getSuperclass()) {
				for (final Field field : at.getDeclaredFields()) {
					if (field.getType().isPrimitive() || Modifier.isStatic(field.getModifiers())) {
						continue;
					}
					field.setAccessible(true);
					final Object value = field.get(object);
					if (value == null) {
						continue;
					}
					left.add(value);
					final int size = value instanceof Collection ? ((Collection<?>) value).size()
							: value instanceof Map ? ((Map<?, ?>) value).size()
									: value.getClass().isArray() ? Array.getLength(value) : 0;
					sizes.merge(at.getName() + "#" + field.getName(), (long) size, Long::sum);
				}
			}
			if (isOwn(type)) {
				sizes.merge(type.getName(), 1L, Long::sum);
			}
		}
		return sizes;
	}

	private static void addAll(final Collection<?> all, final Deque<Object> left) {
		for (final Object one : all) {
			if (one != null) {
				left.add(one);
			}
		}
	}

	private static boolean isOwn(final Class<?> type) {
		return type.getName().startsWith("com.etheller.") || type.getName().startsWith("com.badlogic.gdx.utils.");
	}

	/** The most each table holds in some seconds of the game, as what a round starts takes a few steps to end. */
	private static Map<String, Long> most(final ContinuedGame game) throws IllegalAccessException {
		final Map<String, Long> most = new TreeMap<>();
		for (int i = 0; i < 60; i++) {
			game.playTo(game.game.getGameTurnTick() + 1);
			for (final Map.Entry<String, Long> table : tables(game.game, game.viewer()).entrySet()) {
				most.merge(table.getKey(), table.getValue(), Math::max);
			}
		}
		return most;
	}

	private static int count(final ContinuedGame game, final String name) {
		return game.game.getGlobalScope().getGlobal(name).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void afterThreeHoursEveryTableHoldsWhatItDidAtFirst() throws IOException, IllegalAccessException {
		final ContinuedGame game = new ContinuedGame(new Busy());
		game.playTo(STEPS_OF_AN_HOUR / 12);
		final Map<String, Long> before = most(game);
		final int savedBefore = game.savedBytes();
		game.playTo(3 * STEPS_OF_AN_HOUR);
		final List<String> grown = new ArrayList<>();
		for (final Map.Entry<String, Long> table : most(game).entrySet()) {
			final long was = before.getOrDefault(table.getKey(), 0L);
			// the arrays of the table of handles: they reach as far as the highest id
			if ((table.getValue() > was) && !table.getKey().startsWith(ScriptHandleTable.class.getName() + "#")) {
				grown.add(table.getKey() + ": " + was + " -> " + table.getValue());
			}
		}
		assertEquals(List.of(), grown);
		assertTrue(before.size() > 1000);
		final int saved = game.savedBytes();
		assertTrue(saved < (savedBefore * 1.2), savedBefore + " bytes of a save -> " + saved);
		assertTrue(count(game, "rounds") > 100000);
		assertTrue(count(game, "expired") > 100000);
		assertTrue(count(game, "fired") > 200000);
		game.close();
	}
}
