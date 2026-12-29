package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld.FIGHTER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * What stands and acts by itself: wards, traps, mines and all that a spell makes for a time. Whatever happens to it, to
 * its maker or to its owner, it dies once, nothing it did stays behind, and a save at that moment goes on the same.
 */
class StandingUnitsTest {
	private static final String NOTHING = "none";
	private static final String AGAIN = "cast again";
	private static final int CAST_STEP = 5;
	private static final int END = 330;
	private static final int DEATH = 20;

	private static final String SHOOTS = "acquire=700\nrangeN1=700\nweapTp1=missile\nMissilespeed=500\nMissileHoming=1\n";
	private static final String STANDS = "movetp=\nspd=0\ncollision=0\ntype=ward\n";

	/** A spell and the type of the units it makes. */
	private enum Kind {
		SENTRY("Aeye", OrderIds.evileye, true, "Dur1=6\nUnitID1=ysum\nBuffID1=Bsum", STANDS + "weapsOn=0\n", ""),
		HEALING("Ahwd", OrderIds.healingward, true, "Dur1=6\nUnitID1=ysum\nBuffID1=Bsum",
				STANDS + "weapsOn=0\nabilList=Ahea\n", ""),
		STASIS("Asta", OrderIds.stasistrap, true,
				"DataA1=1\nDataB1=400\nDataC1=400\nDataD1=1\nHeroDur1=1\nDur1=6\nUnitID1=ysum\nBuffID1=Bstn",
				STANDS + "weapsOn=0\n", ""),
		SERPENT("AOwd", OrderIds.ward, true, "DataA1=1\nDur1=6\nUnitID1=ysum\nBuffID1=Bsum", STANDS + SHOOTS, ""),
		MINE("Aeye", OrderIds.evileye, true, "Dur1=0\nUnitID1=ysum\nBuffID1=Bsum",
				STANDS + "weapsOn=0\nabilList=Asap,Aded\n", ""),
		ELEMENTAL("AHwe", OrderIds.waterelemental, false, "DataA1=1\nArea1=100\nDur1=6\nUnitID1=ysum\nBuffID1=Bsum",
				SHOOTS + "type=\n", ""),
		TORNADO("ANto", OrderIds.tornado, true, "Dur1=6\nHeroDur1=6\nUnitID1=ysum\nBuffID1=Bsum",
				"weapsOn=0\nabilList=Aspn,Atdm\ntype=\n", ""),
		PHOENIX("AHpx", OrderIds.summonphoenix, false, "DataA1=1\nArea1=100\nDur1=6\nUnitID1=ysum\nBuffID1=Bsum",
				SHOOTS + "abilList=Aegg,Afir\ntype=\n", ""),
		ANIMATED("AUan", OrderIds.animatedead, false, "DataA1=6\nArea1=900\nDur1=6\nHeroDur1=6\nBuffID1=Bsum",
				SHOOTS + "type=\n", ""),
		LOCUSTS("AUls", OrderIds.locustswarm, false,
				"DataA1=4\nDataB1=0.2\nDataC1=5\nDataD1=0.75\nDataE1=5\nUnitID1=ysum\nArea1=600\nDur1=6\nHeroDur1=6",
				"movetp=fly\nspd=400\nacquire=0\nabilList=\ntype=\n", ""),
		IMAGE("AOmi", OrderIds.mirrorimage, false, "DataA1=2\nDataB1=1\nDataC1=2\nDataD1=0.5\nDur1=6\nHeroDur1=6\nBuffID1=Bsum",
				"type=\n", SHOOTS);

		private final String code;
		private final int order;
		private final boolean atPoint;
		private final String data;
		private final String madeData;
		private final String makerData;

		Kind(final String code, final int order, final boolean atPoint, final String data, final String madeData,
				final String makerData) {
			this.code = code;
			this.order = order;
			this.atPoint = atPoint;
			this.data = data;
			this.madeData = madeData;
			this.makerData = makerData;
		}

		private String made() {
			return this == IMAGE ? "ymak" : "ysum";
		}
	}

