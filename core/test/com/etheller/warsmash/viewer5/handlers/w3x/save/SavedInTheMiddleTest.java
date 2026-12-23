package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SpellCastWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/**
 * Games saved while spells run whose caster or target a script removes, kills, gives away, places, pauses or hides, or
 * whose players change their alliance: each goes on as the game that was not saved.
 */
class SavedInTheMiddleTest {
	private static final int ORDERED = 5;
	private static final int END = 260;
	private static final int ACTS = 9;

	/** Some spells cast at once, each by its own caster at its own place; the script does something else at each. */
	private static final class Casts extends ContinuedGame.Story {
		private final List<String[]> casts;
		private final int firstAct;
		private final int moment;

		private Casts(final List<String[]> casts, final int firstAct, final int moment) {
			this.casts = casts;
			this.firstAct = firstAct;
			this.moment = moment;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		private static String type(final String kind, final int index) {
			return kind + (index < 10 ? "0" : "") + index;
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder("[x001]\n" + OldSaveWorld.FIGHTER + "\nHP=9000\n");
			for (int i = 0; i < this.casts.size(); i++) {
				final String common = OldSaveWorld.FIGHTER + "\nacquire=0\nHP=9000\nweapsOn=0\nmanaN=2000\nmana0=2000\n";
				text.append('[' + type("xc", i) + "]\n" + common + "abilList=" + this.casts.get(i)[0] + '\n');
				text.append('[' + type("xt", i) + "]\n" + common);
			}
			return text.toString();
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String[] cast : this.casts) {
				final String id = cast[0];
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=5\nHeroDur1=5\nArea1=300\nCost1=0\n"
						+ "Cool1=0\nCast1=0.5\nUnitID1=x001\nMissilespeed=300\nMissileHoming=1\nLightningEffect=CLPB\n"
						+ "BuffID1=B" + id.substring(1) + ",C" + id.substring(1) + "\nEfctID1=X" + id.substring(1)
						+ "\ntargs1=ground,air,structure,enemies,friend,self,neutral,organic,mechanical"
						+ (cast[1].equals("corpse") ? ",dead" : "") + '\n');
				for (final char c : "ABCDEFGHI".toCharArray()) {
					text.append("Data" + c + "1=" + (cast[1].equals("corpse") && ((c == 'C') || (c == 'D')) ? "x001" : "2")
							+ '\n');
				}
			}
			return text.toString();
		}

		private static float x(final int index) {
			return 500 + ((index % 4) * 900);
		}

		private static float y(final int index) {
			return 500 + ((index / 4) * 900);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			for (int i = 0; i < this.casts.size(); i++) {
				final String on = this.casts.get(i)[1];
				if (step == 1) {
					game.place(type("xc", i), 0, x(i), y(i));
					final CUnit target = game.place(type("xt", i), on.equals("friend") ? 0 : 1, x(i) + 200, y(i));
					// Hurt, for the spells that heal.
					target.setLife(game.game, 5000);
					if (on.equals("corpse")) {
						target.kill(game.game);
					}
				}
				else if (step == ORDERED) {
					order(game, i, on);
				}
				else if (step == (ORDERED + this.moment)) {
					act(game, i);
				}
			}
		}

		private void order(final ContinuedGame game, final int i, final String on) {
			final String id = this.casts.get(i)[0];
			final CUnit caster = game.unit(type("xc", i), 0, 0);
			final CAbility ability = caster.getAbilityByRawcode(War3ID.fromString(id));
			final int order = (Integer) TestObjects.call(ability, "getBaseOrderId", new Class<?>[0]);
			if (on.equals("point")) {
				game.order(caster, id, order, x(i) + 200, y(i), false);
			}
			else if (on.equals("nothing")) {
				game.order(caster, id, order, false);
			}
			else {
				game.order(caster, id, order, game.unit(type("xt", i), on.equals("friend") ? 0 : 1, 0).getHandleId(), false);
			}
		}

		private void act(final ContinuedGame game, final int i) {
			final int number = this.firstAct + i;
			final int act = (number / 2) % ACTS;
			CUnit unit = null;
			for (final CUnit found : game.game.getUnits()) {
				if (found.getTypeId().toString().equals(type((number % 2) == 0 ? "xc" : "xt", i))) {
					unit = found;
				}
			}
			if ((unit == null) || unit.isDead()) {
				return;
			}
			switch (act) {
			case 0:
				unit.changeOwner(game.game, 1 - unit.getPlayerIndex(), true);
				break;
			case 1:
				game.game.removeUnit(unit);
				break;
			case 2:
				unit.kill(game.game);
				break;
			case 3:
				unit.pauseByScript(true, game.game);
				break;
			case 4:
				unit.setHidden(true);
				game.game.unitHiddenByScript(unit);
				break;
			case 5:
				unit.setPointAndCheckUnstuck(x(i) + 500, y(i) + 300, game.game);
				break;
			case 6:
				unit.addUnitType(game.game, CUnitTypeJass.STRUCTURE);
				break;
			case 7:
				game.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
				game.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
				break;
			default:
				unit.changeOwner(game.game, 15, true);
				break;
			}
		}
	}

	private static List<String[]> casts() {
		final List<String[]> casts = new ArrayList<>();
		final String[][] lists = { { "enemy", SpellCastWorld.ON_ENEMY }, { "friend", SpellCastWorld.ON_FRIEND },
				{ "point", SpellCastWorld.ON_POINT }, { "nothing", SpellCastWorld.ON_NOTHING },
				{ "corpse", SpellCastWorld.ON_CORPSE } };
		for (final String[] list : lists) {
			for (final String id : list[1].split(" ")) {
				casts.add(new String[] { id, list[0] });
			}
		}
		return casts;
	}

	/** Every spell in groups; the act and the unit it meets are others at the second moment. */
	@Test
	void aSpellAScriptDisturbsGoesOnTheSameAfterALoad() throws IOException {
		final List<String[]> casts = casts();
		for (int first = 0; first < casts.size(); first += 16) {
			final List<String[]> part = casts.subList(first, Math.min(first + 16, casts.size()));
			for (final int moment : new int[] { 13, 40 }) {
				// Saved in the cast point, while missiles fly and channels last, and right before and after the act.
				assertEquals("", ContinuedGame.differences(new Casts(part, (first / 16) + moment, moment), ORDERED + 5,
						ORDERED + moment + 11, 5, END), "from " + part.get(0)[0] + " on " + part.get(0)[1]);
			}
		}
	}
}
