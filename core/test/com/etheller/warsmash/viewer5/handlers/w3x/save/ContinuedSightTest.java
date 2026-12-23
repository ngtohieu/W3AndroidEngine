package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** All that gives sight and detection is saved with the game: the cells of every player are the same step for step. */
class ContinuedSightTest {
	private static final String QUIET = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0");
	static final String[] CASTS = { "Afae", "AOfs", "Afla", "AIso", "Adev", "Advc", "Ashs", "AItb", "Aeye",
			"Adet", "Apiv", "Aesn", "Aply", "Aivs" };

	/** One caster for each spell of player 0, the units of player 1 they are cast on, and a script's reveals. */
	static final class Sight extends ContinuedGameTest.Scripted {
		private static final String[] AT_UNITS = { "Afae", "AIso", "Adev", "Ashs", "Aply" };
		private static final int[] UNIT_ORDERS = { OrderIds.faeriefire, OrderIds.itemsoultrap, OrderIds.devour,
				OrderIds.shadowsight, OrderIds.polymorph };

		Sight() {
			super("type alliancetype extends handle", "native ConvertAllianceType takes integer i returns alliancetype",
					"native SetPlayerAlliance takes player p, player q, alliancetype a, boolean b returns nothing",
					"native UnitShareVision takes unit u, player p, boolean share returns nothing",
					"native CreateFogModifierRadius takes player p, fogstate s, real x, real y, real r, boolean shared, boolean after returns fogmodifier",
					"native SetFogStateRect takes player p, fogstate s, rect r, boolean shared returns nothing",
					"native SetFogStateRadius takes player p, fogstate s, real x, real y, real r, boolean shared returns nothing",
					"native IsVisibleToPlayer takes real x, real y, player p returns boolean",
					"native IsFoggedToPlayer takes real x, real y, player p returns boolean",
					"native IsMaskedToPlayer takes real x, real y, player p returns boolean",
					"native IsUnitDetected takes unit u, player p returns boolean",
					"native FogMaskEnable takes boolean b returns nothing",
					"native FogEnable takes boolean b returns nothing",
					"native RemoveRect takes rect r returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean b returns nothing", "globals",
					"fogmodifier inRect", "fogmodifier circle", "fogmodifier dark", "rect area", "integer count = 0",
					"unit lent", "unit hidden", "endglobals",
					"function B2I takes boolean b returns integer", "if b then", "return 1", "endif", "return 0",
					"endfunction", "function SayAt takes real x, real y, player p returns nothing",
					"call Say(I2S(B2I(IsVisibleToPlayer(x, y, p))) + I2S(B2I(IsFoggedToPlayer(x, y, p))) + I2S(B2I(IsMaskedToPlayer(x, y, p))))",
					"endfunction", "function Tick takes nothing returns nothing", "set count = count + 1",
					"call SayAt(3400, 3400, Player(0))", "call SayAt(3400, 3400, Player(1))",
					"call SayAt(3400, 300, Player(0))", "call SayAt(3400, 300, Player(3))",
					"call Say(\"detected \" + I2S(B2I(IsUnitDetected(hidden, Player(0)))))", "if count == 2 then",
					"call FogModifierStart(inRect)", "call FogModifierStart(inRect)", "call FogModifierStart(dark)",
					"call RemoveRect(area)", "elseif count == 4 then", "call FogModifierStart(circle)",
					"call UnitShareVision(lent, Player(3), true)",
					"call SetPlayerAlliance(Player(1), Player(0), ConvertAllianceType(5), true)",
					"elseif count == 7 then", "call FogModifierStop(inRect)", "call SetUnitOwner(lent, Player(3), true)",
					"call FogMaskEnable(false)", "elseif count == 9 then", "call DestroyFogModifier(inRect)",
					"call SetPlayerAlliance(Player(1), Player(0), ConvertAllianceType(5), false)",
					"call SetFogStateRect(Player(0), ConvertFogState(1), Rect(0, 0, 2000, 2000), false)",
					"call SetFogStateRadius(Player(3), ConvertFogState(4), 300, 300, 600, true)",
					"call FogMaskEnable(true)", "elseif count == 11 then", "call UnitShareVision(lent, Player(3), false)",
					"call FogEnable(false)", "elseif count == 12 then", "call FogEnable(true)", "call ShowUnit(hidden, false)",
					"elseif count == 14 then", "call ShowUnit(hidden, true)", "call DestroyFogModifier(circle)",
					"call DestroyFogModifier(circle)", "endif", "endfunction", "function main takes nothing returns nothing",
					"set area = Rect(3200, 3200, 3600, 3600)",
					"set inRect = CreateFogModifierRect(Player(0), ConvertFogState(4), area, true, false)",
					"set circle = CreateFogModifierRadius(Player(0), ConvertFogState(4), 3400, 300, 500, false, false)",
					"set dark = CreateFogModifierRadius(Player(1), ConvertFogState(1), 2500, 1500, 500, false, true)",
					"set lent = CreateUnit(Player(1), 'x001', 3400, 2000, 0)",
					"set hidden = CreateUnit(Player(1), 'x005', 1500, 3000, 0)",
					"call TimerStart(CreateTimer(), 1, true, function Tick)", "endfunction");
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return super.units() + String.join("\n", "[x002]", QUIET, "manaN=2000", "mana0=2000",
					"abilList=Afae,AOfs,Afla,AIso,Adev,Advc,Ashs,AItb,Aply,Aivs", "[x003]", QUIET, "abilList=Adet",
					"[x005]", QUIET, "abilList=Apiv", "[x006]", QUIET, "weapsOn=0", "");
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : CASTS) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=6\nHeroDur1=6\nArea1=400\n"
						+ "BuffID1=B" + id.substring(1) + "\nDataA1=" + (id.equals("Apiv") ? "0.5" : "3")
						+ (id.equals("Aply") ? "\nDataB1=x006\nDataC1=x006\nDataD1=x006\nDataE1=x006\n"
								: "\nDataB1=0.5\nDataC1=9\nUnitID1=x001\n")
						+ "targs1=ground,enemy,friend,self,mechanical,vuln,invu\n");
			}
			return text.toString();
		}

		@Override
		String misc() {
			return SightLifeTest.REVEALS;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < AT_UNITS.length; i++) {
					game.place("x002", 0, 500, 500 + (i * 400));
					game.place("x006", 1, 900, 500 + (i * 400));
				}
				game.place("x002", 0, 1500, 2700);
				game.place("x003", 0, 1500, 3300);
				game.place("x001", 0, 2500, 2500);
				game.place("x006", 1, 2600, 2500);
			}
			if (step == 12) {
				for (int i = 0; i < AT_UNITS.length; i++) {
					game.order(game.unit("x002", 0, i), AT_UNITS[i], UNIT_ORDERS[i], game.unit("x006", 1, i).getHandleId(),
							false);
				}
				final CUnit other = game.unit("x002", 0, AT_UNITS.length);
				game.order(other, "AOfs", OrderIds.farsight, 4000, 2400, false);
				game.order(other, "Afla", OrderIds.flare, 2000, 3900, true);
				game.order(other, "AItb", OrderIds.itemdustofappearance, true);
				game.order(game.unit("x001", 0, 0), "CAbilityAttack", OrderIds.attack,
						game.unit("x006", 1, AT_UNITS.length).getHandleId(), false);
			}
			if (step == 60) {
				game.unit("x002", 0, 0).changeOwner(game.game, 2, true);
				game.unit("x003", 0, 0).kill(game.game);
			}
			if (step == 90) {
				game.unit("x001", 0, 0).changeOwner(game.game, 1, true);
				game.game.removeUnit(game.unit("x002", 0, 1));
			}
			if (step == 130) {
				game.game.setGameTimeOfDay(12);
			}
		}
	}

	@Test
	void sightAndDetectionGoOnAfterALoad() throws IOException {
		assertEquals("", ContinuedGame.differences(new Sight(), 10, 300, 7, 360));
	}
}
