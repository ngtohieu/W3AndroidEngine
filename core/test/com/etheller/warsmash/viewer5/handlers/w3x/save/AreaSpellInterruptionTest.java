package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * What a channelled area spell leaves behind when its caster is killed, taken away or robbed of the spell, stunned or
 * not, with and without a save in between.
 */
class AreaSpellInterruptionTest {
	private static final String FIGHTER = "\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nacquire=0\n";
	private static final String AREA_CENTER = "point";
	private static final String NO_TARGET = "none";
	private static final int STEPS_AFTER = 160;
	private static final int NEVER = -1;

	private enum Spell {
		BLIZZARD("AHbz", OrderIds.blizzard, AREA_CENTER, 1,
				"DataA1=5\nDataB1=30\nDataC1=2\nDataD1=0.5\nDataF1=1500\nCast1=1\nArea1=250"),
		RAIN_OF_FIRE("ANrf", OrderIds.rainoffire, AREA_CENTER, 1,
				"DataA1=5\nDataB1=30\nDataC1=2\nDataD1=0.5\nDataE1=5\nDataF1=1500\nDur1=3\nHeroDur1=3\nCast1=1\nArea1=250"),
		EARTHQUAKE("AOeq", OrderIds.earthquake, AREA_CENTER, 1,
				"DataA1=1\nDataB1=20\nDataC1=0.5\nDataD1=300\nDur1=6\nHeroDur1=6\nArea1=250"),
		STARFALL("AEsf", OrderIds.starfall, NO_TARGET, 1,
				"DataA1=20\nDataB1=1\nDataC1=0.35\nDur1=6\nHeroDur1=6\nArea1=1000"),
		TRANQUILITY("AEtq", OrderIds.tranquility, NO_TARGET, 0, "DataA1=20\nDataB1=1\nDur1=6\nHeroDur1=6\nArea1=1000"),
		VOLCANO("ANvc", OrderIds.volcano, AREA_CENTER, 1, "DataA1=2\nDataB1=3\nDataC1=2\nDataD1=1\nDataE1=50\n"
				+ "DataF1=0.5\nDur1=1\nHeroDur1=1\nArea1=300\nUnitID1=Dvol"),
		DEATH_AND_DECAY("AUdd", OrderIds.deathanddecay, AREA_CENTER, 1,
				"DataA1=0.04\nDataB1=1\nDur1=6\nHeroDur1=6\nArea1=250"),
		STAMPEDE("ANst", OrderIds.stampede, AREA_CENTER, 1, "DataA1=2\nDataB1=60\nDataC1=60\nDataD1=200\nDataE1=0.3\n"
				+ "Dur1=6\nHeroDur1=6\nArea1=1000"),
		LOCUST_SWARM("AUls", OrderIds.locustswarm, NO_TARGET, 1, "DataA1=8\nDataB1=0.2\nDataC1=5\nDataD1=0.75\n"
				+ "DataE1=20\nDur1=6\nHeroDur1=6\nArea1=800\nUnitID1=yloc"),
		MONSOON("ANmo", OrderIds.monsoon, AREA_CENTER, 1,
				"DataA1=20\nDataB1=1\nDataC1=0.5\nDur1=6\nHeroDur1=6\nArea1=250"),
		BIG_BAD_VOODOO("AOvd", OrderIds.voodoo, NO_TARGET, 0, "Dur1=6\nHeroDur1=6\nArea1=1000");

		private final String code;
		private final int order;
		private final String at;
		private final int targetPlayer;
		private final String data;

		Spell(final String code, final int order, final String at, final int targetPlayer, final String data) {
			this.code = code;
			this.order = order;
			this.at = at;
			this.targetPlayer = targetPlayer;
			this.data = data;
		}

		private War3ID caster() {
			return War3ID.fromString("yc" + (10 + ordinal()));
		}

		private War3ID ability() {
			return War3ID.fromString("Ay" + (10 + ordinal()));
		}
	}