	private static final Map<String, BiConsumer<ContinuedGame, List<CUnit>>> CHANGES = new LinkedHashMap<>();
	static {
		CHANGES.put(NOTHING, (game, made) -> {
		});
		CHANGES.put("maker dies", (game, made) -> maker(game).kill(game.game));
		CHANGES.put("maker removed", (game, made) -> game.game.removeUnit(maker(game)));
		CHANGES.put("maker loses the spell",
				(game, made) -> maker(game).remove(game.game, maker(game).getAbilityByRawcode(War3ID.fromString("Aspl"))));
		CHANGES.put("maker given away", (game, made) -> maker(game).changeOwner(game.game, 2, true));
		CHANGES.put("owner leaves", (game, made) -> new CPlayerUnitOrderExecutor(game.game, 0).leaveGame());
		CHANGES.put("given to the enemy", (game, made) -> made.forEach(unit -> unit.changeOwner(game.game, 1, true)));
		CHANGES.put("killed", (game, made) -> made.forEach(unit -> unit.kill(game.game)));
		CHANGES.put("removed", (game, made) -> made.forEach(game.game::removeUnit));
		CHANGES.put("paused for a while", (game, made) -> made.forEach(unit -> pause(game, unit)));
		CHANGES.put("held for a while", (game, made) -> made.forEach(unit -> hold(game, unit)));
		CHANGES.put("hidden", (game, made) -> made.forEach(unit -> unit.setHidden(true)));
		CHANGES.put("purged", (game, made) -> made.stream().limit(1)
				.forEach(unit -> game.order(enemy(game), "Aprg", OrderIds.purge, unit.getHandleId(), false)));
		CHANGES.put("dispelled", (game, made) -> atFirst(game, made, "Adis", OrderIds.dispel));
		CHANGES.put("silenced", (game, made) -> atFirst(game, made, "Asil", OrderIds.silence));
		CHANGES.put("timer ended by a script", (game, made) -> made.forEach(unit -> endTimer(game, unit)));
		CHANGES.put("timer replaced by a script", (game, made) -> made.forEach(unit -> newTimer(game, unit, 1)));
		CHANGES.put(AGAIN, (game, made) -> StandingUnitsTest.cast(game));
		CHANGES.put("removed, " + AGAIN, (game, made) -> made.forEach(game.game::removeUnit));
	}

	private static CUnit maker(final ContinuedGame game) {
		return game.unit("ymak", 0, 0);
	}

	private static CUnit enemy(final ContinuedGame game) {
		return game.unit("yene", 1, 0);
	}

	private static void atFirst(final ContinuedGame game, final List<CUnit> made, final String ability, final int order) {
		if (!made.isEmpty()) {
			game.order(enemy(game), ability, order, made.get(0).getX(), made.get(0).getY(), false);
		}
	}

	/** As a transport or a spell holds it: its timer runs on. */
	private static void hold(final ContinuedGame game, final CUnit unit) {
		unit.setPaused(true, game.game);
		final CTimer timer = new Unpause(unit);
		timer.setTimeoutTime(2);
		timer.start(game.game);
	}

	private static void pause(final ContinuedGame game, final CUnit unit) {
		unit.pauseByScript(true, game.game);
		final CTimer timer = new Unpause(unit);
		timer.setTimeoutTime(2);
		timer.start(game.game);
	}

	private static final class Unpause extends CTimer {
		private final CUnit unit;

		private Unpause(final CUnit unit) {
			this.unit = unit;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			this.unit.pauseByScript(false, simulation);
		}
	}

