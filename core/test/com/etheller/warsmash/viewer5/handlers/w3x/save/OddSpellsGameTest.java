package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * A whole short game for each value out of the ordinary, with a spell or an upgrade for each field that has it there:
 * all of them are cast and researched, and a game saved on the way goes on the same.
 */
class OddSpellsGameTest {
	private static final int END = 140;
	private static final int COLUMNS = 15;

	private static float x(final int i) {
		return 200 + ((i % COLUMNS) * 260);
	}

	private static float y(final int i) {
		return 200 + ((i / COLUMNS) * 260);
	}

	private static void goesOnTheSame(final ContinuedGame.Story story, final String what, final int atLeast)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(END);
		for (final CUnit unit : game.game.getUnits()) {
			final float sum = unit.getX() + unit.getY() + unit.getFacing() + unit.getLife() + unit.getMana();
			assertTrue(!Float.isNaN(sum) && !Float.isInfinite(sum), unit.getTypeId() + " at " + unit.getX() + ", "
					+ unit.getY() + " facing " + unit.getFacing() + " life " + unit.getLife() + " mana " + unit.getMana());
		}
		final long count = game.said.stream().filter(said -> said.contains(what)).count();
		assertTrue(count >= atLeast, count + " times " + what);
		game.close();
		assertEquals("", ContinuedGame.differences(story, 30, 120, 30, END));
	}

	/** Bolts, areas, summoning, raising, forms, buffs, auras and channelled spells, each cast once. */
	private static final class Spells extends ContinuedGame.Story {
		private static final String[] CASTS = { "AHtb", "AHbz", "AOcl", "AHwe", "Arai", "Aslo", "AEme", "AHfs", "AOeq",
				"AHtc", "Ablo", "AHad", "AOmi", "AOsf", "AUan", "ANrf" };
		private static final String[] FIELDS = { "Rng1", "Area1", "Dur1", "HeroDur1", "Cool1", "Cost1", "Cast1", "targs1",
				"BuffID1", "EfctID1", "UnitID1", "DataA1", "DataB1", "Missilespeed" };
		private final String value;

		private Spells(final String value) {
			this.value = value;
		}

		private static String id(final char kind, final int cast, final int field) {
			return "" + kind + (char) ('a' + cast) + String.format("%02d", field);
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder("[x001]\n" + OldSaveWorld.FIGHTER + "\nHP=100000\nacquire=0\n");
			for (int cast = 0; cast < CASTS.length; cast++) {
				for (int field = 0; field < FIELDS.length; field++) {
					text.append("[" + id('s', cast, field) + "]\n" + OldSaveWorld.FIGHTER + "\nHP=100000\nacquire=0\n"
							+ "manaN=2000\nmana0=2000\nabilList=" + id('A', cast, field) + "\n");
				}
			}
			return text.toString();
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (int cast = 0; cast < CASTS.length; cast++) {
				final String code = CASTS[cast];
				for (int field = 0; field < FIELDS.length; field++) {
					text.append("[" + id('A', cast, field) + "]\ncode=" + code + "\nlevels=1\nRng1=900\nDur1=2\n"
							+ "HeroDur1=2\nArea1=200\nCost1=10\nCool1=3\nCast1=0.4\nMissilespeed=500\nMissileHoming=1\n"
							+ "BuffID1=Bx01,Bx02\nEfctID1=Xx01\n"
							+ "targs1=ground,structure,enemy,friend,self,mechanical,dead,alive,organic\n");
					if (code.equals("AEme")) {
						text.append("UnitID1=x001\nDataA1=" + id('s', cast, field) + "\n");
					}
					else if (code.equals("AHwe") || code.equals("Arai") || code.equals("AOsf")) {
						text.append("UnitID1=x001\nDataA1=1\nDataB1=1\nDataC1=x001\nDataD1=x001\nDataE1=6\n");
					}
					else {
						text.append("DataA1=3\nDataB1=0.5\nDataC1=3\nDataD1=0.5\nDataE1=0.5\nDataF1=100\nDataG1=3\n");
					}
					text.append(FIELDS[field] + "=" + this.value + "\n");
				}
			}
			return text.toString();
		}

		/** The one of a form is the unit it was, whatever type it has turned into. */
		private static CUnit caster(final ContinuedGame game, final String type) {
			for (final CUnit unit : game.game.getUnits()) {
				if ((unit.getAbilityByRawcode(War3ID.fromString("A" + type.substring(1))) != null) && !unit.isDead()) {
					return unit;
				}
			}
			return null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < (CASTS.length * FIELDS.length); i++) {
					final int cast = i / FIELDS.length;
					game.place(id('s', cast, i % FIELDS.length), 0, x(i), y(i));
					game.place("x001", 1, x(i) + 110, y(i));
					if (CASTS[cast].equals("Arai") || CASTS[cast].equals("AUan")) {
						game.place("x001", 0, x(i), y(i) + 80).kill(game.game);
					}
				}
			}
			if ((step != 5) && (step != 60)) {
				return;
			}
			for (int i = 0; i < (CASTS.length * FIELDS.length); i++) {
				final int cast = i / FIELDS.length;
				final int field = i % FIELDS.length;
				if (CASTS[cast].equals("AHad")) {
					continue;
				}
				final CUnit caster = caster(game, id('s', cast, field));
				if (caster == null) {
					continue;
				}
				final String ability = id('A', cast, field);
				final int order = ((SingleOrderAbility) caster.getAbilityByRawcode(War3ID.fromString(ability)))
						.getBaseOrderId();
				switch (CASTS[cast]) {
				case "AHtb":
				case "AOcl":
				case "Aslo":
				case "Ablo":
					game.order(caster, ability, order, game.unit("x001", 1, i).getHandleId(), false);
					break;
				case "AHbz":
				case "ANrf":
				case "AHfs":
				case "AOeq":
					game.order(caster, ability, order, x(i) + 110, y(i), false);
					break;
				default:
					game.order(caster, ability, order, false);
					break;
				}
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "-1", "0", "2147483647", "zzzz", "NaN", "1e40", "x001,x001" })
	void spells(final String value) throws IOException {
		goesOnTheSame(new Spells(value), "event " + SpellStage.EFFECT + " ", 190);
	}

	/** Units that have every kind of upgrade when it is raised and taken back, and houses that research. */
	private static final class Upgrades extends ContinuedGame.Story {
		private static final String[] EFFECTS = { "ratd", "rlev", "rhpx", "rmnx", "rmvx", "rmnr", "rhpo", "rman", "rmov",
				"ratx", "ratr", "rats", "rhpr", "rtma", "rarm", "rspi", "rspp", "rart", "renw", "rlum", "rasd", "rasr",
				"ratc", "raud", "rrai", "rauv" };
		private static final String[] EFFECT_FIELDS = { "base1", "mod1", "code1" };
		private static final String[] FIELDS = { "maxlevel", "goldbase", "goldmod", "lumberbase", "lumbermod", "timebase",
				"timemod", "class", "race", "Requires", "Requiresamount", "effect1", "global", "inherit" };
		private final String value;

		private Upgrades(final String value) {
			this.value = value;
		}

		private static String id(final char kind, final int number) {
			return String.format("%c%03d", kind, number);
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < (EFFECTS.length * EFFECT_FIELDS.length); i++) {
				text.append("[" + id('u', i) + "]\n" + OldSaveWorld.FIGHTER + "\nHP=1000\nmanaN=100\nmana0=50\n"
						+ "regenMana=1\nabilList=Aslo\nupgrades=" + id('R', i) + "\n"
						// its upgrade gives it the only weapon it has
						+ (EFFECTS[i / EFFECT_FIELDS.length].equals("renw") ? "weapsOn=0\n" : ""));
			}
			for (int i = 0; i < FIELDS.length; i++) {
				text.append("[" + id('h', i) + "]\n" + OldSaveWorld.FIGHTER + "\nisbldg=1\nmovetp=\nspd=0\n"
						+ "targType=structure\nResearches=" + id('F', i) + "\n");
			}
			return text.toString();
		}

		@Override
		String abilities() {
			return "[Aslo]\ncode=Aslo\nlevels=2\nRng1=600\nDur1=2\nCost1=10\nCool1=1\ntargs1=ground,enemy\n"
					+ "DataA1=0.6\nDataB1=0.25\nBuffID1=Bslo\n";
		}

		@Override
		String upgrades() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < (EFFECTS.length * EFFECT_FIELDS.length); i++) {
				text.append("[" + id('R', i) + "]\nmaxlevel=3\nclass=melee\nrace=human\neffect1="
						+ EFFECTS[i / EFFECT_FIELDS.length] + "\nbase1=1\nmod1=1\ncode1=Aslo\n"
						+ EFFECT_FIELDS[i % EFFECT_FIELDS.length] + "=" + this.value + "\n");
			}
			for (int i = 0; i < FIELDS.length; i++) {
				text.append("[" + id('F', i) + "]\nmaxlevel=3\nclass=melee\nrace=human\neffect1=ratx\nbase1=2\n"
						+ "mod1=2\ngoldbase=10\ntimebase=1\n" + FIELDS[i] + "=" + this.value + "\n");
			}
			return text.toString();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final CPlayer player = game.game.getPlayer(0);
			for (int i = 0; i < (EFFECTS.length * EFFECT_FIELDS.length); i++) {
				if (step == 1) {
					game.place(id('u', i), 0, x(i), y(i));
					game.place("u000", 1, x(i) + 100, y(i));
				}
				if ((step == 10) || (step == 50)) {
					player.addTechResearched(game.game, War3ID.fromString(id('R', i)), 1);
				}
				if (step == 100) {
					player.setTechResearched(game.game, War3ID.fromString(id('R', i)), i % 2);
				}
			}
			for (int i = 0; i < FIELDS.length; i++) {
				if (step == 1) {
					player.setGold(10000);
					player.setLumber(10000);
					game.place(id('h', i), 0, x(i), 3200);
				}
				if ((step == 5) || (step == 70)) {
					game.unit(id('h', i), 0, 0).queueResearch(game.game, War3ID.fromString(id('F', i)));
				}
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "-1", "0", "2147483647", "zzzz", "NaN", "1e40", "Aslo,Aslo" })
	void upgrades(final String value) throws IOException {
		goesOnTheSame(new Upgrades(value), "event 18 ", 100);
	}

	@Test
	void aLoadedGameTakesBackTheWeaponsOfAnUpgrade() throws IOException {
		final Upgrades story = new Upgrades("0");
		final String armed = Upgrades.id('u', (Arrays.asList(Upgrades.EFFECTS).indexOf("renw") * 3) + 2);
		final ContinuedGame saved = new ContinuedGame(story);
		saved.playTo(90);
		assertEquals(1, saved.unit(armed, 0, 0).getCurrentAttacks().size());
		final ContinuedGame loaded = saved.savedAndLoaded();
		for (final ContinuedGame game : new ContinuedGame[] { saved, loaded }) {
			game.playTo(102);
			assertEquals(0, game.unit(armed, 0, 0).getCurrentAttacks().size());
			game.close();
		}
	}

	/** Of a form that is no unit type nothing comes, and a summoning of billions ends at some hundreds. */
	@Test
	void formsOfNoTypeAndSummoningsWithoutEnd() throws IOException {
		final ContinuedGame none = new ContinuedGame(new Spells("zzzz"));
		none.playTo(END);
		final int form = Arrays.asList(Spells.CASTS).indexOf("AEme");
		final int unitId = Arrays.asList(Spells.FIELDS).indexOf("UnitID1");
		assertEquals(Spells.id('s', form, unitId), none.unit(Spells.id('s', form, unitId), 0, 0).getTypeId().toString());
		none.close();
		final ContinuedGame billions = new ContinuedGame(new Spells("2147483647"));
		billions.playTo(END);
		final int made = billions.game.getUnits().size();
		assertTrue((made > 1000) && (made < 2000), made + " units");
		billions.close();
	}
}
