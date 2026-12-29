package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * What a script does to the place and the walk of units under every kind of order: afterwards the place, the unit tree
 * and the regions the unit is told to be in agree, and a game saved around that moment goes on the same.
 */
class ScriptPlacedUnitsTest {
	private static final int AT = 14;
	private static final int END = 130;
	private static final int MAP = 4096;
	private static final int REGION = 512;

	private enum Kind {
		IDLE("x001"), MOVE("x001"), PATROL("x001"), FOLLOW("x001"), HOLD("x001"), ATTACK("x001"), CHASE("x001"),
		CAST("x003"), MINE("x002"), TREE("x002"), BUILD("x002"), LOADED("x001"), PAUSED("x001"), HIDDEN("x001"),
		DEAD("x001"), FLYER("x0f1"), AMPHIBIOUS("x0a1"), FLOATING("x0s1"), BUILDING("x0b1"), ATTACK_MOVE("x001"),
		QUEUED("x001"), NO_PATHING("x001");

		private final String type;

		Kind(final String type) {
			this.type = type;
		}
	}

	private enum Change {
		POSITION("call SetUnitPosition(u, x + 613, y + 540)"),
		X_AND_Y("call SetUnitX(u, x + 613)", "call SetUnitY(u, y + 540)"),
		THERE_AND_BACK("call SetUnitX(u, x + 613)", "call SetUnitY(u, y + 540)", "call SetUnitX(u, x)",
				"call SetUnitY(u, y)"),
		ON_A_TREE("call SetUnitPosition(u, 1500, 200)"),
		ON_A_TREE_BY_X_AND_Y("call SetUnitX(u, 1500)", "call SetUnitY(u, 200)"),
		OUTSIDE_THE_MAP("call SetUnitPosition(u, 9000, -500)"),
		OUTSIDE_THE_MAP_BY_X_AND_Y("call SetUnitX(u, 9000)", "call SetUnitY(u, -500)"),
		OUTSIDE_THE_MAP_WITHOUT_PATHING("call SetUnitPathing(u, false)", "call SetUnitPosition(u, 9000, -500)"),
		ON_A_TREE_WITHOUT_PATHING("call SetUnitPathing(u, false)", "call SetUnitPosition(u, 1500, 200)",
				"call SetUnitPathing(u, true)"),
		PATHING_OFF("call SetUnitPathing(u, false)"),
		FACING("call SetUnitFacing(u, 200)"),
		FACING_TIMED("call SetUnitFacingTimed(u, 200, 1)"),
		FLY_HEIGHT("call SetUnitFlyHeight(u, 300, 100)"),
		NO_PROP_WINDOW("call SetUnitPropWindow(u, 0)"),
		NO_TURN_SPEED("call SetUnitTurnSpeed(u, 0)"),
		NO_MOVE_SPEED("call SetUnitMoveSpeed(u, 0)"),
		HIGHEST_MOVE_SPEED("call SetUnitMoveSpeed(u, 522)"),
		OTHERS_MADE_THERE("call CreateUnit(Player(0), 'x001', x, y, 0)", "call CreateUnit(Player(0), 'x0b1', x, y, 0)",
				"call CreateUnit(Player(0), 'x001', 1500, 200, 0)", "call CreateUnit(Player(0), 'x0f1', 1500, 200, 0)",
				"call CreateUnit(Player(0), 'x0a1', 9000, -500, 0)");

		private final String lines;

		Change(final String... lines) {
			this.lines = String.join("\n", lines);
		}
	}

	private static final class Placed extends ContinuedGameTest.Scripted {
		private static final String QUIET = OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\n";
		private static final String BUILDING = String.join("\n", "isbldg=1", "HP=1500", "defType=fort", "collision=72",
				"sight=900", "nsight=600", "targType=structure", "pathTex=own4", "race=human", "bldtm=6", "goldcost=10",
				"");

		private final int[] handles = new int[Kind.values().length];

