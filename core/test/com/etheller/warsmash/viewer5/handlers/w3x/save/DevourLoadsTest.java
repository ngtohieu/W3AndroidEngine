package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Scripts hear of a devoured unit as of one loaded into its devourer. */
class DevourLoadsTest {
	private static final class Scene extends ContinuedGame.Story {
		private final String code;
		private final String then;

		Scene(final String code, final String then) {
			this.code = code;
			this.then = then;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "acquire=0", "[x002]", OldSaveWorld.FIGHTER,
					"acquire=0", "abilList=Ax01,Ax02", "");
		}

		@Override
		String abilities() {
			return "[Ax01]\ncode=" + this.code + "\nlevels=1\nRng1=600\nDataA1=9\ntargs1=ground,enemy\n"
					+ "[Ax02]\ncode=Advc\nlevels=1\nDataA1=1\nDataB1=5\nDataC1=9\n";
		}

		@Override
		String script() {
			return String.join("\n", "native ConvertUnitEvent takes integer i returns unitevent",
					"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
					"native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
					"native KillUnit takes unit u returns nothing",
					"native GetLoadedUnit takes nothing returns unit", "native GetTransportUnit takes nothing returns unit",
					"function OnTheLoad takes nothing returns nothing",
					"call Say(I2S(GetHandleId(GetTriggerEventId())) + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetLoadedUnit())) + \" \" + I2S(GetHandleId(GetTransportUnit())))",
					this.then, "endfunction", "function main takes nothing returns nothing",
					"local trigger t = CreateTrigger()", "local unit u = CreateUnit(Player(1), 'x001', 1200, 1000, 0)",
					"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_UNIT_LOADED.getEventId() + "), null)",
					"call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent("
							+ JassGameEventsWar3.EVENT_UNIT_LOADED.getEventId() + "))",
					"call TriggerAddAction(t, function OnTheLoad)", "set t = null", "set u = null", "endfunction", "");
		}
	}

	private static void devour(final String code, final int order, final String then) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene(code, then));
		game.playTo(2);
		final CUnit devourer = game.place("x002", 0, 1000, 1000);
		final CUnit victim = game.unit("x001", 1, 0);
		game.playTo(4);
		game.said.clear();
		assertTrue(devourer.order(game.game, order, victim, false));
		game.playTo(80);
		final String who = victim.getHandleId() + " " + victim.getHandleId() + " " + devourer.getHandleId();
		assertEquals(List.of(JassGameEventsWar3.EVENT_PLAYER_UNIT_LOADED.getEventId() + " " + who,
				JassGameEventsWar3.EVENT_UNIT_LOADED.getEventId() + " " + who),
				game.said.stream().map(said -> said.substring(said.indexOf(' ') + 1)).sorted().toList());
		assertEquals(!then.isEmpty(), devourer.getFirstAbilityOfType(CAbilityDevourCargo.class).isEmpty());
		assertEquals(!then.isEmpty(), victim.isRemovedFromGame());
		game.close();
	}

	@Test
	void theDevouredUnitIsLoaded() throws IOException {
		devour("Adev", OrderIds.devour, "");
		devour("ACdv", OrderIds.creepdevour, "");
	}

	@Test
	void aUnitKilledInThatEventLeavesTheDevourerEmpty() throws IOException {
		devour("Adev", OrderIds.devour, "call KillUnit(GetLoadedUnit())");
	}
}