	private static void endTimer(final ContinuedGame game, final CUnit unit) {
		for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
			if (ability instanceof CBuffTimedLife) {
				unit.remove(game.game, ability);
			}
		}
	}

	/** As UnitApplyTimedLife does it. */
	private static void newTimer(final ContinuedGame game, final CUnit unit, final float duration) {
		for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
			if (ability instanceof CBuffTimedLife) {
				((CBuffTimedLife) ability).markReplaced();
				unit.remove(game.game, ability);
			}
		}
		unit.add(game.game, new CBuffTimedLife(game.game.getHandleIdAllocator().createId(), War3ID.fromString("BTLF"),
				duration, false, false));
	}

	private static void cast(final ContinuedGame game) {
		final Kind kind = ((Standing) TestObjects.get(game, "story")).kind;
		if (kind.atPoint) {
			game.order(maker(game), "Aspl", kind.order, 1200, 1000, false);
		}
		else {
			game.order(maker(game), "Aspl", kind.order, false);
		}
	}

	private static List<CUnit> made(final ContinuedGame game, final Kind kind) {
		final List<CUnit> made = new ArrayList<>();
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().toString().equals(kind.made()) && (unit.isIllusion() == (kind == Kind.IMAGE)) && !unit.isDead()
					&& !unit.isRemovedFromGame()) {
				made.add(unit);
			}
		}
		return made;
	}

	/** One spell, and one thing that happens a number of steps after the order for it. */
	private static final class Standing extends ContinuedGame.Story {
		private final Kind kind;
		private final String change;
		private final int at;

		private Standing(final Kind kind, final String change, final int at) {
			this.kind = kind;
			this.change = change;
			this.at = at;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return "[ymak]" + FIGHTER + "acquire=0\ntype=\nHP=900\nregenHP=0\nmanaN=900\nmana0=900\nabilList=Aspl\n"
					+ this.kind.makerData + "[ysum]" + FIGHTER + "HP=300\nregenHP=0\nabilList=\n" + this.kind.madeData
					+ "[yegg]" + FIGHTER + STANDS + "weapsOn=0\nHP=100\n[yliv]" + FIGHTER
					+ "acquire=0\nweapsOn=0\ntype=\nHP=3000\nregenHP=0\n[yene]" + FIGHTER
					+ "acquire=0\nweapsOn=0\ntype=\nHP=3000\nregenHP=0\nmanaN=900\nmana0=900\nabilList=Aprg,Adis,Asil\n";
		}

		@Override
		String abilities() {
			final String all = "levels=1\nRng1=1500\nCost1=10\nCool1=1\ntargs1=ground,air,organic,ward,enemy,friend,neutral,self,alive,dead,vuln,invu\n";
			return "[Aspl]\ncode=" + this.kind.code + "\n" + all + this.kind.data
					+ "\n[Aprg]\ncode=Aprg\n" + all + "DataC1=100\nDataD1=3\nDataE1=1\nDur1=3\nHeroDur1=1\nBuffID1=Bprg\n"
					+ "[Adis]\ncode=Adis\n" + all + "DataA1=50\nDataB1=200\nArea1=200\n"
					+ "[Asil]\ncode=ANsi\n" + all + "DataA1=15\nArea1=200\nDur1=2\nHeroDur1=2\nBuffID1=Bsil\n"
					+ "[Ahea]\ncode=Aoar\n" + all + "Area1=500\nDataA1=0.02\nDataB1=1\nBuffID1=Bhea\n"
					+ "[Asap]\ncode=Amin\n" + all + "Rng1=300\nDataA1=1\nDataB1=0.5\n"
					+ "[Aded]\ncode=Adda\n" + all + "DataA1=300\nDataB1=100\nDataC1=400\nDataD1=50\nDur1=0.1\n"
					+ "[Aspn]\ncode=Atsp\n" + all + "DataA1=2\nDataB1=0.5\nArea1=400\nDur1=1\nHeroDur1=1\nBuffID1=Bspn,Bspm\n"
					+ "[Atdm]\ncode=Atdg\n" + all + "Area1=400\nDataA1=10\nBuffID1=Btdg\n"
					+ "[Aegg]\ncode=Aphx\n" + all + "DataA1=ysum\nDataB1=0\nUnitID1=yegg\nDur1=0\nHeroDur1=3\n"
					+ "[Afir]\ncode=Apxf\n" + all
					+ "DataA1=5\nDataB1=5\nArea1=600\nCool1=1\nDur1=2\nHeroDur1=2\nBuffID1=Bfir\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ymak", 0, 1000, 1000).setFacing(0);
				game.place("yliv", 1, 1400, 1000);
				game.place("yene", 1, 1300, 1200);
				if (this.kind == Kind.ANIMATED) {
					game.place("ysum", 1, 1100, 1100);
				}
			}
			if ((step == 2) && (this.kind == Kind.ANIMATED)) {
				game.unit("ysum", 1, 0).kill(game.game);
			}
			if (step == CAST_STEP) {
				cast(game);
			}
			if (step == (CAST_STEP + this.at)) {
				CHANGES.get(this.change).accept(game, made(game, this.kind));
			}
			if ((step == (CAST_STEP + this.at + 25)) && this.change.endsWith(", " + AGAIN)) {
				cast(game);
			}
		}

		@Override
		public String toString() {
			return this.kind + ", " + this.change + " after " + this.at + " steps";
		}
	}

	private String strictBefore;
	/** All that is shown and not taken away, by the unit it is on. */
	private final Map<Object, String> shown = new IdentityHashMap<>();

	@BeforeEach
	void failuresOfActionsFailTheTest() {
		this.strictBefore = System.setProperty("warsmash.abilityBuilderStrict", "true");
	}

	@AfterEach
	void asBefore() {
		if (this.strictBefore == null) {
			System.clearProperty("warsmash.abilityBuilderStrict");
		}
		else {
			System.setProperty("warsmash.abilityBuilderStrict", this.strictBefore);
		}
	}

	private SimulationRenderController counting(final SimulationRenderController renderer) {
		return (SimulationRenderController) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					if (method.getName().startsWith("spawnPersistentSpellEffect")) {
						return component(method.getReturnType(), args[0] instanceof CUnit
								? args[1] + " on " + ((CUnit) args[0]).getHandleId()
								: Arrays.toString(args));
					}
					if (method.getName().equals("removeUnit")) {
						this.shown.values().removeIf(on -> on.endsWith(" on " + ((CUnit) args[0]).getHandleId()));
					}
					try {
						return method.invoke(renderer, args);
					}
					catch (final InvocationTargetException e) {
						throw e.getCause();
					}
				});
	}

	private Object component(final Class<?> type, final String name) {
		final Object component = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "remove":
						this.shown.remove(proxy);
						return null;
					case "hashCode":
						return System.identityHashCode(proxy);
					case "equals":
						return proxy == args[0];
					default:
						return method.getReturnType() == boolean.class ? (Object) false
								: method.getReturnType() == float.class ? (Object) 0f : null;
					}
				});
		this.shown.put(component, name);
		return component;
	}

	private static final int[] SAVED_MOMENTS = { 14, 118 };
	private static final int[] MOMENTS = { 8, 14, 40, 118, 125 };

	@Test
	void everythingEndsOnceAndNothingStaysBehind() throws IOException {
		final List<String> wrong = new ArrayList<>();
		for (final Kind kind : Kind.values()) {
			for (final String change : CHANGES.keySet()) {
				for (final int at : MOMENTS) {
					final Standing story = new Standing(kind, change, at);
					try {
						wrong.addAll(leftOf(story));
					}
					catch (final RuntimeException e) {
						wrong.add(story + ": " + e + " " + e.getStackTrace()[0]);
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
	}

	private List<String> leftOf(final Standing story) throws IOException {
		this.shown.clear();
		final ContinuedGame game = new ContinuedGame(story);
		TestObjects.set(game.game, "simulationRenderController",
				counting((SimulationRenderController) TestObjects.get(game.game, "simulationRenderController")));
		final Map<CUnit, Integer> deaths = new IdentityHashMap<>();
		final List<String> left = new ArrayList<>();
		int most = 0;
		for (int step = 1; step <= END; step++) {
			final Map<Integer, CUnit> units = new HashMap<>();
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				units.put(unit.getHandleId(), unit);
			}
			final int before = game.said.size();
			game.playTo(step);
			most = Math.max(most, made(game, story.kind).size());
			for (final String line : game.said.subList(before, game.said.size())) {
				if (line.contains(": event " + DEATH + " ")) {
					final int id = Integer.parseInt(line.split(" ")[4]);
					final CUnit unit = units.containsKey(id) ? units.get(id) : game.game.getUnit(id);
					if (unit == null) {
						left.add("a unit died that is gone");
					}
					else {
						deaths.merge(unit, 1, Integer::sum);
					}
				}
			}
		}
		// The images come where the hidden caster ends its spell, so they never come to one that is gone by then.
		if ((most == 0) && !((story.kind == Kind.IMAGE) && (story.at < 20))) {
			left.add("nothing was made");
		}
		deaths.forEach((unit, count) -> {
			// Animate Dead raises one that died before.
			if (count > (story.kind == Kind.ANIMATED ? 2 : 1)) {
				left.add(unit.getTypeId() + " died " + count + " times");
			}
		});
		// A Phoenix comes out of its egg again and again, and without a timer.
		for (final CUnit unit : story.kind == Kind.PHOENIX ? List.<CUnit>of() : made(game, story.kind)) {
			left.add("alive " + unit.getTypeId() + " of player " + unit.getPlayerIndex());
		}
		for (final CUnit unit : game.game.getUnits()) {
			for (final CAbility ability : unit.getAbilities()) {
				if (!(ability instanceof CBuff) || unit.isDead()) {
					continue;
				}
				if (((CBuff) ability).getDurationRemaining(game.game, unit) > 0) {
					// The enemy answers in a fight with its own spells; what runs out is not left behind.
					final String effect = ability.getAlias() + " on " + unit.getHandleId();
					this.shown.entrySet().stream().filter(shown -> shown.getValue().equals(effect)).findFirst()
							.ifPresent(shown -> this.shown.remove(shown.getKey()));
				}
				else {
					left.add("buff " + ability.getAlias() + " on " + unit.getTypeId());
				}
			}
		}
		for (final String effect : this.shown.values()) {
			left.add("effect " + effect);
		}
		for (final Object missile : (Collection<?>) TestObjects.get(game.game, "projectiles")) {
			final CUnit source = ((CProjectile) missile).getSource();
			if (source.isDead() || source.isRemovedFromGame()) {
				left.add("missile of " + source.getTypeId());
			}
		}
		for (final CTimer timer : game.game.getActiveTimers()) {
			if (!timer.getClass().getSimpleName().equals("FogUpdateTimer")) {
				left.add("timer " + timer.getClass().getSimpleName());
			}
		}
		game.close();
		left.sort(null);
		return left.isEmpty() ? List.of() : List.of(story + ": " + left);
	}

	/** A save right after it, and one while a missile flies or the timer runs on. */
	@Test
	void aSaveAtThatMomentGoesOnTheSame() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Kind kind : Kind.values()) {
			for (final String change : CHANGES.keySet()) {
				for (final int at : SAVED_MOMENTS) {
					final Standing story = new Standing(kind, change, at);
					final int first = CAST_STEP + at + 1;
					final String differences = ContinuedGame.differences(story, first, first + 9, 9, END - 100);
					if (!differences.isEmpty()) {
						wrong.append(story).append(": ").append(differences).append('\n');
					}
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	/** Removed locusts are no longer part of the swarm: it sends out others, as for those that are killed. */
	@Test
	void theSwarmSendsOutOthersForLocustsThatAreGone() throws IOException {
		for (final String change : new String[] { "killed", "removed" }) {
			final ContinuedGame game = new ContinuedGame(new Standing(Kind.LOCUSTS, change, 40));
			game.playTo(CAST_STEP + 40 + 1);
			assertTrue(made(game, Kind.LOCUSTS).size() < 2, change);
			game.playTo(CAST_STEP + 40 + 21);
			assertEquals(4, made(game, Kind.LOCUSTS).size(), change);
			game.close();
		}
	}

	/** A trap a script takes away is no trap any more, though it never died. */
	@Test
	void aRemovedTrapStunsNobody() throws IOException {
		for (final String change : new String[] { NOTHING, "removed" }) {
			final ContinuedGame game = new ContinuedGame(new Standing(Kind.STASIS, change, 14));
			boolean stunned = false;
			for (int step = 3; step <= 150; step++) {
				game.playTo(step);
				stunned |= game.unit("yliv", 1, 0).getAbilities().stream().anyMatch(CBuff.class::isInstance);
			}
			assertEquals(change.equals(NOTHING), stunned, change);
			game.close();
		}
	}

	/** An aura ends with its carrier also when that dies of something that ticks on it, as of a poison. */
	@Test
	void theAuraOfACarrierThatDiesOfItsOwnBuffEnds() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Standing(Kind.HEALING, NOTHING, 0));
		game.playTo(5);
		maker(game).setLife(game.game, 1);
		game.playTo(60);
		final CUnit ward = made(game, Kind.HEALING).get(0);
		assertTrue(auraIsOn(game));
		ward.add(game.game, new Deadly(game.game.getHandleIdAllocator().createId()));
		game.playTo(61);
		assertTrue(ward.isDead());
		game.playTo(61 + 85);
		assertEquals(false, auraIsOn(game));
		game.close();
	}

	/** What ticks on a building site can end it, though it takes other buffs along. */
	@Test
	void aBuildingSiteThatDiesOfItsOwnBuffIsNotTickedOn() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Standing(Kind.SENTRY, NOTHING, 0));
		game.playTo(3);
		final CUnit site = game.unit("yliv", 1, 0);
		for (int i = 0; i < 3; i++) {
			newTimer(game, site, 50);
			site.add(game.game, new CBuffTimedLife(game.game.getHandleIdAllocator().createId(), War3ID.fromString("Bsum"),
					50, false, false));
		}
		site.add(game.game, new Deadly(game.game.getHandleIdAllocator().createId()));
		TestObjects.set(TestObjects.get(site, "production"), "constructing", true);
		game.playTo(4);
		assertTrue(site.isDead());
		game.close();
	}

	private static boolean auraIsOn(final ContinuedGame game) {
		return maker(game).getAbilities().stream().anyMatch(ability -> ability.getAlias().toString().equals("Bhea"));
	}

	private static final class Deadly extends CBuffTimedLife {
		private Deadly(final int handleId) {
			super(handleId, War3ID.fromString("BTLF"), 100, false, false);
		}

		@Override
		public void onTick(final CSimulation game, final CUnit unit) {
			unit.damage(game, unit, new CSpellDamageFlags(), CAttackType.SPELLS, CDamageType.POISON, "", 10000);
		}
	}
}
