package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CItemTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;

/** What scripts are told about selections, buffs and random items. */
class ScriptQuestionsTest {
	private static JassValue call(final NativeTestWorld world, final String name, final JassValue... arguments) {
		return world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				world.program.getGlobalScope(), null);
	}

	private static JassValue handle(final NativeTestWorld world, final Object value) {
		return new HandleJassValue(world.program.getGlobalScope().getHandleType("unit"), value);
	}

	private static CUnit unit(final NativeTestWorld world) {
		return world.game.createUnit(War3ID.fromString("x001"), 0, 600, 600, 270);
	}

	private static NativeTestWorld machine(final int player, final boolean network) throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		TestObjects.set(world.viewer, "localPlayerIndex", player);
		if (network) {
			world.viewer.setGameTurnManager(TestObjects.allocate(LockstepTurnManager.class));
		}
		return world;
	}

	private static boolean isSelected(final NativeTestWorld world, final CUnit unit) {
		return call(world, "IsUnitSelected", handle(world, unit), handle(world, world.game.getPlayer(0)))
				.visit(BooleanJassValueVisitor.getInstance());
	}

	/** Player 0's script selects a unit for its own player, as inside a GetLocalPlayer() check. */
	@Test
	void aSelectionOnTheWayIsNoneYetOnAnyMachineOfANetworkGame() throws Exception {
		for (int player = 0; player < 2; player++) {
			final NativeTestWorld world = machine(player, true);
			final CUnit unit = unit(world);
			if (player == 0) {
				call(world, "SelectUnit", handle(world, unit), BooleanJassValue.TRUE);
			}
			assertFalse(isSelected(world, unit), "machine of player " + player);
			world.game.getPlayer(0).getSelection().apply(Collections.emptyList(), Collections.singletonList(unit),
					(changed, selected) -> { });
			assertTrue(isSelected(world, unit), "machine of player " + player);
			if (player == 0) {
				call(world, "ClearSelection");
			}
			assertTrue(isSelected(world, unit), "machine of player " + player);
		}
	}

	@Test
	void aSelectionIsSeenAtOnceWhenNobodyElsePlays() throws Exception {
		final NativeTestWorld world = machine(0, false);
		final CUnit unit = unit(world);
		call(world, "SelectUnit", handle(world, unit), BooleanJassValue.TRUE);
		assertTrue(isSelected(world, unit));
		call(world, "ClearSelection");
		assertFalse(isSelected(world, unit));
	}

	private static CBuff buff(final String... flags) {
		final List<String> set = Arrays.asList(flags);
		return (CBuff) Proxy.newProxyInstance(CBuff.class.getClassLoader(), new Class<?>[] { CBuff.class },
				(proxy, method, args) -> {
					if (method.getName().equals("equals")) {
						return proxy == args[0];
					}
					final String name = method.getName().equals("isCountedAsMagic") ? "isMagic"
							: method.getName().equals("isAutoDispelled") ? "isDispellable" : method.getName();
					return method.getReturnType() == boolean.class ? (Object) set.contains(name) : null;
				});
	}

	private static int count(final NativeTestWorld world, final CUnit unit, final boolean positive,
			final boolean negative, final boolean magic, final boolean physical, final boolean timedLife,
			final boolean aura, final boolean autoDispel) {
		final List<JassValue> arguments = new ArrayList<>(Collections.singletonList(handle(world, unit)));
		for (final boolean flag : new boolean[] { positive, negative, magic, physical, timedLife, aura, autoDispel }) {
			arguments.add(BooleanJassValue.of(flag));
		}
		final JassValue[] all = arguments.toArray(new JassValue[0]);
		final int count = call(world, "UnitCountBuffsEx", all).visit(IntegerJassValueVisitor.getInstance());
		assertEquals(count > 0, call(world, "UnitHasBuffsEx", all).visit(BooleanJassValueVisitor.getInstance()));
		return count;
	}

	@Test
	void magicAndPhysicalLeaveOutTheOtherBuffs() throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final CBuff slow = TestObjects.allocate(CBuffSlow.class);
		assertTrue(slow.isMagic() && slow.isDispellable() && !slow.isPositive());
		TestObjects.set(unit, "abilities",
				new ArrayList<>(Arrays.asList(slow, buff("isPhysical"), buff("isPositive", "isTimedLifeBar"),
						buff("isPositive", "isAura", "isDispellable"), buff("isMagic", "isDispellable"))));
		assertEquals(5, count(world, unit, true, true, false, false, true, true, false));
		assertEquals(5, count(world, unit, false, false, false, false, true, true, false));
		// the slow of Frost Nova is none of magic, physical and auto dispel
		assertEquals(1, count(world, unit, true, true, true, false, true, true, false));
		assertEquals(1, count(world, unit, true, true, false, true, true, true, false));
		assertEquals(0, count(world, unit, true, true, true, true, true, true, false));
		assertEquals(3, count(world, unit, false, true, false, false, true, true, false));
		assertEquals(2, count(world, unit, true, false, false, false, true, true, false));
		assertEquals(4, count(world, unit, true, true, false, false, false, true, false));
		assertEquals(4, count(world, unit, true, true, false, false, true, false, false));
		assertEquals(1, count(world, unit, true, true, false, false, true, true, true));
		call(world, "UnitRemoveBuffs", handle(world, unit), BooleanJassValue.FALSE, BooleanJassValue.FALSE);
		assertEquals(5, count(world, unit, true, true, false, false, true, true, false));
	}

	@Test
	void aRaisedMaximumOfLifeLeavesTheLifeAndALowerOneCutsIt() throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		final CUnit unit = unit(world);
		final int life = (int) unit.getLife();
		call(world, "BlzSetUnitMaxHP", handle(world, unit), IntegerJassValue.of(life * 2));
		assertEquals(life, unit.getLife(), 0.01f);
		assertEquals(life * 2, unit.getMaximumLife());
		call(world, "BlzSetUnitMaxHP", handle(world, unit), IntegerJassValue.of(life / 2));
		assertEquals(life / 2, unit.getLife(), 0.01f);
	}

	/** The scripts of older versions have no constant for the equipment, so their last two are one lower. */
	@Test
	void theConstantsOfARandomItemMeanWhatTheyAreCalled() throws Exception {
		for (final boolean old : new boolean[] { false, true }) {
			final NativeTestWorld world = new NativeTestWorld(true);
			final DataTable table = new DataTable(null);
			table.readTXT(new java.io.ByteArrayInputStream((
					"[iper]\nLevel=3\noldLevel=1\npickRandom=1\nclass=Permanent\n"
							+ "[iart]\nLevel=6\noldLevel=3\npickRandom=1\nclass=Artifact\n").getBytes(java.nio.charset.StandardCharsets.UTF_8)), true);
			final WarcraftData data = new WarcraftData(null);
			data.add(table, "ItemData", true);
			TestObjects.set(world.game, "itemData", new CItemData(data, 0));
			TestObjects.set(world.game, "seededRandom", new Random(3));
			final GlobalScope globals = world.program.getGlobalScope();
			final CItemTypeJass[] values = CItemTypeJass.values();
			final JassValue unknown = handle(world, values[old ? 7 : 8]);
			final JassValue any = handle(world, values[old ? 8 : 9]);
			globals.createGlobal("ITEM_TYPE_UNKNOWN", globals.getHandleType("unit"), unknown);
			globals.createGlobal("ITEM_TYPE_ANY", globals.getHandleType("unit"), any);
			for (int i = 0; i < 20; i++) {
				assertEquals("iper", choose(world, any, 3));
				assertEquals("iart", choose(world, unknown, 3));
				assertEquals("iper", choose(world, handle(world, CItemTypeJass.PERMANENT), 3));
			}
		}
	}

	private static String choose(final NativeTestWorld world, final JassValue itemClass, final int level) {
		return new War3ID(call(world, "ChooseRandomItemEx", itemClass, IntegerJassValue.of(level))
				.visit(IntegerJassValueVisitor.getInstance())).asStringValue();
	}
}
