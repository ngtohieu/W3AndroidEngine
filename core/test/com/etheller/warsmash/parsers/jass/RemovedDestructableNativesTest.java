package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

class RemovedDestructableNativesTest {
	/** A script that still holds a removed gate must not put its walls back into the map, where nothing shows them. */
	@Test
	void lifeGivenToARemovedOneBringsNothingBack() throws Exception {
		final NativeTestWorld world = new NativeTestWorld();
		final PathingGrid grid = world.game.getPathingGrid();
		final int[] closed = new int[16];
		Arrays.fill(closed, 0xFFFF00FF);
		final PathingGrid.RemovablePathingMapInstance pathing = grid.createRemovablePathingOverlayTexture(700, 700, 270,
				new ArgbImage(4, 4, closed));
		pathing.add();
		final CDestructable gate = new CDestructable(world.game.getHandleIdAllocator().createHandleId(), 700, 700, 50,
				world.tree().getDestType(), pathing, null);
		world.game.getWorldCollision().addDestructable(gate);
		assertFalse(grid.isPathable(700, 700, PathingGrid.PathingType.WALKABLE));
		call(world, "RemoveDestructable", gate);
		world.game.update();
		assertTrue(grid.isPathable(700, 700, PathingGrid.PathingType.WALKABLE));
		call(world, "SetWidgetLife", gate, RealJassValue.of(50));
		call(world, "SetDestructableLife", gate, RealJassValue.of(50));
		assertTrue(grid.isPathable(700, 700, PathingGrid.PathingType.WALKABLE));
		assertEquals(0, gate.getLife());
	}

	private static void call(final NativeTestWorld world, final String name, final CDestructable gate,
			final RealJassValue... others) {
		final GlobalScope globals = world.program.getGlobalScope();
		final List<JassValue> arguments = new ArrayList<JassValue>();
		arguments.add(new HandleJassValue(globals.getHandleType("destructable"), gate));
		arguments.addAll(Arrays.asList(others));
		world.program.getJassNativeManager().getUndeclaredNative(name).call(arguments, globals,
				TriggerExecutionScope.EMPTY);
	}
}
