package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * The spells that take a while, cast in a small world: something happens to the caster or to the target in one of their
 * waves, and when all is over nothing is left of the spell, on a unit, on the map or in the lists of the game.
 */
class ChannelLifeTest extends LifeWorld {
	/** What the levels of each spell say, so that it has several waves. */
	private static final Map<String, String> SPELLS = new LinkedHashMap<>();
	static {
		SPELLS.put("AHbz", "DataA#=4 DataB#=20 DataC#=2 DataD#=0.5 DataE#=0 DataF#=500 Cast#=0.8");
		SPELLS.put("ANrf", "DataA#=4 DataB#=20 DataC#=2 DataD#=0.5 DataE#=5 DataF#=500 Cast#=0.8");
		SPELLS.put("AHfs", "DataA#=20 DataB#=0.5 DataC#=5 DataD#=1 DataE#=0.5 DataF#=500 Cast#=1");
		SPELLS.put("AUdd", "DataA#=0.02 DataB#=0.5");
		SPELLS.put("ANmo", "DataA#=20 DataB#=0.6");
		SPELLS.put("ANcs", "DataA#=20 DataB#=0.5 DataC#=12 DataD#=500 DataE#=0.5 DataF#=2 Area#=200");
		SPELLS.put("ANst", "DataA#=3 DataB#=80 DataC#=20 DataD#=150 DataE#=0.3 Area#=500");
		SPELLS.put("ANvc", "DataA#=3 DataB#=2 DataC#=1 DataD#=0.5 DataE#=20 DataF#=0.5");
		SPELLS.put("AOeq", "DataA#=0.5 DataB#=20 DataC#=0.5 DataD#=400");
		SPELLS.put("ANto", "");
		SPELLS.put("AEtq", "DataA#=20");
		SPELLS.put("AEsf", "DataA#=20 DataB#=0.6 DataC#=0.5");
		SPELLS.put("AOvd", "");
		SPELLS.put("AHdr", "DataA#=0 DataB#=20 DataC#=0.5 DataD#=0 DataE#=20 DataF#=0 DataG#=0 DataH#=0.5 DataI#=5000");
		SPELLS.put("ANdr", "DataA#=20 DataB#=0 DataC#=0.5 DataD#=20 DataE#=0 DataF#=0.5 DataG#=5000 DataH#=0 DataI#=0");
		SPELLS.put("Amls", "DataA#=10");
		SPELLS.put("AOsh", "DataA#=20 DataB#=500 DataC#=600 DataD#=150");
		SPELLS.put("AUcs", "DataA#=20 DataB#=500 DataC#=600 DataD#=150");
		SPELLS.put("AOcl", "DataA#=20 DataB#=4 DataC#=0.25");
		SPELLS.put("AOhw", "DataA#=20 DataB#=4 DataC#=0.25");
		SPELLS.put("AHmt", "DataA#=24 DataB#=2 DataC#=1");
		SPELLS.put("AIrt", "DataA#=24 DataB#=1");
		SPELLS.put("Auco", "DataA#=100 DataB#=300 DataC#=200 DataD#=100 DataE#=1000 DataF#=0");
		SPELLS.put("AEbl", "DataA#=1000 DataB#=0 Dur#=0.33");
	}

	private static final Set<String> HURTS_NOBODY = Set.of("ANto", "AOeq", "AEtq", "AOvd", "AOhw", "AHmt", "AEbl", "AIrt");

	/** Unstable Concoction ends with its caster. */
	private static final String DIVES = "Auco";

	private enum Event {
		NONE, DIES, REMOVED, HIDDEN, LOADED, CHANGES_OWNER, CHANGES_TYPE, IMMUNE, INVULNERABLE, STUNNED(true), SLEEPS,
		STUNNED_AND_DIES(true), STUNNED_AND_REMOVED(true), STOPPED, ORDERED, LOSES_ABILITY, PAUSED, CHANGES_LEVEL, MOVED_AWAY;

		private final boolean stuns;

		Event() {
			this(false);
		}

		Event(final boolean stuns) {
			this.stuns = stuns;
		}
	}

	/** Steps after the order, or in what a trigger sees. */
	private enum Moment {
		IN_EFFECT_EVENT(0), IN_FIRST_HIT(0), IN_THIRD_HIT(0), STEP_1(1), STEP_8(8), STEP_25(25), STEP_50(50);

		private final int steps;

		Moment(final int steps) {
			this.steps = steps;
		}
	}

