package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What scripts hear of a unit that goes aboard a transport. */
class BoardingEventsTest {
	private static final class Scene extends ContinuedGame.Story {
		private final String whenStopped;

		Scene(final String whenStopped) {
			this.whenStopped = whenStopped;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "acquire=0", "cargoSize=1", "[x0z1]",
					OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly"), "acquire=0", "moveHeight=200",
					"abilList=Acar,Aloa,Adro", "");
		}

		@Override
		String abilities() {
			final String own = "\nlevels=1\nRng1=600\nArea1=400\nDataA1=8\ntargs1=ground,friend,player,vuln,invu,nonhero,hero\n";
			return "[Acar]\ncode=Acar" + own + "[Aloa]\ncode=Aloa" + own + "[Adro]\ncode=Adro" + own;
		}

		@Override
		String script() {
			return String.join("\n", "native GetIssuedOrderId takes nothing returns integer",
					"native KillUnit takes unit u returns nothing",
					"function OnTheOrder takes nothing returns nothing",
					"call Say(\"order \" + I2S(GetIssuedOrderId()))", this.whenStopped, "endfunction",
					"function OnTheLoad takes nothing returns nothing", "call Say(\"loaded\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER.getEventId() + "), null)",
					"call TriggerAddAction(t, function OnTheOrder)", "set t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_UNIT_LOADED.getEventId() + "), null)",
					"call TriggerAddAction(t, function OnTheLoad)", "set t = null", "endfunction", "");
		}
	}

	private static ContinuedGame boarding(final boolean itself, final String whenStopped) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene(whenStopped));
		game.playTo(2);
		final CUnit ship = game.place("x0z1", 0, 1000, 1000);
		final CUnit passenger = game.place("x001", 0, 1200, 1000);
		game.playTo(4);
		game.said.clear();
		if (itself) {
			passenger.order(game.game, OrderIds.smart, ship);
		}
		else {
			ship.order(game.game, OrderIds.load, passenger);
		}
		game.playTo(80);
		return game;
	}

	@Test
	void aUnitThatGoesAboardIsStoppedBeforeItIsLoaded() throws IOException {
		for (final boolean itself : new boolean[] { true, false }) {
			final ContinuedGame game = boarding(itself, "");
			assertEquals(List.of("4: order " + OrderIds.stop, "4: loaded"), game.said, "by itself " + itself);
			assertEquals(game.unit("x0z1", 0, 0), game.unit("x001", 0, 0).getLoadedIn());
			game.close();
		}
	}

	@Test
	void aUnitKilledInThatEventIsNotLoaded() throws IOException {
		final ContinuedGame game = boarding(true, "call KillUnit(GetTriggerUnit())");
		assertEquals(List.of("4: order " + OrderIds.stop), game.said);
		assertEquals(0, game.unit("x0z1", 0, 0).getCargoData().getCargoCount());
		game.close();
	}
}