	private OldSaveWorld world;
	private CUnit caster;
	private CUnit target;
	private final Set<Integer> placedUnits = new HashSet<>();
	/** Everything the spell showed or let sound that has not been taken away, by what it is. */
	private final Map<Object, String> shown = new IdentityHashMap<>();
	private final List<String> loopsStarted = new ArrayList<>();

	private OldSaveWorld newWorld() {
		final StringBuilder units = new StringBuilder("[yliv]" + FIGHTER + "type=\nHP=3000\nregenHP=0\n[yloc]" + FIGHTER
				+ "movetp=fly\ncollision=0\nabilList=\ntype=\nHP=50\n");
		final StringBuilder abilities = new StringBuilder();
		for (final Spell spell : Spell.values()) {
			units.append("[" + spell.caster() + "]" + FIGHTER + "manaN=900\nmana0=900\nHP=1000\nabilList=" + spell.ability()
					+ "\n");
			abilities.append("[" + spell.ability() + "]\ncode=" + spell.code + "\nlevels=1\nRng1=1000\nCost1=10\nCool1=9\n"
					+ "Missilespeed=500\nBuffID1=By" + (10 + spell.ordinal()) + ",Bz" + (10 + spell.ordinal())
					+ "\nEfctID1=Xy" + (10 + spell.ordinal()) + "\ntargs1=ground,organic,structure,"
					+ (spell.targetPlayer == 0 ? "friend,self" : "enemy,neutral") + "\n" + spell.data + "\n");
		}
		try {
			final OldSaveWorld made = new OldSaveWorld(units.toString(), abilities.toString());
			final DataTable destructables = new DataTable(StringBundle.EMPTY);
			destructables.readTXT(new ByteArrayInputStream(
					"[Dvol]\nName=Volcano\nHP=100\ntargType=debris\n".getBytes(StandardCharsets.UTF_8)), true);
			final Object data = TestObjects.get(TestObjects.get(made.game, "destructableData"), "unitData");
			data.getClass().getMethod("add", DataTable.class, String.class, boolean.class).invoke(data, destructables,
					"Profile", true);
			TestObjects.set(made.game, "simulationRenderController", counting(made, OldSaveWorld.renderer()));
			return made;
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The renderer of the test world, which also keeps count of what is shown and not taken away. */
	private SimulationRenderController counting(final OldSaveWorld made, final SimulationRenderController renderer) {
		return (SimulationRenderController) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "createDestructable":
						final CDestructable destructable = made.game.internalCreateDestructable((War3ID) args[0],
								(Float) args[1], (Float) args[2], null, null);
						destructable.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
						return destructable;
					case "stopAbilitySoundEffect":
						this.shown.values().removeIf(loopOf((CUnit) args[0])::equals);
						return null;
					case "removeUnit":
						this.shown.values().removeIf(loopOf((CUnit) args[0])::equals);
						this.shown.values().removeIf(effectOn((CUnit) args[0])::equals);
						return null;
					case "loopAbilitySoundEffect":
						this.loopsStarted.add(args[1].toString());
						return component(method.getReturnType(), loopOf((CUnit) args[0]));
					case "spawnAbilitySoundEffect":
						return component(method.getReturnType(), null);
					default:
						if (SimulationRenderComponent.class.isAssignableFrom(method.getReturnType())) {
							return component(method.getReturnType(), args[0] instanceof CUnit ? effectOn((CUnit) args[0])
									: method.getName() + Arrays.toString(args));
						}
						try {
							return method.invoke(renderer, args);
						}
						catch (final InvocationTargetException e) {
							throw e.getCause();
						}
					}
				});
	}

	private static String loopOf(final CUnit unit) {
		return "loop of " + unit.getHandleId();
	}

	private static String effectOn(final CUnit unit) {
		return "effect on " + unit.getHandleId();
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
		if (name != null) {
			this.shown.put(component, name);
		}
		return component;
	}

	private void cast(final Spell spell) {
		this.shown.clear();
		this.placedUnits.clear();
		this.loopsStarted.clear();
		this.world = newWorld();
		this.caster = this.world.game.createUnit(spell.caster(), 0, 1500, 2000, 0);
		this.target = this.world.game.createUnit(War3ID.fromString("yliv"), spell.targetPlayer, 2100, 2000, 0);
		this.world.step(5);
		this.target.setLife(this.world.game, 1500);
		for (final CUnit unit : this.world.game.getUnits()) {
			this.placedUnits.add(unit.getHandleId());
		}
		final int ability = this.caster.getAbilityByRawcode(spell.ability()).getHandleId();
		if (spell.at == NO_TARGET) {
			this.caster.order(this.world.game, new COrderNoTarget(0, ability, spell.order, false), false);
		}
		else {
			this.caster.order(this.world.game,
					new COrderTargetPoint(0, ability, spell.order, new AbilityPointTarget(2100, 2000), false), false);
		}
		for (int i = 0; (i < 80) && !isChanneling(); i++) {
			this.world.step(1);
		}
		assertTrue(isChanneling(), spell.toString());
	}

	private boolean isChanneling() {
		return (this.caster.getCurrentBehavior() != null) && this.caster.getCurrentBehavior().isChanneling();
	}

	private void saveAndLoad() throws IOException {
		final byte[] save = this.world.save();
		final OldSaveWorld loaded = newWorld();
		loaded.load(save, CReplay.FORMAT_VERSION, this.world.game);
		this.world = loaded;
		this.caster = this.world.game.getUnit(this.caster.getHandleId());
		this.target = this.world.game.getUnit(this.target.getHandleId());
	}

	private void stun() {
		this.caster.add(this.world.game,
				new CBuffStun(this.world.game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1.5f));
		this.world.step(3);
	}

	private void takeSpell(final Spell spell) {
		this.caster.remove(this.world.game, this.caster.getAbilityByRawcode(spell.ability()));
	}

	/** What is still there of the spell. The buffs of a dead unit are its own matter. */
	private List<String> left() {
		final List<String> left = new ArrayList<>(this.shown.values());
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.isDead()) {
				left.removeIf(effectOn(unit)::equals);
				continue;
			}
			if (!this.placedUnits.contains(unit.getHandleId())) {
				left.add("unit " + unit.getTypeId());
			}
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CBuff) {
					left.add("buff " + ability.getAlias() + " on " + unit.getTypeId());
				}
			}
		}
		for (final CDestructable destructable : this.world.game.getDestructables()) {
			if (!destructable.isRemovedFromGame()) {
				left.add("destructable " + destructable.getHandleId());
			}
		}
		if (!((Collection<?>) TestObjects.get(this.world.game, "projectiles")).isEmpty()) {
			left.add("missiles");
		}
		return left;
	}

	private interface Interruption {
		void run(AreaSpellInterruptionTest test, Spell spell);
	}

	private void nothingIsLeftAfter(final Interruption interruption) throws IOException {
		for (final Spell spell : Spell.values()) {
			for (final int steps : new int[] { 1, 45 }) {
				cast(spell);
				this.world.step(steps);
				interruption.run(this, spell);
				this.world.step(STEPS_AFTER);
				assertEquals(List.of(), left(), spell + " after " + steps + " steps");
				assertTrue(!isChanneling(), spell + " after " + steps + " steps");
			}
		}
	}

	private void aSaveChangesNothingAfter(final Interruption interruption) throws IOException {
		for (final Spell spell : Spell.values()) {
			String unsaved = null;
			for (final int saveAt : new int[] { NEVER, 0, 1, 12 }) {
				cast(spell);
				this.world.step(45);
				interruption.run(this, spell);
				for (int step = 0; step < STEPS_AFTER; step++) {
					if (step == saveAt) {
						final CUnit before = this.caster;
						saveAndLoad();
						this.caster = this.caster == null ? before : this.caster;
					}
					this.world.step(1);
				}
				if (saveAt == NEVER) {
					unsaved = this.world.describe();
				}
				else {
					assertEquals(unsaved, this.world.describe(), spell + " saved " + saveAt + " steps after");
				}
			}
		}
	}

	@Test
	void nothingIsLeftOfTheSpellOfACasterThatAScriptRemoved() throws IOException {
		final Interruption removed = (test, spell) -> test.world.game.removeUnit(test.caster);
		nothingIsLeftAfter(removed);
		aSaveChangesNothingAfter(removed);
	}

	@Test
	void nothingIsLeftOfTheSpellOfACasterKilledInAStun() throws IOException {
		final Interruption killed = (test, spell) -> {
			test.stun();
			test.caster.kill(test.world.game);
		};
		nothingIsLeftAfter(killed);
		aSaveChangesNothingAfter(killed);
	}

	@Test
	void nothingIsLeftOfTheSpellOfACasterRemovedInAStun() throws IOException {
		nothingIsLeftAfter((test, spell) -> {
			test.stun();
			test.world.game.removeUnit(test.caster);
		});
	}

	@Test
	void aSpellTakenAwayInAStunDoesNotGoOnAfterIt() throws IOException {
		final Interruption taken = (test, spell) -> {
			test.stun();
			test.takeSpell(spell);
		};
		for (final Spell spell : Spell.values()) {
			cast(spell);
			this.world.step(1);
			taken.run(this, spell);
			for (int step = 0; step < 60; step++) {
				this.world.step(1);
				assertTrue(!isChanneling(), spell.toString());
			}
		}
		nothingIsLeftAfter(taken);
		aSaveChangesNothingAfter(taken);
	}

	/** Its death still sends the lizards on their way that already run; each blast comes in its own time. */
	@Test
	void theBlastsOfALizardDoNotWaitForTheirDeadCasterToComeBack() throws IOException {
		for (final boolean saved : new boolean[] { false, true }) {
			cast(Spell.STAMPEDE);
			// The lizards run along lines drawn at random, so there is someone on most of them.
			final List<CUnit> row = new ArrayList<>();
			for (int y = 1100; y <= 2900; y += 100) {
				row.add(this.world.game.createUnit(War3ID.fromString("yliv"), 1, 1800, y, 0));
			}
			final float unhurt = lifeOf(row);
			for (int i = 0; lifeOf(row) == unhurt; i++) {
				assertTrue(i < 120, "no lizard hit");
				this.world.step(1);
			}
			final float life = lifeOf(row);
			this.caster.kill(this.world.game);
			if (saved) {
				saveAndLoad();
			}
			this.world.step(STEPS_AFTER);
			final float afterBlasts = lifeOf(row);
			assertTrue(afterBlasts < life, "no blast");
			this.caster.resurrect(this.world.game);
			this.world.step(5);
			assertEquals(afterBlasts, lifeOf(row), "blasts held until the caster came back");
		}
	}

	private float lifeOf(final List<CUnit> units) {
		float life = 0;
		for (final CUnit unit : units) {
			life += this.world.game.getUnit(unit.getHandleId()).getLife();
		}
		return life;
	}

	@Test
	void aChannelStartsItsLoopedSoundOnce() {
		for (final Spell spell : Spell.values()) {
			cast(spell);
			assertEquals(new HashSet<>(this.loopsStarted).size(), this.loopsStarted.size(),
					spell + " started " + this.loopsStarted);
		}
	}

	@Test
	void theGroundOfASpellThatIsOverIsForgottenByTheNextOne() {
		cast(Spell.BLIZZARD);
		this.world.step(200);
		this.world.step(200);
		final int ability = this.caster.getAbilityByRawcode(Spell.BLIZZARD.ability()).getHandleId();
		this.caster.order(this.world.game, new COrderTargetPoint(0, ability, OrderIds.blizzard,
				new AbilityPointTarget(2100, 2000), false), false);
		this.world.step(60);
		final Object areas = TestObjects.get(TestObjects.get(this.world.game, "harmfulAreas"), "areas");
		assertEquals(1, ((Collection<?>) areas).size());
	}
}
