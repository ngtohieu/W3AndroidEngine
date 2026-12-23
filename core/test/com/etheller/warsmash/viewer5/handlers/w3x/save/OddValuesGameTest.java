package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.units.ObjectEditorFieldsTest;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * A whole short game for each value out of the ordinary, with a type for each field that has it there: they are born,
 * fight, die, leave corpses and come back to life, and a game saved on the way goes on the same.
 */
@NoSurvivedErrors.Expected("Weapons of no known kind")
class OddValuesGameTest {
	private static final String[] FIELDS = ObjectEditorFieldsTest.UNIT.split(" ");
	private static final String[] ITEM_FIELDS = ObjectEditorFieldsTest.ITEM.split(" ");
	private static final String[] DESTRUCTABLE_FIELDS = ObjectEditorFieldsTest.DESTRUCTABLE.split(" ");
	private static final int COLUMNS = 13;
	private static final int DEATH = 70;
	private static final int REVIVAL = 100;
	private static final int END = 140;

	static String[] values() {
		return ObjectEditorFieldsTest.ODD_VALUES;
	}

	private static String type(final char kind, final int number) {
		return String.format("%c%03d", kind, number);
	}

	private static String types(final char kind, final String usual, final String[] fields, final String value) {
		final StringBuilder types = new StringBuilder();
		for (int i = 0; i < fields.length; i++) {
			types.append('[').append(type(kind, i)).append("]\n").append(usual).append('\n').append(fields[i])
					.append('=').append(value).append('\n');
		}
		return types.toString();
	}

	private static float x(final int i) {
		return 300 + ((i % COLUMNS) * 270);
	}

	private static float y(final int i) {
		return 300 + ((i / COLUMNS) * 270);
	}

	private static void strike(final ContinuedGame game, final CUnit target, final CUnit source, final float damage) {
		target.damage(game.game, source, new CGenericDamageFlags(true, false), CAttackType.CHAOS, CDamageType.UNIVERSAL,
				null, damage);
	}

	private static final class Life extends ContinuedGame.Story {
		private final char kind;
		private final String usual;
		private final String value;

		private Life(final char kind, final String usual, final String value) {
			this.kind = kind;
			this.usual = usual;
			this.value = value;
		}

