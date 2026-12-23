package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainCorner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * Siege units and towers: shots at the ground, at buildings and trees, at what comes too near, goes into the fog or
 * stands on a cliff, and at several at once.
 */
class SiegeTest {
	private static final String TREES = String.join("\n", "[xt01]", "Name=Test Tree", "HP=50", "targType=tree",
			"armor=Wood", "");
	private static final String STANDS = "isbldg=1\nmovetp=\nspd=0\ncollision=36\ntargType=structure\npathTex=own4\n"
			+ "defType=fort\nregenHP=0\ndeath=0.5\n";
	private static final String SIEGE = OldSaveWorld.FIGHTER + "\nacquire=1200\nsight=500\nnsight=500\nrangeN1=1000\n"
			+ "minRange=300\nweapTp1=artillery\natkType1=siege\nMissilespeed=700\nMissilearc=0.3\nMissileHoming=0\n"
			+ "Farea1=60\nHarea1=150\nQarea1=250\nHfact1=0.5\nQfact1=0.25\ntargs1=ground,structure,debris,item,ward,tree\n"
			+ "splashTargs1=ground,structure,debris,tree,ward,enemy,neutral\n";

	private static class Siege extends ContinuedGame.Story {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return "[ysge]\n" + SIEGE + "[ytow]\n" + OldSaveWorld.FIGHTER + "\n" + STANDS
					+ "acquire=900\nrangeN1=900\nweapTp1=missile\nMissilespeed=600\nMissileHoming=1\nabilList=Azro\n"
					+ "[ybld]\n" + OldSaveWorld.FIGHTER + "\n" + STANDS + "weapsOn=0\nHP=60\n[yfoe]\n" + OldSaveWorld.FIGHTER
					+ "\nweapsOn=0\nacquire=0\nHP=2000\nregenHP=0\ntype=\n[yspy]\n" + OldSaveWorld.FIGHTER
					+ "\nweapsOn=0\nacquire=0\nsight=700\nnsight=700\n";
		}

		@Override
		String abilities() {
			return "[Azro]\ncode=Aroc\nlevels=1\nDataA1=1\nDataB1=500\nDataC1=3\nArea1=900\ntargs1=ground,enemy\n";
		}

