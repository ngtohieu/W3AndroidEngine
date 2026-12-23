package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A wave of an area spell that hits a crowd starts one call for help per unit, each heard by the whole crowd. */
class CallForHelpCostTest {
	private static final int CROWD = 200;

	@Test
	void aCallHeardByACrowdMakesNoListOfIt() throws Exception {
		final OldSaveWorld world = new OldSaveWorld("[yliv]\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nacquire=0\n", "");
		final CSimulation game = world.game;
		final CUnit attacker = game.createUnitSimple(War3ID.fromString("yliv"), 0, 1500, 2000, 0);
		CUnit caller = null;
		for (int i = 0; i < CROWD; i++) {
			caller = game.createUnitSimple(War3ID.fromString("yliv"), 1, 2000 + ((i % 15) * 20), 2000 + ((i / 15) * 20), 0);
		}
		world.step(5);
		final Class<?> aggro = Class.forName(CUnit.class.getPackageName() + ".CUnitAggro");
		final Method find = aggro.getDeclaredMethod("helpersInRange", CUnit.class, CSimulation.class, float.class);
		find.setAccessible(true);
		assertTrue(((List<?>) find.invoke(null, caller, game, 900f)).size() > (CROWD / 2));
		final Method call = aggro.getDeclaredMethod("summonHelpers", CUnit.class, CSimulation.class, CUnit.class,
				float.class);
		call.setAccessible(true);
		final Object[] arguments = { caller, game, attacker, 900f };
		final long bytes = AllocatedBytes.perRun(() -> {
			try {
				call.invoke(null, arguments);
			}
			catch (final IllegalAccessException | InvocationTargetException e) {
				throw new IllegalStateException(e);
			}
		});
		assertTrue(bytes < 500, "bytes per call: " + bytes);
	}
}