	private static final class ChannelWorld extends World {
		ChannelWorld() {
			super(new ArrayList<>(SPELLS.keySet()), 3);
		}

		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			for (int level = 1; level <= numbers.length; level++) {
				text.append(SPELLS.get(code).replace("#", "" + level).replace(' ', '\n') + "\nBuffID" + level + "=");
				for (int i = 0; i < 9; i++) {
					text.append((i == 0 ? "" : ",") + "B" + i + code.substring(2));
				}
				text.append("\n");
			}
		}
	}

	private Runnable undo;
	private Runnable later;

	private CUnit[] scene() {
		final CUnit[] units = { this.world.place("Xh01", 0, 700, 1000), this.world.place("x001", 1, 1000, 1000),
				this.world.place("x001", 0, 800, 1100), this.world.place("x001", 1, 1100, 1120),
				this.world.place("x001", 2, 1000, 850) };
		steps(3);
		return units;
	}

	private void happens(final Event event, final CUnit unit, final String id) throws Throwable {
		final CSimulation game = this.world.game;
		switch (event) {
		case DIES:
			unit.kill(game);
			break;
		case REMOVED:
			game.removeUnit(unit);
			break;
		case HIDDEN:
			unit.setHidden(true);
			this.undo = () -> unit.setHidden(false);
			break;
		case LOADED: {
			final CUnit carrier = this.world.place("x003", unit.getPlayerIndex(), unit.getX(), unit.getY());
			unit.setHidden(true);
			carrier.getCargoData().addUnit(carrier, unit);
			this.undo = () -> carrier.getCargoData().unloadAllInstant(game, carrier);
			break;
		}
		case CHANGES_OWNER:
			unit.changeOwner(game, unit.getPlayerIndex() == 0 ? 1 : 0, true);
			break;
		case CHANGES_TYPE:
			unit.setTypeId(game, War3ID.fromString(unit.isHero() ? "Xh02" : "x002"), true);
			break;
		case IMMUNE:
			unit.setMagicImmune(true);
			this.undo = () -> unit.setMagicImmune(false);
			break;
		case INVULNERABLE:
			unit.setInvulnerable(game, true);
			this.undo = () -> unit.setInvulnerable(game, false);
			break;
		case STUNNED:
			unit.add(game, new CBuffStun(game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 0.5f));
			break;
		case STUNNED_AND_DIES:
			happens(Event.STUNNED, unit, id);
			this.later = () -> unit.kill(game);
			break;
		case STUNNED_AND_REMOVED:
			happens(Event.STUNNED, unit, id);
			this.later = () -> game.removeUnit(unit);
			break;
		case SLEEPS: {
			final StateModBuff sleep = new StateModBuff(StateModBuffType.SLEEPING, 1);
			unit.addStateModBuff(sleep);
			unit.computeUnitState(game, StateModBuffType.SLEEPING);
			this.undo = () -> {
				unit.removeStateModBuff(sleep);
				unit.computeUnitState(game, StateModBuffType.SLEEPING);
			};
			break;
		}
		case STOPPED:
			unit.order(game, new COrderNoTarget(unit.getPlayerIndex(), 0, OrderIds.stop, false), false);
			break;
		case ORDERED:
			unit.order(game, OrderIds.move, new AbilityPointTarget(300, 1700));
			break;
		case LOSES_ABILITY: {
			final CAbility ability = unit.getAbilityByRawcode(War3ID.fromString(id));
			if (ability != null) {
				unit.remove(game, ability);
			}
			break;
		}
		case CHANGES_LEVEL: {
			final CAbility ability = unit.getAbilityByRawcode(War3ID.fromString(id));
			if (ability != null) {
				setLevel(unit, ability, 2);
			}
			break;
		}
		case PAUSED:
			unit.pauseByScript(true, game);
			this.undo = () -> unit.pauseByScript(false, game);
			break;
		case MOVED_AWAY:
			unit.setPointAndCheckUnstuck(200, 200, game);
			break;
		default:
			break;
		}
	}

	/** How many things each list of the game holds that spells add to. */
	private Map<String, Integer> counts() {
		final Map<String, Integer> counts = new TreeMap<>();
		count(this.world.game, "", counts);
		counts.remove("activeTimers");
		counts.remove("addedTimers");
		counts.put("pictures at places", this.placed.size());
		counts.put("lightnings", this.beams.size());
		return counts;
	}

	private static void count(final Object owner, final String path, final Map<String, Integer> counts) {
		for (final Field field : owner.getClass().getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
				continue;
			}
			final Object value = TestObjects.get(owner, field.getName());
			if (value instanceof Collection) {
				counts.put(path + field.getName(), ((Collection<?>) value).size());
			}
			else if (value instanceof Map) {
				counts.put(path + field.getName(), ((Map<?, ?>) value).size());
			}
			else if ((value != null) && Set.of("harmfulAreas", "terrainDeformations").contains(field.getName())) {
				count(value, field.getName() + ".", counts);
			}
		}
	}

	private String after(final CUnit[] units) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < units.length; i++) {
			if (!units[i].isRemovedFromGame()) {
				for (final String line : lookNow(units[i]).split("\n")) {
					if (!line.matches("\\.(cooldown|rawcodeTo|eventTypeToEvents|death\\.).*")) {
						text.append(i + line + "\n");
					}
				}
			}
		}
		return text.toString();
	}

	private int hits;
	/** The state after the same events without a spell. */
	private final Map<String, String> withoutCast = new HashMap<>();
	private boolean happened;

	/** What is left of one cast; the empty id makes the same story without a cast. */
	private String left(final String id, final boolean toCaster, final Event event, final Moment moment)
			throws Throwable {
		this.undo = null;
		this.later = null;
		this.hits = 0;
		this.happened = false;
		this.shown.clear();
		this.placed.clear();
		this.beams.clear();
		// the game lists its casters when first asked for them
		TestObjects.call(this.world.game, "getAutocasters", new Class<?>[0]);
		final Map<String, Integer> before = counts();
		final StringBuilder faults = new StringBuilder();
		final CUnit[] units = scene();
		final CUnit victim = units[toCaster ? 0 : 1];
		final CAbility ability = add(units[0], War3ID.fromString("AOvd"));
		units[0].remove(this.world.game, ability);
		if (!id.isEmpty()) {
			final CAbility spell = add(units[0], War3ID.fromString(id));
			units[0].setMana(units[0].getMaximumMana() / 2);
			units[1].setMana(units[1].getMaximumMana() / 2);
			units[2].setLife(this.world.game, units[2].getMaximumLife() / 2);
			final Throwable[] failed = new Throwable[1];
			final Runnable now = () -> {
				if (!this.happened) {
					this.happened = true;
					try {
						happens(event, victim, id);
					}
					catch (final Throwable e) {
						failed[0] = e;
					}
				}
			};
			on(units[0], JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, () -> {
				if (moment == Moment.IN_EFFECT_EVENT) {
					now.run();
				}
			});
			for (final CUnit unit : units) {
				on(unit, JassGameEventsWar3.EVENT_UNIT_DAMAGED, () -> {
					this.hits++;
					if (this.hits == (moment == Moment.IN_FIRST_HIT ? 1 : moment == Moment.IN_THIRD_HIT ? 3 : -1)) {
						now.run();
					}
				});
			}
			if (!cast(units[0], spell, id.equals("AOhw") ? units[2] : units[1])) {
				return clear(id + " cannot be cast");
			}
			if (moment.steps > 0) {
				steps(moment.steps);
				now.run();
				steps(4);
				if (this.later != null) {
					this.later.run();
				}
				steps(96 - moment.steps);
			}
			else {
				for (int i = 0; i < 100; i++) {
					final boolean earlier = this.happened;
					steps(1);
					if (!earlier && this.happened && toCaster && event.stuns && !units[0].isDead()
							&& !(units[0].getCurrentBehavior() instanceof CBehaviorStun)) {
						faults.append(" is not stunned");
					}
					if (this.happened && (this.later != null)) {
						this.later.run();
						this.later = null;
					}
				}
			}
			if (failed[0] != null) {
				throw failed[0];
			}
			if (!this.happened) {
				this.happened = true;
				steps(100);
				return clear("");
			}
		}
		else {
			happens(event, victim, "AOvd");
			if (this.later != null) {
				this.later.run();
			}
			steps(100);
		}
		if (this.undo != null) {
			this.undo.run();
		}
		steps(200);
		if ((event == Event.ORDERED) && toCaster && (Math.hypot(victim.getX() - 300, victim.getY() - 1700) > 60)) {
			faults.append(" does not follow the order");
		}
		final CAbility spell = units[0].isRemovedFromGame() || id.isEmpty() ? null
				: units[0].getAbilityByRawcode(War3ID.fromString(id));
		if (spell != null) {
			units[0].remove(this.world.game, spell);
			steps(10);
			if ((units[0].getCurrentBehavior() != null) && units[0].getCurrentBehavior().isChanneling()) {
				// The computer's hero cast it once more.
				steps(80);
			}
		}
		if ((event == Event.NONE) && !id.isEmpty() && !HURTS_NOBODY.contains(id)) {
			assertTrue(this.hits > 0);
		}
		final String after = after(units);
		clear("");
		steps(20);
		if (id.isEmpty()) {
			return after;
		}
		final String key = event + " " + toCaster;
		final StringBuilder left = faults.append(difference(this.withoutCast.get(key), after));
		final Map<String, Integer> now = counts();
		now.forEach((list, size) -> {
			if (!size.equals(before.get(list))) {
				left.append(" " + list + " " + before.get(list) + "->" + size);
			}
		});
		for (final Object token : this.shown) {
			if (((List<?>) token).stream().anyMatch(part -> (part instanceof CUnit) && ((CUnit) part).isRemovedFromGame()
					&& Arrays.asList(units).contains(part) && ((event == Event.REMOVED) || (event == Event.STUNNED_AND_REMOVED)))) {
				// What hangs on a unit goes with it.
				continue;
			}
			final StringBuilder what = new StringBuilder();
			for (final Object part : (List<?>) token) {
				what.append(" " + (part instanceof CUnit ? Arrays.asList(units).indexOf(part) : part.getClass() == Object.class ? "" : part));
			}
			left.append(" picture" + what);
		}
		return left.toString();
	}

	private static void on(final CUnit unit, final JassGameEventsWar3 event, final Runnable then) {
		unit.addEvent(new CWidgetEvent(null, unit, null, event, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				then.run();
			}
		});
	}

	@Test
	void nothingStaysOfALongSpellWhateverHappensInAnyOfItsWaves() throws Throwable {
		final List<String> faults = new ArrayList<>();
		int cases = 0;
		newWorld(new ChannelWorld());
		for (final Event event : Event.values()) {
			for (final boolean toCaster : new boolean[] { true, false }) {
				this.withoutCast.put(event + " " + toCaster, left("", toCaster, event, Moment.STEP_1));
			}
		}
		for (final String id : SPELLS.keySet()) {
			if (id.equals(DIVES)) {
				continue;
			}
			for (final Event event : Event.values()) {
				for (final boolean toCaster : new boolean[] { true, false }) {
					for (final Moment moment : Moment.values()) {
						if ((event == Event.NONE) && (!toCaster || (moment != Moment.STEP_1))) {
							continue;
						}
						if (this.uses > 60) {
							newWorld(new ChannelWorld());
						}
						final String which = id + (toCaster ? " caster " : " target ") + event + " " + moment;
						cases++;
						try {
							final String left = left(id, toCaster, event, moment);
							if (!left.isEmpty()) {
								faults.add(which + ":" + left);
								newWorld(new ChannelWorld());
							}
						}
						catch (final Exception | AssertionError e) {
							faults.add(which + ": " + e + " " + Arrays.toString(Arrays.copyOf(e.getStackTrace(), 5)));
							newWorld(new ChannelWorld());
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(cases > 3000, "cases " + cases);
	}

	private static final Event[] AFTER_LOADING = { Event.NONE, Event.DIES, Event.REMOVED, Event.STUNNED, Event.CHANGES_OWNER,
			Event.HIDDEN };

	@Test
	void aLongSpellOfASavedGameGoesOnAndEndsAsInTheOneThatWasNotSaved() throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(new ChannelWorld());
		for (final String id : SPELLS.keySet()) {
			int cases = 0;
			for (final int step : new int[] { 3, 14, 40 }) {
				for (final boolean toCaster : new boolean[] { true, false }) {
					final Event event = AFTER_LOADING[cases++];
					if (this.uses > 30) {
						newWorld(new ChannelWorld());
					}
					final CUnit[] units = scene();
					final CAbility spell = add(units[0], War3ID.fromString(id));
					units[2].setLife(this.world.game, units[2].getMaximumLife() / 2);
					assertTrue(cast(units[0], spell, id.equals("AOhw") ? units[2] : units[1]));
					steps(step);
					final ContinuedGame whole = this.world;
					final ContinuedGame loaded = whole.savedAndLoaded();
					final int now = whole.game.getGameTurnTick();
					final CUnit victim = units[toCaster ? 0 : 1];
					for (final ContinuedGame game : new ContinuedGame[] { whole, loaded }) {
						this.world = game;
						for (final CUnit unit : new ArrayList<>(game.game.getUnitsIncludingNew())) {
							if (unit.getHandleId() == victim.getHandleId()) {
								happens(event, unit, id);
							}
						}
						game.playTo(now + 120);
					}
					this.world = whole;
					if (loaded.checksum() != whole.checksum()) {
						faults.add(id + (toCaster ? " caster " : " target ") + event + " " + step + ": "
								+ ContinuedGame.rowDifference(whole.rows(), loaded.rows()).replace('\n', ' '));
					}
					loaded.close();
					clear("");
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}
}
