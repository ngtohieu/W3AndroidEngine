package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Abilities that need trees, corpses, buildings, a transport, a mine or an upgrade, in a whole small game: a script
 * removes one of the units they are about, or all units of the player, while they run.
 */
class RemovedAmongTreesAndBuildingsTest {
	private static final int PASSIVE = 15;
	private static final int END = 400;
	private static final String BUILDING = String.join("\n", "", "isbldg=1", "defType=fort", "collision=72",
			"sight=900", "nsight=600", "targType=structure", "pathTex=own4", "HP=1500", "race=undead", "");
	private static final String WORKER = "\n" + OldSaveWorld.FIGHTER
			+ "\nacquire=0\nweapsOn=0\ncargoSize=1\ntype=peon\nmanaN=500\nmana0=500\nabilList=";

	private static String ability(final String id, final String data) {
		return "[" + id + "]\ncode=" + id + "\nlevels=1\nCost1=0\nCool1=0\nCast1=0.3\nDur1=1\nHeroDur1=1\nRng1=500\n"
				+ data + "\ntargs1=ground,air,structure,enemies,friend,self,player,neutral,organic,mechanical,tree,vuln,"
				+ "invu,dead,alive\n";
	}

	/** The units of the scene are in the game after its first step; at a later one the script removes some. */
	private abstract static class Scene extends ContinuedGame.Story {
		private final String units;
		private final String abilities;
		/** The unit removed, by its place among those there from the start; -1 for all of the first player, -2 for none. */
		private int removed = -2;
		private int moment;

		private Scene(final String units, final String abilities) {
			this.units = units;
			this.abilities = abilities;
		}

		abstract void place(ContinuedGame game);

		abstract void play(int step, ContinuedGame game);

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER + '\n' + this.units + '\n';
		}

		@Override
		String abilities() {
			return this.abilities;
		}