		@Override
		String units() {
			return "[x000]\n" + OldSaveWorld.FIGHTER + "\nHP=100000\n" + types(this.kind, this.usual, FIELDS, this.value);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
				for (int i = 0; i < FIELDS.length; i++) {
					game.place(type(this.kind, i), 0, x(i), y(i));
					game.place("x000", 1, x(i) + 100, y(i));
				}
			}
			if ((step != DEATH) && (step != REVIVAL)) {
				return;
			}
			for (final CUnit unit : game.game.getUnits().toArray(new CUnit[0])) {
				if (unit.getPlayerIndex() != 0) {
					continue;
				}
				if (step == DEATH) {
					strike(game, unit, game.unit("x000", 1, 0), 1e30f);
				}
				else if (unit.isDead()) {
					if (unit.isHero()) {
						unit.reviveHeroAtPoint(game.game, unit.getX(), unit.getY(), true);
					}
					else {
						unit.resurrect(game.game);
					}
					assertTrue(!unit.isDead() || (unit.getMaximumLife() < 1), unit.getTypeId() + " does not come back");
				}
			}
		}
	}

	private static void goesOnTheSame(final ContinuedGame.Story story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(DEATH - 1);
		holdNumbers(game);
		if (story instanceof Life) {
			assertTrue(game.game.getUnits().stream()
					.anyMatch(unit -> (unit.getPlayerIndex() == 1) && (unit.getLife() < unit.getMaximumLife())), "no fight");
		}
		game.playTo(DEATH + 1);
		for (final CUnit unit : game.game.getUnits()) {
			assertTrue((unit.getPlayerIndex() == 1) || unit.isDead(), unit.getTypeId() + " does not die");
		}
		game.playTo(END);
		holdNumbers(game);
		game.close();
		assertEquals("", ContinuedGame.differences(story, 30, 120, 30, END));
	}

	/** No unit is anywhere or in a state that no number says. */
	private static void holdNumbers(final ContinuedGame game) {
		for (final CUnit unit : game.game.getUnits()) {
			final float sum = unit.getX() + unit.getY() + unit.getFacing() + unit.getLife() + unit.getMana();
			assertTrue(!Float.isNaN(sum) && !Float.isInfinite(sum), unit.getTypeId() + " at " + unit.getX() + ", "
					+ unit.getY() + " facing " + unit.getFacing() + " life " + unit.getLife() + " mana " + unit.getMana());
		}
	}

	@ParameterizedTest
	@MethodSource("values")
	void soldiers(final String value) throws IOException {
		goesOnTheSame(new Life('s', OldSaveWorld.FIGHTER, value));
	}

	@ParameterizedTest
	@MethodSource("values")
	void shooters(final String value) throws IOException {
		goesOnTheSame(new Life('m', String.join("\n", OldSaveWorld.FIGHTER, "rangeN1=600", "weapTp1=msplash",
				"Missilespeed=600", "MissileHoming=1", "Farea1=50", "Harea1=100", "Qarea1=200", "Hfact1=0.5", "Qfact1=0.2",
				"splashTargs1=ground", "manaN=200", "mana0=100", "regenMana=1"), value));
	}

	@ParameterizedTest
	@MethodSource("values")
	void heroes(final String value) throws IOException {
		goesOnTheSame(new Life('H', String.join("\n", OldSaveWorld.FIGHTER, "STR=22", "AGI=13", "INT=17", "STRplus=2.7",
				"AGIplus=1.5", "INTplus=1.8", "Primary=STR", "Propernames=First,Second", "nameCount=2"), value));
	}

	@ParameterizedTest
	@MethodSource("values")
	void buildings(final String value) throws IOException {
		goesOnTheSame(new Life('b', String.join("\n", OldSaveWorld.FIGHTER, "isbldg=1", "movetp=", "spd=0",
				"targType=structure", "defType=fort", "pathTex=own4", "fmade=10", "weapTp1=missile", "rangeN1=600"), value));
	}

	/** Items lie about, are carried, used, dropped and broken; trees are felled and grow again. */
	private static final class Things extends ContinuedGame.Story {
		private final String value;

		private Things(final String value) {
			this.value = value;
		}

		@Override
		String units() {
			return "[H000]\n" + OldSaveWorld.FIGHTER + "\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nabilList=AInv\nHP=300\n";
		}

		@Override
		String items() {
			return types('i', "HP=75\ndroppable=1\nsellable=1\npawnable=1\nusable=1\nuses=2\nclass=Permanent\n"
					+ "Level=1\nabilList=AIde", ITEM_FIELDS, this.value);
		}

		@Override
		String destructables() {
			return types('t', "HP=50\ntargType=tree\npathTex=own4", DESTRUCTABLE_FIELDS, this.value);
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIde]\ncode=AIde\nlevels=1\nDataA1=3\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < DESTRUCTABLE_FIELDS.length; i++) {
				game.game.createDestructable(War3ID.fromString(type('t', i)), x(i), 3000, 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < ITEM_FIELDS.length; i++) {
					game.place("H000", 0, x(i), y(i));
					final War3ID item = War3ID.fromString(type('i', i));
					game.game.createItem(item, x(i) + 100, y(i));
					game.unit("H000", 0, i).getInventoryData().giveItem(game.game, game.unit("H000", 0, i),
							game.game.createItem(item, x(i), y(i)), false);
				}
			}
			if (step == DEATH) {
				for (final CItem item : game.game.getItems().toArray(new CItem[0])) {
					item.damage(game.game, game.unit("H000", 0, 0), new CGenericDamageFlags(true, false),
							CAttackType.CHAOS, CDamageType.UNIVERSAL, null, 50f);
				}
				for (final CDestructable tree : game.game.getDestructables().toArray(new CDestructable[0])) {
					tree.damage(game.game, game.unit("H000", 0, 0), new CGenericDamageFlags(true, false),
							CAttackType.CHAOS, CDamageType.UNIVERSAL, null, 1e30f);
				}
				for (int i = 0; i < ITEM_FIELDS.length; i++) {
					strike(game, game.unit("H000", 0, i), game.unit("H000", 0, 0), 1e30f);
				}
			}
			if (step == REVIVAL) {
				for (final CDestructable tree : game.game.getDestructables().toArray(new CDestructable[0])) {
					tree.setLife(game.game, 50);
				}
				for (int i = 0; i < ITEM_FIELDS.length; i++) {
					game.unit("H000", 0, i).reviveHeroAtPoint(game.game, x(i), y(i), true);
				}
			}
		}
	}

	@ParameterizedTest
	@MethodSource("values")
	void things(final String value) throws IOException {
		goesOnTheSame(new Things(value));
	}
}
