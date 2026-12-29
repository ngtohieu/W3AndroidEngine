package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A finished building, built or upgraded, is named to its owner. */
class StructureCompleteAlertTest {
	@Test
	void buildingsAndUpgradesAreReported() {
		final WorkerSite site = new WorkerSite(500, 35, 80, 20);
		final List<Object> reported = new ArrayList<>();
		TestObjects.set(site.game, "commandErrorListener", Proxy.newProxyInstance(
				CommandErrorListener.class.getClassLoader(), new Class<?>[] { CommandErrorListener.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("showStructureCompleteAlert")) {
						reported.add(arguments[0]);
					}
					return null;
				}));
		site.startConstruction();

		site.game.unitConstructFinishEvent(site.building);
		site.game.unitUpgradeFinishEvent(site.building);

		assertEquals(List.of(site.building.getPlayerIndex(), site.building.getPlayerIndex()), reported);
	}
}