		@Override
		String upgrades() {
			return "[Rx01]\nmaxlevel=3\nlevelcount=3\nclass=x\nrace=undead\neffect1=ratd\nbase1=1\nmod1=1\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n[xv01]\nHP=50\ntargType=debris\npathTex=own4\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1600, 1900, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				place(game);
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					game.game.getPlayer(unit.getPlayerIndex()).addTechtreeUnlocked(game.game, unit.getTypeId());
				}
			}
			else {
				play(step, game);
			}
			if ((step == this.moment) && (this.removed != -2)) {
				final List<CUnit> units = new ArrayList<>(game.game.getUnits());
				if (this.removed >= 0) {
					game.game.removeUnit(units.get(this.removed));
				}
				else {
					units.removeIf(unit -> unit.getPlayerIndex() != 0);
					units.forEach(game.game::removeUnit);
				}
			}
		}
	}

	private static CUnit first(final ContinuedGame game, final String type) {
		return game.unit(type, 0, 0);
	}

	private static boolean isThere(final ContinuedGame game, final String type, final int index) {
		return game.game.getUnits().stream().filter(unit -> unit.getTypeId().toString().equals(type)
				&& (unit.getPlayerIndex() == 0)).count() > index;
	}

	private static void order(final ContinuedGame game, final String type, final int index, final String ability,
			final int order, final boolean queued) {
		if (isThere(game, type, index)) {
			game.order(game.unit(type, 0, index), ability, order, queued);
		}
	}

	private static void order(final ContinuedGame game, final String type, final int index, final String ability,
			final int order, final float x, final float y, final boolean queued) {
		if (isThere(game, type, index)) {
			game.order(game.unit(type, 0, index), ability, order, x, y, queued);
		}
	}

	private static void order(final ContinuedGame game, final String type, final int index, final String ability,
			final int order, final String target, final int targetIndex) {
		if (isThere(game, type, index) && isThere(game, target, targetIndex)) {
			game.order(game.unit(type, 0, index), ability, order, game.unit(target, 0, targetIndex).getHandleId(),
					targetIndex > 0);
		}
	}

	private static CDestructable destructable(final ContinuedGame game, final String type) {
		return game.game.getDestructables().stream().filter(there -> there.getDestType().getTypeId().toString().equals(type))
				.findFirst().orElseThrow();
	}

	private static Scene volcano() {
		return new Scene("[x0c1]" + WORKER + "ANvc", ability("ANvc", "Area1=300\nDataA1=2\nDataB1=2\nDataC1=2\nDataD1=0.5\n"
				+ "DataE1=20\nDataF1=0.5\nUnitID1=xv01\nBuffID1=Bvc1,Bvc2\nEfctID1=Xvc1")
				+ "[Xvc1]\nMissilespeed=400\n") {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0c1", 0, 1300, 1500);
				game.place("x001", 1, 1550, 1500);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					order(game, "x0c1", 0, "ANvc", OrderIds.volcano, 1600, 1500, false);
				}
			}
		};
	}

	private static Scene glyph() {
		return new Scene("[x0c1]" + WORKER + "AIgl", ability("AIgl", "UnitID1=Rx01\nDataA1=1")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0c1", 0, 1300, 1500);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					order(game, "x0c1", 0, "AIgl", OrderIds.itemultravisionglyph, false);
				}
			}
		};
	}

	private static Scene transport() {
		return new Scene("[x0c1]" + WORKER + "\n[x0z1]\n" + OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly")
				+ "\nacquire=0\nmoveHeight=200\nabilList=Acar,Aloa,Adri",
				ability("Acar", "DataA1=8") + ability("Aloa", "") + ability("Adri", "")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0z1", 0, 1300, 1500);
				game.place("x0c1", 0, 1100, 1400);
				game.place("x0c1", 0, 1170, 1400);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					for (int i = 0; i < 2; i++) {
						order(game, "x0z1", 0, "Aloa", OrderIds.load, "x0c1", i);
					}
				}
				if (step == 50) {
					order(game, "x0z1", 0, "Adri", OrderIds.unloadallinstant, false);
				}
			}
		};
	}

	private static Scene overlaidMine() {
		final String mine = "DataA1=300\nDataB1=0.6\nDataC1=1";
		return new Scene("[x0c1]" + WORKER + "Ahar\n[x0m1]" + BUILDING + "abilList=Agld\n[x0m2]" + BUILDING
				+ "abilList=Agl2\n[x0h1]" + BUILDING + "abilList=Artn",
				ability("Ahar", "DataA1=1\nDataB1=10\nDataC1=10") + ability("Agld", mine) + ability("Agl2", mine)
						+ ability("Artn", "DataA1=1\nDataB1=1")) {
			@Override
			void place(final ContinuedGame game) {
				final CUnit mine = game.place("x0m1", PASSIVE, 1000, 2200);
				game.place("x0m2", 0, 1000, 2200).getOverlayedGoldMineData().setParentMine(mine, mine.getGoldMineData());
				mine.setHidden(true);
				mine.setPaused(true, game.game);
				game.place("x0h1", 0, 1000, 1500);
				game.place("x0c1", 0, 900, 1950);
				game.place("x0c1", 0, 1000, 1950);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					for (int i = 0; i < 2; i++) {
						order(game, "x0c1", i, "Ahar", OrderIds.harvest, "x0m2", 0);
					}
				}
				if (step == 150) {
					// Home, so that nobody is in the mine at the end.
					for (int i = 0; i < 2; i++) {
						order(game, "x0c1", i, "CAbilityMove", OrderIds.move, 1400, 1500, true);
					}
				}
			}
		};
	}

	private static Scene sacrifice() {
		return new Scene("[x0c1]" + WORKER + "Alam\n[x0p1]" + BUILDING + "abilList=Asac\n[ushd]\n" + OldSaveWorld.FIGHTER
				+ "\nbldtm=2\nacquire=0", ability("Alam", "") + ability("Asac", "")) {
			@Override
			void place(final ContinuedGame game) {
				game.game.getPlayer(0).initFoodCapCeiling(100);
				game.game.getPlayer(0).setUnitFoodMade(game.place("x0p1", 0, 1000, 1500), 50);
				game.game.getPlayer(0).setGold(1000);
				game.place("x0c1", 0, 1300, 1950);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					order(game, "x0p1", 0, "Asac", OrderIds.sacrifice, "x0c1", 0);
				}
			}
		};
	}

	private static Scene burrow() {
		return new Scene("[x0c1]" + WORKER + "\n[x0u1]" + BUILDING + "abilList=Abun,Astd",
				ability("Abun", "DataA1=4") + ability("Astd", "")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0u1", 0, 1300, 1500);
				game.place("x0c1", 0, 1100, 1300);
				game.place("x0c1", 0, 1170, 1300);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if ((step == 5) || (step == 6)) {
					order(game, "x0u1", 0, "Abun", OrderIds.smart, "x0c1", step - 5);
				}
				if (step == 50) {
					order(game, "x0u1", 0, "Astd", OrderIds.standdown, false);
				}
			}
		};
	}

	private static Scene ancestralSpirit() {
		return new Scene("[x0c1]" + WORKER + "Aast\n[otau]\n" + OldSaveWorld.FIGHTER + "\nacquire=0",
				ability("Aast", "DataA1=0.5\nDataB1=0.5")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0c1", 0, 1300, 1500);
				game.place("otau", 0, 1500, 1500);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 3) {
					first(game, "otau").kill(game.game);
				}
				if (step == 5) {
					order(game, "x0c1", 0, "Aast", OrderIds.ancestralspirit, "otau", 0);
				}
			}
		};
	}

	private static Scene corpseWagon() {
		return new Scene("[x0c1]" + WORKER + "Amtc,Amel\n[otau]\n" + OldSaveWorld.FIGHTER + "\nacquire=0",
				ability("Amtc", "DataA1=8") + ability("Amel", "Area1=600")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0c1", 0, 1300, 1500);
				game.place("otau", 0, 1500, 1500);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if ((step == 3) && isThere(game, "otau", 0)) {
					first(game, "otau").kill(game.game);
				}
				if (step == 5) {
					order(game, "x0c1", 0, "Amel", OrderIds.loadcorpse, "otau", 0);
				}
			}
		};
	}

	private static Scene eatTree() {
		return new Scene("[x0c1]" + WORKER + "Aeat", ability("Aeat", "DataA1=0.5\nDataB1=1\nDataC1=100\nBuffID1=Beat")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0c1", 0, 1300, 1800);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					game.order(first(game, "x0c1"), "Aeat", OrderIds.eattree, destructable(game, "xt01").getHandleId(), false);
				}
			}
		};
	}

	private static Scene unsummon() {
		return new Scene("[x0c1]" + WORKER + "Auns\n[x0b1]" + BUILDING + "goldcost=200", ability("Auns", "DataA1=0.5\nDataB1=300")) {
			@Override
			void place(final ContinuedGame game) {
				game.place("x0c1", 0, 1300, 1500);
				game.place("x0b1", 0, 1500, 1500);
			}

			@Override
			void play(final int step, final ContinuedGame game) {
				if (step == 5) {
					order(game, "x0c1", 0, "Auns", OrderIds.unsummon, "x0b1", 0);
				}
			}
		};
	}

	private static final class Placed {
		private static final List<Scene> SCENES = List.of(volcano(), glyph(), transport(), sacrifice(), burrow(),
				ancestralSpirit(), corpseWagon(), eatTree(), unsummon(), overlaidMine());
	}

	private static String left(final ContinuedGame game) {
		final StringBuilder left = new StringBuilder();
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.isDead()) {
				continue;
			}
			final boolean underMine = unit.getTypeId().toString().equals("x0m1")
					&& game.game.getUnits().stream().anyMatch(other -> other.getOverlayedGoldMineData() != null);
			if ((unit.isHidden() || unit.isPaused() || unit.isInvulnerable()) && !underMine) {
				left.append(unit.getTypeId()).append(" held; ");
			}
			for (final CAbility ability : unit.getAbilities()) {
				if (ability.getAbilityCategory() == CAbilityCategory.BUFF) {
					left.append(unit.getTypeId()).append(" has ").append(ability.getAlias()).append("; ");
				}
				if (ability instanceof AbilityBuilderAbility) {
					for (final String key : ((AbilityBuilderAbility) ability).getLocalStore().keySet()) {
						if (key.startsWith("__")) {
							left.append("stored ").append(key).append("; ");
						}
					}
				}
			}
		}
		for (int i = 0; i < 2; i++) {
			for (final Object sight : (List<?>) TestObjects.get(game.game.getPlayer(i), "fogModifiers")) {
				left.append("player ").append(i).append(" keeps ").append(sight.getClass().getSimpleName()).append("; ");
			}
			for (final Map.Entry<War3ID, Integer> entry : game.game.getPlayer(i).getTechtreeInProgressCounts().entrySet()) {
				if (entry.getValue() != 0) {
					left.append("player ").append(i).append(" is making ").append(entry.getKey()).append("; ");
				}
			}
			for (final Map.Entry<War3ID, Integer> entry : game.game.getPlayer(i).getTechtreeUnlockedLevels().entrySet()) {
				final int player = i;
				final long there = game.game.getUnits().stream().filter(unit -> !unit.isDead()
						&& (unit.getPlayerIndex() == player) && unit.getTypeId().equals(entry.getKey())).count();
				if (!entry.getKey().toString().equals("Rx01") && (entry.getValue() != there)) {
					left.append(entry.getKey()).append(" counted ").append(entry.getValue()).append(" for ").append(there).append("; ");
				}
			}
		}
		return left.toString();
	}

	@Test
	void nothingStaysWhenAUnitOfItIsRemoved() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final Scene scene : Placed.SCENES) {
			final ContinuedGame start = new ContinuedGame(scene);
			start.playTo(2);
			final int units = start.game.getUnits().size();
			start.close();
			for (int removed = -1; removed < units; removed++) {
				for (final int moment : new int[] { 8, 14, 20, 35, 56, 90 }) {
					scene.removed = removed;
					scene.moment = moment;
					final ContinuedGame game = new ContinuedGame(scene);
					game.playTo(END);
					final String left = left(game);
					game.close();
					if (!left.isEmpty()) {
						faults.add(scene.units.replaceAll("(?s).*abilList=", "") + " unit " + removed + " removed before step "
								+ moment + ": " + left);
					}
				}
			}
			scene.removed = -2;
		}
		assertTrue(faults.isEmpty(), () -> String.join("\n", faults));
	}

	@Test
	void theyGoOnTheSameAfterALoad() throws IOException {
		for (final Scene scene : Placed.SCENES) {
			assertEquals("", ContinuedGame.differences(scene, 6, 60, 9, 200));
			scene.removed = 0;
			scene.moment = 20;
			assertEquals("", ContinuedGame.differences(scene, 19, 21, 1, 200));
			scene.removed = -2;
		}
	}

	/** The Tauren has only just died: its corpse is a target all the same, also when the cast point ends. */
	@Test
	void ancestralSpiritBringsBackATaurenThatHasJustDied() throws IOException {
		final ContinuedGame game = new ContinuedGame(ancestralSpirit());
		game.playTo(5);
		assertTrue(first(game, "otau").isDead());
		game.playTo(20);
		assertFalse(first(game, "otau").isDead());
		assertEquals(300, first(game, "otau").getLife(), 5);
		game.close();
	}

	@Test
	void aWagonTakesUpACorpse() throws IOException {
		final ContinuedGame game = new ContinuedGame(corpseWagon());
		game.playTo(40);
		assertEquals(1, first(game, "x0c1").getFirstAbilityOfType(CAbilityCargoHoldCorpses.class).getCargoCount());
		game.close();
	}

	@Test
	void theUnitOfASacrificeUsesItsFood() throws IOException {
		final ContinuedGame game = new ContinuedGame(sacrifice());
		game.playTo(3);
		game.game.getPlayer(0).setUnitFoodUsed(first(game, "x0c1"), 2);
		game.playTo(100);
		assertEquals(2, first(game, "ushd").getFoodUsed());
		assertEquals(2, game.game.getPlayer(0).getFoodUsed());
		game.game.removeUnit(first(game, "ushd"));
		game.playTo(102);
		assertEquals(0, game.game.getPlayer(0).getFoodUsed());
		game.close();
	}

	/** A pit that trains and researches nothing gives back what it was making like any other building. */
	@Test
	void aPitKilledDuringASacrificeGivesItsQueueBack() throws IOException {
		final ContinuedGame game = new ContinuedGame(sacrifice());
		game.playTo(30);
		final War3ID shade = War3ID.fromString("ushd");
		assertEquals(900, game.game.getPlayer(0).getGold());
		assertEquals(1, game.game.getPlayer(0).getTechtreeInProgress(shade));
		first(game, "x0p1").kill(game.game);
		game.playTo(END);
		assertEquals(1000, game.game.getPlayer(0).getGold());
		assertEquals("", left(game));
		game.close();
	}

	@Test
	void theOthersDoWhatTheyAreFor() throws IOException {
		final ContinuedGame volcano = new ContinuedGame(volcano());
		volcano.playTo(80);
		final CDestructable rock = destructable(volcano, "xv01");
		assertFalse(rock.isDead());
		assertTrue(volcano.unit("x001", 1, 0).getLife() < 600);
		volcano.playTo(END);
		assertTrue(rock.isRemovedFromGame());
		volcano.close();
		final ContinuedGame glyph = new ContinuedGame(glyph());
		glyph.playTo(30);
		assertEquals(1, glyph.game.getPlayer(0).getTechtreeUnlocked(War3ID.fromString("Rx01")));
		glyph.close();
		final ContinuedGame pit = new ContinuedGame(sacrifice());
		pit.playTo(90);
		assertFalse(first(pit, "ushd").isDead());
		pit.close();
		final ContinuedGame tree = new ContinuedGame(eatTree());
		tree.playTo(60);
		assertTrue(destructable(tree, "xt01").isDead());
		tree.close();
		final ContinuedGame temple = new ContinuedGame(unsummon());
		temple.playTo(END);
		assertEquals(100, temple.game.getPlayer(0).getGold());
		assertEquals(1, temple.game.getUnits().size());
		temple.close();
	}
}
