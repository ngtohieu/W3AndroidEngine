package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

/** A destructable the game removed leaves the game's list; a script variable that holds it keeps it, also in a save. */
class RemovedDestructableTest {
	private static final int FORMAT = 11;

	private static OldSaveWorld world() throws Exception {
		final OldSaveWorld world = new OldSaveWorld();
		final GlobalScope scope = world.game.getGlobalScope();
		final HandleJassType type = scope.registerHandleType("destructable");
		scope.createGlobal("held", type, type.getNullValue());
		for (int i = 0; i < 5; i++) {
			world.plant(500 + (i * 200), 700);
		}
		world.step(1);
		return world;
	}

	private static void hold(final OldSaveWorld world, final CDestructable tree) {
		final GlobalScope scope = world.game.getGlobalScope();
		scope.setGlobal("held", new HandleJassValue(scope.getHandleType("destructable"), tree));
	}

	private static CDestructable held(final OldSaveWorld world) {
		return world.game.getGlobalScope().getAssignableGlobal("held").getValue()
				.visit(ObjectJassValueVisitor.<CDestructable>getInstance());
	}

	private static List<Float> places(final OldSaveWorld world) {
		return world.game.getDestructables().stream().map(CDestructable::getX).collect(Collectors.toList());
	}

	@Test
	void aLongGameOfTreesMadeAndRemovedKeepsOnlyThoseThatStand() throws Exception {
		final OldSaveWorld world = world();
		for (int i = 0; i < 200; i++) {
			final CDestructable tree = world.plant(500, 1500);
			world.game.removeDestructable(tree);
			world.step(1);
			assertTrue(tree.isRemovedFromGame());
			assertNull(world.game.getDestructable(tree.getHandleId()));
		}
		assertEquals(Arrays.asList(500f, 700f, 900f, 1100f, 1300f), places(world));
		world.game.removeDestructable(world.game.getDestructables().get(1));
		assertEquals(5, world.game.getDestructables().size());
		world.step(1);
		assertEquals(Arrays.asList(500f, 900f, 1100f, 1300f), places(world));
	}

	@Test
	void aScriptsRemovedTreeIsStillThatTreeAfterALoadAndNotTheLaterOneWithItsId() throws Exception {
		final OldSaveWorld world = world();
		final CDestructable removed = world.game.getDestructables().get(2);
		world.game.removeDestructable(removed);
		world.step(1);
		CDestructable later = world.plant(3000, 3000);
		for (int i = 0; (later.getHandleId() != removed.getHandleId()) && (i < 50); i++) {
			later = world.plant(3000, 3000 - (i * 10));
		}
		assertEquals(removed.getHandleId(), later.getHandleId());
		hold(world, removed);
		final byte[] file = world.save();

		final OldSaveWorld loaded = world();
		while (loaded.game.getDestructables().size() < world.game.getDestructables().size() + 1) {
			loaded.plant(100, 100);
		}
		loaded.load(file, FORMAT);
		assertEquals(places(world), places(loaded));
		final CDestructable kept = held(loaded);
		assertNotSame(loaded.game.getDestructable(removed.getHandleId()), kept);
		assertTrue(kept.isRemovedFromGame());
		assertTrue(kept.isDead());
		assertEquals(900f, kept.getX());
		assertFalse(loaded.game.getDestructable(removed.getHandleId()).isRemovedFromGame());
		// what a script still does with it does no harm
		kept.setInvulnerable(true);
		loaded.game.removeDestructable(kept);
		loaded.step(5);
		assertEquals(places(world), places(loaded));
	}

	@Test
	void aStandingTreeAScriptHoldsIsTheOneOfTheGame() throws Exception {
		final OldSaveWorld world = world();
		hold(world, world.game.getDestructables().get(3));
		final byte[] file = world.save();
		final OldSaveWorld loaded = world();
		loaded.load(file, FORMAT);
		assertSame(loaded.game.getDestructables().get(3), held(loaded));
	}
}
