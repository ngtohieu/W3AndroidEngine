package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The floating texts of scripts: their numbers, and texts destroyed after their time is over. */
class ScriptTextTagTest {
	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final List<TextTag> drawn = new ArrayList<>();

	@BeforeEach
	void setUp() {
		TestObjects.set(this.game, "scriptTextTags", new ArrayList<>());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> {
							if (method.getName().equals("createTextTag")) {
								final TextTag tag = new TextTag(new Vector3(), new Vector2(), "", Color.WHITE, 100, 0,
										0.024f, -1);
								tag.setPermanent(true);
								this.drawn.add(tag);
								return tag;
							}
							this.drawn.remove(args[0]);
							return null;
						}));
	}

	private TextTag textFor(final float seconds) {
		final TextTag tag = this.game.createTextTag();
		tag.setPermanent(false);
		tag.setLifetimeDuration(seconds);
		return tag;
	}

	private void step() {
		TestObjects.call(this.game, "expireScriptTextTags", new Class<?>[0]);
	}

	@Test
	void aTextDestroyedAfterItsTimeLeavesTheNumberToTheTextThatHasItNow() {
		final TextTag over = textFor(0.01f);
		step();
		assertEquals(Collections.emptyList(), this.game.getScriptTextTags());
		final TextTag second = this.game.createTextTag();
		assertEquals(over.getHandleId(), second.getHandleId());
		this.game.destroyTextTag(over);
		final TextTag third = this.game.createTextTag();
		assertNotEquals(second.getHandleId(), third.getHandleId());
		assertEquals(List.of(second, third), this.drawn);
	}

	@Test
	void aTextPastTheHundredthDestroyedTwiceGivesItsNumberBackOnce() {
		TextTag last = null;
		for (int i = 0; i < 101; i++) {
			last = this.game.createTextTag();
		}
		this.game.destroyTextTag(last);
		this.game.destroyTextTag(last);
		final HandleIdAllocator numbers = (HandleIdAllocator) TestObjects.get(this.game, "handleIdAllocator");
		numbers.endStep();
		final Set<Integer> given = new HashSet<>();
		for (int i = 0; i < 3; i++) {
			given.add(numbers.createHandleId());
		}
		assertEquals(3, given.size(), "two objects have one number: " + given);
	}

	@Test
	void aPermanentOrStoppedTextStaysUntilItIsDestroyed() {
		final TextTag permanent = this.game.createTextTag();
		permanent.setLifetimeDuration(0.01f);
		final TextTag stopped = textFor(0.01f);
		stopped.setSuspended(true);
		for (int i = 0; i < 100; i++) {
			step();
		}
		assertEquals(List.of(permanent, stopped), this.drawn);
		stopped.setSuspended(false);
		step();
		this.game.destroyTextTag(permanent);
		assertEquals(Collections.emptyList(), this.drawn);
	}
}
