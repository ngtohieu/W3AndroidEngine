package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** What scripts were measured to hear and get on 1.29: build orders, names of heroes, ids of events, spells given. */
class MeasuredScriptAnswersTest {
	private static final String STRUCTURE = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\n"
			+ "targType=structure\ntype=mechanical\npathTex=own4\nrace=human\nHP=500\ngoldcost=100\nbldtm=6\n";
	private static final int HOUSE = War3ID.fromString("xb01").getValue();
	private static final int LOCKED = War3ID.fromString("xb02").getValue();
	private static final int POINT_ORDER = 39;

	private static final class Heard extends BehaviorSpells {
		Heard() {
			super("Aslo", "Ahea");
		}

		@Override
		String units() {
			final String hero = "\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=100\nfused=0\nacquire=0\n";
			return super.units() + type("xw02", "Builds=xb01,xb02", "abilList=Arep") + "\n[xb01]" + STRUCTURE
					+ "[xb02]" + STRUCTURE + "Requires=xb01\n" + "[Xh07]\n" + OldSaveWorld.FIGHTER + hero
					+ "Propernames=First,Second,Third\nnameCount=3\n" + "[x0p1]\n" + OldSaveWorld.FIGHTER.replace(
							"weapsOn=1", "weapsOn=0") + "\nmanaN=500\nmana0=500\nabilList=Ahea\nauto=Ahea\n[x0e1]\n"
					+ OldSaveWorld.FIGHTER;
		}

		@Override
		String abilities() {
			return super.abilities() + "\n[Arep]\ncode=Arep\nlevels=1\nRng1=100\nDataA1=0.35\nDataB1=1.5\n"
					+ "targs1=ground,structure,mechanical,friend,player\n";
		}

		@Override
		String script() {
			return "type unitevent extends eventid\nnative IssueBuildOrderById takes unit u, integer id, real x, real y returns boolean\n"
					+ "native GetOrderPointX takes nothing returns real\nnative GetOrderPointY takes nothing returns real\n"
					+ "native UnitAddAbility takes unit u, integer id returns boolean\n"
					+ "native ConvertUnitEvent takes integer i returns unitevent\n"
					+ "function Point takes nothing returns nothing\n"
					+ "call Say(\"at \" + R2S(GetOrderPointX()) + \" \" + R2S(GetOrderPointY()))\nendfunction\n"
					+ "function Ids takes nothing returns nothing\nlocal integer i = 286\nloop\nexitwhen i > 294\n"
					+ "call Say(I2S(GetHandleId(ConvertPlayerUnitEvent(i - 17))) + \" \" + I2S(GetHandleId(ConvertUnitEvent(i))))\nset i = i + 1\nendloop\nendfunction\n"
					+ "function main takes nothing returns nothing\nlocal trigger t = CreateTrigger()\n"
					+ "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + POINT_ORDER
					+ "), null)\ncall TriggerAddAction(t, function Point)\nset t = null\ncall Ids()\nendfunction\n";
		}
	}

	private static boolean flag(final JassValue value) {
		return value == BooleanJassValue.TRUE;
	}

	private static ContinuedGame begun() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Heard());
		game.playTo(2);
		game.said.clear();
		return game;
	}

	@Test
	void aBuildOrderWithoutItsRequirementIsToldButNotGiven() throws IOException {
		final ContinuedGame game = begun();
		final CUnit worker = game.place("xw02", 0, 1000, 1000);
		final CPlayer player = game.game.getPlayer(0);
		player.setGold(500);
		game.said.clear();
		assertTrue(flag(game.call("IssueBuildOrderById", worker, LOCKED, 1290f, 1290f)));
		assertEquals(List.of("2: at 1280.000 1280.000"), game.said.stream().filter(line -> line.contains(": at ")).toList());
		assertEquals(null, worker.getCurrentOrder());
		game.playTo(game.game.getGameTurnTick() + 100);
		assertEquals(500, player.getGold());
		assertEquals(1000, worker.getX());
		assertEquals(0, player.getTechtreeInProgress(new War3ID(LOCKED)));

		game.said.clear();
		assertTrue(flag(game.call("IssueBuildOrderById", worker, HOUSE, 1290f, 1290f)));
		assertEquals(List.of("102: at 1280.000 1280.000"), game.said.stream().filter(line -> line.contains(": at ")).toList());
		game.close();
	}

	@Test
	void aProperNameInUseIsNotGivenAgainWhileOthersAreLeft() throws IOException {
		final ContinuedGame game = begun();
		for (int round = 0; round < 6; round++) {
			final List<CUnit> heroes = new ArrayList<>();
			final TreeSet<String> names = new TreeSet<>();
			for (int i = 0; i < 3; i++) {
				final CUnit hero = game.place("Xh07", i % 2, 1000 + (i * 200), 1000);
				heroes.add(hero);
				names.add(hero.getHeroData().getProperName());
			}
			assertEquals(new TreeSet<>(List.of("First", "Second", "Third")), names);
			final CUnit fourth = game.place("Xh07", 0, 1800, 1000);
			assertTrue(names.contains(fourth.getHeroData().getProperName()));
			heroes.add(fourth);
			for (final CUnit hero : heroes) {
				game.game.removeUnit(hero);
			}
			game.playTo(game.game.getGameTurnTick() + 3);
		}
		game.close();
	}

	@Test
	void theEventsOfSalesOwnersAndSpellsHaveTheirMeasuredHandleIds() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Heard());
		game.playTo(2);
		assertEquals(List.of("0: 272 289", "0: 273 290", "0: 274 291", "0: 275 292", "0: 276 293", "0: 277 294", "0: 278 295",
				"0: 279 296", "0: 280 297"),
				game.said.subList(0, 9));
		game.close();
	}

	@Test
	void aComputerPlayersUnitCastsTheAutocastSpellAScriptGivesIt() throws IOException {
		assertTrue(slows(CMapControl.COMPUTER));
		assertFalse(slows(CMapControl.USER));
	}

	private static boolean slows(final CMapControl control) throws IOException {
		final ContinuedGame game = begun();
		game.game.getPlayer(0).setController(control);
		final CUnit priest = game.place("x0p1", 0, 1000, 1000);
		final CUnit enemy = game.place("x0e1", 1, 1300, 1000);
		game.playTo(game.game.getGameTurnTick() + 40);
		assertTrue(flag(game.call("UnitAddAbility", priest, War3ID.fromString("Aslo").getValue())));
		assertEquals(control == CMapControl.COMPUTER,
				((CAutocastAbility) BehaviorSpells.ability(priest, "Aslo")).isAutoCastOn());
		game.playTo(game.game.getGameTurnTick() + 2);
		assertEquals(control == CMapControl.COMPUTER,
				(priest.getCurrentOrder() != null) && (priest.getCurrentOrder().getOrderId() == OrderIds.slow));
		game.playTo(game.game.getGameTurnTick() + 25);
		final boolean slowed = enemy.getAbilities().stream().anyMatch(ability -> ability instanceof CBuff);
		assertFalse(enemy.isDead());
		game.close();
		return slowed;
	}
}