		Placed(final Change change) {
			super("native GetTriggeringRegion takes nothing returns region", "native GetUnitY takes unit u returns real",
					"native SetUnitX takes unit u, real x returns nothing",
					"native SetUnitY takes unit u, real y returns nothing",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native SetUnitFacing takes unit u, real x returns nothing",
					"native SetUnitFacingTimed takes unit u, real x, real d returns nothing",
					"native SetUnitFlyHeight takes unit u, real x, real y returns nothing",
					"native SetUnitPropWindow takes unit u, real x returns nothing",
					"native SetUnitTurnSpeed takes unit u, real x returns nothing",
					"native SetUnitMoveSpeed takes unit u, real x returns nothing",
					"native SetUnitPathing takes unit u, boolean b returns nothing", //
					"globals", "integer base = 0", "group g = null", "endglobals",
					"function Tell takes string what returns nothing",
					"call Say(what + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \""
							+ " + I2S((GetHandleId(GetTriggeringRegion()) - base) / 4))",
					"endfunction", "function In takes nothing returns nothing", "call Tell(\"in\")", "endfunction",
					"function Out takes nothing returns nothing", "call Tell(\"out\")", "endfunction",
					"function Each takes nothing returns nothing", "local unit u = GetEnumUnit()",
					"local real x = GetUnitX(u)", "local real y = GetUnitY(u)", change.lines, "set u = null", "endfunction",
					"function Go takes nothing returns nothing", "call ForGroup(g, function Each)", "endfunction",
					"function main takes nothing returns nothing", "local integer i = 0", "local region r",
					"local trigger a = CreateTrigger()", "local trigger b = CreateTrigger()", "set g = CreateGroup()",
					"call TriggerAddAction(a, function In)", "call TriggerAddAction(b, function Out)", "loop",
					"exitwhen i == 64", "set r = CreateRegion()", "if i == 0 then", "set base = GetHandleId(r)", "endif",
					"call RegionAddRect(r, Rect((i - (i / 8) * 8) * 512, (i / 8) * 512, (i - (i / 8) * 8) * 512 + 511,"
							+ " (i / 8) * 512 + 511))",
					"call TriggerRegisterEnterRegion(a, r, null)", "call TriggerRegisterLeaveRegion(b, r, null)",
					"set i = i + 1", "endloop", "call TimerStart(CreateTimer(), " + (AT * 0.05) + ", false, function Go)",
					"endfunction");
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]\n" + QUIET, "[x002]\n" + QUIET + "abilList=Ahar,Arep\nBuilds=x0b2",
					"[x003]\n" + QUIET + "manaN=900\nmana0=900\nabilList=AHbz", "[x005]\n" + QUIET + "weapsOn=0",
					"[x0f1]\n" + QUIET.replace("movetp=foot", "movetp=fly") + "moveHeight=200",
					"[x0a1]\n" + QUIET.replace("movetp=foot", "movetp=amph"),
					"[x0s1]\n" + QUIET.replace("movetp=foot", "movetp=float"),
					"[x0z1]\n" + QUIET.replace("movetp=foot", "movetp=fly") + "moveHeight=200\nabilList=Acar,Aloa,Adro",
					"[x0b1]\n" + BUILDING, "[x0b2]\n" + BUILDING, "[x0h1]\n" + BUILDING + "abilList=Artn",
					"[x0m1]\n" + BUILDING + "abilList=Agld", "");
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String abilities() {
			final String targets = "targs1=ground,air,structure,friend,player,neutral,organic,mechanical,tree,vuln,invu,enemy\n";
			return String.join("\n", "[AHbz]", "code=AHbz", "levels=1", "Rng1=900", "Cast1=1", "Area1=200",
					"Cost1=10", "Cool1=3", "DataA1=8", "DataB1=1", "DataC1=3", "DataD1=0.5", "DataE1=0.5", "DataF1=100",
					targets + "[Agld]", "code=Agld", "levels=1", "DataA1=300", "DataB1=5", "DataC1=1", "[Ahar]",
					"code=Ahar", "levels=1", "DataA1=1", "DataB1=3", "DataC1=5", "Rng1=116", "Dur1=1", targets + "[Artn]",
					"code=Artn", "levels=1", "DataA1=1", "DataB1=1", "[Arep]", "code=Arep", "levels=1", "Rng1=100",
					"DataA1=0.35", "DataB1=1.5", "DataC1=0.15", "DataD1=0.6", targets + "[Acar]", "code=Acar", "levels=1",
					"DataA1=8", "Dur1=0.4", "Rng1=150", targets + "[Aloa]", "code=Aloa", "levels=1", "Rng1=250",
					targets + "[Adro]", "code=Adro", "levels=1", "Rng1=250", targets);
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1500, 200, 0, 1, 0);
		}

		CUnit of(final ContinuedGame game, final Kind kind) {
			return (CUnit) game.game.getWidget(this.handles[kind.ordinal()]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 3) {
				game.game.getPlayer(0).setGold(3000);
				game.place("x0m1", 15, 2500, 200);
				game.place("x0h1", 0, 2100, 200);
				game.place("x0z1", 0, 400, 3500);
				for (final Kind kind : Kind.values()) {
					final int i = kind.ordinal();
					final float x = kind == Kind.MINE ? 2400 : kind == Kind.TREE ? 1600 : 300 + ((i % 4) * 700);
					final float y = (kind == Kind.MINE) || (kind == Kind.TREE) ? 330 : 600 + ((i / 4) * 450);
					final CUnit unit = game.place(kind.type, 0, x, y);
					this.handles[i] = unit.getHandleId();
					// Unlike a script this story makes its units without telling the regions.
					unit.setPoint(unit.getX(), unit.getY(), game.game.getWorldCollision(), game.game.getRegionManager());
				}
				game.place("x005", 1, of(game, Kind.ATTACK).getX() + 70, of(game, Kind.ATTACK).getY());
				game.place("x005", 1, of(game, Kind.CHASE).getX() + 600, of(game, Kind.CHASE).getY() + 30);
			}
			else if (step == 5) {
				for (final Kind kind : Kind.values()) {
					order(game, kind, of(game, kind));
				}
				game.order(game.unit("x0z1", 0, 0), "Aloa", OrderIds.load, this.handles[Kind.LOADED.ordinal()], false);
			}
			else if (step == (AT - 3)) {
				for (final Kind kind : Kind.values()) {
					((UnitGroup) game.global("g")).add(of(game, kind));
				}
			}
		}

		private void order(final ContinuedGame game, final Kind kind, final CUnit unit) {
			final float x = unit.getX();
			final float y = unit.getY();
			switch (kind) {
			case NO_PATHING:
				unit.setPathingDisabled(true);
				game.order(unit, "CAbilityMove", OrderIds.move, x + 900, y + 60, false);
				break;
			case MOVE:
			case FLYER:
			case AMPHIBIOUS:
			case FLOATING:
				game.order(unit, "CAbilityMove", OrderIds.move, x + 900, y + 60, false);
				break;
			case QUEUED:
				game.order(unit, "CAbilityMove", OrderIds.move, x + 100, y + 60, false);
				game.order(unit, "CAbilityMove", OrderIds.move, x + 900, y + 60, true);
				break;
			case ATTACK_MOVE:
				game.order(unit, "CAbilityAttack", OrderIds.attack, x + 900, y + 60, false);
				break;
			case PATROL:
				game.order(unit, "CAbilityMove", OrderIds.patrol, x + 200, y + 60, false);
				break;
			case FOLLOW:
				game.order(unit, "CAbilityMove", OrderIds.move, this.handles[Kind.MOVE.ordinal()], false);
				break;
			case HOLD:
				game.order(unit, "CAbilityMove", OrderIds.holdposition, false);
				break;
			case ATTACK:
				game.order(unit, "CAbilityAttack", OrderIds.attack, game.unit("x005", 1, 0).getHandleId(), false);
				break;
			case CHASE:
				game.order(unit, "CAbilityAttack", OrderIds.attack, game.unit("x005", 1, 1).getHandleId(), false);
				break;
			case CAST:
				game.order(unit, "AHbz", OrderIds.blizzard, x + 300, y, false);
				break;
			case MINE:
				game.order(unit, "Ahar", OrderIds.harvest, game.unit("x0m1", 15, 0).getHandleId(), false);
				break;
			case TREE:
				game.order(unit, "Ahar", OrderIds.harvest, game.game.getDestructables().get(0).getHandleId(), false);
				break;
			case BUILD:
				game.order(unit, "CAbilityHumanBuild", War3ID.fromString("x0b2").getValue(), 2752, 1536, false);
				break;
			case PAUSED:
				unit.setPaused(true, game.game);
				break;
			case HIDDEN:
				unit.setHidden(true);
				break;
			case DEAD:
				unit.kill(game.game);
				break;
			default:
				break;
			}
		}
	}

	static Set<Integer> regionsAt(final CUnit unit) {
		if ((unit.getX() < 0) || (unit.getY() < 0) || (unit.getX() >= MAP) || (unit.getY() >= MAP)) {
			return Collections.emptySet();
		}
		return Collections.singleton((((int) (unit.getY() / REGION)) * (MAP / REGION)) + (int) (unit.getX() / REGION));
	}

	static void checkPlace(final ContinuedGame game, final CUnit unit, final String what, final List<String> wrong) {
		final Rectangle body = unit.getCollisionRectangle();
		if (body == null) {
			return;
		}
		if ((Math.abs((body.x + (body.width / 2)) - unit.getX()) > 0.01)
				|| (Math.abs((body.y + (body.height / 2)) - unit.getY()) > 0.01)) {
			wrong.add(what + " has its body elsewhere");
		}
		if (!unit.isHidden() && !regionsAt(unit).isEmpty()) {
			final boolean[] found = { false };
			game.game.getWorldCollision().enumUnitsOrCorpsesInRect(
					new Rectangle(unit.getX() - 1, unit.getY() - 1, 2, 2), other -> {
						found[0] |= other == unit;
						return false;
					});
			if (!found[0]) {
				wrong.add(what + " is not found where it stands");
			}
		}
	}

	@ParameterizedTest
	@EnumSource(Change.class)
	void placeTreeAndRegionsAgree(final Change change) throws IOException {
		final Placed story = new Placed(change);
		final ContinuedGame game = new ContinuedGame(story);
		final List<String> wrong = new ArrayList<>();
		final List<Set<Integer>> told = new ArrayList<>();
		game.playTo(4);
		for (final Kind kind : Kind.values()) {
			told.add(new TreeSet<>());
		}
		int read = 0;
		for (int step = 5; step <= END; step++) {
			game.playTo(step);
			for (; read < game.said.size(); read++) {
				final String[] words = game.said.get(read).split(" ");
				for (final Kind kind : Kind.values()) {
					if (Integer.parseInt(words[2]) == story.handles[kind.ordinal()]) {
						final Set<Integer> regions = told.get(kind.ordinal());
						final int region = Integer.parseInt(words[3]);
						if (words[1].equals("in") ? !regions.add(region) : !regions.remove(region)) {
							wrong.add("step " + step + ": " + kind + " told twice " + game.said.get(read));
						}
					}
				}
			}
			for (final Kind kind : Kind.values()) {
				final CUnit unit = story.of(game, kind);
				if (unit != null) {
					final String what = "step " + step + ": " + kind;
					checkPlace(game, unit, what, wrong);
					// A script's move is told to the triggers when the unit has its next turn.
					if ((step > (AT + 1)) && !told.get(kind.ordinal()).equals(regionsAt(unit))) {
						wrong.add(what + " told to be in " + told.get(kind.ordinal()) + ", is in " + regionsAt(unit));
					}
				}
			}
		}
		game.close();
		assertEquals("", String.join("\n", wrong.subList(0, Math.min(12, wrong.size()))));
	}

	@ParameterizedTest
	@EnumSource(Change.class)
	void goesOnTheSameAfterALoad(final Change change) throws IOException {
		assertEquals("", ContinuedGame.differences(new Placed(change), AT - 1, AT + 24, 5, END));
	}

	@Test
	void theScriptsPlaceIsInsideTheMapAlsoWithoutPathing() throws IOException {
		final Placed story = new Placed(Change.OUTSIDE_THE_MAP_WITHOUT_PATHING);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(AT);
		for (final Kind kind : Kind.values()) {
			final CUnit unit = story.of(game, kind);
			assertEquals("4064.0,0.0", unit.getX() + "," + unit.getY(), kind.toString());
		}
		game.close();
	}

	@Test
	void aWalkHomeWithALoadLeavesThePathingOff() throws IOException {
		final Placed story = new Placed(Change.PATHING_OFF);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(AT + 2);
		final CUnit worker = story.of(game, Kind.TREE);
		for (int step = AT + 3; step <= 400; step++) {
			game.playTo(step);
			assertEquals(MovementType.FOOT_NO_COLLISION, worker.getMovementType(), "step " + step);
		}
		assertTrue(game.game.getPlayer(0).getLumber() > 0, "it brought a load home");
		game.close();
	}
}