		@Override
		String destructables() {
			return TREES;
		}
	}

	private static int phase(final CUnit unit) {
		return (Integer) TestObjects.get(unit.getAttackBehavior(), "damagePointLaunchTime");
	}

	private static Collection<?> missiles(final ContinuedGame game) {
		return (Collection<?>) TestObjects.get(game.game, "projectiles");
	}

	/** The enemy walks up to the siege unit and away again, a number of steps after the order to attack it. */
	private static final class Approach extends Siege {
		private final int at;
		private final boolean ordered;

		private Approach(final int at, final boolean ordered) {
			this.at = at;
			this.ordered = ordered;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ysge", 0, 1000, 2000);
				game.place("yfoe", 1, 1700, 2000);
			}
			if ((step == 5) && this.ordered) {
				game.order(game.unit("ysge", 0, 0), "CAbilityAttack", OrderIds.attack, game.unit("yfoe", 1, 0).getHandleId(),
						false);
			}
			if (step == (5 + this.at)) {
				game.order(game.unit("yfoe", 1, 0), "CAbilityMove", OrderIds.move, 1100, 2000, false);
			}
			if (step == (5 + this.at + 100)) {
				game.order(game.unit("yfoe", 1, 0), "CAbilityMove", OrderIds.move, 1800, 2000, false);
			}
		}
	}

	@Test
	void nobodyShootsAtWhatHasComeTooNear() throws IOException {
		for (final boolean ordered : new boolean[] { true, false }) {
			for (int at = 2; at <= 50; at += 4) {
				final String name = (ordered ? "ordered, " : "taken, ") + at;
				final ContinuedGame game = new ContinuedGame(new Approach(at, ordered));
				int swings = 0;
				int landed = 0;
				int late = 0;
				game.playTo(4);
				final CUnit siege = game.unit("ysge", 0, 0);
				final CUnit foe = game.unit("yfoe", 1, 0);
				int swingBefore = 0;
				float life = foe.getLife();
				int flying = 0;
				for (int step = 5; step <= 400; step++) {
					game.playTo(step);
					final int swing = phase(siege);
					if ((swing != 0) && (swing != swingBefore)) {
						swings++;
						late += step > (5 + at + 160) ? 1 : 0;
						assertTrue(siege.distance(foe) >= 280, name + ": swings at " + siege.distance(foe));
					}
					swingBefore = swing;
					flying = Math.max(flying, missiles(game).size());
					if (foe.getLife() < life) {
						landed++;
					}
					life = foe.getLife();
				}
				assertTrue(landed <= swings, name + ": " + landed + " hits of " + swings + " swings");
				assertTrue(late > 1, name + ": it does not go on when the enemy is away again");
				game.close();
			}
		}
	}

	@Test
	void aSaveWhileTheEnemyComesNearChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differences(new Approach(20, true), 10, 180, 10, 230));
		assertEquals("", ContinuedGame.differences(new Approach(20, false), 10, 180, 10, 230));
	}

	/** A shot at the ground among trees and buildings, and what the first of them to be hit does. */
	private static final class AtTheGround extends Siege {
		private final Consumer<ContinuedGame> answer;

		private AtTheGround(final Consumer<ContinuedGame> answer) {
			this.answer = answer;
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < 4; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 1600 + (i * 32), 2048, 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ysge", 0, 1000, 2000);
				for (int i = 0; i < 4; i++) {
					game.place("ybld", 1, 1536 + ((i % 2) * 160), 1920 + ((i / 2) * 160));
				}
				game.place("yfoe", 1, 1600, 2000);
			}
			if (step == 4) {
				if (this.answer != null) {
					game.unit("yfoe", 1, 0).addDamageTakenListener(new Answer(game, this.answer));
				}
				game.order(game.unit("ysge", 0, 0), "CAbilityAttack", OrderIds.attackground, 1600, 2000, false);
			}
		}
	}

	private static final class Answer implements CUnitAttackDamageTakenListener {
		private final ContinuedGame game;
		private final Consumer<ContinuedGame> what;
		private boolean done;

		private Answer(final ContinuedGame game, final Consumer<ContinuedGame> what) {
			this.game = game;
			this.what = what;
		}

		@Override
		public void onDamage(final CSimulation simulation, final CUnit attacker, final CUnit target,
				final CDamageFlags flags, final CDamageType weaponType, final float damage, final float bonusDamage,
				final float trueDamage) {
			if (!this.done) {
				this.done = true;
				this.what.accept(this.game);
			}
		}
	}

	private static List<CWidget> around(final ContinuedGame game) {
		final List<CWidget> all = new ArrayList<>(game.game.getDestructables());
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getPlayerIndex() == 1) {
				all.add(unit);
			}
		}
		return all;
	}

	@Test
	void aShotAtTheGroundHitsEachTreeAndBuildingOnce() throws IOException {
		final Map<String, Consumer<ContinuedGame>> answers = new LinkedHashMap<>();
		answers.put("nothing", null);
		answers.put("trees die", game -> game.game.getDestructables().forEach(tree -> tree.setLife(game.game, 0)));
		answers.put("trees removed", game -> new ArrayList<CDestructable>(game.game.getDestructables())
				.forEach(game.game::removeDestructable));
		answers.put("buildings die", game -> around(game).forEach(widget -> {
			if ((widget instanceof CUnit) && ((CUnit) widget).isBuilding()) {
				((CUnit) widget).kill(game.game);
			}
		}));
		answers.put("buildings removed", game -> around(game).forEach(widget -> {
			if ((widget instanceof CUnit) && ((CUnit) widget).isBuilding()) {
				game.game.removeUnit((CUnit) widget);
			}
		}));
		answers.put("attacker dies", game -> game.unit("ysge", 0, 0).kill(game.game));
		answers.put("attacker removed", game -> game.game.removeUnit(game.unit("ysge", 0, 0)));
		for (final Map.Entry<String, Consumer<ContinuedGame>> answer : answers.entrySet()) {
			final ContinuedGame game = new ContinuedGame(new AtTheGround(answer.getValue()));
			game.playTo(4);
			final List<CWidget> all = around(game);
			assertEquals(9, all.size());
			final CUnit foe = game.unit("yfoe", 1, 0);
			for (int step = 5; foe.getLife() == foe.getMaximumLife(); step++) {
				assertTrue(step < 100, "never lands");
				game.playTo(step);
			}
			// One roll of 12 to 14: armour and the outer rings make it less, a second hit would make it more.
			for (final CWidget widget : all) {
				final float lost = widget.getMaxLife() - widget.getLife();
				final boolean gone = widget.isDead() || ((widget instanceof CUnit)
						&& game.game.isRemovalPending((CUnit) widget)) || ((widget instanceof CDestructable)
								&& ((CDestructable) widget).isRemovedFromGame());
				assertTrue(gone || (lost < 22), answer.getKey() + ": lost " + lost);
				assertTrue(gone || (lost > 0), answer.getKey() + ": missed " + widget);
			}
			game.playTo(300);
			game.close();
		}
	}

	@Test
	void aSaveBetweenShotsAtTheGroundChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differences(new AtTheGround(null), 5, 95, 6, 300));
	}

	/** A tower with several targets, one of which is no longer there when its missile lands. */
	private static final class Several extends Siege {
		private final String change;

		private final int at;

		private Several(final String change, final int at) {
			this.change = change;
			this.at = at;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ytow", 0, 1000, 2000);
				for (int i = 0; i < 6; i++) {
					game.place("yfoe", 1, 1500, 1850 + (i * 60));
				}
			}
			if (step == this.at) {
				if (this.change.equals("dies")) {
					game.unit("yfoe", 1, 1).kill(game.game);
					game.unit("yfoe", 1, 2).kill(game.game);
				}
				if (this.change.equals("removed")) {
					game.game.removeUnit(game.unit("yfoe", 1, 1));
					game.game.removeUnit(game.unit("yfoe", 1, 2));
				}
				if (this.change.equals("tower dies")) {
					game.unit("ytow", 0, 0).kill(game.game);
				}
				if (this.change.equals("tower given away")) {
					game.unit("ytow", 0, 0).changeOwner(game.game, 2, true);
				}
			}
		}
	}

	@Test
	void aTowerWithSeveralTargetsKeepsNothingOfOldShots() throws IOException {
		int kept = -1;
		for (final String change : new String[] { "nothing", "dies", "removed", "tower dies", "tower given away" }) {
			for (int at = 24; at < 64; at += 3) {
				final Several story = new Several(change, at);
				final ContinuedGame game = new ContinuedGame(story);
				game.playTo(20);
				final CUnit tower = game.unit("ytow", 0, 0);
				final Map<?, ?> store = store(tower);
				int last = 400;
				for (int step = 21; step <= last; step++) {
					game.playTo(step);
				}
				while (!missiles(game).isEmpty()) {
					game.playTo(++last);
				}
				if (kept < 0) {
					kept = store.size();
				}
				assertEquals(kept, store.size(), change + ": " + store.keySet());
				game.close();
			}
			assertEquals("", ContinuedGame.differences(new Several(change, 40), 30, 72, 6, 150), change);
		}
	}

	private static Map<?, ?> store(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getAlias().toString().equals("Azro")) {
				return (Map<?, ?>) TestObjects.get(ability, "localStore");
			}
		}
		throw new IllegalStateException();
	}

	/** The enemy stands out of the siege unit's sight; a scout sees it until it goes away or dies. */
	private static class Fog extends Siege {
		private final boolean ordered;

		private Fog(final boolean ordered) {
			this.ordered = ordered;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.setFogEnabled(true);
				game.place("ysge", 0, 1000, 2000);
				game.place("yspy", 0, 1500, 2300);
				game.place("yfoe", 1, 1850, 2000);
			}
			if ((step == 30) && this.ordered) {
				game.order(game.unit("ysge", 0, 0), "CAbilityAttack", OrderIds.attack, game.unit("yfoe", 1, 0).getHandleId(),
						false);
			}
			if (step == 90) {
				game.order(game.unit("yspy", 0, 0), "CAbilityMove", OrderIds.move, 1500, 3600, false);
			}
			if (step == 260) {
				game.order(game.unit("yspy", 0, 0), "CAbilityMove", OrderIds.move, 1500, 2300, false);
			}
		}
	}

	/** One the unit took itself is kept in the fog; an ordered one is not. */
	@Test
	void anOrderedTargetInTheFogIsNotShotAtUntilItIsSeenAgain() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Fog(true));
		game.playTo(4);
		final CUnit siege = game.unit("ysge", 0, 0);
		final CUnit foe = game.unit("yfoe", 1, 0);
		int seen = 0;
		int again = 0;
		boolean lost = false;
		int swingBefore = 0;
		for (int step = 5; step <= 500; step++) {
			final boolean visible = foe.isVisible(game.game, 0);
			game.playTo(step);
			lost |= !visible && (step > 90);
			final int swing = phase(siege);
			if ((swing != 0) && (swing != swingBefore)) {
				assertTrue(visible || foe.isVisible(game.game, 0), "swings at one in the fog in step " + step);
				seen++;
				again += lost ? 1 : 0;
			}
			swingBefore = swing;
		}
		assertTrue(lost, "never in the fog");
		assertTrue((seen > again) && (again > 0), seen + " swings, " + again + " of them later");
		game.close();
	}

	@Test
	void aSaveWithATargetInTheFogChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differences(new Fog(false), 85, 265, 12, 330));
		assertEquals("", ContinuedGame.differences(new Fog(true), 85, 265, 12, 330));
	}

	/** Everything from x 1400 on is one cliff level up. */
	private static final class Cliff extends Duel {
		@Override
		void placed(final ContinuedGame game) {
			final CTerrainCorner[][] corners = (CTerrainCorner[][]) TestObjects
					.get(TestObjects.get(game.game, "terrainData"), "corners");
			for (int x = 11; x < corners.length; x++) {
				for (final CTerrainCorner corner : corners[x]) {
					TestObjects.set(corner, "layerHeight", (byte) 3);
				}
			}
		}
	}

	private static class Duel extends Siege {
		@Override
		String misc() {
			return "ChanceToMiss=0.5\nMissDamageReduction=0.5\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ysge", 0, 1000, 2000);
				game.place("ytow", 0, 1000, 1700);
				game.place("ysge", 1, 1650, 2000);
				game.place("ytow", 1, 1650, 1700);
				game.place("yfoe", 1, 1700, 2100);
				game.place("yfoe", 0, 900, 2100);
			}
		}
	}

	@Test
	void aFightUpAndDownACliffGoesOnTheSameAfterASave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Cliff(), 5, 150, 9, 200));
		final float[] low = lost(new Cliff());
		final float[] flat = lost(new Duel());
		assertTrue(low[1] < flat[1], "from below nothing misses: " + low[1] + " of " + flat[1]);
		assertTrue(low[0] > 0);
	}

	private static float[] lost(final Siege story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(200);
		final float[] lost = new float[2];
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getPlayerIndex() < 2) {
				lost[unit.getPlayerIndex()] += unit.getMaximumLife() - unit.getLife();
			}
		}
		game.close();
		return lost;
	}

	/** A tower among a crowd sorts all it could hit for each shot; the names of its stored values are made once. */
	@Test
	void aTowerWithSeveralTargetsMakesLittleGarbageInACrowd() throws IOException {
		final long[] used = new long[2];
		for (int crowd = 0; crowd < 2; crowd++) {
			final int units = crowd == 0 ? 6 : 86;
			final ContinuedGame game = new ContinuedGame(new Siege() {
				@Override
				void before(final int step, final ContinuedGame game) {
					if (step == 1) {
						game.place("ytow", 0, 1000, 2000);
						for (int i = 0; i < units; i++) {
							game.place("yfoe", 1, 1200 + ((i % 9) * 50), 1700 + ((i / 9) * 50));
						}
					}
				}
			});
			game.playTo(100);
			final int[] step = { 100 };
			used[crowd] = AllocatedBytes.perRun(() -> game.playTo(step[0] += 28));
			game.close();
		}
		final long more = (used[1] - used[0]) / 80;
		assertTrue(more < 1300, "a shot costs " + more + " bytes for each more in the crowd");
	}
}
