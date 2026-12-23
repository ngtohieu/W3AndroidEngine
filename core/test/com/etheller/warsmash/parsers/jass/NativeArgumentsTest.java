package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

import net.warsmash.parsers.jass.SmashJassParser;

/** What natives do with arguments that once were read and then ignored, in a small game. */
class NativeArgumentsTest {
	private static final int RING = War3ID.fromString("xi01").getValue();
	private static final int POTION = War3ID.fromString("xi02").getValue();

	private NativeTestWorld world;
	private GlobalScope globals;

	@BeforeEach
	void newWorld() throws Exception {
		this.world = new NativeTestWorld();
		this.globals = this.world.program.getGlobalScope();
	}

	private JassValue call(final String name, final JassValue... arguments) {
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.globals, TriggerExecutionScope.EMPTY);
	}

	private JassValue handle(final String type, final Object value) {
		return new HandleJassValue(this.globals.getHandleType(type), value);
	}

	private static JassValue number(final int value) {
		return IntegerJassValue.of(value);
	}

	private static JassValue real(final float value) {
		return RealJassValue.of(value);
	}

	private CItem item(final int type, final float x) {
		return this.world.game.createItem(new War3ID(type), x, 600);
	}

	@Test
	void anItemGivenToAPlayerTakesItsColorOnlyWhenAsked() {
		final CPlayer player = this.world.game.getPlayer(3);
		player.setColor(7);
		final CItem item = item(RING, 600);

		call("SetItemPlayer", handle("item", item), handle("player", player), BooleanJassValue.FALSE);
		assertEquals(3, item.getPlayerIndex());
		assertEquals(-1, item.getScriptColor());

		call("SetItemPlayer", handle("item", item), handle("player", player), BooleanJassValue.TRUE);
		assertEquals(7, item.getScriptColor());
	}

	@Test
	void anItemMadeWithASkinKeepsItsTypeAndShowsTheSkin() {
		final CItem item = call("BlzCreateItemWithSkin", number(RING), real(600), real(600), number(POTION))
				.visit(ObjectJassValueVisitor.getInstance());
		assertEquals(RING, item.getTypeId().getValue());
		assertEquals(POTION, item.getSkinId().getValue());

		final CItem plain = call("BlzCreateItemWithSkin", number(RING), real(600), real(600), number(RING))
				.visit(ObjectJassValueVisitor.getInstance());
		assertEquals(RING, plain.getSkinId().getValue());
	}

	@Test
	void aStoppedSoundIsGivenBackWhenTheScriptIsDoneWithIt() {
		final SimSound kept = sound();
		call("StopSound", handle("sound", kept), BooleanJassValue.FALSE, BooleanJassValue.FALSE);
		assertFalse(kept.isKilled(this.world.game.getGameTurnTick()));

		final SimSound done = sound();
		call("StopSound", handle("sound", done), BooleanJassValue.TRUE, BooleanJassValue.FALSE);
		assertTrue(done.isKilled(this.world.game.getGameTurnTick()));
	}

	private SimSound sound() {
		final SimSound sound = new SimSound(SimSound.Kind.FILE, "own.wav", false, false, false, 0, 0, "", null, null,
				5);
		sound.start(this.world.game.getGameTurnTick());
		return sound;
	}

	/** Many maps give no action and do their work in the filter. */
	@Test
	void anEnumerationWithoutAnActionStillFiltersEveryItemAndDestructable() throws Exception {
		for (int i = 0; i < 3; i++) {
			item(RING, 500 + (i * 100));
			this.world.game.getWorldCollision().addDestructable(this.world.tree());
		}
		for (final String type : new String[] { "rect", "filterfunc" }) {
			if (this.globals.getHandleType(type) == null) {
				this.globals.loadTypeDefinition(type, "handle");
			}
		}
		new SmashJassParser(new StringReader(String.join("\n", "native Filter takes code func returns filterfunc",
				"native EnumItemsInRect takes rect r, filterfunc filter, code actionFunc returns nothing",
				"native EnumDestructablesInRect takes rect r, filterfunc filter, code actionFunc returns nothing",
				"globals", "integer seen = 0", "rect where = null", "code nothingToDo = null", "endglobals",
				"function See takes nothing returns boolean", "set seen = seen + 1", "return true", "endfunction",
				"function Items takes nothing returns nothing",
				"call EnumItemsInRect(where, Filter(function See), null)",
				"call EnumItemsInRect(where, Filter(function See), nothingToDo)", "endfunction",
				"function Trees takes nothing returns nothing",
				"call EnumDestructablesInRect(where, Filter(function See), null)",
				"call EnumDestructablesInRect(where, Filter(function See), nothingToDo)", "endfunction", ""))).scanAndParse(
						"own.j", this.world.program);
		this.world.program.initialize();
		this.globals.setGlobal("where", handle("rect", new Rectangle(0, 0, 2000, 2000)));

		run("Items");
		assertEquals(6, seen());
		run("Trees");
		assertEquals(12, seen());
	}

	private void run(final String function) {
		this.globals.runThreadUntilCompletion(
				this.globals.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
	}

	private int seen() {
		return this.globals.getGlobal("seen").visit(IntegerJassValueVisitor.getInstance());
	}

	private int blightedPoints() {
		int count = 0;
		for (int x = 64; x < 3000; x += 128) {
			for (int y = 64; y < 3000; y += 128) {
				if (call("IsPointBlighted", real(x), real(y)).visit(BooleanJassValueVisitor.getInstance())) {
					count++;
				}
			}
		}
		return count;
	}

	@Test
	void blightOfAnySizeCoversTheMapAndNoMore() {
		final JassValue player = handle("player", this.world.game.getPlayer(0));
		assertEquals(0, blightedPoints());
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
			call("SetBlight", player, real(1500), real(1500), real(100000), BooleanJassValue.TRUE);
			final int all = blightedPoints();
			assertTrue(all > 0);
			call("SetBlight", player, real(1500), real(1500), real(100000), BooleanJassValue.FALSE);
			assertEquals(0, blightedPoints());
			call("SetBlight", player, real(1500), real(1500), real(1e9f), BooleanJassValue.TRUE);
			assertEquals(all, blightedPoints());
			call("SetBlight", player, real(1500), real(1500), real(1e9f), BooleanJassValue.FALSE);
			assertEquals(0, blightedPoints());
			call("SetBlightRect", player, handle("rect", new Rectangle(-1e9f, -1e9f, 2e9f, 2e9f)), BooleanJassValue.TRUE);
			assertEquals(all, blightedPoints());
		});
	}

	@Test
	void aDestructableOfAnUnknownTypeIsNotMade() {
		TestObjects.set(this.world.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> {
							throw new AssertionError("the render side was asked for " + method.getName());
						}));
		assertNull(call("CreateDestructable", number(RING), real(600), real(600), real(0), real(1), number(0))
				.visit(ObjectJassValueVisitor.getInstance()));
		assertNull(call("CreateDeadDestructable", number(RING), real(600), real(600), real(0), real(1), number(0))
				.visit(ObjectJassValueVisitor.getInstance()));
	}
}
