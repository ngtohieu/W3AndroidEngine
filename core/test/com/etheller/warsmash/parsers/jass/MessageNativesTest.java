package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** Whose messages the natives put on the screen. */
class MessageNativesTest {
	private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);
	private final StagedNatives natives = new StagedNatives(this.stage);
	private final List<String> shown = new ArrayList<>();

	MessageNativesTest() {
		this.natives.program.getGlobalScope().registerHandleType("texttag");
		this.natives.program.getGlobalScope().registerHandleType("texttagconfigtype");
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.natives.program);
		TestObjects.set(environment, "simulation", this.stage.simulation);
		TestObjects.set(environment, "gameUI", this.stage.root);
		TestObjects.set(environment, "war3MapViewer", this.stage.viewer);
		TestObjects.set(environment, "meleeUI", Proxy.newProxyInstance(WarsmashUI.class.getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("displayTimedText")) {
						this.shown.add((String) arguments[3]);
					}
					return null;
				}));
		new InterfaceNatives(environment).register();
	}

	@AfterEach
	void close() {
		this.stage.close();
	}

	private List<String> shownFor(final int viewedPlayer) {
		TestObjects.set(this.stage.viewer, "viewedReplayPlayer", viewedPlayer);
		this.shown.clear();
		for (int i = 0; i < 2; i++) {
			this.natives.callValue("DisplayTextToPlayer", this.natives.players.get(i), 0.0, 0.0, "text " + i);
			this.natives.callValue("DisplayTimedTextToPlayer", this.natives.players.get(i), 0.0, 0.0, 5.0, "timed " + i);
		}
		this.natives.callValue("DisplayTextToPlayer", null, 0.0, 0.0, "nobody");
		return new ArrayList<>(this.shown);
	}

	@Test
	void aReplayShowsTheMessagesOfThePlayerItIsWatchedAs() {
		assertEquals(Arrays.asList("text 1", "timed 1"), shownFor(1));
		assertEquals(Arrays.asList("text 0", "timed 0"), shownFor(0));
	}
}
